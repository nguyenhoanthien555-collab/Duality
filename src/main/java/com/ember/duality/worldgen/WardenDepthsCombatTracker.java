package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteEvents;
import com.ember.duality.elite.EliteManager;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Runtime half of Warden Depths combat rooms: arms combat rooms on the main server thread, finishes off the mobs
 * placed, and watches them die.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDepthsCombatTracker {

    private static final int CHECK_INTERVAL = 20;

    private WardenDepthsCombatTracker() {
    }

    /**
     * Arms the combat room a player has walked into on the main server thread.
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

        WardenDepthsPiece room = combatRoomAt(level, player.blockPosition());
        if (room != null) {
            WardenDepthsSpawner.populate(level, room.getBoundingBox(), room.tier());
        }
    }

    private static WardenDepthsPiece combatRoomAt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager()
                .getStructureWithPieceAt(pos, ModStructures.WARDEN_DEPTHS_KEY);

        if (!start.isValid()) {
            return null;
        }

        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof WardenDepthsPiece room
                    && room.roomType() == WardenRoomType.COMBAT
                    && room.getBoundingBox().isInside(pos)) {
                return room;
            }
        }

        return null;
    }

    /**
     * Runs Duality's spawn pipeline over a dungeon mob on its first join.
     * <p>
     * Fires at default priority so it lands before {@code MobRarityEvents.onMobFinalizeSpawn}, which
     * subscribes at {@code LOW} — the rarity and elite roll happens inside the event this posts.
     */
    @SubscribeEvent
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

        DifficultyInstance difficulty = level.getCurrentDifficultyAt(mob.blockPosition());
        ForgeEventFactory.onFinalizeSpawn(mob, level, difficulty, MobSpawnType.STRUCTURE, null, null);

        if (data.getBoolean(WardenDepthsSpawner.TAG_CHAMPION)) {
            promote(mob);
        }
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

    /** Counts a dungeon mob's death against its room, and reports the death that empties it. */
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

        long room = data.getLong(WardenDepthsSpawner.TAG_ROOM);
        int total = data.getInt(WardenDepthsSpawner.TAG_ROOM_TOTAL);

        if (WardenDepthsData.get(level).recordKill(room, total)) {
            Duality.LOGGER.debug("Warden Depths combat room cleared: {}", room);
        }
    }
}
