package com.ember.duality.alignment;

import javax.annotation.Nonnull;

/**
 * Which build a worn set adds up to.
 *
 * <p>Four values where {@link AlignmentManager.Dominance} has three, and the fourth is the point. The
 * legal builds are LIGHT, DARK, BALANCE, BALANCE+LIGHT and BALANCE+DARK; the illegal ones are LIGHT+DARK
 * and LIGHT+BALANCE+DARK. Under a three-valued model those two cases had to read as BALANCED, which is the
 * same answer a genuinely balanced loadout gets — so mixing the poles was not <i>rejected</i>, it was
 * quietly rewarded with the balanced build's permissions. {@link #CONTESTED} names that state so it can be
 * treated as what it is: a wearer who has committed to both poles and is therefore backed by neither.
 *
 * <p>Exclusion is structural rather than a list of forbidden combinations. Nothing anywhere enumerates
 * "Light plus Dark is illegal"; the stance is computed from two ledger totals, and both poles going inert
 * under CONTESTED follows from {@link Affinity#isActiveUnder}. A three-way build is excluded by the same
 * arithmetic that excludes a two-way one, with no extra case.
 *
 * <p>Read from the Light and Dark ledgers only. Balance is not a third contender for the stance — it is a
 * component every legal build may carry, which is what makes BALANCE+LIGHT and BALANCE+DARK possible.
 * A Balance item never pushes a wearer off a pole and never contests one.
 *
 * @see AlignmentManager.Dominance for the three-valued form that stays on the wire
 */
public enum AlignmentStance {

    /** Light committed: the Light ledger leads. Light and Balance apply; Dark is inert. */
    LIGHT("light"),

    /** Dark committed: the Dark ledger leads. Dark and Balance apply; Light is inert. */
    DARK("dark"),

    /** Uncommitted: neither pole is worn. Everything applies. */
    BALANCE("balance"),

    /**
     * Both poles worn in equal measure. Neither pole applies; Balance still does.
     *
     * <p>Not a build a player should be aiming for, and deliberately not an error either — it is reachable
     * by equipping one Light and one Dark item, which nothing forbids. What it costs is the pole effects on
     * both sides, so the loadout is strictly worse than dropping either half. That is the pressure that
     * makes the exclusion bite without a rule that refuses the equip.
     */
    CONTESTED("contested");

    private final String token;

    AlignmentStance(@Nonnull String token) {
        this.token = token;
    }

    /** The canonical spelling, for tooltips, the HUD and the lang keys. */
    @Nonnull
    public String token() {
        return token;
    }

    /** The lang key naming this stance. */
    @Nonnull
    public String langKey() {
        return "alignment.duality.stance." + token;
    }

    /**
     * The stance two ledger totals produce.
     *
     * <p>The whole rule, and the only place it is stated:
     * <pre>
     *   light &gt; dark          → LIGHT
     *   dark &gt; light          → DARK
     *   light == dark == 0     → BALANCE
     *   light == dark &gt; 0     → CONTESTED
     * </pre>
     *
     * <p>Ledger totals, not item counts. The old dominance rule counted items and subtracted the Balance
     * count from the leading pole's, so wearing a Balance artifact could knock a committed Light wearer
     * back to "balanced" and switch their Dark items on. Balance is not an input here at all.
     *
     * <p>Negative inputs cannot arise — ledgers are sums of non-negative weights — and are treated the same
     * as any other comparison, so the function is total.
     */
    @Nonnull
    public static AlignmentStance of(int light, int dark) {
        if (light > dark) return LIGHT;
        if (dark > light) return DARK;
        return light == 0 ? BALANCE : CONTESTED;
    }

    /**
     * The three-valued form, for the network packet and the one exhaustive switch that consumes it.
     *
     * <p>CONTESTED maps to {@link AlignmentManager.Dominance#BALANCED}, which is what it already resolved to
     * before this enum existed. That is a deliberate choice, not a lossy accident: {@code Dominance} is on
     * the wire and is switched over exhaustively by {@code DualityStateResolver}, so adding a fourth constant
     * would have been a protocol change and a new case in an unrelated system. Everything that needs to tell
     * a contested loadout from a balanced one reads the stance directly.
     */
    @Nonnull
    public AlignmentManager.Dominance toDominance() {
        return switch (this) {
            case LIGHT -> AlignmentManager.Dominance.LIGHT;
            case DARK -> AlignmentManager.Dominance.DARK;
            case BALANCE, CONTESTED -> AlignmentManager.Dominance.BALANCED;
        };
    }

    /** Whether a pole is currently committed to, which is the same question as "is a pole inert". */
    public boolean isCommitted() {
        return this == LIGHT || this == DARK;
    }

    /**
     * The path this stance corresponds to, for the {@link AlignmentType} consumers.
     *
     * <p>CONTESTED reads as BALANCED here for the same reason it does in {@link #toDominance()}: that enum
     * is on the wire and its three constants are consumed by exhaustive switches elsewhere.
     */
    @Nonnull
    public AlignmentType toPath() {
        return switch (this) {
            case LIGHT -> AlignmentType.LIGHT;
            case DARK -> AlignmentType.DARK;
            case BALANCE, CONTESTED -> AlignmentType.BALANCED;
        };
    }
}
