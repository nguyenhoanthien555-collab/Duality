package com.ember.duality.dawnseraph;

/** Pure Java math helpers for Dawn Seraph (Solariel), unit-testable without Minecraft bootstrap. */
public final class DawnSeraphMath {

    public static final float PHASE2_THRESHOLD = 0.65F;
    public static final float PHASE3_THRESHOLD = 0.30F;

    private DawnSeraphMath() {}

    public static float radiantPoiseMultiplier(boolean isLunarEclipse, boolean isAbsoluteEclipse,
                                               boolean targetHasDarkness, float rawAmount) {
        if (isLunarEclipse) return 2.6F;
        if (isAbsoluteEclipse) return 2.4F;
        if (targetHasDarkness) return 2.2F;
        if (rawAmount >= 20.0F) return 1.8F;
        return 1.0F;
    }

    public static int phaseForHealthFraction(float frac) {
        if (frac <= PHASE3_THRESHOLD) return 3;
        if (frac <= PHASE2_THRESHOLD) return 2;
        return 1;
    }
}
