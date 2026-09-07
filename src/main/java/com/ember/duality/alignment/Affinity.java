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

    /**
     * Whether an item of this affinity has its effects apply under the given stance.
     *
     * <p>The one activity rule in the system, and the only place it is written:
     * <pre>
     *   LIGHT     active under LIGHT and BALANCE
     *   DARK      active under DARK  and BALANCE
     *   BALANCED  always active
     *   NEUTRAL   always active
     * </pre>
     *
     * <p>Two things follow from it, and both are the point. A pole is inert under CONTESTED — commit to
     * both sides and neither backs you — which is what makes LIGHT+DARK a losing loadout without any rule
     * refusing the equip. And BALANCED is active under every stance, which is what makes BALANCE+LIGHT and
     * BALANCE+DARK legal hybrid builds.
     *
     * <p>That second clause is a behaviour change. The old rule suppressed a Balance item under anything but
     * BALANCED, so a Balance relic went inert the instant its wearer picked up a Light artifact — which made
     * the two hybrid builds impossible to play and left eleven Balance relics useful only in a loadout
     * containing nothing else.
     */
    public boolean isActiveUnder(@Nonnull AlignmentStance stance) {
        return switch (this) {
            case LIGHT -> stance == AlignmentStance.LIGHT || stance == AlignmentStance.BALANCE;
            case DARK -> stance == AlignmentStance.DARK || stance == AlignmentStance.BALANCE;
            case BALANCED, NEUTRAL -> true;
        };
    }

    /**
     * Whether an item of this affinity, while still worn, has its effects suppressed under the given
     * stance. The complement of {@link #isActiveUnder}.
     *
     * <p>Kept as the negation rather than as its own switch so the two can never disagree: an item is
     * suppressed exactly when it is not active, by construction rather than by two tables that happen to
     * line up.
     */
    public boolean isSuppressedBy(@Nonnull AlignmentStance stance) {
        return !isActiveUnder(stance);
    }

    /**
     * Whether equipping is forbidden under the given stance.
     *
     * <p>Now the same question as activity, deliberately. There used to be two rules — a narrow equip gate
     * that let a Balance item on under any dominance, and a wider suppression rule that then switched it
     * off — which meant the game permitted a loadout it would not honour. One rule means the answer a
     * player gets at the point of equipping is the answer they keep.
     */
    public boolean isBlockedBy(@Nonnull AlignmentStance stance) {
        return !isActiveUnder(stance);
    }

    /**
     * Whether equipping is forbidden under the given three-valued dominance.
     *
     * <p>Retained for the callers that hold a {@code Dominance} rather than a stance — the client, which
     * receives one over the wire. {@code Dominance.BALANCED} covers both BALANCE and CONTESTED, and this
     * reads it as BALANCE: the permissive reading, so the client never draws a restriction the server would
     * not enforce.
     */
    public boolean isBlockedBy(@Nonnull AlignmentManager.Dominance dominance) {
        return isBlockedBy(fromDominance(dominance));
    }

    /** Whether effects are suppressed under the given three-valued dominance. See {@link #isBlockedBy}. */
    public boolean isSuppressedBy(@Nonnull AlignmentManager.Dominance dominance) {
        return isSuppressedBy(fromDominance(dominance));
    }

    /**
     * The stance a three-valued dominance stands for, reading BALANCED as {@link AlignmentStance#BALANCE}.
     *
     * <p>Lossy in one direction only, and knowingly: CONTESTED and BALANCE both travel as
     * {@code Dominance.BALANCED}, so a caller holding only a dominance cannot tell them apart. Server-side
     * gameplay never needs to — it reads the stance directly.
     */
    @Nonnull
    private static AlignmentStance fromDominance(@Nonnull AlignmentManager.Dominance dominance) {
        return switch (dominance) {
            case LIGHT -> AlignmentStance.LIGHT;
            case DARK -> AlignmentStance.DARK;
            case BALANCED -> AlignmentStance.BALANCE;
        };
    }
}
