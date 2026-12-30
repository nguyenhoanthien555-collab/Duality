package com.ember.duality.imbue.client;

import com.ember.duality.Duality;
import com.ember.duality.imbue.ElementalImbueHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client tooltip badge showing active temporary oil coating or permanent runestone imbue. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ElementalImbueTooltipEvents {

    private ElementalImbueTooltipEvents() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!ElementalImbueHelper.hasAnyImbue(stack)) return;
        long now = event.getEntity() != null ? event.getEntity().level().getGameTime() : 0L;
        var imbue = ElementalImbueHelper.peek(stack, now);
        if (imbue == null) return;
        String elName = ElementalImbueHelper.displayName(imbue.elementId());
        if (imbue.permanent()) {
            event.getToolTip().add(Component.translatable("tooltip.duality.imbued.perm", elName)
                    .withStyle(ChatFormatting.GOLD));
        } else {
            long secs = Math.max(0L, imbue.ticksLeft() / 20L);
            event.getToolTip().add(Component.translatable("tooltip.duality.imbued.temp",
                            elName, imbue.hitsLeft(), secs)
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
