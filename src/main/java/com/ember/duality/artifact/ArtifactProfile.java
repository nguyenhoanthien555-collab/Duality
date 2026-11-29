package com.ember.duality.artifact;

import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.effect.EquipmentEffect;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Immutable definition of an artifact — a Curios-slot item providing passive and triggered
 * behaviour.
 *
 * <p>This profile is authoritative: the engine reads behaviour from {@link #getEquipmentEffects()}
 * and nowhere else. Legacy string ids in {@link #getEffects()} remain supported and are resolved
 * into typed effects at registration time.
 */
public class ArtifactProfile implements EquipmentProfile {

    private final ResourceLocation artifactId;
    private final String displayName;
    private final String rarity;
    private final String description;
    private final String elementAffinity;
    private final List<String> effects;
    private final List<EquipmentEffect> equipmentEffects;
    private final ArtifactOrigin origin;
    private final String source;
    private final AlignmentWeight alignmentWeight;
    private final String curse;

    private ArtifactProfile(Builder builder) {
        this.artifactId = builder.artifactId;
        this.displayName = builder.displayName;
        this.rarity = builder.rarity;
        this.description = builder.description;
        this.elementAffinity = builder.elementAffinity;
        this.effects = Collections.unmodifiableList(new ArrayList<>(builder.effects));
        this.equipmentEffects = Collections.unmodifiableList(new ArrayList<>(builder.equipmentEffects));
        this.origin = builder.origin;
        this.source = builder.source;
        this.alignmentWeight = builder.alignmentWeight;
        this.curse = builder.curse;
    }

    public ResourceLocation getArtifactId() { return artifactId; }
    public String getRarity() { return rarity; }
    public String getElementAffinity() { return elementAffinity; }
    public List<String> getEffects() { return effects; }
    public ArtifactOrigin getOrigin() { return origin; }

    /** Specific provenance ("Boss: Warden", "End City"). Empty falls back to the origin category. */
    public String getSource() { return source == null ? "" : source; }

    @Nonnull
    @Override
    public String getCurse() { return curse == null ? "" : curse; }

    @Nonnull
    @Override
    public ResourceLocation getEquipmentId() { return artifactId; }

    @Nonnull
    @Override
    public String getDisplayName() { return displayName; }

    @Nonnull
    @Override
    public List<EquipmentEffect> getEquipmentEffects() { return equipmentEffects; }

    @Nonnull
    @Override
    public String getDescription() { return description == null ? "" : description; }

    @Nonnull
    @Override
    public String getAffinity() { return elementAffinity == null ? "neutral" : elementAffinity; }

    @Nonnull
    @Override
    public AlignmentWeight alignmentWeight() {
        return alignmentWeight == null ? AlignmentWeight.NONE : alignmentWeight;
    }

    /** Prefers the specific source over the broad category, matching RelicProfile's behaviour. */
    @Nonnull
    @Override
    public String getOriginLabel() {
        if (source != null && !source.isEmpty()) {
            return source;
        }
        return origin == null ? "" : switch (origin) {
            case CRAFTED -> "Crafted";
            case DUNGEON -> "Dungeon Loot";
            case BOSS -> "Boss Drop";
        };
    }

    /**
     * Artifacts describe their behaviour through their effect list rather than a summary string, so
     * the tooltip renders each effect instead. Returning empty keeps the summary line off the
     * tooltip rather than printing a placeholder.
     */
    @Nonnull
    @Override
    public String getPassiveSummary() { return ""; }

    public boolean hasCurse() { return curse != null && !curse.isEmpty(); }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation artifactId;
        private String displayName = "Unknown Artifact";
        private String rarity = "RARE";
        private String description = "";
        private String elementAffinity = "neutral";
        private final List<String> effects = new ArrayList<>();
        private final List<EquipmentEffect> equipmentEffects = new ArrayList<>();
        private ArtifactOrigin origin = ArtifactOrigin.CRAFTED;
        private String source = "";
        private AlignmentWeight alignmentWeight = AlignmentWeight.NONE;
        private String curse = "";

        public Builder artifactId(ResourceLocation id) { this.artifactId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder rarity(String r) { this.rarity = r; return this; }
        public Builder description(String d) { this.description = d; return this; }
        public Builder elementAffinity(String e) { this.elementAffinity = e; return this; }
        public Builder addEffect(String e) { this.effects.add(e); return this; }
        public Builder addEquipmentEffect(EquipmentEffect e) { this.equipmentEffects.add(e); return this; }
        public Builder origin(ArtifactOrigin o) { this.origin = o; return this; }
        public Builder source(String s) { this.source = s; return this; }
        public Builder alignmentWeight(AlignmentWeight w) { this.alignmentWeight = w; return this; }
        public Builder curse(String c) { this.curse = c; return this; }

        public ArtifactProfile build() {
            if (artifactId == null) throw new IllegalStateException("artifactId is required");
            return new ArtifactProfile(this);
        }
    }
}
