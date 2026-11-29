package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.VaporCloud;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Steam reaction (Fire + Water).
 * Produces the direct steam damage effects it always did, and raises one Vapor Cloud at the
 * contact point: a ~4 second lingering cloud that obscures and chips whatever stands in it once
 * per second. The direct hit is unchanged - the cloud is additive, and the executor's own effect
 * list still emits only the burst. Both Fire and Water are consumed.
 */
public final class SteamReaction implements ReactionExecutor {

    public static final SteamReaction INSTANCE = new SteamReaction();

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

        float dmg = ElementConfig.steamDamage != null ? ElementConfig.steamDamage.get().floatValue() : 2.5f;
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
