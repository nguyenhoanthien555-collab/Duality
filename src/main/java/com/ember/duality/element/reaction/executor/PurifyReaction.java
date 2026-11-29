package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Purify reaction (Light + Fire).
 * Emits 3.5 base direct reaction damage, applied as resistance-scaled magic damage.
 * Both Light and Fire are consumed; the executor does not cleanse status effects.
 */
public final class PurifyReaction implements ReactionExecutor {

    public static final PurifyReaction INSTANCE = new PurifyReaction();

    private PurifyReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("purify", true);

        float dmg = 3.5f;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("purify", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
