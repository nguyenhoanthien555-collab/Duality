package com.ember.duality.element.reaction;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Event container holding Forge events for the Elemental Reaction Engine.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ReactionEvents {

    private ReactionEvents() {}

    /**
     * Fired BEFORE an elemental reaction executes.
     * This event is {@link Cancelable}. Cancelling this event prevents the reaction from executing.
     */
    @Cancelable
    public static class ReactionPreEvent extends Event {
        private final LivingEntity entity;
        private final ReactionDefinition reaction;
        private final ReactionContext context;

        public ReactionPreEvent(LivingEntity entity, ReactionDefinition reaction, ReactionContext context) {
            this.entity = entity;
            this.reaction = reaction;
            this.context = context;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ReactionDefinition getReaction() {
            return reaction;
        }

        public ReactionContext getContext() {
            return context;
        }
    }

    /**
     * Fired AFTER an elemental reaction successfully triggers its executor.
     */
    public static class ReactionTriggeredEvent extends Event {
        private final LivingEntity entity;
        private final ReactionDefinition reaction;
        private final ReactionResult result;

        public ReactionTriggeredEvent(LivingEntity entity, ReactionDefinition reaction, ReactionResult result) {
            this.entity = entity;
            this.reaction = reaction;
            this.result = result;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ReactionDefinition getReaction() {
            return reaction;
        }

        public ReactionResult getReactionResult() {
            return result;
        }
    }

    /**
     * Fired AFTER reaction execution and affliction consumption cleanup finish completely.
     */
    public static class ReactionFinishedEvent extends Event {
        private final LivingEntity entity;
        private final ReactionDefinition reaction;
        private final ReactionResult result;

        public ReactionFinishedEvent(LivingEntity entity, ReactionDefinition reaction, ReactionResult result) {
            this.entity = entity;
            this.reaction = reaction;
            this.result = result;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ReactionDefinition getReaction() {
            return reaction;
        }

        public ReactionResult getReactionResult() {
            return result;
        }
    }
}
