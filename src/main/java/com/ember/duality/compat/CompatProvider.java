package com.ember.duality.compat;

import net.minecraftforge.fml.ModList;

import javax.annotation.Nonnull;

/**
 * Contract for optional third-party mod compatibility modules.
 */
public interface CompatProvider {

    @Nonnull
    String getModId();

    default boolean isLoaded() {
        return ModList.get().isLoaded(getModId());
    }

    void init();
}
