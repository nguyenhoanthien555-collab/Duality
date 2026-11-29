package com.ember.duality.mob.rarity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class MobRarityRenderer {

    /**
     * Radius of the Godlike ground ring.
     *
     * <p>Sprint 36: raised from 0.7 so the ring reads as an aura the mob stands in rather than a halo
     * clinging to it. Sprint 36 justified the change by the Godlike 1.40 scale multiplier making a
     * zombie roughly 0.84 blocks wide, which is not what happens: {@link MobRarity#getScale()} is read
     * only by {@code ThreatTier.getScale()}, which nothing calls, so no rarity has ever changed an
     * entity's size and a Godlike zombie is the vanilla 0.6 blocks wide. The wider ring is still the
     * right value — 0.7 sits close enough to a 0.3 half-width silhouette to crowd it — but the reason
     * is spacing, not scaling, and the old note would send the next reader looking for a resize that
     * does not exist.
     */
    private static final double RING_RADIUS = 1.15;

    /**
     * Per-tier particle emission.
     *
     * <p><strong>Sprint 36 density pass.</strong> Tiers stack cumulatively — a Godlike mob runs all
     * five blocks — so the top tier was emitting roughly 100 particles/second and burying its own
     * model. Every stream here was roughly halved (longer intervals, smaller counts) for a Godlike
     * total near 40 particles/second, the low end of the 40–50% target because the reported symptom
     * was occlusion. Particle types, ring shapes and burst cadence are unchanged, so each tier keeps
     * its visual identity — there is simply more space between the particles.
     */
    public static void tickParticles(LivingEntity entity, MobRarity rarity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        int visual = rarity.getVisualLevel();
        if (visual <= 0) return;

        long tick = entity.level().getGameTime();
        Vec3 pos = entity.position().add(0, entity.getBbHeight() * 0.5, 0);

        // Uncommon (1): subtle, occasional
        if (visual >= 1 && tick % 30 == 0) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    pos.x, pos.y + 0.8, pos.z,
                    1, 0.2, 0.3, 0.2, 0);
        }

        // Rare (2): permanent subtle particles
        if (visual >= 2 && tick % 12 == 0) {
            level.sendParticles(ParticleTypes.ENCHANT,
                    pos.x, pos.y + 0.5, pos.z,
                    2, 0.3, 0.5, 0.3, 0.02);
        }

        // Epic (3): glow particles
        if (visual >= 3 && tick % 8 == 0) {
            level.sendParticles(ParticleTypes.DRAGON_BREATH,
                    pos.x, pos.y + 0.4, pos.z,
                    1, 0.35, 0.4, 0.35, 0.01);
            if (tick % 16 == 0) {
                level.sendParticles(ParticleTypes.END_ROD,
                        pos.x, pos.y + 1.2, pos.z,
                        1, 0.2, 0.1, 0.2, 0);
            }
        }

        // Legendary (4): aura + lightning-like particles
        if (visual >= 4) {
            if (tick % 6 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x, pos.y + 0.3, pos.z,
                        1, 0.4, 0.5, 0.4, 0.01);
            }
            if (tick % 20 == 0) {
                for (int i = 0; i < 4; i++) {
                    double angle = (Math.PI * 2 * i / 4) + (tick * 0.05);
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
            if (tick % 4 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x, pos.y + 0.2, pos.z,
                        1, 0.5, 0.6, 0.5, 0.01);
                level.sendParticles(ParticleTypes.DRAGON_BREATH,
                        pos.x, pos.y + 0.6, pos.z,
                        1, 0.6, 0.5, 0.6, 0.005);
            }
            // Particle ring
            if (tick % 10 == 0) {
                for (int i = 0; i < 6; i++) {
                    double angle = (Math.PI * 2 * i / 6) + (tick * 0.08);
                    double px = pos.x + Math.cos(angle) * RING_RADIUS;
                    double pz = pos.z + Math.sin(angle) * RING_RADIUS;
                    level.sendParticles(ParticleTypes.END_ROD,
                            px, pos.y - 0.2 + Math.sin(angle * 3 + tick * 0.1) * 0.3, pz,
                            1, 0, 0, 0, 0);
                }
            }
            // Large burst occasionally
            if (tick % 60 == 0) {
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8;
                    level.sendParticles(ParticleTypes.ENCHANT,
                            pos.x + Math.cos(angle) * 1.5, pos.y + 0.5, pos.z + Math.sin(angle) * 1.5,
                            1, 0, 0.05, 0, 0);
                }
            }
        }
    }
}
