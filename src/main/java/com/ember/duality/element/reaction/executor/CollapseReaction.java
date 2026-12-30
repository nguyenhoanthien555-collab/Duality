package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Built-in executor for Collapse reaction (Darkness + Earth) — Gravity Slam.
 * Deals 4.0 burst reaction damage (config-backed) with radial knockback, 0.75s (15t) Slowness I,
 * and a downward gravity pull on airborne targets. Both Darkness and Earth are consumed.
 */
public final class CollapseReaction implements ReactionExecutor {

    public static final CollapseReaction INSTANCE = new CollapseReaction();

    private static final int GRAVITY_SLOW_TICKS = 15;
    private static final double AIRBORNE_PULL_Y = -0.35;

    private CollapseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("collapse", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, GRAVITY_SLOW_TICKS, 0));
            if (!target.onGround()) {
                Vec3 v = target.getDeltaMovement();
                target.setDeltaMovement(v.x, Math.min(v.y, AIRBORNE_PULL_Y), v.z);
                target.hurtMarked = true;
            }
        }

        float dmg = ElementConfig.collapseDamage != null ? ElementConfig.collapseDamage.get().floatValue() : 4.0f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.DARKNESS, dmg),
                ReactionEffects.knockback(ElementIds.EARTH, kb),
                ReactionEffects.metadata("collapse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
