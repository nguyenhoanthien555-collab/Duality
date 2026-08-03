package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders entity-attached aura effects — orbiting particle rings
 * that follow a living entity.
 *
 * Handles AURA and ENTITY categories. Auras are persistent and
 * follow their source entity each tick until detached. Used for
 * boss auras, presence indicators, and entity glow effects.
 *
 * Each aura has its own tick-driven update so it moves with the
 * entity smoothly.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AuraRenderer {

    /** Attached auras: profile ID string → aura state. */
    private static final Map<String, AuraState> auras = new LinkedHashMap<>();

    private static final Random RNG = new Random();

    private AuraRenderer() {}

    // ===== ATTACH / DETACH =====

    /** Attach an aura effect to the source entity in the context. */
    public static void attach(VFXProfile profile, VFXContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        auras.put(profile.getId().toString(),
                new AuraState(profile, context, entity, particle, System.currentTimeMillis()));
    }

    /** Remove an aura from its entity. */
    public static void detach(VFXProfile profile, VFXContext context) {
        auras.remove(profile.getId().toString());
    }

    // ===== TICK =====

    /** Render all active auras each client tick. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        List<String> dead = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, AuraState> entry : auras.entrySet()) {
            AuraState as = entry.getValue();

            // Check if source entity is still alive
            if (as.entity == null || !as.entity.isAlive()) {
                dead.add(entry.getKey());
                continue;
            }

            // Duration check (non-persistent)
            if (!as.profile.isPersistent()) {
                int durationMs = as.profile.getDurationTicks() * 50;
                if (now - as.startedAt > durationMs) {
                    dead.add(entry.getKey());
                    continue;
                }
            }

            // Spawn ring particles
            double r = as.profile.getRadius();
            int count = (int) (r * 0.8);
            for (int i = 0; i < count; i++) {
                double angle = (Math.PI * 2 * i) / count + (as.tick * 0.05);
                double x = as.entity.getX() + Math.cos(angle) * r * 0.5;
                double y = as.entity.getY() + as.entity.getBbHeight() * 0.5
                        + Math.sin(as.tick * 0.03 + i) * 0.3;
                double z = as.entity.getZ() + Math.sin(angle) * r * 0.5;
                level.addParticle(as.particle, x, y, z, 0, 0.01, 0);
            }
            as.tick++;
        }

        for (String key : dead) auras.remove(key);
    }

    /** Called from VFXRenderer tick for compatibility. */
    public static void tick() {
        // Tick handled by @SubscribeEvent above; this is for direct VFXRenderer invocation
    }

    // ===== PARTICLE RESOLUTION =====

    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.ENCHANT;
        return switch (preset) {
            case "end_rod", "holy" -> ParticleTypes.END_ROD;
            case "soul", "dark" -> ParticleTypes.SOUL;
            case "soul_fire", "godlike" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "dragon_breath" -> ParticleTypes.DRAGON_BREATH;
            case "enchant", "legendary" -> ParticleTypes.ENCHANT;
            case "firework", "balance" -> ParticleTypes.FIREWORK;
            case "glow" -> ParticleTypes.GLOW;
            case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "portal" -> ParticleTypes.PORTAL;
            case "flame" -> ParticleTypes.FLAME;
            default -> ParticleTypes.ENCHANT;
        };
    }

    // ===== INNER TYPE =====

    private static class AuraState {
        final VFXProfile profile;
        final VFXContext context;
        final LivingEntity entity;
        final ParticleOptions particle;
        final long startedAt;
        int tick;

        AuraState(VFXProfile p, VFXContext c, LivingEntity e, ParticleOptions pt, long st) {
            this.profile = p; this.context = c; this.entity = e;
            this.particle = pt; this.startedAt = st; this.tick = 0;
        }
    }
}
