package com.ember.duality.element.skill.effect;

import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Skill effect dealing direct elemental damage modified by entity resistance profiles.
 */
public final class DamageEffect implements SkillEffect {

    private final double baseDamage;

    public DamageEffect(double baseDamage) {
        this.baseDamage = Math.max(0.0, baseDamage);
    }

    public double getBaseDamage() { return baseDamage; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.DAMAGE;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) return false;

        double dmg = baseDamage > 0.0 ? baseDamage : skill.getBaseDamage();
        if (dmg <= 0.0) return true;

        float resMult = ResistanceManager.calculateMultiplier(target, skill.getElementId());
        float finalDamage = (float) (dmg * resMult);

        if (finalDamage > 0.0f) {
            target.hurt(context.caster().damageSources().magic(), finalDamage);
        }
        return true;
    }
}
