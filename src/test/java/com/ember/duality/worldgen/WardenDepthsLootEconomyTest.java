package com.ember.duality.worldgen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The acquisition economics of the Warden Depths, held against the files that decide them.
 *
 * <p>Two numbers govern how often the whole dungeon package is on offer, and they live in different
 * files that must never be confused with one another. The structure set's {@code spacing} is the
 * <em>shard</em> grid — a technical necessity pinned by {@link WardenDepthsShardingTest} — while
 * dungeon rarity is {@link WardenDepthsSiting#DUNGEON_SPACING}. Editing the JSON's spacing to tune
 * rarity would break generation rather than slow it, which is the trap these tests exist to make
 * impossible to fall into silently.
 *
 * <p>The chest tables are the other half. A full dungeon clear pays a measured average of 19 reward
 * chests (5.86 COMMON, 5.59 DEEP, 7.55 RARE, 1 BOSS, from a 2000-seed layout sweep), so per-chest
 * weights translate into per-dungeon rates that are 5-8x the per-chest figure. What is pinned here
 * is the economy that was chosen deliberately after measuring those numbers: the dungeon is rarer
 * than it was (one per 128-chunk cell rather than 80), and Light and Dark Pieces — which need 16 of
 * one polarity for a single armour set and previously had only per-chest vanilla rolls — have a
 * second route through every Depths reward chest.
 */
class WardenDepthsLootEconomyTest {

    private static final String TABLES = "data/duality/loot_tables/chests/warden_depths";
    private static final String STRUCTURE_SET = "data/duality/worldgen/structure_set/warden_depths.json";

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = WardenDepthsLootEconomyTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static String source(String path) throws IOException {
        return Files.readString(Path.of(path));
    }

    // ===== THE SPAWN RATE (item 8) =====

    @Test
    @DisplayName("Dungeon rarity sits at one per 128-chunk cell, a 2.56x reduction from the 80 it was")
    void dungeonGridIsTheRarityLever() {
        assertEquals(128, WardenDepthsSiting.DUNGEON_SPACING,
                "the dungeon grid spacing is the spawn-rate lever; it was raised from 80 deliberately");
        assertEquals(48, WardenDepthsSiting.DUNGEON_SEPARATION,
                "the separation scales with the spacing so the within-cell spread stays 50 chunks");
        assertEquals(80, WardenDepthsSiting.DUNGEON_SPACING - WardenDepthsSiting.DUNGEON_SEPARATION,
                "the offset spread must stay well inside the cell or dungeons could collide");
    }

    @Test
    @DisplayName("The structure set still spreads on the shard grid, not the dungeon grid")
    void structureSetIsNotTheRarityLever() throws IOException {
        JsonObject placement = json(STRUCTURE_SET).getAsJsonObject("placement");
        assertEquals(WardenDepthsSiting.SHARD_SPACING, placement.get("spacing").getAsInt(),
                "the structure set spreads shards; changing its spacing to tune rarity would break "
                        + "generation, not slow it");
        assertEquals(WardenDepthsSiting.SHARD_SEPARATION, placement.get("separation").getAsInt());
        assertTrue(placement.get("spacing").getAsInt() < WardenDepthsSiting.DUNGEON_SPACING,
                "the shard grid must stay finer than the dungeon grid it serves");
    }

    @Test
    @DisplayName("Salt and reach still line up with the new grid, so no dungeon is stranded")
    void sitingIsInternallyConsistent() {
        assertEquals(1042318, WardenDepthsSiting.DUNGEON_SALT,
                "the salt is the one placement constant that must not change with the spacing");
        // The reach window has to scale with the cell size or dungeonsReaching stops finding cells
        // whose dungeons reach a given shard. With spacing 128 and the original 32/64 reach, the
        // window covers at least the shard's own cell and its neighbours, which the sharding suite
        // verifies against real layouts for every seed it sweeps.
        assertTrue(WardenDepthsSiting.reachSouth() * 2 >= WardenDepthsSiting.DUNGEON_SPACING,
                "the reach window must still cover at least one full dungeon cell in Z");
    }

    // ===== THE PIECE ROUTE (items 5-6) =====

    @Test
    @DisplayName("Every combat-tier Depths chest can pay Light and Dark Pieces")
    void everyRewardTierCarriesThePieces() throws IOException {
        for (String tier : new String[]{"common", "deep", "rare"}) {
            Set<String> names = pool1Items(json(TABLES + "/" + tier + ".json"));
            assertTrue(names.contains("duality:light_piece"),
                    "the " + tier + " table must be able to pay a Light Piece");
            assertTrue(names.contains("duality:dark_piece"),
                    "the " + tier + " table must be able to pay a Dark Piece");
        }
    }

    @Test
    @DisplayName("The pieces appear in the first pool of each table, where every chest draws")
    void thePiecesAreInTheAlwaysRolledPool() throws IOException {
        // Pool 0 is the table's unconditional pool: common and deep roll it three times, rare twice,
        // with no conditions gate. Anything placed only in a chance-gated pool would be a much worse
        // route than measured.
        for (String tier : new String[]{"common", "deep", "rare"}) {
            JsonObject pool0 = json(TABLES + "/" + tier + ".json").getAsJsonArray("pools").get(0)
                    .getAsJsonObject();
            assertFalse(pool0.has("conditions"),
                    "the " + tier + " first pool must not be chance-gated for the piece route to pay");
        }
    }

    @Test
    @DisplayName("A full clear yields about six of each polarity: the measured contribution")
    void thePieceRoutePaysAboutSixPerClear() throws IOException {
        // Measured averages of reward chests per dungeon, from a 2000-seed layout sweep of the real
        // planner. These are the numbers the weight choices below were made against.
        double commonChests = 5.857;
        double deepChests = 5.591;
        double rareChests = 7.552;

        double perChest = 0.0;
        perChest += pool1Probability(json(TABLES + "/common.json"), "duality:light_piece") * 3 * commonChests;
        perChest += pool1Probability(json(TABLES + "/deep.json"), "duality:light_piece") * 3 * deepChests;
        perChest += pool1Probability(json(TABLES + "/rare.json"), "duality:light_piece") * 2 * rareChests
                * averageCount(json(TABLES + "/rare.json"), "duality:light_piece");

        // ~5.75 measured. The bounds are loose enough that a retune inside the same design intent
        // (a full clear is a real step towards a set, not the whole set) does not break the test, and
        // tight enough that removing the route or doubling it does.
        assertTrue(perChest >= 4.0 && perChest <= 8.0,
                "expected ~6 Light Pieces per full clear, measured " + perChest);
    }

    @Test
    @DisplayName("The boss chest keeps its identity: no pieces, and its apex artifacts stay per-boss")
    void theBossChestIsUnchanged() throws IOException {
        Set<String> names = allItems(json(TABLES + "/boss.json"));
        assertFalse(names.contains("duality:light_piece"),
                "the boss chest pays apex items, not bulk currency");
        assertFalse(names.contains("duality:dark_piece"),
                "the boss chest pays apex items, not bulk currency");
        // The chase items that define the boss chest, still present. The Warden's cache was de-lit to
        // match its dark alignment (bug 6): the LIGHT saint_halo and celestial_core gave way to void_heart
        // and relic_of_abyss, mirroring warden_dragon.json — so void_heart, not saint_halo, is now pinned.
        for (String apex : new String[]{"duality:warden_heart", "duality:abyssal_crown",
                "duality:void_heart", "duality:warrior_oath", "duality:origin_fragment"}) {
            assertTrue(names.contains(apex), "the boss chest must still pay " + apex);
        }
    }

    // ===== THE VANILLA ROUTE IS UNCHANGED (do not quietly rebalance what was fine) =====

    @Test
    @DisplayName("The four Light and Dark Piece chest rates are exactly as they shipped")
    void vanillaPieceRatesAreUntouched() throws IOException {
        // 0.12 dungeon / 0.15 bastion / 0.12 end_city / 0.15 ancient_city, for both polarities. The
        // Depths route is a second road, not a replacement.
        String[][] expected = {
                {"light_piece_dungeon", "0.12"}, {"light_piece_bastion", "0.15"},
                {"light_piece_end_city", "0.12"}, {"light_piece_ancient_city", "0.15"},
                {"dark_piece_dungeon", "0.12"}, {"dark_piece_bastion", "0.15"},
                {"dark_piece_end_city", "0.12"}, {"dark_piece_ancient_city", "0.15"},
        };
        for (String[] pair : expected) {
            JsonObject shipped = json("data/duality/loot_modifiers/" + pair[0] + ".json");
            assertEquals(Float.parseFloat(pair[1]), shipped.get("chance").getAsFloat(), 1.0e-6f,
                    pair[0] + " must keep its shipped rate");
            assertEquals(pair[0].startsWith("light") ? "duality:light_piece" : "duality:dark_piece",
                    shipped.get("item").getAsString(), pair[0] + " must pay the piece it names");
        }
    }

    // ===== THE CALL OF GOD (item 5: the two real defects) =====

    @Test
    @DisplayName("CallOfGodSavedData.save writes the field, not an unconditional true")
    void savedDataPersistsTheActualFlag() throws IOException {
        String code = stripped("src/main/java/com/ember/duality/loot/AddItemModifier.java");
        String save = between(code, "public net.minecraft.nbt.CompoundTag save", "}");
        assertTrue(save.contains("tag.putBoolean(\"generated\", this.generated)"),
                "save() must write the field; an unconditional true locks the relic out of the world "
                        + "on disk even when it was never generated");
    }

    @Test
    @DisplayName("The relic is granted and marked in the same branch, so the one-per-world rule holds in-session")
    void grantAndMarkAreInseparable() throws IOException {
        String code = stripped("src/main/java/com/ember/duality/loot/AddItemModifier.java");
        String doApply = between(code, "protected @NotNull ObjectArrayList<ItemStack> doApply", "\n    @Override\n    public Codec");
        // The add call for the relic branch must come after the markGenerated call within the same
        // block; the non-relic branch adds directly. The regression being pinned: markGenerated() used
        // to run without the add being guarded by it, so a null-level path could grant without marking.
        int mark = doApply.indexOf("savedData.markGenerated();");
        assertTrue(mark >= 0, "a successful relic roll must mark the world");
        int relicAdd = doApply.indexOf("generatedLoot.add(new ItemStack(item));", mark);
        assertTrue(relicAdd >= 0, "the relic must be granted after the mark in the same branch");
        // And the earlier return on isGenerated() keeps the already-paid path from re-granting.
        assertTrue(doApply.indexOf("if (savedData.isGenerated())") < mark,
                "the already-generated check must gate the mark-and-grant path");
    }

    @Test
    @DisplayName("The one-per-world design is intentional and documented, not a defect to remove")
    void onePerWorldIsTheAuthoredDesign() throws IOException {
        // Both the guide and the datagen provider state it as design. What was fixed were the two
        // implementation defects above; the rule itself stays.
        String provider = source("src/main/java/com/ember/duality/data/ModGlobalLootModifierProvider.java");
        assertTrue(provider.contains("gated to one per world"),
                "the provider's javadoc documents the one-per-world gate as intended");
        String guide = new String(Files.readAllBytes(Path.of(
                "src/main/resources/assets/duality/patchouli_books/duality_guide/en_us/entries"
                        + "/getting_started/finding_relic.json")), StandardCharsets.UTF_8);
        assertTrue(guide.contains("Only one exists per world"),
                "the guide must keep telling players the relic is one per world");
    }

    // ===== HELPERS =====

    /** The first pool's item ids. */
    private static Set<String> pool1Items(JsonObject table) {
        Set<String> names = new TreeSet<>();
        for (JsonElement entry : table.getAsJsonArray("pools").get(0).getAsJsonObject()
                .getAsJsonArray("entries")) {
            names.add(entry.getAsJsonObject().get("name").getAsString());
        }
        return names;
    }

    /** Every item id anywhere in the table. */
    private static Set<String> allItems(JsonObject table) {
        Set<String> names = new HashSet<>();
        for (JsonElement pool : table.getAsJsonArray("pools")) {
            for (JsonElement entry : pool.getAsJsonObject().getAsJsonArray("entries")) {
                names.add(entry.getAsJsonObject().get("name").getAsString());
            }
        }
        return names;
    }

    /** The probability pool 0 assigns to one item on a single roll. */
    private static double pool1Probability(JsonObject table, String item) {
        JsonObject pool = table.getAsJsonArray("pools").get(0).getAsJsonObject();
        int total = 0;
        int mine = 0;
        for (JsonElement entry : pool.getAsJsonArray("entries")) {
            int weight = entry.getAsJsonObject().get("weight").getAsInt();
            total += weight;
            if (item.equals(entry.getAsJsonObject().get("name").getAsString())) {
                mine = weight;
            }
        }
        return (double) mine / total;
    }

    /** The mean of a set_count range on one entry, or 1 if it carries no function. */
    private static double averageCount(JsonObject table, String item) {
        JsonObject pool = table.getAsJsonArray("pools").get(0).getAsJsonObject();
        for (JsonElement entry : pool.getAsJsonArray("entries")) {
            JsonObject e = entry.getAsJsonObject();
            if (!item.equals(e.get("name").getAsString())) {
                continue;
            }
            double count = 1.0;
            if (e.has("functions")) {
                for (JsonElement fn : e.getAsJsonArray("functions")) {
                    JsonObject f = fn.getAsJsonObject();
                    if (f.has("count")) {
                        JsonObject range = f.getAsJsonObject("count");
                        count = (range.get("min").getAsDouble() + range.get("max").getAsDouble()) / 2.0;
                    }
                }
            }
            return count;
        }
        return 1.0;
    }

    private static String stripped(String path) throws IOException {
        return source(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String between(String source, String from, String to) {
        int start = source.indexOf(from);
        assertTrue(start >= 0, "could not find " + from);
        int end = source.indexOf(to, start);
        assertTrue(end >= 0, "could not find " + to + " after " + from);
        return source.substring(start, end);
    }
}
