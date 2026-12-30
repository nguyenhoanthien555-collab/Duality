package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the Aethernox Bow's shipped text and assets still describe the weapon that exists.
 *
 * <p>This suite reads only shipped resources, with no Forge registry standing up — the same
 * constraint {@link ElementRitualResourceWiringTest} documents. It is not a stylistic choice: the
 * item classes cannot be loaded here at all. Touching {@code AethernoxBowItem} throws
 * {@code ExceptionInInitializerError: Not bootstrapped}, and calling {@code Bootstrap.bootStrap()}
 * first fails differently, on Forge's event bus needing the ModLauncher runtime. In-game behaviour is
 * reachable only from a Forge gametest, which needs a running game.
 *
 * <p>So what is asserted here is the defect class that the tooltip rework actually exists to close:
 * drift between the numbers the code passes and the text that receives them. The bow used to promise
 * a target count that was really a cap on an arrow budget, and a field radius that was a literal in
 * two places at once. A tooltip line whose argument count stops matching its {@code %s} holes renders
 * with a raw placeholder or silently drops a number, and nothing in a compile or a normal test run
 * notices.
 */
class AethernoxBowResourceWiringTest {

    private static final String TOOLTIP = "item.duality.aethernox_bow.tooltip.";

    /**
     * Every tooltip key the item renders, and how many arguments it is handed.
     *
     * <p>The count is the contract. It is pinned here rather than derived because deriving it from the
     * language file would only prove the file agrees with itself: an argument dropped from both sides
     * at once is exactly the drift this is meant to catch.
     */
    private static final Map<String, Integer> TOOLTIP_ARITY = new LinkedHashMap<>();

    static {
        TOOLTIP_ARITY.put(TOOLTIP + "title", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "stage", 3);
        TOOLTIP_ARITY.put(TOOLTIP + "lore1", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "lore2", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "bolt.header", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "bolt.draw", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "bolt.holy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "bolt.unholy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "bolt.balanced", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.header", 2);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.holy", 3);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.unholy", 2);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.balanced", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.requires", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "charged.aim", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "quiver", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "quiver.detail", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "forge.resonant", 2);
        TOOLTIP_ARITY.put(TOOLTIP + "forge.eternal", 2);
    }

    /** The five sound events the bow plays: draw, charge-ready, and one discharge per state. */
    private static final Set<String> SOUND_EVENTS = Set.of(
            "aethernox_draw", "aethernox_charge_ready",
            "aethernox_holy_release", "aethernox_unholy_release", "aethernox_balance_release");

    /**
     * The bowstring's column in the sprite, and so the boundary of the bow itself.
     *
     * <p>Everything left of it is structure the draw may not touch — both recurve limbs, the grip gem
     * and both gold nocks. The string is drawn straight down this column at rest and pulled off it
     * toward the archer while drawing, which is the whole of what a draw stage is allowed to change.
     */
    private static final int STRING_X = 20;

    static JsonObject json(String path) throws IOException {
        try (InputStream stream = AethernoxBowResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    /**
     * {@code %s} holes in a translation value.
     *
     * <p>{@code %%} is stripped first because it renders as a literal percent and is not an argument.
     * Several bow and blade lines end in a percentage, so counting it would overstate every one of them.
     */
    static int holes(String template) {
        String withoutEscapes = template.replace("%%", "");
        int count = 0;
        for (int i = withoutEscapes.indexOf("%s"); i >= 0; i = withoutEscapes.indexOf("%s", i + 2)) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("Every tooltip line has exactly as many placeholders as the item passes arguments")
    void tooltipPlaceholdersMatchArgumentCounts() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        TOOLTIP_ARITY.forEach((key, expected) -> {
            assertTrue(lang.has(key), "No tooltip line for " + key);
            String value = lang.get(key).getAsString();
            assertEquals(expected, holes(value),
                    key + " takes " + expected + " arguments but its text has " + holes(value)
                            + " placeholders, so a number is dropped or renders as a raw %s: " + value);
        });
    }

    @Test
    @DisplayName("The tooltip key set is exactly the one the item renders, with nothing stranded")
    void tooltipKeySetIsExact() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        Set<String> actual = new TreeSet<>();
        lang.keySet().forEach(key -> {
            if (key.startsWith(TOOLTIP)) {
                actual.add(key);
            }
        });

        Set<String> expected = new TreeSet<>(TOOLTIP_ARITY.keySet());
        Set<String> stranded = new TreeSet<>(actual);
        stranded.removeAll(expected);
        assertTrue(stranded.isEmpty(),
                "Tooltip lines nothing renders any more, left behind by a rework: " + stranded);

        Set<String> absent = new TreeSet<>(expected);
        absent.removeAll(actual);
        assertTrue(absent.isEmpty(), "Tooltip lines the item renders but no language file defines: " + absent);
    }

    @Test
    @DisplayName("The multi-arrow volley leaves no text behind anywhere in the language file")
    void volleyTextIsGone() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        Set<String> stale = new TreeSet<>();
        lang.keySet().forEach(key -> {
            if (key.contains("volley")) {
                stale.add(key);
            }
            if (lang.get(key).getAsString().toLowerCase().contains("volley")) {
                stale.add(key);
            }
        });
        assertTrue(stale.isEmpty(),
                "The volley was replaced by the Aether Bolt, but text still advertises it: " + stale);
    }

