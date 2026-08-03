package com.ember.duality.boss;

import com.ember.duality.encounter.EncounterContext;
import com.ember.duality.presence.PresenceContext;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable runtime snapshot of a single boss instance.
 *
 * Contains everything needed to query a boss's current state:
 * who it is, where it is, what phase it's in, who's fighting it,
 * and how the fight is progressing. Read by HUD, music, VFX,
 * dialogue, loot, and achievement systems.
 *
 * Rebuilt on every state or phase transition. Never mutated in place.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §5 — Encounter Structure
 * 01_CORE_FRAMEWORK.md §6 — Data Ownership
 */
public class BossContext {

    private final UUID bossUuid;
    private final BossProfile profile;
    private final BossState state;
    private final ResourceLocation phase;
    private final float currentHp;
    private final float maxHp;
    private final UUID encounterId;
    private final ThreatTier threatTier;
    private final ResourceLocation presenceLevel;
    private final Set<UUID> participants;
    private final long elapsedTime;
    private final ResourceLocation dimension;
    private final BlockPos position;
    private final Map<String, Object> metadata;

    private BossContext(Builder builder) {
        this.bossUuid = builder.bossUuid;
        this.profile = builder.profile;
        this.state = builder.state;
        this.phase = builder.phase;
        this.currentHp = builder.currentHp;
        this.maxHp = builder.maxHp;
        this.encounterId = builder.encounterId;
        this.threatTier = builder.threatTier;
        this.presenceLevel = builder.presenceLevel;
        this.participants = Collections.unmodifiableSet(new HashSet<>(builder.participants));
        this.elapsedTime = builder.elapsedTime;
        this.dimension = builder.dimension;
        this.position = builder.position;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public UUID getBossUuid() { return bossUuid; }
    public BossProfile getProfile() { return profile; }
    public BossState getState() { return state; }
    public ResourceLocation getPhase() { return phase; }
    public float getCurrentHp() { return currentHp; }
    public float getMaxHp() { return maxHp; }
    public UUID getEncounterId() { return encounterId; }
    public ThreatTier getThreatTier() { return threatTier; }
    public ResourceLocation getPresenceLevel() { return presenceLevel; }
    public Set<UUID> getParticipants() { return participants; }
    public long getElapsedTime() { return elapsedTime; }
    public ResourceLocation getDimension() { return dimension; }
    public BlockPos getPosition() { return position; }

    public float getHpPercent() {
        return maxHp > 0 ? currentHp / maxHp : 0f;
    }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    /** Create a new Builder seeded from this context (for transitions). */
    public Builder toBuilder() {
        return new Builder()
                .bossUuid(this.bossUuid)
                .profile(this.profile)
                .state(this.state)
                .phase(this.phase)
                .currentHp(this.currentHp)
                .maxHp(this.maxHp)
                .encounterId(this.encounterId)
                .threatTier(this.threatTier)
                .presenceLevel(this.presenceLevel)
                .participants(this.participants)
                .elapsedTime(this.elapsedTime)
                .dimension(this.dimension)
                .position(this.position)
                .putAllMetadata(this.metadata);
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private UUID bossUuid;
        private BossProfile profile;
        private BossState state = BossState.IDLE;
        private ResourceLocation phase = BossPhase.PHASE_1;
        private float currentHp = 100f;
        private float maxHp = 100f;
        private UUID encounterId;
        private ThreatTier threatTier = ThreatTier.LEGENDARY;
        private ResourceLocation presenceLevel;
        private final Set<UUID> participants = new HashSet<>();
        private long elapsedTime;
        private ResourceLocation dimension;
        private BlockPos position = BlockPos.ZERO;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder bossUuid(UUID id) { this.bossUuid = id; return this; }
        public Builder profile(BossProfile p) { this.profile = p; return this; }
        public Builder state(BossState s) { this.state = s; return this; }
        public Builder phase(ResourceLocation p) { this.phase = p; return this; }
        public Builder currentHp(float hp) { this.currentHp = hp; return this; }
        public Builder maxHp(float hp) { this.maxHp = hp; return this; }
        public Builder encounterId(UUID id) { this.encounterId = id; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder presenceLevel(ResourceLocation l) { this.presenceLevel = l; return this; }
        public Builder addParticipant(UUID id) { this.participants.add(id); return this; }
        public Builder participants(Set<UUID> p) { this.participants.addAll(p); return this; }
        public Builder elapsedTime(long t) { this.elapsedTime = t; return this; }
        public Builder dimension(ResourceLocation d) { this.dimension = d; return this; }
        public Builder position(BlockPos p) { this.position = p; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }
        public Builder putAllMetadata(Map<String, Object> m) { this.metadata.putAll(m); return this; }

        public BossContext build() {
            if (bossUuid == null) throw new IllegalStateException("bossUuid is required");
            if (profile == null) throw new IllegalStateException("profile is required");
            return new BossContext(this);
        }
    }
}
