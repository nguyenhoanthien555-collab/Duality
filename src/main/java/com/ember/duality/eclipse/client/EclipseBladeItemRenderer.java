package com.ember.duality.eclipse.client;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.client.v4.V4FastCubeRenderer;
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
 * Eclipse Blade v3.0 articulated multi-bone sculpted {@code poly_mesh} renderer.
 *
 * <p>Dynamically switches between all four true 3D models ({@code BASE}, {@code SOLAR}, {@code LUNAR},
 * {@code ABSOLUTE}) based on Forge Stage and branch, renders metallic PBR atlases via
 * {@link V4FastCubeRenderer}, animates halo rings / ricasso wing-fins / orbiting shards / pommel
 * crystal smoothly at frame rate, and layers a crisp bone-locked additive emissive pass with zero
 * heap allocations and zero {@code Sampler2} warnings.
 */
public final class EclipseBladeItemRenderer extends GeoItemRenderer<EclipseBladeItem> {

    private static final int MAX_TRACKED_BONES = 16;
    private static final String BONE_HALO_SOLAR = "HALO_SOLAR";
    private static final String BONE_HALO_LUNAR = "HALO_LUNAR";
    private static final String BONE_HALO_ARMILLARY = "HALO_ARMILLARY";
    private static final String BONE_SHARDS = "SHARDS";
    private static final String BONE_POMMEL_SHARD = "POMMEL_SHARD";
    private static final String BONE_RICASSO_FINS = "RICASSO_FINS";
    private static final String BONE_CORE_ORB = "CORE_ORB";

    private final GeoBone[] capturedBones = new GeoBone[MAX_TRACKED_BONES];
    private final Matrix4f[] capturedPoses = new Matrix4f[MAX_TRACKED_BONES];
    private int capturedCount = 0;

    private EclipseBladeItemModel.Form activeForm = EclipseBladeItemModel.Form.BASE;
    private EclipseVisualState activeStance = EclipseVisualState.BALANCED;
    private EclipseVisualState lastStance = EclipseVisualState.BALANCED;
    private float stanceSwitchTimer = 0.0F;
    private float lastAnimTime = -1.0F;

