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
 * Built-in executor for Abyssal Decay reaction (Darkness + Water) — Pure Debuff.
 * Deals 0.0 damage and applies -25% healing received + -10% armor for 50 ticks (2.5s).
 * Both Darkness and Water are consumed.
 */
public final class AbyssalDecayReaction implements ReactionExecutor {

    public static final AbyssalDecayReaction INSTANCE = new AbyssalDecayReaction();

    public static final int DECAY_TICKS = 50;
    public static final float HEALING_REDUCTION = 0.25f;
    public static final double ARMOR_REDUCTION = -0.10;

    private AbyssalDecayReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("abyssal_decay", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            ReactionStateManager.startAbyssalDecay(target, DECAY_TICKS, HEALING_REDUCTION, ARMOR_REDUCTION);
        }

        List<ReactionEffect> effects = List.of(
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
