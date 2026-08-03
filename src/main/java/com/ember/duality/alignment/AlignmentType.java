package com.ember.duality.alignment;

/**
 * Player alignment path determined by equipped item scores.
 */
public enum AlignmentType {
    LIGHT,
    DARK,
    BALANCED;

    public static AlignmentType fromScores(int light, int dark) {
        int diff = Math.abs(light - dark);
        if (diff <= 15) return BALANCED;
        return light > dark ? LIGHT : DARK;
    }
}
