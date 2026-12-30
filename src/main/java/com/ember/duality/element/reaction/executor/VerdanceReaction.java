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
 * Built-in executor for Verdance reaction (Light + Nature) — Team-Aware Sustain Resonance.
 * Allies / players regenerate +3 HP (1.0/s for 60t = 3.0s) with 0.0 damage.
 * Hostiles are NEVER healed: they receive minor heal reduction (-15% for 50t) and 0.5 Nature damage.
 * Light is preserved and escalated; Nature is consumed as the catalyst.
 */
public final class VerdanceReaction implements ReactionExecutor {

    public static final VerdanceReaction INSTANCE = new VerdanceReaction();

    public static final float HOSTILE_DAMAGE = 0.5f;
    private static final int VERDANCE_TICKS = 60;
    private static final float VERDANCE_TICK_HEAL = 1.0f;
    private static final int VERDANCE_INTERVAL_TICKS = 20;
    private static final int HOSTILE_SAP_TICKS = 50;
    private static final float HOSTILE_SAP_REDUCTION = 0.15f;
    private static final int LIGHT_REFRESH_TICKS = 70;

    private VerdanceReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("verdance", true);

        boolean isAlly = false;
        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            isAlly = ReactionSupportTargeting.isSupportAlly(author, target);
            if (isAlly) {
                ReactionStateManager.startVerdance(target, VERDANCE_TICKS, VERDANCE_TICK_HEAL, VERDANCE_INTERVAL_TICKS);
                tag.putBoolean("verdance_ally", true);
            } else {
                ReactionStateManager.startVerdanceSap(target, HOSTILE_SAP_TICKS, HOSTILE_SAP_REDUCTION);
                tag.putBoolean("verdance_sap", true);
            }

            // Light is preserved and escalated.
            ElementManager.refreshElement(target, ElementIds.LIGHT, LIGHT_REFRESH_TICKS);
            ElementAffliction light = context.storage().getAffliction(ElementIds.LIGHT);
            if (light != null) {
                ElementManager.setIntensity(target, ElementIds.LIGHT, light.getIntensity() + 1);
            }
        }

        List<ReactionEffect> effects = isAlly
                ? List.of(ReactionEffects.metadata("verdance", true))
                : List.of(
                        ReactionEffects.damage(ElementIds.NATURE, HOSTILE_DAMAGE),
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
