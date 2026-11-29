package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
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
 * Built-in executor for Eclipse reaction (Light + Darkness) - the signature CONFLICT.
 * Deals 12.0 burst reaction damage with knockback, matching the effect weight the Light + Darkness
 * pair carried before Collapse moved to Darkness + Earth, then imposes temporary elemental
 * suppression on the target and drains aura intensity from nearby hostiles.
 * Both Light and Darkness are consumed.
 */
public final class EclipseReaction implements ReactionExecutor {

    public static final EclipseReaction INSTANCE = new EclipseReaction();

    private static final float DAMAGE = 6.0f;
    private static final int SUPPRESSION_TICKS = 60;
    private static final double SUPPRESSION_RADIUS = 5.0;

    /**
     * Bodies the intensity drain may reach. Eclipse deals no splash damage, so the cap is not a damage
     * bound — it is a cost bound and a fairness bound: an uncapped drain in a crowd stripped a point off
     * every aura in the ball for one reaction, which quietly disarmed every other reaction in the fight.
     */
    private static final int DRAIN_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    private EclipseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("eclipse", true);

        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Temporary elemental suppression: no new aura may land on the target for the duration.
            ReactionStateManager.startSuppression(target, SUPPRESSION_TICKS);

            // The polarity collapse also strips a point of intensity from everything nearby. Capped now:
            // the sweep was unbounded, so a collapse inside a mob farm walked every body in a five-block
            // ball. It is a touch, not a hit, so it goes through ReactionSplash.touch rather than splash —
            // no resistance profile governs whether aura can be stripped off you.
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.touch(target, SUPPRESSION_RADIUS, DRAIN_TARGETS, EclipseReaction::drainAuraIntensity, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(DAMAGE),
                ReactionEffects.knockback(kb),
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
