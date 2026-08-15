package com.ember.duality.element.client;

import com.ember.duality.Duality;
import com.ember.duality.element.network.AfflictionSnapshot;
import com.ember.duality.element.network.ClientElementCache;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Lightweight, cache-driven visual renderer for active elemental states.
 * Renders distinct elemental auras around entities with active afflictions.
 * The cache is populated by server state snapshots, so auras cleanly disappear
 * as soon as the elemental affliction expires or is consumed by a reaction.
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

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) continue;
            if (mc.player.distanceToSqr(living) > MAX_RENDER_DISTANCE_SQR) continue;

            List<AfflictionSnapshot> afflictions = ClientElementCache.getAfflictions(living.getUUID());
            if (afflictions.isEmpty()) {
                afflictions = ClientElementCache.getAfflictions(living.getId());
            }
            for (AfflictionSnapshot aura : afflictions) {
                renderAuraForElement(mc, living, aura.elementId().getPath());
            }
        }
    }

    private static void renderAuraForElement(Minecraft mc, LivingEntity living, String element) {
        int tick = living.tickCount + living.getId();
        double x = living.getX();
        double y = living.getY();
        double z = living.getZ();
        double height = living.getBbHeight();
        double radius = Math.max(0.4, living.getBbWidth() * 0.7);

        switch (element) {
            case "fire" -> {
                // Dual swirling flame & ember trail
                if (tick % 2 == 0) {
                    double angle = (tick * 0.18);
                    mc.level.addParticle(ParticleTypes.FLAME,
                            x + Math.cos(angle) * radius,
                            y + height * 0.45 + Math.sin(tick * 0.1) * 0.25,
                            z + Math.sin(angle) * radius,
                            0.0, 0.02, 0.0);
                    mc.level.addParticle(ParticleTypes.SMALL_FLAME,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.35 + Math.sin(tick * 0.1 + Math.PI) * 0.25,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.015, 0.0);
                }
            }
            case "water" -> {
                // Orbiting droplets and splash ring
                if (tick % 3 == 0) {
                    double angle = (tick * 0.12);
                    mc.level.addParticle(ParticleTypes.DRIPPING_WATER,
                            x + Math.cos(angle) * radius,
                            y + height * 0.7,
                            z + Math.sin(angle) * radius,
                            0.0, 0.0, 0.0);
                    mc.level.addParticle(ParticleTypes.FALLING_WATER,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.5,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, -0.01, 0.0);
                }
            }
            case "ice" -> {
                // Cold crystal star orbit
                if (tick % 3 == 0) {
                    double angle = (tick * 0.1);
                    mc.level.addParticle(ParticleTypes.SNOWFLAKE,
                            x + Math.cos(angle) * radius,
                            y + height * 0.5 + Math.cos(tick * 0.15) * 0.2,
                            z + Math.sin(angle) * radius,
                            0.0, 0.005, 0.0);
                }
                if (tick % 6 == 0) {
                    mc.level.addParticle(ParticleTypes.INSTANT_EFFECT,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.0, 0.0);
                }
            }
            case "lightning" -> {
                // Electric crackling sparks across bounding box
                if (tick % 2 == 0) {
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + (Math.random() - 0.5) * (radius * 1.5),
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * (radius * 1.5),
                            (Math.random() - 0.5) * 0.05, 0.02, (Math.random() - 0.5) * 0.05);
                }
            }
            case "nature" -> {
                // Upward spiraling spores and composter motes
                if (tick % 3 == 0) {
                    double angle = (tick * 0.15);
                    mc.level.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR,
                            x + Math.cos(angle) * radius,
                            y + (tick % 40) / 40.0 * height,
                            z + Math.sin(angle) * radius,
                            0.0, 0.02, 0.0);
                    mc.level.addParticle(ParticleTypes.COMPOSTER,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + height * 0.3,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.01, 0.0);
                }
            }
            case "earth" -> {
                // Ground dust ring and mycelium fragments
                if (tick % 3 == 0) {
                    double angle = (tick * 0.08);
                    mc.level.addParticle(ParticleTypes.POOF,
                            x + Math.cos(angle) * radius,
                            y + 0.1,
                            z + Math.sin(angle) * radius,
                            0.0, 0.01, 0.0);
                    mc.level.addParticle(ParticleTypes.MYCELIUM,
                            x + Math.cos(angle + Math.PI) * radius,
                            y + 0.15,
                            z + Math.sin(angle + Math.PI) * radius,
                            0.0, 0.02, 0.0);
                }
            }
            case "light" -> {
                // Ascending radiant motes and holy halo
                if (tick % 3 == 0) {
                    double angle = (tick * 0.12);
                    mc.level.addParticle(ParticleTypes.END_ROD,
                            x + Math.cos(angle) * (radius * 0.8),
                            y + height + 0.25,
                            z + Math.sin(angle) * (radius * 0.8),
                            0.0, 0.01, 0.0);
                    mc.level.addParticle(ParticleTypes.GLOW,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.015, 0.0);
                }
            }
            case "darkness" -> {
                // Inward converging soul wisps and portal motes
                if (tick % 3 == 0) {
                    double angle = (tick * 0.14);
                    mc.level.addParticle(ParticleTypes.SOUL,
                            x + Math.cos(angle) * (radius * 1.2),
                            y + height * 0.5,
                            z + Math.sin(angle) * (radius * 1.2),
                            -Math.cos(angle) * 0.02, 0.01, -Math.sin(angle) * 0.02);
                    mc.level.addParticle(ParticleTypes.REVERSE_PORTAL,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.0, 0.0);
                }
            }
            case "wind" -> {
                // Fast orbital cloud vortex
                if (tick % 2 == 0) {
                    double angle = (tick * 0.25);
                    mc.level.addParticle(ParticleTypes.CLOUD,
                            x + Math.cos(angle) * radius,
                            y + height * 0.45 + Math.sin(tick * 0.2) * 0.3,
                            z + Math.sin(angle) * radius,
                            -Math.sin(angle) * 0.05, 0.02, Math.cos(angle) * 0.05);
                }
            }
            default -> {
                if (tick % 4 == 0) {
                    mc.level.addParticle(ParticleTypes.CRIT,
                            x + (Math.random() - 0.5) * radius,
                            y + Math.random() * height,
                            z + (Math.random() - 0.5) * radius,
                            0.0, 0.01, 0.0);
                }
            }
        }
    }
}
