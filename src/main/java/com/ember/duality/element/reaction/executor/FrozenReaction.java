package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Frozen reaction (Water + Ice).
 * Initial damage: 0.0. Water + Ice transition into Frozen state (Hard CC).
 * Prevents movement, attacking, and skill casting.
 */
public final class FrozenReaction implements ReactionExecutor {

    public static final FrozenReaction INSTANCE = new FrozenReaction();

    private FrozenReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("frozen", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Start Hard CC Frozen state for 100 ticks (5.0s)
            ReactionStateManager.startFrozen(target, 100);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("frozen", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // Water consumed
                true,  // Ice consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
