package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Registry for ArtifactProfiles. Follows LinkedHashMap pattern.
 */
public final class ArtifactRegistry {

    private static final Map<ResourceLocation, ArtifactProfile> byId = new LinkedHashMap<>();

    private ArtifactRegistry() {}

    public static void register(ArtifactProfile profile) {
        byId.put(profile.getArtifactId(), profile);
    }

    public static ArtifactProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    public static Collection<ArtifactProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public static int size() { return byId.size(); }
    public static void clear() { byId.clear(); }
}
