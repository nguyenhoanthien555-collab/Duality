package com.ember.duality.element.ai;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Event container for Elemental AI evaluation, decision filtering, and reaction preference events.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ElementAiEvents {

    private ElementAiEvents() {}

    /**
     * Fired BEFORE an AI mob selects an element decision.
     * Cancelling this event prevents the AI from using the chosen element.
     */
    @Cancelable
    public static class ElementDecisionEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ElementDecision decision;

        public ElementDecisionEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
            this.mob = mob;
            this.target = target;
            this.decision = decision;
        }

        public Mob getMob() {
            return mob;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ElementDecision getDecision() {
            return decision;
        }
    }

    /**
     * Fired AFTER an AI mob successfully chooses an element.
     */
    public static class ElementChosenEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ElementDecision decision;

        public ElementChosenEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
            this.mob = mob;
            this.target = target;
            this.decision = decision;
        }

        public Mob getMob() {
            return mob;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ElementDecision getDecision() {
            return decision;
        }
    }

    /**
     * Fired when an AI mob prioritizes a specific reaction path.
     */
    public static class ReactionPreferredEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ResourceLocation preferredElement;
        private final ResourceLocation targetAffliction;

        public ReactionPreferredEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ResourceLocation preferredElement, @Nonnull ResourceLocation targetAffliction) {
            this.mob = mob;
            this.target = target;
            this.preferredElement = preferredElement;
            this.targetAffliction = targetAffliction;
        }

        public Mob getMob() {
            return mob;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ResourceLocation getPreferredElement() {
            return preferredElement;
        }

        public ResourceLocation getTargetAffliction() {
            return targetAffliction;
        }
    }
}
