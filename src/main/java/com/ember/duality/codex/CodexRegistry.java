package com.ember.duality.codex;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of Codex entry DEFINITIONS.
 *
 * Stores the static metadata for every possible Codex entry:
 * what it's called, what category it belongs to, how to unlock it,
 * and what priority it has.
 *
 * This is SEPARATE from player progress. The registry defines what
 * CAN be discovered. The manager tracks what HAS been discovered.
 *
 * Entries are registered by content packs, bosses, and future Relics
 * Ã¢â‚¬â€ never hardcoded into the framework.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 06_LIVING_CODEX.md Ã‚Â§5 Ã¢â‚¬â€ Codex Categories
 * 01_CORE_FRAMEWORK.md Ã‚Â§6 Ã¢â‚¬â€ Data Ownership
 */
public final class CodexRegistry {

    /** All registered entry definitions keyed by entry ID. */
    private static final Map<String, Definition> entries = new LinkedHashMap<>();

    private CodexRegistry() {}

    private static boolean defaultsInitialized = false;

    public static synchronized void ensureDefaults() {
        if (defaultsInitialized) return;
        defaultsInitialized = true;

        // Artifacts
        for (com.ember.duality.artifact.ArtifactProfile artifact : com.ember.duality.artifact.ArtifactRegistry.getAll()) {
            String id = artifact.getArtifactId().toString();
            registerArtifactIfAbsent(id, artifact.getDisplayName(), artifact.getDescription());
        }
        registerArtifactIfAbsent("duality:shadow_fragment", "Shadow Fragment", "A shard of pure shadow essence.");
        registerArtifactIfAbsent("duality:holy_emblem", "Holy Emblem", "An emblem blessed with sacred light.");
        registerArtifactIfAbsent("duality:warden_heart", "Warden Heart", "The still-beating heart of an ancient guardian.");
        registerArtifactIfAbsent("duality:elemental_core", "Elemental Core", "A core humming with balanced energy.");
        registerArtifactIfAbsent("duality:ancient_memory", "Ancient Memory", "Fragment of knowledge from a bygone era.");
        registerArtifactIfAbsent("duality:golden_gospel", "The Golden Gospel", "A holy book radiating divine light.");
        registerArtifactIfAbsent("duality:the_isolation", "The Isolation", "A forbidden grimoire bound in shadow.");
        registerArtifactIfAbsent("duality:duality_codex", "Duality Codex", "Light and darkness bound as one.");
        registerArtifactIfAbsent("duality:eclipse_fragment", "Eclipse Fragment", "Half sun, half moon — eternal twilight.");
        registerArtifactIfAbsent("duality:abyssal_memory", "Abyssal Memory", "Ancient crystal humming with void energy.");
        registerArtifactIfAbsent("duality:abyssal_crown", "Abyssal Crown", "A crown worn by forgotten kings of the deep.");
        registerArtifactIfAbsent("duality:saint_halo", "Saint's Broken Halo", "A shattered halo that still holds divine power.");
        registerArtifactIfAbsent("duality:warrior_oath", "Warrior's Last Oath", "The final vow of a warrior who refused to fall.");
        registerArtifactIfAbsent("duality:sunfire_emblem", "Sunfire Emblem", "An emblem forged in solar flame.");
        registerArtifactIfAbsent("duality:void_heart", "Void Heart", "A heart consumed by the abyss.");
        registerArtifactIfAbsent("duality:celestial_charm", "Celestial Charm", "A charm blessed by the stars.");
        registerArtifactIfAbsent("duality:abyssal_talisman", "Abyssal Talisman", "A talisman pulsing with deep-sea dread.");
        registerArtifactIfAbsent("duality:chrono_pendant", "Chrono Pendant", "A pendant that bends the flow of time.");
        registerArtifactIfAbsent("duality:aether_ring", "Aether Ring", "A ring woven from condensed aether.");
        registerArtifactIfAbsent("duality:shadow_band", "Shadow Band", "A band that drinks the surrounding light.");
        registerArtifactIfAbsent("duality:soul_gem", "Soul Gem", "A crystallized soul fragment humming with life.");
        registerArtifactIfAbsent("duality:holy_crest", "Holy Crest", "A crest carried by an order of holy knights.");
        registerArtifactIfAbsent("duality:dark_amulet", "Dark Amulet", "An amulet steeped in malevolent intent.");
        registerArtifactIfAbsent("duality:equinox_crown", "Equinox Crown", "A crown forged at the moment between day and night.");
        registerArtifactIfAbsent("duality:titan_core", "Titan Core", "The power source of an ancient colossus.");
        registerArtifactIfAbsent("duality:phantom_mirror", "Phantom Mirror", "A mirror reflecting what was and what will be.");
        registerArtifactIfAbsent("duality:lightning_orb", "Lightning Orb", "A sphere crackling with captured storm energy.");
        registerArtifactIfAbsent("duality:frost_crystal", "Frost Crystal", "An ever-frozen crystal radiating cold authority.");

        // Relics
        for (com.ember.duality.artifact.RelicProfile relic : com.ember.duality.artifact.RelicRegistry.getAll()) {
            String id = relic.getRelicId().toString();
            registerRelicIfAbsent(id, relic.getName(), relic.getPassiveEffect());
        }
        registerRelicIfAbsent("duality:the_call_of_god", "The Call of God", "Primordial bound relic.");
        registerRelicIfAbsent("duality:darkness_core", "Darkness Core", "+15% Darkness Damage");
        registerRelicIfAbsent("duality:nether_soul", "Nether Soul", "+12% Darkness Damage");
        registerRelicIfAbsent("duality:dragon_essence", "Dragon Essence", "+18% Universal Damage");
        registerRelicIfAbsent("duality:void_crystal", "Void Crystal", "+10% Universal Damage");
        registerRelicIfAbsent("duality:duality_fragment", "Duality Fragment", "+12% Balanced Damage");
        registerRelicIfAbsent("duality:celestial_core", "Celestial Core", "+15% Light Damage");
        registerRelicIfAbsent("duality:origin_fragment", "Origin Fragment", "+15% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_sol", "Relic of Sol", "+15% Light Damage");
        registerRelicIfAbsent("duality:relic_of_luna", "Relic of Luna", "+15% Dark Damage");
        registerRelicIfAbsent("duality:relic_of_aether", "Relic of Aether", "+15% Light Damage");
        registerRelicIfAbsent("duality:relic_of_abyss", "Relic of Abyss", "+15% Dark Damage");
        registerRelicIfAbsent("duality:relic_of_void", "Relic of Void", "+15% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_harmony", "Relic of Harmony", "+15% Balanced Damage");
        registerRelicIfAbsent("duality:relic_of_war", "Relic of War", "+12% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_peace", "Relic of Peace", "+12% Light Damage");
        registerRelicIfAbsent("duality:relic_of_storms", "Relic of Storms", "+12% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_frost", "Relic of Frost", "+12% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_flames", "Relic of Flames", "+12% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_blood", "Relic of Blood", "+12% Dark Damage");
        registerRelicIfAbsent("duality:relic_of_lightning", "Relic of Lightning", "+12% Universal Damage");
        registerRelicIfAbsent("duality:relic_of_shadows", "Relic of Shadows", "+12% Dark Damage");
        registerRelicIfAbsent("duality:relic_of_time", "Relic of Time", "+12% Balanced Damage");
        registerRelicIfAbsent("duality:colossus", "Colossus", "Heart of an ancient Colossus — landing 10 consecutive strikes detonates a massive shockwave scaling with maximum health.");

        // Bosses
        registerBossIfAbsent("minecraft:warden", "The Warden", "Deep Dark Blind Colossus");
        registerBossIfAbsent("minecraft:wither", "The Wither", "Three-Headed Nether Lord");
        registerBossIfAbsent("minecraft:ender_dragon", "Ender Dragon", "Sovereign of the End");
        registerBossIfAbsent("minecraft:elder_guardian", "Elder Guardian", "Ocean Monument Sentinel");
        // The Arbiter (doc 09 §14): the destination. Registered up front so the entry exists
        // before the first kill — the dynamic death-path registration and the Slayer chronicle
        // land on top of it, and LivingWorldGameplayHandler's BOSSES unlock finds a home.
        registerBossIfAbsent("duality:arbiter", "The Arbiter",
                "The First Wielder — Balance corrupted, waiting at the Threshold");
        registerBossIfAbsent("duality:the_arbiter", "The Arbiter",
                "The First Wielder — Balance corrupted, waiting at the Threshold");

        // Locations
        registerLocationIfAbsent("duality:ancient_city", "Ancient City", "Deep ruined sanctum");
        registerLocationIfAbsent("duality:nether_fortress", "Nether Fortress", "Blaze-guarded citadel");
        registerLocationIfAbsent("duality:bastion_remnant", "Bastion Remnant", "Piglin treasury");
        registerLocationIfAbsent("duality:end_city", "End City", "Void purpur citadel");
        registerLocationIfAbsent("duality:stronghold", "Stronghold", "Subterranean portal chamber");

        // Bestiary
        registerBestiaryIfAbsent("minecraft:zombie", "Zombie");
        registerBestiaryIfAbsent("minecraft:skeleton", "Skeleton");
        registerBestiaryIfAbsent("minecraft:creeper", "Creeper");
        registerBestiaryIfAbsent("minecraft:spider", "Spider");
        registerBestiaryIfAbsent("minecraft:enderman", "Enderman");
        registerBestiaryIfAbsent("minecraft:phantom", "Phantom");
        registerBestiaryIfAbsent("minecraft:witch", "Witch");
        registerBestiaryIfAbsent("minecraft:blaze", "Blaze");
        registerBestiaryIfAbsent("minecraft:ghast", "Ghast");
        registerBestiaryIfAbsent("minecraft:drowned", "Drowned");
        registerBestiaryIfAbsent("minecraft:husk", "Husk");
        registerBestiaryIfAbsent("minecraft:stray", "Stray");
        registerBestiaryIfAbsent("minecraft:slime", "Slime");
        registerBestiaryIfAbsent("minecraft:magma_cube", "Magma Cube");
        registerBestiaryIfAbsent("minecraft:piglin", "Piglin");
        registerBestiaryIfAbsent("minecraft:hoglin", "Hoglin");
        // v4.0.0 Dawn & Equinox Expansion Bestiary
        registerBestiaryIfAbsent("duality:elemental_wisp", "Elemental Wisp");
        registerBestiaryIfAbsent("duality:umbral_stalker", "Umbral Stalker");
        registerBestiaryIfAbsent("duality:solar_sentinel", "Solar Sentinel");
        registerBestiaryIfAbsent("duality:astral_acolyte", "Astral Acolyte");
        registerBestiaryIfAbsent("duality:dawn_seraph", "Solariel, The Gilded Arbiter");

        // Weapons — the forgeable legendaries. Their acquisition is already chronicled on pickup
        // by LivingWorldGameplayHandler; the definitions here give the Codex a category to put those
        // records in, and give the ladders a home the Mastery section can link to.
        registerWeaponIfAbsent("duality:eclipse_blade", "Eclipse Blade",
                "Two forces bound in one blade, neither overcoming the other. Forged in three stages.");
        registerWeaponIfAbsent("duality:aethernox_bow", "Aethernox Bow",
                "A bow that charges light and void, and reconciles them on release. Forged in three stages.");
        registerWeaponIfAbsent("duality:equinox_staff_scythe", "Equinox Staff-Scythe",
                "Dual-form caster-reaper: Solar Staff lowers mana costs, Lunar Scythe siphons mana back.");

        // Mastery — the curated challenge catalog, pre-registered so the MASTERY tab renders the
        // challenges before they are earned. MasteryManager.earn re-registers the earned entry
        // (register() overwrites), and the player-scoped earn state travels through
        // MasteryManager's own NBT — this registry is only the definition surface, never the
        // progress surface, exactly like every other category.
        for (com.ember.duality.mastery.MasteryCatalog.MasteryEntry entry
                : com.ember.duality.mastery.MasteryCatalog.all()) {
            if (!entries.containsKey(entry.id().toString())) {
                entries.put(entry.id().toString(), Definition.builder()
                        .entryId(entry.id().toString())
                        .category(CodexCategory.MASTERY)
                        .titleKey(entry.title())
                        .descriptionKey(entry.description())
                        .putProperty("requirement", entry.requirement())
                        .putProperty("rewardTitle", entry.rewardTitle())
                        .putProperty("rewardLore", entry.rewardLore())
                        .build());
            }
        }

        // Chronicle
        registerChronicleIfAbsent("duality:bound_to_divine_will", "Bound to Divine Will", "Equipped The Call of God");
        registerChronicleIfAbsent("duality:balance_awakened", "Balance Awakened", "Harmonized Light and Darkness");

        // The Relic's memories (doc 09 §14 — the Codex entry spans Bosses, The Relic and
        // Chronicle). This category is what the Relic itself remembers: not the fight's
        // statistics but what the fight meant. The Arbiter memory unlocks at the victory
        // (ArbiterBossHandler completes it), and its text is the Relic's, grief-tinged.
        registerTheRelicIfAbsent("duality:relic_memory_arbiter", "The First Wielder",
                "The Relic remembers its creator");

        // Reactions — all 36 elemental reaction pairs from data/duality/duality/reactions/*.json.
        registerReactionIfAbsent("abyssal_decay", "Abyssal Decay", "darkness", "water", "Darkness corrodes soaked flesh into decaying rot.");
        registerReactionIfAbsent("ashen_blight", "Ashen Blight", "darkness", "fire", "Shadow-tainted flames leave a smoldering blight.");
        registerReactionIfAbsent("aurora", "Aurora", "light", "lightning", "Radiant light refracts along a live arc of lightning.");
        registerReactionIfAbsent("blight", "Blight", "darkness", "nature", "Corruption withers living growth into creeping decay.");
        registerReactionIfAbsent("bloom", "Bloom", "water", "nature", "Water nurtures a charged seed that grows and detonates.");
        registerReactionIfAbsent("burning", "Burning", "nature", "fire", "Living growth catches fire in a lingering blaze.");
        registerReactionIfAbsent("cleanse", "Cleanse", "light", "water", "Sacred water purges harmful afflictions from its target.");
        registerReactionIfAbsent("collapse", "Collapse", "darkness", "earth", "Abyssal weight crushes stone inward in a violent implosion.");
        registerReactionIfAbsent("eclipse", "Eclipse", "light", "darkness", "Opposed poles collide, suppressing auras and bursting outward.");
        registerReactionIfAbsent("electro_charged", "Electro-Charged", "water", "lightning", "Conducted current arcs repeatedly across soaked foes.");
        registerReactionIfAbsent("firestorm", "Firestorm", "fire", "wind", "Wind whips flame into a sweeping swirling inferno.");
        registerReactionIfAbsent("frost_spore", "Frost Spore", "ice", "nature", "Frozen spores settle into a spreading zone of cold.");
        registerReactionIfAbsent("frozen", "Frozen", "water", "ice", "Chilled water locks the target solid in frost.");
        registerReactionIfAbsent("galvanic_growth", "Galvanic Growth", "lightning", "nature", "Charged vines prime a spore battery that discharges.");
        registerReactionIfAbsent("hoarfrost_curse", "Hoarfrost Curse", "darkness", "ice", "Cursed rime drains warmth and slows vitality.");
        registerReactionIfAbsent("magma", "Magma", "earth", "fire", "Molten stone pools across the ground beneath the target.");
        registerReactionIfAbsent("magnetize", "Magnetize", "lightning", "earth", "Charged ore pulls nearby metallic threats inward.");
        registerReactionIfAbsent("melt", "Melt", "ice", "fire", "Sudden heat overwhelms ice in a sharp thermal spike.");
        registerReactionIfAbsent("mudslide", "Mudslide", "earth", "water", "Saturated stone gives way in a slowing surge.");
        registerReactionIfAbsent("overcharge", "Overcharge", "lightning", "fire", "Volatile plasma detonates in a blistering shockwave.");
        registerReactionIfAbsent("overgrowth", "Overgrowth", "earth", "nature", "Rooted earth binds targets, leaving them exposed.");
        registerReactionIfAbsent("pollen_burst", "Pollen Burst", "nature", "wind", "Scattered spores erupt across the surrounding air.");
        registerReactionIfAbsent("prism", "Prism", "ice", "light", "Light splits through ice to amplify the next elemental strike.");
        registerReactionIfAbsent("purify", "Purify", "light", "fire", "Consecrated fire sears impurities in a clean flash.");
        registerReactionIfAbsent("radiant_gale", "Radiant Gale", "light", "wind", "A luminous gust sweeps outward across the battlefield.");
        registerReactionIfAbsent("rime_gale", "Rime Gale", "ice", "wind", "Biting gusts spread chilling frost across nearby foes.");
        registerReactionIfAbsent("sanctum", "Sanctum", "light", "earth", "Consecrated ground hardens into a protective bulwark.");
        registerReactionIfAbsent("sandstorm", "Sandstorm", "earth", "wind", "Scouring grit blinds and wears down caught enemies.");
        registerReactionIfAbsent("shatter", "Shatter", "ice", "earth", "Heavy stone cracks frozen targets for crisp impact damage.");
        registerReactionIfAbsent("squall", "Squall", "water", "wind", "Driving mist spreads wetness across nearby targets.");
        registerReactionIfAbsent("steam", "Steam", "fire", "water", "Superheated vapor erupts into a pulsing scalding cloud.");
        registerReactionIfAbsent("storm_cell", "Storm Cell", "lightning", "wind", "A charged vortex column strikes nearby enemies repeatedly.");
        registerReactionIfAbsent("superconductor", "Superconductor", "ice", "lightning", "Frozen arcs sear through defenses in a brittle shock.");
        registerReactionIfAbsent("umbral_maw", "Umbral Maw", "darkness", "wind", "A dark updraft drags nearby foes toward the center.");
        registerReactionIfAbsent("verdance", "Verdance", "light", "nature", "Radiant growth mends and restores vitality.");
        registerReactionIfAbsent("void_current", "Void Current", "darkness", "lightning", "Darkened arcs bite deeply between nearby targets.");
    }

