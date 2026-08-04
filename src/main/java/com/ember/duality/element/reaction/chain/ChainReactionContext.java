package com.ember.duality.element.reaction.chain;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionResult;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable context provided during chain reaction step processing.
 */
public record ChainReactionContext(
        @Nonnull LivingEntity target,
        @Nonnull ReactionContext reactionContext,
        @Nonnull ReactionResult previousResult,
        @Nonnull ChainReactionNode currentNode,
        long gameTime
) {
    public ChainReactionContext {
        Objects.requireNonNull(target, "Target entity cannot be null in ChainReactionContext");
        Objects.requireNonNull(reactionContext, "ReactionContext cannot be null in ChainReactionContext");
        Objects.requireNonNull(previousResult, "Previous ReactionResult cannot be null in ChainReactionContext");
        Objects.requireNonNull(currentNode, "Current ChainReactionNode cannot be null in ChainReactionContext");
    }
}
