package com.ember.duality.weapon.skill.client;

import com.ember.duality.keybind.ModKeybinds;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.skilltree.AnimeCapstoneWheelBridge;
import com.ember.duality.skilltree.client.ClientSkillTreeState;
import com.ember.duality.weapon.skill.C2SWeaponSkillPacket;
import com.ember.duality.weapon.skill.SkillWheelProvider;
import com.ember.duality.weapon.skill.WeaponSkillEntry;
import com.ember.duality.weapon.skill.WeaponSkillSelection;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * Radial Xianxia ink-and-gold Skill Wheel opened while holding {@code R} (or rebound key/mouse)
 * with a {@link SkillWheelProvider} weapon equipped, or in standalone Capstone mode when an Anime
 * Capstone Ultimate is unlocked without holding a {@link SkillWheelProvider}. Hover cursor over a
 * wedge and release to equip that single active skill (cast with {@code V} or rebound key).
 */
public class WeaponSkillWheelScreen extends Screen {

    private final List<WeaponSkillEntry> skills;
    private final String formKey;
    private final int weaponSkillCount;
    private final boolean standaloneCapstone;
    private int hoveredIndex;
    private int openTicks = 0;

    public WeaponSkillWheelScreen(List<WeaponSkillEntry> skills, String formKey, int initialIndex) {
        this(skills, formKey, initialIndex, skills != null ? skills.size() : 0, false);
    }

