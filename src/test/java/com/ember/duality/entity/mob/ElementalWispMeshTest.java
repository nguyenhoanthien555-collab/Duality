package com.ember.duality.entity.mob;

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

class ElementalWispMeshTest {
    @Test
    void sevenDistinctSilhouettesShareOneRigAndStayWithinBudget() throws Exception {
        Path geo = Path.of("src/main/resources/assets/duality_v4/geo/entity");
        Set<String> upperWings = new HashSet<>();
        Set<String> expected = Set.of("core", "calyx", "wing_ul", "wing_ur", "wing_ll", "wing_lr",
                "orbit_a", "motes", "tail_0", "tail_1", "tail_2");
        for (String suffix : List.of("", "_water", "_ice", "_lightning", "_earth", "_nature", "_wind")) {
            Path file = geo.resolve("elemental_wisp" + suffix + ".geo.json");
            JsonArray bones = JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            Set<String> names = new HashSet<>();
            int triangles = 0;
            for (JsonElement element : bones) {
                JsonObject bone = element.getAsJsonObject();
                String name = bone.get("name").getAsString();
                assertTrue(names.add(name), name);
                JsonObject mesh = bone.getAsJsonObject("poly_mesh");
                if (name.equals("wing_ul")) {
                    assertTrue(upperWings.add(mesh.get("positions").toString()), file.toString());
                }
                triangles += mesh.getAsJsonArray("polys").size();
                assertFalse(mesh.getAsJsonArray("polys").size() == 0, name);
            }
            assertEquals(expected, names, file.toString());
            assertTrue(triangles <= 4500, file + " exceeded sculpted budget: " + triangles);
        }
        assertEquals(ElementalWispVariants.COUNT, upperWings.size());
    }
}
