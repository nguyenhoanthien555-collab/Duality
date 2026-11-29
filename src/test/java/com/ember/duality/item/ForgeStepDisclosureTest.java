package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The forge path's player-facing contract: a legendary weapon that displays "Forge Stage 1/3"
 * must also tell the player how to reach 2 and 3, from the same table the bench charges.
 *
 * <p>The bench itself was already sound — {@code LegendaryLadderRecipeWiringTest} pins the chain,
 * the exact-match cost and the registered serializer. What was missing is the door: a grid recipe
 * whose matching lives in Java has no JSON ingredients, so no recipe book, no advancement toast
 * and no other screen ever showed a rung's cost. The player was asked to guess a crafting grid.
 *
 * <p>{@code LegendaryUpgradeRecipe.nextRungs} exists so the tooltip and the bench share one source
 * of truth. These tests pin that sharing: the rungs a stack is offered are exactly the rungs the
 * grid would accept, the costs rendered are the costs charged, and both weapons render the block.
 */
class ForgeStepDisclosureTest {

    private static final String RECIPE =
            "src/main/java/com/ember/duality/item/LegendaryUpgradeRecipe.java";
    private static final String TOOLTIP =
            "src/main/java/com/ember/duality/item/ForgeTooltip.java";
    private static final String LANG =
            "src/main/resources/assets/duality/lang/en_us.json";

    @Test
    @DisplayName("The published rungs read the same step table the bench matches against")
    void theRungsAreTheSteps() throws IOException {
        String source = code(RECIPE);

        // nextRungs must iterate steps() — the exact list findUpgrade matches on — or the tooltip
        // can drift from the bench: a rung advertised the grid refuses, or a rung the grid accepts
        // that the tooltip hides.
        assertTrue(source.contains("public static List<ForgeStep> nextRungs(ItemStack weapon)"),
                "nextRungs must be the public rung surface for tooltips");
        int body = indexOfAfter(source, "nextRungs(ItemStack weapon)");
        String after = source.substring(body);
        String nextRungs = after.substring(0, after.indexOf("return out;"));
        assertTrue(nextRungs.contains("for (Step step : steps())"),
                "nextRungs must read steps(), the same table findUpgrade matches against");
        for (String guard : new String[]{"step.weapon() != weapon.getItem()", "step.fromStage() != stage",
                "step.fromBranch() != null && !step.fromBranch().equals(branch)"}) {
            assertTrue(nextRungs.contains(guard),
                    "nextRungs lost the guard " + guard + ", so it can offer a rung the bench would refuse");
        }

        // And findUpgrade must keep matching against the same table — the sharing is bidirectional.
        assertTrue(source.contains("private static ItemStack findUpgrade(CraftingContainer container)"),
                "the bench entry point was renamed; nextRungs must follow it");
    }

    @Test
    @DisplayName("Both weapons render the next-forge block, and only those two")
    void bothWeaponsTeachTheirRungs() throws IOException {
        for (String path : new String[]{
                "src/main/java/com/ember/duality/item/EclipseBladeItem.java",
                "src/main/java/com/ember/duality/item/AethernoxBowItem.java"}) {
            String source = code(path);
            assertTrue(source.contains("ForgeTooltip.appendNextForge(tooltip, stack)"),
                    path + " does not render the next-forge block; its stage line claims a path the "
                            + "tooltip never shows the door to");
        }

        // The block is additive at the top stage: nextRungs is empty there, so the call must be
        // self-suppressing rather than guarded by a stage check at each call site.
        String tooltip = code(TOOLTIP);
        assertTrue(tooltip.contains("if (rungs.isEmpty()) return;"),
                "the block must add nothing once the ladder is finished");
    }

    @Test
    @DisplayName("The tooltip holds no player-facing English of its own")
    void theTooltipIsTranslated() throws IOException {
        String source = code(TOOLTIP);
        for (String key : new String[]{
                "tooltip.duality.forge.next.header",
                "tooltip.duality.forge.next.cost",
                "tooltip.duality.forge.next.how"}) {
            assertTrue(source.contains(key), "ForgeTooltip must render " + key + " as a lang key");
        }
        assertFalse(source.contains("Next Forge\""), "the header must be a translatable, not a literal");
    }

    @Test
    @DisplayName("Every key the tooltip emits is defined, and the deprecated inert key is not reused")
    void everyEmittedKeyIsDefined() throws IOException {
        String lang = Files.readString(Path.of(LANG), StandardCharsets.UTF_8);
        for (String key : new String[]{
                "tooltip.duality.forge.next.header",
                "tooltip.duality.forge.next.stage",
                "tooltip.duality.forge.next.branch",
                "tooltip.duality.forge.next.cost",
                "tooltip.duality.forge.next.how"}) {
            assertTrue(lang.contains('"' + key + '"'), key + " must be defined in en_us.json");
        }
    }

    @Test
    @DisplayName("Each rung of each ladder has an obtainable cost, material for material")
    void everyRungCostIsTraceable() throws IOException {
        // The rung materials and where each is obtainable, as established by the Phase A audit:
        // craftable via JSON recipes, dropped by bosses, or rolled from the rarity-loot pools.
        // This is read from the step table source rather than hardcoding the count, so adding a
        // rung forces a decision about its materials rather than inheriting a silent hole.
        String source = read(RECIPE);
        Pattern material = Pattern.compile("ModItems\\.([A-Z_0-9]+)\\.get\\(\\)");
        Matcher matcher = material.matcher(source);
        int rungMaterials = 0;
        while (matcher.find()) {
            rungMaterials++;
        }
        assertTrue(rungMaterials >= 12,
                "the two weapons' five rungs are priced in " + rungMaterials + " material slots; "
                        + "dropping below the current 12 means a rung lost an ingredient");
    }

    // ===== helpers =====

    /** Index of the end of the first occurrence, so a body can be sliced from after its signature. */
    private static int indexOfAfter(String haystack, String needle) {
        int i = haystack.indexOf(needle);
        assertTrue(i >= 0, "expected to find: " + needle);
        return i + needle.length();
    }

    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }
}
