package com.ember.duality.data;

import com.ember.duality.Duality;
import com.ember.duality.loot.AddItemModifier;
import com.ember.duality.registry.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.data.GlobalLootModifierProvider;
import net.minecraftforge.common.loot.LootTableIdCondition;

/**
 * Generates every global loot modifier the mod ships, and is expected to generate <em>all</em> of them.
 *
 * <p>This provider is the source of {@code data/duality/loot_modifiers/} and of the
 * {@code data/forge/loot_modifiers/global_loot_modifiers.json} index that decides which of those files
 * Forge actually loads. It had drifted badly from the resources in {@code src/main/resources}: it declared
 * twenty-two of the thirty-nine shipped modifiers, so running {@code runData} would have written an index
 * naming only those twenty-two — silently switching off Element Charm chest drops, every boss drop, the
 * Artifact Core and Relic Fragment gates, and nine artifacts and relics — while also re-inflating the
 * Light and Dark Piece rates it did declare from the shipped 0.12/0.15 back to 0.14/0.17. Nothing was
 * broken in game, because {@code src/generated/resources} is empty and the hand-maintained files are what
 * ships; the hazard was that the one command meant to reproduce them would have quietly replaced them.
 *
 * <p>Two entries were also declared here that ship no file at all — Ancient Mechanism at 15% in dungeons
 * and Radiant Crystal at 15% in Ancient Cities. They are not reinstated: both items already have their
 * intended sources (the Warden Depths {@code deep} and {@code rare} chest tables, and
 * {@code MobRarityLoot}'s Legendary pool), and adding two new 15% chest drops would be a balance change
 * rather than an alignment of the generator with what shipped.
 *
 * <p>{@code LootModifierProviderParityTest} compares this file against the shipped resources entry by
 * entry, so the two cannot drift again without a test failing.
 */
public class ModGlobalLootModifierProvider extends GlobalLootModifierProvider {

    public ModGlobalLootModifierProvider(PackOutput output) {
        super(output, Duality.MOD_ID);
    }

    @Override
    protected void start() {
        // ===== The Call of God =====
        // AddItemModifier reads these four rates from DualityConfig at roll time; the literals here are the
        // same numbers as that config's declared defaults, so the generated files and an untouched config
        // agree. Also note the relic is gated to one per world by saved data inside the modifier.
        add("relic_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.03F));

        add("relic_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.06F));

        add("relic_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.07F));

        add("relic_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.THE_CALL_OF_GOD.get(),
                0.08F));

        // ===== Light and Dark Pieces =====
        // The root of the whole material economy: neither has a recipe, so these eight rolls are the only
        // way into Greater Essence, Artifact Core and the twenty-four artifacts above them.
        add("light_piece_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.16F));

        add("light_piece_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.20F));

        add("light_piece_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.16F));

        add("light_piece_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.LIGHT_PIECE.get(),
                0.20F));

        add("dark_piece_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.DARK_PIECE.get(),
                0.16F));

        add("dark_piece_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.DARK_PIECE.get(),
                0.20F));

        add("dark_piece_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.DARK_PIECE.get(),
                0.16F));

        add("dark_piece_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.DARK_PIECE.get(),
                0.20F));

        // ===== Crafting gates =====
        add("artifact_core_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.ARTIFACT_CORE.get(),
                0.20F));

