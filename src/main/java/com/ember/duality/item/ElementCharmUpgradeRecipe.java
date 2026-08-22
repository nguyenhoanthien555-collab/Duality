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

import java.util.EnumMap;
import java.util.Map;

/**
 * One reusable upgrade recipe: an elemental Charm plus its tier's cost creates the next Charm tier.
 * It deliberately changes elemental application only; skill damage remains data-driven.
 *
 * <p>The cost is read from the Charm's <em>current</em> tier, so a single recipe covers the whole
 * ladder and the four rungs are not equally cheap. Before this, any Charm plus exactly one Greater
 * Essence produced the next tier, which made a Masterwork Charm cost four Greater Essences total and
 * nothing else — the same price as the first rung, four times over, with no material gate anywhere on
 * the ladder.
 *
 * <p>Counts are per occupied slot, not per stack size, because that is what crafting consumes: two
 * Greater Essences means two slots holding one each. The match is exact in both directions — a rung
 * with a surplus essence does not craft, so the recipe can never quietly eat more than it charges, and
 * an ingredient the rung does not ask for fails outright rather than riding along free.
 */
public final class ElementCharmUpgradeRecipe extends CustomRecipe {

    /** Greater Essence / Prismatic Gem / Titanium Plate charged to leave the keyed tier. */
    private record Cost(int essence, int prismaticGem, int titaniumPlate) {}

    private static final Map<ElementCharmTier, Cost> COSTS = new EnumMap<>(Map.of(
            ElementCharmTier.BASIC, new Cost(1, 0, 0),
            ElementCharmTier.IMPROVED, new Cost(2, 0, 0),
            ElementCharmTier.ADVANCED, new Cost(3, 1, 0),
            ElementCharmTier.SUPERIOR, new Cost(4, 0, 1)
    ));

    public ElementCharmUpgradeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return !findUpgrade(container).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer container, net.minecraft.core.RegistryAccess registryAccess) {
        return findUpgrade(container);
    }

    /**
     * Two slots is the smallest rung (Charm + one Greater Essence); nine holds the largest (Charm, four
     * Greater Essences and a Titanium Plate is six). Kept permissive on purpose: the per-container match
     * is what actually gates a rung, so a 2x2 grid still upgrades a Basic Charm while the Masterwork rung
     * simply cannot be laid out there and does not match.
     */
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
        int essence = 0;
        int prismaticGem = 0;
        int titaniumPlate = 0;

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.GREATER_ESSENCE.get())) {
                essence++;
            } else if (stack.is(ModItems.PRISMATIC_GEM.get())) {
                prismaticGem++;
            } else if (stack.is(ModItems.TITANIUM_PLATE.get())) {
                titaniumPlate++;
            } else if (stack.getItem() instanceof ElementCharmItem && charmItem == null) {
                charmItem = stack.getItem();
            } else {
                return ItemStack.EMPTY;
            }
        }

        if (charmItem == null) return ItemStack.EMPTY;
        Cost cost = COSTS.get(((ElementCharmItem) charmItem).getTier());
        if (cost == null) return ItemStack.EMPTY;
        if (essence != cost.essence() || prismaticGem != cost.prismaticGem()
                || titaniumPlate != cost.titaniumPlate()) {
            return ItemStack.EMPTY;
        }

        Item next = ModItems.getNextCharmVariant(charmItem);
        return next == null ? ItemStack.EMPTY : new ItemStack(next);
    }
}
