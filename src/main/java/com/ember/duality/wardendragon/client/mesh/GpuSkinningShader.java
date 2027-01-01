package com.ember.duality.wardendragon.client.mesh;

import java.io.IOException;
import java.util.Optional;

import com.ember.duality.Duality;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * Lazy holder for the {@code g1_skinning} {@link ShaderInstance} and its
 * per-frame uniform handles.
 *
 * <p>WHY THE SHADER NAME HAS NO NAMESPACE. {@code ShaderInstance} builds every
 * resource path as plain {@code "shaders/core/" + name + ".json"} and parses it
 * as a {@link ResourceLocation}; a namespaced name would put a {@code '/'} into
 * the namespace and throw. The name is therefore plain {@code g1_skinning},
 * and {@link ModNamespaceResources} retries every minecraft-namespace miss
 * against {@link WardenDragonG1ModelFactory#NAMESPACE} so the shader assets
 * still live in the mod's own asset tree.
 */
final class GpuSkinningShader {

    /** Kill switch: {@code -Dduality.wardenDragon.g1GpuSkinning=false} forces the CPU path. */
    static final String ENABLE_PROPERTY = "duality.wardenDragon.g1GpuSkinning";
    /** Snapshotted once, like every other G1 diagnostic switch. */
    static final boolean REQUESTED =
            Boolean.parseBoolean(System.getProperty(ENABLE_PROPERTY, "true"));

    static final String SHADER_NAME = "g1_skinning";
    static final int SKIN_MATRIX_BONE_COUNT = 111;

    private GpuSkinningShader() {}

    static boolean requested() {
        return REQUESTED;
    }

    /**
     * Compiles the shader on the render thread. Package-private so tests only
     * touch it through assets; headless environments never call this.
     */
    static Handles create() throws IOException {
        RenderSystem.assertOnRenderThread();
        ShaderInstance shader = new ShaderInstance(
                new ModNamespaceResources(
                        Minecraft.getInstance().getResourceManager()),
                SHADER_NAME, GpuSkinningFormat.G1_GPU_SKINNED);
        Handles handles = new Handles(
                shader,
                requireUniform(shader, "uSkinMatrices"),
                requireUniform(shader, "uPoseNormalMat"),
                requireUniform(shader, "OverlayUV"),
                requireUniform(shader, "LightUV"),
                requireUniform(shader, "GlowStrength"));
        Duality.LOGGER.info("WD_G1_GPU_SKINNING shader '{}' ready: {} bones, "
                + "stride {} bytes", SHADER_NAME,
                Integer.valueOf(SKIN_MATRIX_BONE_COUNT),
                Integer.valueOf(GpuSkinningFormat.VERTEX_STRIDE));
        return handles;
    }

    private static Uniform requireUniform(ShaderInstance shader, String name) {
        Uniform uniform = shader.getUniform(name);
        if (uniform == null) {
            throw new IllegalStateException(
                    "g1_skinning shader is missing uniform '" + name + "'");
        }
        return uniform;
    }

    /** The shader plus the uniforms the pipeline sets per draw. */
    static final class Handles {
        final ShaderInstance shader;
        final Uniform skinMatrices;
        final Uniform poseNormalMatrix;
        final Uniform overlayUv;
        final Uniform lightUv;
        final Uniform glowStrength;

        Handles(ShaderInstance shader, Uniform skinMatrices,
                Uniform poseNormalMatrix, Uniform overlayUv, Uniform lightUv,
                Uniform glowStrength) {
            this.shader = shader;
            this.skinMatrices = skinMatrices;
            this.poseNormalMatrix = poseNormalMatrix;
            this.overlayUv = overlayUv;
            this.lightUv = lightUv;
            this.glowStrength = glowStrength;
        }
    }

    /**
     * A {@link ResourceProvider} that retries every minecraft-namespace miss
     * against the Warden Dragon namespace. {@link ShaderInstance} resolves
     * its JSON, program and moj_import resources through this single seam,
     * so vanilla includes ({@code light.glsl}, {@code fog.glsl}) resolve
     * from minecraft and the mod's own shader files from
     * {@code assets/duality_warden_dragon/shaders/core/}.
     */
    static final class ModNamespaceResources implements ResourceProvider {
        private final ResourceProvider delegate;

        ModNamespaceResources(ResourceProvider delegate) {
            this.delegate = delegate;
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation location) {
            Optional<Resource> resource = delegate.getResource(location);
            if (resource.isPresent()
                    || !"minecraft".equals(location.getNamespace())) {
                return resource;
            }
            return delegate.getResource(ResourceLocation.fromNamespaceAndPath(
                    WardenDragonG1ModelFactory.NAMESPACE, location.getPath()));
        }
    }
}