    public EclipseBladeItemRenderer() {
        super(new EclipseBladeItemModel());
        for (int i = 0; i < MAX_TRACKED_BONES; i++) {
            this.capturedPoses[i] = new Matrix4f();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EclipseBladeItem animatable) {
        EclipseBladeItemModel.Form form = resolveForm(getCurrentItemStack());
        return EclipseBladeItemModel.diffuseFor(form);
    }

    @Override
    public RenderType getRenderType(EclipseBladeItem animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        this.activeForm = resolveForm(stack);
        super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, EclipseBladeItem animatable, BakedGeoModel defaultModel,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        ItemStack stack = getCurrentItemStack();
        this.activeForm = resolveForm(stack);
        this.activeStance = resolveStance(stack, this.renderPerspective);
        float time = animationTime(partialTick);

        boolean isFirstPerson = this.renderPerspective == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || this.renderPerspective == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

        if (isFirstPerson) {
            if (this.lastAnimTime < 0.0F) {
                this.lastAnimTime = time;
            }
            float dt = Math.max(0.0F, Math.min(2.0F, time - this.lastAnimTime));
            this.lastAnimTime = time;
            // Trigger snappy wrist-spin & ring flare on Holy <-> Unholy stance toggle in first-person only!
            if (this.activeStance != this.lastStance) {
                this.lastStance = this.activeStance;
                this.stanceSwitchTimer = 9.0F; // 0.45s at 20 ticks/s
            } else if (this.stanceSwitchTimer > 0.0F) {
                this.stanceSwitchTimer = Math.max(0.0F, this.stanceSwitchTimer - dt);
            }
        }

        // Resolve the true 3D model matching this form (cached by GeckoLibCache — zero allocations).
        BakedGeoModel formModel = this.model.getBakedModel(EclipseBladeItemModel.geoFor(this.activeForm));
        ResourceLocation diffuseTex = EclipseBladeItemModel.diffuseFor(this.activeForm);
        RenderType diffuseType = RenderType.entityCutoutNoCull(diffuseTex);
        VertexConsumer diffuseConsumer = bufferSource.getBuffer(diffuseType);

        int chargeTier = 0;
        float swingProgress = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        boolean charging = isFirstPerson && mc.player != null && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack;
        if (charging) {
            chargeTier = EclipseMartialClientState.activeChargeTier();
        }
        if (isFirstPerson && mc.player != null) {
            swingProgress = mc.player.getAttackAnim(partialTick);
        }

        // Subtle first-person choreography (draw pose while charging, wrist spin on stance switch, heavy cleave arc)
        boolean pushedPose = false;
        if (isFirstPerson && (charging || this.stanceSwitchTimer > 0.0F || swingProgress > 0.001F)) {
            pushedPose = true;
            poseStack.pushPose();
            float sign = this.renderPerspective == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0F : 1.0F;
            poseStack.translate(0.5F, 0.5F, 0.5F);
            if (charging) {
                float tierLerp = 0.72F + 0.14F * chargeTier;
                poseStack.translate(-sign * 0.08F * tierLerp, -0.05F * tierLerp, 0.09F * tierLerp);
                poseStack.mulPose(Axis.ZP.rotationDegrees(-sign * 30.0F * tierLerp));
                poseStack.mulPose(Axis.XP.rotationDegrees(-20.0F * tierLerp));
                poseStack.mulPose(Axis.YP.rotationDegrees(sign * 16.0F * tierLerp));
            }
            if (this.stanceSwitchTimer > 0.0F) {
                float p = 1.0F - (this.stanceSwitchTimer / 9.0F);
                float twist = Mth.sin(p * Mth.PI) * 18.0F;
                poseStack.mulPose(Axis.ZP.rotationDegrees(sign * twist));
                poseStack.mulPose(Axis.YP.rotationDegrees(sign * Mth.sin(p * Mth.PI) * 32.0F));
            }
            if (swingProgress > 0.001F) {
                float s = Mth.sin(swingProgress * Mth.PI);
                poseStack.mulPose(Axis.XP.rotationDegrees(-22.0F * s));
                poseStack.mulPose(Axis.ZP.rotationDegrees(-sign * 14.0F * s));
            }
            poseStack.translate(-0.5F, -0.5F, -0.5F);
        }

        // Smooth 60fps per-bone articulation (halos counter-rotate, fins breathe/flare, shards orbit!)
        applyArticulatedPose(formModel, time, isFirstPerson ? chargeTier : 0,
                isFirstPerson ? swingProgress : 0.0F, isFirstPerson ? this.stanceSwitchTimer : 0.0F);

        // Pass 1: Solid sculpted PBR metals via V4FastCubeRenderer (zero-alloc matrix capture for Pass 2).
        this.capturedCount = 0;
        super.actuallyRender(poseStack, animatable, formModel, diffuseType, bufferSource, diffuseConsumer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);

        if (!isReRender && this.capturedCount > 0) {
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(diffuseType);
            }
            // Pass 2: Crisp bone-locked selective additive emissive pass (zero Sampler2 warnings).
            float chargeBoost = charging ? (0.14F * (chargeTier + 1)) : 0.0F;
            float pulse = 0.62F + 0.14F * Mth.sin(time * 0.16F) + chargeBoost;
            float er = 1.0F, eg = 1.0F, eb = 1.0F;
            if (this.activeForm == EclipseBladeItemModel.Form.BASE) {
                if (this.activeStance == EclipseVisualState.SOLAR) {
                    er = 1.0F; eg = 0.88F; eb = 0.66F;
                } else if (this.activeStance == EclipseVisualState.LUNAR) {
                    er = 0.78F; eg = 0.72F; eb = 1.0F;
                }
            }
            float ea = Mth.clamp(pulse, 0.35F, 0.96F);
            RenderType emisType = EclipseBladeRenderTypes.emissiveFor(this.activeForm);
            VertexConsumer emisConsumer = bufferSource.getBuffer(emisType);
            for (int i = 0; i < this.capturedCount; i++) {
                emitBoneRaw(this.capturedPoses[i], this.capturedBones[i], emisConsumer, er, eg, eb, ea);
            }
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(emisType);
            }
        }

