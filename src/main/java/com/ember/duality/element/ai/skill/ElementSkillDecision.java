package com.ember.duality.element.ai.skill;

import com.ember.duality.element.skill.ElementSkill;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable decision result representing the chosen skill, target entity, total score, rationale, and top alternatives.
 */
public record ElementSkillDecision(
        @Nonnull ElementSkill skill,
        @Nullable LivingEntity target,
        double score,
        @Nonnull String reason,
        @Nonnull List<ElementSkillScore> topScores,
        long decisionTick
) {
    public ElementSkillDecision {
        Objects.requireNonNull(skill, "Chosen skill cannot be null");
        Objects.requireNonNull(reason, "Decision reason cannot be null");
        topScores = topScores == null ? Collections.emptyList() : Collections.unmodifiableList(topScores);
    }
}
