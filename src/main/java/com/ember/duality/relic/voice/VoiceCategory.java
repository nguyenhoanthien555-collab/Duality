package com.ember.duality.relic.voice;

/**
 * Cooldown categories with independent timing.
 * Each category tracks its own cooldown separately,
 * so a combat voice doesn't block an exploration voice.
 */
public enum VoiceCategory {
    /** Combat actions: attacks, kills, streaks, low HP */
    COMBAT(1500),
    /** Exploration: environment, dimensions, discovery */
    EXPLORATION(3000),
    /** Boss encounters and victories */
    BOSS(2000),
    /** AFK, long session, idle states */
    IDLE(5000),
    /** Affinity milestones, improvement, bond growth */
    AFFINITY(4000),
    /** Balance events: perfect balance, overload, break */
    BALANCE(36000);

    private final long cooldownMs;

    VoiceCategory(long cooldownMs) { this.cooldownMs = cooldownMs; }

    public long getCooldownMs() { return cooldownMs; }

    /** Convert to game ticks (20 TPS) */
    public long getCooldownTicks() { return cooldownMs / 50; }
}
