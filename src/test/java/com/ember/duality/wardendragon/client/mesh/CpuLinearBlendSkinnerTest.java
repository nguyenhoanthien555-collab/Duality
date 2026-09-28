package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class CpuLinearBlendSkinnerTest {
    private static final float EPSILON = 1.0e-5f;

    @Test
    void restPoseIsIdentity() {
        WeightedMeshData mesh = mesh(
                new float[] {2, 3, 4}, new float[] {0, 1, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh,
                List.of(new Matrix4f()));

        assertFirstVector(new float[] {2, 3, 4}, result.positions());
        assertFirstVector(new float[] {0, 1, 0}, result.normals());
    }

    @Test
    void oneBoneTranslationAndRotationTransformPositionAndNormal() {
        WeightedMeshData mesh = mesh(
                new float[] {1, 0, 0}, new float[] {1, 0, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");
        Matrix4f current = new Matrix4f().translation(3, 4, 5)
                .rotateZ((float) (Math.PI / 2.0));

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh, List.of(current));

        assertFirstVector(new float[] {3, 5, 5}, result.positions());
        assertFirstVector(new float[] {0, 1, 0}, result.normals());
    }

    @Test
    void unequalTwoBoneBlendUsesBothWeights() {
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0}, new float[] {0, 1, 0},
                new int[] {0, 2}, new float[] {0.25f, 0.75f},
                identities(2), "left", "right");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh, List.of(
                new Matrix4f().translation(4, 0, 0),
                new Matrix4f().translation(0, 8, 0)));

        assertFirstVector(new float[] {1, 6, 0}, result.positions());
    }

    @Test
    void everyInfluenceInLongRangeContributes() {
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0}, new float[] {0, 0, 1},
                new int[] {0, 5},
                new float[] {0.1f, 0.15f, 0.2f, 0.25f, 0.3f},
                identities(5), "a", "b", "c", "d", "e");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh, List.of(
                new Matrix4f().translation(1, 0, 0),
                new Matrix4f().translation(2, 0, 0),
                new Matrix4f().translation(3, 0, 0),
                new Matrix4f().translation(4, 0, 0),
                new Matrix4f().translation(5, 0, 0)));

        assertEquals(3.5f, result.positions()[0], EPSILON);
    }

    @Test
    void inverseBindIsAppliedBeforeCurrentMatrix() {
        float[] inverseBind = matrixArray(new Matrix4f().translation(-2, 0, 0));
        WeightedMeshData mesh = mesh(
                new float[] {2, 0, 0}, new float[] {1, 0, 0},
                new int[] {0, 1}, new float[] {1}, inverseBind, "root");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh,
                List.of(new Matrix4f().rotateZ((float) (Math.PI / 2.0))));

        assertFirstVector(new float[] {0, 0, 0}, result.positions());
    }

    @Test
    void perInfluenceInverseTransposePrecedesNormalBlend() {
        float inverseSqrtTwo = (float) (1.0 / Math.sqrt(2.0));
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0},
                new float[] {inverseSqrtTwo, inverseSqrtTwo, 0},
                new int[] {0, 2}, new float[] {0.5f, 0.5f},
                identities(2), "x", "y");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh, List.of(
                new Matrix4f().scale(2, 1, 1),
                new Matrix4f().scale(1, 3, 1)));

        float length = (float) Math.sqrt(145.0);
        assertFirstVector(new float[] {9 / length, 8 / length, 0},
                result.normals());
    }

    @Test
    void nonUniformScaleUsesInverseTransposeForNormals() {
        float inverseSqrtTwo = (float) (1.0 / Math.sqrt(2.0));
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0},
                new float[] {inverseSqrtTwo, inverseSqrtTwo, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");

        SkinnedMesh result = CpuLinearBlendSkinner.skin(mesh,
                List.of(new Matrix4f().scale(2, 1, 1)));

        float inverseSqrtFive = (float) (1.0 / Math.sqrt(5.0));
        assertFirstVector(new float[] {inverseSqrtFive,
                2 * inverseSqrtFive, 0}, result.normals());
    }

    @Test
    void singularAndNonFiniteCurrentMatricesFail() {
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0}, new float[] {0, 1, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");

        assertThrows(IllegalArgumentException.class,
                () -> CpuLinearBlendSkinner.skin(mesh,
                        List.of(new Matrix4f().scale(0, 1, 1))));
        assertThrows(IllegalArgumentException.class,
                () -> CpuLinearBlendSkinner.skin(mesh,
                        List.of(new Matrix4f().m00(Float.NaN))));
        assertThrows(IllegalArgumentException.class,
                () -> CpuLinearBlendSkinner.skin(mesh,
                        List.of(new Matrix4f().m03(0.25f))));
    }

    @Test
    void opposingNormalInfluencesCannotProduceZeroNormal() {
        WeightedMeshData mesh = mesh(
                new float[] {0, 0, 0}, new float[] {1, 0, 0},
                new int[] {0, 2}, new float[] {0.5f, 0.5f},
                identities(2), "a", "b");

        assertThrows(IllegalArgumentException.class,
                () -> CpuLinearBlendSkinner.skin(mesh, List.of(
                        new Matrix4f(), new Matrix4f().rotateY((float) Math.PI))));
    }

    @Test
    void sequentialEntityPosesRemainIsolatedAcrossAtoBtoA() {
        WeightedMeshData mesh = mesh(
                new float[] {1, 2, 3}, new float[] {0, 1, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");
        Matrix4f poseA = new Matrix4f().translation(4, 0, 0);
        Matrix4f poseB = new Matrix4f().translation(0, 8, 0);

        SkinnedMesh firstA = CpuLinearBlendSkinner.skin(mesh, List.of(poseA));
        SkinnedMesh b = CpuLinearBlendSkinner.skin(mesh, List.of(poseB));
        SkinnedMesh secondA = CpuLinearBlendSkinner.skin(mesh, List.of(poseA));

        assertArrayEquals(firstA.positions(), secondA.positions(), 0.0f);
        assertArrayEquals(firstA.normals(), secondA.normals(), 0.0f);
        assertFalse(java.util.Arrays.equals(firstA.positions(), b.positions()));
    }

    @Test
    void reusableScratchMatchesFreshSkinningExactly() {
        WeightedMeshData mesh = mesh(
                new float[] {1, 2, 3}, new float[] {0, 1, 0},
                new int[] {0, 1}, new float[] {1}, identities(1), "root");
        CpuLinearBlendSkinner.Scratch scratch =
                new CpuLinearBlendSkinner.Scratch();
        Matrix4f firstPose = new Matrix4f().translation(4, 5, 6);
        Matrix4f secondPose = new Matrix4f().rotateY(0.75f);

        SkinnedMesh expected = CpuLinearBlendSkinner.skin(mesh,
                List.of(secondPose));
        CpuLinearBlendSkinner.skin(mesh, List.of(firstPose), scratch);
        SkinnedMesh reused = CpuLinearBlendSkinner.skin(mesh,
                List.of(secondPose), scratch);

        assertArrayEquals(expected.positions(), reused.positions(), 0.0f);
        assertArrayEquals(expected.normals(), reused.normals(), 0.0f);
    }

    private static void assertFirstVector(float[] expected, float[] actual) {
        assertArrayEquals(expected, new float[] {actual[0], actual[1], actual[2]}, EPSILON);
    }

    private static WeightedMeshData mesh(float[] positions, float[] normals,
            int[] offsets, float[] weights, float[] inverseBind, String... bones) {
        int[] boneIndices = new int[weights.length];
        if (bones.length > 1) {
            for (int influence = 0; influence < boneIndices.length; influence++) {
                boneIndices[influence] = influence;
            }
        }
        int sourceVertices = positions.length / 3;
        if (sourceVertices == 0) {
            throw new IllegalArgumentException("fixture requires at least one vertex");
        }
        float[] fixturePositions = new float[9];
        float[] fixtureNormals = new float[9];
        float[] fixtureUvs = new float[6];
        int[] fixtureOffsets = new int[4];
        int[] fixtureBoneIndices = new int[weights.length * 3];
        float[] fixtureWeights = new float[weights.length * 3];
        for (int vertex = 0; vertex < 3; vertex++) {
            int source = Math.min(vertex, sourceVertices - 1);
            System.arraycopy(positions, source * 3, fixturePositions, vertex * 3, 3);
            System.arraycopy(normals, source * 3, fixtureNormals, vertex * 3, 3);
            fixtureOffsets[vertex] = vertex * weights.length;
            System.arraycopy(boneIndices, 0, fixtureBoneIndices,
                    vertex * weights.length, weights.length);
            System.arraycopy(weights, 0, fixtureWeights,
                    vertex * weights.length, weights.length);
        }
        fixtureOffsets[3] = fixtureWeights.length;
        return new WeightedMeshData(fixturePositions, fixtureNormals, fixtureUvs,
                new int[] {0, 1, 2}, fixtureOffsets, fixtureBoneIndices,
                fixtureWeights, inverseBind, bones);
    }

    private static float[] identities(int count) {
        float[] matrices = new float[count * 16];
        for (int bone = 0; bone < count; bone++) {
            new Matrix4f().get(matrices, bone * 16);
        }
        return matrices;
    }

    private static float[] matrixArray(Matrix4f matrix) {
        float[] values = new float[16];
        return matrix.get(values);
    }
}

