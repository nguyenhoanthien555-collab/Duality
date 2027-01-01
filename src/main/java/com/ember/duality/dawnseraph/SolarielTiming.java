package com.ember.duality.dawnseraph;

/** Elapsed ticks since the cast packet, shared by combat and the three render passes. */
public final class SolarielTiming {
    private SolarielTiming() {}

    public static final int SWEEP = 12;
    public static final int THRUST = 13;
    public static final int BARRAGE = 16;
    public static final int BARRAGE_RECOVERY = 6;
    public static final int RAIN = 20;
    public static final int RAIN_STEP = 7;
    public static final int RING_CONTACT = 7;
    public static final int RING_DURATION = 40;
    public static final int CROSS = 20;
    public static final int FIRST_PULSE = 34;
    public static final int JUDGMENT = 44;
    public static final int HEAL_INTERVAL = 20;
    public static final float JUDGMENT_RADIUS = 19.0F;

    // Cascade counter starts at 1, and each follow-up counts down once on its spawn tick.
    public static int rainImpact(int wave) {
        return wave == 0 ? RAIN : RAIN + wave * RAIN_STEP - 2;
    }

    public static float ringElapsed(float age) {
        return Math.max(0, Math.min(RING_DURATION - 1, age - 1));
    }
}
