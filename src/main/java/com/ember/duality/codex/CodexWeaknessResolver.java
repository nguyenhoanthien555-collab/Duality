package com.ember.duality.codex;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.ForgeRegistries;

public final class CodexWeaknessResolver {

    private CodexWeaknessResolver() {}

    public static String getWeakness(String rawId) {
        if (rawId == null || rawId.isEmpty()) return "• Hostile entity; weak to Physical Impact.";

        String idLower = rawId.toLowerCase();

        // Bosses
        if (idLower.contains("dragon") || idLower.contains("wither") || idLower.contains("warden") || idLower.contains("elder_guardian")) {
            return "• Legendary Boss; weak to Perfect Balance Bursts & Equinox Slash.";
        }

        // Nether
        if (idLower.contains("blaze") || idLower.contains("magma_cube") || idLower.contains("ghast") || idLower.contains("piglin")) {
            return "• Nether creature; weak to Frost & Water attacks.";
        }

        // Undead
        if (idLower.contains("zombie") || idLower.contains("skeleton") || idLower.contains("phantom") || idLower.contains("husk") || idLower.contains("stray")) {
            return "• Undead creature; weak to Holy Light & Divine Smite.";
        }

        // Arthropod
        if (idLower.contains("spider") || idLower.contains("silverfish") || idLower.contains("endermite")) {
            return "• Arthropod entity; weak to Fire & Cleaving damage.";
        }

        // Construct / Golem / Armor
        if (idLower.contains("golem") || idLower.contains("shulker")) {
            return "• Armored Construct; weak to Lightning & Physical Impact.";
        }

        // Aquatic
        if (idLower.contains("drowned") || idLower.contains("guardian") || idLower.contains("squid")) {
            return "• Aquatic entity; weak to Lightning & Impaling.";
        }

        // Check Forge EntityType MobCategory fallback
        ResourceLocation loc = ResourceLocation.tryParse(rawId);
        if (loc != null) {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(loc);
            if (type != null) {
                if (type.getCategory() == MobCategory.MONSTER) {
                    return "• Hostile Monster; weak to Physical Impact & Elemental Bursts.";
                }
            }
        }

        return "• Touched by Duality; weak to Physical Impact & Elemental Bursts.";
    }
}
