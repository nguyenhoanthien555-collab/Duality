package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active artifact instances and fires lifecycle events.
 */
public final class ArtifactManager {

    private static final Map<UUID, Set<ResourceLocation>> equippedArtifacts = new ConcurrentHashMap<>();

    private ArtifactManager() {}

    public static void onEquip(UUID playerId, ResourceLocation artifactId) {
        equippedArtifacts.computeIfAbsent(playerId, k -> new HashSet<>()).add(artifactId);
    }

    public static void onUnequip(UUID playerId, ResourceLocation artifactId) {
        Set<ResourceLocation> set = equippedArtifacts.get(playerId);
        if (set != null) set.remove(artifactId);
    }

    public static Set<ResourceLocation> getEquipped(UUID playerId) {
        return equippedArtifacts.getOrDefault(playerId, Collections.emptySet());
    }
}
