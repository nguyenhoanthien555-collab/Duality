package com.ember.duality.wardendragon.client.mesh;

import java.util.List;
import java.util.Objects;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/** CPU linear-blend skinning for the packed G1 weighted-mesh contract. */
public final class CpuLinearBlendSkinner {
    private static final float AFFINE_EPSILON = 1.0e-6f;
    private static final float ZERO_NORMAL_EPSILON_SQUARED = 1.0e-12f;

    private CpuLinearBlendSkinner() {}

    /**
     * Applies {@code sum(weight * current * inverseBind)} to each position.
     * Normals use each influence's inverse-transpose skin matrix and are
     * normalized only after their weighted sum.
     */
    public static SkinnedMesh skin(WeightedMeshData mesh,
            List<? extends Matrix4fc> currentBoneMatrices) {
        return skin(mesh, currentBoneMatrices, new Scratch());
    }

    public static SkinnedMesh skin(WeightedMeshData mesh,
            List<? extends Matrix4fc> currentBoneMatrices, Scratch scratch) {
        Objects.requireNonNull(mesh, "mesh");
        Objects.requireNonNull(currentBoneMatrices, "currentBoneMatrices");
        Objects.requireNonNull(scratch, "scratch");
        if (currentBoneMatrices.size() != mesh.boneCount()) {
            throw new IllegalArgumentException("Expected " + mesh.boneCount()
                    + " current bone matrices, got " + currentBoneMatrices.size());
        }
        scratch.ensureCapacity(mesh);
        for (int bone = 0; bone < mesh.boneCount(); bone++) {
            prepareBone(mesh, bone, Objects.requireNonNull(
                    currentBoneMatrices.get(bone),
                    "currentBoneMatrices[" + bone + "]"), scratch);
        }
        return skinVertices(mesh, scratch);
    }

    static SkinnedMesh skin(WeightedMeshData mesh, Matrix4f[] currentBoneMatrices,
            Scratch scratch) {
        Objects.requireNonNull(mesh, "mesh");
        Objects.requireNonNull(currentBoneMatrices, "currentBoneMatrices");
        Objects.requireNonNull(scratch, "scratch");
        if (currentBoneMatrices.length != mesh.boneCount()) {
            throw new IllegalArgumentException("Expected " + mesh.boneCount()
                    + " current bone matrices, got " + currentBoneMatrices.length);
        }
        scratch.ensureCapacity(mesh);
        for (int bone = 0; bone < mesh.boneCount(); bone++) {
            prepareBone(mesh, bone, Objects.requireNonNull(
                    currentBoneMatrices[bone],
                    "currentBoneMatrices[" + bone + "]"), scratch);
        }
        return skinVertices(mesh, scratch);
    }

    /**
     * Computes {@code current * inverseBind} for every bone into a flat
     * column-major float array for the GPU path, applying the exact validation
     * {@link #prepareBone} applies to the CPU pass. The caller uploads the
     * result unchanged as the shader's {@code uSkinMatrices} uniform array.
     */
    static float[] prepareSkinMatrices(WeightedMeshData mesh,
            Matrix4f[] currentBoneMatrices, float[] destination) {
        return prepareSkinMatrices(mesh, currentBoneMatrices, destination,
                new Scratch());
    }

    static float[] prepareSkinMatrices(WeightedMeshData mesh,
            Matrix4f[] currentBoneMatrices, float[] destination,
            Scratch scratch) {
        Objects.requireNonNull(mesh, "mesh");
        Objects.requireNonNull(currentBoneMatrices, "currentBoneMatrices");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(scratch, "scratch");
        if (currentBoneMatrices.length != mesh.boneCount()) {
            throw new IllegalArgumentException("Expected " + mesh.boneCount()
                    + " current bone matrices, got " + currentBoneMatrices.length);
        }
        if (destination.length != mesh.boneCount() * 16) {
            throw new IllegalArgumentException("Destination must hold "
                    + mesh.boneCount() * 16 + " floats (was "
                    + destination.length + ")");
        }
        scratch.ensureCapacity(mesh);
        for (int bone = 0; bone < mesh.boneCount(); bone++) {
            Matrix4fc current = Objects.requireNonNull(currentBoneMatrices[bone],
                    "currentBoneMatrices[" + bone + "]");
            if (!current.isFinite()) {
                throw new IllegalArgumentException("Current matrix for bone " + bone
                        + " contains non-finite data");
            }
            requireAffine(current, "Current matrix for bone " + bone);
            mesh.copyInverseBindMatrix(bone, scratch.inverseBind);
            scratch.inverseMatrix.set(scratch.inverseBind);
            Matrix4f skin = scratch.skinProduct.set(current)
                    .mul(scratch.inverseMatrix);
            if (!skin.isFinite()) {
                throw new IllegalArgumentException("Skin matrix for bone " + bone
                        + " contains non-finite data");
            }
            requireAffine(skin, "Skin matrix for bone " + bone);
            float determinant = scratch.normalMatrices[bone].set(skin).determinant();
            if (!Float.isFinite(determinant) || determinant == 0.0f) {
                throw new IllegalArgumentException("Skin matrix for bone " + bone
                        + " is singular");
            }
            skin.get(destination, bone * 16);
        }
        return destination;
    }

