package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the Warden Depths progression record: the single place a dungeon's progress is written down.
 * <p>
 * {@link WardenDepthsData} is a plain {@code SavedData} holding nothing but numbers, so the whole lifecycle can
 * be driven here without a server — the object under test is the same one the runtime asks about clears,
 * rewards, bosses and gates, and the NBT it is reloaded from is the NBT the save file holds.
 * <p>
 * What is deliberately <em>not</em> tested here is the event wiring that calls into it. That needs a
 * {@code ServerLevel}, real entities and a real player, so those paths are verified against a running server
 * rather than against stand-ins that would only prove the stand-ins agree with each other.
 * <p>
 * Every test below is a regression. The defect each one catches is named in its own javadoc.
 */
public class WardenDepthsProgressTest {

    /** Packed anchor of a dungeon, which is the identity its Final Gate is recorded under. */
    private static final long DUNGEON = new BlockPos(-672, 64, -1920).asLong();

    /** Two combat rooms, keyed the way {@code WardenDepthsSpawner} keys them: the box minimum. */
    private static final long ROOM_A = new BlockPos(-687, 28, -1803).asLong();
    private static final long ROOM_B = new BlockPos(-687, 28, -1779).asLong();

    /** The final chamber, whose key is both its arena identity and the key its reward is marked under. */
    private static final long ARENA = new BlockPos(-661, -2, -1587).asLong();

    /** The on-disk name the retired layout wrote its cleared rooms under. Read by the migration path. */
    private static final String LEGACY_TAG_CLEARED = "Cleared";

    /** Saves and reloads, so an assertion after this one is an assertion about what survives a restart. */
    private static WardenDepthsData roundTrip(WardenDepthsData data) {
        return WardenDepthsData.load(data.save(new CompoundTag()));
    }

    /** Arms a room and kills everything in it, leaving it CLEARED and unpaid. */
    private static WardenDepthsData clearedRoom(long key, int garrison) {
        WardenDepthsData data = new WardenDepthsData();
        assertTrue(data.beginEncounter(key, DUNGEON, garrison), "the room should open on the first arming");
        for (int i = 0; i < garrison; i++) {
            data.recordKill(key);
        }
        assertEquals(WardenDepthsData.State.CLEARED, data.stateOf(key), "every mob is dead, so it is cleared");
        return data;
    }

    /**
     * The Final Gate is unsealed once and announced once.
     * <p>
     * The regression: opening the gate used to be reachable from exactly one event — the death that emptied the
     * last combat room — and nothing recorded that it had happened. Now that any player tick may ask, this mark
     * is the only thing standing between a dungeon and its gate being re-cleared and re-announced every second
     * for as long as someone stands in a finished room.
     */
    @Test
    void finalGateOpensOnceAndStaysOpen() {
        WardenDepthsData data = new WardenDepthsData();

        assertFalse(data.isGateOpen(DUNGEON), "a dungeon nobody has finished has no gate open");
        assertTrue(data.recordGateOpen(DUNGEON), "the first record is the one that opens and announces it");
        assertFalse(data.recordGateOpen(DUNGEON), "a second ask must not reopen it or announce it again");
        assertTrue(data.isGateOpen(DUNGEON), "and it stays open");
        assertFalse(data.isGateOpen(ROOM_A), "another origin's gate is not this dungeon's gate");
    }

    /**
     * An opened gate is still open after a restart.
     * <p>
     * The regression this guards is a half-wired tag: a mark written by {@code save} but never read back by
     * {@code load} reads as unopened on every load, so the seal is cleared again — harmless in itself, since it
     * is already air — and "The Final Gate has opened!" is announced to everyone in the dungeon once a second
     * from the moment they log in.
     */
    @Test
    void openGateSurvivesRestart() {
        WardenDepthsData data = new WardenDepthsData();
        data.recordGateOpen(DUNGEON);

        WardenDepthsData reloaded = roundTrip(data);

        assertTrue(reloaded.isGateOpen(DUNGEON), "the gate must not re-open itself after a restart");
        assertFalse(reloaded.recordGateOpen(DUNGEON), "so nothing announces it a second time");
    }

