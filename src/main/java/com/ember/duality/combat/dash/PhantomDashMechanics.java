package com.ember.duality.combat.dash;

/**
 * Pure, Minecraft-free combat &amp; trajectory math for the Toji-style Phantom Flash Dash
 * ({@code Left Alt}).
 *
 * <p>Deliberately free of Minecraft/Forge imports so 8-directional WASD projection, look-direction
 * fallback, mana/fallback cooldown selection, air-step/charge gating, and burst step slicing can
 * all be verified exhaustively in plain JUnit tests.
 */
public final class PhantomDashMechanics {

    /** Total horizontal dash distance in blocks at 1.0x range multiplier. */
    public static final double BASE_RANGE = 4.5;

    /** Ultra-snappy burst duration in server ticks (3 ticks = 0.15s). */
    public static final int DASH_DURATION_TICKS = 3;

    /** Invulnerability frame window in server ticks (5 ticks = 0.25s). */
    public static final int IFRAME_TICKS = 5;

    /** Mana cost for a standard cooldown dash. */
    public static final double MANA_COST = 12.0;

    /** Standard cooldown in ticks when mana cost is paid (50 ticks = 2.5s). */
    public static final int COOLDOWN_NORMAL_TICKS = 50;

    /** Fallback cooldown in ticks when mana is below {@link #MANA_COST} (80 ticks = 4.0s). */
    public static final int COOLDOWN_FALLBACK_TICKS = 80;

    /** Minimum allowed cooldown after multipliers (10 ticks = 0.5s). */
    public static final int MIN_COOLDOWN_TICKS = 10;

    /** Mana refunded on a Perfect Flash evade (capped at player max mana). */
    public static final double PERFECT_FLASH_MANA_REFUND = 15.0;

    /** Duration of the Perfect Flash Counter Strike bonus window (30 ticks = 1.5s). */
    public static final int PERFECT_FLASH_WINDOW_TICKS = 30;

    /** Multiplicative damage bonus on the next outgoing hit after a Perfect Flash (+15%). */
    public static final double PERFECT_FLASH_DAMAGE_BONUS = 0.15;

    /** Maximum collision sub-step distance in blocks so players never clip through thin walls. */
    public static final double MAX_SUBSTEP_DIST = 0.35;

    /** Base dash charges before Wave 3 skill upgrades. */
    public static final int DEFAULT_MAX_CHARGES = 1;

    /** Base air-steps allowed per airborne jump before touching ground. */
    public static final int DEFAULT_MAX_AIR_STEPS = 1;

    /** Soft fall-distance forgiveness applied once on dash completion (blocks). */
    public static final float FALL_DISTANCE_REDUCTION = 10.0f;

    private static final double EPSILON = 1.0e-5;

    private PhantomDashMechanics() {}

    /**
     * Computes a normalized horizontal world-space direction {@code [dx, dz]} from local player
     * WASD impulses ({@code forwardImpulse}: +1 W / -1 S, {@code leftImpulse}: +1 A / -1 D) and
     * Minecraft yaw in degrees ({@code yRotDeg}, where 0 faces +Z, 90 faces -X).
     *
     * <p>When input magnitude is near zero, falls back cleanly to horizontal look direction
     * {@code (-sin(yaw), cos(yaw))}.
     */
    public static double[] computeWorldDirection(float forwardImpulse, float leftImpulse, float yRotDeg) {
        double fwd = Float.isFinite(forwardImpulse) ? forwardImpulse : 0.0;
        double left = Float.isFinite(leftImpulse) ? leftImpulse : 0.0;
        double yaw = Float.isFinite(yRotDeg) ? yRotDeg : 0.0;

        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        if (fwd * fwd + left * left < EPSILON * EPSILON) {
            return new double[]{-sin, cos};
        }

        // Matches vanilla Entity.getInputVector:
        // forward = (-sin(yaw), cos(yaw)), left = (cos(yaw), sin(yaw))
        double wx = left * cos - fwd * sin;
        double wz = fwd * cos + left * sin;
        double len = Math.hypot(wx, wz);
        if (len < EPSILON) {
            return new double[]{-sin, cos};
        }
        return new double[]{wx / len, wz / len};
    }

