package com.ember.duality.combatfeel;

/**
 * The tuned numbers and the arithmetic on them for the Perfect Parry.
 *
 * <p>Same reason {@code LegendaryRules} exists: an event handler drags Minecraft's event types in
 * behind it and cannot be exercised in a plain JUnit run, so every number a designer might retune
 * and every edge of the window rule lives here as a constant or a pure function. The handler
 * ({@code PerfectParryHandler}) owns the event plumbing only; this file is the single place the
 * parry window is defined (AD1–AD3: one authority, one window).
 *
 * <h2>The rule</h2>
 * A block is a <em>Perfect Parry</em> when the hit lands within {@link #DEFAULT_WINDOW_TICKS} of the
 * shield starting to rise, and the player is not still cooling down from a previous parry. The skill
 * is <em>when</em> you raise, not what you press: a shield raised early and held is a block, and a
 * shield raised after the hit is too late.
 *
 * <h2>Why the cooldown is not optional</h2>
 * Without it, spamming raise/lower gives every hit a fresh window, which makes the parry a rhythm
 * the attack timing has to hit rather than a read of the attack — button mashing, which
 * non-negotiable rule #2 forbids. The cooldown bounds the parry rate no matter how the shield is
 * worked, and it is what makes the flicker re-raise (lower the shield, raise it again) worth
 * nothing: a new raise re-arms the window, but the cooldown still gates the payout.
 */
public final class ParryRules {

    private ParryRules() {
    }

    /**
     * Ticks of use before vanilla's {@code LivingEntity.isBlocking} lets a shield block anything at
     * all (decompiled 1.20.1: {@code useDuration - useItemRemaining >= 5}). The handler records the
     * raise at the use-start tick, so the first {@value} ticks of the window can never produce a
     * blocked hit — the window's real width is what clears this gate, which is why the default
     * below must stay comfortably above it.
     */
    public static final int SHIELD_RAISE_DELAY_TICKS = 5;

    /**
     * Ticks after the shield starts rising in which a block is a Perfect Parry. 11 ticks gives a
     * deliberate read-and-react window: too tight to hit by accident, too short to hold-and-hope.
     *
     * <p><strong>Why 11 and not the 6 this shipped with.</strong> Vanilla's
     * {@code LivingEntity.isBlocking} gates a shield behind <em>five ticks of use</em> before it can
     * block anything (decompiled 1.20.1: {@code useDuration - useItemRemaining >= 5}), and the
     * handler records the raise at the use-start tick — so ticks 0–4 of the window can never
     * produce a blocked hit at all. A 6-tick window therefore left only 2 blockable ticks
     * (~100 ms), which the first live pass read as "needs frame-perfect timing". 11 leaves 7
     * blockable ticks (~350 ms), the read-and-react feel the 6 was designed to be.
     */
    public static final int DEFAULT_WINDOW_TICKS = 11;

    /**
     * Ticks after a successful parry during which no second parry can land. 40 ticks (2 s) is the
     * anti-flicker bound — see the class comment for why removing it re-opens the mash.
     */
    public static final int DEFAULT_COOLDOWN_TICKS = 40;

    /**
     * Ticks the parried attacker is staggered: a movement slow, plus an attack-charge reset for
     * player attackers. Brief by design — a parry buys one beat of breathing room, not a stun.
     */
    public static final int DEFAULT_STAGGER_TICKS = 20;

    /**
     * Balance-gauge points a perfect parry pulls the wielder back toward center. A parry is the
     * system's reward for composure, so it leans the gauge the same way — small enough that the
     * pull is a nudge, not a second {@code Equinox Slash}. 0 disables it.
     */
    public static final int DEFAULT_BALANCE_PULL = 3;

    /** Map sentinel: no shield raise was ever recorded for this player. */
    public static final long NO_RAISE = Long.MIN_VALUE;

    /** Map sentinel: this player has never landed a parry. */
    public static final long NEVER_PARRIED = Long.MIN_VALUE;

    /**
     * The window rule, as one pure function over ticks.
     *
     * @param raiseTick      the game tick the shield started rising, or {@link #NO_RAISE}
     * @param hitTick        the game tick the blocked hit landed
     * @param lastParryTick  the game tick of this player's last successful parry, or {@link #NEVER_PARRIED}
     * @param windowTicks    the parry window (from config)
     * @param cooldownTicks  the parry cooldown (from config)
     */
    public static boolean isParry(long raiseTick, long hitTick, long lastParryTick,
                                  int windowTicks, int cooldownTicks) {
        if (raiseTick == NO_RAISE) return false;          // never raised (or the record was lost) — not a parry
        if (hitTick < raiseTick) return false;            // hit predates the raise — paranoia, but cheap
        if (hitTick - raiseTick > windowTicks) return false;   // held too long: a block, not a parry
        if (lastParryTick != NEVER_PARRIED && hitTick - lastParryTick < cooldownTicks) {
            return false;                                 // still cooling down from the last parry
        }
        return true;
    }

    /**
     * The gauge rule: how far a parry moves the balance toward center.
     *
     * <p>The pull always stops <em>at</em> center, never past it — a parry steadies the wielder; it
     * does not fling them to the opposite pole. {@link com.ember.duality.capability.PlayerDualityData#addBalance}
     * clamps at ±100 but happily crosses 0, so this clamp lives here, in the one place the parry's
     * effect on the gauge is defined.
     *
     * @param balance the current gauge reading, −100..100
     * @param pull    points to move toward center (from config); 0 or negative leaves the gauge alone
     * @return the new gauge reading
     */
    public static int pullTowardCenter(int balance, int pull) {
        if (balance == 0 || pull <= 0) return balance;
        int step = Math.min(pull, Math.abs(balance));
        return balance > 0 ? balance - step : balance + step;
    }
}
