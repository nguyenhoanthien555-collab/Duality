package com.ember.duality.element;

import com.ember.duality.element.client.ClientElementCache;
import com.ember.duality.element.util.ElementComparators;
import com.ember.duality.element.util.ElementFilters;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;

/**
 * Public static API facade for the Duality Elemental System.
 * <p>
 * External systems (skills, items, combat, spells) MUST call methods in this facade
 * to query or mutate entity elemental states. All state changes are server-authoritative
 * and synced automatically to tracking clients.
 */
public final class ElementAPI {

    private ElementAPI() {}

    // ─── CORE MUTATION METHODS ───

    /**
     * Applies one {@link ElementApplication}, the generic request shape every producer of elemental state
     * speaks in — spells, environmental exposure, monster abilities, potions, other mods.
     *
     * <p>This is the entry point to prefer over the positional {@link #addElement} overloads below. Both
     * land in the same {@link ElementManager} call, so there is exactly one pipeline either way; the
     * difference is that a five-argument call site cannot say which {@code int} is the duration and which
     * is the intensity, and has silently transposed them before.
     *
     * @return true when the element landed, false when it was rejected — an unregistered element, a
     *         cancelling listener, a {@code REJECT} stacking rule, or insufficient priority at capacity
     */
    public static boolean apply(ElementApplication application) {
        if (application == null || !application.isResolvable()) {
            return false;
        }
        return ElementManager.applyElement(
                application.target(),
                application.element(),
                application.durationTicks(),
                application.intensity(),
                application.source());
    }

    /**
     * Applies the target element of every request in a batch, returning how many landed.
     *
     * <p>Each is applied independently: one rejection does not abandon the rest, because a batch is a
     * list of unrelated conditions (a mob standing in lava in the rain) rather than a transaction.
     */
    public static int applyAll(Collection<ElementApplication> applications) {
        if (applications == null || applications.isEmpty()) {
            return 0;
        }
        int applied = 0;
        for (ElementApplication application : applications) {
            if (apply(application)) {
                applied++;
            }
        }
        return applied;
    }

    /**
     * Applies an elemental affliction to the target living entity.
     * Server-side only.
     */
    public static boolean addElement(LivingEntity entity, ResourceLocation elementId, int durationTicks, int intensity, AfflictionSource source) {
        return ElementManager.applyElement(entity, elementId, durationTicks, intensity, source);
    }

    /**
     * Applies an elemental affliction to the target living entity with {@link SourceType#UNKNOWN}.
     */
    public static boolean addElement(LivingEntity entity, ResourceLocation elementId, int durationTicks, int intensity) {
        return ElementManager.applyElement(entity, elementId, durationTicks, intensity, AfflictionSource.unknown());
    }

    /**
     * Manually removes an elemental affliction from the target living entity.
     */
    public static boolean removeElement(LivingEntity entity, ResourceLocation elementId) {
        return ElementManager.removeElement(entity, elementId, ElementEvents.RemovalReason.MANUAL);
    }

    /**
     * Clears all elemental afflictions from the target living entity.
     */
    public static void clearElements(LivingEntity entity) {
        ElementManager.clearElements(entity, ElementEvents.ClearReason.MANUAL);
    }

    /**
     * Refreshes the duration of an active elemental affliction on the target entity.
     */
    public static boolean refreshElement(LivingEntity entity, ResourceLocation elementId, int newDuration) {
        return ElementManager.refreshElement(entity, elementId, newDuration);
    }

    /**
     * Modifies the remaining duration of an active affliction by adding deltaTicks (can be positive or negative).
     */
    public static boolean modifyDuration(LivingEntity entity, ResourceLocation elementId, int deltaTicks) {
        return ElementManager.modifyDuration(entity, elementId, deltaTicks);
    }

    /**
     * Sets the intensity level of an active elemental affliction.
     */
    public static boolean setIntensity(LivingEntity entity, ResourceLocation elementId, int newIntensity) {
        return ElementManager.setIntensity(entity, elementId, newIntensity);
    }

