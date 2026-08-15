package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Built-in executor for Overcharge reaction (Lightning + Fire).
 * Deals 8.0 AoE reaction damage and knockback. Both Lightning and Fire are consumed.
 */
public final class OverchargeReaction implements ReactionExecutor {

    public static final OverchargeReaction INSTANCE = new OverchargeReaction();

    private OverchargeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("overcharge", true);

        float damage = 8.0f;
        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            AABB aoeBox = target.getBoundingBox().inflate(4.0);
            List<LivingEntity> nearby = target.level().getEntitiesOfClass(LivingEntity.class, aoeBox,
                    e -> e != target && e.isAlive() && !e.isAlliedTo(target));

            for (LivingEntity nearbyTarget : nearby) {
                nearbyTarget.hurt(target.damageSources().magic(), damage);
                nearbyTarget.knockback(0.4, 0.5, 0.5);
            }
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
