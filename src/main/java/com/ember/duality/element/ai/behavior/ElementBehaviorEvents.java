package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Event container for AI behavior execution, execution failures, and profile updates.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ElementBehaviorEvents {

    private ElementBehaviorEvents() {}

    /**
     * Fired BEFORE an AI behavior decision is executed on a target.
     * Cancelling this event prevents the behavior execution.
     */
    @Cancelable
    public static class BehaviorExecutionEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ElementDecision decision;
        private final ElementBehaviorProfile profile;

        public BehaviorExecutionEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision, @Nonnull ElementBehaviorProfile profile) {
            this.mob = mob;
            this.target = target;
            this.decision = decision;
            this.profile = profile;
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

        public ElementBehaviorProfile getProfile() {
            return profile;
        }
    }

    /**
     * Fired AFTER an AI behavior decision successfully executes.
     */
    public static class BehaviorExecutedEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ElementDecision decision;

        public BehaviorExecutedEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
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
     * Fired when an AI behavior execution fails.
     */
    public static class BehaviorFailedEvent extends Event {
        private final Mob mob;
        private final LivingEntity target;
        private final ElementDecision decision;
        private final String failureReason;

        public BehaviorFailedEvent(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision, @Nonnull String failureReason) {
            this.mob = mob;
            this.target = target;
            this.decision = decision;
            this.failureReason = failureReason;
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

        public String getFailureReason() {
            return failureReason;
        }
    }

    /**
     * Fired when a mob's active behavior profile is changed.
     */
    public static class BehaviorProfileChangedEvent extends Event {
        private final Mob mob;
        private final ElementBehaviorProfile previousProfile;
        private final ElementBehaviorProfile newProfile;

        public BehaviorProfileChangedEvent(@Nonnull Mob mob, @Nonnull ElementBehaviorProfile previousProfile, @Nonnull ElementBehaviorProfile newProfile) {
            this.mob = mob;
            this.previousProfile = previousProfile;
            this.newProfile = newProfile;
        }

        public Mob getMob() {
            return mob;
        }

        public ElementBehaviorProfile getPreviousProfile() {
            return previousProfile;
        }

        public ElementBehaviorProfile getNewProfile() {
            return newProfile;
        }
    }
}
