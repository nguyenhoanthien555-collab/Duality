package com.ember.duality.boss;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.client.DefaultProfiles;
import com.ember.duality.mastery.MasteryCatalog;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B4's aftermath contracts: what the fight leaves behind, and what the world keeps.
 *
 * <p>Five surfaces, each assertable headlessly:
 * <ul>
 *   <li><b>The loot contract</b> (doc 09 §13.1) — the three TRANSCENDENT remains as BossManager
 *       actually spawns them: the fragment, the memory, and the essence, dropped through the same
 *       lane the Withered Heart rides. Pinned against BossManager's source, since the loot
 *       framework's ledger that once mirrored them is gone.</li>
 *   <li><b>The Codex entries</b> (doc 09 §14) — "The Arbiter" in BOSSES, "The First Wielder" in
 *       THE_RELIC, both pre-registered so the death-path unlocks land on a home that exists.</li>
 *   <li><b>The Mastery entry</b> — the encounter's non-power reward, a title and two discovery
 *       ids, nothing else.</li>
 *   <li><b>The world-memory round-trip</b> — the victory event, the site's position and
 *       dimension, and the chronicle line survive save/load intact, because the remembrance
 *       reflection reads them back across relogs.</li>
 *   <li><b>The handler's wiring</b> — source-pins for the Minecraft-bound half: the ledger-fed
 *       evolution, the finale staged off the death event without cancelling it, the remembrance
 *       recording, the crash-recovery pass.</li>
 * </ul>
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §4.3 — Arena Evolution (the rim breaks, the remembrance lock)
 * 09_THE_ARBITER.md §6.4 — the final moment
 * 09_THE_ARBITER.md §13.1 — the TRANSCENDENT trio
 * 09_THE_ARBITER.md §13.3 — the remembrance site
 * 09_THE_ARBITER.md §14 — the Codex entry
 * 09_THE_ARBITER.md §17.4 — the gate's permanence
 */
class ArbiterRemembranceTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");

    @BeforeAll
    static void registerEverything() {
        // Plain-data registration: the built-in profiles and the Codex's definitions. Neither
        // touches Minecraft state that needs bootstrapping.
        DefaultProfiles.registerAll();
        CodexRegistry.ensureDefaults();
    }

    // ------------------------------------------------------------------
    // Reading production source, the house way
    // ------------------------------------------------------------------

    private static String javaSource(String relativePath) throws IOException {
        Path file = MAIN_JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return stripComments(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** The source between two literal anchors, or fail with a message naming the anchors. */
    private static String section(String source, String begin, String end) {
        int from = source.indexOf(begin);
        assertTrue(from >= 0, "anchor not found: " + begin);
        int to = source.indexOf(end, from);
        assertTrue(to > from, "anchor not found after " + begin + ": " + end);
        return source.substring(from, to);
    }

    /** Source with comments blanked out, string and character literals left intact. */
    private static String stripComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"' || c == '\'') {
                int end = skipLiteral(source, i);
                out.append(source, i, end);
                i = end;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                while (i < source.length() && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                out.append('\n');
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static int skipLiteral(String source, int from) {
        char quote = source.charAt(from);
        int i = from + 1;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) return i + 1;
            i++;
        }
        return source.length();
    }

    // ==================================================================
    // §13.1: THE TRANSCENDENT TRIO — the loot contract
    // ==================================================================

    @Test
    @DisplayName("BossManager's drop chain spawns the actual trio — the items, not the ledger")
    void dropChainSpawnsTheTrio() throws IOException {
        String bossManager = javaSource("com/ember/duality/boss/BossManager.java");
        // The section runs from the Arbiter's branch to the next subscriber method, so it covers
        // all three spawnAtLocation calls.
        String branch = section(bossManager, "instanceof ArbiterProxyEntity",
                "public static void onEntityLeaveLevel");
        assertTrue(branch.contains("ModItems.ARBITERS_FRAGMENT.get()"));
        assertTrue(branch.contains("ModItems.MEMORY_OF_THE_FIRST.get()"));
        assertTrue(branch.contains("ModItems.TRANSCENDENT_ESSENCE.get()"),
                "the Arbiter's death must spawn all three remains through the same lane the "
                        + "Withered Heart rides — definitions alone drop nothing");
    }

    // ==================================================================
    // §14: THE CODEX ENTRIES
    // ==================================================================

    @Test
    @DisplayName("The Arbiter and its memory are pre-registered in the Codex")
    void codexEntriesPreRegistered() {
        var boss = CodexRegistry.get("duality:arbiter");
        assertNotNull(boss, "the Arbiter's Codex entry is missing — the death-path unlock and the "
                + "Slayer chronicle both need a home that exists before the first kill");
        assertEquals(CodexCategory.BOSSES, boss.getCategory());
        assertEquals("The Arbiter", boss.getTitleKey());

        var memory = CodexRegistry.get("duality:relic_memory_arbiter");
        assertNotNull(memory, "the Relic's memory of its creator (§14) is missing from the Codex");
        assertEquals(CodexCategory.THE_RELIC, memory.getCategory(),
                "the First Wielder's memory belongs to the Relic's own category, not the bestiary");
        assertEquals("The First Wielder", memory.getTitleKey());
        assertEquals("duality:arbiter_victory", memory.getProperty("unlockedBy", String.class),
                "the memory's unlock key must match the event the handler records");
        assertNotNull(memory.getProperty("lore", String.class),
                "the memory entry carries its grief-tinged lore");
    }

    // ==================================================================
    // THE MASTERY ENTRY — non-power, by the catalog's own rules
    // ==================================================================

    @Test
    @DisplayName("The Threshold Stilled: one mastery, a title, two discoveries, no power")
    void masteryEntryIsNonPower() {
        var entry = MasteryCatalog.byPath("threshold_stilled");
        assertNotNull(entry, "the encounter's mastery is missing from the catalog");
        assertEquals("The Threshold Stilled", entry.title());
        assertEquals("Wielder the Arbiter Waited For", entry.rewardTitle(),
                "the reward is the title doc 09's closing line earns");
        assertEquals(List.of("duality:arbiter", "duality:relic_memory_arbiter"),
                entry.rewardDiscoveryIds(),
                "the discovery rewards are the two Codex entries the fight unlocks");
        for (String id : entry.rewardDiscoveryIds()) {
            assertNotNull(net.minecraft.resources.ResourceLocation.tryParse(id),
                    id + " is not a valid ResourceLocation — a discovery id the Codex cannot parse "
                            + "unlocks nothing");
        }
    }

    // ==================================================================
    // §13.3: THE WORLD-MEMORY ROUND-TRIP
    // ==================================================================

    @Test
    @DisplayName("The remembrance record survives save/load — the reflection reads it back later")
    void remembranceRoundTrips() {
        WorldMemoryData memory = new WorldMemoryData();
        memory.recordEvent("arbiter_victory");
        memory.setChoice("arbiter_remembrance_pos", "100|64|-200");
        memory.setChoice("arbiter_remembrance_dim", "minecraft:overworld");
        memory.addChronicleEntry("The Threshold Falls Silent",
                "The Arbiter is at peace. The Anchor glows faintly.", 123456L);

        CompoundTag tag = memory.save(new CompoundTag());
        WorldMemoryData reloaded = WorldMemoryData.load(tag);

        assertTrue(reloaded.hasEventOccurred("arbiter_victory"),
                "the victory event did not survive the round-trip");
        assertEquals("100|64|-200", reloaded.getChoice("arbiter_remembrance_pos", ""),
                "the site's position did not survive the round-trip");
        assertEquals("minecraft:overworld", reloaded.getChoice("arbiter_remembrance_dim", ""),
                "the site's dimension did not survive the round-trip");
        var records = reloaded.getChronicleRecords();
        assertEquals(1, records.size());
        assertEquals("The Threshold Falls Silent", records.get(0).title());
        assertEquals(123456L, records.get(0).gameTime());
    }

    // ==================================================================
    // THE HANDLER'S WIRING — source-pins for the Minecraft-bound half
    // ==================================================================

    @Test
    @DisplayName("placeArena feeds the gate's platform ledger — D4's record of what may be un-placed")
    void manifestRecordsTheLedger() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String manifest = section(handler, "public static boolean manifest", "private static long[] placeArena");
        assertTrue(manifest.contains("long[] platformLedger = placeArena(level, center);"),
                "the manifest route must keep what placeArena placed");
        assertTrue(manifest.contains(
                        "gate.recordManifestation(center, level.dimension().location(), platformLedger);"),
                "the ledger must reach the gate's SavedData — every removal pass reads it back");
    }

    @Test
    @DisplayName("A rim column falls only if the ledger knows it AND it still wears the route's stone")
    void rimRemovalChecksLedgerAndIdentity() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String removal = section(handler, "private static void removePlatformRim",
                "private static void showRimTell");
        assertTrue(removal.contains("ArbiterGateData.get(level).getPlatformBlocks()"),
                "the removal pass must iterate the gate's ledger, not the disc — original terrain "
                        + "inside the disc is never the route's to remove (D4)");
        assertTrue(removal.contains(
                        "state.is(Blocks.END_STONE) || state.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)"),
                "ledger membership is necessary but not sufficient — anything a player built on "
                        + "the scar since must survive the rim break");
    }

    @Test
    @DisplayName("Phase transitions drive the evolution: Reckoning cracks, Shattering breaks the rim")
    void evolutionRidesThePhases() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String transitions = section(handler, "private static void checkPhaseTransition",
                "private static void announcePhase");
        assertTrue(transitions.contains("evolveArenaForPhase(arbiter, phase.phaseName());"),
                "the arena's answer must ride the boss framework's own phase transitions");

        String evolution = section(handler, "private static void evolveArenaForPhase",
                "private static void crackPlatform");
        assertTrue(evolution.contains("\"reckoning\" -> crackPlatform(arbiter);"),
                "phase 2's decay is the cracks (§4.3)");
        assertTrue(evolution.contains(
                        "\"shattering\" -> scheduleRimBreak(arbiter, ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS);"),
                "phase 3's decay is the rim break to the smaller disc (§4.3)");

        String scheduling = section(handler, "private static void scheduleRimBreak",
                "private static void removePlatformRim");
        assertTrue(scheduling.contains(
                        "level.getGameTime() + ArbiterRules.RIM_BREAK_DELAY_TICKS"),
                "the break must be scheduled after the fairness window, not applied on transition");
    }

    @Test
    @DisplayName("The death records the remembrance: event, site, chronicle, Codex, Mastery")
    void deathRecordsTheRemembrance() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String death = section(handler, "public static void onArbiterDeath",
                "private static void recordRemembrance");
        assertFalse(death.contains("setCanceled"),
                "the death event is never cancelled — BossManager's drops and the Slayer chronicle "
                        + "run off the same event, and a half-cancelled death is a half-dead boss");
        assertTrue(death.contains("recordRemembrance(level, center, ctx);"),
                "the remembrance must be recorded in the same tick as the death");

        String record = section(handler, "private static void recordRemembrance",
                "public static void onPlayerDeath");
        assertTrue(record.contains("memory.recordEvent(\"arbiter_victory\")"));
        assertTrue(record.contains("memory.setChoice(\"arbiter_remembrance_pos\""));
        assertTrue(record.contains("memory.setChoice(\"arbiter_remembrance_dim\""));
        assertTrue(record.contains("memory.addChronicleEntry(\"The Threshold Falls Silent\""));
        assertTrue(record.contains(
                        "CodexMemoryData.get(level).completeEntry(RELIC_MEMORY_ENTRY, CodexCategory.THE_RELIC)"),
                "the Relic's memory unlocks world-wide at the victory (§14)");
        assertTrue(record.contains("MasteryManager.earn(participant, MASTERY_PATH)"),
                "every online participant earns the encounter's mastery");
    }

    @Test
    @DisplayName("The finale stages every §6.4 beat from the rules' own timeline")
    void finaleStagesTheDocTimeline() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String runner = section(handler, "private static void runPendingFinales",
                "private static void playFinaleStage");
        assertTrue(runner.contains("ArbiterRules.FINALE_DONE_AT_TICKS"),
                "the finale runner must end on the rules' own done-tick, not a local number");

        String stage = section(handler, "private static void playFinaleStage",
                "private static void checkRemembranceVisits");
        assertTrue(stage.contains("ArbiterRules.FINALE_DIRECT_LINE"),
                "the direct line must come from the rules, where the test pins it verbatim");
        assertTrue(stage.contains("Blocks.CRYING_OBSIDIAN"),
                "§13.3's 'glows faintly' is the darkened Anchor's crying obsidian");
        assertTrue(stage.contains(
                        "ArbiterRules.FINALE_SEAL_AT_TICKS + ArbiterRules.RIM_BREAK_DELAY_TICKS"),
                "the victory lock gets the same fairness window as the Shattering's rim");
        assertTrue(stage.contains("VoiceManager.request(manifestPlayer, Trigger.ARBITER_DEATH)"),
                "§6.4's closing whisper is the Relic's own death line");
        assertTrue(stage.contains("VoiceManager.request(manifestPlayer, Trigger.ARBITER_AFTERMATH)"),
                "the aftermath beat closes the encounter");
    }

    @Test
    @DisplayName("Revisits: the rare reflection is throttled, gated on the Relic, and heals a lost seal")
    void remembranceVisitsAreRareAndRecoverTheSeal() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        String visits = section(handler, "private static void checkRemembranceVisits",
                "private static BlockPos parsePos");
        assertTrue(visits.contains("hasEventOccurred(\"arbiter_victory\")"),
                "the visit pass reads the world's own record of the victory");
        assertTrue(visits.contains("ArbiterRules.REMEMBRANCE_REFLECTION_COOLDOWN_TICKS"),
                "'a rare reflection' means throttled — once per window, not once per tick");
        assertTrue(visits.contains("hasRelicEquipped"),
                "§13.3 is the Relic's memory; it speaks only for its wielder");
        assertTrue(visits.contains("Trigger.ARBITER_REMEMBRANCE"),
                "the reflection is the §13.3 line, through the voice framework");
        assertTrue(visits.contains("removePlatformRim(level, center, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS)"),
                "the crash-recovery pass must re-apply the remembrance lock — idempotent, so it "
                        + "can simply run whenever anyone stands near the silent Threshold");
    }

    @Test
    @DisplayName("The Memory of the First speaks its five lines and is never consumed")
    void memoryItemSpeaksAndStays() throws IOException {
        String item = javaSource("com/ember/duality/item/MemoryOfTheFirstItem.java");
        // §2.1's history, as the Arbiter would say it — every line pinned verbatim, because the
        // item's whole point is that this is the one place the Arbiter speaks at length.
        for (String line : List.of(
                "I was the first.",
                "I forged it. I bound the Light and the Darkness together, and it answered.",
                "For a time, I held perfect Balance. No one has held it since.",
                "I reached further. I tried to become Balance itself... and the Relic refused me.",
                "It was right to refuse. What is left of me waited at the Threshold — for you.")) {
            assertTrue(item.contains("\"" + line + "\""),
                    "the memory's line \"" + line + "\" is not spoken verbatim");
        }

        String use = section(item, "public InteractionResultHolder<ItemStack> use",
                "public void appendHoverText");
        assertTrue(use.contains("i * LINE_SPACING_TICKS"),
                "the memory plays a line at a time, spaced — not a five-line dump");
        assertFalse(use.contains("shrink") || use.contains("hurtAndBreak"),
                "the memory is the artifact — using it must never consume or damage it");
        assertTrue(use.contains("USE_COOLDOWN_TICKS"),
                "re-hearable, but not re-floodable: the use is cooled down");
    }
}
