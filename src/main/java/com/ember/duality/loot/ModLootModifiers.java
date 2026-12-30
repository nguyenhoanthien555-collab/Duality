package com.ember.duality.loot;

import com.ember.duality.Duality;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModLootModifiers {

    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Duality.MOD_ID);

    public static final RegistryObject<Codec<AddItemModifier>> ADD_ITEM =
            LOOT_MODIFIERS.register("add_item", () -> AddItemModifier.CODEC);

    public static final RegistryObject<Codec<AddElementCharmsModifier>> ADD_ELEMENT_CHARMS =
            LOOT_MODIFIERS.register("add_element_charms", () -> AddElementCharmsModifier.CODEC);

    public static final RegistryObject<Codec<AddOneOfModifier>> ADD_ONE_OF =
            LOOT_MODIFIERS.register("add_one_of", () -> AddOneOfModifier.CODEC);

    public static final RegistryObject<Codec<AddRegionalChestLootModifier>> ADD_REGIONAL_CHEST_LOOT =
            LOOT_MODIFIERS.register("add_regional_chest_loot", () -> AddRegionalChestLootModifier.CODEC);

    public static void register(IEventBus eventBus) {
        LOOT_MODIFIERS.register(eventBus);
    }
}
