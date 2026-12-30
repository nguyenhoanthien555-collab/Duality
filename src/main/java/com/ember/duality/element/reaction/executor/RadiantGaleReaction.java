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

import java.util.List;

/**
 * Built-in executor for Radiant Gale reaction (Light + Wind).
 *
 * <p>A luminous wind: the victim is shoved back and lit up, and the glow carries to the bodies
 * standing near it through {@link ReactionSplash#touch}. Glowing is the payload - it marks a pack
 * through walls and foliage, which is scouting value the Light row otherwise hands out only to
 * Sanctum's defensive half.
 *
 * <p>Both Light and Wind are consumed.
 */
public final class RadiantGaleReaction implements ReactionExecutor {

    public static final RadiantGaleReaction INSTANCE = new RadiantGaleReaction();

    private static final double GALE_RADIUS = 4.0;
    private static final int GALE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    private static final int GLOW_TICKS = 50;

    private RadiantGaleReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("radiant_gale", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0));
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.touch(target, GALE_RADIUS, GALE_TARGETS,
                    bystander -> bystander.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0)),
                    author);
        }

        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;
        List<ReactionEffect> effects = List.of(
                ReactionEffects.knockback(ElementIds.WIND, kb),
                ReactionEffects.metadata("radiant_gale", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
