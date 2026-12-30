package com.ember.duality.imbue;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Permanent elemental runestone socketed onto any vanilla or modded weapon at the Equinox Forge. */
public class ElementalRunestoneItem extends Item {

    private final ResourceLocation elementId;

    public ElementalRunestoneItem(ResourceLocation elementId) {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
        this.elementId = elementId;
    }

    public ResourceLocation getElementId() {
        return elementId;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.duality.runestone.desc",
                        ElementalImbueHelper.displayName(elementId))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.duality.runestone.use")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
