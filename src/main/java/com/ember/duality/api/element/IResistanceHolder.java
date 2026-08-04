package com.ember.duality.api.element;

import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Public interface for objects or entities possessing elemental resistance profiles.
 */
public interface IResistanceHolder {

    @Nonnull
    ResistanceProfile getResistanceProfile();

    void setResistanceProfile(@Nonnull ResistanceProfile profile);

    float calculateMultiplier(@Nonnull ResourceLocation elementOrReactionId);
}
