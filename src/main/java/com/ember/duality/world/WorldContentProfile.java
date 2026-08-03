package com.ember.duality.world;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Metadata profile for any external world content (boss, dungeon, structure, biome, dimension).
 * Maps external content to Duality system references — loot tags, codex entries, alignment affinity.
 * Does NOT contain gameplay logic. Pure metadata bridge.
 */
public class WorldContentProfile {

    private final ResourceLocation contentId;
    private final String displayName;
    private final String originMod;
    private final WorldContentType type;
    private final String alignmentAffinity;
    private final String difficulty;
    private final Set<String> lootTags;
    private final Set<String> artifactTags;
    private final Set<String> relicTags;
    private final String codexEntryId;
    private final String progressionKey;
    private final boolean enabled;
    private final Map<String, Object> config;

    private WorldContentProfile(Builder builder) {
        this.contentId = builder.contentId;
        this.displayName = builder.displayName;
        this.originMod = builder.originMod;
        this.type = builder.type;
        this.alignmentAffinity = builder.alignmentAffinity;
        this.difficulty = builder.difficulty;
        this.lootTags = Collections.unmodifiableSet(new HashSet<>(builder.lootTags));
        this.artifactTags = Collections.unmodifiableSet(new HashSet<>(builder.artifactTags));
        this.relicTags = Collections.unmodifiableSet(new HashSet<>(builder.relicTags));
        this.codexEntryId = builder.codexEntryId;
        this.progressionKey = builder.progressionKey;
        this.enabled = builder.enabled;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getContentId() { return contentId; }
    public String getDisplayName() { return displayName; }
    public String getOriginMod() { return originMod; }
    public WorldContentType getType() { return type; }
    public String getAlignmentAffinity() { return alignmentAffinity; }
    public String getDifficulty() { return difficulty; }
    public Set<String> getLootTags() { return lootTags; }
    public Set<String> getArtifactTags() { return artifactTags; }
    public Set<String> getRelicTags() { return relicTags; }
    public String getCodexEntryId() { return codexEntryId; }
    public String getProgressionKey() { return progressionKey; }
    public boolean isEnabled() { return enabled; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation contentId;
        private String displayName = "Unknown";
        private String originMod = "minecraft";
        private WorldContentType type = WorldContentType.BOSS;
        private String alignmentAffinity = "NONE";
        private String difficulty = "NORMAL";
        private final Set<String> lootTags = new HashSet<>();
        private final Set<String> artifactTags = new HashSet<>();
        private final Set<String> relicTags = new HashSet<>();
        private String codexEntryId;
        private String progressionKey;
        private boolean enabled = true;
        private final Map<String, Object> config = new HashMap<>();

        public Builder contentId(ResourceLocation id) { this.contentId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder originMod(String m) { this.originMod = m; return this; }
        public Builder type(WorldContentType t) { this.type = t; return this; }
        public Builder alignmentAffinity(String a) { this.alignmentAffinity = a; return this; }
        public Builder difficulty(String d) { this.difficulty = d; return this; }
        public Builder addLootTag(String t) { this.lootTags.add(t); return this; }
        public Builder addArtifactTag(String t) { this.artifactTags.add(t); return this; }
        public Builder addRelicTag(String t) { this.relicTags.add(t); return this; }
        public Builder codexEntryId(String id) { this.codexEntryId = id; return this; }
        public Builder progressionKey(String k) { this.progressionKey = k; return this; }
        public Builder enabled(boolean e) { this.enabled = e; return this; }

        public WorldContentProfile build() {
            if (contentId == null) throw new IllegalStateException("contentId is required");
            return new WorldContentProfile(this);
        }
    }
}
