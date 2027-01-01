package com.ember.duality.mob.rarity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The "all tiers drop" contract, pinned against MobRarityLoot's own source.
 *
 * <p>MobRarityLoot builds its pools from ModItems, which throws "Not bootstrapped" outside a live
 * game, so it cannot be exercised headlessly. This reads the production source the house way and
 * pins the rebalance that closed the "Common and Uncommon drop nothing" hole: every one of the six
 * tiers maps to a non-empty pool; Common, Uncommon and Rare all have a chance floor above zero; the
 * old "Rare or better" gate is gone; and the two apex tiers guarantee one signature drop before the
 * Looting-scaled extras (Design Bible 10 §5.1-5.2).
 */
class MobRarityLootTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");
    private static final String SOURCE = "com/ember/duality/mob/rarity/MobRarityLoot.java";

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

    @Test
    @DisplayName("All six rarity tiers map to a pool, and every pool holds real items")
    void everyTierHasANonEmptyPool() throws IOException {
        String src = javaSource(SOURCE);
        String poolFor = section(src, "private static List<RegistryObject<Item>> poolFor",
                "private static int rollCount");
        for (String arm : new String[]{
                "case COMMON -> COMMON_POOL;", "case UNCOMMON -> UNCOMMON_POOL;",
                "case RARE -> RARE_POOL;", "case EPIC -> EPIC_POOL;",
                "case LEGENDARY -> LEGENDARY_POOL;", "case GODLIKE -> GODLIKE_POOL;"}) {
            assertTrue(poolFor.contains(arm), "poolFor must route every tier to its pool — missing: " + arm);
        }
        assertFalse(poolFor.contains("List.of()"),
                "no tier may fall through to an empty pool — that was the Common/Uncommon hole");

        // Each pool declaration references real ModItems, so none is an empty list.
        for (String pool : new String[]{"COMMON_POOL", "UNCOMMON_POOL", "RARE_POOL",
                "EPIC_POOL", "LEGENDARY_POOL", "GODLIKE_POOL"}) {
            assertTrue(section(src, pool + " = List.of(", ");").contains("ModItems."),
                    pool + " must hold at least one real item");
        }

        // The bottom tiers pull from the existing starter items; the apex tiers absorbed the
        // orphaned relics the rebalance wired in (B5), so those never sit unreachable.
        assertTrue(src.contains("ModItems.DAWN_EMBER"), "Common drops the starter artifacts");
        assertTrue(src.contains("ModItems.KINDLED_WICK"), "Uncommon drops the low-tier relics");
        assertTrue(src.contains("ModItems.LIGHTNING_ORB") && src.contains("ModItems.FROST_CRYSTAL"),
                "the orphaned Legendary artifacts are wired into a pool");
        assertTrue(src.contains("ModItems.EQUINOX_CROWN"), "Godlike drops apex non-capstone relics");
    }

    @Test
    @DisplayName("Common, Uncommon and Rare all carry a chance floor above zero")
    void lowTiersDropSomething() throws IOException {
        String chanceFor = section(javaSource(SOURCE), "double[] band = switch (rarity) {", "double t =");
        assertTrue(chanceFor.contains("case COMMON -> new double[]{0.008, 0.025};"),
                "Common must have a modest rebalanced chance band");
        assertTrue(chanceFor.contains("case UNCOMMON -> new double[]{0.02, 0.06};"),
                "Uncommon sits just above Common");
        assertTrue(chanceFor.contains("case RARE -> new double[]{0.06, 0.18};"),
                "Rare stays meaningfully above zero without flooding drops");
        assertFalse(chanceFor.contains("{0.00,") || chanceFor.contains("{0.0,"),
                "no tier keeps a dead 0.00 floor — that made the band's bottom meaningless");
        for (String tier : new String[]{"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "GODLIKE"}) {
            assertTrue(chanceFor.contains("case " + tier + " ->"),
                    "chanceFor must cover every tier — missing: " + tier);
        }
    }

    @Test
    @DisplayName("The Rare gate is gone; apex tiers guarantee a signature before Looting-scaled extras")
    void apexGuaranteeAndNoRareGate() throws IOException {
        String src = javaSource(SOURCE);
        assertFalse(src.contains("isAtLeast(MobRarity.RARE)"),
                "the 'Rare or better' gate was the all-tiers hole — it must be gone");

        String handler = section(src, "public static void onLivingDrops", "private static double chanceFor");
        assertTrue(handler.contains("instanceof ServerPlayer"),
                "rarity loot stays player-kill gated — it rewards the fight, not fall damage");

        String apex = section(handler, "if (rarity.isAtLeast(MobRarity.LEGENDARY))", "} else {");
        int guaranteed = apex.indexOf("addDrop(");
        int extras = apex.indexOf("int extras = rollCount(rarity);");
        assertTrue(guaranteed >= 0 && extras > guaranteed,
                "a Legendary/Godlike kill must spawn one guaranteed signature BEFORE rolling the extras");
        assertTrue(apex.contains("for (int i = 0; i < extras; i++)"),
                "the extras ride a Looting-scaled loop on top of the guaranteed drop");
    }

    @Test
    @DisplayName("v3.0.0 apex loot rebalance: Legendary 35-50% (+1 roll), Godlike 45-60% (+1 roll), no boss exclusives")
    void v3ApexLootRebalanceAndBossExclusion() throws IOException {
        String src = javaSource(SOURCE);
        String chanceFor = section(src, "double[] band = switch (rarity) {", "double t =");
        assertTrue(chanceFor.contains("case LEGENDARY -> new double[]{0.20, 0.38};"),
                "Legendary bonus roll band must be 20%..38%");
        assertTrue(chanceFor.contains("case GODLIKE -> new double[]{0.25, 0.45};"),
                "Godlike bonus roll band must be 25%..45%");

        String rollCount = section(src, "private static int rollCount", "private static List<RegistryObject<Item>> filterOutBossExclusives");
        assertTrue(rollCount.contains("case LEGENDARY -> 1;"),
                "Legendary must grant at most 1 bonus roll on top of the guaranteed drop");
        assertTrue(rollCount.contains("case GODLIKE -> 1;"),
                "Godlike must grant at most 1 bonus roll on top of the guaranteed drop");

        // MobRarityLoot must wire the boss-exclusive filter into its drop path
        assertTrue(src.contains("filterOutBossExclusives("),
                "MobRarityLoot must filter boss-exclusive items out of every rarity pool");
        assertTrue(src.contains("MobRarityRollCalculator.isBossExclusiveItem("),
                "MobRarityLoot must delegate boss-exclusive checks to MobRarityRollCalculator");

        // Boss-exclusive items must never be rolled by random rarity mobs
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "sovereign_echo_heart")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "sovereign_scale")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "sovereign_resonance_relic")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "warden_dragon_trophy")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "dragon_essence")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "nether_soul")));
        assertTrue(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "warden_heart")));

        // General high-tier relics remain eligible
        assertFalse(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "relic_of_sol")));
        assertFalse(MobRarityRollCalculator.isBossExclusiveItem(new net.minecraft.resources.ResourceLocation("duality", "colossus")));
    }
}
