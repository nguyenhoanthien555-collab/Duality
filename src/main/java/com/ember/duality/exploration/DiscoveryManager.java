package com.ember.duality.exploration;

import com.ember.duality.Duality;
import com.ember.duality.world.WorldContentProfile;
import com.ember.duality.world.WorldContentRegistry;
import com.ember.duality.world.WorldContentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks per-player world discoveries (biomes, structures, dimensions, dungeons).
 * Each discovery fires exactly once per player. Reads profiles from WorldContentRegistry.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DiscoveryManager {

    /** Player UUID → set of discovered content IDs. */
    private static final Map<UUID, Set<ResourceLocation>> discovered = new ConcurrentHashMap<>();

    /** Player UUID → alignment knowledge scores. */
    private static final Map<UUID, AlignmentKnowledge> knowledge = new ConcurrentHashMap<>();

    private static final int POLL_INTERVAL = 40;

    private DiscoveryManager() {}

    // ===== TICK-DRIVEN DETECTION =====

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % POLL_INTERVAL != 0) return;

        UUID pid = player.getUUID();
        ResourceLocation biomeId = player.level().getBiome(player.blockPosition()).unwrapKey()
                .map(k -> k.location()).orElse(null);
        ResourceLocation dimId = player.level().dimension().location();

        // Check registered world content near the player
        for (WorldContentProfile profile : WorldContentRegistry.getAll()) {
            if (!profile.isEnabled()) continue;
            String profileIdStr = profile.getContentId().toString();

            // Dimension discovery
            if (profile.getType() == WorldContentType.DIMENSION
                    && profileIdStr.equals(dimId.toString())) {
                discover(pid, profile, "dimension");
            }
            // Biome discovery
            if (profile.getType() == WorldContentType.BIOME
                    && biomeId != null && profileIdStr.equals(biomeId.toString())) {
                discover(pid, profile, "biome");
            }
        }
    }

    /** Record a discovery. Idempotent — fires DiscoveryUnlocked only on first discovery. */
    public static void discover(UUID pid, WorldContentProfile profile, String triggerType) {
        Set<ResourceLocation> set = discovered.computeIfAbsent(pid, k -> ConcurrentHashMap.newKeySet());
        if (!set.add(profile.getContentId())) return; // Already discovered

        // Fire event
        MinecraftForge.EVENT_BUS.post(new DiscoveryEvents.DiscoveryUnlocked(pid, profile));

        // Track alignment knowledge
        AlignmentKnowledge ak = knowledge.computeIfAbsent(pid, k -> new AlignmentKnowledge());
        switch (profile.getAlignmentAffinity()) {
            case "LIGHT" -> ak.lightKnowledge++;
            case "DARK" -> ak.darkKnowledge++;
            case "BALANCED" -> ak.balanceKnowledge++;
        }

        Duality.LOGGER.debug("[Duality] Discovery unlocked: {} ({}) for player {}",
                profile.getDisplayName(), triggerType, pid.toString().substring(0, 8));
    }

    // ===== LIFECYCLE CLEANUP =====

    // Discoveries are session-scoped and never serialized, so the maps are pure in-memory caches keyed by
    // player UUID. Without this cleanup a singleplayer JVM that survives "Quit to Title" would carry world
    // A's discoveries into world B (a real re-discovery there fires no DiscoveryUnlocked), and a dedicated
    // server would grow the maps without bound. Same idiom as ProgressionManager / MasteryManager.
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        discovered.remove(pid);
        knowledge.remove(pid);
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        discovered.clear();
        knowledge.clear();
    }

    // ===== QUERIES =====

    public static boolean hasDiscovered(UUID pid, ResourceLocation contentId) {
        Set<ResourceLocation> set = discovered.get(pid);
        return set != null && set.contains(contentId);
    }

    public static Set<ResourceLocation> getDiscovered(UUID pid) {
        return discovered.getOrDefault(pid, Collections.emptySet());
    }

    public static AlignmentKnowledge getKnowledge(UUID pid) {
        return knowledge.computeIfAbsent(pid, k -> new AlignmentKnowledge());
    }

    /** Knowledge scores from exploration. Used by future systems. */
    public static class AlignmentKnowledge {
        public int lightKnowledge;
        public int darkKnowledge;
        public int balanceKnowledge;
    }
}
