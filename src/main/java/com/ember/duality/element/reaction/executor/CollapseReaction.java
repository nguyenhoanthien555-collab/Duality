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
 * Built-in executor for Collapse reaction (Light + Darkness).
 * Deals 12.0 burst reaction damage with knockback. Both Light and Darkness are consumed.
 */
public final class CollapseReaction implements ReactionExecutor {

    public static final CollapseReaction INSTANCE = new CollapseReaction();

    private CollapseReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("collapse", true);

        float dmg = ElementConfig.collapseDamage != null ? ElementConfig.collapseDamage.get().floatValue() : 12.0f;
        double kb = ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5;

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.knockback(kb),
                ReactionEffects.metadata("collapse", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Darkness
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
