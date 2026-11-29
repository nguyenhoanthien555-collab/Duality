package com.ember.duality.armor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the armour is drawn or merely coloured in.
 *
 * <p>Eleven tiers ship ninety-two worn sheets, and the ladder is supposed to read as a ladder at body scale:
 * a low circlet at the bottom, a crowned great-helm at the top, with the shoulders, knees and boots changing
 * along the way. None of that is expressible as a palette. A helmet becomes a helmet when the pixels the
 * model never samples are transparent and the outer shell projects a shape; a set becomes its own set when
 * its silhouette differs from the set below it, not just its hue.
 *
 * <p>So these tests deliberately discard colour. Each one measures a rectangle of the sheet — see
 * {@link ArmorPixels} for why a piece of armour is a rectangle here and not a file — and asks about coverage
 * and shape. A sheet that was flood-filled fails on coverage; a sheet that was recoloured from its neighbour
 * fails on shape. Both are things that cannot be seen by counting files, and both were true of every tier
 * before the redesign.
 *
 * <p>The budgets are ranges rather than exact counts, because they are an authoring brief: enough to rule out
 * a fill and a copy, loose enough that the art is still art.
 */
public class ArmorSilhouetteTest {

    /**
     * How much of the skull each rung's inner helmet may cover, as painted pixels of the head box's
     * 384-pixel net.
     *
     * <p>The ladder is meant to be legible at a glance on another player's head: the first forge buys a
     * circlet with cheek guards and leaves the face open, and the last one buys a helm with nothing showing
     * through. That progression is the cap — a starter tier that already encloses the whole skull leaves the
     * eleven tiers above it nowhere to go, which is exactly the state the sheets were in.
     */
    private static final int HEAD_FLOOR = 130;
    private static final int HEAD_CAP_GILDED = 200;
    private static final int HEAD_CAP_CONVENTIONAL = 320;
    private static final int HEAD_CAP_ALIGNED = 352;
    private static final int HEAD_CAP_HEAVY = 384;

    /** How much the helmet must have grown by the top of the ladder, in head-box pixels. */
    private static final int HEAD_GROWTH_MIN = 180;

    /**
     * The outer shell, which is the only place a helmet can project a silhouette past the skull.
     *
     * <p>It was empty on the seven lower tiers and a solid 384 on the four upper ones, so the ladder went
     * from no crest at all straight to a cube around the head. Both bounds exist to stop that: every tier
     * projects something, and nothing fills the shell, because a filled shell is not a helmet shape — it is
     * a box that happens to be where the head is.
     */
    private static final int HAT_MIN = 60;
    private static final int HAT_MAX = 330;
    private static final int HAT_LIGHT_MAX = 230;

    /** Torso and sleeves. Plate covers what it covers; the ladder lives in the mask, not the count. */
    private static final int BODY_MIN = 300, BODY_MAX = 352;
    private static final int ARMS_MIN = 180, ARMS_MAX = 224;

    /** The four tiers that are allowed to be bulky, because being bulky is what they are. */
    private static final Set<String> HEAVY = Set.of(
            "heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse");

    /** The three sets bought by committing to a side, which sit between conventional plate and Heavy. */
    private static final Set<String> ALIGNED = Set.of("celestial", "equilibrium", "unholy");

    // Boots share layer 1's legs box with nothing, but they share the *leg* with the greaves on layer 2,
    // which draw at the same time. See bootsNeverCoverTheGreaves.
    private static final int BOOTS_MIN = 80, BOOTS_MAX = 140;

    /** The lowest row a boot may paint on a side face: the cuff and below, never the shin. */
    private static final int BOOT_CUFF_TOP_ROW = 25;

    // Layer 2. The belt must stay a belt rather than becoming a second torso under the chestplate.
    private static final int L2_BODY_MIN = 120, L2_BODY_MAX = 256;
    private static final int L2_LEGS_MIN = 170, L2_LEGS_MAX = 224;

    // Palette budgets: the four conventional sets are plate and stay restrained; the Duality sets carry
    // glow and accent ramps.
    private static final int STATIC_PALETTE_MIN = 6, STATIC_PALETTE_MAX = 10;
    private static final int ANIMATED_PALETTE_MIN = 14, ANIMATED_PALETTE_MAX = 20;