    /**
     * A save carried over from the retired layout can still open its gate.
     * <p>
     * This is the case that made the gate mark necessary rather than merely tidy. The migration restores a
     * cleared room as an encounter of one that is already finished, so a save whose rooms were cleared under the
     * old build arrives with every combat room done and no mob left alive anywhere. The gate used to be opened
     * only by the kill that emptied a room, and as the assertions below show, no such kill can ever be recorded
     * again: the dungeon was permanently unfinishable, with its last room cleared and its gate shut.
     */
    @Test
    void migratedSaveCanStillOpenItsGate() {
        CompoundTag legacy = new CompoundTag();
        legacy.putLongArray(LEGACY_TAG_CLEARED, new long[]{ROOM_A, ROOM_B});

        WardenDepthsData data = WardenDepthsData.load(legacy);

        assertTrue(data.isCleared(ROOM_A), "a room cleared under the old build is still cleared");
        assertTrue(data.isCleared(ROOM_B), "and so is the other one");
        assertFalse(data.recordKill(ROOM_A), "its garrison is long dead, so no kill can ever be recorded again");
        assertFalse(data.recordKill(ROOM_B), "which is why nothing driven by a kill could open this gate");

        assertFalse(data.isGateOpen(DUNGEON), "the migration knows nothing about gates");
        assertTrue(data.recordGateOpen(DUNGEON), "so the gate must be openable without one more kill");
    }

    /**
     * A cleared room stays cleared, and nothing can push it back.
     * <p>
     * The regression: a room that could be re-armed or re-counted would drop back to ACTIVE, take the Final
     * Gate's count with it, and re-garrison a room the player has already fought through. The state is derived
     * from one record, so this holds the derivation as well as the record.
     */
    @Test
    void clearedRoomNeverGoesBackwards() {
        WardenDepthsData data = clearedRoom(ROOM_A, 3);

        assertFalse(data.recordKill(ROOM_A), "an extra death cannot count against a room that is already empty");
        assertFalse(data.beginEncounter(ROOM_A, DUNGEON, 5), "and the room cannot be garrisoned a second time");
        assertEquals(3, data.expectedTotal(ROOM_A), "its size is what was really placed, not what was re-rolled");
        assertEquals(3, data.killsRecorded(ROOM_A), "and its count cannot run past its size");
        assertEquals(WardenDepthsData.State.CLEARED, roundTrip(data).stateOf(ROOM_A), "cleared across a restart");
    }

    /**
     * A room's reward is paid at most once, however many times it is asked for.
     * <p>
     * The retry that now runs while a player stands in a cleared room is what makes this load-bearing: paying a
     * room used to be reachable only from the emptying kill, so a chest that had nowhere to go was never placed
     * again, and the room owed a reward for the life of the save. Asking every second is only safe because the
     * mark answers the second ask.
     */
    @Test
    void roomRewardIsPaidAtMostOnce() {
        WardenDepthsData data = clearedRoom(ROOM_A, 2);

        assertFalse(data.isRewarded(ROOM_A), "a cleared room has not been paid yet — that is the retry's cue");
        assertTrue(data.recordReward(ROOM_A), "the first payment is the one that counts");
        assertFalse(data.recordReward(ROOM_A), "and no later tick can pay it again");
        assertEquals(WardenDepthsData.State.REWARDED, data.stateOf(ROOM_A), "which is the end of the lifecycle");

        WardenDepthsData reloaded = roundTrip(data);
        assertEquals(WardenDepthsData.State.REWARDED, reloaded.stateOf(ROOM_A), "still paid after a restart");
        assertTrue(reloaded.isCleared(ROOM_A), "and a paid room is still a cleared room for the gate's count");
        assertFalse(reloaded.recordReward(ROOM_A), "so a returning player cannot collect it twice");
    }

    /**
     * A beaten arena can still be paid, and only once.
     * <p>
     * These two marks are separate on purpose, and the pair below is the state the final chamber is in when its
     * boss died but its chest could not be placed: beaten, unpaid. That used to be a permanent dead end, because
     * a beaten arena never raises another boss and the payment hung off the boss's death. It is now retried
     * while a player stands in the chamber, which needs the reward mark to be the thing that stops a second
     * chest — not the death.
     */
    @Test
    void beatenArenaCanStillBePaidOnce() {
        WardenDepthsData data = new WardenDepthsData();

        assertTrue(data.recordBossDefeat(ARENA), "the boss falls once");
        assertFalse(data.recordBossDefeat(ARENA), "and a second Warden dying there cannot beat it again");
        assertTrue(data.isBossDefeated(ARENA), "so the arena never raises another");
        assertFalse(data.isRewarded(ARENA), "beaten but unpaid: exactly what the retry looks for");

        assertTrue(data.recordReward(ARENA), "and the retry can still pay it");
        assertFalse(data.recordReward(ARENA), "once");

        WardenDepthsData reloaded = roundTrip(data);
        assertTrue(reloaded.isBossDefeated(ARENA), "both marks survive a restart");
        assertTrue(reloaded.isRewarded(ARENA), "so the chamber is not paid a second time on the next login");
    }

