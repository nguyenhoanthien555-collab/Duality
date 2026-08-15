package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Bloom reaction (Water + Nature).
 * Deals 3.0 reaction damage. Both Water and Nature are consumed.
 */
public final class BloomReaction implements ReactionExecutor {

    public static final BloomReaction INSTANCE = new BloomReaction();

    private BloomReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("bloom", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(3.0f),
                ReactionEffects.metadata("bloom", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Water
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
