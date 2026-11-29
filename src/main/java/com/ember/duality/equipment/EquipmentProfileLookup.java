package com.ember.duality.equipment;

import com.ember.duality.artifact.ArtifactRegistry;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.equipment.effect.EquipmentEffect;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves an equipment id to its profile, regardless of which registry owns it, and caches the
 * resolved effect list.
 *
 * <p>The engine deliberately does not know whether an item is an artifact or a relic — that
 * distinction is content flavour. Adding a third equipment family later means adding one lookup
 * branch here, not touching the engine.
 *
 * <p>Resolution results are cached because {@link EquipmentEffectResolver#resolve} walks the legacy
 * registry, and the poll path must stay allocation-light.
 */
public final class EquipmentProfileLookup {

    private static final Map<ResourceLocation, List<EquipmentEffect>> RESOLVED = new ConcurrentHashMap<>();

    private EquipmentProfileLookup() {
    }

    /** Returns the profile for an id, or null when the item is not equipment the engine manages. */
    @Nullable
    public static EquipmentProfile find(@Nonnull ResourceLocation id) {
        EquipmentProfile artifact = ArtifactRegistry.get(id);
        if (artifact != null) {
            return artifact;
        }
        return RelicRegistry.get(id);
    }

    public static boolean isManaged(@Nonnull ResourceLocation id) {
        return find(id) != null;
    }

    /**
     * Returns the resolved effects for an id, or an empty list when the item is unmanaged.
     * Cached after the first call.
     */
    @Nonnull
    public static List<EquipmentEffect> effectsOf(@Nonnull ResourceLocation id) {
        List<EquipmentEffect> cached = RESOLVED.get(id);
        if (cached != null) {
            return cached;
        }
        EquipmentProfile profile = find(id);
        if (profile == null) {
            return List.of();
        }
        List<EquipmentEffect> resolved = EquipmentEffectResolver.resolve(profile);
        RESOLVED.put(id, resolved);
        return resolved;
    }

    /** Drops the resolution cache. Called when registries are rebuilt. */
    public static void invalidate() {
        RESOLVED.clear();
    }
}
