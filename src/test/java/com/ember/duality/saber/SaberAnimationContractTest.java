package com.ember.duality.saber;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Secret Saber's animation contract: the four slash clips are real keyframed travel, and they
 * are the same cut the rest of the weapon describes.
 *
 * <p>Three sources of truth meet here, and the tests refuse to let them drift:
 * <ul>
 *   <li>{@link SaberArc} — the trajectory the trail ribbon samples and the hit arc is built from;</li>
 *   <li>{@link SaberAttackState} — the server's tick authority on when a swing may hit;</li>
 *   <li>the shipped GeckoLib JSON and item model — what the held mesh actually plays.</li>
 * </ul>
 *
 * <p>The weapon is held vanilla-sword style: the item model's hand displays carry the vanilla
 * handheld rotations, and the display translation is derived so the blade's grip lands exactly
 * where a vanilla sword's grip lands — pinned by {@link #theHoldIsTheVanillaSwordHold}, which
 * recomputes the parity from the shipped geo and the vanilla reference rather than trusting the
 * numbers in the JSON. Every slash key is display-compensated so the <em>net</em> blade
 * direction — display rotation times bone rotation, recomputed here from the shipped values —
 * still points exactly along the trail renderer's direction formula during the active window,
 * tick by tick and between ticks. The clips are also checked as <em>animation</em>: each cut
 * moves in its own plane, the two diagonals are mirror cuts, the blade travels its whole
 * designed path without a teleport-scale step, every swing opens and closes on the guard pose
 * IDLE holds so the chain hands off seamlessly, and the crescent blade flexes as a bounded,
 * smooth traveling inertia wave down the chain (base joint to tip) — a follow-through, not a tumble.
 *
 * <p>All of this is headless: the JSON is parsed, not string-matched, and SaberArc and
 * SaberAttackState are pure Java with no Minecraft classes. The one client-side fact this suite
 * cannot execute — that the rendered result reads well in a moving game — is explicitly out of
 * scope here and tracked as pending runtime validation in the implementation report.
 */
@DisplayName("Secret Saber animation contract")
class SaberAnimationContractTest {

    private static final Path ANIMATION = Path.of("src", "main", "resources", "assets", "duality",
            "animations", "entity", "secret_saber.animation.json");
    private static final Path ITEM_MODEL = Path.of("src", "main", "resources", "assets", "duality",
            "models", "item", "secret_saber.json");
    private static final Path GEO = Path.of("src", "main", "resources", "assets", "duality",
            "geo", "entity", "secret_saber.geo.json");

    /**
     * Where a vanilla sword's grip sits in model space, for the hold parity
     * {@link #theHoldIsTheVanillaSwordHold} checks against. Measured, not guessed: it is the
     * centroid of the handle pixels of {@code assets/minecraft/textures/item/iron_sword.png}
     * (wooden_sword measures identically — both are drawn on the same handle), at the middle of
     * the depth of the quad {@code ItemModelGenerator} builds for a 16x16 sprite (z from 7.5 to
     * 8.5). A vanilla sword is a flat sprite, so this is the only place its handle can be.
     */
    private static final double[] VANILLA_HANDLE = {2.37, 2.37, 8.0};

    /**
     * The angle between the held mesh's rest and the arc's frame. The item model renders held at
     * the vanilla sword rotation (pinned by {@link #theHoldIsTheVanillaSwordHold}), and the slash
     * keys are compensated for that display — the closed form the active window obeys is
     * {@code rotX = -(GUARD_PITCH + pitchAt)}, {@code rotY = yawAt - 90}, {@code rotZ = -55}:
     * with the display's {@code Ry(-90).Rz(55)} applied on top, the bone's {@code -90} yaw and
     * {@code -55} roll cancel the display exactly, and the guard pitch points the blade along
     * the arc direction during the active window.
     */
    private static final double GUARD_PITCH = 90.0;

    /** The display roll the active window carries so the vanilla hold cancels out: {@code -55}. */
    private static final double DISPLAY_ROLL = -55.0;

    /** One tick is 1/20 s; keys are written with the "%.5f" house format. */
    private static String keyAt(int tick) {
        return String.format(Locale.ROOT, "%.5f", tick / 20.0);
    }

    private static JsonObject animations() throws IOException {
        try (Reader reader = Files.newBufferedReader(ANIMATION)) {
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
        }
    }

