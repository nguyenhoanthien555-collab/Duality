package com.ember.duality.element.reaction.effect;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Immutable context supplied to {@link ReactionEffectExecutor} during effect resolution.
 */
public record ReactionEffectContext(
        LivingEntity target,
        ReactionContext reactionContext,
        ReactionDefinition definition,
        ReactionResult result,
        long gameTime
) {
    public ReactionEffectContext {
        if (target == null) throw new IllegalArgumentException("Target entity cannot be null in ReactionEffectContext");
        if (definition == null) throw new IllegalArgumentException("Definition cannot be null in ReactionEffectContext");
        if (result == null) throw new IllegalArgumentException("Result cannot be null in ReactionEffectContext");
    }
}
