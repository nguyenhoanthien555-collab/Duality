package com.ember.duality.wardendragon.client.mesh;

import java.io.IOException;

import com.ember.duality.Duality;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;

import net.minecraft.client.renderer.RenderType;

import org.joml.Matrix4f;

/**
 * The GPU skinning pipeline: one static {@link VertexBuffer} per mesh
 * generation, one {@code g1_skinning} program, and a per-frame cost of 111
 * matrix multiplies plus a 7 KB uniform upload instead of the CPU path's
 * 14.89M fma, 376,308 emission chains and ~13.5 MB vertex upload.
 *
 * <p>Every frame the pipeline receives the current bone matrices, computes
 * {@code current * inverseBind} per bone (the same validated math
 * {@link CpuLinearBlendSkinner} runs), uploads them as the
 * {@code uSkinMatrices} uniform array, and draws the static bind-pose buffer
 * through the entity-solid composite state of
 * {@link WeightedMeshRenderTypes#G1_ENTITY_SOLID_TRIANGLES}. The pose
 * arrives as the shader's {@code ModelViewMat} - the exact matrix the CPU
 * path bakes into every vertex - so the GPU output matches the CPU output
 * vertex for vertex.
 *
 * <p>Any failure latches {@link #failed} and the renderer falls back to the
 * CPU path permanently for this session; the kill switch
 * {@code -Dduality.wardenDragon.g1GpuSkinning=false} restores the CPU path
 * from startup.
 */
public final class GpuSkinningPipeline {

    public static final GpuSkinningPipeline INSTANCE = new GpuSkinningPipeline();

    /** Honest per-frame timings for the performance recorder; -1 when unprofiled. */
    public record GpuFrame(long skinningNs, long emissionNs) {}

    private final CpuLinearBlendSkinner.Scratch scratch =
            new CpuLinearBlendSkinner.Scratch();
    private final float[] skinMatrixData =
            new float[GpuSkinningShader.SKIN_MATRIX_BONE_COUNT * 16];
    private final float[] overlayUv = new float[2];
    private final float[] lightUv = new float[2];
    private final float[] previousColor = new float[4];

    private GpuSkinningShader.Handles shader;
    private VertexBuffer vertexBuffer;
    private long builtGeneration = Long.MIN_VALUE;
    private int builtVertexCount = -1;
    private boolean failed;

    private GpuSkinningPipeline() {}

    /** True when the GPU path should be attempted this frame. */
    public boolean enabled() {
        return !failed && GpuSkinningShader.requested();
    }

    /**
     * Draws one entity. Returns the frame timings, or {@code null} when the
     * pipeline is disabled or unrecoverable - the caller then uses the CPU
     * path.
     */
    public GpuFrame draw(WeightedMeshSnapshot snapshot,
            Matrix4f[] currentBoneMatrices, PoseStack.Pose pose,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha, float glowStrength, boolean profile) {
        if (failed) {
            return null;
        }
        try {
            return drawInternal(snapshot, currentBoneMatrices, pose,
                    packedLight, packedOverlay, red, green, blue, alpha,
                    glowStrength, profile);
        } catch (Throwable failure) {
            disable("draw failed", failure);
            return null;
        }
    }

