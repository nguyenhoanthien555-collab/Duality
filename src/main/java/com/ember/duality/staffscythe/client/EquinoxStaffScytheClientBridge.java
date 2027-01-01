package com.ember.duality.staffscythe.client;

import com.ember.duality.staffscythe.EquinoxStaffScytheItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/** Dedicated-server-safe client extension hook for Equinox Staff-Scythe GeckoLib renderer. */
public final class EquinoxStaffScytheClientBridge {

    private EquinoxStaffScytheClientBridge() {}

    public static boolean hasShiftDown() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }

    public static double getClientCurrentMana() {
        return com.ember.duality.element.skill.client.ClientSkillData.getCurrentMana();
    }

    /** Instant client-side LMB scythe swing so frame 0 has zero network lag or vanilla-chop flash. */
    public static void triggerLocalScytheSwing(net.minecraft.world.entity.LivingEntity entity) {
        if (entity != null) {
            com.ember.duality.skilltree.client.anim.ClientAnimeAnimState.start(
                    entity.getId(), EquinoxStaffScytheItem.ANIM_SCYTHE_REAP_LMB, 10, 5);
        }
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
