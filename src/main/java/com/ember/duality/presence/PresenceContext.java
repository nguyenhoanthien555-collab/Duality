package com.ember.duality.presence;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * Immutable context describing a presence in the world.
 *
 * Created when a significant entity spawns or an encounter begins.
 * Consumed by World Events, Sound Design, VFX, and UI systems to
 * determine what environmental effects to produce.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 04_THREAT_FRAMEWORK.md §7 — Presence Framework
 * 08_WORLD_EVENTS.md §5 — Environmental Changes
 */
public class PresenceContext {

    private final UUID presenceId;
    private final PresenceLevel level;
    private final ThreatTier threatTier;
    private final UUID sourceEntityId;
    private final UUID encounterId;
    private final BlockPos origin;
    private final ResourceLocation dimension;
    private final double radius;
    private final long createdAt;
    private final Map<String, Object> metadata;

    private PresenceContext(Builder builder) {
        this.presenceId = builder.presenceId;
        this.level = builder.level;
        this.threatTier = builder.threatTier;
        this.sourceEntityId = builder.sourceEntityId;
        this.encounterId = builder.encounterId;
        this.origin = builder.origin;
        this.dimension = builder.dimension;
        this.radius = builder.radius;
        this.createdAt = builder.createdAt;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public UUID getPresenceId() { return presenceId; }
    public PresenceLevel getLevel() { return level; }
    public ThreatTier getThreatTier() { return threatTier; }
    public UUID getSourceEntityId() { return sourceEntityId; }
    public UUID getEncounterId() { return encounterId; }
    public BlockPos getOrigin() { return origin; }
    public ResourceLocation getDimension() { return dimension; }
    public double getRadius() { return radius; }
    public long getCreatedAt() { return createdAt; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object value = metadata.get(key);
        if (type.isInstance(value)) return (T) value;
        return null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private UUID presenceId = UUID.randomUUID();
        private PresenceLevel level = PresenceLevel.CALM;
        private ThreatTier threatTier = ThreatTier.COMMON;
        private UUID sourceEntityId;
        private UUID encounterId;
        private BlockPos origin = BlockPos.ZERO;
        private ResourceLocation dimension = new ResourceLocation("overworld");
        private double radius = 32.0;
        private long createdAt = System.currentTimeMillis();
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder presenceId(UUID id) { this.presenceId = id; return this; }
        public Builder level(PresenceLevel l) { this.level = l; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder sourceEntity(LivingEntity e) { this.sourceEntityId = e.getUUID(); return this; }
        public Builder encounterId(UUID id) { this.encounterId = id; return this; }
        public Builder origin(BlockPos pos) { this.origin = pos; return this; }
        public Builder dimension(ResourceLocation dim) { this.dimension = dim; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder createdAt(long time) { this.createdAt = time; return this; }
        public Builder putMetadata(String key, Object value) { this.metadata.put(key, value); return this; }

        public PresenceContext build() { return new PresenceContext(this); }
    }
}
