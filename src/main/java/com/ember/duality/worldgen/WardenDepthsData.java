package com.ember.duality.worldgen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Server-authoritative record of which Warden Depths combat rooms have been cleared.
 * <p>
 * Rooms are keyed by their packed origin, which the planner fixes from the world seed, so a key means
 * the same room for the life of the world. A room is cleared once as many of its mobs have died as it
 * spawned — the count comes off the mobs themselves, so nothing has to be written here while the
 * dungeon is generating.
 * <p>
 * Kept separate from the dungeon's geometry on purpose: later phases can read clear state to gate
 * loot or a boss door without worldgen knowing anything about it.
 */
public class WardenDepthsData extends SavedData {

    private static final String FILE_NAME = "duality_warden_depths";
    private static final String TAG_KILLS = "Kills";
    private static final String TAG_CLEARED = "Cleared";
    private static final String TAG_BOSSES = "Bosses";
    private static final String TAG_AWAKENED = "Awakened";
    private static final String TAG_LAST_AWAKENING = "LastAwakening";

    /** Sentinel for "no dungeon has ever been awakened in this save". */
    private static final long NEVER = Long.MIN_VALUE;

    /** Room origin → mobs of that room confirmed dead. Rooms move out of here once cleared. */
    private final Map<Long, Integer> kills = new HashMap<>();
    private final Set<Long> cleared = new HashSet<>();
    /** Arena origins whose boss has been killed. The dungeon's completion record. */
    private final Set<Long> bossesDefeated = new HashSet<>();
    /** Dungeon origins whose world event has already fired. A dungeon is only ever discovered once. */
    private final Set<Long> awakened = new HashSet<>();
    /** Game time of the most recent awakening, for the cooldown between them. */
    private long lastAwakening = NEVER;

    /**
     * Anchored on the overworld's storage, like Duality's other saved data. The Warden Depths only
     * generates in overworld biomes, so one store covers every dungeon in a save.
     */
    public static WardenDepthsData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                WardenDepthsData::load,
                WardenDepthsData::new,
                FILE_NAME
        );
    }

    public WardenDepthsData() {
    }

    public static WardenDepthsData load(CompoundTag tag) {
        WardenDepthsData data = new WardenDepthsData();

        CompoundTag killsTag = tag.getCompound(TAG_KILLS);
        for (String key : killsTag.getAllKeys()) {
            try {
                data.kills.put(Long.parseLong(key), killsTag.getInt(key));
            } catch (NumberFormatException ignored) {
                // A key that is not a room origin cannot describe a room; drop it rather than fail loading.
            }
        }

        for (long room : tag.getLongArray(TAG_CLEARED)) {
            data.cleared.add(room);
        }

        for (long arena : tag.getLongArray(TAG_BOSSES)) {
            data.bossesDefeated.add(arena);
        }

        for (long dungeon : tag.getLongArray(TAG_AWAKENED)) {
            data.awakened.add(dungeon);
        }

        if (tag.contains(TAG_LAST_AWAKENING)) {
            data.lastAwakening = tag.getLong(TAG_LAST_AWAKENING);
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag killsTag = new CompoundTag();
        this.kills.forEach((room, count) -> killsTag.putInt(Long.toString(room), count));
        tag.put(TAG_KILLS, killsTag);
        tag.putLongArray(TAG_CLEARED, this.cleared.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_BOSSES, this.bossesDefeated.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_AWAKENED, this.awakened.stream().mapToLong(Long::longValue).toArray());
        tag.putLong(TAG_LAST_AWAKENING, this.lastAwakening);
        return tag;
    }

    /**
     * Records one of {@code room}'s mobs as dead and reports whether that emptied the room.
     * {@code total} is what the room spawned, carried by the mob so a room can be judged from any one
     * of its occupants.
     *
     * @return true only on the death that clears the room, so a caller can react once
     */
    public boolean recordKill(long room, int total) {
        // A room that spawned nothing cannot be cleared, and would otherwise accumulate kills forever.
        if (total <= 0 || this.cleared.contains(room)) {
            return false;
        }

        int killed = this.kills.getOrDefault(room, 0) + 1;

        if (killed >= total) {
            this.kills.remove(room);
            this.cleared.add(room);
            setDirty();
            return true;
        }

        this.kills.put(room, killed);
        setDirty();
        return false;
    }

    /** Whether every mob the room spawned has died. */
    public boolean isCleared(long room) {
        return this.cleared.contains(room);
    }

    /** Mobs of {@code room} confirmed dead so far. Reads 0 for a cleared room; check {@link #isCleared}. */
    public int killsRecorded(long room) {
        return this.kills.getOrDefault(room, 0);
    }

    /** How many combat rooms have been cleared across the save. */
    public int clearedCount() {
        return this.cleared.size();
    }

    /**
     * Records the boss of {@code arena} as killed. Permanent: an arena is beaten once, and this is what
     * stops its boss from ever being raised again.
     *
     * @return true only on the first record, so a caller can react once
     */
    public boolean recordBossDefeat(long arena) {
        if (!this.bossesDefeated.add(arena)) {
            return false;
        }

        setDirty();
        return true;
    }

    /** Whether this arena's boss has been killed. A beaten arena stays beaten. */
    public boolean isBossDefeated(long arena) {
        return this.bossesDefeated.contains(arena);
    }

    /** How many boss arenas have been beaten across the save. */
    public int bossesDefeatedCount() {
        return this.bossesDefeated.size();
    }

    /**
     * Records a dungeon as awakened and stamps the moment it happened.
     * <p>
     * The stamp is what the cooldown reads, so it is only moved by an awakening that actually took —
     * a repeat call for a dungeon already on the list changes nothing.
     *
     * @return true only on the first record, so a caller can react once
     */
    public boolean recordAwakening(long dungeon, long gameTime) {
        if (!this.awakened.add(dungeon)) {
            return false;
        }

        this.lastAwakening = gameTime;
        setDirty();
        return true;
    }

    /** Whether this dungeon's world event has already fired. Permanent: a dungeon is found once. */
    public boolean isAwakened(long dungeon) {
        return this.awakened.contains(dungeon);
    }

    /**
     * Whether enough time has passed since the last awakening for another to be allowed.
     * <p>
     * Keeps two dungeons found in quick succession from stacking their events, and is checked against
     * game time so it does not run down while the world is unloaded.
     */
    public boolean awakeningReady(long gameTime, long cooldownTicks) {
        return this.lastAwakening == NEVER || gameTime - this.lastAwakening >= cooldownTicks;
    }

    /** How many dungeons have been awakened across the save. */
    public int awakenedCount() {
        return this.awakened.size();
    }
}
