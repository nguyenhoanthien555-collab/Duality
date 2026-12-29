package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Magnetize reaction (Lightning + Earth).
 * Deals 2.5 reaction damage with a 40-tick magnetic slow (-30%) and gently pulls up to
 * three nearby non-allied enemies inward toward the target. Both Lightning and Earth are consumed.
 */
public final class MagnetizeReaction implements ReactionExecutor {

    public static final MagnetizeReaction INSTANCE = new MagnetizeReaction();

    private static final double PULL_RADIUS = 3.5;
    private static final int PULL_TARGETS = 3;
    private static final double PULL_STRENGTH = 0.22;

    private MagnetizeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magnetized", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            // pullInward = true drags nearby enemies toward target (MC knockback pushes opposite to ratioX/Z).
            ReactionSplash.knockbackRadially(target, PULL_RADIUS, PULL_TARGETS, PULL_STRENGTH, true, null, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(2.5f),
                ReactionEffects.slow(40, -0.30),
                ReactionEffects.metadata("magnetized", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
