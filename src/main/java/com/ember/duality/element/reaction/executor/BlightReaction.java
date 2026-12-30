package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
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
 * Built-in executor for Blight reaction (Darkness + Nature) — Anti-Heal & Short Decay.
 * Deals 0.5 initial Darkness reaction damage, then a 2.5s (50t) Blight state: 0.5/s for 2 ticks
 * (total 1.5), -30% healing received (capped at -50% combined with Darkness), and Nature denial.
 * Both Darkness and Nature are consumed.
 */
public final class BlightReaction implements ReactionExecutor {

    public static final BlightReaction INSTANCE = new BlightReaction();

    private static final float DAMAGE = 0.5f;
    private static final int BLIGHT_TICKS = 50;
    private static final float BLIGHT_TICK_DAMAGE = 0.5f;
    private static final int BLIGHT_INTERVAL_TICKS = 20;
    private static final float BLIGHT_HEALING_REDUCTION = 0.30f;

    private BlightReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("blight", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            ReactionStateManager.startBlight(target, BLIGHT_TICKS, BLIGHT_TICK_DAMAGE, BLIGHT_INTERVAL_TICKS, BLIGHT_HEALING_REDUCTION, context.source());
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.DARKNESS, DAMAGE),
                ReactionEffects.metadata("blight", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
