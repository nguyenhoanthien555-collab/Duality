package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.VaporCloud;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Steam (Vaporize) reaction (Fire + Water) — 1.65x Obvious Opposite.
 * Amplifies the triggering hit by 1.65x (bonus capped at +10.0, or 4.0 burst if aura-triggered),
 * and raises a thin 2.0s (40t) Vapor Cloud with 0.0 damage for light visual cover.
 * Both Fire and Water are consumed.
 */
public final class SteamReaction implements ReactionExecutor {

    public static final SteamReaction INSTANCE = new SteamReaction();

    public static final float TRIGGER_MULTIPLIER = 1.65f;
    public static final float MAX_BONUS_CAP = 10.0f;

    private SteamReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("steam", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one cloud. ReactionManager calls the executor once per triggered match and
            // breaks out of both loops after consumption, and PROCESSING_ENTITIES blocks
            // re-entrancy, so a single spawn here is structurally guaranteed.
            VaporCloud cloud = new VaporCloud(target.level());
            cloud.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);
            // The author of the triggering element never gets scalded by their own steam.
            cloud.setAuthorId(context.source() == null ? null : context.source().entityId());
            target.level().addFreshEntity(cloud);

            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=VAPOR_CLOUD_SPAWN target={} pos={},{},{} lifetime={}",
                    target.getUUID(), cloud.getX(), cloud.getY(), cloud.getZ(), VaporCloud.LIFETIME_TICKS);
        }

        float fallbackBurst = ElementConfig.steamDamage != null ? ElementConfig.steamDamage.get().floatValue() : 4.0f;
        float dmg = ReactionStateManager.resolveAmplifiedBonus(
                target, context.source(), TRIGGER_MULTIPLIER, fallbackBurst, MAX_BONUS_CAP);

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.FIRE, dmg),
                ReactionEffects.knockback(ElementIds.WATER, 0.35),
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
