package com.ember.duality.element.client.status;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The player-facing readout of active elemental auras: name, level, remaining duration, and a swatch in the
 * element's own colour.
 *
 * <p>Section D of the combat pass asks for this to read like the potion HUD without corrupting it. Both halves
 * are structural rather than careful:
 *
 * <ul>
 *   <li><b>No potion effect is involved.</b> Nothing here — or anywhere in this package — registers a
 *       {@code MobEffect} or applies a {@code MobEffectInstance}. An aura is read from the element store and
 *       drawn. The tempting shortcut, minting a hidden {@code MobEffect} per element so vanilla renders it for
 *       free, is exactly what would corrupt real potion effects: it puts Duality state into the same list
 *       milk buckets clear, beacons top up, and every other mod iterates.</li>
 *   <li><b>It draws below vanilla's icons, never over them.</b> The offset comes from
 *       {@link ElementStatusFormatter#topOffset}, computed from how many icon rows vanilla is actually
 *       using.</li>
 * </ul>
 *
 * <p>The swatch is drawn from each element's registered colour rather than from a texture. No element defines
 * an icon — {@code ElementDefinition.getIcon()} is null for all nine built-ins — and the approved texture set
 * is not to be added to, so colour is the honest way to make a row identifiable at a glance.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ElementStatusOverlay implements IGuiOverlay {

    public static final ElementStatusOverlay INSTANCE = new ElementStatusOverlay();

    private static final int RIGHT_MARGIN = 4;
    private static final int SWATCH_SIZE = 8;
    private static final int SWATCH_GAP = 3;
    private static final int LABEL_TIME_GAP = 6;
    private static final int PANEL_PADDING = 3;

    private static final int COLOR_TIME = 0xFFBBBBBB;
    private static final int COLOR_TARGET_HEADER = 0xFFFFAA00;

    private ElementStatusOverlay() {}

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.POTION_ICONS.id(), "element_status", INSTANCE);
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (!enabled()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || mc.screen != null) {
            return;
        }

        int y = ElementStatusFormatter.topOffset(vanillaEffectRows(player));

        if (showTargetStatus()) {
            Entity crosshair = mc.crosshairPickEntity;
            if (crosshair instanceof LivingEntity target && target.isAlive() && target != player) {
                List<ElementStatusFormatter.Row> targetRows = rowsFor(target);
                if (!targetRows.isEmpty()) {
                    drawReadout(graphics, mc.font, screenWidth, y + PANEL_PADDING,
                            target.getDisplayName().getString(), targetRows);
                }
            }
        }
    }

    /**
     * Draws one panel of rows, right-aligned, and returns the y immediately below it.
     *
     * <p>The panel is sized from the widest row before anything is drawn, so the background cannot end up
     * narrower than its contents on a long element name in a translated locale.
     */
    private static int drawReadout(@Nonnull GuiGraphics graphics, @Nonnull Font font, int screenWidth,
                                   int top, @Nullable String header,
                                   @Nonnull List<ElementStatusFormatter.Row> rows) {
        List<String> labels = new ArrayList<>(rows.size());
        List<String> times = new ArrayList<>(rows.size());
        int widest = header == null ? 0 : font.width(header);

        for (ElementStatusFormatter.Row row : rows) {
            String label = ElementStatusFormatter.label(nameOf(row), row.intensity());
            if (showStacks() && row.stacks() > 1) {
                label = label + " x" + row.stacks();
            }
            String time = ElementStatusFormatter.formatDuration(row.remainingTicks());
            labels.add(label);
            times.add(time);
            widest = Math.max(widest, SWATCH_SIZE + SWATCH_GAP + font.width(label) + LABEL_TIME_GAP + font.width(time));
        }

        int lineCount = rows.size() + (header == null ? 0 : 1);
        int panelHeight = lineCount * ElementStatusFormatter.ROW_HEIGHT + PANEL_PADDING;
        int right = screenWidth - RIGHT_MARGIN;
        int left = right - widest;

        double opacity = backgroundOpacity();
        if (opacity > 0.0) {
            int alpha = ((int) (opacity * 255.0) & 0xFF) << 24;
            graphics.fill(left - PANEL_PADDING, top - PANEL_PADDING, right + PANEL_PADDING,
                    top + panelHeight, alpha | 0x101015);
        }

        int y = top;

        if (header != null) {
            graphics.drawString(font, header, right - font.width(header), y, COLOR_TARGET_HEADER, false);
            y += ElementStatusFormatter.ROW_HEIGHT;
        }

        for (int i = 0; i < rows.size(); i++) {
            ElementStatusFormatter.Row row = rows.get(i);
            String label = labels.get(i);
            String time = times.get(i);
            int color = ElementStatusFormatter.opaque(row.color());

            int rowWidth = SWATCH_SIZE + SWATCH_GAP + font.width(label) + LABEL_TIME_GAP + font.width(time);
            int x = right - rowWidth;

            graphics.fill(x, y, x + SWATCH_SIZE, y + SWATCH_SIZE, color);
            graphics.drawString(font, label, x + SWATCH_SIZE + SWATCH_GAP, y, color, false);
            graphics.drawString(font, time, right - font.width(time), y, COLOR_TIME, false);

            y += ElementStatusFormatter.ROW_HEIGHT;
        }

        return top + panelHeight;
    }

    /**
     * The rows for one entity, read from the client element cache and capped by config.
     *
     * <p>An element with no registered definition is skipped rather than drawn with placeholder text: without
     * a definition there is no name, no colour and no priority, so a row for it would be three unknowns and a
     * countdown.
     */
    @Nonnull
    private static List<ElementStatusFormatter.Row> rowsFor(@Nonnull LivingEntity entity) {
        List<AfflictionSnapshot> active = ElementAPI.getClientElements(entity.getUUID());
        if (active.isEmpty()) {
            return List.of();
        }

        List<ElementStatusFormatter.Row> rows = new ArrayList<>(active.size());
        for (AfflictionSnapshot snapshot : active) {
            if (snapshot == null || snapshot.remainingDuration() <= 0) {
                continue;
            }
            ElementDefinition def = ElementRegistry.get(snapshot.elementId());
            if (def == null) {
                continue;
            }
            rows.add(new ElementStatusFormatter.Row(
                    snapshot.elementId(),
                    def.getDisplayNameKey(),
                    def.getColor(),
                    snapshot.intensity(),
                    snapshot.stackCount(),
                    snapshot.remainingDuration(),
                    def.getPriority()));
        }

        List<ElementStatusFormatter.Row> ordered = ElementStatusFormatter.order(rows);
        int max = maxRows();
        return ordered.size() <= max ? ordered : ordered.subList(0, max);
    }

    @Nonnull
    private static String nameOf(@Nonnull ElementStatusFormatter.Row row) {
        return Component.translatable(row.displayNameKey()).getString();
    }

    /**
     * How many rows of effect icons vanilla is drawing, by the same rule vanilla uses.
     *
     * <p>Only effects whose icon is actually shown are counted: an ambient beacon effect with the icon
     * suppressed takes no space, so counting it would leave a gap the player cannot account for.
     */
    private static int vanillaEffectRows(@Nonnull Player player) {
        boolean beneficial = false;
        boolean other = false;
        for (MobEffectInstance instance : player.getActiveEffects()) {
            if (!instance.showIcon()) {
                continue;
            }
            if (instance.getEffect().isBeneficial()) {
                beneficial = true;
            } else {
                other = true;
            }
        }
        return ElementStatusFormatter.vanillaEffectRows(beneficial, other);
    }

    // ═══════════════════════════════════════════
    // CONFIG ACCESS — null-safe so a HUD frame cannot crash on an unloaded spec
    // ═══════════════════════════════════════════

    private static boolean enabled() {
        return ElementStatusHudConfig.enableStatusHud == null
                || ElementStatusHudConfig.enableStatusHud.get();
    }

    private static boolean showTargetStatus() {
        return ElementStatusHudConfig.showTargetStatus == null
                || ElementStatusHudConfig.showTargetStatus.get();
    }

    private static boolean showStacks() {
        return ElementStatusHudConfig.showStacks == null
                || ElementStatusHudConfig.showStacks.get();
    }

    private static double backgroundOpacity() {
        return ElementStatusHudConfig.backgroundOpacity != null
                ? ElementStatusHudConfig.backgroundOpacity.get() : 0.5;
    }

    private static int maxRows() {
        return Math.max(1, ElementStatusHudConfig.maxRows != null
                ? ElementStatusHudConfig.maxRows.get() : 9);
    }
}
