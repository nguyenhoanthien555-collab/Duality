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

    /**
     * The intensity a re-application leaves behind, delegated to the affliction that owns the rule.
     *
     * <p>Re-application used to discard the requested intensity outright — {@code REFRESH} moved only
     * the duration, and every one of the nine built-in elements is {@code REFRESH}. So an Element Charm's
     * intensity bonus reached {@link #applyElement} (via {@code ApplyElementEffect}) and died there on
     * every cast but the first, which is the one cast a player is least likely to notice: a Masterwork
     * charm re-hitting a target that already carried its aura landed a Basic charm's aura.
     */
    private static int escalatedIntensity(ElementAffliction existing, int requestedIntensity, ElementDefinition def) {
        return existing.escalatedIntensity(requestedIntensity, def.getMaxIntensity());
    }

    public static boolean applyElement(LivingEntity entity, ResourceLocation elementId, int durationTicks, int intensity, AfflictionSource source) {
        if (entity == null || !entity.isAlive() || entity.level().isClientSide() || elementId == null) return false;
        long appStart = System.nanoTime();
        try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.APPLICATION)) {
        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        // Truly immune targets (e.g. bosses whose resistance profile lists this element under immunities)
        // must not receive dead auras or trigger the two-aura reset on an element they ignore.
        if (com.ember.duality.element.resistance.ResistanceManager.hasImmunity(entity, elementId)) {
            return false;
        }

        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.getOrCreate(uuid);
        ElementAffliction existing = storage.getAffliction(elementId);
        long now = entity.level().getGameTime();
        AfflictionSource finalSource = source == null ? AfflictionSource.unknown() : source;

        int maxCapacity = ElementConfig.maxAfflictionsPerEntity != null ? ElementConfig.maxAfflictionsPerEntity.get() : 9;

        // Read-only capacity & priority check before firing the cancellable event so nothing mutates
        // if either priority rejection or an ElementApplying listener cancels this application.
        ElementAffliction displacementTarget = null;
        if (existing == null && storage.size() >= maxCapacity) {
            ElementAffliction lowestAffliction = null;
            int lowestPriority = Integer.MAX_VALUE;

            for (ElementAffliction a : storage.getAllAfflictions()) {
                ElementDefinition d = ElementRegistry.get(a.getElementId());
                int p = d != null ? d.getPriority() : 0;
                if (p < lowestPriority) {
                    lowestPriority = p;
                    lowestAffliction = a;
                }
            }

            if (def.getPriority() > lowestPriority && lowestAffliction != null) {
                displacementTarget = lowestAffliction;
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
                // The snapshot handed to the cancellable event below is the state a listener gates on,
                // so it has to be the state that will actually land. Each arm here mirrors exactly one
                // arm of the mutation switch further down; if one moves, the other moves with it.
                int proposedIntensity = behavior == StackingBehavior.INTENSIFY
                        ? Math.min(existing.getIntensity() + 1, def.getMaxIntensity())
                        : escalatedIntensity(existing, finalIntensity, def);
                int proposedStacks = behavior == StackingBehavior.STACK
                        ? Math.min(existing.getStackCount() + 1, def.getMaxStacks())
                        : existing.getStackCount();
                proposedAffliction = new ElementAffliction(elementId, Math.max(existing.getMaxDuration(), finalDuration), proposedIntensity, proposedStacks, finalSource, now, existing.getMetadata().copy());
            }
        }

        AfflictionSnapshot proposedSnapshot = proposedAffliction.createSnapshot();

        // Phase 1: Pre-application event (Cancelable) — MUST fire before any existing aura removal
        // or Two-Aura Reset so a cancelled application leaves the entity's state completely untouched.
        ElementEvents.ElementApplying preEvent = new ElementEvents.ElementApplying(entity, proposedSnapshot, finalSource, isReplacement);
        if (MinecraftForge.EVENT_BUS.post(preEvent)) {
            return false; // Event was cancelled by a subscriber (e.g. immunity, resistance, pre-check)
        }

        // Phase 2: Two-Aura Reset & Capacity Displacement (only after application is accepted)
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

        if (existing == null && displacementTarget != null && storage.size() >= maxCapacity) {
            removeElement(entity, displacementTarget.getElementId(), ElementEvents.RemovalReason.REPLACEMENT);
        }

        // Phase 2: Application / Mutation
        if (existing == null) {
            storage.setAfflictionDirect(proposedAffliction);
            ElementStorageManager.markActive(uuid);
            ElementStorageManager.markDirty(uuid);

            com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onApplied(entity, proposedAffliction);
            com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, finalDuration, finalIntensity);

            // Phase 3: Post-application event (Non-cancelable)
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementApplied(entity, proposedAffliction.createSnapshot(), finalSource, false));
            return true;
        }

        // Stacking resolution for existing affliction
        AfflictionSnapshot oldSnapshot = existing.createSnapshot();
        StackingBehavior behavior = def.getStackingBehavior();

        switch (behavior) {
            case REFRESH -> {
                int escalated = escalatedIntensity(existing, finalIntensity, def);
                boolean intensityRose = escalated > existing.getIntensity();
                existing.refresh(finalDuration);
                existing.setIntensity(escalated, def.getMaxIntensity());
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, finalDuration, escalated);
                ElementEvents.RefreshType refreshType = intensityRose
                        ? ElementEvents.RefreshType.INTENSITY
                        : ElementEvents.RefreshType.DURATION;
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), refreshType, finalSource));
            }
            case STACK -> {
                existing.refresh(finalDuration);
                existing.addStacks(1, def.getMaxStacks());
                existing.setIntensity(escalatedIntensity(existing, finalIntensity, def), def.getMaxIntensity());
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, finalDuration, existing.getIntensity());
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.STACK, finalSource));
            }
            case INTENSIFY -> {
                existing.refresh(finalDuration);
                existing.setIntensity(existing.getIntensity() + 1, def.getMaxIntensity());
                existing.setSource(finalSource);
                ElementStorageManager.markDirty(uuid);
                com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, finalDuration, existing.getIntensity());
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.INTENSITY, finalSource));
            }
            case REPLACE -> {
                storage.setAfflictionDirect(proposedAffliction);
                ElementStorageManager.markDirty(uuid);
                com.ember.duality.element.tick.ElementBehaviorRegistry.get(elementId).onApplied(entity, proposedAffliction);
                com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, finalDuration, finalIntensity);
                MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementApplied(entity, proposedAffliction.createSnapshot(), finalSource, true));
            }
            default -> {}
        }

        long appDur = System.nanoTime() - appStart;
        com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(uuid, "Application", "Applied " + elementId, appDur);
        return true;
        }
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
        com.ember.duality.registry.ModMobEffects.removeMobEffect(entity, elementId);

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
        com.ember.duality.registry.ModMobEffects.clearMobEffects(entity);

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
        com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, newDuration, existing.getIntensity());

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
            com.ember.duality.registry.ModMobEffects.removeMobEffect(entity, elementId);
            MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementExpired(entity, oldSnapshot));
        } else {
            com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, existing.getRemainingDuration(), existing.getIntensity());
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
        com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, existing.getRemainingDuration(), newIntensity);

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
        com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, elementId, existing.getRemainingDuration(), existing.getIntensity());

        MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(entity, oldSnapshot, existing.createSnapshot(), ElementEvents.RefreshType.STACK, existing.getSource()));
        return true;
    }
}
