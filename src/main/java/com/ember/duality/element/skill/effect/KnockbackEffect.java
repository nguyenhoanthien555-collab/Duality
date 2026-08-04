package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Skill effect pushing the target entity away from the caster.
 */
public final class KnockbackEffect implements SkillEffect {

    private final double strength;

    public KnockbackEffect(double strength) {
        this.strength = Math.max(0.0, strength);
    }

    public double getStrength() { return strength; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.KNOCKBACK;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) return false;

        if (strength > 0.0) {
            double dx = target.getX() - context.caster().getX();
            double dz = target.getZ() - context.caster().getZ();
            target.knockback(strength, -dx, -dz);
        }
        return true;
    }
}
