package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonTimings.Clip;

import java.util.List;

/**
 * The six pose markers the E4 animation set actually carries, as a type.
 *
 * <p>WHY AN ENUM AND NOT SIX FIELD READS. {@link Clip} stores the six marker ticks as six {@code int}
 * components, which is the right shape for a generated table but the wrong shape for a state machine:
 * every consumer ends up writing the same six-way {@code if} chain, and each copy is a place to forget
 * that a marker may be {@link WardenDragonTimings#ABSENT}. Declaring the vocabulary once lets the
 * controller iterate it, so a clip missing {@code IMPACT} costs nothing and a seventh marker added to
 * the source would surface here rather than in six scattered branches.
 *
 * <p>DECLARATION ORDER IS CHRONOLOGICAL, and that is load-bearing: {@link #IN_ORDER} is iterated to
 * find which markers fall on a given tick, and {@code WardenDragonTimingsTest} already proves that
 * markers within a clip strictly increase and share no tick. So iterating in this order visits a
 * clip's markers in the order the animation plays them.
 *
 * <p>THESE NAMES ARE NOT INVENTED. They are the marker names authored in the {@code .blend} and
 * published verbatim as {@code timeline} instructions in
 * {@code assets/duality/animations/entity/warden_dragon.animation.json}. The brief's instruction not to
 * invent different marker semantics is satisfied by construction: the enum has exactly the six constants
 * the asset uses, no more.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §5 (markers to timeline), §12 (marker census)
 */
public enum WardenDragonMarker {

    /** The player-readable wind-up. Before this the attack is not yet legible; after it, it is. */
    TELEGRAPH,

    /**
     * Commitment. Past this tick the attack should not be cancelled by ordinary retargeting or by
     * taking a hit - see {@link WardenDragonCombat#isInterruptible()}, which reads exactly this.
     */
    CHARGE,

    /** The one tick damage is applied. Absent on the three clips that are pure recovery. */
    IMPACT,

    /** A second, distinct damage application. Never a repeat of {@link #IMPACT}. */
    SECONDARY_IMPACT,

    /** The punish window opens: the dragon is committed to nothing and interruption becomes legal. */
    RECOVERY,

    /** The clip is complete. Present on all 33 marker-bearing clips, always equal to the clip length. */
    END;

    /** The six markers in the order an animation plays them. Immutable, and allocation-free to iterate. */
    public static final List<WardenDragonMarker> IN_ORDER = List.of(values());

    /**
     * The tick this marker sits on within {@code clip}, relative to the tick the clip started, or
     * {@link WardenDragonTimings#ABSENT} if the clip does not carry it.
     */
    public int tickIn(Clip clip) {
        return switch (this) {
            case TELEGRAPH -> clip.telegraph();
            case CHARGE -> clip.charge();
            case IMPACT -> clip.impact();
            case SECONDARY_IMPACT -> clip.secondaryImpact();
            case RECOVERY -> clip.recovery();
            case END -> clip.end();
        };
    }

    /** True if {@code clip} carries this marker at all. */
    public boolean isPresentIn(Clip clip) {
        return tickIn(clip) != WardenDragonTimings.ABSENT;
    }
}
