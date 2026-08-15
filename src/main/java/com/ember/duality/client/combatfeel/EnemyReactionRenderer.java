package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Applies minimal, visual-only hit reaction overrides to target entities on hit.
 * <p>
 * Supports presets: flinch (-4 deg), stagger (-6 deg), knock_reaction (-8 deg), execution_pose, death_pause.
 * Driven deterministically by game ticks (20 tps).
 * Uses RenderLivingEvent.Pre to transform entity model poses during rendering.
 * Purely visual — zero camera shake, zero audio, zero entity motion modification.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EnemyReactionRenderer {

    private static final Map<UUID, ReactionState> reactions = new HashMap<>();
    private static final Set<UUID> PUSHED_ENTITIES = new HashSet<>();
    private static final List<UUID> EXPIRED_BUFFER = new ArrayList<>();

    private EnemyReactionRenderer() {}

    /** Apply a subtle visual hit reaction to the target entity. */
    public static void react(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity target = context.getTargetEntity();
        if (target == null) return;

        String preset = profile.getPreset() != null ? profile.getPreset() : "flinch";
        int duration = Math.min(5, Math.max(1, profile.getDurationTicks()));
        float strength = profile.getStrength();

        reactions.put(target.getUUID(), new ReactionState(target, preset, duration, strength));
    }

    /** Direct trigger helper for gameplay events & test commands. */
    public static void triggerDirect(LivingEntity target, String preset, int durationTicks, float strength) {
        if (target == null) return;
        int clampedDuration = Math.min(5, Math.max(1, durationTicks));
        reactions.put(target.getUUID(), new ReactionState(target, preset, clampedDuration, strength));
    }

    /** Clear a reaction from an entity. */
    public static void clear(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity target = context.getTargetEntity();
        if (target != null) {
            reactions.remove(target.getUUID());
            PUSHED_ENTITIES.remove(target.getUUID());
        }
    }

    /** Clear all reactions on dimension exit/logout. */
    public static void clearAll() {
        reactions.clear();
        PUSHED_ENTITIES.clear();
        EXPIRED_BUFFER.clear();
    }

    // ===== RENDER OVERRIDES =====

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity == null) return;

        ReactionState rs = reactions.get(entity.getUUID());
        if (rs == null) return;

        float progress = (float) rs.elapsedTicks / Math.max(1, rs.durationTicks);
        if (progress >= 1.0f) return;

        float decay = 1.0f - easeIn(progress);
        float s = rs.strength * decay;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        PUSHED_ENTITIES.add(entity.getUUID());

        switch (rs.preset) {
            case "flinch" -> {
                // Subtle backward recoil (-4 degrees, 3t max)
                pose.translate(0, 0, -0.04f * s);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-4.0f * s));
            }
            case "stagger" -> {
                // Subtle body tilt & slight lateral imbalance (-6 degrees, 2 deg wobble, 4t max)
                float sideWobble = (float) Math.sin(progress * Math.PI * 2.0) * 2.0f * s;
                pose.translate(0, 0, -0.08f * s);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-6.0f * s));
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(sideWobble));
            }
            case "knock_reaction" -> {
                // Subtle heavy recoil (-8 degrees tilt, -0.06m displacement, 5t max)
                pose.translate(0, -0.04f * s, -0.06f * s);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-8.0f * s));
            }
            case "execution_pose" -> {
                // Kneeling freeze pose
                pose.translate(0, -0.10f, 0);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(8.0f));
            }
            case "death_pause" -> {
                // Subtle pre-dissolve trembling
                float tremble = (float) Math.sin(System.currentTimeMillis() * 0.02) * 0.5f;
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(tremble));
            }
            default -> {
                pose.translate(0, 0, -0.03f * s);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity == null) return;

        if (PUSHED_ENTITIES.remove(entity.getUUID())) {
            event.getPoseStack().popPose();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (reactions.isEmpty()) return;

        EXPIRED_BUFFER.clear();
        for (Map.Entry<UUID, ReactionState> entry : reactions.entrySet()) {
            ReactionState rs = entry.getValue();
            if (rs.elapsedTicks >= rs.durationTicks) {
                EXPIRED_BUFFER.add(entry.getKey());
            } else {
                rs.elapsedTicks++;
            }
        }

        for (int i = 0; i < EXPIRED_BUFFER.size(); i++) {
            UUID id = EXPIRED_BUFFER.get(i);
            reactions.remove(id);
            PUSHED_ENTITIES.remove(id);
        }
    }

    private static float easeIn(float t) {
        return t * t;
    }

    private static final class ReactionState {
        final LivingEntity entity;
        final String preset;
        final int durationTicks;
        final float strength;
        int elapsedTicks;

        ReactionState(LivingEntity e, String preset, int durationTicks, float strength) {
            this.entity = e;
            this.preset = preset;
            this.durationTicks = durationTicks;
            this.strength = strength;
            this.elapsedTicks = 0;
        }
    }
}
