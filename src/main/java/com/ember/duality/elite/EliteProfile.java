package com.ember.duality.elite;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of an elite mob variant.
 *
 * An EliteProfile describes a data-driven enhancement applied to
 * an existing vanilla or modded entity type at spawn time. It is
 * NOT a new entity class — elite-ness is attached NBT data,
 * following the exact pattern of MobRarityManager.
 *
 * Mirrors BossProfile conventions: immutable, private constructor,
 * Builder pattern, ResourceLocation-keyed, tags for filtering.
 *
 * Fields like statModifiers, aiModifiers, abilities, lootTags,
 * vfxRefs, soundRefs, and ui hints are all configuration data
 * consumed by the existing framework pipelines at runtime.
 */
public class EliteProfile {

    private final ResourceLocation eliteId;
    private final String displayName;
    private final String title;
    private final String rarity;
    private final ThreatTier threatTier;
    private final String targetMobType;
    private final Set<String> tags;
    private final List<StatModifier> statModifiers;
    private final AiModifiers aiModifiers;
    private final List<AbilityRef> abilities;
    private final Set<String> lootTags;
    private final String codexEntryId;
    private final VfxRefs vfxRefs;
    private final SoundRefs soundRefs;
    private final UiHints uiHints;
    private final Map<String, Object> config;

    private EliteProfile(Builder builder) {
        this.eliteId = builder.eliteId;
        this.displayName = builder.displayName;
        this.title = builder.title;
        this.rarity = builder.rarity;
        this.threatTier = builder.threatTier;
        this.targetMobType = builder.targetMobType;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.statModifiers = Collections.unmodifiableList(new ArrayList<>(builder.statModifiers));
        this.aiModifiers = builder.aiModifiers;
        this.abilities = Collections.unmodifiableList(new ArrayList<>(builder.abilities));
        this.lootTags = Collections.unmodifiableSet(new HashSet<>(builder.lootTags));
        this.codexEntryId = builder.codexEntryId;
        this.vfxRefs = builder.vfxRefs;
        this.soundRefs = builder.soundRefs;
        this.uiHints = builder.uiHints;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getEliteId() { return eliteId; }
    public String getDisplayName() { return displayName; }
    public String getTitle() { return title; }
    public String getRarity() { return rarity; }
    public ThreatTier getThreatTier() { return threatTier; }
    public String getTargetMobType() { return targetMobType; }
    public Set<String> getTags() { return tags; }
    public List<StatModifier> getStatModifiers() { return statModifiers; }
    public AiModifiers getAiModifiers() { return aiModifiers; }
    public List<AbilityRef> getAbilities() { return abilities; }
    public Set<String> getLootTags() { return lootTags; }
    public String getCodexEntryId() { return codexEntryId; }
    public VfxRefs getVfxRefs() { return vfxRefs; }
    public SoundRefs getSoundRefs() { return soundRefs; }
    public UiHints getUiHints() { return uiHints; }

    public boolean hasTag(String tag) { return tags.contains(tag); }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== INNER TYPES =====

    public record StatModifier(String attribute, String operation, double value) {}

    public record AiModifiers(String aggression, String combatRole, String preferredDistance, String movementStyle) {}

    public record AbilityRef(String abilityId, int cooldownTicks, double magnitude) {}

    public record VfxRefs(String spawn, String ability, String death) {}

    public record SoundRefs(String spawn, String attack, String ability, String death, String ambient) {}

    public record UiHints(String indicatorColor, boolean showMiniBossBar) {}

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation eliteId;
        private String displayName = "Unknown Elite";
        private String title = "";
        private String rarity = "rare";
        private ThreatTier threatTier = ThreatTier.RARE;
        private String targetMobType = "minecraft:zombie";
        private final Set<String> tags = new HashSet<>();
        private final List<StatModifier> statModifiers = new ArrayList<>();
        private AiModifiers aiModifiers = new AiModifiers("normal", "bruiser", "melee", "default");
        private final List<AbilityRef> abilities = new ArrayList<>();
        private final Set<String> lootTags = new HashSet<>();
        private String codexEntryId;
        private VfxRefs vfxRefs = new VfxRefs("", "", "");
        private SoundRefs soundRefs = new SoundRefs("", "", "", "", "");
        private UiHints uiHints = new UiHints("#888888", false);
        private final Map<String, Object> config = new HashMap<>();

        public Builder eliteId(ResourceLocation id) { this.eliteId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder title(String t) { this.title = t; return this; }
        public Builder rarity(String r) { this.rarity = r; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder targetMobType(String t) { this.targetMobType = t; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder addStatModifier(String attr, String op, double val) { this.statModifiers.add(new StatModifier(attr, op, val)); return this; }
        public Builder aiModifiers(AiModifiers a) { this.aiModifiers = a; return this; }
        public Builder addAbility(String abilityId, int cooldownTicks, double magnitude) { this.abilities.add(new AbilityRef(abilityId, cooldownTicks, magnitude)); return this; }
        public Builder addLootTag(String t) { this.lootTags.add(t); return this; }
        public Builder codexEntryId(String id) { this.codexEntryId = id; return this; }
        public Builder vfxRefs(VfxRefs v) { this.vfxRefs = v; return this; }
        public Builder soundRefs(SoundRefs s) { this.soundRefs = s; return this; }
        public Builder uiHints(UiHints u) { this.uiHints = u; return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public EliteProfile build() {
            if (eliteId == null) throw new IllegalStateException("eliteId is required");
            return new EliteProfile(this);
        }
    }
}
