package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class WardenDragonAnimationPreviewTest {
    @Test
    void mirrorsTheExactAuthoredRegistry() {
        Set<String> expected = WardenDragonTimings.all().stream()
                .map(WardenDragonTimings.Clip::name)
                .collect(Collectors.toSet());
        Set<String> actual = WardenDragonAnimationPreview.clips().stream()
                .map(WardenDragonAnimationPreview.Clip::name)
                .collect(Collectors.toSet());

        assertEquals(43, actual.size());
        assertEquals(expected, actual);
        assertEquals(8, WardenDragonAnimationPreview.loops().size());
        assertEquals(35, WardenDragonAnimationPreview.clips().stream()
                .filter(clip -> !clip.loop()).count());
    }

    @Test
    void keepsLoopStateAndOneShotTriggerContractsDisjoint() {
        Set<String> triggers = WardenDragonAnimationPreview.clips().stream()
                .filter(clip -> !clip.loop())
                .map(WardenDragonAnimationPreview.Clip::triggerKey)
                .collect(Collectors.toSet());
        assertEquals(35, triggers.size());
        for (WardenDragonAnimationPreview.Clip clip
                : WardenDragonAnimationPreview.clips()) {
            assertNotNull(clip.animation());
            if (clip.loop()) {
                assertTrue(clip.loopState() > 0);
                assertNull(clip.triggerKey());
                assertEquals(clip,
                        WardenDragonAnimationPreview.loop(clip.loopState()));
            } else {
                assertEquals(0, clip.loopState());
                assertTrue(clip.triggerKey().startsWith("dev_preview_wd_"));
            }
        }
        assertNull(WardenDragonAnimationPreview.loop(0));
    }

    @Test
    void includesEveryRequiredCoverageClip() {
        for (String name : Set.of("WD_IDLE", "WD_WALK", "WD_HEAVY_WALK",
                "WD_RUN", "WD_CHARGE_START", "WD_CHARGE_IMPACT",
                "WD_SONIC_ROAR", "WD_CLAW_L", "WD_CLAW_R", "WD_BITE",
                "WD_TAIL_SWEEP_L", "WD_TAIL_SWEEP_R", "WD_GROUND_POUND",
                "WD_CRYSTAL_ERUPTION", "WD_PRIMORDIAL_CHARGE_START",
                "WD_PRIMORDIAL_CHARGE_END", "WD_PRIMORDIAL_ROAR")) {
            assertNotNull(WardenDragonAnimationPreview.clip(name), name);
        }
    }

    @Test
    void gateRequiresTheExactTrueValue() {
        assertTrue(WardenDragonAnimationPreview.enabled("true"));
        assertFalse(WardenDragonAnimationPreview.enabled(null));
        assertFalse(WardenDragonAnimationPreview.enabled("false"));
        assertFalse(WardenDragonAnimationPreview.enabled("TRUE"));
        assertThrows(IllegalArgumentException.class,
                () -> WardenDragonAnimationPreview.requireClip("WD_MISSING"));
    }
}
