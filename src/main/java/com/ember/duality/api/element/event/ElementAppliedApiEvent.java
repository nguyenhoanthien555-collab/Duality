package com.ember.duality.api.element.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Fired via the public API when an element application is requested on a target entity.
 * This event is {@link Cancelable}.
 */
@Cancelable
public class ElementAppliedApiEvent extends Event {

    private final LivingEntity target;
    private final ResourceLocation elementId;
    private final int duration;
    private final int intensity;
    private final int stacks;

    public ElementAppliedApiEvent(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId, int duration, int intensity, int stacks) {
        this.target = target;
        this.elementId = elementId;
        this.duration = duration;
        this.intensity = intensity;
        this.stacks = stacks;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public ResourceLocation getElementId() {
        return elementId;
    }

    public int getDuration() {
        return duration;
    }

    public int getIntensity() {
        return intensity;
    }

    public int getStacks() {
        return stacks;
    }
}
