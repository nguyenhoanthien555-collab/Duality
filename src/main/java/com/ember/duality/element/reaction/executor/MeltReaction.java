package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Melt reaction (Fire + Ice).
 * Consumes Ice (primary) while retaining Fire (secondary) and produces melt damage and metadata.
 */
public final class MeltReaction implements ReactionExecutor {

    public static final MeltReaction INSTANCE = new MeltReaction();

    private MeltReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("melt", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(3.0f),
                ReactionEffects.metadata("melt", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Ice)
                false, // keep secondary (Fire)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
