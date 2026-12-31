package com.ember.duality.armor;

/**
 * The gameplay a Duality armour set contributes, as data.
 *
 * <p>Two categories, and the difference is load-bearing:
 *
 * <ul>
 *   <li><b>Scaled</b> — {@link #lightDamage}, {@link #darkDamage}, {@link #lightResistance},
 *       {@link #darkResistance}. Each worn piece contributes a quarter, so two pieces of Celestial give
 *       half its Light bonus. Mixing sets therefore mixes their identities rather than giving nothing.</li>
 *   <li><b>Full-set</b> — everything else. These are the set passives, and they exist only while all
 *       four pieces of one tier are worn. {@link #movementSpeedFactor} is in this group because the
 *       design is explicit that the Heavy penalty is a full-set cost and must never be charged
 *       per-piece.</li>
 * </ul>
 *
 * <p>Every fraction is expressed the way a player reads it: {@code 0.15} is "+15%", and
 * {@code movementSpeedFactor} of {@code -0.40} is "-40% movement speed".
 *
 * @param lightDamage         added to outgoing Light-element damage, as {@code damage * (1 + n)}
 * @param darkDamage          added to outgoing Darkness-element damage
 * @param lightResistance     removed from incoming Light-element damage
 * @param darkResistance      removed from incoming Darkness-element damage
 * @param damageReduction     removed from all incoming damage. Full set only, and kept small: armour
 *                            points already scale defence, and vanilla clamps their contribution
 * @param regenAmount         health restored every {@link #regenCycleTicks}, or 0 for no regeneration.
 *                            A slow trickle rather than a Regeneration effect, because the design
 *                            forbids permanent high-level status effects
 * @param regenCycleTicks     ticks between regeneration ticks; ignored when {@code regenAmount} is 0
 * @param lifestealFraction   share of melee damage dealt returned to the wearer as health
 * @param lifestealCap        maximum health one strike may return, so a big hit cannot fully heal
 * @param attackDamageBonus   flat melee attack damage while the set is complete
 * @param movementSpeedFactor multiplicative movement speed change; negative is the Heavy penalty
 * @param nightVision         whether the set grants continuous night vision
 * @param eclipseWard         whether the set runs {@link EclipseWard}
 * @param maxHealthBonus      flat maximum health bonus while the set is complete
 */
public record DualityArmorPassives(
        double lightDamage,
        double darkDamage,
        double lightResistance,
        double darkResistance,
        double damageReduction,
        float regenAmount,
        int regenCycleTicks,
        double lifestealFraction,
        float lifestealCap,
        double attackDamageBonus,
        double movementSpeedFactor,
        boolean nightVision,
        boolean eclipseWard,
        double maxHealthBonus
) {

    /** No set passives whatsoever. */
    public static final DualityArmorPassives NONE = new DualityArmorPassives(
            0.0, 0.0, 0.0, 0.0, 0.0, 0f, 0, 0.0, 0f, 0.0, 0.0, false, false, 0.0);

    public boolean isEmpty() {
        return this.equals(NONE);
    }

    public boolean hasRegeneration() {
        return regenAmount > 0f && regenCycleTicks > 0;
    }

    public boolean hasLifesteal() {
        return lifestealFraction > 0.0 && lifestealCap > 0f;
    }

    public boolean hasMaxHealthBonus() {
        return maxHealthBonus > 0.0;
    }

    /**
     * This set's passives with every scaled figure multiplied by {@code factor}, and every full-set
     * figure dropped. Used when fewer than four pieces of the set are worn.
     */
    public DualityArmorPassives scaled(double factor) {
        if (factor >= 1.0) return this;
        if (factor <= 0.0) return NONE;
        return new DualityArmorPassives(
                lightDamage * factor,
                darkDamage * factor,
                lightResistance * factor,
                darkResistance * factor,
                0.0, 0f, 0, 0.0, 0f, 0.0, 0.0, false, false, 0.0);
    }
}
