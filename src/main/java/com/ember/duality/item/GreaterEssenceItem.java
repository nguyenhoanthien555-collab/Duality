package com.ember.duality.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/**
 * Greater Essence: the Light/Dark fusion the Charm ladder and the Eclipse smithing step both spend.
 *
 * <p>Stacks to sixteen. It was a single-item stack, which the Charm ladder made unworkable the moment a
 * rung cost more than one: a Masterwork Charm needs four in the grid at once, and four unstackable
 * essences plus the Charm and a Titanium Plate is six inventory slots to carry one upgrade.
 */
public class GreaterEssenceItem extends Item {
    public GreaterEssenceItem() {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
