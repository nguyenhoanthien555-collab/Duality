package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Skill effect broadcasting particle effects around target entities or context position.
 */
public final class ParticleEffect implements SkillEffect {

    private final ResourceLocation particleId;
    private final int count;

    /**
     * Ceiling on particles emitted by a single burst. Authored skill counts run 15-50, which
     * covers the camera at close range; the identity of the effect is carried by the particle
     * type, not by the volume, so clamping here keeps the element readable without touching the
     * skill JSON.
     */
    private static final int MAX_BURST_PARTICLES = 12;
    /** Scale applied to the authored count before clamping. */
    private static final double BURST_SCALE = 0.4;
    /** Past this distance from the nearest viewer the burst is halved. */
    private static final double BURST_THIN_DISTANCE = 16.0;

    public ParticleEffect(ResourceLocation particleId, int count) {
        this.particleId = particleId;
        this.count = Math.max(1, count);
    }

    public ResourceLocation getParticleId() { return particleId; }
    public int getCount() { return count; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.PARTICLE;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (context.level().isClientSide() || !(context.level() instanceof ServerLevel serverLevel)) return false;

        ResourceLocation id = particleId != null ? particleId : skill.getParticleId();
        if (id == null) return true;

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        if (type != null && type instanceof net.minecraft.core.particles.ParticleOptions options) {
            double x = target != null ? target.getX() : context.position().x;
            double y = target != null ? target.getY() + 1.0 : context.position().y;
            double z = target != null ? target.getZ() : context.position().z;
            serverLevel.sendParticles(options, x, y, z, emitCount(serverLevel, x, y, z), 0.3, 0.5, 0.3, 0.05);
        }
        return true;
    }

    /**
     * Particles to actually emit: the authored count scaled and clamped, then halved for viewers
     * far enough away that the burst is decoration rather than feedback. Never returns less than 1,
     * so an effect always shows something.
     */
    private int emitCount(@Nonnull ServerLevel serverLevel, double x, double y, double z) {
        int scaled = Math.min(MAX_BURST_PARTICLES, (int) Math.round(count * BURST_SCALE));
        if (serverLevel.getNearestPlayer(x, y, z, BURST_THIN_DISTANCE, false) == null) {
            scaled /= 2;
        }
        return Math.max(1, scaled);
    }

    /**
     * Shared emit path for presentation bursts raised outside the effect pipeline: cast charge-up,
     * cast release, and projectile launch. Resolves the particle by id and silently no-ops when the
     * id is absent or does not name a particle that can be sent standalone.
     *
     * <p>Only {@link net.minecraft.core.particles.SimpleParticleType} satisfies the
     * {@link ParticleOptions} check — types needing extra data (block, dust, item) are registered as
     * bare {@code ParticleType} and are skipped rather than throwing.
     *
     * @param spread per-axis gaussian spread passed to the vanilla sender, in blocks
     * @param speed  vanilla particle speed argument; keep low so bursts stay put instead of streaking
     */
    public static void emitBurst(@Nonnull ServerLevel serverLevel, @Nullable ResourceLocation particleId,
                                 double x, double y, double z, int count, double spread, double speed) {
        if (particleId == null || count <= 0) return;

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(particleId);
        if (type instanceof ParticleOptions options) {
            serverLevel.sendParticles(options, x, y, z, count, spread, spread, spread, speed);
        }
    }
}
