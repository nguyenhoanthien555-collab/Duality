package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Squall reaction (Water + Wind).
 *
 * <p>A radial gale: everything standing near the victim is shoved outward from it. No damage - the
 * verb is spacing control, buying the player back the melee range a crowd had closed. The push goes
 * through {@link ReactionSplash#knockbackRadially}, so it inherits the shared cap, the nearest-first
 * ordering and vanilla knockback resistance (a boss the gale cannot move simply does not move).
 *
 * <p>Both Water and Wind are consumed.
 */
public final class SquallReaction implements ReactionExecutor {

    public static final SquallReaction INSTANCE = new SquallReaction();

    private static final double GALE_RADIUS = 4.0;
    private static final int GALE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    private SquallReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("squall", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            double strength = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.knockbackRadially(target, GALE_RADIUS, GALE_TARGETS, strength, false, null, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("squall", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Water
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
