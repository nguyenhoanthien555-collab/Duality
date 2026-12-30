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
 * Built-in executor for Overcharge reaction (Lightning + Fire) — Fast Reactive Blast.
 * Deals {@value #DAMAGE} direct reaction damage to the target and discharges {@value #DISCHARGE_DAMAGE}
 * outward through {@link ReactionSplash} with true radial knockback away from the blast center.
 * 0s linger; both Lightning and Fire are consumed.
 */
public final class OverchargeReaction implements ReactionExecutor {

    public static final OverchargeReaction INSTANCE = new OverchargeReaction();

    private static final float DAMAGE = 3.5f;
    private static final double DISCHARGE_RADIUS = 4.0;
    private static final int DISCHARGE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    private static final float DISCHARGE_DAMAGE = 1.25f;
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
                    DISCHARGE_DAMAGE, victim -> {
                        double dx = target.getX() - victim.getX();
                        double dz = target.getZ() - victim.getZ();
                        double len = Math.sqrt(dx * dx + dz * dz);
                        if (len < 1.0e-4) {
                            dx = 1.0;
                            dz = 0.0;
                            len = 1.0;
                        }
                        victim.knockback(DISCHARGE_KNOCKBACK, dx / len, dz / len);
                    }, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHTNING, damage),
                ReactionEffects.knockback(ElementIds.LIGHTNING, 0.45),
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
