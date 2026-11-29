package com.ember.duality.trident;

import net.minecraft.resources.ResourceLocation;

/**
 * One of the nine elemental Aspects of the Primordial Trident: immutable identity data and nothing else.
 *
 * <p>An Aspect answers "which element is this trident?" and "what does it look like?". It deliberately
 * carries no behaviour of its own — the gameplay for the implemented Aspects lives in
 * {@link TridentAspectBehavior}, reached through {@link #behavior()}, and unimplemented Aspects return
 * {@code null} there so every gameplay entry point can fail safely by declining to act rather than by
 * crashing.
 *
 * <p>This split is what keeps the architecture honest. Nine items, nine Aspects, but ONE item class,
 * ONE strike entity, ONE model and ONE animation set; per-Aspect gameplay stays in small behaviour
 * objects rather than duplicating the weapon platform.
 *
 * @see TridentAspectRegistry for the nine shipped entries
 */
public record TridentAspect(
        ResourceLocation id,
        ResourceLocation elementId,
        int accentColor,
        String displayKey,
        boolean implemented
) {

    /**
     * The behaviour object for this Aspect, or {@code null} when the Aspect is architecture-only.
     *
     * <p>Callers must treat {@code null} as "the trident is inert beyond vanilla melee" — never as an
     * error. Future Aspects are registered so their items, IDs, textures and lang keys already exist;
     * they become truthful gameplay only when a concrete behaviour is bound here.
     */
    public TridentAspectBehavior behavior() {
        if (TridentAspectRegistry.WATER.id().equals(this.id)) {
            return WaterTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.FIRE.id().equals(this.id)) {
            return FireTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.LIGHTNING.id().equals(this.id)) {
            return LightningTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.ICE.id().equals(this.id)) {
            return IceTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.EARTH.id().equals(this.id)) {
            return EarthTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.DARKNESS.id().equals(this.id)) {
            return DarknessTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.LIGHT.id().equals(this.id)) {
            return LightTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.NATURE.id().equals(this.id)) {
            return NatureTridentAspectBehavior.INSTANCE;
        }
        if (TridentAspectRegistry.WIND.id().equals(this.id)) {
            return WindTridentAspectBehavior.INSTANCE;
        }
        return null;
    }

    /** The item registry name for this Aspect, e.g. {@code duality:water_trident}. */
    public ResourceLocation itemId() {
        return new ResourceLocation(id.getNamespace(), id.getPath() + "_trident");
    }
}
