package com.ember.duality.element.skill.cast;

/**
 * State machine enum representing the active casting lifecycle stage of an entity casting an elemental skill.
 */
public enum CastState {
    IDLE,
    PREPARING,
    CASTING,
    CHANNELING,
    RECOVERING,
    INTERRUPTED
}
