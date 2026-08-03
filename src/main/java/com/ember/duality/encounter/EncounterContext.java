package com.ember.duality.encounter;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.*;

/**
 * Immutable context object containing everything an encounter needs.
 *
 * Created when an encounter begins. Read by all encounter participants.
 * Extensible through the metadata map for future encounter types.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 05_ENCOUNTER_FRAMEWORK.md §3 — Encounter Lifecycle
 */
public class EncounterContext {

    private final UUID encounterId;
    private final ResourceLocation encounterType;
    private final ThreatTier threatTier;
    private final BlockPos origin;
    private final ResourceLocation dimension;
    private final long startTime;
    private final Set<UUID> participantIds;
    private final Set<UUID> entityIds;
    private final Map<String, Object> metadata;

    private EncounterContext(Builder builder) {
        this.encounterId = builder.encounterId;
        this.encounterType = builder.encounterType;
        this.threatTier = builder.threatTier;
        this.origin = builder.origin;
        this.dimension = builder.dimension;
        this.startTime = builder.startTime;
        this.participantIds = Collections.unmodifiableSet(new HashSet<>(builder.participantIds));
        this.entityIds = Collections.unmodifiableSet(new HashSet<>(builder.entityIds));
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public UUID getEncounterId() { return encounterId; }
    public ResourceLocation getEncounterType() { return encounterType; }
    public ThreatTier getThreatTier() { return threatTier; }
    public BlockPos getOrigin() { return origin; }
    public ResourceLocation getDimension() { return dimension; }
    public long getStartTime() { return startTime; }
    public Set<UUID> getParticipantIds() { return participantIds; }
    public Set<UUID> getEntityIds() { return entityIds; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object value = metadata.get(key);
        if (type.isInstance(value)) return (T) value;
        return null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private UUID encounterId = UUID.randomUUID();
        private ResourceLocation encounterType = new ResourceLocation("duality", "generic");
        private ThreatTier threatTier = ThreatTier.COMMON;
        private BlockPos origin = BlockPos.ZERO;
        private ResourceLocation dimension = Level.OVERWORLD.location();
        private long startTime = System.currentTimeMillis();
        private final Set<UUID> participantIds = new HashSet<>();
        private final Set<UUID> entityIds = new HashSet<>();
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder encounterId(UUID id) { this.encounterId = id; return this; }
        public Builder encounterType(ResourceLocation type) { this.encounterType = type; return this; }
        public Builder threatTier(ThreatTier tier) { this.threatTier = tier; return this; }
        public Builder origin(BlockPos pos) { this.origin = pos; return this; }
        public Builder dimension(ResourceLocation dim) { this.dimension = dim; return this; }
        public Builder startTime(long time) { this.startTime = time; return this; }
        public Builder addParticipant(UUID id) { this.participantIds.add(id); return this; }
        public Builder addEntity(UUID id) { this.entityIds.add(id); return this; }
        public Builder putMetadata(String key, Object value) { this.metadata.put(key, value); return this; }

        public EncounterContext build() { return new EncounterContext(this); }
    }
}
