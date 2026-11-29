package com.ember.duality.api.element;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Read-only integration boundary for inspecting Duality elemental states.
 * This API deliberately exposes no mutation methods.
 */
public final class ElementStateApi {

    private ElementStateApi() {}

    @Nullable
    public static ElementStateSnapshot getState(LivingEntity target, ResourceLocation elementId) {
        AfflictionSnapshot snapshot = ElementAPI.getElement(target, elementId);
        return snapshot == null ? null : ElementStateSnapshot.from(snapshot);
    }

    public static List<ElementStateSnapshot> getStates(LivingEntity target) {
        return ElementAPI.getElements(target).stream()
                .map(ElementStateSnapshot::from)
                .toList();
    }
}
