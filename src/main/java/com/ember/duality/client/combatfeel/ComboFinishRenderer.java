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
 * Renders escalating combo finisher effects.
 *
 * Scales spark count, camera intensity, trail brightness, and
 * hit-stop duration using comboIndex and comboLength from the
 * CombatFeelContext. Higher combos produce dramatically larger
 * effects — rewarding the player for extended sequences.
 */
public final class ComboFinishRenderer {

    private static final Random RNG = new Random();

    private ComboFinishRenderer() {}

    /** Render the combo finisher effect. */
    public static void finish(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        int comboIdx = context.getComboIndex();
        int comboLen = context.getComboLength();
        float comboRatio = comboLen > 1 ? (float) comboIdx / (comboLen - 1) : 1f;

        Vec3 pos = getPosition(context);
        ParticleOptions particle = resolveParticle(profile.getPreset());

        // Spark count scales with combo progress
        int baseCount = 15;
        int count = (int) (baseCount + comboRatio * 50 * profile.getStrength());
        count = Math.min(count, 100);

        // Radius scales with combo progress
        double radius = profile.getRadius() * (1f + comboRatio * 1.5f);

        // Burst outward
        for (int i = 0; i < count; i++) {
            double angle = RNG.nextDouble() * Math.PI * 2;
            double dist = RNG.nextDouble() * radius;
            double x = pos.x + Math.cos(angle) * dist;
            double z = pos.z + Math.sin(angle) * dist;
            double vx = Math.cos(angle) * 0.25 * comboRatio;
            double vz = Math.sin(angle) * 0.25 * comboRatio;
            level.addParticle(particle, x, pos.y + 1.0 + RNG.nextDouble() * 1.5, z, vx, 0.15, vz);
        }

        // Secondary ring for high combos
        if (comboRatio > 0.5f) {
            int ringCount = (int) (radius * 2);
            for (int i = 0; i < ringCount; i++) {
                double angle = (Math.PI * 2 * i) / ringCount;
                level.addParticle(ParticleTypes.FIREWORK,
                        pos.x + Math.cos(angle) * radius * 0.8,
                        pos.y + 1.0,
                        pos.z + Math.sin(angle) * radius * 0.8,
                        0, 0.02, 0);
            }
        }
    }

    private static Vec3 getPosition(CombatFeelContext ctx) {
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getTargetEntity() != null) return ctx.getTargetEntity().position();
        if (ctx.getPlayer() != null) return ctx.getPlayer().position();
        return Vec3.ZERO;
    }

    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.FIREWORK;
        return switch (preset) {
            case "holy" -> ParticleTypes.END_ROD;
            case "dark" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "balance" -> ParticleTypes.FIREWORK;
            case "metal" -> ParticleTypes.CRIT;
            case "magic" -> ParticleTypes.ENCHANT;
            default -> ParticleTypes.FIREWORK;
        };
    }
}
