package com.ember.duality.element.network;

import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe client-side cache storing entity elemental snapshots and resistance profiles
 * received over the network for visual rendering and HUD UI displays.
 */
public final class ClientElementCache {

    private static final Map<Integer, List<AfflictionSnapshot>> ELEMENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, ResistanceProfile> RESISTANCE_CACHE = new ConcurrentHashMap<>();

    private ClientElementCache() {}

    public static void updateSnapshot(int entityId, List<AfflictionSnapshot> snapshots) {
        if (snapshots == null || snapshots.isEmpty()) {
            ELEMENT_CACHE.remove(entityId);
        } else {
            ELEMENT_CACHE.put(entityId, Collections.unmodifiableList(snapshots));
        }
    }

    public static void updateResistance(int entityId, ResistanceProfile profile) {
        if (profile == null) {
            RESISTANCE_CACHE.remove(entityId);
        } else {
            RESISTANCE_CACHE.put(entityId, profile);
        }
    }

    public static void onReactionVisual(int entityId, ResourceLocation reactionId, ResourceLocation primary, ResourceLocation secondary) {
        // Trigger visual particles / audio cues on client side if needed
    }

    public static List<AfflictionSnapshot> getAfflictions(int entityId) {
        return ELEMENT_CACHE.getOrDefault(entityId, Collections.emptyList());
    }

    public static ResistanceProfile getResistance(int entityId) {
        return RESISTANCE_CACHE.getOrDefault(entityId, ResistanceProfile.DEFAULT);
    }

    public static void clear(int entityId) {
        ELEMENT_CACHE.remove(entityId);
        RESISTANCE_CACHE.remove(entityId);
    }

    public static void clearAll() {
        ELEMENT_CACHE.clear();
        RESISTANCE_CACHE.clear();
    }
}
