package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Frozen reaction (Water + Ice).
 * Produces freeze and slowdown effects and frozen metadata.
 */
public final class FrozenReaction implements ReactionExecutor {

    public static final FrozenReaction INSTANCE = new FrozenReaction();

    private FrozenReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("frozen", true);

        int duration = ElementConfig.freezeDuration != null ? ElementConfig.freezeDuration.get() : 60;
        double slow = ElementConfig.slowAmount != null ? ElementConfig.slowAmount.get() : -0.30;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.freeze(duration),
                ReactionEffects.slow(duration, slow),
                ReactionEffects.metadata("frozen", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Water)
                false, // keep secondary (Ice)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