    /**
     * Adds stack count to an active elemental affliction up to its definition's maxStacks limit.
     */
    public static boolean addStacks(LivingEntity entity, ResourceLocation elementId, int stacksToAdd) {
        return ElementManager.addStacks(entity, elementId, stacksToAdd);
    }

    // ─── BULK MUTATION METHODS ───

    /**
     * Removes multiple elemental afflictions in bulk from an entity.
     * Returns the total number of afflictions successfully removed.
     */
    public static int removeAll(LivingEntity entity, Collection<ResourceLocation> elementIds, ElementEvents.RemovalReason reason) {
        if (entity == null || elementIds == null || elementIds.isEmpty()) return 0;
        int removedCount = 0;
        for (ResourceLocation id : elementIds) {
            if (ElementManager.removeElement(entity, id, reason)) {
                removedCount++;
            }
        }
        return removedCount;
    }

    /**
     * Removes all elemental afflictions matching a specific tag from an entity.
     * Returns the total number of afflictions removed.
     */
    public static int removeByTag(LivingEntity entity, ResourceLocation tag, ElementEvents.RemovalReason reason) {
        if (entity == null || tag == null) return 0;
        List<AfflictionSnapshot> matching = getByTag(entity, tag);
        if (matching.isEmpty()) return 0;

        int removedCount = 0;
        for (AfflictionSnapshot snapshot : matching) {
            if (ElementManager.removeElement(entity, snapshot.elementId(), reason)) {
                removedCount++;
            }
        }
        return removedCount;
    }

    /**
     * Modifies the remaining duration of ALL active afflictions on an entity by durationDelta ticks.
     * Returns the count of affected afflictions.
     */
    public static int modifyAllDuration(LivingEntity entity, int durationDelta) {
        if (entity == null || durationDelta == 0) return 0;
        List<AfflictionSnapshot> active = getElements(entity);
        int affected = 0;
        for (AfflictionSnapshot snapshot : active) {
            if (ElementManager.modifyDuration(entity, snapshot.elementId(), durationDelta)) {
                affected++;
            }
        }
        return affected;
    }

    /**
     * Increases the intensity of ALL active afflictions on an entity by intensityDelta.
     */
    public static int increaseAllIntensity(LivingEntity entity, int intensityDelta) {
        if (entity == null || intensityDelta <= 0) return 0;
        List<AfflictionSnapshot> active = getElements(entity);
        int affected = 0;
        for (AfflictionSnapshot snapshot : active) {
            if (ElementManager.setIntensity(entity, snapshot.elementId(), snapshot.intensity() + intensityDelta)) {
                affected++;
            }
        }
        return affected;
    }

