package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonEntity.AttackClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WardenDragonPoseClockTest {
    @Test
    void theBlendIsOverBeforeContactEvenForTheDive() {
        long start = 3_400_000_000L;
        for (var attack : WardenDragonAttack.values()) {
            var clip = attack.clip();
            long clock = AttackClock.pack(attack, start);
            assertEquals(attack.ordinal() + 1, AttackClock.id(clock));
            double prev = 0;
            for (int i = 0; i <= 4 * (clip.lengthTicks() - 2); i++) {
                double local = i / 4.0;
                double tick = local + 2;
                double pose = AttackClock.pose(local, tick, start + (long) tick, clock);
                assertTrue(pose >= prev, attack.name());
                if (tick >= 6) assertEquals(tick, pose, 1e-6, attack.name());
                prev = pose;
            }
            if (clip.hasImpact()) {
                assertTrue(clip.impact() >= 6);
                assertEquals(clip.impact(), AttackClock.pose(4, 4, start + clip.impact(), clock));
            }
        }
    }
}
