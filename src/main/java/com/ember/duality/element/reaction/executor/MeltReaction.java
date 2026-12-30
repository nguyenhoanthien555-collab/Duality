package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Melt reaction (Ice + Fire) — Signature 2.0x Obvious Opposite.
 * Amplifies the triggering hit by 2.0x (bonus capped at +14.0, or 5.5 flat burst when aura-triggered
 * without a direct hit). 0s linger; both Ice and Fire are consumed.
 */
public final class MeltReaction implements ReactionExecutor {

    public static final MeltReaction INSTANCE = new MeltReaction();

    public static final float TRIGGER_MULTIPLIER = 2.0f;
    public static final float FALLBACK_BURST = 5.5f;
    public static final float MAX_BONUS_CAP = 14.0f;

    private static final double SIGNAL_RANGE_SQR = 1024.0;

    private MeltReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("melt", true);
        tag.putBoolean("steam_ember", true);

        LivingEntity target = context.entity();
        if (target != null && target.level() instanceof ServerLevel serverLevel) {
            double x = target.getX();
            double y = target.getY() + target.getBbHeight() * 0.5;
            double z = target.getZ();
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(target) <= SIGNAL_RANGE_SQR) {
                    serverLevel.sendParticles(witness, ParticleTypes.CLOUD, true, x, y, z, 3, 0.25, 0.25, 0.25, 0.03);
                    serverLevel.sendParticles(witness, ParticleTypes.FLAME, true, x, y, z, 3, 0.20, 0.20, 0.20, 0.04);
                }
            }
        }

        // Melt is the signature 2.0x opposite-element amplifier (deliberately kept at the top of
        // the reaction table as one of the 6 primary opposite-element bursts).
        float damage = ReactionStateManager.resolveAmplifiedBonus(
                target, context.source(), TRIGGER_MULTIPLIER, FALLBACK_BURST, MAX_BONUS_CAP);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.FIRE, damage),
                ReactionEffects.metadata("melt", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
