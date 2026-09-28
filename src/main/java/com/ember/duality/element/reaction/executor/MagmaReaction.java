package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.MagmaPuddle;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Magma reaction (Fire + Earth).
 * Emits 4.0 base direct reaction damage, applied as resistance-scaled magic damage, and pours one
 * Magma Puddle at the contact point: a ~5 second ground hazard that scalds whatever stands in it
 * once per second. The direct hit is unchanged - the puddle is additive, and it is where the
 * reaction's damage-over-time lives; the executor's own effect list still emits no DoT. Both Fire
 * and Earth are consumed.
 */
public final class MagmaReaction implements ReactionExecutor {

    public static final MagmaReaction INSTANCE = new MagmaReaction();

    private MagmaReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magma", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one puddle. ReactionManager calls the executor once per triggered match and
            // breaks out of both loops after consumption, and PROCESSING_ENTITIES blocks
            // re-entrancy, so a single spawn here is structurally guaranteed. It spawns at the
            // target's feet - a puddle is on the ground the fight is standing on, not at chest
            // height where the contact happened.
            MagmaPuddle puddle = new MagmaPuddle(target.level());
            puddle.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);
            // The author of the triggering element never gets scalded by their own magma.
            puddle.setAuthorId(context.source() == null ? null : context.source().entityId());
            target.level().addFreshEntity(puddle);

            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=MAGMA_PUDDLE_SPAWN target={} pos={},{},{} lifetime={}",
                    target.getUUID(), puddle.getX(), puddle.getY(), puddle.getZ(), MagmaPuddle.LIFETIME_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(4.0f),
                ReactionEffects.metadata("magma", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Fire
                true,  // consume Earth
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
