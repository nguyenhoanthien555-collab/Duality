package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Overcharge reaction (Lightning + Wind).
 * Accelerates lightning arcs with high wind speed, dealing energetic damage.
 */
public final class OverchargeReaction implements ReactionExecutor {

    public static final OverchargeReaction INSTANCE = new OverchargeReaction();

    private OverchargeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("overcharge", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(9.0f),
                ReactionEffects.metadata("overcharge", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
