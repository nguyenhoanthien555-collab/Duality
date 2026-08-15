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
 * Built-in executor for Burning reaction (Nature + Fire).
 * Nature MUST REMAIN as fuel/catalyst. Fire is consumed.
 * Starts a Duality-owned Burning reaction state dealing 2.0 damage every 20 ticks for 100 ticks.
 */
public final class BurningReaction implements ReactionExecutor {

    public static final BurningReaction INSTANCE = new BurningReaction();

    private BurningReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("burning", true);

        float dmg = ElementConfig.burningDamage != null ? ElementConfig.burningDamage.get().floatValue() : 4.0f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Start persistent Duality Burning state: 100 ticks duration, 2.0 dmg every 20 ticks
            ReactionStateManager.startBurning(target, 100, 2.0f, 20, context.source());
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("burning", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Nature MUST REMAIN (fuel)
                true,  // Fire is consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
