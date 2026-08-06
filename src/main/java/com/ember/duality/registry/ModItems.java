package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Duality.MOD_ID);

    public static final RegistryObject<Item> THE_CALL_OF_GOD =
            ITEMS.register("the_call_of_god", TheCallOfGodItem::new);

    public static final RegistryObject<Item> ECLIPSE_BLADE =
            ITEMS.register("eclipse_blade", EclipseBladeItem::new);

    public static final RegistryObject<Item> ECLIPSE_SMITHING_TEMPLATE =
            ITEMS.register("eclipse_smithing_template", EclipseSmithingTemplateItem::new);

    public static final RegistryObject<Item> LIGHT_PIECE =
            ITEMS.register("light_piece", LightPieceItem::new);

    public static final RegistryObject<Item> DARK_PIECE =
            ITEMS.register("dark_piece", DarkPieceItem::new);

    public static final RegistryObject<Item> GREATER_ESSENCE =
            ITEMS.register("greater_essence", GreaterEssenceItem::new);

    // Sprint 32: Materials
    public static final RegistryObject<Item> ARTIFACT_CORE =
            ITEMS.register("artifact_core", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> RELIC_FRAGMENT =
            ITEMS.register("relic_fragment", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));

    // Sprint 32: Artifacts (ICurioItem for duality_artifact slot)
    public static final RegistryObject<Item> SHADOW_FRAGMENT =
            ITEMS.register("shadow_fragment", ArtifactItem::new);
    public static final RegistryObject<Item> HOLY_EMBLEM =
            ITEMS.register("holy_emblem", ArtifactItem::new);
    public static final RegistryObject<Item> WARDEN_HEART =
            ITEMS.register("warden_heart", ArtifactItem::new);
    public static final RegistryObject<Item> ELEMENTAL_CORE =
            ITEMS.register("elemental_core", ArtifactItem::new);
    public static final RegistryObject<Item> ANCIENT_MEMORY =
            ITEMS.register("ancient_memory", ArtifactItem::new);

    // Sprint 32: Relics (ICurioItem for duality_relic slot)
    public static final RegistryObject<Item> DARKNESS_CORE =
            ITEMS.register("darkness_core", RelicItem::new);
    public static final RegistryObject<Item> NETHER_SOUL =
            ITEMS.register("nether_soul", RelicItem::new);
    public static final RegistryObject<Item> DRAGON_ESSENCE =
            ITEMS.register("dragon_essence", RelicItem::new);
    public static final RegistryObject<Item> VOID_CRYSTAL =
            ITEMS.register("void_crystal", RelicItem::new);
    public static final RegistryObject<Item> DUALITY_FRAGMENT =
            ITEMS.register("duality_fragment", RelicItem::new);

    // Sprint 34: Light/Balance Relics
    public static final RegistryObject<Item> CELESTIAL_CORE =
            ITEMS.register("celestial_core", RelicItem::new);
    public static final RegistryObject<Item> ORIGIN_FRAGMENT =
            ITEMS.register("origin_fragment", RelicItem::new);

    // Sprint 34: Books
    public static final RegistryObject<Item> GOLDEN_GOSPEL =
            ITEMS.register("golden_gospel", ArtifactItem::new);
    public static final RegistryObject<Item> THE_ISOLATION =
            ITEMS.register("the_isolation", ArtifactItem::new);
    public static final RegistryObject<Item> DUALITY_CODEX =
            ITEMS.register("duality_codex", ArtifactItem::new);

    // Sprint 34: New artifacts
    public static final RegistryObject<Item> ECLIPSE_FRAGMENT =
            ITEMS.register("eclipse_fragment", ArtifactItem::new);
    public static final RegistryObject<Item> ABYSSAL_MEMORY =
            ITEMS.register("abyssal_memory", ArtifactItem::new);

    // Sprint 37: Dungeon artifacts
    public static final RegistryObject<Item> ABYSSAL_CROWN =
            ITEMS.register("abyssal_crown", ArtifactItem::new);
    public static final RegistryObject<Item> SAINT_HALO =
            ITEMS.register("saint_halo", ArtifactItem::new);
    public static final RegistryObject<Item> WARRIOR_OATH =
            ITEMS.register("warrior_oath", ArtifactItem::new);

    // Sprint 52: Aethernox Bow
    public static final RegistryObject<Item> AETHERNOX_BOW =
            ITEMS.register("aethernox_bow", AethernoxBowItem::new);

    // Endgame Crafting Materials
    public static final RegistryObject<Item> ANCIENT_BOW_LIMB =
            ITEMS.register("ancient_bow_limb", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> CELESTIAL_STRING =
            ITEMS.register("celestial_string", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> DIVINE_CORE =
            ITEMS.register("divine_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> CORRUPTED_CORE =
            ITEMS.register("corrupted_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> RADIANT_CRYSTAL =
            ITEMS.register("radiant_crystal", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SACRED_ALLOY =
            ITEMS.register("sacred_alloy", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> ANCIENT_MECHANISM =
            ITEMS.register("ancient_mechanism", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Item> CORRUPTED_ESSENCE =
            ITEMS.register("corrupted_essence", CorruptedEssenceItem::new);
    public static final RegistryObject<Item> BLESSED_ESSENCE =
            ITEMS.register("blessed_essence", BlessedEssenceItem::new);
    public static final RegistryObject<Item> VIAL_OF_TWILIGHT =
            ITEMS.register("vial_of_twilight", ArtifactItem::new);

    // Gameplay Depth Sprint: Boss Unique Loot
    public static final RegistryObject<Item> WITHERED_HEART =
            ITEMS.register("withered_heart", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> DRAGON_SOUL =
            ITEMS.register("dragon_soul", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> ECHO_CORE =
            ITEMS.register("echo_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // Content Sprint: 15 New Artifacts
    public static final RegistryObject<Item> SUNFIRE_EMBLEM = ITEMS.register("sunfire_emblem", ArtifactItem::new);
    public static final RegistryObject<Item> VOID_HEART = ITEMS.register("void_heart", ArtifactItem::new);
    public static final RegistryObject<Item> CELESTIAL_CHARM = ITEMS.register("celestial_charm", ArtifactItem::new);
    public static final RegistryObject<Item> ABYSSAL_TALISMAN = ITEMS.register("abyssal_talisman", ArtifactItem::new);
    public static final RegistryObject<Item> CHRONO_PENDANT = ITEMS.register("chrono_pendant", ArtifactItem::new);
    public static final RegistryObject<Item> AETHER_RING = ITEMS.register("aether_ring", ArtifactItem::new);
    public static final RegistryObject<Item> SHADOW_BAND = ITEMS.register("shadow_band", ArtifactItem::new);
    public static final RegistryObject<Item> SOUL_GEM = ITEMS.register("soul_gem", ArtifactItem::new);
    public static final RegistryObject<Item> HOLY_CREST = ITEMS.register("holy_crest", ArtifactItem::new);
    public static final RegistryObject<Item> DARK_AMULET = ITEMS.register("dark_amulet", ArtifactItem::new);
    public static final RegistryObject<Item> EQUINOX_CROWN = ITEMS.register("equinox_crown", ArtifactItem::new);
    public static final RegistryObject<Item> TITAN_CORE = ITEMS.register("titan_core", ArtifactItem::new);
    public static final RegistryObject<Item> PHANTOM_MIRROR = ITEMS.register("phantom_mirror", ArtifactItem::new);
    public static final RegistryObject<Item> LIGHTNING_ORB = ITEMS.register("lightning_orb", ArtifactItem::new);
    public static final RegistryObject<Item> FROST_CRYSTAL = ITEMS.register("frost_crystal", ArtifactItem::new);

    // Content Sprint: 15 New Relics
    public static final RegistryObject<Item> RELIC_OF_SOL = ITEMS.register("relic_of_sol", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_LUNA = ITEMS.register("relic_of_luna", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_AETHER = ITEMS.register("relic_of_aether", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_ABYSS = ITEMS.register("relic_of_abyss", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_TIME = ITEMS.register("relic_of_time", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_WAR = ITEMS.register("relic_of_war", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_PEACE = ITEMS.register("relic_of_peace", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_STORMS = ITEMS.register("relic_of_storms", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_FROST = ITEMS.register("relic_of_frost", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_FLAMES = ITEMS.register("relic_of_flames", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_BLOOD = ITEMS.register("relic_of_blood", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_LIGHTNING = ITEMS.register("relic_of_lightning", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_SHADOWS = ITEMS.register("relic_of_shadows", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_HARMONY = ITEMS.register("relic_of_harmony", RelicItem::new);
    public static final RegistryObject<Item> RELIC_OF_VOID = ITEMS.register("relic_of_void", RelicItem::new);

    // Content Sprint: 10 Legendary Materials
    public static final RegistryObject<Item> SOLAR_ESSENCE = ITEMS.register("solar_essence", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> LUNAR_DUST = ITEMS.register("lunar_dust", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> VOID_SHARD = ITEMS.register("void_shard", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> CELESTIAL_INGOT = ITEMS.register("celestial_ingot", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> ABYSSAL_FORGE_CORE = ITEMS.register("abyssal_forge_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> CHRONO_FRAGMENT = ITEMS.register("chrono_fragment", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> AETHERIC_WEAVE = ITEMS.register("aetheric_weave", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> TITANIUM_PLATE = ITEMS.register("titanium_plate", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SOUL_INFUSED_LEATHER = ITEMS.register("soul_infused_leather", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> PRISMATIC_GEM = ITEMS.register("prismatic_gem", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));

    // Sprint 3.0: Element Charms — each grants one active elemental skill (G / H Curios slots).
    // Rarity follows Design Bible 17 section 3: normal elements are loot-tier, Light and Darkness are boss-exclusive.
    public static final RegistryObject<Item> FIRE_CHARM = ITEMS.register("fire_charm",
            () -> new ElementCharmItem(ElementIds.FIRE, skill("fireball"), Rarity.RARE));
    public static final RegistryObject<Item> WATER_CHARM = ITEMS.register("water_charm",
            () -> new ElementCharmItem(ElementIds.WATER, skill("water_blade"), Rarity.RARE));
    public static final RegistryObject<Item> EARTH_CHARM = ITEMS.register("earth_charm",
            () -> new ElementCharmItem(ElementIds.EARTH, skill("rock_spike"), Rarity.RARE));
    public static final RegistryObject<Item> LIGHTNING_CHARM = ITEMS.register("lightning_charm",
            () -> new ElementCharmItem(ElementIds.LIGHTNING, skill("lightning_strike"), Rarity.RARE));
    public static final RegistryObject<Item> NATURE_CHARM = ITEMS.register("nature_charm",
            () -> new ElementCharmItem(ElementIds.NATURE, skill("thorn_whip"), Rarity.RARE));
    public static final RegistryObject<Item> ICE_CHARM = ITEMS.register("ice_charm",
            () -> new ElementCharmItem(ElementIds.ICE, skill("ice_spear"), Rarity.RARE));
    public static final RegistryObject<Item> LIGHT_CHARM = ITEMS.register("light_charm",
            () -> new ElementCharmItem(ElementIds.LIGHT, skill("radiant_beam"), Rarity.EPIC));
    public static final RegistryObject<Item> DARKNESS_CHARM = ITEMS.register("darkness_charm",
            () -> new ElementCharmItem(ElementIds.DARKNESS, skill("void_burst"), Rarity.EPIC));

    private static ResourceLocation skill(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}