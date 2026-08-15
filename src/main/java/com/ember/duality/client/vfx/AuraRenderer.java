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
 * Renders entity-attached aura effects — orbiting particle rings that follow living entities.
 * <p>
 * Handles AURA and ENTITY categories. Driven deterministically by game ticks with zero per-tick array allocations.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AuraRenderer {

    private static final Map<String, AuraState> auras = new HashMap<>();
    private static final List<String> DEAD_BUFFER = new ArrayList<>();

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
        DEAD_BUFFER.clear();
    }

    /** Render all active auras each client tick. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (auras.isEmpty()) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        DEAD_BUFFER.clear();
        for (Map.Entry<String, AuraState> entry : auras.entrySet()) {
            AuraState as = entry.getValue();

            // Check entity life & duration
            if (as.entity == null || !as.entity.isAlive() || (!as.profile.isPersistent() && as.elapsedTicks >= as.durationTicks)) {
                DEAD_BUFFER.add(entry.getKey());
                continue;
            }

            as.elapsedTicks++;

            // Spawn ring particles
            double r = as.profile.getRadius();
            int count = Math.max(4, (int) (r * 0.8));
            for (int i = 0; i < count; i++) {
                double angle = (Math.PI * 2 * i) / count + (as.elapsedTicks * 0.05);
                double x = as.entity.getX() + Math.cos(angle) * r * 0.5;
                double y = as.entity.getY() + as.entity.getBbHeight() * 0.5 + Math.sin(as.elapsedTicks * 0.03 + i) * 0.3;
                double z = as.entity.getZ() + Math.sin(angle) * r * 0.5;
                level.addParticle(as.particle, x, y, z, 0, 0.01, 0);
            }
        }

        for (int i = 0; i < DEAD_BUFFER.size(); i++) {
            auras.remove(DEAD_BUFFER.get(i));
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
