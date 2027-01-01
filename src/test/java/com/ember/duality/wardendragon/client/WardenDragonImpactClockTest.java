package com.ember.duality.wardendragon.client;

import com.ember.duality.wardendragon.WardenDragonAttack;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.client.WardenDragonVfxRenderer.ImpactClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WardenDragonImpactClockTest {
    @Test
    void syncedAgeSurvivesLongRunningWorldsAndSignedIntegerWrap() {
        long start = Integer.MAX_VALUE - 1L;
        assertEquals(4.25F, ImpactClock.age(start + 4, (int) start, 0.25F));
        assertEquals(0.0F, ImpactClock.age(start - 1, (int) start, 0.5F));
    }

    @Test
    void eachDamageWindowClosesAtRecoveryAndFlashesOnEveryPulse() {
        for (var attack : WardenDragonAttack.values()) {
            var clip = attack.clip();
            int primary = ImpactClock.lifetime(WardenDragonEntity.VFX_ATTACK_IMPACT, attack);
            int secondary = ImpactClock.lifetime(WardenDragonEntity.VFX_ATTACK_SECONDARY, attack);
            assertEquals(clip.hasImpact() ? clip.recovery() - clip.impact() : 0, primary, attack.name());
            assertEquals(clip.hasSecondaryImpact() ? clip.recovery() - clip.secondaryImpact() : 0,
                    secondary, attack.name());
            int interval = attack.sustainIntervalTicks();
            if (interval > 0) {
                for (int i = 0; i < primary; i += interval) {
                    assertEquals(0.0F, ImpactClock.pulseAge(attack, i));
                    assertEquals(0.5F, ImpactClock.pulseAge(attack, i + 0.5F));
                }
            }
        }
    }
}
