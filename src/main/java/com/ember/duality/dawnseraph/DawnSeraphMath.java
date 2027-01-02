package com.ember.duality.dawnseraph;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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

    /**
     * Vertical aim offset onto a target's true center of mass so rays, lances, feathers, and prism
     * beams hit both 1.8m players (+0.95m) and colossal bosses like Warden Dragon (+3.6m) reliably.
     */
    public static double targetAimOffsetY(double bbHeight) {
        return Math.max(0.85, bbHeight * 0.48);
    }

    /**
     * True 3D segment-vs-AABB hit check with beam/projectile radius inflation so attacks aimed at
     * giant bosses (e.g. 7.5x7.5 Warden Dragon) never miss due to point-center distance mismatch.
     */
    public static boolean segmentHitsBox(Vec3 segStart, Vec3 segEnd, AABB targetBox, double rayRadius) {
        AABB expanded = targetBox.inflate(rayRadius);
        return expanded.contains(segStart)
                || expanded.contains(segEnd)
                || expanded.clip(segStart, segEnd).isPresent();
    }

    /** Horizontal distance from (x, z) to the nearest point on {@code box}'s horizontal footprint. */
    public static double horizontalDistanceToBox(double x, double z, AABB box) {
        double cx = Math.max(box.minX, Math.min(x, box.maxX));
        double cz = Math.max(box.minZ, Math.min(z, box.maxZ));
        return Math.hypot(x - cx, z - cz);
    }
}
