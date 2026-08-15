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
        if (target == null) {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} result=FAIL failureCode=NULL_TARGET reason=Target entity is null", skill.getId());
            return false;
        }
        if (!target.isAlive()) {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=TARGET_DEAD reason=Target entity is dead", skill.getId(), target.getUUID());
            return false;
        }
        if (target.level().isClientSide()) {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=CLIENT_SIDE_EXECUTION reason=Damage must execute on server", skill.getId(), target.getUUID());
            return false;
        }

        double dmg = baseDamage > 0.0 ? baseDamage : skill.getBaseDamage();
        if (dmg <= 0.0) {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=ZERO_DAMAGE reason=Base damage is zero", skill.getId(), target.getUUID());
            return true;
        }

        double equipmentBonus = context.caster() != null ? EquipmentEffectEngine.skillDamageBonus(context.caster(), skill.getElementId()) : 0.0;
        double boosted = dmg * (1.0 + equipmentBonus);

        float resMult = ResistanceManager.calculateMultiplier(target, skill.getElementId());
        float finalDamage = (float) (boosted * resMult);

        if (finalDamage <= 0.0f) {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=IMMUNE reason=Target is immune to element (resMult={})", skill.getId(), target.getUUID(), resMult);
            return false;
        }

        target.invulnerableTime = 0;
        LivingEntity caster = context.caster();
        net.minecraft.world.damagesource.DamageSource source = caster != null
                ? caster.damageSources().indirectMagic(caster, caster)
                : target.damageSources().magic();

        float hpBefore = target.getHealth();
        int invulnBefore = target.invulnerableTime;
        boolean hurtResult = target.hurt(source, finalDamage);
        float hpAfter = target.getHealth();
        int invulnAfter = target.invulnerableTime;
        float healthDelta = hpBefore - hpAfter;

        if (hurtResult) {
            com.ember.duality.Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} damage={} hurtResult=true hpBefore={} hpAfter={} healthDelta={} damageSource={}",
                    skill.getId(), target.getUUID(), finalDamage, hpBefore, hpAfter, healthDelta, source.getMsgId());
        } else {
            com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} damage={} result=FAIL failureCode=HURT_REJECTED reason=LivingEntity.hurt returned false (hpBefore={} hpAfter={} invuln={})",
                    skill.getId(), target.getUUID(), finalDamage, hpBefore, hpAfter, invulnBefore);
        }

        return hurtResult;
    }
}
