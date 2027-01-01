package com.ember.duality.entity.mob;

import net.minecraft.world.entity.LivingEntity;

/** Server ticks from the start of a cast. Travel times start at release instead. */
public final class MobAttackTiming {
    private MobAttackTiming() {}

    // Core baseline timings (pinned by MobAttackTimingTest)
    public static final int BOLT_RELEASE = 16;
    public static final int BOLT_FLIGHT = 8;
    public static final int NOVA = 22;
    public static final int SLASH = 6;
    public static final int REND_RELEASE = 12;
    public static final int REND_FLIGHT = 5;
    public static final int SWEEP = 8;
    public static final int BASH = 10;
    public static final int JOUST_RELEASE = 16;
    public static final int JOUST_DASH = 10;
    public static final int CHANT = 23;
    public static final int WARD_PULSE = 9;
    public static final int STARFALL = 20;
    public static final int PILLAR_SPACING = 6;

    // Expanded V4 mob skill timings (fluid body-language driven, synced to authored clips)
    public static final int WISP_SIGNATURE_CAST = 8;
    public static final int WISP_BUBBLE_FLIGHT = 14;
    public static final int WISP_ICE_SPIKE_STEP = 4;
    public static final int WISP_EARTH_SHIELD_TICKS = 80;
    public static final int WISP_EARTH_SHOCK_DELAY = 12;
    public static final int WISP_SPORE_DURATION = 80;
    public static final int WISP_WIND_VEIL_TICKS = 35;

    public static final int STALKER_CROSS_LUNGE_WINDUP = 5;
    public static final int STALKER_CROSS_LUNGE_DASH = 6;
    public static final int STALKER_DECOY_BURST = 14;
    public static final int STALKER_GUILLOTINE_LEAP = 9;

    public static final int SENTINEL_SLAM_IMPACT = 10;
    public static final int SENTINEL_CONSECRATION_TICKS = 60;
    public static final int SENTINEL_JAVELIN_RELEASE = 9;
    public static final int SENTINEL_JAVELIN_FLIGHT = 8;
    public static final int SENTINEL_PHALANX_TICKS = 60;

    public static final int ACOLYTE_REPULSE_IMPACT = 6;
    public static final int ACOLYTE_ORB_INTERVAL = 6;
    public static final int ACOLYTE_ORB_FLIGHT = 10;
    public static final int ACOLYTE_GRAVITY_CAST = 10;
    public static final int ACOLYTE_GRAVITY_DURATION = 50;

    /** Minimum squared horizontal step (0.02 blocks/tick) to count as active locomotion on client. */
    public static final double LOCOMOTION_SPEED_SQ = 0.0004;

    public static float progress(float age, int ticks) {
        return Math.min(1f, Math.max(0f, age / ticks));
    }

    /**
     * Reliable client/server horizontal motion check covering both ground mobs (limbSwing)
     * and flying/hovering mobs whose {@code walkAnimation.speed()} stays near zero.
     */
    public static boolean isHorizontallyMoving(LivingEntity entity, boolean geoMoving) {
        if (geoMoving) {
            return true;
        }
        double dx = entity.getX() - entity.xo;
        double dz = entity.getZ() - entity.zo;
        double stepSq = dx * dx + dz * dz;
        double velSq = entity.getDeltaMovement().horizontalDistanceSqr();
        return stepSq > LOCOMOTION_SPEED_SQ || velSq > LOCOMOTION_SPEED_SQ;
    }
}