    /**
     * Server-side normalization of an incoming client horizontal direction vector, falling back
     * to horizontal look direction if zero, NaN, or infinite.
     */
    public static double[] normalizeDirectionOrFallback(double dx, double dz, float yRotDeg) {
        if (Double.isFinite(dx) && Double.isFinite(dz)) {
            double len = Math.hypot(dx, dz);
            if (len >= EPSILON) {
                return new double[]{dx / len, dz / len};
            }
        }
        return computeWorldDirection(0.0f, 0.0f, yRotDeg);
    }

    /**
     * Selects normal (50t) or low-mana fallback (80t) cooldown scaled by {@code cdMultiplier}.
     * Low mana never locks the player out of dodging.
     */
    public static int selectCooldownTicks(double currentMana, double cdMultiplier) {
        double safeMana = Double.isFinite(currentMana) ? currentMana : 0.0;
        int base = safeMana >= MANA_COST ? COOLDOWN_NORMAL_TICKS : COOLDOWN_FALLBACK_TICKS;
        double safeMult = (Double.isFinite(cdMultiplier) && cdMultiplier > 0.0) ? cdMultiplier : 1.0;
        return Math.max(MIN_COOLDOWN_TICKS, (int) Math.round(base * safeMult));
    }

    /**
     * Returns whether a dash is allowed given ground contact, airborne steps already spent since
     * last ground contact, max allowed air steps, and currently available charges.
     */
    public static boolean canDash(boolean onGround, int airStepsUsed, int maxAirSteps, int chargesAvailable) {
        if (chargesAvailable <= 0) {
            return false;
        }
        if (onGround) {
            return true;
        }
        return airStepsUsed < Math.max(0, maxAirSteps);
    }

    /** Computes the horizontal distance advanced in one burst tick for a given range multiplier. */
    public static double computePerTickDistance(double rangeMultiplier) {
        double safeMult = (Double.isFinite(rangeMultiplier) && rangeMultiplier > 0.0) ? rangeMultiplier : 1.0;
        return (BASE_RANGE * safeMult) / DASH_DURATION_TICKS;
    }

    /** Computes how many collision sub-steps (each {@code <= MAX_SUBSTEP_DIST}) cover {@code tickDistance}. */
    public static int computeSubStepCount(double tickDistance) {
        if (!Double.isFinite(tickDistance) || tickDistance <= 0.0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(tickDistance / MAX_SUBSTEP_DIST));
    }

    /**
     * Computes the target horizontal position {@code [x, z]} for a single burst step along normalized
     * direction {@code (dx, dz)}.
     */
    public static double[] computeBurstStepPosition(double startX, double startZ,
                                                    double dx, double dz,
                                                    double stepDistance) {
        double dist = (Double.isFinite(stepDistance) && stepDistance > 0.0) ? stepDistance : 0.0;
        return new double[]{startX + dx * dist, startZ + dz * dist};
    }

    /**
     * Computes smooth progress in {@code [0, 1]} for step {@code stepIndex} (1-based) out of
     * {@code totalSteps}.
     */
    public static double computeSafeStepProgress(int stepIndex, int totalSteps) {
        if (totalSteps <= 0 || stepIndex <= 0) {
            return 0.0;
        }
        if (stepIndex >= totalSteps) {
            return 1.0;
        }
        return (double) stepIndex / (double) totalSteps;
    }

    /**
     * Returns true when an evaded damage source is eligible to trigger Perfect Flash (+15 mana
     * refund, gold VFX, and +15% Counter Strike). Environmental/DoT ticks (fire, poison, wither,
     * drowning, starving, fall) have no attacker/direct entity and are not explosions/projectiles,
     * so they must never grant free Perfect Flash rewards.
     */
    public static boolean isPerfectFlashEligible(boolean hasAttackerEntity,
                                                 boolean hasDirectEntity,
                                                 boolean isExplosion,
                                                 boolean isProjectile) {
        return hasAttackerEntity || hasDirectEntity || isExplosion || isProjectile;
    }

    /**
     * Softly reduces accumulated fall distance once when a dash finishes, forgiving normal jumps
     * and combat ledges without negating extreme cliff drops.
     */
    public static float reduceFallDistance(float currentFallDistance) {
        if (!Float.isFinite(currentFallDistance) || currentFallDistance <= 0.0f) {
            return 0.0f;
        }
        return Math.max(0.0f, currentFallDistance - FALL_DISTANCE_REDUCTION);
    }
}
