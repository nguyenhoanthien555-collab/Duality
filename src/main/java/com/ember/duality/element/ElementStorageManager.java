package com.ember.duality.element;

import com.ember.duality.Duality;
import com.ember.duality.element.network.SyncElementPacket;
import com.ember.duality.element.persistence.ElementPersistence;
import com.ember.duality.network.ModNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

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

    private static int syncTickCounter = 0;

    private ElementStorageManager() {}

    public static ElementStorage getOrCreate(UUID uuid) {
        return STORAGES.computeIfAbsent(uuid, k -> new ElementStorage());
    }

    public static ElementStorage get(UUID uuid) {
        return STORAGES.get(uuid);
    }

    public static void markActive(UUID uuid) {
        ACTIVE_ENTITIES.add(uuid);
    }

    public static void markDirty(UUID uuid) {
        DIRTY_ENTITIES.add(uuid);
        com.ember.duality.element.network.ElementSyncManager.markElementDirty(uuid);
    }

    public static Set<UUID> getDirtyEntities() {
        return DIRTY_ENTITIES;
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

                if (storage == null || storage.isEmpty()) {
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

        // 2. Flush dirty entity synchronization every syncRate ticks
        syncTickCounter++;
        int syncRate = ElementConfig.syncRateTicks != null ? ElementConfig.syncRateTicks.get() : 10;
        if (syncTickCounter >= syncRate) {
            syncTickCounter = 0;
            if (!DIRTY_ENTITIES.isEmpty()) {
                Iterator<UUID> dirtyIterator = DIRTY_ENTITIES.iterator();
                while (dirtyIterator.hasNext()) {
                    UUID uuid = dirtyIterator.next();
                    LivingEntity entity = ENTITIES.get(uuid);
                    ElementStorage storage = STORAGES.get(uuid);

                    if (entity != null && entity.isAlive() && storage != null) {
                        CompoundTag nbtData = ElementPersistence.save(storage);
                        ModNetwork.CHANNEL.send(
                                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                                new SyncElementPacket(uuid, nbtData)
                        );
                    }
                    dirtyIterator.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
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
            markDirty(uuid);
        }
        remove(uuid);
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
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity target) {
            UUID targetUuid = target.getUUID();
            ElementStorage storage = STORAGES.get(targetUuid);
            if (storage != null && !storage.isEmpty()) {
                CompoundTag nbtData = ElementPersistence.save(storage);
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new SyncElementPacket(targetUuid, nbtData)
                );
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            ElementStorage storage = STORAGES.get(uuid);
            if (storage != null && !storage.isEmpty()) {
                CompoundTag nbtData = ElementPersistence.save(storage);
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new SyncElementPacket(uuid, nbtData)
                );
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            ElementStorage storage = STORAGES.get(uuid);
            if (storage != null && !storage.isEmpty()) {
                CompoundTag nbtData = ElementPersistence.save(storage);
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new SyncElementPacket(uuid, nbtData)
                );
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            ServerPlayer oldPlayer = (ServerPlayer) event.getOriginal();
            ServerPlayer newPlayer = (ServerPlayer) event.getEntity();
            CompoundTag oldData = oldPlayer.getPersistentData();
            if (oldData.contains(ElementPersistence.NBT_KEY)) {
                newPlayer.getPersistentData().put(ElementPersistence.NBT_KEY, oldData.getCompound(ElementPersistence.NBT_KEY).copy());
            }
        }
    }
}
