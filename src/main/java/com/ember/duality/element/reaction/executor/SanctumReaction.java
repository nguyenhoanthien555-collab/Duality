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
 * Built-in executor for Sanctum reaction (Light + Earth) - same-alignment RESONANCE.
 * Deals 3.0 reaction damage and raises a temporary defensive field (Armor + Knockback Resistance).
 * Light is PRESERVED and escalated; Earth is consumed as the catalyst.
 */
public final class SanctumReaction implements ReactionExecutor {

    public static final SanctumReaction INSTANCE = new SanctumReaction();

    private static final float DAMAGE = 2.0f;
    private static final int SANCTUM_TICKS = 200;
    private static final int LIGHT_REFRESH_TICKS = 100;

    private SanctumReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("sanctum", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Defensive field. WindResistanceManager cannot express a resistance grant
            // (it clamps its reduction argument to [0,1]), so this uses transient attribute modifiers.
            ReactionStateManager.startSanctum(target, SANCTUM_TICKS);

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(DAMAGE),
                ReactionEffects.metadata("sanctum", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // Light NOT consumed (resonance)
                true,  // Earth consumed
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
