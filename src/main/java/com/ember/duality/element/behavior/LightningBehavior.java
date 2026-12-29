package com.ember.duality.element.behavior;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementDamageHelper;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Comparator;
import java.util.UUID;

/**
 * Built-in behavior for Lightning element: applies crisp periodic shock damage every 20 ticks
 * (4 hits inside the 80-tick window) and arcs once to the closest nearby Wet/Lightning hostile
 * within 3.5 blocks for a minor fraction of the shock damage.
 */
public final class LightningBehavior implements ElementBehavior {

    public static final LightningBehavior INSTANCE = new LightningBehavior();
    private static final double ARC_RADIUS = 3.5;
    private static final float ARC_DAMAGE_FRACTION = 0.40f;
    private static final float MAX_ARC_DAMAGE = 4.0f;

    private LightningBehavior() {}

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int interval = Math.max(1, ElementConfig.lightningTickInterval != null ? ElementConfig.lightningTickInterval.get() : 20);
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float damage = ElementConfig.lightningDamage != null ? ElementConfig.lightningDamage.get().floatValue() : 2.5f;
            damage = ElementBehavior.scaleByIntensity(damage, context.affliction().getIntensity());
            if (damage > 0.0f) {
                AfflictionSource source = context.affliction().getSource();
                boolean hit = ElementDamageHelper.dealElementDot(
                        entity, ElementIds.LIGHTNING, damage, source, entity.damageSources().magic());

                // Short capped arc-jump to at most 1 nearby Wet or Lightning hostile
                boolean arced = tryArcJump(entity, damage, source);
                return (hit || arced) ? TickResult.MUTATED : TickResult.PASS;
            }
        }

        return TickResult.PASS;
    }

    private boolean tryArcJump(LivingEntity origin, float primaryDamage, AfflictionSource source) {
        float arcDamage = Math.min(MAX_ARC_DAMAGE, primaryDamage * ARC_DAMAGE_FRACTION);
        if (arcDamage <= 0.0f) return false;

        UUID attackerId = source != null ? source.entityId() : null;
        LivingEntity target = origin.level()
                .getEntitiesOfClass(LivingEntity.class, origin.getBoundingBox().inflate(ARC_RADIUS),
                        candidate -> candidate != origin
                                && candidate.isAlive()
                                && candidate instanceof Enemy
                                && (attackerId == null || !attackerId.equals(candidate.getUUID()))
                                && ElementAPI.hasAny(candidate, ElementIds.WATER, ElementIds.LIGHTNING))
                .stream()
                .min(Comparator.comparingDouble(origin::distanceToSqr))
                .orElse(null);

        if (target == null) return false;
        return ElementDamageHelper.dealElementDamage(
                target, ElementIds.LIGHTNING, arcDamage, source, target.damageSources().magic());
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {}

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}
}
