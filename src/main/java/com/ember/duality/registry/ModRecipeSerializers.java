package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.item.ElementCharmUpgradeRecipe;
import com.ember.duality.item.LegendaryUpgradeRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Recipe serializers owned by Duality gameplay systems. */
public final class ModRecipeSerializers {

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Duality.MOD_ID);

    public static final RegistryObject<RecipeSerializer<ElementCharmUpgradeRecipe>> ELEMENT_CHARM_UPGRADE =
            SERIALIZERS.register("element_charm_upgrade", () -> new SimpleCraftingRecipeSerializer<>(ElementCharmUpgradeRecipe::new));

    public static final RegistryObject<RecipeSerializer<LegendaryUpgradeRecipe>> LEGENDARY_UPGRADE =
            SERIALIZERS.register("legendary_upgrade", () -> new SimpleCraftingRecipeSerializer<>(LegendaryUpgradeRecipe::new));

    public static final RegistryObject<RecipeSerializer<com.ember.duality.item.LegendaryForgeRecipe>> LEGENDARY_FORGE =
            SERIALIZERS.register("legendary_forge", com.ember.duality.item.LegendaryForgeRecipe.Serializer::new);

    public static final RegistryObject<RecipeSerializer<com.ember.duality.saber.SaberUpgradeRecipe>> SABER_UPGRADE =
            SERIALIZERS.register("saber_upgrade", () -> new SimpleCraftingRecipeSerializer<>(com.ember.duality.saber.SaberUpgradeRecipe::new));

    private ModRecipeSerializers() {}

    public static void register(IEventBus eventBus) {
        SERIALIZERS.register(eventBus);
    }
}
