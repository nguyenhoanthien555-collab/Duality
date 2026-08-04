package com.ember.duality.element;

/**
 * Categorizes the origin of an elemental application.
 * Enables granular attribution for damage, boss AI adaptation, events, and telemetry.
 */
public enum SourceType {
    WEAPON,
    ABILITY,
    PASSIVE,
    ENVIRONMENT,
    BOSS_MECHANIC,
    WORLD_EVENT,
    ITEM_EFFECT,
    REACTION,
    UNKNOWN
}
