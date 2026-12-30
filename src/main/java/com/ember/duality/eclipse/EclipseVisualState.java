package com.ember.duality.eclipse;

/**
 * Visual presentation state for the Eclipse Blade 3D model, aura sheath, and burst VFX.
 *
 * <p>Kept free of Minecraft/Forge client classes so packet serialization and unit tests can load it
 * headlessly in any JVM.
 */
public enum EclipseVisualState {
    /** Radiant golden solar palette (Holy active state or Ascendant branch). */
    SOLAR,
    /** Abyssal obsidian-violet lunar palette (Unholy active state or Descendant branch). */
    LUNAR,
    /** Iconic dual-tone gold + violet eclipsed steel palette (neutral / Equilibrium Collapse). */
    BALANCED;

    public static EclipseVisualState fromOrdinal(int ordinal) {
        EclipseVisualState[] values = values();
        return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : BALANCED;
    }

    public static EclipseVisualState fromBurstProfile(boolean equilibrium, float holyRatio) {
        if (equilibrium) return BALANCED;
        if (holyRatio >= 0.6f) return SOLAR;
        if (holyRatio <= 0.4f) return LUNAR;
        return BALANCED;
    }
}
