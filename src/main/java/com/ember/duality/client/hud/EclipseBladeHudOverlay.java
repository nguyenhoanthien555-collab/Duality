package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseMartialClientState;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.LegendaryStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Minimalist v3.0.0 Eclipse Blade martial arts crosshair HUD:
 * <ul>
 *   <li>3 sleek Kiếm Ý pips tucked cleanly right below the crosshair (only shown while holding
 *       Eclipse Blade and {@code qi > 0 || charging || harmony || dragonSlayer}).</li>
 *   <li>Subtle Vận Công charge bar directly underneath while holding Right-Click, highlighting
 *       bright white-gold inside the Perfect Timing window ({@code 26..31t}).</li>
 *   <li>Palette adapts to Solar gold, Lunar violet, or Dual-tone Hòa Khí with zero clutter.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EclipseBladeHudOverlay {

    private static final int MAX_MARKS = 5;
    private static final int STACK_OFFSET_X = 20;
    private static final int STACK_OFFSET_Y = 20;
    private static final int SYMBOL_SPACING = 12;
    private static final int READY_OFFSET_Y = 55;

    private static final int HOLY_COLOR = 0xFFFFD700;
    private static final int UNHOLY_COLOR = 0xFFB030FF;
    private static final int READY_COLOR = 0xFFFF55FF;

    // Minimalist crosshair martial HUD colors
    private static final int SOLAR_FILL = 0xFFFFCF54;
    private static final int SOLAR_TRACK = 0x44FFCF54;
    private static final int LUNAR_FILL = 0xFFC266FF;
    private static final int LUNAR_TRACK = 0x44C266FF;
    private static final int PERFECT_FLASH = 0xFFFFFAF0;
    private static final int DRAGON_SLAYER_DOT = 0xFF3EF0E0;

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof EclipseBladeItem)) return;

        renderMartialHud(mc, event.getGuiGraphics(), held);

        // Legacy mark fallback stays gated on hasAnyMarks() so zero entity sweeps occur in v3.0.0.
        if (!BladeMarksClientData.hasAnyMarks()) return;

        LivingEntity target = findLookTarget(mc);
        if (target == null) return;

        List<Boolean> marks = BladeMarksClientData.getMarks(target.getId());
        if (marks == null || marks.isEmpty()) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        boolean full = marks.size() >= MAX_MARKS;
        if (full) {
            String ready = "READY";
            int rw = mc.font.width(ready);
            g.drawString(mc.font, ready, (sw - rw) / 2, sh - READY_OFFSET_Y, READY_COLOR, false);
        }

        int totalW = marks.size() * SYMBOL_SPACING;
        int sx = sw - totalW - STACK_OFFSET_X;
        int sy = sh - STACK_OFFSET_Y - mc.font.lineHeight;
        for (int i = 0; i < marks.size(); i++) {
            boolean isHoly = marks.get(i);
            g.drawString(mc.font, isHoly ? "☀" : "☾", sx + i * SYMBOL_SPACING, sy,
                    isHoly ? HOLY_COLOR : UNHOLY_COLOR, false);
        }
    }

    private static void renderMartialHud(Minecraft mc, GuiGraphics g, ItemStack held) {
        int qi = EclipseMartialClientState.qi();
        boolean harmony = EclipseMartialClientState.harmonyActive();
        boolean dragonSlayer = EclipseMartialClientState.dragonSlayerActive();
        boolean charging = mc.player != null && mc.player.isUsingItem()
                && mc.player.getUseItem().getItem() instanceof EclipseBladeItem;

        if (qi <= 0 && !charging && !harmony && !dragonSlayer) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int baseY = sh / 2 + 12;

        int stance = EclipseMartialClientState.stance();
        int stage = LegendaryStage.of(held);
        boolean dualTone = harmony || (stage >= LegendaryStage.STAGE_ABSOLUTE && qi >= EclipseMartialState.MAX_QI);

        // 3 slim Kiếm Ý pips centered directly under crosshair
        int pipW = 9;
        int pipH = 2;
        int gap = 3;
        int totalW = pipW * 3 + gap * 2;
        int startX = cx - totalW / 2;

        for (int i = 0; i < EclipseMartialState.MAX_QI_TIERS; i++) {
            int px = startX + i * (pipW + gap);
            int tierFill = Mth.clamp(qi - i * EclipseMartialState.QI_PER_TIER, 0, EclipseMartialState.QI_PER_TIER);
            int fillColor;
            int trackColor;
            if (dualTone) {
                fillColor = (i == 0) ? SOLAR_FILL : (i == 2 ? LUNAR_FILL : PERFECT_FLASH);
                trackColor = (i == 0) ? SOLAR_TRACK : LUNAR_TRACK;
            } else if (stance == EclipseMartialState.STANCE_LUNAR) {
                fillColor = LUNAR_FILL;
                trackColor = LUNAR_TRACK;
            } else {
                fillColor = SOLAR_FILL;
                trackColor = SOLAR_TRACK;
            }

            // Subtle dark backing for readability against bright skies
            g.fill(px - 1, baseY - 1, px + pipW + 1, baseY + pipH + 1, 0x55000000);
            g.fill(px, baseY, px + pipW, baseY + pipH, trackColor);
            if (tierFill > 0) {
                int filledW = Math.max(1, Math.round(pipW * (tierFill / (float) EclipseMartialState.QI_PER_TIER)));
                g.fill(px, baseY, px + filledW, baseY + pipH, fillColor);
            }
        }

        // Tiny Sát Long resonance indicator dot on the right when active
        if (dragonSlayer) {
            int dx = startX + totalW + 4;
            g.fill(dx, baseY, dx + 2, baseY + 2, DRAGON_SLAYER_DOT);
        }

        // Subtle Vận Công charge bar directly beneath the 3 pips while holding Right-Click
        if (charging) {
            int chargeTicks = Math.max(EclipseMartialClientState.chargeTicks(),
                    mc.player.getTicksUsingItem());
            boolean perfect = EclipseMartialState.isPerfectTiming(chargeTicks);
            int barW = totalW;
            int barX = startX;
            int barY = baseY + 5;
            float progress = Mth.clamp(chargeTicks / (float) EclipseMartialState.PERFECT_WINDOW_END, 0.0f, 1.0f);

            int barColor = perfect ? PERFECT_FLASH
                    : (dualTone ? SOLAR_FILL : (stance == EclipseMartialState.STANCE_LUNAR ? LUNAR_FILL : SOLAR_FILL));

            g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 2, 0x66000000);
            g.fill(barX, barY, barX + barW, barY + 1, 0x33FFFFFF);
            int fillW = Math.round(barW * progress);
            if (fillW > 0) {
                g.fill(barX, barY, barX + fillW, barY + 1, barColor);
            }

            // Tiny Perfect Timing target notch at 26/31 (~84% along bar)
            int notchX = barX + Math.round(barW * (EclipseMartialState.PERFECT_WINDOW_START
                    / (float) EclipseMartialState.PERFECT_WINDOW_END));
            g.fill(notchX, barY - 1, notchX + 1, barY + 2, perfect ? PERFECT_FLASH : 0xAAFFFFFF);
        }
    }

    private static LivingEntity findLookTarget(Minecraft mc) {
        if (mc.player == null || mc.level == null) return null;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        AABB rayBox = new AABB(eye, eye.add(look.scale(12.0))).inflate(0.5);
        List<Entity> candidates = mc.level.getEntities(mc.player, rayBox,
                e -> e instanceof LivingEntity && e.isAlive());
        if (candidates.isEmpty()) return null;
        for (double d = 0.5; d < 12.0; d += 0.5) {
            Vec3 pos = eye.add(look.scale(d));
            AABB box = new AABB(pos.x - 0.5, pos.y - 0.5, pos.z - 0.5, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
            for (Entity e : candidates) {
                if (box.intersects(e.getBoundingBox())) {
                    return (LivingEntity) e;
                }
            }
        }
        return null;
    }
}
