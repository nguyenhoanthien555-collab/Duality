package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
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
 * Built-in executor for Cleanse reaction (Light + Water) - same-alignment RESONANCE.
 * Purges the lingering healing-denial states and escalates Light; Water is consumed as the
 * catalyst. Follows the Firestorm resonance pattern for consumption, but is purely supportive:
 * it deals NO damage. It used to emit a 4.0 DIRECT_DAMAGE effect, which reached
 * ReactionEffectExecutor and hurt the very target it was cleansing.
 */
public final class CleanseReaction implements ReactionExecutor {

    public static final CleanseReaction INSTANCE = new CleanseReaction();

    private static final int LIGHT_REFRESH_TICKS = 70;

    private CleanseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("cleanse", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Purge: strip the lingering healing-denial and curse reaction states.
            ReactionStateManager.stopAbyssalDecay(target);
            ReactionStateManager.stopBlight(target);
            ReactionStateManager.stopVerdanceSap(target);
            ReactionStateManager.stopHoarfrostCurse(target);

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("cleanse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Light NOT consumed (resonance)
                true,  // Water consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
