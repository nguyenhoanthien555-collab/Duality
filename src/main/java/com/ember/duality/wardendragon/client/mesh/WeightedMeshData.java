package com.ember.duality.wardendragon.client.mesh;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Immutable packed weighted-mesh data for the Warden Dragon G1 path.
 *
 * <p>Every vertex has three position floats, three normal floats, two UV
 * floats, and an explicit half-open range in the packed influence arrays.
 * Bone matrices are column-major 4x4 values, matching JOML. The future
 * generated-resource loader can populate these primitive arrays directly;
 * this class deliberately does not define a resource schema or parser.
 */
public final class WeightedMeshData {
    private static final float WEIGHT_SUM_EPSILON = 1.0e-6f;
    private static final float NORMAL_LENGTH_EPSILON = 1.0e-4f;
    private static final float AFFINE_EPSILON = 1.0e-6f;
    private static final int MAX_INFLUENCES = 8;

    private final float[] positions;
    private final float[] normals;
    private final float[] uvs;
    private final int[] indices;
    private final int[] influenceOffsets;
    private final int[] boneIndices;
    private final float[] weights;
    private final float[] inverseBindMatrices;
    private final String[] boneNames;

    public WeightedMeshData(float[] positions, float[] normals, float[] uvs,
            int[] indices, int[] influenceOffsets, int[] boneIndices,
            float[] weights, float[] inverseBindMatrices, String[] boneNames) {
        this.positions = copy(positions, "positions");
        this.normals = copy(normals, "normals");
        this.uvs = copy(uvs, "uvs");
        this.indices = copy(indices, "indices");
        this.influenceOffsets = copy(influenceOffsets, "influenceOffsets");
        this.boneIndices = copy(boneIndices, "boneIndices");
        this.weights = copy(weights, "weights");
        this.inverseBindMatrices = copy(inverseBindMatrices, "inverseBindMatrices");
        this.boneNames = copy(boneNames, "boneNames");
        validate();
    }

    public int vertexCount() {
        return positions.length / 3;
    }

    public int indexCount() {
        return indices.length;
    }

    public int boneCount() {
        return boneNames.length;
    }

    /** Exact bytes occupied by the packed primitive/string payload contents. */
    public long packedPayloadBytes() {
        long bytes = 4L * (positions.length + normals.length + uvs.length
                + indices.length + influenceOffsets.length + boneIndices.length
                + weights.length + inverseBindMatrices.length);
        for (String name : boneNames) {
            bytes += 2L * name.length();
        }
        return bytes;
    }

    public float[] positions() {
        return positions.clone();
    }

    public float[] normals() {
        return normals.clone();
    }

    public float[] uvs() {
        return uvs.clone();
    }

    public int[] indices() {
        return indices.clone();
    }

    public int[] influenceOffsets() {
        return influenceOffsets.clone();
    }

    public int[] boneIndices() {
        return boneIndices.clone();
    }

    public float[] weights() {
        return weights.clone();
    }

    public float[] inverseBindMatrices() {
        return inverseBindMatrices.clone();
    }

    public String[] boneNames() {
        return boneNames.clone();
    }

    String boneName(int bone) {
        return boneNames[bone];
    }

    float uv(int component) {
        return uvs[component];
    }

    int index(int index) {
        return indices[index];
    }

    float position(int component) {
        return positions[component];
    }

    float normal(int component) {
        return normals[component];
    }

    int influenceStart(int vertex) {
        return influenceOffsets[vertex];
    }

    int influenceEnd(int vertex) {
        return influenceOffsets[vertex + 1];
    }

    int boneIndex(int influence) {
        return boneIndices[influence];
    }

    float weight(int influence) {
        return weights[influence];
    }

    void copyInverseBindMatrix(int bone, float[] destination) {
        System.arraycopy(inverseBindMatrices, bone * 16, destination, 0, 16);
    }

    /** Package-private read-only array access for zero-overhead vertex emission loops. */
    float[] rawUvs() {
        return uvs;
    }

    int[] rawIndices() {
        return indices;
    }

    private void validate() {
        requireMultiple(positions.length, 3, "positions");
        int vertices = vertexCount();
        requireLength(normals.length, vertices * 3, "normals");
        requireLength(uvs.length, vertices * 2, "uvs");
        requireMultiple(indices.length, 3, "indices");
        requireLength(influenceOffsets.length, vertices + 1, "influenceOffsets");
        requireLength(weights.length, boneIndices.length, "weights");
        requireLength(inverseBindMatrices.length, boneNames.length * 16,
                "inverseBindMatrices");
        requireFinite(positions, "positions");
        requireFinite(normals, "normals");
        requireFinite(uvs, "uvs");
        requireFinite(weights, "weights");
        requireFinite(inverseBindMatrices, "inverseBindMatrices");
        if (vertices < 3) {
            throw invalid("mesh must contain at least three vertices");
        }
        if (indices.length == 0) {
            throw invalid("mesh must contain at least one triangle");
        }
        if (boneNames.length == 0) {
            throw invalid("mesh must contain at least one bone");
        }
        validateNormals(vertices);
        validateUvs(vertices);
        validateBones();
        validateTriangles(vertices);
        validateInfluences(vertices);
    }

