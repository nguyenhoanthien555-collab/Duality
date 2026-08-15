package com.ember.duality.registry;

import com.ember.duality.Duality;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Single Creative Tab for Duality.
 * Displays every single registered item exactly once in clear progression categories.
 */
public class ModCreativeTab {

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Duality.MOD_ID);

    public static final RegistryObject<CreativeModeTab> DUALITY_TAB = TABS.register("duality_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.duality"))
                    .icon(() -> new ItemStack(ModItems.THE_CALL_OF_GOD.get()))
                    .displayItems((params, output) -> {
                        // 1. Primordial Relic & Legendary Weapons
                        output.accept(ModItems.THE_CALL_OF_GOD.get());
                        output.accept(ModItems.ECLIPSE_BLADE.get());
                        output.accept(ModItems.AETHERNOX_BOW.get());
                        output.accept(ModItems.ECLIPSE_SMITHING_TEMPLATE.get());
                        output.accept(ModItems.LIGHT_PIECE.get());
                        output.accept(ModItems.DARK_PIECE.get());
                        output.accept(ModItems.GREATER_ESSENCE.get());
                        output.accept(ModItems.VIAL_OF_TWILIGHT.get());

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

                        // 3. Unique Boss Defeat Materials
                        output.accept(ModItems.WITHERED_HEART.get());
                        output.accept(ModItems.DRAGON_SOUL.get());
                        output.accept(ModItems.ECHO_CORE.get());

                        // 4. Curios Slot Artifacts (25 Items)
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

                        // 5. Curios Slot Relics (22 Items)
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

                        // 6. Element Charms (active skills — G / H Curios slots)
                        output.accept(ModItems.FIRE_CHARM.get());
                        output.accept(ModItems.WATER_CHARM.get());
                        output.accept(ModItems.EARTH_CHARM.get());
                        output.accept(ModItems.LIGHTNING_CHARM.get());
                        output.accept(ModItems.NATURE_CHARM.get());
                        output.accept(ModItems.ICE_CHARM.get());
                        output.accept(ModItems.WIND_CHARM.get());
                        output.accept(ModItems.LIGHT_CHARM.get());
                        output.accept(ModItems.DARKNESS_CHARM.get());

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

                        // 7. Duality Manual (Patchouli Guide Book)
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
