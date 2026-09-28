package com.ember.duality.saber;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.ember.duality.Duality;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Secret Saber's swing engine — the animation-driven attack lifecycle, server-authoritative.
 *
 * <p>The lifecycle the brief demands is exactly what runs here, in this order:
 * <pre>
 * TRIGGER (attack input: entity hit or air swing) → WIND-UP → ACTIVE HIT WINDOW
 *   → HIT DETECTION → DAMAGE → FOLLOW-THROUGH → RECOVERY → COOLDOWN / READY
 * </pre>
 * The trigger only <em>begins</em> a swing ({@link SaberAttackState#begin}); the damage is dealt by
 * the per-tick sweep <em>inside</em> the active window, so the hit lands when the blade is visibly
 * travelling, never on the key press. The vanilla melee line still lands through
 * {@code Player.attack} as it does for every sword — what this class adds is the slash: the longer
 * reach, the arc sweep, the trail trigger, and the swing cadence that governs when the next slash
 * may begin.
 *
 * <p><b>Authority.</b> Everything here runs server-side. The client renders the swing from the S2C
 * slash packet broadcast at trigger time; if the client's prediction disagrees, the server's window
 * is the truth, because only the server hurts anything.
 *
 * <p><b>Static-state lifecycle.</b> The one static table is keyed by wielder UUID and holds at most
 * one swing per wielder; entries are pruned the moment their swing finishes, and a logout clears
 * them (the map holds only in-flight swings, typically 0–1 entries per online saber wielder — a
 * leaked entry costs one small record, and even that is pruned on the next swing by the same
 * player). This is the house pattern the static-state audit enforces: bounded, pruned, and
 * session-scoped.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SaberCombat {

    /** The in-flight swing per wielder. One swing at a time is the weapon's cadence law. */
    private static final Map<UUID, SaberAttackState> SWINGS = new HashMap<>();

    /**
     * The running combo per wielder — how many consecutive swings the flurry is on. The fifth arms the
     * beam finisher. One small record per online saber wielder; reset on lapse (inside
     * {@link SaberComboState}) and pruned on logout/death like {@link #SWINGS}.
     */
    private static final Map<UUID, SaberComboState> COMBOS = new HashMap<>();

    /**
     * The earliest game tick a wielder's next charged slash may fire on — the 3 s charge cooldown. One
     * small record per wielder who has used a charged slash; pruned on logout/death like the others.
     */
    private static final Map<UUID, Long> CHARGE_READY_AT = new HashMap<>();

    /** Wielders mid-plunge, keyed by UUID → the dive's start state. Pruned on land, timeout, logout, death. */
    private static final Map<UUID, Plunge> PLUNGING = new HashMap<>();

    /** The earliest tick a wielder's next plunge may begin on — the plunge cooldown. */
    private static final Map<UUID, Long> PLUNGE_READY_AT = new HashMap<>();

    /** A plunge in flight: where the dive began (for the fall bonus) and when (for the timeout). */
    private record Plunge(double startY, long startTick) {}

    private SaberCombat() {}

    // ------------------------------------------------------------------
    // Trigger
    // ------------------------------------------------------------------

    /**
     * The trigger's entity-hit half: a wielder's attack input begins a swing <em>if</em> the cadence
     * law allows it.
     *
     * <p>{@code AttackEntityEvent} fires before vanilla resolves the hit, on both the "attacked an
     * entity" path and — because vanilla fires it for every left-click-on-entity — once per click,
     * which is the correct cadence unit. The vanilla melee that follows lands through normal sword
     * resolution; the slash's own damage is dealt by the window sweep in {@link #onServerTick}.
     *
     * <p>Clicking an entity is only half of the trigger. A slash at empty air resolves to nothing
     * in vanilla — no server event ever fires for it — so the client reports it separately as
     * {@link SaberSwingRequestPacket}, and both halves funnel into {@link #beginSwing}: a swing at
     * air is the same swing, ignited by the input rather than the hit.
     */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        if (!(player instanceof ServerPlayer server)) return;
        beginSwing(server);
    }

    /**
     * Begin a swing for {@code wielder} if the rules allow one now — the one place a swing starts.
     *
     * <p>Shared by both trigger halves (the entity hit and the air swing's request packet), so
     * cadence and presentation can never diverge between them. Everything is re-derived here from
     * server state: a client's request carries no authority, and a request that fails any rule is
     * dropped exactly like a mid-swing click already is.
     */
    public static void beginSwing(ServerPlayer wielder) {
        if (!DualityConfig.saberEnabled()) return;

        ItemStack weapon = held(wielder);
        if (weapon.isEmpty()) return;

        long now = wielder.level().getGameTime();

        // Airborne + attack = plunge: a downward slam instead of a normal swing. Its own cooldown, not the
        // swing cadence, and one plunge at a time. Checked before the swing path so a mid-air click dives.
        if (!wielder.onGround() && DualityConfig.saberPlungeEnabled() && !PLUNGING.containsKey(wielder.getUUID())) {
            Long plungeReady = PLUNGE_READY_AT.get(wielder.getUUID());
            if (plungeReady == null || now >= plungeReady) {
                startPlunge(wielder, now);
                return;
            }
        }

        SaberAttackState current = SWINGS.get(wielder.getUUID());

        // The cadence law: no swing until the previous one's recovery AND cooldown are past. A
        // mid-swing click is not queued — the saber is fast, not frantic.
        if (current != null && now < current.nextSwingAllowedAt()) {
            return;
        }

        SaberAttackState.SlashDirection next = nextDirection(current);
        SaberAttackState swing = SaberAttackState.begin(next, now);
        SWINGS.put(wielder.getUUID(), swing);

        // Tell the clients to render the slash: one packet, broadcast to tracking players. The
        // packet carries direction and tier so every client draws the right arc in the right colour;
        // the damage itself never rides this packet.
        SaberSlashPacket.broadcast(wielder, swing);

        wielder.level().playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                ModSounds.SABER_SLASH.get(), SoundSource.PLAYERS, 0.9F,
                SaberTier.of(weapon) == SaberTier.BLACK ? 0.85F : 1.05F);

        // Advance the combo. The fifth consecutive swing of an unbroken flurry fires the forward beam;
        // a lapse in the cadence resets the count inside SaberComboState. Counts the swing performed,
        // not a landed hit — an air swing still advances the combo.
        advanceCombo(wielder, weapon, now);
    }

    /**
     * Advances the wielder's combo by one performed swing and fires the beam on the finisher. Shared by
     * the normal swing ({@link #beginSwing}) and the charged release ({@link #releaseCharge}), so a
     * charged slash counts toward the five-hit finisher exactly like an ordinary swing.
     */
    private static void advanceCombo(ServerPlayer wielder, ItemStack weapon, long now) {
        SaberComboState combo = COMBOS.computeIfAbsent(wielder.getUUID(), k -> SaberComboState.fresh());
        combo.registerSwing(now);
        if (combo.isFinisher()) {
            if (DualityConfig.saberComboBeamEnabled()) {
                fireComboBeam(wielder, weapon);
            }
            // Reset even when the beam is disabled, so the counter never sticks at the finisher.
            combo.resetAfterFinisher();
        }
    }

    // ------------------------------------------------------------------
    // Combo beam finisher
    // ------------------------------------------------------------------

    /**
     * Fires the combo beam: a forward {@link SaberBeamProjectile} along the wielder's look, dealing 50% of
     * the saber's base slash line ({@link SaberRules#BEAM_DAMAGE_FRACTION}). The tier multiplier is folded
     * into the base, so ZX's beam is stronger without a second number, and the tier is carried on the beam
     * for its colour (green for Z, black-purple for ZX). Server-side; still {@code playerAttack} on impact.
     */
    private static void fireComboBeam(ServerPlayer wielder, ItemStack weapon) {
        SaberTier tier = SaberTier.of(weapon);
        float base = (float) DualityConfig.saberBonusDamage() * tier.damageMultiplier();
        float beamDamage = base * SaberRules.BEAM_DAMAGE_FRACTION;

        SaberBeamProjectile beam = new SaberBeamProjectile(wielder.level(), wielder, tier, beamDamage);
        wielder.level().addFreshEntity(beam);

        // Ethereal release: layered vanilla sound events, not a shipped sample (the saber ships no audio).
        // An amethyst chime over a low beacon tone reads as a resonant energy discharge; ZX pitches down
        // for a heavier, darker cast.
        boolean black = tier == SaberTier.BLACK;
        net.minecraft.world.level.Level level = wielder.level();
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                0.8F, black ? 0.75F : 1.25F);
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS,
                0.45F, black ? 0.7F : 1.15F);
    }

    // ------------------------------------------------------------------
    // Charged heavy slash (hold right-click)
    // ------------------------------------------------------------------

    /**
     * The release half of the charged slash: the item's {@code releaseUsing} calls this with how long the
     * wielder held right-click. A hold below {@link SaberRules#CHARGE_TICKS} fizzles; a full one, off the
     * 3 s charge cooldown, looses a heavy AoE slash ({@link SaberRules#CHARGED_DAMAGE_MULT}× the base line,
     * a wider arc, a short forward lunge). The charged slash counts as one swing toward the combo — it does
     * not reset it — so it can itself be the fifth strike that fires the beam.
     */
    public static void releaseCharge(ServerPlayer wielder, int heldTicks) {
        if (!DualityConfig.saberEnabled() || !DualityConfig.saberChargedSlashEnabled()) return;
        if (!SaberChargeState.isReleasable(heldTicks)) return;

        ItemStack weapon = held(wielder);
        if (weapon.isEmpty()) return;

        long now = wielder.level().getGameTime();
        Long readyAt = CHARGE_READY_AT.get(wielder.getUUID());
        if (readyAt != null && now < readyAt) return;
        CHARGE_READY_AT.put(wielder.getUUID(), now + SaberRules.CHARGE_COOLDOWN_TICKS);

        chargedSweep(wielder, weapon);
        advanceCombo(wielder, weapon, now);
    }

    /**
     * The charged slash's one-shot arc: everything alive inside {@link SaberRules#CHARGED_SWEEP_REACH} and
     * the wider {@link SaberRules#CHARGED_SWEEP_ARC_DEGREES} takes the heavy line once, dealt as
     * {@code playerAttack}. The wielder is nudged forward — the committed lunge that reads as a heavy hit.
     */
    private static void chargedSweep(ServerPlayer wielder, ItemStack weapon) {
        ServerLevel level = wielder.serverLevel();
        Vec3 origin = wielder.getEyePosition();
        Vec3 look = wielder.getLookAngle();

        AABB area = wielder.getBoundingBox().inflate(SaberRules.CHARGED_SWEEP_REACH);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != wielder && e.isAlive() && e.isAttackable());

        SaberTier tier = SaberTier.of(weapon);
        float damage = (float) DualityConfig.saberBonusDamage() * tier.damageMultiplier()
                * SaberRules.CHARGED_DAMAGE_MULT;

        for (LivingEntity target : candidates) {
            Vec3 mid = target.position().add(0, target.getBbHeight() * 0.5, 0);
            if (!inArc(origin, look, mid, SaberRules.CHARGED_SWEEP_REACH, SaberRules.CHARGED_SWEEP_ARC_DEGREES)) continue;
            target.hurt(level.damageSources().playerAttack(wielder), damage);
        }

        // Short forward lunge on the horizontal plane — the commit of a heavy swing, not a leap.
        Vec3 lunge = new Vec3(look.x, 0.0, look.z).normalize().scale(0.5);
        wielder.push(lunge.x, 0.1, lunge.z);
        wielder.hurtMarked = true; // force the tracker to sync the lunge velocity to the client

        boolean black = tier == SaberTier.BLACK;
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS,
                0.9F, black ? 0.7F : 1.0F);
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                ModSounds.SABER_SLASH.get(), SoundSource.PLAYERS, 1.0F, black ? 0.7F : 0.9F);
    }

    // ------------------------------------------------------------------
    // Plunge attack (airborne + attack → downward slam)
    // ------------------------------------------------------------------

    /**
     * Begins a plunge: the wielder is driven straight down and marked plunging. The slam itself — the AoE,
     * the damage, the cooldown — resolves on landing in {@link #tickPlunges}. Fall damage from the forced
     * dive is suppressed (the plunge is the wielder's attack, not a self-injury).
     */
    private static void startPlunge(ServerPlayer wielder, long now) {
        Vec3 v = wielder.getDeltaMovement();
        wielder.setDeltaMovement(v.x * 0.2, -SaberRules.PLUNGE_DIVE_SPEED, v.z * 0.2);
        wielder.hurtMarked = true;
        wielder.fallDistance = 0.0f;
        PLUNGING.put(wielder.getUUID(), new Plunge(wielder.getY(), now));

        wielder.level().playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 0.7F);
    }

    /**
     * Advances every in-flight plunge one tick: fall damage is zeroed during the dive, and the slam fires
     * the moment the wielder lands. A plunge that never lands within {@link SaberRules#PLUNGE_TIMEOUT_TICKS}
     * (caught on geometry, flew off) is dropped without a cooldown.
     */
    private static void tickPlunges() {
        if (PLUNGING.isEmpty()) return;

        Iterator<Map.Entry<UUID, Plunge>> it = PLUNGING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Plunge> entry = it.next();
            ServerPlayer wielder = findPlayer(entry.getKey());
            if (wielder == null || wielder.isRemoved() || !wielder.isAlive()) {
                it.remove();
                continue;
            }

            ItemStack weapon = held(wielder);
            if (weapon.isEmpty() || !DualityConfig.saberEnabled()) {
                it.remove();
                continue;
            }

            wielder.fallDistance = 0.0f; // the forced dive must not self-damage the wielder
            long now = wielder.level().getGameTime();
            Plunge plunge = entry.getValue();

            if (wielder.onGround()) {
                plungeImpact(wielder, weapon, plunge.startY(), now);
                PLUNGE_READY_AT.put(entry.getKey(), now + SaberRules.PLUNGE_COOLDOWN_TICKS);
                it.remove();
            } else if (now - plunge.startTick() > SaberRules.PLUNGE_TIMEOUT_TICKS) {
                it.remove();
            }
        }
    }

    /**
     * The slam: everything alive within {@link SaberRules#PLUNGE_RADIUS} of the landing takes the plunge
     * line once — {@code base × tier × PLUNGE_DAMAGE_MULT} plus a capped fall bonus — as {@code playerAttack},
     * and is knocked away from the impact. The plunge counts as one swing toward the combo.
     */
    private static void plungeImpact(ServerPlayer wielder, ItemStack weapon, double startY, long now) {
        ServerLevel level = wielder.serverLevel();
        SaberTier tier = SaberTier.of(weapon);

        float base = (float) DualityConfig.saberBonusDamage() * tier.damageMultiplier();
        double fell = Math.max(0.0, startY - wielder.getY());
        float fallBonus = (float) Math.min(SaberRules.PLUNGE_FALL_BONUS_CAP,
                fell * SaberRules.PLUNGE_FALL_BONUS_PER_BLOCK);
        float damage = base * SaberRules.PLUNGE_DAMAGE_MULT + fallBonus;

        AABB area = wielder.getBoundingBox().inflate(SaberRules.PLUNGE_RADIUS);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != wielder && e.isAlive() && e.isAttackable());

        double radiusSq = SaberRules.PLUNGE_RADIUS * SaberRules.PLUNGE_RADIUS;
        for (LivingEntity target : targets) {
            if (target.distanceToSqr(wielder) > radiusSq) continue;
            target.hurt(level.damageSources().playerAttack(wielder), damage);
            target.knockback(0.5, wielder.getX() - target.getX(), wielder.getZ() - target.getZ());
        }

        boolean black = tier == SaberTier.BLACK;
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                net.minecraft.sounds.SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, black ? 0.6F : 0.8F);
        level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                ModSounds.SABER_SLASH.get(), SoundSource.PLAYERS, 0.9F, black ? 0.6F : 0.8F);

        // Draw the shockwave the slam deserves: one ground ring at the landing, in the tier's colour, on
        // every tracking client. Rendering-only — the AoE above already dealt the damage; the packet just
        // tells the clients where and what colour to draw the ring the server cannot draw itself.
        SaberPlungeImpactPacket.broadcast(wielder, wielder.getX(), wielder.getY(), wielder.getZ(), tier);

        advanceCombo(wielder, weapon, now);
    }

    // ------------------------------------------------------------------
    // Active window: hit detection and damage
    // ------------------------------------------------------------------

    /**
     * The window sweep: on every server tick, a wielder whose swing is inside its active window gets
     * one arc sweep against everything the slash reaches.
     *
     * <p>Damage is dealt once per target per swing (the hit set lives on the swing record for the
     * window's duration), so the six-tick window cannot stack six hits on one mob. The sweep runs at
     * {@code Phase.START} so a hit lands on the same tick the window opens — the animation's
     * fast-acceleration frame and the damage agree to the tick.
     */
    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
        // Plunges resolve independently of swings — handle them before the swing map's early-out.
        tickPlunges();
        if (SWINGS.isEmpty()) return;
        if (!DualityConfig.saberEnabled()) {
            // Master switch flipped off mid-swing: no new damage from any in-flight window. The
            // swings are simply dropped — the cadence law lets a fresh swing begin if it is
            // ever flipped back on.
            SWINGS.clear();
            return;
        }

        Iterator<Map.Entry<UUID, SaberAttackState>> it = SWINGS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, SaberAttackState> entry = it.next();
            SaberAttackState swing = entry.getValue();

            net.minecraft.server.level.ServerPlayer wielder = findPlayer(entry.getKey());
            if (wielder == null || wielder.isRemoved() || !wielder.isAlive()) {
                // Disconnected or dead mid-swing: the swing dies with the wielder. No damage, no
                // stale entry — pruned now, on the tick the wielder stopped existing.
                it.remove();
                continue;
            }

            long now = wielder.level().getGameTime();

            // Prune finished swings immediately: an idle saber wielder costs this handler one
            // empty-map check and nothing else.
            if (swing.isFinishedAt(now)) {
                it.remove();
                continue;
            }

            if (!swing.isActiveAt(now)) continue;

            ItemStack weapon = held(wielder);
            if (weapon.isEmpty()) continue;

            sweep(wielder, weapon, swing, now);
        }
    }

    /**
     * The arc sweep for one active-window tick: everything alive inside {@link SaberRules#SWEEP_REACH}
     * and inside the forward arc takes the slash's bonus line once.
     *
     * <p>The damage is the weapon's own melee line scaled by the tier multiplier, dealt as
     * {@code playerAttack} so every downstream system — armour, the balance gauge, kill credit —
     * reads it as an ordinary melee hit from this player. No element is applied, no reaction is
     * triggered: the saber's damage is pure melee by construction, and this method is the only
     * place saber damage originates.
     */
    private static void sweep(ServerPlayer wielder, ItemStack weapon, SaberAttackState swing, long now) {
        ServerLevel level = wielder.serverLevel();
        Vec3 origin = wielder.getEyePosition();
        Vec3 look = wielder.getLookAngle();

        AABB area = wielder.getBoundingBox().inflate(SaberRules.SWEEP_REACH);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != wielder && e.isAlive() && e.isAttackable());

        SaberTier tier = SaberTier.of(weapon);
        float damage = (float) DualityConfig.saberBonusDamage() * tier.damageMultiplier();

        for (LivingEntity target : candidates) {
            if (!inArc(origin, look, target.position().add(0, target.getBbHeight() * 0.5, 0))) continue;
            if (swing.hasHit(target.getUUID())) continue;

            swing.markHit(target.getUUID());
            target.hurt(level.damageSources().playerAttack(wielder), damage);
        }
    }

    /**
     * Arc test: the target's midpoint must sit within {@link SaberRules#SWEEP_ARC_DEGREES} of the
     * wielder's facing, at eye height.
     *
     * <p>Pure vector geometry, static and public so the contract is testable headlessly: this is the
     * exact predicate the live sweep uses, with no Minecraft classes needed to call it.
     */
    public static boolean inArc(Vec3 origin, Vec3 look, Vec3 targetPoint) {
        return inArc(origin, look, targetPoint, SaberRules.SWEEP_REACH, SaberRules.SWEEP_ARC_DEGREES);
    }

    /**
     * Arc test with explicit reach and half-angle — the shared predicate for both the normal slash
     * ({@link SaberRules#SWEEP_REACH} / {@link SaberRules#SWEEP_ARC_DEGREES}) and the wider charged slash
     * ({@link SaberRules#CHARGED_SWEEP_REACH} / {@link SaberRules#CHARGED_SWEEP_ARC_DEGREES}).
     */
    public static boolean inArc(Vec3 origin, Vec3 look, Vec3 targetPoint, double reach, double arcDegrees) {
        Vec3 to = targetPoint.subtract(origin);
        double dist = to.length();
        if (dist < 1e-4 || dist > reach) return false;
        double cos = look.normalize().dot(to.normalize());
        double maxCos = Math.cos(Math.toRadians(arcDegrees));
        return cos >= maxCos;
    }

    // ------------------------------------------------------------------
    // Chain
    // ------------------------------------------------------------------

    /**
     * The next swing's direction: the four-swing cycle, advancing from the last swing's direction.
     *
     * <p>A wielder with no swing in flight starts on HORIZONTAL — the read is "a cut across the
     * body", the cleanest opening. The cycle is deterministic so the animation and the hit arc for
     * swing N+1 are knowable at swing N, which is what lets the chain feel authored rather than
     * random.
     */
    public static SaberAttackState.SlashDirection nextDirection(@org.jetbrains.annotations.Nullable SaberAttackState previous) {
        SaberAttackState.SlashDirection[] dirs = SaberAttackState.SlashDirection.values();
        if (previous == null) return dirs[0];
        return dirs[(previous.direction().ordinal() + 1) % dirs.length];
    }

    // ------------------------------------------------------------------
    // Session lifecycle
    // ------------------------------------------------------------------

    /** Clears a wielder's in-flight swing and combo — logout, death, or a world change. */
    public static void clear(UUID wielder) {
        SWINGS.remove(wielder);
        COMBOS.remove(wielder);
        CHARGE_READY_AT.remove(wielder);
        PLUNGING.remove(wielder);
        PLUNGE_READY_AT.remove(wielder);
    }

    /** The wielder's in-flight swing, for tests and diagnostics. */
    @org.jetbrains.annotations.Nullable
    public static SaberAttackState swingOf(UUID wielder) {
        return SWINGS.get(wielder);
    }

    /** The wielder's running combo, for tests and diagnostics. */
    @org.jetbrains.annotations.Nullable
    public static SaberComboState comboOf(UUID wielder) {
        return COMBOS.get(wielder);
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    /** The saber in either hand, or {@code ItemStack#EMPTY}. Same shape as every Duality weapon. */
    public static ItemStack held(Player player) {
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof SecretSaberItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ServerPlayer findPlayer(UUID id) {
        return net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() == null
                ? null
                : net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(id);
    }

    // ------------------------------------------------------------------
    // Logout hygiene
    // ------------------------------------------------------------------

    /**
     * Clears the logging-out wielder's swing — the static-state lifecycle contract. The hit-set map
     * prunes itself on the next swing; the swing map must be told.
     */
    @Mod.EventBusSubscriber(modid = Duality.MOD_ID)
    private static final class LogoutHandler {
        @SubscribeEvent
        public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
            clear(event.getEntity().getUUID());
        }
    }
}
