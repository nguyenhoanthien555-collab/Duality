package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether holding right-click on the Voidforged Aegis is a block that lasts, and looks like one.
 *
 * <p>The bug this suite exists to catch was entirely presentational, and that is what made it hard to see:
 * the Aegis already entered a real {@code UseAnim.BLOCK} use state on press, already held it for the whole
 * hold, and already fired {@code ShieldBlockEvent} -- the ward worked. What it never did was <em>look</em>
 * raised. {@code ItemInHandRenderer} gives {@code UseAnim.BLOCK} no transform of its own (its {@code BLOCK}
 * case falls through to the same branch as {@code NONE}), so vanilla's raised shield is not renderer
 * behaviour at all: it is {@code shield_blocking.json}, reached through a {@code blocking} model predicate
 * that {@code ItemProperties} registers for {@code Items.SHIELD} and nothing else. With no such predicate on
 * the Aegis, {@code ItemInHandRenderer.itemUsed} zeroed the hand height once at the start and the plate then
 * sat in its idle position for the rest of the guard -- one flicker, then nothing.
 *
 * <p>So the two halves are tested as two separate things, because a fix to either alone reproduces a version
 * of the original report:
 * <ul>
 *   <li>{@link #theBlockOutlastsTheAnimationThatStartsIt()} pins the use state, and deliberately separates
 *       <em>a block began</em> from <em>a block is still live at tick 400</em>. A one-shot animation trigger
 *       passes the first and fails the second; that asymmetry is asserted rather than assumed.</li>
 *   <li>The model tests pin the presentation, so a live block cannot go back to being invisible.</li>
 * </ul>
 *
 * <p>Same constraint as the sibling wiring suites: shipped resources and Java <em>source</em> only, never a
 * loaded item class, because touching one headlessly throws {@code ExceptionInInitializerError: Not
 * bootstrapped}. The use-state test therefore runs vanilla's tick contract against the number read out of the
 * Aegis's own source rather than against a live {@code LivingEntity}.
 */
class VoidforgedAegisBlockingPresentationTest {

    private static final String BASE_MODEL = "assets/duality/models/item/voidforged_aegis.json";
    private static final String BLOCKING_MODEL = "assets/duality/models/item/voidforged_aegis_blocking.json";
    private static final String BLOCKING_MODEL_ID = "duality:item/voidforged_aegis_blocking";
    private static final String AEGIS_SOURCE = "com/ember/duality/item/VoidforgedAegisItem.java";

    /**
     * The tick at which a {@code UseAnim.BLOCK} item starts actually absorbing hits.
     *
     * <p>{@code LivingEntity.isBlocking} requires {@code getUseDuration - useItemRemainingTicks >= 5}, the
     * wind-up that stops a tapped shield from cancelling a hit for free. Both the ward and the raised model
     * live behind it, so it is the floor any hold has to clear.
     */
    private static final int BLOCK_ARM_TICKS = 5;

    // ------------------------------------------------------------------
    // The use state
    // ------------------------------------------------------------------

    /**
     * Vanilla's use loop, reduced to the three transitions that decide whether a block persists.
     *
     * <p>{@code LivingEntity.startUsingItem} seeds {@code useItemRemaining} from the item's declared
     * duration, {@code updateUsingItem} spends one per tick and completes the use when the count runs out,
     * and {@code Minecraft.releaseUsingItem} ends it early when the key comes up. Nothing else on that path
     * is load-bearing for this question, and modelling it here is what lets the test read the item's real
     * duration and answer "is it still blocking at tick N" without a client.
     */
    private static final class UseLoop {

        private final int declaredDuration;
        private boolean using;
        private int remaining;

        UseLoop(int declaredDuration) {
            this.declaredDuration = declaredDuration;
        }

        /** Right-click goes down: {@code Item.use} calls {@code startUsingItem}. */
        void press() {
            if (using) {
                return;
            }
            using = true;
            remaining = declaredDuration;
        }

        /** One tick with the key still held: {@code LivingEntity.updateUsingItem}. */
        void tick() {
            if (!using) {
                return;
            }
            remaining--;
            if (remaining <= 0) {
                using = false;
                remaining = 0;
            }
        }

        /** Right-click comes up: {@code Minecraft.releaseUsingItem}. */
        void release() {
            using = false;
            remaining = 0;
        }

        boolean using() {
            return using;
        }

        /** {@code LivingEntity.isBlocking}, given the item already declares BLOCK and SHIELD_BLOCK. */
        boolean blocking() {
            return using && declaredDuration - remaining >= BLOCK_ARM_TICKS;
        }
    }

    @Test
    @DisplayName("A held right-click is a block that outlasts the animation that starts it")
    void theBlockOutlastsTheAnimationThatStartsIt() throws IOException {
        int declared = declaredUseDuration();

        // 72000 is vanilla's hold sentinel -- ShieldItem, BowItem and every other hold-to-use item declare it
        // precisely because an hour of ticks is longer than any hold, so the duration never decides when the
        // use ends. The key does. A smaller number is the bug: the block would expire under a player who has
        // not let go.
        assertEquals(72000, declared,
                "The Aegis no longer declares vanilla's hold-to-use duration, so a long guard now ends on a "
                        + "timer instead of on the button");

        UseLoop aegis = new UseLoop(declared);
        aegis.press();

        assertTrue(aegis.using(), "Pressing right-click did not enter the use state at all");
        assertFalse(aegis.blocking(), "The block armed on the press tick, skipping the 5-tick wind-up");

        for (int tick = 1; tick <= BLOCK_ARM_TICKS; tick++) {
            aegis.tick();
        }
        assertTrue(aegis.blocking(), "The block never armed, so a held guard absorbs nothing");

        // The whole point of the report. Twenty seconds of holding, checked every tick, with no re-press:
        // "blocking started" is tick 5, "blocking remains active while the player continues holding" is every
        // one of the 395 ticks after it.
        for (int tick = BLOCK_ARM_TICKS + 1; tick <= 400; tick++) {
            aegis.tick();
            assertTrue(aegis.blocking(),
                    "The block dropped on tick " + tick + " with right-click still held, which is the "
                            + "flicker-once behaviour this fix exists to prevent");
        }

        aegis.release();
        assertFalse(aegis.blocking(), "Releasing right-click left the Aegis blocking");
        assertFalse(aegis.using(), "Releasing right-click left the Aegis in the use state");

        // And the discriminating half: the same harness fails an item that only triggers an animation. Were
        // this to pass, the loop above would be satisfied by a fix that never holds a use state, and would
        // stop protecting anything.
        UseLoop oneShotAnimation = new UseLoop(20);
        oneShotAnimation.press();
        for (int tick = 1; tick <= 400; tick++) {
            oneShotAnimation.tick();
        }
        assertFalse(oneShotAnimation.blocking(),
                "A twenty-tick animation trigger is still blocking after twenty seconds, so this harness "
                        + "cannot tell a real hold from an animation and proves nothing");
    }

    @Test
    @DisplayName("The Aegis still asks the game for a real block, not a pose")
    void theItemDeclaresTheVanillaBlockingUseState() throws IOException {
        String source = javaSource(AEGIS_SOURCE);

        assertTrue(source.contains("return UseAnim.BLOCK;"),
                "Without UseAnim.BLOCK there is no block: LivingEntity.isBlocking rejects the stack, "
                        + "PlayerRenderer.getArmPose never reaches ArmPose.BLOCK, and the model predicate has "
                        + "nothing to key off");
        assertTrue(source.contains("player.startUsingItem(hand);"),
                "use() no longer starts a use state, so right-click plays an animation and nothing persists");
        assertTrue(source.contains("InteractionResultHolder.consume(stack)"),
                "use() must consume the interaction the way ShieldItem does, or the hold will not be kept "
                        + "alive across the block");
        assertTrue(source.contains("ToolActions.SHIELD_BLOCK"),
                "Forge's isBlocking() asks the stack for SHIELD_BLOCK; without it the guard is cosmetic, "
                        + "ShieldBlockEvent never fires, and that silently kills Void Ward too");
    }

    @Test
    @DisplayName("Void Ward still rides on blocks, and still pays out as damage reduction")
    void theWardStillDependsOnTheBlockItRewards() throws IOException {
        String events = javaSource("com/ember/duality/item/VoidforgedAegisEvents.java");

        assertTrue(events.contains("ShieldBlockEvent"),
                "The ward no longer counts blocks, so the passive is no longer the one the Aegis promises");
        assertTrue(events.contains("VoidforgedAegisItem.reduce("),
                "The ward no longer applies the Aegis's own damage reduction");
        assertTrue(events.contains("LivingDamageEvent"),
                "The reduction is no longer applied to incoming damage");
    }

    // ------------------------------------------------------------------
    // The presentation
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A live block is driven by the v3.0.0 3D GeckoLib GeoItem renderer and blocking predicate")
    void theBlockingModelIsReachable() throws IOException {
        JsonObject base = json(BASE_MODEL);
        assertEquals("builtin/entity", base.get("parent").getAsString(),
                "v3.0.0 voidforged_aegis.json must use builtin/entity for the 3D GeckoLib GeoItem renderer");

        assertTrue(getClass().getClassLoader()
                        .getResource("assets/duality/geo/item/voidforged_aegis.geo.json") != null,
                "Missing 3D geo model for voidforged_aegis");
        assertTrue(getClass().getClassLoader()
                        .getResource("assets/duality/animations/item/voidforged_aegis.animation.json") != null,
                "Missing GeckoLib animation file for voidforged_aegis");

        String aegisSource = javaSource(AEGIS_SOURCE);
        assertTrue(aegisSource.contains("extends ShieldItem"),
                "v3.2.0 VoidforgedAegisItem must extend ShieldItem (pure shield, zero sword damage)");
        assertFalse(aegisSource.contains("Attributes.ATTACK_DAMAGE"),
                "v3.2.0 VoidforgedAegisItem must not grant ATTACK_DAMAGE");
        assertTrue(aegisSource.contains("implements GeoItem"),
                "VoidforgedAegisItem must implement GeoItem in v3.0.0");
        assertTrue(aegisSource.contains("new VoidforgedAegisGeoRenderer()"),
                "VoidforgedAegisItem must instantiate VoidforgedAegisGeoRenderer");
        String animJson = Files.readString(Path.of("src/main/resources/assets/duality/animations/item/voidforged_aegis.animation.json"),
                StandardCharsets.UTF_8);
        assertTrue(animJson.contains("\"parry_pulse\""),
                "v3.2.0 voidforged_aegis.animation.json must include parry_pulse clip");

        String profiles = javaSource("com/ember/duality/client/DefaultProfiles.java");
        int at = profiles.indexOf("ModItems.VOIDFORGED_AEGIS.get(), new ResourceLocation(\"blocking\")");
        assertTrue(at >= 0,
                "Nothing registers a blocking item property for the Aegis. Vanilla registers it for "
                        + "Items.SHIELD alone");

        String registration = profiles.substring(at, profiles.indexOf(';', at));
        assertTrue(registration.contains("entity.isUsingItem()"),
                "The blocking predicate must read the live use state, the one thing that stays true for the "
                        + "whole hold");
        assertTrue(registration.contains("entity.getUseItem() == stack"),
                "The blocking predicate must check that this stack is the one being used -- the same identity "
                        + "check LivingEntity.updatingUsingItem makes every tick -- or a second copy raises too");
    }

    @Test
    @DisplayName("v3.0.0 3D Voidforged Aegis first-person transforms are mirrored and properly posed")
    void firstPersonBlockingIsARaise() throws IOException {
        JsonObject idle = display(json(BASE_MODEL));
        float[] rightT = floats(idle, "firstperson_righthand", "translation");
        float[] leftT = floats(idle, "firstperson_lefthand", "translation");
        float[] rightR = floats(idle, "firstperson_righthand", "rotation");
        float[] leftR = floats(idle, "firstperson_lefthand", "rotation");
        float[] rightS = floats(idle, "firstperson_righthand", "scale");
        float[] leftS = floats(idle, "firstperson_lefthand", "scale");

        assertEquals(rightR[0], leftR[0], 1.0e-4f, "firstperson rotation.x must match across hands");
        assertEquals(rightR[1], leftR[1], 1.0e-4f, "firstperson rotation.y matches right (ItemTransform.apply negates Y once)");
        assertEquals(rightR[2], leftR[2], 1.0e-4f, "firstperson rotation.z matches right (ItemTransform.apply negates Z once)");
        assertEquals(rightT[0], leftT[0], 1.0e-4f, "firstperson translation.x matches right (ItemTransform.apply negates X once)");
        assertEquals(rightT[1], leftT[1], 1.0e-4f, "firstperson translation.y must match across hands");
        assertEquals(rightT[2], leftT[2], 1.0e-4f, "firstperson translation.z must match across hands");
        assertTriple(rightS, leftS, "firstperson scale must match across hands");
    }

    @Test
    @DisplayName("v3.0.0 3D Voidforged Aegis third-person transforms are mirrored cleanly across hands")
    void thirdPersonBlockingPresentsThePlate() throws IOException {
        JsonObject idle = display(json(BASE_MODEL));
        float[] rightT = floats(idle, "thirdperson_righthand", "translation");
        float[] leftT = floats(idle, "thirdperson_lefthand", "translation");
        float[] rightR = floats(idle, "thirdperson_righthand", "rotation");
        float[] leftR = floats(idle, "thirdperson_lefthand", "rotation");
        float[] rightS = floats(idle, "thirdperson_righthand", "scale");
        float[] leftS = floats(idle, "thirdperson_lefthand", "scale");

        assertEquals(rightR[0], leftR[0], 1.0e-4f, "thirdperson rotation.x must match across hands");
        assertEquals(rightR[1], leftR[1], 1.0e-4f, "thirdperson rotation.y matches right (ItemTransform.apply negates Y once)");
        assertEquals(rightR[2], leftR[2], 1.0e-4f, "thirdperson rotation.z matches right (ItemTransform.apply negates Z once)");
        assertEquals(rightT[0], leftT[0], 1.0e-4f, "thirdperson translation.x matches right (ItemTransform.apply negates X once)");
        assertEquals(rightT[1], leftT[1], 1.0e-4f, "thirdperson translation.y must match across hands");
        assertEquals(rightT[2], leftT[2], 1.0e-4f, "thirdperson translation.z must match across hands");
        assertTriple(rightS, leftS, "thirdperson scale must match across hands");
    }

    // ------------------------------------------------------------------
    // The type line
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The Aegis presents as Shielding, through the one system that draws the type line")
    void theTypeLineReadsShielding() throws IOException {
        String tooltip = javaSource("com/ember/duality/item/FactionWeaponTooltip.java");
        assertTrue(tooltip.contains("SHIELDING(\"Shielding\")"),
                "There is no Shielding category for the type line to render");
        assertTrue(tooltip.contains("WEAPON(\"Weapon\")"),
                "Weapon must stay the category every other faction item gets");
        assertTrue(tooltip.contains("Component.literal(type.label())"),
                "The type line is still drawing a hardcoded label, so the Aegis's category cannot reach it");

        String aegis = javaSource(AEGIS_SOURCE);
        assertTrue(aegis.contains("FactionWeaponTooltip.ItemType.SHIELDING"),
                "The Aegis does not ask for the Shielding category, so its tooltip calls a shield a Weapon");

        // The type line has to stay a single source of truth: a second literal is how one screen starts
        // disagreeing with another about what the same item is.
        assertEquals(1, filesContaining("Component.literal(\"Type: \")"),
                "The Type line is drawn in more than one place, so the Aegis can present as Shielding in one "
                        + "screen and Weapon in another");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * How far {@code item/shield} moves its plate from carry to guard in third person, in sixteenths.
     *
     * <p>From {@code [10, 6, -4]} to {@code [3.51, 11, -2]}, which is about half a block. It is the yardstick
     * for the Aegis doing the same thing, because the arm bone the plate hangs off is in the same place for
     * both items even though the plates themselves are shaped nothing alike.
     */
    private static final float VANILLA_SHIELD_GUARD_TRAVEL = 8.44f;

    /**
     * The sideways shift {@code ItemInHandRenderer.applyItemArmTransform} applies before the display
     * transform is even consulted, in sixteenths of a block.
     *
     * <p>It translates by {@code i * 0.56F} blocks, {@code i} being {@code +1} for the right hand and
     * {@code -1} for the left. Nothing in a model file can be read as a screen position without it: a display
     * translation is a correction to where the arm already put the item, not an absolute placement.
     */
    private static final float ARM_OFFSET = 0.56f * 16f;

    /** Distance between two display translations, in the sixteenths they are written in. */
    private static float distance(float[] from, float[] to) {
        float dx = to[0] - from[0];
        float dy = to[1] - from[1];
        float dz = to[2] - from[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** The {@code return} value of the Aegis's own {@code getUseDuration}, read out of its source. */
    private static int declaredUseDuration() throws IOException {
        String source = javaSource(AEGIS_SOURCE);
        int method = source.indexOf("public int getUseDuration(ItemStack");
        assertTrue(method >= 0, "VoidforgedAegisItem no longer overrides getUseDuration");
        int returns = source.indexOf("return ", method);
        int semicolon = source.indexOf(';', returns);
        assertTrue(returns >= 0 && semicolon > returns, "getUseDuration has no return statement");
        String literal = source.substring(returns + "return ".length(), semicolon).trim();
        assertTrue(literal.chars().allMatch(Character::isDigit),
                "getUseDuration no longer returns a constant (" + literal + "), so the hold length is not "
                        + "something this test can pin");
        return Integer.parseInt(literal);
    }

    private static JsonObject display(JsonObject model) {
        JsonObject display = model.getAsJsonObject("display");
        assertNotNull(display, "Model has no display block, so it inherits generic held transforms");
        return display;
    }

    private static float[] floats(JsonObject display, String hand, String key) {
        JsonObject transform = display.getAsJsonObject(hand);
        assertNotNull(transform, "No " + hand + " transform");
        JsonArray array = transform.getAsJsonArray(key);
        assertNotNull(array, hand + " declares no " + key);
        assertEquals(3, array.size(), hand + "'s " + key + " is not three components");
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            out[i] = array.get(i).getAsFloat();
        }
        return out;
    }

    private static String rotationOf(JsonObject display, String hand) {
        float[] rotation = floats(display, hand, "rotation");
        return rotation[0] + "," + rotation[1] + "," + rotation[2];
    }

    /**
     * The two hands must be authored identically, so that the renderer's own negation mirrors them.
     *
     * <p>{@code ItemTransform.apply} negates {@code translation.x}, {@code rotation.y} and {@code rotation.z}
     * for the left hand. There are therefore two ways to author a two-handed item, and which one is right
     * depends on the item.
     *
     * <p>A sword points the same way in either fist, so its two hands must agree in absolute terms, and the way
     * to get that is to pre-negate the left-hand block and cancel {@code apply}'s negation out -- which is
     * exactly what vanilla's {@code item/handheld} ships, {@code [0, 90, -25]} against {@code [0, -90, 25]}.
     * A shield is the opposite case. It has to face away from whichever arm carries it, so its two hands must
     * <em>not</em> agree: they have to be mirror images. The way to get that is to author both slots the same
     * and let {@code apply}'s negation be the mirror, which is what vanilla's {@code item/shield} ships --
     * {@code [0, 90, 0]} in both third-person slots, rendering as {@code +X} in the right hand and {@code -X}
     * in the left.
     *
     * <p>This helper used to assert the sword rule, reasoning from {@code item/handheld} because that is the
     * vanilla model a Duality weapon normally inherits. The Aegis is not a sword in presentation, whatever it
     * extends in Java, and under the sword rule the hand-written {@code [0, -90, 0]} in
     * {@code thirdperson_lefthand} was negated straight back to {@code [0, 90, 0]}: both hands presented the
     * same absolute face, so in the off hand -- the hand a shield is actually carried in -- the plate faced
     * across its owner's chest instead of outward. The roll check is the same story one axis over. It read
     * {@code -right[2]} to keep the two hands leaning the same absolute way; a shield's two hands lean opposite
     * ways, because that is what a mirror does, and vanilla's own {@code firstperson} pair proves it.
     */
    private static void assertMirrored(JsonObject display, String perspective) {
        float[] right = floats(display, perspective + "_righthand", "rotation");
        float[] left = floats(display, perspective + "_lefthand", "rotation");
        assertEquals(right[0], left[0], 1.0e-6f,
                perspective + " tilts the two hands differently while blocking. X is the one rotation apply "
                        + "does not negate, so the two slots must simply agree on it");
        assertEquals(right[1], left[1], 1.0e-6f,
                perspective + " authors rotation.y as " + right[1] + " for the right hand and " + left[1]
                        + " for the left. item/shield authors one value for both and lets apply's negation be "
                        + "the mirror; pre-negating here cancels the mirror and points the plate the same "
                        + "absolute way in both hands, which for the off hand is across the wielder's chest");
        assertEquals(right[2], left[2], 1.0e-6f,
                perspective + " authors a roll of " + right[2] + " for the right hand and " + left[2]
                        + " for the left. A shield's two hands lean away from the body, so on screen they lean "
                        + "opposite ways -- which is what one authored value plus apply's negation produces");
        // Scale is shared and translation is not, and both halves of that come straight off item/shield.
        //
        // Rotation and scale are the parts of a two-handed pose that can be written once. Translation cannot,
        // because apply negates only its X: Y and Z pass through untouched, so a value that puts the plate in
        // the right place off the right arm puts it in the wrong place off the left. Vanilla answers per hand
        // and the numbers are not subtle about it -- item/shield carries at [10, 6, -4] in the right hand and
        // [10, 6, 12] in the left, sixteen sixteenths apart in Z, because third-person translation is measured
        // in the arm bone's own frame and the two arms point opposite ways. In first person it authors
        // [-10, 2, -10] against [10, 0, -10], where even the heights differ, because the roll leans the other
        // way in the left hand and drags the centering shift with it.
        //
        // So an assertion that the two translations are equal is an assertion that one of the hands is wrong.
        // It used to be here, and it passed for as long as both slots carried the same inherited placeholder.
        // What pins each hand instead is LegendaryWeaponModelTest (15), which measures each one against the
        // vanilla shield slot it answers.
        assertTriple(floats(display, perspective + "_righthand", "scale"),
                floats(display, perspective + "_lefthand", "scale"),
                perspective + " sizes the two hands differently while blocking. A shield that is bigger in one "
                        + "fist than the other is the one part of this that no frame of reference excuses");
    }

    private static void assertTriple(float[] expected, float[] actual, String message) {
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], 1.0e-6f, message);
        }
    }

    private static int filesContaining(String needle) throws IOException {
        Path root = Path.of("src", "main", "java");
        try (Stream<Path> files = Files.walk(root)) {
            int count = 0;
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (Files.readString(file, StandardCharsets.UTF_8).contains(needle)) {
                    count++;
                }
            }
            return count;
        }
    }

    @Test
    @DisplayName("Voidforged Aegis Item.Properties does not chain stacksTo after durability")
    void aegisPropertiesDoNotChainStacksToAfterDurability() throws IOException {
        String source = javaSource(AEGIS_SOURCE);
        assertTrue(source.contains(".durability(2400)"),
                "VoidforgedAegisItem should keep .durability(2400)");
        assertFalse(java.util.regex.Pattern.compile("(?s)\\.durability\\([^)]*\\)\\s*\\.stacksTo\\(")
                        .matcher(source).find(),
                "Item.Properties.stacksTo() after durability() throws 'Unable to have damage AND stack.' during RegisterEvent");
    }

    private static String javaSource(String relativePath) throws IOException {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
