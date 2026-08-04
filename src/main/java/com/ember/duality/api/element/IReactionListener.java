package com.ember.duality.api.element;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionResult;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Public listener interface for receiving reaction execution callbacks.
 */
@FunctionalInterface
public interface IReactionListener {

    void onReactionTriggered(@Nonnull LivingEntity target, @Nonnull ReactionDefinition reaction, @Nonnull ReactionContext context, @Nonnull ReactionResult result);
}
