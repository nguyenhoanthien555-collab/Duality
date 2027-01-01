package com.ember.duality.skilltree.client.anim;

import com.ember.duality.Duality;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.HandPose;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled1P;
import com.ember.duality.skilltree.client.anim.ClientAnimeAnimState.ActiveAnim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * First-person dual-hand anime choreography renderer and subtle camera/FOV choreographer.
 *
 * <p>Overrides both {@link InteractionHand#MAIN_HAND} and {@link InteractionHand#OFF_HAND}
 * during active anime skills so the player's actual skin arms (Steve wide or Alex slim,
 * complete with jacket sleeves) coil, charge with bone-locked 3D energy VFX, tremble under
 * tension, and strike straight through the viewport.</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AnimeFirstPersonHandRenderer {

    private static final float MAX_CAMERA_ROLL_DEG = 4.5f;
    private static final float MAX_CAMERA_PITCH_DEG = 5.0f;
    private static final float MAX_FOV_DELTA = 7.5f;
    private static final double MIN_FOV = 40.0;
    private static final double MAX_FOV = 125.0;

    private AnimeFirstPersonHandRenderer() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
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
        // For weapon swings/casts, keep offhand natural (never pop a phantom bare left arm onto screen!)
        if (isWeaponAnim && event.getHand() == InteractionHand.OFF_HAND) {
            if (event.getItemStack().isEmpty()) {
                event.setCanceled(true);
            }
            return;
        }

        // Cancel vanilla hand rendering so our choreography takes clean control
        event.setCanceled(true);

        EntityRenderer<? super AbstractClientPlayer> rawRenderer =
                mc.getEntityRenderDispatcher().getRenderer(player);
        if (!(rawRenderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }

        long now = mc.level.getGameTime();
        float partialTick = event.getPartialTick();
        float progress = active.normalizedProgress(now, partialTick);
        float ageTicks = active.elapsedTicks(now, partialTick);
        float powerScale = Mth.clamp(active.powerScale(), 1.0f, 2.4f);
        byte animMode = active.animMode();
        Sampled1P pose = active.choreography().sample1P(progress);

        boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
        boolean isMainHand = event.getHand() == InteractionHand.MAIN_HAND;
        HumanoidArm targetArm = isMainHand
                ? (mainIsRight ? HumanoidArm.RIGHT : HumanoidArm.LEFT)
                : (mainIsRight ? HumanoidArm.LEFT : HumanoidArm.RIGHT);

        HandPose rawHandPose = isMainHand ? pose.mainHand() : pose.offHand();
        HandPose handPose = mainIsRight ? rawHandPose : rawHandPose.mirrorX();

        // Micro-jitter recoil tremor during peak charge compression (scales smoothly with Hold-V charge)
        float jitterAmp = computeTensionJitter(active.branchId(), pose.vfxPhase(), isMainHand, animMode, powerScale);
        float jx = jitterAmp > 0.0f ? Mth.sin(ageTicks * 31.0f) * jitterAmp : 0.0f;
        float jy = jitterAmp > 0.0f ? Mth.cos(ageTicks * 43.0f) * jitterAmp : 0.0f;

        // Keep 1P hand VFX crisp & compact even when damage powerScale is at full 2.4x instant strength
        float visualScaleCap = Mth.clamp(powerScale, 1.0f, 1.25f);
        float scaledIntensity = pose.vfxIntensity() * (0.88f + 0.12f * visualScaleCap);
        float handVfxScale = 0.44f;
        float centerVfxScale = 0.46f;

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        poseStack.pushPose();
        try {
            if (isWeaponAnim && isMainHand && !pose.showBareHands() && !event.getItemStack().isEmpty()) {
                // Anchor directly in vanilla ItemInHandRenderer space so t=0 and t=1 match idle 1:1 with zero pop/clip!
                float sign = targetArm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
                HandPose neutral = mainIsRight ? HandPose.NEUTRAL_MAIN : HandPose.NEUTRAL_MAIN.mirrorX();
                float dx = handPose.tx() - neutral.tx();
                float dy = handPose.ty() - neutral.ty();
                float dz = handPose.tz() - neutral.tz();
                poseStack.translate(0.56f * sign + dx + jx, -0.52f + dy + jy, -0.72f + dz);
                poseStack.mulPose(Axis.YP.rotationDegrees(handPose.ry()));
                poseStack.mulPose(Axis.XP.rotationDegrees(handPose.rx()));
                poseStack.mulPose(Axis.ZP.rotationDegrees(handPose.rz()));
                renderWeaponInVanillaSpace(poseStack, buffer, packedLight, player, event.getItemStack(), targetArm);
            } else {
                // Move into view-space fist/palm anchor
                poseStack.translate(handPose.tx() + jx, handPose.ty() + jy, handPose.tz());
                poseStack.mulPose(Axis.YP.rotationDegrees(handPose.ry()));
                poseStack.mulPose(Axis.XP.rotationDegrees(handPose.rx()));
                poseStack.mulPose(Axis.ZP.rotationDegrees(handPose.rz()));

                // 1. Render actual player skin arm (wide/slim automatically handled by PlayerRenderer)
                renderArticulatedSkinArm(poseStack, buffer, packedLight, player, playerRenderer, targetArm);

                // 2. For weapon skills (!showBareHands), attach the held item directly to the moving main fist
                if (isMainHand && !pose.showBareHands()) {
                    ItemStack stack = event.getItemStack();
                    if (!stack.isEmpty()) {
                        renderAttachedWeapon(poseStack, buffer, packedLight, player, stack, targetArm);
                    }
                }

                // 3. Render 3D energy VFX physically locked to this fist/palm (skipped for staff_/scythe_ weapon anims)
                if (!isWeaponAnim) {
                    AnimeHandVfxHelper.renderHandVfx(
                            poseStack, buffer, active.branchId(), isMainHand,
                            pose.vfxPhase(), scaledIntensity, ageTicks, handVfxScale, powerScale);
                }
            }
        } finally {
            poseStack.popPose();
        }

        // 4. Render shared center/between-hands VFX once per frame during MAIN_HAND pass
        if (isMainHand && !isWeaponAnim) {
            HandPose mainP = mainIsRight ? pose.mainHand() : pose.mainHand().mirrorX();
            HandPose offP = mainIsRight ? pose.offHand() : pose.offHand().mirrorX();
            float cx = (mainP.tx() + offP.tx()) * 0.5f;
            float cy = (mainP.ty() + offP.ty()) * 0.5f + 0.04f;
            float cz = (mainP.tz() + offP.tz()) * 0.5f - 0.14f;

            poseStack.pushPose();
            try {
                poseStack.translate(cx, cy, cz);
                AnimeHandVfxHelper.renderCenterVfx(
                        poseStack, buffer, active.branchId(),
                        pose.vfxPhase(), scaledIntensity, ageTicks, centerVfxScale, powerScale);
            } finally {
                poseStack.popPose();
            }
        }
    }

    /**
     * Renders the player's actual skin arm anchored so its fist/knuckle tip sits right at the
     * current {@link PoseStack} origin while the forearm extends naturally toward the shoulder.
     */
    private static void renderArticulatedSkinArm(PoseStack poseStack, MultiBufferSource buffer,
                                                 int packedLight, AbstractClientPlayer player,
                                                 PlayerRenderer playerRenderer, HumanoidArm arm) {
        float sign = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        poseStack.pushPose();
        try {
            // Compensate vanilla renderPlayerArm inner offsets so the fist sits cleanly on local (0,0,0)
            poseStack.translate(-0.07f * sign, -0.07f, 0.38f);
            poseStack.mulPose(Axis.YP.rotationDegrees(sign * 45.0f));
            poseStack.translate(sign * -1.0f, 3.6f, 3.5f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(sign * 120.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(200.0f));
            poseStack.mulPose(Axis.YP.rotationDegrees(sign * -135.0f));
            poseStack.translate(sign * 5.6f, 0.0f, 0.0f);

            if (arm == HumanoidArm.RIGHT) {
                playerRenderer.renderRightHand(poseStack, buffer, packedLight, player);
            } else {
                playerRenderer.renderLeftHand(poseStack, buffer, packedLight, player);
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Renders the held Staff-Scythe cleanly in vanilla first-person item space (zero clipping bare arm,
     * zero scale/translation pop at t=0 and t=1).
     */
    private static void renderWeaponInVanillaSpace(PoseStack poseStack, MultiBufferSource buffer,
                                                   int packedLight, LocalPlayer player,
                                                   ItemStack stack, HumanoidArm arm) {
        boolean isLeft = arm == HumanoidArm.LEFT;
        ItemDisplayContext ctx = isLeft
                ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        Minecraft.getInstance().getItemRenderer().renderStatic(
                player, stack, ctx, isLeft,
                poseStack, buffer, player.level(),
                packedLight, OverlayTexture.NO_OVERLAY, player.getId());
    }

    /**
     * Renders the caster's held weapon locked onto the articulated fist for blade/weapon skills.
     */
    private static void renderAttachedWeapon(PoseStack poseStack, MultiBufferSource buffer,
                                             int packedLight, LocalPlayer player,
                                             ItemStack stack, HumanoidArm arm) {
        boolean isLeft = arm == HumanoidArm.LEFT;
        ItemDisplayContext ctx = isLeft
                ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        poseStack.pushPose();
        try {
            poseStack.translate(0.0f, 0.06f, -0.10f);
            poseStack.scale(0.88f, 0.88f, 0.88f);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    player, stack, ctx, isLeft,
                    poseStack, buffer, player.level(),
                    packedLight, OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poseStack.popPose();
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ActiveAnim active = ClientAnimeAnimState.getActive(mc.player.getId());
        if (active == null || AnimeAnimationCatalog.isScytheLmb(active.branchId())) {
            return;
        }
        float progress = active.normalizedProgress(mc.level.getGameTime(), (float) event.getPartialTick());
        Sampled1P pose = active.choreography().sample1P(progress);

        float sign = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        float roll = Mth.clamp(pose.cameraRoll() * sign, -MAX_CAMERA_ROLL_DEG, MAX_CAMERA_ROLL_DEG);
        float pitch = Mth.clamp(pose.cameraPitchOffset(), -MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG);

        event.setRoll(event.getRoll() + roll);
        event.setPitch(event.getPitch() + pitch);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ActiveAnim active = ClientAnimeAnimState.getActive(mc.player.getId());
        if (active == null || AnimeAnimationCatalog.isScytheLmb(active.branchId())) {
            return;
        }
        float progress = active.normalizedProgress(mc.level.getGameTime(), (float) event.getPartialTick());
        Sampled1P pose = active.choreography().sample1P(progress);
        if (Math.abs(pose.fovDelta()) < 0.01f) {
            return;
        }
        float clampedFovDelta = Mth.clamp(pose.fovDelta(), -MAX_FOV_DELTA, MAX_FOV_DELTA);
        double adjusted = Mth.clamp(event.getFOV() + clampedFovDelta, MIN_FOV, MAX_FOV);
        event.setFOV(adjusted);
    }

    private static float computeTensionJitter(String branchId, float vfxPhase, boolean isMainHand,
                                              byte animMode, float powerScale) {
        // Subtle energy buzz only — keep the Hold-V charging stance rock-steady (zero arm flailing)
        float chargeBoost = animMode == 1 ? Mth.clamp(0.45f + (powerScale - 1.0f) * 0.30f, 0.45f, 0.90f) : 0.70f;
        if (AnimeAnimationCatalog.BLACK_FLASH.equals(branchId) && isMainHand
                && (animMode == 1 || (vfxPhase >= 0.35f && vfxPhase <= 0.58f))) {
            return 0.0018f * chargeBoost;
        }
        if (AnimeAnimationCatalog.CHIDORI_RAIKIRI.equals(branchId) && isMainHand
                && (animMode == 1 || (vfxPhase >= 0.30f && vfxPhase <= 0.68f))) {
            return 0.0022f * chargeBoost;
        }
        if ((AnimeAnimationCatalog.CONQUEROR_WRATH.equals(branchId)
                || AnimeAnimationCatalog.SOVEREIGN_ASTRAL_AVATAR.equals(branchId)
                || AnimeAnimationCatalog.RASENSHURIKEN_SPIRAL.equals(branchId)
                || AnimeAnimationCatalog.HOLLOW_COLLAPSE.equals(branchId)
                || AnimeAnimationCatalog.EQUINOX_FURY_LOTUS.equals(branchId))
                && (animMode == 1 || (vfxPhase >= 0.38f && vfxPhase <= 0.62f))) {
            return 0.0012f * chargeBoost;
        }
        return 0.0f;
    }
}
