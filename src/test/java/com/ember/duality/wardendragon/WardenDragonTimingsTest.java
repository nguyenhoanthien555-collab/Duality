package com.ember.duality.wardendragon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the server's tick table and the client's animation file still describe the same 156 moments.
 *
 * <p>The Warden Dragon's combat timing exists twice on purpose, and that is the risk this suite covers. GeckoLib
 * fires keyframe events while the <em>client</em> processes an animation, inside the renderer, so damage, hitbox
 * windows, state transitions and cooldowns cannot be driven from them without handing combat authority to the
 * client. They are therefore driven from {@link WardenDragonTimings}, a compiled table of integer server ticks,
 * while the particles, sounds and screen effects are driven from {@code timeline} instructions in
 * {@code assets/duality/animations/entity/warden_dragon.animation.json}. Two files, one authored truth.
 *
 * <p>Both are generated in a single pass by {@code WardenDragon/blender/wd_mc_export.py} from a read-only audit of
 * the locked {@code warden_dragon_phaseE4_animation_polish.blend}, precisely so that they cannot drift. This suite
 * is what makes that claim mechanical rather than procedural: if someone hand-edits either file, or regenerates one
 * of them against a different {@code .blend}, the two stop agreeing and these assertions say which clip and which
 * marker moved. A drift of one tick is invisible in play - the impact particle simply lands slightly off the damage
 * - which is exactly why it needs a test rather than an eye.
 *
 * <p>Nothing here touches Minecraft. The table is plain integers and the animation file is plain JSON, so all of it
 * runs in the ordinary unit suite with no game instance, which is the whole reason the timing layer was built before
 * the model it will eventually animate.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §7-§9, §12 - loop policy, marker-to-tick table, marker census
 */
@DisplayName("Warden Dragon animation timing")
class WardenDragonTimingsTest {

    /** Dictated by GeckoLib's {@code DefaultedGeoModel}, which builds this path from the entity id. */
    private static final Path ANIMATIONS = Path.of("src", "main", "resources", "assets", "duality",
            "animations", "entity", "warden_dragon.animation.json");

    /** Minecraft ticks per second. The source is authored at 30 fps; see {@code WardenDragonTimings.SOURCE_FPS}. */
    private static final int TPS = 20;

    private static final int EXPECTED_CLIPS = 43;
    private static final int EXPECTED_MARKERS = 156;

    /**
     * The eight cycling clips. A looping clip must carry no markers at all - a cycle with an {@code IMPACT} in it
     * would re-apply damage on every pass - so this set doubles as the loop policy and as a marker-absence claim.
     */
    private static final Set<String> LOOPING = Set.of(
            "WD_IDLE", "WD_COMBAT_IDLE", "WD_ENRAGED_READY", "WD_WALK",
            "WD_HEAVY_WALK", "WD_RUN", "WD_TURN_LEFT", "WD_TURN_RIGHT");

    /** The only two clips that are neither looping nor marker-bearing: locomotion transitions. */
    private static final Set<String> MARKERLESS_ONE_SHOTS = Set.of("WD_CHARGE_START", "WD_STOP_FROM_RUN");

    private enum Marker { TELEGRAPH, CHARGE, IMPACT, SECONDARY_IMPACT, RECOVERY, END }

    private static JsonObject animations() throws IOException {
        assertTrue(Files.isRegularFile(ANIMATIONS),
                "the generated animation file is missing: " + ANIMATIONS.toAbsolutePath());
        String raw = Files.readString(ANIMATIONS, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        assertTrue(root.has("animations"),
                "GeckoLib's FileLoader.loadAnimationsFile reads only the `animations` member, and it is absent");
        return root.getAsJsonObject("animations");
    }

    private static int markerTick(WardenDragonTimings.Clip c, Marker m) {
        return switch (m) {
            case TELEGRAPH -> c.telegraph();
            case CHARGE -> c.charge();
            case IMPACT -> c.impact();
            case SECONDARY_IMPACT -> c.secondaryImpact();
            case RECOVERY -> c.recovery();
            case END -> c.end();
        };
    }

    /**
     * The published ticks of one clip, read off the client's {@code timeline} and rounded exactly as the generator
     * rounded them. A timeline that names the same marker twice is a generator fault, not a legal clip, so it fails
     * here rather than quietly losing one of the two.
     */
    private static Map<Marker, Integer> publishedTicks(String clip, JsonObject animation) {
        Map<Marker, Integer> out = new EnumMap<>(Marker.class);
        if (!animation.has("timeline")) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : animation.getAsJsonObject("timeline").entrySet()) {
            double seconds = Double.parseDouble(e.getKey());
            String name = e.getValue().getAsString();
            Marker m;
            try {
                m = Marker.valueOf(name);
            } catch (IllegalArgumentException ex) {
                throw new AssertionError(clip + " publishes an unknown marker `" + name
                        + "`; the six authored markers are " + List.of(Marker.values()));
            }
            Integer prior = out.put(m, (int) Math.round(seconds * TPS));
            assertNull(prior, clip + " publishes " + m + " twice, at tick " + prior + " and at " + e.getKey() + "s");
        }
        return out;
    }

