package com.ember.duality.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

public class LightPieceItem extends Item {
    public LightPieceItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
