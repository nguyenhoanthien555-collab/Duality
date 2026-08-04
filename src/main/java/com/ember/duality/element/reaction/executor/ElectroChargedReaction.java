package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Built-in executor for Electro-Charged reaction (Water + Lightning).
 * Retains both Water and Lightning afflictions and produces periodic shock damage and electro metadata.
 */
public final class ElectroChargedReaction implements ReactionExecutor {

    public static final ElectroChargedReaction INSTANCE = new ElectroChargedReaction();

    private ElectroChargedReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("electro", true);

        float dmg = ElementConfig.electroDamage != null ? ElementConfig.electroDamage.get().floatValue() : 2.0f;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("electro", true)
        );

        return ReactionResult.of(
                true,  // triggered
                false, // keep primary (Water)
                false, // keep secondary (Lightning)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
