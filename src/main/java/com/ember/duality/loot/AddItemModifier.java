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

public class AddItemModifier extends LootModifier {

    public static final Codec<AddItemModifier> CODEC = RecordCodecBuilder.create(inst ->
            codecStart(inst)
                    .and(ForgeRegistries.ITEMS.getCodec().fieldOf("item").forGetter(m -> m.item))
                    .and(Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance))
                    .apply(inst, AddItemModifier::new));

    private final Item item;
    private final float chance;

    public AddItemModifier(LootItemCondition[] conditions, Item item, float chance) {
        super(conditions);
        this.item = item;
        this.chance = chance;
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (context.getRandom().nextFloat() < chance) {
            if (this.item == com.ember.duality.registry.ModItems.THE_CALL_OF_GOD.get()) {
                net.minecraft.server.level.ServerLevel serverLevel = context.getLevel();
                if (serverLevel != null) {
                    var dataStorage = serverLevel.getServer().overworld().getDataStorage();
                    var savedData = dataStorage.computeIfAbsent(
                            tag -> new CallOfGodSavedData(tag.getBoolean("generated")),
                            () -> new CallOfGodSavedData(false),
                            "duality_call_of_god_spawned"
                    );
                    if (savedData.isGenerated()) {
                        return generatedLoot;
                    }
                    savedData.markGenerated();
                }
            }
            generatedLoot.add(new ItemStack(item));
        }
        return generatedLoot;
    }

    private static class CallOfGodSavedData extends net.minecraft.world.level.saveddata.SavedData {
        private boolean generated;
        public CallOfGodSavedData(boolean gen) { this.generated = gen; }
        public boolean isGenerated() { return generated; }
        public void markGenerated() { this.generated = true; setDirty(); }
        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag) {
            tag.putBoolean("generated", true);
            return tag;
        }
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
