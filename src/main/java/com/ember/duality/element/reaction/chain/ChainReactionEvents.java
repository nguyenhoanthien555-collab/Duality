package com.ember.duality.element.reaction.chain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Event container holding Forge events for the Chain Reaction Engine.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ChainReactionEvents {

    private ChainReactionEvents() {}

    /**
     * Fired BEFORE a new reaction chain begins processing.
     * This event is {@link Cancelable}. Cancelling prevents the chain reaction from starting.
     */
    @Cancelable
    public static class ChainReactionStartedEvent extends Event {
        private final LivingEntity target;
        private final UUID chainId;
        private final ChainReactionNode rootNode;

        public ChainReactionStartedEvent(LivingEntity target, UUID chainId, ChainReactionNode rootNode) {
            this.target = target;
            this.chainId = chainId;
            this.rootNode = rootNode;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public UUID getChainId() {
            return chainId;
        }

        public ChainReactionNode getRootNode() {
            return rootNode;
        }
    }

    /**
     * Fired AFTER an individual step in a reaction chain executes.
     */
    public static class ChainReactionStepEvent extends Event {
        private final LivingEntity target;
        private final ChainReactionContext context;
        private final ChainReactionRule rule;

        public ChainReactionStepEvent(LivingEntity target, ChainReactionContext context, ChainReactionRule rule) {
            this.target = target;
            this.context = context;
            this.rule = rule;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public ChainReactionContext getContext() {
            return context;
        }

        public ChainReactionRule getRule() {
            return rule;
        }
    }

    /**
     * Fired AFTER a reaction chain terminates (via depth limit, activation count, cancellation, or natural end).
     */
    public static class ChainReactionFinishedEvent extends Event {
        private final LivingEntity target;
        private final UUID chainId;
        private final int totalSteps;
        private final String reason;

        public ChainReactionFinishedEvent(LivingEntity target, UUID chainId, int totalSteps, String reason) {
            this.target = target;
            this.chainId = chainId;
            this.totalSteps = totalSteps;
            this.reason = reason;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public UUID getChainId() {
            return chainId;
        }

        public int getTotalSteps() {
            return totalSteps;
        }

        public String getReason() {
            return reason;
        }
    }
}
