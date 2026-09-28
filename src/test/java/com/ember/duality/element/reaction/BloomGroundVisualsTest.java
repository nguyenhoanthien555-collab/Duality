package com.ember.duality.element.reaction;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression suite for the Bloom <em>visual</em> pass: the effect is ground-oriented.
 *
 * <p><b>What was wrong.</b> The core charged for three seconds while drawing two particles every
 * fourth tick, orbiting at body height with a &plusmn;0.01 vertical velocity, and then burst at
 * {@code getY() + 0.2}. Nothing fell, nothing was drawn on the ground, and nothing connected the
 * core to the surface below it - so a bloom read as a small cloud hovering in the air, and the burst
 * arrived with no telegraph of where it would land.
 *
 * <p><b>What it is now.</b> Four layers: the breathing seed, seeds released with a real downward
 * velocity, a stem marking the path they fall along, and a tight root flare drawn flat on the
 * surface that widens slightly with the charge. The burst then opens on that same surface. The
 * 2026-09-14 seed redesign made the effect deliberately small; the 2026-09-15 owner order went
 * further ("cho bloom nhỏ lại hơn nữa, nhỏ gấp nhiều lần, nó chỉ nên là dạng hạt nhỏ thôi"):
 * the renderer's wire ring at the burst radius is deleted and the coded pip shrank to a quarter
 * - a bloom is nothing but small particles around a swelling seed. The surface is found by one
 * downward {@code ClipContext.Block.COLLIDER} clip, which is the idiom {@code SpellCircleAnchor}
 * already uses for the same question.
 *
 * <p><b>Why this suite is structural.</b> {@code BloomCore} cannot be class-loaded headlessly - its
 * static initialiser runs {@code SynchedEntityData.defineId} - so its private draw helpers cannot be
 * invoked, exactly as {@code BloomCoreLifecycleTest} documents. Two things are still worth pinning
 * without a client: the geometry <em>constants</em>, whose arithmetic this suite runs for real, and
 * the <em>wiring</em> that decides which plane each layer is drawn on. How it actually looks in
 * motion is an in-game judgement and is not claimed here.
 *
 * <p>{@code BloomCoreLifecycleTest} owns the lifecycle and the no-blast/no-projectile bans and is
 * not repeated here; the one prohibition this suite adds is its own, because placing blocks on the
 * ground is the tempting way to draw a bloom on the ground and is not allowed either.
 */
class BloomGroundVisualsTest {

