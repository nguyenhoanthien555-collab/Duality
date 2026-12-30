package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Restrained, subtle weapon swing trail renderer.
 * <p>
 * Spawns 1 single particle per tick during an active swing window (max 3 ticks).
 * Absolutely ZERO per-frame render loop particle spawning.
 * Guarantees 100% cleanup after expiration.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WeaponTrailRenderer {

    private static final Map<ResourceLocation, TrailState> trails = new java.util.concurrent.ConcurrentHashMap<>();

    private WeaponTrailRenderer() {}

    /** Start a weapon trail effect. */
    public static void start(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        ParticleOptions particle = resolveTrailParticle(profile.getPreset());
        int duration = Math.min(3, Math.max(1, profile.getDurationTicks()));

        trails.put(profile.getId(), new TrailState(entity, particle, duration));
    }

    /** Direct trigger helper for gameplay events & test commands. */
    public static void triggerDirect(LivingEntity entity, ParticleOptions particle, int durationTicks) {
        if (entity == null) return;
        int clampedDuration = Math.min(3, Math.max(1, durationTicks));
        ParticleOptions p = particle != null ? particle : ParticleTypes.CRIT;
        ResourceLocation id = new ResourceLocation("duality", "trail_direct_" + entity.getUUID());
        trails.put(id, new TrailState(entity, p, clampedDuration));
    }

    /** Stop a weapon trail effect. */
    public static void stop(ResourceLocation profileId) {
        if (profileId != null) {
            trails.remove(profileId);
        }
    }

    /** Clear all trails on disconnect or level cleanup. */
    public static void clearAll() {
        trails.clear();
    }

    /** Drive trail lifespan and spawn at most 1 single subtle particle per tick. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (trails.isEmpty()) return;

        List<ResourceLocation> expired = null;
        for (Map.Entry<ResourceLocation, TrailState> entry : trails.entrySet()) {
            TrailState ts = entry.getValue();

            // Unconditional expiration check — guarantees 100% termination
            if (!ts.entity.isAlive() || ts.elapsedTicks >= ts.durationTicks) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(entry.getKey());
                continue;
            }

            ts.elapsedTicks++;

            // Spawn 1 subtle particle per tick along the swing path
            if (ts.entity.level() != null) {
                Vec3 look = ts.entity.getLookAngle();
                Vec3 up = new Vec3(0, 1, 0);
                Vec3 right = look.cross(up).normalize();

                double swingOffset = Math.sin((ts.elapsedTicks / (double) ts.durationTicks) * Math.PI) * 0.4 - 0.2;
                Vec3 pos = ts.entity.position()
                        .add(0, ts.entity.getBbHeight() * 0.65, 0)
                        .add(look.scale(0.8))
                        .add(right.scale(swingOffset));

                ts.entity.level().addParticle(ts.particle, pos.x, pos.y, pos.z, 0, 0.01, 0);
            }
        }

        if (expired != null) {
            for (int i = 0; i < expired.size(); i++) {
                trails.remove(expired.get(i));
            }
        }
    }

    private static ParticleOptions resolveTrailParticle(String preset) {
        if (preset == null) return ParticleTypes.CRIT;
        return switch (preset) {
            case "holy", "greatsword" -> ParticleTypes.END_ROD;
            case "dark", "execution_slash" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "blood", "dagger" -> ParticleTypes.DAMAGE_INDICATOR;
            case "spear" -> ParticleTypes.ELECTRIC_SPARK;
            default -> ParticleTypes.CRIT;
        };
    }

    private static final class TrailState {
        final LivingEntity entity;
        final ParticleOptions particle;
        final int durationTicks;
        int elapsedTicks;

        TrailState(LivingEntity entity, ParticleOptions particle, int durationTicks) {
            this.entity = entity;
            this.particle = particle;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }
    }
}
