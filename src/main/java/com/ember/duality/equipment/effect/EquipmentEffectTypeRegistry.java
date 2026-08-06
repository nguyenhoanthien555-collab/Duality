package com.ember.duality.equipment.effect;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of {@link EquipmentEffectType} implementations, keyed by ResourceLocation.
 *
 * <p>Mirrors the existing ElementRegistry lifecycle: populated during common setup, then frozen.
 * Freezing turns a late registration into a loud failure instead of a behaviour that works in
 * single-player and vanishes on a dedicated server.
 */
public final class EquipmentEffectTypeRegistry {

    private static final Map<ResourceLocation, EquipmentEffectType> TYPES = new LinkedHashMap<>();
    private static volatile boolean frozen = false;

    private EquipmentEffectTypeRegistry() {
    }

    public static void register(@Nonnull EquipmentEffectType type) {
        if (frozen) {
            throw new IllegalStateException("EquipmentEffectTypeRegistry is frozen; cannot register " + type.id());
        }
        EquipmentEffectType previous = TYPES.put(type.id(), type);
        if (previous != null) {
            Duality.LOGGER.warn("EquipmentEffectTypeRegistry: {} was registered twice; the later definition wins", type.id());
        }
    }

    @Nullable
    public static EquipmentEffectType get(@Nonnull ResourceLocation id) {
        return TYPES.get(id);
    }

    @Nonnull
    public static Collection<EquipmentEffectType> all() {
        return Collections.unmodifiableCollection(TYPES.values());
    }

    public static int size() {
        return TYPES.size();
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static void freeze() {
        frozen = true;
        Duality.LOGGER.debug("EquipmentEffectTypeRegistry: frozen with {} effect types", TYPES.size());
    }
}
