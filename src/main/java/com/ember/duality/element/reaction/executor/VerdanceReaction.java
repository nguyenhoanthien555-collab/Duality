package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Verdance reaction (Light + Nature) - same-alignment RESONANCE.
 * Deals 2.0 reaction damage and starts a short periodic regeneration (1.0 heal every 20 ticks for 100 ticks).
 * Light is PRESERVED and escalated (+1 intensity, refreshed 100 ticks); Nature is consumed as the catalyst.
 */
public final class VerdanceReaction implements ReactionExecutor {

    public static final VerdanceReaction INSTANCE = new VerdanceReaction();

    private static final float DAMAGE = 2.0f;
    private static final int VERDANCE_TICKS = 100;
    private static final float VERDANCE_TICK_HEAL = 1.0f;
    private static final int VERDANCE_INTERVAL_TICKS = 20;
    private static final int LIGHT_REFRESH_TICKS = 100;

    private VerdanceReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("verdance", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            ReactionStateManager.startVerdance(target, VERDANCE_TICKS, VERDANCE_TICK_HEAL, VERDANCE_INTERVAL_TICKS);

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(DAMAGE),
                ReactionEffects.metadata("verdance", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Light NOT consumed (resonance)
                true,  // Nature consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
