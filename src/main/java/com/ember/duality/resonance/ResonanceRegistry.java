package com.ember.duality.resonance;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Stores all ResonanceProfiles.
 */
public final class ResonanceRegistry {

    private static final Map<ResourceLocation, ResonanceProfile> byId = new LinkedHashMap<>();

    private ResonanceRegistry() {}

    public static void register(ResonanceProfile profile) {
        byId.put(profile.getResonanceId(), profile);
    }

    public static ResonanceProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    public static Collection<ResonanceProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public static int size() { return byId.size(); }
    public static void clear() { byId.clear(); }

}
