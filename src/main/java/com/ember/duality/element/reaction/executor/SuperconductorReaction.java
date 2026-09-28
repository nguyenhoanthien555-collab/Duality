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
 * Built-in executor for Superconductor reaction (Ice + Lightning).
 *
 * <p>Cold metal conducts: a single shock burst. Against a victim still holding the Frozen state
 * (Water + Ice's hard CC) the burst lands double - the combo the pairing exists for: freeze them,
 * then superconduct. The doubling is decided here and scales the same DIRECT_DAMAGE effect the
 * balance table pins, so the base figure and the doubled figure can never drift apart, and no
 * second, unpinned hurt rides on top.
 *
 * <p>Both Ice and Lightning are consumed.
 */
public final class SuperconductorReaction implements ReactionExecutor {

    public static final SuperconductorReaction INSTANCE = new SuperconductorReaction();

    /** The chip floor - the same tier as Sandstorm's chip; the frozen double is the payoff, not the base. */
    private static final float DAMAGE = 2.0f;
    /** The frozen combo: double against a victim in the Frozen state. */
    private static final float FROZEN_MULTIPLIER = 2.0f;

    private SuperconductorReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("superconductor", true);

        LivingEntity target = context.entity();
        float damage = DAMAGE;
        if (target != null && !target.level().isClientSide() && ReactionStateManager.isFrozen(target)) {
            damage *= FROZEN_MULTIPLIER;
            tag.putBoolean("supercharged", true);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(damage),
                ReactionEffects.metadata("superconductor", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Lightning
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
