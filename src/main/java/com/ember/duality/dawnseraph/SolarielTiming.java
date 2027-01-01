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

    // Expanded Solariel & Active Solar Pylon timings
    public static final int FEATHER_WAVE1 = 10;
    public static final int FEATHER_WAVE2 = 16;
    public static final int FEATHER_TOTAL = 23;
    public static final int PRISM_WINDUP = 18;
    public static final int PRISM_SWEEP = 32;
    public static final int PRISM_TOTAL = 52;
    public static final int DIVE_ASCENT = 9;
    public static final int DIVE_IMPACT = 18;
    public static final int DIVE_TOTAL = 30;
    public static final int PYLON_PULSE_INTERVAL = 100;
    public static final int PYLON_PULSE_DURATION = 26;
    public static final double PYLON_PULSE_START_RADIUS = 1.4;
    public static final double PYLON_PULSE_END_RADIUS = 10.5;
    public static final float PYLON_BACKLASH_POISE = 48.0F;

    /** Computes expanding Solar Pylon pulse ring radius at tick {@code elapsed}. */
    public static double pylonPulseRadiusAt(int elapsed) {
        double frac = Math.max(0.0, Math.min(1.0, elapsed / (double) PYLON_PULSE_DURATION));
        return PYLON_PULSE_START_RADIUS + (PYLON_PULSE_END_RADIUS - PYLON_PULSE_START_RADIUS) * frac;
    }

    // Cascade counter starts at 1, and each follow-up counts down once on its spawn tick.
    public static int rainImpact(int wave) {
        return wave == 0 ? RAIN : RAIN + wave * RAIN_STEP - 2;
    }

    public static float ringElapsed(float age) {
        return Math.max(0, Math.min(RING_DURATION - 1, age - 1));
    }
}
