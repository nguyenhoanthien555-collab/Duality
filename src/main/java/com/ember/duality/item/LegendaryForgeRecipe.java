package com.ember.duality.item;

import com.ember.duality.registry.ModRecipeSerializers;
import com.ember.duality.trident.PrimordialTridentItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.CraftingHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI/EMI/REI-visible crafting recipe for Duality legendary weapon upgrades and Awakened Tridents.
 *
 * <p>Unlike {@link LegendaryUpgradeRecipe} (a {@code CustomRecipe} hidden by {@code isSpecial() == true}),
 * every upgrade rung declares its exact {@code input_weapon}, {@code ingredients}, and {@code result}
 * in JSON and returns {@code isSpecial() == false}. JEI automatically indexes the staged weapon
 * input and output icons in Crafting Table view while {@link #assemble} still clones the player's
 * actual weapon stack so enchantments, custom names, damage, and repair cost survive every forge.
 */
public final class LegendaryForgeRecipe implements CraftingRecipe {

    private final ResourceLocation id;
    private final String group;
    private final CraftingBookCategory category;

    private final Item weaponItem;
    private final int inputStage;
    @Nullable
    private final String inputBranch;
    @Nullable
    private final Boolean inputAwakened;

    private final int resultStage;
    @Nullable
    private final String resultBranch;
    @Nullable
    private final Boolean resultAwakened;

    private final NonNullList<Ingredient> materialIngredients;
    private final NonNullList<Ingredient> displayIngredients;
    private final ItemStack resultSample;

    public LegendaryForgeRecipe(ResourceLocation id, String group, CraftingBookCategory category,
                                Item weaponItem, int inputStage, @Nullable String inputBranch,
                                @Nullable Boolean inputAwakened,
                                int resultStage, @Nullable String resultBranch,
                                @Nullable Boolean resultAwakened,
                                NonNullList<Ingredient> materialIngredients) {
        this.id = id;
        this.group = group != null ? group : "";
        this.category = category != null ? category : CraftingBookCategory.EQUIPMENT;
        this.weaponItem = weaponItem;
        this.inputStage = inputStage;
        this.inputBranch = normalizeBranch(inputBranch);
        this.inputAwakened = inputAwakened;
        this.resultStage = resultStage;
        this.resultBranch = normalizeBranch(resultBranch);
        this.resultAwakened = resultAwakened;
        this.materialIngredients = materialIngredients;

        ItemStack inputSample = buildSampleStack(weaponItem, inputStage, this.inputBranch, inputAwakened);
        this.resultSample = buildSampleStack(weaponItem, resultStage, this.resultBranch, resultAwakened);

        NonNullList<Ingredient> combined = NonNullList.create();
        combined.add(Ingredient.of(inputSample));
        combined.addAll(materialIngredients);
        this.displayIngredients = combined;
    }

    private static @Nullable String normalizeBranch(@Nullable String branch) {
        return (branch == null || branch.isEmpty()) ? null : branch;
    }

    public static ItemStack buildSampleStack(Item item, int stage, @Nullable String branch,
                                             @Nullable Boolean awakened) {
        ItemStack stack = new ItemStack(item);
        if (awakened != null) {
            if (awakened) {
                PrimordialTridentItem.setAwakened(stack, true);
            }
            return stack;
        }
        if (stage > LegendaryStage.STAGE_BASE || (branch != null && !branch.isEmpty())) {
            return LegendaryStage.upgrade(stack, Math.max(LegendaryStage.STAGE_BASE, stage), branch);
        }
        return stack;
    }

    @Override
    public boolean isSpecial() {
        // CRITICAL: false so JEI / EMI / REI / Recipe Book display every forge rung explicitly!
        return false;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    public String getGroup() {
        return this.group;
    }

    @Override
    public CraftingBookCategory category() {
        return this.category;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.LEGENDARY_FORGE.get();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return this.displayIngredients;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registryAccess) {
        return this.resultSample.copy();
    }

    public Item weaponItem() { return this.weaponItem; }
    public int inputStage() { return this.inputStage; }
    public @Nullable String inputBranch() { return this.inputBranch; }
    public @Nullable Boolean inputAwakened() { return this.inputAwakened; }
    public int resultStage() { return this.resultStage; }
    public @Nullable String resultBranch() { return this.resultBranch; }
    public @Nullable Boolean resultAwakened() { return this.resultAwakened; }
    public NonNullList<Ingredient> materialIngredients() { return this.materialIngredients; }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= this.displayIngredients.size();
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return !findAndUpgrade(container).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        return findAndUpgrade(container);
    }

    private ItemStack findAndUpgrade(CraftingContainer container) {
        ItemStack foundWeapon = ItemStack.EMPTY;
        List<ItemStack> remaining = new ArrayList<>();

        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) continue;

            if (stack.getItem() == this.weaponItem) {
                if (!foundWeapon.isEmpty()) return ItemStack.EMPTY; // Exactly one weapon allowed.
                if (!matchesWeaponState(stack)) return ItemStack.EMPTY;
                foundWeapon = stack;
            } else {
                remaining.add(stack);
            }
        }

        if (foundWeapon.isEmpty()) return ItemStack.EMPTY;
        if (remaining.size() != this.materialIngredients.size()) return ItemStack.EMPTY;

        // Exact bipartite matching so duplicates and tags match one-to-one without extras riding along.
        boolean[] used = new boolean[remaining.size()];
        if (!matchIngredients(0, used, remaining)) return ItemStack.EMPTY;

        if (this.resultAwakened != null) {
            ItemStack copy = foundWeapon.copy();
            copy.setCount(1);
            PrimordialTridentItem.setAwakened(copy, this.resultAwakened);
            return copy;
        }
        String branchToWrite = this.resultBranch != null
                ? this.resultBranch
                : LegendaryStage.branchOf(foundWeapon);
        return LegendaryStage.upgrade(foundWeapon, this.resultStage, branchToWrite);
    }

    private boolean matchesWeaponState(ItemStack stack) {
        if (this.inputAwakened != null) {
            return PrimordialTridentItem.isAwakened(stack) == this.inputAwakened;
        }
        if (LegendaryStage.of(stack) != this.inputStage) {
            return false;
        }
        if (this.inputBranch != null) {
            return this.inputBranch.equals(LegendaryStage.branchOf(stack));
        }
        return true;
    }

    private boolean matchIngredients(int idx, boolean[] used, List<ItemStack> stacks) {
        if (idx >= this.materialIngredients.size()) return true;
        Ingredient ing = this.materialIngredients.get(idx);
        for (int i = 0; i < stacks.size(); i++) {
            if (!used[i] && ing.test(stacks.get(i))) {
                used[i] = true;
                if (matchIngredients(idx + 1, used, stacks)) return true;
                used[i] = false;
            }
        }
        return false;
    }

    public static final class Serializer implements RecipeSerializer<LegendaryForgeRecipe> {

        @Override
        public LegendaryForgeRecipe fromJson(ResourceLocation id, JsonObject json) {
            String group = GsonHelper.getAsString(json, "group", "");
            CraftingBookCategory category = CraftingBookCategory.CODEC.byName(
                    GsonHelper.getAsString(json, "category", null), CraftingBookCategory.EQUIPMENT);

            JsonObject inputObj = GsonHelper.getAsJsonObject(json, "input_weapon");
            Item weaponItem = CraftingHelper.getItem(GsonHelper.getAsString(inputObj, "item"), true);
            int inputStage = GsonHelper.getAsInt(inputObj, "stage", LegendaryStage.STAGE_BASE);
            String inputBranch = inputObj.has("branch") ? GsonHelper.getAsString(inputObj, "branch") : null;
            Boolean inputAwakened = inputObj.has("awakened") ? GsonHelper.getAsBoolean(inputObj, "awakened") : null;

            JsonArray ingArr = GsonHelper.getAsJsonArray(json, "ingredients");
            NonNullList<Ingredient> materials = NonNullList.create();
            for (JsonElement elem : ingArr) {
                Ingredient ing = Ingredient.fromJson(elem);
                if (!ing.isEmpty()) {
                    materials.add(ing);
                }
            }
            if (materials.isEmpty()) {
                throw new JsonParseException("No ingredients for legendary_forge recipe " + id);
            }
            if (materials.size() > 8) {
                throw new JsonParseException("Too many ingredients for legendary_forge recipe " + id);
            }

            JsonObject resultObj = GsonHelper.getAsJsonObject(json, "result");
            Item resultItem = CraftingHelper.getItem(GsonHelper.getAsString(resultObj, "item"), true);
            if (resultItem != weaponItem) {
                throw new JsonParseException("legendary_forge result item must match input_weapon in " + id);
            }
            int resultStage = GsonHelper.getAsInt(resultObj, "stage", inputStage);
            String resultBranch = resultObj.has("branch") ? GsonHelper.getAsString(resultObj, "branch") : null;
            Boolean resultAwakened = resultObj.has("awakened") ? GsonHelper.getAsBoolean(resultObj, "awakened") : null;

            return new LegendaryForgeRecipe(id, group, category,
                    weaponItem, inputStage, inputBranch, inputAwakened,
                    resultStage, resultBranch, resultAwakened, materials);
        }

        @Override
        public LegendaryForgeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            String group = buf.readUtf();
            CraftingBookCategory category = buf.readEnum(CraftingBookCategory.class);
            Item weaponItem = Item.byId(buf.readVarInt());
            int inputStage = buf.readVarInt();
            String inputBranch = buf.readBoolean() ? buf.readUtf() : null;
            Boolean inputAwakened = buf.readBoolean() ? buf.readBoolean() : null;
            int resultStage = buf.readVarInt();
            String resultBranch = buf.readBoolean() ? buf.readUtf() : null;
            Boolean resultAwakened = buf.readBoolean() ? buf.readBoolean() : null;
            int count = buf.readVarInt();
            NonNullList<Ingredient> materials = NonNullList.withSize(count, Ingredient.EMPTY);
            for (int i = 0; i < count; i++) {
                materials.set(i, Ingredient.fromNetwork(buf));
            }
            return new LegendaryForgeRecipe(id, group, category,
                    weaponItem, inputStage, inputBranch, inputAwakened,
                    resultStage, resultBranch, resultAwakened, materials);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, LegendaryForgeRecipe recipe) {
            buf.writeUtf(recipe.group);
            buf.writeEnum(recipe.category);
            buf.writeVarInt(Item.getId(recipe.weaponItem));
            buf.writeVarInt(recipe.inputStage);
            buf.writeBoolean(recipe.inputBranch != null);
            if (recipe.inputBranch != null) buf.writeUtf(recipe.inputBranch);
            buf.writeBoolean(recipe.inputAwakened != null);
            if (recipe.inputAwakened != null) buf.writeBoolean(recipe.inputAwakened);
            buf.writeVarInt(recipe.resultStage);
            buf.writeBoolean(recipe.resultBranch != null);
            if (recipe.resultBranch != null) buf.writeUtf(recipe.resultBranch);
            buf.writeBoolean(recipe.resultAwakened != null);
            if (recipe.resultAwakened != null) buf.writeBoolean(recipe.resultAwakened);
            buf.writeVarInt(recipe.materialIngredients.size());
            for (Ingredient ing : recipe.materialIngredients) {
                ing.toNetwork(buf);
            }
        }
    }
}
