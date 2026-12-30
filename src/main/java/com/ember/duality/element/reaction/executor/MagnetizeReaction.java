package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Magnetize reaction (Lightning + Earth) — Tactical Pull & Timed Slow.
 * Deals 0.5 Lightning chip damage with a timed 30-tick (1.5s) slow driven by
 * {@code ElementConfig.slowAmount} (cleanly expiring via {@code ReactionStateManager}),
 * and pulls up to three nearby non-allied enemies inward. Both Lightning and Earth are consumed.
 */
public final class MagnetizeReaction implements ReactionExecutor {

    public static final MagnetizeReaction INSTANCE = new MagnetizeReaction();

    private static final float DAMAGE = 0.5f;
    public static final int SLOW_TICKS = 30;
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
            ReactionSplash.knockbackRadially(target, PULL_RADIUS, PULL_TARGETS, PULL_STRENGTH, true, null, author);
        }

        double slowAmount = ElementConfig.slowAmount != null ? ElementConfig.slowAmount.get() : -0.30;
        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHTNING, DAMAGE),
                ReactionEffects.slow(ElementIds.EARTH, SLOW_TICKS, slowAmount),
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
