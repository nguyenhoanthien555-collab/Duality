package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Raises and retires the Warden Depths boss encounter.
 * <p>
 * The arena is built by {@link WardenDepthsPiece} at generation, but its boss is not: a Warden left
 * standing in an ungenerated-into dungeon digs itself away a minute after the chunk starts ticking.
 * The encounter is armed instead when a player is actually standing in the arena, which is also what
 * ties it to that arena rather than to the world at large.
 * <p>
 * Where the arena is comes from worldgen itself — the level's structure manager is asked which Warden
 * Depths piece a player is in, so nothing here keeps a second copy of the dungeon's geometry. The boss
 * that gets placed is the vanilla Warden, which {@code WardenBossHandler} already bridges into the Boss
 * Framework; no boss entity, profile, or AI is defined or altered here.
 * <p>
 * The boss is raised at most once per arena visit and never again once beaten:
 * <ul>
 *   <li>a beaten arena is recorded in {@link WardenDepthsData} and skipped forever after;</li>
 *   <li>an arena whose boss is already alive is skipped, so ticks and reloads cannot stack bosses;</li>
 *   <li>an arena the boss abandoned re-arms on the next visit, so the dungeon stays completable.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDepthsBossController {

    /** Packed origin of the arena a dungeon boss belongs to. Its encounter identity. */
    static final String TAG_ARENA = "duality_warden_arena";

    /** Ticks between arena checks for one player. Position only matters at walking resolution. */
    private static final int CHECK_INTERVAL = 20;

    /** Mixed into the arena origin for the low half of its encounter id. */
    private static final long ENCOUNTER_MIX = 0x9E3779B97F4A7C15L;

    private WardenDepthsBossController() {
    }

    /**
     * Arms the arena a player has walked into.
     * <p>
     * Throttled, and does nothing at all unless the player is inside a Warden Depths boss piece, so the
     * cost anywhere else in the world is one structure lookup a second.
     */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || player.isSpectator()) {
            return;
        }
        if (player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        BoundingBox arena = arenaAt(level, player.blockPosition());
        if (arena != null) {
            arm(level, arena);
        }
    }

    /**
     * The boss arena containing {@code pos}, or null.
     * <p>
     * Reads the dungeon's own pieces rather than a separate registry of arenas: the structure's pieces are
     * saved with the world and already know which room is which, so this cannot fall out of step with what
     * was actually generated.
     */
    private static BoundingBox arenaAt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager()
                .getStructureWithPieceAt(pos, ModStructures.WARDEN_DEPTHS_KEY);

        if (!start.isValid()) {
            return null;
        }

        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof WardenDepthsPiece room
                    && (room.roomType() == WardenRoomType.BOSS || room.roomType() == WardenRoomType.ABYSSAL_ARENA)
                    && room.getBoundingBox().isInside(pos)) {
                return room.getBoundingBox();
            }
        }

        return null;
    }

    /**
     * Places the arena's boss, unless the arena is already beaten or already occupied.
     * <p>
     * The occupancy test looks for a Warden stamped with this arena inside the arena itself, which is what
     * makes arming idempotent across repeat ticks and across a reload — the boss is a persistent entity
     * saved with its chunk, so a returning player finds the one that is already there.
     */
    private static void arm(ServerLevel level, BoundingBox arena) {
        long key = keyOf(arena);

        if (WardenDepthsData.get(level).isBossDefeated(key)) {
            return;
        }
        if (!level.getEntities(EntityType.WARDEN, AABB.of(arena), boss -> belongsTo(boss, key)).isEmpty()) {
            return;
        }

        BlockPos centre = new BlockPos(
                (arena.minX() + arena.maxX()) / 2,
                arena.minY() + 1,
                (arena.minZ() + arena.maxZ()) / 2);

        Warden boss = EntityType.WARDEN.create(level);
        if (boss == null) {
            return;
        }

        boss.moveTo(centre.getX() + 0.5D, centre.getY(), centre.getZ() + 0.5D, 0.0F, 0.0F);
        // TRIGGERED is vanilla's summoned-Warden path: it emerges from the pad rather than blinking in.
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(centre), MobSpawnType.TRIGGERED, null, null);
        boss.setPersistenceRequired();
        boss.getPersistentData().putLong(TAG_ARENA, key);

        level.addFreshEntity(boss);
        Duality.LOGGER.debug("Warden Depths boss raised in arena {}", key);
    }

    /**
     * Binds the arena boss to its arena's encounter inside the Boss Framework.
     * <p>
     * Runs at {@code LOW} so {@code WardenBossHandler} has registered the Warden first; the bind is a
     * no-op for an unregistered boss, so a different order costs the link and nothing else.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBossJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof Warden boss)) {
            return;
        }

        CompoundTag data = boss.getPersistentData();
        if (!data.contains(TAG_ARENA)) {
            return;
        }

        BossAPI.bindEncounter(boss, encounterId(data.getLong(TAG_ARENA)));
    }

    /**
     * Records the arena as beaten. This is the dungeon's completion mark: the arena never raises a boss
     * again, and {@link WardenDepthsData} carries the result alongside the cleared combat rooms.
     */
    @SubscribeEvent
    public static void onBossDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Warden boss)) {
            return;
        }
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }

        CompoundTag data = boss.getPersistentData();
        if (!data.contains(TAG_ARENA)) {
            return;
        }

        long key = data.getLong(TAG_ARENA);
        if (WardenDepthsData.get(level).recordBossDefeat(key)) {
            Duality.LOGGER.debug("Warden Depths boss arena beaten: {}", key);
        }
    }

    /** An arena's identity: its packed origin, fixed by the planner from the world seed. */
    private static long keyOf(BoundingBox arena) {
        return new BlockPos(arena.minX(), arena.minY(), arena.minZ()).asLong();
    }

    private static boolean belongsTo(Warden boss, long arena) {
        CompoundTag data = boss.getPersistentData();
        return data.contains(TAG_ARENA) && data.getLong(TAG_ARENA) == arena;
    }

    /** Stable encounter id for an arena, so the same arena is always the same encounter. */
    private static UUID encounterId(long arena) {
        return new UUID(arena, arena * ENCOUNTER_MIX);
    }
}
