package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Shared identity block for the faction weapons.
 *
 * <p>The weapon classes own their mechanic text, because those lines are driven by each item's real
 * constants. This small common block keeps the presentation consistent: a player can identify the
 * category, Duality tier, and lore affinity before reading the mechanic-specific section. Affinity here
 * is deliberately presentation-only; these weapons do not consult it for use or equip eligibility.</p>
 */
public final class FactionWeaponTooltip {

    /**
     * The category shown on the {@code Type:} line.
     *
     * <p>Presentation only, and centralised here so the label stays one string in one place. The type line
     * is a player-facing claim about how a piece is used, and the Voidforged Aegis is the one faction item
     * whose answer is not "swing it": it extends {@link net.minecraft.world.item.SwordItem} and keeps sword
     * damage, so it reads as a weapon to the code, but it is the only one with a real
     * {@link net.minecraft.world.item.UseAnim#BLOCK} guard and a ward that only pays out while that guard is
     * held. Calling it a Weapon here pointed players away from the half of it that matters.</p>
     */
    public enum ItemType {
        WEAPON("Weapon"),
        SHIELDING("Shielding");

        private final String label;

        ItemType(String label) {
            this.label = label;
        }

        /** The exact text rendered after {@code Type: }. */
        public String label() {
            return label;
        }
    }

    private FactionWeaponTooltip() {
    }

    /** Appends the standard weapon identity block for a single-faction item. */
    public static void appendIdentity(List<Component> tooltip, Affinity affinity, EquipmentRarity rarity) {
        appendIdentity(tooltip, affinity, rarity, ItemType.WEAPON);
    }

    /** Appends the identity block for a single-faction item that presents as something other than a weapon. */
    public static void appendIdentity(List<Component> tooltip, Affinity affinity, EquipmentRarity rarity,
                                      ItemType type) {
        String label;
        String icon;
        ChatFormatting color;
        switch (affinity) {
            case LIGHT -> {
                label = "LIGHT";
                icon = "\u2600";
                color = ChatFormatting.YELLOW;
            }
            case DARK -> {
                label = "DARKNESS";
                icon = "\u263E";
                color = ChatFormatting.DARK_PURPLE;
            }
            case BALANCED -> {
                label = "BALANCE";
                icon = "\u2696";
                color = ChatFormatting.AQUA;
            }
            default -> {
                label = "NEUTRAL";
                icon = "\u2022";
                color = ChatFormatting.GRAY;
            }
        }
        appendIdentity(tooltip, label, icon, color, rarity, type);
    }

    /** Appends the dual Light/Dark identity used by the endgame hybrid weapons. */
    public static void appendDualIdentity(List<Component> tooltip, EquipmentRarity rarity) {
        appendIdentity(tooltip, "LIGHT + DARKNESS", "\u2600 + \u263E", ChatFormatting.LIGHT_PURPLE, rarity,
                ItemType.WEAPON);
    }

    private static void appendIdentity(List<Component> tooltip, String alignment,
                                       String icon, ChatFormatting alignmentColor,
                                       EquipmentRarity rarity, ItemType type) {
        tooltip.add(Component.literal("Type: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(type.label()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
        tooltip.add(Component.literal("Tier: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(rarity.label()).withStyle(rarity.color(), ChatFormatting.BOLD)));
        tooltip.add(Component.literal("Alignment: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(icon + " " + alignment)
                        .withStyle(alignmentColor, ChatFormatting.BOLD)));
        tooltip.add(Component.literal("Cosmetic affinity \u2022 usable by all alignments")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
    }
}
