package com.ember.duality.progression;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * Per-player progression data — boss kill counts and milestone completion.
 *
 * Stored via player persistent NBT (same pattern as CodexManager).
 * Immutable from the outside — mutation goes through ProgressionManager.
 */
public final class PlayerProgressionData {

    /** Boss ID string (e.g. "duality:warden") → kill count. */
    private final Map<String, Integer> bossKills;

    /** Completed milestone IDs. */
    private final Set<String> milestones;

    /** Total boss kills across all boss types. */
    private int totalKills;

    /**
     * Kills of Legendary-band (or rarer) rarity mobs. Boss kills and rarity kills are different
     * ledgers: a boss is a designed encounter, a Legendary is the spawn system's top of the normal
     * ladder. The hidden hunters' ambush gate (C1) reads the milestone this counter drives — it is
     * the "hour-15 player" signal, because no hour-2 player has one of these.
     */
    private int legendaryKills;

    private int artifactsCreated;
    private int relicsCreated;
    private int artifactsDiscovered;
    private int relicsDiscovered;
    private int bossRelicsObtained;
    private int resonancesUnlocked;

    public PlayerProgressionData() {
        this.bossKills = new LinkedHashMap<>();
        this.milestones = new LinkedHashSet<>();
        this.totalKills = 0;
    }

    private PlayerProgressionData(Map<String, Integer> bossKills, Set<String> milestones,
                                   int totalKills, int legendaryKills,
                                   int artifactsCreated, int relicsCreated) {
        this.bossKills = bossKills;
        this.milestones = milestones;
        this.totalKills = totalKills;
        this.legendaryKills = legendaryKills;
        this.artifactsCreated = artifactsCreated;
        this.relicsCreated = relicsCreated;
    }

    // ===== ACCESSORS =====

    public int getBossKills(String bossId) {
        return bossKills.getOrDefault(bossId, 0);
    }

    public Map<String, Integer> getBossKills() {
        return Collections.unmodifiableMap(bossKills);
    }

    public int getTotalKills() {
        return totalKills;
    }

    public int getLegendaryKills() { return legendaryKills; }

    public int getArtifactsCreated() { return artifactsCreated; }
    public int getRelicsCreated() { return relicsCreated; }
    public int getArtifactsDiscovered() { return artifactsDiscovered; }
    public int getRelicsDiscovered() { return relicsDiscovered; }
    public int getBossRelicsObtained() { return bossRelicsObtained; }
    public int getResonancesUnlocked() { return resonancesUnlocked; }

    public boolean hasMilestone(String milestoneId) {
        return milestones.contains(milestoneId);
    }

    public Set<String> getMilestones() {
        return Collections.unmodifiableSet(milestones);
    }

    // ===== MUTATION (package-private, called by ProgressionManager) =====

    void incrementBossKill(String bossId) {
        bossKills.merge(bossId, 1, Integer::sum);
        totalKills++;
    }

    void incrementLegendaryKill() { legendaryKills++; }

    void addMilestone(String milestoneId) {
        milestones.add(milestoneId);
    }

    void incrementArtifactsCreated() { artifactsCreated++; }
    void incrementRelicsCreated() { relicsCreated++; }
    void incrementArtifactsDiscovered() { artifactsDiscovered++; }
    void incrementRelicsDiscovered() { relicsDiscovered++; }
    void incrementResonancesUnlocked() { resonancesUnlocked++; }

    // ===== NBT =====

    static final String NBT_KEY = "duality_progression";
    private static final String TAG_KILLS = "kills";
    private static final String TAG_KILL_ID = "id";
    private static final String TAG_KILL_COUNT = "count";
    private static final String TAG_MILESTONES = "milestones";
    private static final String TAG_TOTAL = "totalKills";
    private static final String TAG_LEGENDARY_KILLS = "legendaryKills";
    private static final String TAG_ARTIFACTS = "artifactsCreated";
    private static final String TAG_RELICS = "relicsCreated";
    private static final String TAG_DISCOVERED = "artifactsDiscovered";

    public CompoundTag serialize() {
        CompoundTag root = new CompoundTag();
        ListTag killsList = new ListTag();
        for (Map.Entry<String, Integer> entry : bossKills.entrySet()) {
            CompoundTag killTag = new CompoundTag();
            killTag.putString(TAG_KILL_ID, entry.getKey());
            killTag.putInt(TAG_KILL_COUNT, entry.getValue());
            killsList.add(killTag);
        }
        root.put(TAG_KILLS, killsList);
        ListTag milestoneList = new ListTag();
        for (String m : milestones) {
            milestoneList.add(StringTag.valueOf(m));
        }
        root.put(TAG_MILESTONES, milestoneList);
        root.putInt(TAG_TOTAL, totalKills);
        root.putInt(TAG_LEGENDARY_KILLS, legendaryKills);
        root.putInt(TAG_ARTIFACTS, artifactsCreated);
        root.putInt(TAG_RELICS, relicsCreated);
        return root;
    }

    public static PlayerProgressionData deserialize(CompoundTag root) {
        Map<String, Integer> kills = new LinkedHashMap<>();
        ListTag killsList = root.getList(TAG_KILLS, Tag.TAG_COMPOUND);
        for (int i = 0; i < killsList.size(); i++) {
            CompoundTag kt = killsList.getCompound(i);
            kills.put(kt.getString(TAG_KILL_ID), kt.getInt(TAG_KILL_COUNT));
        }
        Set<String> milestones = new LinkedHashSet<>();
        ListTag ml = root.getList(TAG_MILESTONES, Tag.TAG_STRING);
        for (int i = 0; i < ml.size(); i++) {
            milestones.add(ml.getString(i));
        }
        int total = root.getInt(TAG_TOTAL);
        int legendaries = root.getInt(TAG_LEGENDARY_KILLS);
        int art = root.getInt(TAG_ARTIFACTS);
        int rel = root.getInt(TAG_RELICS);
        return new PlayerProgressionData(kills, milestones, total, legendaries, art, rel);
    }
}
