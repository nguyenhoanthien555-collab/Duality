package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Overcharge reaction (Lightning + Fire).
 * Deals {@value #DAMAGE} reaction damage to the target and discharges the same amount outward through
 * {@link ReactionSplash} — capped, resisted and falling off with distance. Both Lightning and Fire are
 * consumed.
 */
public final class OverchargeReaction implements ReactionExecutor {

    public static final OverchargeReaction INSTANCE = new OverchargeReaction();

    private static final float DAMAGE = 4.5f;

    /** Discharge radius. Unchanged. */
    private static final double DISCHARGE_RADIUS = 4.0;

    /**
     * Bodies the discharge may reach. Overcharge, like Firestorm, shipped uncapped: it hit everything in
     * the ball for the full direct damage regardless of distance or resistance, which made it the highest-
     * output reaction in the game by a wide margin whenever more than three mobs were present.
     */
    private static final int DISCHARGE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    /**
     * What a discharge victim takes, before falloff. Below the direct hit, matching Void Current's fork —
     * the splash is a consequence of the discharge, not a second copy of it.
     */
    private static final float DISCHARGE_DAMAGE = 2.0f;

    /** Knockback the discharge imparts to a splash victim, kept below the primary target's. */
    private static final double DISCHARGE_KNOCKBACK = 0.4;

    private OverchargeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("overcharge", true);

        float damage = DAMAGE;
        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.LIGHTNING, DISCHARGE_RADIUS, DISCHARGE_TARGETS,
                    DISCHARGE_DAMAGE, victim -> victim.knockback(DISCHARGE_KNOCKBACK, 0.5, 0.5), author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(damage),
                ReactionEffects.knockback(0.5),
                ReactionEffects.metadata("overcharge", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
