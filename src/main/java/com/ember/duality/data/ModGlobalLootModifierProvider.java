package com.ember.duality.data;

import com.ember.duality.Duality;
import com.ember.duality.loot.AddItemModifier;
import com.ember.duality.registry.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.data.GlobalLootModifierProvider;
import net.minecraftforge.common.loot.LootTableIdCondition;

public class ModGlobalLootModifierProvider extends GlobalLootModifierProvider {

    public ModGlobalLootModifierProvider(PackOutput output) {
        super(output, Duality.MOD_ID);
    }

    @Override
    protected void start() {
        add("relic_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.05F));

        add("relic_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.08F));

        add("relic_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.08F));

        add("relic_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.08F));

        add("light_piece_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.14F));

        add("light_piece_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.17F));

        add("light_piece_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.14F));

        add("light_piece_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.17F));

        add("dark_piece_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.DARK_PIECE.get(),
                0.14F));

        add("dark_piece_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.DARK_PIECE.get(),
                0.17F));

        add("dark_piece_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.DARK_PIECE.get(),
                0.14F));

        add("dark_piece_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.DARK_PIECE.get(),
                0.17F));

        add("template_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.ECLIPSE_SMITHING_TEMPLATE.get(),
                0.03F));

        add("template_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.ECLIPSE_SMITHING_TEMPLATE.get(),
                0.03F));

        add("mechanism_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.ANCIENT_MECHANISM.get(),
                0.15F));

        add("radiant_crystal_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.RADIANT_CRYSTAL.get(),
                0.15F));

        add("element_charms_structure_chests", new com.ember.duality.loot.AddElementCharmsModifier(
                new LootItemCondition[]{},
                0.01F));
    }
}
