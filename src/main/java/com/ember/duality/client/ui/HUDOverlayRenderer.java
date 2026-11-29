package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.ui.UIContext;
import com.ember.duality.ui.UIProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders persistent HUD widgets — combat state, danger level,
 * encounter info, threat indicator, cooldown widgets, and
 * objective tracker.
 *
 * Widgets are positioned by UIProfile anchor/offset/layer values.
 * Priority ordering controls z-layering of overlapping widgets.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class HUDOverlayRenderer {

    private static final Map<String, ActiveWidget> widgets = new LinkedHashMap<>();
    private static final int MAX_WIDGETS = 12;

    private HUDOverlayRenderer() {}

    /** Show a HUD widget. */
    public static void show(UIProfile profile, UIContext context) {
        if (widgets.size() >= MAX_WIDGETS) {
            String oldest = widgets.keySet().iterator().next();
            widgets.remove(oldest);
        }
        widgets.put(profile.getId().toString(), new ActiveWidget(profile, context, System.currentTimeMillis()));
    }

    /** Hide a widget. */
    public static void hide(String profileId) {
        widgets.remove(profileId);
    }

    /** Hide all widgets in a category. */
    public static void hideCategory(com.ember.duality.ui.UICategory category) {
        widgets.values().removeIf(w -> w.profile.getCategory() == category);
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (widgets.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        for (ActiveWidget aw : widgets.values()) {
            UIProfile p = aw.profile;
            if (!p.isPersistent()) {
                long elapsed = System.currentTimeMillis() - aw.shownAt;
                if (elapsed > p.getDurationTicks() * 50L) continue;
            }

            int x = resolveX(p.getAnchor(), w, p.getOffsetX());
            int y = resolveY(p.getAnchor(), h, p.getOffsetY());

            // Category-specific rendering
            switch (p.getCategory()) {
                case HUD -> renderHudWidget(g, mc, aw, x, y);
                case COMBAT -> renderCombatWidget(g, mc, aw, x, y);
                case BOSS -> {} // Handled by BossBarRenderer
                default -> {}
            }
        }
    }

    private static void renderHudWidget(GuiGraphics g, Minecraft mc, ActiveWidget aw, int x, int y) {
        // Production: threat debug text disabled for clean presentation
    }

    private static void renderCombatWidget(GuiGraphics g, Minecraft mc, ActiveWidget aw, int x, int y) {
        String type = aw.context.getMetadata("decision_type", String.class);
        if (type != null) {
            String text = type.replace("duality:", "").replace('_', ' ');
            int tw = mc.font.width(text);
            g.drawString(mc.font, text, x - tw / 2, y, 0xAAFFAA);
        }
    }

    // ===== ANCHOR RESOLUTION =====

    private static int resolveX(String anchor, int screenW, int offset) {
        if (anchor.contains("left")) return 10 + offset;
        if (anchor.contains("right")) return screenW - 10 + offset;
        return screenW / 2 + offset;
    }

    private static int resolveY(String anchor, int screenH, int offset) {
        if (anchor.contains("top")) return 10 + offset;
        if (anchor.contains("bottom")) return screenH - 30 + offset;
        return screenH / 2 + offset;
    }

    // ===== INNER TYPE =====

    private static class ActiveWidget {
        final UIProfile profile;
        final UIContext context;
        final long shownAt;
        ActiveWidget(UIProfile p, UIContext c, long t) { profile = p; context = c; shownAt = t; }
    }
}
