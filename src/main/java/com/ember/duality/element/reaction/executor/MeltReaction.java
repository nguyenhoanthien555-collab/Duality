package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Melt reaction (Fire + Ice).
 * Deals 6.0 direct reaction damage. Both Fire and Ice are consumed.
 */
public final class MeltReaction implements ReactionExecutor {

    public static final MeltReaction INSTANCE = new MeltReaction();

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

        // 6.0 is deliberately untouched by the reaction balance pass. Melt is the
        // amplifier of the table and was carved out of the pass by design decision, so
        // this figure now outranks reactions it used to sit below (Magma, Abyssal Decay,
        // Void Current, Overcharge, Shatter) and ties the two ultimates. See
        // ReactionDamageBalanceTest, which pins the whole table including this exception.
        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(6.0f),
                ReactionEffects.metadata("melt", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Fire
                true,  // consume Ice
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
