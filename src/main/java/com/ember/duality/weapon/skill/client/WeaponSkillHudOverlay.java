package com.ember.duality.weapon.skill.client;

import com.ember.duality.Duality;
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
 * Whisper-quiet minimal skill indicator: shows only a small faded skill name beside the hotbar
 * (zero [R]/[V] keybind clutter, zero opaque box, fades softly when idle and brightens briefly
 * when swapping skills via the Skill Wheel).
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
            ItemStack main = mc.player.getMainHandItem();
            if (!(main.getItem() instanceof SkillWheelProvider provider)) return;
            List<WeaponSkillEntry> skills = provider.getWheelSkills(main);
            if (skills.isEmpty()) return;

            String formKey = provider.getWheelFormKey(main);
            int idx = WeaponSkillSelection.getClient(formKey, skills.size());
            if (idx != lastIdx || !formKey.equals(lastForm)) {
                lastIdx = idx;
                lastForm = formKey;
                lastChangeMs = System.currentTimeMillis();
            }
            long elapsed = System.currentTimeMillis() - lastChangeMs;
            float fade = elapsed < 1600L ? 0.88f : Mth.clamp(0.88f - (elapsed - 1600L) / 1400f * 0.56f, 0.32f, 0.88f);
            renderWhisperTag(gg, mc, w, h, skills.get(idx), fade);
        });
    }

    private static void renderWhisperTag(GuiGraphics gg, Minecraft mc, int w, int h, WeaponSkillEntry entry, float alpha) {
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
