package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Registry for RelicProfiles.
 */
public final class RelicRegistry {

    private static final Map<ResourceLocation, RelicProfile> byId = new LinkedHashMap<>();

    private RelicRegistry() {}

    public static void register(RelicProfile profile) {
        byId.put(profile.getRelicId(), profile);
    }

    public static RelicProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    public static Collection<RelicProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public static int size() { return byId.size(); }
    public static void clear() { byId.clear(); }
}
