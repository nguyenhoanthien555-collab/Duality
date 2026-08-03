package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable definition of an artifact — a Curios-slot item providing
 * passive metadata effects. Actual effect execution is future work.
 */
public class ArtifactProfile {

    private final ResourceLocation artifactId;
    private final String displayName;
    private final String rarity;
    private final String description;
    private final String elementAffinity;
    private final List<String> effects;
    private final ArtifactOrigin origin;
    private final String curse;
    private final boolean stackable;
    private final Map<String, Object> config;

    private ArtifactProfile(Builder builder) {
        this.artifactId = builder.artifactId;
        this.displayName = builder.displayName;
        this.rarity = builder.rarity;
        this.description = builder.description;
        this.elementAffinity = builder.elementAffinity;
        this.effects = Collections.unmodifiableList(new ArrayList<>(builder.effects));
        this.origin = builder.origin;
        this.curse = builder.curse;
        this.stackable = builder.stackable;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getArtifactId() { return artifactId; }
    public String getDisplayName() { return displayName; }
    public String getRarity() { return rarity; }
    public String getDescription() { return description; }
    public String getElementAffinity() { return elementAffinity; }
    public List<String> getEffects() { return effects; }
    public ArtifactOrigin getOrigin() { return origin; }
    public String getCurse() { return curse; }
    public boolean isStackable() { return stackable; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation artifactId;
        private String displayName = "Unknown Artifact";
        private String rarity = "RARE";
        private String description = "";
        private String elementAffinity = "neutral";
        private final List<String> effects = new ArrayList<>();
        private ArtifactOrigin origin = ArtifactOrigin.CRAFTED;
        private String curse = "";
        private boolean stackable;
        private final Map<String, Object> config = new HashMap<>();

        public Builder artifactId(ResourceLocation id) { this.artifactId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder rarity(String r) { this.rarity = r; return this; }
        public Builder description(String d) { this.description = d; return this; }
        public Builder elementAffinity(String e) { this.elementAffinity = e; return this; }
        public Builder addEffect(String e) { this.effects.add(e); return this; }
        public Builder origin(ArtifactOrigin o) { this.origin = o; return this; }
        public Builder curse(String c) { this.curse = c; return this; }
        public Builder stackable(boolean s) { this.stackable = s; return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public ArtifactProfile build() {
            if (artifactId == null) throw new IllegalStateException("artifactId is required");
            return new ArtifactProfile(this);
        }
    }
}
