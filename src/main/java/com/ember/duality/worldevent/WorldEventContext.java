package com.ember.duality.worldevent;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable context describing a world event.
 *
 * Contains everything a world event needs to coordinate across
 * multiple systems: where, when, what triggered it, and what
 * Threat level is involved.
 *
 * Extensible through metadata for future event-specific data.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 08_WORLD_EVENTS.md §4 — Global Events
 */
public class WorldEventContext {

    private final UUID eventId;
    private final ResourceLocation eventType;
    private final WorldEventState state;
    private final UUID encounterId;
    private final UUID presenceId;
    private final ThreatTier threatTier;
    private final ResourceLocation dimension;
    private final BlockPos center;
    private final double radius;
    private final long startTime;
    private final Map<String, Object> metadata;

    private WorldEventContext(Builder builder) {
        this.eventId = builder.eventId;
        this.eventType = builder.eventType;
        this.state = builder.state;
        this.encounterId = builder.encounterId;
        this.presenceId = builder.presenceId;
        this.threatTier = builder.threatTier;
        this.dimension = builder.dimension;
        this.center = builder.center;
        this.radius = builder.radius;
        this.startTime = builder.startTime;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public UUID getEventId() { return eventId; }
    public ResourceLocation getEventType() { return eventType; }
    public WorldEventState getState() { return state; }
    public UUID getEncounterId() { return encounterId; }
    public UUID getPresenceId() { return presenceId; }
    public ThreatTier getThreatTier() { return threatTier; }
    public ResourceLocation getDimension() { return dimension; }
    public BlockPos getCenter() { return center; }
    public double getRadius() { return radius; }
    public long getStartTime() { return startTime; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private UUID eventId = UUID.randomUUID();
        private ResourceLocation eventType = new ResourceLocation("duality", "generic");
        private WorldEventState state = WorldEventState.INACTIVE;
        private UUID encounterId;
        private UUID presenceId;
        private ThreatTier threatTier = ThreatTier.COMMON;
        private ResourceLocation dimension = new ResourceLocation("overworld");
        private BlockPos center = BlockPos.ZERO;
        private double radius = 64.0;
        private long startTime;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder eventId(UUID id) { this.eventId = id; return this; }
        public Builder eventType(ResourceLocation t) { this.eventType = t; return this; }
        public Builder state(WorldEventState s) { this.state = s; return this; }
        public Builder encounterId(UUID id) { this.encounterId = id; return this; }
        public Builder presenceId(UUID id) { this.presenceId = id; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder dimension(ResourceLocation d) { this.dimension = d; return this; }
        public Builder center(BlockPos c) { this.center = c; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder startTime(long t) { this.startTime = t; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public WorldEventContext build() { return new WorldEventContext(this); }
    }
}
