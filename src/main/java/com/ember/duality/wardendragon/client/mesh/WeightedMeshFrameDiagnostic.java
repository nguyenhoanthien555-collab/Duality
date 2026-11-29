package com.ember.duality.wardendragon.client.mesh;

import java.util.List;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/** Deterministic CPU-side evidence for one weighted render frame. */
public final class WeightedMeshFrameDiagnostic {
    private static final double AREA_EPSILON_SQUARED = 1.0e-16;
    private static final String[] CENTRAL_BONES = {
            "ROOT", "CTRL_Body", "DEF_Spine_01", "DEF_Spine_02",
            "DEF_Spine_03", "DEF_Spine_04", "DEF_Spine_05",
            "DEF_Spine_06", "DEF_Neck_01", "DEF_Head", "DEF_Jaw"
    };

    private WeightedMeshFrameDiagnostic() {}

    public static Report analyze(WeightedMeshSnapshot snapshot,
            List<? extends Matrix4fc> currentModelMatrices, SkinnedMesh skinned) {
        WeightedMeshData mesh = snapshot.mesh();
        if (currentModelMatrices.size() != mesh.boneCount()
                || skinned.vertexCount() != mesh.vertexCount()) {
            throw new IllegalArgumentException(
                    "Diagnostic inputs must match the weighted mesh");
        }
        WeightedMeshSnapshot.ObjectRange body = snapshot.requireObject("WD_Body");
        Bounds wholeBounds = bounds(skinned, 0, mesh.vertexCount());
        Bounds bodyBounds = bounds(skinned, body.vertexStart(), body.vertexEnd());
        TriangleAudit wholeTriangles = triangles(mesh, skinned, 0,
                mesh.indexCount() / 3);
        TriangleAudit bodyTriangles = triangles(mesh, skinned,
                body.triangleStart(), body.triangleEnd());
        BoneAudit[] bones = new BoneAudit[mesh.boneCount()];
        String[] names = mesh.boneNames();
        for (int bone = 0; bone < bones.length; bone++) {
            bones[bone] = bone(names[bone], currentModelMatrices.get(bone));
        }
        return new Report(snapshot.generation(), wholeBounds, bodyBounds,
                wholeTriangles, bodyTriangles, bones, centralBones(bones));
    }

