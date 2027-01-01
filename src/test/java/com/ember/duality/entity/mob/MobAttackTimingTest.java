package com.ember.duality.entity.mob;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.ember.duality.entity.mob.MobAttackTiming.*;
import static org.junit.jupiter.api.Assertions.*;

class MobAttackTimingTest {
    private static JsonObject clip(String mob, String name) throws IOException {
        Path path = Path.of("src/main/resources/assets/duality/animations/entity", mob + ".animation.json");
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject()
                .getAsJsonObject("animations").getAsJsonObject(name);
    }

    private static double key(JsonObject action, String bone, String channel, int tick, int axis) {
        String time = Double.toString(tick / 20.0);
        JsonObject keys = action.getAsJsonObject("bones").getAsJsonObject(bone).getAsJsonObject(channel);
        assertTrue(keys.has(time), bone + " missing contact pose at tick " + tick);
        return keys.getAsJsonArray(time).get(axis).getAsDouble();
    }

    @Test
    void releaseAndStrikeFramesHaveAuthoredPoses() throws IOException {
        assertTrue(key(clip("elemental_wisp", "cast"), "core", "position", BOLT_RELEASE, 2) < -2);
        assertTrue(key(clip("elemental_wisp", "nova"), "core", "scale", NOVA, 0) > 1.2);
        assertTrue(key(clip("umbral_stalker", "slash"), "blade_arm_r", "rotation", SLASH, 0) < -20);
        assertTrue(key(clip("umbral_stalker", "rend"), "blade_arm_l", "rotation", REND_RELEASE, 0) < -20);
        assertTrue(key(clip("solar_sentinel", "sweep"), "lance", "rotation", SWEEP, 0) < -30);
        assertTrue(key(clip("solar_sentinel", "bash"), "shield", "rotation", BASH, 0) > 60);
        JsonObject charge = clip("solar_sentinel", "charge");
        assertTrue(key(charge, "lance", "rotation", JOUST_RELEASE, 0) < -60);
        assertTrue(key(charge, "lance", "rotation", JOUST_RELEASE + JOUST_DASH, 0) < -60);
        assertTrue(charge.get("animation_length").getAsDouble() * 20 > JOUST_RELEASE + JOUST_DASH);
    }

    @Test
    void staffPulsesAtWardAndAllThreeStarfallImpacts() throws IOException {
        JsonObject chant = clip("astral_acolyte", "chant");
        assertEquals(CHANT, chant.get("animation_length").getAsDouble() * 20, 1e-6);
        assertTrue(key(chant, "staff", "position", WARD_PULSE, 1) > 3);
        JsonObject starfall = clip("astral_acolyte", "starfall");
        for (int i = 0; i < 3; i++) {
            int tick = STARFALL + i * PILLAR_SPACING;
            assertTrue(key(starfall, "staff", "rotation", tick, 0) > 25);
        }
    }

    @Test
    void flightReachesItsEndpointOnTheFinalDamageTick() {
        for (int duration : new int[]{BOLT_FLIGHT, REND_FLIGHT}) {
            assertEquals(0f, progress(-1, duration));
            assertTrue(progress(duration - .25f, duration) < 1f);
            assertEquals(1f, progress(duration, duration));
            assertEquals(1f, progress(duration + 2, duration));
        }
    }
}
