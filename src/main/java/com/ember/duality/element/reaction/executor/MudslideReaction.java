package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Mudslide reaction (Earth + Water) — Slow & Internal Jump Suppression.
 * Applies Slowness II and internal jump-lock via {@link ReactionStateManager#startJumpLock}
 * for 35 ticks (1.75s), avoiding vanilla's buggy negative Jump Boost HUD icon.
 * Deals 0.0 damage. Both Earth and Water are consumed.
 */
public final class MudslideReaction implements ReactionExecutor {

    public static final MudslideReaction INSTANCE = new MudslideReaction();

    /** 1.75 seconds (35t) of mud drag and jump suppression. */
    private static final int MUD_TICKS = 35;
    /** Slowness II (amp 1 = 30% slow). */
    private static final int SLOW_AMPLIFIER = 1;

    private MudslideReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("mudslide", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, MUD_TICKS, SLOW_AMPLIFIER));
            ReactionStateManager.startJumpLock(target, MUD_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("mudslide", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Earth
                true,  // consume Water
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