    private static Bounds bounds(SkinnedMesh mesh, int start, int end) {
        if (start < 0 || end <= start || end > mesh.vertexCount()) {
            throw new IllegalArgumentException("Invalid diagnostic vertex range");
        }
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        long hash = 0xcbf29ce484222325L;
        for (int vertex = start; vertex < end; vertex++) {
            int component = vertex * 3;
            float x = mesh.position(component);
            float y = mesh.position(component + 1);
            float z = mesh.position(component + 2);
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                throw new IllegalArgumentException(
                        "Non-finite skinned position at vertex " + vertex);
            }
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
            hash = mix(hash, Float.floatToRawIntBits(x));
            hash = mix(hash, Float.floatToRawIntBits(y));
            hash = mix(hash, Float.floatToRawIntBits(z));
        }
        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ, hash);
    }

    private static TriangleAudit triangles(WeightedMeshData mesh,
            SkinnedMesh skinned, int startTriangle, int endTriangle) {
        int triangleCount = mesh.indexCount() / 3;
        if (startTriangle < 0 || endTriangle <= startTriangle
                || endTriangle > triangleCount) {
            throw new IllegalArgumentException("Invalid diagnostic triangle range");
        }
        long zeroArea = 0;
        long oppositeNormals = 0;
        double minimumAreaSquared = Double.POSITIVE_INFINITY;
        double minimumNormalDot = Double.POSITIVE_INFINITY;
        Vector3f ab = new Vector3f();
        Vector3f ac = new Vector3f();
        Vector3f face = new Vector3f();
        for (int triangle = startTriangle; triangle < endTriangle; triangle++) {
            int packed = triangle * 3;
            int first = mesh.index(packed);
            int second = mesh.index(packed + 1);
            int third = mesh.index(packed + 2);
            vector(skinned, second, ab).sub(vector(skinned, first, new Vector3f()));
            vector(skinned, third, ac).sub(vector(skinned, first, new Vector3f()));
            ab.cross(ac, face);
            double areaSquared = face.lengthSquared();
            minimumAreaSquared = Math.min(minimumAreaSquared, areaSquared);
            if (areaSquared <= AREA_EPSILON_SQUARED) {
                zeroArea++;
                continue;
            }
            face.normalize();
            double dot = normalDot(skinned, first, second, third, face);
            minimumNormalDot = Math.min(minimumNormalDot, dot);
            if (dot < 0.0) {
                oppositeNormals++;
            }
        }
        if (minimumNormalDot == Double.POSITIVE_INFINITY) {
            minimumNormalDot = Double.NaN;
        }
        return new TriangleAudit(endTriangle - startTriangle, zeroArea,
                oppositeNormals, minimumAreaSquared, minimumNormalDot);
    }

    private static Vector3f vector(SkinnedMesh mesh, int vertex, Vector3f result) {
        int component = vertex * 3;
        return result.set(mesh.position(component), mesh.position(component + 1),
                mesh.position(component + 2));
    }

    private static double normalDot(SkinnedMesh mesh, int first, int second,
            int third, Vector3f face) {
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (int vertex : new int[] {first, second, third}) {
            int component = vertex * 3;
            x += mesh.normal(component);
            y += mesh.normal(component + 1);
            z += mesh.normal(component + 2);
        }
        double length = Math.sqrt(x * x + y * y + z * z);
        if (!Double.isFinite(length) || length <= 1.0e-12) {
            return Double.NaN;
        }
        return face.x * x / length + face.y * y / length + face.z * z / length;
    }

    private static BoneAudit bone(String name, Matrix4fc matrix) {
        Matrix4f copy = new Matrix4f(matrix);
        if (!copy.isFinite()) {
            throw new IllegalArgumentException(
                    "Non-finite tracked matrix for bone '" + name + "'");
        }
        float[] values = new float[16];
        copy.get(values);
        return new BoneAudit(name, new Matrix3f(copy).determinant(), copy.m30(),
                copy.m31(), copy.m32(), matrixHash(values), values);
    }

    private static BoneAudit[] centralBones(BoneAudit[] bones) {
        BoneAudit[] result = new BoneAudit[CENTRAL_BONES.length];
        for (int expected = 0; expected < CENTRAL_BONES.length; expected++) {
            for (BoneAudit bone : bones) {
                if (bone.name().equals(CENTRAL_BONES[expected])) {
                    result[expected] = bone;
                    break;
                }
            }
            if (result[expected] == null) {
                throw new IllegalArgumentException(
                        "Missing central diagnostic bone '"
                                + CENTRAL_BONES[expected] + "'");
            }
        }
        return result;
    }

    private static long matrixHash(float[] values) {
        long hash = 0xcbf29ce484222325L;
        for (float value : values) {
            hash = mix(hash, Float.floatToRawIntBits(value));
        }
        return hash;
    }

    private static long mix(long hash, int value) {
        return (hash ^ (value & 0xffffffffL)) * 0x100000001b3L;
    }

    public record Report(long generation, Bounds wholeBounds, Bounds bodyBounds,
            TriangleAudit wholeTriangles, TriangleAudit bodyTriangles,
            BoneAudit[] bones, BoneAudit[] centralBones) {
        public Report {
            bones = bones.clone();
            centralBones = centralBones.clone();
        }

        @Override
        public BoneAudit[] bones() {
            return bones.clone();
        }

        @Override
        public BoneAudit[] centralBones() {
            return centralBones.clone();
        }
    }

    public record Bounds(double minX, double minY, double minZ, double maxX,
            double maxY, double maxZ, long positionHash) {}

    public record TriangleAudit(int triangles, long zeroArea,
            long oppositeNormals, double minimumAreaSquared,
            double minimumNormalDot) {}

    public record BoneAudit(String name, float determinant, float translationX,
            float translationY, float translationZ, long matrixHash,
            float[] matrix) {
        public BoneAudit {
            matrix = matrix.clone();
        }

        @Override
        public float[] matrix() {
            return matrix.clone();
        }
    }
}
