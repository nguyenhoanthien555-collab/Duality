package com.ember.duality.api.element.event;

import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Fired via the public API when an entity's resistance profile is updated or set.
 */
public class ResistanceChangedApiEvent extends Event {

    private final LivingEntity target;
    private final ResistanceProfile previousProfile;
    private final ResistanceProfile newProfile;

    public ResistanceChangedApiEvent(@Nonnull LivingEntity target, @Nonnull ResistanceProfile previousProfile, @Nonnull ResistanceProfile newProfile) {
        this.target = target;
        this.previousProfile = previousProfile;
        this.newProfile = newProfile;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public ResistanceProfile getPreviousProfile() {
        return previousProfile;
    }

    public ResistanceProfile getNewProfile() {
        return newProfile;
    }
}
