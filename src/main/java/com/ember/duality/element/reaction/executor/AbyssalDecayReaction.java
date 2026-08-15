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
 * Built-in executor for Abyssal Decay reaction (Darkness + Water).
 * Deals 7.0 initial reaction damage and reduces target's healing effectiveness by -30% for 100 ticks.
 * Both Darkness and Water are consumed.
 */
public final class AbyssalDecayReaction implements ReactionExecutor {

    public static final AbyssalDecayReaction INSTANCE = new AbyssalDecayReaction();

    private AbyssalDecayReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("abyssal_decay", true);

        float dmg = 7.0f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Apply healing received reduction (-30% for 100 ticks)
            ReactionStateManager.startAbyssalDecay(target, 100, 0.30f);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("abyssal_decay", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Water
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
