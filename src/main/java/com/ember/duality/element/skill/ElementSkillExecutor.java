package com.ember.duality.element.skill;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.effect.SkillExecutionReport;
import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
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

            // Apply Cooldown
            if (skill.getCooldownTicks() > 0) {
                ElementSkillCooldownManager.setCooldown(caster, skill, skill.getCooldownTicks());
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
}
