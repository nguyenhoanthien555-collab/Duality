package com.ember.duality.element.network;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager responsible for tracking dirty entities, batching network updates,
 * rate-limiting synchronization ticks, and dispatching snapshots to tracking clients.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ElementSyncManager {

    private static final Set<UUID> DIRTY_ELEMENT_ENTITIES = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> DIRTY_RESISTANCE_ENTITIES = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> DIRTY_MONSTER_ENTITIES = ConcurrentHashMap.newKeySet();
    private static long tickCounter = 0;

    private ElementSyncManager() {}

    public static void markElementDirty(LivingEntity entity) {
        if (entity != null && !entity.level().isClientSide()) {
            DIRTY_ELEMENT_ENTITIES.add(entity.getUUID());
        }
    }

    public static void markElementDirty(UUID entityUuid) {
        if (entityUuid != null) {
            DIRTY_ELEMENT_ENTITIES.add(entityUuid);
        }
    }

    public static void markResistanceDirty(LivingEntity entity) {
        if (entity != null && !entity.level().isClientSide() && ElementConfig.enableResistanceSync.get()) {
            DIRTY_RESISTANCE_ENTITIES.add(entity.getUUID());
        }
    }

    /**
     * Queues an Elemental Monster whose capability changed.
     *
     * <p>Deliberately joins the existing dirty-set rather than sending immediately: monster state rides the
     * same {@code network_sync_interval} and the same {@code max_entities_per_sync} cap as afflictions and
     * resistance, so a room full of monsters cannot outpace the rate limit the other two respect.
     */
    public static void markMonsterDirty(LivingEntity entity) {
        if (entity != null && !entity.level().isClientSide()) {
            DIRTY_MONSTER_ENTITIES.add(entity.getUUID());
        }
    }

    public static void markMonsterDirty(UUID entityUuid) {
        if (entityUuid != null) {
            DIRTY_MONSTER_ENTITIES.add(entityUuid);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        tickCounter++;
        int syncInterval = ElementConfig.networkSyncInterval != null ? ElementConfig.networkSyncInterval.get() : 5;
        if (tickCounter % syncInterval != 0) {
            return;
        }

        int maxPerSync = ElementConfig.maxEntitiesPerSync != null ? ElementConfig.maxEntitiesPerSync.get() : 64;

        try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.NETWORK_SYNC)) {
        // Process Element Affliction Snapshots
        if (!DIRTY_ELEMENT_ENTITIES.isEmpty()) {
            Iterator<UUID> iterator = DIRTY_ELEMENT_ENTITIES.iterator();
            int count = 0;
            while (iterator.hasNext() && count < maxPerSync) {
                UUID uuid = iterator.next();
                iterator.remove();
                count++;

                ElementStorage storage = ElementStorageManager.get(uuid);
                if (storage == null) continue;

                // Collect snapshot list
                List<AfflictionSnapshot> snapshots = new ArrayList<>();
                for (ElementAffliction affliction : storage.getAllAfflictions()) {
                    snapshots.add(new AfflictionSnapshot(
                            affliction.getElementId(),
                            affliction.getRemainingDuration(),
                            affliction.getStackCount(),
                            affliction.getIntensity(),
                            affliction.getTimestamp()
                    ));
                }

                // Broadcast to entity tracking network
                dispatchElementSnapshot(uuid, snapshots);
            }
        }

        // Process Resistance Profile Snapshots
        if (ElementConfig.enableResistanceSync.get() && !DIRTY_RESISTANCE_ENTITIES.isEmpty()) {
            Iterator<UUID> iterator = DIRTY_RESISTANCE_ENTITIES.iterator();
            int count = 0;
            while (iterator.hasNext() && count < maxPerSync) {
                UUID uuid = iterator.next();
                iterator.remove();
                count++;

                dispatchResistanceSnapshot(uuid);
            }
        }

        // Process Elemental Monster Snapshots
        if (!DIRTY_MONSTER_ENTITIES.isEmpty()) {
            Iterator<UUID> iterator = DIRTY_MONSTER_ENTITIES.iterator();
            int count = 0;
            while (iterator.hasNext() && count < maxPerSync) {
                UUID uuid = iterator.next();
                iterator.remove();
                count++;

                dispatchMonsterSnapshot(uuid);
            }
        }
        }
    }

    private static void dispatchElementSnapshot(UUID uuid, List<AfflictionSnapshot> snapshots) {
        net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().getAllLevels().forEach(level -> {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof LivingEntity living) {
                long syncStart = System.nanoTime();
                ElementSnapshotPacket packet = new ElementSnapshotPacket(living.getId(), uuid, snapshots, level.getGameTime());
                ElementNetwork.sendTrackingAndSelf(living, packet);
                long syncDur = System.nanoTime() - syncStart;
                com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(uuid, "Network Sync", "Dispatched " + snapshots.size() + " affliction snapshots", syncDur);
            }
        });
    }

    private static void dispatchResistanceSnapshot(UUID uuid) {
        net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().getAllLevels().forEach(level -> {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof LivingEntity living) {
                ResistanceProfile profile = ResistanceManager.getProfile(living);
                ResistanceSnapshotPacket packet = new ResistanceSnapshotPacket(living.getId(), profile);
                ElementNetwork.sendTrackingAndSelf(living, packet);
            }
        });
    }

    /**
     * Sends one monster's capability state to everyone tracking it.
     *
     * <p>An entity without the capability sends nothing rather than an empty payload: it was never a
     * monster, so there is no client entry to clear. Clearing happens on death and on element expiry, both
     * of which go through a capability that still exists.
     */
    private static void dispatchMonsterSnapshot(UUID uuid) {
        net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().getAllLevels().forEach(level -> {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof LivingEntity living) {
                living.getCapability(ElementalMonsterCapability.ELEMENTAL_MONSTER).ifPresent(cap ->
                        ElementNetwork.sendTrackingAndSelf(living,
                                ElementalMonsterSnapshotPacket.of(living, cap)));
            }
        });
    }

    @SubscribeEvent
    public static void onStartTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && event.getTarget() instanceof LivingEntity target) {
            UUID targetUuid = target.getUUID();
            ElementStorage storage = ElementStorageManager.get(targetUuid);
            if (storage != null && !storage.isEmpty()) {
                List<AfflictionSnapshot> snapshots = new ArrayList<>();
                for (ElementAffliction affliction : storage.getAllAfflictions()) {
                    snapshots.add(new AfflictionSnapshot(
                            affliction.getElementId(),
                            affliction.getRemainingDuration(),
                            affliction.getStackCount(),
                            affliction.getIntensity(),
                            affliction.getTimestamp()
                    ));
                }
                ElementSnapshotPacket packet = new ElementSnapshotPacket(target.getId(), targetUuid, snapshots, player.level().getGameTime());
                ElementNetwork.sendPlayer(player, packet);
            }
            if (ElementConfig.enableResistanceSync.get()) {
                ResistanceProfile profile = ResistanceManager.getProfile(target);
                ResistanceSnapshotPacket packet = new ResistanceSnapshotPacket(target.getId(), profile);
                ElementNetwork.sendPlayer(player, packet);
            }
            // A monster already in the world when the player came into range: without this the client would
            // only learn about it on the monster's next state change, which for a quiet monster is never.
            target.getCapability(ElementalMonsterCapability.ELEMENTAL_MONSTER).ifPresent(cap -> {
                if (cap.hasElement()) {
                    ElementNetwork.sendPlayer(player, ElementalMonsterSnapshotPacket.of(target, cap));
                }
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            UUID uuid = player.getUUID();
            ElementStorage storage = ElementStorageManager.get(uuid);
            if (storage != null && !storage.isEmpty()) {
                List<AfflictionSnapshot> snapshots = new ArrayList<>();
                for (ElementAffliction affliction : storage.getAllAfflictions()) {
                    snapshots.add(new AfflictionSnapshot(
                            affliction.getElementId(),
                            affliction.getRemainingDuration(),
                            affliction.getStackCount(),
                            affliction.getIntensity(),
                            affliction.getTimestamp()
                    ));
                }
                ElementSnapshotPacket packet = new ElementSnapshotPacket(player.getId(), uuid, snapshots, player.level().getGameTime());
                ElementNetwork.sendPlayer(player, packet);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            UUID uuid = player.getUUID();
            ElementStorage storage = ElementStorageManager.get(uuid);
            if (storage != null && !storage.isEmpty()) {
                List<AfflictionSnapshot> snapshots = new ArrayList<>();
                for (ElementAffliction affliction : storage.getAllAfflictions()) {
                    snapshots.add(new AfflictionSnapshot(
                            affliction.getElementId(),
                            affliction.getRemainingDuration(),
                            affliction.getStackCount(),
                            affliction.getIntensity(),
                            affliction.getTimestamp()
                    ));
                }
                ElementSnapshotPacket packet = new ElementSnapshotPacket(player.getId(), uuid, snapshots, player.level().getGameTime());
                ElementNetwork.sendPlayer(player, packet);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (living != null && !living.level().isClientSide()) {
            UUID uuid = living.getUUID();
            ElementSnapshotPacket packet = new ElementSnapshotPacket(living.getId(), uuid, Collections.emptyList(), living.level().getGameTime());
            ElementNetwork.sendTrackingAndSelf(living, packet);
            // A dead monster keeps no client entry. Sent unconditionally for anything that had the
            // capability, because the entity id is about to be reused by something else.
            living.getCapability(ElementalMonsterCapability.ELEMENTAL_MONSTER).ifPresent(cap ->
                    ElementNetwork.sendTrackingAndSelf(living,
                            ElementalMonsterSnapshotPacket.cleared(living.getId())));
            DIRTY_ELEMENT_ENTITIES.remove(uuid);
            DIRTY_RESISTANCE_ENTITIES.remove(uuid);
            DIRTY_MONSTER_ENTITIES.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity entity) {
            DIRTY_ELEMENT_ENTITIES.remove(entity.getUUID());
            DIRTY_RESISTANCE_ENTITIES.remove(entity.getUUID());
            DIRTY_MONSTER_ENTITIES.remove(entity.getUUID());
        }
    }
}
