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
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Built-in executor for Firestorm reaction (Fire + Wind).
 * Fire MUST NOT be consumed. Wind is consumed as the catalyst.
 * Fire duration is RESET, Fire RES Down (-40%) is applied, and Firestorm AoE spreads to nearby targets.
 */
public final class FirestormReaction implements ReactionExecutor {

    public static final FirestormReaction INSTANCE = new FirestormReaction();

    private FirestormReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("firestorm", true);

        float damage = ElementConfig.firestormDamage != null ? ElementConfig.firestormDamage.get().floatValue() : 5.0f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // 1. Reset Fire duration to full default duration
            ElementManager.refreshElement(target, ElementIds.FIRE, 100);

            // 2. Apply Fire RES Down (-40% Fire Resistance for 200 ticks)
            WindResistanceManager.applyReduction(target, ElementIds.FIRE, 0.40f, 200);

            // 3. AoE spread to nearby valid entities in 4-block radius
            AABB aoeBox = target.getBoundingBox().inflate(4.0);
            List<LivingEntity> nearby = target.level().getEntitiesOfClass(LivingEntity.class, aoeBox,
                    e -> e != target && e.isAlive() && !e.isAlliedTo(target));

            for (LivingEntity nearbyTarget : nearby) {
                nearbyTarget.hurt(target.damageSources().magic(), damage);
                ElementManager.applyElement(nearbyTarget, ElementIds.FIRE, 100, 1, context.source());
            }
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
