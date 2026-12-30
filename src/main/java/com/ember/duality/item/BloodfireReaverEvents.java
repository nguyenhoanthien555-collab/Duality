package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Bloodfire Reaver: the attack-speed modifier, the Phantom Hit schedule, and the delivery.
 *
 * <p>This class exists for the same reason the Abyssal Cleaver's does -- the weapon can create state and
 * nothing on the weapon can take it away again -- plus one more that is specific to this weapon. A Phantom
 * Hit has to land three ticks after the swing that paid for it, and {@code hurtEnemy} returns long before
 * then. Something has to be holding the clock, and the delivery has to happen outside the damage event that
 * scheduled it. That separation is not an implementation detail; it is the reason the recursion audit in
 * {@link BloodfireReaverItem} closes.
 *
 * <p>It is also where kill momentum is paid, for a third reason: a kill is something that happens to the
 * target, and {@code hurtEnemy} is only ever told about a swing. See {@link #onDeath}.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class BloodfireReaverEvents {

    /** How often the attack-speed modifier is reconciled, in ticks. */
    private static final int RECONCILE_INTERVAL = 5;

    private static final UUID SPEED_ID = UUID.fromString("df3a71c8-6b25-4e09-a4d1-90e7c3b58f26");
    private static final String SPEED_NAME = "Bloodfire seething";

    /** Sub-tags of the pending slot: the target's network id, and the game time the hit is due. */
    private static final String PENDING_TARGET = "id";
    private static final String PENDING_AT = "at";

    /**
     * Source id for the Phantom Hit's element application.
     *
     * <p>One stable id, so the affliction system attributes every phantom to the same source and its own
     * per-source handling is what bounds reaction spam. A fresh id per hit would have looked to that system
     * like an unbounded number of different attackers.
     */
    private static final ResourceLocation PHANTOM_ABILITY =
            new ResourceLocation(Duality.MOD_ID, "bloodfire_phantom");

    /**
     * Per-corpse flag marking a death that has already paid this weapon's momentum.
     *
     * <p>On the victim rather than on the wielder, because the thing being spent is the death. A stamp on the
     * player would rate-limit kills instead of de-duplicating one kill, and would let two wielders each bank
     * the same corpse. Written before the grant, so a hook firing twice inside one death finds it set the
     * second time.
     */
    public static final String KEY_CREDITED = "duality_bloodfire_credited";

    private BloodfireReaverEvents() {
    }

    /** The Reaver this player is holding, or empty. Main hand wins and the search stops there. */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof BloodfireReaverItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Seething stacks {@code player} currently holds, after expiry. */
    public static int seething(Player player) {
        return WeaponStacks.stacks(player, BloodfireReaverItem.KEY_SEETHING, player.getUUID(),
                player.level().getGameTime());
    }

    /** Phantom stacks {@code player} currently holds, after expiry. */
    public static int phantom(Player player) {
        return WeaponStacks.stacks(player, BloodfireReaverItem.KEY_PHANTOM, player.getUUID(),
                player.level().getGameTime());
    }

    // ------------------------------------------------------------------
    // Seething
    // ------------------------------------------------------------------

    /**
     * Bring the attack-speed modifier in line with {@code stacks}.
     *
     * <p>One modifier, amount {@code 0.08 x stacks}, {@code MULTIPLY_TOTAL}. Both of those choices are load
     * bearing and both are argued in {@link BloodfireReaverItem}'s javadoc: four separate modifiers would
     * compound to +36% against a tooltip that says +32%, and {@code MULTIPLY_BASE} would take its percentage
     * from the attribute's 4.0 base rather than the wielder's actual 1.5 swings a second, turning +8% into
     * +21%.
     */
    static void reconcileSpeed(Player player, int stacks) {
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed == null) return;

        // v3.0.0: Ramp cleanly from 1.7 to 2.2 atk/s in 3 stacks.
        double desired = BloodfireReaverItem.v3AttackSpeedBonus(stacks);
        AttributeModifier existing = speed.getModifier(SPEED_ID);

        if (desired <= 0.0) {
            if (existing != null) speed.removeModifier(SPEED_ID);
            return;
        }
        if (existing != null) {
            if (Double.compare(existing.getAmount(), desired) == 0) return;
            speed.removeModifier(SPEED_ID);
        }
        speed.addTransientModifier(new AttributeModifier(
                SPEED_ID, SPEED_NAME, desired, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** True while Crimson Overdrive lifesteal (15%) is active on {@code player}. */
    public static boolean isOverdriveActive(Player player) {
        long until = player.getPersistentData().getLong(BloodfireReaverItem.KEY_OVERDRIVE_UNTIL);
        return until > player.level().getGameTime();
    }

    /** 15% lifesteal during Crimson Overdrive on damage dealt while holding Reaver. */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getEntity() == player) return;
        if (held(player).isEmpty() || !isOverdriveActive(player)) return;
        float heal = event.getAmount() * BloodfireReaverItem.OVERDRIVE_LIFESTEAL_FRACTION;
        if (heal > 0.0f) {
            player.heal(Math.min(6.0f, heal));
        }
    }

    // ------------------------------------------------------------------
    // Scheduling
    // ------------------------------------------------------------------

    /**
     * Record that a Phantom Hit is owed to {@code target}.
     *
     * <p>A single compound, overwritten rather than appended to. Barrier three of the four: the store has no
     * room for a second pending phantom, so no path can accumulate them.
     *
     * <p>The target is stored by network id rather than by UUID because a network id is what this mod's own
     * code resolves entities with everywhere else, and because the window is three ticks -- ids are handed out
     * from a monotonic counter, so within three ticks the id either still means this entity or means nothing.
     * The distance check at delivery is what covers the "or means nothing" case.
     */
    static void schedule(ServerPlayer player, LivingEntity target, long now) {
        CompoundTag pending = new CompoundTag();
        pending.putInt(PENDING_TARGET, target.getId());
        pending.putLong(PENDING_AT, now + BloodfireReaverItem.PHANTOM_DELAY);
        player.getPersistentData().put(BloodfireReaverItem.KEY_PENDING, pending);
    }

    // ------------------------------------------------------------------
    // Lifecycle and delivery
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        // Checked every tick, because three ticks of precision is the mechanic. One NBT presence test per
        // player per tick is the cost, and it is the same test the pending slot would need anyway.
        if (player.getPersistentData().contains(BloodfireReaverItem.KEY_PENDING)) {
            tryDeliver(player);
        }

        if (player.tickCount % RECONCILE_INTERVAL != 0) return;

        if (held(player).isEmpty()) {
            // Putting the weapon away drops both boards and the modifier with them. Without this the wielder
            // could swing to full Seething, stow the Reaver and keep +32% attack speed on whatever they drew
            // next, for as long as they kept swinging it.
            if (seething(player) > 0) {
                WeaponStacks.clear(player, BloodfireReaverItem.KEY_SEETHING, player.getUUID());
            }
            if (phantom(player) > 0) {
                WeaponStacks.clear(player, BloodfireReaverItem.KEY_PHANTOM, player.getUUID());
            }
            reconcileSpeed(player, 0);
            return;
        }

        // Stacks lapse on their own three seconds after the last hit; this is what turns that into the
        // modifier actually coming off.
        reconcileSpeed(player, seething(player));
    }

    /**
     * Deliver the pending Phantom Hit if it is due.
     *
     * <p>The slot is cleared <em>before</em> the hit is dealt -- barrier four. If dealing the damage were ever
     * to re-enter this method, whether through a handler this weapon does not know about or through a future
     * change to how damage is routed, there would be no pending phantom left for it to find and the recursion
     * would terminate on its first step rather than on a depth counter.
     */
    private static void tryDeliver(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag pending = data.getCompound(BloodfireReaverItem.KEY_PENDING);
        long wait = pending.getLong(PENDING_AT) - player.level().getGameTime();

        // Bounded above as well as below, for the same reason WeaponStacks.remaining is: a world whose game
        // time ran backwards -- a restored backup -- would otherwise leave a phantom pending until the clock
        // caught up, which for a rollback is effectively forever. A wait longer than the delay it was
        // scheduled with cannot be real, so it resolves now instead of never.
        if (wait > 0 && wait <= BloodfireReaverItem.PHANTOM_DELAY) return;

        int targetId = pending.getInt(PENDING_TARGET);
        data.remove(BloodfireReaverItem.KEY_PENDING);

        Entity found = player.serverLevel().getEntity(targetId);
        if (!(found instanceof LivingEntity target)) return;
        if (!target.isAlive()) return;
        if (target == player) return;
        if (player.distanceTo(target) > BloodfireReaverItem.PHANTOM_RANGE) return;

        deliver(player, target);
    }

    /**
     * The Phantom Hit itself: one fixed pair of effects, and nothing that could grow.
     *
     * <p>{@value BloodfireReaverItem#PHANTOM_DAMAGE} true damage and one Fire affliction. It does not read the
     * wielder's other equipment, does not call {@code hurtEnemy} on anything, and does not consult a registry
     * of on-hit effects -- so adding a weapon to the mod cannot make a Phantom Hit stronger, and no proc
     * anywhere else can be fired twice by one swing.
     */
    private static void deliver(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.serverLevel();

        DualityDamageTypes.strike(target, player, BloodfireReaverItem.PHANTOM_DAMAGE);

        ElementAPI.apply(ElementApplication.fromAbility(target, ElementIds.FIRE,
                BloodfireReaverItem.PHANTOM_ELEMENT_INTENSITY,
                BloodfireReaverItem.PHANTOM_ELEMENT_DURATION,
                player, PHANTOM_ABILITY));

        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.BLOODFIRE_PHANTOM.get(), SoundSource.PLAYERS, 0.7f, 1.3f);

        // Read as an afterimage: the strike arriving where the swing already was.
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    target.getX() + Math.cos(a) * 0.4,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * 0.4,
                    1, 0.02, 0.02, 0.02, 0.03);
            level.sendParticles(ParticleTypes.SOUL,
                    target.getX() + Math.cos(a) * 0.55,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * 0.55,
                    1, -Math.cos(a) * 0.05, 0.02, -Math.sin(a) * 0.05, 0.02);
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                1, 0, 0, 0, 0);
    }

    // ------------------------------------------------------------------
    // Kill momentum
    // ------------------------------------------------------------------

    /**
     * A kill is worth Seething, and Phantom if it leaves Seething full.
     *
     * <p>Driven off {@link net.minecraft.world.damagesource.DamageSource#getEntity()} -- who dealt the killing
     * blow -- and gated on {@link #held(Player)}, the same either-hand test the ramp itself uses. Both choices
     * are argued in {@link LegendaryRules.Bloodfire#grantsMomentum}: the short version is that an assist-based
     * grant would turn this weapon into a battery for whatever the player was actually swinging, and the whole
     * reason the ramp is gated on landing hits is that the speed is supposed to be spent on this blade.
     *
     * <p>Nothing here schedules or delivers a Phantom Hit. That is barrier five of the recursion audit in
     * {@link BloodfireReaverItem}, and it is what makes it safe for a Phantom Hit to be able to kill: the death
     * it causes can add a charge, but only a swing can ever spend one.
     */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        // Either hand, and exactly once. held() searches main hand first and stops there, so a player holding a
        // Reaver in both hands is found once and banks one kill's worth -- the retention check in onPlayerTick
        // already treats either hand as holding the weapon, so gating the kill on the main hand alone made the
        // two disagree: an off-hand Reaver kept its board alive but could not add to it.
        boolean holdsReaver = !held(player).isEmpty();
        CompoundTag data = victim.getPersistentData();

        if (!LegendaryRules.Bloodfire.grantsMomentum(
                holdsReaver, victim == player, data.getBoolean(KEY_CREDITED))) {
            return;
        }
        data.putBoolean(KEY_CREDITED, true);

        long now = player.level().getGameTime();

        // Read first so the board is right even if the grant is ever configured to zero, then added to one
        // stack at a time. WeaponStacks.add caps on every call, so the result is exactly
        // LegendaryRules.Bloodfire.seethingAfterKill of what was there -- which is the form a test exercises.
        int seething = WeaponStacks.stacks(player, BloodfireReaverItem.KEY_SEETHING, player.getUUID(), now);
        for (int i = 0; i < BloodfireReaverItem.SEETHING_ON_KILL; i++) {
            seething = WeaponStacks.add(player, BloodfireReaverItem.KEY_SEETHING, player.getUUID(), now,
                    BloodfireReaverItem.SEETHING_MAX, BloodfireReaverItem.SEETHING_DURATION);
        }
        reconcileSpeed(player, seething);

        // The same gate a swing passes through, and the only one. A kill mid-ramp is worth Seething alone.
        if (BloodfireReaverItem.seethingFull(seething)) {
            for (int i = 0; i < BloodfireReaverItem.PHANTOM_ON_KILL; i++) {
                WeaponStacks.add(player, BloodfireReaverItem.KEY_PHANTOM, player.getUUID(), now,
                        BloodfireReaverItem.PHANTOM_MAX, BloodfireReaverItem.PHANTOM_DURATION);
            }
        }

        spawnKillVfx(player.serverLevel(), player, victim, seething);
    }

    /** The ramp catching: embers pulled off the corpse and onto the wielder. */
    private static void spawnKillVfx(ServerLevel level, ServerPlayer player, LivingEntity victim,
                                     int seething) {
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10.0;
            level.sendParticles(ParticleTypes.FLAME,
                    victim.getX() + Math.cos(a) * 0.5,
                    victim.getY() + victim.getBbHeight() * 0.5,
                    victim.getZ() + Math.sin(a) * 0.5,
                    1, -Math.cos(a) * 0.08, 0.06, -Math.sin(a) * 0.08, 0.04);
        }
        if (BloodfireReaverItem.seethingFull(seething)) {
            level.sendParticles(ParticleTypes.LAVA,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    2, 0.3, 0.3, 0.3, 0.0);
        }
    }

    // ------------------------------------------------------------------
    // Swing feedback
    // ------------------------------------------------------------------

    /** One ember per Seething stack, and a flare on the swing that spends a Phantom board. */
    static void spawnSwingVfx(ServerLevel level, ServerPlayer player, LivingEntity target,
                              int seething, boolean fired) {
        for (int i = 0; i < seething; i++) {
            double a = Math.PI * 2 * i / BloodfireReaverItem.SEETHING_MAX;
            level.sendParticles(ParticleTypes.SMALL_FLAME,
                    player.getX() + Math.cos(a) * 0.5,
                    player.getY() + 1.0,
                    player.getZ() + Math.sin(a) * 0.5,
                    1, 0.02, 0.04, 0.02, 0.01);
        }
        if (fired) {
            level.sendParticles(ParticleTypes.LAVA,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    3, 0.2, 0.2, 0.2, 0.0);
        }
    }
}
