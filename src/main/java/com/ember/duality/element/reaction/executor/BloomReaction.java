package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.BloomCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Bloom reaction (Water + Nature).
 *
 * <p>Bloom deals no damage of its own. It spawns exactly one stationary {@link BloomCore} at the
 * reaction contact point; that core charges for ~3 seconds and then bursts once for a small AoE.
 * All Bloom damage lives at that burst.
 *
 * <p>The Nature hit that triggered this reaction is untouched. Reactions run off
 * {@code ElementEvents.ElementApplied} - a different pipeline from the damage event - and
 * {@code cancelIncoming} stays {@code false}, so the source damage always lands normally.
 *
 * <p>Both Water and Nature are consumed.
 */
public final class BloomReaction implements ReactionExecutor {

    public static final BloomReaction INSTANCE = new BloomReaction();

    public static final double LOCAL_CORE_RADIUS = 3.0;
    public static final int MAX_LOCAL_CORES = 2;
    public static final double AREA_CORE_RADIUS = 24.0;
    public static final int MAX_AREA_CORES = 12;

    private BloomReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("bloom", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one core, bounded locally/regionally via ReactionSplash so AoE fights never spam entities.
            if (ReactionSplash.hasRoomForHazard(target, BloomCore.class,
                    LOCAL_CORE_RADIUS, MAX_LOCAL_CORES, AREA_CORE_RADIUS, MAX_AREA_CORES)) {
                BloomCore core = new BloomCore(target.level());
                core.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 0.0f, 0.0f);
                // The author of the triggering element never gets hit by their own bloom.
                core.setAuthorId(context.source() == null ? null : context.source().entityId());
                target.level().addFreshEntity(core);

                Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=BLOOM_CORE_SPAWN target={} pos={},{},{} lifetime={}",
                        target.getUUID(), core.getX(), core.getY(), core.getZ(), BloomCore.LIFETIME_TICKS);
            }
        }

        // No DIRECT_DAMAGE effect: the burst owns all Bloom damage, so nothing is dealt on contact.
        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("bloom", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Water
                true,  // consume Nature
                false, // cancel incoming - the source Nature damage/effect is never cancelled
                true,  // state changed
                tag,
                effects
        );
    }
}
