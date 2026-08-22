package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Skill effect healing the target entity.
 */
public final class HealEffect implements SkillEffect {

    private final float healAmount;

    public HealEffect(float healAmount) {
        this.healAmount = Math.max(0.0f, healAmount);
    }

    public float getHealAmount() { return healAmount; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.HEAL;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) return false;

        // Scaled by the same authority as DamageEffect: a Light Charm whose skill heals rather than hurts
        // must climb its ladder too, or the upgrade is worthless on exactly the elements that support.
        float amount = (float) context.scaledPower(
                healAmount > 0.0f ? healAmount : (float) skill.getBaseDamage());
        if (amount > 0.0f) {
            target.heal(amount);
        }
        return true;
    }
}
