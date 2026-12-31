package com.ember.duality.weapon.skill.client;

import com.ember.duality.Duality;
import com.ember.duality.skilltree.AnimeBranchId;
import com.ember.duality.skilltree.AnimeCapstoneWheelBridge;
import com.ember.duality.skilltree.client.ClientSkillTreeState;
import com.ember.duality.weapon.skill.SkillWheelProvider;
import com.ember.duality.weapon.skill.WeaponSkillEntry;
import com.ember.duality.weapon.skill.WeaponSkillSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Whisper-quiet minimal skill indicator:
 * <ul>
 *   <li>While holding a {@link SkillWheelProvider} (e.g. Staff-Scythe), shows a small faded active
 *       skill name beside the hotbar (including the unlocked Anime Capstone when selected).</li>
 *   <li>When NOT holding a {@link SkillWheelProvider}, weapon skills are strictly hidden; if an
 *       Anime Capstone is unlocked, renders only a minimal sleek icon pip / hairline recharge bar
 *       beside the hotbar with zero text spam.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WeaponSkillHudOverlay {

    private static final float TEXT_SCALE = 0.68f;
    private static int lastIdx = -1;
    private static String lastForm = "";
    private static long lastChangeMs = 0L;

    private WeaponSkillHudOverlay() {}

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "weapon_skill_wheel_hud", (gui, gg, partialTick, w, h) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.screen instanceof WeaponSkillWheelScreen) return;

            String capstoneBranchId = ClientSkillTreeState.getUnlockedCapstoneBranchId();
            boolean hasCapstone = !capstoneBranchId.isEmpty();
            ItemStack main = mc.player.getMainHandItem();

            if (main.getItem() instanceof SkillWheelProvider provider) {
                List<WeaponSkillEntry> weaponSkills = provider.getWheelSkills(main);
                List<WeaponSkillEntry> wheelSkills = AnimeCapstoneWheelBridge.resolveWheelSkills(weaponSkills, capstoneBranchId);
                if (wheelSkills.isEmpty()) return;

                String formKey = provider.getWheelFormKey(main);
                int selection = WeaponSkillSelection.getClientWithCapstone(formKey, weaponSkills.size(), hasCapstone);
                int slot = AnimeCapstoneWheelBridge.slotIndexForSelection(selection, weaponSkills.size(), hasCapstone);
                if (slot < 0 || slot >= wheelSkills.size()) return;

                if (selection != lastIdx || !formKey.equals(lastForm)) {
                    lastIdx = selection;
                    lastForm = formKey;
                    lastChangeMs = System.currentTimeMillis();
                }
                long elapsed = System.currentTimeMillis() - lastChangeMs;
                float fade = elapsed < 1600L ? 0.88f : Mth.clamp(0.88f - (elapsed - 1600L) / 1400f * 0.56f, 0.32f, 0.88f);
                WeaponSkillEntry entry = wheelSkills.get(slot);
                renderWhisperTag(gg, mc, w, h, entry, fade, AnimeCapstoneWheelBridge.isCapstoneEntry(entry));
            } else if (hasCapstone) {
                // Never display Staff-Scythe skills when unequipped — only a minimal sleek Capstone pip
                AnimeBranchId branch = AnimeBranchId.byId(capstoneBranchId);
                if (branch != null) {
                    renderMinimalCapstonePip(gg, w, h, branch);
                }
            }
        });
    }

    private static void renderWhisperTag(GuiGraphics gg, Minecraft mc, int w, int h,
                                         WeaponSkillEntry entry, float alpha, boolean isCapstone) {
        String label = entry.displayName();
        int scaledW = Math.round(mc.font.width(label) * TEXT_SCALE);
        int x = w / 2 + 136;
        int y = h - 14;
        if (x + scaledW + 10 > w - 6) {
            x = w - scaledW - 14;
            y = h - 30;
        }
        int rgb = entry.accentRgb() & 0x00FFFFFF;
        int pipA = Mth.clamp((int) (alpha * 220f), 0, 255);
        int txtA = Mth.clamp((int) (alpha * 235f), 0, 255);
        gg.fill(x, y + 1, x + 2, y + 6, (pipA << 24) | rgb);

        var pose = gg.pose();
        pose.pushPose();
        pose.translate(x + 5, y, 0.0f);
        pose.scale(TEXT_SCALE, TEXT_SCALE, 1.0f);
        gg.drawString(mc.font, label, 0, 0, (txtA << 24) | 0xF2ECE0, true);
        pose.popPose();

        if (isCapstone) {
            int cd = ClientSkillTreeState.getUltimateCooldownTicks();
            int maxCd = Math.max(1, ClientSkillTreeState.getUltimateMaxCooldownTicks());
            boolean toggleActive = ClientSkillTreeState.isToggleActive();
            boolean charging = ClientSkillTreeState.isCharging();
            int barW = Math.max(16, Math.min(48, scaledW));

            if (charging) {
                float chargeFrac = Mth.clamp((ClientSkillTreeState.getChargingPowerScale() - 1.0f) / 1.4f, 0.0f, 1.0f);
                int chargeRgb = blendTowardWhiteGold(rgb, chargeFrac * 0.72f);
                gg.fill(x + 5, y + 8, x + 5 + barW, y + 9, 0x70101520);
                int fillW = Math.max(2, Math.round(barW * (0.18f + 0.82f * chargeFrac)));
                gg.fill(x + 5, y + 8, x + 5 + fillW, y + 9, 0xF0000000 | chargeRgb);
            } else if (toggleActive) {
                float pulse = 0.55f + 0.45f * Mth.sin((System.currentTimeMillis() % 1200L) / 1200.0f * Mth.TWO_PI);
                int pulseA = Mth.clamp((int) (pulse * 240.0f), 110, 255);
                int pulseRgb = blendTowardWhiteGold(rgb, pulse * 0.35f);
                gg.fill(x + 5, y + 8, x + 5 + barW, y + 9, (pulseA << 24) | pulseRgb);
            } else if (cd > 0) {
                float readyFrac = Mth.clamp(1.0f - (float) cd / (float) maxCd, 0.0f, 1.0f);
                gg.fill(x + 5, y + 8, x + 5 + barW, y + 9, 0x55101520);
                int fillW = Math.round(barW * readyFrac);
                if (fillW > 0) {
                    gg.fill(x + 5, y + 8, x + 5 + fillW, y + 9, (pipA << 24) | rgb);
                }
            }
        }
    }

    /**
     * Minimal sleek Capstone diamond pip + hairline recharge bar beside the hotbar (zero text spam).
     * Pulses an outer rim when a {@code TOGGLE_DRAIN} domain/avatar is active, or brightens smoothly
     * as {@code HOLD_CHARGE} powerScale climbs from {@code 1.0x -> 2.4x}.
     */
    private static void renderMinimalCapstonePip(GuiGraphics gg, int w, int h, AnimeBranchId branch) {
        int cd = ClientSkillTreeState.getUltimateCooldownTicks();
        int maxCd = Math.max(1, ClientSkillTreeState.getUltimateMaxCooldownTicks());
        boolean toggleActive = ClientSkillTreeState.isToggleActive();
        boolean charging = ClientSkillTreeState.isCharging();
        float powerScale = ClientSkillTreeState.getChargingPowerScale();
        float chargeFrac = charging ? Mth.clamp((powerScale - 1.0f) / 1.4f, 0.0f, 1.0f) : 0.0f;

        boolean ready = cd <= 0;
        float readyFrac = ready ? 1.0f : Mth.clamp(1.0f - (float) cd / (float) maxCd, 0.0f, 1.0f);

        int x = Math.min(w - 22, w / 2 + 136);
        int y = h - 13;
        int baseRgb = branch.primaryRgb() & 0x00FFFFFF;
        int activeRgb = charging ? blendTowardWhiteGold(baseRgb, chargeFrac * 0.78f) : baseRgb;

        // Compact obsidian frame with sleek centered emblem diamond
        int cx = x + 4;
        int cy = y + 3;

        if (toggleActive) {
            float pulse = 0.50f + 0.50f * Mth.sin((System.currentTimeMillis() % 1100L) / 1100.0f * Mth.TWO_PI);
            int rimA = Mth.clamp((int) ((0.45f + 0.55f * pulse) * 235.0f), 90, 255);
            int rimRgb = blendTowardWhiteGold(baseRgb, 0.30f + 0.35f * pulse);
            int rimCol = (rimA << 24) | rimRgb;
            gg.fill(cx - 4, cy - 1, cx + 5, cy + 2, rimCol);
            gg.fill(cx - 1, cy - 4, cx + 2, cy + 5, rimCol);
        } else if (charging) {
            int rimA = Mth.clamp((int) ((0.45f + 0.55f * chargeFrac) * 245.0f), 110, 255);
            int rimCol = (rimA << 24) | activeRgb;
            gg.fill(cx - 4, cy - 1, cx + 5, cy + 2, rimCol);
            gg.fill(cx - 1, cy - 4, cx + 2, cy + 5, rimCol);
        }

        int outerAlpha = (ready || toggleActive || charging) ? 0xD8 : 0x58;
        int coreColor = (ready || toggleActive || charging)
                ? (0xF2000000 | activeRgb)
                : (0x66000000 | baseRgb);
        int centerRgb = charging
                ? blendTowardWhiteGold(0xF2E2B8, chargeFrac * 0.85f)
                : ((ready || toggleActive) ? 0xF2E2B8 : baseRgb);

        gg.fill(cx - 3, cy - 1, cx + 4, cy + 2, 0x7807090F);
        gg.fill(cx - 1, cy - 3, cx + 2, cy + 4, 0x7807090F);
        gg.fill(cx - 2, cy, cx + 3, cy + 1, coreColor);
        gg.fill(cx, cy - 2, cx + 1, cy + 3, coreColor);
        gg.fill(cx - 1, cy - 1, cx + 2, cy + 2, (outerAlpha << 24) | centerRgb);

        // Subtle 14px hairline readiness / charge / active bar beside the diamond pip
        int barX = x + 10;
        int barY = y + 3;
        int barW = 14;
        gg.fill(barX, barY, barX + barW, barY + 2, 0x55090D16);
        if (charging) {
            int fillW = Math.max(2, Math.round(barW * (0.16f + 0.84f * chargeFrac)));
            gg.fill(barX, barY, barX + fillW, barY + 2, 0xF4000000 | activeRgb);
        } else if (toggleActive) {
            float pulse = 0.50f + 0.50f * Mth.sin((System.currentTimeMillis() % 1100L) / 1100.0f * Mth.TWO_PI);
            int barA = Mth.clamp((int) ((0.55f + 0.45f * pulse) * 245.0f), 120, 255);
            gg.fill(barX, barY, barX + barW, barY + 2, (barA << 24) | blendTowardWhiteGold(baseRgb, pulse * 0.35f));
        } else {
            int fillW = Math.round(barW * readyFrac);
            if (fillW > 0) {
                int barAlpha = ready ? 0xD8 : 0x88;
                gg.fill(barX, barY, barX + fillW, barY + 2, (barAlpha << 24) | baseRgb);
            }
        }
    }

    private static int blendTowardWhiteGold(int rgb, float t) {
        float c = Mth.clamp(t, 0.0f, 1.0f);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int nr = Mth.clamp(Math.round(r + (255 - r) * c), 0, 255);
        int ng = Mth.clamp(Math.round(g + (248 - g) * c), 0, 255);
        int nb = Mth.clamp(Math.round(b + (224 - b) * c), 0, 255);
        return (nr << 16) | (ng << 8) | nb;
    }

    @Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
    public static final class ResetEvents {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            WeaponSkillSelection.clearClient();
            lastIdx = -1;
            lastForm = "";
            lastChangeMs = 0L;
        }
    }
}
