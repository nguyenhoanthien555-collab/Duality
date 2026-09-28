package com.ember.duality.saber.client;

import com.ember.duality.saber.SaberBeamProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import javax.annotation.Nonnull;

/**
 * Draws the Secret Saber's combo beam as a procedural additive energy slash — no texture, no model. A pair
 * of crossed, elongated quads billboarded along the beam's travel, tinted by {@link SaberBeamProjectile#beamColor()}
 * (green for Z, glowing black-purple for ZX). Rendered through {@link RenderType#lightning()}, the house
 * energy language: {@code POSITION_COLOR}, additive blend, full-bright — so the colour glows rather than
 * lights flatly. Additive suits both tiers here because the ZX beam is purple, not the blade's near-black.
 */
public final class SaberBeamProjectileRenderer extends EntityRenderer<SaberBeamProjectile> {

    /** Untextured: {@link RenderType#lightning()} ignores the sampler, but EntityRenderer requires a location. */
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("duality", "textures/entity/secret_saber.png");

    private static final float HALF_WIDTH = 0.32f;
    private static final float HALF_LENGTH = 1.1f;

    public SaberBeamProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(@Nonnull SaberBeamProjectile beam, float entityYaw, float partialTick,
                       @Nonnull PoseStack pose, @Nonnull MultiBufferSource buffers, int packedLight) {
        int color = beam.beamColor();
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        float a = 0.85f;

        pose.pushPose();
        // Orient along the beam's flight so the long axis follows travel.
        pose.mulPose(Axis.YP.rotationDegrees(-beam.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(beam.getXRot()));

        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f matrix = pose.last().pose();

        // Two crossed quads (horizontal + vertical) elongated along local Z = travel direction.
        quad(vc, matrix, r, g, b, a, true);
        quad(vc, matrix, r, g, b, a, false);

        pose.popPose();
        super.render(beam, entityYaw, partialTick, pose, buffers, packedLight);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float r, float g, float b, float a, boolean horizontal) {
        float w = HALF_WIDTH;
        float l = HALF_LENGTH;
        if (horizontal) {
            vertex(vc, m, -w, 0.0f, -l, r, g, b, a);
            vertex(vc, m,  w, 0.0f, -l, r, g, b, a);
            vertex(vc, m,  w, 0.0f,  l, r, g, b, a);
            vertex(vc, m, -w, 0.0f,  l, r, g, b, a);
        } else {
            vertex(vc, m, 0.0f, -w, -l, r, g, b, a);
            vertex(vc, m, 0.0f,  w, -l, r, g, b, a);
            vertex(vc, m, 0.0f,  w,  l, r, g, b, a);
            vertex(vc, m, 0.0f, -w,  l, r, g, b, a);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                               float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull SaberBeamProjectile entity) {
        return TEXTURE;
    }
}
