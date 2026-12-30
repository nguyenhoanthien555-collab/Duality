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
 * Built-in executor for Electro-Charged reaction (Water + Lightning).
 * Water remains; Lightning is consumed so the reaction cannot loop endlessly.
 * Deals 1.0 initial burst damage (config-backed), then starts a short self-sustaining
 * Electro-Charged state dealing 0.75 Lightning damage every 20 ticks for 60 ticks (3.0s, total 3.25).
 */
public final class ElectroChargedReaction implements ReactionExecutor {

    public static final ElectroChargedReaction INSTANCE = new ElectroChargedReaction();

    private ElectroChargedReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("electro", true);

        float dmg = ElementConfig.electroDamage != null ? ElementConfig.electroDamage.get().floatValue() : 1.0f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Start short self-sustaining Electro-Charged state: 60 ticks (3.0s), 0.75 dmg every 20 ticks
            ReactionStateManager.startElectroCharged(target, 60, 0.75f, 20, context.source());
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHTNING, dmg),
                ReactionEffects.metadata("electro", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Water remains
                true,  // Lightning is consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
