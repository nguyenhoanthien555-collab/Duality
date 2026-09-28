package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.resistance.WindResistanceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Firestorm reaction (Fire + Wind).
 * Fire MUST NOT be consumed. Wind is consumed as the catalyst.
 * Fire duration is RESET, Fire RES Down (-40%) is applied, and Firestorm AoE spreads to nearby targets.
 */
public final class FirestormReaction implements ReactionExecutor {

    public static final FirestormReaction INSTANCE = new FirestormReaction();

    /** How far the storm spreads. Unchanged; what changed is that the radius is no longer unbounded in bodies. */
    private static final double SPREAD_RADIUS = 4.0;

    /**
     * Bodies the spread may reach. Firestorm shipped with no cap at all, so its damage scaled with crowd
     * size — the one shape of AoE the balance pass is meant to eliminate. Three matches Aurora's arc cap.
     */
    private static final int SPREAD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    /**
     * What a spread victim takes, before falloff. Half the direct hit, the same ratio Aurora's arc and
     * Void Current's fork already used. Firestorm previously splashed its <em>full</em> direct damage to
     * every body in the ball, which meant its output against four mobs was five times its output against
     * one — the reaction's number said 3.0 and the reaction dealt 15.0.
     */
    private static final float SPREAD_DAMAGE = 1.5f;

    private FirestormReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("firestorm", true);

        float damage = ElementConfig.firestormDamage != null ? ElementConfig.firestormDamage.get().floatValue() : 3.0f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // 1. Reset Fire duration to full default duration
            ElementManager.refreshElement(target, ElementIds.FIRE, 100);

            // 2. Apply Fire RES Down (-40% Fire Resistance for 200 ticks)
            WindResistanceManager.applyReduction(target, ElementIds.FIRE, 0.40f, 200);

            // 3. Spread outward, capped and resisted. Every entity inside the radius used to take the
            // full direct damage, unresisted and uncounted, so a firestorm's real output was however many
            // bodies happened to be standing there; ReactionSplash bounds it to SPREAD_TARGETS nearest
            // and runs each hit through the victim's own resistance profile at SPREAD_DAMAGE.
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.FIRE, SPREAD_RADIUS, SPREAD_TARGETS, SPREAD_DAMAGE,
                    spreadTarget -> ElementManager.applyElement(spreadTarget, ElementIds.FIRE, 100, 1, context.source()),
                    author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(damage),
                ReactionEffects.knockback(kb),
                ReactionEffects.metadata("firestorm", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Fire is NOT consumed (remains active)
                true,  // Wind is consumed as catalyst
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
