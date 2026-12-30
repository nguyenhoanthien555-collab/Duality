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
 * Built-in executor for Firestorm reaction (Fire + Wind) — Resistance Shred & Flame Spread.
 * Fire is preserved and refreshed (70t); Wind is consumed as catalyst.
 * Deals 0.75 direct Fire damage + 0.5 Fire splash (up to 3 targets) and applies -25% Fire RES
 * for 70 ticks (3.5s).
 */
public final class FirestormReaction implements ReactionExecutor {

    public static final FirestormReaction INSTANCE = new FirestormReaction();

    private static final double SPREAD_RADIUS = 4.0;
    private static final int SPREAD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    private static final float SPREAD_DAMAGE = 0.5f;
    private static final float FIRE_RES_SHRED = 0.25f;
    private static final int SHRED_DURATION_TICKS = 70;

    private FirestormReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("firestorm", true);

        float damage = ElementConfig.firestormDamage != null ? ElementConfig.firestormDamage.get().floatValue() : 0.75f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // 1. Refresh Fire aura for the shred window
            ElementManager.refreshElement(target, ElementIds.FIRE, SHRED_DURATION_TICKS);

            // 2. Apply Fire RES Down (-25% Fire Resistance for 70 ticks / 3.5s)
            WindResistanceManager.applyReduction(target, ElementIds.FIRE, FIRE_RES_SHRED, SHRED_DURATION_TICKS);

            // 3. Spread outward, capped and resisted
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.FIRE, SPREAD_RADIUS, SPREAD_TARGETS, SPREAD_DAMAGE,
                    spreadTarget -> ElementManager.applyElement(spreadTarget, ElementIds.FIRE, SHRED_DURATION_TICKS, 1, context.source()),
                    author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.FIRE, damage),
                ReactionEffects.knockback(ElementIds.WIND, kb),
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
