package com.ember.duality.saber;

import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModRecipeSerializers;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * The Secret Saber's one upgrade: Z Saber + Echo Shard + Netherite Ingot -> ZX Saber.
 *
 * <p>Restamps the player's own stack ({@code copyWithCount(1)}) so enchantments, durability, and
 * custom names carry over untouched. Exact match in both directions: only {@link SaberTier#GREEN}
 * may upgrade, and extra ingredients fail the match.
 */
public final class SaberUpgradeRecipe extends CustomRecipe {

    private static final Map<Item, Integer> COST = Map.of(
            Items.ECHO_SHARD, 1,
            Items.NETHERITE_INGOT, 1);

    public SaberUpgradeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return !findUpgrade(container).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        return findUpgrade(container);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public boolean isSpecial() {
        return false;
    }

    @Override
    public net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
        net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> list =
                net.minecraft.core.NonNullList.create();
        ItemStack zSample = new ItemStack(com.ember.duality.registry.ModItems.SECRET_SABER.get());
        SaberTier.GREEN.applyTo(zSample);
        list.add(net.minecraft.world.item.crafting.Ingredient.of(zSample));
        list.add(net.minecraft.world.item.crafting.Ingredient.of(Items.ECHO_SHARD));
        list.add(net.minecraft.world.item.crafting.Ingredient.of(Items.NETHERITE_INGOT));
        return list;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registryAccess) {
        ItemStack zx = new ItemStack(com.ember.duality.registry.ModItems.SECRET_SABER.get());
        SaberTier.BLACK.applyTo(zx);
        return zx;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.SABER_UPGRADE.get();
    }

    private static ItemStack findUpgrade(CraftingContainer container) {
        if (!DualityConfig.saberEnabled()) {
            return ItemStack.EMPTY;
        }
        ItemStack weapon = ItemStack.EMPTY;
        Map<Item, Integer> materials = new HashMap<>();

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof SecretSaberItem) {
                if (!weapon.isEmpty()) return ItemStack.EMPTY;
                weapon = stack;
            } else {
                materials.merge(stack.getItem(), 1, Integer::sum);
            }
        }

        if (weapon.isEmpty()) return ItemStack.EMPTY;
        if (SaberTier.of(weapon) != SaberTier.GREEN) return ItemStack.EMPTY;
        if (!COST.equals(materials)) return ItemStack.EMPTY;

        ItemStack upgraded = weapon.copyWithCount(1);
        SaberTier.BLACK.applyTo(upgraded);
        return upgraded;
    }
}
