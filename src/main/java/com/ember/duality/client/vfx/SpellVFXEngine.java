package com.ember.duality.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;

/**
 * Client-only high-performance Spell VFX engine.
 * Executes mathematically-driven 5-stage visual sequences (CAST START -> CHARGE -> POWER PEAK -> RELEASE -> TRAVEL -> IMPACT)
 * for all 9 elemental spell families using plane-oriented particle figures, focal point compression, directional release jets,
 * and 3-tier layered impacts.
 *
 * <p>The circle itself is not drawn here. {@link com.ember.duality.client.spellcircle.SpellCircleRenderer}
 * owns it as procedural geometry, following the cast window the server stamped; this engine supplies the
 * particle accents around it.
 */
@OnlyIn(Dist.CLIENT)
public final class SpellVFXEngine {

    private SpellVFXEngine() {}

    public static void triggerCastStage(int casterEntityId, @Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId, float progress) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Entity caster = mc.level.getEntity(casterEntityId);
        if (caster == null || !caster.isAlive()) return;

        Vec3 look = caster.getLookAngle();
        Vec3 origin = caster.position().add(0.0, caster.getBbHeight() * 0.6, 0.0).add(look.scale(0.55));
        String path = elementId.getPath();

        switch (path) {
            case "fire" -> renderFireCast(mc, caster, origin, look, progress);
            case "ice" -> renderIceCast(mc, caster, origin, look, progress);
            case "lightning" -> renderLightningCast(mc, caster, origin, look, progress);
            case "water" -> renderWaterCast(mc, caster, origin, look, progress);
            case "earth" -> renderEarthCast(mc, caster, origin, look, progress);
            case "nature" -> renderNatureCast(mc, caster, origin, look, progress);
            case "light" -> renderLightCast(mc, caster, origin, look, progress);
            case "darkness" -> renderDarknessCast(mc, caster, origin, look, progress);
            case "wind" -> renderWindCast(mc, caster, origin, look, progress);
            default -> renderGenericCast(mc, origin, look, progress);
        }
    }

    public static void triggerImpactVFX(double x, double y, double z, @Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 pos = new Vec3(x, y, z);
        String path = elementId.getPath();

        switch (path) {
            case "fire" -> renderFireImpact(mc, pos);
            case "ice" -> renderIceImpact(mc, pos);
            case "lightning" -> renderLightningImpact(mc, pos);
            case "water" -> renderWaterImpact(mc, pos);
            case "earth" -> renderEarthImpact(mc, pos);
            case "nature" -> renderNatureImpact(mc, pos);
            case "light" -> renderLightImpact(mc, pos);
            case "darkness" -> renderDarknessImpact(mc, pos);
            case "wind" -> renderWindImpact(mc, pos);
            default -> renderGenericImpact(mc, pos);
        }
    }

    // =========================================================================
    // MATHEMATICAL GEOMETRY & MOTION HELPERS
    // =========================================================================

    private static Vec3 getRightVector(Vec3 look) {
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
        return right.normalize();
    }

    private static Vec3 getUpVector(Vec3 look, Vec3 right) {
        return right.cross(look).normalize();
    }

    /** Plane-oriented orbital ring of particles */
    private static void renderOrbitalRing(Minecraft mc, Vec3 origin, Vec3 right, Vec3 up, double radius, int count, ParticleOptions particle, double speedMult) {
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            Vec3 offset = right.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
            mc.level.addParticle(particle, origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    offset.x * speedMult, offset.y * speedMult, offset.z * speedMult);
        }
    }

    /** Hexagonal 6-pointed star geometry */
    private static void renderHexagonalStar(Minecraft mc, Vec3 origin, Vec3 right, Vec3 up, double radius, ParticleOptions particle) {
        int points = 6;
        for (int i = 0; i < points; i++) {
            double a1 = (Math.PI * 2.0 * i) / points;
            double a2 = (Math.PI * 2.0 * (i + 2)) / points;
            Vec3 p1 = right.scale(Math.cos(a1) * radius).add(up.scale(Math.sin(a1) * radius));
            Vec3 p2 = right.scale(Math.cos(a2) * radius).add(up.scale(Math.sin(a2) * radius));

            for (int step = 0; step <= 2; step++) {
                double t = step / 2.0;
                Vec3 p = p1.lerp(p2, t);
                mc.level.addParticle(particle, origin.x + p.x, origin.y + p.y, origin.z + p.z, 0, 0.01, 0);
            }
        }
    }

    /** Inward logarithmic spiral converging onto origin */
    private static void renderInwardSpiral(Minecraft mc, Vec3 origin, Vec3 right, Vec3 up, int count, ParticleOptions primary, ParticleOptions secondary) {
        for (int i = 0; i < count; i++) {
            double p = (double) i / count;
            double angle = p * Math.PI * 4.0;
            double radius = (1.0 - p) * 0.9 + 0.1;
            Vec3 offset = right.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
            Vec3 velocity = offset.scale(-0.15);
            mc.level.addParticle(i % 2 == 0 ? primary : secondary,
                    origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    velocity.x, velocity.y, velocity.z);
        }
    }

    /** Dual-axis helical spiral wrapping along aim vector */
    private static void renderHelix(Minecraft mc, Vec3 origin, Vec3 look, Vec3 right, Vec3 up, double radius, int steps, ParticleOptions particle) {
        for (int i = 0; i < steps; i++) {
            double t = (double) i / steps;
            double angle = t * Math.PI * 4.0;
            Vec3 radial = right.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
            Vec3 pos = origin.add(look.scale((t - 0.5) * 0.8)).add(radial);
            mc.level.addParticle(particle, pos.x, pos.y, pos.z, 0, 0.01, 0);
        }
    }

    /** Directional velocity-driven conical release jet */
    private static void renderConeRelease(Minecraft mc, Vec3 origin, Vec3 look, int count, double speed, ParticleOptions primary, ParticleOptions secondary) {
        for (int i = 0; i < count; i++) {
            Vec3 spread = look.add(
                    (Math.random() - 0.5) * 0.35,
                    (Math.random() - 0.5) * 0.35,
                    (Math.random() - 0.5) * 0.35
            ).normalize().scale(speed);
            mc.level.addParticle(i % 2 == 0 ? primary : secondary,
                    origin.x, origin.y, origin.z,
                    spread.x, spread.y, spread.z);
        }
    }

    /** 3-Tier Layered Impact: Core Flash -> Expanding Radial Ring -> Secondary Dissipation */
    private static void renderLayeredImpact(Minecraft mc, Vec3 pos, ParticleOptions flashCore, ParticleOptions ringParticle, ParticleOptions secondaryDebris) {
        // Tier 1: Core Flash
        mc.level.addParticle(flashCore, pos.x, pos.y + 0.3, pos.z, 0, 0, 0);

        // Tier 2: Horizontal Expanding Radial Ring
        int ringCount = 14;
        for (int i = 0; i < ringCount; i++) {
            double angle = (Math.PI * 2.0 * i) / ringCount;
            double dx = Math.cos(angle) * 0.55;
            double dz = Math.sin(angle) * 0.55;
            mc.level.addParticle(ringParticle, pos.x + dx * 0.2, pos.y + 0.2, pos.z + dz * 0.2,
                    dx * 0.12, 0.03, dz * 0.12);
        }

        // Tier 3: Secondary Dissipation
        for (int i = 0; i < 8; i++) {
            double rx = (Math.random() - 0.5) * 0.8;
            double ry = Math.random() * 0.8;
            double rz = (Math.random() - 0.5) * 0.8;
            mc.level.addParticle(secondaryDebris, pos.x + rx, pos.y + ry, pos.z + rz,
                    rx * 0.05, ry * 0.05, rz * 0.05);
        }
    }

    // =========================================================================
    // MULTI-STAGE ELEMENT SPELL ANIMATIONS (9 ELEMENTS)
    // =========================================================================

    // --- 1. FIRE ---
    private static void renderFireCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START (0.00s-0.10s) — Flame Core
            mc.level.addParticle(ParticleTypes.LAVA, origin.x, origin.y, origin.z, 0, 0.02, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE (0.10s-0.30s) — Rotating Ember Rings
            renderOrbitalRing(mc, origin, right, up, 0.5, 8, ParticleTypes.FLAME, 0.04);
            renderOrbitalRing(mc, origin, right, up, 0.3, 6, ParticleTypes.SMALL_FLAME, -0.04);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK (0.30s-0.45s) — Focal Point Compression
            mc.level.addParticle(ParticleTypes.LAVA, origin.x, origin.y, origin.z, 0, 0.05, 0);
            renderOrbitalRing(mc, origin, right, up, 0.2, 8, ParticleTypes.FLAME, -0.08);
        } else {
            // Stage 4: RELEASE (0.45s-0.55s) — Conical Flame Burst
            renderConeRelease(mc, origin, look, 10, 0.38, ParticleTypes.FLAME, ParticleTypes.LAVA);
        }
    }

    private static void renderFireImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.LAVA, ParticleTypes.FLAME, ParticleTypes.CAMPFIRE_COSY_SMOKE);
    }

    // --- 2. ICE ---
    private static void renderIceCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Frost Star Nucleus
            mc.level.addParticle(ParticleTypes.INSTANT_EFFECT, origin.x, origin.y, origin.z, 0, 0, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — 6-Pointed Hexagonal Crystal Star
            renderHexagonalStar(mc, origin, right, up, 0.55, ParticleTypes.SNOWFLAKE);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Focal Frost Compression
            mc.level.addParticle(ParticleTypes.INSTANT_EFFECT, origin.x, origin.y, origin.z, 0, 0, 0);
            renderOrbitalRing(mc, origin, right, up, 0.25, 8, ParticleTypes.SNOWFLAKE, -0.06);
        } else {
            // Stage 4: RELEASE — Crystalline Spike Burst
            renderConeRelease(mc, origin, look, 8, 0.35, ParticleTypes.SNOWFLAKE, ParticleTypes.INSTANT_EFFECT);
        }
    }

    private static void renderIceImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.INSTANT_EFFECT, ParticleTypes.SNOWFLAKE, ParticleTypes.CRIT);
    }

    // --- 3. LIGHTNING ---
    private static void renderLightningCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Arc Node Knot
            mc.level.addParticle(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 0, 0, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Satellite Spark Discharge Nodes + Audio Crackle
            for (int i = 0; i < 4; i++) {
                double angle = (Math.PI * 2.0 * i) / 4.0;
                Vec3 nodePos = origin.add(right.scale(Math.cos(angle) * 0.45)).add(up.scale(Math.sin(angle) * 0.45));
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, nodePos.x, nodePos.y, nodePos.z,
                        (Math.random() - 0.5) * 0.2, (Math.random() - 0.5) * 0.2, (Math.random() - 0.5) * 0.2);
            }
            if (Math.random() < 0.35) {
                mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.45f, 1.6f);
            }
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Dense Arc Focus
            mc.level.addParticle(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 0, 0, 0);
            renderOrbitalRing(mc, origin, right, up, 0.2, 8, ParticleTypes.ELECTRIC_SPARK, -0.08);
        } else {
            // Stage 4: RELEASE — Electric Arc Beam + Trident Thunder Zap Sound
            renderConeRelease(mc, origin, look, 10, 0.45, ParticleTypes.ELECTRIC_SPARK, ParticleTypes.FLASH);
            mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.2f);
        }
    }

    private static void renderLightningImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.FLASH, ParticleTypes.ELECTRIC_SPARK, ParticleTypes.FIREWORK);
        mc.level.playSound(mc.player, pos.x, pos.y, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.95f, 1.0f);
    }

    // --- 4. WATER ---
    private static void renderWaterCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Liquid Sphere Core
            mc.level.addParticle(ParticleTypes.DRIPPING_WATER, origin.x, origin.y, origin.z, 0, 0.01, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Dual-Axis Hydro Helix
            renderHelix(mc, origin, look, right, up, 0.45, 10, ParticleTypes.FALLING_WATER);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Water Compression
            mc.level.addParticle(ParticleTypes.DRIPPING_WATER, origin.x, origin.y, origin.z, 0, 0.04, 0);
            renderOrbitalRing(mc, origin, right, up, 0.2, 8, ParticleTypes.FALLING_WATER, -0.05);
        } else {
            // Stage 4: RELEASE — Water Splash Jet
            renderConeRelease(mc, origin, look, 10, 0.35, ParticleTypes.SPLASH, ParticleTypes.DRIPPING_WATER);
        }
    }

    private static void renderWaterImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.SPLASH, ParticleTypes.SPLASH, ParticleTypes.RAIN);
    }

    // --- 5. EARTH ---
    private static void renderEarthCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 feet = caster.position();

        if (progress < 0.2f) {
            // Stage 1: CAST START — Ground Dust Pedestal
            mc.level.addParticle(ParticleTypes.MYCELIUM, feet.x, feet.y + 0.1, feet.z, 0, 0.02, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Tectonic Ground Ring
            for (int i = 0; i < 8; i++) {
                double angle = (Math.PI * 2.0 * i) / 8.0;
                double dx = Math.cos(angle) * 0.65;
                double dz = Math.sin(angle) * 0.65;
                mc.level.addParticle(ParticleTypes.POOF, feet.x + dx, feet.y + 0.1, feet.z + dz, 0, 0.05, 0);
            }
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Earth Compression
            mc.level.addParticle(ParticleTypes.POOF, feet.x, feet.y + 0.1, feet.z, 0, 0.08, 0);
        } else {
            // Stage 4: RELEASE — Compressed Earth Release
            mc.level.addParticle(ParticleTypes.EXPLOSION_EMITTER, origin.x, origin.y, origin.z, 0, 0, 0);
            renderConeRelease(mc, origin, look, 8, 0.32, ParticleTypes.POOF, ParticleTypes.CRIT);
        }
    }

    private static void renderEarthImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.EXPLOSION_EMITTER, ParticleTypes.POOF, ParticleTypes.CRIT);
    }

    // --- 6. NATURE ---
    private static void renderNatureCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Spore Bloom Bud
            mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, origin.x, origin.y, origin.z, 0, 0.02, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Upward Helical Vine Spiral
            renderHelix(mc, origin, look, right, up, 0.5, 10, ParticleTypes.COMPOSTER);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Bloom Focal Compression
            mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, origin.x, origin.y, origin.z, 0, 0.04, 0);
        } else {
            // Stage 4: RELEASE — Organic Spore Bloom Release
            renderConeRelease(mc, origin, look, 10, 0.3, ParticleTypes.COMPOSTER, ParticleTypes.SPORE_BLOSSOM_AIR);
        }
    }

    private static void renderNatureImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.HAPPY_VILLAGER, ParticleTypes.COMPOSTER, ParticleTypes.GLOW_SQUID_INK);
    }

    // --- 7. LIGHT ---
    private static void renderLightCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Radiant Core
            mc.level.addParticle(ParticleTypes.INSTANT_EFFECT, origin.x, origin.y, origin.z, 0, 0, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Concentric Holy End-Rod Ring + Crystalline Buildup Audio
            renderOrbitalRing(mc, origin, right, up, 0.35, 6, ParticleTypes.END_ROD, 0.01);
            if (Math.random() < 0.35) {
                mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.4f, 1.8f);
                mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.45f, 1.5f);
            }
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Holy Energy Compression
            mc.level.addParticle(ParticleTypes.INSTANT_EFFECT, origin.x, origin.y, origin.z, 0, 0, 0);
            renderOrbitalRing(mc, origin, right, up, 0.2, 8, ParticleTypes.END_ROD, -0.05);
        } else {
            // Stage 4: RELEASE — Holy Radiant Beam Release + Celestial Beam Audio
            renderConeRelease(mc, origin, look, 10, 0.4, ParticleTypes.END_ROD, ParticleTypes.INSTANT_EFFECT);
            mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85f, 1.6f);
            mc.level.playSound(mc.player, origin.x, origin.y, origin.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.5f, 1.7f);
        }
    }

    private static void renderLightImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.INSTANT_EFFECT, ParticleTypes.END_ROD, ParticleTypes.GLOW);
        mc.level.playSound(mc.player, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.95f, 1.9f);
        mc.level.playSound(mc.player, pos.x, pos.y, pos.z, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.6f, 1.8f);
    }

    // --- 8. DARKNESS ---
    private static void renderDarknessCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Void Core
            mc.level.addParticle(ParticleTypes.SQUID_INK, origin.x, origin.y, origin.z, 0, 0, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Inward Logarithmic Converging Spiral
            renderInwardSpiral(mc, origin, right, up, 12, ParticleTypes.SOUL, ParticleTypes.SQUID_INK);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Shadow Implosion Focus
            mc.level.addParticle(ParticleTypes.SQUID_INK, origin.x, origin.y, origin.z, 0, 0, 0);
            renderOrbitalRing(mc, origin, right, up, 0.15, 8, ParticleTypes.SOUL, -0.1);
        } else {
            // Stage 4: RELEASE — Shadow Void Expulsion
            renderConeRelease(mc, origin, look, 10, 0.38, ParticleTypes.SOUL_FIRE_FLAME, ParticleTypes.SQUID_INK);
        }
    }

    private static void renderDarknessImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.SQUID_INK, ParticleTypes.SOUL, ParticleTypes.LARGE_SMOKE);
    }

    // --- 9. WIND ---
    private static void renderWindCast(Minecraft mc, Entity caster, Vec3 origin, Vec3 look, float progress) {
        Vec3 right = getRightVector(look);
        Vec3 up = getUpVector(look, right);

        if (progress < 0.2f) {
            // Stage 1: CAST START — Air Vortex Core
            mc.level.addParticle(ParticleTypes.POOF, origin.x, origin.y, origin.z, 0, 0.02, 0);
        } else if (progress < 0.6f) {
            // Stage 2: CHARGE — Accelerating 3D Tornado Vortex Ring
            renderOrbitalRing(mc, origin, right, up, 0.5, 10, ParticleTypes.CLOUD, 0.08);
        } else if (progress < 0.8f) {
            // Stage 3: POWER PEAK — Air Compression
            mc.level.addParticle(ParticleTypes.POOF, origin.x, origin.y, origin.z, 0, 0.05, 0);
        } else {
            // Stage 4: RELEASE — Compressed Air Release
            renderConeRelease(mc, origin, look, 10, 0.45, ParticleTypes.CLOUD, ParticleTypes.POOF);
        }
    }

    private static void renderWindImpact(Minecraft mc, Vec3 pos) {
        renderLayeredImpact(mc, pos, ParticleTypes.POOF, ParticleTypes.CLOUD, ParticleTypes.SWEEP_ATTACK);
    }

    // --- GENERIC FALLBACK VFX ---
    private static void renderGenericCast(Minecraft mc, Vec3 origin, Vec3 look, float progress) {
        for (int i = 0; i < 4; i++) {
            mc.level.addParticle(ParticleTypes.CRIT, origin.x + (Math.random() - 0.5) * 0.5, origin.y + (Math.random() - 0.5) * 0.5, origin.z + (Math.random() - 0.5) * 0.5, 0, 0.02, 0);
        }
    }

    private static void renderGenericImpact(Minecraft mc, Vec3 pos) {
        for (int i = 0; i < 6; i++) {
            mc.level.addParticle(ParticleTypes.CRIT, pos.x + (Math.random() - 0.5) * 0.6, pos.y + Math.random() * 0.6, pos.z + (Math.random() - 0.5) * 0.6, 0, 0.05, 0);
        }
    }
}
