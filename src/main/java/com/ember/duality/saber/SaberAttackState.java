package com.ember.duality.saber;

/**
 * The Secret Saber's attack lifecycle, tick by tick — the single authority on when a swing may hit.
 *
 * <p>The design brief is explicit that the attack must not be "key press → raycast → damage → animation
 * afterwards": the blade has to visibly travel, and the damage has to live inside the window where it
 * travels. This class is that window. It is pure tick arithmetic — no Minecraft classes at all — so the
 * whole contract can be driven headlessly: {@code begin} at a game time, then {@code isActiveAt} for
 * every tick of the swing, is the exact question the server asks before it allows a hit.
 *
 * <p>One instance describes one swing <em>shape</em>: the {@link SlashDirection} decides the arc, and the
 * phase boundaries are the same for every direction because the moveset's identity is speed — a heavier
 * vertical is a different weapon. The boundaries are fixed ticks, not percentages of a configurable
 * length, because the animation clips are authored to these numbers; changing one without the other is
 * exactly the animation/hitbox disagreement the brief forbids.
 */
public final class SaberAttackState {

    /** The four swing shapes. Each maps to one animation clip and one arc orientation. */
    public enum SlashDirection {
        /** Right to left across the body. The opening swing of the chain. */
        HORIZONTAL,
        /** Overhead, top to bottom. */
        VERTICAL,
        /** Shoulder to opposite hip, left-high to right-low. */
        DIAGONAL,
        /** Hip to opposite shoulder, right-low to left-high. The rising counter. */
        REVERSE_DIAGONAL
    }

    // ---- Phase boundaries, in ticks from the swing's start ----

    /**
     * The wind-up — anticipation before the blade commits. The swing cannot hit during this phase no
     * matter where the blade model is; three ticks is a deliberate read: fast enough that a chain of
     * slashes never feels gapped, slow enough that the anticipation frame exists to be seen.
     */
    public static final int WINDUP_TICKS = 3;

    /**
     * The active hit window. Six ticks — three tenths of a second — during which the server will accept
     * hits for this swing. This is the window the slash animation's fast-acceleration segment covers:
     * the trail is brightest here, and the hitbox and the eye must agree on it.
     */
    public static final int ACTIVE_TICKS = 6;

    /**
     * Follow-through and recovery. The blade is still moving — the trail fades through this phase — but
     * the edge has passed; a hit registered here would be the "damage after the animation" the brief
     * forbids. Five ticks puts the whole swing at 14, ~0.7 s, with the next swing's wind-up carrying the
     * chain's momentum rather than resetting it.
     */
    public static final int RECOVERY_TICKS = 5;

    /** Total swing length in ticks. {@code WINDUP + ACTIVE + RECOVERY}; pinned by test. */
    public static final int TOTAL_TICKS = WINDUP_TICKS + ACTIVE_TICKS + RECOVERY_TICKS;

    /**
     * The cooldown after a swing before the next may begin, in ticks past {@link #TOTAL_TICKS}.
     *
     * <p>Deliberately short: the weapon's identity is speed, and the cooldown exists only so that a
     * macro cannot spam swings faster than the animation can render them. The chain cadence — how fast
     * consecutive swings actually arrive — is therefore governed by the swing length itself.
     */
    public static final int COOLDOWN_TICKS = 2;

    // ---- Instance state ----

    private final SlashDirection direction;
    private final long startTick;

    /**
     * The entities this swing has already hit, so the {@link #ACTIVE_TICKS}-tick window cannot stack a
     * hit per tick on one target. Lives on the swing — not in a static table keyed by start tick — so
     * two wielders whose swings begin on the same game tick keep separate hit sets, and the set is
     * freed the instant the swing record is pruned. Uses only {@code java.util}, so this class stays
     * free of Minecraft types and headlessly testable.
     */
    private final java.util.Set<java.util.UUID> hits = new java.util.HashSet<>();

    private SaberAttackState(SlashDirection direction, long startTick) {
        this.direction = direction;
        this.startTick = startTick;
    }

    /** Begins a swing of {@code direction} that started on {@code startTick}. */
    public static SaberAttackState begin(SlashDirection direction, long startTick) {
        return new SaberAttackState(direction, startTick);
    }

    public SlashDirection direction() {
        return this.direction;
    }

    public long startTick() {
        return this.startTick;
    }

    /** The tick the active window opens at. */
    public long activeFrom() {
        return this.startTick + WINDUP_TICKS;
    }

    /** The tick the active window closes at — exclusive. */
    public long activeUntil() {
        return this.startTick + WINDUP_TICKS + ACTIVE_TICKS;
    }

    /**
     * Whether this swing's active hit window covers {@code tick}.
     *
     * <p>Half-open on the leading edge so the window is exactly {@link #ACTIVE_TICKS} ticks wide, and a
     * swing begun on tick N cannot hit on tick N+TOTAL_TICKS+... — the arithmetic is closed, no drift.
     */
    public boolean isActiveAt(long tick) {
        return tick >= activeFrom() && tick < activeUntil();
    }

    /**
     * Whether the swing — recovery included — is entirely over by {@code tick}.
     *
     * <p>Not simply the negation of {@link #isActiveAt}: a swing that has finished its active window but
     * is still recovering answers {@code false} here, which is what stops a recovery-frame hit.
     */
    public boolean isFinishedAt(long tick) {
        return tick >= this.startTick + TOTAL_TICKS;
    }

    /**
     * The earliest tick a <em>next</em> swing may begin on, this swing's cooldown included.
     */
    public long nextSwingAllowedAt() {
        return this.startTick + TOTAL_TICKS + COOLDOWN_TICKS;
    }

    // ---- Per-swing hit set ----

    /** Whether this swing has already dealt its slash to {@code targetId} during this active window. */
    public boolean hasHit(java.util.UUID targetId) {
        return this.hits.contains(targetId);
    }

    /** Records that this swing has now hit {@code targetId}; the second sweep tick will skip it. */
    public void markHit(java.util.UUID targetId) {
        this.hits.add(targetId);
    }
}
