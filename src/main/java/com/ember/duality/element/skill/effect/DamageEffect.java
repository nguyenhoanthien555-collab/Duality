package com.ember.duality.element.skill.effect;

import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.equipment.EquipmentEffectEngine;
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
        if (!target.isAlive() || target.level().isClientSide()) return false;

        double dmg = baseDamage > 0.0 ? baseDamage : skill.getBaseDamage();
        if (dmg <= 0.0) return true;

        // Equipment bonuses are applied before resistance, so a resistant target still reduces the
        // whole amount. Artifacts advertising "+10% Darkness Damage" now affect spells, not just
        // melee — previously this path never consulted equipment at all.
        double equipmentBonus = EquipmentEffectEngine.skillDamageBonus(context.caster(), skill.getElementId());
        double boosted = dmg * (1.0 + equipmentBonus);

        float resMult = ResistanceManager.calculateMultiplier(target, skill.getElementId());
        float finalDamage = (float) (boosted * resMult);

        if (finalDamage > 0.0f) {
            target.hurt(context.caster().damageSources().magic(), finalDamage);
        }
        return true;
    }
}
