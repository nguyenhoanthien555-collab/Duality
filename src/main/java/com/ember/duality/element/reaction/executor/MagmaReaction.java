package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Magma reaction (Fire + Earth).
 * Deals 7.0 direct reaction damage. Both Fire and Earth are consumed.
 */
public final class MagmaReaction implements ReactionExecutor {

    public static final MagmaReaction INSTANCE = new MagmaReaction();

    private MagmaReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magma", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(7.0f),
                ReactionEffects.metadata("magma", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Fire
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
