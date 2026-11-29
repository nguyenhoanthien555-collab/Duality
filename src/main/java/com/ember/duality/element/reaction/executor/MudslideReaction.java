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
 * Built-in executor for Mudslide reaction (Earth + Water).
 *
 * <p>The ground under the victim turns to mud: a 45% slow and a jump that no longer clears the
 * ground (Jump at amplifier -5, where vanilla's jumpFromGround adds 0.1 * (amp + 1) = 0.02). The
 * pairing is the joke - Earth plus Water makes the worst of both - and the verb is stealing
 * options rather than dealing damage: no burst, no root, just a target that cannot reposition
 * and cannot hop out.
 *
 * <p>Both Earth and Water are consumed.
 */
public final class MudslideReaction implements ReactionExecutor {

    public static final MudslideReaction INSTANCE = new MudslideReaction();

    /** Three seconds of wading. */
    private static final int MUD_TICKS = 60;
    private static final int SLOW_AMPLIFIER = 2;
    /** jumpFromGround = 0.42 + 0.1 * (amp + 1) = 0.02 at this amplifier: a two-centimetre hop. */
    private static final int NO_JUMP_AMPLIFIER = -5;

    private MudslideReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("mudslide", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, MUD_TICKS, SLOW_AMPLIFIER));
            target.addEffect(new MobEffectInstance(MobEffects.JUMP, MUD_TICKS, NO_JUMP_AMPLIFIER));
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