    /**
     * An arena whose defeat was never recorded is still there to be fought.
     * <p>
     * This is the property {@code WardenDepthsBossController.onBossDeath} now depends on: it resolves the arena
     * before writing the mark, and returns without writing it when the arena cannot be resolved. Spending the
     * mark first meant a death whose consequence was never applied — the descent left sealed, or the final chest
     * never placed — with the arena permanently unable to raise the boss that would apply it.
     */
    @Test
    void unrecordedDefeatLeavesTheArenaArmable() {
        WardenDepthsData data = new WardenDepthsData();

        assertFalse(data.isBossDefeated(ARENA), "nothing recorded, so nothing blocks the next arming");
        assertEquals(0, data.expectedTotal(ARENA), "an arena has no garrison of its own to wait on");
        assertEquals(WardenDepthsData.State.UNINITIALIZED, data.stateOf(ARENA), "and no encounter record");

        assertTrue(data.recordBossDefeat(ARENA), "and the mark is still available for the fight that lands");
    }

    /**
     * A room that was armed but never fought is not cleared, and does not open anything.
     * <p>
     * Guards the far side of the same derivation: the gate counts cleared rooms, so a room that reads as cleared
     * while its garrison is alive would open the way to the final boss early.
     */
    @Test
    void armedRoomIsNotCleared() {
        WardenDepthsData data = new WardenDepthsData();
        data.beginEncounter(ROOM_B, DUNGEON, 4);

        assertEquals(WardenDepthsData.State.ACTIVE, data.stateOf(ROOM_B), "armed, nothing killed yet");
        assertFalse(data.isCleared(ROOM_B), "so it does not count towards the gate");

        assertFalse(data.recordKill(ROOM_B), "the first three deaths do not empty it");
        assertFalse(data.recordKill(ROOM_B));
        assertFalse(data.recordKill(ROOM_B));
        assertEquals(WardenDepthsData.State.TRACKING, data.stateOf(ROOM_B), "part killed, and counted");
        assertFalse(data.isCleared(ROOM_B), "still not cleared with one left standing");

        assertTrue(data.recordKill(ROOM_B), "the fourth is the one that clears it");
        assertTrue(data.isCleared(ROOM_B), "and only now does it count towards the gate");
    }

    /**
     * A room whose garrison could not be placed at all is left unopened, not left finished.
     * <p>
     * The regression: recording an encounter of nothing would read as cleared the moment it was looked at — a
     * room that fielded no mobs would pay a chest and count towards the Final Gate without a fight.
     */
    @Test
    void roomThatPlacedNothingIsNotAnEncounter() {
        WardenDepthsData data = new WardenDepthsData();

        assertFalse(data.beginEncounter(ROOM_A, DUNGEON, 0), "nothing was placed, so nothing was opened");
        assertEquals(WardenDepthsData.State.UNINITIALIZED, data.stateOf(ROOM_A), "it is still waiting to be armed");
        assertFalse(data.isCleared(ROOM_A), "and it cannot be mistaken for a room that has been fought through");
        assertTrue(data.beginEncounter(ROOM_A, DUNGEON, 6), "so the next player to walk in garrisons it properly");
    }

    @Test
    void activeMobIdsAndRespawnAttemptsPersistAndReconcile() {
        UUID mob1 = UUID.randomUUID();
        UUID mob2 = UUID.randomUUID();
        UUID mob3 = UUID.randomUUID();
        WardenDepthsData data = new WardenDepthsData();

        assertTrue(data.beginEncounter(ROOM_A, DUNGEON, 2, List.of(mob1, mob2)));
        assertEquals(List.of(mob1, mob2), data.mobIdsOf(ROOM_A));

        data.replaceMobId(ROOM_A, mob2, mob3);
        assertEquals(List.of(mob1, mob3), data.mobIdsOf(ROOM_A));
        assertEquals(1, data.incrementRespawnAttempts(ROOM_A));

        WardenDepthsData reloaded = roundTrip(data);
        assertEquals(List.of(mob1, mob3), reloaded.mobIdsOf(ROOM_A));
        assertEquals(1, reloaded.respawnAttempts(ROOM_A));

        assertFalse(reloaded.recordKill(ROOM_A, mob1));
        assertEquals(List.of(mob3), reloaded.mobIdsOf(ROOM_A));
        assertTrue(reloaded.creditKills(ROOM_A, 1));
        assertTrue(reloaded.isCleared(ROOM_A));
        assertTrue(reloaded.mobIdsOf(ROOM_A).isEmpty());
    }

