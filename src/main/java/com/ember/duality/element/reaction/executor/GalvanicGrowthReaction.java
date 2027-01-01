package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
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
 * Emits 1.0 base direct Lightning reaction damage and plants one Spore Battery at the contact point
 * (charges for 2.0s / 40t, then discharges 1.5 Lightning to up to 3 nearby hostiles; 2.5 total).
 * Both Lightning and Nature are consumed.
 */
public final class GalvanicGrowthReaction implements ReactionExecutor {

    public static final GalvanicGrowthReaction INSTANCE = new GalvanicGrowthReaction();

    private static final float ZAP_DAMAGE = 1.0f;
    public static final double LOCAL_BATTERY_RADIUS = 3.0;
    public static final int MAX_LOCAL_BATTERIES = 2;
    public static final double AREA_BATTERY_RADIUS = 24.0;
    public static final int MAX_AREA_BATTERIES = 12;

    private GalvanicGrowthReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("galvanic_growth", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            if (ReactionSplash.hasRoomForHazard(target, SporeBattery.class,
                    LOCAL_BATTERY_RADIUS, MAX_LOCAL_BATTERIES, AREA_BATTERY_RADIUS, MAX_AREA_BATTERIES)) {
                SporeBattery battery = new SporeBattery(target.level());
                battery.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 0.0f, 0.0f);
                battery.setAuthorId(context.source() == null ? null : context.source().entityId());
                target.level().addFreshEntity(battery);

                Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SPORE_BATTERY_SPAWN target={} pos={},{},{} lifetime={}",
                        target.getUUID(), battery.getX(), battery.getY(), battery.getZ(), SporeBattery.LIFETIME_TICKS);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.LIGHTNING, ZAP_DAMAGE),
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
