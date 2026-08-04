package com.ember.duality.element.skill.effect;

import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.List;

/**
 * Immutable report detailing the execution metrics, successes, failures, and warnings of a SkillEffectPipeline run.
 */
public record SkillExecutionReport(
        int successfulEffects,
        int failedEffects,
        @Nonnull List<LivingEntity> affectedTargets,
        long executionTimeNanos,
        @Nonnull List<String> warnings,
        boolean fatalFailure
) {
    public SkillExecutionReport {
        affectedTargets = affectedTargets == null ? Collections.emptyList() : Collections.unmodifiableList(affectedTargets);
        warnings = warnings == null ? Collections.emptyList() : Collections.unmodifiableList(warnings);
    }

    public double getExecutionTimeMillis() {
        return executionTimeNanos / 1_000_000.0;
    }
}
