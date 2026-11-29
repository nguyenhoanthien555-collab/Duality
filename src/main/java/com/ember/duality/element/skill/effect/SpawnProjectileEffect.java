package com.ember.duality.element.skill.effect;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.ProjectileEvents;
import com.ember.duality.element.projectile.ProjectileRegistry;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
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
        projectile.setElementalApplicationModifiers(
                context.getApplicationIntensityBonus(),
                context.getApplicationDurationMultiplier()
        );
        // Handed over at launch so the impact pipeline resolves for the rung that fired it; the collision
        // handler builds its context from the victim and cannot see this cast's.
        projectile.setPowerMultiplier(context.getPowerMultiplier());

        ProjectileEvents.ProjectileSpawnEvent event = new ProjectileEvents.ProjectileSpawnEvent(projectile);
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

        context.level().addFreshEntity(projectile);

        com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PROJECTILE_SPAWNED entityId={} projectileDef={} skill={} caster={}",
                projectile.getId(), projectileId, skill.getId(), caster.getUUID());

        emitLaunchPuff(context, def, caster);

        ElementDebugManager.recordTraceStage(
                caster.getUUID(),
                "Projectile Spawn",
                "Spawned projectile " + projectileId + " for skill " + skill.getId(),
                1_000L
        );

        return true;
    }

    /** Particles in the muzzle puff. Deliberately tiny — this is a departure cue, not an explosion. */
    private static final int LAUNCH_PUFF_PARTICLES = 4;
    /** Spread of the puff in blocks; tight enough to read as originating from the caster's hand. */
    private static final double LAUNCH_PUFF_SPREAD = 0.12;

    /**
     * Small burst at the muzzle as the projectile departs, using the projectile's own trail particle
     * so the launch and the flight read as the same element.
     *
     * <p>Placed at the spawn point (eye + half a block along the look vector) rather than at the
     * caster's feet, so the cue appears where the player is aiming. Kept to a handful of particles
     * with near-zero spread: the projectile itself is the thing to watch, and a large puff at the
     * muzzle would sit directly over the crosshair at the moment the player wants to track the shot.
     */
    private static void emitLaunchPuff(@Nonnull ElementSkillContext context,
                                       @Nonnull ProjectileDefinition def,
                                       @Nonnull LivingEntity caster) {
        if (!(context.level() instanceof ServerLevel serverLevel)) return;

        Vec3 muzzle = caster.getEyePosition().add(caster.getLookAngle().scale(0.5));
        ParticleEffect.emitBurst(serverLevel, def.getTrailParticle(),
                muzzle.x, muzzle.y, muzzle.z,
                LAUNCH_PUFF_PARTICLES, LAUNCH_PUFF_SPREAD, 0.01);
    }
}
