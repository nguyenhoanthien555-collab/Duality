package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Skill effect broadcasting particle effects around target entities or context position.
 */
public final class ParticleEffect implements SkillEffect {

    private final ResourceLocation particleId;
    private final int count;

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
            serverLevel.sendParticles(options, x, y, z, count, 0.3, 0.5, 0.3, 0.05);
        }
        return true;
    }
}
