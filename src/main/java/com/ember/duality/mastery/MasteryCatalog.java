package com.ember.duality.mastery;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The curated catalog of Mastery challenges — what a Mastery entry is and what it takes.
 *
 * <p>Mastery is the late-progression layer of the Living Codex: challenges that are earned by
 * playing the systems the rest of the mod builds (kills, discovery, forging, alignment
 * commitment), and pay out in titles, lore and Codex discoveries rather than mandatory power.
 * The catalog is static and curated the way {@code CodexRegistry.ensureDefaults()} is curated:
 * every entry is written by hand, none is generated, because a Mastery that could be farmed
 * generically would be a second progression system rather than the lens on the existing ones.
 *
 * <p>Rewards are deliberately non-power: a title (shown in the Codex MASTERY tab and offered to
 * chat), a lore line (added to the entry's rendering), and for a few entries a Codex discovery
 * unlock. No stat, no damage, no slot — {@code LegendaryMythicTierContractTest} holds the power
 * line at the equipment layer, and Mastery must not become a parallel stat sheet.
 */
public final class MasteryCatalog {

    /** One curated Mastery challenge. */
    public record MasteryEntry(
            ResourceLocation id,
            String title,
            String description,
            String requirement,
            String rewardTitle,
            String rewardLore,
            List<String> rewardDiscoveryIds) {

        public boolean grantsAnyDiscovery() {
            return rewardDiscoveryIds != null && !rewardDiscoveryIds.isEmpty();
        }
    }

    private static final Map<ResourceLocation, MasteryEntry> ENTRIES = new LinkedHashMap<>();

    private MasteryCatalog() {}

    static {
        // ===== THE WEAPON MASTERS =====
        // The forge ladder is the mod's headline progression; these three say the player has
        // walked it to the end, which is the natural "Mastery" reading for §16-23's
        // challenge system: the challenge catalog references the real systems rather than
        // inventing counters of its own.

        add("eclipse_blademaster", "Eclipse Blademaster",
                "Carry the Eclipse Blade to its final forging.",
                "Forge the Eclipse Blade to Stage III",
                "Blademaster of the Eclipse",
                "Two forces bound in one blade, resolved by one hand.",
                List.of("duality:eclipse_blade"));

        add("void_archer", "Void Archer",
                "Carry the Aethernox Bow to its final forging.",
                "Forge the Aethernox Bow to Stage III",
                "Archer of the Reconciled Void",
                "The bow that charges light and void, released by a steady hand.",
                List.of("duality:aethernox_bow"));

        add("dual_forge", "Duality Forger",
                "Forge both legendaries to their final stages.",
                "Both legendaries at Stage III",
                "Forger of Duality",
                "The forge remembers the hand that finished both ladders.",
                List.of());

        // ===== THE SCHOLAR LINE =====
        // Knowledge mastery: the Codex's own discovery state as the challenge.

        add("bestiary_scholar", "Bestiary Scholar",
                "Study the creatures of the world until the Codex has nothing left to ask.",
                "20 Bestiary entries at UNDERSTOOD or deeper",
                "Scholar of the Bestiary",
                "The kills were never the point; the knowing was.",
                List.of());

        add("world_historian", "World Historian",
                "Let the world write its record and read all of it.",
                "30 Chronicle entries recorded",
                "Historian of the Duality",
                "Every chronicle entry is a day the world remembers.",
                List.of());

        // ===== THE COMMITMENT LINE =====
        // Alignment mastery: the pole commitment is already authoritative server state; the
        // challenge asks for the depth the stance system actually tracks.

        add("lightbound", "Lightbound",
                "Commit to the Light deeply enough that the gate never refuses you again.",
                "Reach 40 Light alignment score",
                "Lightbound",
                "The ledger's bright column, filled by one hand.",
                List.of());

        add("darkbound", "Darkbound",
                "Commit to the Dark deeply enough that the gate never refuses you again.",
                "Reach 40 Dark alignment score",
                "Darkbound",
                "The ledger's dark column, filled by one hand.",
                List.of());

        add("equanimity", "Equanimous",
                "Hold the needle level while both poles pull.",
                "Reach 40 Balance alignment score",
                "Equanimous",
                "The treaty held, and the seal is yours.",
                List.of());

        // ===== THE THRESHOLD LINE =====
        // The encounter itself (doc 09). One entry, not three: the fight is a single journey,
        // earned the moment the Arbiter falls — the gate makes it once per world, so there is
        // no streak, no count, no depth to farm. The reward is §18's closing line, verbatim,
        // because it is the best sentence in the Design Bible.

        add("threshold_stilled", "The Threshold Stilled",
                "End what waited between the dimensions since the first wielding.",
                "Defeat The Arbiter",
                "Wielder the Arbiter Waited For",
                "They brought Balance to the one who created it.",
                List.of("duality:arbiter", "duality:relic_memory_arbiter"));

        // ===== THE ELEMENTAL LINE =====
        // Discovery and focus-craft milestones tying the 36-reaction matrix and Sigil/Ritual tier
        // into the curated Mastery catalog without granting stats.

        add("reaction_alchemist", "Reaction Alchemist",
                "Uncover the hidden responses of the nine elements.",
                "Discover 12 Reaction entries in the Codex",
                "Alchemist of the Matrix",
                "Every clash of elements leaves a formula behind.",
                List.of());

        add("focus_artificer", "Focus Artificer",
                "Ascend beyond basic Charms into Sigils and Rituals.",
                "Craft or equip a Sigil or Ritual",
                "Artificer of Focus",
                "A Charm asks for a gesture; a Ritual asks for stillness.",
                List.of());
    }

    private static void add(String path, String title, String description, String requirement,
                            String rewardTitle, String rewardLore, List<String> rewardDiscoveryIds) {
        ResourceLocation id = new ResourceLocation(com.ember.duality.Duality.MOD_ID, path);
        ENTRIES.put(id, new MasteryEntry(id, title, description, requirement, rewardTitle,
                rewardLore, Collections.unmodifiableList(rewardDiscoveryIds)));
    }

    /** The entry, or null. */
    public static MasteryEntry get(ResourceLocation id) {
        return ENTRIES.get(id);
    }

    /** The entry by path alone, or null. */
    public static MasteryEntry byPath(String path) {
        return ENTRIES.get(new ResourceLocation(com.ember.duality.Duality.MOD_ID, path));
    }

    /** Every curated entry, in declaration order. */
    public static Collection<MasteryEntry> all() {
        return Collections.unmodifiableCollection(ENTRIES.values());
    }

    public static int size() {
        return ENTRIES.size();
    }
}
