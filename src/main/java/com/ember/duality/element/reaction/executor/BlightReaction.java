package com.ember.duality.element.reaction.executor;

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
 * Built-in executor for Blight reaction (Darkness + Nature) - cross-alignment CONFLICT.
 * Deals 3.5 initial reaction damage, then a self-sustaining decay: 1.5 damage every 20 ticks for
 * 120 ticks, -40% healing received, and denial of Nature re-application for the duration.
 * Both Darkness and Nature are consumed.
 */
public final class BlightReaction implements ReactionExecutor {

    public static final BlightReaction INSTANCE = new BlightReaction();

    private static final float DAMAGE = 3.5f;
    private static final int BLIGHT_TICKS = 120;
    private static final float BLIGHT_TICK_DAMAGE = 1.5f;
    private static final int BLIGHT_INTERVAL_TICKS = 20;
    private static final float BLIGHT_HEALING_REDUCTION = 0.40f;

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
                ReactionEffects.damage(DAMAGE),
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
