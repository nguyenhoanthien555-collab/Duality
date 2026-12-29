package com.ember.duality.wardendragon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins visual-side == hitbox-side == telegraph-side chiral alignment across all cardinal yaws.
 *
 * <p>The G1 weighted mesh has {@code DEF_Head} along +Z, {@code DEF_Arm1_L} at -X, and
 * {@code DEF_Arm1_R} at +X. Both renderers add {@code Axis.YP.rotationDegrees(180)} on top of
 * {@code GeoEntityRenderer}'s {@code 180 - yBodyRot}, producing a net rotation of {@code -yBodyRot}
 * around +Y. Under that transform:
 * <ul>
 *   <li>{@code DEF_Head (0, y, +21.4)} points along {@code Vec3.directionFromRotation(0, yBodyRot)}.</li>
 *   <li>{@code DEF_Arm1_L (-9, y, +13.2)} renders on the positive-yaw-offset side (+cross).</li>
 *   <li>{@code DEF_Arm1_R (+9, y, +13.2)} renders on the negative-yaw-offset side (-cross).</li>
 * </ul>
 * This test verifies that {@code WardenDragonAttack.axisOffsetDegrees()},
 * {@code WardenDragonHitVolume.axis(...)}, {@code WardenDragonAttackGoal}'s bearing convention,
 * and {@code ReactionShapes.arc(...)}'s angle mapping agree at 0, 90, 180 and 270 degrees.
 */
@DisplayName("Warden Dragon chiral L/R alignment")
class WardenDragonChiralAlignmentTest {

    private static final Path MESH = Path.of("src", "main", "resources", "assets",
            "duality_warden_dragon", "weighted_mesh", "entity", "warden_dragon.weighted_mesh.json");

    @Test
    void g1MeshBonesMatchFlippedAxisOffsetsAndTelegraphAtAllCardinalYaws() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(MESH, StandardCharsets.UTF_8))
                .getAsJsonObject();
        Vec3 head = findBonePivot(root.getAsJsonArray("bones"), "DEF_Head");
        Vec3 armL = findBonePivot(root.getAsJsonArray("bones"), "DEF_Arm1_L");
        Vec3 armR = findBonePivot(root.getAsJsonArray("bones"), "DEF_Arm1_R");

        assertTrue(head.z > 0.0, "G1 mesh faces +Z before applyRotations(+180)");
        assertTrue(armL.x < 0.0, "DEF_Arm1_L sits at -X in G1 model space");
        assertTrue(armR.x > 0.0, "DEF_Arm1_R sits at +X in G1 model space");

        assertEquals(45.0F, WardenDragonAttack.CLAW_L.axisOffsetDegrees());
        assertEquals(-45.0F, WardenDragonAttack.CLAW_R.axisOffsetDegrees());
        assertEquals(150.0F, WardenDragonAttack.HIND_CLAW_L.axisOffsetDegrees());
        assertEquals(-150.0F, WardenDragonAttack.HIND_CLAW_R.axisOffsetDegrees());
        assertEquals(120.0F, WardenDragonAttack.TAIL_SWEEP_L.axisOffsetDegrees());
        assertEquals(-120.0F, WardenDragonAttack.TAIL_SWEEP_R.axisOffsetDegrees());

        for (float yaw : new float[]{0.0F, 90.0F, 180.0F, 270.0F}) {
            Vec3 expectedForward = Vec3.directionFromRotation(0.0F, yaw);
            Vec3 renderedHead = rotateY(head, -yaw).normalize();
            double headFlatLen = Math.hypot(renderedHead.x, renderedHead.z);
            assertEquals(expectedForward.x, renderedHead.x / headFlatLen, 1.0e-5,
                    "rendered head X at yaw " + yaw);
            assertEquals(expectedForward.z, renderedHead.z / headFlatLen, 1.0e-5,
                    "rendered head Z at yaw " + yaw);

            // Check rendered arm side == hitbox axis side == telegraph arc axis side.
            assertChiralMatch(yaw, expectedForward, rotateY(armL, -yaw), WardenDragonAttack.CLAW_L);
            assertChiralMatch(yaw, expectedForward, rotateY(armR, -yaw), WardenDragonAttack.CLAW_R);

            // Rear _L/_R pairs must match the same signed cross-product side as their forelimb.
            double leftSign = Math.signum(crossXZ(expectedForward, rotateY(armL, -yaw)));
            double rightSign = Math.signum(crossXZ(expectedForward, rotateY(armR, -yaw)));
            assertEquals(leftSign, Math.signum(crossXZ(expectedForward,
                    WardenDragonHitVolume.axis(WardenDragonAttack.HIND_CLAW_L, yaw))));
            assertEquals(rightSign, Math.signum(crossXZ(expectedForward,
                    WardenDragonHitVolume.axis(WardenDragonAttack.HIND_CLAW_R, yaw))));
            assertEquals(leftSign, Math.signum(crossXZ(expectedForward,
                    WardenDragonHitVolume.axis(WardenDragonAttack.TAIL_SWEEP_L, yaw))));
            assertEquals(rightSign, Math.signum(crossXZ(expectedForward,
                    WardenDragonHitVolume.axis(WardenDragonAttack.TAIL_SWEEP_R, yaw))));

            // Telegraph ReactionShapes.arc angle formula matches Vec3.directionFromRotation exactly.
            for (WardenDragonAttack attack : new WardenDragonAttack[]{
                    WardenDragonAttack.CLAW_L, WardenDragonAttack.CLAW_R,
                    WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R,
                    WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R}) {
                Vec3 hitAxis = WardenDragonHitVolume.axis(attack, yaw);
                double arcRad = Math.toRadians(yaw + attack.axisOffsetDegrees() + 90.0D);
                assertEquals(hitAxis.x, Math.cos(arcRad), 1.0e-4,
                        attack + " telegraph X mismatch at yaw " + yaw);
                assertEquals(hitAxis.z, Math.sin(arcRad), 1.0e-4,
                        attack + " telegraph Z mismatch at yaw " + yaw);
            }
        }
    }

    private static void assertChiralMatch(float yaw, Vec3 forward, Vec3 renderedBone,
                                          WardenDragonAttack attack) {
        Vec3 hitAxis = WardenDragonHitVolume.axis(attack, yaw);
        double visualCross = crossXZ(forward, renderedBone);
        double hitCross = crossXZ(forward, hitAxis);
        assertEquals(Math.signum(visualCross), Math.signum(hitCross),
                attack + " visual side disagrees with hitbox side at yaw " + yaw);
        assertTrue(Math.signum(attack.axisOffsetDegrees()) == Math.signum(visualCross),
                attack + " axisOffsetDegrees sign disagrees with bearing sign at yaw " + yaw);
    }

    private static double crossXZ(Vec3 forward, Vec3 target) {
        return forward.x * target.z - forward.z * target.x;
    }

    /** Right-handed Y rotation matching JOML / Minecraft Axis.YP.rotationDegrees. */
    private static Vec3 rotateY(Vec3 v, float degrees) {
        double rad = Math.toRadians(degrees);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        return new Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    private static Vec3 findBonePivot(JsonArray bones, String name) {
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            if (name.equals(bone.get("name").getAsString())) {
                JsonArray p = bone.getAsJsonArray("tracked_rest_pivot_internal");
                return new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
            }
        }
        throw new AssertionError("Missing bone " + name);
    }
}
