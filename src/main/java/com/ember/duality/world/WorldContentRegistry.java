package com.ember.duality.world;

import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Registry for WorldContentProfiles. Supports lookup by ID, type, and origin mod.
 */
public final class WorldContentRegistry {

    private static final Map<ResourceLocation, WorldContentProfile> byId = new LinkedHashMap<>();

    private WorldContentRegistry() {}

    public static void register(WorldContentProfile profile) {
        byId.put(profile.getContentId(), profile);
    }

    public static WorldContentProfile get(ResourceLocation id) { return byId.get(id); }

    public static boolean exists(ResourceLocation id) { return byId.containsKey(id); }

    public static Collection<WorldContentProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public static List<WorldContentProfile> getByType(WorldContentType type) {
        return byId.values().stream().filter(p -> p.getType() == type).collect(Collectors.toList());
    }

    public static List<WorldContentProfile> getByMod(String modId) {
        return byId.values().stream().filter(p -> p.getOriginMod().equals(modId)).collect(Collectors.toList());
    }

    public static int size() { return byId.size(); }
    public static void clear() { byId.clear(); }
}
