package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import org.junit.jupiter.api.Test;

/**
 * The GPU path uploads {@code current * inverseBind} per bone; these tests pin
 * that {@code prepareSkinMatrices} computes exactly the matrices the CPU
 * skinner consumes, by skinning the same mesh both ways and comparing.
 */
class CpuLinearBlendSkinnerSkinMatrixTest {

    @Test
    void prepareSkinMatricesReproducesTheCpuSkinnedMesh() {
        WeightedMeshData mesh = testMesh();
        Matrix4f bone0 = new Matrix4f()
                .rotateY(0.7f).translate(1.0f, -0.5f, 2.0f);
        Matrix4f bone1 = new Matrix4f()
                .rotateX(-1.1f).scale(1.0f, 0.9f, 1.1f).translate(0.0f, 3.0f, 0.0f);
        Matrix4f[] current = new Matrix4f[] {bone0, bone1};

        SkinnedMesh skinned = CpuLinearBlendSkinner.skin(mesh, List.of(current));

        float[] destination = new float[mesh.boneCount() * 16];
        CpuLinearBlendSkinner.prepareSkinMatrices(mesh, current, destination);

        // Skin every vertex with the uploaded matrices alone - the operation
        // the shader performs - and compare against the CPU result.
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            int component = vertex * 3;
            Vector3f position = new Vector3f();
            Vector3f normal = new Vector3f();
            for (int influence = mesh.influenceStart(vertex);
                    influence < mesh.influenceEnd(vertex); influence++) {
                int bone = mesh.boneIndex(influence);
                float weight = mesh.weight(influence);
                Matrix4fc skin = new Matrix4f().set(destination, bone * 16);
                Vector3f skinnedPosition = new Vector3f(
                        mesh.position(component), mesh.position(component + 1),
                        mesh.position(component + 2));
                skin.transformPosition(skinnedPosition);
                position.add(skinnedPosition.mul(weight));
                Matrix3f skinNormal = new Matrix3f(skin).invert().transpose();
                Vector3f skinnedNormal = new Vector3f(
                        mesh.normal(component), mesh.normal(component + 1),
                        mesh.normal(component + 2));
                skinNormal.transform(skinnedNormal);
                normal.add(skinnedNormal.mul(weight));
            }
            normal.normalize();
            assertEquals(skinned.position(component), (double) position.x, 1.0e-5);
            assertEquals(skinned.position(component + 1), (double) position.y, 1.0e-5);
            assertEquals(skinned.position(component + 2), (double) position.z, 1.0e-5);
            assertEquals(skinned.normal(component), (double) normal.x, 1.0e-5);
            assertEquals(skinned.normal(component + 1), (double) normal.y, 1.0e-5);
            assertEquals(skinned.normal(component + 2), (double) normal.z, 1.0e-5);
        }
    }

    @Test
    void prepareSkinMatricesMatchesDirectJomlProduct() {
        WeightedMeshData mesh = testMesh();
        Matrix4f bone0 = new Matrix4f().rotateZ(0.3f).translate(4.0f, 5.0f, 6.0f);
        Matrix4f bone1 = new Matrix4f().rotateY(2.0f);
        Matrix4f[] current = new Matrix4f[] {bone0, bone1};

        float[] destination = new float[32];
        CpuLinearBlendSkinner.prepareSkinMatrices(mesh, current, destination);

        for (int bone = 0; bone < mesh.boneCount(); bone++) {
            float[] inverseBind = new float[16];
            mesh.copyInverseBindMatrix(bone, inverseBind);
            float[] expected = new float[16];
            new Matrix4f(current[bone])
                    .mul(new Matrix4f().set(inverseBind)).get(expected);
            float[] actual = new float[16];
            System.arraycopy(destination, bone * 16, actual, 0, 16);
            assertArrayEquals(expected, actual, "skin matrix of bone " + bone);
        }
    }

    @Test
    void prepareSkinMatricesValidatesLikeTheCpuPass() {
        WeightedMeshData mesh = testMesh();
        Matrix4f[] current = new Matrix4f[] {new Matrix4f(), new Matrix4f()};

        assertThrows(IllegalArgumentException.class, () ->
                CpuLinearBlendSkinner.prepareSkinMatrices(mesh, current,
                        new float[15]));
        assertThrows(IllegalArgumentException.class, () ->
                CpuLinearBlendSkinner.prepareSkinMatrices(mesh,
                        new Matrix4f[] {new Matrix4f()}, new float[32]));

        Matrix4f nonAffine = new Matrix4f();
        nonAffine.m23(0.5f);
        assertThrows(IllegalArgumentException.class, () ->
                CpuLinearBlendSkinner.prepareSkinMatrices(mesh,
                        new Matrix4f[] {nonAffine, new Matrix4f()},
                        new float[32]));

        Matrix4f nonFinite = new Matrix4f();
        nonFinite.m30(Float.NaN);
        assertThrows(IllegalArgumentException.class, () ->
                CpuLinearBlendSkinner.prepareSkinMatrices(mesh,
                        new Matrix4f[] {nonFinite, new Matrix4f()},
                        new float[32]));
    }

    private static WeightedMeshData testMesh() {
        // Two bones, three vertices: one influenced only by bone 0, one only
        // by bone 1, one blended across both.
        return new WeightedMeshData(
                new float[] {1.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.5f, 0.5f, 0.5f},
                new float[] {0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 0.0f,
                        0.5773503f, 0.5773503f, 0.5773503f},
                new float[] {0.0f, 0.0f, 1.0f, 0.0f, 0.25f, 0.75f},
                new int[] {0, 1, 2},
                new int[] {0, 1, 2, 4},
                new int[] {0, 1, 0, 1},
                new float[] {1.0f, 1.0f, 0.6f, 0.4f},
                new float[] {
                        1.0f, 0.0f, 0.0f, 0.0f,
                        0.0f, 1.0f, 0.0f, 0.0f,
                        0.0f, 0.0f, 1.0f, 0.0f,
                        0.0f, 0.0f, 0.0f, 1.0f,
                        0.9f, 0.0f, 0.2f, 0.0f,
                        0.0f, 0.8f, 0.0f, 0.0f,
                        -0.2f, 0.0f, 1.1f, 0.0f,
                        0.0f, 0.0f, 0.0f, 1.0f},
                new String[] {"b0", "b1"});
    }
}
