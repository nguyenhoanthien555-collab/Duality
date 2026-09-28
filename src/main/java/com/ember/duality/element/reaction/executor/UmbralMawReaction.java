package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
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
 * Built-in executor for Umbral Maw reaction (Darkness + Wind).
 *
 * <p>The inverse of the Squall: instead of throwing the crowd off the victim, the shadow drags the
 * nearest bodies inward onto it and puts out their eyes on the way. The pull is spacing control with
 * the sign flipped - it hands the enemy the melee range the Squall buys back - and the blind keeps
 * the gathered crowd from instantly answering. No damage; the verb is gathering, and the payoff is
 * whatever the player detonates on the pile.
 *
 * <p>Both Darkness and Wind are consumed.
 */
public final class UmbralMawReaction implements ReactionExecutor {

    public static final UmbralMawReaction INSTANCE = new UmbralMawReaction();

    private static final double MAW_RADIUS = 4.0;
    private static final int MAW_TARGETS = 3;
    private static final int BLIND_TICKS = 40;

    private UmbralMawReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("umbral_maw", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            double strength = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.knockbackRadially(target, MAW_RADIUS, MAW_TARGETS, strength, true,
                    victim -> victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0)),
                    author);

            // The maw's own victim is dragged into the dark with the rest.
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("umbral_maw", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
