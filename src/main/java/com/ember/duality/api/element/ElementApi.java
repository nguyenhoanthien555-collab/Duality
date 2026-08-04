package com.ember.duality.api.element;

import com.ember.duality.api.element.event.ElementAppliedApiEvent;
import com.ember.duality.api.element.event.ElementRemovedApiEvent;
import com.ember.duality.element.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.Collections;

/**
 * Public static facade API for applying, querying, and removing elemental afflictions on entities.
 */
public final class ElementApi {

    private ElementApi() {}

    public static boolean applyElement(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId, int duration, int intensity, int stacks) {
        if (target == null || elementId == null || target.level().isClientSide()) {
            return false;
        }

        ElementAppliedApiEvent apiEvent = new ElementAppliedApiEvent(target, elementId, duration, intensity, stacks);
        if (MinecraftForge.EVENT_BUS.post(apiEvent)) {
            return false; // Event cancelled
        }

        return ElementManager.applyElement(
                target,
                elementId,
                duration,
                intensity,
                AfflictionSource.ability(null, elementId)
        );
    }

    public static boolean removeElement(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null || target.level().isClientSide()) {
            return false;
        }

        boolean removed = ElementManager.removeElement(target, elementId, ElementEvents.RemovalReason.MANUAL);
        if (removed) {
            MinecraftForge.EVENT_BUS.post(new ElementRemovedApiEvent(target, elementId));
        }
        return removed;
    }

    public static void clearElements(@Nonnull LivingEntity target) {
        if (target == null || target.level().isClientSide()) return;
        ElementManager.clearElements(target, ElementEvents.ClearReason.MANUAL);
    }

    public static boolean hasElement(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null) return false;
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        return storage != null && storage.hasAffliction(elementId);
    }

    @Nonnull
    public static Collection<ElementAffliction> getElements(@Nonnull LivingEntity target) {
        if (target == null) return Collections.emptyList();
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        return storage != null ? storage.getAllAfflictions() : Collections.emptyList();
    }
}
