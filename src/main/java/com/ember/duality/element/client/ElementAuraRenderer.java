package com.ember.duality.element.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.EntityParticleEmitter;
import com.ember.duality.element.network.AfflictionSnapshot;
import com.ember.duality.element.network.ClientElementCache;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Lightweight, cache-driven visual renderer for active elemental states.
 * Renders distinct elemental auras around entities with active afflictions.
 * The cache is populated by server state snapshots, so auras cleanly disappear
 * as soon as the elemental affliction expires or is consumed by a reaction.
 *
 * <p>Every emission goes through {@link EntityParticleEmitter}, which is what keeps the aura attached to a
 * moving mob instead of smearing into a stationary trail behind it, and which clamps particle lifetime so no
 * ghost can accumulate. See that class for why.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ElementAuraRenderer {

    private static final double MAX_RENDER_DISTANCE_SQR = 32.0 * 32.0;

    private ElementAuraRenderer() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (EntityParticleEmitter.suppressed(mc)) return;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) continue;
            if (mc.player.distanceToSqr(living) > MAX_RENDER_DISTANCE_SQR) continue;

            List<AfflictionSnapshot> afflictions = ClientElementCache.getAfflictions(living.getUUID());
            if (afflictions.isEmpty()) {
                afflictions = ClientElementCache.getAfflictions(living.getId());
            }
            if (afflictions.isEmpty()) continue;

            // Resolved once per entity rather than once per particle: an entity can carry several auras and
            // each aura emits more than one particle, and the motion is the same for all of them.
            Vec3 carry = EntityParticleEmitter.inheritedMotion(living);
            for (AfflictionSnapshot aura : afflictions) {
                renderAuraForElement(mc, living, aura.elementId().getPath(), carry);
            }
        }
    }

    private static void spawn(@Nonnull Minecraft mc, @Nonnull Vec3 carry, @Nonnull ParticleOptions type,
                             double x, double y, double z, double dx, double dy, double dz) {
        EntityParticleEmitter.emit(mc, carry, type, x, y, z, dx, dy, dz,
                EntityParticleEmitter.DEFAULT_LIFETIME);
    }

    private static void renderAuraForElement(Minecraft mc, LivingEntity living, String element,
                                             @Nonnull Vec3 carry) {
        int tick = living.tickCount + living.getId();
        double x = living.getX();
        double y = living.getY();
        double z = living.getZ();
        double height = living.getBbHeight();
        // 2026-09-14 global tone-down (owner's verdict: "quá chói, chiếm diện tích quá"): every
        // aura emits at half its old cadence and hugs the body tighter (0.5x width, down from 0.7).
        // The earth case set the precedent - the obstruction was the point, not the identity.
        double radius = Math.max(0.3, living.getBbWidth() * 0.5);

        switch (element) {
            case "fire" -> {
                // Dual swirling flame & ember trail
                if (tick % 4 == 0) {
                    double angle = (tick * 0.18);
                    spawn(mc, carry, ParticleTypes.FLAME,
                            x + Math.cos(angle) * radius,
                            y + height * 0.45 + Math.sin(tick * 0.1) * 0.25,
                            z + Math.sin(angle) * radius,
                            0.0, 0.02, 0.0);
                    spawn(mc, carry, ParticleTypes.SMALL_FLAME,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.35 + Math.sin(tick * 0.1 + Math.PI) * 0.25,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.015, 0.0);
                }
            }
            case "water" -> {
                // Orbiting droplets and splash ring
                if (tick % 6 == 0) {
                    double angle = (tick * 0.12);
                    spawn(mc, carry, ParticleTypes.DRIPPING_WATER,
                            x + Math.cos(angle) * radius,
                            y + height * 0.7,
                            z + Math.sin(angle) * radius,
                            0.0, 0.0, 0.0);
                    spawn(mc, carry, ParticleTypes.FALLING_WATER,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.5,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, -0.01, 0.0);
                }
            }
            case "ice" -> {
                // Cold crystal star orbit
                if (tick % 6 == 0) {
                    double angle = (tick * 0.1);
                    spawn(mc, carry, ParticleTypes.SNOWFLAKE,
                            x + Math.cos(angle) * radius,
                            y + height * 0.5 + Math.cos(tick * 0.15) * 0.2,
                            z + Math.sin(angle) * radius,
                            0.0, 0.005, 0.0);
                }
                if (tick % 12 == 0) {
                    spawn(mc, carry, ParticleTypes.INSTANT_EFFECT,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.0, 0.0);
                }
            }
            case "lightning" -> {
                // Electric crackling sparks across bounding box
                if (tick % 4 == 0) {
                    spawn(mc, carry, ParticleTypes.ELECTRIC_SPARK,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            (Math.random() - 0.5) * 0.05, 0.02, (Math.random() - 0.5) * 0.05);
                }
            }
            case "nature" -> {
                // Upward spiraling spores and composter motes
                if (tick % 6 == 0) {
                    double angle = (tick * 0.15);
                    spawn(mc, carry, ParticleTypes.SPORE_BLOSSOM_AIR,
                            x + Math.cos(angle) * radius,
                            y + (tick % 40) / 40.0 * height,
                            z + Math.sin(angle) * radius,
                            0.0, 0.02, 0.0);
                    spawn(mc, carry, ParticleTypes.COMPOSTER,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.3,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.01, 0.0);
                }
            }
            case "earth" -> {
                // Ground dust ring and mycelium fragments. The dust puff is the fat sprite of the
                // whole aura set, so it fires at half the mycelium's cadence - the owner's verdict
                // on the earth aura was that it obstructed vision, and the dust was the obstruction.
                if (tick % 12 == 0) {
                    double angle = (tick * 0.08);
                    spawn(mc, carry, ParticleTypes.POOF,
                            x + Math.cos(angle) * radius,
                            y + 0.1,
                            z + Math.sin(angle) * radius,
                            0.0, 0.01, 0.0);
                }
                if (tick % 6 == 0) {
                    double angle = (tick * 0.08);
                    spawn(mc, carry, ParticleTypes.MYCELIUM,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + 0.15,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.02, 0.0);
                }
            }
            case "light" -> {
                // Ascending radiant motes and holy halo
                if (tick % 6 == 0) {
                    double angle = (tick * 0.12);
                    spawn(mc, carry, ParticleTypes.END_ROD,
                            x + Math.cos(angle) * (radius * 0.8),
                            y + height + 0.25,
                            z + Math.sin(angle) * (radius * 0.8),
                            0.0, 0.01, 0.0);
                    spawn(mc, carry, ParticleTypes.GLOW,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.015, 0.0);
                }
            }
            case "darkness" -> {
                // Inward converging soul wisps and portal motes
                if (tick % 6 == 0) {
                    double angle = (tick * 0.14);
                    spawn(mc, carry, ParticleTypes.SOUL,
                            x + Math.cos(angle) * (radius * 0.9),
                            y + height * 0.5,
                            z + Math.sin(angle) * (radius * 0.9),
                            -Math.cos(angle) * 0.02, 0.01, -Math.sin(angle) * 0.02);
                    spawn(mc, carry, ParticleTypes.REVERSE_PORTAL,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.0, 0.0);
                }
            }
            case "wind" -> {
                // Fast orbital cloud vortex
                if (tick % 4 == 0) {
                    double angle = (tick * 0.25);
                    spawn(mc, carry, ParticleTypes.CLOUD,
                            x + Math.cos(angle) * radius,
                            y + height * 0.45 + Math.sin(tick * 0.2) * 0.3,
                            z + Math.sin(angle) * radius,
                            -Math.sin(angle) * 0.05, 0.02, Math.cos(angle) * 0.05);
                }
            }
            default -> {
                if (tick % 8 == 0) {
                    spawn(mc, carry, ParticleTypes.CRIT,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.01, 0.0);
                }
            }
        }
    }
}
