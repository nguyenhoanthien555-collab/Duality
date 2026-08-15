package com.ember.duality.client.combatfeel;

import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;

/**
 * Disabled camera impulse renderer.
 * <p>
 * CombatFeel camera shake and directional impulses are completely removed per design specification.
 */
public final class CameraImpulseRenderer {

    private CameraImpulseRenderer() {}

    /** No-op camera impulse trigger. */
    public static void impulse(CombatFeelProfile profile, CombatFeelContext context) {
        // Disabled completely: zero camera angle manipulation.
    }
}
