package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Interface representing an isolated, executable skill effect step in the skill pipeline.
 */
public interface SkillEffect {

    @Nonnull
    SkillEffectType getType();

    /**
     * Executes the skill effect logic on a resolved target entity.
     *
     * @return true if execution succeeded; false if execution failed non-fatally
     */
    boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target);

    /**
     * @return true if failure of this effect should abort the entire skill pipeline execution
     */
    default boolean isFatalOnFailure() {
        return false;
    }
}
