package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * The performance and audio contract of the fight's server-side presentation, pinned because it is
 * exactly the part a live game cannot prove: that every bound is a named constant, that nothing runs
 * per tick, and that no sound is played twice by two owners.
 *
 * <p>The bounds are read directly (same package) and the structural claims are read from source,
 * which is the honest seam here: the class is a sequence of event handlers, and "there is no tick
 * loop" is a property of its shape, not of any one call.
 */
class WardenDragonPresentationContractTest {
    private static final Path SOURCE = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonPresentation.java");

    @Test
    void everyParticleBoundIsANamedConstantUnderThirtyTwo() {
        assertEquals(24, WardenDragonPresentation.RING_POINTS);
        assertEquals(6, WardenDragonPresentation.FAN_POINTS);
        assertEquals(24, WardenDragonPresentation.BURST_COUNT);
        assertEquals(12, WardenDragonPresentation.PULSE_COUNT);
        assertTrue(WardenDragonPresentation.RING_POINTS <= 32);
        assertTrue(WardenDragonPresentation.BURST_COUNT <= 32);
        assertTrue(WardenDragonPresentation.PULSE_COUNT <= 32,
                "A pulse repeats, so it is the one bound that must stay small");
        assertEquals(5.0F, WardenDragonPresentation.SOUND_VOLUME,
                "Broadcasts match the volume the client's own marker cues use");
    }

    @Test
    void nothingRunsPerTickAndNothingScansTheLevel() throws IOException {
        String source = Files.readString(SOURCE);
        assertFalse(source.contains("while ("), "No open-ended loop belongs in an event handler");
        assertFalse(source.contains("void tick("), "Nothing here owns a tick loop");
        assertFalse(source.contains("getEntitiesOfClass"), "No entity scan, ever");
        assertFalse(source.contains("Packet"), "No networking of its own; sendParticles and playSound are it");
        assertFalse(source.contains("WardenDragonCombat"), "No combat state and no combat authority");
        assertFalse(source.contains("startAttack"), "No gameplay side effects");
    }

    @Test
    void theSoundsSplitWithTheClientAndNeverRepeat() throws IOException {
        String source = Files.readString(SOURCE);

        // Server-owned custom ModSounds.WD_* cues; zero legacy vanilla duplicates and zero POOF/CLOUD spam.
        assertTrue(source.contains("ModSounds.WD_ROAR_PHASE.get()"));
        assertTrue(source.contains("ModSounds.WD_WORLD_BREAK_CHARGE.get()"));
        assertTrue(source.contains("ModSounds.WD_WORLD_BREAK_IMPACT.get()"));
        assertTrue(source.contains("ModSounds.WD_SONIC_CHARGE.get()"));
        assertTrue(source.contains("ModSounds.WD_SONIC_BLAST.get()"));
        assertTrue(source.contains("ModSounds.WD_BREATH.get()"));
        assertTrue(source.contains("ModSounds.WD_CLAW_SWIPE.get()"));
        assertTrue(source.contains("ModSounds.WD_HEAVY_SLAM.get()"));

        assertFalse(source.contains("ParticleTypes.CLOUD"), "cheap cloud spam replaced by coded geometry");
        assertFalse(source.contains("ParticleTypes.POOF"), "cheap poof spam replaced by coded geometry");
        assertFalse(source.contains("dragon.getYRot()"), "single yaw authority requires dragon.yBodyRot");
        assertTrue(source.contains("dragon.yBodyRot"));

        // Entity-owned sounds stay absent from presentation to avoid double playback.
        assertFalse(source.contains("WD_DEATH"));
        assertFalse(source.contains("WD_HURT"));
        assertFalse(source.contains("WD_STEP_HEAVY"));
    }

    @Test
    void markersDrawOnlyTheMomentsThatNeedDrawing() throws IOException {
        String source = Files.readString(SOURCE);
        assertTrue(source.contains("case TELEGRAPH -> telegraph("));
        assertTrue(source.contains("case IMPACT -> impact("));
        assertTrue(source.contains("case SECONDARY_IMPACT -> impact("));
        assertTrue(source.contains("default -> { }"),
                "CHARGE, RECOVERY and END are state boundaries, not beats");
        assertTrue(source.contains("WardenDragonAttack.WORLD_BREAK"),
                "The ultimate is the one attack with its own presentation identity");
        assertTrue(source.contains("WardenDragonImpact.volumeOrigin(dragon, attack)"),
                "The warning is drawn at the exact origin the damage will be measured on");
    }
}
