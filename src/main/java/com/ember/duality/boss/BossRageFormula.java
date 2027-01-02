package com.ember.duality.boss;

/**
 * Shared inverse Rage / Fury scaling formula for Duality's twin endgame bosses
 * ({@code WardenDragonEntity} and {@code DawnSeraphEntity}).
 *
 * <p>As a boss loses health, its missing-health fraction {@code m = 1 - hp / maxHp} drives a
 * smooth rage intensity {@code R(m) = m^1.35}:
 * <ul>
 *   <li><b>Incoming Damage Taken increases</b> — an enraged boss fights recklessly with fractured
 *       defenses, rewarding survival and aggressive punish windows while eliminating spongey fights.</li>
 *   <li><b>Outgoing Damage Dealt increases</b> — from {@code 1.00x} at full health up to
 *       {@code 1.38x} near death, creating an intense, decisive climax.</li>
 * </ul>
 * Pure math with zero Minecraft class dependencies so it is 100% headless unit-testable.
 */
public final class BossRageFormula {

    /** Shared endgame boss base max health (down from 1024). */
    public static final double BOSS_MAX_HEALTH = 650.0D;

    /** Shared endgame boss base armor (down from 14/18). */
    public static final double BOSS_ARMOR = 10.0D;

    /** Shared endgame boss armor toughness (down from 10/14). */
    public static final double BOSS_TOUGHNESS = 6.0D;

    /** Non-linear rage curve exponent: gentle early, ramps sharply below 50% HP. */
    public static final double RAGE_EXPONENT = 1.35D;

    // Warden Dragon incoming damage curve
    public static final float WD_BASE_INCOMING = 0.42F;
    public static final float WD_RAGE_INCOMING_BONUS = 0.58F;
    public static final float WD_SHATTER_BONUS = 0.25F;
    public static final float WD_SHATTER_CAP = 1.25F;
    public static final float WD_CORE_VENT_BONUS = 0.45F;
    public static final float WD_CORE_VENT_CAP = 1.35F;
    public static final float WD_PHASE_TRANSITION_MULT = 0.20F;

    // Dawn Seraph (Solariel) incoming damage curve
    public static final float DS_INTACT_BASE_INCOMING = 0.36F;
    public static final float DS_INTACT_RAGE_BONUS = 0.44F;
    public static final float DS_SHATTERED_BASE_INCOMING = 0.72F;
    public static final float DS_SHATTERED_RAGE_BONUS = 0.48F;
    public static final float DS_PHASE_GATE_MULT = 0.20F;

    // Shared outgoing damage rage ramp (1.00x -> 1.38x)
    public static final float OUTGOING_BASE = 1.00F;
    public static final float OUTGOING_RAGE_BONUS = 0.38F;

    private BossRageFormula() {
    }

    /** Missing health fraction clamped to {@code [0.0, 1.0]}. */
    public static float missingHealthFraction(float hp, float maxHp) {
        if (maxHp <= 0.0F || !Float.isFinite(hp) || !Float.isFinite(maxHp)) {
            return 0.0F;
        }
        float ratio = hp / maxHp;
        if (ratio >= 1.0F) return 0.0F;
        if (ratio <= 0.0F) return 1.0F;
        return 1.0F - ratio;
    }

    /** Smooth rage intensity {@code R(m) = m^1.35} in {@code [0.0, 1.0]}. */
    public static float rageIntensity(float missingFraction) {
        float clamped = Math.max(0.0F, Math.min(1.0F, missingFraction));
        if (clamped <= 0.0F) return 0.0F;
        if (clamped >= 1.0F) return 1.0F;
        return (float) Math.pow(clamped, RAGE_EXPONENT);
    }

    /** Outgoing boss damage multiplier ({@code 1.00F} at 100% HP up to {@code 1.38F} near 0% HP). */
    public static float outgoingDamageMultiplier(float hp, float maxHp) {
        float rage = rageIntensity(missingHealthFraction(hp, maxHp));
        return OUTGOING_BASE + OUTGOING_RAGE_BONUS * rage;
    }

    /** Incoming damage multiplier for Warden Dragon based on live HP and vulnerability windows. */
    public static float wardenIncomingMultiplier(float hp, float maxHp,
                                                 boolean phaseTransition,
                                                 boolean coreVentOpen,
                                                 boolean resonanceShattered) {
        if (phaseTransition) {
            return WD_PHASE_TRANSITION_MULT;
        }
        float rage = rageIntensity(missingHealthFraction(hp, maxHp));
        float base = WD_BASE_INCOMING + WD_RAGE_INCOMING_BONUS * rage;
        if (coreVentOpen) {
            return Math.min(WD_CORE_VENT_CAP, base + WD_CORE_VENT_BONUS);
        }
        if (resonanceShattered) {
            return Math.min(WD_SHATTER_CAP, base + WD_SHATTER_BONUS);
        }
        return base;
    }

    /** Incoming damage multiplier for Dawn Seraph based on live HP and Radiant Aegis state. */
    public static float dawnSeraphIncomingMultiplier(float hp, float maxHp,
                                                     boolean phaseGateActive,
                                                     boolean aegisShattered) {
        if (phaseGateActive) {
            return DS_PHASE_GATE_MULT;
        }
        float rage = rageIntensity(missingHealthFraction(hp, maxHp));
        if (aegisShattered) {
            return DS_SHATTERED_BASE_INCOMING + DS_SHATTERED_RAGE_BONUS * rage;
        }
        return DS_INTACT_BASE_INCOMING + DS_INTACT_RAGE_BONUS * rage;
    }
}
