package com.ember.duality.equipment;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Duality's rarity ladder, which extends past vanilla's four tiers.
 *
 * <p>Profiles declare rarity as a string; this enum is the one place that string is interpreted.
 * Previously the item classes hardcoded a single vanilla {@link Rarity} in their constructor, so a
 * LEGENDARY or MYTHIC profile displayed identically to an EPIC one and the profile field was dead
 * data.
 *
 * <p>Vanilla's {@code Rarity} is an extensible enum, but extending it relies on runtime bytecode
 * transformation. Instead each tier maps to the closest vanilla constant — which is what vanilla and
 * other mods see — while the true tier and its colour are rendered on the tooltip, where Duality
 * controls the output.
 */
public enum EquipmentRarity {

    COMMON("Common", ChatFormatting.WHITE, Rarity.COMMON),
    UNCOMMON("Uncommon", ChatFormatting.GREEN, Rarity.UNCOMMON),
    RARE("Rare", ChatFormatting.AQUA, Rarity.RARE),
    EPIC("Epic", ChatFormatting.LIGHT_PURPLE, Rarity.EPIC),
    LEGENDARY("Legendary", ChatFormatting.GOLD, Rarity.EPIC),
    MYTHIC("Mythic", ChatFormatting.RED, Rarity.EPIC);

    private final String label;
    private final ChatFormatting color;
    private final Rarity vanilla;

    EquipmentRarity(String label, ChatFormatting color, Rarity vanilla) {
        this.label = label;
        this.color = color;
        this.vanilla = vanilla;
    }

    public String label() {
        return label;
    }

    public ChatFormatting color() {
        return color;
    }

    /** The closest vanilla tier, used for {@code Item#getRarity} so non-Duality code sees something sane. */
    public Rarity vanilla() {
        return vanilla;
    }

    /**
     * Parses a profile rarity string. Unknown or absent values fall back to {@link #COMMON} rather
     * than throwing, so a typo in content data degrades one tooltip instead of breaking startup.
     */
    @Nonnull
    public static EquipmentRarity fromString(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return COMMON;
        }
        String token = raw.trim().toUpperCase(Locale.ROOT);
        for (EquipmentRarity rarity : values()) {
            if (rarity.name().equals(token)) {
                return rarity;
            }
        }
        return COMMON;
    }
}
