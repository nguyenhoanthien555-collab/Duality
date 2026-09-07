package com.ember.duality.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

public class DarkPieceItem extends Item {
    public DarkPieceItem() {
        // 16, not 1, for the same reason as the Light Piece: bulk crafting currency, per-chest-only
        // sources, and a stack limit of one that turned every find past the first into pure inventory
        // friction. The glint and fire-resistance stay.
        super(new Item.Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
