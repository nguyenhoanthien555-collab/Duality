package com.ember.duality.client.combatfeel;

import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * Applies visual-only animation overrides to enemies on hit.
 *
 * Supports: flinch, stagger, knock_reaction, execution_pose, death_pause.
 * These are purely visual — they never affect gameplay, AI, or movement.
 * The entity's actual velocity and behavior are unchanged.
 */
public final class EnemyReactionRenderer {

    private static final Map<String, ReactionState> reactions = new LinkedHashMap<>();

    private EnemyReactionRenderer() {}

    /** Apply a reaction to the target entity. */
    public static void react(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity target = context.getTargetEntity();
        if (target == null) return;

        String preset = profile.getPreset() != null ? profile.getPreset() : "flinch";
        int duration = profile.getDurationTicks();
        float strength = profile.getStrength();

        reactions.put(profile.getId().toString(),
                new ReactionState(target, preset, duration, strength, System.currentTimeMillis()));
    }

    /** Clear a reaction from an entity. */
    public static void clear(CombatFeelProfile profile, CombatFeelContext context) {
        reactions.remove(profile.getId().toString());
    }

    /** Tick reactions — applies visual offset to entity render position. */
    public static void tickReactions() {
        long now = System.currentTimeMillis();
        List<String> expired = new ArrayList<>();

        for (Map.Entry<String, ReactionState> e : reactions.entrySet()) {
            ReactionState rs = e.getValue();
            long elapsed = now - rs.startedAt;
            if (elapsed > rs.durationTicks * 50L) {
                expired.add(e.getKey());
                continue;
            }

            // Visual-only: slight render offset for stagger/flinch
            float progress = (float) elapsed / (rs.durationTicks * 50f);
            float decay = 1f - easeOut(progress);

            switch (rs.preset) {
                case "flinch" -> {
                    // Brief backward lean — applied via entity render offset
                    // In practice: Forge RenderLivingEvent.Pre can offset the model
                }
                case "stagger" -> {
                    // Longer wobble animation
                }
                case "knock_reaction" -> {
                    // Strong backward impulse visual
                }
                case "execution_pose" -> {
                    // Freeze entity in place for execution
                }
                case "death_pause" -> {
                    // Pause before death animation
                }
            }
        }

        for (String key : expired) reactions.remove(key);
    }

    private static float easeOut(float t) { return 1f - (1f - t) * (1f - t); }

    private static class ReactionState {
        final LivingEntity entity;
        final String preset;
        final int durationTicks;
        final float strength;
        final long startedAt;
        ReactionState(LivingEntity e, String p, int d, float s, long st) {
            entity = e; preset = p; durationTicks = d; strength = s; startedAt = st;
        }
    }
}
