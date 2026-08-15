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
 * Spawns subtle, restrained hit sparks at the point of impact.
 * Spawns 1-2 particles max per hit confirmation.
 */
public final class SparkRenderer {

    private static final Random RNG = new Random();

    private SparkRenderer() {}

    /** Emit subtle hit sparks (1-2 particles max). */
    public static void emit(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Vec3 pos = getImpactPos(context);
        ParticleOptions particle = resolveStyle(profile.getPreset());
        int count = sparkCount(profile, context);

        for (int i = 0; i < count; i++) {
            double ox = (RNG.nextDouble() - 0.5) * 0.2;
            double oy = (RNG.nextDouble() - 0.5) * 0.2;
            double oz = (RNG.nextDouble() - 0.5) * 0.2;
            level.addParticle(particle,
                    pos.x + ox, pos.y + oy, pos.z + oz,
                    ox * 0.1, oy * 0.1 + 0.02, oz * 0.1);
        }
    }

    private static Vec3 getImpactPos(CombatFeelContext ctx) {
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getTargetEntity() != null) return ctx.getTargetEntity().position().add(0, ctx.getTargetEntity().getBbHeight() * 0.5, 0);
        if (ctx.getPlayer() != null) return ctx.getPlayer().position().add(0, ctx.getPlayer().getBbHeight() * 0.5, 0);
        return Vec3.ZERO;
    }

    private static int sparkCount(CombatFeelProfile profile, CombatFeelContext ctx) {
        return ctx.isCritical() ? 2 : 1;
    }

    private static ParticleOptions resolveStyle(String preset) {
        if (preset == null) return ParticleTypes.CRIT;
        return switch (preset) {
            case "holy" -> ParticleTypes.END_ROD;
            case "dark" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "blood" -> ParticleTypes.DAMAGE_INDICATOR;
            default -> ParticleTypes.CRIT;
        };
    }
}
