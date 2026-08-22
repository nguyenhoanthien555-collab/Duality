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
    @DisplayName("A live block reaches the raised model through vanilla's blocking predicate")
    void theBlockingModelIsReachable() throws IOException {
        JsonObject base = json(BASE_MODEL);
        JsonArray overrides = base.getAsJsonArray("overrides");
        assertNotNull(overrides,
                "voidforged_aegis.json declares no overrides, so no amount of blocking can change what is "
                        + "drawn -- the item renders in its idle hand position for the whole guard");

        boolean found = false;
        for (int i = 0; i < overrides.size(); i++) {
            JsonObject override = overrides.get(i).getAsJsonObject();
            JsonObject predicate = override.getAsJsonObject("predicate");
            assertNotNull(predicate, "Override " + i + " of voidforged_aegis.json has no predicate");
            if (!predicate.has("blocking")) {
                continue;
            }
            assertEquals(1, predicate.get("blocking").getAsInt(),
                    "The blocking override must trip at 1; model predicates compare with >= and the "
                            + "registered function returns 0 or 1");
            assertEquals(BLOCKING_MODEL_ID, override.get("model").getAsString(),
                    "The blocking override points somewhere other than the raised model");
            found = true;
        }
        assertTrue(found, "voidforged_aegis.json has overrides but none of them key off blocking");

        JsonObject blocking = json(BLOCKING_MODEL);
        assertEquals("duality:item/voidforged_aegis", blocking.get("parent").getAsString(),
                "The blocking model must parent the idle model so the plate cannot become a different sprite "
                        + "the moment a player raises it");

        String profiles = javaSource("com/ember/duality/client/DefaultProfiles.java");
        int at = profiles.indexOf("ModItems.VOIDFORGED_AEGIS.get(), new ResourceLocation(\"blocking\")");
        assertTrue(at >= 0,
                "Nothing registers a blocking item property for the Aegis. Vanilla registers it for "
                        + "Items.SHIELD alone, so the override above is dead and the raised model is "
                        + "unreachable however long the block is held");

        String registration = profiles.substring(at, profiles.indexOf(';', at));
        assertTrue(registration.contains("entity.isUsingItem()"),
                "The blocking predicate must read the live use state, the one thing that stays true for the "
                        + "whole hold");
        assertTrue(registration.contains("entity.getUseItem() == stack"),
                "The blocking predicate must check that this stack is the one being used -- the same identity "
                        + "check LivingEntity.updatingUsingItem makes every tick -- or a second copy raises too");
    }

    @Test
    @DisplayName("Blocking raises the Aegis in first person and leaves its depth and size alone")
    void firstPersonBlockingIsARaise() throws IOException {
        JsonObject idle = display(json(BASE_MODEL));
        JsonObject raised = display(json(BLOCKING_MODEL));

        for (String hand : List.of("firstperson_righthand", "firstperson_lefthand")) {
            float[] idleT = floats(idle, hand, "translation");
            float[] raisedT = floats(raised, hand, "translation");

            // Display translation is applied before the display rotation, so these three numbers are the one
            // unambiguously screen-aligned part of the transform: +Y is up the screen and -X is toward its
            // centre, whatever the rotation then does to the plate.
            assertTrue(raisedT[1] > idleT[1],
                    hand + " does not move the Aegis up when blocking (" + idleT[1] + " -> " + raisedT[1]
                            + "), which is the entire visible difference between guarding and holding");
            assertTrue(raisedT[0] < idleT[0],
                    hand + " does not draw the Aegis in toward the centre of the view when blocking, so it "
                            + "guards the edge of the screen rather than the player");
            assertEquals(idleT[2], raisedT[2], 1.0e-6f,
                    hand + " changes the Aegis's depth while blocking; holding it at the idle distance is "
                            + "what keeps a raised plate out of the camera");

            assertTriple(floats(idle, hand, "scale"), floats(raised, hand, "scale"),
                    hand + " resizes the Aegis mid-block. Vanilla's shield and shield_blocking share one scale "
                            + "for the same reason: a plate that grows as it rises reads as a zoom, and an "
                            + "unchanged scale makes the raise a pure, predictable screen-space move");
            assertTriple(floats(idle, hand, "rotation"), floats(raised, hand, "rotation"),
                    hand + " reorients the plate in first person, where it is already face-on to the camera; "
                            + "only its position should change");
        }

        assertMirrored(raised, "firstperson");
    }

    @Test
    @DisplayName("Blocking turns the Aegis to face the attacker in third person")
    void thirdPersonBlockingPresentsThePlate() throws IOException {
        JsonObject idle = display(json(BASE_MODEL));
        JsonObject raised = display(json(BLOCKING_MODEL));

        for (String hand : List.of("thirdperson_righthand", "thirdperson_lefthand")) {
            assertNotEquals(rotationOf(idle, hand), rotationOf(raised, hand),
                    hand + " keeps its idle orientation while blocking. ArmPose.BLOCK already raises the arm, "
                            + "so if the plate is not also turned the pose reads as a raised sword and an "
                            + "onlooker cannot tell a guarding player from a swinging one");

            // Position and size stay put on purpose. The arm pose supplies the raise in third person; a second
            // translation on top of it is how a shield ends up inside its owner's chest.
            assertTriple(floats(idle, hand, "translation"), floats(raised, hand, "translation"),
                    hand + " moves the Aegis as well as turning it, on top of the arm pose that already "
                            + "raised it");
            assertTriple(floats(idle, hand, "scale"), floats(raised, hand, "scale"),
                    hand + " resizes the Aegis mid-block");
        }

        assertMirrored(raised, "thirdperson");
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
     * The left hand's transform must be the right hand's with Y negated, and nothing else.
     *
     * <p>{@code ItemTransform.apply} mirrors a left-hand transform by negating {@code translation.x} and both
     * {@code rotation.y} and {@code rotation.z}, so authoring the left hand as the Y-negated twin is what
     * makes both hands end up in the same orientation on screen. That is the convention the idle model
     * already uses; a blocking model that broke it would raise correctly in one hand and wrongly in the other.
     */
    private static void assertMirrored(JsonObject display, String perspective) {
        float[] right = floats(display, perspective + "_righthand", "rotation");
        float[] left = floats(display, perspective + "_lefthand", "rotation");
        assertEquals(right[0], left[0], 1.0e-6f,
                perspective + " tilts the two hands differently while blocking");
        assertEquals(-right[1], left[1], 1.0e-6f,
                perspective + " left hand is not the Y-mirrored twin of the right, so the two hands do not "
                        + "block the same way once ItemTransform mirrors it");
        assertEquals(right[2], left[2], 1.0e-6f,
                perspective + " rolls the two hands differently while blocking");
        assertTriple(floats(display, perspective + "_righthand", "translation"),
                floats(display, perspective + "_lefthand", "translation"),
                perspective + " positions the two hands differently while blocking");
        assertTriple(floats(display, perspective + "_righthand", "scale"),
                floats(display, perspective + "_lefthand", "scale"),
                perspective + " sizes the two hands differently while blocking");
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

    private static String javaSource(String relativePath) throws IOException {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
