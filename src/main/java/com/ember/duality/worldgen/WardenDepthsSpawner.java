package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.mob.rarity.MobRarity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Stocks a Warden Depths combat room with its garrison on the main server thread.
 * <p>
 * The garrison is fixed: every mob is placed the first time a player enters the room and nothing ever
 * replenishes it, so a room cannot keep producing enemies. Mobs are marked persistent, which keeps them out
 * of the despawn-and-refill cycle normal spawning relies on.
 * <p>
 * Whether a room has been garrisoned is asked of {@link WardenDepthsData}, not of the mobs standing in it.
 * Scanning for live occupants re-garrisoned any room whose defenders had been lured out of it, and could not
 * tell a room that had never been armed from one whose garrison a player had already dealt with.
 * <p>
 * Runs on the main server thread when armed by {@link WardenDepthsCombatTracker}, so entity instantiation,
 * position placement, and NBT stamping happen safely on {@link ServerLevel} without touching worldgen worker
 * threads.
 */
public final class WardenDepthsSpawner {

    /** Packed origin of the room a dungeon mob belongs to. */
    static final String TAG_ROOM = "duality_warden_room";
    /** Marks a mob to be raised to elite when it first joins the level. */
    static final String TAG_CHAMPION = "duality_warden_champion";
    /** Marks a mob already run through Duality's spawn pipeline, so it happens once ever. */
    static final String TAG_FINALIZED = "duality_warden_finalized";
    /** Rarity the room means this mob to be, read back by {@link WardenDepthsCombatTracker}. */
    static final String TAG_FORCED_RARITY = "duality_forced_rarity";

    /** How far from the room centre a mob may be placed, on each horizontal axis. */
    private static final int SCATTER = 6;
    /** Wider horizontal scatter for the 45x45 Cathedral nave. */
    private static final int CATHEDRAL_SCATTER = 14;

    /** Mixed into the room origin so adjacent rooms do not draw near-identical sequences. */
    private static final long SEED_MIX = 0x9E3779B97F4A7C15L;

    private WardenDepthsSpawner() {
    }

    /**
     * Places the garrison for a combat room, once per room for the life of the world.
     * <p>
     * The number of mobs that were really added is what gets recorded as the room's size — not the number
     * rolled. A mob whose type failed to instantiate, or whose corner of the room turned out to be solid,
     * would otherwise be counted towards a total that could never be reached, and the room would stay
     * uncleared forever and hold the Final Gate shut with it.
     */
    public static void populate(ServerLevel level, WardenDepthsPiece piece) {
        BoundingBox room = piece.getBoundingBox();
        WardenDepthTier tier = piece.tier();

        WardenSpawnTable.Wave wave = WardenSpawnTable.forTier(tier);
        if (wave.roster().isEmpty()) {
            return;
        }

        long roomKey = new BlockPos(room.minX(), room.minY(), room.minZ()).asLong();
        WardenDepthsData data = WardenDepthsData.get(level);
        if (data.stateOf(roomKey) != WardenDepthsData.State.UNINITIALIZED) {
            return;
        }

        RandomSource random = RandomSource.create(roomKey * SEED_MIX + tier.threat());
        int rolled = wave.rollCount(random);
        int scatter = piece.roomType() == WardenRoomType.CATHEDRAL ? CATHEDRAL_SCATTER : SCATTER;
        SpawnResult result = spawnWave(level, room, roomKey, tier, wave, random, rolled, scatter, 0);

        if (data.beginEncounter(roomKey, piece.dungeonAnchor().asLong(), result.placedIds.size(), result.placedIds)) {
            Duality.LOGGER.debug("Warden Depths room {} garrisoned with {} mobs ({} champions)",
                    roomKey, result.placedIds.size(), result.champions);
        }
    }

    /**
     * Respawns missing garrison mobs during encounter reconciliation (capped at one retry per room).
     */
    static List<UUID> respawnMissing(ServerLevel level, WardenDepthsPiece piece, int missingCount) {
        if (missingCount <= 0) {
            return List.of();
        }
        BoundingBox room = piece.getBoundingBox();
        WardenDepthTier tier = piece.tier();
        WardenSpawnTable.Wave wave = WardenSpawnTable.forTier(tier);
        if (wave.roster().isEmpty()) {
            return List.of();
        }
        long roomKey = new BlockPos(room.minX(), room.minY(), room.minZ()).asLong();
        RandomSource random = RandomSource.create(roomKey * SEED_MIX ^ level.getGameTime());
        int scatter = piece.roomType() == WardenRoomType.CATHEDRAL ? CATHEDRAL_SCATTER : SCATTER;
        SpawnResult result = spawnWave(level, room, roomKey, tier, wave, random, missingCount, scatter, wave.champions());
        return result.placedIds;
    }

