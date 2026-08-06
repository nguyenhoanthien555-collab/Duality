package com.ember.duality.element.skill;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.effect.ParticleEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillExecutionReport;
import com.ember.duality.element.skill.effect.SpawnProjectileEffect;
import com.ember.duality.element.skill.target.SkillTargetSelector;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Objects;

/**
 * Server-authoritative skill execution engine resolving targets via {@link SkillTargetSelector}
 * and running effects through {@link com.ember.duality.element.skill.effect.SkillEffectPipeline}.
 */
public final class ElementSkillExecutor {

    private ElementSkillExecutor() {}

    @Nonnull
    public static ElementSkillResult executeSkill(@Nonnull ResourceLocation skillId, @Nonnull ElementSkillContext context) {
        Objects.requireNonNull(skillId, "Skill ID cannot be null");
        Objects.requireNonNull(context, "ElementSkillContext cannot be null");

        LivingEntity caster = context.caster();
        if (caster == null || !caster.isAlive() || context.level().isClientSide()) {
            return ElementSkillResult.failure("Invalid caster or client-side execution.");
        }

        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill == null) {
            return ElementSkillResult.failure("Skill not registered: " + skillId);
        }

        // Validate Cooldown
        if (ElementSkillCooldownManager.isOnCooldown(caster, skillId)) {
            long remainingTicks = ElementSkillCooldownManager.getRemainingCooldownTicks(caster, skillId);
            return ElementSkillResult.failure("Skill on cooldown for " + remainingTicks + " ticks.");
        }

        // Pre-Cast Event
        ElementSkillEvents.SkillPreCastEvent preCastEvent = new ElementSkillEvents.SkillPreCastEvent(skill, context);
        if (MinecraftForge.EVENT_BUS.post(preCastEvent)) {
            return ElementSkillResult.failure("Skill cast canceled by event listener.");
        }

        // Handle Cast Channeling
        if (!skill.isInstant() && skill.getCastTimeTicks() > 0) {
            boolean started = ElementSkillCastManager.startCast(skill, context);
            if (started) {
                return ElementSkillResult.success(0.0, false, List.of(), 0L);
            }
        }

