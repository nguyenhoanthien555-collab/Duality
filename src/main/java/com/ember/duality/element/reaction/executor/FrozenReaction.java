package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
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
 * Initial damage: 0.0. Water + Ice transition into Frozen state (Hard CC) for
 * {@code ElementConfig.freezeDuration} (default 35 ticks = 1.75s), followed by a 60-tick (3.0s)
 * freeze immunity window to prevent permastun.
 */
public final class FrozenReaction implements ReactionExecutor {

    public static final FrozenReaction INSTANCE = new FrozenReaction();

    public static final int DEFAULT_FREEZE_TICKS = 35;

    private FrozenReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("frozen", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            if (ReactionStateManager.isFreezeImmune(target)) {
                return ReactionResult.PASS;
            }
            int freezeTicks = ElementConfig.freezeDuration != null ? ElementConfig.freezeDuration.get() : DEFAULT_FREEZE_TICKS;
            ReactionStateManager.startFrozen(target, freezeTicks);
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
