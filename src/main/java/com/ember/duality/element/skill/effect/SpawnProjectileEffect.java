package com.ember.duality.element.skill.effect;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.ProjectileEvents;
import com.ember.duality.element.projectile.ProjectileRegistry;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Skill effect responsible for instantiating and spawning universal {@link SkillProjectile} entities.
 */
public final class SpawnProjectileEffect implements SkillEffect {

    private final ResourceLocation projectileId;

    public SpawnProjectileEffect(@Nonnull ResourceLocation projectileId) {
        this.projectileId = Objects.requireNonNull(projectileId, "Projectile ID cannot be null");
    }

    public ResourceLocation getProjectileId() { return projectileId; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.SPAWN_ENTITY;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        if (context.level().isClientSide()) return false;

        LivingEntity caster = context.caster();
        if (caster == null || !caster.isAlive()) return false;

        ProjectileDefinition def = ProjectileRegistry.lookup(projectileId);
        if (def == null) return false;

        SkillProjectile projectile = new SkillProjectile(context.level(), caster, def, skill);

        ProjectileEvents.ProjectileSpawnEvent event = new ProjectileEvents.ProjectileSpawnEvent(projectile);
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

        context.level().addFreshEntity(projectile);

        ElementDebugManager.recordTraceStage(
                caster.getUUID(),
                "Projectile Spawn",
                "Spawned projectile " + projectileId + " for skill " + skill.getId(),
                1_000L
        );

        return true;
    }
}
