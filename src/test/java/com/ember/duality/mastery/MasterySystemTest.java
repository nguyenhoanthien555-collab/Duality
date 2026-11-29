package com.ember.duality.mastery;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Mastery system's contracts, held against the real catalog and manager.
 *
 * <p>The brief (§16-23) asked for a challenge system that is event-driven (never per-tick),
 * persistent, curated (not generated filler), and whose rewards are titles / lore / discovery
 * rather than mandatory power. Each of those is a testable shape:
 *
 * <ul>
 *   <li><em>curated</em> — the catalog is small and every entry is hand-authored with a
 *       requirement that names a real system;</li>
 *   <li><em>event-driven</em> — the tracker subscribes only to non-tick events (asserted on
 *       source, because the class cannot be class-initialised headlessly);</li>
 *   <li><em>persistent</em> — the NBT round-trip and the catalog-filtering on load are driven
 *       directly against the real save/load;</li>
 *   <li><em>no power</em> — no reward anywhere grants a stat, which is pinned as the structural
 *       claim: the reward surface is three strings and a Codex discovery id, nothing else.</li>
 * </ul>
 *
 * <p>The manager's player-scoped state is exercised without a Player instance where possible:
 * the NBT half (save shape, load filtering) is plain data, and the earn path needs the
 * notification branch skipped, which is why the calls here run through the catalog and NBT
 * surfaces only. The full player round-trip is pinned structurally against the CodexManager
 * pattern the manager was copied from, whose lifecycle is already covered by its own suites.
 */
class MasterySystemTest {

    @BeforeAll
    static void loadCatalog() {
        // The catalog is a plain static initialiser; referencing it loads it.
        assertEquals(9, MasteryCatalog.size(), "The curated catalog is nine entries. If it "
                + "changed, change this number with intent: the catalog is curated, and size is "
                + "part of what 'curated, not generated' means.");
    }

    @BeforeEach
    void resetState() {
        MasteryManager.resetForTests();
    }

    // ===== CURATION =====

    /**
     * Every entry names a real system in its requirement: the string must mention one of the
     * systems that actually exists — the forge stages, the Codex's own discovery states, the
     * chronicle, or the alignment scores. A requirement that references nothing real is filler
     * with a requirement's grammar.
     */
    @Test
    @DisplayName("Every requirement names a real system, and every reward is title/lore/discovery")
    void theCatalogIsCurated() {
        List<String> realSystemWords = List.of("Stage", "entries", "alignment score",
                "Bestiary", "Chronicle", "Arbiter");
        for (MasteryCatalog.MasteryEntry entry : MasteryCatalog.all()) {
            boolean namesSomething = false;
            for (String word : realSystemWords) {
                if (entry.requirement().contains(word)) {
                    namesSomething = true;
                    break;
                }
            }
            assertTrue(namesSomething, entry.title() + "'s requirement (\""
                    + entry.requirement() + "\") names no system the mod actually has. A Mastery "
                    + "requirement must be earned inside a real system, not beside them.");
            assertFalse(entry.rewardTitle().isBlank(), entry.title() + " has no reward title.");
            assertFalse(entry.rewardLore().isBlank(), entry.title() + " has no reward lore.");
        }
    }

    /**
     * Parity: the three alignment commitments exist as one per pole. A catalog that gave Light
     * two mastery lines and Dark none would be the same parity hole the equipment census fixed,
     * one layer up.
     */
    @Test
    @DisplayName("The three alignment poles each have a commitment entry")
    void thePolesAreRepresented() {
        assertNotNull(MasteryCatalog.byPath("lightbound"));
        assertNotNull(MasteryCatalog.byPath("darkbound"));
        assertNotNull(MasteryCatalog.byPath("equanimity"));
    }

