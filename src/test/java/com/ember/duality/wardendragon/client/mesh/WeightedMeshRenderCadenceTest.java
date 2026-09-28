package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WeightedMeshRenderCadenceTest {

    @Test
    void closeRangeKeepsFullRateSkinning() {
        assertEquals(1, WeightedMeshEntityRenderer.skinInterval(0.0));
        assertEquals(1, WeightedMeshEntityRenderer.skinInterval(24.0 * 24.0));
    }

    @Test
    void distanceLowersSkinRateWithinABoundedInterval() {
        assertEquals(2, WeightedMeshEntityRenderer.skinInterval(24.0 * 24.0 + 1.0));
        assertEquals(2, WeightedMeshEntityRenderer.skinInterval(48.0 * 48.0));
        assertEquals(3, WeightedMeshEntityRenderer.skinInterval(48.0 * 48.0 + 1.0));
        assertEquals(3, WeightedMeshEntityRenderer.skinInterval(80.0 * 80.0));
        assertEquals(4, WeightedMeshEntityRenderer.skinInterval(80.0 * 80.0 + 1.0));
        assertEquals(4, WeightedMeshEntityRenderer.skinInterval(Double.MAX_VALUE));
    }
}
