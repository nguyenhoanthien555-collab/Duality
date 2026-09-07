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
            // Depth changes, and it has to change in one direction only. item/shield carries at a depth of
            // -10 and guards at -11: a raised plate covers more of the view, and the sixteenth of a block it
            // gives up is what keeps the extra size in front of the camera rather than through it.
            //
            // This line used to demand the two depths be equal, on the stated grounds that holding the idle
            // distance is what keeps a raised plate out of the camera. The instinct was right and the rule was
            // wrong by exactly the sixteenth vanilla uses; what actually kept the plate out of the camera was
            // never this assertion, it was the depth being strongly negative in the first place. It was not.
            // Both slots read +1.5 -- inherited from item/generated, where a sprite sits just in front of the
            // fist edge-on -- and that number survived here precisely because equality was all that was
            // checked. Held the same in both, and both wrong, it passed.
            assertTrue(raisedT[2] < idleT[2] && idleT[2] - raisedT[2] <= 2f,
                    hand + " steps the Aegis from depth " + idleT[2] + " to " + raisedT[2] + " while blocking. "
                            + "item/shield steps one sixteenth away from the eye; toward it is a plate closing "
                            + "on the lens, and much further is the plate leaving the arm");
            // The hazard this guards is a depth at or near zero. The half turn that fronts the plate at the
            // camera also negates the Z of the centering shift the renderer applies after the display
            // transform, so a positive value here does not hold the plate out in front of the player, it
            // presses it against the eye.
            //
            // The floor used to be -8, chosen to sit within a sixteenth or two of item/shield's -10. That was
            // the wrong bound and in-game observation is what settled it: at vanilla's depth the Aegis reads as
            // further away than a shield does, because depth is only half of apparent size and the plates are
            // not the same shape. item/shield's is 0.75 by 1.375 blocks; ours is 0.8125 by 0.9375, square where
            // vanilla is tall. Matched depth for matched width therefore leaves ours covering barely half the
            // vertical arc vanilla's does, and the eye reads the short one as the distant one. It has to sit
            // closer to read as equally near, which is a thing no amount of agreement with vanilla's numbers
            // would have revealed.
            assertTrue(idleT[2] <= -3f,
                    hand + " carries the Aegis at a depth of " + idleT[2] + ", which is close enough to zero to "
                            + "put the plate through the camera rather than in front of it -- the centering "
                            + "shift alone is worth half the scale in +Z here");

            assertTriple(floats(idle, hand, "scale"), floats(raised, hand, "scale"),
                    hand + " resizes the Aegis mid-block. Vanilla's shield and shield_blocking share one scale "
                            + "for the same reason: a plate that grows as it rises reads as a zoom, and an "
                            + "unchanged scale makes the raise a pure, predictable screen-space move");
            // What must not change is the facing; the roll must. Vanilla moves from item/shield's [0, 180, 5]
            // to item/shield_blocking's [0, 180, -5], and those ten degrees are the only part of the pose that
            // turns when a guard goes up in the person where the arm is off screen.
            //
            // This assertion used to demand that the whole rotation stay put, on the stated grounds that the
            // plate was "already face-on to the camera". It was not. The idle rotation was [0, -90, 0] --
            // vanilla's generic flat-item yaw, which leaves the face normal on -X, ninety degrees off the
            // camera and showing the sprite's own edge across the view. So the assertion held the guard still
            // against a premise that was false, and what was left of raising a shield was a translation of an
            // edge-on plate. The premise is now asserted rather than assumed, one line down.
            float[] idleR = floats(idle, hand, "rotation");
            float[] raisedR = floats(raised, hand, "rotation");

            assertEquals(180f, Math.abs(idleR[1]), 1.0e-6f,
                    hand + " carries the plate at a yaw of " + idleR[1] + ". Only the half turn fronts it at "
                            + "the camera -- it is what puts the face normal on -Z, and it is what item/shield "
                            + "declares. A quarter turn presents the plate to someone standing in front of the "
                            + "player, which in first person is nobody");
            assertEquals(idleR[0], raisedR[0], 1.0e-6f,
                    hand + " tilts the plate out of the camera's plane while blocking (" + idleR[0] + " -> "
                            + raisedR[0] + "). In third person that tilt is the whole tell; here it only "
                            + "shortens the plate the player is hiding behind");
            assertEquals(idleR[1], raisedR[1], 1.0e-6f,
                    hand + " turns the plate away from the camera while blocking (" + idleR[1] + " -> "
                            + raisedR[1] + "). Whatever else a raise does, it cannot give up fronting the view");
            assertEquals(-idleR[2], raisedR[2], 1.0e-6f,
                    hand + " rolls the carried plate " + idleR[2] + " and the raised one " + raisedR[2]
                            + ", where vanilla flips the sign: item/shield leans one way, "
                            + "item/shield_blocking the other. Equal rolls mean the plate never turns, and a "
                            + "plate that never turns is a plate sliding across the screen");
        }

        assertMirrored(raised, "firstperson");

        // First person is the one perspective where both hands look out along the same axis, so whatever else
        // their translations do, the depth has to come out the same: the camera is in one place, and a plate
        // that is further away in the off hand is a plate that reads as smaller there. item/shield holds this
        // exactly -- -10 in both hands carried, -11 in both hands raised -- and it is the only component of a
        // shield translation that transfers between hands untouched, because Z is neither negated by apply nor
        // measured in an arm-local frame the way third person's is.
        for (JsonObject pose : List.of(idle, raised)) {
            float[] right = floats(pose, "firstperson_righthand", "translation");
            float[] left = floats(pose, "firstperson_lefthand", "translation");
            assertEquals(right[2], left[2], 0.5f,
                    "The Aegis sits at depth " + right[2] + " in the right hand and " + left[2] + " in the "
                            + "left. Both hands face the same camera, so a difference here is the plate "
                            + "rendering at two different sizes depending on which fist holds it");
            // What decides which side of the view the plate lands on is not the sign of this number on its
            // own. ItemInHandRenderer.applyItemArmTransform has already translated the hand by i * 0.56F
            // blocks -- 8.96 sixteenths, positive for the right hand and negative for the left -- and the
            // display translation is a correction on top of that. apply negates it for the left hand, so the
            // plate centre lands at ARM_OFFSET + x in the right hand and at -(ARM_OFFSET + x) in the left.
            // Both hands therefore reduce to one condition on one authored number, and the mirror is
            // automatic rather than something to assert.
            //
            // This line used to require opposite signs, reasoning that opposite signs are what send the plate
            // to its own side in both hands. They are not; they are what the old numbers happened to have.
            // The right hand carried -9.27, which cancels the arm's +8.96 to within a third of a sixteenth
            // and parked a plate 18 sixteenths wide directly over the crosshair -- passing this assertion the
            // whole time, because -9.27 is negative.
            for (boolean leftHand : new boolean[] {false, true}) {
                float authored = leftHand ? left[0] : right[0];
                float armSide = leftHand ? -ARM_OFFSET : ARM_OFFSET;
                float centre = armSide + (leftHand ? -authored : authored);
                assertTrue(Math.signum(centre) == Math.signum(armSide),
                        (leftHand ? "left" : "right") + " hand authors X as " + authored + ", which against "
                                + "the arm's own " + armSide + " puts the plate centre at " + centre
                                + " -- past the middle of the view and onto the other arm's side. A held "
                                + "shield sits on the side of the hand holding it");
            }
        }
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

            // Position moves, size does not.
            //
            // The rule here used to be that position stays put too, reasoning that ArmPose.BLOCK supplies the
            // raise in third person and that a second translation on top of it is how a shield ends up inside
            // its owner's chest. item/shield does not agree: it carries at [10, 6, -4] and guards at
            // [3.51, 11, -2]. That is most of a block inward, a third of a block up and an eighth forward, and
            // it is not fighting the arm pose, it is completing it -- the plate has to come off the outside of
            // the forearm and across the body to sit between its owner and whatever is swinging at them. The
            // tilt asserted above turns the plate; this is what puts it in the way.
            //
            // What still has to hold is that the move stays on the arm. Vanilla's own travel is the bound.
            float[] idleT = floats(idle, hand, "translation");
            float[] raisedT = floats(raised, hand, "translation");
            assertTrue(distance(idleT, raisedT) > 0f,
                    hand + " turns the Aegis without moving it. In third person the tilt alone leaves the plate "
                            + "edge-on to the attacker at the side of the forearm, which is where it was "
                            + "carried, not where it guards");
            assertTrue(distance(idleT, raisedT) <= VANILLA_SHIELD_GUARD_TRAVEL + 2f,
                    hand + " moves the Aegis " + distance(idleT, raisedT) / 16f + " blocks into guard against "
                            + "the shield's " + VANILLA_SHIELD_GUARD_TRAVEL / 16f + ". Past the reference is a "
                            + "plate leaving the arm rather than repositioning on it");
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

    private static String javaSource(String relativePath) throws IOException {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
