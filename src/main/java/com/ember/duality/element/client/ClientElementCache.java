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

    private static final Map<UUID, ElementStorage> CACHE = new ConcurrentHashMap<>();

    private ClientElementCache() {}

    public static void handleFullSync(UUID entityUuid, CompoundTag data) {
        if (entityUuid == null) return;
        ElementStorage storage = ElementPersistence.load(data);
        if (storage.isEmpty()) {
            CACHE.remove(entityUuid);
        } else {
            CACHE.put(entityUuid, storage);
        }
    }

    public static void handleDelta(UUID entityUuid, ResourceLocation elementId, DeltaElementPacket.Action action, CompoundTag data) {
        if (entityUuid == null || elementId == null) return;

        ElementStorage storage = CACHE.computeIfAbsent(entityUuid, k -> new ElementStorage());

        switch (action) {
            case APPLIED, REFRESHED -> {
                if (data != null && !data.isEmpty()) {
                    try {
                        ElementAffliction affliction = ElementAffliction.load(data);
                        storage.setAfflictionDirect(affliction);
                    } catch (Exception ignored) {}
                }
            }
            case REMOVED, EXPIRED -> storage.removeAffliction(elementId);
            case CLEARED -> {
                storage.clear();
                CACHE.remove(entityUuid);
            }
        }

        if (storage.isEmpty()) {
            CACHE.remove(entityUuid);
        }
    }

    @Nullable
    public static AfflictionSnapshot getElement(UUID entityUuid, ResourceLocation elementId) {
        if (entityUuid == null || elementId == null) return null;
        ElementStorage storage = CACHE.get(entityUuid);
        if (storage == null) return null;
        ElementAffliction affliction = storage.getAffliction(elementId);
        return affliction != null ? affliction.createSnapshot() : null;
    }

    public static List<AfflictionSnapshot> getElements(UUID entityUuid) {
        if (entityUuid == null) return Collections.emptyList();
        ElementStorage storage = CACHE.get(entityUuid);
        if (storage == null || storage.isEmpty()) return Collections.emptyList();

        List<AfflictionSnapshot> list = new ArrayList<>();
        for (ElementAffliction a : storage.getAllAfflictions()) {
            list.add(a.createSnapshot());
        }
        return Collections.unmodifiableList(list);
    }

    public static boolean hasElement(UUID entityUuid, ResourceLocation elementId) {
        if (entityUuid == null || elementId == null) return false;
        ElementStorage storage = CACHE.get(entityUuid);
        return storage != null && storage.hasAffliction(elementId);
    }

    public static void clearAll() {
        CACHE.clear();
    }
}
