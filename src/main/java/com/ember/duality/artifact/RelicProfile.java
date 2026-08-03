package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable definition of a relic — a powerful Curios-slot item,
 * stronger than artifacts, often sourced from boss rewards.
 * Effects are metadata only in this sprint.
 */
public class RelicProfile {

    private final ResourceLocation relicId;
    private final String name;
    private final String rarity;
    private final String passiveEffect;
    private final String source;
    private final RelicOrigin origin;
    private final List<String> effects;
    private final Map<String, Object> config;

    private RelicProfile(Builder builder) {
        this.relicId = builder.relicId;
        this.name = builder.name;
        this.rarity = builder.rarity;
        this.passiveEffect = builder.passiveEffect;
        this.source = builder.source;
        this.origin = builder.origin;
        this.effects = Collections.unmodifiableList(new ArrayList<>(builder.effects));
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getRelicId() { return relicId; }
    public String getName() { return name; }
    public String getRarity() { return rarity; }
    public String getPassiveEffect() { return passiveEffect; }
    public String getSource() { return source; }
    public RelicOrigin getOrigin() { return origin; }
    public List<String> getEffects() { return effects; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation relicId;
        private String name = "Unknown Relic";
        private String rarity = "EPIC";
        private String passiveEffect = "";
        private String source = "";
        private RelicOrigin origin = RelicOrigin.BOSS;
        private final List<String> effects = new ArrayList<>();
        private final Map<String, Object> config = new HashMap<>();

        public Builder relicId(ResourceLocation id) { this.relicId = id; return this; }
        public Builder name(String n) { this.name = n; return this; }
        public Builder rarity(String r) { this.rarity = r; return this; }
        public Builder passiveEffect(String e) { this.passiveEffect = e; return this; }
        public Builder source(String s) { this.source = s; return this; }
        public Builder origin(RelicOrigin o) { this.origin = o; return this; }
        public Builder addEffect(String e) { this.effects.add(e); return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public RelicProfile build() {
            if (relicId == null) throw new IllegalStateException("relicId is required");
            return new RelicProfile(this);
        }
    }
}
