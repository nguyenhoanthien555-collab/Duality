package com.ember.duality.element.client;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.network.DeltaElementPacket;
import com.ember.duality.element.persistence.ElementPersistence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Read-only client-side cache mapping entity UUID to active {@link ElementStorage}.
 * Updated exclusively via network packets from the server authority.
 */
public final class ClientElementCache {

    private ClientElementCache() {}

    private static AfflictionSnapshot toElementSnapshot(com.ember.duality.element.network.AfflictionSnapshot netSnap) {
        if (netSnap == null) return null;
        return new AfflictionSnapshot(
                netSnap.elementId(),
                netSnap.duration(),
                netSnap.duration(),
                netSnap.intensity(),
                netSnap.stacks(),
                com.ember.duality.element.AfflictionSource.unknown(),
                netSnap.applyTime(),
                new CompoundTag()
        );
    }

    public static void handleFullSync(UUID entityUuid, CompoundTag data) {
        if (entityUuid == null) return;
        ElementStorage storage = ElementPersistence.load(data);
        List<com.ember.duality.element.network.AfflictionSnapshot> list = new ArrayList<>();
        for (ElementAffliction a : storage.getAllAfflictions()) {
            list.add(new com.ember.duality.element.network.AfflictionSnapshot(
                    a.getElementId(),
                    a.getRemainingDuration(),
                    a.getStackCount(),
                    a.getIntensity(),
                    a.getTimestamp()
            ));
        }
        com.ember.duality.element.network.ClientElementCache.updateSnapshot(entityUuid, 0, list, 0L);
    }

    public static void handleDelta(UUID entityUuid, ResourceLocation elementId, DeltaElementPacket.Action action, CompoundTag data) {
        if (entityUuid == null || elementId == null) return;

        List<com.ember.duality.element.network.AfflictionSnapshot> existing =
                new ArrayList<>(com.ember.duality.element.network.ClientElementCache.getAfflictions(entityUuid));

        switch (action) {
            case APPLIED, REFRESHED -> {
                if (data != null && !data.isEmpty()) {
                    try {
                        ElementAffliction affliction = ElementAffliction.load(data);
                        existing.removeIf(s -> s.elementId().equals(elementId));
                        existing.add(new com.ember.duality.element.network.AfflictionSnapshot(
                                affliction.getElementId(),
                                affliction.getRemainingDuration(),
                                affliction.getStackCount(),
                                affliction.getIntensity(),
                                affliction.getTimestamp()
                        ));
                    } catch (Exception ignored) {}
                }
            }
            case REMOVED, EXPIRED -> existing.removeIf(s -> s.elementId().equals(elementId));
            case CLEARED -> existing.clear();
        }

        com.ember.duality.element.network.ClientElementCache.updateSnapshot(entityUuid, 0, existing, 0L);
    }

    @Nullable
    public static AfflictionSnapshot getElement(UUID entityUuid, ResourceLocation elementId) {
        if (entityUuid == null || elementId == null) return null;
        com.ember.duality.element.network.AfflictionSnapshot snap =
                com.ember.duality.element.network.ClientElementCache.getElement(entityUuid, elementId);
        return snap != null ? toElementSnapshot(snap) : null;
    }

    public static List<AfflictionSnapshot> getElements(UUID entityUuid) {
        if (entityUuid == null) return Collections.emptyList();
        return com.ember.duality.element.network.ClientElementCache.getAfflictions(entityUuid).stream()
                .map(ClientElementCache::toElementSnapshot)
                .toList();
    }

    public static boolean hasElement(UUID entityUuid, ResourceLocation elementId) {
        if (entityUuid == null || elementId == null) return false;
        return com.ember.duality.element.network.ClientElementCache.hasElement(entityUuid, elementId);
    }

    public static void clearAll() {
        com.ember.duality.element.network.ClientElementCache.clearAll();
    }
}
