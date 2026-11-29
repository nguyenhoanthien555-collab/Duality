package com.ember.duality.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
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
 * Automatically sets the player model's right arm pose to {@link HumanoidModel.ArmPose#SPELL} during casting.
 * Executes a structured 5-stage sequence:
 * CAST START (0.00s) -> CHARGE (0.10s-0.30s) -> POWER PEAK (0.30s-0.45s) -> RELEASE (0.45s-0.55s).
 * Entirely cosmetic on the client thread; zero mutation of server gameplay, damage, timing, or cooldowns.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = "duality", value = Dist.CLIENT)
public final class SpellCastAnimationController {

    /** Fallback window for casts with no server-stamped circle, ~0.55s. */
    private static final int MAX_CAST_TICKS = 11;
    private static final Map<Integer, CastSequence> ACTIVE_CASTS = new ConcurrentHashMap<>();

    private record CastSequence(
            int casterEntityId,
            ResourceLocation elementId,
            ResourceLocation skillId,
            int startTick
    ) {}

    private SpellCastAnimationController() {}

    public static void startCastSequence(int casterEntityId, @Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        int currentTick = mc.level.isClientSide() ? (int) mc.level.getGameTime() : 0;
        ACTIVE_CASTS.put(casterEntityId, new CastSequence(casterEntityId, elementId, skillId, currentTick));

        // Trigger immediate Stage 1: CAST START (0.00s)
        SpellVFXEngine.triggerCastStage(casterEntityId, elementId, skillId, 0.0f);
    }

    public static boolean isCasting(int entityId) {
        return ACTIVE_CASTS.containsKey(entityId);
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (player == null) return;

        if (isCasting(player.getId())) {
            event.getRenderer().getModel().rightArm.xRot = -1.57f; // Raise right arm straight forward in spell casting pose
        }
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

            // Prefer the cast window the server stamped on this caster's spell circle. A channelled skill
            // runs far longer than the local fallback assumes, and counting ticks here used to end the
            // pose and the stage VFX a second into a twenty-tick channel.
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

    /**
     * Ticks between stage emissions while a cast is still building.
     *
     * <p>Every stage emission is a small burst of particles, and this ran on every client tick — twenty
     * bursts a second, for as long as the channel lasted. A seventy-five-tick Ritual channel therefore
     * produced around seventy-five of them, which is what turned a build-up into a fog bank. Every third
     * tick still reads as continuous gathering while emitting a third of the particles.
     */
    private static final int STAGE_EMIT_INTERVAL_TICKS = 3;

    /**
     * Progress past which every tick emits again.
     *
     * <p>The last fraction of a cast is the one moment the density is the point: the surge immediately
     * before release has to accelerate, and thinning it there would flatten the only part of the
     * animation that tells the caster the spell is about to land.
     */
    private static final float STAGE_EMIT_DENSE_PROGRESS = 0.85f;

    /**
     * Whether this tick should emit a stage burst for a cast at this progress.
     *
     * <p>Zero elapsed is always skipped: {@link #startCastSequence} already fired stage one on that
     * tick, and emitting again here would double the opening burst.
     */
    private static boolean shouldEmitStage(int elapsed, float progress) {
        if (elapsed <= 0) return false;
        if (progress >= STAGE_EMIT_DENSE_PROGRESS) return true;
        return elapsed % STAGE_EMIT_INTERVAL_TICKS == 0;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_CASTS.clear();
    }
}
