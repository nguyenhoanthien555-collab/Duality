package com.ember.duality.eclipse.client;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.eclipse.EclipseMartialClientState;
import com.ember.duality.eclipse.EclipseVisualState;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.state.DualityState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Dual-layer sculpted {@code poly_mesh} renderer for the Eclipse Blade.
 *
 * <p>Explicitly renders four bones with zero {@code Sampler2} warnings:
 * <ol>
 *   <li><b>HILT</b>: standard lit entity cutout matching Solar / Lunar / Balanced textures.</li>
 *   <li><b>BLADE_CORE</b>: fullbright unlit true RGB (golden solar blade, obsidian-violet lunar
 *       blade, or dual-tone eclipsed steel with twin fuller seams).</li>
 *   <li><b>BLADE_AURA</b>: true additive {@code SRC_ALPHA, ONE} corona sheath scaling gracefully
 *       with Forge Stage I / II / III (never blinding).</li>
 *   <li><b>CROWN_RING</b>: eclipsed halo ring around the crossguard — hidden on Stage I, subtle
 *       steady glow on Stage II, breathing radiant crown on Stage III (Eclipse Absolute).</li>
 * </ol>
 */
public final class EclipseBladeItemRenderer extends GeoItemRenderer<EclipseBladeItem> {

    private static final String BONE_HILT = "HILT";
    private static final String BONE_BLADE_CORE = "BLADE_CORE";
    private static final String BONE_BLADE_AURA = "BLADE_AURA";
    private static final String BONE_CROWN_RING = "CROWN_RING";

    private GeoBone cachedCoreBone;
    private GeoBone cachedAuraBone;
    private GeoBone cachedCrownBone;
    private EclipseVisualState activeState = EclipseVisualState.BALANCED;
    private int activeStage = LegendaryStage.STAGE_BASE;

    public EclipseBladeItemRenderer() {
        super(new EclipseBladeItemModel());
    }

    @Override
    public ResourceLocation getTextureLocation(EclipseBladeItem animatable) {
        EclipseVisualState state = resolveState(getCurrentItemStack(), this.renderPerspective);
        return switch (state) {
            case SOLAR -> EclipseBladeItemModel.HILT_SOLAR;
            case LUNAR -> EclipseBladeItemModel.HILT_LUNAR;
            case BALANCED -> EclipseBladeItemModel.HILT_BALANCED;
        };
    }

    @Override
    public RenderType getRenderType(EclipseBladeItem animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, EclipseBladeItem animatable, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        ItemStack stack = getCurrentItemStack();
        this.activeStage = (stack == null || stack.isEmpty())
                ? LegendaryStage.STAGE_BASE
                : LegendaryStage.of(stack);
        this.activeState = resolveState(stack, this.renderPerspective);
        this.cachedCoreBone = null;
        this.cachedAuraBone = null;
        this.cachedCrownBone = null;

        // Subtle horizontal draw pose while holding Right-Click in first-person
        int chargeTier = 0;
        boolean isFirstPerson = this.renderPerspective == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || this.renderPerspective == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        Minecraft mc = Minecraft.getInstance();
        if (isFirstPerson && mc.player != null && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack) {
            chargeTier = EclipseMartialClientState.activeChargeTier();
            float sign = this.renderPerspective == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0f : 1.0f;
            float tierLerp = 0.72f + 0.12f * chargeTier;
            // Draw back diagonally around blade center (0.5, 0.5, 0.5) instead of the block corner.
            poseStack.translate(0.5f, 0.5f, 0.5f);
            poseStack.translate(-sign * 0.08f * tierLerp, -0.06f * tierLerp, 0.08f * tierLerp);
            poseStack.mulPose(Axis.ZP.rotationDegrees(-sign * 28.0f * tierLerp));
            poseStack.mulPose(Axis.XP.rotationDegrees(-18.0f * tierLerp));
            poseStack.mulPose(Axis.YP.rotationDegrees(sign * 14.0f * tierLerp));
            poseStack.translate(-0.5f, -0.5f, -0.5f);
        }

        // Pass 1: HILT through stock lit pipeline (energy bones captured in renderRecursively).
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);

