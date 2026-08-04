package com.ember.duality.element.skill;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Objects;

/**
 * Event hierarchy for elemental skill execution lifecycle. Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ElementSkillEvents {

    private ElementSkillEvents() {}

    public static abstract class SkillBaseEvent extends Event {
        private final ElementSkill skill;
        private final ElementSkillContext context;

        public SkillBaseEvent(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
            this.skill = Objects.requireNonNull(skill);
            this.context = Objects.requireNonNull(context);
        }

        public ElementSkill getSkill() { return skill; }
        public ElementSkillContext getContext() { return context; }
        public LivingEntity getCaster() { return context.caster(); }
    }

    /**
     * Cancelable event posted before a skill cast begins or completes.
     */
    @Cancelable
    public static class SkillPreCastEvent extends SkillBaseEvent {
        public SkillPreCastEvent(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
            super(skill, context);
        }
    }

    /**
     * Event posted when a skill is cast.
     */
    public static class SkillCastEvent extends SkillBaseEvent {
        public SkillCastEvent(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
            super(skill, context);
        }
    }

    /**
     * Event posted when a skill hits a target or list of targets.
     */
    public static class SkillHitEvent extends SkillBaseEvent {
        private final List<LivingEntity> targets;
        private final double damage;

        public SkillHitEvent(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context, @Nonnull List<LivingEntity> targets, double damage) {
            super(skill, context);
            this.targets = targets;
            this.damage = damage;
        }

        public List<LivingEntity> getTargets() { return targets; }
        public double getDamage() { return damage; }
    }

    /**
     * Event posted when a skill cast completes.
     */
    public static class SkillFinishedEvent extends SkillBaseEvent {
        private final ElementSkillResult result;

        public SkillFinishedEvent(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context, @Nonnull ElementSkillResult result) {
            super(skill, context);
            this.result = result;
        }

        public ElementSkillResult getSkillResult() { return result; }
    }

    /**
     * Event posted when a skill cooldown is applied or modified for an entity.
     */
    public static class SkillCooldownEvent extends Event {
        private final LivingEntity entity;
        private final ElementSkill skill;
        private final int cooldownTicks;

        public SkillCooldownEvent(@Nonnull LivingEntity entity, @Nonnull ElementSkill skill, int cooldownTicks) {
            this.entity = Objects.requireNonNull(entity);
            this.skill = Objects.requireNonNull(skill);
            this.cooldownTicks = cooldownTicks;
        }

        public LivingEntity getEntity() { return entity; }
        public ElementSkill getSkill() { return skill; }
        public int getCooldownTicks() { return cooldownTicks; }
    }
}
