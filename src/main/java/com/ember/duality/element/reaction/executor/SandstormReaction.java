package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Sandstorm reaction (Earth + Wind) — Pure Vision Control.
 * Deals 0.0 damage and blinds the target for 30 ticks (1.5s). Both Earth and Wind are consumed.
 */
public final class SandstormReaction implements ReactionExecutor {

    public static final SandstormReaction INSTANCE = new SandstormReaction();

    private static final int BLIND_TICKS = 30;

    private SandstormReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("sandstorm", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("sandstorm", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Earth
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
