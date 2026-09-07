package com.ember.duality.wardendragon;

/**
 * What the Warden Dragon is doing right now, on the server.
 *
 * <p>WHY A THIRD STATE ENUM. Duality already has two, and neither one fits. {@code boss.BossState} is
 * the <em>encounter</em> lifecycle - SPAWNING through DEFEATED - which is about the fight, not about the
 * animal, and it advances on the scale of a phase rather than a tick. {@code combat.CombatState} is the
 * Combat Intelligence <em>decision cycle</em> - OBSERVING, EVALUATING, DECIDING - which is about how the
 * AI chooses, not about what the body is committed to. This axis is the third one: the frame-accurate
 * animation and commitment state of one creature. Overloading either existing enum with it would make
 * "the boss is enraged", "the AI is deciding" and "the left claw is mid-swing" the same variable.
 *
 * <p>The three coexist. A dragon can be {@code BossState.ENGAGED}, {@code CombatState.EXECUTING} and
 * {@code WardenDragonState.ATTACKING} at once, and each of those is answering a different question.
 *
 * <p>The states come from the integration brief verbatim, and each one is reachable from real timing
 * data rather than aspiration: {@link #RECOVERY} exists because all 33 marker-bearing clips carry a
 * {@code RECOVERY} marker, {@link #HIT} because {@code WD_HIT_LIGHT} and {@code WD_HIT_HEAVY} are
 * authored clips, and {@link #DEAD} because the asset has no death clip and the state therefore has to
 * carry meaning the animation cannot (see EXPORT_MAPPING.md §11.3).
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §9 (slice tick table), §12 (census and its implications)
 */
public enum WardenDragonState {

    /** Standing. No clip owns the state; locomotion is the client's business. */
    IDLE,

    /** Moving under its own power. Distinguished from {@link #IDLE} only to keep the axis honest. */
    MOVING,

    /** A one-shot attack clip is running and has not yet reached its {@code RECOVERY} marker. */
    ATTACKING,

    /** A stagger clip is running. Entered from damage, not from a decision. */
    HIT,

    /**
     * The tail of a clip, from its {@code RECOVERY} marker to its last tick. The dragon is committed to
     * nothing: this is the window a player is meant to punish, and the window an interrupt may land in.
     */
    RECOVERY,

    /**
     * Between encounter phases. Overrides commitment on the way in and refuses every interruption while
     * it runs, because a phase change is a server decision that a player must not be able to cancel.
     * Nothing enters this state yet - the phase system that owns it is Phase 7.
     */
    PHASE_TRANSITION,

    /** Terminal. Accepts no clip, no interrupt and no further transition. */
    DEAD;

    /** True once the dragon is dead. Terminal in the strict sense: nothing leaves this state. */
    public boolean isTerminal() {
        return this == DEAD;
    }

    /** True while a clip owns the state, so locomotion must not be chosen and a new clip must not start. */
    public boolean isBusy() {
        return this == ATTACKING || this == HIT || this == RECOVERY || this == PHASE_TRANSITION;
    }

    /** True for the two states no clip owns, which are the two a completed clip releases into. */
    public boolean isLocomotion() {
        return this == IDLE || this == MOVING;
    }

    /** True while an authored attack is landing damage, which is {@link #ATTACKING} and nothing else. */
    public boolean isAttacking() {
        return this == ATTACKING;
    }

    /**
     * Whether {@code next} is a legal successor. Deliberately stricter than the transitions the machine
     * actually performs, so that an illegal move is a test failure rather than a silent state.
     *
     * <p>Two entries are worth their own sentence. {@link #ATTACKING} may reach {@link #IDLE} or
     * {@link #MOVING} without passing through {@link #RECOVERY}, because a cancel before the
     * {@code CHARGE} marker is legal and because two authored clips carry no markers at all. And
     * {@link #HIT} may <em>not</em> reach {@link #ATTACKING}: a dragon attacks out of the recovery that
     * follows a stagger, never out of the stagger itself.
     */
    public boolean canTransitionTo(WardenDragonState next) {
        if (next == DEAD) {
            return this != DEAD;
        }
        return switch (this) {
            case IDLE, MOVING, RECOVERY ->
                    next == IDLE || next == MOVING || next == ATTACKING
                            || next == HIT || next == PHASE_TRANSITION;
            case ATTACKING ->
                    next == IDLE || next == MOVING || next == RECOVERY
                            || next == HIT || next == PHASE_TRANSITION;
            case HIT ->
                    next == IDLE || next == MOVING || next == RECOVERY || next == PHASE_TRANSITION;
            case PHASE_TRANSITION -> next == IDLE || next == MOVING;
            case DEAD -> false;
        };
    }
}
