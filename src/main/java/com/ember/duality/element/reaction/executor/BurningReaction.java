package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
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
 * Built-in executor for Burning reaction (Nature + Fire).
 * Deals 0.75 initial burst damage (config-backed) and starts a short self-sustaining Burning state
 * dealing 0.75 Fire damage every 20 ticks for 60 ticks (3.0s, total 3.0).
 * Both Nature and Fire are consumed to prevent infinite re-triggering.
 */
public final class BurningReaction implements ReactionExecutor {

    public static final BurningReaction INSTANCE = new BurningReaction();

    private BurningReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("burning", true);

        float dmg = ElementConfig.burningDamage != null ? ElementConfig.burningDamage.get().floatValue() : 0.75f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Start short self-sustaining Duality Burning state: 60 ticks (3.0s), 0.75 dmg every 20 ticks
            ReactionStateManager.startBurning(target, 60, 0.75f, 20, context.source());
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.FIRE, dmg),
                ReactionEffects.metadata("burning", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // Nature is consumed
                true,  // Fire is consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
