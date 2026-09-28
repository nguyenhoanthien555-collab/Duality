package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Per-entity elemental storage container.
 * Stores active {@link ElementAffliction} instances keyed by elemental ResourceLocation ID.
 */
public final class ElementStorage {

    private final Map<ResourceLocation, ElementAffliction> afflictions = new LinkedHashMap<>();
    private final List<ResourceLocation> expiredBuffer = new ArrayList<>(); // Reusable buffer for zero-allocation ticking

    public ElementStorage() {}

    @Nullable
    public ElementAffliction getAffliction(ResourceLocation elementId) {
        return afflictions.get(elementId);
    }

    /**
     * Returns a snapshot list of active afflictions.
     * Snapshot prevents ConcurrentModificationException during iteration if elemental state mutates.
     * The returned list is a fresh ArrayList - it IS the snapshot, callers iterate it directly.
     */
    public List<ElementAffliction> getAllAfflictions() {
        return new ArrayList<>(afflictions.values());
    }

    public boolean hasAffliction(ResourceLocation elementId) {
        return elementId != null && afflictions.containsKey(elementId);
    }

    public void setAfflictionDirect(ElementAffliction affliction) {
        if (affliction != null) {
            afflictions.put(affliction.getElementId(), affliction);
        }
    }

    public boolean removeAffliction(ResourceLocation elementId) {
        return afflictions.remove(elementId) != null;
    }

    public void clear() {
        afflictions.clear();
    }

    public boolean isEmpty() {
        return afflictions.isEmpty();
    }

    public int size() {
        return afflictions.size();
    }

    /**
     * Retrieves all active afflictions whose ElementDefinition carries the specified tag.
     */
    public List<AfflictionSnapshot> getElementsByTag(ResourceLocation tag) {
        if (tag == null || afflictions.isEmpty()) return Collections.emptyList();
        List<AfflictionSnapshot> result = new ArrayList<>();
        for (ElementAffliction affliction : new ArrayList<>(afflictions.values())) {
            ElementDefinition def = ElementRegistry.get(affliction.getElementId());
            if (def != null && def.hasTag(tag)) {
                result.add(affliction.createSnapshot());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Checks if any active affliction's ElementDefinition carries the specified tag.
     */
    public boolean hasAnyElementWithTag(ResourceLocation tag) {
        if (tag == null || afflictions.isEmpty()) return false;
        for (ElementAffliction affliction : new ArrayList<>(afflictions.values())) {
            ElementDefinition def = ElementRegistry.get(affliction.getElementId());
            if (def != null && def.hasTag(tag)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Modifies the remaining duration of an active affliction by adding/subtracting deltaTicks.
     */
    public boolean modifyDuration(ResourceLocation elementId, int deltaTicks) {
        ElementAffliction affliction = afflictions.get(elementId);
        if (affliction == null) return false;
        affliction.modifyDuration(deltaTicks);
        return true;
    }

    private final List<AfflictionSnapshot> expiredSnapshotBuffer = new ArrayList<>();

    /**
     * Ticks all active afflictions in this storage.
     * Captures snapshots of expired afflictions before removal so ElementExpired events can be posted.
     * Returns an unmodifiable list of expired AfflictionSnapshots.
     */
    public List<AfflictionSnapshot> tick() {
        if (afflictions.isEmpty()) return Collections.emptyList();

        expiredSnapshotBuffer.clear();
        Iterator<Map.Entry<ResourceLocation, ElementAffliction>> it = afflictions.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ResourceLocation, ElementAffliction> entry = it.next();
            ElementAffliction affliction = entry.getValue();
            if (affliction.tick()) {
                expiredSnapshotBuffer.add(affliction.createSnapshot());
                it.remove();
            }
        }

        return expiredSnapshotBuffer.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(expiredSnapshotBuffer);
    }
}
