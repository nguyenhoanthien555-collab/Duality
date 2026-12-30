package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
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
 * Built-in executor for Eclipse reaction (Light + Darkness) — 1.85x Signature Opposite Conflict.
 * Amplifies the triggering hit by 1.85x (or 5.5 burst if aura-triggered, capped at +12.0),
 * imposes 1.5s (30t) Elemental Suppression on the target, and drains aura intensity from nearby hostiles.
 * Both Light and Darkness are consumed.
 */
public final class EclipseReaction implements ReactionExecutor {

    public static final EclipseReaction INSTANCE = new EclipseReaction();

    public static final float TRIGGER_MULTIPLIER = 1.85f;
    public static final float FALLBACK_BURST = 5.5f;
    public static final float MAX_BONUS_CAP = 32.0f;

    private static final int SUPPRESSION_TICKS = 30;
    private static final double SUPPRESSION_RADIUS = 5.0;
    private static final int DRAIN_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    private EclipseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("eclipse", true);

        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Temporary elemental suppression: no new aura may land on the target for 1.5s (30t).
            ReactionStateManager.startSuppression(target, SUPPRESSION_TICKS);

            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.touch(target, SUPPRESSION_RADIUS, DRAIN_TARGETS, EclipseReaction::drainAuraIntensity, author);
        }

        float damage = ReactionStateManager.resolveAmplifiedBonus(
                target, context.source(), TRIGGER_MULTIPLIER, FALLBACK_BURST, MAX_BONUS_CAP);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHT, damage),
                ReactionEffects.knockback(ElementIds.DARKNESS, kb),
                ReactionEffects.metadata("eclipse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Darkness
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }

    /** Drains one point of intensity from every aura the victim still carries, never below 1. */
    private static void drainAuraIntensity(LivingEntity victim) {
        ElementStorage storage = ElementStorageManager.get(victim.getUUID());
        if (storage == null) return;
        for (ElementAffliction affliction : List.copyOf(storage.getAllAfflictions())) {
            int drained = Math.max(1, affliction.getIntensity() - 1);
            if (drained != affliction.getIntensity()) {
                ElementManager.setIntensity(victim, affliction.getElementId(), drained);
            }
        }
    }
}
