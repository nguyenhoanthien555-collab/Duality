package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Legacy stub retained only for binary compatibility. Superseded by
 * {@link com.ember.duality.equipment.EquipmentEffectEngine} and {@code CuriosPoller}.
 */
@Deprecated(forRemoval = true)
public final class ArtifactManager {

    private ArtifactManager() {}

    public static void onEquip(UUID playerId, ResourceLocation artifactId) {
        // No-op: EquipmentEffectEngine is authoritative.
    }

    public static void onUnequip(UUID playerId, ResourceLocation artifactId) {
        // No-op: EquipmentEffectEngine is authoritative.
    }

    public static Set<ResourceLocation> getEquipped(UUID playerId) {
        return Collections.emptySet();
    }
}
