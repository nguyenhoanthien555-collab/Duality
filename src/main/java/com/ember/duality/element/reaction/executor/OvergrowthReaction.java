package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Overgrowth reaction (Earth + Nature).
 *
 * <p>Roots seize the victim for a beat and a half: Movement Slowdown at amplifier 6, where vanilla
 * clamps the speed multiplier to zero - a true root, not a heavy slow. While the roots hold, the
 * target also takes Earth skill damage harder ({@link ReactionStateManager#startElementAmp}), so
 * the payoff for landing the root is a window, not a number: root them, then cast Earth into it.
 *
 * <p>Both Earth and Nature are consumed.
 */
public final class OvergrowthReaction implements ReactionExecutor {

    public static final OvergrowthReaction INSTANCE = new OvergrowthReaction();

    /** 1.25 seconds (25t) of being held in place with a 1.20x Earth amp window. */
    private static final int ROOT_TICKS = 25;
    /** 1 - 0.15 * (amp + 1) clamps to 0 at this amplifier: vanilla's own hard stop. */
    private static final int ROOT_SLOW_AMPLIFIER = 6;

    private OvergrowthReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("overgrowth", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ROOT_TICKS, ROOT_SLOW_AMPLIFIER));
            ReactionStateManager.startElementAmp(target, ElementIds.EARTH, ROOT_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("overgrowth", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Earth
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
