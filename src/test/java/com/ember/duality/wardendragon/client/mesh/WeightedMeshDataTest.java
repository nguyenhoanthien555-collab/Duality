package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class WeightedMeshDataTest {
    @Test
    void constructorAndAccessorsAreDefensive() {
        float[] positions = {1, 2, 3, 1, 2, 3, 1, 2, 3};
        float[] normals = {0, 1, 0, 0, 1, 0, 0, 1, 0};
        float[] uvs = {0.25f, 0.75f, 0.25f, 0.75f, 0.25f, 0.75f};
        int[] indices = {0, 1, 2};
        int[] offsets = {0, 1, 2, 3};
        int[] bones = {0, 0, 0};
        float[] weights = {1, 1, 1};
        float[] inverseBind = identity();
        String[] names = {"root"};

        WeightedMeshData mesh = new WeightedMeshData(positions, normals, uvs,
                indices, offsets, bones, weights, inverseBind, names);
        positions[0] = 99;
        weights[0] = 0;
        inverseBind[0] = 99;
        names[0] = "changed";

        assertArrayEquals(new float[] {1, 2, 3, 1, 2, 3, 1, 2, 3},
                mesh.positions());
        assertArrayEquals(new float[] {1, 1, 1}, mesh.weights());
        assertEquals(1, mesh.inverseBindMatrices()[0]);
        assertArrayEquals(new String[] {"root"}, mesh.boneNames());
        assertEquals(220, mesh.packedPayloadBytes());

        float[] returned = mesh.positions();
        returned[0] = -5;
        assertNotEquals(returned[0], mesh.positions()[0]);
    }

    @Test
    void validatesWeightsOffsetsAndBoneIndices() {
        assertInvalid(new int[] {0, 0}, new int[0], new float[0]);
        assertInvalid(new int[] {1, 2}, new int[] {0, 0}, new float[] {0.5f, 0.5f});
        assertInvalid(new int[] {0, 1}, new int[] {0}, new float[] {0.9f});
        assertInvalid(new int[] {0, 1}, new int[] {0}, new float[] {0});
        assertInvalid(new int[] {0, 1}, new int[] {1}, new float[] {1});
        assertInvalid(new int[] {0, 2}, new int[] {0, 0},
                new float[] {Float.NaN, 1});
    }

    @Test
    void rejectsMalformedPackedArraysAndNonFiniteData() {
        assertThrows(IllegalArgumentException.class, () -> data(
                new float[] {1, 2}, new float[] {0, 1, 0}, new float[] {0, 0},
                new int[0], new int[] {0, 1}, new int[] {0}, new float[] {1},
                identity(), new String[] {"root"}));
        assertThrows(IllegalArgumentException.class, () -> data(
                new float[] {1, 2, 3}, new float[] {0, 1, 0}, new float[] {0, 0},
                new int[] {0, 0, 1}, new int[] {0, 1}, new int[] {0},
                new float[] {1}, identity(), new String[] {"root"}));
        float[] nonFiniteBind = identity();
        nonFiniteBind[7] = Float.POSITIVE_INFINITY;
        assertThrows(IllegalArgumentException.class, () -> data(
                new float[] {1, 2, 3}, new float[] {0, 1, 0}, new float[] {0, 0},
                new int[0], new int[] {0, 1}, new int[] {0}, new float[] {1},
                nonFiniteBind, new String[] {"root"}));
    }

    @Test
    void duplicatedSeamCornersRemainIndependentVertices() {
        WeightedMeshData mesh = data(
                new float[] {1, 0, 0, 1, 0, 0, 0, 0, 0},
                new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1},
                new float[] {0, 0, 1, 1, 0.5f, 0.5f}, new int[] {0, 1, 2},
                new int[] {0, 1, 2, 3}, new int[] {0, 1, 0},
                new float[] {1, 1, 1},
                identities(2), new String[] {"left", "right"});

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh, java.util.List.of(
                new Matrix4f().translation(1, 0, 0),
                new Matrix4f().translation(0, 2, 0)));

        assertArrayEquals(new float[] {2, 0, 0, 1, 2, 0, 1, 0, 0},
                result.positions(), 1.0e-6f);
        assertArrayEquals(new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1},
                result.normals(), 1.0e-6f);
    }

    private static void assertInvalid(int[] offsets, int[] bones, float[] weights) {
        assertThrows(IllegalArgumentException.class, () -> data(
                new float[] {0, 0, 0}, new float[] {0, 1, 0},
                new float[] {0, 0}, new int[0], offsets, bones, weights,
                identity(), new String[] {"root"}));
    }

    private static WeightedMeshData data(float[] positions, float[] normals,
            float[] uvs, int[] indices, int[] offsets, int[] bones,
            float[] weights, float[] inverseBind, String[] names) {
        return new WeightedMeshData(positions, normals, uvs, indices, offsets,
                bones, weights, inverseBind, names);
    }

    private static float[] identity() {
        return new Matrix4f().get(new float[16]);
    }

    private static float[] identities(int count) {
        float[] result = new float[count * 16];
        for (int index = 0; index < count; index++) {
            new Matrix4f().get(result, index * 16);
        }
        return result;
    }
}

