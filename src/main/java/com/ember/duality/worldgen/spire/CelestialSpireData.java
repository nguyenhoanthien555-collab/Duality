package com.ember.duality.worldgen.spire;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent world state for Celestial Cathedrals: tracks cleared chambers (bitmask),
 * boss spawns (with UUID + last known position to prevent chunk-unload duplicate spawns),
 * and defeats (supports Beacon Rematch Altar without re-locking chambers).
 */
public class CelestialSpireData extends SavedData {

    private static final String NAME = "duality_celestial_spire";
    private final Set<Long> spawned = new HashSet<>();
    private final Set<Long> defeated = new HashSet<>();
    private final Set<Long> knownCenters = new HashSet<>();
    private final Map<Long, Integer> clearedRooms = new HashMap<>();
    private final Map<Long, UUID> activeBossUuids = new HashMap<>();
    private final Map<Long, Long> activeBossLastPos = new HashMap<>();

    public static CelestialSpireData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                CelestialSpireData::load, CelestialSpireData::new, NAME);
    }

    private static CelestialSpireData load(CompoundTag tag) {
        CelestialSpireData data = new CelestialSpireData();
        for (Tag t : tag.getList("Spawned", Tag.TAG_LONG)) data.spawned.add(((LongTag) t).getAsLong());
        for (Tag t : tag.getList("Defeated", Tag.TAG_LONG)) data.defeated.add(((LongTag) t).getAsLong());
        for (Tag t : tag.getList("KnownCenters", Tag.TAG_LONG)) data.knownCenters.add(((LongTag) t).getAsLong());
        ListTag rooms = tag.getList("ClearedRooms", Tag.TAG_COMPOUND);
        for (Tag t : rooms) {
            CompoundTag ct = (CompoundTag) t;
            data.clearedRooms.put(ct.getLong("Key"), ct.getInt("Mask"));
        }
        ListTag bosses = tag.getList("ActiveBosses", Tag.TAG_COMPOUND);
        for (Tag t : bosses) {
            CompoundTag ct = (CompoundTag) t;
            long k = ct.getLong("Key");
            if (ct.hasUUID("Uuid")) {
                data.activeBossUuids.put(k, ct.getUUID("Uuid"));
            }
            if (ct.contains("LastPos", Tag.TAG_LONG)) {
                data.activeBossLastPos.put(k, ct.getLong("LastPos"));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag s = new ListTag();
        spawned.forEach(k -> s.add(LongTag.valueOf(k)));
        ListTag d = new ListTag();
        defeated.forEach(k -> d.add(LongTag.valueOf(k)));
        ListTag kc = new ListTag();
        knownCenters.forEach(k -> kc.add(LongTag.valueOf(k)));
        ListTag r = new ListTag();
        clearedRooms.forEach((k, v) -> {
            CompoundTag ct = new CompoundTag();
            ct.putLong("Key", k);
            ct.putInt("Mask", v);
            r.add(ct);
        });
        ListTag b = new ListTag();
        activeBossUuids.forEach((k, uuid) -> {
            CompoundTag ct = new CompoundTag();
            ct.putLong("Key", k);
            ct.putUUID("Uuid", uuid);
            Long lastPos = activeBossLastPos.get(k);
            if (lastPos != null) ct.putLong("LastPos", lastPos);
            b.add(ct);
        });
        tag.put("Spawned", s);
        tag.put("Defeated", d);
        tag.put("KnownCenters", kc);
        tag.put("ClearedRooms", r);
        tag.put("ActiveBosses", b);
        return tag;
    }

    public boolean isSpawned(long key) { return spawned.contains(key); }
    public boolean isDefeated(long key) { return defeated.contains(key); }
    public Set<Long> getKnownCenters() { return Set.copyOf(knownCenters); }
    public void registerCenter(BlockPos center) {
        if (knownCenters.add(center.asLong())) {
            setDirty();
        }
    }
    public boolean isRoomCleared(long key, int bit) { return (clearedRooms.getOrDefault(key, 0) & bit) != 0; }
    @Nullable public UUID getActiveBossUuid(long key) { return activeBossUuids.get(key); }
    @Nullable public BlockPos getActiveBossLastPos(long key) {
        Long p = activeBossLastPos.get(key);
        return p == null ? null : BlockPos.of(p);
    }

    public void markRoomCleared(long key, int bit) {
        int prev = clearedRooms.getOrDefault(key, 0);
        int next = prev | bit;
        if (next != prev) {
            clearedRooms.put(key, next);
            setDirty();
        }
    }

    public void markSpawned(long key, UUID bossUuid, BlockPos pos) {
        spawned.add(key);
        activeBossUuids.put(key, bossUuid);
        activeBossLastPos.put(key, pos.asLong());
        setDirty();
    }

    public void updateBossLastPos(long key, BlockPos pos) {
        long packed = pos.asLong();
        Long prev = activeBossLastPos.get(key);
        if (prev == null || prev != packed) {
            activeBossLastPos.put(key, packed);
            setDirty();
        }
    }

    public void markDefeated(long key) {
        boolean changed = defeated.add(key);
        changed |= (activeBossUuids.remove(key) != null);
        changed |= (activeBossLastPos.remove(key) != null);
        if (changed) setDirty();
    }

    public boolean clearForRematch(long key) {
        boolean removedDefeated = defeated.remove(key);
        boolean removedSpawned = spawned.remove(key);
        boolean removedUuid = activeBossUuids.remove(key) != null;
        boolean removedPos = activeBossLastPos.remove(key) != null;
        if (removedDefeated || removedSpawned || removedUuid || removedPos) {
            setDirty();
        }
        return removedDefeated;
    }
}