    @Test
    @DisplayName("the table holds the 43 canonical clips, in ascending name order, with no duplicates")
    void tableHoldsFortyThreeCanonicalClips() {
        assertEquals(EXPECTED_CLIPS, WardenDragonTimings.count(),
                "the E4 asset has 43 actions; a different count means the table was generated from another .blend");

        List<String> names = new ArrayList<>();
        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            names.add(c.name());
        }
        assertEquals(EXPECTED_CLIPS, names.size(), "all() disagrees with count()");
        assertEquals(new TreeSet<>(names).size(), names.size(), "the table contains a duplicate clip name");
        assertEquals(new ArrayList<>(new TreeSet<>(names)), names,
                "all() is documented as ascending name order, which the generator emits and callers may rely on");

        for (String n : names) {
            assertTrue(WardenDragonTimings.has(n), "has() denies a clip that all() returned: " + n);
            assertNotNull(WardenDragonTimings.of(n), "of() returned null for a clip that all() returned: " + n);
        }
        assertFalse(WardenDragonTimings.has("WD_DEATH"),
                "no death clip exists in the E4 asset; see EXPORT_MAPPING.md §11.3 before adding one");
        assertNull(WardenDragonTimings.of("not_a_clip"), "of() must return null rather than throw on a typo");
    }

    @Test
    @DisplayName("client and server describe the same set of clips, with nothing extra on either side")
    void clipSetsMatch() throws IOException {
        Set<String> published = new TreeSet<>(animations().keySet());
        Set<String> tabled = new TreeSet<>();
        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            tabled.add(c.name());
        }

        Set<String> missing = new TreeSet<>(tabled);
        missing.removeAll(published);
        assertTrue(missing.isEmpty(), "the server has timing for clips the client cannot play: " + missing);

        Set<String> extra = new TreeSet<>(published);
        extra.removeAll(tabled);
        assertTrue(extra.isEmpty(), "the client can play clips the server has no timing for: " + extra);

        assertEquals(EXPECTED_CLIPS, published.size(), "the animation file does not publish exactly 43 clips");
    }

    @Test
    @DisplayName("every clip length is a whole number of ticks, and the same whole number on both sides")
    void clipLengthsAgree() throws IOException {
        JsonObject anims = animations();
        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            JsonObject a = anims.getAsJsonObject(c.name());
            assertTrue(a.has("animation_length"),
                    c.name() + " omits animation_length, and GeckoLib would then infer it from the bone "
                            + "channels, running the clip past the tick the state machine releases it on");
            double seconds = a.get("animation_length").getAsDouble();

            // Rounded, then bounded: the rounding tolerates the JSON's 5-decimal seconds, and the bound catches a
            // length that is genuinely not a whole tick rather than merely printed short.
            assertEquals(c.lengthTicks(), (int) Math.round(seconds * TPS),
                    c.name() + " length disagrees: client " + seconds + "s, server " + c.lengthTicks() + "t");
            assertTrue(Math.abs(seconds * TPS - c.lengthTicks()) < 1.0e-6,
                    c.name() + " is " + seconds + "s, which is not a whole number of ticks; the state machine "
                            + "releases the state on an integer tick and would land off the end of the clip");
            assertTrue(c.lengthTicks() > 0, c.name() + " has a non-positive length: " + c.lengthTicks());
        }
    }

    @Test
    @DisplayName("the eight cycling clips loop on both sides, and the other 35 do not")
    void loopFlagsAgree() throws IOException {
        JsonObject anims = animations();
        Set<String> loopingOnClient = new TreeSet<>();
        Set<String> loopingOnServer = new TreeSet<>();

        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            JsonObject a = anims.getAsJsonObject(c.name());
            // Animation.LoopType.fromJson is null-safe and an absent `loop` means play_once, so absence is legal
            // and means false. Only a present member can disagree with the table.
            boolean client = a.has("loop") && a.get("loop").getAsBoolean();
            assertEquals(c.loop(), client,
                    c.name() + " loop flag disagrees: client " + client + ", server " + c.loop());
            if (client) {
                loopingOnClient.add(c.name());
            }
            if (c.loop()) {
                loopingOnServer.add(c.name());
            }
        }

        assertEquals(new TreeSet<>(LOOPING), loopingOnServer, "the server's loop policy is not the documented eight");
        assertEquals(new TreeSet<>(LOOPING), loopingOnClient, "the client's loop policy is not the documented eight");
    }

    /**
     * The assertion the whole two-file design rests on. For every clip and every marker: the tick the server will
     * apply damage on and the tick the client will show the impact on are the same integer, and a marker is present
     * on both sides or on neither. Any hand-edit to either file, or a regeneration of one against a different
     * {@code .blend}, lands here and names the clip and the marker that moved.
     */
    @Test
    @DisplayName("every published marker lands on the exact tick the server acts on")
    void publishedMarkersLandOnTheirServerTick() throws IOException {
        JsonObject anims = animations();
        int checked = 0;

        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            Map<Marker, Integer> client = publishedTicks(c.name(), anims.getAsJsonObject(c.name()));

            for (Marker m : Marker.values()) {
                int server = markerTick(c, m);
                boolean onServer = server != WardenDragonTimings.ABSENT;
                boolean onClient = client.containsKey(m);

                assertEquals(onServer, onClient, () -> c.name() + " " + m + " is on "
                        + (onServer ? "the server only - the client will never show it"
                                    : "the client only - the server will never act on it"));

                if (onServer) {
                    assertEquals(server, client.get(m).intValue(),
                            c.name() + " " + m + " has drifted: server tick " + server
                                    + ", client tick " + client.get(m));
                    assertTrue(server >= 0 && server <= c.lengthTicks(),
                            c.name() + " " + m + " at tick " + server + " lies outside the clip, which is "
                                    + c.lengthTicks() + "t long");
                    checked++;
                }
            }
        }

        assertEquals(EXPECTED_MARKERS, checked,
                "the E4 asset carries 156 pose markers; a different total means one was added, lost or renamed");
    }

    @Test
    @DisplayName("the marker census is the documented 22/24/30/14/33/33")
    void markerCensusMatchesTheAsset() {
        Map<Marker, Integer> expected = new EnumMap<>(Marker.class);
        expected.put(Marker.TELEGRAPH, 22);
        expected.put(Marker.CHARGE, 24);
        expected.put(Marker.IMPACT, 30);
        expected.put(Marker.SECONDARY_IMPACT, 14);
        expected.put(Marker.RECOVERY, 33);
        expected.put(Marker.END, 33);

        Map<Marker, Integer> actual = new EnumMap<>(Marker.class);
        for (Marker m : Marker.values()) {
            actual.put(m, 0);
        }
        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            for (Marker m : Marker.values()) {
                if (markerTick(c, m) != WardenDragonTimings.ABSENT) {
                    actual.merge(m, 1, Integer::sum);
                }
            }
        }

        assertEquals(expected, actual, "the marker census has changed; see EXPORT_MAPPING.md §12");
        assertEquals(EXPECTED_MARKERS, actual.values().stream().mapToInt(Integer::intValue).sum(),
                "the census no longer totals 156");
    }

    @Test
    @DisplayName("markers within a clip strictly increase, share no tick, and END closes the clip")
    void markersAreStrictlyOrderedWithinEachClip() {
        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            int previous = -1;
            Marker previousMarker = null;
            for (Marker m : Marker.values()) {
                int t = markerTick(c, m);
                if (t == WardenDragonTimings.ABSENT) {
                    continue;
                }
                // Strict, not merely non-decreasing: two markers on one tick would collapse IMPACT and
                // SECONDARY_IMPACT into a single damage application, or let RECOVERY open on the impact tick.
                assertTrue(t > previous, c.name() + " has " + m + " at tick " + t + " which does not follow "
                        + previousMarker + " at tick " + previous + "; rounding must never reorder or collide");
                previous = t;
                previousMarker = m;
            }

            if (c.hasMarkers()) {
                assertEquals(c.lengthTicks(), c.end(),
                        c.name() + " END is at tick " + c.end() + " but the clip is " + c.lengthTicks()
                                + "t long; END is the release of the state and must be the final frame");
                assertTrue(c.hasRecovery(), c.name() + " carries markers but no RECOVERY, and the state machine "
                        + "relies on RECOVERY unconditionally to open the punish window");
            }
        }
    }

    /**
     * A looping clip that carried an {@code IMPACT} would re-apply damage on every pass of the cycle, so loop policy
     * and marker absence are the same claim checked from both ends: the ten marker-less clips are exactly the eight
     * cycling ones plus the two locomotion transitions, and the remaining 33 all carry markers.
     */
    @Test
    @DisplayName("no looping clip carries a marker, and exactly ten clips are marker-less")
    void loopingClipsCarryNoMarkers() throws IOException {
        JsonObject anims = animations();
        Set<String> markerless = new TreeSet<>();

        for (WardenDragonTimings.Clip c : WardenDragonTimings.all()) {
            boolean anyMarker = false;
            for (Marker m : Marker.values()) {
                anyMarker |= markerTick(c, m) != WardenDragonTimings.ABSENT;
            }
            assertEquals(c.hasMarkers(), anyMarker,
                    c.name() + " hasMarkers() says " + c.hasMarkers() + " but the fields say " + anyMarker);

            if (c.loop()) {
                assertFalse(anyMarker, c.name() + " loops and carries markers, so every marker would re-fire on "
                        + "every pass of the cycle - damage would be re-applied indefinitely");
            }
            if (!anyMarker) {
                markerless.add(c.name());
                assertFalse(anims.getAsJsonObject(c.name()).has("timeline"),
                        c.name() + " has no server timing yet publishes a timeline to the client");
            }
        }

        Set<String> expectedMarkerless = new TreeSet<>(LOOPING);
        expectedMarkerless.addAll(MARKERLESS_ONE_SHOTS);
        assertEquals(expectedMarkerless, markerless,
                "the set of marker-less clips has changed; see EXPORT_MAPPING.md §7");
        assertEquals(33, EXPECTED_CLIPS - expectedMarkerless.size(), "33 marker-bearing clips is the documented count");
    }

    /**
     * The animation file now carries bone channels. The original contract ran the other way - no bones
     * until a renderable {@code .geo.json} existed to validate them against - because emitting
     * unvalidated rotation curves would have been inventing data. The geo exists (generated from the
     * same locked {@code .blend}, same rig census), so the channels are published and this suite's half
     * of the claim is that every clip carries them. The deep half - every animated bone exists in the
     * geo, every keyframe lies inside its clip - is {@link WardenDragonGeoModelTest}'s business, because
     * it needs both files open at once.
     */
    @Test
    @DisplayName("every clip carries bone channels")
    void boneChannelsArePublished() throws IOException {
        JsonObject anims = animations();
        for (String name : anims.keySet()) {
            JsonObject clip = anims.getAsJsonObject(name);
            assertTrue(clip.has("bones"), name + " carries no `bones` block. The clip would load and "
                    + "fire every event on its authored tick but never move; regenerate with "
                    + "wd_mc_bones.py + wd_mc_assemble.py rather than hand-authoring rotation curves.");
            assertFalse(clip.getAsJsonObject("bones").entrySet().isEmpty(),
                    name + " publishes an empty `bones` block");
        }
        assertTrue(WardenDragonTimings.ABSENT < 0,
                "ABSENT must never be a legal tick, and tick 0 is legal, so it has to be negative");
        assertEquals(30, WardenDragonTimings.SOURCE_FPS, "the source is authored at 30 fps");
        assertFalse(WardenDragonTimings.SOURCE_SHA256.isBlank(),
                "the table must record which .blend it was measured from");
    }

    /**
     * Every clip name the entity references must be a real clip. GeckoLib resolves an animation name by
     * map lookup at play time, so a typo is not a compile error and not a load error - it is a silent
     * failure the first time that attack is used in a fight. The entity is read as text rather than
     * loaded, because loading it would drag in Minecraft; {@code BloomCoreLifecycleTest} reads its own
     * subject the same way.
     */
    @Test
    @DisplayName("every clip name the entity references exists in the table")
    void entityReferencesOnlyRealClips() throws IOException {
        Path source = Path.of("src", "main", "java", "com", "ember", "duality", "wardendragon",
                "WardenDragonEntity.java");
        assertTrue(Files.isRegularFile(source), "the entity source is missing: " + source.toAbsolutePath());
        String raw = Files.readString(source, StandardCharsets.UTF_8);

        Matcher m = Pattern.compile("\"(WD_[A-Z0-9_]+)\"").matcher(raw);
        Set<String> referenced = new TreeSet<>();
        while (m.find()) {
            referenced.add(m.group(1));
        }

        assertFalse(referenced.isEmpty(), "the entity references no clips at all, which cannot be right");
        for (String clip : referenced) {
            assertTrue(WardenDragonTimings.has(clip), "WardenDragonEntity plays `" + clip
                    + "`, which is not one of the 43 canonical clips - GeckoLib would fail this lookup "
                    + "silently at play time, not at load time");
        }
    }
}
