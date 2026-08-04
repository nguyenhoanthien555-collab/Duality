package com.ember.duality.element.resistance;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable representation of an elemental pair (primary, secondary).
 * Used for fine-grained reaction blacklisting and pairing checks.
 */
public record ElementPair(
        @Nonnull ResourceLocation primary,
        @Nonnull ResourceLocation secondary
) {
    public ElementPair {
        Objects.requireNonNull(primary, "Primary element cannot be null in ElementPair");
        Objects.requireNonNull(secondary, "Secondary element cannot be null in ElementPair");
    }

    /**
     * Checks if this element pair matches the given elements.
     *
     * @param a                 the first element ID
     * @param b                 the second element ID
     * @param allowReverseOrder if true, (a, b) matches both (primary, secondary) and (secondary, primary)
     * @return true if the pair matches
     */
    public boolean matches(ResourceLocation a, ResourceLocation b, boolean allowReverseOrder) {
        if (a == null || b == null) return false;
        if (primary.equals(a) && secondary.equals(b)) return true;
        return allowReverseOrder && primary.equals(b) && secondary.equals(a);
    }
}
