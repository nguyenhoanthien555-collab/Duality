package com.ember.duality.staffscythe;

/**
 * Pure Java formulas for Equinox Staff-Scythe's Celestial Pendulum &amp; Twin Seals passive matrix.
 * Fully unit-testable without Minecraft bootstrap.
 */
public final class EquinoxStaffScytheMath {

    public static final int MAX_RESONANCE = 5;
    public static final int MAX_SOLAR_BRAND = 3;
    public static final int SIPHON_SWING_CAP = 44;

    private EquinoxStaffScytheMath() {}

    public static int clampResonance(int value) {
        return Math.max(0, Math.min(MAX_RESONANCE, value));
    }

    public static int clampBrand(int value) {
        return Math.max(0, Math.min(MAX_SOLAR_BRAND, value));
    }

    public static float manaCostMultiplierFor(boolean holdingStaff, boolean awakened,
                                              boolean solarAscendance, boolean totalEquinox) {
        float m = 1.0F;
        if (holdingStaff) {
            m = awakened ? 0.68F : 0.75F;
        } else if (totalEquinox && awakened) {
            // 50% cross-form passive sharing during Totalitas
            m = 0.84F;
        }
        if (solarAscendance) {
            m *= 0.60F; // -40% mana cost on next empowered spell
        }
        return m;
    }

    /** Backwards-compatible overload for callers without conversion buffs. */
    public static float manaCostMultiplierFor(boolean holdingStaff, boolean awakened) {
        return manaCostMultiplierFor(holdingStaff, awakened, false, false);
    }

    public static float castTimeMultiplierFor(boolean holdingStaff, boolean awakened, boolean totalEquinox) {
        if (holdingStaff) {
            return awakened ? 0.72F : 0.80F; // +28% / +20% cast speed
        }
        if (totalEquinox && awakened) {
            return 0.86F; // 50% cross-form cast speed share
        }
        return 1.0F;
    }

    public static float passiveManaRegenPerSecond(boolean holdingStaff, boolean awakened) {
        if (!holdingStaff) return 0.0F;
        return awakened ? 5.0F : 3.5F;
    }

    public static float ascendancePowerMultiplier(int convertedLunarStacks) {
        return 1.0F + 0.10F * clampResonance(convertedLunarStacks);
    }

    public static float descentDamageMultiplier(int convertedSolarStacks) {
        return 1.0F + 0.10F * clampResonance(convertedSolarStacks);
    }

    public static float solarBrandMagicMultiplier(int brandStacks) {
        return 1.0F + 0.08F * clampBrand(brandStacks);
    }

    public static float convergenceDamage(boolean awakened, int solarStacks) {
        return (awakened ? 32.0F : 24.0F) + 4.0F * clampResonance(solarStacks);
    }

    public static float eclipseRuptureDamage(boolean awakened, int brandStacks) {
        return (awakened ? 14.0F : 10.0F) * clampBrand(brandStacks);
    }

    public static float reapDamageMultiplier(int lunarStacks) {
        return 2.1F * (1.0F + 0.12F * clampResonance(lunarStacks));
    }

    /** +3% bonus magic damage per 10% missing HP (cap +30%, doubled vs Solar Branded targets). */
    public static float executeBonusMultiplier(float targetHealth, float targetMaxHealth, boolean branded) {
        if (targetMaxHealth <= 0.0F) return 1.0F;
        float missingFrac = Math.max(0.0F, Math.min(1.0F, 1.0F - targetHealth / targetMaxHealth));
        int deciles = (int) Math.floor(missingFrac * 10.0F + 1e-4F);
        float bonus = Math.min(0.30F, deciles * 0.03F);
        return 1.0F + (branded ? bonus * 2.0F : bonus);
    }

    public static int clampSwingSiphon(int extraTargets) {
        int raw = 22 + Math.max(0, extraTargets) * 6;
        return Math.min(SIPHON_SWING_CAP, raw);
    }

    public static int capHeal(float rawDmg, float ratio, int cap) {
        return Math.max(0, Math.min(cap, Math.round(rawDmg * ratio)));
    }
}
