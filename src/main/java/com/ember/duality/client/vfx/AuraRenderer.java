package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders entity-attached aura effects — orbiting particle rings that follow living entities.
 * <p>
 * Handles AURA and ENTITY categories. Driven deterministically by game ticks with zero per-tick array allocations.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AuraRenderer {

    private static final Map<String, AuraState> auras = new java.util.concurrent.ConcurrentHashMap<>();

    private AuraRenderer() {}

    /** Attach an aura effect to the source entity in the context. */
    public static void attach(VFXProfile profile, VFXContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        int duration = Math.max(1, profile.getDurationTicks());

        auras.put(profile.getId().toString(), new AuraState(profile, context, entity, particle, duration));
    }

    /** Remove an aura from its entity. */
    public static void detach(VFXProfile profile, VFXContext context) {
        auras.remove(profile.getId().toString());
    }

    /** Clear all active auras on level disconnect. */
    public static void clearAll() {
        auras.clear();
    }

    /** Render all active auras each client tick. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (auras.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();

        // Auras are entity-attached, so a paused tick must not advance the ring angle or the duration and must
        // not stack another ring of particles onto a frozen position. Also covers a null level. See
        // EntityParticleEmitter.
        if (EntityParticleEmitter.suppressed(mc)) return;

        List<String> dead = null;
        for (Map.Entry<String, AuraState> entry : auras.entrySet()) {
            AuraState as = entry.getValue();

            // Check entity life & duration
            if (as.entity == null || !as.entity.isAlive() || (!as.profile.isPersistent() && as.elapsedTicks >= as.durationTicks)) {
                if (dead == null) dead = new ArrayList<>();
                dead.add(entry.getKey());
                continue;
            }

            as.elapsedTicks++;

            // Spawn ring particles
            double r = as.profile.getRadius();
            int count = Math.max(4, (int) (r * 0.8));
            Vec3 carry = EntityParticleEmitter.inheritedMotion(as.entity);
            for (int i = 0; i < count; i++) {
                double angle = (Math.PI * 2 * i) / count + (as.elapsedTicks * 0.05);
                double x = as.entity.getX() + Math.cos(angle) * r * 0.5;
                double y = as.entity.getY() + as.entity.getBbHeight() * 0.5 + Math.sin(as.elapsedTicks * 0.03 + i) * 0.3;
                double z = as.entity.getZ() + Math.sin(angle) * r * 0.5;
                EntityParticleEmitter.emit(mc, carry, as.particle, x, y, z, 0, 0.01, 0,
                        EntityParticleEmitter.DEFAULT_LIFETIME);
            }
        }

        if (dead != null) {
            for (int i = 0; i < dead.size(); i++) {
                auras.remove(dead.get(i));
            }
        }
    }

    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.END_ROD;
        return switch (preset) {
            case "holy_spark", "holy" -> ParticleTypes.END_ROD;
            case "dark_mote", "soul" -> ParticleTypes.SOUL;
            case "soul_fire" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "dragon_breath" -> ParticleTypes.DRAGON_BREATH;
            case "flame" -> ParticleTypes.FLAME;
            case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "glow" -> ParticleTypes.GLOW;
            default -> ParticleTypes.END_ROD;
        };
    }

    private static final class AuraState {
        final VFXProfile profile;
        final VFXContext context;
        final LivingEntity entity;
        final ParticleOptions particle;
        final int durationTicks;
        int elapsedTicks;

        AuraState(VFXProfile p, VFXContext c, LivingEntity e, ParticleOptions particle, int durationTicks) {
            this.profile = p;
            this.context = c;
            this.entity = e;
            this.particle = particle;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }
    }
}
