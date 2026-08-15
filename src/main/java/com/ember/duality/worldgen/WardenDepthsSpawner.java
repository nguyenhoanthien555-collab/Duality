package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/**
 * Stocks a Warden Depths combat room with its garrison on the main server thread.
 * <p>
 * The garrison is fixed: every mob is placed when a player enters the room and nothing ever replenishes it,
 * so a room cannot keep producing enemies. Mobs are marked persistent, which keeps them out of the
 * despawn-and-refill cycle normal spawning relies on.
 * <p>
 * Runs on the main server thread when armed by {@link WardenDepthsCombatTracker}, so entity instantiation,
 * position placement, and NBT stamping happen safely on {@link ServerLevel} without touching worldgen worker threads.
 */
public final class WardenDepthsSpawner {

    /** Packed origin of the room a dungeon mob belongs to. */
    static final String TAG_ROOM = "duality_warden_room";
    /** How many mobs that room spawned, so clearing it can be recognised from any one of them. */
    static final String TAG_ROOM_TOTAL = "duality_warden_room_total";
    /** Marks a mob to be raised to elite when it first joins the level. */
    static final String TAG_CHAMPION = "duality_warden_champion";
    /** Marks a mob already run through Duality's spawn pipeline, so it happens once ever. */
    static final String TAG_FINALIZED = "duality_warden_finalized";

    /** How far from the room centre a mob may be placed, on each horizontal axis. */
    private static final int SCATTER = 3;

    /** Mixed into the room origin so adjacent rooms do not draw near-identical sequences. */
    private static final long SEED_MIX = 0x9E3779B97F4A7C15L;

    private WardenDepthsSpawner() {
    }

    /**
     * Places the garrison for the combat room bounded by {@code room}.
     * <p>
     * Executed on the main server thread when a player walks into the room. Checks if the room has
     * already been cleared or already populated before placing entities.
     */
    public static void populate(ServerLevel level, BoundingBox room, WardenDepthTier tier) {
        WardenSpawnTable.Wave wave = WardenSpawnTable.forTier(tier);
        if (wave.roster().isEmpty()) {
            return;
        }

        long roomKey = new BlockPos(room.minX(), room.minY(), room.minZ()).asLong();
        if (WardenDepthsData.get(level).isCleared(roomKey)) {
            return;
        }

        // Avoid double-populating an already populated room
        if (!level.getEntitiesOfClass(Mob.class, AABB.of(room),
                mob -> mob.getPersistentData().contains(TAG_ROOM) && mob.getPersistentData().getLong(TAG_ROOM) == roomKey).isEmpty()) {
            return;
        }

        int centreX = (room.minX() + room.maxX()) / 2;
        int centreZ = (room.minZ() + room.maxZ()) / 2;
        int floorY = room.minY() + 1;
        BlockPos centre = new BlockPos(centreX, floorY, centreZ);

        RandomSource random = RandomSource.create(roomKey * SEED_MIX + tier.threat());
        int count = wave.rollCount(random);

        for (int i = 0; i < count; i++) {
            EntityType<? extends Mob> type = wave.pick(random);
            int dx = random.nextIntBetweenInclusive(-SCATTER, SCATTER);
            int dz = random.nextIntBetweenInclusive(-SCATTER, SCATTER);
            float yaw = random.nextFloat() * 360.0F;

            Mob mob = type.create(level);
            if (mob == null) {
                continue;
            }

            BlockPos spot = new BlockPos(centreX + dx, floorY, centreZ + dz);
            if (!room.isInside(spot)) {
                spot = centre;
            }

            mob.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, yaw, 0.0F);
            mob.setPersistenceRequired();

            CompoundTag data = mob.getPersistentData();
            data.putLong(TAG_ROOM, roomKey);
            data.putInt(TAG_ROOM_TOTAL, count);
            if (i < wave.champions()) {
                data.putBoolean(TAG_CHAMPION, true);
            }

            level.addFreshEntity(mob);
        }
    }
}