    @Test
    void forceClearCompletesActiveRoomForPeaceful() {
        WardenDepthsData data = new WardenDepthsData();
        data.beginEncounter(ROOM_B, DUNGEON, 4, List.of(UUID.randomUUID(), UUID.randomUUID()));

        assertTrue(data.forceClear(ROOM_B));
        assertEquals(4, data.killsRecorded(ROOM_B));
        assertTrue(data.isCleared(ROOM_B));
        assertTrue(data.mobIdsOf(ROOM_B).isEmpty());
        assertFalse(data.forceClear(ROOM_B));
    }

    @Test
    void corruptNegativeNbtValuesAreClampedWithoutThrowing() {
        CompoundTag root = new CompoundTag();
        ListTag encounters = new ListTag();
        CompoundTag bad = new CompoundTag();
        bad.putLong("Key", ROOM_A);
        bad.putLong("Dungeon", DUNGEON);
        bad.putInt("Total", -5);
        bad.putInt("Killed", -3);
        bad.putInt("RespawnAttempts", -2);
        ListTag mobIds = new ListTag();
        mobIds.add(StringTag.valueOf("not-a-uuid"));
        mobIds.add(StringTag.valueOf(""));
        bad.put("MobIds", mobIds);
        encounters.add(bad);
        root.put("Encounters", encounters);

        ListTag bosses = new ListTag();
        CompoundTag badBoss = new CompoundTag();
        badBoss.putLong("Key", ARENA);
        badBoss.putString("BossUuid", "corrupt");
        bosses.add(badBoss);
        root.put("ActiveBosses", bosses);

        WardenDepthsData loaded = WardenDepthsData.load(root);
        assertEquals(0, loaded.expectedTotal(ROOM_A));
        assertEquals(0, loaded.killsRecorded(ROOM_A));
        assertEquals(0, loaded.respawnAttempts(ROOM_A));
        assertTrue(loaded.mobIdsOf(ROOM_A).isEmpty());
        assertNull(loaded.activeBossUuid(ARENA));
    }

    @Test
    void activeBossUuidAndLastPosSurviveReloadAndClearOnDefeat() {
        UUID dragonId = UUID.randomUUID();
        BlockPos pos = new BlockPos(-600, 10, -1520);
        WardenDepthsData data = new WardenDepthsData();
        data.recordActiveBoss(ARENA, dragonId, pos);

        WardenDepthsData reloaded = roundTrip(data);
        assertEquals(dragonId, reloaded.activeBossUuid(ARENA));
        assertEquals(pos, reloaded.activeBossLastPos(ARENA));

        BlockPos moved = pos.offset(24, 0, 12);
        reloaded.updateActiveBossPos(ARENA, moved);
        assertEquals(moved, roundTrip(reloaded).activeBossLastPos(ARENA));

        assertTrue(reloaded.recordBossDefeat(ARENA));
        assertNull(reloaded.activeBossUuid(ARENA));
        assertNull(reloaded.activeBossLastPos(ARENA));
    }

    @Test
    void playerPlacedBlocksPersistRemoveAndRespectCap() {
        WardenDepthsData data = new WardenDepthsData();
        BlockPos shulker = new BlockPos(-680, 30, -1790);

        assertTrue(data.recordPlayerPlaced(DUNGEON, shulker));
        assertFalse(data.recordPlayerPlaced(DUNGEON, shulker));
        assertTrue(data.isPlayerPlaced(DUNGEON, shulker));

        WardenDepthsData reloaded = roundTrip(data);
        assertTrue(reloaded.isPlayerPlaced(DUNGEON, shulker));
        assertTrue(reloaded.removePlayerPlaced(DUNGEON, shulker));
        assertFalse(reloaded.isPlayerPlaced(DUNGEON, shulker));

        for (int i = 0; i < WardenDepthsData.MAX_PLAYER_PLACED_PER_DUNGEON; i++) {
            assertTrue(reloaded.recordPlayerPlaced(DUNGEON, new BlockPos(i, 40, 0)));
        }
        assertFalse(reloaded.recordPlayerPlaced(DUNGEON, new BlockPos(99999, 40, 0)));
        assertEquals(WardenDepthsData.MAX_PLAYER_PLACED_PER_DUNGEON, reloaded.playerPlacedCount(DUNGEON));
    }
}
