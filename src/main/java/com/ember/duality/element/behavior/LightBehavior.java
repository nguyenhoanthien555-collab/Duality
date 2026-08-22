package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Built-in behavior for Light element: marks entity with Holy state in metadata, cleanses debuffs on allies,
 * and radiates holy damage against Undead targets.
 */
public final class LightBehavior implements ElementBehavior {

    public static final LightBehavior INSTANCE = new LightBehavior();
    public static final String HOLY_KEY = "duality:holy_marked";

    private LightBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity == null) return;
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(HOLY_KEY, true);
        }

        // Cleanse negative potion effects on players and allies
        if (entity instanceof Player) {
            entity.removeEffect(MobEffects.POISON);
            entity.removeEffect(MobEffects.WITHER);
            entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            entity.removeEffect(MobEffects.BLINDNESS);
            entity.removeEffect(MobEffects.WEAKNESS);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        // Radiate holy damage against Undead targets every 30 ticks
        if (entity.isInvertedHealAndHarm() && context.tickCounter() > 0 && context.tickCounter() % 30 == 0) {
            entity.hurt(entity.damageSources().magic(),
                    ElementBehavior.scaleByIntensity(1.5f, context.affliction().getIntensity()));
            return TickResult.MUTATED;
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(HOLY_KEY)) {
            affliction.getMetadata().remove(HOLY_KEY);
        }
    }
}
