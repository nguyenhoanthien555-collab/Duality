package com.ember.duality.encounter;

import com.ember.duality.client.DefaultProfiles;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.progression.PlayerProgressionData;
import com.ember.duality.threat.ThreatTier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the hidden hunters actually registered, and how the ambush is wired — the C1 counterpart
 * of {@code ArbiterRemembranceTest}.
 *
 * <p>Two assertion styles, split along the one line that matters for the JVM:
 * <ul>
 *   <li><b>The lore lane as real objects</b> — the Codex entries are plain data, registered
 *       through {@code DefaultProfiles.registerAll()} (the ArbiterRemembranceTest fixture
 *       pattern). Their categories, titles and teaching lore are asserted against the live
 *       definitions; the material drops themselves are the ItemStacks the tracker spawns, pinned
 *       against its source below.</li>
 *   <li><b>The elite lane as source pins</b> — {@code EliteRegistry}'s class initializer binds
 *       vanilla entity types and cannot even load in a plain JVM
 *       ({@code ExceptionInInitializerError: Not bootstrapped} — the CodexPigFallbackTest
 *       finding), so the profiles are pinned against the registration source the same way that
 *       test pins its resolvers. The pin that matters most is the one the card names outright:
 *       by-ID-only registration, never the entity-type overload, so no ordinary night vindicator
 *       ever rolls as Lucen.</li>
 * </ul>
 *
 * <p>Plus the tracker's wiring (the Minecraft-bound half, pinned the house way), the progression
 * lane the gate reads (its NBT round-trip is real — NBT is plain data), and the materials'
 * assets.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 04_THREAT_FRAMEWORK.md — the EPIC/LEGENDARY bands the hunters wear
 * 09_THE_ARBITER.md — the mid-game bridge (hours 15–25)
 * tasks/plan.md C1 — the card: gate, types, tiers, codex, materials, never-both
 */
class HiddenHunterRegistrationTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");
    private static final Path MAIN_RESOURCES = Path.of("src", "main", "resources");

    @BeforeAll
    static void registerEverything() {
        // The lore lane only, exactly as the headless fixtures reach it: plain-data registration
        // through registerAll(), with the Codex defaults restored afterwards the way
        // ArbiterRemembranceTest leaves them — other suites (MasterySystemTest among them) read
        // those defaults and this fixture must not leave the registry emptier than it found it.
        // The elite lane is deliberately NOT driven here — see the class Javadoc — which is also
        // why registerAll() itself must never touch EliteRegistry.
        CodexRegistry.clear();
        DefaultProfiles.registerAll();
        CodexRegistry.ensureDefaults();
    }

    // ------------------------------------------------------------------
    // Reading production source and assets, the house way
    // ------------------------------------------------------------------

    private static String javaSource(String relativePath) throws IOException {
        Path file = MAIN_JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return stripComments(Files.readString(file, StandardCharsets.UTF_8));
    }

    private static String resource(String relativePath) throws IOException {
        Path file = MAIN_RESOURCES.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such resource file: " + file.toAbsolutePath());
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** The source between two literal anchors, or fail with a message naming the anchors. */
    private static String section(String source, String begin, String end) {
        int from = source.indexOf(begin);
        assertTrue(from >= 0, "anchor not found: " + begin);
        int to = source.indexOf(end, from);
        assertTrue(to > from, "anchor not found after " + begin + ": " + end);
        return source.substring(from, to);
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
    // THE CODEX ENTRIES — bestiary with plain titles (fixture, real objects)
    // ==================================================================

    @Test
    @DisplayName("Both hunters have bestiary entries with plain titles and teaching lore")
    void codexEntriesAreBestiaryWithPlainTitles() {
        var lucen = CodexRegistry.get(HiddenHunterRules.LUCEN_ID);
        var vesper = CodexRegistry.get(HiddenHunterRules.VESPER_ID);
        assertNotNull(lucen, "first sight (the manifest) unlocks this entry — it must pre-exist");
        assertNotNull(vesper, "Vesper's entry must pre-exist the same way");

        for (var entry : new CodexRegistry.Definition[]{lucen, vesper}) {
            assertEquals(CodexCategory.BESTIARY, entry.getCategory(),
                    entry.getEntryId() + " belongs in the bestiary, the named-mobs shelf");
            // The house convention for this category: plain display strings, not translation keys.
            assertFalse(entry.getTitleKey().startsWith("codex."), entry.getEntryId()
                    + " uses a plain title like every other bestiary entry");
            assertFalse(entry.getDescriptionKey().isBlank(), entry.getEntryId()
                    + " carries the player-facing half of the combat read");
        }
        assertEquals("Lucen the Dawnblade", lucen.getTitleKey());
        assertEquals("Vesper the Duskbow", vesper.getTitleKey());
        // The lore is the teachable read: the duel says stand and parry, the skirmish says move.
        assertTrue(lucen.getDescriptionKey().contains("parry"),
                "Lucen's lore teaches the duel's answer");
        assertTrue(vesper.getDescriptionKey().contains("stillness")
                        || vesper.getDescriptionKey().contains("no safe distance"),
                "Vesper's lore teaches the skirmish's answer");
        // And the category really holds them.
        var bestiary = CodexRegistry.getByCategory(CodexCategory.BESTIARY);
        assertTrue(bestiary.stream().anyMatch(e -> e.getEntryId().equals(HiddenHunterRules.LUCEN_ID))
                        && bestiary.stream().anyMatch(e -> e.getEntryId().equals(HiddenHunterRules.VESPER_ID)),
                "the bestiary category must list both hunters");
    }

    // ==================================================================
    // THE ELITE PROFILES — by ID only, no burst (source pins)
    // ==================================================================

    @Test
    @DisplayName("The hunters register by ID only — never the entity-type overload")
    void eliteProfilesRegisterByIdOnly() throws IOException {
        String elites = section(javaSource("com/ember/duality/client/DefaultProfiles.java"),
                "public static void registerHiddenHunterElites()",
                "private static void registerSoundProfiles()");
        assertEquals(2, occurrences(elites, "EliteRegistry.register("),
                "exactly two profile registrations — one per hunter");
        assertFalse(elites.contains("EntityType"),
                "the entity-type overload would let MobRarityEvents.rollElite roll these "
                        + "profiles on natural spawns — ordinary night vindicators would "
                        + "sometimes BE Lucen. The hunters are gated ambushes, never "
                        + "spawn-table residents");
    }

    @Test
    @DisplayName("Lucen: LEGENDARY vindicator, volley + guard, health and speed but no attack burst")
    void lucenProfileIsTheDuel() throws IOException {
        String elites = section(javaSource("com/ember/duality/client/DefaultProfiles.java"),
                "public static void registerHiddenHunterElites()",
                "private static void registerSoundProfiles()");
        String lucen = section(elites, "HiddenHunterRules.LUCEN_ID", "HiddenHunterRules.VESPER_ID");

        assertTrue(lucen.contains(".threatTier(ThreatTier.LEGENDARY)"), "the LEGENDARY band");
        assertTrue(lucen.contains(".targetMobType(HiddenHunterRules.LUCEN_TYPE)"),
                "the vindicator body — the string hand-off from the rules class");
        // The duel's two abilities: the volley punishes fleeing, the shield mirrors the parry.
        assertTrue(lucen.contains(".addAbility(\"arrow_volley\", 160, 1.0)"));
        assertTrue(lucen.contains(".addAbility(\"bone_shield\", 600, 1.0)"));
        assertTrue(lucen.contains("addTag(\"hidden_hunter\")"));
        assertTrue(lucen.contains("addTag(\"light\")"));
        assertTrue(lucen.contains("addLootTag(HiddenHunterRules.LOOT_TAG)"));
        assertTrue(lucen.contains(".codexEntryId(HiddenHunterRules.LUCEN_ID)"));
        // The no-burst pin, the whole point of her numbers: the LEGENDARY rarity multiplier is
        // already her damage; an attack modifier on top would one-shot mid-game armor.
        assertFalse(elites.contains("attack_damage"),
                "neither hunter carries an attack-damage modifier — the rarity multiplier is "
                        + "the burst, and adding to it breaks the mid-game band");
        assertTrue(lucen.contains("\"generic.max_health\", \"multiply\", 1.5"));
        assertTrue(lucen.contains("\"generic.movement_speed\", \"multiply\", 1.10"),
                "a little speed so the duel cannot be simply outrun");
        assertTrue(lucen.contains("\"#FFD700\""), "Lucen reads gold in the UI");
    }

    @Test
    @DisplayName("Vesper: EPIC pillager, faster volley + rot aura, the skirmish that punishes stillness")
    void vesperProfileIsTheSkirmish() throws IOException {
        String elites = section(javaSource("com/ember/duality/client/DefaultProfiles.java"),
                "public static void registerHiddenHunterElites()",
                "private static void registerSoundProfiles()");
        int vesperFrom = elites.indexOf("HiddenHunterRules.VESPER_ID");
        assertTrue(vesperFrom >= 0, "Vesper's block not found");
        String vesper = elites.substring(vesperFrom);

        assertTrue(vesper.contains(".threatTier(ThreatTier.EPIC)"), "the EPIC band");
        assertTrue(vesper.contains(".targetMobType(HiddenHunterRules.VESPER_TYPE)"),
                "the pillager body — a crossbow carrier that does not burn in daylight");
        assertTrue(vesper.contains(".addAbility(\"arrow_volley\", 100, 1.1)"),
                "the volley on a shorter cooldown than Lucen's — it finds a stationary target");
        assertTrue(vesper.contains(".addAbility(\"plague_aura\", 160, 1.0)"),
                "the rot aura poisons a melee camper");
        assertTrue(vesper.contains("addTag(\"dark\")"));
        assertTrue(vesper.contains("\"generic.max_health\", \"multiply\", 2.0"));
        assertTrue(vesper.contains("\"generic.movement_speed\", \"multiply\", 1.15"));
        assertTrue(vesper.contains("\"#7A5FB5\""), "Vesper reads dusk-violet in the UI");
    }

    // ==================================================================
    // THE REGISTRATION LANES — headless safety and reload survival
    // ==================================================================

    @Test
    @DisplayName("registerAll() carries the lore but never EliteRegistry — the headless contract")
    void registerAllStaysHeadlessSafe() throws IOException {
        String registerAll = section(javaSource("com/ember/duality/client/DefaultProfiles.java"),
                "public static void registerAll()", "private static void registerHiddenHunterLore()");
        assertTrue(registerAll.contains("registerHiddenHunterLore()"),
                "the hunters' codex entries ride with registerAll() — the plain-data half");
        assertFalse(registerAll.contains("EliteRegistry"),
                "registerAll() is the headless fixtures' entry point; the EliteRegistry lane "
                        + "loads vanilla entity types and must stay out of it");
    }

    @Test
    @DisplayName("The reload listener brings back both halves, in order")
    void reloadBringsBackBothHalves() throws IOException {
        String listener = javaSource("com/ember/duality/content/ContentReloadListener.java");
        int registerAll = listener.indexOf("DefaultProfiles.registerAll()");
        int elites = listener.indexOf("DefaultProfiles.registerHiddenHunterElites()");
        assertTrue(registerAll >= 0, "the listener re-runs registerAll() on reload");
        assertTrue(elites > registerAll,
                "the listener must also re-run the elites lane — EliteRegistry is cleared with "
                        + "every other registry, and the hunters' profiles only come back through "
                        + "this call. Without it, /reload unregisters the hunters entirely");
    }

    // ==================================================================
    // THE TRACKER — gate wiring (source pins)
    // ==================================================================

    @Test
    @DisplayName("Every gate condition is really consulted, in the rules class's own words")
    void theTrackerWiresEveryConditionOfTheGate() throws IOException {
        String tracker = javaSource("com/ember/duality/encounter/HiddenHunterTracker.java");
        // The gate: the progression milestone read, not a local guess.
        assertTrue(tracker.contains("ProgressionManager.hasMilestone(player, HiddenHunterRules.GATE_MILESTONE)"),
                "the gate is the first_legendary_kill milestone, read through the progression lane");
        // The exploration condition: sky darkness and Y position fed to the pure function.
        assertTrue(tracker.contains("HiddenHunterRules.isExplorationConditionMet(level.isNight(), player.getY(), depthY)"));
        // Spacing: the player's persistent stamp against the clock.
        assertTrue(tracker.contains("HiddenHunterRules.isSpacingRespected("));
        assertTrue(tracker.contains("putLong(TAG_LAST_AMBUSH"),
                "the stamp is written at the manifest, not the kill — a lost duel must not chain");
        // Free: the encounter framework's own answer.
        assertTrue(tracker.contains("EncounterAPI.isInEncounter(player)"));
        // Never-both: the single-entry refusal, before any player is considered.
        assertTrue(tracker.contains("if (!activeAmbush.isEmpty()) return;"),
                "the never-both invariant's enforcement point — refuse while any ambush is live");
        // The roll and the pick come from the rules class too.
        assertTrue(tracker.contains("HiddenHunterRules.passesAmbushRoll("));
        assertTrue(tracker.contains("HiddenHunterRules.pickHunter("));
        // And the cadence: every CHECK_INTERVAL_TICKS, not per tick.
        assertTrue(tracker.contains("HiddenHunterRules.CHECK_INTERVAL_TICKS"));
    }

    @Test
    @DisplayName("The tuning is config-driven, with the rules class as the defaults")
    void theTuningIsConfigDriven() throws IOException {
        String config = javaSource("com/ember/duality/registry/DualityConfig.java");
        assertTrue(config.contains("push(\"hidden_hunters\")"), "the hidden_hunters config section");
        // The defaults are the rules' defaults — one source of truth for the pacing.
        assertTrue(config.contains("HiddenHunterRules.DEFAULT_MIN_SPACING_TICKS"));
        assertTrue(config.contains("HiddenHunterRules.DEFAULT_AMBUSH_CHANCE"));
        assertTrue(config.contains("HiddenHunterRules.DEFAULT_DEPTH_Y"));
        // And the tracker reads the live values, not the constants.
        String tracker = javaSource("com/ember/duality/encounter/HiddenHunterTracker.java");
        assertTrue(tracker.contains("DualityConfig.hunterMinSpacingTicks.get()"));
        assertTrue(tracker.contains("DualityConfig.hunterAmbushChance.get()"));
        assertTrue(tracker.contains("DualityConfig.hunterAmbushDepthY.get()"));
    }

    // ==================================================================
    // THE TRACKER — the hunt runs through the frameworks' surfaces (source pins)
    // ==================================================================

    @Test
    @DisplayName("The manifest is a deliberate spawn: no spawn events, weapon by hand, persistence")
    void theManifestIsADeliberateSpawn() throws IOException {
        String tracker = javaSource("com/ember/duality/encounter/HiddenHunterTracker.java");
        assertFalse(tracker.contains("finalizeSpawn"),
                "finalizeSpawn would fire MobSpawnEvent.FinalizeSpawn — the rarity roll, the "
                        + "elemental affix roll, the threat assignment — all for natural spawns; "
                        + "the hunters are none of those");
        assertTrue(tracker.contains("setPersistenceRequired()"),
                "an escaped hunter stays in the world rather than despawning with its chunk");
        assertTrue(tracker.contains("setItemSlot(EquipmentSlot.MAINHAND"),
                "the weapon is the identity, placed by hand");
        assertTrue(tracker.contains("Items.IRON_AXE") && tracker.contains("Items.CROSSBOW"),
                "Lucen's axe and Vesper's crossbow");
        // Rarity before the join event, elite after it — the WardenDepths champion order.
        int rarity = tracker.indexOf("MobRarityManager.setRarity");
        int apply = tracker.indexOf("MobRarityApplier.apply");
        int join = tracker.indexOf("level.addFreshEntity");
        int attach = tracker.indexOf("EliteManager.attach");
        assertTrue(rarity >= 0 && apply > rarity && join > apply && attach > join,
                "rarity is set and applied before the join event (its subscribers re-apply "
                        + "visuals and announce LEGENDARY presence), and the elite attaches "
                        + "after it, stacking profile modifiers on the rarity multipliers");
    }

    @Test
    @DisplayName("Lifecycle, presence, codex and drops all go through the frameworks' own surfaces")
    void theHuntRunsThroughTheFrameworksSurfaces() throws IOException {
        String tracker = javaSource("com/ember/duality/encounter/HiddenHunterTracker.java");
        // The encounter: the framework's context, the documented direct activation.
        assertTrue(tracker.contains("EncounterAPI.startEncounter(EncounterContext.builder()"));
        assertTrue(tracker.contains("new ResourceLocation(HiddenHunterRules.ENCOUNTER_TYPE)"),
                "the ambush registers under duality:hidden");
        assertTrue(tracker.contains("EncounterManager.activate(encounterId)"),
                "activation has no API wrapper (startBossEncounter hides it behind the boss "
                        + "type) — the documented direct call, made from inside the encounter "
                        + "package for exactly this reason");
        assertTrue(tracker.contains("EncounterAPI.endVictory(m.encounterId())"),
                "the hunter's death ends the encounter in victory");
        assertTrue(tracker.contains("EncounterAPI.abort("),
                "the framework cannot see a dead quarry or a vanished hunter — the tracker aborts");
        // Pillar 4: presence.
        assertTrue(tracker.contains("PresenceAPI.createEntityPresence("),
                "the manifestation is announced through the presence system");
        // First sight and first kill, through the codex API.
        assertTrue(tracker.contains("CodexAPI.unlock(player, profile.getCodexEntryId(), CodexDiscoveryState.DISCOVERED"),
                "first sight (the manifest) unlocks the bestiary entry");
        assertTrue(tracker.contains("CodexDiscoveryState.MASTERED"),
                "the kill completes it");
        // The marker that survives death — EliteManager detaches before drops.
        assertTrue(tracker.contains("putString(TAG_HUNTER, hunterId)"),
                "the manifest stamps the hunter's elite id into persistent data");
        assertTrue(occurrences(tracker, "getString(TAG_HUNTER)") >= 2,
                "both the victory and the drops handlers identify the dead hunter through the "
                        + "marker, because EliteManager.onEntityDeath detaches before "
                        + "LivingDropsEvent fires");
        // The materials themselves.
        assertTrue(tracker.contains("ModItems.DAWNBLADE_SIGIL"));
        assertTrue(tracker.contains("ModItems.DUSK_FLETCHING"));
        assertTrue(tracker.contains("event.getLootingLevel() >= 3"),
                "Looting III earns the second material");
    }

    // ==================================================================
    // THE GATE'S PROGRESSION LANE — milestone + NBT round-trip
    // ==================================================================

    @Test
    @DisplayName("The first-Legendary-kill milestone is earned on the death path and persists")
    void theGateIsAProgressionMilestone() throws IOException {
        // The checker: the milestone exists and asks exactly one Legendary-band kill.
        String manager = javaSource("com/ember/duality/progression/ProgressionManager.java");
        assertTrue(manager.contains("MILESTONES.put(\"first_legendary_kill\""),
                "the milestone the gate reads must be a real progression milestone");
        assertTrue(manager.contains("data.getLegendaryKills() >= 1"));
        // The death path: Enemy + rarity-tagged + player killer, mirroring MobRarityEvents.
        String deathPath = section(manager, "public static void onLivingDeath",
                "private static void checkMilestones");
        assertTrue(deathPath.contains("instanceof net.minecraft.world.entity.monster.Enemy"));
        assertTrue(deathPath.contains("MobRarityManager.hasRarity("));
        assertTrue(deathPath.contains("MobRarity.LEGENDARY"),
                "Legendary or above — a Godlike kill unambiguously passed the bar too");
        assertTrue(deathPath.contains("incrementLegendaryKill()"));

        // And the counter survives save/load — NBT is plain data, so this is a real round-trip.
        PlayerProgressionData fresh = new PlayerProgressionData();
        CompoundTag tag = fresh.serialize();
        assertEquals(0, tag.getInt("legendaryKills"), "a fresh player has no Legendary kills");
        tag.putInt("legendaryKills", 3);
        PlayerProgressionData loaded = PlayerProgressionData.deserialize(tag);
        assertEquals(3, loaded.getLegendaryKills(), "the counter round-trips");
        assertEquals(3, loaded.serialize().getInt("legendaryKills"), "and re-serializes");
        assertFalse(loaded.hasMilestone("first_legendary_kill"),
                "the counter and the milestone are separate — checkMilestones promotes it");
        ListTag milestones = new ListTag();
        milestones.add(StringTag.valueOf("first_legendary_kill"));
        tag.put("milestones", milestones);
        assertTrue(PlayerProgressionData.deserialize(tag).hasMilestone("first_legendary_kill"),
                "the milestone persists as a plain string list, which is what hasMilestone reads "
                        + "on the next session");
    }

    // ==================================================================
    // THE MATERIALS' ASSETS
    // ==================================================================

    @Test
    @DisplayName("Both materials are real items with models, textures and lang")
    void itemsAndTheirAssetsExist() throws IOException {
        String modItems = javaSource("com/ember/duality/registry/ModItems.java");
        assertTrue(modItems.contains("ITEMS.register(\"dawnblade_sigil\""));
        assertTrue(modItems.contains("ITEMS.register(\"dusk_fletching\""));

        for (String name : new String[]{"dawnblade_sigil", "dusk_fletching"}) {
            // The model: generated-item shape pointing at its own texture.
            JsonObject model = JsonParser.parseString(
                    resource("assets/duality/models/item/" + name + ".json")).getAsJsonObject();
            assertEquals("item/generated", model.get("parent").getAsString());
            assertEquals("duality:item/" + name,
                    model.getAsJsonObject("textures").get("layer0").getAsString());
            // The texture: a real PNG.
            Path png = MAIN_RESOURCES.resolve("assets/duality/textures/item/" + name + ".png");
            assertTrue(Files.isRegularFile(png), "missing texture: " + png);
            byte[] head = Files.readAllBytes(png);
            assertTrue(head.length > 8 && head[0] == (byte) 0x89 && head[1] == 0x50
                            && head[2] == 0x4E && head[3] == 0x47,
                    name + ".png is not a PNG");
        }

        // The lang: item names, the manifest lines the tracker speaks, and the lore.
        JsonObject lang = JsonParser.parseString(
                resource("assets/duality/lang/en_us.json")).getAsJsonObject();
        assertEquals("Dawnblade Sigil", lang.get("item.duality.dawnblade_sigil").getAsString());
        assertEquals("Dusk-Fletching", lang.get("item.duality.dusk_fletching").getAsString());
        assertTrue(lang.has("duality.hunter.lucen.manifest")
                        && lang.has("duality.hunter.vesper.manifest"),
                "the tracker's Component.translatable keys must exist");
        assertTrue(lang.has("item.duality.dawnblade_sigil.desc"));
        assertTrue(lang.has("item.duality.dusk_fletching.desc"));
    }
}
