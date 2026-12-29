package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.worldevent.WorldEventAPI;
import com.ember.duality.worldevent.WorldEventContext;
import com.ember.duality.worldevent.WorldEventProfile;
import com.ember.duality.worldevent.WorldEventRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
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

        WardenDepthsLayout layout = layoutAt(level, player.blockPosition());
        if (layout != null) {
            awaken(level, player, layout);
        }
    }

    /**
     * Resolves the full dungeon layout for the room enclosing {@code pos}, iterating every matching
     * structure start shard and guarding against legacy pieces whose replan does not contain them.
     */
    private static WardenDepthsLayout layoutAt(ServerLevel level, BlockPos pos) {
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
                if (piece instanceof WardenDepthsPiece room && room.getBoundingBox().isInside(pos)) {
                    WardenDepthsLayout layout = room.dungeonLayout();
                    if (layout.contains(room.getBoundingBox())) {
                        return layout;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Raises the dungeon's world event centered on the discovering player, unless it has already been
     * raised, one is already running, or the cooldown has not run out.
     */
    private static void awaken(ServerLevel level, ServerPlayer discoverer, WardenDepthsLayout layout) {
        long key = layout.key();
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

        // Center on the discovering player so the radius covers their immediate entry area rather than
        // a midpoint ~220 blocks south along the dungeon spine.
        BlockPos centre = discoverer.blockPosition();
        double radius = profile.getRadius() > 0.0D ? profile.getRadius() : FALLBACK_RADIUS;

        WorldEventContext context = WorldEventContext.builder()
                .eventType(profile.getEventId())
                .threatTier(profile.getThreatTier())
                .dimension(level.dimension().location())
                .center(centre)
                .radius(radius)
                .startTime(System.currentTimeMillis())
                // The manager reads profile_id back off the context for duration, waves and completion.
                .putMetadata("profile_id", profile.getEventId().toString())
                .putMetadata("dungeon_origin", Long.toString(key))
                .putMetadata("discovered_by", discoverer.getUUID().toString())
                .build();

        UUID eventId = WorldEventAPI.createEvent(context);
        WorldEventAPI.startEvent(eventId);

        data.recordAwakening(key, level.getGameTime());
        level.playSound(null, centre, ModSounds.DEPTHS_AWAKEN.get(), SoundSource.AMBIENT, 1.0F, 1.0F);
        WardenDepthsVfxPacket.sendNear(level, WardenDepthsVfxPacket.Type.AWAKEN_PULSE, centre, (int) Math.min(48.0D, radius));
        Duality.LOGGER.info("Warden Depths awakened at {} (dungeon {})", centre, key);
    }
}
