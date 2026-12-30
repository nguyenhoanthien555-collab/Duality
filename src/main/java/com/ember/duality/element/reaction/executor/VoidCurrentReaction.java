package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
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
 * Built-in executor for Void Current reaction (Darkness + Lightning) — Aura Drain & Brief Silence.
 * Deals 0.5 Darkness damage, forks 0.25 Darkness into up to 2 nearby hostiles draining 1 intensity
 * from active auras, and imposes 25t (1.25s) Elemental Suppression (silence) on the target.
 * Both Darkness and Lightning are consumed.
 */
public final class VoidCurrentReaction implements ReactionExecutor {

    public static final VoidCurrentReaction INSTANCE = new VoidCurrentReaction();

    private static final float DAMAGE = 0.5f;
    private static final float FORK_DAMAGE = 0.25f;
    private static final double FORK_RADIUS = 4.0;
    private static final int MAX_FORK_TARGETS = 2;
    private static final int SILENCE_TICKS = 25;

    private VoidCurrentReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("void_current", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            drainAuraIntensity(target);
            ReactionStateManager.startSuppression(target, SILENCE_TICKS);

            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.DARKNESS, FORK_RADIUS, MAX_FORK_TARGETS, FORK_DAMAGE,
                    VoidCurrentReaction::drainAuraIntensity, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.DARKNESS, DAMAGE),
                ReactionEffects.metadata("void_current", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Lightning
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
