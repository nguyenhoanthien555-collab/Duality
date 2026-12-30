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
 * Built-in executor for Prism reaction (Ice + Light).
 *
 * <p>Light through ice splits: the victim is left holding a refraction window, and the next
 * elemental hit that reaches it - any element - lands 25% harder and spends the window. The verb
 * is pure setup: no damage, nothing the victim can feel, just a multiplier waiting for the
 * player's follow-up cast. One window per target, so Prism cannot stack onto itself and cannot
 * stack onto Overgrowth's root window - the later application replaces the earlier.
 *
 * <p>Both Ice and Light are consumed.
 */
public final class PrismReaction implements ReactionExecutor {

    public static final PrismReaction INSTANCE = new PrismReaction();

    /** Three seconds (60t) to land the follow-up cast at 1.20x before the refraction closes. */
    private static final int WINDOW_TICKS = 60;

    private PrismReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("prism", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            ReactionStateManager.startPrismWindow(target, WINDOW_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("prism", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Light
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
