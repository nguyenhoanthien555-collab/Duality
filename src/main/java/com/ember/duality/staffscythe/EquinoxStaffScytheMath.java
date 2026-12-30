package com.ember.duality.staffscythe;

/** Pure Java mana/siphon math for Equinox Staff-Scythe, unit-testable without Minecraft bootstrap. */
public final class EquinoxStaffScytheMath {

    public static final int SIPHON_SWING_CAP = 32;

    private EquinoxStaffScytheMath() {}

    public static float manaCostMultiplierFor(boolean holdingStaff, boolean awakened) {
        if (!holdingStaff) return 1.0F;
        return awakened ? 0.72F : 0.78F;
    }

    public static int clampSwingSiphon(int extraTargets) {
        int raw = 16 + Math.max(0, extraTargets) * 6;
        return Math.min(SIPHON_SWING_CAP, raw);
    }
}
