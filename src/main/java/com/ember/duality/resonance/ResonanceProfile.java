package com.ember.duality.resonance;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Defines an equipment resonance set — a combination of items that
 * produces bonus effects when all are equipped simultaneously.
 */
public class ResonanceProfile {

    private final ResourceLocation resonanceId;
    private final String displayName;
    private final String description;
    private final Set<ResourceLocation> requiredItems;
    private final List<String> bonusEffects;
    private final boolean hidden;
    private final boolean dynamic;
    private final Map<String, Object> config;

    private ResonanceProfile(Builder builder) {
        this.resonanceId = builder.resonanceId;
        this.displayName = builder.displayName;
        this.description = builder.description;
        this.requiredItems = Collections.unmodifiableSet(new HashSet<>(builder.requiredItems));
        this.bonusEffects = Collections.unmodifiableList(new ArrayList<>(builder.bonusEffects));
        this.hidden = builder.hidden;
        this.dynamic = builder.dynamic;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getResonanceId() { return resonanceId; }
    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }
    public Set<ResourceLocation> getRequiredItems() { return requiredItems; }
    public List<String> getBonusEffects() { return bonusEffects; }
    public boolean isHidden() { return hidden; }
    public boolean isDynamic() { return dynamic; }

    public boolean matches(Set<ResourceLocation> equipped) {
        if (dynamic || requiredItems.isEmpty()) {
            return false;
        }
        return equipped.containsAll(requiredItems);
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation resonanceId;
        private String displayName = "Unknown Resonance";
        private String description = "";
        private final Set<ResourceLocation> requiredItems = new HashSet<>();
        private final List<String> bonusEffects = new ArrayList<>();
        private boolean hidden = true;
        private boolean dynamic = false;
        private final Map<String, Object> config = new HashMap<>();

        public Builder resonanceId(ResourceLocation id) { this.resonanceId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder description(String d) { this.description = d; return this; }
        public Builder addRequiredItem(ResourceLocation id) { this.requiredItems.add(id); return this; }
        public Builder addBonusEffect(String e) { this.bonusEffects.add(e); return this; }
        public Builder hidden(boolean h) { this.hidden = h; return this; }
        public Builder dynamic(boolean d) { this.dynamic = d; return this; }

        public ResonanceProfile build() {
            if (resonanceId == null) throw new IllegalStateException("resonanceId is required");
            return new ResonanceProfile(this);
        }
    }
}