        if (pushedPose) {
            poseStack.popPose();
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, EclipseBladeItem animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        if (bone.isTrackingMatrices()) {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        poseStack.pushPose();
        // Apply live bone rotation/position around GeckoLib pivot (mirrors GeoRenderer.renderRecursively).
        poseStack.translate(bone.getPosX() / 16.0F, bone.getPosY() / 16.0F, bone.getPosZ() / 16.0F);
        poseStack.translate(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F);
        if (bone.getRotZ() != 0.0F) poseStack.mulPose(Axis.ZP.rotation(bone.getRotZ()));
        if (bone.getRotY() != 0.0F) poseStack.mulPose(Axis.YP.rotation(bone.getRotY()));
        if (bone.getRotX() != 0.0F) poseStack.mulPose(Axis.XP.rotation(bone.getRotX()));
        poseStack.translate(-bone.getPivotX() / 16.0F, -bone.getPivotY() / 16.0F, -bone.getPivotZ() / 16.0F);

        if (!bone.isHidden() && !bone.getCubes().isEmpty()) {
            if (!isReRender && this.capturedCount < MAX_TRACKED_BONES) {
                this.capturedBones[this.capturedCount] = bone;
                this.capturedPoses[this.capturedCount].set(poseStack.last().pose());
                this.capturedCount++;
            }
            for (GeoCube cube : bone.getCubes()) {
                renderCube(poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
            }
        }
        if (!bone.isHidingChildren()) {
            for (GeoBone child : bone.getChildBones()) {
                renderRecursively(poseStack, animatable, child, renderType, bufferSource, buffer,
                        isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
            }
        }
        poseStack.popPose();
    }

    private void applyArticulatedPose(BakedGeoModel model, float time, int chargeTier,
                                      float swingProgress, float switchTimer) {
        float speedMult = 1.0F + 0.55F * chargeTier + (switchTimer > 0.0F ? 2.4F : 0.0F)
                + (swingProgress > 0.001F ? 1.8F : 0.0F);
        float switchWave = switchTimer > 0.0F ? Mth.sin((1.0F - switchTimer / 9.0F) * Mth.PI) : 0.0F;
        float swingWave = swingProgress > 0.001F ? Mth.sin(swingProgress * Mth.PI) : 0.0F;
        float radBase = time * 0.045F * speedMult;

        for (GeoBone bone : model.topLevelBones()) {
            String name = bone.getName();
            bone.setRotX(0.0F);
            bone.setRotY(0.0F);
            bone.setRotZ(0.0F);
            bone.setPosX(0.0F);
            bone.setPosY(0.0F);
            bone.setPosZ(0.0F);

            switch (name) {
                case BONE_HALO_SOLAR -> {
                    bone.setRotZ(radBase);
                    bone.setRotX(Mth.sin(time * 0.05F) * 0.14F + switchWave * 0.45F);
                }
                case BONE_HALO_LUNAR -> {
                    bone.setRotZ(-radBase * 1.18F);
                    bone.setRotY(Mth.cos(time * 0.045F) * 0.18F - switchWave * 0.50F);
                }
                case BONE_HALO_ARMILLARY -> {
                    bone.setRotY(radBase * 1.35F);
                    bone.setRotX(Mth.sin(time * 0.07F) * 0.28F);
                }
                case BONE_SHARDS -> {
                    bone.setRotZ(radBase * 0.65F);
                    bone.setPosY(Mth.sin(time * 0.11F) * 0.28F);
                }
                case BONE_POMMEL_SHARD -> {
                    bone.setRotY(time * 0.075F);
                    bone.setPosY(Mth.sin(time * 0.13F) * 0.24F - swingWave * 0.35F);
                }
                case BONE_RICASSO_FINS -> {
                    bone.setPosY(Mth.sin(time * 0.12F) * 0.32F
                            + 0.35F * chargeTier + switchWave * 0.85F + swingWave * 1.10F);
                }
                case BONE_CORE_ORB -> {
                    bone.setRotY(time * 0.06F);
                }
                default -> {}
            }
        }
    }

    private static EclipseBladeItemModel.Form resolveForm(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return EclipseBladeItemModel.Form.BASE;
        }
        int stage = LegendaryStage.of(stack);
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return EclipseBladeItemModel.Form.ABSOLUTE;
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) {
                return EclipseBladeItemModel.Form.SOLAR;
            }
            if (LegendaryStage.isUnholyBranch(stack)) {
                return EclipseBladeItemModel.Form.LUNAR;
            }
        }
        return EclipseBladeItemModel.Form.BASE;
    }

    private static EclipseVisualState resolveStance(@Nullable ItemStack stack, ItemDisplayContext ctx) {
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
        V4FastCubeRenderer.renderCube(poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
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
