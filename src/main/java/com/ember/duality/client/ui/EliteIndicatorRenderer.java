package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteEvents;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Lightweight multi-entity HUD indicator for elite mobs.
 *
 * Renders color-coded rarity indicators near elite entity positions
 * projected to screen space. Each elite gets a small colored diamond
 * and name tag. Completely separate from BossBarRenderer — does not
 * use boss bar UI at all.
 *
 * Limited by Forge EVENT_BUS single-player visibility (known gap #6).
 *
 * <p>The tracking map is reached from two threads and is guarded accordingly. {@code EliteSpawned} and
 * {@code EliteDefeated} are posted from the server thread — elite selection runs during spawn, and the
 * defeat post comes off a death event — while {@link #onRenderOverlay} walks the same map on the render
 * thread. Iterating an unsynchronized {@link LinkedHashMap} while another thread inserts into it throws
 * {@link java.util.ConcurrentModificationException}, and single-player, the one case where this HUD sees
 * these events at all, is exactly the case where both threads live in one process.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EliteIndicatorRenderer {

    /**
     * Tracked elites in insertion order, which is both the eviction order and the row order on screen.
     * Guarded by its own monitor: {@link Collections#synchronizedMap} makes each single call safe on its
     * own, but iteration still has to hold the lock explicitly.
     */
    private static final Map<UUID, EliteIndicator> indicators =
            Collections.synchronizedMap(new LinkedHashMap<>());
    private static final int MAX_INDICATORS = 16;

    private EliteIndicatorRenderer() {}

    // ===== EVENT-DRIVEN TRACKING (client-safe — subscribes to Forge events) =====

    @SubscribeEvent
    public static void onEliteSpawned(EliteEvents.EliteSpawned event) {
        track(event.getEntity(), event.getProfile());
    }

    @SubscribeEvent
    public static void onEliteDefeated(EliteEvents.EliteDefeated event) {
        untrack(event.getEntity().getUUID());
    }

    // ===== MANUAL TRACK/UNTRACK (called from event handlers or API consumers) =====
    public static void track(LivingEntity entity, EliteProfile profile) {
        // One block, because size-then-evict-then-insert is three calls: a second thread inserting
        // between them would leave the map above MAX_INDICATORS.
        synchronized (indicators) {
            if (indicators.size() >= MAX_INDICATORS) {
                UUID oldest = indicators.keySet().iterator().next();
                indicators.remove(oldest);
            }
            indicators.put(entity.getUUID(), new EliteIndicator(entity, profile));
        }
    }

    /** Remove an elite from HUD display. */
    public static void untrack(UUID entityId) {
        indicators.remove(entityId);
    }

    // ===== RENDER =====
    //
    // Removed 2026-09-14 at the owner's request — the right-edge elite list ("Skeletal Lord",
    // up to 16 rows) was screen furniture they never asked for, and it filled on its own from
    // natural elite spawns. Tracking stays so the event API and any future consumer still see
    // the same state; nothing draws.

    /**
     * The indicator colour for an elite: its own authored {@code indicatorColor}, or its threat tier's
     * colour if it has none.
     *
     * <p>Every one of the seventeen profiles authors a distinct {@code indicatorColor} — {@code #4B0082}
     * for the Ancient Revenant, {@code #C0C0C0} for the Skeletal Lord, and so on — and
     * {@code EliteProfile.UiHints} was the one part of a profile nothing read at all, so all seventeen
     * collapsed into the six tier colours below and this indicator could not tell two elites of the same
     * tier apart. The tier colour stays as the fallback, because it is the only answer available for a
     * profile whose colour is unparseable or absent.
     */
    private static int resolveColor(EliteProfile profile) {
        EliteProfile.UiHints hints = profile.getUiHints();
        if (hints != null) {
            int authored = parseColor(hints.indicatorColor());
            if (authored >= 0) return authored;
        }
        return resolveTierColor(profile.getThreatTier());
    }

    /** An {@code #RRGGBB} string as a colour, or -1 if it is not one. Mirrors InvasionBannerRenderer. */
    private static int parseColor(String hex) {
        if (hex == null || hex.isEmpty()) return -1;
        try {
            return Integer.parseInt(hex.replace("#", ""), 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int resolveTierColor(ThreatTier tier) {
        return switch (tier) {
            case GODLIKE -> 0xFF4400;
            case LEGENDARY -> 0xFFAA00;
            case EPIC -> 0xAA44FF;
            case RARE -> 0x4488FF;
            case UNCOMMON -> 0x44FF44;
            default -> 0xAAAAAA;
        };
    }

    private static class EliteIndicator {
        final LivingEntity entity;
        final EliteProfile profile;
        EliteIndicator(LivingEntity e, EliteProfile p) { entity = e; profile = p; }
    }
}