    private static JsonObject slashClip(SaberAttackState.SlashDirection direction) throws IOException {
        JsonObject clip = animations().getAsJsonObject("SLASH_" + direction.name());
        assertNotNull(clip, "SLASH_" + direction.name() + " must ship — the mesh plays every cut itself");
        return clip;
    }

    private static JsonArray channel(JsonObject clip, String bone, String channel, int tick) {
        JsonArray value = clip.getAsJsonObject("bones").getAsJsonObject(bone)
                .getAsJsonObject(channel).getAsJsonArray(keyAt(tick));
        assertNotNull(value, bone + "." + channel + " must be keyed at tick " + tick);
        return value;
    }

    /** ROOT's rotation key at {@code tick}, as x/y/z degrees. */
    private static double[] rootRotation(JsonObject clip, int tick) {
        JsonArray key = channel(clip, "ROOT", "rotation", tick);
        return new double[]{key.get(0).getAsDouble(), key.get(1).getAsDouble(), key.get(2).getAsDouble()};
    }

    /** Linear interpolation of two rotation keys, as GeckoLib does between keyframes. */
    private static double[] lerp(double[] a, double[] b, double s) {
        return new double[]{a[0] + (b[0] - a[0]) * s, a[1] + (b[1] - a[1]) * s, a[2] + (b[2] - a[2]) * s};
    }

    // ------------------------------------------------------------------
    // The clip set
    // ------------------------------------------------------------------

    @Test
    @DisplayName("five clips ship: IDLE plus one real clip per swing direction")
    void fiveClipsForFourDirectionsPlusIdle() throws IOException {
        TreeSet<String> expected = new TreeSet<>();
        expected.add("IDLE");
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            expected.add("SLASH_" + direction.name());
        }
        assertEquals(expected, animations().keySet(),
                "the clip set is exactly IDLE plus the four direction clips — no more, no fewer");

