package com.ember.duality.trident;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The nine Aspects of the Primordial Trident.
 *
 * <p>Registration order is the display order, and Water comes first because it is the reference
 * implementation: the shared item registration, state sync, GeckoLib model and strike entity were
 * proven there before Fire, Lightning, Ice, Earth, Darkness, Light, Nature and Wind became the
 * second through ninth gameplay-bearing Aspects.
 *
 * <p>All nine entries now carry real gameplay. There is no unimplemented Aspect left to defer;
 * every gameplay entry point can rely on {@code behavior()} never returning {@code null} for a
 * registered Aspect.
 */
public final class TridentAspectRegistry {

    private static final Map<ResourceLocation, TridentAspect> BY_ID = new LinkedHashMap<>();

    public static final TridentAspect WATER = register(
            "water", ElementIds.WATER, 0x3FD8FF, true);
    public static final TridentAspect FIRE = register(
            "fire", ElementIds.FIRE, 0xFF6A2A, true);
    public static final TridentAspect EARTH = register(
            "earth", ElementIds.EARTH, 0xA0784A, true);
    public static final TridentAspect LIGHTNING = register(
            "lightning", ElementIds.LIGHTNING, 0xF3E14A, true);
    public static final TridentAspect ICE = register(
            "ice", ElementIds.ICE, 0xA8E6FF, true);
    public static final TridentAspect NATURE = register(
            "nature", ElementIds.NATURE, 0x5ACB54, true);
    public static final TridentAspect LIGHT = register(
            "light", ElementIds.LIGHT, 0xFFF2B0, true);
    public static final TridentAspect DARKNESS = register(
            "darkness", ElementIds.DARKNESS, 0x6A4A9C, true);
    public static final TridentAspect WIND = register(
            "wind", ElementIds.WIND, 0xB8E8E0, true);

    private TridentAspectRegistry() {}

    private static TridentAspect register(String name, ResourceLocation elementId, int accentColor,
                                          boolean implemented) {
        ResourceLocation id = new ResourceLocation(com.ember.duality.Duality.MOD_ID, name);
        TridentAspect aspect = new TridentAspect(
                id, elementId, accentColor,
                "item.duality." + name + "_trident", implemented);
        BY_ID.put(id, aspect);
        return aspect;
    }

    /** The Aspect with this registry id, or {@code null}. Accepts either the aspect id or the item id. */
    @Nullable
    public static TridentAspect get(ResourceLocation idOrItemId) {
        // Null reaches here through the strike entity's synched aspect id: readAdditionalSaveData
        // takes the saved string as-is, and ResourceLocation.tryParse returns null for a malformed
        // one. The VFX and behavior layers already tolerate an unknown Aspect; the lookup must too,
        // or a corrupted entity tag crash-loops the entity's tick instead of falling back.
        if (idOrItemId == null) {
            return null;
        }
        TridentAspect direct = BY_ID.get(idOrItemId);
        if (direct != null) return direct;
        String path = idOrItemId.getPath();
        if (path.endsWith("_trident")) {
            return BY_ID.get(new ResourceLocation(idOrItemId.getNamespace(),
                    path.substring(0, path.length() - "_trident".length())));
        }
        return null;
    }

    /** All nine Aspects, registration order. */
    public static Collection<TridentAspect> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    /** How many Aspects carry gameplay in this build. */
    public static long implementedCount() {
        return BY_ID.values().stream().filter(TridentAspect::implemented).count();
    }
}
