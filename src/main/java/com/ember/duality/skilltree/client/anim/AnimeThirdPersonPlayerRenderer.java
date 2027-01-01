package com.ember.duality.skilltree.client.anim;

import com.ember.duality.Duality;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BonePose;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled1P;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled3P;
import com.ember.duality.skilltree.client.anim.ClientAnimeAnimState.ActiveAnim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * Full-body third-person player animation renderer for all 12 anime skill choreographies.
 *
 * <p>Activates exclusively when {@link ClientAnimeAnimState#getActive(int)} returns a live
 * animation (zero overhead when idle). Cancels vanilla {@link RenderPlayerEvent.Pre}, drives
 * every skeletal bone (head, hat, torso, jacket, both arms &amp; sleeves, both legs &amp; pants)
 * plus hip-pivoted full-body torso yaw/pitch/roll/elevation, renders equipped armor via public
 * {@link ForgeHooksClient} APIs (zero reflection, 100% SRG-safe), attaches held weapons onto the
 * animated hand bones, and renders bone-locked 3D energy VFX directly onto fists and torso.</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AnimeThirdPersonPlayerRenderer {

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float HIP_PIVOT_Y = 0.85f;
    private static final float PLAYER_MODEL_SCALE = 0.9375f;

    private static final ThreadLocal<Boolean> IN_CUSTOM_RENDER = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static HumanoidModel<AbstractClientPlayer> innerArmorModel;
    private static HumanoidModel<AbstractClientPlayer> outerArmorModel;

    private AnimeThirdPersonPlayerRenderer() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (Boolean.TRUE.equals(IN_CUSTOM_RENDER.get())) {
            return;
        }
        Player rawPlayer = event.getEntity();
        if (!(rawPlayer instanceof AbstractClientPlayer player) || player.isSpectator()) {
            return;
        }
        ActiveAnim active = ClientAnimeAnimState.getActive(player.getId());
        if (active == null) {
            return;
        }
        boolean isWeaponAnim = active.branchId().startsWith("staff_")
                || active.branchId().startsWith("scythe_");
        if (isWeaponAnim && !(player.getMainHandItem().getItem() instanceof com.ember.duality.staffscythe.EquinoxStaffScytheItem)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        event.setCanceled(true);
        IN_CUSTOM_RENDER.set(Boolean.TRUE);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();
        float partialTick = event.getPartialTick();

        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();

        poseStack.pushPose();
        try {
            long now = mc.level.getGameTime();
            float progress = active.normalizedProgress(now, partialTick);
            float ageTicks = active.elapsedTicks(now, partialTick);
            Sampled3P pose3P = active.choreography().sample3P(progress);
            Sampled1P pose1P = active.choreography().sample1P(progress);

            boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
            float chirality = mainIsRight ? 1.0f : -1.0f;

            // Aim body cleanly along player's look direction so punches & slashes always strike forward
            float aimYaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
            float headPitchLook = Mth.lerp(partialTick, player.xRotO, player.getXRot());
            float headYawDelta = Mth.wrapDegrees(
                    Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot) - aimYaw);

            // Base yaw matching LivingEntityRenderer.setupRotations
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - aimYaw));

            // Full-body vertical offset (deep martial crouch or serene Xianxia hover)
            poseStack.translate(0.0f, pose3P.bodyOffsetY(), 0.0f);

            // Hip-pivoted full-body twist, forward/backward lean, and lateral roll
            poseStack.translate(0.0f, HIP_PIVOT_Y, 0.0f);
            poseStack.mulPose(Axis.YP.rotationDegrees(pose3P.torsoYaw() * chirality));
            poseStack.mulPose(Axis.XP.rotationDegrees(-pose3P.torsoPitch()));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-pose3P.torsoRoll() * chirality));
            poseStack.translate(0.0f, -HIP_PIVOT_Y, 0.0f);

            // Standard vanilla PlayerRenderer scale and ModelPart space flip
            poseStack.scale(PLAYER_MODEL_SCALE, PLAYER_MODEL_SCALE, PLAYER_MODEL_SCALE);
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.translate(0.0f, -1.501f, 0.0f);

            // Reset & author every skeletal bone pose directly from Sampled3P
            applyBonePoses(model, pose3P, headPitchLook, headYawDelta, mainIsRight,
                    AnimeAnimationCatalog.SCYTHE_REAP_LMB.equals(active.branchId()) ? player : null, partialTick);

            int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);

            // 1. Render player skin body (respecting invisibility)
            if (!player.isInvisible()) {
                RenderType skinType = RenderType.entityTranslucent(player.getSkinTextureLocation());
                VertexConsumer skinVc = buffer.getBuffer(skinType);
                model.renderToBuffer(poseStack, skinVc, packedLight, overlay, 1.0f, 1.0f, 1.0f, 1.0f);
            } else if (!player.isInvisibleTo(mc.player)) {
                RenderType ghostType = RenderType.itemEntityTranslucentCull(player.getSkinTextureLocation());
                VertexConsumer ghostVc = buffer.getBuffer(ghostType);
                model.renderToBuffer(poseStack, ghostVc, packedLight, overlay, 1.0f, 1.0f, 1.0f, 0.15f);
            }

            // 2. Render worn armor using public ForgeHooksClient APIs (individually guarded)
            renderEquippedArmor(poseStack, buffer, packedLight, player, model);

            // 3. Render held weapon(s) attached to the animated arm bone(s)
            renderHeldWeapons(poseStack, buffer, packedLight, player, model, pose1P.showBareHands());

            // 4. Render bone-locked 3D VFX on right fist, left fist, and chest/center
            renderAttachedBoneVfx(poseStack, buffer, model, active.branchId(),
                    pose3P.vfxPhase(), pose3P.vfxIntensity(), ageTicks, mainIsRight);
        } finally {
            resetModelPoses(model);
            poseStack.popPose();
            IN_CUSTOM_RENDER.set(Boolean.FALSE);
        }
    }

    private static void applyBonePoses(PlayerModel<AbstractClientPlayer> model, Sampled3P pose,
                                       float lookPitchDeg, float lookYawDeltaDeg, boolean mainIsRight,
                                       AbstractClientPlayer movingLegSource, float partialTick) {
        resetModelPoses(model);

        float chirality = mainIsRight ? 1.0f : -1.0f;

        // Head counter-tracks so player eyes stay fiercely locked onto target during torso twists
        float finalHeadPitch = Mth.clamp(lookPitchDeg * 0.45f + pose.headPitch(), -70.0f, 70.0f);
        float finalHeadYaw = Mth.clamp(lookYawDeltaDeg * 0.35f + pose.headYaw() * chirality, -80.0f, 80.0f);
        model.head.xRot = finalHeadPitch * DEG_TO_RAD;
        model.head.yRot = finalHeadYaw * DEG_TO_RAD;
        model.hat.copyFrom(model.head);

        // Torso subtle micro-flex (primary full-body yaw/pitch/roll is applied around hip pivot)
        model.body.xRot = 0.0f;
        model.body.yRot = 0.0f;
        model.body.zRot = 0.0f;
        model.jacket.copyFrom(model.body);

        BonePose rightArmPose = mainIsRight ? pose.rightArm() : pose.leftArm().mirrorX();
        BonePose leftArmPose = mainIsRight ? pose.leftArm() : pose.rightArm().mirrorX();
        BonePose rightLegPose = mainIsRight ? pose.rightLeg() : pose.leftLeg().mirrorX();
        BonePose leftLegPose = mainIsRight ? pose.leftLeg() : pose.rightLeg().mirrorX();

        applyBone(model.rightArm, rightArmPose);
        model.rightSleeve.copyFrom(model.rightArm);

        applyBone(model.leftArm, leftArmPose);
        model.leftSleeve.copyFrom(model.leftArm);

        if (movingLegSource != null) {
            float limbPos = movingLegSource.walkAnimation.position(partialTick);
            float limbSpd = Math.min(1.0f, movingLegSource.walkAnimation.speed(partialTick));
            float walkSwing = Mth.cos(limbPos * 0.6662f) * 1.4f * limbSpd;
            model.rightLeg.xRot = walkSwing + rightLegPose.rx() * 0.25f;
            model.leftLeg.xRot = -walkSwing + leftLegPose.rx() * 0.25f;
        } else {
            applyBone(model.rightLeg, rightLegPose);
            applyBone(model.leftLeg, leftLegPose);
        }
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void applyBone(ModelPart part, BonePose pose) {
        part.xRot = pose.rx();
        part.yRot = pose.ry();
        part.zRot = pose.rz();
        part.x += pose.tx();
        part.y += pose.ty();
        part.z += pose.tz();
    }

    private static void resetModelPoses(PlayerModel<AbstractClientPlayer> model) {
        model.head.resetPose();
        model.hat.resetPose();
        model.body.resetPose();
        model.jacket.resetPose();
        model.rightArm.resetPose();
        model.rightSleeve.resetPose();
        model.leftArm.resetPose();
        model.leftSleeve.resetPose();
        model.rightLeg.resetPose();
        model.rightPants.resetPose();
        model.leftLeg.resetPose();
        model.leftPants.resetPose();
    }

    private static void renderEquippedArmor(PoseStack poseStack, MultiBufferSource buffer,
                                            int packedLight, AbstractClientPlayer player,
                                            PlayerModel<AbstractClientPlayer> playerModel) {
        ensureArmorModels();
        if (innerArmorModel == null || outerArmorModel == null) {
            return;
        }
        renderArmorSlot(poseStack, buffer, packedLight, player, playerModel, EquipmentSlot.HEAD, outerArmorModel);
        renderArmorSlot(poseStack, buffer, packedLight, player, playerModel, EquipmentSlot.CHEST, outerArmorModel);
        renderArmorSlot(poseStack, buffer, packedLight, player, playerModel, EquipmentSlot.LEGS, innerArmorModel);
        renderArmorSlot(poseStack, buffer, packedLight, player, playerModel, EquipmentSlot.FEET, outerArmorModel);
    }

    private static void renderArmorSlot(PoseStack poseStack, MultiBufferSource buffer,
                                        int packedLight, AbstractClientPlayer player,
                                        PlayerModel<AbstractClientPlayer> playerModel,
                                        EquipmentSlot slot, HumanoidModel<AbstractClientPlayer> baseModel) {
        ItemStack stack = player.getItemBySlot(slot);
        if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armorItem)) {
            return;
        }
        if (armorItem.getEquipmentSlot() != slot) {
            return;
        }
        poseStack.pushPose();
        try {
            playerModel.copyPropertiesTo(baseModel);
            setArmorPartVisibility(baseModel, slot);

            Model armorModel = ForgeHooksClient.getArmorModel(player, stack, slot, baseModel);
            boolean hasFoil = stack.hasFoil();

            if (armorItem instanceof DyeableLeatherItem dyeable) {
                int color = dyeable.getColor(stack);
                float r = ((color >> 16) & 0xFF) / 255.0f;
                float g = ((color >> 8) & 0xFF) / 255.0f;
                float b = (color & 0xFF) / 255.0f;
                ResourceLocation baseTex = resolveArmorTexture(player, stack, armorItem, slot, null);
                if (baseTex != null) {
                    VertexConsumer vc = ItemRenderer.getArmorFoilBuffer(
                            buffer, RenderType.armorCutoutNoCull(baseTex), false, hasFoil);
                    armorModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, r, g, b, 1.0f);
                }
                ResourceLocation overlayTex = resolveArmorTexture(player, stack, armorItem, slot, "overlay");
                if (overlayTex != null) {
                    VertexConsumer ovc = ItemRenderer.getArmorFoilBuffer(
                            buffer, RenderType.armorCutoutNoCull(overlayTex), false, false);
                    armorModel.renderToBuffer(poseStack, ovc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
                }
            } else {
                ResourceLocation tex = resolveArmorTexture(player, stack, armorItem, slot, null);
                if (tex != null) {
                    VertexConsumer vc = ItemRenderer.getArmorFoilBuffer(
                            buffer, RenderType.armorCutoutNoCull(tex), false, hasFoil);
                    armorModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
                }
            }
        } catch (RuntimeException ignored) {
            // Guard against malformed modded armor models/textures so the player never crashes mid-skill
        } finally {
            poseStack.popPose();
        }
    }

    private static void setArmorPartVisibility(HumanoidModel<?> armorModel, EquipmentSlot slot) {
        armorModel.setAllVisible(false);
        switch (slot) {
            case HEAD -> {
                armorModel.head.visible = true;
                armorModel.hat.visible = true;
            }
            case CHEST -> {
                armorModel.body.visible = true;
                armorModel.rightArm.visible = true;
                armorModel.leftArm.visible = true;
            }
            case LEGS -> {
                armorModel.body.visible = true;
                armorModel.rightLeg.visible = true;
                armorModel.leftLeg.visible = true;
            }
            case FEET -> {
                armorModel.rightLeg.visible = true;
                armorModel.leftLeg.visible = true;
            }
            default -> { }
        }
    }

    private static ResourceLocation resolveArmorTexture(AbstractClientPlayer player, ItemStack stack,
                                                        ArmorItem armorItem, EquipmentSlot slot, String overlay) {
        String materialName = armorItem.getMaterial().getName();
        int colon = materialName.indexOf(':');
        String domain = colon == -1 ? "minecraft" : materialName.substring(0, colon);
        String path = colon == -1 ? materialName : materialName.substring(colon + 1);
        int layer = slot == EquipmentSlot.LEGS ? 2 : 1;
        String defaultPath = String.format(Locale.ROOT,
                "%s:textures/models/armor/%s_layer_%d%s.png",
                domain, path, layer, overlay == null ? "" : "_" + overlay);
        String resolved = ForgeHooksClient.getArmorTexture(player, stack, defaultPath, slot, overlay);
        return resolved == null ? null : ResourceLocation.tryParse(resolved);
    }

    private static void ensureArmorModels() {
        if (innerArmorModel != null && outerArmorModel != null) {
            return;
        }
        try {
            var entityModels = Minecraft.getInstance().getEntityModels();
            innerArmorModel = new HumanoidModel<>(entityModels.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
            outerArmorModel = new HumanoidModel<>(entityModels.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        } catch (RuntimeException ignored) {
            innerArmorModel = null;
            outerArmorModel = null;
        }
    }

    private static void renderHeldWeapons(PoseStack poseStack, MultiBufferSource buffer,
                                          int packedLight, AbstractClientPlayer player,
                                          PlayerModel<AbstractClientPlayer> model, boolean showBareHands) {
        if (showBareHands) {
            return;
        }
        HumanoidArm mainArm = player.getMainArm();
        ItemStack mainStack = player.getMainHandItem();
        if (!mainStack.isEmpty()) {
            renderHandItem(poseStack, buffer, packedLight, player, model, mainStack, mainArm);
        }
    }

    private static void renderHandItem(PoseStack poseStack, MultiBufferSource buffer,
                                       int packedLight, AbstractClientPlayer player,
                                       PlayerModel<AbstractClientPlayer> model,
                                       ItemStack stack, HumanoidArm arm) {
        boolean isLeft = arm == HumanoidArm.LEFT;
        ItemDisplayContext ctx = isLeft
                ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        poseStack.pushPose();
        try {
            model.translateToHand(arm, poseStack);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
            poseStack.translate((isLeft ? -1.0f : 1.0f) / 16.0f, 0.125f, -0.625f);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    player, stack, ctx, isLeft,
                    poseStack, buffer, player.level(),
                    packedLight, OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderAttachedBoneVfx(PoseStack poseStack, MultiBufferSource buffer,
                                              PlayerModel<AbstractClientPlayer> model,
                                              String branchId, float vfxPhase, float vfxIntensity,
                                              float ageTicks, boolean mainIsRight) {
        if (vfxIntensity <= 0.01f) {
            return;
        }

        // Right arm fist VFX
        poseStack.pushPose();
        try {
            model.rightArm.translateAndRotate(poseStack);
            // Offset from shoulder pivot down along arm (+Y in ModelPart space) to fist knuckles
            poseStack.translate(-0.0625f, 0.625f, 0.0f);
            // Align local -Z forward out past knuckles (+Y) and +Z trailing back along forearm (-Y)
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
            AnimeHandVfxHelper.renderHandVfx(
                    poseStack, buffer, branchId, mainIsRight,
                    vfxPhase, vfxIntensity, ageTicks, 0.68f);
        } finally {
            poseStack.popPose();
        }

        // Left arm fist VFX
        poseStack.pushPose();
        try {
            model.leftArm.translateAndRotate(poseStack);
            poseStack.translate(0.0625f, 0.625f, 0.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
            AnimeHandVfxHelper.renderHandVfx(
                    poseStack, buffer, branchId, !mainIsRight,
                    vfxPhase, vfxIntensity, ageTicks, 0.68f);
        } finally {
            poseStack.popPose();
        }

        // Center / chest-front shared VFX (Hollow singularity, Fire Lotus, Sovereign crown, Conqueror ring)
        poseStack.pushPose();
        try {
            model.body.translateAndRotate(poseStack);
            poseStack.translate(0.0f, 0.34f, -0.52f);
            poseStack.scale(1.0f, -1.0f, 1.0f);
            AnimeHandVfxHelper.renderCenterVfx(
                    poseStack, buffer, branchId,
                    vfxPhase, vfxIntensity, ageTicks, 0.78f);
        } finally {
            poseStack.popPose();
        }
    }
}
