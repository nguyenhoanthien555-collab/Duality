package com.ember.duality.entity.mob;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guarantees every v4 mob and boss ships smooth multi-keyframe locomotion (walk/move/fly)
 * and idle clips whose animated bones match their duality_v4 .geo.json rigs exactly.
 */
class V4LocomotionAnimationTest {

    private static final Path ANIM_DIR = Path.of("src/main/resources/assets/duality/animations/entity");
    private static final Path GEO_DIR = Path.of("src/main/resources/assets/duality_v4/geo/entity");

    @Test
    void allV4EntitiesHaveSmoothLoopingLocomotionAndValidBones() throws Exception {
        Map<String, String> requiredLocomotion = Map.of(
                "solar_sentinel", "walk",
                "umbral_stalker", "walk",
                "astral_acolyte", "move",
                "elemental_wisp", "fly",
                "dawn_seraph", "fly"
        );

        for (Map.Entry<String, String> entry : requiredLocomotion.entrySet()) {
            String entity = entry.getKey();
            String moveClip = entry.getValue();
            Set<String> rigBones = loadRigBones(GEO_DIR.resolve(entity + ".geo.json"));
            JsonObject anims = JsonParser.parseString(Files.readString(ANIM_DIR.resolve(entity + ".animation.json")))
                    .getAsJsonObject().getAsJsonObject("animations");

            assertTrue(anims.has("idle"), entity + " missing idle clip");
            assertTrue(anims.has(moveClip), entity + " missing locomotion clip " + moveClip);

            for (String clipName : Set.of("idle", moveClip)) {
                JsonObject clip = anims.getAsJsonObject(clipName);
                assertTrue(clip.has("loop") && clip.get("loop").getAsBoolean(),
                        entity + "." + clipName + " must loop");
                JsonObject bones = clip.getAsJsonObject("bones");
                assertTrue(bones.size() >= 8, entity + "." + clipName + " should animate full rig");
                int maxKfs = 0;
                for (String boneName : bones.keySet()) {
                    assertTrue(rigBones.contains(boneName),
                            entity + "." + clipName + " animates missing bone " + boneName);
                    JsonObject ch = bones.getAsJsonObject(boneName);
                    for (String prop : ch.keySet()) {
                        if (ch.get(prop).isJsonObject()) {
                            maxKfs = Math.max(maxKfs, ch.getAsJsonObject(prop).size());
                        }
                    }
                }
                assertTrue(maxKfs >= 20,
                        entity + "." + clipName + " needs dense smooth keyframes (>=20), found " + maxKfs);
            }
        }
    }

    private static Set<String> loadRigBones(Path geoPath) throws Exception {
        Set<String> out = new HashSet<>();
        for (JsonElement el : JsonParser.parseString(Files.readString(geoPath))
                .getAsJsonObject().getAsJsonArray("minecraft:geometry")
                .get(0).getAsJsonObject().getAsJsonArray("bones")) {
            out.add(el.getAsJsonObject().get("name").getAsString());
        }
        return out;
    }
}
