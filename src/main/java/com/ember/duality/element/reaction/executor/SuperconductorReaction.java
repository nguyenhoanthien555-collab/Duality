package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.resistance.WindResistanceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Superconductor reaction (Ice + Lightning) — Physical & Ice RES Shred.
 * Deals 1.5 Lightning shock damage (doubled against Frozen targets) and shreds both Physical and
 * Ice resistance by -20% for 60 ticks (3.0s). Both Ice and Lightning are consumed.
 */
public final class SuperconductorReaction implements ReactionExecutor {

    public static final SuperconductorReaction INSTANCE = new SuperconductorReaction();

    private static final float DAMAGE = 1.5f;
    private static final float FROZEN_MULTIPLIER = 2.0f;
    public static final float RES_SHRED = 0.20f;
    public static final int SHRED_TICKS = 60;

    private SuperconductorReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("superconductor", true);

        LivingEntity target = context.entity();
        float damage = DAMAGE;
        if (target != null && !target.level().isClientSide()) {
            if (ReactionStateManager.isFrozen(target)) {
                damage *= FROZEN_MULTIPLIER;
                tag.putBoolean("supercharged", true);
            }
            // -20% Ice RES and -20% Physical RES (+20% physical damage taken) for 60t (3.0s)
            WindResistanceManager.applyReduction(target, ElementIds.ICE, RES_SHRED, SHRED_TICKS);
            ReactionStateManager.startPhysicalShred(target, SHRED_TICKS, RES_SHRED);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHTNING, damage),
                ReactionEffects.metadata("superconductor", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Lightning
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