        JsonObject idle = animations().getAsJsonObject("IDLE");
        assertEquals(true, idle.getAsJsonPrimitive("loop").getAsBoolean(), "IDLE loops");
        assertEquals(1.6, idle.getAsJsonPrimitive("animation_length").getAsDouble(), 1e-9);

        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            assertEquals(false, clip.getAsJsonPrimitive("loop").getAsBoolean(),
                    "a slash plays once — looping it would be a second, conflicting swing");
            assertEquals(SaberAttackState.TOTAL_TICKS / 20.0,
                    clip.getAsJsonPrimitive("animation_length").getAsDouble(), 1e-9,
                    "clip length is the state machine's swing length");
        }
    }

    @Test
    @DisplayName("every swing keys every bone on every tick — real frames, not two endpoints")
    void everyTickOfEverySwingIsKeyed() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            JsonObject bones = clip.getAsJsonObject("bones");
            assertEquals(new TreeSet<>(List.of("ROOT", "HILT", "BLADE", "BLADE_MID1", "BLADE_MID2", "BLADE_TIP")),
                    bones.keySet(),
                    "the whole rig carries the swing — ROOT the arc, HILT the wrist, the four-bone"
                            + " chain the whip");

            for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
                for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                    TreeSet<String> expectedKeys = new TreeSet<>();
                    for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                        expectedKeys.add(keyAt(tick));
                    }
                    assertEquals(expectedKeys, channel.getValue().getAsJsonObject().keySet(),
                            direction + " " + bone.getKey() + "." + channel.getKey()
                                    + " must be keyed on every tick 0.." + SaberAttackState.TOTAL_TICKS);
                }
            }
            // ROOT carries the arc AND the weight shift; the other two bones carry accents.
            assertEquals(new TreeSet<>(List.of("rotation", "position")),
                    bones.getAsJsonObject("ROOT").keySet());
        }
    }

    // ------------------------------------------------------------------
    // The trajectory contract: the clips are SaberArc, tick for tick
    // ------------------------------------------------------------------

    @Test
    @DisplayName("the active window sits exactly on SaberArc — display-compensated closed form")
    void theActiveWindowSitsExactlyOnSaberArc() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            // A swing begun at 100: the state machine's own half-open window decides which
            // ticks the arc must cover — the test never re-derives the boundaries.
            SaberAttackState swing = SaberAttackState.begin(direction, 100);
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                if (!swing.isActiveAt(100 + tick)) continue;
                double u = (tick - SaberAttackState.WINDUP_TICKS) / (double) SaberAttackState.ACTIVE_TICKS;
                double[] rot = rootRotation(clip, tick);
                assertEquals(SaberArc.yawAt(direction, u) - 90.0, rot[1], 1e-4,
                        direction + " tick " + tick + ": ROOT rotY is yawAt minus the display's"
                                + " -90 yaw — the compensation that keeps the cut on the arc");
                assertEquals(-(GUARD_PITCH + SaberArc.pitchAt(direction, u)), rot[0], 1e-4,
                        direction + " tick " + tick + ": ROOT rotX must be -(guard + pitchAt)");
                assertEquals(DISPLAY_ROLL, rot[2], 1e-9,
                        direction + " tick " + tick + ": ROOT rotZ is the constant display roll"
                                + " — it cancels the hold's Rz(55) so the cut stays in its plane");
            }
        }
    }

    @Test
    @DisplayName("recovery opens on the arc's end pose, then follows through home")
    void recoveryOpensOnTheArcsEndPoint() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            // The first recovery tick is activeUntil(): the hit window is closed there, but the
            // blade is at the arc's terminal point — follow-through continues the same cut.
            int firstRecovery = SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS;
            double[] rot = rootRotation(clip, firstRecovery);
            assertEquals(SaberArc.yawAt(direction, 1.0) - 90.0, rot[1], 1e-4);
            assertEquals(-(GUARD_PITCH + SaberArc.pitchAt(direction, 1.0)), rot[0], 1e-4);
            assertEquals(DISPLAY_ROLL, rot[2], 1e-9);

            // And the very next key is past the end pose — follow-through, not a frozen blade.
            // The compensated channels overshoot a little further than the raw ones did (the
            // display offset rides along), so the readable-overshoot bound is 20 degrees.
            double[] next = rootRotation(clip, firstRecovery + 1);
            double yawDelta = Math.abs(next[1] - rot[1]);
            assertTrue(yawDelta > 0.2 && yawDelta < 20.0,
                    direction + " follow-through overshoots by a readable amount, not a snap ("
                            + yawDelta + " degrees)");
        }
    }

    @Test
    @DisplayName("every swing opens and closes on the guard IDLE holds — seamless chain hand-back")
    void everySwingOpensAndClosesOnGuard() throws IOException {
        JsonObject idle = animations().getAsJsonObject("IDLE");
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            for (String bone : new String[]{"ROOT", "HILT", "BLADE", "BLADE_MID1", "BLADE_MID2", "BLADE_TIP"}) {
                for (String channelName : clip.getAsJsonObject("bones").getAsJsonObject(bone).keySet()) {
                    double[] guard = idleValue(idle, bone, channelName);
                    for (int tick : new int[]{0, SaberAttackState.TOTAL_TICKS}) {
                        JsonArray key = channel(clip, bone, channelName, tick);
                        for (int i = 0; i < 3; i++) {
                            assertEquals(guard[i], key.get(i).getAsDouble(), 1e-9,
                                    direction + " " + bone + "." + channelName + " must sit on the guard at"
                                            + " tick " + tick + " — the clip must open and close exactly where"
                                            + " IDLE sits, or the chain's hand-back is a visible seam");
                        }
                    }
                }
            }
        }
    }

    /**
     * IDLE's value for one bone/channel at tick 0 — the guard pose every slash opens and closes on.
     * A channel IDLE does not key is GeckoLib's identity, i.e. all zeros.
     */
    private static double[] idleValue(JsonObject idle, String bone, String channelName) {
        JsonObject boneObject = idle.getAsJsonObject("bones").getAsJsonObject(bone);
        if (boneObject == null || !boneObject.has(channelName)) {
            return new double[]{0.0, 0.0, 0.0};
        }
        JsonArray key = boneObject.getAsJsonObject(channelName).getAsJsonArray(keyAt(0));
        return new double[]{key.get(0).getAsDouble(), key.get(1).getAsDouble(), key.get(2).getAsDouble()};
    }

    @Test
    @DisplayName("the blade points along the trail it draws — net of display and bone, tick and sub-tick")
    void theBladePointsAlongTheTrailItDraws() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            SaberAttackState swing = SaberAttackState.begin(direction, 0);
            double worstTick = 0.0;
            double worstSubTick = 0.0;
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                if (!swing.isActiveAt(tick)) continue;
                double u = (tick - SaberAttackState.WINDUP_TICKS) / (double) SaberAttackState.ACTIVE_TICKS;
                double[] rot = rootRotation(clip, tick);
                worstTick = Math.max(worstTick,
                        angleDegrees(netHeldDirection(rot), trailDirection(direction, u)));

                // Between keys GeckoLib interpolates the channels linearly. The display roll is
                // constant through the window, so the compensation holds along the interpolated
                // path too — the blade must stay on the trail between ticks, not just on them.
                if (tick < SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS - 1) {
                    double[] next = rootRotation(clip, tick + 1);
                    for (double s : new double[]{0.25, 0.5, 0.75}) {
                        double us = u + s / SaberAttackState.ACTIVE_TICKS;
                        worstSubTick = Math.max(worstSubTick, angleDegrees(
                                netHeldDirection(lerp(rot, next, s)), trailDirection(direction, us)));
                    }
                }
            }
            assertTrue(worstTick < 1e-3,
                    direction + ": during the hit window the held mesh must point along the trail"
                            + " to a thousandth of a degree — worst was " + worstTick);
            assertTrue(worstSubTick < 3.0,
                    direction + ": between keyframes the interpolated blade must stay on the"
                            + " trail — worst sub-tick deviation was " + worstSubTick + " degrees");
        }
    }

    // ------------------------------------------------------------------
    // Directional identity: each cut moves in its own plane
    // ------------------------------------------------------------------

    @Test
    @DisplayName("each cut moves in its own plane: lateral, vertical, and the two diagonals")
    void eachCutMovesInItsOwnPlane() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            List<double[]> activeKeys = new ArrayList<>();
            for (int tick = SaberAttackState.WINDUP_TICKS;
                 tick <= SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS; tick++) {
                activeKeys.add(rootRotation(clip, tick));
            }
            // The spans are shift-invariant, so the display compensation (a constant -90 on the
            // yaw channel) does not change what this test measures.
            double yawSpan = span(activeKeys, 1);
            double pitchSpan = span(activeKeys, 0);

            // The channels sweep exactly what the arc sweeps — by construction, so pin it.
            assertEquals(SaberArc.yawSweep(direction), yawSpan, 1e-4,
                    direction + " yaw channel spans the arc's yaw sweep");
            assertEquals(Math.abs(SaberArc.pitchAt(direction, 0) - SaberArc.pitchAt(direction, 1)),
                    pitchSpan, 1e-4, direction + " pitch channel spans the arc's pitch travel");

            switch (direction) {
                case HORIZONTAL -> assertTrue(yawSpan > 5 * pitchSpan,
                        "the lateral cut is yaw-dominant");
                case VERTICAL -> assertTrue(pitchSpan > 4 * yawSpan,
                        "the overhead cut is pitch-dominant");
                case DIAGONAL, REVERSE_DIAGONAL -> {
                    assertTrue(yawSpan >= 100 && pitchSpan >= 80,
                            "the diagonals commit to both planes");
                    assertTrue(yawSpan < 2 * pitchSpan && pitchSpan < 2 * yawSpan,
                            "a diagonal is genuinely diagonal, not one plane wearing the other");
                }
            }
        }
    }

    @Test
    @DisplayName("the rising counter is the falling cut mirrored")
    void theRisingCounterIsTheFallingCutMirrored() throws IOException {
        JsonObject diagonal = slashClip(SaberAttackState.SlashDirection.DIAGONAL);
        JsonObject reverse = slashClip(SaberAttackState.SlashDirection.REVERSE_DIAGONAL);
        for (int tick = SaberAttackState.WINDUP_TICKS;
             tick <= SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS; tick++) {
            double[] falling = rootRotation(diagonal, tick);
            double[] rising = rootRotation(reverse, tick);
            // The yaw channels mirror about the display compensation's -90 offset: mirrored
            // yaws sit 180 apart in compensated space rather than summing to zero.
            assertEquals(-180.0, falling[1] + rising[1], 1e-4,
                    "tick " + tick + ": the yaw channels are exact mirrors about the -90 offset");
            assertEquals(-2 * GUARD_PITCH, falling[0] + rising[0], 1e-4,
                    "tick " + tick + ": the pitch channels mirror about the shared guard");
            assertEquals(falling[2], rising[2], 1e-9,
                    "tick " + tick + ": both diagonals carry the same display roll");
        }
    }

    // ------------------------------------------------------------------
    // Motion quality: real travel, no teleports, bounded accents
    // ------------------------------------------------------------------

    @Test
    @DisplayName("the blade travels hundreds of degrees with no teleport-scale steps")
    void theSwingTravelsWithoutTeleporting() throws IOException {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            double path = 0.0;
            double maxStep = 0.0;
            double[] previous = null;
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                double[] rot = rootRotation(clip, tick);
                if (previous != null) {
                    double step = Math.max(Math.abs(rot[0] - previous[0]), Math.abs(rot[1] - previous[1]));
                    maxStep = Math.max(maxStep, step);
                    path += Math.abs(rot[0] - previous[0]) + Math.abs(rot[1] - previous[1]);
                }
                previous = rot;
            }
            // The clip travels its whole designed path — guard, draw-back, the arc, follow-through,
            // back to guard — which is at least one and a half times the arc's own extent in
            // (pitch, yaw). The floor used to be a flat 350 degrees, a number the old clips cleared
            // by tumbling through an overshoot-and-return and an 87-degree recovery snap; that is
            // exactly what the owner rejected, so the floor now describes the cut that is designed.
            double designed = 1.5 * (Math.abs(SaberArc.yawSweep(direction))
                    + Math.abs(SaberArc.pitchSweep(direction)));
            assertTrue(path >= designed,
                    direction + " must travel its designed path — its angular path is " + path
                            + " degrees, the design needs at least " + designed);
            // 45, not the historical 90: the old bound existed to permit an 87.5 degree recovery
            // snap ("fast by design"). The snap is gone — the fastest key in any cut is now the
            // return's first step, 36.3 degrees a tick, and the bound is set just above it so a
            // regression back towards a teleport cannot pass.
            assertTrue(maxStep <= 45.0,
                    direction + " has no teleport-scale key step — worst is " + maxStep
                            + " degrees in one tick (20 ticks/s)");

            // The roll never leaves the display roll. The old clips drifted the roll to -59.4
            // through the recovery, which with the display's own 55 is a blade twisting 60 degrees
            // about its length mid-swing; a constant roll is what keeps a cut in one plane.
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                assertEquals(DISPLAY_ROLL, rootRotation(clip, tick)[2], 1e-9,
                        direction + " tick " + tick + ": the roll is constant for the whole clip,"
                                + " not just the active window");
            }

            // The weight shift: real, but a shift — the hilt never lurches.
            double amplitude = 0.0;
            double maxPosStep = 0.0;
            double[] previousPos = null;
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                JsonArray pos = channel(clip, "ROOT", "position", tick);
                double[] value = {pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble()};
                amplitude = Math.max(amplitude, Math.max(Math.abs(value[0]), Math.max(Math.abs(value[1]),
                        Math.abs(value[2]))));
                if (previousPos != null) {
                    for (int i = 0; i < 3; i++) {
                        maxPosStep = Math.max(maxPosStep, Math.abs(value[i] - previousPos[i]));
                    }
                }
                previousPos = value;
            }
            assertTrue(amplitude >= 0.15 && amplitude <= 0.35,
                    direction + " weight shift is a real, bounded push (amplitude " + amplitude + ")");
            assertTrue(maxPosStep <= 0.25,
                    direction + " never teleports the hilt (worst step " + maxPosStep + " units)");

            // The accents stay accents: wrist roll on the hilt. The blade chain's whip flex has
            // its own, per-bone contract in theBladeFlexIsATravelingWave.
            for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                for (JsonElement v : channel(clip, "HILT", "rotation", tick)) {
                    assertTrue(Math.abs(v.getAsDouble()) <= 6.5,
                            direction + " wrist roll is capped (tick " + tick + ": " + v + ")");
                }
            }
        }
    }

    @Test
    @DisplayName("the blade flexes as a traveling inertia wave — grows toward the tip, never tumbles")
    void theBladeFlexIsATravelingWave() throws IOException {
        // The redesign: the crescent blade's arc follows the hand's inertia. The flex travels down the
        // chain from the base joint to the tip — lagging, then overshooting — enveloped so it is EXACTLY
        // zero at the guard (open and close), lives on Z alone (the blade's flat plane, the same plane
        // the geo curves the crescent in), stays bounded, and steps smoothly key to key. The tumbling
        // the owner once rejected was a flex whose SIGN flipped between adjacent keys; a smooth,
        // amplitude-growing wave is the follow-through the owner now asks for. The blade is no longer a
        // rigid beam — the tip whips more than the base.
        String[] chain = {"BLADE", "BLADE_MID1", "BLADE_MID2", "BLADE_TIP"};
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            JsonObject clip = slashClip(direction);
            double baseAmp = 0.0;
            double tipAmp = 0.0;
            for (String bone : chain) {
                double amp = 0.0;
                double prevZ = Double.NaN;
                for (int tick = 0; tick <= SaberAttackState.TOTAL_TICKS; tick++) {
                    JsonArray key = channel(clip, bone, "rotation", tick);
                    double x = key.get(0).getAsDouble();
                    double y = key.get(1).getAsDouble();
                    double z = key.get(2).getAsDouble();
                    assertEquals(0.0, x, 1e-9, direction + " " + bone + " flex is Z-only (x, tick " + tick + ")");
                    assertEquals(0.0, y, 1e-9, direction + " " + bone + " flex is Z-only (y, tick " + tick + ")");
                    if (tick == 0 || tick == SaberAttackState.TOTAL_TICKS) {
                        assertEquals(0.0, z, 1e-9,
                                direction + " " + bone + " opens and closes flat on the guard (tick " + tick + ")");
                    }
                    assertTrue(Math.abs(z) <= 12.0,
                            direction + " " + bone + " flex is bounded, not a tumble (tick " + tick + ": " + z + ")");
                    if (!Double.isNaN(prevZ)) {
                        assertTrue(Math.abs(z - prevZ) <= 8.0,
                                direction + " " + bone + " flex steps smoothly, no sign-flip snap (tick " + tick + ")");
                    }
                    prevZ = z;
                    amp = Math.max(amp, Math.abs(z));
                }
                if (bone.equals("BLADE")) baseAmp = amp;
                if (bone.equals("BLADE_TIP")) tipAmp = amp;
            }
            assertTrue(baseAmp > 0.0, direction + ": the chain is no longer rigid — the blade flexes");
            assertTrue(tipAmp > baseAmp,
                    direction + ": the whip grows toward the tip (tip " + tipAmp + " > base " + baseAmp + ")");
        }
    }

    // ------------------------------------------------------------------
    // The hold contract that makes the guard make sense
    // ------------------------------------------------------------------

    @Test
    @DisplayName("the hold is the vanilla sword hold — the grip lands where a vanilla sword's grip lands")
    void theHoldIsTheVanillaSwordHold() throws IOException {
        JsonObject display = itemModelDisplay();

        // Vanilla handheld.json verbatim (right hands). If these ever change, the slash clips'
        // display compensation — the -90 yaw offset and the -55 roll the active window pins — must
        // be re-derived with them.
        assertDisplayRotation(display, "thirdperson_righthand", -90.0, 55.0);
        assertDisplayRotation(display, "firstperson_righthand", -90.0, 25.0);

        // Vanilla writes the left hand as the mirror of the right — y and z rotation negated, x
        // translation negated — and ItemTransform.apply negates exactly those again for a left
        // hand, so both hands end up with the same applied pose and a sword hangs the same way in
        // either. The shipped model used to copy the right-hand entry verbatim into both left-hand
        // slots, which (the double negation) put the left-hand blade somewhere else entirely.
        assertLeftIsTheMirrorOfRight(display, "thirdperson");
        assertLeftIsTheMirrorOfRight(display, "firstperson");

        // The hold itself: the saber's grip must land on the same point in the hand as a vanilla
        // sword's grip, under the display that actually ships. Both sides are recomputed from
        // shipped numbers — the geo's own HILT pivot, and vanilla's handle measured off its sprite
        // — so moving the rig or nudging a translation to "look better" breaks this test rather
        // than silently detaching the sword from the fist.
        double[] grip = hiltPivot();
        assertGripParity(display, "thirdperson_righthand", new double[]{0.0, 4.0, 0.5}, 0.85, grip);
        assertGripParity(display, "firstperson_righthand", new double[]{1.13, 3.2, 1.13}, 0.68, grip);
    }

    /** The item model's {@code display} block. */
    private static JsonObject itemModelDisplay() throws IOException {
        try (Reader reader = Files.newBufferedReader(ITEM_MODEL)) {
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("display");
        }
    }

    private static void assertDisplayRotation(JsonObject display, String context, double yaw, double roll) {
        JsonArray rotation = display.getAsJsonObject(context).getAsJsonArray("rotation");
        assertEquals(0.0, rotation.get(0).getAsDouble(), 1e-9, context + " carries no pitch");
        assertEquals(yaw, rotation.get(1).getAsDouble(), 1e-9,
                context + " carries the vanilla sword yaw");
        assertEquals(roll, rotation.get(2).getAsDouble(), 1e-9,
                context + " carries the vanilla sword roll");
    }

    /** The left-hand entry is the right-hand entry mirrored, exactly as vanilla's own file writes it. */
    private static void assertLeftIsTheMirrorOfRight(JsonObject display, String view) {
        JsonObject right = display.getAsJsonObject(view + "_righthand");
        JsonObject left = display.getAsJsonObject(view + "_lefthand");
        JsonArray rightRotation = right.getAsJsonArray("rotation");
        JsonArray leftRotation = left.getAsJsonArray("rotation");
        for (int i = 0; i < 3; i++) {
            double expected = i == 0 ? rightRotation.get(0).getAsDouble()
                    : -rightRotation.get(i).getAsDouble();
            assertEquals(expected, leftRotation.get(i).getAsDouble(), 1e-9,
                    view + " left-hand rotation axis " + i + " must mirror the right hand");
        }
        JsonArray rightTranslation = right.getAsJsonArray("translation");
        JsonArray leftTranslation = left.getAsJsonArray("translation");
        for (int i = 0; i < 3; i++) {
            double expected = i == 0 ? -rightTranslation.get(0).getAsDouble()
                    : rightTranslation.get(i).getAsDouble();
            assertEquals(expected, leftTranslation.get(i).getAsDouble(), 1e-9,
                    view + " left-hand translation axis " + i + " must mirror the right hand");
        }
        assertEquals(right.getAsJsonArray("scale").get(0).getAsDouble(),
                left.getAsJsonArray("scale").get(0).getAsDouble(), 1e-9,
                view + " both hands carry the same scale");
    }

    /**
     * The parity the hold is: {@code T + R.S.grip} for the shipped display must equal
     * {@code T_vanilla + R.S_vanilla.handle} — the saber's grip and a vanilla sword's grip land on
     * the same point. Both sides share the rotation, because the shipped rotation <em>is</em>
     * vanilla's (asserted above).
     */
    private static void assertGripParity(JsonObject display, String context,
                                         double[] vanillaTranslation, double vanillaScale, double[] grip) {
        JsonObject entry = display.getAsJsonObject(context);
        double[] translation = vector(entry, "translation");
        double scale = entry.getAsJsonArray("scale").get(0).getAsDouble();
        double[] rotation = vector(entry, "rotation");

        double[] saberGrip = landing(translation, scale, rotation, grip);
        double[] vanillaGrip = landing(vanillaTranslation, vanillaScale, rotation, VANILLA_HANDLE);
        for (int i = 0; i < 3; i++) {
            // 1e-4 model units is 6 microns at 16 units to the block — and it is the tolerance the
            // authored data deserves: the display translations ship rounded to five decimals
            // ("%.5f", the house format), which alone moves the landing by ~1e-6.
            assertEquals(vanillaGrip[i], saberGrip[i], 1e-4,
                    context + " axis " + i + ": the saber's grip must land where a vanilla sword's"
                            + " grip lands, or the hand and the sword are in two different places");
        }
    }

    private static double[] vector(JsonObject owner, String key) {
        JsonArray array = owner.getAsJsonArray(key);
        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble(),
                array.get(2).getAsDouble()};
    }

    /** {@code T + R.S.p} — {@link net.minecraft.client.renderer.block.model.ItemTransform} in 1.20.1. */
    private static double[] landing(double[] translation, double scale, double[] rotation, double[] point) {
        double[] scaled = {point[0] * scale, point[1] * scale, point[2] * scale};
        double[] rotated = displayRotate(scaled, rotation[1], rotation[2]);
        return new double[]{translation[0] + rotated[0], translation[1] + rotated[1],
                translation[2] + rotated[2]};
    }

    /** The grip the fist closes on: the rig's own HILT pivot. */
    private static double[] hiltPivot() throws IOException {
        try (Reader reader = Files.newBufferedReader(GEO)) {
            JsonArray bones = JsonParser.parseReader(reader).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonArray("bones");
            for (JsonElement bone : bones) {
                JsonObject object = bone.getAsJsonObject();
                if ("HILT".equals(object.get("name").getAsString())) {
                    return vector(object, "pivot");
                }
            }
        }
        throw new AssertionError("the rig must declare a HILT bone — its pivot is the grip");
    }

    // ------------------------------------------------------------------
    // The math both sides agree by
    // ------------------------------------------------------------------

    /**
     * What GeckoLib does to a bone's length axis for a JSON rotation key — the load-time
     * negation ({@code -jx, -jy, +jz}) and the {@code M.Rz.Ry.Rx} application order, both verified
     * against GeckoLib 4.8.4's own source. The rest direction is (0, 1, 0).
     */
    private static double[] geckolibDirection(double[] rot) {
        double x = Math.toRadians(-rot[0]);
        double y = Math.toRadians(-rot[1]);
        double z = Math.toRadians(rot[2]);
        // Rx first: (0, 1, 0) -> (0, cos x, sin x)
        double vx = 0.0, vy = Math.cos(x), vz = Math.sin(x);
        // then Ry: x' = x cos y + z sin y ; z' = -x sin y + z cos y
        double cy = Math.cos(y), sy = Math.sin(y);
        double vx2 = vx * cy + vz * sy;
        double vz2 = -vx * sy + vz * cy;
        // then Rz: x' = x cos z - y sin z ; y' = x sin z + y cos z
        double cz = Math.cos(z), sz = Math.sin(z);
        return new double[]{vx2 * cz - vy * sz, vx2 * sz + vy * cz, vz2};
    }

    /**
     * The vanilla third-person hand display applied to a model-space direction: ItemTransform
     * rotation {@code [0, -90, 55]} means {@code v' = Rx(0).Ry(-90).Rz(55).v} — Rz(55) first,
     * then Ry(-90), application order per ItemTransforms.apply/JOML rotationXYZ in 1.20.1.
     * The net held direction is this applied to {@link #geckolibDirection}.
     */
    private static double[] vanillaHoldDirection(double[] modelDir) {
        return displayRotate(modelDir, -90.0, 55.0);
    }

    /**
     * An item display rotation applied to a model-space vector: rotation {@code [0, yaw, roll]}
     * means {@code Ry(yaw).Rz(roll).v} — Rz first, then Ry, application order per
     * {@code ItemTransform.apply}/JOML {@code rotationXYZ} in 1.20.1, which both this test and
     * {@link #landing} share.
     */
    private static double[] displayRotate(double[] v, double yaw, double roll) {
        double cz = Math.cos(Math.toRadians(roll)), sz = Math.sin(Math.toRadians(roll));
        double x1 = v[0] * cz - v[1] * sz;
        double y1 = v[0] * sz + v[1] * cz;
        double z1 = v[2];
        double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw));
        return new double[]{x1 * cy + z1 * sy, y1, -x1 * sy + z1 * cy};
    }

    /** Where the blade actually points in the wielder's frame: display rotation times bone. */
    private static double[] netHeldDirection(double[] rot) {
        return vanillaHoldDirection(geckolibDirection(rot));
    }

    /**
     * {@code SaberTrailRenderer.sampleTrajectory}'s direction for a level-looking wielder — the
     * renderer is a client class a headless JVM cannot load, so its formula is mirrored here; the
     * renderer itself is pinned by the source contracts. The comparison is wielder-frame on both
     * sides, and the wielder's look rotates mesh and trail alike, so agreement at level look is
     * agreement at every look.
     */
    private static double[] trailDirection(SaberAttackState.SlashDirection direction, double u) {
        double yaw = Math.toRadians(SaberArc.yawAt(direction, u));
        double pitch = Math.toRadians(SaberArc.pitchAt(direction, u));
        double cosPitch = Math.cos(pitch);
        return new double[]{-Math.sin(yaw) * cosPitch, -Math.sin(pitch), Math.cos(yaw) * cosPitch};
    }

    private static double angleDegrees(double[] a, double[] b) {
        double dot = 0.0;
        for (int i = 0; i < 3; i++) {
            dot += a[i] * b[i];
        }
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));
    }

    private static double span(List<double[]> keys, int index) {
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (double[] key : keys) {
            min = Math.min(min, key[index]);
            max = Math.max(max, key[index]);
        }
        return max - min;
    }
}