    private void validateNormals(int vertices) {
        for (int vertex = 0; vertex < vertices; vertex++) {
            int component = vertex * 3;
            float x = normals[component];
            float y = normals[component + 1];
            float z = normals[component + 2];
            float lengthSquared = x * x + y * y + z * z;
            if (Math.abs(lengthSquared - 1.0f) > NORMAL_LENGTH_EPSILON) {
                throw invalid("normal for vertex " + vertex + " must have unit length");
            }
        }
    }

    private void validateUvs(int vertices) {
        for (int vertex = 0; vertex < vertices; vertex++) {
            int component = vertex * 2;
            if (uvs[component] < 0.0f || uvs[component] > 1.0f
                    || uvs[component + 1] < 0.0f || uvs[component + 1] > 1.0f) {
                throw invalid("UV for vertex " + vertex + " must be in [0, 1]");
            }
        }
    }

    private void validateBones() {
        Set<String> names = new HashSet<>();
        float[] values = new float[16];
        for (int bone = 0; bone < boneNames.length; bone++) {
            String name = boneNames[bone];
            if (name == null || name.isBlank()) {
                throw invalid("boneNames[" + bone + "] must not be blank");
            }
            if (!names.add(name)) {
                throw invalid("duplicate bone name '" + name + "'");
            }
            System.arraycopy(inverseBindMatrices, bone * 16, values, 0, 16);
            Matrix4f matrix = new Matrix4f().set(values);
            requireAffine(matrix, "inverse bind matrix for bone " + bone);
            float determinant = new Matrix3f(matrix).determinant();
            if (!Float.isFinite(determinant) || determinant == 0.0f) {
                throw invalid("inverse bind matrix for bone " + bone + " is singular");
            }
        }
    }

    private void validateTriangles(int vertices) {
        for (int triangle = 0; triangle < indices.length; triangle += 3) {
            int first = indices[triangle];
            int second = indices[triangle + 1];
            int third = indices[triangle + 2];
            for (int index : new int[] {first, second, third}) {
                if (index < 0 || index >= vertices) {
                    throw invalid("index " + index + " is outside vertex range [0, "
                            + vertices + ")");
                }
            }
            if (first == second || second == third || third == first) {
                throw invalid("triangle " + (triangle / 3) + " is degenerate");
            }
        }
    }

    private void validateInfluences(int vertices) {
        if (influenceOffsets[0] != 0) {
            throw invalid("influenceOffsets must start at zero");
        }
        if (influenceOffsets[vertices] != weights.length) {
            throw invalid("last influence offset must equal influence count");
        }
        for (int vertex = 0; vertex < vertices; vertex++) {
            int start = influenceOffsets[vertex];
            int end = influenceOffsets[vertex + 1];
            if (start < 0 || end <= start || end > weights.length) {
                throw invalid("vertex " + vertex
                        + " must have a non-empty ordered influence range");
            }
            int influenceCount = end - start;
            if (influenceCount > MAX_INFLUENCES) {
                throw invalid("vertex " + vertex + " has " + influenceCount
                        + " influences; maximum is " + MAX_INFLUENCES);
            }
            Set<Integer> usedBones = new HashSet<>();
            float sum = 0.0f;
            for (int influence = start; influence < end; influence++) {
                int bone = boneIndices[influence];
                float weight = weights[influence];
                if (bone < 0 || bone >= boneNames.length) {
                    throw invalid("bone index " + bone + " at influence "
                            + influence + " is outside the bone table");
                }
                if (!usedBones.add(bone)) {
                    throw invalid("vertex " + vertex + " repeats bone index " + bone);
                }
                if (!(weight > 0.0f)) {
                    throw invalid("weight at influence " + influence
                            + " must be positive");
                }
                sum += weight;
            }
            if (!Float.isFinite(sum)
                    || Math.abs(sum - 1.0f) > WEIGHT_SUM_EPSILON) {
                throw invalid("weights for vertex " + vertex
                        + " must sum to 1 (was " + sum + ")");
            }
        }
    }

    private static void requireAffine(Matrix4f matrix, String name) {
        if (Math.abs(matrix.m03()) > AFFINE_EPSILON
                || Math.abs(matrix.m13()) > AFFINE_EPSILON
                || Math.abs(matrix.m23()) > AFFINE_EPSILON
                || Math.abs(matrix.m33() - 1.0f) > AFFINE_EPSILON) {
            throw invalid(name + " must be affine");
        }
    }

    private static float[] copy(float[] values, String name) {
        return Objects.requireNonNull(values, name).clone();
    }

    private static int[] copy(int[] values, String name) {
        return Objects.requireNonNull(values, name).clone();
    }

    private static String[] copy(String[] values, String name) {
        return Objects.requireNonNull(values, name).clone();
    }

    private static void requireLength(int actual, int expected, String name) {
        if (actual != expected) {
            throw invalid(name + " length must be " + expected + " (was "
                    + actual + ")");
        }
    }

    private static void requireMultiple(int length, int stride, String name) {
        if (length % stride != 0) {
            throw invalid(name + " length must be a multiple of " + stride);
        }
    }

    private static void requireFinite(float[] values, String name) {
        for (int index = 0; index < values.length; index++) {
            if (!Float.isFinite(values[index])) {
                throw invalid(name + " contains a non-finite value at " + index);
            }
        }
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException("Invalid weighted mesh: " + message);
    }
}

