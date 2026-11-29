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
 * Deals 6.0 direct reaction damage. Both Fire and Ice are consumed.
 */
public final class MeltReaction implements ReactionExecutor {

    public static final MeltReaction INSTANCE = new MeltReaction();

    private MeltReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("melt", true);

        // 6.0 is deliberately untouched by the reaction balance pass. Melt is the
        // amplifier of the table and was carved out of the pass by design decision, so
        // this figure now outranks reactions it used to sit below (Magma, Abyssal Decay,
        // Void Current, Overcharge, Shatter) and ties the two ultimates. See
        // ReactionDamageBalanceTest, which pins the whole table including this exception.
        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(6.0f),
                ReactionEffects.metadata("melt", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Fire
                true,  // consume Ice
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