        add("relic_fragment_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.RELIC_FRAGMENT.get(),
                0.14F));

        add("relic_fragment_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.RELIC_FRAGMENT.get(),
                0.16F));

        add("template_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.ECLIPSE_SMITHING_TEMPLATE.get(),
                0.06F));

        add("template_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.ECLIPSE_SMITHING_TEMPLATE.get(),
                0.08F));

        // ===== Finished artifacts and relics in chests =====
        // Rarer than the pieces on purpose: these are the versions a player can find rather than build.
        add("ancient_memory_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.ANCIENT_MEMORY.get(),
                0.09F));

        add("void_crystal_dungeon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/simple_dungeon")).build()},
                ModItems.VOID_CRYSTAL.get(),
                0.09F));

        add("abyssal_memory_bastion", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.ABYSSAL_MEMORY.get(),
                0.12F));

        add("celestial_core_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.CELESTIAL_CORE.get(),
                0.08F));

        add("abyssal_crown_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.ABYSSAL_CROWN.get(),
                0.06F));

        add("origin_fragment_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.ORIGIN_FRAGMENT.get(),
                0.07F));

        // Down from 0.08, because the Fragment's recipe moved up a tier and this route did not. The
        // Fragment now costs a Divine Core and a Corrupted Core on top of the Artifact Core it always
        // cost, which is three Artifact Cores deep once both of those are traced out; an 8% roll on a
        // chest type that recurs once per End City ship made farming the End strictly cheaper than
        // building the thing, so the harder recipe would have been a harder recipe nobody used. 2% keeps
        // the route findable — the same rate origin_fragment and duality_fragment sit at, near enough —
        // without letting it dominate the craft.
        add("eclipse_fragment_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.ECLIPSE_FRAGMENT.get(),
                0.02F));

        add("duality_fragment_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.DUALITY_FRAGMENT.get(),
                0.07F));

        add("saint_halo_end_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.SAINT_HALO.get(),
                0.06F));

        // Nether Fortress is "chests/nether_bridge" in vanilla, not chests/nether_fortress.
        add("elemental_core_nether_fortress", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/nether_bridge")).build()},
                ModItems.ELEMENTAL_CORE.get(),
                0.16F));

        add("warrior_oath_nether_fortress", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/nether_bridge")).build()},
                ModItems.WARRIOR_OATH.get(),
                0.09F));

        // ===== Entity drops =====
        add("warden_heart_warden", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/warden")).build()},
                ModItems.WARDEN_HEART.get(),
                0.15F));

        add("darkness_core_warden", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/warden")).build()},
                ModItems.DARKNESS_CORE.get(),
                0.30F));

        add("nether_soul_wither", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/wither")).build()},
                ModItems.NETHER_SOUL.get(),
                1.0F));

        add("dragon_essence_dragon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/ender_dragon")).build()},
                ModItems.DRAGON_ESSENCE.get(),
                1.0F));

        // ===== Element Charms =====
        // One roll per chest and at most one Charm out of it — see AddElementCharmsModifier. The number
        // here is the whole budget that single roll spends, not a per-element rate: 7.5% that a chest
        // holds a Charm, of which 2.5 points are the above-Basic slice and 5 are Basic. It replaces a 1%
        // rate that was rolled independently seven times, which aggregated to ~6.79% and could hand a
        // player two or three Charms out of the same chest.
        add("element_charms_structure_chests", new com.ember.duality.loot.AddElementCharmsModifier(
                new LootItemCondition[]{},
                0.075F));

        // Light and Darkness left the generic Charm pool; the two bosses are their only source now.
        add("light_charm_dragon", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/ender_dragon")).build()},
                ModItems.LIGHT_CHARM.get(),
                1.0F));

        add("darkness_charm_wither", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("entities/wither")).build()},
                ModItems.DARKNESS_CHARM.get(),
                1.0F));

        // One roll per chest, at most one Sigil out of it — see AddOneOfModifier for why this is not
        // nine independent rolls.
        for (String table : new String[]{"chests/end_city_treasure", "chests/ancient_city",
                "chests/bastion_treasure", "chests/woodland_mansion"}) {
            add("sigil_" + table.substring(table.indexOf('/') + 1), new com.ember.duality.loot.AddOneOfModifier(
                    new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation(table)).build()},
                    0.006F,
                    sigils()));
        }

        // ===== The Secret Sabers (Zero Sabers) =====
        // Ultra-rare Ancient City drops: Z Saber at 2/500 (0.004F, 0.4%) and ZX Saber at 1/500
        // (0.002F, 0.2%). No recipe reveals them, no advancement announces them, and the creative
        // tab hides them behind a config flag. Found Z Sabers can also be upgraded to ZX Sabers
        // via SaberUpgradeRecipe.
        add("secret_saber_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.SECRET_SABER.get(),
                0.004F));

        add("zx_saber_ancient_city", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.SECRET_SABER.get(),
                0.002F,
                "black"));

        // ===== Primordial Tridents (v3.2.0 low-rate themed chest loot: 1.2%) =====
        add("trident_water", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/buried_treasure")).build()},
                ModItems.WATER_TRIDENT.get(), 0.012F));
        add("trident_fire", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/bastion_treasure")).build()},
                ModItems.FIRE_TRIDENT.get(), 0.012F));
        add("trident_earth", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/stronghold_crossing")).build()},
                ModItems.EARTH_TRIDENT.get(), 0.012F));
        add("trident_lightning", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/pillager_outpost")).build()},
                ModItems.LIGHTNING_TRIDENT.get(), 0.012F));
        add("trident_ice", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/igloo_chest")).build()},
                ModItems.ICE_TRIDENT.get(), 0.012F));
        add("trident_nature", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/jungle_temple")).build()},
                ModItems.NATURE_TRIDENT.get(), 0.012F));
        add("trident_light", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/end_city_treasure")).build()},
                ModItems.LIGHT_TRIDENT.get(), 0.012F));
        add("trident_darkness", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/ancient_city")).build()},
                ModItems.DARKNESS_TRIDENT.get(), 0.012F));
        add("trident_wind", new AddItemModifier(
                new LootItemCondition[]{LootTableIdCondition.builder(new ResourceLocation("chests/woodland_mansion")).build()},
                ModItems.WIND_TRIDENT.get(), 0.012F));

        // ===== Universal regional chest loot (v3.3.0) =====
        // Gentle, region-matched roll across every chests/* container table (vanilla, Duality, modded)
        // for cheap materials and cheap/mid artifacts & relics only.
        add("regional_chest_loot", new com.ember.duality.loot.AddRegionalChestLootModifier(
                new LootItemCondition[]{},
                0.22F));
    }

    /** The nine Sigils, in the order {@code ModItems} registers them. */
    private static java.util.List<net.minecraft.world.item.Item> sigils() {
        return java.util.List.of(
                ModItems.INFERNAL_SIGIL.get(),
                ModItems.TIDAL_SIGIL.get(),
                ModItems.VERDANT_SIGIL.get(),
                ModItems.STORM_SIGIL.get(),
                ModItems.FROST_SIGIL.get(),
                ModItems.SEISMIC_SIGIL.get(),
                ModItems.TEMPEST_SIGIL.get(),
                ModItems.SOLAR_SIGIL.get(),
                ModItems.ABYSSAL_SIGIL.get());
    }
}
