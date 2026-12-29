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
 * Built-in executor for Electro-Charged reaction (Water + Lightning).
 * Persistent reaction: Water and Lightning BOTH REMAIN.
 * Deals 3.0 initial burst damage (config-backed), then starts a persistent Electro-Charged state
 * dealing 2.0 damage every 20 ticks for 100 ticks while both auras exist.
 */
public final class ElectroChargedReaction implements ReactionExecutor {

    public static final ElectroChargedReaction INSTANCE = new ElectroChargedReaction();

    private ElectroChargedReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("electro", true);

        float dmg = ElementConfig.electroDamage != null ? ElementConfig.electroDamage.get().floatValue() : 3.0f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Start persistent Electro-Charged state: 100 ticks, 2.0 dmg every 20 ticks
            ReactionStateManager.startElectroCharged(target, 100, 2.0f, 20, context.source());
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("electro", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Water MUST REMAIN
                false, // Lightning MUST REMAIN
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
