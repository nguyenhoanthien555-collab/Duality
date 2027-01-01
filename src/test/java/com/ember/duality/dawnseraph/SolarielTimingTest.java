package com.ember.duality.dawnseraph;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SolarielTimingTest {
    private static final Path CLIPS = Path.of(
            "src/main/resources/assets/duality/animations/entity/dawn_seraph.animation.json");

    @Test
    void releaseKeysAlignWithDamageAndHaveRecovery() throws IOException {
        JsonObject clips = JsonParser.parseString(Files.readString(CLIPS)).getAsJsonObject()
                .getAsJsonObject("animations");
        check(clips, "sweep", SolarielTiming.SWEEP);
        check(clips, "thrust", SolarielTiming.THRUST);
        check(clips, "barrage", SolarielTiming.BARRAGE);
        check(clips, "ring", SolarielTiming.RING_CONTACT);
        check(clips, "cross", SolarielTiming.CROSS);
        check(clips, "judgment", SolarielTiming.FIRST_PULSE, SolarielTiming.JUDGMENT);
        check(clips, "rain", SolarielTiming.rainImpact(0), SolarielTiming.rainImpact(1),
                SolarielTiming.rainImpact(2));
        check(clips, "rain_final", SolarielTiming.rainImpact(0), SolarielTiming.rainImpact(1),
                SolarielTiming.rainImpact(2), SolarielTiming.rainImpact(3));
    }

    private static void check(JsonObject clips, String name, int... ticks) {
        JsonObject clip = clips.getAsJsonObject(name);
        JsonObject track = clip.getAsJsonObject("bones").getAsJsonObject("spear").getAsJsonObject("rotation");
        double end = clip.get("animation_length").getAsDouble();
        for (int tick : ticks) {
            double seconds = tick / 20.0;
            assertTrue(seconds < end, name);
            assertTrue(track.has(Double.toString(seconds)), name + " missing contact at " + tick);
            double angle = track.getAsJsonArray(Double.toString(seconds)).get(0).getAsDouble();
            assertTrue(angle > 0, name);
            for (String key : track.keySet()) {
                double offset = Math.abs(Double.parseDouble(key) - seconds);
                if (offset > 0 && offset <= 0.10) {
                    assertTrue(track.getAsJsonArray(key).get(0).getAsDouble() < angle, name);
                }
            }
        }
        assertEquals(0, track.getAsJsonArray(Double.toString(end)).get(0).getAsDouble(), 0.001);
    }

    @Test
    void preserveCascadeAndRingCountdownBoundaries() {
        assertArrayEquals(new int[]{20, 25, 32, 39},
                java.util.stream.IntStream.range(0, 4).map(SolarielTiming::rainImpact).toArray());
        assertEquals(6.0F, SolarielTiming.ringElapsed(SolarielTiming.RING_CONTACT));
        assertEquals(39.0F, SolarielTiming.ringElapsed(SolarielTiming.RING_DURATION));
        assertEquals(39.0F, SolarielTiming.ringElapsed(SolarielTiming.RING_DURATION + 1));
    }
}
