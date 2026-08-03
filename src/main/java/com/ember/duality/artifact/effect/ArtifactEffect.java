package com.ember.duality.artifact.effect;

/**
 * Typed runtime effect definition.
 * Maps the string-based effect metadata from ArtifactProfile into executable data.
 */
public record ArtifactEffect(ArtifactEffectType type, double value, String element) {}
