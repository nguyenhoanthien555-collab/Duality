package com.ember.duality.enemymemory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative persistent Enemy Memory foundation.
 */
public class EnemyMemoryData extends SavedData {

    private static final String FILE_NAME = "duality_enemy_memory";
    private final Map<String, EnemyMemoryEntry> entries = new ConcurrentHashMap<>();

    public static EnemyMemoryData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                EnemyMemoryData::load,
                EnemyMemoryData::new,
                FILE_NAME
        );
    }

    public EnemyMemoryData() {}

    public static EnemyMemoryData load(CompoundTag tag) {
        EnemyMemoryData data = new EnemyMemoryData();
        CompoundTag entriesTag = tag.getCompound("Entries");
        for (String id : entriesTag.getAllKeys()) {
            data.entries.put(id, EnemyMemoryEntry.load(id, entriesTag.getCompound(id)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag entriesTag = new CompoundTag();
        entries.forEach((id, entry) -> entriesTag.put(id, entry.save()));
        tag.put("Entries", entriesTag);
        return tag;
    }

    public void recordKill(String enemyId, long gameTime, float maxHealth) {
        entries.computeIfAbsent(enemyId, EnemyMemoryEntry::new).recordKill(gameTime, maxHealth);
        setDirty();
    }

    public EnemyMemoryEntry getEntry(String enemyId) {
        return entries.get(enemyId);
    }

    public Map<String, EnemyMemoryEntry> getAllEntries() {
        return Collections.unmodifiableMap(entries);
    }
}
