package com.ember.duality.item;

import com.ember.duality.element.ElementIds;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModRecipeSerializers;
import com.ember.duality.trident.PrimordialTridentItem;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The one upgrade bench for both Legendary weapons: the weapon itself plus that rung's materials
 * returns the same weapon one stage further along, with its durability, enchantments and name intact.
 *
 * <p>This is a {@link CustomRecipe} for the same reason {@link ElementCharmUpgradeRecipe} is — the
 * result depends on the input stack, which a JSON recipe cannot express. A smithing recipe was the
 * obvious alternative and does not fit: it has exactly three slots and a fixed result item, while the
 * cheapest rung here already needs four slots and every rung must return the player's own weapon
 * rather than a fresh one.
 *
 * <p>Counts are per occupied slot, not per stack size, and the match is exact in both directions: a
 * rung with a spare ingredient does not craft, so the bench can never consume more than it charges,
 * and an ingredient no rung asks for fails outright instead of riding along free.
 */
public final class LegendaryUpgradeRecipe extends CustomRecipe {

    /**
     * One rung of one weapon's ladder.
     *
     * @param fromBranch branch the input must already carry, or {@code null} for "any"
     * @param toBranch   branch to stamp on the output, or {@code null} to inherit the input's
     */
    private record Step(Item weapon, int fromStage, @Nullable String fromBranch,
                        int toStage, @Nullable String toBranch, Map<Item, Integer> cost) {}

    /**
     * A rung published for tooltips: everything a player needs to know about the next forge of their
     * weapon, minus the weapon identity itself (the caller is holding it).
     *
     * @param toStage  the stage the rung forges to
     * @param toBranch the branch the rung stamps, or {@code null} for "inherits"
     * @param cost     ingredient counts, keyed by item
     */
    public record ForgeStep(int toStage, @Nullable String toBranch, Map<Item, Integer> cost) {}

    /**
     * The rungs available to this exact stack right now — its current stage, honouring a branch
     * already taken where a rung requires one. Empty when the stack is at the top, or when the item
     * is not a legendary weapon with a ladder.
     *
     * <p>This is the single source of truth for the upgrade path's presentation: the tooltips render
     * from the same {@code steps()} table the bench matches against, so what the player is told a
     * rung costs and what the grid actually charges cannot drift apart.
     */
    public static List<ForgeStep> nextRungs(ItemStack weapon) {
        if (weapon.isEmpty()) return List.of();
        if (!(weapon.getItem() instanceof EclipseBladeItem)
                && !(weapon.getItem() instanceof AethernoxBowItem)) {
            return List.of();
        }
        int stage = LegendaryStage.of(weapon);
        String branch = LegendaryStage.branchOf(weapon);
        List<ForgeStep> out = new ArrayList<>();
        for (Step step : steps()) {
            if (step.weapon() != weapon.getItem()) continue;
            if (step.fromStage() != stage) continue;
            if (step.fromBranch() != null && !step.fromBranch().equals(branch)) continue;
            out.add(new ForgeStep(step.toStage(), step.toBranch(), step.cost()));
        }
        return out;
    }

    /**
     * Resolved on first match rather than in a static initialiser: {@link ModItems} entries are
     * {@code RegistryObject}s and calling {@code get()} during class-load would run before the item
     * registry is populated.
     */
    private static volatile List<Step> steps;

    public LegendaryUpgradeRecipe(ResourceLocation id, CraftingBookCategory category) {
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

    /**
     * Four slots is the smallest rung (weapon plus three materials); six is the largest. Kept at the
     * real minimum so the per-container match, not the grid size, is what gates a rung.
     */
    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.LEGENDARY_UPGRADE.get();
    }

