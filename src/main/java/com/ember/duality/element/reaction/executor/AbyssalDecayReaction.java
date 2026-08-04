package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Abyssal Decay reaction (Darkness + Nature).
 * Corrupts plant and life force for wither damage over time with lifesteal.
 */
public final class AbyssalDecayReaction implements ReactionExecutor {

    public static final AbyssalDecayReaction INSTANCE = new AbyssalDecayReaction();

    private AbyssalDecayReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("abyssal_decay", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(8.0f),
                ReactionEffects.heal(3.0f),
                ReactionEffects.metadata("abyssal_decay", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
