package com.ember.duality.artifact.effect;

/**
 * Types of artifact/relic effects the engine can apply as real stat modifiers.
 */
public enum ArtifactEffectType {
    DAMAGE_BONUS,       // +% attack damage (light, dark, or balanced)
    DEFENSE_BONUS,      // + armor points
    EXPERIENCE_BONUS,   // +% XP from kills
    MOVEMENT_SPEED,     // +% movement speed
    MAX_HEALTH,         // + max health points
    KNOCKBACK_RESIST,   // + knockback resistance
    ARMOR_TOUGHNESS     // + armor toughness
}