    private static ItemStack findUpgrade(CraftingContainer container) {
        ItemStack weapon = ItemStack.EMPTY;
        ItemStack trident = ItemStack.EMPTY;
        Map<Item, Integer> materials = new HashMap<>();

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof EclipseBladeItem || stack.getItem() instanceof AethernoxBowItem) {
                if (!weapon.isEmpty() || !trident.isEmpty()) return ItemStack.EMPTY; // two weapons is not a rung
                weapon = stack;
            } else if (stack.getItem() instanceof PrimordialTridentItem) {
                if (!trident.isEmpty() || !weapon.isEmpty()) return ItemStack.EMPTY;
                trident = stack;
            } else {
                materials.merge(stack.getItem(), 1, Integer::sum);
            }
        }

        if (!trident.isEmpty()) {
            return findTridentAwakening(trident, materials);
        }

        if (weapon.isEmpty() || materials.isEmpty()) return ItemStack.EMPTY;

        int stage = LegendaryStage.of(weapon);
        String branch = LegendaryStage.branchOf(weapon);

        for (Step step : steps()) {
            if (step.weapon() != weapon.getItem()) continue;
            if (step.fromStage() != stage) continue;
            if (step.fromBranch() != null && !step.fromBranch().equals(branch)) continue;
            if (!step.cost().equals(materials)) continue;
            return LegendaryStage.upgrade(weapon, step.toStage(),
                    step.toBranch() != null ? step.toBranch() : branch);
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack findTridentAwakening(ItemStack trident, Map<Item, Integer> materials) {
        if (PrimordialTridentItem.isAwakened(trident)) return ItemStack.EMPTY;
        if (!(trident.getItem() instanceof PrimordialTridentItem tridentItem)) return ItemStack.EMPTY;
        Item sigil = sigilForElement(tridentItem.getAspect().elementId());
        if (sigil == null) return ItemStack.EMPTY;
        Map<Item, Integer> expected = Map.of(
                ModItems.SOVEREIGN_SCALE.get(), 2,
                sigil, 1,
                ModItems.DUALITY_CATALYST.get(), 1
        );
        if (!expected.equals(materials)) return ItemStack.EMPTY;
        ItemStack copy = trident.copy();
        copy.setCount(1);
        PrimordialTridentItem.setAwakened(copy, true);
        return copy;
    }

    @Nullable
    private static Item sigilForElement(ResourceLocation elementId) {
        if (ElementIds.FIRE.equals(elementId)) return ModItems.INFERNAL_SIGIL.get();
        if (ElementIds.WATER.equals(elementId)) return ModItems.TIDAL_SIGIL.get();
        if (ElementIds.EARTH.equals(elementId)) return ModItems.SEISMIC_SIGIL.get();
        if (ElementIds.LIGHTNING.equals(elementId)) return ModItems.STORM_SIGIL.get();
        if (ElementIds.ICE.equals(elementId)) return ModItems.FROST_SIGIL.get();
        if (ElementIds.NATURE.equals(elementId)) return ModItems.VERDANT_SIGIL.get();
        if (ElementIds.LIGHT.equals(elementId)) return ModItems.SOLAR_SIGIL.get();
        if (ElementIds.DARKNESS.equals(elementId)) return ModItems.ABYSSAL_SIGIL.get();
        if (ElementIds.WIND.equals(elementId)) return ModItems.TEMPEST_SIGIL.get();
        return null;
    }

    private static List<Step> steps() {
        List<Step> local = steps;
        if (local != null) return local;

        Item blade = ModItems.ECLIPSE_BLADE.get();
        Item bow = ModItems.AETHERNOX_BOW.get();
        local = new ArrayList<>(7);

        // Eclipse Stage 2 — the two exclusive branches. Divine and corrupted cores are the fork.
        local.add(new Step(blade, LegendaryStage.STAGE_BASE, null,
                LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_HOLY,
                Map.of(ModItems.DIVINE_CORE.get(), 1,
                        ModItems.CELESTIAL_INGOT.get(), 1,
                        ModItems.DRAGON_SOUL.get(), 1,
                        ModItems.DAWNBLADE_SIGIL.get(), 1)));
        local.add(new Step(blade, LegendaryStage.STAGE_BASE, null,
                LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_UNHOLY,
                Map.of(ModItems.CORRUPTED_CORE.get(), 1,
                        ModItems.VOID_SHARD.get(), 1,
                        ModItems.WITHERED_HEART.get(), 1)));

        // Eclipse Stage 2 — Branch Swap (Ascendant <-> Descendant) via Transcendent Essence.
        local.add(new Step(blade, LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_HOLY,
                LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_UNHOLY,
                Map.of(ModItems.TRANSCENDENT_ESSENCE.get(), 1)));
        local.add(new Step(blade, LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_UNHOLY,
                LegendaryStage.STAGE_ADVANCED, LegendaryStage.BRANCH_HOLY,
                Map.of(ModItems.TRANSCENDENT_ESSENCE.get(), 1)));

        // Eclipse Stage 3 — Eclipse Absolute (Sovereign-Slayer capstone forged with Sovereign Echo Heart).
        local.add(new Step(blade, LegendaryStage.STAGE_ADVANCED, null,
                LegendaryStage.STAGE_ABSOLUTE, null,
                Map.of(ModItems.SOVEREIGN_ECHO_HEART.get(), 1,
                        ModItems.ABYSSAL_FORGE_CORE.get(), 1,
                        ModItems.PRISMATIC_GEM.get(), 2,
                        ModItems.GREATER_ESSENCE.get(), 1)));

        // Aethernox Resonant, then Eternal. The bow has no branch to choose.
        local.add(new Step(bow, LegendaryStage.STAGE_BASE, null,
                LegendaryStage.STAGE_ADVANCED, null,
                Map.of(ModItems.DUSK_FLETCHING.get(), 1,
                        ModItems.AETHERIC_WEAVE.get(), 1,
                        ModItems.CELESTIAL_INGOT.get(), 1,
                        ModItems.CHRONO_FRAGMENT.get(), 1)));
        local.add(new Step(bow, LegendaryStage.STAGE_ADVANCED, null,
                LegendaryStage.STAGE_ABSOLUTE, null,
                Map.of(ModItems.SOVEREIGN_ECHO_HEART.get(), 1,
                        ModItems.ABYSSAL_FORGE_CORE.get(), 1,
                        ModItems.DRAGON_SOUL.get(), 1,
                        ModItems.PRISMATIC_GEM.get(), 1)));

        local = List.copyOf(local);
        steps = local;
        return local;
    }
}
