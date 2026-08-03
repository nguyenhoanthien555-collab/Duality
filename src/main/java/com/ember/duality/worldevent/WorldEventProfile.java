package com.ember.duality.worldevent;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a world event.
 *
 * Mirrors BossProfile/EliteProfile conventions: immutable, private
 * constructor, Builder pattern, ResourceLocation-keyed.
 *
 * Describes everything that defines a world event: its duration,
 * wave configuration for invasions, loot/codex/VFX/sound references,
 * and UI hints. The three existing auto-creation triggers (presence_surge,
 * encounter_eruption, godlike_arrival) map to the first three profiles
 * registered under this model.
 */
public class WorldEventProfile {

    private final ResourceLocation eventId;
    private final String displayName;
    private final String eventType;
    private final int durationTicks;
    private final ThreatTier threatTier;
    private final Set<String> tags;
    private final WaveConfig waveConfig;
    private final Set<String> lootTags;
    private final String codexEntryId;
    private final VfxRefs vfxRefs;
    private final SoundRefs soundRefs;
    private final UiHints uiHints;
    private final String triggerType;
    private final double triggerChance;
    private final int triggerIntervalTicks;
    private final double radius;
    private final String centerStrategy;
    private final Map<String, Object> config;

    private WorldEventProfile(Builder builder) {
        this.eventId = builder.eventId;
        this.displayName = builder.displayName;
        this.eventType = builder.eventType;
        this.durationTicks = builder.durationTicks;
        this.threatTier = builder.threatTier;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.waveConfig = builder.waveConfig;
        this.lootTags = Collections.unmodifiableSet(new HashSet<>(builder.lootTags));
        this.codexEntryId = builder.codexEntryId;
        this.vfxRefs = builder.vfxRefs;
        this.soundRefs = builder.soundRefs;
        this.uiHints = builder.uiHints;
        this.triggerType = builder.triggerType;
        this.triggerChance = builder.triggerChance;
        this.triggerIntervalTicks = builder.triggerIntervalTicks;
        this.radius = builder.radius;
        this.centerStrategy = builder.centerStrategy;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getEventId() { return eventId; }
    public String getDisplayName() { return displayName; }
    public String getEventType() { return eventType; }
    public int getDurationTicks() { return durationTicks; }
    public ThreatTier getThreatTier() { return threatTier; }
    public Set<String> getTags() { return tags; }
    public WaveConfig getWaveConfig() { return waveConfig; }
    public Set<String> getLootTags() { return lootTags; }
    public String getCodexEntryId() { return codexEntryId; }
    public VfxRefs getVfxRefs() { return vfxRefs; }
    public SoundRefs getSoundRefs() { return soundRefs; }
    public UiHints getUiHints() { return uiHints; }
    public String getTriggerType() { return triggerType; }
    public double getTriggerChance() { return triggerChance; }
    public int getTriggerIntervalTicks() { return triggerIntervalTicks; }
    public double getRadius() { return radius; }
    public String getCenterStrategy() { return centerStrategy; }
    public boolean hasTag(String tag) { return tags.contains(tag); }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== INNER TYPES =====

    public record WaveConfig(String mobType, int mobCount, int intervalTicks, int waveCount) {
        public boolean hasWaves() { return waveCount > 0 && mobType != null && !mobType.isEmpty(); }
    }

    public record VfxRefs(String start, String active, String end) {}

    public record SoundRefs(String start, String active, String end) {}

    public record UiHints(String bannerText, String indicatorColor) {}

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation eventId;
        private String displayName = "Unknown Event";
        private String eventType = "environmental";
        private int durationTicks = 6000;
        private ThreatTier threatTier = ThreatTier.EPIC;
        private final Set<String> tags = new HashSet<>();
        private WaveConfig waveConfig = new WaveConfig(null, 0, 0, 0);
        private final Set<String> lootTags = new HashSet<>();
        private String codexEntryId;
        private VfxRefs vfxRefs = new VfxRefs("", "", "");
        private SoundRefs soundRefs = new SoundRefs("", "", "");
        private UiHints uiHints = new UiHints("", "#FFFFFF");
        private String triggerType = "reactive";
        private double triggerChance;
        private int triggerIntervalTicks;
        private double radius;
        private String centerStrategy = "player_random";
        private final Map<String, Object> config = new HashMap<>();

        public Builder eventId(ResourceLocation id) { this.eventId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder eventType(String t) { this.eventType = t; return this; }
        public Builder durationTicks(int d) { this.durationTicks = d; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder waveConfig(WaveConfig w) { this.waveConfig = w; return this; }
        public Builder addLootTag(String t) { this.lootTags.add(t); return this; }
        public Builder codexEntryId(String id) { this.codexEntryId = id; return this; }
        public Builder vfxRefs(VfxRefs v) { this.vfxRefs = v; return this; }
        public Builder soundRefs(SoundRefs s) { this.soundRefs = s; return this; }
        public Builder uiHints(UiHints u) { this.uiHints = u; return this; }
        public Builder triggerType(String t) { this.triggerType = t; return this; }
        public Builder triggerChance(double c) { this.triggerChance = c; return this; }
        public Builder triggerIntervalTicks(int t) { this.triggerIntervalTicks = t; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder centerStrategy(String s) { this.centerStrategy = s; return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public WorldEventProfile build() {
            if (eventId == null) throw new IllegalStateException("eventId is required");
            return new WorldEventProfile(this);
        }
    }
}
