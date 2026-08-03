package com.ember.duality.data;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.RegistryObject;

public class ModItemModelProvider extends ItemModelProvider {

    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, Duality.MOD_ID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        basicItem(ModItems.THE_CALL_OF_GOD.get());
        basicItem(ModItems.ECLIPSE_BLADE.get());
        basicItem(ModItems.ECLIPSE_SMITHING_TEMPLATE.get());
        basicItem(ModItems.LIGHT_PIECE.get());
        basicItem(ModItems.DARK_PIECE.get());
        basicItem(ModItems.GREATER_ESSENCE.get());
    }
}
