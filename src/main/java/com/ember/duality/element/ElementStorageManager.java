package com.ember.duality.element;

import com.ember.duality.Duality;
import com.ember.duality.element.persistence.ElementPersistence;
import com.ember.duality.registry.ModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side singleton & lifecycle manager for all entity {@link ElementStorage} instances.
 * Handles entity tracking, server tick element expiration event publishing, and client networking synchronization.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementStorageManager {

    private static final Map<UUID, ElementStorage> STORAGES = new ConcurrentHashMap<>();
    private static final Map<UUID, LivingEntity> ENTITIES = new ConcurrentHashMap<>();
    private static final Set<UUID> ACTIVE_ENTITIES = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<UUID> DIRTY_ENTITIES = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private ElementStorageManager() {}

    public static ElementStorage getOrCreate(UUID uuid) {
        return STORAGES.computeIfAbsent(uuid, k -> new ElementStorage());
    }

    public static ElementStorage get(UUID uuid) {
        return STORAGES.get(uuid);
    }

    @Nullable
    public static LivingEntity getEntity(UUID uuid) {
        return uuid == null ? null : ENTITIES.get(uuid);
    }

    public static void markActive(UUID uuid) {
        ACTIVE_ENTITIES.add(uuid);
    }

    public static void markDirty(UUID uuid) {
        DIRTY_ENTITIES.add(uuid);
        com.ember.duality.element.network.ElementSyncManager.markElementDirty(uuid);
    }

    public static Set<UUID> getDirtyEntities() {
        return Collections.unmodifiableSet(DIRTY_ENTITIES);
    }

    public static void clearDirty(UUID uuid) {
        DIRTY_ENTITIES.remove(uuid);
    }

    public static void remove(UUID uuid) {
        STORAGES.remove(uuid);
        ENTITIES.remove(uuid);
        ACTIVE_ENTITIES.remove(uuid);
        DIRTY_ENTITIES.remove(uuid);
    }

    public static void clearAll() {
        STORAGES.clear();
        ENTITIES.clear();
        ACTIVE_ENTITIES.clear();
        DIRTY_ENTITIES.clear();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        // 1. Tick active element storages via ElementTickHandler engine
        if (!ACTIVE_ENTITIES.isEmpty()) {
            try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.TICK_UPDATE)) {
            Iterator<UUID> iterator = ACTIVE_ENTITIES.iterator();
            while (iterator.hasNext()) {
                UUID uuid = iterator.next();
                ElementStorage storage = STORAGES.get(uuid);
                LivingEntity entity = ENTITIES.get(uuid);

                if (storage == null || storage.isEmpty() || entity == null || entity.isRemoved()) {
                    if (entity == null) {
                        STORAGES.remove(uuid);
                    }
                    iterator.remove();
                    continue;
                }

                if (entity != null && entity.isAlive() && entity.level() != null) {
                    long gameTime = entity.level().getGameTime();
                    boolean mutated = com.ember.duality.element.tick.ElementTickHandler.tickEntity(entity, storage, gameTime);
                    if (mutated) {
                        markDirty(uuid);
                    }
                }

                if (storage.isEmpty()) {
                    iterator.remove();
                }
            }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();
        ElementStorage storage = STORAGES.get(uuid);
        if (storage != null && !storage.isEmpty()) {
            List<AfflictionSnapshot> cleared = new ArrayList<>();
            for (ElementAffliction a : storage.getAllAfflictions()) {
                cleared.add(a.createSnapshot());
                com.ember.duality.element.tick.ElementBehaviorRegistry.get(a.getElementId()).onRemoved(entity, a, ElementEvents.RemovalReason.DEATH);
            }
            storage.clear();
            MinecraftForge.EVENT_BUS.post(
                    new ElementEvents.ElementsCleared(entity, cleared, ElementEvents.ClearReason.DEATH));
            // ElementSyncManager.onLivingDeath broadcasts the empty snapshot directly.
        }
        // Clear persisted NBT on death so stale elements never survive onto a respawned player.
        entity.getPersistentData().remove(ElementPersistence.NBT_KEY);
        remove(uuid);
    }

    @SubscribeEvent
    public static void onMobEffectRemoved(MobEffectEvent.Remove event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || event.getEffect() == null) return;
        ResourceLocation elementId = ModMobEffects.getElementForEffect(event.getEffect());
        if (elementId == null) return;
        ElementStorage storage = STORAGES.get(entity.getUUID());
        // Checking storage first keeps ElementManager/ElementTickHandler removals non-recursive:
        // those remove from storage before removing the vanilla MobEffect, whereas Milk removes the
        // MobEffect while storage still holds the affliction.
        if (storage != null && storage.hasAffliction(elementId)) {
            ElementManager.removeElement(entity, elementId, ElementEvents.RemovalReason.CLEARED);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof LivingEntity entity) {
            UUID uuid = entity.getUUID();
            ElementStorage storage = STORAGES.get(uuid);
            if (storage != null) {
                CompoundTag persistent = entity.getPersistentData();
                persistent.put(ElementPersistence.NBT_KEY, ElementPersistence.save(storage));
            }
            remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof LivingEntity entity) {
            UUID uuid = entity.getUUID();
            ENTITIES.put(uuid, entity);
            CompoundTag persistent = entity.getPersistentData();
            if (persistent.contains(ElementPersistence.NBT_KEY)) {
                CompoundTag root = persistent.getCompound(ElementPersistence.NBT_KEY);
                ElementStorage storage = ElementPersistence.load(root);
                if (!storage.isEmpty()) {
                    STORAGES.put(uuid, storage);
                    markActive(uuid);
                    markDirty(uuid);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // Only preserve elemental afflictions on non-death clones (e.g. End portal return), never on respawn after death.
        if (event.isWasDeath()) return;
        if (event.getOriginal() instanceof ServerPlayer oldPlayer && event.getEntity() instanceof ServerPlayer newPlayer) {
            CompoundTag oldData = oldPlayer.getPersistentData();
            if (oldData.contains(ElementPersistence.NBT_KEY)) {
                newPlayer.getPersistentData().put(ElementPersistence.NBT_KEY, oldData.getCompound(ElementPersistence.NBT_KEY).copy());
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }
}
