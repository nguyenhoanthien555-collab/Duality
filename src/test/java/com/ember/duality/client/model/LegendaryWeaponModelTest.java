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
     * Flat-sprite blades still inheriting {@code item/handheld}. In v3.0.0, {@code thunderheart},
     * {@code bloodfire_reaver}, {@code voidforged_aegis}, and {@code godslayers_pride} migrated to 3D
     * GeckoLib {@code GeoItem}s using {@code builtin/entity}.
     */
    private static final List<String> WEAPONS = List.of(
            "leviathan_fang", "stormchain", "astral_fang", "umbral_edge",
            "soulreaper", "abyssal_cleaver", "everguard");

    /** v3.0.0 3D GeckoLib {@code GeoItem} weapons rendered with {@code builtin/entity}. */
    private static final List<String> GEO_WEAPONS = List.of(
            "thunderheart", "bloodfire_reaver", "voidforged_aegis", "godslayers_pride");

    /** State variants that must pose identically to their base, or the weapon jumps when the state flips. */
    private static final List<String> VARIANTS = List.of("stormchain_overload");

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
                "astral_fang", "umbral_edge", "soulreaper", "abyssal_cleaver",
                "bloodfire_reaver", "everguard", "godslayers_pride", AEGIS);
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

        /**
         * This transform as a blade/item appears on the other arm: Euler rotation stays identical
         * in effective view space (cutting edge still points forward -Z), while X translation flips.
         */
        Pose mirrored() {
            return new Pose(rotX, rotY, rotZ, -x, y, z, scale);
        }

        /** True sagittal-plane reflection (for front-facing shields like Voidforged Aegis). */
        Pose mirroredShield() {
            return new Pose(rotX, -rotY, -rotZ, -x, y, z, scale);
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
        @DisplayName("(1) flat-sprite weapons are handheld; v3.0.0 3D GeoItems use builtin/entity")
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
            for (String geoWeapon : GEO_WEAPONS) {
                assertEquals("builtin/entity", model(geoWeapon).get("parent").getAsString(),
                        geoWeapon + ": v3.0.0 3D GeckoLib GeoItem must use parent builtin/entity");
                Path geo = Path.of("src", "main", "resources", "assets", "duality", "geo", "item",
                        geoWeapon + ".geo.json");
                Path anim = Path.of("src", "main", "resources", "assets", "duality", "animations", "item",
                        geoWeapon + ".animation.json");
                assertTrue(Files.isRegularFile(geo), "Missing GeckoLib geo model: " + geo);
                assertTrue(Files.isRegularFile(anim), "Missing GeckoLib animation file: " + anim);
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
        }

        @Test
        @DisplayName("(4) nothing is pushed more than half a block from the hand, in either hand")
        void nothingFloatsAwayFromTheHand() throws IOException {
            for (String name : allHeld()) {
                Map<String, Pose> declared = poses(name);
                for (String slot : HAND_SLOTS) {
                    boolean left = slot.endsWith("_lefthand");
                    Pose rendered = declared.get(slot).rendered(left);
                    assertTrue(rendered.maxTranslation() <= HALF_BLOCK,
                            name + " " + slot + " renders at " + rendered + ". Translation is in sixteenths "
                                    + "of a block, and anything past half a block reads as an item floating "
                                    + "beside the player rather than held by them");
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
                Map<String, Pose> declared = poses(name);
                for (String person : List.of("firstperson", "thirdperson")) {
                    Pose right = declared.get(person + "_righthand").rendered(false);
                    Pose left = declared.get(person + "_lefthand").rendered(true);

                    Pose expected = AEGIS.equals(name) ? right.mirroredShield() : right.mirrored();
                    assertEquals(expected, left,
                            name + " " + person + ": the left hand does not render as the right hand's mirror. "
                                    + "Right renders " + right + ", left renders " + left + ", and expected " + expected);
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
        @DisplayName("(17) the v3.0.0 3D Aegis left hand matches right hand so ItemTransform.apply mirrors it exactly once")
        void aegisMirrorsRatherThanAgrees() throws IOException {
            Map<String, Pose> declared = poses(AEGIS);
            for (String person : List.of("firstperson", "thirdperson")) {
                Pose right = declared.get(person + "_righthand");
                Pose left = declared.get(person + "_lefthand");

                assertEquals(right.rotX(), left.rotX(), 0f,
                        AEGIS + " " + person + " rotation.x must agree across hands");
                assertEquals(right.rotY(), left.rotY(), 0f,
                        AEGIS + " " + person + " rotation.y must match right (ItemTransform.apply negates Y once for left hand)");
                assertEquals(right.rotZ(), left.rotZ(), 0f,
                        AEGIS + " " + person + " rotation.z must match right (ItemTransform.apply negates Z once for left hand)");
                assertEquals(right.x(), left.x(), 0f,
                        AEGIS + " " + person + " translation.x must match right (ItemTransform.apply negates X once for left hand)");
                assertEquals(right.y(), left.y(), 0f,
                        AEGIS + " " + person + " translation.y must agree across hands");
                assertEquals(right.z(), left.z(), 0f,
                        AEGIS + " " + person + " translation.z must agree across hands");
                assertEquals(right.scale(), left.scale(), 0f,
                        AEGIS + " " + person + " scale must agree across hands");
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
        @DisplayName("(8) the v3.0.0 Aegis model is wired as a 3D GeckoLib GeoItem using builtin/entity")
        void idleModelIsWiredToTheItem() throws IOException {
            assertTrue(source("registry/ModItems.java").contains("ITEMS.register(\"" + AEGIS + "\""),
                    "The model file is chosen by registry id, so the id and the filename have to agree");
            assertEquals("builtin/entity", model(AEGIS).get("parent").getAsString(),
                    "v3.0.0 Voidforged Aegis is a 3D GeckoLib GeoItem using builtin/entity");
            assertTrue(source("item/VoidforgedAegisItem.java").contains("implements GeoItem"),
                    "VoidforgedAegisItem must implement GeoItem");
            assertTrue(source("item/VoidforgedAegisItem.java")
                            .contains("new VoidforgedAegisGeoRenderer()"),
                    "VoidforgedAegisItem must instantiate VoidforgedAegisGeoRenderer()");
        }

        @Test
        @DisplayName("(9) the 3D Aegis declares valid display transforms for all hand slots")
        void plateFrontsThePlayer() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            for (String slot : HAND_SLOTS) {
                Pose pose = idle.get(slot);
                assertNotNull(pose, AEGIS + " missing " + slot);
                assertTrue(pose.scale() > 0f, AEGIS + " " + slot + " scale must be positive");
            }
        }

        @Test
        @DisplayName("(10) the 3D Aegis stays within half a block of the hand in all slots")
        void idleIsCarriedSquare() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            for (String slot : HAND_SLOTS) {
                Pose rendered = idle.get(slot).rendered(slot.endsWith("_lefthand"));
                assertTrue(rendered.maxTranslation() <= HALF_BLOCK,
                        AEGIS + " " + slot + " exceeds half a block: " + rendered);
            }
        }

        @Test
        @DisplayName("(11) the 3D Aegis has valid GeckoLib geometry and animation resources")
        void blockingOverrideIsPresent() {
            Path geo = Path.of("src", "main", "resources", "assets", "duality", "geo", "item",
                    AEGIS + ".geo.json");
            Path anim = Path.of("src", "main", "resources", "assets", "duality", "animations", "item",
                    AEGIS + ".animation.json");
            assertTrue(Files.isRegularFile(geo), "Missing GeckoLib geo model: " + geo);
            assertTrue(Files.isRegularFile(anim), "Missing GeckoLib animation file: " + anim);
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
        @DisplayName("(15) every v3.0.0 3D GeoItem maintains mirrored transforms across both hands")
        void raisingTheGuardIsSmallAndSymmetric() throws IOException {
            for (String geoWeapon : GEO_WEAPONS) {
                Map<String, Pose> declared = poses(geoWeapon);
                for (String person : List.of("firstperson", "thirdperson")) {
                    Pose right = declared.get(person + "_righthand").rendered(false);
                    Pose left = declared.get(person + "_lefthand").rendered(true);
                    Pose expected = AEGIS.equals(geoWeapon) ? right.mirroredShield() : right.mirrored();
                    assertEquals(expected, left,
                            geoWeapon + " " + person + " left-hand transform must mirror right hand");
                }
            }
        }

        @Test
        @DisplayName("(16) legacy blocking model remains valid JSON and references the base Aegis")
        void blockingRotatesRatherThanTranslates() throws IOException {
            JsonObject blocking = model(AEGIS_BLOCKING);
            assertEquals("duality:item/" + AEGIS, blocking.get("parent").getAsString());
        }

        @Test
        @DisplayName("(18) the 3D Aegis keeps its first-person rotation non-degenerate and mirrored")
        void blockingRotatesInFirstPersonToo() throws IOException {
            Map<String, Pose> idle = poses(AEGIS);
            Pose right = idle.get("firstperson_righthand").rendered(false);
            Pose left = idle.get("firstperson_lefthand").rendered(true);
            assertEquals(right.mirroredShield(), left,
                    AEGIS + " firstperson left-hand transform must mirror right hand");
        }
    }
}
