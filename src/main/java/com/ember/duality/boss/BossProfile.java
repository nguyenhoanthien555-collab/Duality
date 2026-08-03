package com.ember.duality.boss;

import com.ember.duality.combat.CombatProfile;
import com.ember.duality.presence.PresenceLevel;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a boss.
 *
 * A BossProfile is everything that is TRUE about a boss before any
 * instance of it ever spawns. It is registration data — identity,
 * configuration, capabilities. It contains ZERO runtime state.
 *
 * Future bosses are added by registering a BossProfile. No framework
 * code changes. No manager modifications. Pure data.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §3 — Identity — What the Arbiter Represents
 * 09_THE_ARBITER.md §11 — Future Bosses
 * 01_CORE_FRAMEWORK.md §10 — Future Expansion
 */
public class BossProfile {

    private final ResourceLocation bossId;
    private final String displayName;
    private final ThreatTier threatTier;
    private final PresenceLevel defaultPresence;
    private final ResourceLocation musicId;
    private final String dialogueSet;
    private final ResourceLocation arenaType;
    private final ResourceLocation lootTableId;
    private final int maxPhaseCount;
    private final CombatProfile combatProfile;
    private final List<PhaseData> phases;
    private final Set<String> tags;
    private final Set<String> capabilities;
    private final Map<String, Object> config;

    private BossProfile(Builder builder) {
        this.bossId = builder.bossId;
        this.displayName = builder.displayName;
        this.threatTier = builder.threatTier;
        this.defaultPresence = builder.defaultPresence;
        this.musicId = builder.musicId;
        this.dialogueSet = builder.dialogueSet;
        this.arenaType = builder.arenaType;
        this.lootTableId = builder.lootTableId;
        this.maxPhaseCount = builder.maxPhaseCount;
        this.combatProfile = builder.combatProfile;
        this.phases = Collections.unmodifiableList(new ArrayList<>(builder.phases));
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.capabilities = Collections.unmodifiableSet(new HashSet<>(builder.capabilities));
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getBossId() { return bossId; }
    public String getDisplayName() { return displayName; }
    public ThreatTier getThreatTier() { return threatTier; }
    public PresenceLevel getDefaultPresence() { return defaultPresence; }
    public ResourceLocation getMusicId() { return musicId; }
    public String getDialogueSet() { return dialogueSet; }
    public ResourceLocation getArenaType() { return arenaType; }
    public ResourceLocation getLootTableId() { return lootTableId; }
    public int getMaxPhaseCount() { return maxPhaseCount; }
    public CombatProfile getCombatProfile() { return combatProfile; }
    public List<PhaseData> getPhases() { return phases; }
    public Set<String> getTags() { return tags; }
    public Set<String> getCapabilities() { return capabilities; }

    public boolean hasTag(String tag) { return tags.contains(tag); }
    public boolean hasCapability(String capability) { return capabilities.contains(capability); }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public record PhaseData(String phaseName, double triggerHp, String musicRef,
                            String vfxRef, String combatFeelRef, double attackModifier) {}

    public static class Builder {
        private ResourceLocation bossId;
        private String displayName = "Unknown Boss";
        private ThreatTier threatTier = ThreatTier.LEGENDARY;
        private PresenceLevel defaultPresence = PresenceLevel.DANGER;
        private ResourceLocation musicId;
        private String dialogueSet = "default";
        private ResourceLocation arenaType;
        private ResourceLocation lootTableId;
        private int maxPhaseCount = 3;
        private CombatProfile combatProfile = CombatProfile.judge();
        private final List<PhaseData> phases = new ArrayList<>();
        private final Set<String> tags = new HashSet<>();
        private final Set<String> capabilities = new HashSet<>();
        private final Map<String, Object> config = new HashMap<>();

        public Builder bossId(ResourceLocation id) { this.bossId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder defaultPresence(PresenceLevel l) { this.defaultPresence = l; return this; }
        public Builder musicId(ResourceLocation id) { this.musicId = id; return this; }
        public Builder dialogueSet(String s) { this.dialogueSet = s; return this; }
        public Builder arenaType(ResourceLocation t) { this.arenaType = t; return this; }
        public Builder lootTableId(ResourceLocation id) { this.lootTableId = id; return this; }
        public Builder maxPhaseCount(int c) { this.maxPhaseCount = c; return this; }
        public Builder combatProfile(CombatProfile p) { this.combatProfile = p; return this; }
        public Builder addPhase(PhaseData p) { this.phases.add(p); return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder addCapability(String c) { this.capabilities.add(c); return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public BossProfile build() {
            if (bossId == null) throw new IllegalStateException("bossId is required");
            return new BossProfile(this);
        }
    }
}
