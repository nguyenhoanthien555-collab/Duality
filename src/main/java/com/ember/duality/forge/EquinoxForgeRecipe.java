package com.ember.duality.forge;

import com.ember.duality.Duality;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.registry.ModRecipeSerializers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Visible JEI-compatible recipe for the 3D {@code Equinox Forge} pedestal.
 * Matches one {@code center} item plus 1..4 order-independent orbiting {@code reagents}.
 * Optionally applies {@code stage}, {@code branch}, and {@code awakened} NBT mutations while
 * preserving enchantments, custom name, damage, repair cost, and imbue tags.
 */
public final class EquinoxForgeRecipe implements Recipe<SimpleContainer> {

    public static final RecipeType<EquinoxForgeRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return Duality.MOD_ID + ":equinox_forge";
        }
    };

    private final ResourceLocation id;
    private final Ingredient center;
    private final List<Ingredient> reagents;
    private final ItemStack result;
    private final int stage;
    private final String branch;
    private final boolean awakened;
    private final boolean preserveNbt;
    private final int requiredStage;
    private final String requiredBranch;

    public EquinoxForgeRecipe(ResourceLocation id, Ingredient center, List<Ingredient> reagents,
                              ItemStack result, int stage, String branch, boolean awakened,
                              boolean preserveNbt) {
        this(id, center, reagents, result, stage, branch, awakened, preserveNbt, 0, "");
    }

    public EquinoxForgeRecipe(ResourceLocation id, Ingredient center, List<Ingredient> reagents,
                              ItemStack result, int stage, String branch, boolean awakened,
                              boolean preserveNbt, int requiredStage, String requiredBranch) {
        this.id = id;
        this.center = center;
        this.reagents = List.copyOf(reagents);
        this.result = result;
        this.stage = stage;
        this.branch = branch == null ? "" : branch;
        this.awakened = awakened;
        this.preserveNbt = preserveNbt;
        this.requiredStage = requiredStage;
        this.requiredBranch = requiredBranch == null ? "" : requiredBranch;
    }

    public Ingredient center() {
        return center;
    }

    public List<Ingredient> reagents() {
        return reagents;
    }

    public int stage() {
        return stage;
    }

    public String branch() {
        return branch;
    }

    public boolean awakened() {
        return awakened;
    }

    public boolean preserveNbt() {
        return preserveNbt;
    }

    public int requiredStage() {
        return requiredStage;
    }

    public String requiredBranch() {
        return requiredBranch;
    }

    public boolean matchesStacks(ItemStack centerStack, List<ItemStack> reagentStacks) {
        if (centerStack.isEmpty() || !center.test(centerStack)) {
            return false;
        }
        if (requiredStage > 0 && LegendaryStage.of(centerStack) != requiredStage) {
            return false;
        }
        if (!requiredBranch.isEmpty() && !requiredBranch.equals(LegendaryStage.branchOf(centerStack))) {
            return false;
        }
        if (awakened && centerStack.hasTag() && centerStack.getTag() != null
                && centerStack.getTag().getBoolean("awakened")) {
            return false; // Prevent burning endgame reagents on already-awakened item
        }
        List<ItemStack> present = new ArrayList<>();
        for (ItemStack s : reagentStacks) {
            if (!s.isEmpty()) {
                present.add(s);
            }
        }
        if (present.size() != reagents.size()) {
            return false;
        }
        boolean[] used = new boolean[present.size()];
        for (Ingredient ing : reagents) {
            boolean matched = false;
            for (int i = 0; i < present.size(); i++) {
                if (!used[i] && ing.test(present.get(i))) {
                    used[i] = true;
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return false;
            }
        }
        return true;
    }

    public ItemStack assembleFrom(ItemStack centerStack) {
        ItemStack out = result.copy();
        if (preserveNbt && centerStack.hasTag() && centerStack.getTag() != null) {
            CompoundTag merged = centerStack.getTag().copy();
            if (out.hasTag() && out.getTag() != null) {
                merged.merge(out.getTag());
            }
            out.setTag(merged);
            if (out.getItem() == centerStack.getItem() && out.isDamageableItem()) {
                out.setDamageValue(centerStack.getDamageValue());
            }
        }
        if (stage > 0) {
            out = LegendaryStage.upgrade(out, stage, branch.isEmpty() ? null : branch);
        }
        if (awakened) {
            out.getOrCreateTag().putBoolean("awakened", true);
            if (out.isDamageableItem()) {
                out.setDamageValue(0);
            }
        }
        return out;
    }

    @Override
    public boolean matches(SimpleContainer inv, Level level) {
        if (inv.getContainerSize() < 1) return false;
        List<ItemStack> tail = new ArrayList<>();
        for (int i = 1; i < inv.getContainerSize(); i++) {
            tail.add(inv.getItem(i));
        }
        return matchesStacks(inv.getItem(0), tail);
    }

    @Override
    public ItemStack assemble(SimpleContainer inv, RegistryAccess access) {
        return assembleFrom(inv.getItem(0));
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        ItemStack out = result.copy();
        if (stage > 0) {
            out = LegendaryStage.upgrade(out, stage, branch.isEmpty() ? null : branch);
        }
        if (awakened) {
            out.getOrCreateTag().putBoolean("awakened", true);
            if (out.isDamageableItem()) {
                out.setDamageValue(0);
            }
        }
        return out;
    }

    @Override
    public boolean isSpecial() {
        return false;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.EQUINOX_FORGE.get();
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE;
    }

    public static final class Serializer implements RecipeSerializer<EquinoxForgeRecipe> {

        @Override
        public EquinoxForgeRecipe fromJson(ResourceLocation id, JsonObject json) {
            Ingredient center = Ingredient.fromJson(GsonHelper.getAsJsonObject(json, "center"));
            JsonArray arr = GsonHelper.getAsJsonArray(json, "reagents");
            List<Ingredient> reagents = new ArrayList<>();
            for (JsonElement el : arr) {
                reagents.add(Ingredient.fromJson(el));
            }
            if (reagents.isEmpty() || reagents.size() > 4) {
                throw new IllegalArgumentException("Equinox Forge recipe " + id + " must specify 1..4 reagents");
            }
            JsonObject resObj = GsonHelper.getAsJsonObject(json, "result");
            String itemId = GsonHelper.getAsString(resObj, "item");
            ResourceLocation parsedId = ResourceLocation.tryParse(itemId);
            if (parsedId == null) {
                throw new IllegalArgumentException("Invalid item id in Equinox Forge recipe " + id + ": " + itemId);
            }
            Item item = ForgeRegistries.ITEMS.getValue(parsedId);
            if (item == null || item == net.minecraft.world.item.Items.AIR) {
                throw new IllegalArgumentException("Unknown item in Equinox Forge recipe " + id + ": " + itemId);
            }
            int count = GsonHelper.getAsInt(resObj, "count", 1);
            ItemStack result = new ItemStack(item, count);
            int stage = GsonHelper.getAsInt(json, "stage", 0);
            String branch = GsonHelper.getAsString(json, "branch", "");
            boolean awakened = GsonHelper.getAsBoolean(json, "awakened", false);
            boolean preserveNbt = GsonHelper.getAsBoolean(json, "preserve_nbt", true);
            int requiredStage = GsonHelper.getAsInt(json, "required_stage", 0);
            String requiredBranch = GsonHelper.getAsString(json, "required_branch", "");
            return new EquinoxForgeRecipe(id, center, reagents, result, stage, branch, awakened, preserveNbt, requiredStage, requiredBranch);
        }

        @Nullable
        @Override
        public EquinoxForgeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            Ingredient center = Ingredient.fromNetwork(buf);
            int count = buf.readVarInt();
            List<Ingredient> reagents = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                reagents.add(Ingredient.fromNetwork(buf));
            }
            ItemStack result = buf.readItem();
            int stage = buf.readVarInt();
            String branch = buf.readUtf(64);
            boolean awakened = buf.readBoolean();
            boolean preserveNbt = buf.readBoolean();
            int requiredStage = buf.readVarInt();
            String requiredBranch = buf.readUtf(64);
            return new EquinoxForgeRecipe(id, center, reagents, result, stage, branch, awakened, preserveNbt, requiredStage, requiredBranch);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, EquinoxForgeRecipe recipe) {
            recipe.center.toNetwork(buf);
            buf.writeVarInt(recipe.reagents.size());
            for (Ingredient ing : recipe.reagents) {
                ing.toNetwork(buf);
            }
            buf.writeItem(recipe.result);
            buf.writeVarInt(recipe.stage);
            buf.writeUtf(recipe.branch, 64);
            buf.writeBoolean(recipe.awakened);
            buf.writeBoolean(recipe.preserveNbt);
            buf.writeVarInt(recipe.requiredStage);
            buf.writeUtf(recipe.requiredBranch, 64);
        }
    }
}
