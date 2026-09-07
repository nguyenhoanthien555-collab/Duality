package com.ember.duality.alignment;

import javax.annotation.Nonnull;

/**
 * How much an equipped item pulls its wearer toward Light, Dark or Balance.
 *
 * <p>This replaces the {@code int[]{light, dark, balance}} triples the alignment engine used to read
 * positionally out of a private table. The two classification rules — which affinity a triple
 * represents, and which dominance bucket it counts toward — live here instead of being repeated at
 * every call site, so the rule cannot drift between readers.
 *
 * @param light   pull toward the Light path
 * @param dark    pull toward the Dark path
 * @param balance pull toward Balance, which offsets the Light/Dark difference
 */
public record AlignmentWeight(int light, int dark, int balance) {

    /** Contributes nothing: the weight of an alignment-neutral or unmanaged item. */
    public static final AlignmentWeight NONE = new AlignmentWeight(0, 0, 0);

    @Nonnull
    public static AlignmentWeight of(int light, int dark, int balance) {
        return new AlignmentWeight(light, dark, balance);
    }

    /** A weight that pulls only toward Light. */
    @Nonnull
    public static AlignmentWeight light(int amount) {
        return new AlignmentWeight(amount, 0, 0);
    }

    /** A weight that pulls only toward Dark. */
    @Nonnull
    public static AlignmentWeight dark(int amount) {
        return new AlignmentWeight(0, amount, 0);
    }

    /**
     * A weight that pulls toward Balance while carrying an equal share of each side, which is how
     * every balanced item in the existing content is shaped.
     *
     * <p>The {@code side} figure is authored flavour, not a contribution. It describes a Balance item as
     * holding both poles at once, and it is what the tooltip and the audit read; what the engine sums is
     * {@link #ledger()}, which pays a Balance item into the Balance ledger alone. Before that existed,
     * {@code balanced(6, 12)} added 6 to Light <i>and</i> 6 to Dark, so wearing Balance items advanced the
     * Light and Dark rarity ladders simultaneously and a pure Balance loadout could satisfy a Light
     * requirement it had never worked toward.
     *
     * <p>The 24 authored call sites are deliberately left exactly as they are. Normalising at calculation
     * time keeps the content files describing the fiction and keeps one place — {@code ledger()} — as the
     * authority on what a weight actually pays.
     *
     * @param side    the equal share of each pole this item is described as holding; see {@link #ledger()}
     * @param balance pull contributed to Balance
     */
    @Nonnull
    public static AlignmentWeight balanced(int side, int balance) {
        return new AlignmentWeight(side, side, balance);
    }

    /** Whether this weight moves alignment at all. */
    public boolean isNone() {
        return light == 0 && dark == 0 && balance == 0;
    }

    /**
     * What this weight actually pays, with every item contributing to exactly one ledger.
     *
     * <p>The engine keeps three independent ledgers — Light, Dark and Balance — and this is the rule that
     * decides which one an item pays into: its own {@link #affinity()}, and nothing else. A Light item pays
     * its Light figure to Light and nothing to the other two; a Dark item mirrors that; a Balance item pays
     * its Balance figure to Balance and nothing to either pole; a Neutral item pays nothing anywhere.
     *
     * <p>This is the fix for the cross-payment defect. {@link #balanced(int, int)} builds
     * {@code (side, side, balance)}, so summing the raw triples credited a Balance item to Light and to Dark
     * at once. With 11 items carrying {@code balanced(6, 12)}, four Balance relics were worth 24 Light —
     * a LEGENDARY Light requirement — and 24 Dark simultaneously, from a loadout that had committed to
     * neither. Three ledgers only mean anything if a single item cannot fund two of them.
     *
     * <p>Deliberately derived rather than authored: the 60-odd {@code alignmentWeight(...)} literals in the
     * content files are untouched, and the tooltip and {@link AlignmentAudit} still read the raw triple, so
     * a Balance item can still <i>describe</i> itself as holding both poles. Only the arithmetic changed.
     */
    @Nonnull
    public AlignmentWeight ledger() {
        return switch (affinity()) {
            case LIGHT -> light(light);
            case DARK -> dark(dark);
            case BALANCED -> of(0, 0, balance);
            case NEUTRAL -> NONE;
        };
    }

    /**
     * The affinity this weight represents.
     *
     * <p>Balance wins ties, so an item carrying equal Light and Dark reads as balanced rather than
     * arbitrarily picking a side.
     */
    @Nonnull
    public Affinity affinity() {
        if (balance >= light && balance >= dark && balance > 0) {
            return Affinity.BALANCED;
        }
        if (light > dark) {
            return Affinity.LIGHT;
        }
        if (dark > light) {
            return Affinity.DARK;
        }
        return Affinity.NEUTRAL;
    }

    /** The canonical affinity token, for the string-based consumers. */
    @Nonnull
    public String affinityToken() {
        return affinity().token();
    }

    /**
     * Whether this weight counts as one item toward the given dominance bucket.
     *
     * <p>Dominance counts items rather than summing scores, so that one heavy relic cannot outvote
     * two light artifacts. Each weight therefore resolves to exactly one bucket, or none.
     */
    public boolean countsToward(@Nonnull AlignmentManager.Dominance bucket) {
        return switch (affinity()) {
            case BALANCED -> bucket == AlignmentManager.Dominance.BALANCED;
            case LIGHT -> bucket == AlignmentManager.Dominance.LIGHT;
            case DARK -> bucket == AlignmentManager.Dominance.DARK;
            case NEUTRAL -> false;
        };
    }
}