        return executeInstantSkill(skill, context);
    }

    @Nonnull
    public static ElementSkillResult executeInstantSkill(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        long startNanos = System.nanoTime();
        LivingEntity caster = context.caster();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_PIPELINE)) {

            // Fire Cast Event
            ElementSkillEvents.SkillCastEvent castEvent = new ElementSkillEvents.SkillCastEvent(skill, context);
            MinecraftForge.EVENT_BUS.post(castEvent);

            emitCastFlourish(skill, context);

            // Apply Cooldown
            if (skill.getCooldownTicks() > 0) {
                ElementSkillCooldownManager.setCooldown(caster, skill, skill.getCooldownTicks());
            }

            // PROJECTILE skills cast without a resolved target are launch-phase only:
            // run just the spawn steps here; damage/element effects execute on impact
            // via ProjectileCollisionHandler with the real victim as target.
            if (skill.getTargetMode() == TargetMode.PROJECTILE && context.target() == null) {
                int spawned = 0;
                for (SkillEffect effect : skill.getPipeline().getEffects()) {
                    if (effect instanceof SpawnProjectileEffect spawn && spawn.execute(context, skill, caster)) {
                        spawned++;
                    }
                }

                long launchNanos = System.nanoTime() - startNanos;
                ElementSkillResult launchResult = spawned > 0
                        ? ElementSkillResult.success(0.0, true, List.of(), launchNanos)
                        : ElementSkillResult.failure("No projectile spawned for " + skill.getId());

                ElementSkillEvents.SkillFinishedEvent launchFinished =
                        new ElementSkillEvents.SkillFinishedEvent(skill, context, launchResult);
                MinecraftForge.EVENT_BUS.post(launchFinished);

                ElementDebugManager.recordTraceStage(
                        caster.getUUID(),
                        "Skill Pipeline",
                        "Launched " + spawned + " projectile(s) for skill " + skill.getId(),
                        launchNanos
                );

                return launchResult;
            }

            // Part 5 — Target Selection
            List<LivingEntity> targets = SkillTargetSelector.selectTargets(skill.getTargetMode(), skill, context);

            // Fire Hit Event
            ElementSkillEvents.SkillHitEvent hitEvent = new ElementSkillEvents.SkillHitEvent(skill, context, targets, skill.getBaseDamage());
            MinecraftForge.EVENT_BUS.post(hitEvent);

            // Part 4 — Skill Effect Pipeline Execution
            SkillExecutionReport report = skill.getPipeline().execute(context, skill, targets);

            long durationNanos = System.nanoTime() - startNanos;

            ElementSkillResult result = report.fatalFailure()
                    ? ElementSkillResult.failure("Pipeline failed fatally: " + report.warnings())
                    : ElementSkillResult.success(
                    skill.getBaseDamage(),
                    report.successfulEffects() > 0,
                    report.affectedTargets(),
                    durationNanos
            );

            // Fire Finished Event
            ElementSkillEvents.SkillFinishedEvent finishedEvent = new ElementSkillEvents.SkillFinishedEvent(skill, context, result);
            MinecraftForge.EVENT_BUS.post(finishedEvent);

            ElementDebugManager.recordTraceStage(
                    caster.getUUID(),
                    "Skill Pipeline",
                    "Executed skill " + skill.getId() + " on " + report.affectedTargets().size() + " targets",
                    durationNanos
            );

            return result;
        }
    }

    /**
     * Alias method for cast completion callback from {@link ElementSkillCastManager}.
     */
    public static ElementSkillResult executeCastCompletion(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        return executeInstantSkill(skill, context);
    }

    /** Particles in the release flourish. Small: this reads as a gesture, not a smoke screen. */
    private static final int CAST_FLOURISH_PARTICLES = 7;
    /** Radius of the flourish ring, in blocks. Sits at arm's length so it never covers the crosshair. */
    private static final double CAST_FLOURISH_RADIUS = 0.55;
    /** Cast audio stays below vanilla combat so repeated casting does not fatigue. */
    private static final float CAST_SOUND_VOLUME = 0.5f;

    /**
     * Presentation raised at the moment a skill resolves, before any effect runs.
     *
     * <p>This is the only place the skill's authored {@code particle_id} and {@code sound_id} reach
     * the world on cast. The effect pipeline emits particles at <em>targets</em>, and the projectile
     * launch branch below runs spawn steps only — so without this, every projectile skill launched
     * with no visual and no audio at the caster, which is what made casting feel inert.
     *
     * <p>Emitted as a ring in front of the caster's chest rather than a centred blob: a ring reads
     * as a deliberate cast gesture at a glance and leaves the sightline down the crosshair clear.
     */
    private static void emitCastFlourish(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        if (!(context.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        LivingEntity caster = context.caster();
        if (caster == null) return;

        Vec3 look = caster.getLookAngle();
        Vec3 origin = caster.position()
                .add(0.0, caster.getBbHeight() * 0.6, 0.0)
                .add(look.scale(0.6));

        // Ring lies in the plane facing the caster's aim, so it is legible from behind the player.
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();

        for (int i = 0; i < CAST_FLOURISH_PARTICLES; i++) {
            double angle = (Math.PI * 2.0 * i) / CAST_FLOURISH_PARTICLES;
            Vec3 offset = right.scale(Math.cos(angle) * CAST_FLOURISH_RADIUS)
                    .add(up.scale(Math.sin(angle) * CAST_FLOURISH_RADIUS));
            ParticleEffect.emitBurst(serverLevel, skill.getParticleId(),
                    origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    1, 0.0, 0.0);
        }

        if (skill.getSoundId() != null) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(skill.getSoundId());
            if (sound != null) {
                serverLevel.playSound(null, caster.getX(), caster.getY(), caster.getZ(), sound,
                        SoundSource.PLAYERS, CAST_SOUND_VOLUME, 1.0f);
            }
        }
    }
}