    private static void prepareBone(WeightedMeshData mesh, int bone,
            Matrix4fc current, Scratch scratch) {
        if (!current.isFinite()) {
            throw new IllegalArgumentException("Current matrix for bone " + bone
                    + " contains non-finite data");
        }
        requireAffine(current, "Current matrix for bone " + bone);
        mesh.copyInverseBindMatrix(bone, scratch.inverseBind);
        scratch.inverseMatrix.set(scratch.inverseBind);
        Matrix4f skin = scratch.skinMatrices[bone].set(current)
                .mul(scratch.inverseMatrix);
        if (!skin.isFinite()) {
            throw new IllegalArgumentException("Skin matrix for bone " + bone
                    + " contains non-finite data");
        }
        requireAffine(skin, "Skin matrix for bone " + bone);
        Matrix3f normal = scratch.normalMatrices[bone].set(skin);
        float determinant = normal.determinant();
        if (!Float.isFinite(determinant) || determinant == 0.0f) {
            throw new IllegalArgumentException("Skin matrix for bone " + bone
                    + " is singular");
        }
        normal.invert().transpose();
        if (!normal.isFinite()) {
            throw new IllegalArgumentException("Normal matrix for bone " + bone
                    + " contains non-finite data");
        }
    }

    private static SkinnedMesh skinVertices(WeightedMeshData mesh, Scratch scratch) {
        float[] positions = scratch.positions;
        float[] normals = scratch.normals;
        Vector3f skinnedPosition = scratch.skinnedPosition;
        Vector3f skinnedNormal = scratch.skinnedNormal;
        Matrix4f[] skinMatrices = scratch.skinMatrices;
        Matrix3f[] normalMatrices = scratch.normalMatrices;

        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            int component = vertex * 3;
            float sourcePositionX = mesh.position(component);
            float sourcePositionY = mesh.position(component + 1);
            float sourcePositionZ = mesh.position(component + 2);
            float sourceNormalX = mesh.normal(component);
            float sourceNormalY = mesh.normal(component + 1);
            float sourceNormalZ = mesh.normal(component + 2);
            // The accumulators start at zero, exactly as skinnedPosition.zero() did.
            float skinnedPositionX = 0.0f;
            float skinnedPositionY = 0.0f;
            float skinnedPositionZ = 0.0f;
            float skinnedNormalX = 0.0f;
            float skinnedNormalY = 0.0f;
            float skinnedNormalZ = 0.0f;
            for (int influence = mesh.influenceStart(vertex);
                    influence < mesh.influenceEnd(vertex); influence++) {
                int bone = mesh.boneIndex(influence);
                float weight = mesh.weight(influence);
                // The influence transforms are inlined as the exact Math.fma chains of JOML
                // 1.10.5's Vector3f.mulPosition(Matrix4fc), Vector3f.mul(Matrix3fc, Vector3f)
                // and Vector3f.fma(float, Vector3fc) - same operands, same order, same
                // operations - so every result is bit-identical to the calls replaced. This
                // is the hot loop: it runs once per influence of every skinned vertex.
                Matrix4f skin = skinMatrices[bone];
                float transformedX = Math.fma(skin.m00(), sourcePositionX,
                        Math.fma(skin.m10(), sourcePositionY,
                                Math.fma(skin.m20(), sourcePositionZ, skin.m30())));
                float transformedY = Math.fma(skin.m01(), sourcePositionX,
                        Math.fma(skin.m11(), sourcePositionY,
                                Math.fma(skin.m21(), sourcePositionZ, skin.m31())));
                float transformedZ = Math.fma(skin.m02(), sourcePositionX,
                        Math.fma(skin.m12(), sourcePositionY,
                                Math.fma(skin.m22(), sourcePositionZ, skin.m32())));
                skinnedPositionX = Math.fma(weight, transformedX, skinnedPositionX);
                skinnedPositionY = Math.fma(weight, transformedY, skinnedPositionY);
                skinnedPositionZ = Math.fma(weight, transformedZ, skinnedPositionZ);
                Matrix3f normal = normalMatrices[bone];
                transformedX = Math.fma(normal.m00(), sourceNormalX,
                        Math.fma(normal.m10(), sourceNormalY, normal.m20() * sourceNormalZ));
                transformedY = Math.fma(normal.m01(), sourceNormalX,
                        Math.fma(normal.m11(), sourceNormalY, normal.m21() * sourceNormalZ));
                transformedZ = Math.fma(normal.m02(), sourceNormalX,
                        Math.fma(normal.m12(), sourceNormalY, normal.m22() * sourceNormalZ));
                skinnedNormalX = Math.fma(weight, transformedX, skinnedNormalX);
                skinnedNormalY = Math.fma(weight, transformedY, skinnedNormalY);
                skinnedNormalZ = Math.fma(weight, transformedZ, skinnedNormalZ);
            }
            // The tail keeps JOML's own vectors and checks: the finiteness, degenerate-normal
            // and normalize semantics are JOML's, not something to re-derive here.
            skinnedPosition.set(skinnedPositionX, skinnedPositionY, skinnedPositionZ);
            skinnedNormal.set(skinnedNormalX, skinnedNormalY, skinnedNormalZ);
            requireFinite(skinnedPosition, "position", vertex);
            requireFinite(skinnedNormal, "normal", vertex);
            float normalLengthSquared = skinnedNormal.lengthSquared();
            if (!Float.isFinite(normalLengthSquared)
                    || normalLengthSquared <= ZERO_NORMAL_EPSILON_SQUARED) {
                throw new IllegalArgumentException("Skinned normal for vertex " + vertex
                        + " is zero or non-finite");
            }
            skinnedNormal.normalize();
            positions[component] = skinnedPosition.x;
            positions[component + 1] = skinnedPosition.y;
            positions[component + 2] = skinnedPosition.z;
            normals[component] = skinnedNormal.x;
            normals[component + 1] = skinnedNormal.y;
            normals[component + 2] = skinnedNormal.z;
        }
        return SkinnedMesh.wrap(positions, normals);
    }

    public static final class Scratch {
        private Matrix4f[] skinMatrices = new Matrix4f[0];
        private Matrix3f[] normalMatrices = new Matrix3f[0];
        private float[] positions = new float[0];
        private float[] normals = new float[0];
        private final float[] inverseBind = new float[16];
        private final Matrix4f inverseMatrix = new Matrix4f();
        private final Matrix4f skinProduct = new Matrix4f();
        private final Vector3f skinnedPosition = new Vector3f();
        private final Vector3f skinnedNormal = new Vector3f();

        private void ensureCapacity(WeightedMeshData mesh) {
            if (skinMatrices.length != mesh.boneCount()) {
                skinMatrices = new Matrix4f[mesh.boneCount()];
                normalMatrices = new Matrix3f[mesh.boneCount()];
                for (int bone = 0; bone < mesh.boneCount(); bone++) {
                    skinMatrices[bone] = new Matrix4f();
                    normalMatrices[bone] = new Matrix3f();
                }
            }
            int components = mesh.vertexCount() * 3;
            if (positions.length != components) {
                positions = new float[components];
                normals = new float[components];
            }
        }
    }

    private static void requireAffine(Matrix4fc matrix, String name) {
        if (Math.abs(matrix.m03()) > AFFINE_EPSILON
                || Math.abs(matrix.m13()) > AFFINE_EPSILON
                || Math.abs(matrix.m23()) > AFFINE_EPSILON
                || Math.abs(matrix.m33() - 1.0f) > AFFINE_EPSILON) {
            throw new IllegalArgumentException(name + " must be affine");
        }
    }

    private static void requireFinite(Vector3f value, String kind, int vertex) {
        if (!value.isFinite()) {
            throw new IllegalArgumentException("Skinned " + kind + " for vertex "
                    + vertex + " contains non-finite data");
        }
    }
}

