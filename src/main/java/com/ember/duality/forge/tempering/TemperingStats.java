package com.ember.duality.forge.tempering;

import javax.annotation.Nullable;

/**
 * Pure aggregated Tempering stat bundle across worn armor + held mainhand weapon.
 */
public record TemperingStats(
        double lightDamageBonus,
        double regenPerSecond,
        double darkDamageBonus,
        double lifestealFraction,
        double critChanceBonus,
        double maxManaBonus,
        double maxHealthBonus,
        double damageReduction,
        double moveSpeedBonus,
        double attackSpeedBonus,
        double cooldownReduction,
        double manaRegenBonus
) {
    public static final TemperingStats ZERO = new TemperingStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static final double CAP_ELEMENT_DAMAGE = 0.35;
    public static final double CAP_CRIT_CHANCE = 0.45;
    public static final double CAP_DAMAGE_REDUCTION = 0.35;
    public static final double CAP_COOLDOWN_REDUCTION = 0.35;
    public static final double CAP_LIFESTEAL = 0.15;
    public static final double CAP_MOVE_SPEED = 0.30;
    public static final double CAP_ATTACK_SPEED = 0.45;

    public static TemperingStats from(@Nullable TemperingRoll roll) {
        return roll == null ? ZERO : roll.stats();
    }

    public TemperingStats combine(@Nullable TemperingStats other) {
        if (other == null) {
            return this;
        }
        return new TemperingStats(
                Math.min(CAP_ELEMENT_DAMAGE, this.lightDamageBonus + other.lightDamageBonus),
                this.regenPerSecond + other.regenPerSecond,
                Math.min(CAP_ELEMENT_DAMAGE, this.darkDamageBonus + other.darkDamageBonus),
                Math.min(CAP_LIFESTEAL, this.lifestealFraction + other.lifestealFraction),
                Math.min(CAP_CRIT_CHANCE, this.critChanceBonus + other.critChanceBonus),
                this.maxManaBonus + other.maxManaBonus,
                this.maxHealthBonus + other.maxHealthBonus,
                Math.min(CAP_DAMAGE_REDUCTION, this.damageReduction + other.damageReduction),
                Math.min(CAP_MOVE_SPEED, this.moveSpeedBonus + other.moveSpeedBonus),
                Math.min(CAP_ATTACK_SPEED, this.attackSpeedBonus + other.attackSpeedBonus),
                Math.min(CAP_COOLDOWN_REDUCTION, this.cooldownReduction + other.cooldownReduction),
                this.manaRegenBonus + other.manaRegenBonus
        );
    }

    public boolean isZero() {
        return lightDamageBonus <= 0 && regenPerSecond <= 0 && darkDamageBonus <= 0
                && lifestealFraction <= 0 && critChanceBonus <= 0 && maxManaBonus <= 0
                && maxHealthBonus <= 0 && damageReduction <= 0 && moveSpeedBonus <= 0
                && attackSpeedBonus <= 0 && cooldownReduction <= 0 && manaRegenBonus <= 0;
    }
}
