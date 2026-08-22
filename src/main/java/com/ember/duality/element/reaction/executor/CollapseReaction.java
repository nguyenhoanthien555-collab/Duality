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
 * Built-in executor for Collapse reaction (Darkness + Earth).
 * Deals 12.0 burst reaction damage with knockback. Both Darkness and Earth are consumed.
 */
public final class CollapseReaction implements ReactionExecutor {

    public static final CollapseReaction INSTANCE = new CollapseReaction();

    private CollapseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("collapse", true);

        float dmg = ElementConfig.collapseDamage != null ? ElementConfig.collapseDamage.get().floatValue() : 6.0f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.knockback(kb),
                ReactionEffects.metadata("collapse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Darkness
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