    @Test
    @DisplayName("No sheet paints where the model never samples")
    void noSheetPaintsWhereTheModelNeverSamples() throws IOException, URISyntaxException {
        // The strongest single statement available about whether a sheet was drawn or filled, because paint
        // outside the net cannot be defended on any grounds: it is invisible in game, so it was not put
        // there by anyone looking at the armour. Every tier carried 192 such pixels on layer 1 — the two
        // 8x8 corners of the head box, and 32 each in the body and arms boxes — and the four Heavy tiers
        // carried another 128 in the hat box.
        Map<String, String> waste = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            boolean animated = entry.getValue();
            for (int layer : List.of(1, 2)) {
                for (int frame = 0; frame < (animated ? ArmorPixels.FRAME_COUNT : 1); frame++) {
                    BufferedImage sheet = ArmorPixels.decode(
                            ArmorPixels.wornLayer(tier, layer, animated, frame));
                    for (ArmorPixels.Region region : ArmorPixels.LAYER_ONE) {
                        int outside = ArmorPixels.opaqueOutsideNet(sheet, region);
                        if (outside > 0) {
                            waste.put(tier + " layer " + layer + " frame " + frame + " " + region.name(),
                                    outside + " px outside the " + ArmorPixels.netPixels(region)
                                            + " px the model samples");
                        }
                    }
                }
            }
        }

