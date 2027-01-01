package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.FrostSpore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Frost Spore reaction (Ice + Nature).
 * Plants one Frost Spore patch at the victim's feet: a ~4 second creeping ice-flower zone that
 * chills, slows and re-seeds an Ice aura on whatever stands in it once per second. The patch owns
 * the reaction's entire verb - there is no direct damage and no instant spread left in the
 * executor, because the zone is the spread, made spatial: a body that leaves the patch leaves the
 * seeding, which is the counterplay. Both Ice and Nature are consumed.
 */
public final class FrostSporeReaction implements ReactionExecutor {

    public static final FrostSporeReaction INSTANCE = new FrostSporeReaction();

    public static final double LOCAL_PATCH_RADIUS = 3.0;
    public static final int MAX_LOCAL_PATCHES = 2;
    public static final double AREA_PATCH_RADIUS = 24.0;
    public static final int MAX_AREA_PATCHES = 12;

    private FrostSporeReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("frost_spore", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one patch, bounded locally/regionally via ReactionSplash so AoE fights never spam entities.
            if (ReactionSplash.hasRoomForHazard(target, FrostSpore.class,
                    LOCAL_PATCH_RADIUS, MAX_LOCAL_PATCHES, AREA_PATCH_RADIUS, MAX_AREA_PATCHES)) {
                FrostSpore patch = new FrostSpore(target.level());
                patch.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);
                // The author of the triggering element never gets chilled by their own spores.
                patch.setAuthorId(context.source() == null ? null : context.source().entityId());
                target.level().addFreshEntity(patch);

                Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=FROST_SPORE_SPAWN target={} pos={},{},{} lifetime={}",
                        target.getUUID(), patch.getX(), patch.getY(), patch.getZ(), FrostSpore.LIFETIME_TICKS);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("frost_spore", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
