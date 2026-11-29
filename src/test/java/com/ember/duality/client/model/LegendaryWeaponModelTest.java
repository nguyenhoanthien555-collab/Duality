package com.ember.duality.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the legendary weapons sit in the hand.
 *
 * <p>The complaint these models were changed for was that the weapons were held wrongly -- pushed off the fist
 * and pointing oddly. The blades had been written by hand with bespoke translations per weapon, deviating from
 * vanilla's sword pose only in the offsets: {@code firstperson} Y between +0.37 and +1.5 above vanilla and Z
 * between +0.2 and +1.2, {@code thirdperson} Y between +0.76 and +2.21 and Z between -0.73 and -1.87. Rotations
 * and scales already matched vanilla exactly, which is why nothing looked obviously rotated and everything looked
 * subtly wrong.
 *
 * <p>The textures follow the vanilla sword template closely enough to be measured: the grip midpoint of the
 * Duality blades sits at model coordinate (3.25, 3.0) against {@code diamond_sword}'s (3.0, 3.0), a quarter of a
 * pixel of difference in a sixteen-pixel sprite. Nothing about the art justifies a bespoke pose, so the correct
 * pose is vanilla's, and these tests pin it there.
 *
 * <h2>The Aegis is posed as a shield, and which half of that was wrong</h2>
 * A {@code generated} sprite's faces point along Z, so at {@code thirdperson rotation [0, 0, 0]} the plate's face
 * lies along the arm and anyone standing in front of the player sees its edge. The quarter turn is what swings
 * that face round to front them, and it is the same {@code [0, 90, 0]} vanilla's own {@code item/shield} declares
 * in that slot. That much was right, and an earlier note here defending it against the charge of being edge-on
 * was right. Two things it did not look at were wrong.
 *
 * <p>The first is that a shield is the one held item that is supposed to <em>mirror</em>. A sword points the same
 * way in either fist, so {@code item/handheld} pre-negates its {@code *_lefthand} blocks to cancel {@code apply}'s
 * negation and land both hands on one absolute pose. A shield has to face away from whichever arm carries it, so
 * {@code item/shield} declares the <em>same</em> {@code [0, 90, 0]} in both slots and lets {@code apply}'s
 * negation be the mirror. The Aegis had been written to the sword convention -- a hand-written {@code [0, -90, 0]}
 * in {@code thirdperson_lefthand}, which {@code apply} negated straight back to {@code [0, 90, 0]}. The two
 * cancelled, both hands presented the same absolute face, and in the off hand -- the hand a shield is actually
 * carried in -- the plate faced across its owner's chest instead of out at whatever was hitting it.
 *
 * <p>The second is first person, where the plate was not turned at all. Vanilla fronts the guard at the camera
 * with {@code [0, 180, 5]}, which puts the face normal on {@code -Z}; the Aegis carried {@code [0, -90, 0]}, which
 * is vanilla's generic flat-item yaw and leaves the normal on {@code -X}. Ninety degrees off, so a raised
 * greatshield read as a card held edgeways across the view -- the same one-pixel line (9) exists to keep out of
 * third person, in the person where it is most of the screen. The blocking model then repeated its idle
 * first-person rotation verbatim, so raising the guard slid that edge up and inward without ever turning it.
 *
 * <p>Both models now take {@code item/shield}'s and {@code item/shield_blocking}'s own rotations, which transfer
 * exactly even though the geometry does not: vanilla's shield plate is a thin slab facing along Z, and so is an
 * extruded sprite. Their translations are another matter and are not transferred -- see (10).
 *
 * <h2>Why the assertions are made in rendered space</h2>
 * {@code ItemTransform.apply(boolean leftHand, PoseStack)} negates {@code translation.x}, {@code rotation.y} and
 * {@code rotation.z} when it renders the left hand, which is why vanilla's own {@code item/handheld} ships
 * pre-negated {@code *_lefthand} blocks -- {@code firstperson_lefthand} at {@code [0, 90, -25]} against
 * {@code firstperson_righthand}'s {@code [0, -90, 25]}. Read as raw JSON that looks like an inconsistency; read
 * through {@code apply} it is the two hands agreeing. So {@link Pose#rendered} performs the same negation before
 * anything is compared, and the invariant asserted is that the left hand renders as the mirror of the right.
 *
 * <p>Both Aegis models always satisfied that for <em>translation</em>. They declare one translation for both
 * hands and let {@code apply} mirror it, so the blocking model's {@code firstperson} X of {@code -4.5} renders as
 * {@code -4.5} in the right hand and {@code +4.5} in the left: six pixels inward from idle on each side, which is
 * agreement rather than the six pixels of disagreement an earlier note in this file called a sign bug. Rotation is
 * where they did not, and the two conventions cannot share one assertion -- so (6) holds the blades to the sword
 * rule that both hands render one absolute pose, and (17) holds the Aegis to the shield rule that the two hands
 * render as mirrors of each other.
 */
@DisplayName("Legendary weapon models")
class LegendaryWeaponModelTest {

    private static final Path MODELS =
            Path.of("src", "main", "resources", "assets", "duality", "models", "item");
    private static final Path TEXTURES =
            Path.of("src", "main", "resources", "assets", "duality", "textures", "item");

    /**
     * The nine blades in scope, by registry id. The tenth item in scope is the Aegis, which is a shield and is
     * checked separately. Warden Heart, the Aethernox bow and the armour are all out of scope and untouched.
     */
    private static final List<String> WEAPONS = List.of(
            "leviathan_fang", "stormchain", "thunderheart", "astral_fang", "umbral_edge",
            "soulreaper", "abyssal_cleaver", "bloodfire_reaver", "everguard");

    /** State variants that must pose identically to their base, or the weapon jumps when the state flips. */
    private static final List<String> VARIANTS = List.of("stormchain_overload", "thunderheart_armed");

    private static final String AEGIS = "voidforged_aegis";
    private static final String AEGIS_BLOCKING = "voidforged_aegis_blocking";

    private static final List<String> HAND_SLOTS = List.of(
            "firstperson_righthand", "firstperson_lefthand",
            "thirdperson_righthand", "thirdperson_lefthand");

    /** Euclidean length, for comparing one pose delta against another. */
    private static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** Every model whose transforms this suite checks. */
    private static List<String> allHeld() {
        return List.of("leviathan_fang", "stormchain", "stormchain_overload", "thunderheart",
                "thunderheart_armed", "astral_fang", "umbral_edge", "soulreaper", "abyssal_cleaver",
                "bloodfire_reaver", "everguard", AEGIS, AEGIS_BLOCKING);
    }

    // ----------------------------------------------------------------------------------------------------
    // Vanilla's own numbers, for 1.20.1
    // ----------------------------------------------------------------------------------------------------

    /** {@code assets/minecraft/models/item/handheld.json} -- the pose every sword in the game is held in. */
    private static final Map<String, Pose> VANILLA_HANDHELD = Map.of(
            "firstperson_righthand", new Pose(0, -90, 25, 1.13f, 3.2f, 1.13f, 0.68f),
            "firstperson_lefthand", new Pose(0, 90, -25, 1.13f, 3.2f, 1.13f, 0.68f),
            "thirdperson_righthand", new Pose(0, -90, 55, 0f, 4f, 0.5f, 0.85f),
            "thirdperson_lefthand", new Pose(0, 90, -55, 0f, 4f, 0.5f, 0.85f));

    /**
     * The roll {@code item/shield} carries in its {@code firstperson} slots, and the one
     * {@code item/shield_blocking} answers it with.
     *
     * <p>Five degrees each way is not decoration. Idle leans the plate one way and the guard leans it the other,
     * so the ten degrees between them is a turn the eye can see even when the arm that did it is off screen --
     * and it is all that distinguishes the two poses in first person, because the guard is forbidden to change
     * depth by (15) and forbidden to travel far by (16). The blocking model used to repeat the idle rotation
     * verbatim, which left raising the guard as a translation and nothing else.
     */
    private static final float VANILLA_SHIELD_IDLE_ROLL = 5f;
    private static final float VANILLA_SHIELD_GUARD_ROLL = -5f;

    /**
     * {@code assets/minecraft/models/item/shield.json} and {@code shield_blocking.json}, verbatim.
     *
     * <p>These are the reference presentation. The Aegis is a flat sprite and vanilla's shield is a cuboid
     * model, so its numbers cannot be copied across -- a plate 0.75 by 1.375 blocks placed by its own centre
     * lands somewhere quite different from a square one. What does carry across is everything about how the
     * pose is built: the yaw, the roll and its sign flip, the depth, the direction and rough size of the raise,
     * and the fact that both hands are authored identically and mirrored by the renderer rather than by hand.
     *
     * <p>Several assertions below used to reason from {@code item/generated} instead, on the grounds that the
     * Aegis inherits it. That is true of its geometry and false of its presentation, and it is what let a
     * first-person depth of {@code +1.5} sit here looking reasonable: for a flat sprite held like a carrot it
     * is reasonable. For a plate turned a half turn to front the camera it puts the sprite a twentieth of a
     * block from the eye, because the half turn flips the sign of the centering shift the renderer applies
     * after the display transform. Vanilla answers that with a depth of -10, and so must we.
     */
    private static final Map<String, Pose> VANILLA_SHIELD = Map.of(
            "firstperson_righthand", new Pose(0, 180, 5, -10f, 2f, -10f, 1.25f),
            "firstperson_lefthand", new Pose(0, 180, 5, 10f, 0f, -10f, 1.25f),
            "thirdperson_righthand", new Pose(0, 90, 0, 10f, 6f, -4f, 1f),
            "thirdperson_lefthand", new Pose(0, 90, 0, 10f, 6f, 12f, 1f));

    private static final Map<String, Pose> VANILLA_SHIELD_BLOCKING = Map.of(
            "firstperson_righthand", new Pose(0, 180, -5, -15f, 5f, -11f, 1.25f),
            "firstperson_lefthand", new Pose(0, 180, -5, 5f, 5f, -11f, 1.25f),
            "thirdperson_righthand", new Pose(45, 135, 0, 3.51f, 11f, -2f, 1f),
            "thirdperson_lefthand", new Pose(45, 135, 0, 13.51f, 3f, 5f, 1f));

    /** JSON translation is in sixteenths of a block, so this is half a block. */
    private static final float HALF_BLOCK = 8f;

    /** How far an Aegis slot may sit from the vanilla shield slot it answers, in sixteenths. */
    private static final float SHIELD_SLACK = 1f;

    /**
     * How far the Aegis's carry-to-guard movement may differ from the vanilla shield's, per component, in
     * sixteenths.
     *
     * <p>Looser than {@link #SHIELD_SLACK}, and the reason is that a placement can be matched exactly while a
     * movement cannot. {@link #asCentredSprite} removes the difference in where each mesh starts, but not the
     * difference in what each mesh is: vanilla's plate is 15 by 27.5 sixteenths and this one is square, and the
     * two sit at different depths, so equal movement on screen is not equal movement in translation. Three
     * sixteenths is what the measured first-person off-hand placement needs -- the pose is captured beside a
     * real shield in the same view and matched pose by pose, which leaves the delta between the two poses
     * carrying both captures' error rather than being set directly.
     *
     * <p>It is still tight enough for the failures this checks for. A hand moving the wrong way fails on sign,
     * which the direction assertions further down state separately, and a hand moving by the wrong order of
     * magnitude is nowhere near three sixteenths of vanilla.
     */
    private static final float GUARD_DELTA_SLACK = 3f;

    /**
     * Where {@code ShieldModel}'s plate centre sits in the frame a display transform hands to the renderer,
     * in blocks -- and the reason vanilla's translations cannot be read as placements for anything else.
     *
     * <p>{@code ItemRenderer.render} applies {@code translate(-0.5F, -0.5F, -0.5F)} above the branch that
     * chooses between quads and a custom renderer, so a {@code builtin/entity} item receives it exactly as an
     * {@code item/generated} one does. What differs is where each mesh sits once it arrives.
     * {@code ShieldModel}'s plate is {@code addBox(-6, -11, -2, 12, 22, 1)} drawn through
     * {@code BlockEntityWithoutLevelRenderer}'s {@code scale(1, -1, -1)}, which puts its centre a sixteenth and
     * a half in front of the origin on Z and leaves the half-block shift standing on X and Y.
     * {@code item/generated} fills the whole {@code 0..1} cube, so the same shift lands its quad centre on the
     * origin exactly. The two are about four fifths of a block apart, and every number in {@code item/shield}
     * is written to place a mesh that starts there.
     */
    private static final double[] VANILLA_PLATE_CENTRE = {-0.5, -0.5, -0.5 + 0.09375};

    /**
     * The sideways shift {@code ItemInHandRenderer.applyItemArmTransform} applies before the display transform
     * is consulted, in sixteenths: {@code i * 0.56F} blocks, {@code i} being {@code +1} for the right hand and
     * {@code -1} for the left.
     */
    private static final float ARM_OFFSET = 0.56f * 16f;

    /**
     * A vanilla shield slot restated as the translation a centred sprite needs to land in the same place.
     *
     * <p>The renderer composes {@code translate}, then {@code mulPose}, then {@code scale}, so a mesh point
     * {@code g} ends up at {@code t + R * S * g}. Vanilla's plate has {@link #VANILLA_PLATE_CENTRE} for its
     * {@code g} and ours has the origin, so matching the two comes down to folding vanilla's rotated, scaled
     * offset into the translation. Nothing here is a preference about how the Aegis should look; it is
     * vanilla's own placement, solved for a different mesh.
     *
     * <p>The pose returned is in rendered space -- {@code apply}'s negation already performed -- because the
     * offset depends on the rotation that negation produces, so it cannot be folded in beforehand.
     *
     * <p>The idle third-person pair is the check that this is the real offset rather than a plausible one.
     * Vanilla authors {@code [10, 6, -4]} against {@code [10, 6, 12]} -- a whole block apart on Z, which reads
     * as a per-hand correction any imitation would have to make too. It is not. Solve both of vanilla's hands
     * separately and they land on the same triple to four decimal places, because that block is compensation
     * for vanilla's own off-centre plate under the negation {@code apply} performs on X. A mesh centred on the
     * origin needs no compensation and authors one value for both hands.
     */
    private static Pose asCentredSprite(Pose vanilla, boolean leftHand) {
        Pose applied = vanilla.rendered(leftHand);
        double[] offset = rotateXYZ(applied.rotX(), applied.rotY(), applied.rotZ(),
                VANILLA_PLATE_CENTRE, applied.scale());
        return new Pose(applied.rotX(), applied.rotY(), applied.rotZ(),
                (float) (applied.x() + offset[0] * 16d),
                (float) (applied.y() + offset[1] * 16d),
                (float) (applied.z() + offset[2] * 16d),
                applied.scale());
    }

    /**
     * {@code v} scaled and then rotated the way {@code ItemTransform.apply} rotates it.
     *
     * <p>{@code apply} builds the pose with {@code new Quaternionf().rotationXYZ(x, y, z)}, which JOML defines
     * as {@code rotationX(x).rotateY(y).rotateZ(z)}. Those post-multiply, so acting on a vector the composite
     * is {@code Rx * Ry * Rz} -- and the order is not academic. Under the opposite order vanilla's own two
     * {@code shield_blocking} hands disagree with each other by eight sixteenths instead of the one and a third
     * that its hand-written {@code 3.51} and {@code 13.51} account for. The idle pose cannot settle it, having
     * only one non-zero axis.
     */
    private static double[] rotateXYZ(float degX, float degY, float degZ, double[] v, float scale) {
        double x = v[0] * scale, y = v[1] * scale, z = v[2] * scale;
        double cz = Math.cos(Math.toRadians(degZ)), sz = Math.sin(Math.toRadians(degZ));
        double x1 = cz * x - sz * y, y1 = sz * x + cz * y, z1 = z;
        double cy = Math.cos(Math.toRadians(degY)), sy = Math.sin(Math.toRadians(degY));
        double x2 = cy * x1 + sy * z1, y2 = y1, z2 = -sy * x1 + cy * z1;
        double cx = Math.cos(Math.toRadians(degX)), sx = Math.sin(Math.toRadians(degX));
        return new double[] {x2, cx * y2 - sx * z2, sx * y2 + cx * z2};
    }

    // ----------------------------------------------------------------------------------------------------
    // A display transform, and the negation the renderer applies to it
    // ----------------------------------------------------------------------------------------------------

    private record Pose(float rotX, float rotY, float rotZ, float x, float y, float z, float scale) {

        Pose {
            rotX = zero(rotX);
            rotY = zero(rotY);
            rotZ = zero(rotZ);
            x = zero(x);
            y = zero(y);
            z = zero(z);
        }

        /**
         * Negative zero, collapsed onto zero.
         *
         * <p>Negating a zero rotation gives {@code -0.0f}, and a record's generated {@code equals} compares
         * {@code float} components with {@code Float.compare}, for which {@code Float.compare(0.0f, -0.0f)} is
         * {@code 1}. Left alone, the Aegis's third-person slots would fail the mirror test on the sign of a zero
         * rather than on anything visible in the game.
         */
        private static float zero(float value) {
            return value == 0f ? 0f : value;
        }

        /**
         * This transform as the renderer will actually apply it.
         *
         * @param leftHand mirrors {@code ItemTransform.apply}: negates {@code translation.x}, {@code rotation.y}
         *                 and {@code rotation.z}
         */
        Pose rendered(boolean leftHand) {
            return leftHand
                    ? new Pose(rotX, -rotY, -rotZ, -x, y, z, scale)
                    : this;
        }

        /** This transform as it would look strapped to the other arm. */
        Pose mirrored() {
            return new Pose(rotX, rotY, rotZ, -x, y, z, scale);
        }

        float maxTranslation() {
            return Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
        }

        @Override
        public String toString() {
            return "rot[" + rotX + ", " + rotY + ", " + rotZ + "] trans[" + x + ", " + y + ", " + z
                    + "] scale " + scale;
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Reading the files
    // ----------------------------------------------------------------------------------------------------

    /**
     * The poses {@code name} inherits, resolved one link up its parent chain.
     *
     * <p>Bottoms out at {@code item/handheld}, whose numbers are transcribed at the top of this class. Anything
     * else is a model this suite has no reference for, and that is a failure rather than a slot quietly filled
     * with nothing -- an unknown parent is exactly the case where an inherited pose could be anything at all.
     */
    private static Map<String, Pose> parentPoses(String name, JsonObject json) throws IOException {
        assertTrue(json.has("parent"),
                name + ".json declares neither a display block nor a parent, so it has no hand pose at all and "
                        + "renders at the origin of the fist");
        String parent = json.get("parent").getAsString();
        if (parent.equals("item/handheld") || parent.equals("minecraft:item/handheld")) {
            return VANILLA_HANDHELD;
        }
        if (parent.startsWith("duality:item/")) {
            return poses(parent.substring("duality:item/".length()));
        }
        throw new AssertionError(name + ".json inherits its hand pose from " + parent + ", which this suite has "
                + "no numbers for. Either transcribe that parent's display block above the way item/handheld is "
                + "transcribed, or declare the pose on the model itself");
    }

    private static JsonObject model(String name) throws IOException {
        Path path = MODELS.resolve(name + ".json");
        assertTrue(Files.isRegularFile(path), "No model JSON at " + path.toAbsolutePath());
        JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        assertTrue(parsed.isJsonObject(), name + ".json is not a JSON object");
        return parsed.getAsJsonObject();
    }

    /**
     * The pose {@code name} resolves to in each of the four hand slots, inheritance included.
     *
     * <p>This used to require a {@code display} block and fail without one, on the grounds that a model with no
     * pose of its own leaves nothing here to hold it in place. That reads the file rather than the item. A model
     * with no {@code display} key is deserialized with {@code ItemTransforms.NO_TRANSFORMS} (BlockModel.java:277)
     * and {@code getTransform} then resolves every slot against the parent (BlockModel.java:262) -- and the
     * resolution is per slot, not per block, so a file may declare two slots and inherit the other two. The pose
     * the game applies is the resolved one, and that is the only pose worth asserting against.
     *
     * <p>Which matters here because the honest fix for a weapon that was posed wrong is usually to delete the
     * bad block, not to overwrite it with a transcription of the numbers it would have inherited anyway. The
     * second produces a file that looks deliberate and renders identically to the first; assertions that cannot
     * see through inheritance are what make the transcription look like the safer of the two.
     */
    private static Map<String, Pose> poses(String name) throws IOException {
        JsonObject json = model(name);
        JsonObject display = json.has("display") ? json.getAsJsonObject("display") : new JsonObject();
        Map<String, Pose> inherited = null;

        Map<String, Pose> found = new LinkedHashMap<>();
        for (String slot : HAND_SLOTS) {
            if (!display.has(slot)) {
                if (inherited == null) {
                    inherited = parentPoses(name, json);
                }
                found.put(slot, inherited.get(slot));
                continue;
            }
            JsonObject entry = display.getAsJsonObject(slot);
            found.put(slot, new Pose(
                    at(entry, "rotation", 0, name, slot),
                    at(entry, "rotation", 1, name, slot),
                    at(entry, "rotation", 2, name, slot),
                    at(entry, "translation", 0, name, slot),
                    at(entry, "translation", 1, name, slot),
                    at(entry, "translation", 2, name, slot),
                    at(entry, "scale", 0, name, slot)));

            for (int axis = 1; axis < 3; axis++) {
                assertEquals(at(entry, "scale", 0, name, slot), at(entry, "scale", axis, name, slot), 0f,
                        name + " " + slot + ": a non-uniform scale distorts the pixel art, which is out of scope");
            }
        }
        return found;
    }

    private static float at(JsonObject entry, String key, int index, String name, String slot) {
        assertTrue(entry.has(key), name + " " + slot + " has no " + key);
        JsonArray array = entry.getAsJsonArray(key);
        assertEquals(3, array.size(), name + " " + slot + " " + key + " is not a 3-vector");
        return array.get(index).getAsFloat();
    }

    private static String source(String relative) throws IOException {
        Path path = Path.of("src", "main", "java", "com", "ember", "duality").resolve(relative);
        assertTrue(Files.isRegularFile(path), "No such file: " + path.toAbsolutePath());
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // ----------------------------------------------------------------------------------------------------
    // The grip
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The grip")
    class Grip {

        @Test
        @DisplayName("(1) every weapon is handheld, not a flat sprite")
        void weaponsAreHandheld() throws IOException {
            for (String weapon : WEAPONS) {
                assertEquals("item/handheld", model(weapon).get("parent").getAsString(),
                        weapon + ": item/generated lays the sprite flat and centred in the fist. A blade needs "
                                + "handheld's diagonal, which is the whole difference between holding a sword "
                                + "and holding a painting of one");
            }
            for (String variant : VARIANTS) {
                assertEquals("item/handheld", model(variant).get("parent").getAsString(),
                        variant + ": a state variant that changes parent changes pose mid-fight");
            }
        }

        @Test
        @DisplayName("(2) every weapon is posed exactly as vanilla poses a sword")
        void weaponsMatchVanillaHandheld() throws IOException {
            for (String weapon : WEAPONS) {
                Map<String, Pose> declared = poses(weapon);
                for (String slot : HAND_SLOTS) {
                    assertEquals(VANILLA_HANDHELD.get(slot), declared.get(slot),
                            weapon + " " + slot + " deviates from item/handheld. The bespoke offsets that were "
                                    + "here are what lifted the blade off the fist; the art measures to within a "
                                    + "quarter pixel of diamond_sword, so there is nothing for them to correct");
                }
            }
        }

        @Test
        @DisplayName("(3) a state variant poses identically to the weapon it replaces")
        void variantsDoNotJump() throws IOException {
            assertEquals(poses("stormchain"), poses("stormchain_overload"),
                    "Stormchain swaps model the instant its charge fills. A pose difference between the two is "
                            + "a visible jolt in the hand at the moment the player is watching the weapon most");
            assertEquals(poses("thunderheart"), poses("thunderheart_armed"),
                    "Same for Thunderheart's energized swap");
        }

        @Test
        @DisplayName("(4) nothing is pushed more than half a block from the hand, in either hand")
        void nothingFloatsAwayFromTheHand() throws IOException {
            // Half a block is the bound for something held in the fist. It is the wrong bound for a shield,
            // and the reference says so plainly: item/shield puts its plate at [-10, 2, -10], six-tenths of a
            // block out and six-tenths back, and item/shield_blocking reaches further still. None of that is
            // drift. A shield is carried on the arm rather than in the hand, and the half turn that fronts it
            // at the camera flips the centering shift, so a large negative depth is what holds the plate at
            // the end of the arm instead of against the lens. The Aegis pair is therefore measured against
            // vanilla's own reach in the same slot rather than against a sword's.
            //
            // An earlier revision skipped the blocking model outright, with a note reasoning that its
            // first-person Y was the raise itself. The note was right about the Y and wrong to conclude that
            // the slot could not be checked at all -- the bound just belongs to a different item.
            for (String name : allHeld()) {
                Map<String, Pose> reference = name.equals(AEGIS) ? VANILLA_SHIELD
                        : name.equals(AEGIS_BLOCKING) ? VANILLA_SHIELD_BLOCKING
                        : null;
                Map<String, Pose> declared = poses(name);
                for (String slot : HAND_SLOTS) {
                    boolean left = slot.endsWith("_lefthand");
                    Pose rendered = declared.get(slot).rendered(left);
                    if (reference == null) {
                        assertTrue(rendered.maxTranslation() <= HALF_BLOCK,
                                name + " " + slot + " renders at " + rendered + ". Translation is in sixteenths "
                                        + "of a block, and anything past half a block reads as an item floating "
                                        + "beside the player rather than held by them");
                        continue;
                    }
                    Pose vanilla = reference.get(slot).rendered(left);
                    assertTrue(rendered.maxTranslation() <= vanilla.maxTranslation() + SHIELD_SLACK,
                            name + " " + slot + " renders at " + rendered + ", reaching further than the "
                                    + "vanilla shield slot it answers (" + vanilla + "). A shield is allowed "
                                    + "past the half block a sword is held within, but not past the reference");
                }
            }
        }

        @Test
        @DisplayName("(5) every model's texture is its own, and exists")
        void texturesResolve() throws IOException {
            for (String name : allHeld()) {
                JsonObject json = model(name);
                assertTrue(json.has("textures"), name + ".json declares no textures");
                String layer0 = json.getAsJsonObject("textures").get("layer0").getAsString();
                assertTrue(layer0.startsWith("duality:item/"),
                        name + " layer0 is " + layer0 + ", which points outside the mod's own namespace");

                String sprite = layer0.substring("duality:item/".length());
                assertTrue(Files.isRegularFile(TEXTURES.resolve(sprite + ".png")),
                        name + " references texture " + layer0 + ", and there is no "
                                + TEXTURES.resolve(sprite + ".png"));
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The other hand
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The other hand")
    class OffHand {

        @Test
        @DisplayName("(6) the left hand renders as the mirror of the right, for every model and both persons")
        void leftHandMirrorsRight() throws IOException {
            for (String name : allHeld()) {
                // The Aegis pair answers to (17) instead. What is asserted below is the sword convention -- both
                // hands rendering one absolute pose -- and a shield is the one held item that has to mirror
                // rather than agree. Asking for it here is what kept the cancelling negation in the plate.
                if (name.equals(AEGIS) || name.equals(AEGIS_BLOCKING)) {
                    continue;
                }
                Map<String, Pose> declared = poses(name);
                for (String person : List.of("firstperson", "thirdperson")) {
                    Pose right = declared.get(person + "_righthand").rendered(false);
                    Pose left = declared.get(person + "_lefthand").rendered(true);

                    assertEquals(right.mirrored(), left,
                            name + " " + person + ": the left hand does not render as the right hand's mirror. "
                                    + "Right renders " + right + ", left renders " + left + ", and the mirror of "
                                    + "right would be " + right.mirrored() + ". ItemTransform.apply negates "
                                    + "translation.x, rotation.y and rotation.z for the left hand, so a lefthand "
                                    + "block that is not already pre-negated comes out backwards");
                }
            }
        }

        @Test
        @DisplayName("(7) the lefthand blocks are declared, not inherited by accident")
        void lefthandBlocksArePresent() throws IOException {
            // The hazard is real and it is narrower than it looks: ItemTransforms.Deserializer copies the
            // righthand transform into an absent lefthand slot (ItemTransforms.java, deserialize), and it does
            // that copy without the pre-negation a handwritten lefthand block would carry. Half-declaring a
            // display block therefore poses the off hand wrong.
            //
            // But the copy only happens once there is a display block to deserialize. With no display key at
            // all the model gets NO_TRANSFORMS and every slot resolves against the parent instead
            // (BlockModel.java:262), which for these blades is item/handheld -- and handheld declares both
            // lefthand slots itself, correctly pre-negated. So a fully inheriting model is not exposed to this,
            // and demanding a display block from one would be demanding the transcription that (2) exists to
            // make unnecessary. What is dangerous is declaring some slots and not others.
            for (String name : allHeld()) {
                JsonObject model = model(name);
                if (!model.has("display")) {
                    continue;
                }
                JsonObject display = model.getAsJsonObject("display");
                for (String slot : List.of("firstperson_lefthand", "thirdperson_lefthand")) {
                    assertTrue(display.has(slot),
                            name + " opens a display block and leaves " + slot + " out of it, which hands that "
                                    + "slot to ItemTransforms.Deserializer. It copies the righthand block "
                                    + "verbatim -- without the negation, so the item comes out pointing the "
                                    + "wrong way in that hand. Inheriting the whole block is safe; inheriting "
                                    + "half of it is not");
                }
            }
        }

        @Test
        @DisplayName("(17) the Aegis faces away from whichever arm carries it, rather than agreeing with itself")
        void aegisMirrorsRatherThanAgrees() throws IOException {
            // The shield convention, and the exact inverse of (6). item/shield declares one rotation for both
            // slots and lets apply negate it for the left hand; that negation is the mirror, and the mirror is
            // what points the face outward on either arm. Pre-negating in the JSON cancels it, and then both
            // hands present the same absolute face -- which for the off hand means facing the owner's chest.
            for (String name : List.of(AEGIS, AEGIS_BLOCKING)) {
                Map<String, Pose> declared = poses(name);
                for (String person : List.of("firstperson", "thirdperson")) {
                    Pose right = declared.get(person + "_righthand");
                    Pose left = declared.get(person + "_lefthand");

                    assertEquals(right.rotY(), left.rotY(), 0f,
                            name + " " + person + " declares rotation.y of " + right.rotY() + " for the right "
                                    + "hand and " + left.rotY() + " for the left. item/shield declares one value "
                                    + "for both on purpose: apply negates it for the left hand, and that is the "
                                    + "mirror. Writing the negation out here cancels the mirror instead");
                    assertEquals(right.rotZ(), left.rotZ(), 0f,
                            name + " " + person + " rolls the plate " + right.rotZ() + " degrees in the right "
                                    + "hand and " + left.rotZ() + " in the left, so the two guards lean opposite "
                                    + "ways rather than mirroring");

                    Pose renderedRight = right.rendered(false);
                    Pose renderedLeft = left.rendered(true);
                    assertEquals(-renderedRight.rotY(), renderedLeft.rotY(), 0f,
                            name + " " + person + " renders rotation.y of " + renderedRight.rotY() + " in the "
                                    + "right hand and " + renderedLeft.rotY() + " in the left. Those are the two "
                                    + "hands of a shield, so they are equal and opposite, not equal");
                }
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The shield
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The Aegis")
    class Aegis {

        @Test
        @DisplayName("(8) the idle model is named for the item and built on the flat-sprite pose")
        void idleModelIsWiredToTheItem() throws IOException {
            assertTrue(source("registry/ModItems.java").contains("ITEMS.register(\"" + AEGIS + "\""),
                    "The model file is chosen by registry id, so the id and the filename have to agree");
            assertEquals("item/generated", model(AEGIS).get("parent").getAsString(),
                    "The Aegis art is a flat plate sprite, not a blade");
        }

        @Test
        @DisplayName("(9) the plate is turned to front the player in third person, not left edge-on")
        void plateFrontsThePlayer() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            for (String slot : List.of("thirdperson_righthand", "thirdperson_lefthand")) {
                Pose rendered = idle.get(slot).rendered(slot.endsWith("_lefthand"));
                assertEquals(90f, Math.abs(rendered.rotY()), 0f,
                        AEGIS + " " + slot + " renders at " + rendered + ". A generated sprite's faces point "
                                + "along Z, so without the quarter turn the plate lies along the arm and an "
                                + "onlooker in front of the player sees a one-pixel line. item/shield declares "
                                + "[0, 90, 0] in this slot for exactly this reason");
                assertEquals(0f, rendered.rotX(), 0f,
                        AEGIS + " " + slot + " tilts the plate while it is merely carried. The tilt into guard "
                                + "belongs to the blocking model, and it is the difference between the two poses "
                                + "that tells an onlooker a player is blocking");
            }

            // The same argument in the person where the plate is most of the screen, and where it went unmade
            // for longer: a quarter turn presents the face to an onlooker standing in front of the player, but
            // the first-person camera is not standing in front of the player. It needs the half turn vanilla
            // gives it, and the yaw that was here instead -- item/generated's -90 -- is ninety degrees from it.
            for (String slot : List.of("firstperson_righthand", "firstperson_lefthand")) {
                Pose rendered = idle.get(slot).rendered(slot.endsWith("_lefthand"));
                assertEquals(180f, Math.abs(rendered.rotY()), 0f,
                        AEGIS + " " + slot + " renders at " + rendered + ". item/shield fronts the plate at the "
                                + "camera with a half turn about Y, putting the face normal on -Z. A quarter "
                                + "turn leaves it on -X, which is the sprite's own edge across the whole view");
            }
        }

        @Test
        @DisplayName("(10) the idle plate is carried square, and no further from the hand than a flat item")
        void idleIsCarriedSquare() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);

            for (String slot : HAND_SLOTS) {
                Pose rendered = idle.get(slot).rendered(slot.endsWith("_lefthand"));
                float roll = slot.startsWith("firstperson") ? VANILLA_SHIELD_IDLE_ROLL : 0f;
                assertEquals(roll, Math.abs(rendered.rotZ()), 0f,
                        AEGIS + " " + slot + " rolls the plate to " + rendered.rotZ() + " degrees against "
                                + "item/shield's " + roll + " in that slot. Vanilla rolls flat items by 25 so a "
                                + "card does not look pasted to the screen, and a shield by 5 -- enough to read "
                                + "as held rather than mounted, and not enough to read as a guard already "
                                + "dropped. It is also the reference the guard's roll is measured against: idle "
                                + "leans one way, blocking the other, and (18) is that ten degrees");
            }

            // Position, not size: a shield is allowed to read larger than a carrot, so scale is free. Where it
            // sits is not, and the yardstick is item/shield.
            //
            // This used to measure against item/generated instead, reasoning that a generated sprite belongs
            // where generated puts it unless something about the item argues otherwise, and that only the
            // facing was a shield's. The facing is the thing that argues otherwise. generated leaves the sprite
            // edge-on and one sixteenth in front of the fist; fronting it at the camera takes a half turn, and
            // a half turn negates the X and Z of the centering shift ItemRenderer applies after the display
            // transform. So the same +1.5 depth that reads as held in generated's pose reads as pressed
            // against the lens in a shield's. Vanilla answers with -10, and the two numbers are not near each
            // other because they are not answering the same question.
            //
            // Sideways and depth therefore track vanilla closely. Height does not, and cannot: vanilla's plate
            // is 0.75 by 1.375 blocks and ours is square, so placing both by their centres would leave ours as
            // a sliver at the bottom of the screen where vanilla shows a wall. Ours rides higher by design, so
            // that the top edge -- the part of a shield a player in first person actually sees -- lands where
            // vanilla's does.
            Pose firstperson = idle.get("firstperson_righthand");
            Pose shieldFirst = VANILLA_SHIELD.get("firstperson_righthand");
            // Sideways placement is measured against the middle of the view, not against vanilla's number.
            //
            // The rule here used to be |x - shieldFirst.x()| <= 2, reasoning that X is the one first-person
            // component that transfers from vanilla whole because the fist is in the same place either way.
            // The fist is; the plate is not. Vanilla's -10 is most of the way to cancelling the arm's own
            // +8.96 precisely because its mesh starts half a block off on X and the half turn that fronts the
            // plate at the camera swings that offset onto the axis the translation is correcting. Read as an
            // absolute placement it means nothing for a mesh that starts centred -- and enforcing it is what
            // held -9.27 in this slot, a third of a sixteenth from cancelling the arm outright, which put a
            // plate eighteen sixteenths wide across the crosshair. That is the defect this line exists to
            // catch, so it is stated as the defect rather than as agreement with a number.
            float centre = ARM_OFFSET + firstperson.x();
            assertTrue(centre > 0f,
                    AEGIS + " first-person idle authors X as " + firstperson.x() + ", which against the right "
                            + "arm's own " + ARM_OFFSET + " leaves the plate centre at " + centre + ". A held "
                            + "shield sits on the side of the hand holding it, and past the middle of the view "
                            + "it is on the other arm's");
            assertTrue(centre >= 8f * firstperson.scale() * 0.5f,
                    AEGIS + " first-person idle leaves the plate centre " + centre + " from the middle of the "
                            + "view, inside half its own half-width (" + (8f * firstperson.scale()) + "). A "
                            + "plate that near the centre is a plate across the crosshair, whichever side of "
                            + "it the centre falls on");

            // Depth is the component that does not transfer, and it took a screenshot to establish it.
            //
            // The rule here was |z - vanilla.z| <= 2, on the same reasoning as X: a shield that does not hold
            // vanilla's distance is either floating off the arm or pressed against the camera. What that missed
            // is that distance is only half of apparent size. The other half is how much of the plate there is
            // to see, and the two plates are not the same shape -- 0.75 by 1.375 blocks for vanilla against
            // 0.8125 by 0.9375 for ours, square where vanilla is tall. Sat at vanilla's depth the Aegis matched
            // vanilla's width and covered barely half its height, and it read in-game as hanging further away
            // than a shield does. Which it was not; it was the same distance and simply smaller.
            //
            // So a square plate has to sit nearer than a tall one to read as equally near. Nearer than vanilla
            // is now the assertion, rather than level with it, and the bound is what keeps the correction from
            // running away: half a block closer at the outside, and never near enough to cross into the lens.
            assertTrue(firstperson.z() > shieldFirst.z(),
                    AEGIS + " carries at depth " + firstperson.z() + ", at or beyond item/shield's "
                            + shieldFirst.z() + ". Our plate is two thirds vanilla's height, so matching its "
                            + "depth means losing to it on screen -- this one has to come closer to read level");
            assertTrue(firstperson.z() - shieldFirst.z() <= HALF_BLOCK,
                    AEGIS + " carries " + (firstperson.z() - shieldFirst.z()) + " sixteenths nearer the eye "
                            + "than item/shield. Past half a block the plate stops reading as held at arm's "
                            + "length and starts reading as pressed to the face");
            assertTrue(firstperson.z() <= -3f,
                    AEGIS + " carries at depth " + firstperson.z() + ". The half turn that fronts the plate at "
                            + "the camera negates the Z of the centering shift, which is worth half the scale "
                            + "in +Z on its own, so a depth this near zero puts the plate through the lens");
            // Height went the other way, and a side-by-side capture is what settled it. The rule here was
            // that the Aegis rides at or above item/shield, on the reasoning that a square plate has to sit
            // higher than a tall one to leave its top edge in the same place. Both halves of that were wrong.
            //
            // item/shield is not a sprite. It is drawn by ShieldModel through the built-in entity renderer,
            // and its plate hangs downward off the transform origin. item/generated centres its quad on that
            // origin instead. So the same translation Y does not put the two plates in the same place: with a
            // vanilla shield in the off hand the grey rim starts about two thirds of the way down the view and
            // the rest runs off the bottom-left corner, while the Aegis at translation Y 4.43 floated with its
            // top edge near the top of the frame and open sky all the way around it. Being cropped by the
            // corner is a large part of what makes a first-person shield read as held rather than hovering.
            //
            // So the Aegis has to ride at or BELOW item/shield to land where a shield lands, and the bound is
            // what stops it dropping out of frame entirely.
            assertTrue(firstperson.y() <= shieldFirst.y() && firstperson.y() >= shieldFirst.y() - HALF_BLOCK,
                    AEGIS + " first-person idle sits at height " + firstperson.y() + " against item/shield's "
                            + shieldFirst.y() + ". item/shield hangs its plate off the transform origin and "
                            + "item/generated centres a quad on it, so equal height puts ours a long way above "
                            + "the vanilla plate -- it has to sit lower to reach the same corner, though not "
                            + "more than half a block lower or it leaves the view");

            Pose thirdperson = idle.get("thirdperson_righthand");
            Pose shieldThird = VANILLA_SHIELD.get("thirdperson_righthand");
            // Third person has no camera to press the plate against, so here vanilla's placement really does
            // transfer -- but the placement is not the number. This rule used to compare the two translations
            // component by component within two sixteenths, and it passed on [9.36, 5.36, -3.36], which is
            // item/shield's own triple nudged by 0.64. It rendered as a shield hanging a block out from the
            // body with daylight between it and the arm, which is what four fifths of a block of mesh offset
            // looks like when it is left in.
            Pose reference = asCentredSprite(shieldThird, false);
            assertTrue(Math.abs(thirdperson.x() - reference.x()) <= SHIELD_SLACK
                            && Math.abs(thirdperson.y() - reference.y()) <= SHIELD_SLACK
                            && Math.abs(thirdperson.z() - reference.z()) <= SHIELD_SLACK,
                    AEGIS + " third-person idle is " + thirdperson + ". item/shield's " + shieldThird
                            + " places a mesh whose centre starts at " + Arrays.toString(VANILLA_PLATE_CENTRE)
                            + " blocks; solved for a sprite centred on the origin the same placement is "
                            + reference + ". Copying vanilla's triple across instead hangs the plate that "
                            + "offset away from the arm");

            assertEquals(thirdperson, idle.get("thirdperson_lefthand"),
                    AEGIS + " authors its two third-person hands differently. item/shield has to -- its plate "
                            + "is off-centre, so the negation apply performs on X throws the two hands apart, "
                            + "and the whole block between its 12 and its -4 is what puts them back. A sprite "
                            + "centred on the origin has nothing to put back, and one triple mirrors exactly");
        }

        @Test
        @DisplayName("(11) the idle model routes the blocking predicate at the blocking model")
        void blockingOverrideIsPresent() throws IOException {
            JsonObject idle = model(AEGIS);
            assertTrue(idle.has("overrides"), AEGIS + ".json has no overrides, so blocking can never change it");

            JsonArray overrides = idle.getAsJsonArray("overrides");
            JsonObject blocking = null;
            for (JsonElement element : overrides) {
                JsonObject override = element.getAsJsonObject();
                if (override.getAsJsonObject("predicate").has("blocking")) {
                    blocking = override;
                }
            }
            assertNotNull(blocking, AEGIS + ".json has overrides but none of them keys on blocking");
            assertEquals(1, blocking.getAsJsonObject("predicate").get("blocking").getAsInt());
            assertEquals("duality:item/" + AEGIS_BLOCKING, blocking.get("model").getAsString());
            assertTrue(Files.isRegularFile(MODELS.resolve(AEGIS_BLOCKING + ".json")),
                    "The override points at a model file that does not exist");
        }

        @Test
        @DisplayName("(12) the blocking predicate is registered for this item, or the override is unreachable")
        void blockingPredicateIsRegistered() throws IOException {
            String profiles = source("client/DefaultProfiles.java");

            assertTrue(profiles.contains("ItemProperties.register(ModItems.VOIDFORGED_AEGIS.get(), "
                            + "new ResourceLocation(\"blocking\")"),
                    "ItemProperties' own static initialiser registers the blocking predicate for Items.SHIELD "
                            + "alone. Without this line the override in voidforged_aegis.json is dead JSON: the "
                            + "guard holds for its full duration and the plate never leaves its idle pose");
            assertTrue(profiles.contains("entity.isUsingItem() && entity.getUseItem() == stack"),
                    "The predicate has to answer from the live use state. Read from the stack it would latch, "
                            + "and the raised plate would outlast the block");
        }

        @Test
        @DisplayName("(13) blocking is still a real vanilla block, mechanically")
        void blockingIsStillUseAnimBlock() throws IOException {
            String item = source("item/VoidforgedAegisItem.java");
            assertTrue(item.contains("return UseAnim.BLOCK;"),
                    "UseAnim.BLOCK is what makes this a continuous vanilla-style guard rather than an item "
                            + "being held up. Changing it would be a mechanics change dressed as a model fix");
            assertTrue(item.contains("getUseDuration"), "and it needs a duration for the guard to be held");
        }

        @Test
        @DisplayName("(14) the blocking model inherits the idle model and its texture")
        void blockingBuildsOnIdle() throws IOException {
            JsonObject blocking = model(AEGIS_BLOCKING);
            assertEquals("duality:item/" + AEGIS, blocking.get("parent").getAsString(),
                    "Parenting the idle model is what keeps the two in step: everything the blocking model does "
                            + "not restate is inherited rather than diverging quietly");
            assertEquals("duality:item/" + AEGIS,
                    blocking.getAsJsonObject("textures").get("layer0").getAsString(),
                    "and blocking must show the same plate -- a different texture would be a different shield");
        }

        @Test
        @DisplayName("(15) raising the guard is a small movement, in the same direction in both hands")
        void raisingTheGuardIsSmallAndSymmetric() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            Map<String, Pose> blocking = poses(AEGIS_BLOCKING);

            for (String person : List.of("firstperson", "thirdperson")) {
                Pose idleRight = idle.get(person + "_righthand").rendered(false);
                Pose blockRight = blocking.get(person + "_righthand").rendered(false);
                Pose idleLeft = idle.get(person + "_lefthand").rendered(true);
                Pose blockLeft = blocking.get(person + "_lefthand").rendered(true);

                float dxRight = blockRight.x() - idleRight.x();
                float dyRight = blockRight.y() - idleRight.y();
                float dzRight = blockRight.z() - idleRight.z();
                float dxLeft = blockLeft.x() - idleLeft.x();
                float dyLeft = blockLeft.y() - idleLeft.y();
                float dzLeft = blockLeft.z() - idleLeft.z();

                // Vanilla's raw delta is not vanilla's movement. Its translation places a plate whose mesh
                // starts four fifths of a block off the origin, and the pose rotates that offset -- so when the
                // pose changes between carrying and guarding, the offset swings too, and part of the raw delta
                // is the mesh moving rather than the plate. Third person is where it shows plainly:
                // item/shield's declared depth moves 2 between its two models while its plate centre moves
                // 4.41. Restating both models as the placement a centred sprite needs strips the mesh back out
                // and leaves the movement, which is the thing worth comparing.
                Pose vanillaIdleRight = asCentredSprite(VANILLA_SHIELD.get(person + "_righthand"), false);
                Pose vanillaBlockRight = asCentredSprite(VANILLA_SHIELD_BLOCKING.get(person + "_righthand"), false);
                Pose vanillaIdleLeft = asCentredSprite(VANILLA_SHIELD.get(person + "_lefthand"), true);
                Pose vanillaBlockLeft = asCentredSprite(VANILLA_SHIELD_BLOCKING.get(person + "_lefthand"), true);

                // The raise must be vanilla's raise, hand for hand.
                //
                // The rule that used to be here was stricter and wrong: that the two hands raise by mirrored
                // amounts, X flipped and Y and Z equal. item/shield does not keep it. Its idle Y is 2 in the
                // right hand and 0 in the left, and its guard Y is 5 in both, so vanilla's plate rises 3 in one
                // hand and 5 in the other. That is not sloppiness on vanilla's part. rotation.z is negated for
                // the left hand, so the roll leans the other way, so the centering shift the renderer applies
                // after the display transform lands somewhere slightly different -- and vanilla answers it per
                // hand, which is the only way to put both hands in the same place on screen. Asserting the
                // declared numbers are symmetric asserts that the screen result is not.
                //
                // What is invariant is the delta against the reference, so that is what this measures. It still
                // catches the bug the old rule was written for: a hand raising the wrong way, or by the wrong
                // amount, moves away from vanilla's delta rather than toward it.
                assertEquals(vanillaBlockRight.x() - vanillaIdleRight.x(), dxRight, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the right hand moves the plate " + dxRight + " sideways into "
                                + "guard, where item/shield moves it "
                                + (vanillaBlockRight.x() - vanillaIdleRight.x()));
                assertEquals(vanillaBlockRight.y() - vanillaIdleRight.y(), dyRight, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the right hand raises the plate " + dyRight + ", where "
                                + "item/shield raises it " + (vanillaBlockRight.y() - vanillaIdleRight.y()));
                assertEquals(vanillaBlockRight.z() - vanillaIdleRight.z(), dzRight, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the right hand moves the plate " + dzRight + " in depth, "
                                + "where item/shield moves it "
                                + (vanillaBlockRight.z() - vanillaIdleRight.z()));
                assertEquals(vanillaBlockLeft.x() - vanillaIdleLeft.x(), dxLeft, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the left hand moves the plate " + dxLeft + " sideways into "
                                + "guard, where item/shield moves it "
                                + (vanillaBlockLeft.x() - vanillaIdleLeft.x()) + ". Both hands are measured "
                                + "against the reference separately because vanilla itself does not treat them "
                                + "as mirrors once the roll flips");
                assertEquals(vanillaBlockLeft.y() - vanillaIdleLeft.y(), dyLeft, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the left hand raises the plate " + dyLeft + ", where "
                                + "item/shield raises it " + (vanillaBlockLeft.y() - vanillaIdleLeft.y()));
                assertEquals(vanillaBlockLeft.z() - vanillaIdleLeft.z(), dzLeft, GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the left hand moves the plate " + dzLeft + " in depth, where "
                                + "item/shield moves it " + (vanillaBlockLeft.z() - vanillaIdleLeft.z()));

                float travel = length(dxRight, dyRight, dzRight);
                float vanillaTravel = length(vanillaBlockRight.x() - vanillaIdleRight.x(),
                        vanillaBlockRight.y() - vanillaIdleRight.y(),
                        vanillaBlockRight.z() - vanillaIdleRight.z());
                // Travel is a movement, so it answers to the movement tolerance rather than the placement one.
                // SHIELD_SLACK bounds how far a slot may sit from the vanilla slot it answers, which is a
                // question about one pose; this is the distance between two poses, and it accumulates whatever
                // each of them is allowed individually.
                assertTrue(travel <= vanillaTravel + GUARD_DELTA_SLACK,
                        AEGIS + " " + person + ": the guard travels " + travel / 16f + " blocks from idle "
                                + "against the shield's " + vanillaTravel / 16f + ". Further than the reference "
                                + "reads as the plate leaving the arm rather than turning on it");
                if (person.equals("firstperson")) {
                    assertTrue(dyRight > 0f,
                            AEGIS + " firstperson: the guard has to come up into the view, and Y moved by "
                                    + dyRight + ". This is the whole visible difference between guarding and "
                                    + "carrying when the arm itself is off screen");
                    assertTrue(dxRight < 0f,
                            AEGIS + " firstperson: the guard has to come in toward the middle of the view, or it "
                                    + "protects the edge of the screen. X moved by " + dxRight);
                    // The guard settles slightly further from the eye, not nearer. Vanilla steps its depth
                    // from -10 to -11 for the same reason a raised plate needs the room: it grows on screen
                    // as it comes up, and a sixteenth of a block back is what keeps the growth in front of
                    // the camera instead of through it. This line used to demand depth not change at all,
                    // which is a rule vanilla breaks by exactly that sixteenth.
                    assertTrue(dzRight < 0f && dzRight >= -2f,
                            AEGIS + " firstperson: the guard changed depth by " + dzRight + ". item/shield "
                                    + "steps back by one sixteenth when it raises; forward is a plate coming "
                                    + "at the lens, and much further back is a plate leaving the arm");
                } else {
                    // ArmPose.BLOCK raises the arm, and the model still repositions the plate on the arm.
                    //
                    // The rule here used to be that it must not: that the arm pose supplies the whole raise
                    // and any translation on top of it puts the shield inside its owner's chest. item/shield
                    // says otherwise. It carries the plate at [10, 6, -4] and guards at [3.51, 11, -2], which
                    // is most of a block inward, a third of a block up, and an eighth forward -- because the
                    // plate has to swing off the outside of the forearm and across the body to end up between
                    // its owner and whatever is hitting them. The 45-degree tilt in (9) turns it; this moves
                    // it. Both are needed, and the per-hand delta checks above are what hold the movement to
                    // vanilla's.
                    // Direction is taken from the reference rather than asserted outright, because the obvious
                    // reading of vanilla's numbers is the wrong way round on X. item/shield goes from 10 to
                    // 3.51, which looks like the plate coming inward across the body, and this line used to say
                    // so. Almost all of that 6.49 is the 45-degree turn swinging vanilla's off-centre mesh, not
                    // the plate: solve both poses for a centred sprite and the plate centre moves 1.07
                    // *outward*. What actually puts the plate between its owner and the attacker is Z, where it
                    // travels 4.41 forward -- the tilt in (9) turns it and that depth brings it round.
                    float refDx = vanillaBlockRight.x() - vanillaIdleRight.x();
                    float refDy = vanillaBlockRight.y() - vanillaIdleRight.y();
                    assertEquals(Math.signum(refDx), Math.signum(dxRight),
                            AEGIS + " thirdperson: blocking moves the plate " + dxRight + " sideways, where "
                                    + "item/shield's plate moves " + refDx + ". The guard has to travel the way "
                                    + "the reference travels; the opposite way is the plate swinging off the "
                                    + "wrong side of the forearm");
                    assertEquals(Math.signum(refDy), Math.signum(dyRight),
                            AEGIS + " thirdperson: blocking lifts the plate " + dyRight + ", where "
                                    + "item/shield's plate lifts " + refDy + " up the forearm");
                }
            }
        }

        @Test
        @DisplayName("(16) blocking is a rotation into guard, not a lunge toward the camera")
        void blockingRotatesRatherThanTranslates() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            Map<String, Pose> blocking = poses(AEGIS_BLOCKING);

            Pose idleThird = idle.get("thirdperson_righthand");
            Pose blockThird = blocking.get("thirdperson_righthand");
            assertFalse(idleThird.rotX() == blockThird.rotX() && idleThird.rotY() == blockThird.rotY(),
                    "Third-person blocking that only translates leaves the plate flat and slides it upward. "
                            + "Vanilla's own idle-to-blocking delta is a rotation of 45 degrees about both X and "
                            + "Y, and that turn is what reads as a guard");

            // The bound is vanilla's own, and it has to be vanilla's plate rather than vanilla's number.
            //
            // This read dz <= 4 before, chosen as slack around item/shield's declared depth delta of 2. But the
            // 45-degree turn into guard swings vanilla's off-centre mesh through the depth axis, so its plate
            // centre actually travels 4.41 while its declared depth travels 2. A centred sprite has to travel
            // the 4.41 to end up in the same place, and the old bound rejected exactly that -- it would have
            // held a plate at vanilla's declared depth delta, which is a plate two and a half sixteenths short
            // of the arm.
            float dz = Math.abs(blockThird.z() - idleThird.z());
            float vanillaDz = Math.abs(asCentredSprite(VANILLA_SHIELD_BLOCKING.get("thirdperson_righthand"), false).z()
                    - asCentredSprite(VANILLA_SHIELD.get("thirdperson_righthand"), false).z());
            assertTrue(dz <= vanillaDz + SHIELD_SLACK,
                    "Third-person blocking pushes the plate " + dz / 16f + " blocks toward the camera, where "
                            + "item/shield's plate travels " + vanillaDz / 16f + ". The report was that it "
                            + "looked translated several blocks forward, and this is the number that produces "
                            + "that");
        }

        @Test
        @DisplayName("(18) raising the guard turns the plate in first person, not only in third")
        void blockingRotatesInFirstPersonToo() throws IOException {
            // (16) makes this argument for third person and stops there, which is how the first-person half of
            // it stayed broken: the blocking model's firstperson rotation was byte-identical to idle's, so the
            // one thing the player actually sees when they raise a shield -- the plate turning -- did not
            // happen. What was left was a translation, and (15) caps that at a few pixels on purpose.
            Map<String, Pose> idle = poses(AEGIS);
            Map<String, Pose> blocking = poses(AEGIS_BLOCKING);

            for (String slot : List.of("firstperson_righthand", "firstperson_lefthand")) {
                boolean left = slot.endsWith("_lefthand");
                Pose idlePose = idle.get(slot).rendered(left);
                Pose blockPose = blocking.get(slot).rendered(left);

                assertNotEquals(idlePose.rotZ(), blockPose.rotZ(),
                        AEGIS + " " + slot + " and " + AEGIS_BLOCKING + " " + slot + " both roll the plate to "
                                + idlePose.rotZ() + " degrees, so raising the guard cannot turn it. Whatever "
                                + "translation the blocking model adds, an unturned plate reads as the same "
                                + "plate slid across the screen");

                float roll = left ? -VANILLA_SHIELD_IDLE_ROLL : VANILLA_SHIELD_IDLE_ROLL;
                float guard = left ? -VANILLA_SHIELD_GUARD_ROLL : VANILLA_SHIELD_GUARD_ROLL;
                assertEquals(roll, idlePose.rotZ(), 0f,
                        AEGIS + " " + slot + " leans the carried plate " + idlePose.rotZ() + " degrees against "
                                + "item/shield's " + roll);
                assertEquals(guard, blockPose.rotZ(), 0f,
                        AEGIS_BLOCKING + " " + slot + " leans the raised plate " + blockPose.rotZ() + " degrees "
                                + "against item/shield_blocking's " + guard + ". The sign is the point: the "
                                + "guard has to lean back the other way from the carry, or the ten degrees "
                                + "between them collapses");

                assertEquals(180f, Math.abs(blockPose.rotY()), 0f,
                        AEGIS_BLOCKING + " " + slot + " renders at " + blockPose + ". Turning into guard must "
                                + "not give up fronting the camera, which is the whole reason (9) asks idle for "
                                + "the half turn");
            }
        }
    }
}
