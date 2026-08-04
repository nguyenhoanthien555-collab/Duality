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
 * Built-in executor for Firestorm reaction (Fire + Wind).
 * Consumes Wind (primary) while retaining Fire (secondary) and produces ignition, knockback, and firestorm metadata.
 */
public final class FirestormReaction implements ReactionExecutor {

    public static final FirestormReaction INSTANCE = new FirestormReaction();

    private FirestormReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("firestorm", true);

        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.fire(3),
                ReactionEffects.knockback(kb),
                ReactionEffects.metadata("firestorm", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Wind)
                false, // keep secondary (Fire)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
