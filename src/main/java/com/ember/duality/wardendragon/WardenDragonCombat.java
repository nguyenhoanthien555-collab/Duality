package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonTimings.Clip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Warden Dragon's animation and commitment state machine. Server-side, and deliberately free of
 * Minecraft.
 *
 * <p>WHAT IT IS FOR. One object owns the answer to "what clip is playing, how far into it are we, and is
 * the dragon allowed to change its mind" - so that damage, cooldowns, interrupts and VFX all read one
 * clock instead of each keeping a countdown. Every tick it advances by one and reports which authored
 * markers fell on that tick; the caller acts on them. It decides <em>when</em>, never <em>what</em>: it
 * applies no damage, spawns no particles and picks no attacks, because those are the caller's business
 * and mixing them in would drag a {@code Level} into a class that is worth being able to unit-test.
 *
 * <p>NO MINECRAFT, ON PURPOSE. This machine was written while blocker B1 still stood - no geometry file,
 * nothing to render - so it was built without a {@code Level} anywhere near it. B1 closed with the G1
 * render pass and the boss has since been played live, but the shape stays: keeping the machine to plain
 * integers means {@code WardenDragonCombatTest} still drives all 43 clips tick by tick in the ordinary
 * JUnit suite, which remains the per-tick authority - the live pass checks behaviour, not every marker
 * of every clip.
 *
 * <p>THE TIMING IS NOT INVENTED HERE. Every tick this class compares against comes from
 * {@link WardenDragonTimings}, generated from the locked E4 {@code .blend}. This class contributes the
 * <em>rules</em> - what commitment means, what a cooldown blocks, when a state releases - and none of the
 * <em>numbers</em>. The one exception is cooldown length, which is gameplay tuning and so is passed in by
 * the caller at {@link #beginAttack} rather than chosen here.
 *
 * <p>CONTRACT. Call {@link #tick()} exactly once per server tick, and act on what it returns. Marker
 * ticks are relative to the tick a clip started, and {@code elapsed} 0 is the first tick processed after
 * the clip began; no authored marker sits on tick 0, so that boundary is currently unobservable.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §7 (loop policy), §9 (slice tick table), §12 (census)
 */
public final class WardenDragonCombat {

    private WardenDragonState state = WardenDragonState.IDLE;

    /** The clip that owns the state, or null when the state is a locomotion state or {@code DEAD}. */
    private Clip clip;

    /** The tick of {@link #clip} the next {@link #tick()} processes. Meaningless when {@code clip} is null. */
    private int elapsed;

    /** Monotonic tick count, used only as the clock cooldowns are measured against. */
    private int age;

    private boolean moving;

    /** Clip name to the {@link #age} at which it may be used again. Absent means ready. */
    private final Map<String, Integer> readyAt = new HashMap<>();

    /**
     * Advances one server tick and returns the markers that fell on it, in the order the animation plays
     * them. Usually empty; at most one, since no clip carries two markers on one tick.
     *
     * <p>{@code elapsed} is a <em>position</em>: it names the tick this call is about to process, so a
     * clip that has just started sits at 0 and a clip at {@code elapsed == charge} has arrived at its
     * commitment point without having reported it yet. Windows are therefore half-open on the low side and
     * include their own marker tick, which is what makes {@link #isInterruptible()} flip on the same tick
     * the state does rather than one after it.
     *
     * <p>Order within the tick matters. The move into {@link WardenDragonState#RECOVERY} is applied at the
     * end of the tick that arrives there, so a caller reacting to {@link WardenDragonMarker#RECOVERY}
     * already sees that state. The clip is released only on the tick that processes its last one, so a
     * caller reacting to {@link WardenDragonMarker#END} still sees the clip that ended rather than null.
     */
    public List<WardenDragonMarker> tick() {
        this.age++;
        if (this.clip == null) {
            return List.of();
        }

        List<WardenDragonMarker> fired = markersOn(this.elapsed);

        // Released at the clip length rather than at END, because the two marker-less one-shots have no
        // END to release on. WardenDragonTimingsTest proves END == lengthTicks wherever END exists, so
        // this is the same tick for every marker-bearing clip and a defined tick for the other two.
        if (this.elapsed >= this.clip.lengthTicks()) {
            release();
        } else {
            this.elapsed++;
            if (this.clip.hasRecovery() && this.elapsed >= this.clip.recovery()
                    && (this.state == WardenDragonState.ATTACKING || this.state == WardenDragonState.HIT)) {
                transition(WardenDragonState.RECOVERY);
            }
        }
        return fired;
    }

    /**
     * Starts {@code clipName} as an attack, or returns false and changes nothing.
     *
     * <p>Refused if the name is not one of the 43 canonical clips, if it is one of the eight cycling
     * clips (a looping clip has no last tick, so the state would never release), if the dragon is
     * committed to something else, or if the clip is still cooling down.
     *
     * @param cooldownTicks ticks before this same clip may be started again; 0 for none. Supplied by the
     *                      caller because cooldown length is gameplay tuning, not authored timing.
     */
    public boolean beginAttack(String clipName, int cooldownTicks) {
        Clip next = playableClip(clipName);
        if (next == null || !canBegin(WardenDragonState.ATTACKING) || !isReady(clipName)) {
            return false;
        }
        if (!start(next, WardenDragonState.ATTACKING)) {
            return false;
        }
        if (cooldownTicks > 0) {
            this.readyAt.put(clipName, this.age + cooldownTicks);
        }
        return true;
    }

    /**
     * Starts a stagger clip, or returns false and changes nothing.
     *
     * <p>There is no cooldown on being hit. The commitment window is what stops stagger spam: a stagger
     * refuses to restart until its own {@code RECOVERY} marker has passed, so repeated hits inside one
     * stagger are absorbed rather than re-triggering the clip every tick.
     */
    public boolean beginHitReaction(String clipName) {
        Clip next = playableClip(clipName);
        return next != null && canBegin(WardenDragonState.HIT) && start(next, WardenDragonState.HIT);
    }

    /**
     * Forces a Resonance Poise Break stagger (e.g. {@code WD_HIT_STAGGER}), interrupting any active
     * non-phase-transition attack or minor flinch even past its {@code CHARGE} commitment point.
     * Refuses {@link WardenDragonState#PHASE_TRANSITION} and {@link WardenDragonState#DEAD}.
     */
    public boolean beginPoiseBreakStagger(String clipName) {
        Clip next = playableClip(clipName);
        if (next == null || this.state.isTerminal() || this.state == WardenDragonState.PHASE_TRANSITION) {
            return false;
        }
        if (this.state == WardenDragonState.HIT) {
            release();
        }
        return start(next, WardenDragonState.HIT);
    }

    /**
     * Starts a phase transition, or returns false and changes nothing. Unlike the other two entry points
     * this ignores commitment and cuts an attack short, because a phase change is a server decision and a
     * player must not be able to deny it by keeping the dragon busy. Called by the entity's phase ladder
     * on every threshold crossing; the disarm that accompanies it - clearing the armed follow-up and the
     * captured anchor - lives in the entity, which owns both.
     */
    public boolean beginPhaseTransition(String clipName) {
        Clip next = playableClip(clipName);
        if (next == null || !this.state.canTransitionTo(WardenDragonState.PHASE_TRANSITION)) {
            return false;
        }
        return start(next, WardenDragonState.PHASE_TRANSITION);
    }

    /**
     * Abandons the running clip if commitment allows it, releasing to {@link WardenDragonState#IDLE} or
     * {@link WardenDragonState#MOVING}. Returns false if nothing was running or the dragon is committed.
     */
    public boolean cancel() {
        if (this.clip == null || !isInterruptible()) {
            return false;
        }
        release();
        return true;
    }

    /** Marks the dragon dead. Terminal: every later call to begin anything is refused. */
    public boolean die() {
        if (!transition(WardenDragonState.DEAD)) {
            return false;
        }
        this.clip = null;
        this.elapsed = 0;
        return true;
    }

    /**
     * Reports real horizontal motion, which selects between the two locomotion states. Ignored while a
     * clip owns the state or the dragon is dead - it only decides what a completed clip releases into.
     */
    public void setMoving(boolean isMoving) {
        this.moving = isMoving;
        if (this.clip == null && this.state.isLocomotion()) {
            transition(isMoving ? WardenDragonState.MOVING : WardenDragonState.IDLE);
        }
    }

    /** What the dragon is doing. Never null. */
    public WardenDragonState state() {
        return this.state;
    }

    /** The clip that owns the state, or null in a locomotion state or when dead. */
    public Clip clip() {
        return this.clip;
    }

    /** The name of the clip that owns the state, or null. Convenience for logging and for triggers. */
    public String clipName() {
        return this.clip == null ? null : this.clip.name();
    }

    /** The clip tick the next {@link #tick()} will process, or 0 if no clip is running. */
    public int elapsed() {
        return this.clip == null ? 0 : this.elapsed;
    }

    /** Ticks until the running clip releases - 0 means the next {@link #tick()} releases it - or 0 if none. */
    public int remaining() {
        return this.clip == null ? 0 : this.clip.lengthTicks() - this.elapsed;
    }

    /** The machine's own tick clock. Cooldowns are measured against this, not against level time. */
    public int age() {
        return this.age;
    }

    /**
     * Whether the dragon may be pulled off what it is doing right now.
     *
     * <p>The rule is the marker table's own: interruptible before {@code CHARGE}, committed from
     * {@code CHARGE} to {@code RECOVERY}, interruptible again from {@code RECOVERY} to the last tick. A
     * clip with no {@code CHARGE} - every stagger, and the two pure-recovery clips - is committed from its
     * first tick, which is what makes a stagger absorb further hits instead of restarting on each one. A
     * phase transition is committed throughout, and death is committed forever.
     */
    public boolean isInterruptible() {
        if (this.state.isTerminal() || this.state == WardenDragonState.PHASE_TRANSITION) {
            return false;
        }
        if (this.clip == null) {
            return true;
        }
        if (this.clip.hasCharge() && this.elapsed < this.clip.charge()) {
            return true;
        }
        return this.clip.hasRecovery() && this.elapsed >= this.clip.recovery();
    }

    /** True while the dragon is inside the readable wind-up: past {@code TELEGRAPH}, before {@code CHARGE}. */
    public boolean isTelegraphing() {
        if (this.clip == null || !this.clip.hasTelegraph() || this.elapsed < this.clip.telegraph()) {
            return false;
        }
        return !this.clip.hasCharge() || this.elapsed < this.clip.charge();
    }

    /**
     * Ticks from now until {@code marker} on the running clip - negative once it has passed, or
     * {@link WardenDragonTimings#ABSENT} if no clip is running or this clip does not carry it.
     */
    public int ticksUntil(WardenDragonMarker marker) {
        if (this.clip == null) {
            return WardenDragonTimings.ABSENT;
        }
        int tick = marker.tickIn(this.clip);
        return tick == WardenDragonTimings.ABSENT ? WardenDragonTimings.ABSENT : tick - this.elapsed;
    }

    /** True if {@code clipName} is off cooldown. Says nothing about whether it could start right now. */
    public boolean isReady(String clipName) {
        return cooldownRemaining(clipName) == 0;
    }

    /** Ticks before {@code clipName} leaves cooldown; 0 if it is ready. */
    public int cooldownRemaining(String clipName) {
        return Math.max(0, this.readyAt.getOrDefault(clipName, 0) - this.age);
    }

    /** Immutable snapshot of per-clip cooldown deadlines for NBT persistence. */
    public Map<String, Integer> snapshotReadyAt() {
        return Map.copyOf(this.readyAt);
    }

    /**
     * Restores persisted clock, cooldowns and terminal death flag on NBT load. Only known
     * non-looping clip deadlines still in the future are retained, and a dead dragon stays dead.
     */
    public void restoreState(int savedAge, Map<String, Integer> savedReadyAt, boolean dead) {
        this.age = Math.max(0, savedAge);
        this.readyAt.clear();
        if (savedReadyAt != null) {
            for (Map.Entry<String, Integer> entry : savedReadyAt.entrySet()) {
                Clip known = WardenDragonTimings.of(entry.getKey());
                int deadline = entry.getValue() == null ? 0 : entry.getValue();
                if (known != null && !known.loop() && deadline > this.age) {
                    this.readyAt.put(entry.getKey(), deadline);
                }
            }
        }
        if (dead) {
            this.state = WardenDragonState.DEAD;
            this.clip = null;
            this.elapsed = 0;
        }
    }

    /** The 43-clip table refuses unknown names and cycling clips; both would break the release rule. */
    private Clip playableClip(String clipName) {
        Clip candidate = WardenDragonTimings.of(clipName);
        return candidate == null || candidate.loop() ? null : candidate;
    }

    private boolean canBegin(WardenDragonState next) {
        return this.state.canTransitionTo(next) && isInterruptible();
    }

    private boolean start(Clip next, WardenDragonState newState) {
        if (!transition(newState)) {
            return false;
        }
        this.clip = next;
        this.elapsed = 0;
        return true;
    }

    private void release() {
        this.clip = null;
        this.elapsed = 0;
        transition(this.moving ? WardenDragonState.MOVING : WardenDragonState.IDLE);
    }

    /**
     * The only writer of {@link #state}. Refuses illegal moves rather than throwing, on the same reasoning
     * as {@code WardenDragonTimings.of} returning null: a bad transition should not take a server tick
     * down with it. Every internal caller checks legality first, so a refusal here means a bug, and
     * {@code WardenDragonCombatTest} is what makes that bug visible.
     */
    private boolean transition(WardenDragonState next) {
        if (!this.state.canTransitionTo(next)) {
            return false;
        }
        this.state = next;
        return true;
    }

    private List<WardenDragonMarker> markersOn(int tick) {
        List<WardenDragonMarker> fired = null;
        for (WardenDragonMarker marker : WardenDragonMarker.IN_ORDER) {
            if (marker.tickIn(this.clip) == tick) {
                if (fired == null) {
                    fired = new ArrayList<>(2);
                }
                fired.add(marker);
            }
        }
        return fired == null ? List.of() : List.copyOf(fired);
    }
}