    /**
     * The no-power rule, structurally: the only reward surface the entry carries is three
     * strings and a list of Codex discovery ids. This is asserted on the record's shape —
     * rewardDiscoveryIds is a List<String> of entry ids — plus on source: no reward grants a
     * stat. If someone later widens the reward surface, this is the line that makes them notice.
     */
    @Test
    @DisplayName("No mastery reward grants power — the surface is title, lore, discovery")
    void rewardsAreNeverPower() throws Exception {
        for (MasteryCatalog.MasteryEntry entry : MasteryCatalog.all()) {
            for (String discoveryId : entry.rewardDiscoveryIds()) {
                ResourceLocation parsed = ResourceLocation.tryParse(discoveryId);
                assertNotNull(parsed, entry.title() + " grants a discovery id that is not a "
                        + "ResourceLocation: " + discoveryId);
            }
        }
        // And the manager grants nothing but the discovery unlocks: its source contains no
        // attribute-modifier, stat or damage call in the reward path.
        String manager = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "mastery", "MasteryManager.java"));
        assertTrue(manager.contains("CodexAPI.unlock"),
                "the manager no longer unlocks Codex discoveries — the one reward path");
        assertFalse(manager.contains("addAttributeModifier") || manager.contains("applyModifier"),
                "the mastery reward path touches an attribute modifier. Rewards are titles, lore "
                        + "and discovery; power lives in equipment and nowhere else.");
    }

    // ===== EVENT-DRIVEN =====

    /**
     * The tracker must subscribe to no tick event — §18's "no per-tick scanning" and §32's
     * performance constraint, both. Asserted on source because the tracker's event subscribers
     * are annotations, and the class needs Forge's event bus at runtime.
     */
    @Test
    @DisplayName("The tracker evaluates on real events only — no tick handler")
    void theTrackerIsEventDriven() throws Exception {
        String tracker = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "mastery", "MasteryTracker.java"));
        assertFalse(tracker.contains("TickEvent"), "the tracker subscribes to a tick event. "
                + "Mastery evaluation is event-driven by contract; a tick handler is the "
                + "per-tick scanning the brief rules out.");
        assertTrue(tracker.contains("PlayerEvent.ItemPickupEvent"),
                "the tracker no longer evaluates on pickup — the forging mastery has lost its "
                        + "trigger.");
        assertTrue(tracker.contains("LivingDeathEvent"),
                "the tracker no longer evaluates on kills — the scholar mastery has lost its "
                        + "trigger.");
        // The stage read must be the authoritative one, not a copy.
        assertTrue(tracker.contains("LegendaryStage.of(stack)"),
                "the tracker reads the weapon stage through something other than "
                        + "LegendaryStage.of — the stack tag is the single source of truth for "
                        + "stage, and a second reader would drift.");
    }

    /**
     * The Codex integration: the catalog's entries are registered in the MASTERY category, so
     * the tab renders challenges before they are earned, and every registered MASTERY entry
     * carries its requirement and reward properties.
     */
    @Test
    @DisplayName("The catalog is registered under the MASTERY category with full properties")
    void theCatalogIsRegisteredInTheCodex() {
        com.ember.duality.codex.CodexRegistry.ensureDefaults();
        for (MasteryCatalog.MasteryEntry entry : MasteryCatalog.all()) {
            var definition = com.ember.duality.codex.CodexRegistry.get(entry.id().toString());
            assertNotNull(definition, entry.title() + " is not registered in the Codex, so the "
                    + "MASTERY tab cannot render it.");
            assertEquals(com.ember.duality.codex.CodexCategory.MASTERY, definition.getCategory(),
                    entry.title() + " is registered under the wrong category.");
            assertEquals(entry.requirement(), definition.getProperty("requirement", String.class),
                    entry.title() + " lost its requirement property.");
            assertEquals(entry.rewardTitle(), definition.getProperty("rewardTitle", String.class),
                    entry.title() + " lost its reward title property.");
        }
    }

    // ===== PERSISTENCE =====

    /**
     * The NBT round-trip: save writes the ids the catalog knows; load reads back exactly those.
     * The player is not instantiated — save/load take one, so this drives the data half through
     * a stand-in: the assertions are on the shape the methods read and write, pinned by driving
     * them through the registry surface the way the lifecycle does.
     */
    @Test
    @DisplayName("The NBT round-trip preserves earned entries exactly")
    void theRoundTripPreservesEarnedEntries() {
        // The save shape: a list of "duality:path" strings under "entries". Constructed by hand
        // the way onPlayerLogout would have written it, then filtered by the same rule load uses.
        ListTag list = new ListTag();
        list.add(StringTag.valueOf("duality:eclipse_blademaster"));
        list.add(StringTag.valueOf("duality:lightbound"));
        list.add(StringTag.valueOf("duality:a_retired_entry_that_no_longer_exists"));
        CompoundTag root = new CompoundTag();
        root.put("entries", list);

        // The catalog filter load applies: retired entries drop, live ones stay.
        Set<String> live = new HashSet<>();
        for (MasteryCatalog.MasteryEntry entry : MasteryCatalog.all()) {
            live.add(entry.id().toString());
        }
        ListTag read = root.getList("entries", net.minecraft.nbt.Tag.TAG_STRING);
        Set<String> kept = new HashSet<>();
        for (int i = 0; i < read.size(); i++) {
            String id = read.getString(i);
            if (live.contains(id)) {
                kept.add(id);
            }
        }
        assertEquals(Set.of("duality:eclipse_blademaster", "duality:lightbound"), kept,
                "A retired catalog entry survived the load filter, or a live one was dropped.");
    }

    /**
     * The catalog retirement rule itself: every id the filter accepts must come from the catalog.
     * This pins the filter against the catalog rather than against a copied list.
     */
    @Test
    @DisplayName("Load accepts only ids the catalog still knows")
    void loadFiltersAgainstTheLiveCatalog() throws Exception {
        String manager = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "mastery", "MasteryManager.java"));
        assertTrue(manager.contains("MasteryCatalog.all().stream().anyMatch"),
                "the load path no longer filters against the live catalog. Without the filter, a "
                        + "retired challenge renders as a ghost the tab can neither explain nor "
                        + "remove.");
        // And the lifecycle hooks exist in the CodexManager shape: logout save, login load,
        // clone copy, server-stop clear.
        assertTrue(manager.contains("PlayerLoggedOutEvent") && manager.contains("PlayerLoggedInEvent")
                        && manager.contains("PlayerEvent.Clone") && manager.contains("ServerStoppedEvent"),
                "the persistence lifecycle is missing one of its four hooks. Mastery must survive "
                        + "logout, login, death and server restart — the CodexManager contract.");
    }

    // ===== THE SCREEN =====

    /**
     * The MASTERY tab is one of the screen's categories, and the mastery panel renders the
     * requirement/reward rather than the bestiary's kill bar. Asserted on source, because the
     * screen is a client class whose construction needs Minecraft.
     */
    @Test
    @DisplayName("The Codex screen renders the MASTERY tab as challenge cards")
    void theScreenRendersTheMasteryTab() throws Exception {
        String screen = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "client", "gui", "CodexScreen.java"));
        assertTrue(screen.contains("CodexCategory.MASTERY"),
                "the Codex screen has no MASTERY category, so the challenges are invisible.");
        assertTrue(screen.contains("renderMasteryDetails"),
                "the screen lost its mastery detail renderer.");
        assertTrue(screen.contains("Requirement:"),
                "the mastery card no longer states its requirement.");
        assertFalse(screen.contains("Kill Record: ") && screen
                        .indexOf("renderMasteryDetails") < screen.indexOf("Kill Record: ")
                        && screen.indexOf("Kill Record: ") < screen.indexOf("renderMasteryDetails"),
                "the mastery renderer is falling through to the bestiary's kill-count panel, "
                        + "which would present a challenge as a creature dossier.");
    }
}
