package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class WardenDragonDevelopmentSafetyTest {
    private static final Path PREVIEW = Path.of("src/main/java/com/ember/duality/wardendragon/WardenDragonAnimationPreview.java");
    private static final Path COMMANDS = Path.of("src/main/java/com/ember/duality/wardendragon/WardenDragonDevelopmentCommands.java");

    @Test
    void developmentPathContainsNoGameplayMutationCalls() throws IOException {
        String source = Files.readString(PREVIEW) + Files.readString(COMMANDS);
        for (String forbidden : new String[] {"startAttack(", "getCombat(",
                "WardenDragonImpact", "WardenDragonCombat", ".hurt(",
                "setDeltaMovement(", "setTarget("}) {
            assertFalse(source.contains(forbidden), forbidden);
        }
        assertTrue(source.contains("EntityArgument.entity()"));
        assertTrue(source.contains("EntityArgument.getEntity"));
    }

    @Test
    void entityStillBuildsOneMainController() throws IOException {
        String source = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java"));
        assertTrue(source.contains("new AnimationController<>(this, CONTROLLER_MAIN"));
        assertTrue(source.contains("WardenDragonAnimationPreview.clip(clip.name())"));
        assertTrue(source.indexOf("WardenDragonAnimationPreview.clip(clip.name())")
                < source.indexOf("this.entityData.set(DEVELOPMENT_ANIMATION_LOOP",
                        source.indexOf("public void playDevelopmentAnimation")));
        assertFalse(source.contains("CONTROLLER_PREVIEW"));
    }
}
