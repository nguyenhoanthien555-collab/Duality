package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Aurora reaction (Light + Lightning) — Radiant Arc & Light Spread.
 * Deals 0.5 Light damage and arcs 0.25 Light to up to 3 nearby hostiles, spreading Light for 60t.
 * Light is preserved and escalated (or re-seeded when chained from Radiant Gale); Lightning is consumed.
 */
public final class AuroraReaction implements ReactionExecutor {

    public static final AuroraReaction INSTANCE = new AuroraReaction();

    private static final ResourceLocation AURORA_ID = new ResourceLocation(Duality.MOD_ID, "aurora");
    private static final float DAMAGE = 0.5f;
    private static final float ARC_DAMAGE = 0.25f;
    private static final double ARC_RADIUS = 5.0;
    private static final int MAX_ARC_TARGETS = 3;
    private static final int LIGHT_REFRESH_TICKS = 60;
    private static final int ARC_LIGHT_TICKS = 60;

    private AuroraReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("aurora", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSplash.splash(target, ElementIds.LIGHT, ARC_RADIUS, MAX_ARC_TARGETS, ARC_DAMAGE,
                    arcTarget -> ElementManager.applyElement(arcTarget, ElementIds.LIGHT, ARC_LIGHT_TICKS, 1, context.source()),
                    author);

            // Light is preserved and escalated; if chained after Radiant Gale consumed Light, re-seed it cleanly.
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            } else {
                ElementManager.applyElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS, 1,
                        AfflictionSource.reaction(AURORA_ID));
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHT, DAMAGE),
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
