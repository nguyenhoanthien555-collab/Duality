package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Purify reaction (Light + Water).
 * Cleanses negative afflictions and deals holy damage to Undead targets.
 */
public final class PurifyReaction implements ReactionExecutor {

    public static final PurifyReaction INSTANCE = new PurifyReaction();

    private PurifyReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("purify", true);

        float dmg = context.entity() != null && context.entity().isInvertedHealAndHarm() ? 12.0f : 5.0f;
        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.heal(4.0f),
                ReactionEffects.metadata("purify", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Water
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
