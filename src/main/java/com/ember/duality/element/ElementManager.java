package com.ember.duality.element;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server authority class managing all elemental state mutations.
 * Validates requests, resolves stacking rules, posts cancellable ElementApplying events,
 * and publishes non-cancellable ElementApplied/ElementRefreshed/ElementRemoved events.
 */
public final class ElementManager {

    private ElementManager() {}

    public static boolean applyElement(LivingEntity entity, ResourceLocation elementId, int durationTicks, int intensity, AfflictionSource source) {
        if (entity == null || !entity.isAlive() || entity.level().isClientSide() || elementId == null) return false;
        long appStart = System.nanoTime();
        try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.APPLICATION)) {
        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.getOrCreate(uuid);
        ElementAffliction existing = storage.getAffliction(elementId);
        long now = entity.level().getGameTime();
        AfflictionSource finalSource = source == null ? AfflictionSource.unknown() : source;

        // Two-Aura Limit & Third Element Reset Rule:
        // An entity may have at most TWO active elemental auras participating in elemental reactions.
        // If a THIRD elemental aura is introduced:
        // 1. Remove Aura A
        // 2. Remove Aura B
        // 3. Remove their associated reaction states
        // 4. Apply Aura C
        // Wind is the ONLY exception (acts as catalyst and does not occupy a normal aura slot).
        if (existing == null && !ElementIds.WIND.equals(elementId)) {
            List<ElementAffliction> nonWindAuras = storage.getAllAfflictions().stream()
                    .filter(a -> !ElementIds.WIND.equals(a.getElementId()))
                    .toList();

            if (nonWindAuras.size() >= 2) {
                for (ElementAffliction a : nonWindAuras) {
                    removeElement(entity, a.getElementId(), ElementEvents.RemovalReason.REPLACEMENT);
                }
                com.ember.duality.element.reaction.ReactionStateManager.onAurasReset(entity);
            }
        }

        int maxCapacity = ElementConfig.maxAfflictionsPerEntity != null ? ElementConfig.maxAfflictionsPerEntity.get() : 9;

        // Capacity & Priority Displacement Check when adding a new element type
        if (existing == null && storage.size() >= maxCapacity) {
            ElementAffliction lowestAffliction = null;
            ElementDefinition lowestDef = null;
            int lowestPriority = Integer.MAX_VALUE;

            for (ElementAffliction a : storage.getAllAfflictions()) {
                ElementDefinition d = ElementRegistry.get(a.getElementId());
                int p = d != null ? d.getPriority() : 0;
                if (p < lowestPriority) {
                    lowestPriority = p;
                    lowestAffliction = a;
                    lowestDef = d;
                }
            }

            if (def.getPriority() > lowestPriority && lowestAffliction != null) {
                // Displace lowest priority element
                removeElement(entity, lowestAffliction.getElementId(), ElementEvents.RemovalReason.REPLACEMENT);
            } else {
                return false; // Rejected due to capacity and insufficient priority
            }
        }

        int finalDuration = durationTicks > 0 ? durationTicks : def.getDefaultDuration();
        int finalIntensity = Math.min(Math.max(1, intensity), def.getMaxIntensity());

        boolean isReplacement = false;
        ElementAffliction proposedAffliction;

        if (existing == null) {
            proposedAffliction = new ElementAffliction(elementId, finalDuration, finalIntensity, 1, finalSource, now, new CompoundTag());
        } else {
            StackingBehavior behavior = def.getStackingBehavior();
            if (behavior == StackingBehavior.REJECT) {
                return false;
            }
            if (behavior == StackingBehavior.REPLACE) {
                isReplacement = true;
                proposedAffliction = new ElementAffliction(elementId, finalDuration, finalIntensity, 1, finalSource, now, existing.getMetadata().copy());
            } else {
                proposedAffliction = new ElementAffliction(elementId, Math.max(existing.getMaxDuration(), finalDuration), finalIntensity, existing.getStackCount(), finalSource, now, existing.getMetadata().copy());
            }
        }

        AfflictionSnapshot proposedSnapshot = proposedAffliction.createSnapshot();

        // Phase 1: Pre-application event (Cancelable)
        ElementEvents.ElementApplying preEvent = new ElementEvents.ElementApplying(entity, proposedSnapshot, finalSource, isReplacement);
        if (MinecraftForge.EVENT_BUS.post(preEvent)) {
            return false; // Event was cancelled by a subscriber (e.g. immunity, resistance, pre-check)
        }

        // Phase 2: Application / Mutation
        if (existing == null) {
            storage.setAfflictionDirect(proposedAffliction);
            ElementStorageManager.markActive(uuid);
            ElementStorageManager.markDirty(uuid);

            com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onApplied(entity, proposedAffliction);

            // Phase 3: Post-application event (Non-cancelable)
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementApplied(entity, proposedAffliction.createSnapshot(), finalSource, false));
            return true;
        }

        // Stacking resolution for existing affliction
        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        StackingBehavior behavior = def.getStackingBehavior();

        switch (behavior) {
            case REFRESH -> {
                existing.refresh(finalDuration);
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.DURATION, finalSource));
            }
            case STACK -> {
                existing.refresh(finalDuration);
                existing.addStacks(1, def.getMaxStacks());
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.STACK, finalSource));
            }
            case INTENSIFY -> {
                existing.refresh(finalDuration);
                existing.setIntensity(existing.getIntensity() + 1, def.getMaxIntensity());
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.INTENSITY, finalSource));
            }
            case REPLACE -> {
                storage.setAfflictionDirect(proposedAffliction);
                ElementStorageManager.markDirty(uuid);
                com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onApplied(entity, proposedAffliction);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementApplied(entity, proposedAffliction.createSnapshot(), finalSource, true));
            }
            default -> {}
        }

        long appDur = System.nanoTime() - appStart;
        com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(uuid, "Application", "Applied " + elementId, appDur);
        return true;
        }
    }

    public static void registerCapability() {
        // Capability is registered in ElementalMonsterCapability
    }

    public static boolean removeElement(LivingEntity entity, ResourceLocation elementId, ElementEvents.RemovalReason reason) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return false;
        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null) return false;

        ElementAffliction affliction = storage.getAffliction(elementId);
        if (affliction == null) return false;

        AfflictionSnapshot snapshot = affliction.createSnapshot();
        storage.removeAffliction(elementId);
        ElementStorageManager.markDirty(uuid);

        com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onRemoved(entity, affliction, reason);

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRemoved(entity, snapshot, reason));
        return true;
    }

    public static void clearElements(LivingEntity entity, ElementEvents.ClearReason reason) {
        if (entity == null || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null || storage.isEmpty()) return;

        List<AfflictionSnapshot> cleared = new ArrayList<>();
        for (ElementAffliction a : storage.getAllAfflictions()) {
            cleared.add(a.createSnapshot());
            com.ember.duality.element.tick.ElementBehaviorRegistry.get(a.getElementId()).onRemoved(entity, a, ElementEvents.RemovalReason.CLEARED);
        }

        storage.clear();
        ElementStorageManager.markDirty(uuid);

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementsCleared(entity, cleared, reason));
    }

    public static boolean refreshElement(LivingEntity entity, ResourceLocation elementId, int newDuration) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return false;
        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null) return false;

        ElementAffliction existing = storage.getAffliction(elementId);
        if (existing == null) return false;

        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        existing.refresh(newDuration);
        ElementStorageManager.markDirty(uuid);

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.DURATION, existing.getSource()));
        return true;
    }

    public static boolean modifyDuration(LivingEntity entity, ResourceLocation elementId, int deltaTicks) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return false;
        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null) return false;

        ElementAffliction existing = storage.getAffliction(elementId);
        if (existing == null) return false;

        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        existing.modifyDuration(deltaTicks);
        ElementStorageManager.markDirty(uuid);

        if (existing.isExpired()) {
            storage.removeAffliction(elementId);
            com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onRemoved(entity, existing, ElementEvents.RemovalReason.EXPIRED);
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementExpired(entity, oldSnapshot));
        } else {
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.DURATION, existing.getSource()));
        }
        return true;
    }

    public static boolean setIntensity(LivingEntity entity, ResourceLocation elementId, int newIntensity) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return false;
        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null) return false;

        ElementAffliction existing = storage.getAffliction(elementId);
        if (existing == null) return false;

        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        existing.setIntensity(newIntensity, def.getMaxIntensity());
        ElementStorageManager.markDirty(uuid);

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.INTENSITY, existing.getSource()));
        return true;
    }

    public static boolean addStacks(LivingEntity entity, ResourceLocation elementId, int stacksToAdd) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return false;
        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null) return false;

        ElementAffliction existing = storage.getAffliction(elementId);
        if (existing == null) return false;

        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        existing.addStacks(stacksToAdd, def.getMaxStacks());
        ElementStorageManager.markDirty(uuid);

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.STACK, existing.getSource()));
        return true;
    }
}