    private static void registerReactionIfAbsent(String reactionPath, String title,
                                                 String elementA, String elementB, String desc) {
        String id = "duality:reaction_" + reactionPath;
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder()
                    .entryId(id)
                    .category(CodexCategory.REACTIONS)
                    .titleKey(title)
                    .descriptionKey(desc)
                    .putProperty("reactionId", reactionPath)
                    .putProperty("elementA", "duality:" + elementA)
                    .putProperty("elementB", "duality:" + elementB)
                    .build());
        }
    }

    /** The Relic's own memories — distinct from RELICS, the category of equippable items. */
    private static void registerTheRelicIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.THE_RELIC)
                    .titleKey(title).descriptionKey(desc)
                    .putProperty("lore",
                            "It was the most powerful wielder the Relic ever answered. It achieved "
                                    + "perfect Balance, and then reached further — tried to become "
                                    + "Balance itself. The Relic refused, and has carried that "
                                    + "refusal for millennia. It watched the Threshold fall silent, "
                                    + "and said only: \"It is done.\"")
                    .putProperty("unlockedBy", "duality:arbiter_victory")
                    .build());
        }
    }

    private static void registerWeaponIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.WEAPONS).titleKey(title).descriptionKey(desc).build());
        }
    }

    private static void registerArtifactIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.ARTIFACTS).titleKey(title).descriptionKey(desc).build());
        }
    }

    private static void registerRelicIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.RELICS).titleKey(title).descriptionKey(desc).build());
        }
    }

    private static void registerBossIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.BOSSES).titleKey(title).descriptionKey(desc).build());
        }
    }

    private static void registerLocationIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.LOCATIONS).titleKey(title).descriptionKey(desc).build());
        }
    }

    private static void registerBestiaryIfAbsent(String id, String title) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.BESTIARY).titleKey(title).build());
        }
    }

    private static void registerChronicleIfAbsent(String id, String title, String desc) {
        if (!entries.containsKey(id)) {
            entries.put(id, Definition.builder().entryId(id).category(CodexCategory.CHRONICLE).titleKey(title).descriptionKey(desc).build());
        }
    }

    /**
     * Register a new entry definition.
     * Silently overwrites if the same ID is registered twice.
     */
    public static void register(Definition def) {
        entries.put(def.entryId, def);
    }

    /** Returns the definition for an entry ID, or null. */
    public static Definition get(String entryId) {
        ensureDefaults();
        return entries.get(entryId);
    }

    /** Returns all registered entry definitions. */
    public static Collection<Definition> getAll() {
        ensureDefaults();
        return Collections.unmodifiableCollection(entries.values());
    }

    /** Returns all definitions in a given category. */
    public static List<Definition> getByCategory(ResourceLocation category) {
        ensureDefaults();
        return entries.values().stream()
                .filter(d -> d.category.equals(category))
                .toList();
    }

    /** Returns true if an entry ID is registered. */
    public static boolean isRegistered(String entryId) {
        ensureDefaults();
        return entries.containsKey(entryId);
    }

    /** Returns the number of registered entries. */
    public static int size() {
        ensureDefaults();
        return entries.size();
    }

    // ===== DEFINITION TYPE =====

    /**
     * Static definition of a Codex entry.
     *
     * Contains everything that is the same for all players:
     * title, description, category, unlock requirements, priority.
     *
     * Does NOT contain per-player state Ã¢â‚¬â€ that lives in CodexEntry
     * and is managed by CodexManager.
     */
    public static class Definition {
        private final String entryId;
        private final ResourceLocation category;
        private final String titleKey;
        private final String descriptionKey;
        private final int priority;
        private final boolean isHidden;
        private final Map<String, Object> properties;

        private Definition(Builder builder) {
            this.entryId = builder.entryId;
            this.category = builder.category;
            this.titleKey = builder.titleKey;
            this.descriptionKey = builder.descriptionKey;
            this.priority = builder.priority;
            this.isHidden = builder.isHidden;
            this.properties = Collections.unmodifiableMap(new HashMap<>(builder.properties));
        }

        public String getEntryId() { return entryId; }
        public ResourceLocation getCategory() { return category; }
        public String getTitleKey() { return titleKey; }
        public String getDescriptionKey() { return descriptionKey; }
        public int getPriority() { return priority; }
        public boolean isHidden() { return isHidden; }

        @SuppressWarnings("unchecked")
        public <T> T getProperty(String key, Class<T> type) {
            Object v = properties.get(key);
            return type.isInstance(v) ? (T) v : null;
        }

        public static Builder builder() { return new Builder(); }

        public static class Builder {
            private String entryId;
            private ResourceLocation category = CodexCategory.CHRONICLE;
            private String titleKey;
            private String descriptionKey;
            private int priority;
            private boolean isHidden;
            private final Map<String, Object> properties = new HashMap<>();

            public Builder entryId(String id) { this.entryId = id; return this; }
            public Builder category(ResourceLocation c) { this.category = c; return this; }
            public Builder titleKey(String k) { this.titleKey = k; return this; }
            public Builder descriptionKey(String k) { this.descriptionKey = k; return this; }
            public Builder priority(int p) { this.priority = p; return this; }
            public Builder isHidden(boolean h) { this.isHidden = h; return this; }
            public Builder putProperty(String k, Object v) { this.properties.put(k, v); return this; }

            public Definition build() {
                if (entryId == null) throw new IllegalStateException("entryId is required");
                return new Definition(this);
            }
        }
    }
    /**
     * Clears all registered entries and re-arms the defaults latch, returning the registry to
     * its fresh-JVM state. Every read path lazily calls {@code ensureDefaults()}, so a cleared
     * registry must be able to re-acquire the defaults — otherwise the reload path
     * ({@code ContentReloadListener}: clear, then re-register the content packs) leaves the
     * hardcoded artifact, boss, chronicle and mastery definitions gone until a JVM restart.
     * {@code synchronized} on the same lock as {@code ensureDefaults()} so a clear can never
     * interleave with a defaults pass half-way through.
     */
    public static synchronized void clear() {
        entries.clear();
        defaultsInitialized = false;
    }

}
