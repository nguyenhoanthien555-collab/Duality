package com.ember.duality.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;

/**
 * Client-only restrained Spell VFX accent engine.
 *
 * <p>Supplies crisp, subtle particle accents complementing the procedural
 * {@link com.ember.duality.client.spellcircle.SpellCircleRenderer} geometry. All client-side
 * {@code playSound} calls were removed (server-side {@code SpellAudio} owns audio cleanly,
 * eliminating machine-gun crackling), and fat {@code EXPLOSION_EMITTER}/{@code POOF}/{@code CLOUD}
 * fog spam was replaced with small, sharp, non-blinding spark accents.
 */
@OnlyIn(Dist.CLIENT)
public final class SpellVFXEngine {

    private SpellVFXEngine() {}

    public static void triggerCastStage(int casterEntityId, @Nonnull ResourceLocation elementId,
                                        @Nonnull ResourceLocation skillId, float progress) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Entity caster = mc.level.getEntity(casterEntityId);
        if (caster == null || !caster.isAlive()) return;

        Vec3 look = caster.getLookAngle();
        Vec3 origin = caster.position().add(0.0, caster.getBbHeight() * 0.6, 0.0).add(look.scale(0.55));
        String path = elementId.getPath();

        switch (path) {
            case "fire" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.SMALL_FLAME, ParticleTypes.FLAME, 0.34, false);
            case "ice" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.SNOWFLAKE, ParticleTypes.CRIT, 0.32, true);
            case "lightning" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.ELECTRIC_SPARK, ParticleTypes.CRIT, 0.38, false);
            case "water" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.DRIPPING_WATER, ParticleTypes.SPLASH, 0.30, false);
            case "earth" -> renderEarthCast(mc, caster, origin, look, progress);
            case "nature" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.SPORE_BLOSSOM_AIR, ParticleTypes.COMPOSTER, 0.28, false);
            case "light" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.END_ROD, ParticleTypes.GLOW, 0.32, false);
            case "darkness" -> renderDarknessCast(mc, origin, look, progress);
            case "wind" -> renderCast(mc, origin, look, progress,
                    ParticleTypes.ENCHANTED_HIT, ParticleTypes.SWEEP_ATTACK, 0.38, false);
            default -> renderGenericCast(mc, origin);
        }
    }

    public static void triggerImpactVFX(double x, double y, double z,
                                        @Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 pos = new Vec3(x, y, z);
        String path = elementId.getPath();

        switch (path) {
            case "fire" -> renderImpact(mc, pos, ParticleTypes.FLAME, ParticleTypes.SMALL_FLAME);
            case "ice" -> renderImpact(mc, pos, ParticleTypes.SNOWFLAKE, ParticleTypes.CRIT);
            case "lightning" -> renderImpact(mc, pos, ParticleTypes.ELECTRIC_SPARK, ParticleTypes.CRIT);
            case "water" -> renderImpact(mc, pos, ParticleTypes.SPLASH, ParticleTypes.DRIPPING_WATER);
            case "earth" -> renderImpact(mc, pos, ParticleTypes.CRIT, ParticleTypes.ASH);
            case "nature" -> renderImpact(mc, pos, ParticleTypes.COMPOSTER, ParticleTypes.SPORE_BLOSSOM_AIR);
            case "light" -> renderImpact(mc, pos, ParticleTypes.END_ROD, ParticleTypes.GLOW);
            case "darkness" -> renderImpact(mc, pos, ParticleTypes.SOUL, ParticleTypes.REVERSE_PORTAL);
            case "wind" -> renderImpact(mc, pos, ParticleTypes.SWEEP_ATTACK, ParticleTypes.CRIT);
            default -> renderImpact(mc, pos, ParticleTypes.CRIT, ParticleTypes.ENCHANTED_HIT);
        }
    }

    private static Vec3 getRightVector(Vec3 look) {
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
        return right.normalize();
    }

    private static Vec3 getUpVector(Vec3 look, Vec3 right) {
        return right.cross(look).normalize();
    }

    private static void emitAccent(Minecraft mc, ParticleOptions particle, boolean force,
                                   double x, double y, double z, double vx, double vy, double vz) {
        if (mc.level == null) return;
        mc.level.addParticle(particle, force, x, y, z, vx, vy, vz);
    }

    private static void renderOrbitalRing(Minecraft mc, Vec3 origin, Vec3 right, Vec3 up,
                                          double radius, int count, ParticleOptions particle, double speedMult) {
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            Vec3 offset = right.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
            emitAccent(mc, particle, false,
                    origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    offset.x * speedMult, offset.y * speedMult, offset.z * speedMult);
        }
    }

    private static void renderConeRelease(Minecraft mc, Vec3 origin, Vec3 look, int count,
                                          double speed, ParticleOptions primary, ParticleOptions secondary) {
        for (int i = 0; i < count; i++) {
            Vec3 spread = look.add(
                    (Math.random() - 0.5) * 0.28,
                    (Math.random() - 0.5) * 0.28,
                    (Math.random() - 0.5) * 0.28
            ).normalize().scale(speed);
            emitAccent(mc, i % 2 == 0 ? primary : secondary, true,
                    origin.x, origin.y, origin.z,
                    spread.x, spread.y, spread.z);
        }
    }

    private static void renderCast(Minecraft mc, Vec3 origin, Vec3 look, float progress,
                                   ParticleOptions primary, ParticleOptions secondary,
                                   double releaseSpeed, boolean starShape) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            emitAccent(mc, primary, false, origin.x, origin.y, origin.z, 0, 0.015, 0);
        } else if (progress < 0.65f) {
            if (starShape) {
                renderOrbitalRing(mc, origin, right, up, 0.42, 6, primary, 0.02);
            } else {
                renderOrbitalRing(mc, origin, right, up, 0.36, 4, primary, 0.03);
            }
        } else if (progress < 0.85f) {
            renderOrbitalRing(mc, origin, right, up, 0.18, 4, secondary, -0.05);
        } else {
            renderConeRelease(mc, origin, look, 5, releaseSpeed, primary, secondary);
        }
    }

    private static void renderEarthCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 feet = caster.position();
        if (progress < 0.2f) {
            emitAccent(mc, ParticleTypes.MYCELIUM, false, feet.x, feet.y + 0.08, feet.z, 0, 0.015, 0);
        } else if (progress < 0.85f) {
            for (int i = 0; i < 4; i++) {
                double angle = (Math.PI * 2.0 * i) / 4.0 + progress * 4.0;
                emitAccent(mc, ParticleTypes.ASH, false,
                        feet.x + Math.cos(angle) * 0.55, feet.y + 0.08, feet.z + Math.sin(angle) * 0.55,
                        0, 0.025, 0);
            }
        } else {
            renderConeRelease(mc, origin, look, 5, 0.30, ParticleTypes.CRIT, ParticleTypes.ASH);
        }
    }

    private static void renderDarknessCast(Minecraft mc, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            emitAccent(mc, ParticleTypes.REVERSE_PORTAL, false, origin.x, origin.y, origin.z, 0, 0, 0);
        } else if (progress < 0.85f) {
            for (int i = 0; i < 4; i++) {
                double p = (double) i / 4.0;
                double angle = p * Math.PI * 2.0 + progress * 5.0;
                double r = 0.50 * (1.0 - progress * 0.5);
                Vec3 offset = right.scale(Math.cos(angle) * r).add(up.scale(Math.sin(angle) * r));
                emitAccent(mc, i % 2 == 0 ? ParticleTypes.SOUL : ParticleTypes.REVERSE_PORTAL, false,
                        origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                        -offset.x * 0.12, -offset.y * 0.12, -offset.z * 0.12);
            }
        } else {
            renderConeRelease(mc, origin, look, 5, 0.34, ParticleTypes.SOUL_FIRE_FLAME, ParticleTypes.REVERSE_PORTAL);
        }
    }

    private static void renderImpact(Minecraft mc, Vec3 pos,
                                     ParticleOptions ringParticle, ParticleOptions accent) {
        // Crisp compact impact: 6 radial motes + 3 tight accents, zero blinding clouds.
        int ringCount = 6;
        for (int i = 0; i < ringCount; i++) {
            double angle = (Math.PI * 2.0 * i) / ringCount;
            double dx = Math.cos(angle) * 0.42;
            double dz = Math.sin(angle) * 0.42;
            emitAccent(mc, ringParticle, true,
                    pos.x + dx * 0.18, pos.y + 0.16, pos.z + dz * 0.18,
                    dx * 0.12, 0.025, dz * 0.12);
        }
        for (int i = 0; i < 3; i++) {
            double rx = (Math.random() - 0.5) * 0.45;
            double ry = Math.random() * 0.40;
            double rz = (Math.random() - 0.5) * 0.45;
            emitAccent(mc, accent, false,
                    pos.x + rx, pos.y + ry, pos.z + rz,
                    rx * 0.04, ry * 0.04, rz * 0.04);
        }
    }

    private static void renderGenericCast(Minecraft mc, Vec3 origin) {
        for (int i = 0; i < 3; i++) {
            emitAccent(mc, ParticleTypes.CRIT, false,
                    origin.x + (Math.random() - 0.5) * 0.35,
                    origin.y + (Math.random() - 0.5) * 0.35,
                    origin.z + (Math.random() - 0.5) * 0.35,
                    0, 0.02, 0);
        }
    }
}
