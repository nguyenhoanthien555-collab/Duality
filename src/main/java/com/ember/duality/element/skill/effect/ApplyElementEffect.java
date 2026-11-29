package com.ember.duality.element.skill.effect;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Skill effect that applies an elemental affliction to the target entity.
 */
public final class ApplyElementEffect implements SkillEffect {

    private final ResourceLocation elementId;
    private final int durationTicks;
    private final int intensity;

    public ApplyElementEffect(@Nonnull ResourceLocation elementId, int durationTicks, int intensity) {
        this.elementId = Objects.requireNonNull(elementId, "Element ID cannot be null");
        this.durationTicks = Math.max(20, durationTicks);
        this.intensity = Math.max(1, intensity);
    }

    public ResourceLocation getElementId() { return elementId; }
    public int getDurationTicks() { return durationTicks; }
    public int getIntensity() { return intensity; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.APPLY_ELEMENT;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (target == null) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_APPLY_RESULT skill={} result=FAIL failureCode=NULL_TARGET reason=Target entity is null", skill.getId());
            return false;
        }
        if (!target.isAlive()) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_APPLY_RESULT skill={} target={} result=FAIL failureCode=TARGET_DEAD reason=Target entity is dead", skill.getId(), target.getUUID());
            return false;
        }
        if (target.level().isClientSide()) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_APPLY_RESULT skill={} target={} result=FAIL failureCode=CLIENT_SIDE_EXECUTION reason=State mutation must execute on server", skill.getId(), target.getUUID());
            return false;
        }

        ResourceLocation targetElement = elementId != null ? elementId : skill.getElementId();
        int scaledDuration = Math.max(20, (int) Math.round(durationTicks * context.getApplicationDurationMultiplier()));
        int scaledIntensity = intensity + context.getApplicationIntensityBonus();
        AfflictionSource source = context.caster() != null
                ? AfflictionSource.ability(context.caster().getUUID(), skill.getId())
                : AfflictionSource.environment(skill.getId());

        boolean applied = ElementManager.applyElement(
                target,
                targetElement,
                scaledDuration,
                scaledIntensity,
                source
        );

        if (applied) {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_APPLY_RESULT target={} element={} result=APPLIED duration={} intensity={}",
                    target.getUUID(), targetElement, scaledDuration, scaledIntensity);
        } else {
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_APPLY_RESULT target={} element={} result=FAIL failureCode=STORAGE_REJECTED reason=ElementManager.applyElement returned false",
                    target.getUUID(), targetElement);
        }

        return applied;
    }
}
