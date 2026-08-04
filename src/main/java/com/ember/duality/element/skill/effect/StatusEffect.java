package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Skill effect applying potion MobEffectInstance status effects to target entities.
 */
public final class StatusEffect implements SkillEffect {

    private final ResourceLocation effectId;
    private final int durationTicks;
    private final int amplifier;

    public StatusEffect(@Nonnull ResourceLocation effectId, int durationTicks, int amplifier) {
        this.effectId = Objects.requireNonNull(effectId, "Effect ID cannot be null");
        this.durationTicks = Math.max(20, durationTicks);
        this.amplifier = Math.max(0, amplifier);
    }

    public ResourceLocation getEffectId() { return effectId; }
    public int getDurationTicks() { return durationTicks; }
    public int getAmplifier() { return amplifier; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.STATUS;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) return false;

        MobEffect mobEffect = BuiltInRegistries.MOB_EFFECT.get(effectId);
        if (mobEffect != null) {
            target.addEffect(new MobEffectInstance(mobEffect, durationTicks, amplifier));
        }
        return true;
    }
}
