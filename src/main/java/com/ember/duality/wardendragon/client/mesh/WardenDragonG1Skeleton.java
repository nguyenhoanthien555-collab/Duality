package com.ember.duality.wardendragon.client.mesh;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Loads the immutable bundled G1 skeleton contract used by the factory. */
public final class WardenDragonG1Skeleton {
    private static final String GEO_RESOURCE =
            "/assets/duality_warden_dragon/geo/entity/warden_dragon.geo.json";
    private static final WardenDragonG1ModelFactory.SkeletonContract CONTRACT = load();

    private WardenDragonG1Skeleton() {}

    public static WardenDragonG1ModelFactory.SkeletonContract contract() {
        return CONTRACT;
    }

    private static WardenDragonG1ModelFactory.SkeletonContract load() {
        try (InputStream stream = WardenDragonG1Skeleton.class
                .getResourceAsStream(GEO_RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException(
                        "Bundled Warden Dragon G1 skeleton is missing");
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(
                    stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray geometries = root.getAsJsonArray("minecraft:geometry");
            if (geometries == null || geometries.size() != 1) {
                throw new IllegalStateException(
                        "Bundled Warden Dragon G1 geo must contain one geometry");
            }
            JsonArray bones = geometries.get(0).getAsJsonObject()
                    .getAsJsonArray("bones");
            if (bones == null || bones.size() != 111) {
                throw new IllegalStateException(
                        "Bundled Warden Dragon G1 geo must contain 111 bones");
            }
            Map<String, String> parents = new LinkedHashMap<>();
            Map<String, float[]> pivots = new LinkedHashMap<>();
            for (JsonElement element : bones) {
                JsonObject bone = element.getAsJsonObject();
                String name = bone.get("name").getAsString();
                String parent = bone.has("parent")
                        ? bone.get("parent").getAsString() : null;
                JsonArray pivot = bone.getAsJsonArray("pivot");
                if (pivot == null || pivot.size() != 3) {
                    throw new IllegalStateException(
                            "Malformed bundled pivot for bone '" + name + "'");
                }
                parents.put(name, parent);
                pivots.put(name, new float[] {-pivot.get(0).getAsFloat(),
                        pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat()});
            }
            return WardenDragonG1ModelFactory.SkeletonContract
                    .withBakedPivots(parents, pivots);
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
