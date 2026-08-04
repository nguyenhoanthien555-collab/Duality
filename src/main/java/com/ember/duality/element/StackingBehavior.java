package com.ember.duality.element;

/**
 * Defines how re-applying an element to an entity that already has that element active is resolved.
 */
public enum StackingBehavior {
    /** Resets duration to max duration without modifying stacks or intensity. */
    REFRESH,
    /** Increments stack count (up to maxStacks) and resets duration. */
    STACK,
    /** Increases intensity level (up to maxIntensity) and resets duration. */
    INTENSIFY,
    /** Overwrites existing affliction with the new application parameters. */
    REPLACE,
    /** Ignores new application if element is already active on the target entity. */
    REJECT
}
