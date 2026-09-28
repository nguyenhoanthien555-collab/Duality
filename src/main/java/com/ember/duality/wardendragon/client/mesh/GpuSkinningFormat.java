package com.ember.duality.wardendragon.client.mesh;

import com.google.common.collect.ImmutableMap;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferVertexConsumer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

/**
 * The GPU-skinned vertex format for the G1 weighted mesh, and the headless
 * builder that fills a static {@link com.mojang.blaze3d.vertex.VertexBuffer}
 * with one vertex chain per submitted triangle corner.
 *
 * <p>WHY A CUSTOM FORMAT. The CPU path re-emits 376,308 full
 * {@code NEW_ENTITY} chains every frame - position, color, UV, overlay,
 * lightmap and normal - and the GPU re-skins nothing. The GPU path inverts
 * that split: the bind-pose mesh is uploaded once per mesh generation, and
 * each frame only the 111 bone matrices travel to the shader. The format
 * therefore carries the bind-pose attributes plus the influence pairs as
 * vertex data:
 *
 * <ul>
 *   <li>{@code Position} (FLOAT x3) - bind-pose position</li>
 *   <li>{@code UV0} (FLOAT x2) - atlas UV, emitted as {@code (u, 1 - v)}
 *       exactly like {@link WeightedMeshEmitter}</li>
 *   <li>{@code Normal} (BYTE x3) - bind-pose normal, byte-quantized exactly
 *       like the CPU emitter's normal</li>
 *   <li>{@code Padding} (BYTE x1) - the same alignment pad vanilla's
 *       {@code NEW_ENTITY} uses after its normal, so every float attribute
 *       stays 4-byte aligned</li>
 *   <li>{@code SkinBonesLo}/{@code SkinBonesHi} (UBYTE x4, GENERIC) - the
 *       first/second four bone indices of the vertex's influence list, raw
 *       {@code 0..110} values (GENERIC elements are never normalized)</li>
 *   <li>{@code SkinWeightsLo}/{@code SkinWeightsHi} (FLOAT x4, GENERIC) - the
 *       matching weights, zero-padded past the influence count</li>
 * </ul>
 *
 * <p>There is no color element: the CPU path bakes the entity tint into the
 * vertex color, while the GPU path passes it as the shader's
 * {@code ColorModulator} so the static buffer never has to be rebuilt for a
 * hurt flash. The stride is 64 bytes (12 + 8 + 3 + 1 + 4 + 4 + 16 + 16), so
 * the full G1 mesh occupies about 23 MB of VRAM, shared by every Warden
 * Dragon in the world.
 */
public final class GpuSkinningFormat {

    /**
     * The shader-facing skinning format. The element names are the GLSL
     * {@code in} names the shader JSON's attributes array binds, in
     * declaration order.
     */
    public static final VertexFormat G1_GPU_SKINNED = createFormat();

    static final int VERTEX_STRIDE = G1_GPU_SKINNED.getVertexSize();
    static final int MAX_INFLUENCES = 8;

    private GpuSkinningFormat() {}

    private static VertexFormat createFormat() {
        ImmutableMap.Builder<String, VertexFormatElement> elements =
                ImmutableMap.builder();
        elements.put("Position", new VertexFormatElement(0,
                VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.POSITION, 3));
        elements.put("UV0", new VertexFormatElement(0,
                VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2));
        elements.put("Normal", new VertexFormatElement(0,
                VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.NORMAL, 3));
        elements.put("Padding", DefaultVertexFormat.ELEMENT_PADDING);
        elements.put("SkinBonesLo", new VertexFormatElement(0,
                VertexFormatElement.Type.UBYTE, VertexFormatElement.Usage.GENERIC, 4));
        elements.put("SkinBonesHi", new VertexFormatElement(0,
                VertexFormatElement.Type.UBYTE, VertexFormatElement.Usage.GENERIC, 4));
        elements.put("SkinWeightsLo", new VertexFormatElement(0,
                VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4));
        elements.put("SkinWeightsHi", new VertexFormatElement(0,
                VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 4));
        return new VertexFormat(elements.build());
    }

    /**
     * Writes one chain per triangle-corner index, in the mesh's own index
     * order, mirroring how {@link WeightedMeshEmitter} walks the index array.
     * Returns the number of chains written, which is always
     * {@code mesh.indexCount()}.
     */
    public static int buildChains(WeightedMeshData mesh, BufferBuilder builder) {
        builder.begin(VertexFormat.Mode.TRIANGLES, G1_GPU_SKINNED);
        BufferVertexConsumer consumer = (BufferVertexConsumer) builder;
        for (int index = 0; index < mesh.indexCount(); index++) {
            writeChain(consumer, mesh, mesh.index(index));
        }
        return mesh.indexCount();
    }

    private static void writeChain(BufferVertexConsumer consumer,
            WeightedMeshData mesh, int vertex) {
        int positionComponent = vertex * 3;
        int uvComponent = vertex * 2;
        // The standard element walk: vertex() advances to UV0, uv() to Normal,
        // normal() to SkinBonesLo - the same methods the CPU emitter uses, so
        // the position/UV/normal bytes are identical to a bind-pose CPU emit.
        VertexConsumer chain = (VertexConsumer) consumer;
        chain.vertex(mesh.position(positionComponent),
                mesh.position(positionComponent + 1),
                mesh.position(positionComponent + 2));
        chain.uv(mesh.uv(uvComponent), 1.0f - mesh.uv(uvComponent + 1));
        chain.normal(mesh.normal(positionComponent),
                mesh.normal(positionComponent + 1),
                mesh.normal(positionComponent + 2));
        writeBones(consumer, mesh, vertex, 0);
        writeBones(consumer, mesh, vertex, 4);
        writeWeights(consumer, mesh, vertex, 0);
        writeWeights(consumer, mesh, vertex, 4);
        chain.endVertex();
    }

    /**
     * Writes one four-slot bone-index element. Influences past the vertex's
     * count are padded with bone 0, whose weight slot stays 0.0 so the shader
     * never reads the padded matrix.
     */
    private static void writeBones(BufferVertexConsumer consumer,
            WeightedMeshData mesh, int vertex, int slotBase) {
        int start = mesh.influenceStart(vertex);
        int end = mesh.influenceEnd(vertex);
        for (int slot = 0; slot < 4; slot++) {
            int influence = start + slotBase + slot;
            int bone = influence < end ? mesh.boneIndex(influence) : 0;
            consumer.putByte(slot, (byte) bone);
        }
        consumer.nextElement();
    }

    private static void writeWeights(BufferVertexConsumer consumer,
            WeightedMeshData mesh, int vertex, int slotBase) {
        int start = mesh.influenceStart(vertex);
        int end = mesh.influenceEnd(vertex);
        for (int slot = 0; slot < 4; slot++) {
            int influence = start + slotBase + slot;
            float weight = influence < end ? mesh.weight(influence) : 0.0f;
            consumer.putFloat(slot * 4, weight);
        }
        consumer.nextElement();
    }
}
