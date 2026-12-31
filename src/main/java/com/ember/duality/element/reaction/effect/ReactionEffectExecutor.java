package com.ember.duality.element.reaction.effect;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionStateManager;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server-authoritative executor responsible for applying {@link ReactionEffect} lists to target entities.
 */
public final class ReactionEffectExecutor {

    public static final UUID REACTION_SLOW_UUID = UUID.fromString("d832e12a-56fa-4b88-821e-128a509a25b3");

    /** Volume ceiling for reaction audio, keeping it under vanilla combat sounds. */
    private static final float REACTION_SOUND_MAX_VOLUME = 0.6f;
    /** Volume used when an effect declares none, so a sound effect is never silently mute. */
    private static final float REACTION_SOUND_DEFAULT_VOLUME = 0.5f;
    /** Ceiling on reaction particle bursts, matching the readability budget used elsewhere. */
    private static final int REACTION_MAX_PARTICLES = 16;

    /** Default slow duration if an effect omits one. */
    private static final int DEFAULT_SLOW_TICKS = 30;

    private static final ThreadLocal<Boolean> IN_REACTION_DAMAGE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ReactionEffectExecutor() {}

    /** True while this thread is dispatching a reaction's own DIRECT_DAMAGE hurt call. */
    public static boolean isApplyingReactionDamage() {
        return Boolean.TRUE.equals(IN_REACTION_DAMAGE.get());
    }

    /**
     * Resolves the effective element ID for resistance/vulnerability lookup.
     * Prefers the effect's explicit {@code sourceElement}, falling back to the reaction's
     * primary element before its reaction ID so elemental resistances and Wind RES shreds work.
     */
    public static ResourceLocation resolveEffectiveElement(ReactionEffect effect, ReactionEffectContext context) {
        return resolveEffectiveElementForDefinition(effect, context != null ? context.definition() : null);
    }

    public static ResourceLocation resolveEffectiveElementForDefinition(ReactionEffect effect, @Nullable ReactionDefinition definition) {
        if (effect != null && effect.getSourceElement() != null) {
            return effect.getSourceElement();
        }
        if (definition != null) {
            if (definition.getPrimaryElement() != null) {
                return definition.getPrimaryElement();
            }
            return definition.getId();
        }
        return null;
    }

