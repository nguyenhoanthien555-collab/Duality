package com.ember.duality.registry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

import javax.annotation.Nonnull;

/**
 * Custom MobEffect representing an active Duality elemental state within Minecraft's vanilla status effect system.
 * This allows elemental states (Fire, Wet, Nature, Ice, etc.) with their intensities (levels) and remaining durations
 * to be natively recognized and displayed in the vanilla potion HUD and inventory screen.
 */
public class ElementalMobEffect extends MobEffect {

    private final ResourceLocation elementId;

    public ElementalMobEffect(@Nonnull ResourceLocation elementId, @Nonnull MobEffectCategory category, int color) {
        super(category, color);
        this.elementId = elementId;
    }

    @Nonnull
    public ResourceLocation getElementId() {
        return elementId;
    }
}
