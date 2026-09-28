package com.ember.duality.saber;

/**
 * The Secret Saber's numbers, in one place — the single authority the item, the tooltip and the tests
 * all read, so a rebalance cannot move the damage and leave the item advertising the old figure.
 *
 * <p>Same convention as {@link com.ember.duality.item.LegendaryRules}: constants live on a rules class
 * rather than as private literals inside the item, because the item is not the only reader.
 */
public final class SaberRules {

    private SaberRules() {}

    /**
     * Melee damage above the saber's Netherite-tier sword base, applied per validated hit inside the
     * active window.
     *
     * <p>The saber's identity is speed, so the per-hit figure stays deliberately moderate: 8.0 on top of
     * the Netherite line (7 attack damage), in the active window only, with the chain — not the number —
     * carrying the output.
     */
    public static final float BONUS_DAMAGE = 8.0f;

    /**
     * How far the active window's sweep reaches, in blocks, measured from the wielder.
     *
     * <p>Longer than a vanilla sword's reach on purpose — the blade is long — but well inside the
     * {@code Player.getEntityReach()} attribution distance so the hit is honest melee, never a ranged
     * attack in disguise.
     */
    public static final double SWEEP_REACH = 4.0;

    /**
     * Half-angle of the forward arc the active window sweeps, in degrees.
     *
     * <p>The arc matches the visible slash: wide enough that the horizontal reads as a lateral cut,
     * narrow enough that the saber never hits something standing beside or behind the wielder.
     */
    public static final double SWEEP_ARC_DEGREES = 75.0;

    /**
     * The chain length: consecutive swings cycle the four directions in order, and the cycle's index
     * is what picks the next swing's shape.
     */
    public static final int CHAIN_LENGTH = SaberAttackState.SlashDirection.values().length;

    // ------------------------------------------------------------------
    // Combo beam finisher
    // ------------------------------------------------------------------

    /**
     * How many consecutive swings arm the beam finisher. The fifth swing of an unbroken combo fires the
     * forward sword-beam. Swings are counted as <em>performed</em>, not as landed hits — a swing at air
     * still advances the combo.
     */
    public static final int COMBO_FINISHER_COUNT = 5;

    /**
     * The window, in ticks, within which the next swing must begin to keep the combo alive. A swing whose
     * start is more than this many ticks after the previous swing's start restarts the count at one. Set
     * comfortably above the swing cadence ({@code SaberAttackState.nextSwingAllowedAt} ~16t) so a normal
     * fast chain stays counted, but a pause resets it — the finisher is earned by a sustained flurry.
     */
    public static final int COMBO_WINDOW_TICKS = 40;

    /**
     * The beam's damage as a fraction of the saber's base slash damage. The finisher costs no extra number
     * of its own: it deals half of what the melee sweep would ({@code saberBonusDamage() ×
     * tier.damageMultiplier()}), so a rebalance of the melee line moves the beam with it and the tier
     * multiplier makes ZX's beam stronger without a second figure.
     */
    public static final float BEAM_DAMAGE_FRACTION = 0.5f;

    /** How far the beam travels before it expires, in blocks. */
    public static final double BEAM_RANGE = 24.0;

    /** The beam's flight speed, in blocks per tick. */
    public static final double BEAM_SPEED = 1.5;

    /** Hard lifetime cap for the beam, in ticks — a floor under {@link #BEAM_RANGE} / {@link #BEAM_SPEED}. */
    public static final int BEAM_LIFETIME_TICKS = 20;

    // ------------------------------------------------------------------
    // Charged heavy slash (hold right-click)
    // ------------------------------------------------------------------

    /** How long right-click must be held before a release counts as a charged slash, in ticks (~1s). */
    public static final int CHARGE_TICKS = 20;

    /** Cooldown after a charged slash before another may be charged, in ticks (3s). Does not reset the combo. */
    public static final int CHARGE_COOLDOWN_TICKS = 60;

    /**
     * The charged slash's damage multiplier over the base slash line, on top of the tier multiplier: a
     * charged hit deals {@code saberBonusDamage() × tier.damageMultiplier() × CHARGED_DAMAGE_MULT}. The
     * "big committed hit" to the chain's fast flurry.
     */
    public static final float CHARGED_DAMAGE_MULT = 2.0f;

    /** The charged slash's sweep reach, in blocks — wider than {@link #SWEEP_REACH} for the heavy read. */
    public static final double CHARGED_SWEEP_REACH = 5.5;

    /** Half-angle of the charged slash's forward arc, in degrees — wider than {@link #SWEEP_ARC_DEGREES}. */
    public static final double CHARGED_SWEEP_ARC_DEGREES = 100.0;

    // ------------------------------------------------------------------
    // Plunge attack (airborne + attack → downward slam)
    // ------------------------------------------------------------------

    /** Downward velocity, in blocks/tick, the wielder is driven at when a plunge begins. */
    public static final double PLUNGE_DIVE_SPEED = 1.6;

    /** Radius of the ground-slam AoE on impact, in blocks. */
    public static final double PLUNGE_RADIUS = 3.0;

    /**
     * The plunge's damage multiplier over the base slash line, on top of the tier multiplier:
     * {@code saberBonusDamage() × tier.damageMultiplier() × PLUNGE_DAMAGE_MULT}, plus the fall bonus.
     */
    public static final float PLUNGE_DAMAGE_MULT = 1.5f;

    /** Extra impact damage per block fallen during the dive — the higher the slam, the harder it lands. */
    public static final float PLUNGE_FALL_BONUS_PER_BLOCK = 0.25f;

    /** Ceiling on the fall bonus, so a plunge from the build limit cannot one-shot. */
    public static final float PLUNGE_FALL_BONUS_CAP = 8.0f;

    /** Cooldown after a plunge before another may begin, in ticks. */
    public static final int PLUNGE_COOLDOWN_TICKS = 30;

    /** Safety abort: a plunge that has not landed within this many ticks is dropped (stuck / caught on geometry). */
    public static final int PLUNGE_TIMEOUT_TICKS = 100;
}
