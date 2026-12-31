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
        com.ember.duality.element.skill.client.ClientSkillData.reset();
        com.ember.duality.worldgen.client.WardenDepthsVfxRenderer.clear();
        com.ember.duality.saber.client.SaberHitVfxRenderer.clear();
        com.ember.duality.eclipse.client.EclipseBurstVfxRenderer.clear();
        com.ember.duality.aethernox.client.AethernoxVfxRenderer.clear();
        com.ember.duality.client.render.curio.DualityCurioOrbitRenderer.clear();
        com.ember.duality.worldgen.wardendepths.client.WardenDepthsAtmosphereHandler.clear();
        com.ember.duality.client.render.reaction.ReactionVfxCatalog.clear();
        com.ember.duality.client.render.ReactionTextRenderer.clear();
        com.ember.duality.element.client.ElementAuraRenderer.clear();
        com.ember.duality.element.projectile.client.ProjectileTrailRenderer.clear();
        com.ember.duality.element.combat.client.ClientCombatFeedback.clear();
        com.ember.duality.client.vfx.SpellCastAnimationController.clear();
        com.ember.duality.client.vfx.SigilRitualVfxRenderer.clear();
        com.ember.duality.client.vfx.RitualCameraShake.clear();
        com.ember.duality.forge.client.EquinoxForgeVfxRenderer.clear();
        com.ember.duality.staffscythe.client.StaffScytheVfxRenderer.clear();
        com.ember.duality.combat.dash.client.PhantomDashVfxRenderer.clear();
        com.ember.duality.dawnseraph.client.DawnSeraphVfxRenderer.clear();
        com.ember.duality.entity.mob.client.V4MobVfxRenderer.clear();
        shutdownRenderers();
    }

    /** Client-side dimension change / respawn — clear world-positioned effects in SP & MP. */
    @SubscribeEvent
    public static void onClientPlayerClone(net.minecraftforge.client.event.ClientPlayerNetworkEvent.Clone event) {
        clearClientWorldEffects();
    }

    /** Dimension change — stop world-positioned effects. */
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        Duality.LOGGER.debug("RendererManager: dimension changed — partial cleanup");
        SoundRenderer.stopCategory(com.ember.duality.sound.SoundCategory.WORLD);
        VFXRenderer.stopCategory(com.ember.duality.vfx.VFXCategory.WORLD);
        VFXRenderer.stopCategory(com.ember.duality.vfx.VFXCategory.AREA);
        net.minecraft.client.Minecraft.getInstance().execute(RendererManager::clearClientWorldEffects);
    }

    private static void clearClientWorldEffects() {
        com.ember.duality.forge.client.EquinoxForgeVfxRenderer.clear();
        com.ember.duality.staffscythe.client.StaffScytheVfxRenderer.clear();
        com.ember.duality.combat.dash.client.PhantomDashVfxRenderer.clear();
        com.ember.duality.dawnseraph.client.DawnSeraphVfxRenderer.clear();
        com.ember.duality.entity.mob.client.V4MobVfxRenderer.clear();
        com.ember.duality.client.render.reaction.ReactionVfxCatalog.clear();
        com.ember.duality.client.render.ReactionTextRenderer.clear();
        com.ember.duality.element.client.ElementAuraRenderer.clear();
        com.ember.duality.element.projectile.client.ProjectileTrailRenderer.clear();
        com.ember.duality.element.combat.client.ClientCombatFeedback.clear();
        com.ember.duality.client.vfx.SpellCastAnimationController.clear();
        com.ember.duality.client.vfx.SigilRitualVfxRenderer.clear();
        com.ember.duality.client.vfx.RitualCameraShake.clear();
        com.ember.duality.trident.client.TridentImpactVfxRenderer.clear();
    }

    /** Resource reload — rebuild caches. */
    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        Duality.LOGGER.debug("RendererManager: resources reloaded — refreshing caches");
        SoundCache.clear();
        VFXCache.clear();
        CombatFeelCache.clear();
    }

    /** World tick while renderers are active — reserved (do not wipe initialized SoundCache!). */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        // SoundCache / VFXCache are cleared explicitly on resource reload instead of every 200 ticks.
    }

    // ===== QUERIES =====

    public static boolean areRenderersActive() { return renderersActive; }
}
