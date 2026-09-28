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
 * Built-in executor for Ashen Blight reaction (Darkness + Fire).
 *
 * <p>The fire is smothered and what settles is ash: vanilla's Wither at amplifier 1, a drip of
 * armor-ignoring damage the target cannot attrition away. The verb is the drip, so there is no
 * burst at all - no direct damage, no knockback, nothing that reads as a hit. Blight already owns
 * the heavier darkness DoT; this is its slower cousin at half the weight class.
 *
 * <p>Both Darkness and Fire are consumed.
 */
public final class AshenBlightReaction implements ReactionExecutor {

    public static final AshenBlightReaction INSTANCE = new AshenBlightReaction();

    /** Vanilla's Wither at amplifier 1: one armor-ignoring damage per second (applied every 40 >> 1 ticks). */
    private static final int WITHER_AMPLIFIER = 1;
    /** Four seconds of drip - four total, paid out by the MobEffect on its own cadence. */
    private static final int WITHER_TICKS = 80;

    private AshenBlightReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("ashen_blight", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS, WITHER_AMPLIFIER));
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("ashen_blight", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
