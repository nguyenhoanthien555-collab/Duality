package com.ember.duality.artifact;

/**
 * How an artifact was acquired — affects its design philosophy.
 * CRAFTED: powerful but with drawbacks (positive + negative effects).
 * DUNGEON: strong stats + unique curse.
 * BOSS: pure power, no drawbacks (relic tier).
 */
public enum ArtifactOrigin {
    CRAFTED,
    DUNGEON,
    BOSS
}
