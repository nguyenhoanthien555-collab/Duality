package com.ember.duality.armor;

import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

import com.ember.duality.item.WeaponTargeting;

/**
 * The full Eclipse set's own passive: a single defensive burst when the wearer is driven low.
 *
 * <p>Three properties are deliberate and should survive future tuning:
 *
 * <ul>
 *   <li><b>It is not a death save.</b> The ward fires on a hit that leaves the wearer alive and below the
 *       threshold. A hit that would kill outright does not trigger it, and the ward never reduces damage
 *       to zero. Eclipse is the best armour in the game; it is not immortality.</li>
 *   <li><b>Nothing it grants is permanent.</b> The protection is a {@value #WARD_DURATION_TICKS}-tick
 *       window of explicit damage reduction — not a Resistance effect, and not an effect with a long
 *       duration. When the window lapses the wearer is wearing ordinary Eclipse plate again.</li>
 *   <li><b>The cooldown is long enough to matter.</b> {@value #COOLDOWN_TICKS} ticks is 90 seconds, so the
 *       ward is a fight-turning moment rather than a rhythm the player builds around.</li>
 * </ul>
 *
 * <p>Entirely server-side. Cooldown and window both live in the player's persistent data as absolute game
 * times, so there is no per-tick bookkeeping to drift and nothing to resynchronise on relog.
 */
public final class EclipseWard {

    /** Fires when a hit leaves the wearer at or below this share of max health. */
    public static final double TRIGGER_HEALTH_FRACTION = 0.30;

    /** How long the protective window lasts. Five seconds. */
    public static final int WARD_DURATION_TICKS = 100;

    /** Share of incoming damage removed while the window is open. Never 100%. */
    public static final double WARD_DAMAGE_REDUCTION = 0.50;

    /** 90 seconds. Long by design — see the class notes. */
    public static final int COOLDOWN_TICKS = 1800;

    /** Immediate recovery on trigger, in half-hearts. */
    public static final float WARD_HEAL = 6.0f;

    /** Radius of the outward shove that buys the wearer room to disengage. */
    private static final double PUSH_RADIUS = 4.0;
    private static final double PUSH_STRENGTH = 0.75;

    private static final String KEY_WARD_UNTIL = "duality_eclipse_ward_until";
    private static final String KEY_WARD_COOLDOWN_UNTIL = "duality_eclipse_ward_cooldown_until";

    private EclipseWard() {}

    // ===== Pure logic. No Minecraft state, so it is testable headless. =====

    /**
     * Whether a hit should trigger the ward.
     *
     * @param healthAfterHit the wearer's health once this hit lands
     * @param maxHealth      the wearer's maximum health
     * @param wardActive     whether a window is already open
     * @param onCooldown     whether the ward is still cooling down
     */
    public static boolean shouldTrigger(float healthAfterHit, float maxHealth,
                                        boolean wardActive, boolean onCooldown) {
        if (wardActive || onCooldown) return false;
        if (maxHealth <= 0f) return false;
        // Strictly above zero: a lethal hit is lethal. The ward is not a second life.
        if (healthAfterHit <= 0f) return false;
        return healthAfterHit <= maxHealth * TRIGGER_HEALTH_FRACTION;
    }

    /** Incoming damage after the window's reduction, or unchanged when no window is open. */
    public static float mitigate(float amount, boolean wardActive) {
        if (!wardActive || amount <= 0f) return amount;
        return (float) (amount * (1.0 - WARD_DAMAGE_REDUCTION));
    }

    // ===== Server state =====

    public static boolean isActive(@Nullable ServerPlayer player) {
        if (player == null) return false;
        return player.level().getGameTime() < player.getPersistentData().getLong(KEY_WARD_UNTIL);
    }

    public static boolean isOnCooldown(@Nullable ServerPlayer player) {
        if (player == null) return false;
        return player.level().getGameTime() < player.getPersistentData().getLong(KEY_WARD_COOLDOWN_UNTIL);
    }

    /** Remaining cooldown in ticks, for HUD or command output. Zero when ready. */
    public static long cooldownRemaining(@Nullable ServerPlayer player) {
        if (player == null) return 0L;
        long until = player.getPersistentData().getLong(KEY_WARD_COOLDOWN_UNTIL);
        return Math.max(0L, until - player.level().getGameTime());
    }

    /**
     * Opens the window: heal, absorption, a shove, and the burst's own sight and sound.
     *
     * <p>Callers are expected to have checked {@link #shouldTrigger} already; this method still stamps
     * the cooldown before doing anything else, so a double invocation in one tick cannot double-fire.
     */
    public static void trigger(ServerPlayer player) {
        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();
        if (now < data.getLong(KEY_WARD_COOLDOWN_UNTIL)) {
            return;
        }
        data.putLong(KEY_WARD_UNTIL, now + WARD_DURATION_TICKS);
        data.putLong(KEY_WARD_COOLDOWN_UNTIL, now + COOLDOWN_TICKS);

        player.heal(WARD_HEAL);
        // Absorption rather than a raw setAbsorptionAmount so it expires on its own schedule and shows up
        // in the HUD as the temporary shield it is. Amplifier 1 is 8 absorption points.
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, WARD_DURATION_TICKS, 1, true, true));

        pushEnemies(player);
        playBurst(player);
    }

    /** Shoves nearby hostiles outward. Horizontal-dominant, with a small lift so it reads as a shockwave. */
    private static void pushEnemies(ServerPlayer player) {
        AABB area = player.getBoundingBox().inflate(PUSH_RADIUS);
        Vec3 origin = player.position();
        for (LivingEntity enemy : player.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> WeaponTargeting.isHostile(player, e))) {
            Vec3 away = enemy.position().subtract(origin);
            double lengthSqr = away.horizontalDistanceSqr();
            Vec3 direction = lengthSqr < 1.0e-4
                    ? new Vec3(0.0, 0.0, 1.0)
                    : new Vec3(away.x, 0.0, away.z).normalize();
            enemy.push(direction.x * PUSH_STRENGTH, 0.25, direction.z * PUSH_STRENGTH);
            enemy.hurtMarked = true;
        }
    }

    /**
     * The burst's dedicated visual and sound.
     *
     * <p>Light and dark particles in the same ring, which is the one thing in the mod that only Eclipse
     * does — every other set's effects read as one side or the other.
     */
    private static void playBurst(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        double x = player.getX();
        double y = player.getY() + 1.0;
        double z = player.getZ();

        level.sendParticles(ParticleTypes.FLASH, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 40, 0.6, 0.8, 0.6, 0.12);
        level.sendParticles(ParticleTypes.SOUL, x, y, z, 30, 0.6, 0.8, 0.6, 0.06);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 45, 0.5, 0.7, 0.5, 0.25);

        level.playSound(null, x, y, z, ModSounds.ECLIPSE_WARD.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
    }
}
