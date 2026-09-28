package com.ember.duality.relic.memory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the memory revelations are wired — the Minecraft-bound half of C2, pinned the house way
 * (the {@code HiddenHunterRegistrationTest} / {@code VoiceManagerLogoutTest} convention): the
 * arithmetic itself is proven for real in {@code RelicMemoryRulesTest}, but the driver, the
 * registrations and the config bind Minecraft types and cannot even load in a plain JVM, so
 * their contracts are asserted against source.
 *
 * <p>The pin that matters most is the one the card names outright: <em>every memory line routes
 * through the cooldown-guarded path; no direct call site bypasses it.</em> A {@code RELIC_MEMORY_*}
 * trigger may be spoken from exactly one place — {@code RelicMemoryWhisper.fireIfTheMomentIsQuiet},
 * behind the {@code shouldFireMemoryBeat} conjunction — and the whole of {@code src/main/java}
 * is walked to prove no other file even names the triggers.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 03_RELIC_PERSONALITY.md — the Law of Silence (rare or nothing)
 * tasks/plan.md C2 — the priority slot, the guarded path, the curated line count
 */
class RelicMemoryWiringTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");

    private static final String[] MEMORY_TRIGGER_NAMES = {
            "RELIC_MEMORY_AFFINITY_40", "RELIC_MEMORY_AFFINITY_60", "RELIC_MEMORY_AFFINITY_80",
            "RELIC_MEMORY_NETHER", "RELIC_MEMORY_BOSS_EASY", "RELIC_MEMORY_BOSS_HARD",
            "RELIC_MEMORY_BOSS_EXTREME"
    };

    /**
     * The only files with a reason to name a RELIC_MEMORY trigger in code. The gametest suite is
     * the one sanctioned reader: it builds its line pools from {@code DialogueDB.linesFor} to
     * count spoken whispers against the wire - it names the triggers but can never speak one.
     */
    private static final List<String> THE_TRIGGER_FILES = List.of(
            "com/ember/duality/gametest/MidgameBridgeGameTests.java",
            "com/ember/duality/relic/DialogueDB.java",
            "com/ember/duality/relic/memory/RelicMemoryRules.java",
            "com/ember/duality/relic/memory/RelicMemoryWhisper.java",
            "com/ember/duality/relic/voice/VoiceRegistry.java");

    // ------------------------------------------------------------------
    // Reading production source, the house way
    // ------------------------------------------------------------------

    private static String rawSource(String relativePath) throws IOException {
        Path file = MAIN_JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String javaSource(String relativePath) throws IOException {
        return stripComments(rawSource(relativePath));
    }

    /** The source between two literal anchors, or fail with a message naming the anchors. */
    private static String section(String source, String begin, String end) {
        int from = source.indexOf(begin);
        assertTrue(from >= 0, "anchor not found: " + begin);
        int to = source.indexOf(end, from);
        assertTrue(to > from, "anchor not found after " + begin + ": " + end);
        return source.substring(from, to);
    }

    /** The brace-matched body of the method whose source contains the signature anchor. */
    private static String methodBody(String source, String signatureAnchor) {
        int at = source.indexOf(signatureAnchor);
        assertTrue(at >= 0, "method not found: " + signatureAnchor);
        int open = source.indexOf('{', at);
        assertTrue(open > at, "method body not found: " + signatureAnchor);
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) return source.substring(open, i + 1);
            }
        }
        throw new AssertionError("unbalanced braces after: " + signatureAnchor);
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + 1)) {
            count++;
        }
        return count;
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
    // THE GUARDED PATH — the card's own verification bullet
    // ==================================================================

    @Test
    @DisplayName("Every memory line routes through the guarded path; no direct call site exists")
    void everyMemoryLineRoutesThroughTheGuardedPath() throws IOException {
        // One walk collects the whole of src/main/java; three pins run over it.
        List<String> namers = new ArrayList<>();
        List<Path> others = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN_JAVA)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                String relative = MAIN_JAVA.relativize(file).toString().replace('\\', '/');
                if (occurrences(source, "RELIC_MEMORY_") > 0) namers.add(relative);
                if (!THE_TRIGGER_FILES.contains(relative)) others.add(file);
            }
        }

        // 1. The census: who names the prefix at all, so every new mention is a deliberate act.
        //    The ArbiterBossHandler entry is B4's remembrance CODEX ENTRY ID
        //    ("duality:relic_memory_arbiter") — a string constant, not a Trigger; it cannot speak.
        //    The MidgameBridgeGameTests entry is the headless verification suite reading the line
        //    pools through DialogueDB — a reader, never a speaker.
        assertEquals(List.of(
                        "com/ember/duality/boss/ArbiterBossHandler.java",
                        "com/ember/duality/gametest/MidgameBridgeGameTests.java",
                        "com/ember/duality/relic/DialogueDB.java",
                        "com/ember/duality/relic/memory/RelicMemoryRules.java",
                        "com/ember/duality/relic/memory/RelicMemoryWhisper.java",
                        "com/ember/duality/relic/voice/VoiceRegistry.java"),
                namers.stream().sorted().toList(),
                "the memory triggers may be named by exactly the files with a reason to");

        // 2. Outside the sanctioned trigger files, the qualified form never appears — an uninvited
        //    file cannot even name a Trigger value in code.
        for (Path file : others) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(source.contains("Trigger.RELIC_MEMORY_"),
                    MAIN_JAVA.relativize(file) + " names a memory trigger it has no right to");
        }

        // 3. No direct call site anywhere: the driver hands its pending beat's trigger
        //    indirectly (beat.trigger()), so these patterns match NOWHERE in src/main — the
        //    only road from a RELIC_MEMORY trigger to the framework runs through the record
        //    built inside the guarded path.
        Pattern directRequest = Pattern.compile("request\\([^)]*RELIC_MEMORY_");
        Pattern directGetRandom = Pattern.compile("getRandom\\([^)]*RELIC_MEMORY_");
        for (Path file : others) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(directRequest.matcher(source).find(),
                    MAIN_JAVA.relativize(file) + " calls request() with a memory trigger directly");
            assertFalse(directGetRandom.matcher(source).find(),
                    MAIN_JAVA.relativize(file) + " fetches a memory line directly");
        }
        // And inside the driver: exactly one request call, inside the quiet-moment gate,
        // behind the conjunction.
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        assertEquals(1, occurrences(driver, "VoiceManager.request("),
                "exactly one way for a memory to reach the framework");
        String fire = methodBody(driver, "private static void fireIfTheMomentIsQuiet");
        assertTrue(fire.contains("VoiceManager.request("),
                "the request must live in the quiet-moment gate");
        assertTrue(fire.indexOf("shouldFireMemoryBeat") < fire.indexOf("VoiceManager.request("),
                "the conjunction is checked before the request — never after");
        assertTrue(fire.contains("return"), "the gate must be able to refuse");
    }

    // ==================================================================
    // THE REGISTRATION — the existing affinity-milestone priority slot
    // ==================================================================

    @Test
    @DisplayName("All seven register into the affinity-milestone slot: MEDIUM + AFFINITY + warm")
    void everyMemoryTriggerRegistersInTheAffinityMilestoneSlot() throws IOException {
        String registry = javaSource("com/ember/duality/relic/voice/VoiceRegistry.java");
        assertEquals(7, occurrences(registry, "RELIC_MEMORY_"),
                "seven register calls, each naming a trigger exactly once (comments are stripped, "
                        + "so nothing else can carry the name)");
        for (String name : MEMORY_TRIGGER_NAMES) {
            String call = section(registry, "register(" + name, ");");
            assertTrue(call.contains("MEDIUM"),
                    name + " must sit in the affinity-milestone priority tier (MEDIUM)");
            assertTrue(call.contains("VoiceCategory.AFFINITY"),
                    name + " must share the milestone category — the 80-tick cooldown that keeps "
                            + "a memory out of a milestone's breath");
            assertTrue(call.contains("RELIC_VOICE_WARM"),
                    name + " wears the milestone's own warm voice");
        }
    }

    // ==================================================================
    // THE DRIVER'S WIRING
    // ==================================================================

    @Test
    @DisplayName("The driver feeds every rule and stamps every bookkeeping map on fire")
    void theDriverWiresEveryRule() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        // The rules are all consulted, never reimplemented.
        assertTrue(driver.contains("RelicMemoryRules.crossedThreshold("));
        assertTrue(driver.contains("RelicWhisper.calcAffinity("),
                "the bond formula is RelicWhisper's own — the 40/60/80 band must read the same "
                        + "bond the 25/50/75/100 milestones do");
        assertTrue(driver.contains("RelicMemoryRules.isInCombat("));
        assertTrue(driver.contains("getLastHurtByMobTimestamp"));
        assertTrue(driver.contains("getLastHurtMobTimestamp"));
        assertTrue(driver.contains("RelicMemoryRules.isCooldownElapsed("));
        assertTrue(driver.contains("DualityConfig.relicMemoryCooldownTicks.get()"),
                "the spacing is config-driven, like the hunters' tuning");
        assertTrue(driver.contains("RelicMemoryRules.shouldFireMemoryBeat("));
        assertTrue(driver.contains("RelicMemoryRules.isSessionSettled("));
        // The gates: relic equipped, world-persistent moments unrecorded until spoken.
        assertTrue(occurrences(driver, "hasRelicEquipped()") >= 2,
                "both the tick and the boss lane require the relic");
        assertTrue(driver.contains("hasEventOccurred("));
        assertTrue(driver.contains("recordEvent("));
        // Session bookkeeping exists at all.
        assertTrue(driver.contains("sessionStart.putIfAbsent("));
    }

    @Test
    @DisplayName("The mark advances only on fire — a deferred revelation is delayed, never lost")
    void theMarkAdvancesOnlyOnFire() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        // The read side: crossings are measured against the mark.
        String tick = methodBody(driver, "public static void onPlayerTick");
        assertTrue(tick.contains("memoryMark.getOrDefault("));
        assertFalse(tick.contains("memoryMark.put("),
                "the tick may only READ the mark — advancing it on crossing would skip a "
                        + "revelation deferred by combat");
        // The write side: exactly once, inside the fire gate.
        assertEquals(1, occurrences(driver, "memoryMark.put("),
                "the mark advances in exactly one place");
        String fire = methodBody(driver, "private static void fireIfTheMomentIsQuiet");
        assertTrue(fire.contains("memoryMark.put("), "…and that place is the fire gate");
    }

    @Test
    @DisplayName("A place-memory speaks only in its place — leaving the Nether returns the beat")
    void thePlaceMemorySpeaksOnlyInItsPlace() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        String tick = methodBody(driver, "public static void onPlayerTick");
        // The cancel: a held Nether beat outside the Nether is dropped, unrecorded.
        assertTrue(tick.contains("NETHER_EVENT_ID.equals(held.momentEventId())"),
                "the held beat is identified by its moment id");
        assertTrue(tick.contains("&& !inNether"),
                "the cancel fires only outside the Nether");
        // The earn: only in the Nether, only while unrecorded, only when nothing is owed.
        assertTrue(tick.contains("hasEventOccurred(RelicMemoryRules.NETHER_EVENT_ID)"));
        assertTrue(tick.contains("&& inNether"));
        // Cancel before earn before fire — a beat dropped this tick cannot also be re-earned.
        assertTrue(tick.indexOf("NETHER_EVENT_ID.equals(") < tick.indexOf("hasEventOccurred("));
        assertTrue(tick.indexOf("hasEventOccurred(") < tick.indexOf("fireIfTheMomentIsQuiet("));
    }

    @Test
    @DisplayName("The boss lane mirrors RelicWhisper's own kill lane")
    void theBossLaneMirrorsRelicWhisper() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        String boss = methodBody(driver, "public static void onBossVictory");
        assertTrue(boss.contains("RelicWhisper.isBoss("),
                "the boss definition is RelicWhisper's own — the revelations land on exactly the "
                        + "kills the victory commentary names");
        assertTrue(boss.contains("player.getHealth() / player.getMaxHealth()"));
        assertTrue(boss.contains("RelicMemoryRules.bossMomentEventId("));
        assertTrue(boss.contains("RelicMemoryRules.bossMomentTrigger("));
        assertTrue(boss.contains("hasEventOccurred(eventId)"),
                "a band already spoken for in this world owes nothing");
        assertTrue(boss.contains("pending.containsKey("),
                "a beat already owed is not displaced by a second moment");
    }

    @Test
    @DisplayName("Logout clears the session state but keeps the spacing stamp — the relog guard")
    void theLogoutContractMirrorsVoiceManager() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        assertTrue(driver.contains("PlayerEvent.PlayerLoggedOutEvent"), "the layer must hear logouts");
        assertTrue(driver.contains("sessionStart.remove(pid)"));
        assertTrue(driver.contains("memoryMark.remove(pid)"));
        assertTrue(driver.contains("pending.remove(pid)"));
        // Clearing the spacing stamp would let a player reset the memory spacing by relogging —
        // the same reasoning VoiceManagerLogoutTest pins for the category cooldowns.
        Pattern spacingCleared = Pattern.compile(
                "onPlayerLoggedOut[\\s\\S]{0,400}?lastMemoryBeatAt\\.remove");
        assertFalse(spacingCleared.matcher(driver).find(),
                "the spacing stamp is keyed on game time and must survive relogin");
    }

    @Test
    @DisplayName("Server stop wipes the spacing stamp too — the cross-world guard, not a relog")
    void serverStopClearsTheSpacingStamp() throws IOException {
        String driver = javaSource("com/ember/duality/relic/memory/RelicMemoryWhisper.java");
        // The stamp survives relogin (pinned above) but must NOT survive a world switch: it is absolute
        // game time, and this static map outlives the world in single-player's shared JVM. A stamp from an
        // old world's higher game time, carried into a newer world, reads as "spacing not elapsed" and
        // suppresses the first revelation. Server stop is not a relog — you cannot rejoin the same world
        // without it — so wiping here fixes the bleed without weakening the relog guard.
        assertTrue(driver.contains("ServerStoppedEvent"),
                "the layer must hear server stop, or its game-time spacing stamp bleeds across worlds");
        Pattern spacingWiped = Pattern.compile(
                "onServerStop[\\s\\S]{0,400}?lastMemoryBeatAt\\.clear");
        assertTrue(spacingWiped.matcher(driver).find(),
                "server stop must wipe the spacing stamp so a new world's first revelation is not suppressed");
    }

    // ==================================================================
    // THE SHARED AUTHORITY — one formula, one boss definition, no drift
    // ==================================================================

    @Test
    @DisplayName("RelicWhisper's affinity formula and boss definition are the shared authority")
    void theSharedAuthorityIsRelicWhispersOwn() throws IOException {
        String whisper = javaSource("com/ember/duality/relic/RelicWhisper.java");
        assertTrue(whisper.contains("public static int calcAffinity("),
                "the bond formula is public — the memory band reads the same bond as the milestones");
        assertTrue(whisper.contains("public static boolean isBoss("),
                "the boss definition is public — the memory lane names the same kills");
    }

    // ==================================================================
    // THE TUNING — config-driven, like every C-card before it
    // ==================================================================

    @Test
    @DisplayName("The spacing is config-driven with the rules class as its default authority")
    void theTuningIsConfigDriven() throws IOException {
        String config = javaSource("com/ember/duality/registry/DualityConfig.java");
        String section = section(config, "B.push(\"relic_memory\")", "B.pop()");
        assertTrue(section.contains("cooldown_ticks"));
        assertTrue(section.contains("RelicMemoryRules.DEFAULT_MEMORY_COOLDOWN_TICKS"),
                "the default lives in the rules class, the single authority");
        assertTrue(section.contains("0, 72_000"),
                "0 is the off-switch for spacing; an hour is the ceiling");
    }

    // ==================================================================
    // THE CONTENT — the line budget and the enum's precedent
    // ==================================================================

    @Test
    @DisplayName("The line budget is small and curated: seven pools, seventeen lines")
    void theLineBudgetIsSmallAndCurated() throws IOException {
        String db = javaSource("com/ember/duality/relic/DialogueDB.java");
        int[] expectedPerPool = {3, 3, 3, 2, 2, 2, 2};
        int total = 0;
        for (int i = 0; i < MEMORY_TRIGGER_NAMES.length; i++) {
            String pool = section(db,
                    "LINES.put(Trigger." + MEMORY_TRIGGER_NAMES[i] + ", List.of(", "))");
            int lines = occurrences(pool, "\"") / 2;
            assertEquals(expectedPerPool[i], lines,
                    MEMORY_TRIGGER_NAMES[i] + " pool size — the curated budget");
            total += lines;
        }
        assertEquals(17, total,
                "the whole memory revelation budget — the Law of Silence is a line count");
    }

    @Test
    @DisplayName("The enum values follow the ARBITER precedent: authored beats, declared as such")
    void theEnumFollowsTheArbiterPrecedent() throws IOException {
        String raw = rawSource("com/ember/duality/relic/DialogueDB.java");
        String enumBlock = section(raw, "// === RELIC MEMORY REVELATIONS", "private static final Map");
        for (String name : MEMORY_TRIGGER_NAMES) {
            assertTrue(enumBlock.contains(name + ","), name + " is declared in the Trigger enum");
        }
        assertTrue(enumBlock.contains("RelicMemoryWhisper"),
                "the declaration names its one permitted driver");
    }
}
