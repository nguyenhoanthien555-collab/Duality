package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.armor.DualityArmorItem;
import com.ember.duality.armor.DualityArmorTier;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class ModItems {

    private static final Map<ResourceLocation, EnumMap<ElementCharmTier, RegistryObject<Item>>> CHARM_VARIANTS = new LinkedHashMap<>();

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

    // ------------------------------------------------------------------
    // The eleven craftable Light / Darkness / Balance weapons.
    //
    // Grouped by alignment and ordered inside each group by tier, because that is the order the recipe
    // ladder and the creative tab both present them in and three orderings of the same eleven items would
    // be three chances for one to drift.
    // ------------------------------------------------------------------

    // Light
    public static final RegistryObject<Item> ASTRAL_FANG =
            ITEMS.register("astral_fang", AstralFangItem::new);
    public static final RegistryObject<Item> STORMCHAIN =
            ITEMS.register("stormchain", StormchainItem::new);
    public static final RegistryObject<Item> LEVIATHAN_FANG =
            ITEMS.register("leviathan_fang", LeviathanFangItem::new);
    public static final RegistryObject<Item> THUNDERHEART =
            ITEMS.register("thunderheart", ThunderheartItem::new);

    // Darkness
    public static final RegistryObject<Item> UMBRAL_EDGE =
            ITEMS.register("umbral_edge", UmbralEdgeItem::new);
    public static final RegistryObject<Item> SOULREAPER =
            ITEMS.register("soulreaper", SoulreaperItem::new);
    public static final RegistryObject<Item> ABYSSAL_CLEAVER =
            ITEMS.register("abyssal_cleaver", AbyssalCleaverItem::new);
    public static final RegistryObject<Item> GODSLAYERS_PRIDE =
            ITEMS.register("godslayers_pride", GodslayersPrideItem::new);

    // Balance
    public static final RegistryObject<Item> EVERGUARD =
            ITEMS.register("everguard", EverguardItem::new);
    public static final RegistryObject<Item> BLOODFIRE_REAVER =
            ITEMS.register("bloodfire_reaver", BloodfireReaverItem::new);
    public static final RegistryObject<Item> VOIDFORGED_AEGIS =
            ITEMS.register("voidforged_aegis", VoidforgedAegisItem::new);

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

    // Gameplay Depth Sprint: Boss Unique Loot
    public static final RegistryObject<Item> WITHERED_HEART =
            ITEMS.register("withered_heart", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> DRAGON_SOUL =
            ITEMS.register("dragon_soul", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> ECHO_CORE =
            ITEMS.register("echo_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // v3.0.0 Warden Dragon Exclusive Endgame Drops & Pipeline Catalysts
    public static final RegistryObject<Item> SOVEREIGN_ECHO_HEART =
            ITEMS.register("sovereign_echo_heart", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> SOVEREIGN_SCALE =
            ITEMS.register("sovereign_scale", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> SOVEREIGN_RESONANCE_RELIC =
            ITEMS.register("sovereign_resonance_relic", RelicItem::new);
    public static final RegistryObject<Item> WARDEN_DRAGON_TROPHY =
            ITEMS.register("warden_dragon_trophy", ArtifactItem::new);
    public static final RegistryObject<Item> ABYSSAL_INGOT =
            ITEMS.register("abyssal_ingot", () -> new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant()));
    public static final RegistryObject<Item> ASTRAL_PRISM =
            ITEMS.register("astral_prism", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> ECLIPSE_WHETSTONE =
            ITEMS.register("eclipse_whetstone", () -> new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant()));
    public static final RegistryObject<Item> DUALITY_CATALYST =
            ITEMS.register("duality_catalyst", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // The Arbiter's remains (doc 09 §13.1) — TRANSCENDENT, one per world, never currency.
    public static final RegistryObject<Item> ARBITERS_FRAGMENT =
            ITEMS.register("arbiters_fragment", () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> MEMORY_OF_THE_FIRST =
            ITEMS.register("memory_of_the_first", MemoryOfTheFirstItem::new);
    public static final RegistryObject<Item> TRANSCENDENT_ESSENCE =
            ITEMS.register("transcendent_essence", TranscendentEssenceItem::new);

    // The hidden hunters' signature materials (C1) — repeatable mid-game drops from the two named
    // duelists, unlike the one-per-world Arbiter trio above. Stackable, band-mirrored rarities:
    // the LEGENDARY hunter's sigil is EPIC, the EPIC hunter's fletching is RARE.
    public static final RegistryObject<Item> DAWNBLADE_SIGIL =
            ITEMS.register("dawnblade_sigil", () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> DUSK_FLETCHING =
            ITEMS.register("dusk_fletching", () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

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

    // Starter artifacts — the COMMON/UNCOMMON/RARE rung of each side. Registered as a block because
    // they are one design: three ladders of three, and the pair below each RARE is what earns it.
    // See ArtifactEffectRegistry's "Starter artifacts" section for why the ladder needed a bottom.
    public static final RegistryObject<Item> DAWN_EMBER = ITEMS.register("dawn_ember", ArtifactItem::new);
    public static final RegistryObject<Item> PILGRIMS_CHARM = ITEMS.register("pilgrims_charm", ArtifactItem::new);
    public static final RegistryObject<Item> RELIQUARY_CANDLE = ITEMS.register("reliquary_candle", ArtifactItem::new);
    public static final RegistryObject<Item> ASHEN_CINDER = ITEMS.register("ashen_cinder", ArtifactItem::new);
    public static final RegistryObject<Item> GRAVE_TOKEN = ITEMS.register("grave_token", ArtifactItem::new);
    public static final RegistryObject<Item> GRAVEWAKE_CENSER = ITEMS.register("gravewake_censer", ArtifactItem::new);
    public static final RegistryObject<Item> TWIN_COIN = ITEMS.register("twin_coin", ArtifactItem::new);
    public static final RegistryObject<Item> EQUINOX_COMPASS = ITEMS.register("equinox_compass", ArtifactItem::new);
    public static final RegistryObject<Item> CONCORD_SEAL = ITEMS.register("concord_seal", ArtifactItem::new);

    // Two second UNCOMMONs for Light and Dark, closing the UNCOMMON artifact row at 2/2/2.
    public static final RegistryObject<Item> SUNBEAD_ROSARY = ITEMS.register("sunbead_rosary", ArtifactItem::new);
    public static final RegistryObject<Item> SEXTONS_FILE = ITEMS.register("sextons_file", ArtifactItem::new);

    // Low-tier relics — the COMMON/UNCOMMON rung below EPIC, three to a side.
    public static final RegistryObject<Item> KINDLED_WICK = ITEMS.register("kindled_wick", RelicItem::new);
    public static final RegistryObject<Item> MORNING_CENSER = ITEMS.register("morning_censer", RelicItem::new);
    public static final RegistryObject<Item> UMBRA_MOTE = ITEMS.register("umbra_mote", RelicItem::new);
    public static final RegistryObject<Item> DIRGE_BELL = ITEMS.register("dirge_bell", RelicItem::new);
    public static final RegistryObject<Item> LEVEL_STONE = ITEMS.register("level_stone", RelicItem::new);
    public static final RegistryObject<Item> WAYFARERS_KNOT = ITEMS.register("wayfarers_knot", RelicItem::new);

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
    public static final RegistryObject<Item> COLOSSUS = ITEMS.register("colossus", RelicItem::new);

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
    public static final RegistryObject<Item> FIRE_CHARM = registerCharmVariants("fire_charm", ElementIds.FIRE, skill("fireball"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> WATER_CHARM = registerCharmVariants("water_charm", ElementIds.WATER, skill("water_blade"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> EARTH_CHARM = registerCharmVariants("earth_charm", ElementIds.EARTH, skill("rock_spike"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> LIGHTNING_CHARM = registerCharmVariants("lightning_charm", ElementIds.LIGHTNING, skill("lightning_strike"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> NATURE_CHARM = registerCharmVariants("nature_charm", ElementIds.NATURE, skill("thorn_whip"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> ICE_CHARM = registerCharmVariants("ice_charm", ElementIds.ICE, skill("ice_spear"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> WIND_CHARM = registerCharmVariants("wind_charm", ElementIds.WIND, skill("wind_blade"), Rarity.RARE).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> LIGHT_CHARM = registerCharmVariants("light_charm", ElementIds.LIGHT, skill("radiant_beam"), Rarity.EPIC).get(ElementCharmTier.BASIC);
    public static final RegistryObject<Item> DARKNESS_CHARM = registerCharmVariants("darkness_charm", ElementIds.DARKNESS, skill("void_burst"), Rarity.EPIC).get(ElementCharmTier.BASIC);

    // Elemental Focus tier 1: Sigils — one per element, the focus above the Charm ladder.
    // Same Curios slot and the same server-side cast path; the advance is in the skill each one casts.
    public static final RegistryObject<Item> INFERNAL_SIGIL = registerSigil("infernal_sigil", ElementIds.FIRE, skill("infernal_sigil"));
    public static final RegistryObject<Item> TIDAL_SIGIL = registerSigil("tidal_sigil", ElementIds.WATER, skill("tidal_sigil"));
    public static final RegistryObject<Item> VERDANT_SIGIL = registerSigil("verdant_sigil", ElementIds.NATURE, skill("verdant_sigil"));
    public static final RegistryObject<Item> STORM_SIGIL = registerSigil("storm_sigil", ElementIds.LIGHTNING, skill("storm_sigil"));
    public static final RegistryObject<Item> FROST_SIGIL = registerSigil("frost_sigil", ElementIds.ICE, skill("frost_sigil"));
    public static final RegistryObject<Item> SEISMIC_SIGIL = registerSigil("seismic_sigil", ElementIds.EARTH, skill("seismic_sigil"));
    public static final RegistryObject<Item> TEMPEST_SIGIL = registerSigil("tempest_sigil", ElementIds.WIND, skill("tempest_sigil"));
    public static final RegistryObject<Item> SOLAR_SIGIL = registerSigil("solar_sigil", ElementIds.LIGHT, skill("solar_sigil"));
    public static final RegistryObject<Item> ABYSSAL_SIGIL = registerSigil("abyssal_sigil", ElementIds.DARKNESS, skill("abyssal_sigil"));

    // Elemental Focus tier 2: Rituals — one per element, the focus above a Sigil.
    // Deliberately not a new item class, a new slot or a new tier ladder: a Ritual is a Sigil-shaped
    // focus whose skill happens to be a channelled Ritual, so it rides the exact same Curios slot and
    // the exact same server-side cast path. All of the advance lives in the skill and its circle.
    public static final RegistryObject<Item> INFERNAL_RITUAL = registerSigil("infernal_ritual", ElementIds.FIRE, skill("infernal_ritual"));
    public static final RegistryObject<Item> TIDAL_RITUAL = registerSigil("tidal_ritual", ElementIds.WATER, skill("tidal_ritual"));
    public static final RegistryObject<Item> VERDANT_RITUAL = registerSigil("verdant_ritual", ElementIds.NATURE, skill("verdant_ritual"));
    public static final RegistryObject<Item> STORM_RITUAL = registerSigil("storm_ritual", ElementIds.LIGHTNING, skill("storm_ritual"));
    public static final RegistryObject<Item> FROST_RITUAL = registerSigil("frost_ritual", ElementIds.ICE, skill("frost_ritual"));
    public static final RegistryObject<Item> SEISMIC_RITUAL = registerSigil("seismic_ritual", ElementIds.EARTH, skill("seismic_ritual"));
    public static final RegistryObject<Item> TEMPEST_RITUAL = registerSigil("tempest_ritual", ElementIds.WIND, skill("tempest_ritual"));
    public static final RegistryObject<Item> SOLAR_RITUAL = registerSigil("solar_ritual", ElementIds.LIGHT, skill("solar_ritual"));
    public static final RegistryObject<Item> ABYSSAL_RITUAL = registerSigil("abyssal_ritual", ElementIds.DARKNESS, skill("abyssal_ritual"));

    /**
     * Registers one Sigil or Ritual focus. Not folded into {@link #registerCharmVariants} on purpose:
     * neither tier has a tier ladder of its own, and both must stay out of {@code CHARM_VARIANTS} so the
     * Charm upgrade recipe cannot walk one onto a Charm variant.
     */
    private static RegistryObject<Item> registerSigil(String name, ResourceLocation elementId, ResourceLocation skillId) {
        return ITEMS.register(name,
                () -> new ElementSigilItem(elementId, skillId, Rarity.EPIC, "item.duality." + name));
    }

    // The Primordial Trident: nine Aspects, ONE item class. The item id is the Aspect identity
    // (duality:water_trident ... duality:wind_trident), and the registration order is the Aspect
    // registry's order, so Water — the reference implementation — leads. Phase 3 implements only
    // Water's behaviour; the other eight are architecture-ready registrations whose items exist so
    // that ids, lang keys, textures and creative-tab slots are already correct the day they arrive.
    private static final Map<com.ember.duality.trident.TridentAspect, RegistryObject<Item>> TRIDENTS = new LinkedHashMap<>();

    private static RegistryObject<Item> registerTrident(com.ember.duality.trident.TridentAspect aspect) {
        RegistryObject<Item> registered = ITEMS.register(aspect.itemId().getPath(),
                () -> new com.ember.duality.trident.PrimordialTridentItem(aspect, new Item.Properties()
                        .stacksTo(1).durability(1561).rarity(Rarity.EPIC).fireResistant()));
        TRIDENTS.put(aspect, registered);
        return registered;
    }

    public static final RegistryObject<Item> WATER_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.WATER);
    public static final RegistryObject<Item> FIRE_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.FIRE);
    public static final RegistryObject<Item> EARTH_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.EARTH);
    public static final RegistryObject<Item> LIGHTNING_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.LIGHTNING);
    public static final RegistryObject<Item> ICE_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.ICE);
    public static final RegistryObject<Item> NATURE_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.NATURE);
    public static final RegistryObject<Item> LIGHT_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.LIGHT);
    public static final RegistryObject<Item> DARKNESS_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.DARKNESS);
    public static final RegistryObject<Item> WIND_TRIDENT =
            registerTrident(com.ember.duality.trident.TridentAspectRegistry.WIND);

    /** The nine trident items, Aspect-registry order. */
    public static Collection<RegistryObject<Item>> tridents() {
        return java.util.Collections.unmodifiableCollection(TRIDENTS.values());
    }

    // The Secret Saber — the independent secret weapon (see the com.ember.duality.saber package).
    // One item id, two tiers on stack NBT (GREEN as found, BLACK after the hidden upgrade): the
    // variants share rig, hilt and idle clip by design, so they share one registration. Not
    // part of the trident map, not part of any Charm ladder — it is deliberately outside every
    // family. Rarity is stack-derived (see SecretSaberItem#getRarity), so nothing is set here.
    public static final RegistryObject<Item> SECRET_SABER =
            ITEMS.register("secret_saber", () -> new com.ember.duality.saber.SecretSaberItem(new Item.Properties()));

    // ===== v4.0.0 — Dawn & Equinox Expansion Items =====
    public static final RegistryObject<Item> EQUINOX_FORGE =
            ITEMS.register("equinox_forge", () -> new com.ember.duality.forge.EquinoxForgeBlockItem(ModBlocks.EQUINOX_FORGE.get()));

    public static final RegistryObject<Item> EQUINOX_STAFF_SCYTHE =
            ITEMS.register("equinox_staff_scythe", com.ember.duality.staffscythe.EquinoxStaffScytheItem::new);

    public static final RegistryObject<Item> SOLARIEL_FEATHER =
            ITEMS.register("solariel_feather", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> GILDED_ARMILLARY_CORE =
            ITEMS.register("gilded_armillary_core", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> EQUINOX_HEART =
            ITEMS.register("equinox_heart", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> ARBITER_HALO_RELIC =
            ITEMS.register("arbiter_halo_relic", RelicItem::new);
    public static final RegistryObject<Item> DAWN_SERAPH_TROPHY =
            ITEMS.register("dawn_seraph_trophy", ArtifactItem::new);

    // ===== v4.5.0 — Mana, Regen & Anti-Interrupt Artifacts/Relics (Strict Tiered Acquisition) =====
    // Low/Common Tier (craftable + chest loot)
    public static final RegistryObject<Item> AETHER_VESSEL =
            ITEMS.register("aether_vessel", ArtifactItem::new);
    public static final RegistryObject<Item> SOLAR_ASTROLABE_SHARD =
            ITEMS.register("solar_astrolabe_shard", ArtifactItem::new);
    public static final RegistryObject<Item> UMBRAL_PHYLACTERY =
            ITEMS.register("umbral_phylactery", ArtifactItem::new);
    // High & Apex Tier (High-Tier Boss Drops ONLY — never craftable, never in common chests)
    public static final RegistryObject<Item> SERAPHIC_CHOIR_CHALICE =
            ITEMS.register("seraphic_choir_chalice", RelicItem::new);
    public static final RegistryObject<Item> ABYSSAL_BLOOD_CHALICE =
            ITEMS.register("abyssal_blood_chalice", RelicItem::new);
    public static final RegistryObject<Item> IRONWILL_MEDALLION =
            ITEMS.register("ironwill_medallion", ArtifactItem::new);
    public static final RegistryObject<Item> GILDED_ZENITH_SIGNET =
            ITEMS.register("gilded_zenith_signet", RelicItem::new);
    public static final RegistryObject<Item> WARDENS_SUNDERED_IDOL =
            ITEMS.register("wardens_sundered_idol", RelicItem::new);
    public static final RegistryObject<Item> COVENANT_OF_TWO_SKIES =
            ITEMS.register("covenant_of_two_skies", RelicItem::new);

    public static final RegistryObject<Item> PURIFYING_WHETSTONE =
            ITEMS.register("purifying_whetstone", com.ember.duality.imbue.PurifyingWhetstoneItem::new);

    public static final RegistryObject<Item> FIRE_OIL = ITEMS.register("fire_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.FIRE));
    public static final RegistryObject<Item> WATER_OIL = ITEMS.register("water_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.WATER));
    public static final RegistryObject<Item> ICE_OIL = ITEMS.register("ice_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.ICE));
    public static final RegistryObject<Item> LIGHTNING_OIL = ITEMS.register("lightning_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.LIGHTNING));
    public static final RegistryObject<Item> EARTH_OIL = ITEMS.register("earth_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.EARTH));
    public static final RegistryObject<Item> NATURE_OIL = ITEMS.register("nature_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.NATURE));
    public static final RegistryObject<Item> WIND_OIL = ITEMS.register("wind_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.WIND));
    public static final RegistryObject<Item> LIGHT_OIL = ITEMS.register("light_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.LIGHT));
    public static final RegistryObject<Item> DARKNESS_OIL = ITEMS.register("darkness_oil", () -> new com.ember.duality.imbue.ElementalOilItem(ElementIds.DARKNESS));

    public static final RegistryObject<Item> FIRE_RUNESTONE = ITEMS.register("fire_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.FIRE));
    public static final RegistryObject<Item> WATER_RUNESTONE = ITEMS.register("water_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.WATER));
    public static final RegistryObject<Item> ICE_RUNESTONE = ITEMS.register("ice_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.ICE));
    public static final RegistryObject<Item> LIGHTNING_RUNESTONE = ITEMS.register("lightning_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.LIGHTNING));
    public static final RegistryObject<Item> EARTH_RUNESTONE = ITEMS.register("earth_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.EARTH));
    public static final RegistryObject<Item> NATURE_RUNESTONE = ITEMS.register("nature_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.NATURE));
    public static final RegistryObject<Item> WIND_RUNESTONE = ITEMS.register("wind_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.WIND));
    public static final RegistryObject<Item> LIGHT_RUNESTONE = ITEMS.register("light_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.LIGHT));
    public static final RegistryObject<Item> DARKNESS_RUNESTONE = ITEMS.register("darkness_runestone", () -> new com.ember.duality.imbue.ElementalRunestoneItem(ElementIds.DARKNESS));

    public static final RegistryObject<Item> ELEMENTAL_WISP_SPAWN_EGG = ITEMS.register("elemental_wisp_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ELEMENTAL_WISP, 0x3BA6FF, 0xFFE37A, new Item.Properties()));
    public static final RegistryObject<Item> UMBRAL_STALKER_SPAWN_EGG = ITEMS.register("umbral_stalker_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.UMBRAL_STALKER, 0x1A1028, 0xA855F7, new Item.Properties()));
    public static final RegistryObject<Item> SOLAR_SENTINEL_SPAWN_EGG = ITEMS.register("solar_sentinel_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SOLAR_SENTINEL, 0xEDE5D2, 0xF5B942, new Item.Properties()));
    public static final RegistryObject<Item> ASTRAL_ACOLYTE_SPAWN_EGG = ITEMS.register("astral_acolyte_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ASTRAL_ACOLYTE, 0xF5EBD4, 0xFFD966, new Item.Properties()));

    // ===== Wave 3 — Committed Anime Skill Tree =====
    public static final RegistryObject<Item> REINCARNATION_SEAL =
            ITEMS.register("reincarnation_seal", com.ember.duality.skilltree.ReincarnationSealItem::new);

    // ===== Wave 4 — Equinox Tempering & Mythic Ascension Rematch =====
    public static final RegistryObject<Item> ASTRAL_TEMPERING_CORE =
            ITEMS.register("astral_tempering_core", com.ember.duality.forge.tempering.AstralTemperingCoreItem::new);
    public static final RegistryObject<Item> ASCENSION_CATALYST =
            ITEMS.register("ascension_catalyst", com.ember.duality.boss.ascension.AscensionCatalystItem::new);

    private static EnumMap<ElementCharmTier, RegistryObject<Item>> registerCharmVariants(
            String baseName, ResourceLocation elementId, ResourceLocation skillId, Rarity baseRarity) {
        EnumMap<ElementCharmTier, RegistryObject<Item>> variants = new EnumMap<>(ElementCharmTier.class);
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            variants.put(tier, ITEMS.register(charmItemName(baseName, tier),
                    () -> new ElementCharmItem(elementId, skillId, rarityFor(tier, baseRarity), tier)));
        }
        CHARM_VARIANTS.put(elementId, variants);
        return variants;
    }

    /**
     * Registry path for one rung of a Charm ladder.
     *
     * <p>The Basic rung keeps the bare {@code <element>_charm} id it has always had: it is the id that
     * loot tables, recipes, the Curios tag and every existing world's saved stacks name, and renaming it
     * would silently delete Charms out of inventories on upgrade. The four rungs above it are prefixed
     * with their own tier word, so the id reads as element plus rung with no ambiguity.
     */
    private static String charmItemName(String baseName, ElementCharmTier tier) {
        return switch (tier) {
            case BASIC -> baseName;
            case IMPROVED -> "improved_" + baseName;
            case ADVANCED -> "advanced_" + baseName;
            case SUPERIOR -> "superior_" + baseName;
            case MASTERWORK -> "masterwork_" + baseName;
        };
    }

    private static Rarity rarityFor(ElementCharmTier tier, Rarity baseRarity) {
        if (baseRarity == Rarity.EPIC) return Rarity.EPIC;
        return tier.ordinal() >= ElementCharmTier.SUPERIOR.ordinal() ? Rarity.EPIC : Rarity.RARE;
    }

    /**
     * Returns the next registered variant for a Charm, or null when it is already masterwork.
     *
     * <p>The identity check is what keeps the Charm upgrade ladder closed. Only the nine tier ladders
     * built by {@link #registerCharmVariants} are upgradeable; anything else that is a
     * {@link ElementCharmItem} by inheritance — a Sigil, or any later tier that reuses the class for
     * its cast path — matches its element but is not the ladder entry for its tier, and upgrading it
     * would silently hand back a Charm of a different line.
     */
    public static Item getNextCharmVariant(Item current) {
        if (!(current instanceof ElementCharmItem charm) || charm.getTier().next() == null) return null;
        EnumMap<ElementCharmTier, RegistryObject<Item>> variants = CHARM_VARIANTS.get(charm.getElementId());
        if (variants == null) return null;
        RegistryObject<Item> self = variants.get(charm.getTier());
        if (self == null || !self.isPresent() || self.get() != current) return null;
        RegistryObject<Item> next = variants.get(charm.getTier().next());
        return next == null ? null : next.get();
    }

    /**
     * Every registered Charm variant, element by element and tier by tier.
     *
     * <p>Exists so the Creative Tab does not have to name forty-five fields it would have to be edited
     * again for whenever a tier or an element is added — the nine {@code *_CHARM} constants only expose
     * the {@code BASIC} rung of each ladder, which is why the advanced tiers were absent from the tab
     * despite being registered. Iteration order is element registration order, then tier order, because
     * {@link #CHARM_VARIANTS} is a {@link LinkedHashMap} of {@link EnumMap}s.
     */
    public static java.util.List<RegistryObject<Item>> allCharmVariants() {
        java.util.List<RegistryObject<Item>> out = new java.util.ArrayList<>();
        for (EnumMap<ElementCharmTier, RegistryObject<Item>> variants : CHARM_VARIANTS.values()) {
            out.addAll(variants.values());
        }
        return out;
    }

    /**
     * The registered variant of an element's Charm ladder at one tier, or null when unregistered.
     *
     * <p>Reads the same ladder the upgrade recipe walks, so the Sigil craft recipe and the tests agree
     * with {@link #getNextCharmVariant} on what "the Masterwork Fire Charm" is.
     */
    public static Item getCharmVariant(ResourceLocation elementId, ElementCharmTier tier) {
        if (elementId == null || tier == null) return null;
        EnumMap<ElementCharmTier, RegistryObject<Item>> variants = CHARM_VARIANTS.get(elementId);
        if (variants == null) return null;
        RegistryObject<Item> variant = variants.get(tier);
        return variant == null || !variant.isPresent() ? null : variant.get();
    }

    private static ResourceLocation skill(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }

    // ===== Duality armour =====

    /**
     * Every registered armour piece, tier by tier and slot by slot.
     *
     * <p>Registered from a loop rather than as forty-four named constants, for the same reason
     * {@link #CHARM_VARIANTS} exists: the whole family is derived from one table — the tier list in
     * {@link DualityArmorTier} — and a second hand-maintained list of it could only ever drift. Recipes
     * name pieces by registry id, so nothing outside this class needs a field per piece.
     */
    private static final Map<DualityArmorTier, EnumMap<ArmorItem.Type, RegistryObject<Item>>> ARMOR_PIECES =
            new LinkedHashMap<>();

    static {
        // Ladder order, so the Creative Tab lists armour in progression order rather than alphabetically.
        for (DualityArmorTier tier : DualityArmorTier.values()) {
            EnumMap<ArmorItem.Type, RegistryObject<Item>> pieces = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                pieces.put(type, ITEMS.register(armorItemName(tier, type),
                        () -> new DualityArmorItem(tier, type)));
            }
            ARMOR_PIECES.put(tier, pieces);
        }
    }

    /** Registry path for one armour piece: {@code celestial_helmet}, {@code heavy_unholy_boots}. */
    public static String armorItemName(DualityArmorTier tier, ArmorItem.Type type) {
        return tier.id() + "_" + type.getName();
    }

    /** One registered armour piece, or null when unregistered. */
    public static RegistryObject<Item> getArmorPiece(DualityArmorTier tier, ArmorItem.Type type) {
        if (tier == null || type == null) return null;
        EnumMap<ArmorItem.Type, RegistryObject<Item>> pieces = ARMOR_PIECES.get(tier);
        return pieces == null ? null : pieces.get(type);
    }

    /**
     * Every armour piece in ladder order. Read by the Creative Tab so a new tier appears there the moment
     * it appears in {@link DualityArmorTier}.
     */
    public static java.util.List<RegistryObject<Item>> allArmorPieces() {
        java.util.List<RegistryObject<Item>> out = new java.util.ArrayList<>();
        for (EnumMap<ArmorItem.Type, RegistryObject<Item>> pieces : ARMOR_PIECES.values()) {
            out.addAll(pieces.values());
        }
        return out;
    }

    /**
     * The skill cast by an element's Basic Charm, or null when that element has no ladder registered.
     *
     * <p>{@link #CHARM_VARIANTS} is the only authority in the mod for which skill belongs to which
     * element's Basic Charm, so anything that needs a "Fire Monster casts the Fire Basic Charm spell"
     * mapping has to read it here rather than keep a second table that could drift. Skill tags cannot
     * substitute: {@code holy_nova} and {@code shadow_bolt} carry no element tag yet are not Charm skills,
     * while {@code radiant_beam} and {@code void_burst} are, so tags do not separate the two sets.
     *
     * <p>Guarded on {@link RegistryObject#isPresent()} so it is safe to call before item registration has
     * run and in a headless test, where it returns null instead of throwing.
     */
    public static ResourceLocation getBasicCharmSkill(ResourceLocation elementId) {
        if (elementId == null) return null;
        EnumMap<ElementCharmTier, RegistryObject<Item>> variants = CHARM_VARIANTS.get(elementId);
        if (variants == null) return null;
        RegistryObject<Item> base = variants.get(ElementCharmTier.BASIC);
        if (base == null || !base.isPresent()) return null;
        return base.get() instanceof ElementCharmItem charm ? charm.getSkillId() : null;
    }

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
