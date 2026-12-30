package com.ember.duality.loot;

import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

/**
 * Global Loot Modifier giving every container chest ({@code chests/*}) — vanilla, Duality, or
 * modded — a gentle, region-matched roll for at most one cheap material and at most one cheap
 * artifact or starter relic.
 *
 * <p>Strictly excludes non-container tables such as {@code minecraft:blocks/chest} so breaking
 * crafted chests can never farm items. Strictly excludes boss-exclusive drops, {@code SECRET_SABER},
 * {@code THE_CALL_OF_GOD}, {@code ECLIPSE_FRAGMENT}, {@code ECLIPSE_SMITHING_TEMPLATE},
 * {@code RELIC_OF_*}, and {@code COLOSSUS}.
 */
public class AddRegionalChestLootModifier extends LootModifier {

    public static final Codec<AddRegionalChestLootModifier> CODEC = RecordCodecBuilder.create(inst ->
            codecStart(inst)
                    .and(Codec.FLOAT.optionalFieldOf("chance", 0.22F).forGetter(m -> m.chance))
                    .apply(inst, AddRegionalChestLootModifier::new));

    enum Region {
        EARLY_LIGHT,
        EARLY_SHADOW,
        EARLY_GENERAL,
        MID_HAZARD,
        END_DEEP
    }

    private final float chance;

    public AddRegionalChestLootModifier(LootItemCondition[] conditions, float chance) {
        super(conditions);
        this.chance = chance;
    }

    static Region classifyRegion(String path) {
        if (path == null) {
            return Region.EARLY_GENERAL;
        }
        String p = path.toLowerCase(Locale.ROOT);
        if (p.contains("ancient_city")
                || p.contains("end_city")
                || p.contains("warden_depths/deep")
                || p.contains("warden_depths/boss")) {
            return Region.END_DEEP;
        }
        if (p.contains("nether_bridge")
                || p.contains("bastion")
                || p.contains("stronghold")
                || p.contains("woodland_mansion")
                || p.contains("warden_depths/common")
                || p.contains("warden_depths/rare")) {
            return Region.MID_HAZARD;
        }
        if (p.contains("village")
                || p.contains("desert_pyramid")
                || p.contains("jungle_temple")
                || p.contains("igloo")
                || p.contains("spawn_bonus")) {
            return Region.EARLY_LIGHT;
        }
        if (p.contains("mineshaft")
                || p.contains("simple_dungeon")
                || p.contains("ruined_portal")
                || p.contains("shipwreck")
                || p.contains("underwater_ruin")
                || p.contains("pillager")
                || p.contains("buried_treasure")) {
            return Region.EARLY_SHADOW;
        }
        return Region.EARLY_GENERAL;
    }

    static float materialChanceFor(Region region, float baseChance) {
        return switch (region) {
            case MID_HAZARD -> baseChance * 1.15F;
            case END_DEEP -> baseChance * 1.25F;
            default -> baseChance;
        };
    }

    static float gearChanceFor(Region region, float baseChance) {
        return switch (region) {
            case MID_HAZARD -> baseChance * 0.72F;
            case END_DEEP -> baseChance * 0.68F;
            default -> baseChance * 0.65F;
        };
    }

    private static List<Item> materialPool(Region region) {
        return switch (region) {
            case EARLY_LIGHT, EARLY_SHADOW, EARLY_GENERAL -> List.of(
                    ModItems.LIGHT_PIECE.get(),
                    ModItems.DARK_PIECE.get(),
                    ModItems.LUNAR_DUST.get(),
                    ModItems.CHRONO_FRAGMENT.get(),
                    ModItems.AETHERIC_WEAVE.get(),
                    ModItems.CELESTIAL_STRING.get()
            );
            case MID_HAZARD -> List.of(
                    ModItems.LIGHT_PIECE.get(),
                    ModItems.DARK_PIECE.get(),
                    ModItems.GREATER_ESSENCE.get(),
                    ModItems.ARTIFACT_CORE.get(),
                    ModItems.RELIC_FRAGMENT.get(),
                    ModItems.SOLAR_ESSENCE.get(),
                    ModItems.VOID_SHARD.get(),
                    ModItems.TITANIUM_PLATE.get(),
                    ModItems.SOUL_INFUSED_LEATHER.get(),
                    ModItems.RADIANT_CRYSTAL.get(),
                    ModItems.ANCIENT_MECHANISM.get(),
                    ModItems.SACRED_ALLOY.get()
            );
            case END_DEEP -> List.of(
                    ModItems.GREATER_ESSENCE.get(),
                    ModItems.ARTIFACT_CORE.get(),
                    ModItems.RELIC_FRAGMENT.get(),
                    ModItems.SOLAR_ESSENCE.get(),
                    ModItems.VOID_SHARD.get(),
                    ModItems.CELESTIAL_INGOT.get(),
                    ModItems.PRISMATIC_GEM.get(),
                    ModItems.BLESSED_ESSENCE.get(),
                    ModItems.CORRUPTED_ESSENCE.get(),
                    ModItems.ABYSSAL_FORGE_CORE.get()
            );
        };
    }

