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
        if (target == null || !target.isAlive() || target.level().isClientSide()) return false;

        ResourceLocation targetElement = elementId != null ? elementId : skill.getElementId();
        return ElementManager.applyElement(
                target,
                targetElement,
                durationTicks,
                intensity,
                AfflictionSource.ability(context.caster().getUUID(), skill.getId())
        );
    }
}
