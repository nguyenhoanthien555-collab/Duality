package com.ember.duality.saber;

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
 * The Secret Saber's one upgrade: the green saber plus an echo shard and a netherite ingot forges
 * the same weapon with its black blade — power, not a new item.
 *
 * <p>A {@link CustomRecipe} for the same reason {@code LegendaryUpgradeRecipe} is one: the result
 * is the player's own stack restamped, which a JSON recipe cannot express. There is exactly one
 * rung and no branch — {@link SaberTier} is not a ladder — so this is deliberately the smallest
 * member of the house's special-recipe family.
 *
 * <p>The match is exact in both directions, the rung's law: a black saber plus the materials does
 * not craft (there is no rung above BLACK), and a spare ingredient fails the match rather than
 * riding along. The cost is chosen to be discovered, not hinted: nothing in any progression
 * screen mentions it, and a {@code CustomRecipe} never appears in the recipe book — the upgrade
 * exists to be found by experiment, which is the weapon's whole presentation.
 */
public final class SaberUpgradeRecipe extends CustomRecipe {

    /** The one rung's materials, keyed by item: an echo shard and a netherite ingot. */
    private static Map<Item, Integer> cost() {
        return Map.of(Items.ECHO_SHARD, 1, Items.NETHERITE_INGOT, 1);
    }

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

    /** Weapon plus two materials: three occupied slots is the smallest honest grid. */
    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.SABER_UPGRADE.get();
    }

    private static ItemStack findUpgrade(CraftingContainer container) {
        ItemStack weapon = ItemStack.EMPTY;
        Map<Item, Integer> materials = new HashMap<>();

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof SecretSaberItem) {
                if (!weapon.isEmpty()) return ItemStack.EMPTY; // two sabers is not a rung
                weapon = stack;
            } else {
                materials.merge(stack.getItem(), 1, Integer::sum);
            }
        }

        if (weapon.isEmpty()) return ItemStack.EMPTY;
        if (SaberTier.of(weapon) != SaberTier.GREEN) return ItemStack.EMPTY; // nothing above BLACK
        if (!cost().equals(materials)) return ItemStack.EMPTY;

        // The player's own weapon, restamped: durability, enchantments and name all carried over,
        // the same contract the legendary forge gives its rungs.
        ItemStack upgraded = weapon.copy();
        SaberTier.BLACK.applyTo(upgraded);
        return upgraded;
    }
}
