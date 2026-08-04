package com.ember.duality.api.element.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Fired via the public API after an element is removed from a target entity.
 */
public class ElementRemovedApiEvent extends Event {

    private final LivingEntity target;
    private final ResourceLocation elementId;

    public ElementRemovedApiEvent(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        this.target = target;
        this.elementId = elementId;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public ResourceLocation getElementId() {
        return elementId;
    }
}
