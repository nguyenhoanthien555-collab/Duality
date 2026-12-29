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
 * Built-in executor for Shatter reaction (Ice + Earth).
 * Shatters frozen ice structures for heavy impact damage ({@value #SHATTER_DAMAGE}).
 * When breaking a Frozen target, clears the Frozen state and applies a brief poise stagger
 * (Slowness, Weakness, and micro-knockback). Both Ice and Earth are consumed.
 */
public final class ShatterReaction implements ReactionExecutor {

    public static final ShatterReaction INSTANCE = new ShatterReaction();

    /**
     * The Shatter payoff, in physical damage. Single source of truth: the physical-attack Shatter path
     * in {@code ReactionStateManager.triggerShatter} deals this same number, so the named payoff is one
     * value defined once here.
     */
    public static final float SHATTER_DAMAGE = 5.0f;

    private static final int STAGGER_TICKS = 30;
    private static final double STAGGER_KNOCKBACK = 0.25;

    private ShatterReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("shatter", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide() && ReactionStateManager.isFrozen(target)) {
            ReactionStateManager.stopFrozen(target);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STAGGER_TICKS, 1));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, STAGGER_TICKS, 0));
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            double dx = author != null ? author.getX() - target.getX() : 1.0;
            double dz = author != null ? author.getZ() - target.getZ() : 0.0;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1.0e-4) {
                dx = 1.0;
                dz = 0.0;
                len = 1.0;
            }
            target.knockback(STAGGER_KNOCKBACK, dx / len, dz / len);
            tag.putBoolean("broke_frozen", true);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(SHATTER_DAMAGE),
                ReactionEffects.metadata("shatter", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
