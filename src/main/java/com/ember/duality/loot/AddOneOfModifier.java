package com.ember.duality.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Global Loot Modifier that performs <em>one</em> roll and, on success, adds <em>one</em> item chosen
 * uniformly from a list.
 *
 * <p>This is deliberately not {@link AddElementCharmsModifier} with a longer list. That modifier rolls
 * each of its items independently, which is right for a pool where finding two Charms in one chest is a
 * pleasant surprise. It is wrong for anything meant to be singular: nine independent rolls at 0.2% give
 * a 1.8% chance of a Sigil and a real chance of two or three in the same chest, which reads to a player
 * as the tier being common rather than as luck. One roll, one item, is the whole point of this class.
 *
 * <p>The item list is data rather than a hardcoded field so the "at most one of these" shape is reusable
 * for any future singular pool without a second copy of this logic.
 */
public class AddOneOfModifier extends LootModifier {

    public static final Codec<AddOneOfModifier> CODEC = RecordCodecBuilder.create(inst ->
            codecStart(inst)
                    .and(Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance))
                    .and(ForgeRegistries.ITEMS.getCodec().listOf().fieldOf("items").forGetter(m -> m.items))
                    .apply(inst, AddOneOfModifier::new));

    private final float chance;
    private final List<Item> items;

    public AddOneOfModifier(LootItemCondition[] conditions, float chance, List<Item> items) {
        super(conditions);
        this.chance = chance;
        this.items = List.copyOf(items);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (items.isEmpty()) return generatedLoot;
        if (context.getRandom().nextFloat() >= chance) return generatedLoot;
        generatedLoot.add(new ItemStack(items.get(context.getRandom().nextInt(items.size()))));
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