    private static List<Item> gearPool(Region region) {
        return switch (region) {
            case EARLY_LIGHT -> List.of(
                    ModItems.DAWN_EMBER.get(),
                    ModItems.PILGRIMS_CHARM.get(),
                    ModItems.SUNBEAD_ROSARY.get(),
                    ModItems.KINDLED_WICK.get(),
                    ModItems.MORNING_CENSER.get(),
                    ModItems.RELIQUARY_CANDLE.get(),
                    ModItems.TWIN_COIN.get(),
                    ModItems.EQUINOX_COMPASS.get(),
                    ModItems.WAYFARERS_KNOT.get()
            );
            case EARLY_SHADOW -> List.of(
                    ModItems.ASHEN_CINDER.get(),
                    ModItems.GRAVE_TOKEN.get(),
                    ModItems.SEXTONS_FILE.get(),
                    ModItems.UMBRA_MOTE.get(),
                    ModItems.DIRGE_BELL.get(),
                    ModItems.GRAVEWAKE_CENSER.get(),
                    ModItems.LEVEL_STONE.get(),
                    ModItems.CONCORD_SEAL.get(),
                    ModItems.TWIN_COIN.get()
            );
            case EARLY_GENERAL -> List.of(
                    ModItems.DAWN_EMBER.get(),
                    ModItems.PILGRIMS_CHARM.get(),
                    ModItems.SUNBEAD_ROSARY.get(),
                    ModItems.KINDLED_WICK.get(),
                    ModItems.MORNING_CENSER.get(),
                    ModItems.RELIQUARY_CANDLE.get(),
                    ModItems.TWIN_COIN.get(),
                    ModItems.EQUINOX_COMPASS.get(),
                    ModItems.WAYFARERS_KNOT.get(),
                    ModItems.ASHEN_CINDER.get(),
                    ModItems.GRAVE_TOKEN.get(),
                    ModItems.SEXTONS_FILE.get(),
                    ModItems.UMBRA_MOTE.get(),
                    ModItems.DIRGE_BELL.get(),
                    ModItems.GRAVEWAKE_CENSER.get(),
                    ModItems.LEVEL_STONE.get(),
                    ModItems.CONCORD_SEAL.get()
            );
            case MID_HAZARD -> List.of(
                    ModItems.KINDLED_WICK.get(),
                    ModItems.MORNING_CENSER.get(),
                    ModItems.UMBRA_MOTE.get(),
                    ModItems.DIRGE_BELL.get(),
                    ModItems.LEVEL_STONE.get(),
                    ModItems.WAYFARERS_KNOT.get(),
                    ModItems.RELIQUARY_CANDLE.get(),
                    ModItems.GRAVEWAKE_CENSER.get(),
                    ModItems.CONCORD_SEAL.get(),
                    ModItems.ANCIENT_MEMORY.get(),
                    ModItems.VOID_CRYSTAL.get(),
                    ModItems.SHADOW_FRAGMENT.get(),
                    ModItems.HOLY_EMBLEM.get()
            );
            case END_DEEP -> List.of(
                    ModItems.ANCIENT_MEMORY.get(),
                    ModItems.VOID_CRYSTAL.get(),
                    ModItems.ABYSSAL_MEMORY.get(),
                    ModItems.ELEMENTAL_CORE.get(),
                    ModItems.WARRIOR_OATH.get(),
                    ModItems.SUNFIRE_EMBLEM.get(),
                    ModItems.VOID_HEART.get(),
                    ModItems.CELESTIAL_CHARM.get(),
                    ModItems.ABYSSAL_TALISMAN.get(),
                    ModItems.CHRONO_PENDANT.get(),
                    ModItems.AETHER_RING.get(),
                    ModItems.SHADOW_BAND.get(),
                    ModItems.SOUL_GEM.get()
            );
        };
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ResourceLocation tableId = context.getQueriedLootTableId();
        if (tableId == null || !tableId.getPath().startsWith("chests/")) {
            return generatedLoot;
        }

        Region region = classifyRegion(tableId.getPath());
        float mult = DualityConfig.lootRateMultiplier();
        float matChance = Math.min(1.0F, materialChanceFor(region, this.chance) * mult);
        float gearChance = Math.min(1.0F, gearChanceFor(region, this.chance) * mult);

        RandomSource random = context.getRandom();
        if (random.nextFloat() < matChance) {
            List<Item> mats = materialPool(region);
            generatedLoot.add(new ItemStack(mats.get(random.nextInt(mats.size()))));
        }
        if (random.nextFloat() < gearChance) {
            List<Item> gear = gearPool(region);
            generatedLoot.add(new ItemStack(gear.get(random.nextInt(gear.size()))));
        }

        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