    public WeaponSkillWheelScreen(List<WeaponSkillEntry> skills,
                                  String formKey,
                                  int initialIndex,
                                  int weaponSkillCount,
                                  boolean standaloneCapstone) {
        super(Component.literal("Skill Wheel"));
        this.skills = skills != null ? skills : List.of();
        this.formKey = formKey != null ? formKey : "";
        this.weaponSkillCount = Math.max(0, weaponSkillCount);
        this.standaloneCapstone = standaloneCapstone;
        this.hoveredIndex = WeaponSkillSelection.clampIndex(initialIndex, this.skills.size());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        openTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || skills.isEmpty()) {
            onClose();
            return;
        }
        ItemStack main = mc.player.getMainHandItem();
        if (standaloneCapstone) {
            if (main.getItem() instanceof SkillWheelProvider || !ClientSkillTreeState.hasUnlockedCapstone()) {
                onClose();
                return;
            }
        } else {
            if (!(main.getItem() instanceof SkillWheelProvider provider)
                    || !this.formKey.equals(provider.getWheelFormKey(main))) {
                onClose();
                return;
            }
        }
        // Check raw GLFW key OR mouse-button state so rebinds work cleanly without trapping focus
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = ModKeybinds.SKILL_WHEEL.getKey();
        boolean stillHeld = key.getValue() >= 0 && (key.getType() == InputConstants.Type.MOUSE
                ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(window, key.getValue()));
        if (!stillHeld && openTicks >= 1) {
            commitAndClose();
        }
    }

    private void commitAndClose() {
        if (!skills.isEmpty()) {
            int safeHover = WeaponSkillSelection.clampIndex(hoveredIndex, skills.size());
            WeaponSkillEntry chosen = skills.get(safeHover);
            if (AnimeCapstoneWheelBridge.isCapstoneEntry(chosen)) {
                if (!standaloneCapstone) {
                    WeaponSkillSelection.setClientWithCapstone(
                            formKey, WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX, weaponSkillCount);
                }
            } else if (!standaloneCapstone && weaponSkillCount > 0) {
                int weaponIdx = WeaponSkillSelection.clampIndex(safeHover, weaponSkillCount);
                WeaponSkillSelection.setClientWithCapstone(formKey, weaponIdx, weaponSkillCount);
                ModNetwork.CHANNEL.sendToServer(new C2SWeaponSkillPacket(
                        C2SWeaponSkillPacket.ACTION_SELECT, weaponIdx, 0));
            }
        }
        ModKeybinds.SKILL_WHEEL.setDown(false);
        onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        updateHover(mouseX, mouseY);
        if (button == 0) {
            commitAndClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        updateHover(mouseX, mouseY);
    }

    private void updateHover(double mouseX, double mouseY) {
        if (skills.isEmpty()) return;
        if (skills.size() == 1) {
            this.hoveredIndex = 0;
            return;
        }
        double cx = this.width * 0.5;
        double cy = this.height * 0.5;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        if (dx * dx + dy * dy < 18.0 * 18.0) {
            return; // center deadzone keeps current selection
        }
        double angle = Math.atan2(dy, dx) + Math.PI * 0.5;
        if (angle < 0.0) angle += Math.PI * 2.0;
        double sector = (Math.PI * 2.0) / skills.size();
        int idx = (int) Math.floor((angle + sector * 0.5) / sector) % skills.size();
        this.hoveredIndex = WeaponSkillSelection.clampIndex(idx, skills.size());
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (skills.isEmpty()) return;
        updateHover(mouseX, mouseY);
        int n = skills.size();
        int cx = this.width / 2;
        int cy = this.height / 2;
        int radius = n == 1 ? 68 : (n >= 4 ? 112 : 88);

        gg.fill(0, 0, this.width, this.height, 0x4405070D);
        drawCircleBorder(gg, cx, cy, radius + 24, 0x55F4CB73);
        drawCircleBorder(gg, cx, cy, 34, 0x66F4CB73);

        WeaponSkillEntry active = skills.get(WeaponSkillSelection.clampIndex(hoveredIndex, n));
        String centerSub = active.manaLabel();
        if (AnimeCapstoneWheelBridge.isCapstoneEntry(active)) {
            int cdTicks = ClientSkillTreeState.getUltimateCooldownTicks();
            if (cdTicks > 0) {
                centerSub = String.format(Locale.ROOT, "CD: %.1fs", cdTicks / 20.0);
            }
        }

        gg.drawCenteredString(this.font, active.displayName(), cx, cy - 8, 0xFFF4CB73);
        gg.drawCenteredString(this.font, centerSub, cx, cy + 4, 0xFF72E8F8);
        int promptY = Math.min(this.height - 14, cy + radius + 54);
        String promptText = standaloneCapstone ? "Press V to cast \u00B7 Release to close" : "Release to equip";
        var pose = gg.pose();
        pose.pushPose();
        pose.translate(cx, promptY, 0.0f);
        pose.scale(0.80f, 0.80f, 1.0f);
        gg.drawCenteredString(this.font, promptText, 0, 0, 0x99D9D2C5);
        pose.popPose();

        for (int i = 0; i < n; i++) {
            WeaponSkillEntry e = skills.get(i);
            double ang = -Math.PI * 0.5 + (i * Math.PI * 2.0 / n);
            int nx = cx + Mth.floor(Math.cos(ang) * radius);
            int ny = cy + Mth.floor(Math.sin(ang) * radius);
            boolean sel = (i == hoveredIndex);

            int textW = Math.max(this.font.width(e.displayName()), this.font.width(e.shortDesc()));
            int boxW = Math.max(118, Math.min(160, textW + 14));
            int boxH = 38;
            int x0 = nx - boxW / 2;
            int y0 = ny - boxH / 2;
            int rgb = e.accentRgb() & 0x00FFFFFF;
            int bg = sel ? 0xE6151929 : 0xB80A0D16;
            int border = sel ? (0xFF000000 | rgb) : 0x66FFFFFF;

            gg.fill(x0, y0, x0 + boxW, y0 + boxH, bg);
            gg.renderOutline(x0, y0, boxW, boxH, border);
            if (sel) {
                gg.renderOutline(x0 - 1, y0 - 1, boxW + 2, boxH + 2, 0x88000000 | rgb);
            }
            String title = this.font.plainSubstrByWidth(e.displayName(), boxW - 8);
            String desc = this.font.plainSubstrByWidth(e.shortDesc(), boxW - 8);
            gg.drawCenteredString(this.font, title, nx, y0 + 6, sel ? 0xFFFFF7E0 : 0xFFCCCCCC);
            gg.drawCenteredString(this.font, desc, nx, y0 + 20, sel ? 0xFFE6C87D : 0xFF8C93A4);
        }
        super.render(gg, mouseX, mouseY, partialTick);
    }

    private static void drawCircleBorder(GuiGraphics gg, int cx, int cy, int r, int color) {
        int segs = 36;
        for (int i = 0; i < segs; i++) {
            double a = (i * Math.PI * 2.0) / segs;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            gg.fill(px - 1, py - 1, px + 1, py + 1, color);
        }
    }
}