    private GpuFrame drawInternal(WeightedMeshSnapshot snapshot,
            Matrix4f[] currentBoneMatrices, PoseStack.Pose pose,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha, float glowStrength, boolean profile) throws IOException {
        WeightedMeshData mesh = snapshot.mesh();
        if (mesh.boneCount() != GpuSkinningShader.SKIN_MATRIX_BONE_COUNT) {
            disable("mesh has " + mesh.boneCount() + " bones, shader carries "
                    + GpuSkinningShader.SKIN_MATRIX_BONE_COUNT, null);
            return null;
        }
        if (shader == null) {
            shader = GpuSkinningShader.create();
        }
        ensureVertexBuffer(snapshot);

        long skinningStart = profile ? System.nanoTime() : 0;
        CpuLinearBlendSkinner.prepareSkinMatrices(mesh, currentBoneMatrices,
                skinMatrixData, scratch);
        long skinningNs = profile ? System.nanoTime() - skinningStart : -1;

        long emissionStart = profile ? System.nanoTime() : 0;
        RenderType renderType = WeightedMeshRenderTypes.G1_ENTITY_SOLID_TRIANGLES;
        renderType.setupRenderState();
        // getShaderColor() hands back the live array, so snapshot it into a reused scratch buffer.
        System.arraycopy(RenderSystem.getShaderColor(), 0, previousColor, 0, 4);
        try {
            RenderSystem.setShaderColor(red * previousColor[0],
                    green * previousColor[1], blue * previousColor[2],
                    alpha * previousColor[3]);
            shader.skinMatrices.set(skinMatrixData);
            shader.poseNormalMatrix.set(pose.normal());
            overlayUv[0] = packedOverlay & 0xFFFF;
            overlayUv[1] = (packedOverlay >>> 16) & 0xFFFF;
            shader.overlayUv.set(overlayUv);
            lightUv[0] = packedLight & 0xFFFF;
            lightUv[1] = (packedLight >>> 16) & 0xFFFF;
            shader.lightUv.set(lightUv);
            // VertexBuffer.drawWithShader never binds the VAO itself - shader.apply()'s
            // attribute enables and the draw run against whatever is bound. Vanilla's own
            // static draws (LevelRenderer.renderSky) always bind first and unbind after;
            // skipping the bind drew against VAO 0, every draw was rejected with
            // GL_INVALID_OPERATION "Array object is not active", and the dragon rendered
            // nothing (the 2026-09-13 invisible-dragon report).
            vertexBuffer.bind();
            try {
                vertexBuffer.drawWithShader(pose.pose(),
                        RenderSystem.getProjectionMatrix(), shader.shader);
                // Emissive glow pass reuses the already-bound VBO & skin uniforms with ZERO extra skinning!
                if (glowStrength > 0.01f) {
                    RenderType glowType = WeightedMeshRenderTypes.G1_ENTITY_GLOW_TRIANGLES;
                    glowType.setupRenderState();
                    try {
                        RenderSystem.setShaderTexture(0, WeightedMeshReloadListener.GLOW_ATLAS);
                        overlayUv[0] = packedOverlay & 0xFFFF;
                        overlayUv[1] = (packedOverlay >>> 16) & 0xFFFF;
                        shader.overlayUv.set(overlayUv);
                        // Fullbright lightmap for bioluminescent sculk veins, crystals, and chest core.
                        lightUv[0] = 240.0f;
                        lightUv[1] = 240.0f;
                        shader.lightUv.set(lightUv);
                        RenderSystem.setShaderColor(glowStrength, glowStrength, glowStrength, 1.0f);
                        vertexBuffer.drawWithShader(pose.pose(),
                                RenderSystem.getProjectionMatrix(), shader.shader);
                    } finally {
                        glowType.clearRenderState();
                    }
                }
            } finally {
                VertexBuffer.unbind();
            }
        } finally {
            renderType.clearRenderState();
            RenderSystem.setShaderColor(previousColor[0], previousColor[1],
                    previousColor[2], previousColor[3]);
        }
        long emissionNs = profile ? System.nanoTime() - emissionStart : -1;
        return new GpuFrame(skinningNs, emissionNs);
    }

    private void ensureVertexBuffer(WeightedMeshSnapshot snapshot) {
        WeightedMeshData mesh = snapshot.mesh();
        if (vertexBuffer != null
                && builtGeneration == snapshot.generation()
                && builtVertexCount == mesh.vertexCount()) {
            return;
        }
        long start = System.nanoTime();
        if (vertexBuffer != null) {
            vertexBuffer.close();
        }
        BufferBuilder builder = new BufferBuilder(
                mesh.indexCount() * GpuSkinningFormat.VERTEX_STRIDE);
        int chains = GpuSkinningFormat.buildChains(mesh, builder);
        vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        // upload() never binds the VAO itself: setupBufferState()'s attribute
        // pointers and the sequential ELEMENT_ARRAY_BUFFER binding from
        // uploadIndexBuffer() all land in whatever VAO is current at the call.
        // Vanilla's own upload path (BufferUploader.upload) always binds the
        // immediate buffer first. Uploading bare wrote the seven attribute
        // pointers into VAO 0 - seven GL_INVALID_OPERATION "Invalid VAO/VBO/
        // pointer usage" rejections, leaving this VAO with no attributes and
        // no element buffer, so the first drawWithShader read its indices from
        // client pointer 0 and segfaulted the NVIDIA driver (the 2026-09-13
        // hs_err crash at nglDrawElements).
        vertexBuffer.bind();
        try {
            vertexBuffer.upload(builder.end());
        } finally {
            VertexBuffer.unbind();
        }
        builtGeneration = snapshot.generation();
        builtVertexCount = mesh.vertexCount();
        Duality.LOGGER.info("WD_G1_GPU_SKINNING built static mesh generation "
                + "{}: {} chains, {} bytes in {} ms", snapshot.generation(),
                chains, chains * GpuSkinningFormat.VERTEX_STRIDE,
                (System.nanoTime() - start) / 1_000_000);
    }

    private void disable(String reason, Throwable failure) {
        failed = true;
        if (failure == null) {
            Duality.LOGGER.warn("WD_G1_GPU_SKINNING disabled: {} - using the "
                    + "CPU path for the rest of this session", reason);
        } else {
            Duality.LOGGER.warn("WD_G1_GPU_SKINNING disabled: {} - using the "
                    + "CPU path for the rest of this session", reason, failure);
        }
    }
}
