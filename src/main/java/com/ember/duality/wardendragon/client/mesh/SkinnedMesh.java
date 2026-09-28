package com.ember.duality.wardendragon.client.mesh;

/** Defensive-copy result of CPU skinning in packed xyz arrays. */
public final class SkinnedMesh {
    private final float[] positions;
    private final float[] normals;

    public SkinnedMesh(float[] positions, float[] normals) {
        this(positions, normals, true);
    }

    static SkinnedMesh wrap(float[] positions, float[] normals) {
        return new SkinnedMesh(positions, normals, false);
    }

    private SkinnedMesh(float[] positions, float[] normals, boolean copy) {
        if (positions.length != normals.length || positions.length % 3 != 0) {
            throw new IllegalArgumentException(
                    "Skinned position and normal arrays must be matching xyz triples");
        }
        this.positions = copy ? positions.clone() : positions;
        this.normals = copy ? normals.clone() : normals;
    }

    public int vertexCount() {
        return positions.length / 3;
    }

    float position(int component) {
        return positions[component];
    }

    float normal(int component) {
        return normals[component];
    }

    public float[] positions() {
        return positions.clone();
    }

    public float[] normals() {
        return normals.clone();
    }
}

