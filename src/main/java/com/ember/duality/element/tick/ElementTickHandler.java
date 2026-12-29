package com.ember.duality.element.tick;

import com.ember.duality.element.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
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

        // Create a stable snapshot of active afflictions BEFORE iterating.
        // During behavior.onTick() or Forge event posting (pre/post tick), damage callbacks,
        // or elemental reaction triggers, elements may be applied to or removed from storage.
        // Iterating over a snapshot prevents ConcurrentModificationException while maintaining
        // deterministic tick ordering. getAllAfflictions() returns a fresh ArrayList snapshot,
        // so it IS the snapshot - wrapping it again would just allocate a second copy of the
        // list per afflicted entity per tick.
        List<ElementAffliction> afflictionsSnapshot = storage.getAllAfflictions();

        for (ElementAffliction affliction : afflictionsSnapshot) {
            // Check if this affliction was removed from storage during a prior element's tick in this cycle
            if (!storage.hasAffliction(affliction.getElementId())) {
                continue;
            }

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

            // 4. Default duration decrement — do NOT mark entity dirty on every single tick just
            // because remaining duration counted down by 1; sync on state changes, expirations, and a
            // gentle 20-tick heartbeat to keep client duration bars drift-free without packet spam.
            if (!result.cancelDefaultDurationDecrement()) {
                affliction.tick();
                if (ticksActive > 0 && ticksActive % 20 == 0) {
                    stateChanged = true;
                }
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
                // Keep the live instance long enough for lifecycle cleanup. Several behaviours
                // own transient attribute modifiers and need the original affliction context.
                ElementAffliction expiredAffliction = storage.getAffliction(expired.elementId());
                storage.removeAffliction(expired.elementId());
                ElementBehavior behavior = ElementBehaviorRegistry.get(expired.elementId());
                behavior.onRemoved(entity, expiredAffliction, ElementEvents.RemovalReason.EXPIRED);
                com.ember.duality.registry.ModMobEffects.removeMobEffect(entity, expired.elementId());
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementExpired(entity, expired));
            }
        }

        return stateChanged;
    }
}
