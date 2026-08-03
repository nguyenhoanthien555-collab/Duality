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
 * Renders landing impact effects when the player hits the ground
 * from a significant height.
 *
 * Scales with fall distance — higher falls produce larger dust
 * clouds, wider ground crack particles, and stronger camera jolts.
 */
public final class LandingImpactRenderer {

    private static final Random RNG = new Random();

    private LandingImpactRenderer() {}

    /** Emit a landing impact. */
    public static void land(CombatFeelProfile profile, CombatFeelContext context) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Vec3 pos = context.getWorldPosition() != null
                ? Vec3.atCenterOf(context.getWorldPosition())
                : context.getPlayer() != null ? context.getPlayer().position() : Vec3.ZERO;

        // Fall distance scales effect intensity
        float fallScale = Math.min(1f, context.getDamage() / 20f);
        double radius = profile.getRadius() * (0.5f + fallScale);
        int count = (int) (15 + fallScale * 40);

        // Ground dust ring
        for (int i = 0; i < count; i++) {
            double angle = RNG.nextDouble() * Math.PI * 2;
            double dist = RNG.nextDouble() * radius;
            level.addParticle(ParticleTypes.CLOUD,
                    pos.x + Math.cos(angle) * dist,
                    pos.y + 0.05,
                    pos.z + Math.sin(angle) * dist,
                    Math.cos(angle) * 0.08 * fallScale,
                    0.02,
                    Math.sin(angle) * 0.08 * fallScale);
        }

        // Ground crack particles (inner ring)
        int crackCount = (int) (8 + fallScale * 15);
        for (int i = 0; i < crackCount; i++) {
            double angle = (Math.PI * 2 * i) / crackCount;
            double dist = radius * 0.3;
            level.addParticle(ParticleTypes.WHITE_ASH,
                    pos.x + Math.cos(angle) * dist,
                    pos.y + 0.02,
                    pos.z + Math.sin(angle) * dist,
                    0, 0.04, 0);
        }
    }
}
