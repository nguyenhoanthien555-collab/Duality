package com.ember.duality.loot;

import com.ember.duality.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Supplier;

/**
 * Global Loot Modifier injecting all 9 Element Charms into structure & chest loot pools.
 * Each charm is evaluated independently with a low drop chance (default 1.0% per charm per chest).
 */
public class AddElementCharmsModifier extends LootModifier {

    public static final Codec<AddElementCharmsModifier> CODEC = RecordCodecBuilder.create(inst ->
            codecStart(inst)
                    .and(Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance))
                    .apply(inst, AddElementCharmsModifier::new));

    private final float chance;

    private static final List<Supplier<Item>> CHARMS = List.of(
            ModItems.WATER_CHARM,
            ModItems.FIRE_CHARM,
            ModItems.ICE_CHARM,
            ModItems.LIGHTNING_CHARM,
            ModItems.EARTH_CHARM,
            ModItems.NATURE_CHARM,
            ModItems.LIGHT_CHARM,
            ModItems.DARKNESS_CHARM,
            ModItems.WIND_CHARM
    );

    public AddElementCharmsModifier(LootItemCondition[] conditions, float chance) {
        super(conditions);
        this.chance = chance;
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ResourceLocation tableId = context.getQueriedLootTableId();

        // Inject into any chest / structure loot table
        if (tableId != null && (tableId.getPath().contains("chest") || tableId.getPath().contains("warden_depths"))) {
            for (Supplier<Item> charmSupplier : CHARMS) {
                // Independent roll per charm
                if (context.getRandom().nextFloat() < this.chance) {
                    generatedLoot.add(new ItemStack(charmSupplier.get()));
                }
            }
        }

        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
