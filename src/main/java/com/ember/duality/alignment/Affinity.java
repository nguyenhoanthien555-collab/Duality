package com.ember.duality.alignment;

import javax.annotation.Nonnull;

/**
 * Which side of the duality an item belongs to.
 *
 * <p>Affinity travels through the codebase as a string token, because profiles author it as text and
 * every existing consumer reads it as text. What this enum fixes is that the same side was spelled
 * more than one way: artifacts author {@code "darkness"} while alignment weights derive
 * {@code "dark"}, and each reader normalised that by hand — {@code EquipmentTooltip} with a
 * two-branch case label, {@code ModTooltips} with an inline or-expression, and the equip checks not
 * at all. Parsing through {@link #fromToken} gives every reader the same answer.
 *
 * <p>{@link #token()} is the canonical spelling and is what the engine emits; the aliases are only
 * accepted on input, so authored content keeps working unchanged.
 */
public enum Affinity {

    LIGHT("light"),
    DARK("dark", "darkness"),
    BALANCED("balanced"),
    NEUTRAL("neutral");

    private final String token;
    private final String[] aliases;

    Affinity(@Nonnull String token, @Nonnull String... aliases) {
        this.token = token;
        this.aliases = aliases;
    }

    /** The canonical spelling of this affinity. */
    @Nonnull
    public String token() {
        return token;
    }

    /**
     * Parses an authored or derived token. Anything unrecognised — including null and empty — reads
     * as {@link #NEUTRAL}, which every consumer already treats as "imposes no restriction".
     */
    @Nonnull
    public static Affinity fromToken(String raw) {
        if (raw == null || raw.isEmpty()) {
            return NEUTRAL;
        }
        String lower = raw.toLowerCase(java.util.Locale.ROOT);
        for (Affinity affinity : values()) {
            if (affinity.token.equals(lower)) {
                return affinity;
            }
            for (String alias : affinity.aliases) {
                if (alias.equals(lower)) {
                    return affinity;
                }
            }
        }
        return NEUTRAL;
    }

    /** Whether this affinity is blocked for a player under the given dominance. */
    public boolean isBlockedBy(@Nonnull AlignmentManager.Dominance dominance) {
        return (this == DARK && dominance == AlignmentManager.Dominance.LIGHT)
                || (this == LIGHT && dominance == AlignmentManager.Dominance.DARK);
    }

    /**
     * Whether an item of this affinity, while still worn, has its effects suppressed under the given
     * dominance.
     *
     * <p>Deliberately a wider rule than {@link #isBlockedBy}, and deliberately separate from it.
     * {@code isBlockedBy} answers "may this be equipped", is consulted once at equip time, and leaves
     * {@link #BALANCED} permitted under every dominance. This answers "does what is worn currently do
     * anything", is re-evaluated on every Curios poll, and does suppress {@code BALANCED} off Balance:
     * a Balance relic equipped while balanced goes inert the moment the wearer commits to Light or to
     * Dark, and comes back when they return. Equipping rules are unchanged by this method.
     */
    public boolean isSuppressedBy(@Nonnull AlignmentManager.Dominance dominance) {
        return switch (this) {
            case LIGHT -> dominance == AlignmentManager.Dominance.DARK;
            case DARK -> dominance == AlignmentManager.Dominance.LIGHT;
            case BALANCED -> dominance != AlignmentManager.Dominance.BALANCED;
            case NEUTRAL -> false;
        };
    }
}
