package com.ember.duality.api.element.event;

import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Fired via the public API when a reaction executes on an entity.
 */
public class ReactionApiEvent extends Event {

    private final LivingEntity target;
    private final ReactionDefinition reaction;
    private final ReactionResult reactionResult;

    public ReactionApiEvent(@Nonnull LivingEntity target, @Nonnull ReactionDefinition reaction, @Nonnull ReactionResult reactionResult) {
        this.target = target;
        this.reaction = reaction;
        this.reactionResult = reactionResult;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public ReactionDefinition getReaction() {
        return reaction;
    }

    public ReactionResult getReactionResult() {
        return reactionResult;
    }
}
