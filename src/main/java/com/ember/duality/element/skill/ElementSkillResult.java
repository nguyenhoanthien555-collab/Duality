package com.ember.duality.element.skill;

import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * Immutable result record detailing the execution outcome, damage, affected targets, and timing of an elemental skill cast.
 */
public record ElementSkillResult(
        boolean success,
        @Nullable String failureReason,
        double damageDealt,
        boolean reactionTriggered,
        @Nonnull List<LivingEntity> affectedEntities,
        long executionTimeNanos
) {
    public ElementSkillResult {
        affectedEntities = affectedEntities == null ? Collections.emptyList() : Collections.unmodifiableList(affectedEntities);
    }

    public static ElementSkillResult success(double damageDealt, boolean reactionTriggered, List<LivingEntity> affected, long executionTimeNanos) {
        return new ElementSkillResult(true, null, damageDealt, reactionTriggered, affected, executionTimeNanos);
    }

    public static ElementSkillResult failure(String reason) {
        return new ElementSkillResult(false, reason, 0.0, false, Collections.emptyList(), 0L);
    }

    public double getExecutionTimeMillis() {
        return executionTimeNanos / 1_000_000.0;
    }
}
