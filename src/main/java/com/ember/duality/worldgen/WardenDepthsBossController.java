package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityApplier;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.wardendragon.WardenDragonEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.ember.duality.registry.ModSounds;
import java.util.List;
import java.util.UUID;

/**
 * Raises and retires the Warden Depths boss encounters.
 * <p>
 * The arena is built by {@link WardenDepthsPiece} at generation, but its boss is not: a Warden left
 * standing in an ungenerated-into dungeon digs itself away a minute after the chunk starts ticking.
 * The encounter is armed instead when a player is actually standing in the arena, which is also what
 * ties it to that arena rather than to the world at large.
 * <p>
 * Where the arena is comes from worldgen itself — the level's structure manager is asked which Warden
 * Depths piece a player is in, so nothing here keeps a second copy of the dungeon's geometry. There
 * are two bosses and each arena owns one:
 * <ul>
 *   <li>the cathedral's master is the vanilla Warden, which {@code WardenBossHandler} already bridges
 *       into the Boss Framework, raised at Legendary through the rarity system every other Duality mob
 *       uses;</li>
 *   <li>the chamber at the bottom of the dungeon — the room the whole corridor exists to reach — is
 *       the {@link WardenDragonEntity} Warden Dragon. It is a bespoke encounter, not a rarity-tiered
 *       mob: its ten-thousand-health, four-phase fight is tuned in its own attributes, so it stands
 *       outside the rarity ladder exactly as the Arbiter does, and the same {@code TAG_ARENA} stamp
 *       that ties a Warden to its arena ties the dragon to the final chamber.</li>
 * </ul>
 * Each boss is raised at most once per arena visit and never again once beaten:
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

    /** Width of the Warden Dragon's updated hitbox for 3D spawn footprint validation. */
    private static final double DRAGON_WIDTH = 7.5D;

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
     * The boss arena containing {@code pos}, or null. Iterates all structure starts in the section so
     * shared-wall/corner shard boundaries never shadow the true owning room.
     */
    private static WardenDepthsPiece arenaAt(ServerLevel level, BlockPos pos) {
        Structure structure = level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE)
                .get(ModStructures.WARDEN_DEPTHS_KEY);
        if (structure == null) {
            return null;
        }

        List<StructureStart> starts = level.structureManager()
                .startsForStructure(SectionPos.of(pos), structure);
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) {
                continue;
            }
            for (StructurePiece piece : start.getPieces()) {
                if (piece instanceof WardenDepthsPiece room
                        && (room.roomType() == WardenRoomType.FINAL_BOSS_CHAMBER || room.roomType() == WardenRoomType.CATHEDRAL)
                        && room.getBoundingBox().isInside(pos)) {
                    return room;
                }
            }
        }

        return null;
    }

    /**
     * Places the arena's boss, unless the arena is already beaten, already occupied, or still garrisoned.
     * <p>
     * The occupancy test looks for a boss stamped with this arena, which is what makes arming idempotent
     * across repeat ticks and across a reload — the boss is a persistent entity saved with its chunk, so a
     * returning player finds the one that is already there.
     * <p>
     * Which boss an arena raises is decided here and applied here: the cathedral's master is a Legendary
     * Warden through the same rarity system every other Duality mob uses, so the numbers behind it are the
     * ladder's numbers and not a second set. The final chamber raises the Warden Dragon, whose encounter
     * is its own attributes rather than a rarity tier - see {@link #armFinalChamberDragon}.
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

        // The cathedral's boss rises in the nave, on the floor its garrison stood on. The final chamber has a
        // spawn of its own, at the centre of the fighting ring the room was shaped around.
        BlockPos intended = surface
                ? new BlockPos((arena.minX() + arena.maxX()) / 2, arena.minY() + 1,
                        (arena.minZ() + arena.maxZ()) / 2)
                : WardenDepthsPiece.finalBossSpawn(arena);

        BlockPos spot = surface
                ? WardenDepthsPlacement.openSpot(level, arena, intended,
                        WardenDepthsPlacement.SEARCH_RADIUS, WardenDepthsPlacement.BOSS_CLEARANCE)
                : WardenDepthsPlacement.openSpot(level, arena, intended,
                        WardenDepthsPlacement.SEARCH_RADIUS, WardenDepthsPlacement.DRAGON_CLEARANCE,
                        DRAGON_WIDTH);
        if (spot == null) {
            // Nowhere within reach of the intended spot has the boss's headroom. Raising it anyway is
            // the lesser failure: an arena that never produces its boss cannot be finished at all.
            Duality.LOGGER.warn("Warden Depths arena {} has no clear boss spawn; using {}", key, intended);
            spot = intended;
        }

        boolean raised = surface
                ? armCathedralWarden(level, key, spot, store)
                : armFinalChamberDragon(level, key, spot, store);
        if (raised) {
            level.playSound(null, spot, ModSounds.DEPTHS_ARENA_ENTER.get(), SoundSource.AMBIENT, 1.1F, 1.0F);
            WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.ARENA_ENTER, spot, surface ? 14 : 24);
        }
    }

    /**
     * Raises the cathedral's master: a Legendary vanilla Warden, bridged into the Boss Framework by
     * {@code WardenBossHandler} and tiered through the rarity system like every other Duality mob.
     * <p>
     * The tier is applied, not merely recorded. setRarity writes it — which also stops MobRarityEvents
     * rerolling a Warden down to Epic — and apply is what actually moves its health, damage and speed.
     * Both before the boss enters the level, so its announcement and its stats describe the same entity.
     */
    private static boolean armCathedralWarden(ServerLevel level, long key, BlockPos spot, WardenDepthsData store) {
        Warden boss = EntityType.WARDEN.create(level);
        if (boss == null) {
            return false;
        }

        boss.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, 0.0F, 0.0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.TRIGGERED, null, null);
        boss.setPersistenceRequired();
        boss.getPersistentData().putLong(TAG_ARENA, key);

        MobRarityManager.setRarity(boss, MobRarity.LEGENDARY);
        MobRarityApplier.apply(boss, MobRarity.LEGENDARY);

        if (!level.addFreshEntity(boss)) {
            return false;
        }
        store.recordActiveBoss(key, boss.getUUID(), spot);
        Duality.LOGGER.debug("Warden Depths Legendary boss raised in arena {} at {}", key, spot);
        return true;
    }

    /**
     * Raises the chamber at the bottom of the dungeon: the bespoke Warden Dragon encounter, once for
     * the life of the dungeon.
     * <p>
     * Deliberately does NOT call {@code MobRarityManager.setRarity} or {@code MobRarityApplier.apply}:
     * the dragon is its own custom boss fight with authored stats, boss bar, and loot table, so rarity
     * tagging would cause {@code godlike_arrival} reload spam, {@code [Godlike]} name hijacking, and
     * triple rarity loot.
     * <p>
     * It carries the arena stamp and persisted active UUID like the Warden does, preventing duplicate
     * spawns across chunk unloads inside the 131x131 chamber.
     */
    private static boolean armFinalChamberDragon(ServerLevel level, long key, BlockPos spot, WardenDepthsData store) {
        WardenDragonEntity dragon = ModEntities.WARDEN_DRAGON.get().create(level);
        if (dragon == null) {
            return false;
        }

        dragon.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, 0.0F, 0.0F);
        dragon.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.TRIGGERED, null, null);
        dragon.setPersistenceRequired();
        dragon.getPersistentData().putLong(TAG_ARENA, key);

        if (!level.addFreshEntity(dragon)) {
            return false;
        }
        store.recordActiveBoss(key, dragon.getUUID(), spot);
        Duality.LOGGER.debug("Warden Dragon raised in the final chamber of dungeon arena {} at {}", key, spot);
        return true;
    }

    /**
     * Whether this arena's boss is already standing somewhere in the world (or saved in an unloaded chunk).
     */
    private static boolean bossAlive(ServerLevel level, WardenDepthsPiece piece, BoundingBox arena, long key) {
        WardenDepthsData store = WardenDepthsData.get(level);
        UUID activeUuid = store.activeBossUuid(key);
        if (activeUuid != null) {
            Entity entity = level.getEntity(activeUuid);
            if (entity != null && entity.isAlive()) {
                store.updateActiveBossPos(key, entity.blockPosition());
                return true;
            }
            BlockPos lastPos = store.activeBossLastPos(key);
            if (entity == null && lastPos != null && !level.isPositionEntityTicking(lastPos)) {
                // Chunk is unloaded: treat the persisted boss as alive so 131x131 simulation distance
                // cannot spawn a duplicate Warden Dragon.
                return true;
            }
            store.clearActiveBoss(key);
        }

        Mob found = bossOfArenaStanding(level, AABB.of(arena), key);
        if (found != null) {
            store.recordActiveBoss(key, found.getUUID(), found.blockPosition());
            return true;
        }

        WardenDepthsLayout layout = piece.dungeonLayout();
        if (!layout.contains(arena)) {
            return false;
        }

        found = bossOfArenaStanding(level, AABB.of(layout.bounds()), key);
        if (found != null) {
            store.recordActiveBoss(key, found.getUUID(), found.blockPosition());
            return true;
        }
        return false;
    }

    /** Returns a Warden or Warden Dragon stamped with {@code arena} standing inside {@code area}, or null. */
    private static Mob bossOfArenaStanding(ServerLevel level, AABB area, long arena) {
        List<Warden> wardens = level.getEntities(EntityType.WARDEN, area, boss -> belongsTo(boss, arena));
        if (!wardens.isEmpty()) {
            return wardens.get(0);
        }
        List<WardenDragonEntity> dragons = level.getEntitiesOfClass(WardenDragonEntity.class, area,
                boss -> boss.getType() == ModEntities.WARDEN_DRAGON.get() && belongsTo(boss, arena));
        return dragons.isEmpty() ? null : dragons.get(0);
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
        if (!(event.getEntity() instanceof Warden) && !(event.getEntity() instanceof WardenDragonEntity)) {
            return;
        }

        Mob boss = (Mob) event.getEntity();
        CompoundTag data = boss.getPersistentData();
        if (!data.contains(TAG_ARENA)) {
            return;
        }

        BossAPI.bindEncounter(boss, encounterId(data.getLong(TAG_ARENA)));
    }

    /**
     * Records the arena as beaten and pays out what beating it earns.
     * <p>
     * The guard is the arena stamp, not a boss type: cathedrals owe their deaths to the Warden,
     * final chambers to the Warden Dragon, and a dungeon saved under the old build to whichever of
     * the two its stamp was written for. Any mob carrying the stamp is one of this controller's own
     * bosses — nothing else writes it.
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
        if (!(event.getEntity() instanceof Mob boss)) {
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
        // Shift inward by (+1, +1, +1) from the arena's min corner so shared-wall shards never shadow it.
        WardenDepthsPiece arena = arenaAt(level, BlockPos.of(key).offset(1, 1, 1));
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
            announce(level, dungeon, "message.duality.warden_depths.descent_opened");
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

        BlockPos sealCentre = seal.getCenter();
        level.playSound(null, sealCentre, ModSounds.DEPTHS_SEAL_SHATTER.get(), SoundSource.BLOCKS, 1.2F, 1.0F);
        WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.SEAL_SHATTER, sealCentre, 10);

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

        BlockPos placed = WardenDepthsPlacement.placeChestAt(level, box, dais, WardenLootTables.BOSS, lootSeed);
        if (placed == null) {
            Duality.LOGGER.warn("Warden Depths arena {} had nowhere to place its final reward", key);
            return;
        }

        store.recordReward(key);
        level.playSound(null, placed, ModSounds.DEPTHS_ROOM_CLEAR.get(), SoundSource.BLOCKS, 1.1F, 0.9F);
        WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.ROOM_CLEAR_BEACON, placed, 4);
        announce(level, box, "message.duality.warden_depths.final_reward");
    }

    /** Tells everyone inside {@code area} what just happened. */
    private static void announce(ServerLevel level, BoundingBox area, String translationKey) {
        Component line = Component.translatable(translationKey).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, AABB.of(area))) {
            player.displayClientMessage(line, false);
        }
    }

    /** An arena's identity: its packed origin, fixed by the planner from the world seed. */
    private static long keyOf(BoundingBox arena) {
        return new BlockPos(arena.minX(), arena.minY(), arena.minZ()).asLong();
    }

    /** The arena stamp is written only by this controller's two arming paths, on its own bosses. */
    private static boolean belongsTo(Entity boss, long arena) {
        CompoundTag data = boss.getPersistentData();
        return data.contains(TAG_ARENA) && data.getLong(TAG_ARENA) == arena;
    }

    /** Stable encounter id for an arena, so the same arena is always the same encounter. */
    private static UUID encounterId(long arena) {
        return new UUID(arena, arena * ENCOUNTER_MIX);
    }
}