    /**
     * Computes a normalized radial knockback ratio {@code (ratioX, ratioZ)} pushing {@code target}
     * away from {@code origin}. Vanilla {@code LivingEntity.knockback(strength, ratioX, ratioZ)}
     * pushes opposite to {@code (ratioX, ratioZ)}, so {@code origin - target} pushes outward.
     * Falls back safely when {@code origin} is null or coincident with {@code target}.
     */
    public static double[] radialKnockbackVector(@Nullable LivingEntity origin, LivingEntity target) {
        double dx;
        double dz;
        if (origin != null && origin != target) {
            dx = origin.getX() - target.getX();
            dz = origin.getZ() - target.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len >= 1.0e-4) {
                return new double[]{dx / len, dz / len};
            }
        }
        if (target != null) {
            Vec3 look = target.getLookAngle();
            double lookLen = Math.sqrt(look.x * look.x + look.z * look.z);
            if (lookLen >= 1.0e-4) {
                return new double[]{look.x / lookLen, look.z / lookLen};
            }
        }
        return new double[]{1.0, 0.0};
    }

    @Nullable
    private static LivingEntity resolveAttacker(LivingEntity target, ReactionEffectContext context) {
        if (context != null && context.reactionContext() != null && context.reactionContext().source() != null) {
            UUID attackerId = context.reactionContext().source().entityId();
            if (attackerId != null && target.level() instanceof ServerLevel serverLevel
                    && serverLevel.getEntity(attackerId) instanceof LivingEntity attacker) {
                return attacker;
            }
        }
        return null;
    }

    /**
     * Executes a list of reaction effects on the target entity.
     */
    public static void executeEffects(LivingEntity target, List<ReactionEffect> effects, ReactionEffectContext context) {
        if (target == null || target.level().isClientSide() || !target.isAlive() || effects == null || effects.isEmpty()) {
            return;
        }

        List<ReactionEffect> applied = new ArrayList<>();
        LivingEntity attacker = resolveAttacker(target, context);

        for (ReactionEffect effect : effects) {
            if (effect == null) continue;

            // Phase 1: Pre-effect event (Cancelable)
            ReactionEffectEvents.ReactionEffectPreEvent preEvent = new ReactionEffectEvents.ReactionEffectPreEvent(target, effect, context);
            if (MinecraftForge.EVENT_BUS.post(preEvent)) {
                continue; // Skip cancelled effect
            }

            // Phase 2: Execute server gameplay effect scaled via ResistanceManager & ReactionRules
            ResourceLocation effectiveId = resolveEffectiveElement(effect, context);

            switch (effect.getType()) {
                case DIRECT_DAMAGE -> {
                    float finalDamage = com.ember.duality.element.resistance.ReactionRules.calculateDamage(target, effectiveId, effect.getFloatParam());
                    if (finalDamage > 0.0f && attacker instanceof net.minecraft.server.level.ServerPlayer sp) {
                        double masteryBonus = com.ember.duality.mastery.CodexMasteryBlessings.reactionDamageBonus(sp)
                                + com.ember.duality.skilltree.SkillTreeStatEngine.getReactionDamageBonus(sp);
                        if (masteryBonus > 0.0) {
                            finalDamage *= (float) (1.0 + masteryBonus);
                        }
                    }
                    if (finalDamage > 0.0f) {
                        DamageSource damageSource = attacker != null
                                ? target.damageSources().indirectMagic(attacker, attacker)
                                : target.damageSources().magic();
                        int savedInvuln = target.invulnerableTime;
                        target.invulnerableTime = 0;
                        IN_REACTION_DAMAGE.set(Boolean.TRUE);
                        try {
                            target.hurt(damageSource, finalDamage);
                        } finally {
                            IN_REACTION_DAMAGE.set(Boolean.FALSE);
                            target.invulnerableTime = savedInvuln;
                        }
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
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateReactionMultiplier(target, effectiveId) * profile.getDamageOverTimeMultiplier();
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
                    double configuredSlow = ElementConfig.slowAmount != null ? ElementConfig.slowAmount.get() : -0.30;
                    double slowAmount = effect.getDoubleParam() < 0.0 ? effect.getDoubleParam() : configuredSlow;
                    int baseDuration = effect.getIntParam() > 0 ? effect.getIntParam() : DEFAULT_SLOW_TICKS;
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateReactionMultiplier(target, effectiveId);
                    double finalSlow = slowAmount * mult;
                    int finalDuration = com.ember.duality.element.resistance.ReactionRules.calculateDuration(target, effectiveId, baseDuration);
                    if (finalDuration > 0 && finalSlow < 0.0) {
                        ReactionStateManager.startReactionSlow(target, finalDuration, finalSlow);
                    }
                }
                case KNOCKBACK -> {
                    double strength = effect.getDoubleParam();
                    float mult = com.ember.duality.element.resistance.ResistanceManager.calculateReactionMultiplier(target, effectiveId);
                    double finalStrength = strength * mult;
                    if (finalStrength > 0.0) {
                        double[] dir = radialKnockbackVector(attacker, target);
                        target.knockback(finalStrength, dir[0], dir[1]);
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
                case PLAY_SOUND -> {
                    ResourceLocation soundId = effect.getResourceParam();
                    if (soundId != null) {
                        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(soundId);
                        if (sound != null) {
                            float volume = effect.getFloatParam() > 0.0f
                                    ? Math.min(REACTION_SOUND_MAX_VOLUME, effect.getFloatParam())
                                    : REACTION_SOUND_DEFAULT_VOLUME;
                            float pitch = effect.getDoubleParam() > 0.0 ? (float) effect.getDoubleParam() : 1.0f;
                            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                                    sound, SoundSource.PLAYERS, volume, pitch);
                        }
                    }
                }
                case SPAWN_PARTICLE -> {
                    ResourceLocation particleId = effect.getResourceParam();
                    if (particleId != null && target.level() instanceof ServerLevel serverLevel) {
                        ParticleType<?> pType = BuiltInRegistries.PARTICLE_TYPE.get(particleId);
                        if (pType instanceof ParticleOptions options) {
                            int count = Math.max(1, Math.min(REACTION_MAX_PARTICLES, effect.getIntParam()));
                            serverLevel.sendParticles(options,
                                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                    count, 0.2, 0.3, 0.2, 0.02);
                        }
                    }
                }
                // SCREEN_SHAKE and CUSTOM_METADATA carry no server-side action: they are read by
                // listeners of ReactionEffectAppliedEvent.
                default -> {}
            }

            applied.add(effect);
            MinecraftForge.EVENT_BUS.post(new ReactionEffectEvents.ReactionEffectAppliedEvent(target, effect, context));
        }

        if (!applied.isEmpty()) {
            MinecraftForge.EVENT_BUS.post(new ReactionEffectEvents.ReactionEffectFinishedEvent(target, applied, context));
        }
    }
}
