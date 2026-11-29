package com.ember.duality.presence;

import com.ember.duality.threat.ThreatTier;

/**
 * The intensity of an entity's presence in the world.
 *
 * Presence is the invisible influence an encounter has before,
 * during, and after combat — the environmental weight of a
 * powerful being's existence.
 *
 * Mapped from ThreatTier as defined by 04_THREAT_FRAMEWORK.md §7.
 *
 * Presence is NOT: fog, music, dialogue, particles, or any other
 * sensory effect. It is the DATA those systems consume to know
 * what sensory effects to produce.
 */
public enum PresenceLevel {

    /** No presence. The world is unchanged. */
    CALM(0),

    /** Subtle shift. Passive mobs may become alert. */
    UNEASY(1),

    /** Noticeable influence. Passive mobs flee. Ambient sound softens. */
    DANGER(2),

    /** Dominant presence. Environmental transformation. Music shifts. */
    OVERWHELMING(3);

    private final int intensity;

    PresenceLevel(int intensity) {
        this.intensity = intensity;
    }

    public int getIntensity() { return intensity; }

    public boolean isAtLeast(PresenceLevel other) {
        return this.intensity >= other.intensity;
    }

    /**
     * Derive PresenceLevel from ThreatTier.
     * 04_THREAT_FRAMEWORK.md §7.2 — Presence by Tier
     */
    public static PresenceLevel fromThreatTier(ThreatTier tier) {
        return switch (tier) {
            case COMMON, UNCOMMON -> CALM;
            case RARE -> UNEASY;
            case EPIC -> DANGER;
            case LEGENDARY, GODLIKE, TRANSCENDENT -> OVERWHELMING;
        };
    }
}