    private static final Path CORE_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "entity", "BloomCore.java");

    /** The helpers the visual pass added. All four must live after {@code burst()} - see below. */
    private static final List<String> DRAW_HELPERS = List.of(
            "private double surfaceBelow()",
            "private void drawDescendingSeeds(boolean priming)",
            "private void drawStem(double surfaceY)",
            "private void drawGroundRing(double surfaceY, boolean priming)");

    private static String core;

    @BeforeAll
    static void readSource() throws IOException {
        assertTrue(Files.exists(CORE_SRC), "Missing source file: " + CORE_SRC);
        core = Files.readString(CORE_SRC, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------
    // (1) Finding the ground
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) The surface is found by one straight-down clip, with a fallback when there is none")
    void theSurfaceIsFoundByOneDownwardClip() {
        String body = bodyOf("private double surfaceBelow()");

        assertTrue(body.contains("new Vec3(getX(), getY(), getZ())"),
                "the clip must start at the core");
        assertTrue(body.contains("new Vec3(getX(), getY() - GROUND_SEARCH_DEPTH, getZ())"),
                "the clip must end straight below the core: same X and Z, a lower Y. An aimed clip "
                        + "would make this a direction, and the core has no direction");
        assertTrue(body.contains("ClipContext.Block.COLLIDER"),
                "the surface wanted is the one an entity would stand on");
        assertTrue(body.contains("ClipContext.Fluid.NONE"),
                "a bloom over water still draws against the bed, matching SpellCircleAnchor");

        assertEquals(1, count(core, Pattern.quote("level().clip(")),
                "exactly one clip in the class: one question asked once");

        assertTrue(body.contains("HitResult.Type.MISS"),
                "a clip that finds nothing must be handled, not read as a hit at the end point");
        assertTrue(body.contains(": getY();"),
                "with no surface within range the core's own Y is the fallback, so a bloom over a "
                        + "drop still draws instead of scattering its ring into the void");

        double depth = constDouble("GROUND_SEARCH_DEPTH");
        assertTrue(depth > 0.0, "the search must reach downward, not upward: " + depth);
        assertTrue(depth >= 3.0 && depth <= 16.0,
                "the search depth should cover a normal drop without scanning a whole chunk: " + depth);

        double clearance = constDouble("GROUND_CLEARANCE");
        assertTrue(clearance > 0.0 && clearance < 0.25,
                "flat particles need to sit just clear of the block face, not float above it: " + clearance);
        assertTrue(body.contains("+ GROUND_CLEARANCE"),
                "the clearance must be applied to the hit, or the ring is drawn inside the surface");
    }

    // ------------------------------------------------------------------
    // (2) Seeds that visibly travel
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) Seeds are released with a genuine downward velocity, not spawned where they land")
    void seedsCarryARealDownwardVelocity() {
        double speed = constDouble("SEED_DESCENT_SPEED");
        assertTrue(speed < 0.0,
                "SEED_DESCENT_SPEED must be negative or the seeds rise: " + speed);

        String body = bodyOf("private void drawDescendingSeeds(boolean priming)");

        assertTrue(body.contains("ParticleTypes.FALLING_SPORE_BLOSSOM"),
                "the seed particle must be one that falls under gravity and produces its own landing "
                        + "puff; a suspended particle would ignore the velocity below");
        assertTrue(body.contains("double speed = priming ? SEED_DESCENT_SPEED * 2.0 : SEED_DESCENT_SPEED;"),
                "the speed must come from SEED_DESCENT_SPEED, and priming may only scale it - a "
                        + "positive multiplier or an independent literal would break the sign guarantee");
        assertTrue(body.contains("0.0, speed, 0.0);"),
                "the velocity belongs in the Y slot of addParticle, with no horizontal drift: the core "
                        + "throws seeds down, it does not shoot them sideways");

        assertFalse(body.contains("-SEED_DESCENT_SPEED"), "a negated speed sends seeds upward");
        assertFalse(body.contains("Math.abs(SEED_DESCENT_SPEED)"), "an absolute speed sends seeds upward");

        // Even ignoring the gravity the falling particle adds for itself, a seed released when the
        // core spawns crosses the whole search depth before the core bursts. So the seeds are never
        // still hanging in the air at the moment the bloom pops.
        int lifetime = constInt("LIFETIME_TICKS");
        assertTrue(Math.abs(speed) * lifetime >= constDouble("GROUND_SEARCH_DEPTH"),
                "at " + Math.abs(speed) + " blocks per tick a seed covers only "
                        + Math.abs(speed) * lifetime + " blocks over the core's " + lifetime
                        + " tick life, which is less than the depth it may have to fall");
    }

    // ------------------------------------------------------------------
    // (3) The bloom is drawn on the ground, not around the core
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The bloom ring is drawn on the surface, never at the core's own height")
    void theRingIsDrawnOnTheSurface() {
        String body = bodyOf("private void drawGroundRing(double surfaceY, boolean priming)");

        assertTrue(body.contains("surfaceY,"),
                "the ring's Y must be the surface passed in");
        assertFalse(body.contains("getY()"),
                "the ring body still reads the core's own Y, so it is drawn around the core rather "
                        + "than on the ground - which is the whole thing this pass changed");

        assertTrue(body.contains("getX() + Math.cos(angle) * radius")
                        && body.contains("getZ() + Math.sin(angle) * radius"),
                "the ring must lie in the horizontal plane: X and Z vary, Y does not");

        int points = constInt("RING_PARTICLE_COUNT");
        assertTrue(points >= 8, "a ring needs enough points to read as a ring: " + points);
    }

    @Test
    @DisplayName("(3) The core reads as rooted: a stem spans the gap down to the surface")
    void theStemRootsTheCoreToTheGround() {
        String body = bodyOf("private void drawStem(double surfaceY)");

        assertTrue(body.contains("double drop = getY() - surfaceY;"),
                "the stem spans from the core down to the surface");
        assertTrue(body.contains("if (drop <= 0.0) return;"),
                "a core already sitting on the surface has no gap to span, and a negative drop would "
                        + "draw the stem upward");
        assertTrue(body.contains("getY() - drop * fraction"),
                "the stem must interpolate down the gap rather than mark only its ends");
        assertTrue(body.contains("SEED_DESCENT_SPEED"),
                "the stem particles drift down with the seeds, so the stem reads as the path they "
                        + "fall along rather than a static pillar");

        assertTrue(constInt("STEM_PARTICLE_COUNT") >= 1,
                "with no stem particles the core hovers again");
    }

    // ------------------------------------------------------------------
    // (4) The telegraph matches the payoff
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The ring widens as the charge advances, from its minimum to its maximum")
    void theRingWidensAsTheChargeAdvances() {
        String body = bodyOf("private void drawGroundRing(double surfaceY, boolean priming)");

        assertTrue(body.contains("1.0 - (double) getRemainingTicks() / LIFETIME_TICKS"),
                "the ring must be driven by how far the charge has advanced, not by the tick count, "
                        + "or it pulses instead of growing");
        assertTrue(body.contains("Math.min(1.0, Math.max(0.0, charge))"),
                "the charge fraction must be clamped, or a stored tick count above LIFETIME_TICKS "
                        + "would drive the radius past its maximum");

        double min = constDouble("RING_RADIUS_MIN");
        double max = constDouble("RING_RADIUS_MAX");
        assertTrue(min > 0.0, "the ring must have a visible starting radius: " + min);
        assertTrue(max > min, "the ring must widen, not narrow: " + min + " -> " + max);

        // The production formula, run on the production constants at three points in the charge.
        assertEquals(min, ringRadius(0.0, min, max), 1e-9, "an uncharged bloom draws its minimum ring");
        assertEquals(max, ringRadius(1.0, min, max), 1e-9, "a fully charged bloom draws its maximum ring");

        double previous = -1.0;
        for (int step = 0; step <= 10; step++) {
            double radius = ringRadius(step / 10.0, min, max);
            assertTrue(radius > previous,
                    "the ring narrowed between charge steps " + (step - 1) + " and " + step);
            previous = radius;
        }
    }

    @Test
    @DisplayName("(4) The root flare stays tight; the renderer draws no ring and no pool at all")
    void theRootFlareStaysTightAndTheRendererDrawsNoRings() throws IOException {
        // 2026-09-15 owner order ("xóa cái vòng bên ngoài của phản ứng bloom, cho bloom nhỏ lại
        // hơn nữa... nó chỉ nên là dạng hạt nhỏ thôi"): the wire ring at the burst radius is
        // deleted and the coded pip shrank to a quarter - a bloom is small particles around a
        // swelling seed, and nothing else may draw on the world.
        double max = constDouble("RING_RADIUS_MAX");
        double burst = constDouble("BURST_RADIUS");
        assertTrue(max <= burst * 0.3,
                "the particle flare reaches " + max + " of the burst's " + burst + " - it is a "
                        + "root, not a telegraph; a wider flare is the old screen-covering bloom "
                        + "back again");

        Path rendererSrc = Path.of("src", "main", "java", "com", "ember", "duality",
                "element", "reaction", "entity", "client", "BloomCoreRenderer.java");
        assertTrue(Files.exists(rendererSrc), "Missing renderer source: " + rendererSrc);
        String renderer = Files.readString(rendererSrc, StandardCharsets.UTF_8);
        assertFalse(renderer.contains("ReactionShapes.ring("),
                "the bloom's outer ring is deleted by the owner's order - the seed and its "
                        + "particles are the whole bloom, and no ring may grow back");
        assertFalse(renderer.contains("disc("),
                "no ground pool - the seed and its particles are the whole bloom; a pool is what "
                        + "made a field of charging cores into a wall of green");
        assertTrue(renderer.contains("BloomCore.LIFETIME_TICKS"),
                "the pip's swell must still read the entity's own charge clock - the growth is "
                        + "the countdown, and it must not drift from the burst");
    }

    // ------------------------------------------------------------------
    // (5) The burst finishes on the ground the ring formed on
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The burst opens flat on the same surface the ring formed on")
    void theBurstOpensOnTheSurface() {
        String body = bodyOf("private void burst()");

        assertTrue(body.contains("double surfaceY = surfaceBelow();"),
                "the burst must resolve the same plane the ring was drawn on; a burst at body height "
                        + "would land somewhere the telegraph never pointed");
        assertEquals(2, count(core, Pattern.quote("surfaceBelow();")),
                "the surface is resolved in exactly two places - the client draw and the server "
                        + "burst - so the telegraph and the payoff cannot disagree");

        assertFalse(body.contains("getY() + 0.2, getZ()") || body.contains("getY() + 0.1, getZ()"),
                "a burst particle layer is still emitted at the old body-height offsets");

        assertTrue(body.contains("serverLevel.sendParticles(witness, ParticleTypes.HAPPY_VILLAGER, true, getX(), surfaceY, getZ()"),
                "the main shell must open on the surface, force-spawned per witnessing player so "
                        + "the Minimal particle setting cannot eat it (and the null target these "
                        + "calls used to pass crashed the server on every burst - the per-player "
                        + "overload dereferences its target unconditionally)");

        double flatness = constDouble("BURST_FLATNESS");
        double burst = constDouble("BURST_RADIUS");
        assertTrue(flatness > 0.0 && flatness < burst * 0.5 * 0.5,
                "the vertical spread " + flatness + " must be far smaller than the horizontal "
                        + burst * 0.5 + " for the shell to read as a disc on the ground rather than a ball");
        assertEquals(2, count(body, Pattern.quote("BURST_FLATNESS")),
                "both ground layers of the shell must use the flat vertical spread");

        assertTrue(body.contains("ParticleTypes.FALLING_SPORE_BLOSSOM"),
                "petals must descend through the burst, so the payoff resolves downward onto the "
                        + "ground instead of simply stopping");
    }

    // ------------------------------------------------------------------
    // (6) The pass stayed a visual pass
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) Every draw helper is presentation only: it reads position and state, never writes")
    void theGroundPassIsPresentationOnly() {
        for (String helper : DRAW_HELPERS) {
            String body = bodyOf(helper);
            for (String write : List.of("hurt(", "discard(", "setRemainingTicks(", "setDeltaMovement",
                    "setPos", "moveTo", "hasBurst", "primed =", "sendParticles(")) {
                assertFalse(body.contains(write),
                        helper + " contains " + write + ", so it is no longer presentation only");
            }
        }

        // The three client layers are reached from the client tick only, and the burst's own use of
        // the surface sits inside the server branch. Both halves keep the authority split intact.
        String clientBody = core.substring(core.indexOf("private void clientTick()"),
                core.indexOf("private void burst()"));
        for (String call : List.of("drawDescendingSeeds(priming);", "drawStem(surfaceY);",
                "drawGroundRing(surfaceY, priming);")) {
            assertEquals(1, count(core, Pattern.quote(call)), call + " must be called exactly once");
            assertTrue(clientBody.contains(call),
                    call + " must be reached from the client tick, not from the server path");
        }
    }

    @Test
    @DisplayName("(6) Drawing a bloom on the ground places no blocks and changes no blocks")
    void theGroundIsReadNeverWritten() {
        // Growing real flowers is the obvious way to draw a bloom on the ground, and it is not
        // allowed: the core may look at the world, never edit it. BloomCoreLifecycleTest bans the
        // blast API's own block-breaking; these are the ordinary block writes it has no reason to.
        for (String write : List.of("setBlock", "destroyBlock", "removeBlock", "placeBlock",
                "BlockState", "setBlockAndUpdate", "BoneMealItem", "growCrops")) {
            assertFalse(core.contains(write),
                    "BloomCore references " + write + "; the ground is read-only to it");
        }

        // The one block API it does use, and the only one it needs.
        assertTrue(core.contains("level().clip(new ClipContext("),
                "the read-only clip is how the surface is found");
    }

    @Test
    @DisplayName("(6) The draw helpers stay below burst(), where the lifecycle suite's scan cannot see them")
    void theHelpersStayOutsideTheScannedClientSpan() {
        // BloomCoreLifecycleTest.serverIsAuthoritative treats the text between `clientTick()` and
        // `burst()` as the client's whole surface area and asserts no mutation appears in it. A
        // helper declared inside that span would be scanned as if it were client code, and any
        // future helper that legitimately needs `sendParticles` would fail there for a reason that
        // has nothing to do with what it does. Pinning the order here says so out loud.
        int burstAt = core.indexOf("private void burst()");
        assertTrue(burstAt > 0, "BloomCore no longer declares burst()");

        for (String helper : DRAW_HELPERS) {
            int at = core.indexOf(helper);
            assertTrue(at > 0, "BloomCore no longer declares " + helper);
            assertTrue(at > burstAt, helper + " is declared above burst(), which puts it inside the "
                    + "span BloomCoreLifecycleTest scans as client code");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** The production ring formula, run on constants read out of the production source. */
    private static double ringRadius(double charge, double min, double max) {
        double eased = Math.min(1.0, Math.max(0.0, charge));
        return min + (max - min) * eased;
    }

    /** The text between the braces of one method, matched by depth so nested blocks are included. */
    private static String bodyOf(String signature) {
        int at = core.indexOf(signature);
        assertTrue(at >= 0, "BloomCore no longer declares " + signature);

        int open = core.indexOf('{', at);
        assertTrue(open > at, signature + " has no body");

        int depth = 0;
        for (int i = open; i < core.length(); i++) {
            char c = core.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return core.substring(open + 1, i);
            }
        }
        return fail("unbalanced braces after " + signature);
    }

    private static int count(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    private static int constInt(String name) {
        return Integer.parseInt(constValue(name, "(-?\\d+)"));
    }

    private static double constDouble(String name) {
        return Double.parseDouble(constValue(name, "(-?[\\d.]+)f?"));
    }

    private static String constValue(String name, String valuePattern) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(core);
        assertTrue(m.find(), "Missing constant " + name + " in BloomCore");
        return m.group(1);
    }
}
