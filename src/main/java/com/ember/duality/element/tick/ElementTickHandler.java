package com.ember.duality.element.tick;

import com.ember.duality.element.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Server-side tick execution engine for entity elemental storage.
 * Evaluates {@link ElementBehavior} tick callbacks, handles pre/post tick events,
 * decrements durations, processes expirations, and determines state mutations.
 */
public final class ElementTickHandler {

    private ElementTickHandler() {}

    /**
     * Executes the elemental tick cycle for a living entity.
     * Server-side only. Returns true if the entity's elemental state mutated during this tick cycle.
     */
    public static boolean tickEntity(LivingEntity entity, ElementStorage storage, long currentGameTime) {
        if (entity == null || entity.level().isClientSide() || storage == null || storage.isEmpty()) {
            return false;
        }

        boolean stateChanged = false;
        List<AfflictionSnapshot> expiredSnapshots = null;

        for (ElementAffliction affliction : storage.getAllAfflictions()) {
            AfflictionSnapshot snapshotBefore = affliction.createSnapshot();

            // 1. Pre-tick event (Cancelable)
            ElementEvents.ElementTicking preEvent = new ElementEvents.ElementTicking(entity, snapshotBefore);
            if (MinecraftForge.EVENT_BUS.post(preEvent)) {
                continue; // Skip tick for this element if event was cancelled
            }

            // 2. Fetch definition & behavior
            ElementDefinition definition = ElementRegistry.get(affliction.getElementId());
            ElementBehavior behavior = ElementBehaviorRegistry.get(affliction.getElementId());

            int ticksActive = (int) Math.max(0, currentGameTime - affliction.getTimestamp());
            ElementTickContext context = new ElementTickContext(entity, affliction, definition, currentGameTime, ticksActive);

            // 3. Execute per-element behavior tick
            TickResult result = behavior.onTick(context);

            if (result.stateChanged()) {
                stateChanged = true;
            }

            // 4. Default duration decrement
            if (!result.cancelDefaultDurationDecrement()) {
                affliction.tick();
                stateChanged = true;
            }

            // 5. Expiration check
            if (affliction.isExpired() || result.shouldExpire()) {
                if (expiredSnapshots == null) {
                    expiredSnapshots = new ArrayList<>();
                }
                expiredSnapshots.add(affliction.createSnapshot());
                stateChanged = true;
            }

            // 6. Post-tick event
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementTicked(entity, affliction.createSnapshot(), result));
        }

        // 7. Process expired afflictions cleanup
        if (expiredSnapshots != null && !expiredSnapshots.isEmpty()) {
            for (AfflictionSnapshot expired : expiredSnapshots) {
                storage.removeAffliction(expired.elementId());
                ElementBehavior behavior = ElementBehaviorRegistry.get(expired.elementId());
                ElementAffliction liveRef = storage.getAffliction(expired.elementId());
                behavior.onRemoved(entity, liveRef, ElementEvents.RemovalReason.MANUAL);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementExpired(entity, expired));
            }
        }

        return stateChanged;
    }
}
