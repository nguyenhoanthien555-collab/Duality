package com.ember.duality.dawnseraph;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Contract test locking all 7 sculpted v4.0.0 {@code duality_v4} {@code poly_mesh} GeckoLib models:
 * zero Bedrock cubes, zero rest rotations, valid poly indices/UV bounds, old cube geos removed,
 * and every animated bone name present in its sculpted rig.
 */
class V4PolyMeshContractTest {

    private static final Path RESOURCES = Path.of("src/main/resources/assets");

    private record Spec(String geoRel, String animRel) {}

    private static final List<Spec> SPECS = List.of(
            new Spec("duality_v4/geo/entity/dawn_seraph.geo.json", "duality/animations/entity/dawn_seraph.animation.json"),
            new Spec("duality_v4/geo/entity/solar_pylon.geo.json", "duality/animations/entity/solar_pylon.animation.json"),
            new Spec("duality_v4/geo/entity/elemental_wisp.geo.json", "duality/animations/entity/elemental_wisp.animation.json"),
            new Spec("duality_v4/geo/entity/umbral_stalker.geo.json", "duality/animations/entity/umbral_stalker.animation.json"),
            new Spec("duality_v4/geo/entity/solar_sentinel.geo.json", "duality/animations/entity/solar_sentinel.animation.json"),
            new Spec("duality_v4/geo/entity/astral_acolyte.geo.json", "duality/animations/entity/astral_acolyte.animation.json"),
            new Spec("duality_v4/geo/item/equinox_staff_scythe.geo.json", "duality/animations/item/equinox_staff_scythe.animation.json"),
            new Spec("duality_v4/geo/block/equinox_forge.geo.json", "duality/animations/block/equinox_forge.animation.json")
    );

    @Test
    void allSevenV4ModelsUseValidSculptedPolyMeshWithZeroCubesAndMatchingAnimBones() throws Exception {
        for (Spec spec : SPECS) {
            Path geoPath = RESOURCES.resolve(spec.geoRel());
            assertTrue(Files.isRegularFile(geoPath), "Missing sculpted poly_mesh geo: " + geoPath);

            // Ensure old cube file in duality/ namespace was removed
            String oldGeoRel = spec.geoRel().replace("duality_v4/", "duality/");
            assertFalse(Files.exists(RESOURCES.resolve(oldGeoRel)), "Stale cube geo still exists: " + oldGeoRel);

            JsonObject root = JsonParser.parseString(Files.readString(geoPath)).getAsJsonObject();
            assertEquals("1.12.0", root.get("format_version").getAsString(), spec.geoRel());

            JsonObject geom = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject desc = geom.getAsJsonObject("description");
            double texW = desc.get("texture_width").getAsDouble();
            double texH = desc.get("texture_height").getAsDouble();
            assertTrue(texW > 0 && texH > 0, spec.geoRel());

            Set<String> boneNames = new HashSet<>();
            int totalTris = 0;
            for (JsonElement be : geom.getAsJsonArray("bones")) {
                JsonObject bone = be.getAsJsonObject();
                String name = bone.get("name").getAsString();
                boneNames.add(name);
                assertFalse(bone.has("cubes"), spec.geoRel() + " bone " + name + " must not carry Bedrock cubes");
                if (bone.has("rotation")) {
                    for (JsonElement rv : bone.getAsJsonArray("rotation")) {
                        assertEquals(0.0, rv.getAsDouble(), 1e-6, spec.geoRel() + " bone " + name + " rest rotation != 0");
                    }
                }
                if (bone.has("poly_mesh")) {
                    JsonObject pm = bone.getAsJsonObject("poly_mesh");
                    JsonArray pos = pm.getAsJsonArray("positions");
                    JsonArray norm = pm.getAsJsonArray("normals");
                    JsonArray uvs = pm.getAsJsonArray("uvs");
                    JsonArray polys = pm.getAsJsonArray("polys");
                    int vCount = pos.size() / 3;
                    int nCount = norm.size() / 3;
                    int uvCount = uvs.size() / 2;
                    for (int i = 0; i < uvs.size(); i += 2) {
                        double u = uvs.get(i).getAsDouble();
                        double v = uvs.get(i + 1).getAsDouble();
                        assertTrue(u >= 0.0 && u <= texW && v >= 0.0 && v <= texH,
                                spec.geoRel() + " UV out of bounds on " + name);
                    }
                    for (JsonElement pe : polys) {
                        JsonArray tri = pe.getAsJsonArray();
                        assertEquals(3, tri.size(), spec.geoRel() + " expected triangular poly on " + name);
                        for (JsonElement ve : tri) {
                            JsonArray idx = ve.getAsJsonArray();
                            assertTrue(idx.get(0).getAsInt() >= 0 && idx.get(0).getAsInt() < vCount);
                            assertTrue(idx.get(1).getAsInt() >= 0 && idx.get(1).getAsInt() < nCount);
                            assertTrue(idx.get(2).getAsInt() >= 0 && idx.get(2).getAsInt() < uvCount);
                        }
                    }
                    totalTris += polys.size();
                }
            }
            assertTrue(totalTris >= 400, spec.geoRel() + " expected rich sculpted mesh (>=400 tris), got " + totalTris);

            // Every bone referenced in animation JSON must exist in the sculpted rig
            Path animPath = RESOURCES.resolve(spec.animRel());
            JsonObject animRoot = JsonParser.parseString(Files.readString(animPath)).getAsJsonObject();
            JsonObject anims = animRoot.getAsJsonObject("animations");
            for (String clip : anims.keySet()) {
                JsonObject bonesObj = anims.getAsJsonObject(clip).getAsJsonObject("bones");
                if (bonesObj == null) continue;
                for (String ab : bonesObj.keySet()) {
                    assertTrue(boneNames.contains(ab),
                            spec.animRel() + " clip '" + clip + "' references missing bone '" + ab + "'");
                }
            }
        }
    }
}
