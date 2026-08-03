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
 * Renders ground impact bursts — dust, stone shards, elemental
 * effects radiating from a point of impact.
 *
 * Supports styles: dust, stone, holy, dark, lava, snow.
 * Radius and particle count are profile-configurable.
 */
public final class GroundImpactRenderer {

    private static final Random RNG = new Random();

    private GroundImpactRenderer() {}

    /** Emit a ground impact burst. */
    public static void burst(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Vec3 pos = getCenter(context);
        ParticleOptions particle = resolveStyle(profile.getPreset());
        double radius = profile.getRadius();
        float strength = profile.getStrength();
        int count = (int) (20 * strength * (radius / 3.0));
        count = Math.min(count, 120);

        // Ring burst outward
        for (int i = 0; i < count; i++) {
            double angle = RNG.nextDouble() * Math.PI * 2;
            double dist = RNG.nextDouble() * radius;
            double x = pos.x + Math.cos(angle) * dist;
            double z = pos.z + Math.sin(angle) * dist;
            double vx = Math.cos(angle) * 0.15 * (dist / radius);
            double vz = Math.sin(angle) * 0.15 * (dist / radius);
            level.addParticle(particle, x, pos.y + 0.05, z, vx, 0.05 + RNG.nextDouble() * 0.15, vz);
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
            case "dust" -> ParticleTypes.CLOUD;
            case "stone" -> ParticleTypes.WHITE_ASH;
            case "holy" -> ParticleTypes.END_ROD;
            case "dark" -> ParticleTypes.SOUL;
            case "lava" -> ParticleTypes.LAVA;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            default -> ParticleTypes.CLOUD;
        };
    }
}
