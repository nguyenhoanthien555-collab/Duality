package com.ember.duality.item;

import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModRecipeSerializers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * One reusable upgrade recipe: an elemental Charm plus Greater Essence creates the next Charm
 * tier. It deliberately changes elemental application only; skill damage remains data-driven.
 */
public final class ElementCharmUpgradeRecipe extends CustomRecipe {

    public ElementCharmUpgradeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return findUpgrade(container) != ItemStack.EMPTY;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, net.minecraft.core.RegistryAccess registryAccess) {
        return findUpgrade(container);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.ELEMENT_CHARM_UPGRADE.get();
    }

    private static ItemStack findUpgrade(CraftingContainer container) {
        Item charmItem = null;
        boolean hasEssence = false;

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.GREATER_ESSENCE.get()) && !hasEssence) {
                hasEssence = true;
            } else if (stack.getItem() instanceof ElementCharmItem && charmItem == null) {
                charmItem = stack.getItem();
            } else {
                return ItemStack.EMPTY;
            }
        }

        if (!hasEssence || charmItem == null) return ItemStack.EMPTY;
        Item next = ModItems.getNextCharmVariant(charmItem);
        return next == null ? ItemStack.EMPTY : new ItemStack(next);
    }
}
