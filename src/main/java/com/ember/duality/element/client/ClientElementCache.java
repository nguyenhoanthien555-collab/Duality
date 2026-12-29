package com.ember.duality.element.client;

import com.ember.duality.element.AfflictionSnapshot;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Converting facade over {@link com.ember.duality.element.network.ClientElementCache}, which is the one
 * client-side store of elemental state. This class holds no map of its own: every read and write below
 * delegates, translating cleanly between the network {@code AfflictionSnapshot} and the common
 * {@link AfflictionSnapshot} exposed by {@link com.ember.duality.element.ElementAPI} while preserving
 * {@code maxDuration}, {@code source}, and {@code metadata}.
 */
public final class ClientElementCache {

    private ClientElementCache() {}

    private static AfflictionSnapshot toElementSnapshot(com.ember.duality.element.network.AfflictionSnapshot netSnap) {
        if (netSnap == null) return null;
        return new AfflictionSnapshot(
                netSnap.elementId(),
                netSnap.maxDuration(),
                netSnap.duration(),
                netSnap.intensity(),
                netSnap.stacks(),
                netSnap.source(),
                netSnap.applyTime(),
                netSnap.metadata()
        );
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
