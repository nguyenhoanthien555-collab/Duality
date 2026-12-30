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
 * Built-in executor for Sanctum reaction (Light + Earth) — Team-Aware Support Resonance.
 * Allies / players receive +3 Armor and knockback resistance for 70t (3.5s) with 0.0 damage.
 * Hostiles NEVER receive armor buffs: they take -2 Armor shred for 70t (3.5s) and 0.5 Light damage.
 * Light is preserved and escalated; Earth is consumed as the catalyst.
 */
public final class SanctumReaction implements ReactionExecutor {

    public static final SanctumReaction INSTANCE = new SanctumReaction();

    public static final float HOSTILE_DAMAGE = 0.5f;
    public static final int SANCTUM_TICKS = 70;
    private static final int LIGHT_REFRESH_TICKS = 70;

    private SanctumReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("sanctum", true);

        boolean isAlly = false;
        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            isAlly = ReactionSupportTargeting.isSupportAlly(author, target);
            if (isAlly) {
                ReactionStateManager.startSanctum(target, SANCTUM_TICKS);
                tag.putBoolean("sanctum_ally", true);
            } else {
                ReactionStateManager.startSanctumShred(target, SANCTUM_TICKS);
                tag.putBoolean("sanctum_shred", true);
            }

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = isAlly
                ? List.of(ReactionEffects.metadata("sanctum", true))
                : List.of(
                        ReactionEffects.damage(ElementIds.LIGHT, HOSTILE_DAMAGE),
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
