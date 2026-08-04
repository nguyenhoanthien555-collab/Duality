package com.ember.duality.element.resistance;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Event container holding Forge events for the Resistance / Immunity / Reaction Rules System.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ResistanceEvents {

    private ResistanceEvents() {}

    /**
     * Fired BEFORE checking resistance or immunity for an entity.
     * This event is {@link Cancelable}. Cancelling this event forces the check to treat the entity as immune.
     */
    @Cancelable
    public static class ResistanceCheckEvent extends Event {
        private final LivingEntity entity;
        private final ResourceLocation targetId;

        public ResistanceCheckEvent(LivingEntity entity, ResourceLocation targetId) {
            this.entity = entity;
            this.targetId = targetId;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ResourceLocation getTargetId() {
            return targetId;
        }
    }

    /**
     * Fired when evaluating whether a specific reaction is resisted or blocked on an entity.
     */
    public static class ReactionResistanceEvent extends Event {
        private final LivingEntity entity;
        private final ResourceLocation reactionId;
        private final boolean isBlocked;

        public ReactionResistanceEvent(LivingEntity entity, ResourceLocation reactionId, boolean isBlocked) {
            this.entity = entity;
            this.reactionId = reactionId;
            this.isBlocked = isBlocked;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ResourceLocation getReactionId() {
            return reactionId;
        }

        public boolean isBlocked() {
            return isBlocked;
        }
    }

    /**
     * Fired AFTER calculating the final multiplier for damage or elemental duration.
     */
    public static class MultiplierCalculatedEvent extends Event {
        private final LivingEntity entity;
        private final ResourceLocation targetId;
        private final float baseMultiplier;
        private final float finalMultiplier;

        public MultiplierCalculatedEvent(LivingEntity entity, ResourceLocation targetId, float baseMultiplier, float finalMultiplier) {
            this.entity = entity;
            this.targetId = targetId;
            this.baseMultiplier = baseMultiplier;
            this.finalMultiplier = finalMultiplier;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public ResourceLocation getTargetId() {
            return targetId;
        }

        public float getBaseMultiplier() {
            return baseMultiplier;
        }

        public float getFinalMultiplier() {
            return finalMultiplier;
        }
    }
}