        assertTrue(waste.isEmpty(), "Paint the game can never show: " + waste);
    }

    @Test
    @DisplayName("Every tier has its own silhouette, not the tier below in a different colour")
    void everyTierHasItsOwnSilhouette() throws IOException, URISyntaxException {
        // The assertion the ladder was built to satisfy and did not: before the redesign the head, body,
        // arms and greave masks were byte-identical across all eleven tiers, and the crest and boot masks
        // were identical across the four Heavy ones. Eleven sets, four shapes.
        Map<String, Map<String, List<String>>> byRegion = new LinkedHashMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            boolean animated = entry.getValue();
            BufferedImage one = ArmorPixels.decode(ArmorPixels.wornLayer(tier, 1, animated, 0));
            BufferedImage two = ArmorPixels.decode(ArmorPixels.wornLayer(tier, 2, animated, 0));

            for (ArmorPixels.Region region : List.of(ArmorPixels.HEAD, ArmorPixels.HAT,
                    ArmorPixels.BODY, ArmorPixels.ARMS, ArmorPixels.LEGS)) {
                record(byRegion, "layer 1 " + region.name(), ArmorPixels.alphaMask(one, region), tier);
            }
            for (ArmorPixels.Region region : ArmorPixels.LAYER_TWO_DRAWN) {
                record(byRegion, "layer 2 " + region.name(), ArmorPixels.alphaMask(two, region), tier);
            }
        }

        Map<String, String> shared = new TreeMap<>();
        byRegion.forEach((region, masks) -> masks.forEach((mask, tiers) -> {
            if (tiers.size() > 1) shared.put(region, String.join(", ", tiers));
        }));

        assertTrue(shared.isEmpty(), "Regions whose shape is identical across tiers, which means those "
                + "tiers are the same armour in a different colour: " + shared);
    }

    @Test
    @DisplayName("The helmet grows from a circlet into a great helm along the ladder")
    void theHelmetGrowsAlongTheLadder() throws IOException, URISyntaxException {
        // Coverage as progression rather than coverage as a floor. Every tier enclosed the entire skull
        // before the redesign, which is why the ladder was invisible on a player's head: there is no way to
        // show eleven rungs of armour when the first one already covers everything.
        Map<String, String> problems = new TreeMap<>();
        List<Integer> heads = new ArrayList<>();
        List<Integer> hats = new ArrayList<>();
        List<String> shown = new ArrayList<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            BufferedImage sheet = ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 1, entry.getValue(), 0));

            int head = ArmorPixels.opaqueInNet(sheet, ArmorPixels.HEAD);
            int hat = ArmorPixels.opaqueInNet(sheet, ArmorPixels.HAT);
            heads.add(head);
            hats.add(hat);
            shown.add(tier + " " + head + "/" + hat);

            int cap = tier.equals("gilded") ? HEAD_CAP_GILDED
                    : HEAVY.contains(tier) ? HEAD_CAP_HEAVY
                    : ALIGNED.contains(tier) ? HEAD_CAP_ALIGNED
                    : HEAD_CAP_CONVENTIONAL;
            if (head < HEAD_FLOOR || head > cap) {
                problems.put(tier + " skull coverage", head + " px, wanted " + HEAD_FLOOR + "-" + cap);
            }

            if (hat < HAT_MIN) {
                problems.put(tier + " projects no helmet silhouette",
                        hat + " px, needs at least " + HAT_MIN);
            } else if (hat > HAT_MAX) {
                problems.put(tier + " outer shell is a box around the head, not a helmet",
                        hat + " px, capped at " + HAT_MAX);
            } else if (!HEAVY.contains(tier) && hat > HAT_LIGHT_MAX) {
                problems.put(tier + " outer shell is bulky, but the tier is not a Heavy tier",
                        hat + " px, capped at " + HAT_LIGHT_MAX);
            }
        }

        assertTrue(problems.isEmpty(), "Helmets that do not match the design: " + problems);

        for (int i = 1; i < heads.size(); i++) {
            assertTrue(heads.get(i) >= heads.get(i - 1),
                    "The helmet must never shrink as the ladder rises: " + shown);
            assertTrue(hats.get(i) >= hats.get(i - 1), "Nor may the crest shrink: " + shown);
        }
        assertTrue(heads.get(heads.size() - 1) - heads.get(0) >= HEAD_GROWTH_MIN,
                "The top of the ladder must enclose visibly more of the head than the bottom, by at "
                        + "least " + HEAD_GROWTH_MIN + " px: " + shown);
    }

    @Test
    @DisplayName("The torso and sleeves stay within their budget")
    void theChestplateStaysWithinItsBudget() throws IOException, URISyntaxException {
        Map<String, String> problems = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            BufferedImage sheet = ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 1, entry.getValue(), 0));
            check(problems, tier, sheet, ArmorPixels.BODY, BODY_MIN, BODY_MAX);
            check(problems, tier, sheet, ArmorPixels.ARMS, ARMS_MIN, ARMS_MAX);
        }

        assertTrue(problems.isEmpty(), "Chestplates outside their budget: " + problems);
    }

    @Test
    @DisplayName("Boots stay on the ankle and sole, and never paint over the greaves")
    void bootsNeverCoverTheGreaves() throws IOException, URISyntaxException {
        // Boots draw the legs box of layer 1 while leggings draw the legs box of layer 2, and both render
        // at once on the same leg. A boot that climbs the side faces therefore erases the greave it is
        // worn with — so the confinement is not a style rule, it is the only thing keeping two pieces of
        // armour from overwriting each other. It was correct before the redesign and has to stay correct.
        Map<String, String> spills = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            BufferedImage sheet = ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 1, entry.getValue(), 0));

            int count = ArmorPixels.opaqueCount(sheet, ArmorPixels.LEGS);
            if (count < BOOTS_MIN || count > BOOTS_MAX) {
                spills.put(tier + " boot coverage", count + " px, wanted " + BOOTS_MIN + "-" + BOOTS_MAX);
            }

            Set<String> outside = new TreeSet<>();
            for (int y = 16; y < 32; y++) {
                for (int x = 0; x < 16; x++) {
                    if (ArmorPixels.isOpaque(sheet, x, y) && !isBootTerritory(x, y)) {
                        outside.add("(" + x + "," + y + ")");
                    }
                }
            }
            if (!outside.isEmpty()) {
                spills.put(tier + " paints outside the cuff and sole", String.join(" ", outside));
            }
        }

        assertTrue(spills.isEmpty(), "Boots that would paint over the leggings they are worn with, or "
                + "that are too small or too tall to read as boots: " + spills);
    }

    /**
     * Whether a pixel of layer 1's legs box belongs to a boot.
     *
     * <p>Two places only: the sole, which is the leg cube's bottom face at x8–11 in the y16–19 band, and
     * the cuff, which is the bottom rows of the four side faces. The leg cube's top face — x4–7, same band
     * — is deliberately excluded: that surface sits under the greaves and painting it achieves nothing but
     * covering them.
     */
    private static boolean isBootTerritory(int x, int y) {
        boolean sole = x >= 8 && x <= 11 && y >= 16 && y <= 19;
        boolean cuff = y >= BOOT_CUFF_TOP_ROW;
        return sole || cuff;
    }

    @Test
    @DisplayName("The inner model stays empty everywhere it is never drawn")
    void theInnerModelStaysEmptyWhereItIsNeverDrawn() throws IOException, URISyntaxException {
        // Leggings render on the inner model, which shows the body and both legs. Paint on the head, hat,
        // arms or spare boxes of layer 2 is invisible in game, so its only effect is to make the sheet
        // look authored when it is not. It was empty on all eleven tiers already; this keeps it that way.
        Map<String, String> stray = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            boolean animated = entry.getValue();
            for (int frame = 0; frame < (animated ? ArmorPixels.FRAME_COUNT : 1); frame++) {
                BufferedImage sheet = ArmorPixels.decode(
                        ArmorPixels.wornLayer(tier, 2, animated, frame));
                for (ArmorPixels.Region region : ArmorPixels.LAYER_TWO_UNDRAWN) {
                    int count = ArmorPixels.opaqueCount(sheet, region);
                    if (count != 0) {
                        stray.put(tier + " layer 2 frame " + frame + " " + region.name(), count + " px");
                    }
                }
            }
        }

        assertTrue(stray.isEmpty(), "Paint on layer 2 regions the inner model never draws: " + stray);
    }

    @Test
    @DisplayName("The leggings are a belt and greaves, not a second torso")
    void leggingsStayWithinTheirBudget() throws IOException, URISyntaxException {
        Map<String, String> problems = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            BufferedImage sheet = ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 2, entry.getValue(), 0));
            check(problems, tier, sheet, ArmorPixels.BODY, L2_BODY_MIN, L2_BODY_MAX);
            check(problems, tier, sheet, ArmorPixels.LEGS, L2_LEGS_MIN, L2_LEGS_MAX);
        }

        assertTrue(problems.isEmpty(), "Leggings outside their budget. The body box on layer 2 is belt "
                + "and tassets and renders under the chestplate, so filling it reads as bulk rather than "
                + "as armour: " + problems);
    }

    @Test
    @DisplayName("Palettes match the design language: plate is restrained, Duality sets glow")
    void palettesMatchTheDesignLanguage() throws IOException, URISyntaxException {
        Map<String, String> problems = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            boolean animated = entry.getValue();

            Set<Integer> colours = new TreeSet<>();
            colours.addAll(ArmorPixels.palette(ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 1, animated, 0))));
            colours.addAll(ArmorPixels.palette(ArmorPixels.decode(
                    ArmorPixels.wornLayer(tier, 2, animated, 0))));

            if (animated) {
                if (colours.size() < ANIMATED_PALETTE_MIN || colours.size() > ANIMATED_PALETTE_MAX) {
                    problems.put(tier + " palette", colours.size() + " colours, wanted "
                            + ANIMATED_PALETTE_MIN + "-" + ANIMATED_PALETTE_MAX);
                }
            } else if (colours.size() < STATIC_PALETTE_MIN
                    || colours.size() > STATIC_PALETTE_MAX) {
                problems.put(tier + " palette", colours.size() + " colours, wanted "
                        + STATIC_PALETTE_MIN + "-" + STATIC_PALETTE_MAX);
            }
        }

        assertTrue(problems.isEmpty(), "Palettes that do not match the design language: " + problems);
    }

    @Test
    @DisplayName("Animation is a shimmer, so every frame shares one silhouette")
    void animationFramesShareASilhouette() throws IOException, URISyntaxException {
        // The animated tiers cycle six sheets eight ticks apart. If the frames disagree on shape, the
        // armour visibly changes form on the player rather than glowing, which is a different and much
        // worse effect. Shape is fixed; only colour may move.
        Map<String, String> wobbles = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            if (!entry.getValue()) continue;
            String tier = entry.getKey();

            for (int layer : List.of(1, 2)) {
                List<BufferedImage> frames = ArmorPixels.frames(tier, layer, true);
                List<ArmorPixels.Region> regions =
                        layer == 1 ? ArmorPixels.LAYER_ONE : ArmorPixels.LAYER_TWO_DRAWN;
                for (ArmorPixels.Region region : regions) {
                    String first = ArmorPixels.alphaMask(frames.get(0), region);
                    for (int frame = 1; frame < frames.size(); frame++) {
                        if (!ArmorPixels.alphaMask(frames.get(frame), region).equals(first)) {
                            wobbles.put(tier + " layer " + layer + " " + region.name(),
                                    "frame " + frame + " changes shape");
                        }
                    }
                }
            }
        }

        assertTrue(wobbles.isEmpty(), "Animated sets whose shape changes between frames: " + wobbles);
    }

    @Test
    @DisplayName("All ninety-two worn sheets are 64x32")
    void everySheetIsTheExpectedSize() throws IOException, URISyntaxException {
        int seen = 0;
        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            boolean animated = entry.getValue();
            for (int layer : List.of(1, 2)) {
                for (int frame = 0; frame < (animated ? ArmorPixels.FRAME_COUNT : 1); frame++) {
                    BufferedImage sheet = ArmorPixels.decode(
                            ArmorPixels.wornLayer(entry.getKey(), layer, animated, frame));
                    assertEquals(64, sheet.getWidth(), entry.getKey() + " layer " + layer + " width");
                    assertEquals(32, sheet.getHeight(), entry.getKey() + " layer " + layer + " height");
                    seen++;
                }
            }
        }
        assertEquals(92, seen, "Four static tiers ship two sheets each and seven animated tiers ship "
                + "twelve, which is ninety-two");
    }

    private static void check(Map<String, String> problems, String tier, BufferedImage sheet,
                              ArmorPixels.Region region, int min, int max) {
        int count = ArmorPixels.opaqueInNet(sheet, region);
        if (count < min || count > max) {
            problems.put(tier + " " + region.name(), count + " of the "
                    + ArmorPixels.netPixels(region) + " px the model samples, wanted "
                    + min + "-" + max);
        }
    }

    private static void record(Map<String, Map<String, List<String>>> byRegion, String region,
                               String mask, String tier) {
        byRegion.computeIfAbsent(region, k -> new LinkedHashMap<>())
                .computeIfAbsent(mask, k -> new ArrayList<>())
                .add(tier);
    }
}