    @Test
    @DisplayName("Both forge stages have display names, so an upgraded bow is not a raw key")
    void forgeStagesAreNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        for (String key : new String[]{"item.duality.aethernox_bow",
                "item.duality.aethernox_bow.stage2", "item.duality.aethernox_bow.stage3"}) {
            assertTrue(lang.has(key), "No display name for " + key);
            assertFalse(lang.get(key).getAsString().isBlank(), key + " is named with blank text");
        }
    }

    @Test
    @DisplayName("Every bow sound event exists, is subtitled, and references no custom .ogg asset")
    void soundEventsAreComposedFromVanillaFiles() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        for (String event : SOUND_EVENTS) {
            assertTrue(sounds.has(event), "The bow plays " + event + " but sounds.json does not define it");
            JsonObject entry = sounds.getAsJsonObject(event);

            assertTrue(entry.has("subtitle"), event + " has no subtitle, so it is silent for captions");
            String subtitle = entry.get("subtitle").getAsString();
            assertTrue(lang.has(subtitle), event + " names subtitle " + subtitle + ", which is not translated");

            JsonArray list = entry.getAsJsonArray("sounds");
            assertNotNull(list, event + " defines no sounds at all");
            for (var element : list) {
                String name = element.isJsonObject()
                        ? element.getAsJsonObject().get("name").getAsString()
                        : element.getAsString();
                assertFalse(name.startsWith("duality:"),
                        event + " references " + name + ", but the bow ships no .ogg files — a missing "
                                + "custom sound plays as silence roughly half the time");
            }
        }
    }

    @Test
    @DisplayName("The guide entry agrees with the tooltip on every number both of them state")
    void guideAgreesWithTooltip() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        // The book is declared in data/ and its content is served from assets/, because book.json sets
        // use_resource_pack. Entries used to be authored in both trees; the data/ copies were the dead
        // half and are gone, so this path is the only one that resolves.
        JsonObject entry = json(
                "assets/duality/patchouli_books/duality_guide/en_us/entries/items/aethernox_bow.json");

        StringBuilder guide = new StringBuilder();
        for (var page : entry.getAsJsonArray("pages")) {
            JsonObject object = page.getAsJsonObject();
            if (object.has("text")) {
                guide.append(object.get("text").getAsString()).append('\n');
            }
        }
        String text = guide.toString();

        // The charged skill's shape. These are the figures the old entry got wrong: it promised a 1.5
        // second draw the bow never had, and described the Eternal field's radius as its width.
        assertTrue(text.contains("1.35 seconds"),
                "The guide no longer states the Stage 1 charge time the tooltip computes (27 ticks)");
        assertTrue(text.contains("1.10 seconds"),
                "The guide no longer states the Resonant charge time (22 ticks)");
        assertFalse(text.contains("1.5 seconds"),
                "The guide still claims a 1.5 second draw, which no forge stage has");
        assertFalse(text.contains("blocks across"),
                "The guide describes the Eternal field radius as a width, which doubles it");

        // Mark ceiling: stated in the guide once per mark kind, and passed into two tooltip lines. The
        // count is asserted rather than mere presence because a ceiling given for ☀ and omitted for ☾
        // reads as though only one of them stops.
        int ceilingMentions = text.split("up to \\$\\(o\\)three\\$\\(\\)", -1).length - 1;
        assertEquals(2, ceilingMentions,
                "The guide states the mark ceiling " + ceilingMentions + " times rather than once for ☀ "
                        + "and once for ☾");
        assertTrue(lang.get(TOOLTIP + "bolt.holy").getAsString().contains("up to %s"),
                "The holy bolt line no longer takes the mark ceiling as an argument");
        assertTrue(lang.get(TOOLTIP + "bolt.unholy").getAsString().contains("up to %s"),
                "The unholy bolt line no longer takes the mark ceiling as an argument");

        // The guide must not resurrect the volley either.
        assertFalse(text.toLowerCase().contains("volley"), "The guide still describes the volley");
        assertFalse(text.toLowerCase().contains("arrows at once"),
                "The guide still describes multiple simultaneous arrows");
    }

    @Test
    @DisplayName("The bow has a model and a texture, and keeps the pull predicate the draw ring cues from")
    void modelIsWired() throws IOException {
        JsonObject model = json("assets/duality/models/item/aethernox_bow.json");
        JsonArray overrides = model.getAsJsonArray("overrides");
        assertNotNull(overrides, "The bow model has no pull overrides, so it never shows a draw");

        boolean pulling = false;
        for (var override : overrides) {
            JsonObject predicate = override.getAsJsonObject().getAsJsonObject("predicate");
            if (predicate != null && predicate.has("pulling")) {
                pulling = true;
            }
        }
        assertTrue(pulling, "No override reacts to pulling, so drawing the bow does not animate");

        try (InputStream png = getClass().getClassLoader()
                .getResourceAsStream("assets/duality/textures/item/aethernox_bow.png")) {
            assertNotNull(png, "The bow has no texture, so it renders as the missing-texture cube");
        }
    }

    // ═══════════════════════════════════════════
    // DRAW STATE: the bow must stay the same bow
    // ═══════════════════════════════════════════

    /**
     * The two charge windows, in ticks, from {@code AethernoxBowItem.CHARGE_TICKS} and
     * {@code CHARGE_TICKS_RESONANT}.
     *
     * <p>Pinned rather than read, for the reason this suite's header gives: loading the item class here
     * throws {@code Not bootstrapped}. Pinning is also the point — these two numbers and the model's
     * thresholds are the pair that has to agree, and reading both from one source would only prove that
     * source agrees with itself.
     */
    private static final int CHARGE_TICKS = 27;
    private static final int CHARGE_TICKS_RESONANT = 22;

    /** Mirrors {@code AethernoxBowItem.drawProgress}: the value the {@code pull} predicate returns. */
    private static float drawProgress(int drawTicks, int window) {
        return Math.min(1.0f, Math.max(0.0f, (float) drawTicks / window));
    }

    /** Every {@code model} an override in the bow's model points at, in declaration order. */
    private static List<String> overrideModels(JsonObject model) {
        List<String> models = new ArrayList<>();
        for (var override : model.getAsJsonArray("overrides")) {
            models.add(override.getAsJsonObject().get("model").getAsString());
        }
        return models;
    }

    /** The {@code pull} thresholds of the bow's overrides, in declaration order; absent reads as 0. */
    private static List<Double> pullThresholds(JsonObject model) {
        List<Double> thresholds = new ArrayList<>();
        for (var override : model.getAsJsonArray("overrides")) {
            JsonObject predicate = override.getAsJsonObject().getAsJsonObject("predicate");
            thresholds.add(predicate.has("pull") ? predicate.get("pull").getAsDouble() : 0.0);
        }
        return thresholds;
    }

    /**
     * Index of the draw model {@code ItemOverrides} would resolve, or -1 for the base model.
     *
     * <p>Reproduces the vanilla rule: overrides are tested in reverse declaration order and the first
     * whose every predicate is satisfied wins, each compared with {@code >=}.
     */
    private static int resolvedStage(List<Double> thresholds, float pull, boolean isPulling) {
        if (!isPulling) {
            return -1;
        }
        for (int i = thresholds.size() - 1; i >= 0; i--) {
            if (pull >= thresholds.get(i)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    @DisplayName("Every draw model across all 3 forge stages resolves to an Aethernox texture, never to the vanilla bow")
    void drawModelsResolveToAethernoxTextures() throws IOException {
        JsonObject model = json("assets/duality/models/item/aethernox_bow.json");
        List<String> models = overrideModels(model);
        // v3.0.0: 3 base pulling + 4 Stage 2 resonant + 4 Stage 3 eternal = 11 overrides.
        assertEquals(11, models.size(),
                "The bow declares " + models.size() + " overrides, not 11 (3 base + 4 resonant + 4 eternal)");

        for (String reference : models) {
            assertTrue(reference.startsWith("duality:item/"),
                    "A draw override points at " + reference + ", outside this mod's own models");
            String path = "assets/duality/models/item/"
                    + reference.substring("duality:item/".length()) + ".json";
            JsonObject stage = json(path);

            // The parent chain must stay inside Aethernox. A draw model parented to minecraft:item/bow
            // inherits the vanilla bow's textures for any layer it does not set itself, which is the
            // exact route by which a drawn Aethernox turned into a wooden bow.
            String parent = stage.has("parent") ? stage.get("parent").getAsString() : "";
            assertFalse(parent.contains("minecraft:item/bow") || parent.equals("item/bow"),
                    path + " is parented to the vanilla bow, so drawing swaps in vanilla bow art");

            JsonObject textures = stage.getAsJsonObject("textures");
            assertNotNull(textures, path + " sets no texture, so it inherits whatever its parent had");
            String layer0 = textures.get("layer0").getAsString();
            assertTrue(layer0.startsWith("duality:item/"),
                    path + " draws layer0 from " + layer0 + ", which is not an Aethernox texture");

            String png = "assets/duality/textures/item/"
                    + layer0.substring("duality:item/".length()) + ".png";
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream(png)) {
                assertNotNull(stream, path + " references " + png + ", which does not exist — the drawn "
                        + "bow renders as the missing-texture cube");
            }
        }
    }

    @Test
    @DisplayName("Every draw stage is the base bow's own art, at the base bow's own resolution")
    void drawStagesAreDistinctAndKeepTheBowsIdentity() throws IOException {
        BufferedImage base = png("aethernox_bow");
        assertEquals(32, base.getWidth(), "The approved animated base bow changed width");
        assertEquals(128, base.getHeight(), "The approved animated base bow changed frame structure");

        int frames = base.getHeight() / base.getWidth();
        Set<Integer> basePalette = palette(base);

        List<BufferedImage> stages = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            BufferedImage stage = png("aethernox_bow_pulling_" + i);
            stages.add(stage);

            // What this pinned before was the defect. The three draw stages were 16x16 sprites of
            // unrelated magenta art, and a suite that asserted only their size and their difference from
            // each other passed on them: nothing here ever compared a drawn bow to the bow. Both halves
            // of that were visible in play. A 16px sprite renders at the same on-screen size as the 32px
            // one, so the draw halved the resolution, and the art underneath it was not this weapon.
            assertEquals(base.getWidth(), stage.getWidth(),
                    "Draw stage " + i + " is " + stage.getWidth() + "px wide against the base bow's "
                            + base.getWidth() + ", so drawing drops resolution at the same render size");
            assertEquals(frames, stage.getHeight() / stage.getWidth(),
                    "Draw stage " + i + " carries " + (stage.getHeight() / stage.getWidth())
                            + " frames against the base bow's " + frames);

            // Identity, asserted against the base sprite rather than between the stages. Left of the
            // string is the silhouette, and a draw stage must reproduce it exactly: the bow that is bent
            // has to be the bow that was held.
            for (int y = 0; y < base.getHeight(); y++) {
                for (int x = 0; x < STRING_X; x++) {
                    assertEquals(base.getRGB(x, y), stage.getRGB(x, y),
                            "Draw stage " + i + " redraws the bow's body at " + x + "," + y
                                    + ", so the drawn bow is not the bow at rest");
                }
            }

            // And nothing may be painted in a colour the bow does not own. This is the cheap check that
            // rejects the magenta art outright, whatever size it arrives at.
            assertTrue(basePalette.containsAll(palette(stage)),
                    "Draw stage " + i + " paints colours absent from the base bow, so the drawn bow "
                            + "belongs to some other weapon");
        }

        // Distinctness: three stages that render alike are one stage wearing three filenames.
        for (int i = 0; i < stages.size(); i++) {
            assertTrue(differingPixels(base, stages.get(i)) > 0,
                    "Draw stage " + i + " is pixel-identical to the bow at rest, so the draw never reads");
            for (int j = i + 1; j < stages.size(); j++) {
                assertTrue(differingPixels(stages.get(i), stages.get(j)) > 0,
                        "Draw stages " + i + " and " + j + " are pixel-identical, so the draw has fewer "
                                + "visible steps than the model claims");
            }
        }
    }

    @Test
    @DisplayName("Every draw stage keeps shimmering on the base bow's own animation contract")
    void drawStagesKeepTheChargeShimmer() throws IOException {
        JsonObject baseMeta = json("assets/duality/textures/item/aethernox_bow.png.mcmeta");
        JsonObject baseAnimation = baseMeta.getAsJsonObject("animation");
        assertNotNull(baseAnimation, "The bow's own sprite is no longer animated");

        BufferedImage base = png("aethernox_bow");
        int baseFrames = base.getHeight() / base.getWidth();
        assertTrue(baseFrames > 1, "The bow sprite has only one frame, so nothing animates");

        for (int i = 0; i < 3; i++) {
            String name = "aethernox_bow_pulling_" + i;
            BufferedImage stage = png(name);
            assertEquals(baseFrames, stage.getHeight() / stage.getWidth(),
                    name + " does not carry the base bow's " + baseFrames + " frames");

            // The still-art contract this used to pin is the other half of the reported regression: the
            // bow at rest shimmers, so a still draw stage froze the sprite the instant the player pressed
            // the button. The metadata has to exist and has to agree with the base bow's, or the two
            // sprites animate at different rates and the draw pulses out of step with the rest.
            String metaPath = "assets/duality/textures/item/" + name + ".png.mcmeta";
            assertTrue(hasResource(metaPath),
                    name + " has no animation metadata, so the shimmer dies the moment the bow is drawn");
            JsonObject animation = json(metaPath).getAsJsonObject("animation");
            assertNotNull(animation, metaPath + " declares no animation block");
            for (String key : new String[]{"frametime", "interpolate"}) {
                assertEquals(baseAnimation.get(key), animation.get(key),
                        name + " animates on a different " + key + " than the base bow, so the drawn "
                                + "sprite pulses out of step with the one at rest");
            }
        }
    }

    @Test
    @DisplayName("The final draw stage appears on the exact tick the charged skill arms, in both windows")
    void drawThresholdsMatchTheChargeWindow() throws IOException {
        JsonObject model = json("assets/duality/models/item/aethernox_bow.json");
        // Verify base stage (Stage 1) pulling overrides at indices 0..2, plus Stage 2/3 pulling overrides.
        List<Double> allThresholds = pullThresholds(model);
        assertEquals(11, allThresholds.size(), "Expected 11 total overrides (3 base + 4 resonant + 4 eternal)");
        List<Double> thresholds = allThresholds.subList(0, 3);
        // Stage 2 (resonant) pulling overrides are at indices 4..6; Stage 3 (eternal) at 8..10.
        assertEquals(List.of(0.0, 0.65, 1.0), allThresholds.subList(4, 7),
                "Stage 2 resonant pull thresholds must match base stage");
        assertEquals(List.of(0.0, 0.65, 1.0), allThresholds.subList(8, 11),
                "Stage 3 eternal pull thresholds must match base stage");

        assertEquals(0.0, thresholds.get(0),
                "The first draw stage is gated behind a pull threshold, so the earliest part of the draw "
                        + "shows an undrawn bow");
        assertEquals(1.0, thresholds.get(2),
                "The last draw stage triggers at " + thresholds.get(2) + " rather than 1.0. Any value "
                        + "below 1 shows a fully bent bow before drawProgress clamps, so the bow looks "
                        + "armed while a release still produces the bolt");

        for (int window : new int[]{CHARGE_TICKS, CHARGE_TICKS_RESONANT}) {
            // Undrawn.
            assertEquals(-1, resolvedStage(thresholds, drawProgress(0, window), false),
                    "A bow at rest resolves to a draw model in the " + window + "-tick window");

            int firstFinal = -1;
            for (int tick = 0; tick <= window; tick++) {
                int stage = resolvedStage(thresholds, drawProgress(tick, window), true);
                assertTrue(stage >= 0, "Tick " + tick + " of " + window + " resolves to no draw model");
                if (stage == 2 && firstFinal < 0) {
                    firstFinal = tick;
                }
            }
            assertEquals(window, firstFinal,
                    "In the " + window + "-tick window the final draw stage first appears at tick "
                            + firstFinal + " rather than " + window + ", the tick chargeTicks declares "
                            + "and the tick AETHERNOX_CHARGE_READY fires on");

            // Middle stage: the midpoint of whichever window applies, so both forges read the same.
            int firstMiddle = -1;
            for (int tick = 0; tick <= window; tick++) {
                if (resolvedStage(thresholds, drawProgress(tick, window), true) >= 1) {
                    firstMiddle = tick;
                    break;
                }
            }
            assertTrue(firstMiddle > 0 && firstMiddle < window,
                    "In the " + window + "-tick window the middle draw stage appears at tick "
                            + firstMiddle + ", which is not inside the draw");
        }
    }

    // ═══════════════════════════════════════════
    // IN-HAND POSE: the transforms must match the art they are transforming
    // ═══════════════════════════════════════════

    /**
     * Vanilla {@code minecraft:item/bow}'s four hand rotations, which this model was started from.
     *
     * <p>Pinned because they are the baseline the correction below is expressed against, and because
     * they are not reachable from here: vanilla assets live in {@code client-extra.jar}, which is on the
     * game's classpath and not this suite's.
     */
    private static final Map<String, double[]> VANILLA_BOW_ROTATION = new LinkedHashMap<>();

    static {
        VANILLA_BOW_ROTATION.put("thirdperson_righthand", new double[]{-80, 260, -40});
        VANILLA_BOW_ROTATION.put("thirdperson_lefthand", new double[]{-80, -280, 40});
        VANILLA_BOW_ROTATION.put("firstperson_righthand", new double[]{0, -90, 25});
        VANILLA_BOW_ROTATION.put("firstperson_lefthand", new double[]{0, 90, -25});
    }

    /** Vanilla's translation and scale per context, which the correction does not touch. */
    private static final Map<String, double[]> VANILLA_BOW_TRANSLATION = new LinkedHashMap<>();
    private static final Map<String, Double> VANILLA_BOW_SCALE = new LinkedHashMap<>();

    static {
        VANILLA_BOW_TRANSLATION.put("thirdperson_righthand", new double[]{-1, -2, 2.5});
        VANILLA_BOW_TRANSLATION.put("thirdperson_lefthand", new double[]{-1, -2, 2.5});
        VANILLA_BOW_TRANSLATION.put("firstperson_righthand", new double[]{1.13, 3.2, 1.13});
        VANILLA_BOW_TRANSLATION.put("firstperson_lefthand", new double[]{1.13, 3.2, 1.13});
        VANILLA_BOW_SCALE.put("thirdperson_righthand", 0.9);
        VANILLA_BOW_SCALE.put("thirdperson_lefthand", 0.9);
        VANILLA_BOW_SCALE.put("firstperson_righthand", 0.68);
        VANILLA_BOW_SCALE.put("firstperson_lefthand", 0.68);
    }

    /**
     * The in-plane roll, in degrees, that turns vanilla's pose into the correct pose for this sprite.
     *
     * <p>Vanilla's bow is drawn on the 45° diagonal; the Aethernox sprite is drawn axis-aligned, aiming
     * straight along the sprite's own X. Both facts are measured rather than assumed — see
     * {@link #bowSpriteIsAxisAlignedSoTheVanillaPoseDoesNotFit}. Reusing vanilla's rotations verbatim on
     * axis-aligned art tilts the whole weapon by the difference, which is what made the bow read as
     * bending toward the ground while drawn.
     *
     * <p>{@code item/generated} maps sprite {@code u} to +X and {@code v} to -Y, so the sprite plane
     * <em>is</em> the model's XY plane, and {@code ItemTransform.apply} builds its matrix with
     * {@code rotationXYZ}, which is {@code Rx·Ry·Rz} — Z is applied first, in the model's own frame.
     * That makes {@code rz} exactly the in-plane knob, and the correction a single subtraction from it.
     */
    private static final double SPRITE_ROLL_CORRECTION_DEGREES = -45.0;

    /**
     * The authored {@code rz} a context needs, given vanilla's.
     *
     * <p>{@code ItemTransform.apply} negates the authored {@code ry} and {@code rz} for the two
     * left-hand contexts, so a correction that is one sign in the model file is the other sign on
     * screen. Authoring both hands with the same number would roll the off-hand bow the wrong way by
     * twice the correction.
     */
    private static double correctedAuthoredRz(String context, double vanillaAuthoredRz) {
        boolean leftHand = context.endsWith("_lefthand");
        double effective = leftHand ? -vanillaAuthoredRz : vanillaAuthoredRz;
        double corrected = effective + SPRITE_ROLL_CORRECTION_DEGREES;
        return leftHand ? -corrected : corrected;
    }

    /**
     * Share of frame-0 pixels whose opacity matches their mirror image, as a fraction of 1.
     *
     * <p>A bow is symmetric about the line the arrow travels along, so whichever mirror scores highest
     * names the sprite's aim axis. That is the one measurement the pose correction depends on.
     */
    private static double mirrorAgreement(BufferedImage image, boolean acrossHorizontalMidline) {
        int n = Math.min(image.getWidth(), image.getHeight());
        int matching = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                boolean here = (image.getRGB(x, y) >>> 24) != 0;
                boolean mirrored = acrossHorizontalMidline
                        ? (image.getRGB(x, n - 1 - y) >>> 24) != 0
                        : (image.getRGB(y, x) >>> 24) != 0;
                if (here == mirrored) {
                    matching++;
                }
            }
        }
        return (double) matching / (n * n);
    }

    @Test
    @DisplayName("The bow sprite is drawn axis-aligned, so the vanilla bow's pose cannot be reused as-is")
    void bowSpriteIsAxisAlignedSoTheVanillaPoseDoesNotFit() throws IOException {
        // The premise of the pose correction, asserted so that redrawing the sprite onto a diagonal
        // fails here rather than silently re-tilting the weapon in hand.
        for (String name : new String[]{"aethernox_bow"}) {
            BufferedImage sprite = png(name);
            double midline = mirrorAgreement(sprite, true);
            double diagonal = mirrorAgreement(sprite, false);

            assertTrue(midline > 0.99,
                    name + " is only " + Math.round(midline * 100) + "% symmetric about its horizontal "
                            + "midline. The pose correction of " + SPRITE_ROLL_CORRECTION_DEGREES
                            + "° assumes the bow is drawn axis-aligned, aiming along the sprite's X");
            assertTrue(midline > diagonal,
                    name + " is more symmetric about its diagonal (" + Math.round(diagonal * 100)
                            + "%) than its midline (" + Math.round(midline * 100) + "%), so it is drawn "
                            + "on the diagonal like the vanilla bow and needs no roll correction at all");
        }
    }

    @Test
    @DisplayName("Every hand transform rolls the sprite onto the axis vanilla's pose expects")
    void handTransformsCorrectForTheSpritesOwnAxis() throws IOException {
        JsonObject model = json("assets/duality/models/item/aethernox_bow.json");
        JsonObject display = model.getAsJsonObject("display");
        assertNotNull(display, "The bow declares no display block, so it poses like a generic flat item");

        VANILLA_BOW_ROTATION.forEach((context, vanilla) -> {
            assertTrue(display.has(context), "The bow declares no " + context + " transform");
            JsonObject transform = display.getAsJsonObject(context);

            JsonArray rotation = transform.getAsJsonArray("rotation");
            assertEquals(3, rotation.size(), context + " does not declare three rotation values");

            // X and Y stay vanilla's: they aim the weapon at the hand, and the defect was never there.
            assertEquals(vanilla[0], rotation.get(0).getAsDouble(), 1.0e-6,
                    context + " changed its X rotation away from the vanilla bow's, which aims the "
                            + "weapon relative to the arm rather than within the sprite plane");
            assertEquals(vanilla[1], rotation.get(1).getAsDouble(), 1.0e-6,
                    context + " changed its Y rotation away from the vanilla bow's");

            double expected = correctedAuthoredRz(context, vanilla[2]);
            assertEquals(expected, rotation.get(2).getAsDouble(), 1.0e-6,
                    context + " rolls the sprite by " + rotation.get(2).getAsDouble() + "° where it "
                            + "needs " + expected + "°: the vanilla bow's " + vanilla[2] + "° is tuned "
                            + "for art drawn on the 45° diagonal, and this sprite is axis-aligned, so "
                            + "reusing it tilts the drawn bow toward the ground");

            // Translation and scale are vanilla's and must stay so. Correcting a rotation by moving the
            // item instead would leave it tilted and merely re-centred.
            double[] expectedTranslation = VANILLA_BOW_TRANSLATION.get(context);
            JsonArray translation = transform.getAsJsonArray("translation");
            for (int i = 0; i < 3; i++) {
                assertEquals(expectedTranslation[i], translation.get(i).getAsDouble(), 1.0e-6,
                        context + " moved the bow on axis " + i + " rather than rolling it");
            }
            double expectedScale = VANILLA_BOW_SCALE.get(context);
            JsonArray scale = transform.getAsJsonArray("scale");
            for (int i = 0; i < 3; i++) {
                assertEquals(expectedScale, scale.get(i).getAsDouble(), 1.0e-6,
                        context + " resized the bow on axis " + i + " rather than rolling it");
            }
        });
    }

    @Test
    @DisplayName("The inventory, ground and head poses stay unrotated, showing the sprite as drawn")
    void flatContextsShowTheApprovedArtUnrotated() throws IOException {
        JsonObject display = json("assets/duality/models/item/aethernox_bow.json")
                .getAsJsonObject("display");

        // These four render the item flat and facing the viewer. The roll correction exists to line the
        // sprite up with an arm; applying it here would rotate the approved icon in the inventory, which
        // is a change to what the art looks like rather than to how it is held.
        for (String context : new String[]{"gui", "ground", "fixed", "head"}) {
            assertFalse(display.has(context),
                    context + " now overrides the transform inherited from item/generated. The in-hand "
                            + "roll correction must not reach a context that shows the sprite flat, or "
                            + "the approved icon renders rotated");
        }
    }

    @Test
    @DisplayName("Each draw stage inherits the corrected pose instead of declaring its own")
    void drawStagesInheritTheCorrectedPose() throws IOException {
        for (int i = 0; i < 3; i++) {
            String path = "assets/duality/models/item/aethernox_bow_pulling_" + i + ".json";
            JsonObject stage = json(path);

            assertEquals("duality:item/aethernox_bow", stage.get("parent").getAsString(),
                    path + " is not parented to the base bow, so BlockModel#getTransform stops walking "
                            + "up before it reaches the corrected pose");

            // getTransform falls through to the parent only for contexts the child leaves unset. A
            // display block here would shadow the correction for whichever contexts it names, so the
            // bow would sit correctly at rest and tilt again the moment it was drawn — the reported bug.
            assertFalse(stage.has("display"),
                    path + " declares its own display block, which shadows the corrected in-hand pose "
                            + "for the whole draw");
        }
    }

    private static BufferedImage png(String name) throws IOException {
        String path = "assets/duality/textures/item/" + name + ".png";
        try (InputStream stream = AethernoxBowResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing texture: " + path);
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, path + " is not a readable PNG");
            return image;
        }
    }

    private static boolean hasResource(String path) {
        return AethernoxBowResourceWiringTest.class.getClassLoader().getResource(path) != null;
    }

    private static Set<Integer> palette(BufferedImage image) {
        Set<Integer> colours = new TreeSet<>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) != 0) {
                    colours.add(argb);
                }
            }
        }
        return colours;
    }

    private static int differingPixels(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            return Integer.MAX_VALUE;
        }
        int count = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    count++;
                }
            }
        }
        return count;
    }
}
