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

        // The two sounds this class owns: the transition roar and the ultimate's layered boom.
        assertEquals(1, count(source, "SoundEvents.WARDEN_ROAR"),
                "Exactly one transition roar, played once per phase");
        assertEquals(1, count(source, "SoundEvents.WARDEN_SONIC_BOOM"),
                "Exactly one ultimate boom, layered over the client's generic impact cue");

        // Everything the client's marker handler already plays, or vanilla's death path owns, is
        // deliberately absent here - a second owner is a doubled sound, not a louder one.
        assertFalse(source.contains("WARDEN_SONIC_CHARGE"));
        assertFalse(source.contains("WARDEN_ATTACK_IMPACT"));
        assertFalse(source.contains("WARDEN_DEATH"));
        assertFalse(source.contains("WARDEN_HURT"));
        assertFalse(source.contains("WARDEN_AMBIENT"));
        assertFalse(source.contains("WARDEN_AGITATED"));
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

    private static int count(String source, String token) {
        int count = 0;
        for (int index = source.indexOf(token); index >= 0;
                index = source.indexOf(token, index + token.length())) {
            count++;
        }
        return count;
    }
}
