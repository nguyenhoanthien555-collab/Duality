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
 * Built-in executor for Steam reaction (Fire + Water).
 * Produces direct steam damage effects and steam metadata.
 */
public final class SteamReaction implements ReactionExecutor {

    public static final SteamReaction INSTANCE = new SteamReaction();

    private SteamReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("steam", true);

        float dmg = ElementConfig.steamDamage != null ? ElementConfig.steamDamage.get().floatValue() : 4.0f;
        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.knockback(0.4),
                ReactionEffects.metadata("steam", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume primary (Fire)
                true,  // consume secondary (Water)
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
