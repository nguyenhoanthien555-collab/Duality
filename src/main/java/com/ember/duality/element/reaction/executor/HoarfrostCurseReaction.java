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
 * Built-in executor for Hoarfrost Curse reaction (Darkness + Ice).
 *
 * <p>The cold is drawn out of the ice and left behind as a curse: a freeze-lite slow (amp 3, the
 * same 60% as Frozen's modifier but without the hard CC or the attack lockout) plus a withering
 * tease at amplifier 0. The payoff is the state, not a hit - and the curse has a counterplay the
 * hard freeze does not: <em>fire thaws it</em> (see ReactionStateManager's onLivingHurt), so a
 * victim or an ally can burn the curse off instead of waiting out the slow.
 *
 * <p>Both Darkness and Ice are consumed.
 */
public final class HoarfrostCurseReaction implements ReactionExecutor {

    public static final HoarfrostCurseReaction INSTANCE = new HoarfrostCurseReaction();

    private static final int CURSE_TICKS = 80;
    /** 60% slow - Frozen's modifier, without Frozen's hard CC. */
    private static final int SLOW_AMPLIFIER = 3;
    /** One damage every two seconds: a tease alongside the slow, not a second Blight. */
    private static final int WITHER_AMPLIFIER = 0;

    private HoarfrostCurseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("hoarfrost_curse", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CURSE_TICKS, SLOW_AMPLIFIER));
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, CURSE_TICKS, WITHER_AMPLIFIER));
            ReactionStateManager.startHoarfrostCurse(target, CURSE_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("hoarfrost_curse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Ice
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
