package com.ember.duality.enemymemory;

import net.minecraft.nbt.CompoundTag;

/**
 * Data entry for a specific enemy type tracking kills, timestamps, and power records.
 */
public class EnemyMemoryEntry {

    private final String enemyId;
    private int timesKilled;
    private long firstEncounterTime;
    private long lastEncounterTime;
    private float strongestVersionDefeated;

    public EnemyMemoryEntry(String enemyId) {
        this.enemyId = enemyId;
        this.timesKilled = 0;
        this.firstEncounterTime = 0;
        this.lastEncounterTime = 0;
        this.strongestVersionDefeated = 0.0f;
    }

    public static EnemyMemoryEntry load(String id, CompoundTag tag) {
        EnemyMemoryEntry entry = new EnemyMemoryEntry(id);
        entry.timesKilled = tag.getInt("TimesKilled");
        entry.firstEncounterTime = tag.getLong("FirstEncounterTime");
        entry.lastEncounterTime = tag.getLong("LastEncounterTime");
        entry.strongestVersionDefeated = tag.getFloat("StrongestVersionDefeated");
        return entry;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("TimesKilled", timesKilled);
        tag.putLong("FirstEncounterTime", firstEncounterTime);
        tag.putLong("LastEncounterTime", lastEncounterTime);
        tag.putFloat("StrongestVersionDefeated", strongestVersionDefeated);
        return tag;
    }

    public void recordKill(long gameTime, float enemyMaxHealth) {
        this.timesKilled++;
        if (this.firstEncounterTime == 0) this.firstEncounterTime = gameTime;
        this.lastEncounterTime = gameTime;
        if (enemyMaxHealth > this.strongestVersionDefeated) {
            this.strongestVersionDefeated = enemyMaxHealth;
        }
    }

    public String getEnemyId() { return enemyId; }
    public int getTimesKilled() { return timesKilled; }
    public long getFirstEncounterTime() { return firstEncounterTime; }
    public long getLastEncounterTime() { return lastEncounterTime; }
    public float getStrongestVersionDefeated() { return strongestVersionDefeated; }
}
