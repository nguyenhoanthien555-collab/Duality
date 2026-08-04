package com.ember.duality.element.reaction.effect;

import net.minecraft.resources.ResourceLocation;

/**
 * Factory utilities for constructing standard {@link ReactionEffect} instances cleanly.
 */
public final class ReactionEffects {

    private ReactionEffects() {}

    public static ReactionEffect damage(float amount) {
        return damage(null, amount);
    }

    public static ReactionEffect damage(ResourceLocation sourceElement, float amount) {
        return new ReactionEffect.Builder(ReactionEffect.Type.DIRECT_DAMAGE)
                .sourceElement(sourceElement)
                .floatValue(amount)
                .build();
    }

    public static ReactionEffect heal(float amount) {
        return heal(null, amount);
    }

    public static ReactionEffect heal(ResourceLocation sourceElement, float amount) {
        return new ReactionEffect.Builder(ReactionEffect.Type.HEAL)
                .sourceElement(sourceElement)
                .floatValue(amount)
                .build();
    }

    public static ReactionEffect fire(int durationSeconds) {
        return fire(null, durationSeconds);
    }

    public static ReactionEffect fire(ResourceLocation sourceElement, int durationSeconds) {
        return new ReactionEffect.Builder(ReactionEffect.Type.SET_FIRE)
                .sourceElement(sourceElement)
                .intValue(durationSeconds)
                .build();
    }

    public static ReactionEffect freeze(int durationTicks) {
        return freeze(null, durationTicks);
    }

    public static ReactionEffect freeze(ResourceLocation sourceElement, int durationTicks) {
        return new ReactionEffect.Builder(ReactionEffect.Type.FREEZE)
                .sourceElement(sourceElement)
                .intValue(durationTicks)
                .build();
    }

    public static ReactionEffect slow(int durationTicks, double slowAmount) {
        return slow(null, durationTicks, slowAmount);
    }

    public static ReactionEffect slow(ResourceLocation sourceElement, int durationTicks, double slowAmount) {
        return new ReactionEffect.Builder(ReactionEffect.Type.SLOW)
                .sourceElement(sourceElement)
                .intValue(durationTicks)
                .doubleValue(slowAmount)
                .build();
    }

    public static ReactionEffect knockback(double strength) {
        return knockback(null, strength);
    }

    public static ReactionEffect knockback(ResourceLocation sourceElement, double strength) {
        return new ReactionEffect.Builder(ReactionEffect.Type.KNOCKBACK)
                .sourceElement(sourceElement)
                .doubleValue(strength)
                .build();
    }

    public static ReactionEffect lightning() {
        return lightning(null);
    }

    public static ReactionEffect lightning(ResourceLocation sourceElement) {
        return new ReactionEffect.Builder(ReactionEffect.Type.LIGHTNING_STRIKE)
                .sourceElement(sourceElement)
                .build();
    }

    public static ReactionEffect playSound(ResourceLocation soundId, float volume, float pitch) {
        return new ReactionEffect.Builder(ReactionEffect.Type.PLAY_SOUND)
                .resource(soundId)
                .floatValue(volume)
                .doubleValue(pitch)
                .build();
    }

    public static ReactionEffect spawnParticle(ResourceLocation particleId, int count) {
        return new ReactionEffect.Builder(ReactionEffect.Type.SPAWN_PARTICLE)
                .resource(particleId)
                .intValue(count)
                .build();
    }

    public static ReactionEffect screenShake(float intensity, int durationTicks) {
        return new ReactionEffect.Builder(ReactionEffect.Type.SCREEN_SHAKE)
                .floatValue(intensity)
                .intValue(durationTicks)
                .build();
    }

    public static ReactionEffect metadata(String key, boolean value) {
        return new ReactionEffect.Builder(ReactionEffect.Type.CUSTOM_METADATA)
                .stringValue(key)
                .boolValue(value)
                .build();
    }
}
