package com.ember.duality.alignment;

import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Why an item cannot be worn, with the figures behind the answer.
 *
 * <p>The gate used to return a bare string — "Requires at least 24 Light Alignment (Legendary)." or, worse,
 * "Requires balanced alignment." — which told a player they had failed but not by how much or what would fix
 * it. Every rejection now carries its own numbers, so a tooltip can say <i>Dark requirement 8 / current 6 /
 * missing 2</i> and a player can act on it.
 *
 * <p>Two shapes, because there are exactly two ways to fail. {@link Kind#STANCE} is a wrong-build refusal
 * and no amount of grinding fixes it — the wearer has committed to the opposing pole and must change what
 * they wear. {@link Kind#SHORTFALL} is a not-yet refusal with a specific gap.
 *
 * @param kind     which of the two rules refused
 * @param affinity the item's own side
 * @param stance   the wearer's stance at the time; meaningful for {@link Kind#STANCE}
 * @param rarity   the item's rarity; meaningful for {@link Kind#SHORTFALL}
 * @param required the ledger total demanded, or 0 for a stance refusal
 * @param current  the wearer's total in that ledger, or 0 for a stance refusal
 */
public record EquipRejection(@Nonnull Kind kind,
                             @Nonnull Affinity affinity,
                             @Nonnull AlignmentStance stance,
                             @Nullable EquipmentRarity rarity,
                             int required,
                             int current) {

    /** Which rule refused. */
    public enum Kind {
        /** The item's side is inert under the wearer's stance, so wearing it would do nothing. */
        STANCE,
        /** The item's side is active, but its ledger has not reached the rarity's requirement. */
        SHORTFALL
    }

    /** A refusal because the wearer's stance would leave this item inert. */
    @Nonnull
    public static EquipRejection stance(@Nonnull Affinity affinity, @Nonnull AlignmentStance stance) {
        return new EquipRejection(Kind.STANCE, affinity, stance, null, 0, 0);
    }

    /** A refusal because the item's ledger is short of its rarity's requirement. */
    @Nonnull
    public static EquipRejection shortfall(@Nonnull Affinity affinity, @Nonnull EquipmentRarity rarity,
                                          int required, int current) {
        return new EquipRejection(Kind.SHORTFALL, affinity, AlignmentStance.BALANCE, rarity,
                required, current);
    }

    /** How much more of the item's own ledger is needed. Zero for a stance refusal. */
    public int missing() {
        return Math.max(0, required - current);
    }

    /**
     * The player-facing reason, localised.
     *
     * <p>Built from lang keys rather than Java string literals, which is where the old messages lived. The
     * shortfall line names all three numbers because "requires 24 Light" alone leaves the player to work out
     * their own total from a HUD they may not have open.
     */
    @Nonnull
    public Component message() {
        return switch (kind) {
            case STANCE -> Component.translatable(
                            "alignment.duality.reject.stance",
                            Component.translatable(affinityKey()),
                            Component.translatable(stance.langKey()))
                    .withStyle(ChatFormatting.RED);
            case SHORTFALL -> Component.translatable(
                            "alignment.duality.reject.shortfall",
                            Component.translatable(affinityKey()),
                            required, current, missing(),
                            rarity == null ? "" : rarity.label())
                    .withStyle(ChatFormatting.RED);
        };
    }

    /** The lang key naming this item's side. */
    @Nonnull
    private String affinityKey() {
        return "alignment.duality.affinity." + affinity.token();
    }
}
