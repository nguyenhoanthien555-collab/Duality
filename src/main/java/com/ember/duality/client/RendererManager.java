package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.client.hud.BalanceClientData;
import com.ember.duality.client.combatfeel.CombatFeelCache;
import com.ember.duality.client.combatfeel.CombatFeelRenderer;
import com.ember.duality.client.sound.SoundCache;
import com.ember.duality.client.sound.SoundRenderer;
import com.ember.duality.client.vfx.VFXCache;
import com.ember.duality.client.vfx.VFXRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Central lifecycle manager for all client-side renderers.
 *
 * Handles initialization, shutdown, and cleanup across:
 * - World leave / join
 * - Dimension change
 * - Server disconnect
 * - Resource reload (tags, recipes, sounds)
 * - Game exit
 *
 * Each lifecycle event triggers coordinated cleanup across all
 * renderer modules — stopping sounds, removing particles,
 * clearing caches, and releasing resources.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class RendererManager {

    private static boolean renderersActive;

    private RendererManager() {}

    // ===== LIFECYCLE =====

    /** Initialize all renderers. Called on first client tick by ClientBootstrap. */
    public static void initRenderers() {
        if (renderersActive) return;
        renderersActive = true;

        Duality.LOGGER.info("RendererManager: initializing all renderers");
        Duality.LOGGER.info("  Sound:      {} profiles", SoundCache.size());
        Duality.LOGGER.info("  VFX:        {} profiles", VFXCache.size());
        Duality.LOGGER.info("  CombatFeel: {} profiles", CombatFeelCache.size());
        Duality.LOGGER.info("  UI:         BossBar/HUD/Toast/Loot/Codex/Overlay active");
    }

    /** Shutdown all renderers and clear state. */
    public static void shutdownRenderers() {
        if (!renderersActive) return;
        renderersActive = false;

        Duality.LOGGER.info("RendererManager: shutting down all renderers");
        SoundRenderer.shutdown();
        VFXRenderer.shutdown();
        CombatFeelRenderer.shutdown();
        SoundCache.clear();
        VFXCache.clear();
        CombatFeelCache.clear();
    }

    // ===== FORGE LIFECYCLE HOOKS =====

    /** Log out of server — full shutdown. */
    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Duality.LOGGER.debug("RendererManager: client logging out");
        if (event.getPlayer() != null) BalanceClientData.clear(event.getPlayer().getUUID());
        // Not keyed by player, so it cannot be cleared per player -- and it has to be cleared, because the
        // server only sends these counters when they change. A board left standing at the moment of
        // disconnect would otherwise still be in the next world's tooltips.
        com.ember.duality.client.hud.LegendaryStacksClientData.reset();
        // Same reasoning, keyed by entity id: the server only syncs marks when they change, so a
        // mark left standing at disconnect would survive into the next world, where a recycled
        // entity id could read as marked. (A dimension change is NOT cleared — entity ids stay
        // session-unique, and the marks are still true of entities left behind in the old dim.)
        com.ember.duality.client.hud.BladeMarksClientData.clear();
        // The saber trail holds live slashes keyed by wielder UUID and aged by game time. Both
        // reset in a new world (fresh UUIDs, game time back to 0), so a slash carried across the
        // disconnect would render from a nonsense age on wielders who do not exist. It is not
        // keyed by player, so it clears here, like the legendary stacks.
        com.ember.duality.saber.client.SaberTrailRenderer.clear();
        // The plunge rings are aged by game time too, and equally not keyed by player — a ring left
        // standing at disconnect would render from a nonsense age in the next world. Clears with the trail.
        com.ember.duality.saber.client.SaberPlungeRingRenderer.clear();
        shutdownRenderers();
    }

    /** Dimension change — stop world-positioned effects. */
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        Duality.LOGGER.debug("RendererManager: dimension changed — partial cleanup");
        SoundRenderer.stopCategory(com.ember.duality.sound.SoundCategory.WORLD);
        VFXRenderer.stopCategory(com.ember.duality.vfx.VFXCategory.WORLD);
        VFXRenderer.stopCategory(com.ember.duality.vfx.VFXCategory.AREA);
    }

    /** Resource reload — rebuild caches. */
    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        Duality.LOGGER.debug("RendererManager: resources reloaded — refreshing caches");
        SoundCache.clear();
        VFXCache.clear();
        CombatFeelCache.clear();
    }

    /** World tick while renderers are active — remove expired effects. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!renderersActive) return;

        // Periodic idle cleanup every 200 ticks (10 seconds)
        if (net.minecraft.client.Minecraft.getInstance().level != null
                && net.minecraft.client.Minecraft.getInstance().level.getGameTime() % 200 == 0) {
            SoundCache.clear(); // Prevent unbounded cache growth
        }
    }

    // ===== QUERIES =====

    public static boolean areRenderersActive() { return renderersActive; }
}
