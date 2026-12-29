package com.ember.duality.element.skill.effect;

import com.ember.duality.element.combat.ElementMatchupCalculator;
import com.ember.duality.element.monster.ElementalMonsterApi;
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
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} result=FAIL failureCode=NULL_TARGET reason=Target entity is null", skill.getId());
            return false;
        }
        if (!target.isAlive()) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=TARGET_DEAD reason=Target entity is dead", skill.getId(), target.getUUID());
            return false;
        }
        if (target.level().isClientSide()) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=CLIENT_SIDE_EXECUTION reason=Damage must execute on server", skill.getId(), target.getUUID());
            return false;
        }

        double dmg = baseDamage > 0.0 ? baseDamage : skill.getBaseDamage();
        if (dmg <= 0.0) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=ZERO_DAMAGE reason=Base damage is zero", skill.getId(), target.getUUID());
            return true;
        }

        // The Charm ladder, applied to the authored figure and nowhere else. This is the one place the
        // rung reaches a spell's outcome: the ladder previously moved only cooldown, mana and aura, so
        // all five rungs hit for the same number and an upgrade was invisible on a health bar. Applied
        // here rather than to finalDamage so everything below — equipment bonus, resistance, matchup,
        // aura vulnerability, falloff — still composes on top exactly as before, and a target immune to
        // the element stays immune at Masterwork. Inert for every cast carrying no Charm.
        dmg = context.scaledPower(dmg);

        double equipmentBonus = context.caster() != null ? EquipmentEffectEngine.skillDamageBonus(context.caster(), skill.getElementId()) : 0.0;
        double resonanceBonus = context.caster() instanceof net.minecraft.world.entity.player.Player p
                ? com.ember.duality.resonance.ResonanceBonuses.spellPowerBonus(p)
                : 0.0;
        double boosted = dmg * (1.0 + equipmentBonus + resonanceBonus);

        // Direct element-hit multiplier (excludes reactionMultiplier so bosses are not double-reduced).
        float resMult = ResistanceManager.calculateMultiplier(target, skill.getElementId());

        // Elemental Monster matchup. Inert for every target that is not one: a non-monster has no declared
        // element, so getElementPairMultiplier returns 1.0 and this multiplication changes nothing. Applied
        // here rather than in a handler of its own so monster damage runs through the same resistance and
        // hurt path as all other skill damage, and so reaction logic stays untouched in its own system.
        float matchupMult = ElementMatchupCalculator.getElementPairMultiplier(
                skill.getElementId(), ElementalMonsterApi.getElement(target));

        // Aura vulnerability: a soaked target takes Fire harder, a burning one takes Water harder. Not
        // arbitrated by the one-matchup-per-event marker below, and deliberately so — that marker exists
        // because the element-pair table and the alignment table answer the same question twice about the
        // same two combatants. This asks a different question, about a temporary status on the target, and it
        // is capped well under a matchup's doubling precisely so it can stack without dominating.
        float vulnerabilityMult = ElementMatchupCalculator.getAuraVulnerabilityMultiplier(
                target, skill.getElementId());

        // Distance from the epicentre, for the casts that have one. The stamp is put on the context by
        // whoever resolved the radial footprint, so this is inert for a single-target hit, a projectile
        // impact and a field pulse, and 1.0 at the centre of a blast — nothing that was not a radial
        // release changes. See RadialFalloff.
        double falloffMult = RadialFalloff.forTarget(context, target);

        // The amp window: while Overgrowth's roots (or a refraction, later) hold the target, the named
        // element lands harder. One window per target, owned by ReactionStateManager, and 1.0 for every
        // cast against a target without a matching open window — so this composes onto the stack above
        // rather than replacing any of it, and an immune target stays immune (resMult already zeroed it).
        float ampMult = com.ember.duality.element.reaction.ReactionStateManager.elementAmpMultiplier(target, skill.getElementId());

        float finalDamage = (float) (boosted * resMult * matchupMult * vulnerabilityMult * falloffMult * ampMult);

        if (finalDamage <= 0.0f) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} result=FAIL failureCode=IMMUNE reason=Target is immune to element (resMult={})", skill.getId(), target.getUUID(), resMult);
            return false;
        }

        // A one-shot window (Prism's refraction) is spent by the hit it amped; a fixed window
        // (Overgrowth's root) survives until its own expiry - consumeElementAmp tells them apart,
        // so this call is inert for every window but Prism's.
        if (ampMult != 1.0f) {
            com.ember.duality.element.reaction.ReactionStateManager.consumeElementAmp(target, skill.getElementId());
        }

        target.invulnerableTime = 0;
        LivingEntity caster = context.caster();
        net.minecraft.world.damagesource.DamageSource source = caster != null
                ? caster.damageSources().indirectMagic(caster, caster)
                : target.damageSources().magic();

        float hpBefore = target.getHealth();
        int invulnBefore = target.invulnerableTime;

        // hurt() fires the LivingHurtEvent that ElementCombatMatchupHandler answers with the alignment
        // matchup. That is a second matchup on the same hit, so when the element-pair table has already
        // scaled this one the marker stands it down: doubled once, not twice. Cleared unconditionally
        // afterwards, because a hit the handler never sees — an invulnerable target, a cancelled event —
        // must not leave the marker behind for the next one.
        if (matchupMult != 1.0f) {
            ElementMatchupCalculator.markPairMatchupApplied(target.getUUID());
        }
        boolean hurtResult;
        try {
            hurtResult = target.hurt(source, finalDamage);
        } finally {
            ElementMatchupCalculator.consumePairMatchupApplied(target.getUUID());
        }

        float hpAfter = target.getHealth();
        int invulnAfter = target.invulnerableTime;
        float healthDelta = hpBefore - hpAfter;

        if (hurtResult) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} damage={} hurtResult=true hpBefore={} hpAfter={} healthDelta={} damageSource={}",
                    skill.getId(), target.getUUID(), finalDamage, hpBefore, hpAfter, healthDelta, source.getMsgId());
        } else {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=DIRECT_DAMAGE_RESULT skill={} target={} damage={} result=FAIL failureCode=HURT_REJECTED reason=LivingEntity.hurt returned false (hpBefore={} hpAfter={} invuln={})",
                    skill.getId(), target.getUUID(), finalDamage, hpBefore, hpAfter, invulnBefore);
        }

        return hurtResult;
    }
}
