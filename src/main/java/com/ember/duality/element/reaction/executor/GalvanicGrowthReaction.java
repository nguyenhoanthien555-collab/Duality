package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.SporeBattery;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Galvanic Growth reaction (Lightning + Nature).
 * Emits 2.0 base direct reaction damage - the victim takes the zap on contact, as resistance-scaled
 * magic damage - and plants one Spore Battery at the contact point: a seed that charges for ~3
 * seconds, then discharges the same zap as a chain to the nearest foes around it, capped and
 * resistance-read exactly like every splash. The direct hit is unchanged; the battery is the
 * reaction's area, arriving late on purpose - the trade the Design Bible gives this pairing is area
 * later in exchange for area now. Both Lightning and Nature are consumed.
 */
public final class GalvanicGrowthReaction implements ReactionExecutor {

    public static final GalvanicGrowthReaction INSTANCE = new GalvanicGrowthReaction();

    private static final float ZAP_DAMAGE = 2.0f;

    private GalvanicGrowthReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("galvanic_growth", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one battery. ReactionManager calls the executor once per triggered match and
            // breaks out of both loops after consumption, and PROCESSING_ENTITIES blocks
            // re-entrancy, so a single spawn here is structurally guaranteed. It spawns at chest
            // height like the Bloom seed - the battery is a charging orb, not a ground patch.
            SporeBattery battery = new SporeBattery(target.level());
            battery.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 0.0f, 0.0f);
            // The author of the triggering element never gets zapped by their own chain.
            battery.setAuthorId(context.source() == null ? null : context.source().entityId());
            target.level().addFreshEntity(battery);

            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SPORE_BATTERY_SPAWN target={} pos={},{},{} lifetime={}",
                    target.getUUID(), battery.getX(), battery.getY(), battery.getZ(), SporeBattery.LIFETIME_TICKS);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ZAP_DAMAGE),
                ReactionEffects.metadata("galvanic_growth", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Nature
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
