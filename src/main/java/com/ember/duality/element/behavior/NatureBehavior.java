package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.SourceType;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Built-in behavior for Nature element: entangles {@link Enemy} hostiles only (never villagers, pets,
 * or animals), supplies Thorn Sap sustain when players strike Nature-afflicted hostiles (on cooldown),
 * and provides capped regeneration to players (stricter cap for ambient environmental vegetation).
 */
public final class NatureBehavior implements ElementBehavior {

    public static final NatureBehavior INSTANCE = new NatureBehavior();
    public static final UUID NATURE_SLOW_MODIFIER_UUID = UUID.fromString("d34e62a1-9481-4e2b-bb39-389f41029c88");

    private static final int ENV_MIN_HEAL_INTERVAL = 60;
    private static final float ENV_MAX_HEAL_PER_PULSE = 1.0f;

    private NatureBehavior() {}

    /** Health restored to a player attacking a Nature-afflicted hostile (off cooldown). */
    public static float thornSapHeal(int intensity) {
        return Math.min(2.0f, ElementBehavior.scaleByIntensity(0.75f, intensity));
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        applyModifier(entity, ElementBehavior.intensityOf(affliction));
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int intensity = context.affliction().getIntensity();
        applyModifier(entity, intensity);

        boolean isEnv = context.affliction().getSource() != null
                && context.affliction().getSource().type() == SourceType.ENVIRONMENT;
        int configuredInterval = ElementConfig.natureTickInterval != null ? ElementConfig.natureTickInterval.get() : 40;
        int interval = isEnv ? Math.max(ENV_MIN_HEAL_INTERVAL, configuredInterval) : Math.max(1, configuredInterval);

        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float amt = ElementConfig.natureHealAmount != null ? ElementConfig.natureHealAmount.get().floatValue() : 1.0f;
            amt = ElementBehavior.scaleByIntensity(amt, intensity);
            if (isEnv) {
                amt = Math.min(amt, ENV_MAX_HEAL_PER_PULSE);
            }
            if (entity instanceof Player && entity.getHealth() < entity.getMaxHealth() && amt > 0.0f) {
                entity.heal(amt);
                return TickResult.MUTATED;
            }
            // Nature is normally NON-DAMAGING: no periodic damage to entities/villagers/animals from state alone.
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity, int intensity) {
        if (entity == null || entity.level().isClientSide() || !(entity instanceof Enemy)) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        double slowAmount = Math.max(-0.50, ElementBehavior.scaleByIntensity(-0.10, intensity)); // -10% entangle slow at intensity 1
        AttributeModifier existing = attr.getModifier(NATURE_SLOW_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(NATURE_SLOW_MODIFIER_UUID, "Duality Nature Entangle", slowAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), slowAmount) != 0) {
            attr.removeModifier(NATURE_SLOW_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(NATURE_SLOW_MODIFIER_UUID, "Duality Nature Entangle", slowAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(NATURE_SLOW_MODIFIER_UUID) != null) {
            attr.removeModifier(NATURE_SLOW_MODIFIER_UUID);
        }
    }
}
