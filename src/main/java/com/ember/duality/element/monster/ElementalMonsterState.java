package com.ember.duality.element.monster;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Combat status of an Elemental Monster.
 *
 * <p>Deliberately not part of {@link com.ember.duality.combat.CombatState}. That enum is the Combat
 * Intelligence <i>pipeline lifecycle</i> — {@code IDLE → OBSERVING → EVALUATING → DECIDING → EXECUTING
 * → RECOVERING} — advanced once per tick by {@link com.ember.duality.combat.CombatManager}, and its
 * {@code canTransitionTo} is an exhaustive switch over exactly those six constants. A monster's status is
 * a different dimension: it says what the monster currently <i>is</i>, not which stage of its decision
 * loop is running, and the two change on unrelated schedules. Putting these constants there would both
 * break that switch and let a status leak into the tick machine as if it were a pipeline stage.
 *
 * <p>This is therefore a status dimension stored alongside the monster's elemental data in
 * {@link com.ember.duality.element.ElementalMonsterCapability}, not a second state machine competing
 * with CombatManager. CombatManager keeps sole ownership of the AI lifecycle.
 *
 * <p>Transitions are deterministic and cannot stack indefinitely: {@link #NORMAL} is the only hub, every
 * state may recover to it, no state may re-enter itself, and {@link #STAGGERED} may only be left by
 * recovering — so a stagger can never be chained into another stagger to hold a monster down forever.
 */
public enum ElementalMonsterState {

    /** Baseline. The only state that may enter any other. */
    NORMAL,
    /** Heightened aggression. Reachable from baseline, from being exposed, and from corruption. */
    ENRAGED,
    /** Hardened. Reachable from baseline only, and breaks into EXPOSED. */
    ARMORED,
    /** Defences broken. The window between a hardened or enraged state and the next escalation. */
    EXPOSED,
    /** Elementally corrupted. Escalates into ENRAGED or is interrupted. */
    CORRUPTED,
    /** Interrupted. Terminal until recovery — see the class note on indefinite stacking. */
    STAGGERED;

    /** True for the baseline state, which is the only unbounded one. */
    public boolean isBaseline() {
        return this == NORMAL;
    }

    /**
     * Whether this state may legally become {@code next}.
     *
     * <p>Recovery to {@link #NORMAL} is always legal, self-transition never is, and everything else
     * follows the fixed table below.
     */
    public boolean canTransitionTo(@Nullable ElementalMonsterState next) {
        if (next == null) return false;
        if (next == NORMAL) return true;
        if (next == this) return false;
        return switch (this) {
            case NORMAL -> true;
            case ENRAGED -> next == EXPOSED || next == STAGGERED;
            case ARMORED -> next == EXPOSED || next == STAGGERED;
            case EXPOSED -> next == ENRAGED || next == CORRUPTED || next == STAGGERED;
            case CORRUPTED -> next == ENRAGED || next == STAGGERED;
            case STAGGERED -> false;
        };
    }

    /**
     * The state named by {@code name}, or {@link #NORMAL} for anything unrecognised.
     *
     * <p>Never throws: this reads persisted NBT and network payloads, where an unknown name means an
     * older or newer save rather than a programming error, and falling back to baseline is safe.
     */
    @Nonnull
    public static ElementalMonsterState fromName(@Nullable String name) {
        if (name == null || name.isEmpty()) return NORMAL;
        for (ElementalMonsterState state : values()) {
            if (state.name().equals(name)) return state;
        }
        return NORMAL;
    }

    /** The state at {@code ordinal}, or {@link #NORMAL} when the index is out of range. */
    @Nonnull
    public static ElementalMonsterState byOrdinal(int ordinal) {
        ElementalMonsterState[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NORMAL;
    }
}
