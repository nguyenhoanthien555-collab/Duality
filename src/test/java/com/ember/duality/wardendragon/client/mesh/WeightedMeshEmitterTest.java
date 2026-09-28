package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class WeightedMeshEmitterTest {
    @Test
    void emitsTriangleAsThreeVerticesWithFlippedTextureV() {
        WeightedMeshData mesh = mesh();
        SkinnedMesh skinned = new SkinnedMesh(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1});
        RecordingConsumer consumer = new RecordingConsumer();
        PoseStack poseStack = new PoseStack();

        WeightedMeshEmitter.emit(mesh, skinned, poseStack.last(), consumer,
                157, 23, 0.25f, 0.5f, 0.75f, 1.0f);

        // Triangles mode: one vertex chain per corner, and no fourth closing vertex - the
        // identity sequential index buffer draws the triple as exactly one triangle.
        assertEquals(3, consumer.vertices.size());
        assertArrayEquals(new float[] {0.1f, 0.8f}, consumer.uvs.get(0));
        assertArrayEquals(new float[] {0.3f, 0.6f}, consumer.uvs.get(1));
        assertArrayEquals(new float[] {0, 0, 1}, consumer.normals.get(2));
        assertEquals(List.of(157, 157, 157), consumer.lights);
        assertEquals(List.of(23, 23, 23), consumer.overlays);
    }

    @Test
    void emitsOnlyTheRequestedTriangleRange() {
        WeightedMeshData mesh = twoTriangleMesh();
        SkinnedMesh skinned = new SkinnedMesh(mesh.positions(), mesh.normals());
        RecordingConsumer consumer = new RecordingConsumer();

        int emitted = WeightedMeshEmitter.emitRange(mesh, skinned,
                new PoseStack().last(), consumer, 1, 1,
                157, 23, 1, 1, 1, 1);

        assertEquals(3, emitted);
        assertEquals(3, consumer.vertices.size());
        assertArrayEquals(new float[] {1, 0, 0}, consumer.vertices.get(0));
        assertArrayEquals(new float[] {1, 1, 0}, consumer.vertices.get(1));
        assertArrayEquals(new float[] {0, 1, 0}, consumer.vertices.get(2));
    }

    @Test
    void rejectsInvalidTriangleRanges() {
        WeightedMeshData mesh = mesh();
        SkinnedMesh skinned = new SkinnedMesh(mesh.positions(), mesh.normals());
        for (int[] range : new int[][] {{-1, 1}, {0, 0}, {1, 1}}) {
            assertThrows(IllegalArgumentException.class, () ->
                    WeightedMeshEmitter.emitRange(mesh, skinned,
                            new PoseStack().last(), new RecordingConsumer(),
                            range[0], range[1], 0, 0, 1, 1, 1, 1));
        }
    }

    @Test
    void rejectsMismatchedSkinnedVertexCount() {
        assertThrows(IllegalArgumentException.class, () ->
                WeightedMeshEmitter.emit(mesh(),
                        new SkinnedMesh(new float[6], new float[6]),
                        new PoseStack().last(), new RecordingConsumer(),
                        0, 0, 1, 1, 1, 1));
    }

    @Test
    void skinnedMeshRejectsMalformedArrays() {
        assertThrows(IllegalArgumentException.class,
                () -> new SkinnedMesh(new float[3], new float[6]));
        assertThrows(IllegalArgumentException.class,
                () -> new SkinnedMesh(new float[4], new float[4]));
    }

    private static WeightedMeshData mesh() {
        return new WeightedMeshData(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1},
                new float[] {0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f},
                new int[] {0, 1, 2}, new int[] {0, 1, 2, 3},
                new int[] {0, 0, 0}, new float[] {1, 1, 1},
                new Matrix4f().get(new float[16]), new String[] {"root"});
    }

    private static WeightedMeshData twoTriangleMesh() {
        return new WeightedMeshData(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1},
                new float[] {0, 0, 1, 0, 0, 1, 1, 1},
                new int[] {0, 1, 2, 1, 3, 2},
                new int[] {0, 1, 2, 3, 4},
                new int[] {0, 0, 0, 0}, new float[] {1, 1, 1, 1},
                new Matrix4f().get(new float[16]), new String[] {"root"});
    }

    private static final class RecordingConsumer implements VertexConsumer {
        private final List<float[]> vertices = new ArrayList<>();
        private final List<float[]> uvs = new ArrayList<>();
        private final List<float[]> normals = new ArrayList<>();
        private final List<Integer> lights = new ArrayList<>();
        private final List<Integer> overlays = new ArrayList<>();
        private float x;
        private float y;
        private float z;
        private float u;
        private float v;
        private float nx;
        private float ny;
        private float nz;
        private int light;
        private int overlay;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) x; this.y = (float) y; this.z = (float) z;
            return this;
        }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { this.u = u; this.v = v; return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { this.overlay = u | v << 16; return this; }
        @Override public VertexConsumer uv2(int u, int v) { this.light = u | v << 16; return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { nx = x; ny = y; nz = z; return this; }
        @Override public void endVertex() {
            vertices.add(new float[] {x, y, z});
            uvs.add(new float[] {u, v});
            normals.add(new float[] {nx, ny, nz});
            lights.add(light);
            overlays.add(overlay);
        }
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }
}
