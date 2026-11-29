package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.item.EclipseBladeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof EclipseBladeItem)) return;

        // Nothing marked anywhere means no look-target can have marks, so the raycast is skipped —
        // the common case for a player who is merely holding the blade.
        if (!BladeMarksClientData.hasAnyMarks()) return;

        LivingEntity target = findLookTarget(mc);
        if (target == null) return;

        List<Boolean> marks = BladeMarksClientData.getMarks(target.getId());
        if (marks == null || marks.isEmpty()) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        boolean full = marks.size() >= MAX_MARKS;

        // READY — center-bottom, above hotbar
        if (full) {
            String ready = "READY";
            int rw = mc.font.width(ready);
            g.drawString(mc.font, ready, (sw - rw) / 2, sh - READY_OFFSET_Y, READY_COLOR, false);
        }

        // Stack counter — bottom-right
        int totalW = marks.size() * SYMBOL_SPACING;
        int sx = sw - totalW - STACK_OFFSET_X;
        int sy = sh - STACK_OFFSET_Y - mc.font.lineHeight;

        for (int i = 0; i < marks.size(); i++) {
            boolean isHoly = marks.get(i);
            String symbol = isHoly ? "☀" : "☾";
            int color = isHoly ? HOLY_COLOR : UNHOLY_COLOR;
            g.drawString(mc.font, symbol, sx + i * SYMBOL_SPACING, sy, color, false);
        }
    }

    /**
     * The entity the player is looking at within 12 blocks, or null.
     *
     * <p>ONE QUERY, NOT TWENTY-FOUR. This runs every GUI frame the blade is held, and the old body called
     * {@code mc.level.getEntities} once per half-block step of the ray — an AABB, a lambda and an entity
     * section sweep each, 24 times a frame. The candidates along the whole 12-block ray are now gathered
     * by a single query over the ray's bounding box, and the same half-block steps pick the first living
     * candidate from that list in memory: the same first-entity-along-the-look-line result, without the
     * per-step section sweeps.
     */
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
