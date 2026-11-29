package com.ember.duality.element;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.Collections;
import java.util.List;

/**
 * Event container holding all custom Forge events for the Duality Elemental System.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ElementEvents {

    private ElementEvents() {}

    public enum RemovalReason {
        MANUAL,
        CLEARED,
        DEATH,
        REPLACEMENT,
        EXPIRED
    }

    public enum RefreshType {
        DURATION,
        STACK,
        INTENSITY,
        FULL
    }

    public enum ClearReason {
        MANUAL,
        DEATH,
        DISPLACEMENT
    }

    /**
     * Fired BEFORE an element affliction is applied to an entity.
     * This event is {@link Cancelable}. Cancelling this event prevents the elemental application.
     */
    @Cancelable
    public static class ElementApplying extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot proposedSnapshot;
        private final AfflictionSource source;
        private final boolean isReplacement;

        public ElementApplying(LivingEntity entity, AfflictionSnapshot proposedSnapshot, AfflictionSource source, boolean isReplacement) {
            this.entity = entity;
            this.proposedSnapshot = proposedSnapshot;
            this.source = source;
            this.isReplacement = isReplacement;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getProposedSnapshot() {
            return proposedSnapshot;
        }

        public AfflictionSource getSource() {
            return source;
        }

        public boolean isReplacement() {
            return isReplacement;
        }
    }

    /**
     * Fired AFTER an element affliction has been successfully applied to an entity.
     * This event is NOT cancelable (the element is already applied).
     */
    public static class ElementApplied extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot snapshot;
        private final AfflictionSource source;
        private final boolean isReplacement;

        public ElementApplied(LivingEntity entity, AfflictionSnapshot snapshot, AfflictionSource source, boolean isReplacement) {
            this.entity = entity;
            this.snapshot = snapshot;
            this.source = source;
            this.isReplacement = isReplacement;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getSnapshot() {
            return snapshot;
        }

        public AfflictionSource getSource() {
            return source;
        }

        public boolean isReplacement() {
            return isReplacement;
        }
    }

    /**
     * Fired when an elemental affliction is removed manually or due to entity death/clear.
     */
    public static class ElementRemoved extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot snapshot;
        private final RemovalReason reason;

        public ElementRemoved(LivingEntity entity, AfflictionSnapshot snapshot, RemovalReason reason) {
            this.entity = entity;
            this.snapshot = snapshot;
            this.reason = reason;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getSnapshot() {
            return snapshot;
        }

        public RemovalReason getReason() {
            return reason;
        }
    }

    /**
     * Fired when an elemental affliction's remaining duration reaches 0 and naturally expires.
     */
    public static class ElementExpired extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot snapshot;

        public ElementExpired(LivingEntity entity, AfflictionSnapshot snapshot) {
            this.entity = entity;
            this.snapshot = snapshot;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getSnapshot() {
            return snapshot;
        }
    }

    /**
     * Fired when an active elemental affliction is refreshed (duration reset, stack added, or intensity modified).
     */
    public static class ElementRefreshed extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot oldSnapshot;
        private final AfflictionSnapshot newSnapshot;
        private final RefreshType refreshType;
        private final AfflictionSource source;

        public ElementRefreshed(LivingEntity entity, AfflictionSnapshot oldSnapshot, AfflictionSnapshot newSnapshot, RefreshType refreshType, AfflictionSource source) {
            this.entity = entity;
            this.oldSnapshot = oldSnapshot;
            this.newSnapshot = newSnapshot;
            this.refreshType = refreshType;
            this.source = source != null ? source : AfflictionSource.unknown();
        }

        public ElementRefreshed(LivingEntity entity, AfflictionSnapshot oldSnapshot, AfflictionSnapshot newSnapshot, RefreshType refreshType) {
            this(entity, oldSnapshot, newSnapshot, refreshType, AfflictionSource.unknown());
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getOldSnapshot() {
            return oldSnapshot;
        }

        public AfflictionSnapshot getNewSnapshot() {
            return newSnapshot;
        }

        public RefreshType getRefreshType() {
            return refreshType;
        }

        public AfflictionSource getSource() {
            return source;
        }
    }

    /**
     * Fired when all elemental afflictions are cleared in bulk from an entity.
     */
    public static class ElementsCleared extends Event {
        private final LivingEntity entity;
        private final List<AfflictionSnapshot> clearedAfflictions;
        private final ClearReason reason;

        public ElementsCleared(LivingEntity entity, List<AfflictionSnapshot> clearedAfflictions, ClearReason reason) {
            this.entity = entity;
            this.clearedAfflictions = Collections.unmodifiableList(clearedAfflictions);
            this.reason = reason;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public List<AfflictionSnapshot> getClearedAfflictions() {
            return clearedAfflictions;
        }

        public ClearReason getReason() {
            return reason;
        }
    }

    /**
     * Fired BEFORE an elemental affliction ticks on an entity.
     * This event is {@link Cancelable}. Cancelling this event skips tick processing for this element for 1 tick.
     */
    @Cancelable
    public static class ElementTicking extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot snapshot;

        public ElementTicking(LivingEntity entity, AfflictionSnapshot snapshot) {
            this.entity = entity;
            this.snapshot = snapshot;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getSnapshot() {
            return snapshot;
        }
    }

    /**
     * Fired AFTER an elemental affliction ticks on an entity.
     */
    public static class ElementTicked extends Event {
        private final LivingEntity entity;
        private final AfflictionSnapshot snapshot;
        private final com.ember.duality.element.tick.TickResult result;

        public ElementTicked(LivingEntity entity, AfflictionSnapshot snapshot, com.ember.duality.element.tick.TickResult result) {
            this.entity = entity;
            this.snapshot = snapshot;
            this.result = result;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public AfflictionSnapshot getSnapshot() {
            return snapshot;
        }

        public com.ember.duality.element.tick.TickResult getTickResult() {
            return result;
        }
    }
}
