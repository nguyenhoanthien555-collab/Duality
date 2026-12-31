package com.ember.duality.forge.tempering;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Endgame Tempering catalyst that guarantees a maximum Tier III (100%) prefix roll at the Equinox Forge.
 * Obtained from Ascended Boss Rematch kills or an expensive crafting recipe.
 */
public class AstralTemperingCoreItem extends Item {

    public AstralTemperingCoreItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public boolean isFoil(@Nonnull ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(@Nonnull ItemStack stack,
                                @Nullable Level level,
                                @Nonnull List<Component> tooltip,
                                @Nonnull TooltipFlag flag) {
        tooltip.add(Component.literal("Guarantees a Tier III (100%) max-roll Tempering prefix.")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Hold in offhand + Duality weapon/armor in mainhand, then Right-Click an Equinox Forge.")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Safe preview: Sneak+Right-Click to accept, or cancel to keep your old prefix.")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