        if (isReRender || (this.cachedCoreBone == null && this.cachedAuraBone == null && this.cachedCrownBone == null)) {
            return;
        }

        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(renderType);
        }

        Matrix4f pose = poseStack.last().pose();
        float time = animationTime(partialTick);

        // Pass 2: BLADE_CORE — fullbright unlit true RGB.
        if (this.cachedCoreBone != null) {
            RenderType coreType = EclipseBladeRenderTypes.coreFor(this.activeState);
            VertexConsumer coreConsumer = bufferSource.getBuffer(coreType);
            emitBoneRaw(pose, this.cachedCoreBone, coreConsumer, 1.0F, 1.0F, 1.0F, 1.0F);
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(coreType);
            }
        }

        // Pass 3: BLADE_AURA — additive corona sheath scaled gently by Forge Stage (I / II / III).
        if (this.cachedAuraBone != null) {
            float baseAura = switch (this.activeStage) {
                case LegendaryStage.STAGE_ABSOLUTE -> 0.84F;
                case LegendaryStage.STAGE_ADVANCED -> 0.72F;
                default -> 0.56F;
            };
            if (chargeTier > 0) {
                baseAura = Math.max(baseAura, 0.60F + 0.12F * chargeTier);
            }
            float pulseAmp = this.activeStage >= LegendaryStage.STAGE_ABSOLUTE ? 0.12F : 0.08F;
            float pulseSpeed = this.activeStage >= LegendaryStage.STAGE_ABSOLUTE ? 0.22F : 0.16F;
            float auraAlpha = Mth.clamp(baseAura + pulseAmp * Mth.sin(time * pulseSpeed), 0.35F, 0.96F);

            RenderType auraType = EclipseBladeRenderTypes.auraFor(this.activeState);
            VertexConsumer auraConsumer = bufferSource.getBuffer(auraType);
            emitBoneRaw(pose, this.cachedAuraBone, auraConsumer, 1.0F, 1.0F, 1.0F, auraAlpha);
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(auraType);
            }
        }

        // Pass 4: CROWN_RING — Stage II subtle gleam, Stage III breathing eclipsed halo crown.
        if (this.cachedCrownBone != null && this.activeStage >= LegendaryStage.STAGE_ADVANCED) {
            boolean absolute = this.activeStage >= LegendaryStage.STAGE_ABSOLUTE;
            float crownAlpha = absolute
                    ? 0.78F + 0.16F * Mth.sin(time * 0.18F)
                    : 0.44F + 0.08F * Mth.sin(time * 0.14F);
            // Eclipse Absolute always displays its iconic dual-tone crown ring regardless of active stance.
            EclipseVisualState crownState = absolute ? EclipseVisualState.BALANCED : this.activeState;
            RenderType crownType = EclipseBladeRenderTypes.crownFor(crownState);
            VertexConsumer crownConsumer = bufferSource.getBuffer(crownType);
            emitBoneRaw(pose, this.cachedCrownBone, crownConsumer, 1.0F, 1.0F, 1.0F, Mth.clamp(crownAlpha, 0.25F, 0.95F));
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(crownType);
            }
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, EclipseBladeItem animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        String name = bone.getName();
        if (BONE_BLADE_CORE.equals(name)) {
            this.cachedCoreBone = bone;
            return;
        }
        if (BONE_BLADE_AURA.equals(name)) {
            this.cachedAuraBone = bone;
            return;
        }
        if (BONE_CROWN_RING.equals(name)) {
            this.cachedCrownBone = bone;
            return;
        }
        if (BONE_HILT.equals(name)) {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private static EclipseVisualState resolveState(@Nullable ItemStack stack, ItemDisplayContext ctx) {
        if (stack != null && !stack.isEmpty()) {
            int stage = LegendaryStage.of(stack);
            if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
                return EclipseVisualState.BALANCED;
            }
            if (stage == LegendaryStage.STAGE_ADVANCED) {
                if (LegendaryStage.isHolyBranch(stack)) return EclipseVisualState.SOLAR;
                if (LegendaryStage.isUnholyBranch(stack)) return EclipseVisualState.LUNAR;
            }
        }
        boolean inHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (inHand) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                var data = mc.player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
                DualityState active = (data != null && data.hasRelicEquipped()) ? data.getActiveState() : null;
                if (active == DualityState.HOLY) return EclipseVisualState.SOLAR;
                if (active == DualityState.UNHOLY) return EclipseVisualState.LUNAR;
            }
        }
        return EclipseVisualState.BALANCED;
    }

    @Override
    public void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer,
                           int packedLight, int packedOverlay,
                           float red, float green, float blue, float alpha) {
        com.ember.duality.client.v4.V4FastCubeRenderer.renderCube(
                poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private static void emitBoneRaw(Matrix4f pose, GeoBone bone, VertexConsumer consumer,
                                    float r, float g, float b, float a) {
        float m00 = pose.m00(), m01 = pose.m01(), m02 = pose.m02();
        float m10 = pose.m10(), m11 = pose.m11(), m12 = pose.m12();
        float m20 = pose.m20(), m21 = pose.m21(), m22 = pose.m22();
        float m30 = pose.m30(), m31 = pose.m31(), m32 = pose.m32();
        for (GeoCube cube : bone.getCubes()) {
            GeoQuad[] quads = cube.quads();
            if (quads == null) continue;
            for (int q = 0; q < quads.length; q++) {
                GeoQuad quad = quads[q];
                if (quad == null) continue;
                GeoVertex[] vertices = quad.vertices();
                if (vertices == null || vertices.length != 4) continue;
                GeoVertex v0 = vertices[0];
                float p0x = v0.position().x(), p0y = v0.position().y(), p0z = v0.position().z();
                float x0 = m00 * p0x + m10 * p0y + m20 * p0z + m30;
                float y0 = m01 * p0x + m11 * p0y + m21 * p0z + m31;
                float z0 = m02 * p0x + m12 * p0y + m22 * p0z + m32;
                consumer.vertex(x0, y0, z0).color(r, g, b, a).uv(v0.texU(), v0.texV()).endVertex();

                GeoVertex v1 = vertices[1];
                float p1x = v1.position().x(), p1y = v1.position().y(), p1z = v1.position().z();
                consumer.vertex(m00 * p1x + m10 * p1y + m20 * p1z + m30,
                                m01 * p1x + m11 * p1y + m21 * p1z + m31,
                                m02 * p1x + m12 * p1y + m22 * p1z + m32)
                        .color(r, g, b, a).uv(v1.texU(), v1.texV()).endVertex();

                GeoVertex v2 = vertices[2];
                float p2x = v2.position().x(), p2y = v2.position().y(), p2z = v2.position().z();
                consumer.vertex(m00 * p2x + m10 * p2y + m20 * p2z + m30,
                                m01 * p2x + m11 * p2y + m21 * p2z + m31,
                                m02 * p2x + m12 * p2y + m22 * p2z + m32)
                        .color(r, g, b, a).uv(v2.texU(), v2.texV()).endVertex();

                GeoVertex v3 = vertices[3];
                if (v3 == v0) {
                    consumer.vertex(x0, y0, z0).color(r, g, b, a).uv(v0.texU(), v0.texV()).endVertex();
                } else {
                    float p3x = v3.position().x(), p3y = v3.position().y(), p3z = v3.position().z();
                    consumer.vertex(m00 * p3x + m10 * p3y + m20 * p3z + m30,
                                    m01 * p3x + m11 * p3y + m21 * p3z + m31,
                                    m02 * p3x + m12 * p3y + m22 * p3z + m32)
                            .color(r, g, b, a).uv(v3.texU(), v3.texV()).endVertex();
                }
            }
        }
    }

    private static float animationTime(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            return (mc.level.getGameTime() % 100_000L) + partialTick;
        }
        return (System.currentTimeMillis() % 100_000L) * 0.02F;
    }
}
