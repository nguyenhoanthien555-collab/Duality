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
     * @param side    pull contributed to Light and to Dark alike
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
