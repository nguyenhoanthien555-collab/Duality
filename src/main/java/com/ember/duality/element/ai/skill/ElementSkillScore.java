package com.ember.duality.element.ai.skill;

import com.ember.duality.element.skill.ElementSkill;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Detailed immutable record containing evaluation component scores and final weighted total score for an elemental skill.
 */
public record ElementSkillScore(
        @Nonnull ElementSkill skill,
        double distanceScore,
        double cooldownScore,
        double resourceScore,
        double reactionScore,
        double resistanceScore,
        double memoryScore,
        double threatScore,
        double totalScore
) implements Comparable<ElementSkillScore> {

    public ElementSkillScore {
        Objects.requireNonNull(skill, "Skill cannot be null");
    }

    @Override
    public int compareTo(@Nonnull ElementSkillScore o) {
        return Double.compare(o.totalScore, this.totalScore); // Highest score first
    }
}
