package com.ember.duality.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

public class LightPieceItem extends Item {
    public LightPieceItem() {
        // 16, not 1. The Piece is a bulk crafting currency — one full Celestial or Unholy armour set
        // spends 16 of one polarity — and its only sources are per-chest rolls, so a stack limit of one
        // made every find past the first pure inventory friction. The glint and fire-resistance stay.
        super(new Item.Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
