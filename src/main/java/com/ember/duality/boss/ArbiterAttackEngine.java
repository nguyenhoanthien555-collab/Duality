package com.ember.duality.boss;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceStateEvents;
import com.ember.duality.balance.BalanceZone;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.combat.CombatAPI;
import com.ember.duality.combat.CombatMemory;
import com.ember.duality.combatfeel.CombatFeelEvents;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.relic.DialogueDB.Trigger;
import com.ember.duality.relic.voice.VoiceManager;
import com.ember.duality.state.DualityState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Arbiter's moveset — the B3 half of the encounter. {@link ArbiterBossHandler} owns the
 * lifecycle (manifest route, gate, HP observation, phase transitions); this class owns the
 * <em>fight</em>: the telegraphed attack table, the Equinox Annihilation, the Balance
 * Inversion, and the §8.2 adaptive responses.
 *
 * <p>Every number lives in {@link ArbiterRules} — the Minecraft-free table the tests assert
 * against — and every tunable the owner may want to retune lives in {@code DualityConfig}'s
 * {@code arbiter} section. This class is plumbing: read the table, draw the tells, resolve the
 * attacks. If a fight number is written here, that is a bug.
 *
 * <p>WHAT THE ENGINE RUNS.
 * <ul>
 *   <li><b>The attack scheduler</b> — one attack at a time per fight, always telegraphed
 *       (never under {@code MIN_TELEGRAPH_TICKS}), always separated from the next by the
 *       phase's cooldown. Phase 1 teaches, phase 2 adds the movement tests, phase 3 adds the
 *       two ultimates.</li>
 *   <li><b>Equinox Annihilation</b> (§6.3) — a channel ({@code annihilation_channel_ticks})
 *       during which the Anchor's glow marks the safe zone and the blast threatens everything
 *       else in the disc. The walk-speed reachability contract is asserted in
 *       {@code ArbiterRulesTest}; the blast itself is a fairness-shaped number, not a feel
 *       number.</li>
 *   <li><b>Balance Inversion</b> (§6.3, D7/AD7) — telegraphed for 3 seconds, capped at 10,
 *       ended early by a perfect parry or a state switch, never applied twice concurrently.
 *       The reversal itself is applied by {@code BalanceManager}'s drift hook querying this
 *       class; the engine owns only the lifecycle.</li>
 *   <li><b>Adaptation</b> (§8.2) — fed through the existing {@link CombatAPI} (state usage on
 *       switch and on attack selection, damage dealt and taken, the Relic's own events). The
 *       responses are the counter-bias on element choice, the pace-up on Overload, the stagger
 *       on Balance Break, and the Arbiter's spoken lines — observation of outcomes only, never
 *       input reading.</li>
 * </ul>
 *
 * <p>STATE MODEL. One {@link Fight} per live Arbiter, keyed by the boss UUID (the gate permits
 * exactly one manifestation at a time). Inversion state is player-keyed and lives beyond the
 * attack that applied it — the reversal outlives its tell — but is cleared wholesale when the
 * fight ends. Everything self-heals in the tick loop: fights whose context left the active set
 * are garbage-collected, and stale state (departed players, expiries) prunes itself.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §6 — Phase Design (the moveset, the ultimates)
 * 09_THE_ARBITER.md §7 — Combat Mechanics (drift, state matching, overload, break)
 * 09_THE_ARBITER.md §8 — Adaptive AI (the response table)
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules (rule #4: no unavoidable damage)
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ArbiterAttackEngine {

    /** Persistent-data key the manifest route stamps: the Anchor's position, as a BlockPos long. */
    static final String ARENA_CENTER_KEY = "ArenaCenter";

    /** Boss UUID → the live fight. One at a time — the gate enforces it. */
    private static final Map<UUID, Fight> fights = new ConcurrentHashMap<>();

    /** Player UUID → game tick their inversion ends. The gauge reversal outlives the tell. */
    private static final Map<UUID, Long> inversionActiveUntil = new ConcurrentHashMap<>();

    /** Player UUID → game tick the inversion telegraph lands. */
    private static final Map<UUID, Long> inversionTelegraphEnd = new ConcurrentHashMap<>();

    private ArbiterAttackEngine() {}

    /** One Arbiter fight's mutable state. Created on first sight, GC'd when the context ends. */
    private static final class Fight {
        int phase;                                  // 1/2/3; 0 = not yet synced
        double attackModifier = 1.0;                // the profile's current-phase modifier
        ArbiterRules.Attack current;                // null = between attacks
        ArbiterRules.Element castElement = ArbiterRules.Element.NEUTRAL;
        ArbiterRules.Attack lastAttack;
        long telegraphEndTick;
        long activeEndTick;
        long nextAttackTick;
        long staggeredUntilTick;
        long annihilationReadyTick;
        long inversionReadyTick;
        double beamAngle;
        int beamSweepDir = 1;
        // Slow projectile flight — a server-side marker, not an entity.
        double projectileX, projectileY, projectileZ;
        double projectileDx, projectileDy, projectileDz;
        boolean projectileInFlight;
        // Teleport strike: where the Arbiter reappeared, and whether the strike landed.
        BlockPos strikePos;
        boolean strikeResolved;
        /** Once-guard for the instant attacks — the window is one tick, the resolve happens once. */
        boolean resolved;
        // Per-player re-hit clock for the sweeping attacks.
        final Map<UUID, Long> sweepHitAt = new HashMap<>();
        boolean combatAiReady;
        // §8.2 response state — the Arbiter's observations and which lines it has spent.
        boolean spokeLightHeavy, spokeDarkHeavy, spokeOverload, spokeBreak, spokeUnderstand;
        int perfectStreak;
        boolean subtleTesting;
        int equinoxUses;
    }

    // ==================================================================
    // THE DRIFT HOOK'S QUERIES — called by BalanceManager every drift tick
    // ==================================================================

    /**
     * The gauge-drift multiplier for this player right now: the arena's 1.5× while they stand
     * inside the Threshold, 1.0 otherwise. Evaluated per call against the live fight, so
     * leaving the arena or ending the encounter restores normal drift with nothing to clean up.
     */
    public static double arenaDriftMultiplierFor(ServerPlayer player) {
        BlockPos center = activeArenaCenter(player.serverLevel());
        if (center == null) return 1.0;
        double dx = player.getX() - (center.getX() + 0.5);
        double dz = player.getZ() - (center.getZ() + 0.5);
        double reach = ArbiterRules.ARENA_RADIUS_BLOCKS + 1;    // one block of rim grace
        return dx * dx + dz * dz <= reach * reach
                ? DualityConfig.arbiterArenaDriftMultiplier.get() : 1.0;
    }

    /** True while this player's gauge is inverted — BalanceManager flips the drift direction. */
    public static boolean isInversionActive(ServerPlayer player) {
        Long until = inversionActiveUntil.get(player.getUUID());
        return until != null && player.level().getGameTime() < until;
    }

    /** The active Arbiter fight's Anchor in this level, or null when no fight is live here. */
    private static BlockPos activeArenaCenter(ServerLevel level) {
        for (BossContext ctx : BossManager.getAllContexts()) {
            if (!ctx.getState().isActive()) continue;
            if (!ctx.getProfile().getBossId().getPath().equals("the_arbiter")) continue;
            if (!ctx.getDimension().equals(level.dimension().location())) continue;
            if (level.getEntity(ctx.getBossUuid()) instanceof ArbiterProxyEntity arbiter) {
                return arenaCenterOf(arbiter);
            }
        }
        return null;
    }

    private static BlockPos arenaCenterOf(ArbiterProxyEntity arbiter) {
        if (!arbiter.getPersistentData().contains(ARENA_CENTER_KEY)) return null;
        return BlockPos.of(arbiter.getPersistentData().getLong(ARENA_CENTER_KEY));
    }

    // ==================================================================
    // THE TICK — one fight, one attack, always telegraphed
    // ==================================================================

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();

        Set<UUID> live = new HashSet<>();
        for (BossContext ctx : BossManager.getAllContexts()) {
            if (!ctx.getState().isActive()) continue;
            if (!ctx.getProfile().getBossId().getPath().equals("the_arbiter")) continue;
            ServerLevel level = server.getLevel(
                    ResourceKey.create(Registries.DIMENSION, ctx.getDimension()));
            if (level == null
                    || !(level.getEntity(ctx.getBossUuid()) instanceof ArbiterProxyEntity arbiter)) {
                continue;
            }
            BlockPos center = arenaCenterOf(arbiter);
            if (center == null) continue;   // a foreign /summon has no Threshold — no moveset
            live.add(ctx.getBossUuid());
            advanceFight(level, arbiter, ctx, fights.computeIfAbsent(ctx.getBossUuid(), id -> new Fight()), center);
        }
        gcEndedFights(live);
        pruneExpiredInversions(server.overworld().getGameTime());
    }

    private static void advanceFight(ServerLevel level, ArbiterProxyEntity arbiter, BossContext ctx,
                                     Fight fight, BlockPos center) {
        long now = level.getGameTime();

        syncPhase(fight, ctx);

        // The Arbiter is bound to the Threshold (doc 09 §4): it cannot leave the platform. The
        // leash follows the fight's phase — after the Shattering's rim break the platform is the
        // smaller disc, and the Arbiter may never stand on (or be pulled onto) floor that fell.
        leashToArena(arbiter, center, fight.phase);

        if (ctx.getState().isInCombat() && !fight.combatAiReady) {
            CombatAPI.init(ctx.getBossUuid(), ctx.getProfile().getCombatProfile());
            fight.combatAiReady = true;
        }

        if (!ctx.getState().isInCombat()) return;   // motionless for millennia, until engaged

        // Balance Break's answer (§8.2): the stagger. No scheduled attacks while it lasts.
        if (now < fight.staggeredUntilTick) {
            if (now % 5 == 0) showStagger(level, arbiter);
            return;
        }

        if (fight.current != null) {
            advanceAttack(level, arbiter, fight, center, now);
            return;
        }

        if (now < fight.nextAttackTick) return;
        selectAttack(level, arbiter, ctx, fight, center, now);
    }

    /** Adopt the handler's phase observation, with the profile's attackModifier for that phase. */
    private static void syncPhase(Fight fight, BossContext ctx) {
        String name = ctx.getPhase() == null ? null : ctx.getPhase().getPath();
        int phase = ArbiterRules.phaseIndexFor(name);
        if (phase == fight.phase) return;
        fight.phase = phase;
        List<BossProfile.PhaseData> phases = ctx.getProfile().getPhases();
        fight.attackModifier = phase - 1 < phases.size()
                ? phases.get(phase - 1).attackModifier() : 1.0;
    }

    /**
     * "It cannot leave the platform." The proxy's melee AI has a 48-block follow range; the
     * Threshold ends at 20 — or at 14, once the Shattering has broken the rim away (§4.3). A
     * leash past the current rim plus a pull back — the doc's "invisible restraints" (§12.1)
     * made literal, reading the radius from {@link ArbiterRules#arenaRadiusForPhase}.
     */
    private static void leashToArena(ArbiterProxyEntity arbiter, BlockPos center, int phase) {
        int radius = ArbiterRules.arenaRadiusForPhase(phase);
        double dx = arbiter.getX() - (center.getX() + 0.5);
        double dz = arbiter.getZ() - (center.getZ() + 0.5);
        double distSq = dx * dx + dz * dz;
        double escape = radius + 2;
        if (distSq <= escape * escape) return;
        double dist = Math.sqrt(distSq);
        double pull = (radius - 1) / dist;
        arbiter.teleportTo(center.getX() + 0.5 + dx * pull, arbiter.getY(),
                center.getZ() + 0.5 + dz * pull);
    }

    private static void showStagger(ServerLevel level, ArbiterProxyEntity arbiter) {
        level.sendParticles(ParticleTypes.END_ROD,
                arbiter.getX(), arbiter.getY() + 2.0, arbiter.getZ(), 3, 0.6, 0.8, 0.6, 0.02);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                arbiter.getX(), arbiter.getY() + 2.0, arbiter.getZ(), 3, 0.6, 0.8, 0.6, 0.02);
    }

    private static void gcEndedFights(Set<UUID> live) {
        for (UUID id : new ArrayList<>(fights.keySet())) {
            if (live.contains(id)) continue;
            fights.remove(id);
            CombatAPI.shutdown(id);
        }
        if (fights.isEmpty()) {
            // One manifestation at a time means a global clear can only help: no player keeps a
            // reversed gauge (or a stale cooldown) from a fight that no longer exists.
            inversionActiveUntil.clear();
            inversionTelegraphEnd.clear();
        }
    }

    private static void pruneExpiredInversions(long now) {
        inversionActiveUntil.values().removeIf(until -> now >= until);
    }

    // ==================================================================
    // ATTACK SELECTION
    // ==================================================================

    private static void selectAttack(ServerLevel level, ArbiterProxyEntity arbiter, BossContext ctx,
                                     Fight fight, BlockPos center, long now) {
        List<ServerPlayer> arena = arenaPlayers(level, center);
        ServerPlayer target = nearestTo(arbiter, arena);
        if (target == null) {
            fight.nextAttackTick = now + ArbiterRules.attackCooldownTicks(fight.phase);
            return;
        }

        observeTarget(fight, target, ctx.getBossUuid());

        RandomSource random = level.random;

        if (fight.phase >= 3) {
            // The ultimates: Equinox Annihilation first — the channel is the phase's centerpiece.
            if (now >= fight.annihilationReadyTick
                    && random.nextDouble() < ArbiterRules.ANNIHILATION_SELECT_CHANCE) {
                beginAnnihilation(level, fight, center, now);
                return;
            }
            if (inversionMayStartFor(fight, now)
                    && random.nextDouble() < ArbiterRules.INVERSION_SELECT_CHANCE) {
                beginInversion(level, fight, arena, now);
                return;
            }
        }

        // A basic attack from the phase's pool — never the same one twice in a row, when the
        // pool allows a choice.
        List<ArbiterRules.Attack> pool = new ArrayList<>();
        for (ArbiterRules.Attack attack : ArbiterRules.Attack.values()) {
            if (!attack.availableIn(fight.phase)) continue;
            if (attack == ArbiterRules.Attack.EQUINOX_ANNIHILATION
                    || attack == ArbiterRules.Attack.BALANCE_INVERSION) continue;
            pool.add(attack);
        }
        if (pool.size() > 1 && fight.lastAttack != null) pool.remove(fight.lastAttack);
        ArbiterRules.Attack pick = pool.get(random.nextInt(pool.size()));

        ArbiterRules.Element element = pick.lightDarkVariants ? rollElement(fight, random)
                : ArbiterRules.Element.NEUTRAL;
        beginAttack(level, arbiter, fight, center, pick, element, now, random);
    }

    /** The never-twice guard (AD7), read against the live player maps. */
    private static boolean inversionMayStartFor(Fight fight, long now) {
        return ArbiterRules.inversionMayStart(
                !inversionActiveUntil.isEmpty(), !inversionTelegraphEnd.isEmpty(),
                now >= fight.inversionReadyTick);
    }

    /**
     * The §8.2 element roll. Under a committed read the counter element dominates ("Deploys
     * more Dark attacks"); once the player has proven Perfect Balance the Arbiter stops
     * punishing the lean and simply tests ("You understand.").
     */
    private static ArbiterRules.Element rollElement(Fight fight, RandomSource random) {
        if (fight.subtleTesting) {
            return random.nextBoolean() ? ArbiterRules.Element.LIGHT : ArbiterRules.Element.DARK;
        }
        UUID bossId = rememberedBossId(fight);
        if (bossId != null) {    // ConcurrentHashMap rejects null keys — guard before the lookup
            CombatMemory memory = CombatAPI.getMemory(bossId);
            if (memory != null && memory.hasSufficientHistory(ArbiterRules.ADAPT_MIN_SAMPLES)) {
                double holyRatio = memory.getHolyRatio();
                boolean counterRoll = random.nextDouble() < ArbiterRules.ADAPT_COUNTER_BIAS;
                if (holyRatio >= ArbiterRules.LIGHT_HEAVY_HOLY_RATIO && counterRoll) {
                    return ArbiterRules.Element.DARK;
                }
                if (holyRatio <= ArbiterRules.DARK_HEAVY_HOLY_RATIO && counterRoll) {
                    return ArbiterRules.Element.LIGHT;
                }
            }
        }
        return random.nextBoolean() ? ArbiterRules.Element.LIGHT : ArbiterRules.Element.DARK;
    }

    /** The fight key CombatAPI remembers it under — the boss UUID, one encounter per fight. */
    private static UUID rememberedBossId(Fight fight) {
        for (Map.Entry<UUID, Fight> entry : fights.entrySet()) {
            if (entry.getValue() == fight) return entry.getKey();
        }
        return null;
    }

    // ==================================================================
    // ADAPTATION (doc 09 §8) — observation of outcomes, never inputs
    // ==================================================================

    /**
     * Sample the target at each attack selection: feed the state-preference counters the
     * CombatManager reads, watch for the Perfect-Balance streak, and spend the §8.2 lines the
     * moment a read commits.
     */
    private static void observeTarget(Fight fight, ServerPlayer target, UUID bossId) {
        target.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            DualityState state = data.getActiveState();
            if (state == DualityState.HOLY) CombatAPI.recordHolyUsage(bossId);
            else if (state == DualityState.UNHOLY) CombatAPI.recordDarkUsage(bossId);

            if (data.getBalanceZone() == BalanceZone.PERFECT_BALANCE) {
                fight.perfectStreak++;
                if (fight.perfectStreak >= ArbiterRules.PERFECT_BALANCE_STREAK
                        && !fight.spokeUnderstand) {
                    fight.spokeUnderstand = true;
                    fight.subtleTesting = true;     // §8.2 row 3: stop punishing, start testing
                    speak(target, "You understand.");
                }
            } else {
                fight.perfectStreak = 0;
            }

            CombatMemory memory = CombatAPI.getMemory(bossId);
            if (memory == null
                    || !memory.hasSufficientHistory(ArbiterRules.ADAPT_MIN_SAMPLES)) return;
            double holyRatio = memory.getHolyRatio();
            if (!fight.spokeLightHeavy && holyRatio >= ArbiterRules.LIGHT_HEAVY_HOLY_RATIO) {
                fight.spokeLightHeavy = true;
                speak(target, "You hide in the Light.");
            } else if (!fight.spokeDarkHeavy && holyRatio <= ArbiterRules.DARK_HEAVY_HOLY_RATIO) {
                fight.spokeDarkHeavy = true;
                speak(target, "The Darkness will not save you.");
            }
        });
    }

    /** The Arbiter speaks directly — not through the Relic (doc 09 §11.1). */
    private static void speak(ServerPlayer player, String line) {
        player.sendSystemMessage(Component.literal("The Arbiter: \"" + line + "\"")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
    }

    private static void warn(ServerPlayer player, String line) {
        player.displayClientMessage(Component.literal(line)
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    // ==================================================================
    // BEGIN — the telegraph every attack opens with
    // ==================================================================

    private static void beginAttack(ServerLevel level, ArbiterProxyEntity arbiter, Fight fight,
                                    BlockPos center, ArbiterRules.Attack attack,
                                    ArbiterRules.Element element, long now, RandomSource random) {
        fight.current = attack;
        fight.castElement = element;
        fight.lastAttack = attack;
        fight.telegraphEndTick = now + ArbiterRules.telegraphTicks(attack, fight.phase);
        fight.activeEndTick = fight.telegraphEndTick + attack.activeDurationTicks;
        fight.sweepHitAt.clear();
        fight.projectileInFlight = false;
        fight.strikePos = null;
        fight.strikeResolved = false;
        fight.resolved = false;

        switch (attack) {
            case SWEEPING_BEAM -> {
                fight.beamAngle = aimAt(arbiter, nearestTo(arbiter, arenaPlayers(level, center)), random);
                fight.beamSweepDir = random.nextBoolean() ? 1 : -1;
                drawBeamTell(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(), fight.beamAngle,
                        ArbiterRules.SWEEPING_BEAM_LENGTH_BLOCKS, element);
                sound(level, arbiter, SoundEvents.EVOKER_PREPARE_ATTACK, 1.0f, 1.2f);
            }
            case GROUND_SLAM -> {
                drawRing(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                        ArbiterRules.GROUND_SLAM_RADIUS, ParticleTypes.SCULK_SOUL);
                sound(level, arbiter, SoundEvents.WARDEN_AGITATED, 1.0f, 1.0f);
            }
            case SLOW_PROJECTILE -> {
                for (int i = 0; i < 12; i++) {
                    level.sendParticles(elementParticle(element),
                            arbiter.getX(), arbiter.getY() + 1.5, arbiter.getZ(),
                            1, 1.2, 0.8, 1.2, 0.0);
                }
                sound(level, arbiter, SoundEvents.BLAZE_SHOOT, 0.8f, 0.6f);
            }
            case LIGHT_DARK_BEAM -> {
                fight.beamAngle = random.nextDouble() * Math.PI * 2;
                fight.beamSweepDir = random.nextBoolean() ? 1 : -1;
                drawSplitBeamTell(level, center, fight.beamAngle);
                sound(level, arbiter, SoundEvents.BEACON_AMBIENT, 1.4f, 0.8f);
            }
            case TELEPORT_STRIKE -> {
                arbiter.setInvisible(true);    // the vanish
                for (int i = 0; i < 16; i++) {
                    level.sendParticles(ParticleTypes.PORTAL,
                            arbiter.getX(), arbiter.getY() + 1.5, arbiter.getZ(),
                            1, 0.8, 1.2, 0.8, 0.4);
                }
                sound(level, arbiter, SoundEvents.PORTAL_AMBIENT, 1.0f, 1.6f);
            }
            case CORRUPTION_PULSE -> {
                drawRing(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                        ArbiterRules.CORRUPTION_PULSE_RADIUS, ParticleTypes.SCULK_SOUL);
                sound(level, arbiter, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 1.0f);
            }
            default -> { /* the ultimates carry their own begin methods */ }
        }
    }

    /** §6.3's centerpiece: the channel, the marked safe zone, the blast that fills the rest. */
    private static void beginAnnihilation(ServerLevel level, Fight fight, BlockPos center, long now) {
        fight.current = ArbiterRules.Attack.EQUINOX_ANNIHILATION;
        fight.castElement = ArbiterRules.Element.NEUTRAL;
        fight.lastAttack = ArbiterRules.Attack.EQUINOX_ANNIHILATION;
        fight.telegraphEndTick = now + DualityConfig.arbiterAnnihilationChannelTicks.get();
        fight.activeEndTick = fight.telegraphEndTick + 1;
        fight.sweepHitAt.clear();
        fight.resolved = false;
        fight.annihilationReadyTick = fight.telegraphEndTick
                + DualityConfig.arbiterAnnihilationCooldownTicks.get();

        soundAt(level, center, SoundEvents.WARDEN_SONIC_CHARGE, 2.0f, 1.0f);
        for (ServerPlayer player : arenaPlayers(level, center)) {
            warn(player, "Light and Darkness gather — reach the Anchor's glow.");
        }
    }

    /** §6.3's debuff: the distinct tell first, the reversal only after it has been seen. */
    private static void beginInversion(ServerLevel level, Fight fight, List<ServerPlayer> arena,
                                       long now) {
        fight.current = ArbiterRules.Attack.BALANCE_INVERSION;
        fight.castElement = ArbiterRules.Element.NEUTRAL;
        fight.lastAttack = ArbiterRules.Attack.BALANCE_INVERSION;
        fight.telegraphEndTick = now + DualityConfig.arbiterInversionTelegraphTicks.get();
        fight.activeEndTick = fight.telegraphEndTick + 1;
        fight.sweepHitAt.clear();
        fight.resolved = false;

        for (ServerPlayer player : arena) {
            inversionTelegraphEnd.put(player.getUUID(), fight.telegraphEndTick);
            drawRing(level, player.getX(), player.getY(), player.getZ(), 1.5, ParticleTypes.PORTAL);
            warn(player, "The Arbiter reaches for your gauge…");
        }
        soundAt(level, BlockPos.containing(arena.get(0).getX(), arena.get(0).getY(), arena.get(0).getZ()),
                SoundEvents.ELDER_GUARDIAN_CURSE, 1.5f, 1.0f);
    }

    // ==================================================================
    // ADVANCE — telegraph ticks, then the active window
    // ==================================================================

    private static void advanceAttack(ServerLevel level, ArbiterProxyEntity arbiter, Fight fight,
                                      BlockPos center, long now) {
        ArbiterRules.Attack attack = fight.current;

        if (now < fight.telegraphEndTick) {
            showTelegraph(level, arbiter, fight, center, now);
            return;
        }

        List<ServerPlayer> arena = arenaPlayers(level, center);

        switch (attack) {
            case SWEEPING_BEAM -> advanceSweepingBeam(level, arbiter, fight, arena, now);
            case GROUND_SLAM -> resolveOnce(fight, () -> resolveGroundSlam(level, arbiter, fight, arena));
            case SLOW_PROJECTILE -> advanceProjectile(level, arbiter, fight, arena, now);
            case LIGHT_DARK_BEAM -> advanceArenaBeam(level, arbiter, fight, center, arena, now);
            case TELEPORT_STRIKE -> advanceTeleportStrike(level, arbiter, fight, arena, now);
            case CORRUPTION_PULSE -> resolveOnce(fight, () -> resolveCorruptionPulse(level, arbiter, fight, arena));
            case EQUINOX_ANNIHILATION -> resolveOnce(fight, () -> resolveAnnihilation(level, fight, center, arena));
            case BALANCE_INVERSION -> resolveOnce(fight, () -> resolveInversion(level, fight, arena, now));
        }

        if (now >= fight.activeEndTick) {
            endAttack(level, fight, arbiter, center, now);
        }
    }

    /**
     * The instant attacks have a one-tick active window, but the window's closing tick also
     * passes through this switch — run the resolve exactly once or the blast lands twice.
     */
    private static void resolveOnce(Fight fight, Runnable resolve) {
        if (fight.resolved) return;
        fight.resolved = true;
        resolve.run();
    }

    /** The standing tells during the telegraph window — what the player reads to counter. */
    private static void showTelegraph(ServerLevel level, ArbiterProxyEntity arbiter, Fight fight,
                                      BlockPos center, long now) {
        if (now % 4 != 0) return;
        switch (fight.current) {
            case SWEEPING_BEAM -> drawBeamTell(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                    fight.beamAngle, ArbiterRules.SWEEPING_BEAM_LENGTH_BLOCKS, fight.castElement);
            case GROUND_SLAM -> drawRing(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                    ArbiterRules.GROUND_SLAM_RADIUS, ParticleTypes.SCULK_SOUL);
            case SLOW_PROJECTILE -> level.sendParticles(elementParticle(fight.castElement),
                    arbiter.getX(), arbiter.getY() + 1.5, arbiter.getZ(), 6, 0.9, 0.6, 0.9, 0.0);
            case LIGHT_DARK_BEAM -> drawSplitBeamTell(level, center, fight.beamAngle);
            case TELEPORT_STRIKE -> level.sendParticles(ParticleTypes.PORTAL,
                    arbiter.getX(), arbiter.getY() + 1.5, arbiter.getZ(), 4, 0.5, 1.0, 0.5, 0.2);
            case CORRUPTION_PULSE -> drawRing(level, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                    ArbiterRules.CORRUPTION_PULSE_RADIUS, ParticleTypes.SCULK_SOUL);
            case EQUINOX_ANNIHILATION -> {
                // The channel: the Anchor blazes, its glow ring marks the only shelter.
                level.sendParticles(ParticleTypes.END_ROD,
                        center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                        4, 0.3, 2.5, 0.3, 0.0);
                drawRing(level, center.getX() + 0.5, center.getY(), center.getZ() + 0.5,
                        ArbiterRules.ANNIHILATION_SAFE_RADIUS, ParticleTypes.END_ROD);
            }
            case BALANCE_INVERSION -> {
                for (ServerPlayer player : arenaPlayers(level, center)) {
                    if (!inversionTelegraphEnd.containsKey(player.getUUID())) continue;
                    drawRing(level, player.getX(), player.getY(), player.getZ(), 1.5, ParticleTypes.PORTAL);
                }
            }
        }
    }

    // ----- SWEEPING_BEAM: a lazy arc from the Arbiter's hand, aimed where you stood -----

    private static void advanceSweepingBeam(ServerLevel level, ArbiterProxyEntity arbiter,
                                            Fight fight, List<ServerPlayer> arena, long now) {
        fight.beamAngle += ArbiterRules.SWEEPING_BEAM_RAD_PER_TICK * fight.beamSweepDir;
        double cos = Math.cos(fight.beamAngle), sin = Math.sin(fight.beamAngle);

        if (now % 2 == 0) {
            for (double d = 2; d <= ArbiterRules.SWEEPING_BEAM_LENGTH_BLOCKS; d += 2) {
                level.sendParticles(elementParticle(fight.castElement),
                        arbiter.getX() + cos * d, arbiter.getY() + 1.2, arbiter.getZ() + sin * d,
                        1, 0.05, 0.1, 0.05, 0.0);
            }
        }

        for (ServerPlayer player : arena) {
            double dx = player.getX() - arbiter.getX();
            double dz = player.getZ() - arbiter.getZ();
            double along = dx * cos + dz * sin;
            if (along < 0 || along > ArbiterRules.SWEEPING_BEAM_LENGTH_BLOCKS) continue;
            if (!ArbiterRules.beamHits(player.getX(), player.getZ(), arbiter.getX(), arbiter.getZ(),
                    fight.beamAngle, ArbiterRules.BEAM_WIDTH_BLOCKS)) continue;
            if (!rehitAllowed(fight, player, now)) continue;
            fight.sweepHitAt.put(player.getUUID(), now);
            strike(level, arbiter, player, fight.current, fight.castElement, fight.attackModifier);
        }
    }

    // ----- GROUND_SLAM: the ring closes, the platform answers -----

    private static void resolveGroundSlam(ServerLevel level, ArbiterProxyEntity arbiter,
                                          Fight fight, List<ServerPlayer> arena) {
        sound(level, arbiter, SoundEvents.WARDEN_ATTACK_IMPACT, 1.6f, 0.9f);
        level.sendParticles(ParticleTypes.EXPLOSION,
                arbiter.getX(), arbiter.getY() + 0.4, arbiter.getZ(), 3, 1.5, 0.3, 1.5, 0.0);
        double radiusSq = ArbiterRules.GROUND_SLAM_RADIUS * ArbiterRules.GROUND_SLAM_RADIUS;
        for (ServerPlayer player : arena) {
            double dx = player.getX() - arbiter.getX();
            double dz = player.getZ() - arbiter.getZ();
            if (dx * dx + dz * dz > radiusSq) continue;
            strike(level, arbiter, player, fight.current, ArbiterRules.Element.NEUTRAL,
                    fight.attackModifier);
            double dist = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            player.knockback(ArbiterRules.GROUND_SLAM_KNOCKBACK, -dx / dist, -dz / dist);
        }
    }

    // ----- SLOW_PROJECTILE: a marker that flies straight; strafe it -----

    private static void advanceProjectile(ServerLevel level, ArbiterProxyEntity arbiter, Fight fight,
                                          List<ServerPlayer> arena, long now) {
        if (!fight.projectileInFlight) {
            ServerPlayer target = nearestTo(arbiter, arena);
            if (target == null) {
                fight.activeEndTick = now;   // nobody to aim at — the marker never leaves
                return;
            }
            fight.projectileX = arbiter.getX();
            fight.projectileY = arbiter.getY() + 1.4;
            fight.projectileZ = arbiter.getZ();
            double dx = target.getX() - fight.projectileX;
            double dy = (target.getY() + 1.0) - fight.projectileY;
            double dz = target.getZ() - fight.projectileZ;
            double dist = Math.max(0.01, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double speed = ArbiterRules.SLOW_PROJECTILE_BLOCKS_PER_TICK;
            fight.projectileDx = dx / dist * speed;
            fight.projectileDy = dy / dist * speed;
            fight.projectileDz = dz / dist * speed;
            fight.projectileInFlight = true;
            sound(level, arbiter, SoundEvents.BLAZE_SHOOT, 1.0f, 1.4f);
        }

        fight.projectileX += fight.projectileDx;
        fight.projectileY += fight.projectileDy;
        fight.projectileZ += fight.projectileDz;

        level.sendParticles(elementParticle(fight.castElement),
                fight.projectileX, fight.projectileY, fight.projectileZ,
                2, 0.05, 0.05, 0.05, 0.0);

        double hitSq = ArbiterRules.SLOW_PROJECTILE_HIT_RADIUS * ArbiterRules.SLOW_PROJECTILE_HIT_RADIUS;
        for (ServerPlayer player : arena) {
            double dx = player.getX() - fight.projectileX;
            double dy = (player.getY() + 1.0) - fight.projectileY;
            double dz = player.getZ() - fight.projectileZ;
            if (dx * dx + dy * dy + dz * dz > hitSq) continue;
            strike(level, arbiter, player, fight.current, fight.castElement, fight.attackModifier);
            fight.activeEndTick = now;   // the marker dies with its target
            return;
        }
    }

    // ----- LIGHT_DARK_BEAM: the arena-wide rotation about the Anchor -----

    private static void advanceArenaBeam(ServerLevel level, ArbiterProxyEntity arbiter, Fight fight,
                                         BlockPos center, List<ServerPlayer> arena, long now) {
        fight.beamAngle += ArbiterRules.ARENA_BEAM_RAD_PER_TICK * fight.beamSweepDir;
        double cx = center.getX() + 0.5, cz = center.getZ() + 0.5;
        double cos = Math.cos(fight.beamAngle), sin = Math.sin(fight.beamAngle);

        if (now % 2 == 0) {
            // The beam is both elements at once: Light one way from the Anchor, Dark the other.
            for (double d = 2; d <= ArbiterRules.ARENA_RADIUS_BLOCKS; d += 2) {
                level.sendParticles(ParticleTypes.END_ROD,
                        cx + cos * d, center.getY() + 1.0, cz + sin * d, 1, 0.05, 0.1, 0.05, 0.0);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        cx - cos * d, center.getY() + 1.0, cz - sin * d, 1, 0.05, 0.1, 0.05, 0.0);
            }
        }

        for (ServerPlayer player : arena) {
            if (!ArbiterRules.beamHits(player.getX(), player.getZ(), cx, cz,
                    fight.beamAngle, ArbiterRules.BEAM_WIDTH_BLOCKS)) continue;
            if (!rehitAllowed(fight, player, now)) continue;
            fight.sweepHitAt.put(player.getUUID(), now);
            // Which half of the split beam is the player standing in? That half's element hits.
            double along = (player.getX() - cx) * cos + (player.getZ() - cz) * sin;
            ArbiterRules.Element half = along >= 0
                    ? ArbiterRules.Element.LIGHT : ArbiterRules.Element.DARK;
            strike(level, arbiter, player, fight.current, half, fight.attackModifier);
        }
    }

    // ----- TELEPORT_STRIKE: vanish, reappear, wind up the marked circle -----

    private static void advanceTeleportStrike(ServerLevel level, ArbiterProxyEntity arbiter,
                                              Fight fight, List<ServerPlayer> arena, long now) {
        if (fight.strikePos == null) {
            ServerPlayer target = nearestTo(arbiter, arena);
            if (target == null) {
                arbiter.setInvisible(false);
                fight.activeEndTick = now;
                return;
            }
            double dx = arbiter.getX() - target.getX();
            double dz = arbiter.getZ() - target.getZ();
            double dist = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            double scale = ArbiterRules.TELEPORT_STRIKE_OFFSET / dist;
            // Reappear beside the target, inside the arena's pull of gravity.
            double px = target.getX() + dx * scale;
            double pz = target.getZ() + dz * scale;
            arbiter.teleportTo(px, target.getY(), pz);
            arbiter.setInvisible(false);
            fight.strikePos = BlockPos.containing(px, target.getY(), pz);
            soundAt(level, fight.strikePos, SoundEvents.PORTAL_TRAVEL, 1.2f, 1.8f);
            level.sendParticles(ParticleTypes.PORTAL, px, target.getY() + 1.2, pz,
                    24, 0.8, 1.2, 0.8, 0.5);
        }

        // The windup: the circle where the strike will land, drawn until it does.
        if (now % 3 == 0 && !fight.strikeResolved) {
            drawRing(level, fight.strikePos.getX() + 0.5, fight.strikePos.getY(),
                    fight.strikePos.getZ() + 0.5, ArbiterRules.TELEPORT_STRIKE_RADIUS, ParticleTypes.CRIT);
        }

        long windupEnd = fight.telegraphEndTick + ArbiterRules.TELEPORT_STRIKE_WINDUP_TICKS;
        if (!fight.strikeResolved && now >= windupEnd) {
            fight.strikeResolved = true;
            soundAt(level, fight.strikePos, SoundEvents.WARDEN_SONIC_BOOM, 1.4f, 1.2f);
            double radiusSq = ArbiterRules.TELEPORT_STRIKE_RADIUS * ArbiterRules.TELEPORT_STRIKE_RADIUS;
            for (ServerPlayer player : arena) {
                double dx = player.getX() - (fight.strikePos.getX() + 0.5);
                double dz = player.getZ() - (fight.strikePos.getZ() + 0.5);
                if (dx * dx + dz * dz > radiusSq) continue;
                strike(level, arbiter, player, fight.current, ArbiterRules.Element.NEUTRAL,
                        fight.attackModifier);
            }
        }
    }

    // ----- CORRUPTION_PULSE: the ring that corrupts (§7.3) -----

    private static void resolveCorruptionPulse(ServerLevel level, ArbiterProxyEntity arbiter,
                                               Fight fight, List<ServerPlayer> arena) {
        sound(level, arbiter, SoundEvents.WARDEN_ROAR, 1.2f, 1.4f);
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                arbiter.getX(), arbiter.getY() + 1.0, arbiter.getZ(), 40, 4.0, 1.0, 4.0, 0.05);
        double radiusSq = ArbiterRules.CORRUPTION_PULSE_RADIUS * ArbiterRules.CORRUPTION_PULSE_RADIUS;
        for (ServerPlayer player : arena) {
            double dx = player.getX() - arbiter.getX();
            double dz = player.getZ() - arbiter.getZ();
            if (dx * dx + dz * dz > radiusSq) continue;
            strike(level, arbiter, player, fight.current, ArbiterRules.Element.NEUTRAL,
                    fight.attackModifier);
            player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.addSoulCorruption(ArbiterRules.CORRUPTION_PULSE_AMOUNT);
                ModNetwork.syncState(player, data);
            });
        }
    }

    // ----- EQUINOX_ANNIHILATION: the channel ends, the blast fills everything but the glow -----

    private static void resolveAnnihilation(ServerLevel level, Fight fight, BlockPos center,
                                            List<ServerPlayer> arena) {
        double cx = center.getX() + 0.5, cz = center.getZ() + 0.5;
        soundAt(level, center, SoundEvents.WARDEN_SONIC_BOOM, 2.5f, 0.8f);
        soundAt(level, center, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.6f);
        for (double r = ArbiterRules.ANNIHILATION_SAFE_RADIUS;
             r <= ArbiterRules.ARENA_RADIUS_BLOCKS; r += 3) {
            drawRing(level, cx, center.getY(), cz, r, ParticleTypes.EXPLOSION);
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                cx, center.getY() + 1.0, cz, 6, 8.0, 1.0, 8.0, 0.0);

        // The proxy entity is resolved through the fight's owning arbiter; the blast's only
        // source of damage is proximity — inside the glow is shelter, outside is the blast.
        double safeSq = ArbiterRules.ANNIHILATION_SAFE_RADIUS * ArbiterRules.ANNIHILATION_SAFE_RADIUS;
        for (ServerPlayer player : arena) {
            double dx = player.getX() - cx;
            double dz = player.getZ() - cz;
            if (dx * dx + dz * dz <= safeSq) {
                warn(player, "The Anchor's glow holds.");
                level.sendParticles(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.5, 0.8, 0.5, 0.0);
                continue;
            }
            strike(level, fightArbiter(level, fight), player, ArbiterRules.Attack.EQUINOX_ANNIHILATION,
                    ArbiterRules.Element.NEUTRAL, fight.attackModifier);
        }
    }

    // ----- BALANCE_INVERSION: the tell lands, the gauge reverses -----

    private static void resolveInversion(ServerLevel level, Fight fight, List<ServerPlayer> arena,
                                         long now) {
        long duration = DualityConfig.arbiterInversionMaxTicks.get();
        fight.inversionReadyTick = now + DualityConfig.arbiterInversionCooldownTicks.get();
        for (ServerPlayer player : arena) {
            if (inversionTelegraphEnd.remove(player.getUUID()) == null) continue;
            inversionActiveUntil.put(player.getUUID(), now + duration);
            warn(player, "The gauge inverts — Holy drifts toward Dark.");
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
    }

    /** The Arbiter entity behind a fight, for damage attribution — the tick loop's own lookup. */
    private static ArbiterProxyEntity fightArbiter(ServerLevel level, Fight fight) {
        UUID bossId = rememberedBossId(fight);
        return bossId != null && level.getEntity(bossId) instanceof ArbiterProxyEntity arbiter
                ? arbiter : null;
    }

    private static void endAttack(ServerLevel level, Fight fight, ArbiterProxyEntity arbiter,
                                  BlockPos center, long now) {
        fight.current = null;
        ServerPlayer target = nearestTo(arbiter, arenaPlayers(level, center));
        // §8.2's Overload row, made mechanical: an Overloaded target is pressed harder — the
        // next attack comes sooner, not bigger.
        double pace = target != null && isOverloaded(target)
                ? ArbiterRules.OVERLOAD_HASTE_MULTIPLIER : 1.0;
        fight.nextAttackTick = now + Math.round(ArbiterRules.attackCooldownTicks(fight.phase) * pace);
    }

    // ==================================================================
    // THE FAIRNESS ARITHMETIC'S SHARED PIECES
    // ==================================================================

    private static void strike(ServerLevel level, ArbiterProxyEntity arbiter, ServerPlayer player,
                               ArbiterRules.Attack attack, ArbiterRules.Element castElement,
                               double attackModifier) {
        ArbiterRules.PlayerLean lean = leanOf(player);
        boolean overloaded = isOverloaded(player);
        double damage = ArbiterRules.damageFor(attack, attackModifier, castElement, lean, overloaded);
        if (arbiter != null) {
            player.hurt(level.damageSources().indirectMagic(arbiter, arbiter), (float) damage);
            CombatAPI.recordDamageTaken(arbiter.getUUID(), damage);
        }
    }

    private static boolean rehitAllowed(Fight fight, ServerPlayer player, long now) {
        Long lastHit = fight.sweepHitAt.get(player.getUUID());
        return lastHit == null || now - lastHit >= ArbiterRules.SWEEP_REHIT_COOLDOWN_TICKS;
    }

    private static ArbiterRules.PlayerLean leanOf(ServerPlayer player) {
        return player.getCapability(DualityCapability.PLAYER_DUALITY_DATA)
                .map(data -> data.getActiveState() == DualityState.HOLY ? ArbiterRules.PlayerLean.HOLY
                        : data.getActiveState() == DualityState.UNHOLY ? ArbiterRules.PlayerLean.UNHOLY
                        : ArbiterRules.PlayerLean.NONE)
                .orElse(ArbiterRules.PlayerLean.NONE);
    }

    private static boolean isOverloaded(ServerPlayer player) {
        return player.getCapability(DualityCapability.PLAYER_DUALITY_DATA)
                .map(data -> {
                    BalanceZone zone = data.getBalanceZone();
                    return zone == BalanceZone.LIGHT_OVERLOAD || zone == BalanceZone.DARK_OVERLOAD;
                })
                .orElse(false);
    }

    /** Players standing in the Threshold and actually in the fight — no spectators, no creative. */
    private static List<ServerPlayer> arenaPlayers(ServerLevel level, BlockPos center) {
        List<ServerPlayer> in = new ArrayList<>();
        double reach = ArbiterRules.ARENA_RADIUS_BLOCKS + 1;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.isCreative() || !player.isAlive()) continue;
            double dx = player.getX() - (center.getX() + 0.5);
            double dz = player.getZ() - (center.getZ() + 0.5);
            if (dx * dx + dz * dz <= reach * reach) in.add(player);
        }
        return in;
    }

    private static ServerPlayer nearestTo(ArbiterProxyEntity arbiter, List<ServerPlayer> players) {
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer player : players) {
            double d = player.distanceToSqr(arbiter);
            if (d < best) {
                best = d;
                nearest = player;
            }
        }
        return nearest;
    }

    private static double aimAt(ArbiterProxyEntity arbiter, ServerPlayer target, RandomSource random) {
        if (target == null) return random.nextDouble() * Math.PI * 2;
        return Math.atan2(target.getZ() - arbiter.getZ(), target.getX() - arbiter.getX());
    }

    // ----- FX helpers: the visual language of the tells (§12.1) -----

    private static net.minecraft.core.particles.SimpleParticleType elementParticle(
            ArbiterRules.Element element) {
        return element == ArbiterRules.Element.LIGHT ? ParticleTypes.END_ROD
                : ParticleTypes.SOUL_FIRE_FLAME;
    }

    /** A straight tell-line from a pivot along an angle — the beam's promise of where it will be. */
    private static void drawBeamTell(ServerLevel level, double px, double y, double pz, double angle,
                                     double length, ArbiterRules.Element element) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        for (double d = 2; d <= length; d += 2) {
            level.sendParticles(elementParticle(element),
                    px + cos * d, y + 1.2, pz + sin * d, 1, 0.05, 0.1, 0.05, 0.0);
        }
    }

    /** The split tell: Light one ray from the Anchor, Dark the opposite ray. */
    private static void drawSplitBeamTell(ServerLevel level, BlockPos center, double angle) {
        double cx = center.getX() + 0.5, cz = center.getZ() + 0.5;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        for (double d = 2; d <= ArbiterRules.ARENA_RADIUS_BLOCKS; d += 2) {
            level.sendParticles(ParticleTypes.END_ROD,
                    cx + cos * d, center.getY() + 1.0, cz + sin * d, 1, 0.05, 0.1, 0.05, 0.0);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    cx - cos * d, center.getY() + 1.0, cz - sin * d, 1, 0.05, 0.1, 0.05, 0.0);
        }
    }

    private static void drawRing(ServerLevel level, double cx, double y, double cz, double radius,
                                 net.minecraft.core.particles.SimpleParticleType particle) {
        int points = Math.max(8, (int) (radius * 6));
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            level.sendParticles(particle,
                    cx + Math.cos(a) * radius, y + 1.0, cz + Math.sin(a) * radius, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private static void sound(ServerLevel level, ArbiterProxyEntity arbiter,
                              net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, arbiter.getX(), arbiter.getY(), arbiter.getZ(),
                sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static void soundAt(ServerLevel level, BlockPos pos,
                                net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                sound, SoundSource.HOSTILE, volume, pitch);
    }

    // ==================================================================
    // THE RELIC'S OWN EVENTS — the engine listens, never polls inputs
    // ==================================================================

    /**
     * D7: a perfect parry ends the Balance Inversion early. The parry is the system's reward
     * for composure under a lying gauge — the read of the reversal's tempo is exactly the read
     * a parry is.
     */
    @SubscribeEvent
    public static void onPerfectParry(CombatFeelEvents.PerfectParryTriggered event) {
        if (!(event.getContext().getPlayer() instanceof ServerPlayer player)) return;
        endInversion(player.serverLevel(), player, "parried");
    }

    /** D7's other half: a state switch ends the inversion. §7.2's defensive verb doubles as the out. */
    @SubscribeEvent
    public static void onStateSwitched(BalanceStateEvents.StateSwitched event) {
        ServerPlayer player = event.getPlayer();
        endInversion(player.serverLevel(), player, "switched");

        // §8.1 observation: state preference — the switch lands on the new state, record that.
        Fight fight = fightFor(player);
        if (fight == null) return;
        UUID bossId = rememberedBossId(fight);
        if (bossId == null) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (data.getActiveState() == DualityState.HOLY) CombatAPI.recordHolyUsage(bossId);
            else if (data.getActiveState() == DualityState.UNHOLY) CombatAPI.recordDarkUsage(bossId);
        });
    }

    private static void endInversion(ServerLevel level, ServerPlayer player, String how) {
        Long until = inversionActiveUntil.remove(player.getUUID());
        inversionTelegraphEnd.remove(player.getUUID());
        if (until == null || level.getGameTime() >= until) return;
        warn(player, "The inversion breaks.");
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.5f, 1.4f);
        Duality.LOGGER.debug("ArbiterAttackEngine: inversion ended by {} for {}", how, player.getName().getString());
    }

    /** §8.2's Overload row: the Arbiter acknowledges, and the pacing (read live) presses. */
    @SubscribeEvent
    public static void onOverload(BalanceStateEvents.Overload event) {
        Fight fight = fightFor(event.getPlayer());
        if (fight == null || fight.spokeOverload) return;
        fight.spokeOverload = true;
        speak(event.getPlayer(), "You are breaking.");
    }

    /**
     * §8.2's Balance Break row, and §7.1's "key to victory": the Arbiter staggers — the current
     * attack stops (a channeling Annihilation included; interrupting the ultimate with a Break
     * is the payoff the doc promises) — and takes 1.5× damage for the window, applied in
     * {@link #onLivingHurt}.
     */
    @SubscribeEvent
    public static void onBalanceBreak(BalanceStateEvents.BalanceBreak event) {
        ServerPlayer player = event.getPlayer();
        Fight fight = fightFor(player);
        if (fight == null) return;
        long now = player.level().getGameTime();
        fight.staggeredUntilTick = now + ArbiterRules.BREAK_STAGGER_TICKS;
        cancelCurrentAttack(player.serverLevel(), fight, now);
        if (!fight.spokeBreak) {
            fight.spokeBreak = true;
            speak(player, "So... you can do it too.");
            // And the Relic witnesses the same moment (doc 09 §9.1): the two voices are the
            // point — the Arbiter's recognition, then the Relic's. Scripted beat, once per fight.
            VoiceManager.request(player, Trigger.ARBITER_BREAK);
        }
    }

    /** §8.1 observation: Equinox Slash usage — the most reliable phase-ender gets counted. */
    @SubscribeEvent
    public static void onEquinoxSlash(BalanceStateEvents.EquinoxSlash event) {
        Fight fight = fightFor(event.getPlayer());
        if (fight != null) fight.equinoxUses++;
    }

    private static void cancelCurrentAttack(ServerLevel level, Fight fight, long now) {
        if (fight.current == ArbiterRules.Attack.EQUINOX_ANNIHILATION) {
            fight.annihilationReadyTick = now + DualityConfig.arbiterAnnihilationCooldownTicks.get();
        }
        if (fight.current == ArbiterRules.Attack.TELEPORT_STRIKE) {
            UUID bossId = rememberedBossId(fight);
            if (bossId != null && level.getEntity(bossId) instanceof ArbiterProxyEntity arbiter) {
                arbiter.setInvisible(false);   // never leave the Arbiter lost mid-vanish
            }
        }
        fight.current = null;
        fight.nextAttackTick = Math.max(fight.nextAttackTick, now + ArbiterRules.BREAK_STAGGER_TICKS);
    }

    /**
     * The live fight for a player — the one Arbiter, when the player is where it is. The gate
     * permits a single manifestation at a time, so the dimension check in
     * {@link #activeArenaCenter} plus the single-entry map is the whole disambiguation.
     */
    private static Fight fightFor(ServerPlayer player) {
        if (activeArenaCenter(player.serverLevel()) == null) return null;
        for (Fight fight : fights.values()) return fight;   // one fight, already confirmed live
        return null;
    }

    // ==================================================================
    // DAMAGE INTERCEPTS — the two directions an Arbiter hit can flow
    // ==================================================================

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide) return;

        // The Arbiter's melee touch into a player: the Overload penalty applies (§7.1 — every
        // attack punishes Overload). The touch itself is neutral: state matching (§7.2) belongs
        // to the telegraphed variants, whose multiplier the engine applies before the hurt.
        if (event.getEntity() instanceof ServerPlayer player
                && event.getSource().getDirectEntity() instanceof ArbiterProxyEntity arbiter
                && "mob".equals(event.getSource().getMsgId())) {
            Fight fight = fights.get(arbiter.getUUID());
            if (fight != null && isOverloaded(player)) {
                event.setAmount(event.getAmount()
                        * (float) ArbiterRules.OVERLOAD_INCOMING_MULTIPLIER);
            }
            if (fight != null) {
                CombatAPI.recordDamageTaken(arbiter.getUUID(), event.getAmount());
            }
            return;
        }

        // A player's hit into the Arbiter: the Break vulnerability window (§7.1) and the §8.1
        // observation feed.
        if (event.getEntity() instanceof ArbiterProxyEntity arbiter
                && event.getSource().getEntity() instanceof ServerPlayer attacker
                && fights.containsKey(arbiter.getUUID())) {
            attacker.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (data.isBalanceBreakActive()) {
                    event.setAmount(event.getAmount()
                            * DualityConfig.arbiterBreakVulnerability.get().floatValue());
                }
            });
            CombatAPI.recordDamageDealt(arbiter.getUUID(), event.getAmount());
            if ("player".equals(event.getSource().getMsgId())) {
                CombatAPI.recordMeleeAttack(arbiter.getUUID());
            }
        }
    }
}
