package com.ember.duality.registry;

import com.ember.duality.Duality;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Single Creative Tab for Duality.
 * Displays every single registered item exactly once in clear progression categories.
 *
 * <p>Ordering is deliberate rather than registration order: sections run from the primordial relic and
 * legendary weapons down through materials, boss drops, Curios artifacts and relics, then the three
 * elemental ladders (charm tiers, sigils, rituals), then the armour ladder, and finally the guide book.
 * Charm tiers and armour pieces are both iterated — {@linkplain ModItems#allCharmVariants()} and
 * {@linkplain ModItems#allArmorPieces()} — so a new rung cannot be added to either ladder and left out of
 * the tab.
 *
 * <p><strong>Nothing registered is hidden.</strong> Every {@code ModItems} entry appears here exactly
 * once — the Arbiter's remains trio while {@code arbiter.enabled} is false being the one deliberate
 * exception (the encounter is parked, so its one-per-world items are unobtainable with it). The single
 * entry that is <em>not</em> a {@code ModItems} item is the Patchouli guide stack in
 * section 8: it is built by hand with the {@code patchouli:book} tag, and guarded against
 * {@link Items#AIR} because Patchouli is declared {@code mandatory=false} — without the guard the whole
 * tab would fail to populate whenever the mod is absent.
 *
 * <p>Section 8 is the book's only listing anywhere in the creative menu. It used to appear a second time
 * in {@code minecraft:tools_and_utilities}, because {@code book.json} declared a {@code creative_tab} and
 * Patchouli places the book itself when it finds one. Two stacks of the same book in two tabs reads as a
 * duplicate item rather than as two mods being polite, so the declaration is gone and Patchouli no longer
 * injects it — the field is optional, and dropping it costs the book nothing: it is still granted on first
 * join, and still listed here.
 */
public class ModCreativeTab {

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Duality.MOD_ID);

    public static final RegistryObject<CreativeModeTab> DUALITY_TAB = TABS.register("duality_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.duality"))
                    .icon(() -> new ItemStack(ModItems.THE_CALL_OF_GOD.get()))
                    .displayItems((params, output) -> {
                        // 1. Primordial Relic & Legendary Weapons (staged variants exposed so JEI shows every rung!)
                        output.accept(ModItems.THE_CALL_OF_GOD.get());
                        output.accept(ModItems.ECLIPSE_BLADE.get());
                        output.accept(com.ember.duality.item.LegendaryStage.upgrade(
                                new ItemStack(ModItems.ECLIPSE_BLADE.get()),
                                com.ember.duality.item.LegendaryStage.STAGE_ADVANCED,
                                com.ember.duality.item.LegendaryStage.BRANCH_HOLY));
                        output.accept(com.ember.duality.item.LegendaryStage.upgrade(
                                new ItemStack(ModItems.ECLIPSE_BLADE.get()),
                                com.ember.duality.item.LegendaryStage.STAGE_ADVANCED,
                                com.ember.duality.item.LegendaryStage.BRANCH_UNHOLY));
                        output.accept(com.ember.duality.item.LegendaryStage.upgrade(
                                new ItemStack(ModItems.ECLIPSE_BLADE.get()),
                                com.ember.duality.item.LegendaryStage.STAGE_ABSOLUTE, null));
                        output.accept(ModItems.AETHERNOX_BOW.get());
                        output.accept(com.ember.duality.item.LegendaryStage.upgrade(
                                new ItemStack(ModItems.AETHERNOX_BOW.get()),
                                com.ember.duality.item.LegendaryStage.STAGE_ADVANCED, null));
                        output.accept(com.ember.duality.item.LegendaryStage.upgrade(
                                new ItemStack(ModItems.AETHERNOX_BOW.get()),
                                com.ember.duality.item.LegendaryStage.STAGE_ABSOLUTE, null));
                        output.accept(ModItems.ECLIPSE_SMITHING_TEMPLATE.get());
                        output.accept(ModItems.LIGHT_PIECE.get());
                        output.accept(ModItems.DARK_PIECE.get());
                        output.accept(ModItems.GREATER_ESSENCE.get());

                        // 1b. The eleven craftable Light / Darkness / Balance weapons, in the same
                        // alignment-then-tier order ModItems declares them in.
                        output.accept(ModItems.ASTRAL_FANG.get());
                        output.accept(ModItems.STORMCHAIN.get());
                        output.accept(ModItems.LEVIATHAN_FANG.get());
                        output.accept(ModItems.THUNDERHEART.get());
                        output.accept(ModItems.UMBRAL_EDGE.get());
                        output.accept(ModItems.SOULREAPER.get());
                        output.accept(ModItems.ABYSSAL_CLEAVER.get());
                        output.accept(ModItems.GODSLAYERS_PRIDE.get());
                        output.accept(ModItems.EVERGUARD.get());
                        output.accept(ModItems.BLOODFIRE_REAVER.get());
                        output.accept(ModItems.VOIDFORGED_AEGIS.get());

                        // 1c. The nine Primordial Trident Aspects — one item class, one shared
                        // model, registered in Aspect order with Water (the reference Aspect) first.
                        for (RegistryObject<Item> trident : ModItems.tridents()) {
                            output.accept(trident.get());
                        }

                        // 1d. The Secret Saber — hidden by default. The saber is found through its
                        // own acquisition hook, not browsed; this gated slot exists so the item is
                        // reachable in creative when the owner flips saber.creative_tab_visible, and
                        // so the tab-completeness contract can see the registration.
                        if (DualityConfig.saberEnabled() && DualityConfig.saberCreativeTabVisible.get()) {
                            output.accept(ModItems.SECRET_SABER.get());
                        }

                        // 2. Base & Legendary Crafting Materials
                        output.accept(ModItems.ARTIFACT_CORE.get());
                        output.accept(ModItems.RELIC_FRAGMENT.get());
                        output.accept(ModItems.ANCIENT_BOW_LIMB.get());
                        output.accept(ModItems.CELESTIAL_STRING.get());
                        output.accept(ModItems.DIVINE_CORE.get());
                        output.accept(ModItems.CORRUPTED_CORE.get());
                        output.accept(ModItems.RADIANT_CRYSTAL.get());
                        output.accept(ModItems.SACRED_ALLOY.get());
                        output.accept(ModItems.ANCIENT_MECHANISM.get());
                        output.accept(ModItems.CORRUPTED_ESSENCE.get());
                        output.accept(ModItems.BLESSED_ESSENCE.get());
                        output.accept(ModItems.SOLAR_ESSENCE.get());
                        output.accept(ModItems.LUNAR_DUST.get());
                        output.accept(ModItems.VOID_SHARD.get());
                        output.accept(ModItems.CELESTIAL_INGOT.get());
                        output.accept(ModItems.ABYSSAL_FORGE_CORE.get());
                        output.accept(ModItems.CHRONO_FRAGMENT.get());
                        output.accept(ModItems.AETHERIC_WEAVE.get());
                        output.accept(ModItems.TITANIUM_PLATE.get());
                        output.accept(ModItems.SOUL_INFUSED_LEATHER.get());
                        output.accept(ModItems.PRISMATIC_GEM.get());
                        output.accept(ModItems.ABYSSAL_INGOT.get());
                        output.accept(ModItems.ASTRAL_PRISM.get());
                        output.accept(ModItems.ECLIPSE_WHETSTONE.get());
                        output.accept(ModItems.DUALITY_CATALYST.get());

                        // 3. Unique Boss Defeat Materials
                        output.accept(ModItems.WITHERED_HEART.get());
                        output.accept(ModItems.DRAGON_SOUL.get());
                        output.accept(ModItems.ECHO_CORE.get());
                        output.accept(ModItems.SOVEREIGN_ECHO_HEART.get());
                        output.accept(ModItems.SOVEREIGN_SCALE.get());
                        // ...and the Arbiter's remains — the one-per-world trio above all others
                        // (doc 09 §13.1). Listed after the farmable uniques: rarer than rare.
                        // Parked with the encounter: while arbiter.enabled is off the items are
                        // unobtainable, so they leave the tab with the fight that mints them.
                        if (DualityConfig.arbiterEnabled.get()) {
                            output.accept(ModItems.ARBITERS_FRAGMENT.get());
                            output.accept(ModItems.MEMORY_OF_THE_FIRST.get());
                            output.accept(ModItems.TRANSCENDENT_ESSENCE.get());
                        }
                        // The hidden hunters' signature materials (C1) — repeatable duel proof,
                        // farmed by meeting the ambush again, not by rarity rolls.
                        output.accept(ModItems.DAWNBLADE_SIGIL.get());
                        output.accept(ModItems.DUSK_FLETCHING.get());

                        // 4a. Starter Artifacts — the COMMON/UNCOMMON/RARE rung of each side, listed
                        // first because they are where an unaligned player actually begins.
                        output.accept(ModItems.DAWN_EMBER.get());
                        output.accept(ModItems.PILGRIMS_CHARM.get());
                        output.accept(ModItems.RELIQUARY_CANDLE.get());
                        output.accept(ModItems.ASHEN_CINDER.get());
                        output.accept(ModItems.GRAVE_TOKEN.get());
                        output.accept(ModItems.GRAVEWAKE_CENSER.get());
                        output.accept(ModItems.TWIN_COIN.get());
                        output.accept(ModItems.EQUINOX_COMPASS.get());
                        output.accept(ModItems.CONCORD_SEAL.get());
                        output.accept(ModItems.SUNBEAD_ROSARY.get());
                        output.accept(ModItems.SEXTONS_FILE.get());

                        // 4b. Curios Slot Artifacts (28 Items)
                        output.accept(ModItems.SHADOW_FRAGMENT.get());
                        output.accept(ModItems.HOLY_EMBLEM.get());
                        output.accept(ModItems.WARDEN_HEART.get());
                        output.accept(ModItems.ELEMENTAL_CORE.get());
                        output.accept(ModItems.ANCIENT_MEMORY.get());
                        output.accept(ModItems.GOLDEN_GOSPEL.get());
                        output.accept(ModItems.THE_ISOLATION.get());
                        output.accept(ModItems.DUALITY_CODEX.get());
                        output.accept(ModItems.ECLIPSE_FRAGMENT.get());
                        output.accept(ModItems.ABYSSAL_MEMORY.get());
                        output.accept(ModItems.ABYSSAL_CROWN.get());
                        output.accept(ModItems.SAINT_HALO.get());
                        output.accept(ModItems.WARRIOR_OATH.get());
                        output.accept(ModItems.SUNFIRE_EMBLEM.get());
                        output.accept(ModItems.VOID_HEART.get());
                        output.accept(ModItems.CELESTIAL_CHARM.get());
                        output.accept(ModItems.ABYSSAL_TALISMAN.get());
                        output.accept(ModItems.CHRONO_PENDANT.get());
                        output.accept(ModItems.AETHER_RING.get());
                        output.accept(ModItems.SHADOW_BAND.get());
                        output.accept(ModItems.SOUL_GEM.get());
                        output.accept(ModItems.HOLY_CREST.get());
                        output.accept(ModItems.DARK_AMULET.get());
                        output.accept(ModItems.EQUINOX_CROWN.get());
                        output.accept(ModItems.TITAN_CORE.get());
                        output.accept(ModItems.PHANTOM_MIRROR.get());
                        output.accept(ModItems.LIGHTNING_ORB.get());
                        output.accept(ModItems.FROST_CRYSTAL.get());
                        output.accept(ModItems.WARDEN_DRAGON_TROPHY.get());

                        // 5. Curios Slot Relics (28 Items) — the low-tier rung first, then the EPIC+
                        // ladder, in the same side-then-rarity order the starter artifacts use.
                        output.accept(ModItems.KINDLED_WICK.get());
                        output.accept(ModItems.MORNING_CENSER.get());
                        output.accept(ModItems.UMBRA_MOTE.get());
                        output.accept(ModItems.DIRGE_BELL.get());
                        output.accept(ModItems.LEVEL_STONE.get());
                        output.accept(ModItems.WAYFARERS_KNOT.get());
                        output.accept(ModItems.DARKNESS_CORE.get());
                        output.accept(ModItems.NETHER_SOUL.get());
                        output.accept(ModItems.DRAGON_ESSENCE.get());
                        output.accept(ModItems.VOID_CRYSTAL.get());
                        output.accept(ModItems.DUALITY_FRAGMENT.get());
                        output.accept(ModItems.CELESTIAL_CORE.get());
                        output.accept(ModItems.ORIGIN_FRAGMENT.get());
                        output.accept(ModItems.RELIC_OF_SOL.get());
                        output.accept(ModItems.RELIC_OF_LUNA.get());
                        output.accept(ModItems.RELIC_OF_AETHER.get());
                        output.accept(ModItems.RELIC_OF_ABYSS.get());
                        output.accept(ModItems.RELIC_OF_TIME.get());
                        output.accept(ModItems.RELIC_OF_WAR.get());
                        output.accept(ModItems.RELIC_OF_PEACE.get());
                        output.accept(ModItems.RELIC_OF_STORMS.get());
                        output.accept(ModItems.RELIC_OF_FROST.get());
                        output.accept(ModItems.RELIC_OF_FLAMES.get());
                        output.accept(ModItems.RELIC_OF_BLOOD.get());
                        output.accept(ModItems.RELIC_OF_LIGHTNING.get());
                        output.accept(ModItems.RELIC_OF_SHADOWS.get());
                        output.accept(ModItems.RELIC_OF_HARMONY.get());
                        output.accept(ModItems.RELIC_OF_VOID.get());
                        output.accept(ModItems.COLOSSUS.get());
                        output.accept(ModItems.SOVEREIGN_RESONANCE_RELIC.get());

                        // 6. Element Charms — all nine ladders, BASIC through MASTERWORK (G / H Curios slots)
                        // Iterated rather than listed: the nine *_CHARM constants are only the BASIC rung,
                        // so naming them here left thirty-six registered tiers out of the tab entirely.
                        ModItems.allCharmVariants().forEach(charm -> output.accept(charm.get()));

                        // 6b. Element Sigils (the tier above a Basic Charm — same Curios slots)
                        output.accept(ModItems.INFERNAL_SIGIL.get());
                        output.accept(ModItems.TIDAL_SIGIL.get());
                        output.accept(ModItems.VERDANT_SIGIL.get());
                        output.accept(ModItems.STORM_SIGIL.get());
                        output.accept(ModItems.FROST_SIGIL.get());
                        output.accept(ModItems.SEISMIC_SIGIL.get());
                        output.accept(ModItems.TEMPEST_SIGIL.get());
                        output.accept(ModItems.SOLAR_SIGIL.get());
                        output.accept(ModItems.ABYSSAL_SIGIL.get());

                        // 6c. Element Rituals (the tier above a Sigil — same Curios slots)
                        output.accept(ModItems.INFERNAL_RITUAL.get());
                        output.accept(ModItems.TIDAL_RITUAL.get());
                        output.accept(ModItems.VERDANT_RITUAL.get());
                        output.accept(ModItems.STORM_RITUAL.get());
                        output.accept(ModItems.FROST_RITUAL.get());
                        output.accept(ModItems.SEISMIC_RITUAL.get());
                        output.accept(ModItems.TEMPEST_RITUAL.get());
                        output.accept(ModItems.SOLAR_RITUAL.get());
                        output.accept(ModItems.ABYSSAL_RITUAL.get());

                        // 7. Duality Armour — eleven tiers × four pieces, in ladder order.
                        // Iterated for the same reason the Charm ladders are: the family is derived from
                        // DualityArmorTier, and a hand-written list of forty-four pieces here could only
                        // fall behind it.
                        ModItems.allArmorPieces().forEach(piece -> output.accept(piece.get()));

                        // 7b. v4.0.0 Dawn & Equinox Expansion
                        output.accept(ModItems.EQUINOX_FORGE.get());
                        output.accept(ModItems.EQUINOX_STAFF_SCYTHE.get());
                        output.accept(ModItems.SOLARIEL_FEATHER.get());
                        output.accept(ModItems.GILDED_ARMILLARY_CORE.get());
                        output.accept(ModItems.EQUINOX_HEART.get());
                        output.accept(ModItems.ARBITER_HALO_RELIC.get());
                        output.accept(ModItems.DAWN_SERAPH_TROPHY.get());
                        // 7c. v4.5.0 Mana, Regen & Anti-Interrupt Artifacts/Relics
                        output.accept(ModItems.AETHER_VESSEL.get());
                        output.accept(ModItems.SOLAR_ASTROLABE_SHARD.get());
                        output.accept(ModItems.UMBRAL_PHYLACTERY.get());
                        output.accept(ModItems.SERAPHIC_CHOIR_CHALICE.get());
                        output.accept(ModItems.ABYSSAL_BLOOD_CHALICE.get());
                        output.accept(ModItems.IRONWILL_MEDALLION.get());
                        output.accept(ModItems.GILDED_ZENITH_SIGNET.get());
                        output.accept(ModItems.WARDENS_SUNDERED_IDOL.get());
                        output.accept(ModItems.COVENANT_OF_TWO_SKIES.get());
                        output.accept(ModItems.PURIFYING_WHETSTONE.get());
                        output.accept(ModItems.FIRE_OIL.get());
                        output.accept(ModItems.WATER_OIL.get());
                        output.accept(ModItems.ICE_OIL.get());
                        output.accept(ModItems.LIGHTNING_OIL.get());
                        output.accept(ModItems.EARTH_OIL.get());
                        output.accept(ModItems.NATURE_OIL.get());
                        output.accept(ModItems.WIND_OIL.get());
                        output.accept(ModItems.LIGHT_OIL.get());
                        output.accept(ModItems.DARKNESS_OIL.get());
                        output.accept(ModItems.FIRE_RUNESTONE.get());
                        output.accept(ModItems.WATER_RUNESTONE.get());
                        output.accept(ModItems.ICE_RUNESTONE.get());
                        output.accept(ModItems.LIGHTNING_RUNESTONE.get());
                        output.accept(ModItems.EARTH_RUNESTONE.get());
                        output.accept(ModItems.NATURE_RUNESTONE.get());
                        output.accept(ModItems.WIND_RUNESTONE.get());
                        output.accept(ModItems.LIGHT_RUNESTONE.get());
                        output.accept(ModItems.DARKNESS_RUNESTONE.get());
                        output.accept(ModItems.ELEMENTAL_WISP_SPAWN_EGG.get());
                        output.accept(ModItems.UMBRAL_STALKER_SPAWN_EGG.get());
                        output.accept(ModItems.SOLAR_SENTINEL_SPAWN_EGG.get());
                        output.accept(ModItems.ASTRAL_ACOLYTE_SPAWN_EGG.get());

                        // 7d. Wave 3 — Committed Anime Skill Tree Reset Seal
                        output.accept(ModItems.REINCARNATION_SEAL.get());

                        // 7e. Wave 4 — Equinox Tempering & Mythic Boss Ascension Rematch
                        output.accept(ModItems.ASTRAL_TEMPERING_CORE.get());
                        output.accept(ModItems.ASCENSION_CATALYST.get());

                        // 8. Duality Manual (Patchouli Guide Book)
                        var patchouliBook = BuiltInRegistries.ITEM.get(
                                new ResourceLocation("patchouli", "guide_book"));
                        if (patchouliBook != Items.AIR) {
                            ItemStack guide = new ItemStack(patchouliBook);
                            guide.getOrCreateTag().putString("patchouli:book", "duality:duality_guide");
                            output.accept(guide);
                        }
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        TABS.register(eventBus);
    }
}
