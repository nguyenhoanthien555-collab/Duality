package com.ember.duality.element.reaction.effect;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.Collections;
import java.util.List;

/**
 * Event container holding Forge events for the Reaction Effect Engine.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ReactionEffectEvents {

    private ReactionEffectEvents() {}

    /**
     * Fired BEFORE an individual {@link ReactionEffect} is applied to a target entity.
     * This event is {@link Cancelable}. Cancelling skips application of this specific effect.
     */
    @Cancelable
    public static class ReactionEffectPreEvent extends Event {
        private final LivingEntity target;
        private final ReactionEffect effect;
        private final ReactionEffectContext context;

        public ReactionEffectPreEvent(LivingEntity target, ReactionEffect effect, ReactionEffectContext context) {
            this.target = target;
            this.effect = effect;
            this.context = context;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ReactionEffect getEffect() {
            return effect;
        }

        public ReactionEffectContext getContext() {
            return context;
        }
    }

    /**
     * Fired AFTER an individual {@link ReactionEffect} has been successfully applied to a target entity.
     */
    public static class ReactionEffectAppliedEvent extends Event {
        private final LivingEntity target;
        private final ReactionEffect effect;
        private final ReactionEffectContext context;

        public ReactionEffectAppliedEvent(LivingEntity target, ReactionEffect effect, ReactionEffectContext context) {
            this.target = target;
            this.effect = effect;
            this.context = context;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ReactionEffect getEffect() {
            return effect;
        }

        public ReactionEffectContext getContext() {
            return context;
        }
    }

    /**
     * Fired AFTER all reaction effects for a reaction execution batch complete.
     */
    public static class ReactionEffectFinishedEvent extends Event {
        private final LivingEntity target;
        private final List<ReactionEffect> appliedEffects;
        private final ReactionEffectContext context;

        public ReactionEffectFinishedEvent(LivingEntity target, List<ReactionEffect> appliedEffects, ReactionEffectContext context) {
            this.target = target;
            this.appliedEffects = Collections.unmodifiableList(appliedEffects);
            this.context = context;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public List<ReactionEffect> getAppliedEffects() {
            return appliedEffects;
        }

        public ReactionEffectContext getContext() {
            return context;
        }
    }
}
