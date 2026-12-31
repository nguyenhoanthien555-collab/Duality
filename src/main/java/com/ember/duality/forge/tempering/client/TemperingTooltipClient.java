package com.ember.duality.forge.tempering.client;

import com.ember.duality.Duality;
import com.ember.duality.forge.tempering.EquinoxTempering;
import com.ember.duality.forge.tempering.TemperingRoll;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-only tooltip renderer for Equinox Forge Tempering prefixes.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class TemperingTooltipClient {

    private TemperingTooltipClient() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        TemperingRoll roll = EquinoxTempering.get(event.getItemStack());
        if (roll == null) {
            return;
        }
        int insertAt = Math.min(1, event.getToolTip().size());
        Component badge = Component.literal("✦ Tempered: " + roll.displayTitle() + " (" + roll.rollPercent() + "%)")
                .withStyle(Style.EMPTY.withColor(roll.prefix().rgbColor()).withBold(true));
        Component statsLine = Component.literal("  " + roll.statSummary())
                .withStyle(ChatFormatting.GRAY);
        event.getToolTip().add(insertAt, badge);
        event.getToolTip().add(insertAt + 1, statsLine);
    }
}
