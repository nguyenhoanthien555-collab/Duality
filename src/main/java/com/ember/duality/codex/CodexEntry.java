package com.ember.duality.codex;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Per-player runtime state for a single Codex entry.
 */
public class CodexEntry {

    private final String entryId;
    private final ResourceLocation category;
    private CodexDiscoveryState state;
    private final long unlockTimestamp;
    private final String sourceEvent;
    private final ThreatTier relatedThreatTier;
    private final UUID relatedEncounterId;

    private CodexEntry(Builder builder) {
        this.entryId = builder.entryId;
        this.category = builder.category;
        this.state = builder.state;
        this.unlockTimestamp = builder.unlockTimestamp;
        this.sourceEvent = builder.sourceEvent;
        this.relatedThreatTier = builder.relatedThreatTier;
        this.relatedEncounterId = builder.relatedEncounterId;
    }

    public String getEntryId() { return entryId; }
    public ResourceLocation getCategory() { return category; }
    public CodexDiscoveryState getState() { return state; }
    public long getUnlockTimestamp() { return unlockTimestamp; }
    public String getSourceEvent() { return sourceEvent; }
    public ThreatTier getRelatedThreatTier() { return relatedThreatTier; }
    public UUID getRelatedEncounterId() { return relatedEncounterId; }

    public void setState(CodexDiscoveryState state) { this.state = state; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String entryId;
        private ResourceLocation category = CodexCategory.CHRONICLE;
        private CodexDiscoveryState state = CodexDiscoveryState.UNKNOWN;
        private long unlockTimestamp;
        private String sourceEvent;
        private ThreatTier relatedThreatTier;
        private UUID relatedEncounterId;

        public Builder entryId(String id) { this.entryId = id; return this; }
        public Builder category(ResourceLocation c) { this.category = c; return this; }
        public Builder state(CodexDiscoveryState s) { this.state = s; return this; }
        public Builder unlockTimestamp(long t) { this.unlockTimestamp = t; return this; }
        public Builder sourceEvent(String s) { this.sourceEvent = s; return this; }
        public Builder relatedThreatTier(ThreatTier t) { this.relatedThreatTier = t; return this; }
        public Builder relatedEncounterId(UUID id) { this.relatedEncounterId = id; return this; }

        public CodexEntry build() {
            if (entryId == null) throw new IllegalStateException("entryId is required");
            return new CodexEntry(this);
        }
    }
}
