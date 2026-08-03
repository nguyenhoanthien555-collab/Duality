package com.ember.duality.client.combatfeel;

import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Spawns directional hit sparks at the point of impact.
 *
 * Supports visual styles: holy (gold), dark (purple), balance (white),
 * blood (red), metal (yellow), magic (enchant), boss (large), godlike (huge).
 * Particle count and spread are determined by profile strength and radius.
 */
public final class SparkRenderer {

    private static final Random RNG = new Random();

    private SparkRenderer() {}

    /** Emit hit sparks. */
    public static void emit(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Vec3 pos = getImpactPos(context);
        ParticleOptions particle = resolveStyle(profile.getPreset());
        int count = sparkCount(profile, context);

        double radius = profile.getRadius();
        for (int i = 0; i < count; i++) {
            double ox = (RNG.nextDouble() - 0.5) * radius;
            double oy = (RNG.nextDouble() - 0.5) * radius * 0.6;
            double oz = (RNG.nextDouble() - 0.5) * radius;
            level.addParticle(particle,
                    pos.x + ox, pos.y + oy + 1.0, pos.z + oz,
                    ox * 0.3, oy * 0.3 + 0.05, oz * 0.3);
        }
    }

    private static Vec3 getImpactPos(CombatFeelContext ctx) {
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getTargetEntity() != null) return ctx.getTargetEntity().position().add(0, 1, 0);
        if (ctx.getPlayer() != null) return ctx.getPlayer().position().add(0, 1, 0);
        return Vec3.ZERO;
    }

    private static int sparkCount(CombatFeelProfile profile, CombatFeelContext ctx) {
        int base = (int) (8 * profile.getStrength());
        if (ctx.isCritical()) base = (int) (base * 1.8);
        if (ctx.isBlocked()) base = (int) (base * 2.5);
        if (ctx.isComboFinisher()) base = (int) (base * (1f + ctx.getComboLength() * 0.3f));
        return Math.min(base, 80);
    }

    private static ParticleOptions resolveStyle(String preset) {
        if (preset == null) return ParticleTypes.CRIT;
        return switch (preset) {
            case "holy" -> ParticleTypes.END_ROD;
            case "dark" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "balance" -> ParticleTypes.FIREWORK;
            case "blood" -> ParticleTypes.DAMAGE_INDICATOR;
            case "metal" -> ParticleTypes.CRIT;
            case "magic" -> ParticleTypes.ENCHANT;
            case "boss" -> ParticleTypes.ELECTRIC_SPARK;
            case "godlike" -> ParticleTypes.DRAGON_BREATH;
            default -> ParticleTypes.CRIT;
        };
    }
}
