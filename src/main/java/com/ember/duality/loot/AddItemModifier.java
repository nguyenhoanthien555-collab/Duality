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
                    .and(Codec.STRING.optionalFieldOf("saber_tier", "").forGetter(m -> m.saberTier))
                    .apply(inst, AddItemModifier::new));

    private final Item item;
    private final float chance;
    private final String saberTier;

    public AddItemModifier(LootItemCondition[] conditions, Item item, float chance) {
        this(conditions, item, chance, "");
    }

    public AddItemModifier(LootItemCondition[] conditions, Item item, float chance, String saberTier) {
        super(conditions);
        this.item = item;
        this.chance = chance;
        this.saberTier = saberTier == null ? "" : saberTier;
    }

    /**
     * The configured chance for The Call of God in one vanilla table, or {@code fallback} outside those four.
     *
     * <p>{@code DualityConfig} has always defined {@code loot.dungeon_chance}, {@code bastion_chance},
     * {@code end_city_chance} and {@code ancient_city_chance}, and the guide tells the player in as many
     * words that "all chances are configurable" — but nothing read those four values. The rate the game
     * actually rolled was the literal baked into each shipped loot modifier JSON, so an operator who
     * edited the config saw no change whatsoever and had no way to tell. Reading them here is what makes
     * both the config file and that sentence true.
     *
     * <p>The four declared defaults are identical to the four JSON literals (0.03 / 0.06 / 0.07 / 0.08),
     * so an untouched config rolls exactly the rates that shipped.
     */
    private static float configuredRelicChance(net.minecraft.resources.ResourceLocation tableId, float fallback) {
        if (tableId == null) {
            return fallback;
        }
        net.minecraftforge.common.ForgeConfigSpec.DoubleValue configured = switch (tableId.toString()) {
            case "minecraft:chests/simple_dungeon" -> com.ember.duality.registry.DualityConfig.relicDungeonChance;
            case "minecraft:chests/bastion_treasure" -> com.ember.duality.registry.DualityConfig.relicBastionChance;
            case "minecraft:chests/end_city_treasure" -> com.ember.duality.registry.DualityConfig.relicEndCityChance;
            case "minecraft:chests/ancient_city" -> com.ember.duality.registry.DualityConfig.relicAncientCityChance;
            default -> null;
        };
        // A ConfigValue throws rather than answers before its spec is loaded, and the fields themselves are
        // null until DualityConfig's static initialiser has run. Loot only rolls in a live world, well after
        // both, but the guard costs nothing and keeps a fallback rather than an exception on any other path.
        if (configured == null || !com.ember.duality.registry.DualityConfig.COMMON_SPEC.isLoaded()) {
            return fallback;
        }
        return configured.get().floatValue();
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        boolean isRelic = this.item == com.ember.duality.registry.ModItems.THE_CALL_OF_GOD.get();
        if (this.item == com.ember.duality.registry.ModItems.SECRET_SABER.get()
                && !com.ember.duality.registry.DualityConfig.saberEnabled()) {
            return generatedLoot;
        }
        float baseChance = isRelic ? configuredRelicChance(context.getQueriedLootTableId(), this.chance) : this.chance;
        float rolled = baseChance >= 1.0F
                ? 1.0F
                : Math.min(1.0F, baseChance * com.ember.duality.registry.DualityConfig.lootRateMultiplier());

        if (context.getRandom().nextFloat() < rolled) {
            if (isRelic) {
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
                    // Marked before the item is added, in the same branch. An instance that is created
                    // and granted without being marked would pay the relic on every qualifying chest
                    // until the next save — the one-per-world rule must hold within the session too,
                    // not only across restarts.
                    savedData.markGenerated();
                    generatedLoot.add(new ItemStack(item));
                }
            } else {
                ItemStack stack = new ItemStack(item);
                if (!this.saberTier.isEmpty()
                        && this.item == com.ember.duality.registry.ModItems.SECRET_SABER.get()) {
                    com.ember.duality.saber.SaberTier.fromId(this.saberTier).applyTo(stack);
                }
                generatedLoot.add(stack);
            }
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
            // The field, not a literal true. Writing true unconditionally meant the saved state could
            // claim a generation that never happened: the data is created lazily (only on a successful
            // roll), but any save of a not-yet-marked instance would have locked the relic out of the
            // world forever on disk while the in-memory flag still said otherwise.
            tag.putBoolean("generated", this.generated);
            return tag;
        }
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
