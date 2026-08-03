package com.ember.duality.mob.rarity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class MobRarityRenderer {

    private static final double RING_RADIUS = 0.7;

    public static void tickParticles(LivingEntity entity, MobRarity rarity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        int visual = rarity.getVisualLevel();
        if (visual <= 0) return;

        long tick = entity.level().getGameTime();
        Vec3 pos = entity.position().add(0, entity.getBbHeight() * 0.5, 0);

        // Uncommon (1): subtle, occasional
        if (visual >= 1 && tick % 20 == 0) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    pos.x, pos.y + 0.8, pos.z,
                    1, 0.2, 0.3, 0.2, 0);
        }

        // Rare (2): permanent subtle particles
        if (visual >= 2 && tick % 8 == 0) {
            level.sendParticles(ParticleTypes.ENCHANT,
                    pos.x, pos.y + 0.5, pos.z,
                    2, 0.3, 0.5, 0.3, 0.02);
        }

        // Epic (3): glow particles
        if (visual >= 3 && tick % 5 == 0) {
            level.sendParticles(ParticleTypes.DRAGON_BREATH,
                    pos.x, pos.y + 0.4, pos.z,
                    2, 0.35, 0.4, 0.35, 0.01);
            if (tick % 10 == 0) {
                level.sendParticles(ParticleTypes.END_ROD,
                        pos.x, pos.y + 1.2, pos.z,
                        1, 0.2, 0.1, 0.2, 0);
            }
        }

        // Legendary (4): aura + lightning-like particles
        if (visual >= 4) {
            if (tick % 3 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x, pos.y + 0.3, pos.z,
                        1, 0.4, 0.5, 0.4, 0.01);
            }
            if (tick % 15 == 0) {
                for (int i = 0; i < 6; i++) {
                    double angle = (Math.PI * 2 * i / 6) + (tick * 0.05);
                    double px = pos.x + Math.cos(angle) * 1.0;
                    double pz = pos.z + Math.sin(angle) * 1.0;
                    level.sendParticles(ParticleTypes.END_ROD,
                            px, pos.y + 0.3, pz,
                            1, 0, 0.05, 0, 0);
                }
            }
        }

        // Godlike (5): dramatic aura + particle ring + screen-distance visible
        if (visual >= 5) {
            if (tick % 2 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x, pos.y + 0.2, pos.z,
                        2, 0.5, 0.6, 0.5, 0.01);
                level.sendParticles(ParticleTypes.DRAGON_BREATH,
                        pos.x, pos.y + 0.6, pos.z,
                        1, 0.6, 0.5, 0.6, 0.005);
            }
            // Particle ring
            if (tick % 6 == 0) {
                for (int i = 0; i < 10; i++) {
                    double angle = (Math.PI * 2 * i / 10) + (tick * 0.08);
                    double px = pos.x + Math.cos(angle) * RING_RADIUS;
                    double pz = pos.z + Math.sin(angle) * RING_RADIUS;
                    level.sendParticles(ParticleTypes.END_ROD,
                            px, pos.y - 0.2 + Math.sin(angle * 3 + tick * 0.1) * 0.3, pz,
                            1, 0, 0, 0, 0);
                }
            }
            // Large burst occasionally
            if (tick % 40 == 0) {
                for (int i = 0; i < 12; i++) {
                    double angle = Math.PI * 2 * i / 12;
                    level.sendParticles(ParticleTypes.ENCHANT,
                            pos.x + Math.cos(angle) * 1.5, pos.y + 0.5, pos.z + Math.sin(angle) * 1.5,
                            1, 0, 0.05, 0, 0);
                }
            }
        }
    }
}
