package com.ember.duality.worldevent;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * World Event Registry — stores both static WorldEventProfile definitions
 * loaded from content/data, and dynamic DualityWorldEvent runtime instances.
 */
public final class WorldEventRegistry {

    private static final Map<ResourceLocation, WorldEventProfile> PROFILES = new ConcurrentHashMap<>();
    private static final Map<String, DualityWorldEvent> RUNTIME_EVENTS = new ConcurrentHashMap<>();

    static {
        // Register Default Living World Events (Priority 1)
        registerEvent(new BloodMoonEvent());
        registerEvent(new EclipseEvent());
        registerEvent(new HolyRainEvent());
        registerEvent(new CorruptionStormEvent());
    }

    private WorldEventRegistry() {}

    // ===== WorldEventProfile Management =====

    public static void register(WorldEventProfile profile) {
        PROFILES.put(profile.getEventId(), profile);
    }

    public static void clear() {
        PROFILES.clear();
        RUNTIME_EVENTS.clear();
    }

    public static WorldEventProfile get(ResourceLocation id) {
        return PROFILES.get(id);
    }

    public static WorldEventProfile getByEventType(String eventType) {
        for (WorldEventProfile p : PROFILES.values()) {
            if (p.getEventType().equalsIgnoreCase(eventType)) {
                return p;
            }
        }
        return null;
    }

    public static Collection<WorldEventProfile> getAll() {
        return Collections.unmodifiableCollection(PROFILES.values());
    }

    // ===== DualityWorldEvent Framework (Sprint 3 Task 4) =====

    public static void registerEvent(DualityWorldEvent event) {
        RUNTIME_EVENTS.put(event.getEventId(), event);
    }

    public static boolean triggerEvent(String eventId, ServerLevel level) {
        DualityWorldEvent event = RUNTIME_EVENTS.get(eventId);
        if (event != null && !event.isActive()) {
            event.start(level);
            return true;
        }
        return false;
    }

    public static void tickActiveEvents(ServerLevel level) {
        for (DualityWorldEvent event : RUNTIME_EVENTS.values()) {
            if (event.isActive()) {
                event.tick(level);
            }
        }
    }

    public static DualityWorldEvent getRuntimeEvent(String eventId) {
        return RUNTIME_EVENTS.get(eventId);
    }
}
