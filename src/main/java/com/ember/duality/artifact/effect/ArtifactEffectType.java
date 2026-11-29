package com.ember.duality.artifact.effect;

/**
 * Types of artifact/relic effects the engine can apply as real stat modifiers.
 */
public enum ArtifactEffectType {
    DAMAGE_BONUS,       // +% damage for the declared element (light, dark, or balanced)
    DEFENSE_BONUS,      // +% incoming damage reduction
    EXPERIENCE_BONUS,   // +% XP from kills
    MOVEMENT_SPEED,     // +% movement speed
    MAX_HEALTH,         // + max health points
    KNOCKBACK_RESIST,   // + knockback resistance
    ARMOR_TOUGHNESS     // + armor toughness
}
