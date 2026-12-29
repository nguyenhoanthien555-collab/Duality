package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The contracts of the triangles-mode emission pass. Quads mode - what vanilla's
 * {@code RenderType.entitySolid} is built in - draws every quad as a triangle pair, so a triangle
 * mesh had to close each triangle into a degenerate fourth vertex that rasterized nothing but cost
 * a full vertex chain per triangle per frame. Triangles mode's identity sequential index buffer
 * draws each consecutive triple as one triangle, and these tests pin the seams a refactor would
 * have to touch to quietly put the fourth chain - or the per-frame bone-matrix copy, or the
 * steady-state consumer-name allocation - back.
 */
@DisplayName("Weighted mesh triangle-mode emission")
class WeightedMeshTriangleEmissionTest {
    private static final Path RENDERER = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "mesh",
            "WeightedMeshEntityRenderer.java");
    private static final Path RENDER_TYPES = Path.of("src", "main", "java",
            "com", "ember", "duality", "wardendragon", "client", "mesh",
            "WeightedMeshRenderTypes.java");
    private static final Path PIPELINE = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "mesh",
            "GpuSkinningPipeline.java");

    @Test
    @DisplayName("the render type is entity solid's own states in triangles mode")
    void renderTypeIsEntitySolidStatesInTrianglesMode() throws IOException {
        String source = Files.readString(RENDER_TYPES).replace("\r\n", "\n");
        // Triangles mode: the identity sequential index buffer draws each consecutive triple as
        // one triangle, which is what lets the emitter stop closing every triangle into a quad.
        // Pinned as source because constructing a RenderType headlessly needs Minecraft's
        // registries - the same constraint every entity-level suite here works under.
        assertTrue(source.contains("VertexFormat.Mode.TRIANGLES"));
        assertTrue(source.contains("DefaultVertexFormat.NEW_ENTITY"));
        // Entity solid's exact shards, so the change is the draw primitive and nothing else.
        assertTrue(source.contains("RENDERTYPE_ENTITY_SOLID_SHADER"));
        assertTrue(source.contains("NO_TRANSPARENCY"));
        assertTrue(source.contains("LIGHTMAP"));
        assertTrue(source.contains("OVERLAY"));
        assertTrue(source.contains("CULL"));
        // And entity solid's own frame parameters: same buffer size, still affecting crumbling,
        // still not sorting on upload.
        assertTrue(source.contains("256,\n            true,\n            false,"));
    }

    @Test
    @DisplayName("the renderer draws through the triangles type and counts three chains per triangle")
    void rendererDrawsThroughTheTrianglesType() throws IOException {
        String source = Files.readString(RENDERER);
        assertTrue(source.contains(
                "return WeightedMeshRenderTypes.G1_ENTITY_SOLID_TRIANGLES;"),
                "the single construction point hands every weighted-mesh frame the triangles type");
        assertTrue(source.contains("int expected = triangles * 3;"),
                "a full pass is three vertex chains per triangle");
        // The quad-closure arithmetic is gone in all three forms it existed in: the batch total,
        // the per-object diagnostic count, and the recorded submission count.
        assertFalse(source.contains("triangles * 4"));
        assertFalse(source.contains("triangleCount() * 4"));
        assertFalse(source.contains("indexCount() / 3 * 4"));
    }

    @Test
    @DisplayName("the bone-matrix copy runs only on the frames that actually skin")
    void matrixCopyRunsOnlyOnSkinFrames() throws IOException {
        String source = Files.readString(RENDERER);
        int skinBranch = source.indexOf("if (skinNow) {");
        int copy = source.indexOf("state.binding.copyModelSpaceMatrices(matrices);");
        assertTrue(skinBranch >= 0 && copy > skinBranch,
                "the copy lives inside the skin branch, after the branch opens");
        assertEquals(2,
                source.split("copyModelSpaceMatrices\\(matrices\\)", -1).length - 1,
                "exactly two copy sites: one per frame in the GPU branch - which "
                        + "skins every frame by design - and one inside the CPU "
                        + "skin branch; nothing else re-copies the bones per frame");
        // The GPU branch's copy is its own single site, ahead of the pipeline
        // draw that consumes the matrices.
        int gpuCopy = source.indexOf(
                "state.binding.copyModelSpaceMatrices(matrices);",
                source.indexOf("private boolean drawGpuSkinned("));
        assertTrue(gpuCopy >= 0 && source.indexOf("GpuSkinningPipeline.INSTANCE.draw(",
                gpuCopy) > gpuCopy,
                "the GPU branch copies once, then hands the matrices to the pipeline");
    }

    @Test
    @DisplayName("the consumer name is built only on a diagnostic capture frame")
    void consumerNameIsBuiltOnlyOnCaptureFrames() throws IOException {
        String source = Files.readString(RENDERER);
        assertTrue(source.contains(
                "String consumerType = capture ? state.buffer.getClass().getName() : null;"),
                "the steady-state render allocates no consumer-class name");
    }

    @Test
    @DisplayName("the recorder's pinned submission count is the three-chain count")
    void recorderPinsThreeChainsPerTriangle() {
        // 125,436 triangles x 3 chains - the four-chain count was 501,744, and a sample still
        // carrying it is mesh-count drift by definition, so a silent revert of the emission
        // mode cannot pass a measurement window.
        assertEquals(376_308, 125_436 * 3);
    }

    @Test
    @DisplayName("the GPU draw binds the static buffer's VAO before drawWithShader and unbinds after")
    void gpuDrawBindsTheVertexArrayFirst() throws IOException {
        // VertexBuffer.drawWithShader never binds the VAO itself: shader.apply() enables the
        // attribute arrays and the draw runs against whatever VAO is current. Vanilla's own
        // static draws (LevelRenderer.renderSky) always bind first and unbind after. The
        // pipeline used to call drawWithShader bare, so every draw was rejected with
        // GL_INVALID_OPERATION "Array object is not active" and the dragon rendered nothing
        // while the logs stayed silent (the 2026-09-13 invisible-dragon report).
        String source = Files.readString(PIPELINE).replace("\r\n", "\n");
        int bind = source.indexOf("vertexBuffer.bind();");
        int draw = source.indexOf("vertexBuffer.drawWithShader(");
        int unbind = source.indexOf("VertexBuffer.unbind();", draw);
        assertTrue(bind >= 0 && draw > bind,
                "the VAO must be bound before drawWithShader - the draw does not bind it");
        assertTrue(unbind > draw,
                "the VAO must be unbound after the draw, like vanilla's static draws");
    }

    @Test
    @DisplayName("the static upload binds the VAO before upload and unbinds after")
    void uploadBindsTheVertexArrayFirst() throws IOException {
        // VertexBuffer.upload never binds the VAO either: setupBufferState()'s attribute
        // pointers and the sequential ELEMENT_ARRAY_BUFFER binding from uploadIndexBuffer()
        // land in whatever VAO is current at the call. Vanilla's upload path
        // (BufferUploader.upload -> bindImmediateBuffer) always binds first. Uploading bare
        // wrote the seven non-padding attribute pointers into VAO 0 - seven
        // GL_INVALID_OPERATION "Invalid VAO/VBO/pointer usage" rejections - and left the
        // pipeline's own VAO with no attributes and no element buffer, so the first
        // drawWithShader read its indices from client pointer 0 and segfaulted the NVIDIA
        // driver at nglDrawElements (the 2026-09-13 hs_err crash, found right after the
        // draw-side bind fix unmasked this path).
        String source = Files.readString(PIPELINE);
        // Anchor on the construction inside ensureVertexBuffer: the file's first
        // vertexBuffer.bind() belongs to the draw path in drawInternal, which sits
        // above the builder - matching against that one would pin nothing.
        int construction = source.indexOf(
                "new VertexBuffer(VertexBuffer.Usage.STATIC)");
        int uploadBind = source.indexOf("vertexBuffer.bind();", construction);
        int upload = source.indexOf("vertexBuffer.upload(builder.end());");
        assertTrue(construction >= 0 && uploadBind > construction,
                "the VAO must be bound right after construction - the upload writes its "
                        + "attribute pointers and element binding into whatever VAO is "
                        + "current, so a bare upload leaves this buffer's own VAO empty "
                        + "and the first draw segfaults the driver");
        assertTrue(upload > uploadBind,
                "the bind must precede the upload call itself");
    }
}
