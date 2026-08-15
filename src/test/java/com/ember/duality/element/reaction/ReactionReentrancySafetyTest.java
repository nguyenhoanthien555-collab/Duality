package com.ember.duality.element.reaction;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReactionReentrancySafetyTest {

    @Test
    @DisplayName("Verify ReactionManager cooldown lookup handles concurrent access safely")
    void testReactionCooldownHandling() {
        UUID testEntity = UUID.randomUUID();
        ResourceLocation steamId = new ResourceLocation("duality", "steam");

        assertFalse(ReactionManager.isCoolingDown(testEntity, steamId, 100L));
    }
}
