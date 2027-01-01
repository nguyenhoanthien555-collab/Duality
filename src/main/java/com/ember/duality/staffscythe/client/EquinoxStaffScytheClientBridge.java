package com.ember.duality.staffscythe.client;

import com.ember.duality.skilltree.client.anim.AnimeAnimationCatalog;
import com.ember.duality.skilltree.client.anim.ClientAnimeAnimState;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/** Dedicated-server-safe client extension hook for Equinox Staff-Scythe GeckoLib renderer. */
public final class EquinoxStaffScytheClientBridge {

    private static final long COMBO_WINDOW_TICKS = 26L;
    private static final long MIN_SWING_INTERVAL_TICKS = 5L;

    private static long lastLocalSwingTick = -100L;
    private static int localComboStep = 0;

    private EquinoxStaffScytheClientBridge() {}

    public static boolean hasShiftDown() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }

    public static double getClientCurrentMana() {
        return com.ember.duality.element.skill.client.ClientSkillData.getCurrentMana();
    }

    /**
     * Instant client-side 3-hit alternating LMB scythe combo with 5-tick anti-jitter debounce
     * so spamming LMB flows smoothly (Diagonal Reap -> Reverse Upward Sweep -> Overhead Finisher)
     * with zero camera shake or vanilla-chop flash.
     */
    public static void triggerLocalScytheSwing(net.minecraft.world.entity.LivingEntity entity) {
        if (entity == null || entity.level() == null) return;
        long now = entity.level().getGameTime();
        if (now >= lastLocalSwingTick && (now - lastLocalSwingTick) < MIN_SWING_INTERVAL_TICKS) {
            return;
        }
        if (now < lastLocalSwingTick || (now - lastLocalSwingTick) > COMBO_WINDOW_TICKS) {
            localComboStep = 0;
        } else {
            localComboStep = (localComboStep + 1) % 3;
        }
        lastLocalSwingTick = now;
        String anim = AnimeAnimationCatalog.scytheLmbForStep(localComboStep);
        int dur = localComboStep == 2 ? 12 : 10;
        int climax = localComboStep == 2 ? 6 : 5;
        ClientAnimeAnimState.start(entity.getId(), anim, dur, climax);
    }

    public static void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private EquinoxStaffScytheRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new EquinoxStaffScytheRenderer();
                }
                return this.renderer;
            }
        });
    }
}
