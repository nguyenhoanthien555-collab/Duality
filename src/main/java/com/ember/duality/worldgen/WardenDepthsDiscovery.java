package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.worldevent.WorldEventAPI;
import com.ember.duality.worldevent.WorldEventContext;
import com.ember.duality.worldevent.WorldEventProfile;
import com.ember.duality.worldevent.WorldEventRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Turns finding a Warden Depths into a world event.
 * <p>
 * This is the trigger layer only. It decides <em>when</em> a dungeon becomes an event and hands that
 * to the World Event Framework through {@link WorldEventAPI}; the event's duration, waves, VFX, sound,
 * UI and completion wiring all come from its {@link WorldEventProfile}, loaded from
 * {@code data/duality/content/world_events/warden_depths_awakening.json} like every other Duality
 * world event. Nothing about the dungeon's generation, mobs, loot or boss is touched from here.
 * <p>
 * A dungeon is discovered the moment a player is inside one of its rooms — the structure manager is
 * asked what the player is standing in, so no separate record of where dungeons are is kept, and a
 * player walking over the surface above one has not found anything.
 * <p>
 * Activation is guarded three ways, all outliving a reload:
 * <ul>
 *   <li>a dungeon that has already awakened never awakens again, recorded in {@link WardenDepthsData};</li>
 *   <li>a cooldown in game time separates one awakening from the next, so two dungeons found back to
 *       back cannot stack events;</li>
 *   <li>an awakening already running blocks another, so several players in the same dungeon raise one
 *       event between them.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDepthsDiscovery {

    /** Profile {@code eventType} this trigger drives. Matches the content file of the same name. */
    private static final String EVENT_TYPE = "warden_depths_awakening";

    /** Ticks between discovery checks for one player. Longer than the boss check; entry is not urgent. */
    private static final int CHECK_INTERVAL = 40;

    /** Game ticks between awakenings across the save. Roughly one Minecraft day. */
    private static final long AWAKENING_COOLDOWN = 24000L;

    /** Event radius used when the profile does not set one. */
    private static final double FALLBACK_RADIUS = 96.0;

    private WardenDepthsDiscovery() {
    }

    /**
     * Awakens the dungeon a player has walked into.
     * <p>
     * Throttled, and costs one structure lookup per interval anywhere else in the world. The saved-data
     * and profile checks are only reached for a player who is actually underground in a dungeon.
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

        StructureStart dungeon = level.structureManager()
                .getStructureWithPieceAt(player.blockPosition(), ModStructures.WARDEN_DEPTHS_KEY);

        if (dungeon.isValid()) {
            awaken(level, player, dungeon.getBoundingBox());
        }
    }

    /**
     * Raises the dungeon's world event, unless it has already been raised, one is already running, or
     * the cooldown has not run out.
     * <p>
     * A missing profile is not an error: content may not have loaded yet, and the dungeon is left
     * unmarked so the next visit tries again.
     */
    private static void awaken(ServerLevel level, ServerPlayer discoverer, BoundingBox dungeon) {
        long key = keyOf(dungeon);
        WardenDepthsData data = WardenDepthsData.get(level);

        if (data.isAwakened(key) || !data.awakeningReady(level.getGameTime(), AWAKENING_COOLDOWN)) {
            return;
        }

        WorldEventProfile profile = WorldEventRegistry.getByEventType(EVENT_TYPE);
        if (profile == null) {
            return;
        }
        if (WorldEventAPI.isEventTypeActive(profile.getEventId())) {
            return;
        }

        BlockPos centre = new BlockPos(
                (dungeon.minX() + dungeon.maxX()) / 2,
                (dungeon.minY() + dungeon.maxY()) / 2,
                (dungeon.minZ() + dungeon.maxZ()) / 2);

        WorldEventContext context = WorldEventContext.builder()
                .eventType(profile.getEventId())
                .threatTier(profile.getThreatTier())
                .dimension(level.dimension().location())
                .center(centre)
                .radius(profile.getRadius() > 0.0D ? profile.getRadius() : FALLBACK_RADIUS)
                .startTime(System.currentTimeMillis())
                // The manager reads profile_id back off the context for duration, waves and completion.
                .putMetadata("profile_id", profile.getEventId().toString())
                .putMetadata("dungeon_origin", Long.toString(key))
                .putMetadata("discovered_by", discoverer.getUUID().toString())
                .build();

        UUID eventId = WorldEventAPI.createEvent(context);
        WorldEventAPI.startEvent(eventId);

        data.recordAwakening(key, level.getGameTime());
        Duality.LOGGER.info("Warden Depths awakened at {} (dungeon {})", centre, key);
    }

    /** A dungeon's identity: the packed corner of its full extent, fixed by the planner from the seed. */
    private static long keyOf(BoundingBox dungeon) {
        return new BlockPos(dungeon.minX(), dungeon.minY(), dungeon.minZ()).asLong();
    }
}
