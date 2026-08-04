package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Shatter reaction (Ice + Earth).
 * Shatters frozen ice structures for heavy physical impact damage.
 */
public final class ShatterReaction implements ReactionExecutor {

    public static final ShatterReaction INSTANCE = new ShatterReaction();

    private ShatterReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("shatter", true);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(10.0f),
                ReactionEffects.metadata("shatter", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