    /**
     * Decreases the stack count of ALL active afflictions on an entity by stackDelta.
     * Afflictions whose stacks reach 0 are removed.
     */
    public static int decreaseAllStacks(LivingEntity entity, int stackDelta) {
        if (entity == null || stackDelta <= 0 || entity.level().isClientSide()) return 0;
        List<AfflictionSnapshot> active = getElements(entity);
        int affected = 0;
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        for (AfflictionSnapshot snapshot : active) {
            int newStacks = snapshot.stackCount() - stackDelta;
            if (newStacks <= 0) {
                if (ElementManager.removeElement(entity, snapshot.elementId(), ElementEvents.RemovalReason.MANUAL)) {
                    affected++;
                }
            } else if (storage != null) {
                ElementAffliction liveRef = storage.getAffliction(snapshot.elementId());
                if (liveRef != null) {
                    AfflictionSnapshot oldSnapshot = liveRef.createSnapshot();
                    liveRef.setStackCount(newStacks);
                    ElementStorageManager.markDirty(entity.getUUID());
                    com.ember.duality.registry.ModMobEffects.syncMobEffect(entity, snapshot.elementId(),
                            liveRef.getRemainingDuration(), liveRef.getIntensity());
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ElementEvents.ElementRefreshed(
                            entity, oldSnapshot, liveRef.createSnapshot(),
                            ElementEvents.RefreshType.STACK, liveRef.getSource()));
                    affected++;
                }
            }
        }
        return affected;
    }

    // ─── QUERY METHODS (SERVER) ───

    /**
     * Checks if the target entity currently has an active affliction of the specified element.
     */
    public static boolean hasElement(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return false;
        if (entity.level() != null && entity.level().isClientSide()) {
            return ClientElementCache.hasElement(entity.getUUID(), elementId);
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        return storage != null && storage.hasAffliction(elementId);
    }

    /**
     * Checks if the entity has ANY active elemental affliction.
     */
    public static boolean hasAnyElement(LivingEntity entity) {
        if (entity == null) return false;
        if (entity.level() != null && entity.level().isClientSide()) {
            return !ClientElementCache.getElements(entity.getUUID()).isEmpty();
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        return storage != null && !storage.isEmpty();
    }

    /**
     * Checks if the entity has ANY of the specified elemental IDs active.
     */
    public static boolean hasAny(LivingEntity entity, ResourceLocation... elementIds) {
        if (entity == null || elementIds == null || elementIds.length == 0) return false;
        for (ResourceLocation id : elementIds) {
            if (hasElement(entity, id)) return true;
        }
        return false;
    }

    /**
     * Checks if the entity has ALL of the specified elemental IDs active simultaneously.
     */
    public static boolean hasAll(LivingEntity entity, ResourceLocation... elementIds) {
        if (entity == null || elementIds == null || elementIds.length == 0) return false;
        for (ResourceLocation id : elementIds) {
            if (!hasElement(entity, id)) return false;
        }
        return true;
    }

    /**
     * Returns an immutable snapshot of an active elemental affliction, or null if not present.
     */
    @Nullable
    public static AfflictionSnapshot getElement(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return null;
        if (entity.level() != null && entity.level().isClientSide()) {
            return ClientElementCache.getElement(entity.getUUID(), elementId);
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        if (storage == null) return null;
        ElementAffliction affliction = storage.getAffliction(elementId);
        return affliction != null ? affliction.createSnapshot() : null;
    }

    /**
     * Returns an unmodifiable list of snapshots for all active afflictions on an entity.
     */
    @Nonnull
    public static List<AfflictionSnapshot> getElements(LivingEntity entity) {
        if (entity == null) return Collections.emptyList();
        if (entity.level() != null && entity.level().isClientSide()) {
            return ClientElementCache.getElements(entity.getUUID());
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        if (storage == null || storage.isEmpty()) return Collections.emptyList();

        List<AfflictionSnapshot> list = new ArrayList<>();
        for (ElementAffliction a : storage.getAllAfflictions()) {
            list.add(a.createSnapshot());
        }
        return Collections.unmodifiableList(list);
    }

    /**
     * Returns all active afflictions on an entity matching a given tag.
     */
    @Nonnull
    public static List<AfflictionSnapshot> getByTag(LivingEntity entity, ResourceLocation tag) {
        if (entity == null || tag == null) return Collections.emptyList();
        if (entity.level() != null && entity.level().isClientSide()) {
            List<AfflictionSnapshot> active = ClientElementCache.getElements(entity.getUUID());
            if (active.isEmpty()) return Collections.emptyList();
            List<AfflictionSnapshot> matching = new ArrayList<>();
            for (AfflictionSnapshot a : active) {
                ElementDefinition def = ElementRegistry.get(a.elementId());
                if (def != null && def.getTags().contains(tag)) {
                    matching.add(a);
                }
            }
            return Collections.unmodifiableList(matching);
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        return storage != null ? storage.getElementsByTag(tag) : Collections.emptyList();
    }

    public static List<AfflictionSnapshot> getElementsByTag(LivingEntity entity, ResourceLocation tag) {
        return getByTag(entity, tag);
    }

    public static boolean hasTag(LivingEntity entity, ResourceLocation tag) {
        return hasAnyElementWithTag(entity, tag);
    }

    public static boolean hasAnyElementWithTag(LivingEntity entity, ResourceLocation tag) {
        if (entity == null || tag == null) return false;
        if (entity.level() != null && entity.level().isClientSide()) {
            return !getByTag(entity, tag).isEmpty();
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        return storage != null && storage.hasAnyElementWithTag(tag);
    }

    /**
     * Checks if the entity has any active element matching ANY tag in the provided set.
     */
    public static boolean containsAnyTag(LivingEntity entity, Set<ResourceLocation> tags) {
        if (entity == null || tags == null || tags.isEmpty()) return false;
        for (ResourceLocation tag : tags) {
            if (hasTag(entity, tag)) return true;
        }
        return false;
    }

    /**
     * Checks if the entity has active elements covering ALL tags in the provided set.
     */
    public static boolean containsAllTags(LivingEntity entity, Set<ResourceLocation> tags) {
        if (entity == null || tags == null || tags.isEmpty()) return false;
        for (ResourceLocation tag : tags) {
            if (!hasTag(entity, tag)) return false;
        }
        return true;
    }

    /**
     * Returns the total count of active elemental afflictions on an entity.
     */
    public static int getElementCount(LivingEntity entity) {
        if (entity == null) return 0;
        if (entity.level() != null && entity.level().isClientSide()) {
            return ClientElementCache.getElements(entity.getUUID()).size();
        }
        ElementStorage storage = ElementStorageManager.get(entity.getUUID());
        return storage != null ? storage.size() : 0;
    }

    public static int count(LivingEntity entity) {
        return getElementCount(entity);
    }

    /**
     * Returns the snapshot of the active affliction with the highest priority, or empty if none.
     */
    public static Optional<AfflictionSnapshot> getHighestPriority(LivingEntity entity) {
        return ElementFilters.selectHighest(getElements(entity), ElementComparators.BY_PRIORITY);
    }

    /**
     * Returns the snapshot of the active affliction with the highest intensity, or empty if none.
     */
    public static Optional<AfflictionSnapshot> getHighestIntensity(LivingEntity entity) {
        return ElementFilters.selectHighest(getElements(entity), ElementComparators.BY_INTENSITY);
    }

    /**
     * Returns the snapshot of the active affliction with the longest remaining duration, or empty if none.
     */
    public static Optional<AfflictionSnapshot> getLongestDuration(LivingEntity entity) {
        return ElementFilters.selectHighest(getElements(entity), ElementComparators.BY_DURATION);
    }

    public static int getIntensity(LivingEntity entity, ResourceLocation elementId) {
        AfflictionSnapshot snapshot = getElement(entity, elementId);
        return snapshot != null ? snapshot.intensity() : 0;
    }

    public static int getStacks(LivingEntity entity, ResourceLocation elementId) {
        AfflictionSnapshot snapshot = getElement(entity, elementId);
        return snapshot != null ? snapshot.stackCount() : 0;
    }

    public static int getRemainingDuration(LivingEntity entity, ResourceLocation elementId) {
        AfflictionSnapshot snapshot = getElement(entity, elementId);
        return snapshot != null ? snapshot.remainingDuration() : 0;
    }

    // ─── REGISTRY QUERY METHODS ───

    @Nullable
    public static ElementDefinition getDefinition(ResourceLocation elementId) {
        return ElementRegistry.get(elementId);
    }

    public static Collection<ElementDefinition> getAllDefinitions() {
        return ElementRegistry.getAll();
    }

    public static boolean isRegistered(ResourceLocation elementId) {
        return ElementRegistry.contains(elementId);
    }

    // ─── CLIENT QUERY METHODS (CLIENT-SIDE ONLY) ───

    @Nullable
    public static AfflictionSnapshot getClientElement(UUID entityUuid, ResourceLocation elementId) {
        return ClientElementCache.getElement(entityUuid, elementId);
    }

    public static List<AfflictionSnapshot> getClientElements(UUID entityUuid) {
        return ClientElementCache.getElements(entityUuid);
    }

    public static boolean clientHasElement(UUID entityUuid, ResourceLocation elementId) {
        return ClientElementCache.hasElement(entityUuid, elementId);
    }
}
