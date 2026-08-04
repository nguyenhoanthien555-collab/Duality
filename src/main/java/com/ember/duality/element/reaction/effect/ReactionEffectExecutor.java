package com.ember.duality.element.reaction.effect;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server-authoritative executor responsible for applying {@link ReactionEffect} lists to target entities.
 */
public final class ReactionEffectExecutor {

    public static final UUID REACTION_SLOW_UUID = UUID.fromString("d832e12a-56fa-4b88-821e-128a509a25b3");

    private ReactionEffectExecutor() {}

    /**
     * Executes a list of reaction effects on the target entity.
     */
    public static void executeEffects(LivingEntity target, List<ReactionEffect> effects, ReactionEffectContext context) {
        if (target == null || target.level().isClientSide() || !target.isAlive() || effects == null || effects.isEmpty()) {
            return;
        }

        List<ReactionEffect> applied = new ArrayList<>();

        for (ReactionEffect effect : effects) {
            if (effect == null) continue;

            // Phase 1: Pre-effect event (Cancelable)
            ReactionEffectEvents.ReactionEffectPreEvent preEvent = new ReactionEffectEvents.ReactionEffectPreEvent(target, effect, context);
            if (MinecraftForge.EVENT_BUS.post(preEvent)) {
                continue; // Skip cancelled effect
            }

            // Phase 2: Execute server gameplay effect scaled via ResistanceManager & ReactionRules
            net.minecraft.resources.ResourceLocation effectiveId =
                    effect.getSourceElement() != null ? effect.getSourceElement() : context.definition().getId();

            switch (effect.getType()) {
                case DIRECT_DAMAGE -> {
                    float finalDamage = com.ember.duality.element.resistance.ReactionRules.calculateDamage(target, effectiveId, effect.getFloatParam());
                    if (finalDamage > 0.0f) {
                        target.hurt(target.damageSources().magic(), finalDamage);
                    }
                }
                case HEAL -> {
                    float heal = effect.getFloatParam();
                    com.ember.duality.element.resistance.ResistanceProfile profile = com.ember.duality.element.resistance.ResistanceManager.getProfile(target);
                    float finalHeal = heal * profile.getHealingMultiplier();
                    if (finalHeal > 0.0f && target.getHealth() < target.getMaxHealth()) {
                        target.heal(finalHeal);
                    }
                }
                case SET_FIRE -> {
                    int seconds = effect.getIntParam();
                    com.ember.duality.element.resistance.ResistanceProfile profile = com.ember.duality.element.resistance.ResistanceManager.getProfile(target);
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateMultiplier(target, effectiveId) * profile.getDamageOverTimeMultiplier();
                    int finalSeconds = (int) Math.max(0, seconds * mult);
                    if (finalSeconds > 0) {
                        target.setSecondsOnFire(finalSeconds);
                    }
                }
                case FREEZE -> {
                    int ticks = effect.getIntParam();
                    int finalTicks = com.ember.duality.element.resistance.ReactionRules.calculateDuration(target, effectiveId, ticks);
                    if (finalTicks > 0) {
                        target.setTicksFrozen(Math.max(target.getTicksFrozen(), finalTicks));
                    }
                }
                case SLOW -> {
                    double slowAmount = effect.getDoubleParam();
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateMultiplier(target, effectiveId);
                    double finalSlow = slowAmount * mult;
                    AttributeInstance attr = target.getAttribute(Attributes.MOVEMENT_SPEED);
                    if (attr != null && finalSlow < 0.0) {
                        AttributeModifier existing = attr.getModifier(REACTION_SLOW_UUID);
                        if (existing == null) {
                            attr.addTransientModifier(new AttributeModifier(REACTION_SLOW_UUID, "Reaction Slow", finalSlow, AttributeModifier.Operation.MULTIPLY_BASE));
                        }
                    }
                }
                case KNOCKBACK -> {
                    double strength = effect.getDoubleParam();
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateMultiplier(target, effectiveId);
                    double finalStrength = strength * mult;
                    if (finalStrength > 0.0) {
                        target.knockback(finalStrength, 0.5, 0.5);
                    }
                }
                case LIGHTNING_STRIKE -> {
                    if (!com.ember.duality.element.resistance.ResistanceManager.hasImmunity(target, effectiveId)) {
                        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(target.level());
                        if (lightning != null) {
                            lightning.moveTo(target.position());
                            target.level().addFreshEntity(lightning);
                        }
                    }
                }
                default -> {} // Sounds, particles, screen shake handled via events
            }

            applied.add(effect);
            MinecraftForge.EVENT_BUS.post(new ReactionEffectEvents.ReactionEffectAppliedEvent(target, effect, context));
        }

        if (!applied.isEmpty()) {
            MinecraftForge.EVENT_BUS.post(new ReactionEffectEvents.ReactionEffectFinishedEvent(target, applied, context));
        }
    }
}
