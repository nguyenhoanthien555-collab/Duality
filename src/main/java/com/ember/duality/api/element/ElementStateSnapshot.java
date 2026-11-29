package com.ember.duality.api.element;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable, read-only elemental state intended for optional integrations such as Jade add-ons.
 */
public record ElementStateSnapshot(
        ResourceLocation elementId,
        int intensity,
        int remainingDurationTicks,
        int stackCount,
        AfflictionSource source
) {
    public static ElementStateSnapshot from(AfflictionSnapshot snapshot) {
        return new ElementStateSnapshot(
                snapshot.elementId(),
                snapshot.intensity(),
                snapshot.remainingDuration(),
                snapshot.stackCount(),
                snapshot.source()
        );
    }
}
