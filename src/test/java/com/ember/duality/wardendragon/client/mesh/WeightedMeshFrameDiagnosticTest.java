package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class WeightedMeshFrameDiagnosticTest {
    @Test
    void reportsObjectBoundsTrianglesAndAllMatrices() {
        WeightedMeshData mesh = mesh();
        WeightedMeshSnapshot snapshot = snapshot(mesh);
        List<Matrix4f> matrices = List.of(
                new Matrix4f(), new Matrix4f().translation(0, 1, 0),
                new Matrix4f().translation(0, 2, 0),
                new Matrix4f().translation(0, 3, 0),
                new Matrix4f().translation(0, 4, 0),
                new Matrix4f().translation(0, 5, 0),
                new Matrix4f().translation(0, 6, 0),
                new Matrix4f().translation(0, 7, 0),
                new Matrix4f().translation(0, 8, 0),
                new Matrix4f().translation(0, 9, 0),
                new Matrix4f().translation(0, 10, 0));
        SkinnedMesh skinned = new SkinnedMesh(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1});

        WeightedMeshFrameDiagnostic.Report report =
                WeightedMeshFrameDiagnostic.analyze(snapshot, matrices, skinned);

        assertEquals(11, report.bones().length);
        assertEquals(11, report.centralBones().length);
        assertEquals(1, report.wholeTriangles().triangles());
        assertEquals(0, report.wholeTriangles().zeroArea());
        assertEquals(0, report.wholeTriangles().oppositeNormals());
        assertEquals(0.0, report.bodyBounds().minX());
        assertEquals(1.0, report.bodyBounds().maxX());
        assertEquals(10.0f,
                report.centralBones()[10].translationY());
        assertEquals(16, report.bones()[0].matrix().length);
    }

    @Test
    void detectsCollapsedAndOppositelyOrientedTriangles() {
        WeightedMeshData mesh = mesh();
        WeightedMeshSnapshot snapshot = snapshot(mesh);
        List<Matrix4f> matrices = java.util.Collections.nCopies(11,
                new Matrix4f());
        SkinnedMesh collapsed = new SkinnedMesh(
                new float[] {0, 0, 0, 1, 0, 0, 2, 0, 0},
                new float[] {0, 0, -1, 0, 0, -1, 0, 0, -1});
        SkinnedMesh opposite = new SkinnedMesh(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, -1, 0, 0, -1, 0, 0, -1});

        WeightedMeshFrameDiagnostic.Report collapsedReport =
                WeightedMeshFrameDiagnostic.analyze(snapshot, matrices, collapsed);
        WeightedMeshFrameDiagnostic.Report oppositeReport =
                WeightedMeshFrameDiagnostic.analyze(snapshot, matrices, opposite);

        assertEquals(1, collapsedReport.bodyTriangles().zeroArea());
        assertEquals(1, oppositeReport.bodyTriangles().oppositeNormals());
        assertNotEquals(collapsedReport.bodyBounds().positionHash(),
                oppositeReport.bodyBounds().positionHash());
    }

    private static WeightedMeshSnapshot snapshot(WeightedMeshData mesh) {
        Map<String, String> digests = Map.of("fixture", "0".repeat(64));
        return new WeightedMeshSnapshot(1, "full", false, mesh,
                new WardenDragonG1ModelFactory.SkeletonContract(
                        parents(mesh.boneNames())),
                Map.of("WD_Body", new WeightedMeshSnapshot.ObjectRange(0, 3, 0, 1)),
                digests, new byte[32]);
    }

    private static Map<String, String> parents(String[] names) {
        Map<String, String> parents = new LinkedHashMap<>();
        parents.put(names[0], null);
        for (int index = 1; index < names.length; index++) {
            parents.put(names[index], names[index - 1]);
        }
        return parents;
    }

    private static WeightedMeshData mesh() {
        String[] bones = {
                "ROOT", "CTRL_Body", "DEF_Spine_01", "DEF_Spine_02",
                "DEF_Spine_03", "DEF_Spine_04", "DEF_Spine_05",
                "DEF_Spine_06", "DEF_Neck_01", "DEF_Head", "DEF_Jaw"
        };
        float[] inverseBind = new float[bones.length * 16];
        for (int bone = 0; bone < bones.length; bone++) {
            new Matrix4f().get(inverseBind, bone * 16);
        }
        return new WeightedMeshData(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1},
                new float[] {0, 0, 0, 0, 0, 0}, new int[] {0, 1, 2},
                new int[] {0, 1, 2, 3}, new int[] {0, 0, 0},
                new float[] {1, 1, 1}, inverseBind, bones);
    }
}
