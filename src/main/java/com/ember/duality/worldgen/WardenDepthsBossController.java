package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityApplier;
import com.ember.duality.mob.rarity.MobRarityManager;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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

        WardenDepthsPiece arena = arenaAt(level, player.blockPosition());
        if (arena != null) {
            arm(level, arena);
        }
    }

    /**
     * The boss arena containing {@code pos}, or null.
     */
    private static WardenDepthsPiece arenaAt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager()
                .getStructureWithPieceAt(pos, ModStructures.WARDEN_DEPTHS_KEY);

        if (start == null || !start.isValid()) {
            return null;
        }

        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof WardenDepthsPiece room
                    && (room.roomType() == WardenRoomType.FINAL_BOSS_CHAMBER || room.roomType() == WardenRoomType.CATHEDRAL)
                    && room.getBoundingBox().isInside(pos)) {
                return room;
            }
        }

        return null;
    }

    /**
     * Places the arena's boss, unless the arena is already beaten, already occupied, or still garrisoned.
     * <p>
     * The occupancy test looks for a Warden stamped with this arena, which is what makes arming idempotent
     * across repeat ticks and across a reload — the boss is a persistent entity saved with its chunk, so a
     * returning player finds the one that is already there.
     * <p>
     * The tier a boss is raised at is decided here and applied here: Legendary for the cathedral's master,
     * Godlike for what waits at the bottom of the dungeon. Both go through the same rarity system every other
     * Duality mob uses, so the numbers behind them are the ladder's numbers and not a second set.
     */
    private static void arm(ServerLevel level, WardenDepthsPiece piece) {
        BoundingBox arena = piece.getBoundingBox();
        long key = keyOf(arena);
        WardenDepthsData store = WardenDepthsData.get(level);

        if (store.isBossDefeated(key)) {
            // A beaten arena never raises a boss again, but the final chamber may still owe its reward. The
            // chest is placed by the boss's death, and if there was nowhere to put it that death is gone: this
            // is the only thing left that can come back for it. Guarded by the arena's own reward mark.
            if (piece.roomType() != WardenRoomType.CATHEDRAL && !store.isRewarded(key)) {
                payFinalReward(level, piece, key, store);
            }
            return;
        }
        if (garrisonHolds(store, piece, key)) {
            return;
        }
        if (bossAlive(level, piece, arena, key)) {
            return;
        }

        boolean surface = piece.roomType() == WardenRoomType.CATHEDRAL;
        MobRarity rarity = surface ? MobRarity.LEGENDARY : MobRarity.GODLIKE;

        // The cathedral's boss rises in the nave, on the floor its garrison stood on. The final chamber has a
        // spawn of its own, at the centre of the fighting ring the room was shaped around.
        BlockPos intended = surface
                ? new BlockPos((arena.minX() + arena.maxX()) / 2, arena.minY() + 1,
                        (arena.minZ() + arena.maxZ()) / 2)
                : WardenDepthsPiece.finalBossSpawn(arena);

        BlockPos spot = WardenDepthsPlacement.openSpot(level, arena, intended,
                WardenDepthsPlacement.SEARCH_RADIUS, WardenDepthsPlacement.BOSS_CLEARANCE);
        if (spot == null) {
            // Nowhere within reach of the intended spot has a Warden's three blocks of headroom. Raising it
            // anyway is the lesser failure: an arena that never produces its boss cannot be finished at all.
            Duality.LOGGER.warn("Warden Depths arena {} has no clear boss spawn; using {}", key, intended);
            spot = intended;
        }

        Warden boss = EntityType.WARDEN.create(level);
        if (boss == null) {
            return;
        }

        boss.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, 0.0F, 0.0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.TRIGGERED, null, null);
        boss.setPersistenceRequired();
        boss.getPersistentData().putLong(TAG_ARENA, key);

        // The tier is applied, not merely recorded. setRarity writes it — which also stops MobRarityEvents
        // rerolling a Warden down to Epic — and apply is what actually moves its health, damage and speed.
        // Both before the boss enters the level, so its announcement and its stats describe the same entity.
        MobRarityManager.setRarity(boss, rarity);
        MobRarityApplier.apply(boss, rarity);

        level.addFreshEntity(boss);
        Duality.LOGGER.debug("Warden Depths {} boss raised in arena {} at {}", rarity.getDisplayName(), key, spot);
    }

    /**
     * Whether this arena's boss is already standing somewhere in the world.
     * <p>
     * The arena itself is searched first, which is where a boss that has not been fought yet is and is the
     * whole cost in the ordinary case. Only when the arena holds none of its own is the rest of the dungeon
     * swept: a Warden is faster than a player and follows one out of the arena, and a boss that gave chase is
     * still this arena's boss. Judging by the arena box alone, walking back in raised a second Godlike Warden
     * carrying the same arena tag, and killing either one recorded the arena as beaten.
     * <p>
     * The sweep is bounded by the replanned dungeon and only reached before a boss exists, so it costs one
     * layout replan per arena visit rather than one per tick. An arena whose replan does not contain it cannot
     * say where the dungeon ends, so it falls back to the arena search — the same treatment
     * {@link #openDescentGate} gives a piece that predates recorded anchors.
     */
    private static boolean bossAlive(ServerLevel level, WardenDepthsPiece piece, BoundingBox arena, long key) {
        if (!level.getEntities(EntityType.WARDEN, AABB.of(arena), boss -> belongsTo(boss, key)).isEmpty()) {
            return true;
        }

        WardenDepthsLayout layout = piece.dungeonLayout();
        if (!layout.contains(arena)) {
            return false;
        }

        return !level.getEntities(EntityType.WARDEN, AABB.of(layout.bounds()), boss -> belongsTo(boss, key))
                .isEmpty();
    }

    /**
     * Whether a garrison is still standing between the player and this arena's boss.
     * <p>
     * Only the cathedral has one. It is a combat room as well as an arena — the same packed origin is both its
     * encounter key and its arena key — and §4 has the player fight through the castle's fallen host before
     * its master answers, so the boss waits on that room's own clear mark.
     * <p>
     * A cathedral with no encounter recorded at all is treated as open rather than as unfinished. That is a
     * room whose garrison could not be placed anywhere, which is a defect to be found in the log rather than a
     * reason to leave the dungeon permanently unbeatable. Rooms are armed at {@code HIGH} priority in
     * {@link WardenDepthsCombatTracker}, so the ordinary case — a garrison recorded on the same tick the
     * player walks in, before this runs — is not that.
     */
    private static boolean garrisonHolds(WardenDepthsData store, WardenDepthsPiece piece, long key) {
        if (piece.roomType() != WardenRoomType.CATHEDRAL) {
            return false;
        }
        return store.expectedTotal(key) > 0 && !store.isCleared(key);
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
     * Records the arena as beaten and pays out what beating it earns.
     * <p>
     * This is the dungeon's completion mark: the arena never raises a boss again, and
     * {@link WardenDepthsData} carries the result alongside the cleared combat rooms. What follows depends on
     * which arena fell — the cathedral's master opens the way down, and the one at the bottom leaves the
     * dungeon's reward on its dais.
     * <p>
     * The arena is resolved before the mark is written. An arena is beaten once and the mark is what makes that
     * true, so spending it on a death whose consequence could not be applied left the dungeon permanently
     * unfinishable: no boss would ever rise there again, and the descent would stay sealed or the final reward
     * would never be placed. Unrecorded, the arena simply re-arms on the next visit.
     * <p>
     * Resolving the arena is not enough on its own, though, because the two consequences fail differently and
     * only one of them can be asked again:
     * <ul>
     *   <li>the final chamber's reward is guarded by its own mark, and {@link #arm} comes back for a beaten
     *       arena that never paid — so its mark is written first, since that retry is only reachable once the
     *       arena reads as beaten;</li>
     *   <li>the descent has no second chance at all. {@link #openDescentGate} is the only thing in the mod
     *       that clears the seal, {@code arm} returns immediately for a beaten cathedral, and a cathedral
     *       marked beaten never raises another boss — so a mark spent on an unsealing that did not happen
     *       walls off everything below the castle for the life of the save. Its consequence therefore goes
     *       first, and the mark follows only if the seal is really gone.</li>
     * </ul>
     * Both of {@code openDescentGate}'s refusals are reachable: a piece saved before dungeons recorded their
     * anchor loads with anchor {@code (0, 0, 0)} and seed {@code 0} — {@code CompoundTag.getInt} answers 0 for
     * a key that is not there — so it replans a dungeon at the world origin that holds neither this arena nor
     * a descent at the coordinates the seal would be cleared from.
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
        WardenDepthsPiece arena = arenaAt(level, BlockPos.of(key));
        if (arena == null) {
            Duality.LOGGER.warn("Warden Depths arena {} was beaten but its structure start could not be found", key);
            return;
        }

        WardenDepthsData store = WardenDepthsData.get(level);

        if (arena.roomType() == WardenRoomType.CATHEDRAL) {
            BoundingBox dungeon = openDescentGate(level, arena);
            if (dungeon == null) {
                Duality.LOGGER.warn("Warden Depths cathedral {} was beaten but its descent could not be "
                        + "unsealed; leaving the arena armable rather than sealing the dungeon", key);
                return;
            }
            if (!store.recordBossDefeat(key)) {
                return;
            }
            announce(level, dungeon, "An ancient mechanism activates... A massive entrance opens below!");
        } else {
            if (!store.recordBossDefeat(key)) {
                return;
            }
            payFinalReward(level, arena, key, store);
        }

        Duality.LOGGER.debug("Warden Depths boss arena beaten: {}", key);
    }

    /**
     * Unseals the staircase to the depths, which is what the surface boss was standing between.
     * <p>
     * The cathedral and the descent are generated by different structure starts in general, so the dungeon is
     * replanned rather than walked — see {@link WardenDepthsPiece#dungeonLayout}. The replan is checked
     * against the arena that asked for it: a piece saved before dungeons recorded their anchor replans a
     * dungeon around the wrong origin, and its descent coordinates would point at untouched stone.
     * <p>
     * Reports the dungeon it opened rather than announcing it, and null rather than nothing when it could not
     * find one. {@link #onBossDeath} spends the arena's one defeat mark on the answer, so a refusal has to be
     * something it can see; the returned box is the area the announcement goes to, handed back so the caller
     * does not replan the same dungeon a second time to address the players standing in it.
     *
     * @return extent of the dungeon whose seal was cleared, or null if this arena's descent could not be found
     */
    private static BoundingBox openDescentGate(ServerLevel level, WardenDepthsPiece arena) {
        WardenDepthsLayout layout = arena.dungeonLayout();
        if (!layout.contains(arena.getBoundingBox())) {
            return null;
        }

        WardenDepthsLayout.Room descent = layout.first(WardenRoomType.DESCENT);
        if (descent == null) {
            return null;
        }

        // The seal is a block of reinforced deepslate inside the stairwell, not a floor: it is removed by
        // exactly the volume that placed it, so the two can never disagree about which blocks are the gate.
        BoundingBox seal = WardenDepthsPiece.descentSeal(descent.bounds());

        for (int x = seal.minX(); x <= seal.maxX(); x++) {
            for (int y = seal.minY(); y <= seal.maxY(); y++) {
                for (int z = seal.minZ(); z <= seal.maxZ(); z++) {
                    level.destroyBlock(new BlockPos(x, y, z), false);
                }
            }
        }

        return layout.bounds();
    }

    /**
     * Places the dungeon's final reward on the arena's dais, once for the life of the world.
     * <p>
     * Guarded by the arena's reward mark in {@link WardenDepthsData}, so a second Warden dying in the same
     * arena — or the same one dying again after a rollback — cannot pay it twice. Recorded only once the chest
     * is really in the world and reachable: a reward the player cannot open is not a reward, and one silently
     * marked as paid is worse.
     */
    private static void payFinalReward(ServerLevel level, WardenDepthsPiece arena, long key,
                                      WardenDepthsData store) {
        if (store.isRewarded(key)) {
            return;
        }

        BoundingBox box = arena.getBoundingBox();
        BlockPos dais = WardenDepthsPiece.finalRewardPos(box);
        long lootSeed = WardenLootTables.rewardRandom(box).nextLong();

        if (!WardenDepthsPlacement.placeChest(level, box, dais, WardenLootTables.BOSS, lootSeed)) {
            Duality.LOGGER.warn("Warden Depths arena {} had nowhere to place its final reward", key);
            return;
        }

        store.recordReward(key);
        announce(level, box, "The Depths yield their prize.");
    }

    /** Tells everyone inside {@code area} what just happened. */
    private static void announce(ServerLevel level, BoundingBox area, String message) {
        Component line = Component.literal(ChatFormatting.GOLD + message);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, AABB.of(area))) {
            player.displayClientMessage(line, false);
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
