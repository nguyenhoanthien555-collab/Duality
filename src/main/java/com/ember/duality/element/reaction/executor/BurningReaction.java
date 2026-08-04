package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Burning reaction (Fire + Nature).
 * Consumes Nature (primary) while retaining Fire (secondary) and produces ignition, damage, and burning metadata.
 */
public final class BurningReaction implements ReactionExecutor {

    public static final BurningReaction INSTANCE = new BurningReaction();

    private BurningReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("burning", true);

        float dmg = ElementConfig.burningDamage != null ? ElementConfig.burningDamage.get().floatValue() : 3.0f;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.fire(3),
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("burning", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Nature)
                false, // keep secondary (Fire)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
