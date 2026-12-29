package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementDamageHelper;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Built-in behavior for Light element: cleanses negative debuffs on players, and on every
 * {@link Enemy} hostile applies <i>Illuminated</i> (glowing outline + incoming damage vulnerability)
 * plus periodic radiant damage (extra vs Undead).
 */
public final class LightBehavior implements ElementBehavior {

    public static final LightBehavior INSTANCE = new LightBehavior();
    public static final String HOLY_KEY = "duality:holy_marked";
    private static final int GLOW_REFRESH_TICKS = 40;

    private LightBehavior() {}

    /** Incoming damage vulnerability fraction on an Illuminated enemy (+8%..+12%, capped at +15%). */
    public static float illuminatedVulnerability(int intensity) {
        return Math.min(0.15f, 0.08f + 0.01f * (Math.max(1, intensity) - 1));
    }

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
        } else if (entity instanceof Enemy && !entity.level().isClientSide()) {
            applyIlluminatedGlow(entity);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        if (entity instanceof Enemy) {
            if (context.tickCounter() % 20 == 0) {
                applyIlluminatedGlow(entity);
            }
            if (context.tickCounter() > 0 && context.tickCounter() % 30 == 0) {
                float base = entity.isInvertedHealAndHarm() ? 1.5f : 1.0f;
                float damage = ElementBehavior.scaleByIntensity(base, context.affliction().getIntensity());
                if (ElementDamageHelper.dealElementDot(
                        entity, ElementIds.LIGHT, damage, context.affliction().getSource(),
                        entity.damageSources().magic())) {
                    return TickResult.MUTATED;
                }
            }
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(HOLY_KEY)) {
            affliction.getMetadata().remove(HOLY_KEY);
        }
        if (entity != null && !entity.level().isClientSide()) {
            MobEffectInstance glow = entity.getEffect(MobEffects.GLOWING);
            // Only remove our short refreshed Illuminated glow, never a longer spectral-arrow glow.
            if (glow != null && glow.getDuration() <= GLOW_REFRESH_TICKS + 5) {
                entity.removeEffect(MobEffects.GLOWING);
            }
        }
    }

    private static void applyIlluminatedGlow(LivingEntity entity) {
        MobEffectInstance current = entity.getEffect(MobEffects.GLOWING);
        if (current == null || current.getDuration() < 25) {
            entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_REFRESH_TICKS, 0, true, false, false));
        }
    }
}