    private static SpawnResult spawnWave(ServerLevel level, BoundingBox room, long roomKey, WardenDepthTier tier,
                                         WardenSpawnTable.Wave wave, RandomSource random,
                                         int targetCount, int scatter, int initialChampions) {
        int centreX = (room.minX() + room.maxX()) / 2;
        int centreZ = (room.minZ() + room.maxZ()) / 2;
        int floorY = room.minY() + 1;
        BlockPos centre = new BlockPos(centreX, floorY, centreZ);

        List<UUID> placedIds = new ArrayList<>(targetCount);
        int champions = initialChampions;

        for (int i = 0; i < targetCount; i++) {
            EntityType<? extends Mob> type = wave.pick(random);
            int dx = random.nextIntBetweenInclusive(-scatter, scatter);
            int dz = random.nextIntBetweenInclusive(-scatter, scatter);
            float yaw = random.nextFloat() * 360.0F;
            MobRarity rarity = rarityFor(tier, random.nextFloat());

            // Somewhere it can actually stand. A mob walled into a room's furniture takes suffocation
            // damage until it dies, which would clear the room without a fight.
            BlockPos spot = WardenDepthsPlacement.openSpot(level, room,
                    new BlockPos(centreX + dx, floorY, centreZ + dz),
                    WardenDepthsPlacement.SEARCH_RADIUS, WardenDepthsPlacement.MOB_CLEARANCE);
            if (spot == null) {
                spot = WardenDepthsPlacement.openSpot(level, room, centre,
                        WardenDepthsPlacement.SEARCH_RADIUS, WardenDepthsPlacement.MOB_CLEARANCE);
            }
            if (spot == null) {
                continue;
            }

            Mob mob = type.create(level);
            if (mob == null) {
                continue;
            }

            mob.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, yaw, 0.0F);
            mob.setPersistenceRequired();

            CompoundTag data0 = mob.getPersistentData();
            data0.putLong(TAG_ROOM, roomKey);
            data0.putInt(TAG_FORCED_RARITY, rarity.ordinal());

            // Champions are the first mobs of a type that has an elite profile to become, counted ONLY after
            // addFreshEntity succeeds so a rejected spawn never consumes a champion slot.
            boolean promoteChampion = champions < wave.champions() && EliteRegistry.isRegistered(type);
            if (promoteChampion) {
                data0.putBoolean(TAG_CHAMPION, true);
            }

            if (!level.addFreshEntity(mob)) {
                continue;
            }
            if (promoteChampion) {
                champions++;
            }
            placedIds.add(mob.getUUID());
        }

        return new SpawnResult(placedIds, champions);
    }

    private record SpawnResult(List<UUID> placedIds, int champions) {
    }

    /**
     * The rarity a room of {@code tier} means a mob to be, from a roll in {@code [0, 1)}.
     * <p>
     * Rare is the floor everywhere: the Depths field no ordinary mobs. Above that the bands climb with
     * depth, and the cathedral is deliberately out of order — its garrison is the castle's fallen host
     * standing between the player and a Legendary boss, so it is Epic-dominated rather than Rare-dominated
     * even though it is the first room in the dungeon.
     */
    private static MobRarity rarityFor(WardenDepthTier tier, float roll) {
        return switch (tier) {
            case ENTRANCE -> roll < 0.75F ? MobRarity.EPIC : MobRarity.RARE;
            case EARLY -> roll < 0.30F ? MobRarity.EPIC : MobRarity.RARE;
            case MID -> roll < 0.70F ? MobRarity.EPIC : MobRarity.RARE;
            case DEEP -> roll < 0.40F ? MobRarity.LEGENDARY : roll < 0.90F ? MobRarity.EPIC : MobRarity.RARE;
            default -> MobRarity.RARE;
        };
    }
}
