package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteEvents;
import com.ember.duality.elite.EliteManager;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityApplier;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.registry.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Runtime half of Warden Depths combat rooms: arms a room when a player walks in, finishes off the mobs it
 * placed, counts them as they die, and pays the room out when the last one falls.
 * <p>
 * Every judgement about how far an encounter has got is asked of {@link WardenDepthsData}. Nothing here
 * counts live entities, reads a total off a mob, or infers a cleared room from the blocks in it, so the
 * progress a player is shown, the reward a room pays, and the state of the Final Gate cannot disagree.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDepthsCombatTracker {

    private static final int CHECK_INTERVAL = 20;
    /** Ticks between tracked-mob UUID reconciliation checks inside an ACTIVE/TRACKING room. */
    private static final int RECONCILE_INTERVAL = 40;
    /** Maximum missing-mob respawn retries per room before crediting vanished mobs as killed. */
    private static final int MAX_RESPAWN_ATTEMPTS = 1;

    /** How far outside a room a player still counts as fighting in it, for progress messages. */
    private static final int HUD_REACH = 16;

    private WardenDepthsCombatTracker() {
    }

    /**
     * Arms the combat room a player has walked into on the main server thread, and picks up anything the room
     * still owes.
     * <p>
     * At {@code HIGH} so a room is garrisoned before {@code WardenDepthsBossController} considers the same
     * player's position in the same tick. The cathedral is both a combat room and an arena, and its boss waits
     * on its garrison — which it can only do if the garrison is on record by the time the arena is looked at.
     * <p>
     * A room's reward and the dungeon's gate are normally settled by the death that empties the room, and that
     * death happens exactly once. Anything that stopped it settling them — a floor with no space for a chest,
     * a start that would not resolve, a save carried over from the retired layout whose rooms arrive already
     * cleared — left the room owing a reward, or the dungeon sealed, with no event left that could ever come
     * back to it. Both are asked again here while a player stands in the room. Both are guarded by their own
     * record in {@link WardenDepthsData}, so asking costs a map lookup once the debt is paid.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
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

        WardenDepthsPiece room = combatRoomAt(level, player.blockPosition());
        if (room == null) {
            return;
        }

        WardenDepthsSpawner.populate(level, room);

        WardenDepthsData store = WardenDepthsData.get(level);
        long roomKey = keyOf(room.getBoundingBox());
        WardenDepthsData.State state = store.stateOf(roomKey);
        if ((state == WardenDepthsData.State.ACTIVE || state == WardenDepthsData.State.TRACKING)
                && player.tickCount % RECONCILE_INTERVAL == 0) {
            reconcileEncounter(level, room, roomKey, store);
        }
        if (store.stateOf(roomKey) == WardenDepthsData.State.CLEARED) {
            payRoomReward(level, room, roomKey, store);
        }

        checkFinalGate(level, room);
    }

    /**
     * Reconciles persisted garrison UUIDs against live entities so vanished mobs (Peaceful switch,
     * {@code /kill}, portal traversal, external discard) can never deadlock a room chest or Final Gate.
     */
    private static void reconcileEncounter(ServerLevel level, WardenDepthsPiece room, long roomKey,
                                           WardenDepthsData store) {
        int total = store.expectedTotal(roomKey);
        int killed = store.killsRecorded(roomKey);
        if (total <= 0 || killed >= total) {
            return;
        }

        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            if (store.forceClear(roomKey)) {
                announceProgress(level, room.getBoundingBox(), store, roomKey);
                payRoomReward(level, room, roomKey, store);
                checkFinalGate(level, room);
            }
            return;
        }

        List<UUID> tracked = store.mobIdsOf(roomKey);
        List<UUID> alive = new ArrayList<>();
        if (!tracked.isEmpty()) {
            for (UUID id : tracked) {
                Entity entity = level.getEntity(id);
                if (entity != null && entity.isAlive()) {
                    alive.add(id);
                }
            }
        } else {
            // Legacy save fallback: adopt any live stamped mobs belonging to this room.
            AABB searchArea = AABB.of(room.getBoundingBox()).inflate(HUD_REACH);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, searchArea,
                    m -> m.isAlive() && m.getPersistentData().contains(WardenDepthsSpawner.TAG_ROOM)
                            && m.getPersistentData().getLong(WardenDepthsSpawner.TAG_ROOM) == roomKey)) {
                alive.add(mob.getUUID());
            }
            if (!alive.isEmpty()) {
                store.replaceMobIds(roomKey, alive);
            }
        }

        int missing = total - killed - alive.size();
        if (missing <= 0) {
            if (alive.size() != tracked.size()) {
                store.replaceMobIds(roomKey, alive);
            }
            return;
        }

        if (store.respawnAttempts(roomKey) < MAX_RESPAWN_ATTEMPTS) {
            store.incrementRespawnAttempts(roomKey);
            List<UUID> respawned = WardenDepthsSpawner.respawnMissing(level, room, missing);
            alive.addAll(respawned);
            store.replaceMobIds(roomKey, alive);
            int stillMissing = missing - respawned.size();
            if (stillMissing > 0 && store.creditKills(roomKey, stillMissing)) {
                announceProgress(level, room.getBoundingBox(), store, roomKey);
                payRoomReward(level, room, roomKey, store);
                checkFinalGate(level, room);
            }
            Duality.LOGGER.debug("Warden Depths room {} reconciled: respawned {}/{} vanished mobs",
                    roomKey, respawned.size(), missing);
        } else {
            store.replaceMobIds(roomKey, alive);
            if (store.creditKills(roomKey, missing)) {
                announceProgress(level, room.getBoundingBox(), store, roomKey);
                payRoomReward(level, room, roomKey, store);
                checkFinalGate(level, room);
            }
            Duality.LOGGER.debug("Warden Depths room {} reconciled: credited {} missing mobs after retry cap",
                    roomKey, missing);
        }
    }

    /**
     * The packed origin a room's encounter is recorded under: its box minimum, the same key
     * {@link WardenDepthsSpawner} stamps on the room's mobs.
     */
    private static long keyOf(BoundingBox room) {
        return new BlockPos(room.minX(), room.minY(), room.minZ()).asLong();
    }

    /**
     * All Warden Depths pieces whose bounding box encloses {@code pos}, iterating every matching
     * structure start shard in the section.
     */
    private static List<WardenDepthsPiece> piecesAt(ServerLevel level, BlockPos pos) {
        Structure structure = level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE)
                .get(ModStructures.WARDEN_DEPTHS_KEY);
        if (structure == null) {
            return List.of();
        }

        List<StructureStart> starts = level.structureManager()
                .startsForStructure(SectionPos.of(pos), structure);
        List<WardenDepthsPiece> found = new ArrayList<>();
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) {
                continue;
            }
            for (StructurePiece piece : start.getPieces()) {
                if (piece instanceof WardenDepthsPiece room && room.getBoundingBox().isInside(pos)) {
                    found.add(room);
                }
            }
        }
        return found;
    }

    /** First enclosing Warden Depths piece at {@code pos}, or null. */
    private static WardenDepthsPiece enclosingPiece(ServerLevel level, BlockPos pos) {
        List<WardenDepthsPiece> pieces = piecesAt(level, pos);
        return pieces.isEmpty() ? null : pieces.get(0);
    }

    /**
     * The combat room whose walls enclose {@code pos}, or null. Iterates all starts in the section so
     * shared-wall/corner shards never shadow the true owning room.
     */
    private static WardenDepthsPiece combatRoomAt(ServerLevel level, BlockPos pos) {
        for (WardenDepthsPiece room : piecesAt(level, pos)) {
            if (room.roomType().isCombatRoom()) {
                return room;
            }
        }
        return null;
    }

    /**
     * Runs Duality's spawn pipeline over a dungeon mob on its first join.
     * <p>
     * Ordered deliberately, because each step depends on the last:
     * <ol>
     *   <li>The room's chosen rarity is written first. {@code MobRarityEvents.onMobFinalizeSpawn} rerolls
     *       rarity for any mob that has none, so writing it here is what keeps a room's Legendary from
     *       being downgraded to whatever the ordinary roll produces — and it is what lets
     *       {@code MobRarityEvents.onEntityJoin} raise the threat event and announce the mob, which is why
     *       this listener runs at {@code HIGH} rather than at default priority.</li>
     *   <li>{@code onFinalizeSpawn} then gives the mob its vanilla kit: Forge calls
     *       {@code Mob#finalizeSpawn} itself when the event is not cancelled, so this is what arms a
     *       skeleton with its bow and rolls difficulty-scaled equipment.</li>
     *   <li>The rarity modifiers land last. Seeing an existing rarity, {@code MobRarityEvents} applies
     *       visuals only and never the attributes, so they are applied here — after vanilla's own attribute
     *       work, so the heal to full at the end of {@code apply} is not undone by a max-health change.</li>
     * </ol>
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }

        CompoundTag data = mob.getPersistentData();
        if (!data.contains(WardenDepthsSpawner.TAG_ROOM) || data.getBoolean(WardenDepthsSpawner.TAG_FINALIZED)) {
            return;
        }

        // Stamped before the work, so a re-entrant join can never run the pipeline twice.
        data.putBoolean(WardenDepthsSpawner.TAG_FINALIZED, true);

        MobRarity rarity = forcedRarity(data);
        if (rarity != null) {
            MobRarityManager.setRarity(mob, rarity);
        }

        DifficultyInstance difficulty = level.getCurrentDifficultyAt(mob.blockPosition());
        ForgeEventFactory.onFinalizeSpawn(mob, level, difficulty, MobSpawnType.STRUCTURE, null, null);

        if (rarity != null) {
            MobRarityApplier.apply(mob, rarity);
        }

        if (data.getBoolean(WardenDepthsSpawner.TAG_CHAMPION)) {
            promote(mob);
        }
    }

    /**
     * The rarity a room asked for, or null if it asked for none.
     * <p>
     * Bounds-checked rather than indexed straight into {@code MobRarity.values()}: the tag is written by a
     * previous run of the mod and survives in the save, so a rarity ladder that loses a rung would otherwise
     * throw out of a join event and drop the mob.
     */
    private static MobRarity forcedRarity(CompoundTag data) {
        if (!data.contains(WardenDepthsSpawner.TAG_FORCED_RARITY)) {
            return null;
        }

        int ordinal = data.getInt(WardenDepthsSpawner.TAG_FORCED_RARITY);
        MobRarity[] ladder = MobRarity.values();
        return ordinal >= 0 && ordinal < ladder.length ? ladder[ordinal] : null;
    }

    /**
     * Guarantees elite status for a room's champions. The ordinary roll in {@code MobRarityEvents} is
     * chance-based, so a tier that is meant to field champions would otherwise often field none.
     * Skipped when that roll already succeeded — a mob is only ever elite once.
     */
    private static void promote(Mob mob) {
        if (EliteManager.isElite(mob)) {
            return;
        }

        EliteProfile profile = EliteRegistry.get(mob.getType());
        if (profile == null) {
            return;
        }

        EliteManager.attach(mob, profile);
        MinecraftForge.EVENT_BUS.post(new EliteEvents.EliteSpawned(mob, profile));
    }

    /**
     * Counts a dungeon mob's death against its room, shows the room's progress, and pays the room out on the
     * death that empties it.
     * <p>
     * The kill is recorded before anything is displayed, so the number a player sees is the number the server
     * has stored rather than a local guess one ahead of it. Both come from {@link WardenDepthsData}, so a
     * reload cannot change the count mid-fight.
     */
    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }

        CompoundTag data = entity.getPersistentData();
        if (!data.contains(WardenDepthsSpawner.TAG_ROOM)) {
            return;
        }

        long roomKey = data.getLong(WardenDepthsSpawner.TAG_ROOM);
        WardenDepthsData store = WardenDepthsData.get(level);
        boolean emptied = store.recordKill(roomKey, entity.getUUID());
        if (store.expectedTotal(roomKey) <= 0) {
            // No encounter record, so this room is not this server's to judge: a mob left over from a build
            // that counted kills on the mobs themselves. Nothing to display and nothing to pay.
            return;
        }

        // Shift inward by (+1, +1, +1) from the room's min corner so shared-wall shards never shadow it.
        WardenDepthsPiece room = combatRoomAt(level, BlockPos.of(roomKey).offset(1, 1, 1));
        if (room != null) {
            announceProgress(level, room.getBoundingBox(), store, roomKey);
        }

        if (!emptied) {
            return;
        }

        Duality.LOGGER.debug("Warden Depths combat room cleared: {}", roomKey);
        if (room == null) {
            // The room's own start could not be resolved, so there is nowhere to put a chest and no layout to
            // check the gate against. The clear itself is recorded, and the reward and the gate are picked up
            // by onPlayerTick the next time anyone stands in the room — this death is not the last chance.
            Duality.LOGGER.warn("Warden Depths room {} cleared but its structure start could not be found", roomKey);
            return;
        }

        payRoomReward(level, room, roomKey, store);
        checkFinalGate(level, room);
    }

    /**
     * Carries a garrison mob's room onto whatever it turns into, so its room can still be finished.
     * <p>
     * A conversion is not a death. {@code Mob#convertTo} adds the successor and discards the original, and a
     * discard fires no {@link LivingDeathEvent}; it also does not copy the original's Forge data, so the
     * successor arrived untagged. The mob that was replaced could therefore never be counted, its room could
     * never be emptied, and the Final Gate waits on every combat room in the dungeon — one zombie that went for
     * a swim sealed the dungeon for the life of the save.
     * <p>
     * Not a hypothetical: the mid-tier rosters field zombies, zombies convert on {@code isEyeInFluid}, and a
     * mid-tier cavern's pool stands two blocks deep where the aquifer meets the carved floor.
     * <p>
     * The tag moves rather than being copied, so it is never held by two entities at once and a conversion path
     * that does fire a death cannot count the same mob twice. {@code TAG_FINALIZED} is stamped alongside it: the
     * successor has already joined the level by the time this runs — untagged, so its join was skipped — and
     * without the stamp the next chunk reload would take it for a fresh garrison mob and run the whole spawn
     * pipeline over it.
     */
    @SubscribeEvent
    public static void onMobConverted(LivingConversionEvent.Post event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }

        CompoundTag original = event.getEntity().getPersistentData();
        if (!original.contains(WardenDepthsSpawner.TAG_ROOM)) {
            return;
        }

        long roomKey = original.getLong(WardenDepthsSpawner.TAG_ROOM);
        CompoundTag successor = event.getOutcome().getPersistentData();
        successor.putLong(WardenDepthsSpawner.TAG_ROOM, roomKey);
        successor.putBoolean(WardenDepthsSpawner.TAG_FINALIZED, true);
        original.remove(WardenDepthsSpawner.TAG_ROOM);
        if (event.getEntity().level() instanceof ServerLevel serverLevel) {
            WardenDepthsData.get(serverLevel).replaceMobId(
                    roomKey, event.getEntity().getUUID(), event.getOutcome().getUUID());
        }
    }

    /** Shows a room's stored progress to everyone fighting in it. */
    private static void announceProgress(ServerLevel level, BoundingBox room, WardenDepthsData store, long key) {
        Component line = Component.translatable(
                "message.duality.warden_depths.encounter_progress",
                Component.literal(String.valueOf(store.killsRecorded(key))).withStyle(ChatFormatting.WHITE),
                Component.literal(String.valueOf(store.expectedTotal(key))).withStyle(ChatFormatting.WHITE)
        ).withStyle(ChatFormatting.RED);

        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, AABB.of(room).inflate(HUD_REACH))) {
            player.displayClientMessage(line, true);
        }
    }

    /**
     * Places a cleared room's reward chest, once for the life of the world.
     * <p>
     * The table comes from the room's own tier through {@link WardenLootTables}, which is the same
     * classification the garrison was rolled from — one room, one progression band, whatever it is being used
     * for. A tier with no table pays nothing: that is the cathedral, whose reward is the boss it lets the
     * player reach rather than a chest on the nave floor.
     * <p>
     * Recorded only once the chest is really in the world and reachable. Marking the reward paid first would
     * mean a room whose floor had no room for a chest lost its reward silently, and §18's invariant is that a
     * reward the player cannot open is not a reward.
     */
    private static void payRoomReward(ServerLevel level, WardenDepthsPiece room, long key, WardenDepthsData store) {
        ResourceLocation table = WardenLootTables.forTier(room.tier());
        if (table == null || store.isRewarded(key)) {
            return;
        }

        BoundingBox box = room.getBoundingBox();
        BlockPos preferred = new BlockPos((box.minX() + box.maxX()) / 2, box.minY() + 1,
                (box.minZ() + box.maxZ()) / 2);
        long lootSeed = WardenLootTables.rewardRandom(box).nextLong();

        BlockPos placed = WardenDepthsPlacement.placeChestAt(level, box, preferred, table, lootSeed);
        if (placed != null) {
            store.recordReward(key);
            level.playSound(null, placed, ModSounds.DEPTHS_ROOM_CLEAR.get(), SoundSource.BLOCKS, 0.95F, 1.0F);
            WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.ROOM_CLEAR_BEACON, placed, 3);
        } else {
            Duality.LOGGER.warn("Warden Depths room {} had nowhere to place its reward chest", key);
        }
    }

    /**
     * Opens the Final Gate once every combat room in the dungeon is cleared.
     * <p>
     * Driven by the dungeon's replanned layout rather than by the pieces of the cleared room's own
     * {@code StructureStart}. A dungeon is generated by several starts, and the gate sits at the far end from
     * most of the combat rooms, so it is normally in a different start than the room that was just cleared —
     * walking the local start's pieces would count only some of the rooms and would usually not find the gate
     * at all. Replanning recovers the whole dungeon, so the gate still depends on all of its combat rooms.
     * <p>
     * The replan is checked against the room that asked for it. A room saved before dungeons recorded their
     * anchor replans a dungeon around the wrong origin — one that does not contain the room, and whose gate
     * coordinates point at untouched stone — so it is left alone rather than half-checked against a dungeon
     * that is not its own.
     * <p>
     * The count is of {@code isCombatRoom()} rooms and the clear marks are the ones the garrison recorded, so
     * one classification decides both which rooms field a garrison and which rooms the gate waits on.
     * <p>
     * The opening is written down in {@link WardenDepthsData}, which is what makes this safe to ask on any
     * event rather than only on the death that emptied the last room. The mark is also the guard: a dungeon
     * whose gate is already open answers from one map lookup, without replanning its layout.
     */
    private static void checkFinalGate(ServerLevel level, WardenDepthsPiece clearedRoom) {
        WardenDepthsData data = WardenDepthsData.get(level);
        long dungeon = clearedRoom.dungeonAnchor().asLong();
        if (data.isGateOpen(dungeon)) {
            return;
        }

        WardenDepthsLayout layout = clearedRoom.dungeonLayout();
        if (!layout.contains(clearedRoom.getBoundingBox())) {
            return;
        }

        int combatRooms = 0;
        int clearedRooms = 0;
        WardenDepthsLayout.Room gate = null;

        for (WardenDepthsLayout.Room room : layout.rooms()) {
            if (room.type().isCombatRoom()) {
                combatRooms++;
                if (data.isCleared(room.key())) {
                    clearedRooms++;
                }
            } else if (room.type() == WardenRoomType.FINAL_GATE) {
                gate = room;
            }
        }

        if (combatRooms == 0 || clearedRooms < combatRooms || gate == null) {
            if (combatRooms > 0 && clearedRooms > 0) {
                Component progress = Component.literal("Warden Depths: " + clearedRooms + "/" + combatRooms + " rooms cleared")
                        .withStyle(ChatFormatting.GOLD);
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, AABB.of(layout.bounds()))) {
                    player.displayClientMessage(progress, true);
                }
            }
            return;
        }

        openGate(level, gate.bounds());

        // Recorded after the seal is really gone, and it is what keeps the announcement to one.
        if (!data.recordGateOpen(dungeon)) {
            return;
        }

        // Notify players anywhere in the dungeon, not just in the shard the gate belongs to.
        Component line = Component.translatable("message.duality.warden_depths.final_gate_opened")
                .withStyle(ChatFormatting.GOLD);
        List<ServerPlayer> players = level.getEntitiesOfClass(ServerPlayer.class, AABB.of(layout.bounds()));
        for (ServerPlayer player : players) {
            player.displayClientMessage(line, false);
        }
    }

    /**
     * Clears the Final Gate's seal, and nothing else.
     * <p>
     * The volume comes from {@link WardenDepthsPiece#finalGateDoor}, the same method that filled it with
     * reinforced deepslate, so opening the gate removes exactly what sealing it placed. Air-filling the
     * room's interior instead took the antechamber's sconces, its lintel and its braziers with it, and left
     * the room the player walks through to reach the boss stripped of the architecture that framed it.
     */
    private static void openGate(ServerLevel level, BoundingBox gateBox) {
        BoundingBox seal = WardenDepthsPiece.finalGateDoor(gateBox);

        for (int x = seal.minX(); x <= seal.maxX(); x++) {
            for (int y = seal.minY(); y <= seal.maxY(); y++) {
                for (int z = seal.minZ(); z <= seal.maxZ(); z++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        BlockPos gateCentre = seal.getCenter();
        level.playSound(null, gateCentre, ModSounds.DEPTHS_SEAL_SHATTER.get(), SoundSource.BLOCKS, 1.2F, 0.85F);
        WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.SEAL_SHATTER, gateCentre, 12);
    }

    /**
     * Prevents placement inside progression seal doorways or on the boss reward dais, and records
     * legitimate player-placed blocks so Shulker Boxes, beds, and camps can be picked back up.
     */
    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && player.isCreative()) {
            return;
        }

        BlockPos pos = event.getPos();
        WardenDepthsPiece piece = enclosingPiece(level, pos);
        if (piece == null) {
            return;
        }
        if (isProtectedSealOrReward(piece, pos)) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer) {
            WardenDepthsData.get(level).recordPlayerPlaced(piece.dungeonAnchor().asLong(), pos);
        }
    }

    private static boolean isProtectedSealOrReward(WardenDepthsPiece piece, BlockPos pos) {
        BoundingBox box = piece.getBoundingBox();
        return switch (piece.roomType()) {
            case DESCENT -> WardenDepthsPiece.descentSeal(box).isInside(pos);
            case FINAL_GATE -> WardenDepthsPiece.finalGateDoor(box).isInside(pos);
            case FINAL_BOSS_CHAMBER -> {
                BlockPos reward = WardenDepthsPiece.finalRewardPos(box);
                yield pos.equals(reward) || pos.equals(reward.above());
            }
            default -> false;
        };
    }

    /**
     * Keeps the dungeon's fabric out of players' hands while allowing players to break and retrieve
     * blocks they themselves placed inside the dungeon (beds, Shulker Boxes, torches, etc.).
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getPlayer().isCreative()) {
            return;
        }

        BlockPos pos = event.getPos();
        WardenDepthsPiece piece = enclosingPiece(level, pos);
        if (piece == null) {
            return;
        }

        long dungeonKey = piece.dungeonAnchor().asLong();
        WardenDepthsData data = WardenDepthsData.get(level);
        if (data.isPlayerPlaced(dungeonKey, pos)) {
            data.removePlayerPlaced(dungeonKey, pos);
            return;
        }
        event.setCanceled(true);
    }

    /** Same protection against blasts, which no dungeon mob or player-placed charge may shortcut. */
    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        event.getAffectedBlocks().removeIf(pos -> {
            StructureStart start = level.structureManager()
                    .getStructureWithPieceAt(pos, ModStructures.WARDEN_DEPTHS_KEY);
            return start != null && start.isValid();
        });
    }
}
