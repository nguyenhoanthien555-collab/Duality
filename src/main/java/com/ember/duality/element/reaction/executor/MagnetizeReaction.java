package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Magnetize reaction (Lightning + Earth).
 * Deals 4.0 reaction damage with a 40-tick magnetic slow (-30%). Both Lightning and Earth are consumed.
 */
public final class MagnetizeReaction implements ReactionExecutor {

    public static final MagnetizeReaction INSTANCE = new MagnetizeReaction();

    private MagnetizeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magnetized", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(4.0f),
                ReactionEffects.slow(40, -0.30),
                ReactionEffects.metadata("magnetized", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
