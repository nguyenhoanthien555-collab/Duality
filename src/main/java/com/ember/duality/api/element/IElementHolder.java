package com.ember.duality.api.element;

import com.ember.duality.element.ElementAffliction;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Collection;

/**
 * Public interface for objects or entities capable of storing and managing elemental afflictions.
 */
public interface IElementHolder {

    @Nonnull
    Collection<ElementAffliction> getAfflictions();

    boolean hasElement(@Nonnull ResourceLocation elementId);

    boolean applyElement(@Nonnull ResourceLocation elementId, int duration, int intensity, int stacks);

    boolean removeElement(@Nonnull ResourceLocation elementId);

    void clearElements();
}
