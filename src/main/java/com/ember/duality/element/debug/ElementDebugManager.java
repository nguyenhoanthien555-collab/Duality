package com.ember.duality.element.debug;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.ai.ElementAiManager;
import com.ember.duality.element.ai.behavior.ElementBehaviorManager;
import com.ember.duality.element.resistance.ResistanceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative debug manager controlling global debug mode, execution tracing, and overlay snapshot generation.
 */
public final class ElementDebugManager {

    private static boolean debugModeEnabled = false;
    private static final Map<UUID, ElementTraceContext> ACTIVE_TRACES = new ConcurrentHashMap<>();

    private ElementDebugManager() {}

    public static boolean isDebugModeEnabled() {
        return debugModeEnabled;
    }

    public static void setDebugModeEnabled(boolean enabled) {
        debugModeEnabled = enabled;
        MinecraftForge.EVENT_BUS.post(new ElementDebugEvents.ElementDebugToggleEvent(enabled));
    }

    public static void startTracing(@Nonnull UUID entityUuid) {
        if (entityUuid != null) {
            ACTIVE_TRACES.put(entityUuid, new ElementTraceContext(entityUuid));
        }
    }

    public static void stopTracing(@Nonnull UUID entityUuid) {
        if (entityUuid != null) {
            ACTIVE_TRACES.remove(entityUuid);
        }
    }

    public static boolean isTracing(@Nonnull UUID entityUuid) {
        return entityUuid != null && ACTIVE_TRACES.containsKey(entityUuid);
    }

    @Nullable
    public static ElementTraceContext getTraceContext(@Nonnull UUID entityUuid) {
        return entityUuid != null ? ACTIVE_TRACES.get(entityUuid) : null;
    }

    public static void recordTraceStage(@Nonnull UUID entityUuid, @Nonnull String stageName, @Nonnull String details, long durationNanos) {
        ElementTraceContext ctx = getTraceContext(entityUuid);
        if (ctx != null) {
            ctx.recordStage(stageName, details, durationNanos);
        }
    }

    @Nonnull
    public static ElementDebugOverlayData createOverlayData(@Nonnull LivingEntity target) {
        Objects.requireNonNull(target, "Target entity cannot be null in createOverlayData");

        UUID uuid = target.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        Collection<ElementAffliction> afflictions = storage != null ? storage.getAllAfflictions() : Collections.emptyList();

        List<ResourceLocation> pendingReactions = new ArrayList<>();
        if (storage != null && storage.size() >= 2) {
            List<ElementAffliction> list = new ArrayList<>(afflictions);
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    var matches = com.ember.duality.element.reaction.ReactionRegistry.lookup(list.get(i).getElementId(), list.get(j).getElementId());
                    for (var m : matches) {
                        pendingReactions.add(m.getId());
                    }
                }
            }
        }

        com.ember.duality.element.ai.ElementAiMemory memory = ElementAiManager.getMemory(uuid);
        ResourceLocation lastElem = memory != null ? memory.getLastElement() : null;
        com.ember.duality.element.ai.ElementDecision activeDecision = lastElem != null ? com.ember.duality.element.ai.ElementDecision.of(lastElem, 1.0f, "Active AI Choice") : null;

        boolean dirty = ElementStorageManager.getDirtyEntities().contains(uuid);

        return new ElementDebugOverlayData(
                target.getId(),
                afflictions,
                ResistanceManager.getProfile(target),
                pendingReactions,
                0,
                activeDecision,
                target instanceof Mob mob ? ElementBehaviorManager.getProfile(mob) : com.ember.duality.element.ai.behavior.BuiltInBehaviorProfiles.BALANCED,
                dirty
        );
    }
}
