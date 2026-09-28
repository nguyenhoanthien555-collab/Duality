package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.junit.jupiter.api.Test;

/**
 * Headless verification of the GPU skinning static-buffer contract: the exact
 * chain count, the 64-byte stride layout, and the per-chain bytes the shader
 * reads. BufferBuilder is pure CPU, so the real bundled mesh can be walked
 * end to end without a GL context.
 */
class GpuSkinningFormatTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/duality_warden_dragon");
    private static final Path MESH = ROOT.resolve(
            "weighted_mesh/entity/warden_dragon.weighted_mesh.json");
    private static final Path GEO = ROOT.resolve("geo/entity/warden_dragon.geo.json");
    private static final Path ATLAS = ROOT.resolve("textures/entity/warden_dragon.png");

    private static final int STRIDE = 64;
    private static final float NORMAL_TOLERANCE = 1.0f / 126.0f;

    @Test
    void formatLayoutMatchesTheShaderAttributeContract() {
        assertEquals(STRIDE, GpuSkinningFormat.G1_GPU_SKINNED.getVertexSize());
        assertEquals(List.of("Position", "UV0", "Normal", "Padding",
                "SkinBonesLo", "SkinBonesHi", "SkinWeightsLo", "SkinWeightsHi"),
                GpuSkinningFormat.G1_GPU_SKINNED.getElementAttributeNames());
    }

    @Test
    void bundledMeshBuildsExactTrianglesModeChainCount() throws IOException {
        WeightedMeshSnapshot snapshot = WeightedMeshParser.parse(
                Files.readString(MESH), Files.readAllBytes(GEO),
                Files.readAllBytes(ATLAS), 7);
        WeightedMeshData mesh = snapshot.mesh();
        assertEquals(172_019, mesh.vertexCount());
        assertEquals(376_308, mesh.indexCount());

        RenderedBuffer rendered = build(mesh);
        BufferBuilder.DrawState state = rendered.drawState();
        assertEquals(GpuSkinningFormat.G1_GPU_SKINNED, state.format());
        assertEquals(VertexFormat.Mode.TRIANGLES, state.mode());
        assertEquals(376_308, state.vertexCount());
        assertEquals(376_308, state.indexCount());
    }

    @Test
    void bundledMeshChainsCarryBindPoseBytesInShaderLayout() throws IOException {
        WeightedMeshSnapshot snapshot = WeightedMeshParser.parse(
                Files.readString(MESH), Files.readAllBytes(GEO),
                Files.readAllBytes(ATLAS), 7);
        WeightedMeshData mesh = snapshot.mesh();
        ByteBuffer bytes = build(mesh).vertexBuffer();

        // First chain and one deep in the middle: both must carry the same
        // bind-pose data the CPU emitter would submit for that corner.
        assertChain(mesh, bytes, 0);
        assertChain(mesh, bytes, 200_000);
        assertChain(mesh, bytes, mesh.indexCount() - 1);
    }

    @Test
    void padsInfluenceSlotsWithBoneZeroAndZeroWeight() {
        // Three vertices with one, two and three influences over three bones;
        // every slot past the influence count must read bone 0, weight 0.0.
        WeightedMeshData mesh = new WeightedMeshData(
                new float[] {0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f},
                new float[] {0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 1.0f},
                new float[] {0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 1.0f},
                new int[] {0, 1, 2},
                new int[] {0, 1, 3, 6},
                new int[] {0, 0, 1, 0, 1, 2},
                new float[] {1.0f, 0.5f, 0.5f, 0.5f, 0.3f, 0.2f},
                identityMatrices(3),
                new String[] {"b0", "b1", "b2"});
        ByteBuffer bytes = build(mesh).vertexBuffer();
        assertEquals(3, bytes.remaining() / STRIDE);

        // Vertex 0 (chain 0): one influence - weight 1.0, three padded slots.
        assertEquals(0, unsignedByte(bytes, 0, 24 + 0));
        assertEquals(1.0f, bytes.getFloat(0 + 32), 0.0f);
        for (int slot = 1; slot < 4; slot++) {
            assertEquals(0.0f, bytes.getFloat(0 + 32 + slot * 4), 0.0f);
        }
        // Vertex 2 (chain 2): three influences, everything past slot 2 padded.
        assertEquals(0, unsignedByte(bytes, 2, 24 + 0));
        assertEquals(1, unsignedByte(bytes, 2, 24 + 1));
        assertEquals(2, unsignedByte(bytes, 2, 24 + 2));
        assertEquals(0, unsignedByte(bytes, 2, 24 + 3));
        assertEquals(0.5f, bytes.getFloat(2 * STRIDE + 32), 0.0f);
        assertEquals(0.3f, bytes.getFloat(2 * STRIDE + 36), 0.0f);
        assertEquals(0.2f, bytes.getFloat(2 * STRIDE + 40), 0.0f);
        assertEquals(0.0f, bytes.getFloat(2 * STRIDE + 44), 0.0f);
        for (int slot = 0; slot < 4; slot++) {
            assertEquals(0, unsignedByte(bytes, 2, 28 + slot));
            assertEquals(0.0f, bytes.getFloat(2 * STRIDE + 48 + slot * 4), 0.0f);
        }
    }

    private static RenderedBuffer build(WeightedMeshData mesh) {
        BufferBuilder builder = new BufferBuilder(
                mesh.indexCount() * GpuSkinningFormat.VERTEX_STRIDE);
        int chains = GpuSkinningFormat.buildChains(mesh, builder);
        assertEquals(mesh.indexCount(), chains);
        return builder.end();
    }

    private static void assertChain(WeightedMeshData mesh, ByteBuffer bytes,
            int chain) {
        int vertex = mesh.index(chain);
        int offset = chain * STRIDE;
        int positionComponent = vertex * 3;
        int uvComponent = vertex * 2;
        assertEquals(mesh.position(positionComponent),
                bytes.getFloat(offset + 0), "position.x of chain " + chain);
        assertEquals(mesh.position(positionComponent + 1),
                bytes.getFloat(offset + 4), "position.y of chain " + chain);
        assertEquals(mesh.position(positionComponent + 2),
                bytes.getFloat(offset + 8), "position.z of chain " + chain);
        // UV is emitted flipped, exactly like WeightedMeshEmitter.
        assertEquals(mesh.uv(uvComponent), bytes.getFloat(offset + 12),
                "uv.u of chain " + chain);
        assertEquals(1.0f - mesh.uv(uvComponent + 1), bytes.getFloat(offset + 16),
                "uv.v of chain " + chain);
        // Normal bytes are the CPU emitter's quantized bind-pose normal.
        assertNormalByte(mesh.normal(positionComponent), bytes.get(offset + 20));
        assertNormalByte(mesh.normal(positionComponent + 1), bytes.get(offset + 21));
        assertNormalByte(mesh.normal(positionComponent + 2), bytes.get(offset + 22));

        int start = mesh.influenceStart(vertex);
        int end = mesh.influenceEnd(vertex);
        assertTrue(end - start <= 8, "influence count must fit the two slots");
        for (int slot = 0; slot < 8; slot++) {
            int influence = start + slot;
            int bone = influence < end ? mesh.boneIndex(influence) : 0;
            float weight = influence < end ? mesh.weight(influence) : 0.0f;
            assertEquals(bone, unsignedByte(bytes, chain,
                    (slot < 4 ? 24 : 28) + (slot % 4)),
                    "bone slot " + slot + " of chain " + chain);
            assertEquals(weight, bytes.getFloat(offset + (slot < 4 ? 32 : 48)
                    + (slot % 4) * 4), 0.0f,
                    "weight slot " + slot + " of chain " + chain);
        }
    }

    private static void assertNormalByte(float value, byte quantized) {
        float decoded = quantized / 127.0f;
        assertTrue(Math.abs(decoded - value) <= NORMAL_TOLERANCE,
                "normal byte " + quantized + " must decode near " + value);
    }

    private static int unsignedByte(ByteBuffer bytes, int chain, int offset) {
        return bytes.get(chain * STRIDE + offset) & 0xFF;
    }

    private static float[] identityMatrices(int bones) {
        float[] matrices = new float[bones * 16];
        for (int bone = 0; bone < bones; bone++) {
            matrices[bone * 16] = 1.0f;
            matrices[bone * 16 + 5] = 1.0f;
            matrices[bone * 16 + 10] = 1.0f;
            matrices[bone * 16 + 15] = 1.0f;
        }
        return matrices;
    }
}
