package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class WardenDragonDeathTimingTest {

    @Test
    void deathRemovalUsesTheAuthoredHeavyHitLength() throws IOException {
        WardenDragonTimings.Clip death = WardenDragonTimings.of("WD_HIT_HEAVY");
        assertEquals(32, death.lengthTicks());

        String source = Files.readString(Path.of("src", "main", "java", "com",
                "ember", "duality", "wardendragon", "WardenDragonEntity.java"));
        assertTrue(source.contains("private static final String CLIP_DEATH = \"WD_HIT_HEAVY\";"));
        assertTrue(source.contains("protected void tickDeath()"));
        assertTrue(source.contains("WardenDragonTimings.of(CLIP_DEATH).lengthTicks()"));
        assertTrue(source.contains("this.deathTime >= deathClipTicks"));
        assertTrue(source.contains("this.remove(Entity.RemovalReason.KILLED)"));
    }
}
