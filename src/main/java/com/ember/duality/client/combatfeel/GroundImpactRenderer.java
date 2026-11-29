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
 * Restrained ground impact burst renderer (2-3 particles max).
 */
public final class GroundImpactRenderer {

    private static final Random RNG = new Random();

    private GroundImpactRenderer() {}

    /** Emit a small ground impact burst. */
    public static void burst(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Vec3 pos = getCenter(context);
        ParticleOptions particle = resolveStyle(profile.getPreset());
        int count = 2;

        for (int i = 0; i < count; i++) {
            double angle = RNG.nextDouble() * Math.PI * 2;
            double dist = RNG.nextDouble() * 0.5;
            double x = pos.x + Math.cos(angle) * dist;
            double z = pos.z + Math.sin(angle) * dist;
            level.addParticle(particle, x, pos.y + 0.05, z, 0, 0.02, 0);
        }
    }

    private static Vec3 getCenter(CombatFeelContext ctx) {
        if (ctx.getWorldPosition() != null) return Vec3.atCenterOf(ctx.getWorldPosition());
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getPlayer() != null) return ctx.getPlayer().position();
        return Vec3.ZERO;
    }

    private static ParticleOptions resolveStyle(String preset) {
        if (preset == null) return ParticleTypes.CLOUD;
        return switch (preset) {
            case "stone" -> ParticleTypes.WHITE_ASH;
            case "holy" -> ParticleTypes.END_ROD;
            default -> ParticleTypes.CLOUD;
        };
    }
}
