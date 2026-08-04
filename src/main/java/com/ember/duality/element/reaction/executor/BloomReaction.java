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
 * Heals the entity or spawns healing spores while preserving nature potency.
 */
public final class BloomReaction implements ReactionExecutor {

    public static final BloomReaction INSTANCE = new BloomReaction();

    private BloomReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("bloom", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.heal(6.0f),
                ReactionEffects.metadata("bloom", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Water
                false, // keep Nature for growth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
