package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
    private static final String TAG_MOB_IDS = "MobIds";
    private static final String TAG_RESPAWN_ATTEMPTS = "RespawnAttempts";

    private static final String TAG_ACTIVE_BOSSES = "ActiveBosses";
    private static final String TAG_BOSS_UUID = "BossUuid";
    private static final String TAG_BOSS_LAST_POS = "BossLastPos";

    private static final String TAG_PLAYER_PLACED = "PlayerPlaced";
    private static final String TAG_POSITIONS = "Positions";

    /** Hard cap per dungeon on tracked player-placed block positions. */
    public static final int MAX_PLAYER_PLACED_PER_DUNGEON = 4096;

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
    /** Arena origins with a currently persisted live/unloaded boss record. */
    private final Map<Long, BossRecord> activeBosses = new HashMap<>();
    /** Dungeon origins -> packed block positions placed by players inside that dungeon. */
    private final Map<Long, Set<Long>> playerPlacedBlocks = new HashMap<>();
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
            int total = Math.max(0, entry.getInt(TAG_TOTAL));
            int killed = Math.max(0, entry.getInt(TAG_KILLED));
            if (total > 0 && killed > total) {
                killed = total;
            }
            Encounter encounter = new Encounter(entry.getLong(TAG_DUNGEON), total);
            encounter.killed = killed;
            encounter.rewarded = entry.getBoolean(TAG_REWARDED);
            encounter.respawnAttempts = Math.max(0, entry.getInt(TAG_RESPAWN_ATTEMPTS));
            ListTag mobTags = entry.getList(TAG_MOB_IDS, Tag.TAG_STRING);
            for (int m = 0; m < mobTags.size(); m++) {
                UUID parsed = safeParseUuid(mobTags.getString(m));
                if (parsed != null && !encounter.mobIds.contains(parsed)) {
                    encounter.mobIds.add(parsed);
                }
            }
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

        ListTag bossTags = tag.getList(TAG_ACTIVE_BOSSES, Tag.TAG_COMPOUND);
        for (int i = 0; i < bossTags.size(); i++) {
            CompoundTag entry = bossTags.getCompound(i);
            UUID uuid = safeParseUuid(entry.getString(TAG_BOSS_UUID));
            if (uuid != null) {
                data.activeBosses.put(entry.getLong(TAG_KEY),
                        new BossRecord(uuid, entry.getLong(TAG_BOSS_LAST_POS)));
            }
        }

        ListTag placedTags = tag.getList(TAG_PLAYER_PLACED, Tag.TAG_COMPOUND);
        for (int i = 0; i < placedTags.size(); i++) {
            CompoundTag entry = placedTags.getCompound(i);
            long dungeonKey = entry.getLong(TAG_DUNGEON);
            long[] positions = entry.getLongArray(TAG_POSITIONS);
            if (positions.length > 0) {
                Set<Long> set = new HashSet<>(Math.min(positions.length, MAX_PLAYER_PLACED_PER_DUNGEON));
                for (long packed : positions) {
                    if (set.size() >= MAX_PLAYER_PLACED_PER_DUNGEON) {
                        break;
                    }
                    set.add(packed);
                }
                data.playerPlacedBlocks.put(dungeonKey, set);
            }
        }

        return data;
    }

    private static UUID safeParseUuid(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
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
            entry.putInt(TAG_RESPAWN_ATTEMPTS, encounter.respawnAttempts);
            if (!encounter.mobIds.isEmpty()) {
                ListTag mobTags = new ListTag();
                for (UUID mobId : encounter.mobIds) {
                    mobTags.add(StringTag.valueOf(mobId.toString()));
                }
                entry.put(TAG_MOB_IDS, mobTags);
            }
            encounterTags.add(entry);
        });
        tag.put(TAG_ENCOUNTERS, encounterTags);
        tag.putLongArray(TAG_BOSSES, this.bossesDefeated.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_GATES, this.gatesOpened.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray(TAG_AWAKENED, this.awakened.stream().mapToLong(Long::longValue).toArray());
        tag.putLong(TAG_LAST_AWAKENING, this.lastAwakening);

        ListTag bossTags = new ListTag();
        this.activeBosses.forEach((arenaKey, record) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_KEY, arenaKey);
            entry.putString(TAG_BOSS_UUID, record.uuid.toString());
            entry.putLong(TAG_BOSS_LAST_POS, record.lastPos);
            bossTags.add(entry);
        });
        tag.put(TAG_ACTIVE_BOSSES, bossTags);

        ListTag placedTags = new ListTag();
        this.playerPlacedBlocks.forEach((dungeonKey, positions) -> {
            if (positions.isEmpty()) {
                return;
            }
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_DUNGEON, dungeonKey);
            entry.putLongArray(TAG_POSITIONS, positions.stream().mapToLong(Long::longValue).toArray());
            placedTags.add(entry);
        });
        tag.put(TAG_PLAYER_PLACED, placedTags);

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
        return beginEncounter(key, dungeon, placed, List.of());
    }

    /**
     * Opens an encounter with its actually placed mob count and the UUIDs of the spawned garrison mobs.
     *
     * @return true only when this call opened the encounter, so a caller can react once
     */
    public boolean beginEncounter(long key, long dungeon, int placed, List<UUID> mobIds) {
        // Nothing was placed, so there is nothing to clear: leave the encounter unopened rather than
        // recording a room that would read as finished the moment it was looked at.
        if (placed <= 0 || this.encounters.containsKey(key)) {
            return false;
        }

        Encounter encounter = new Encounter(dungeon, placed);
        if (mobIds != null) {
            for (UUID id : mobIds) {
                if (id != null && !encounter.mobIds.contains(id)) {
                    encounter.mobIds.add(id);
                }
            }
        }
        this.encounters.put(key, encounter);
        setDirty();
        return true;
    }

    /** Returns an immutable snapshot of active tracked mob UUIDs for {@code key}. */
    public List<UUID> mobIdsOf(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(encounter.mobIds));
    }

    /** Replaces the active tracked mob UUID list for {@code key}. */
    public void replaceMobIds(long key, List<UUID> ids) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null) {
            return;
        }
        encounter.mobIds.clear();
        if (ids != null) {
            for (UUID id : ids) {
                if (id != null && !encounter.mobIds.contains(id)) {
                    encounter.mobIds.add(id);
                }
            }
        }
        setDirty();
    }

    /** Updates tracked mob identity when a garrison mob converts (e.g. zombie -> drowned). */
    public void replaceMobId(long key, UUID oldId, UUID newId) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null || newId == null) {
            return;
        }
        boolean changed = false;
        if (oldId != null) {
            changed = encounter.mobIds.remove(oldId);
        }
        if (!encounter.mobIds.contains(newId)) {
            encounter.mobIds.add(newId);
            changed = true;
        }
        if (changed) {
            setDirty();
        }
    }

    /** How many missing-mob respawn retries have already been attempted for {@code key}. */
    public int respawnAttempts(long key) {
        Encounter encounter = this.encounters.get(key);
        return encounter == null ? 0 : encounter.respawnAttempts;
    }

    /** Increments and persists the missing-mob respawn attempt counter for {@code key}. */
    public int incrementRespawnAttempts(long key) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null) {
            return 0;
        }
        encounter.respawnAttempts++;
        setDirty();
        return encounter.respawnAttempts;
    }

    /**
     * Credits {@code count} vanished mobs as killed (clamped to {@code total}) so a room can never
     * deadlock after a discard/despawn/capped retry.
     *
     * @return true only if this call transitioned the encounter to cleared
     */
    public boolean creditKills(long key, int count) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null || count <= 0 || encounter.total <= 0 || encounter.killed >= encounter.total) {
            return false;
        }
        encounter.killed = Math.min(encounter.total, encounter.killed + count);
        if (encounter.killed >= encounter.total) {
            encounter.mobIds.clear();
        }
        setDirty();
        return encounter.killed >= encounter.total;
    }

    /**
     * Completes an active room immediately (e.g. under {@code Difficulty.PEACEFUL}), clearing tracked UUIDs.
     *
     * @return true only if this call transitioned the encounter to cleared
     */
    public boolean forceClear(long key) {
        Encounter encounter = this.encounters.get(key);
        if (encounter == null || encounter.total <= 0 || encounter.killed >= encounter.total) {
            return false;
        }
        encounter.killed = encounter.total;
        encounter.mobIds.clear();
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
        return recordKill(key, null);
    }

    /**
     * Records one of {@code key}'s mobs as dead, removes its UUID from tracking, and reports whether
     * that emptied the encounter.
     */
    public boolean recordKill(long key, UUID mobId) {
        Encounter encounter = this.encounters.get(key);

        // No record means no authority over this room: it was never opened here, so it cannot be closed.
        if (encounter == null || encounter.total <= 0 || encounter.killed >= encounter.total) {
            return false;
        }

        if (mobId != null) {
            encounter.mobIds.remove(mobId);
        }
        encounter.killed++;
        if (encounter.killed >= encounter.total) {
            encounter.mobIds.clear();
        }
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
        this.activeBosses.remove(arena);
        if (!this.bossesDefeated.add(arena)) {
            return false;
        }

        setDirty();
        return true;
    }

    /** Persists the live boss UUID and its last known world position for chunk-unload duplicate protection. */
    public void recordActiveBoss(long arena, UUID bossUuid, BlockPos pos) {
        if (bossUuid == null || pos == null) {
            return;
        }
        this.activeBosses.put(arena, new BossRecord(bossUuid, pos.asLong()));
        setDirty();
    }

    /** Updates the last known position of a persisted arena boss when seen alive in a loaded chunk. */
    public void updateActiveBossPos(long arena, BlockPos pos) {
        BossRecord record = this.activeBosses.get(arena);
        if (record == null || pos == null) {
            return;
        }
        long packed = pos.asLong();
        if (record.lastPos != packed) {
            record.lastPos = packed;
            setDirty();
        }
    }

    /** Clears the persisted active boss record for {@code arena}. */
    public void clearActiveBoss(long arena) {
        if (this.activeBosses.remove(arena) != null) {
            setDirty();
        }
    }

    /** Returns the persisted active boss UUID for {@code arena}, or null. */
    public UUID activeBossUuid(long arena) {
        BossRecord record = this.activeBosses.get(arena);
        return record == null ? null : record.uuid;
    }

    /** Returns the persisted last known world position of {@code arena}'s boss, or null. */
    public BlockPos activeBossLastPos(long arena) {
        BossRecord record = this.activeBosses.get(arena);
        return record == null ? null : BlockPos.of(record.lastPos);
    }

    /** Records a player-placed block inside {@code dungeon}, capped at {@link #MAX_PLAYER_PLACED_PER_DUNGEON}. */
    public boolean recordPlayerPlaced(long dungeon, BlockPos pos) {
        if (pos == null) {
            return false;
        }
        Set<Long> set = this.playerPlacedBlocks.computeIfAbsent(dungeon, unused -> new HashSet<>());
        if (set.size() >= MAX_PLAYER_PLACED_PER_DUNGEON || !set.add(pos.asLong())) {
            return false;
        }
        setDirty();
        return true;
    }

    /** Whether {@code pos} was placed by a player inside {@code dungeon}. */
    public boolean isPlayerPlaced(long dungeon, BlockPos pos) {
        if (pos == null) {
            return false;
        }
        Set<Long> set = this.playerPlacedBlocks.get(dungeon);
        return set != null && set.contains(pos.asLong());
    }

    /** Removes {@code pos} from {@code dungeon}'s player-placed record when broken. */
    public boolean removePlayerPlaced(long dungeon, BlockPos pos) {
        if (pos == null) {
            return false;
        }
        Set<Long> set = this.playerPlacedBlocks.get(dungeon);
        if (set == null || !set.remove(pos.asLong())) {
            return false;
        }
        if (set.isEmpty()) {
            this.playerPlacedBlocks.remove(dungeon);
        }
        setDirty();
        return true;
    }

    /** Number of tracked player-placed blocks inside {@code dungeon}. */
    public int playerPlacedCount(long dungeon) {
        Set<Long> set = this.playerPlacedBlocks.get(dungeon);
        return set == null ? 0 : set.size();
    }

    /** Whether this arena's boss has been killed. A beaten arena stays beaten unless re-awakened. */
    public boolean isBossDefeated(long arena) {
        return this.bossesDefeated.contains(arena);
    }

    /** Clears the defeated mark so players can rematch the Warden Dragon via Echo Core / Warden Heart. */
    public boolean clearBossDefeated(long arena) {
        boolean removed = this.bossesDefeated.remove(arena);
        if (removed) {
            setDirty();
        }
        return removed;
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

        private final List<UUID> mobIds = new ArrayList<>();
        private int respawnAttempts;
        private int killed;
        private boolean rewarded;

        Encounter(long dungeon, int total) {
            this.dungeon = dungeon;
            this.total = total;
        }
    }

    private static final class BossRecord {
        private final UUID uuid;
        private long lastPos;

        BossRecord(UUID uuid, long lastPos) {
            this.uuid = uuid;
            this.lastPos = lastPos;
        }
    }
}
