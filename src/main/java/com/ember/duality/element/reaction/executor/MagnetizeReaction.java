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
 * Built-in executor for Magnetize reaction (Earth + Lightning).
 * Consumes Lightning (primary) while retaining Earth (secondary) and produces slow effects and magnetized metadata.
 */
public final class MagnetizeReaction implements ReactionExecutor {

    public static final MagnetizeReaction INSTANCE = new MagnetizeReaction();

    private MagnetizeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magnetized", true);

        double slow = ElementConfig.slowAmount != null ? ElementConfig.slowAmount.get() : -0.30;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.slow(40, slow),
                ReactionEffects.metadata("magnetized", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Lightning)
                false, // keep secondary (Earth)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
