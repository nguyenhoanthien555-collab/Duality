package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Aurora reaction (Light + Lightning) - same-alignment RESONANCE.
 * Deals 5.0 reaction damage and arcs radiance to a capped number of nearby hostiles.
 * Light is PRESERVED and escalated; Lightning is consumed as the catalyst.
 */
public final class AuroraReaction implements ReactionExecutor {

    public static final AuroraReaction INSTANCE = new AuroraReaction();

    private static final float DAMAGE = 3.0f;
    private static final float ARC_DAMAGE = 1.5f;
    private static final double ARC_RADIUS = 5.0;
    private static final int MAX_ARC_TARGETS = 3;
    private static final int LIGHT_REFRESH_TICKS = 100;
    private static final int ARC_LIGHT_TICKS = 100;

    private AuroraReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("aurora", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Propagating radiant arc. The cap was already here; what was missing is that the arc damage
            // went out as a raw hurt(), so an arc victim's Light resistance and Light immunity were never
            // read. ReactionSplash reads both, and adds the distance falloff the arc never had.
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.LIGHT, ARC_RADIUS, MAX_ARC_TARGETS, ARC_DAMAGE,
                    arcTarget -> ElementManager.applyElement(arcTarget, ElementIds.LIGHT, ARC_LIGHT_TICKS, 1, context.source()),
                    author);

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(DAMAGE),
                ReactionEffects.metadata("aurora", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Light NOT consumed (resonance)
                true,  // Lightning consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
