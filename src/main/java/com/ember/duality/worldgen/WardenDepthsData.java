package com.ember.duality.worldgen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Server-authoritative record of every Warden Depths encounter: what it holds, how far through it is,
 * and whether it has paid out.
 * <p>
 * Encounters are keyed by their packed origin — a room's box minimum, which the planner fixes from the
 * world seed — so a key means the same encounter for the life of the world however the dungeon was
 * sharded. One {@link Encounter} per key is the only place an encounter's progress is written down:
 * {@link #stateOf} derives the whole lifecycle from it, so no subsystem has to infer completion from
 * live entities, from blocks in the world, or from a count carried on a mob.
 * <p>
 * The garrison size is recorded here when the mobs are actually placed, rather than read back off the
 * mobs. A room whose spawn partly failed used to be judged against the number of mobs it <em>meant</em>
 * to place and could never be cleared again.
 * <p>
 * Kept separate from the dungeon's geometry on purpose: loot, gates and bosses read clear state without
 * worldgen knowing anything about it.
 */
public class WardenDepthsData extends SavedData {

    private static final String FILE_NAME = "duality_warden_depths";
    private static final String TAG_ENCOUNTERS = "Encounters";
    private static final String TAG_BOSSES = "Bosses";
    private static final String TAG_GATES = "Gates";
    private static final String TAG_AWAKENED = "Awakened";
    private static final String TAG_LAST_AWAKENING = "LastAwakening";

    private static final String TAG_KEY = "Key";
    private static final String TAG_DUNGEON = "Dungeon";
    private static final String TAG_TOTAL = "Total";
    private static final String TAG_KILLED = "Killed";
    private static final String TAG_REWARDED = "Rewarded";

    /**
     * The retired layout, still read so a save from before the encounter record keeps its cleared rooms.
     * <p>
     * Only the cleared marks survive migration. A part-killed room's expected total was never written
     * down on the server side — it lived on the mobs — so there is nothing to migrate a partial count
     * against, and such a room re-garrisons from scratch rather than being restored to a guess.
     */
    private static final String LEGACY_TAG_CLEARED = "Cleared";

    /** Sentinel for "no dungeon has ever been awakened in this save". */
    private static final long NEVER = Long.MIN_VALUE;

    /** Encounter origin → its one record. Combat rooms and boss arenas alike. */
    private final Map<Long, Encounter> encounters = new HashMap<>();
    /** Arena origins whose boss has been killed. The dungeon's completion record. */
    private final Set<Long> bossesDefeated = new HashSet<>();
    /** Dungeon origins whose Final Gate has been unsealed. A gate is only ever opened once. */
    private final Set<Long> gatesOpened = new HashSet<>();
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

        ListTag encounterTags = tag.getList(TAG_ENCOUNTERS, Tag.TAG_COMPOUND);
        for (int i = 0; i < encounterTags.size(); i++) {
            CompoundTag entry = encounterTags.getCompound(i);
            Encounter encounter = new Encounter(entry.getLong(TAG_DUNGEON), entry.getInt(TAG_TOTAL));
            encounter.killed = entry.getInt(TAG_KILLED);
            encounter.rewarded = entry.getBoolean(TAG_REWARDED);
            data.encounters.put(entry.getLong(TAG_KEY), encounter);
        }

        // Migration: a cleared room from the retired layout, restored as an encounter of one that is done.
        for (long room : tag.getLongArray(LEGACY_TAG_CLEARED)) {
            Encounter encounter = new Encounter(0L, 1);
            encounter.killed = 1;
            data.encounters.putIfAbsent(room, encounter);
        }

        for (long arena : tag.getLongArray(TAG_BOSSES)) {
            data.bossesDefeated.add(arena);
        }

        for (long dungeon : tag.getLongArray(TAG_GATES)) {
            data.gatesOpened.add(dungeon);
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
        ListTag encounterTags = new ListTag();
        this.encounters.forEach((key, encounter) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_KEY, key);
            entry.putLong(TAG_DUNGEON, encounter.dungeon);
            entry.putInt(TAG_TOTAL, encounter.total);
            entry.putInt(TAG_KILLED, encounter.killed);
            entry.putBoolean(TAG_REWARDED, encounter.rewarded);
            encounterTags.add(entry);
        });
        tag.put(TAG_ENCOUNTERS, encounterTags);
        tag.putLongArray(TAG_BOSSES, this.bossesDefeated.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_GATES, this.gatesOpened.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_AWAKENED, this.awakened.stream().mapToLong(Long::longValue).toArray());
        tag.putLong(TAG_LAST_AWAKENING, this.lastAwakening);
        return tag;
    }

    /**
     * Opens an encounter and records how big it actually is.
     * <p>
     * {@code placed} is the number of mobs that were really added to the level, not the number rolled, so
     * a spawn that partly failed leaves a room that can still be finished. An encounter that already has
     * a record is left exactly as it is, which is what makes arming a room idempotent across repeat ticks,
     * reloads and two players walking in together.
     *
     * @return true only when this call opened the encounter, so a caller can react once
     */
    public boolean beginEncounter(long key, long dungeon, int placed) {
        // Nothing was placed, so there is nothing to clear: leave the encounter unopened rather than
        // recording a room that would read as finished the moment it was looked at.
        if (placed <= 0 || this.encounters.containsKey(key)) {
            return false;
        }

        this.encounters.put(key, new Encounter(dungeon, placed));
        setDirty();
        return true;
    }

    /** Where {@code key}'s encounter has got to. {@link State#UNINITIALIZED} for one never opened. */
    public State stateOf(long key) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null) {
            return State.UNINITIALIZED;
        }
        if (encounter.rewarded) {
            return State.REWARDED;
        }
        if (encounter.total <= 0) {
            return State.UNINITIALIZED;
        }
        if (encounter.killed >= encounter.total) {
            return State.CLEARED;
        }
        return encounter.killed > 0 ? State.TRACKING : State.ACTIVE;
    }

    /**
     * Records one of {@code key}'s mobs as dead and reports whether that emptied the encounter.
     * <p>
     * How many mobs the encounter holds comes from its own record, so a mob cannot misreport the size of
     * the room it belonged to and a room whose mobs were placed by an older build cannot be judged at all.
     *
     * @return true only on the death that clears the encounter, so a caller can react once
     */
    public boolean recordKill(long key) {
        Encounter encounter = this.encounters.get(key);

        // No record means no authority over this room: it was never opened here, so it cannot be closed.
        if (encounter == null || encounter.total <= 0 || encounter.killed >= encounter.total) {
            return false;
        }

        encounter.killed++;
        setDirty();
        return encounter.killed >= encounter.total;
    }

    /** Whether every mob the encounter holds has died. Stays true once the encounter has paid out. */
    public boolean isCleared(long key) {
        State state = stateOf(key);
        return state == State.CLEARED || state == State.REWARDED;
    }

    /** Mobs of {@code key} confirmed dead so far. */
    public int killsRecorded(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter == null ? 0 : encounter.killed;
    }

    /** How many mobs {@code key}'s encounter holds, or 0 if it was never opened. */
    public int expectedTotal(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter == null ? 0 : encounter.total;
    }

    /** The dungeon {@code key}'s encounter belongs to, as a packed anchor, or 0 if unknown. */
    public long owningDungeon(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter == null ? 0L : encounter.dungeon;
    }

    /**
     * Marks {@code key}'s reward as paid, and reports whether this call is the one that paid it.
     * <p>
     * The last state in the lifecycle and the only guard against paying twice. Callers record the mark once
     * the reward is really in the world, not before: a chest that had nowhere to go would otherwise leave the
     * room marked as paid for the life of the save, and a reward the player never sees is worse than one
     * placed a second time. A key with no encounter — a boss arena, which is opened by its boss rather than
     * by a garrison — gets a record holding just this mark.
     *
     * @return true only on the first call, so a caller can react once
     */
    public boolean recordReward(long key) {
        Encounter encounter = this.encounters.computeIfAbsent(key, unused -> new Encounter(0L, 0));
        if (encounter.rewarded) {
            return false;
        }

        encounter.rewarded = true;
        setDirty();
        return true;
    }

    /** Whether {@code key}'s reward has already been paid. */
    public boolean isRewarded(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter != null && encounter.rewarded;
    }

    /** How many combat rooms have been cleared across the save. */
    public int clearedCount() {
        int count = 0;
        for (Long key : this.encounters.keySet()) {
            if (isCleared(key)) {
                count++;
            }
        }
        return count;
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
     * Records a dungeon's Final Gate as unsealed.
     * <p>
     * The gate is the one part of the dungeon whose opening used to be reachable from a single event —
     * the death that emptied the last combat room. Anything that made that one death fail to open the gate
     * sealed the dungeon for the life of the save, because a dungeon with every room cleared can never
     * produce another clearing kill. A save carried over from the retired layout arrives in exactly that
     * position: its rooms are restored already cleared, so no clearing kill is ever coming.
     * <p>
     * With the opening written down here instead, it can be safely retried from anywhere — the mark, not
     * the event, is what stops the gate being opened and announced twice.
     *
     * @return true only on the first record, so a caller can react once
     */
    public boolean recordGateOpen(long dungeon) {
        if (!this.gatesOpened.add(dungeon)) {
            return false;
        }

        setDirty();
        return true;
    }

    /** Whether this dungeon's Final Gate has already been unsealed. Permanent: a gate opens once. */
    public boolean isGateOpen(long dungeon) {
        return this.gatesOpened.contains(dungeon);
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

    /**
     * How far through an encounter the dungeon is.
     * <p>
     * Derived from the single {@link Encounter} record rather than stored beside it, so the lifecycle
     * cannot disagree with the counts it is drawn from. Nothing else in the mod keeps a parallel notion of
     * whether a room is finished.
     *
     * <ul>
     *   <li>{@code UNINITIALIZED} — never armed. A player walking in garrisons it.</li>
     *   <li>{@code ACTIVE} — garrisoned, nothing killed yet.</li>
     *   <li>{@code TRACKING} — part killed. This is what the encounter HUD counts against.</li>
     *   <li>{@code CLEARED} — every mob dead. Counts towards the Final Gate.</li>
     *   <li>{@code REWARDED} — its chest has been placed. Still cleared; never paid again.</li>
     * </ul>
     */
    public enum State {
        UNINITIALIZED,
        ACTIVE,
        TRACKING,
        CLEARED,
        REWARDED
    }

    /**
     * One encounter's whole state: which dungeon it belongs to, how many mobs it holds, how many of them
     * have died, and whether it has paid out.
     * <p>
     * Private, and only ever reached through this class's methods, so the lifecycle cannot be advanced
     * from outside without going through a call that marks the save dirty.
     */
    private static final class Encounter {

        /** Packed anchor of the dungeon this encounter belongs to, or 0 for one recorded without it. */
        private final long dungeon;

        /** Mobs actually placed. 0 means the encounter exists only to carry a reward mark. */
        private final int total;

        private int killed;
        private boolean rewarded;

        Encounter(long dungeon, int total) {
            this.dungeon = dungeon;
            this.total = total;
        }
    }
}
