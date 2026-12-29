package com.ember.duality.client.vfx;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-only controller managing multi-phase spell cast animation sequences over time.
 *
 * <p>Uses vanilla {@link HumanoidModel.ArmPose#BOW_AND_ARROW} during {@link RenderPlayerEvent.Pre}
 * and restores the previous arm pose in {@link RenderPlayerEvent.Post} so it never leaks into
 * idle/GUI previews and never extends {@link HumanoidModel.ArmPose} at runtime (avoiding
 * {@code ArrayIndexOutOfBoundsException} in {@code HumanoidModel}'s compiled switch map when other
 * mods initialize {@code HumanoidModel} first). Also adds a subtle first-person hand lift in
 * {@link RenderHandEvent}.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = "duality", value = Dist.CLIENT)
public final class SpellCastAnimationController {

    private static final int MAX_CAST_TICKS = 11;
    private static final int STAGE_EMIT_INTERVAL_TICKS = 3;
    private static final float STAGE_EMIT_DENSE_PROGRESS = 0.85f;

    private static final Map<Integer, CastSequence> ACTIVE_CASTS = new ConcurrentHashMap<>();
    private static final Map<Integer, SavedPose> SAVED_POSES = new ConcurrentHashMap<>();

    private record SavedPose(HumanoidArm arm, HumanoidModel.ArmPose previousPose) {}

    private record CastSequence(
            int casterEntityId,
            ResourceLocation elementId,
            ResourceLocation skillId,
            int startTick
    ) {}

    private SpellCastAnimationController() {}

    /** Clears all active client cast sequences (called on logout, respawn, and dimension change). */
    public static void clear() {
        ACTIVE_CASTS.clear();
        SAVED_POSES.clear();
    }

    public static void startCastSequence(int casterEntityId, @Nonnull ResourceLocation elementId,
                                         @Nonnull ResourceLocation skillId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        int currentTick = mc.level.isClientSide() ? (int) mc.level.getGameTime() : 0;
        ACTIVE_CASTS.put(casterEntityId, new CastSequence(casterEntityId, elementId, skillId, currentTick));

        SpellVFXEngine.triggerCastStage(casterEntityId, elementId, skillId, 0.0f);
    }

    public static boolean isCasting(int entityId) {
        return ACTIVE_CASTS.containsKey(entityId);
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (player == null || !isCasting(player.getId())) return;

        HumanoidArm arm = player.getMainArm();
        if (arm == HumanoidArm.RIGHT) {
            SAVED_POSES.put(player.getId(), new SavedPose(arm, event.getRenderer().getModel().rightArmPose));
            event.getRenderer().getModel().rightArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
        } else {
            SAVED_POSES.put(player.getId(), new SavedPose(arm, event.getRenderer().getModel().leftArmPose));
            event.getRenderer().getModel().leftArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        if (player == null) return;
        SavedPose saved = SAVED_POSES.remove(player.getId());
        if (saved == null) return;

        if (saved.arm() == HumanoidArm.RIGHT) {
            event.getRenderer().getModel().rightArmPose = saved.previousPose();
        } else {
            event.getRenderer().getModel().leftArmPose = saved.previousPose();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !isCasting(mc.player.getId())) return;

        event.getPoseStack().translate(0.0f, 0.06f, -0.08f);
        event.getPoseStack().mulPose(Axis.XP.rotationDegrees(-14.0f));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE_CASTS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;

        int currentTick = (int) mc.level.getGameTime();
        Iterator<Map.Entry<Integer, CastSequence>> iterator = ACTIVE_CASTS.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<Integer, CastSequence> entry = iterator.next();
            CastSequence seq = entry.getValue();

            Entity caster = mc.level.getEntity(seq.casterEntityId());
            if (caster == null || !caster.isAlive()) {
                iterator.remove();
                continue;
            }

            int elapsed = currentTick - seq.startTick();
            float authoritative = com.ember.duality.client.spellcircle.SpellCircleRenderer
                    .chargeProgressFor(seq.casterEntityId());

            float progress;
            if (authoritative >= 0.0f) {
                progress = authoritative;
            } else {
                if (elapsed > MAX_CAST_TICKS) {
                    iterator.remove();
                    continue;
                }
                progress = (float) elapsed / MAX_CAST_TICKS;
            }

            if (!shouldEmitStage(elapsed, progress)) continue;

            SpellVFXEngine.triggerCastStage(seq.casterEntityId(), seq.elementId(), seq.skillId(), progress);
        }
    }

    private static boolean shouldEmitStage(int elapsed, float progress) {
        if (elapsed <= 0) return false;
        if (progress >= STAGE_EMIT_DENSE_PROGRESS) return true;
        return elapsed % STAGE_EMIT_INTERVAL_TICKS == 0;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onPlayerCloned(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }
}
