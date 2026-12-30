package com.ember.duality.wardendragon;

/**
 * Pure, Minecraft-free Sonic Poise & Resonance Shatter tracker for the Warden Dragon.
 *
 * <p>Owned by {@link WardenDragonEntity} alongside {@link WardenDragonCombat} and
 * {@link WardenDragonBrain}, and kept free of Minecraft imports so the entire poise-break,
 * decay, shatter vulnerability window, and Sonic Roar bisect window can be driven headlessly
 * in unit tests.
 *
 * <p>Rules:
 * <ul>
 *   <li>Poise range: {@code 0.0F..100.0F}.</li>
 *   <li>Decay: after {@link #DECAY_DELAY_TICKS} (120t = 6s) without poise hits, decays slowly
 *       by {@link #DECAY_PER_TICK} (0.25F/tick).</li>
 *   <li>Break: reaching {@code >= 100.0F} resets poise to {@code 0}, sets
 *       {@code shatterTicks = 90} (4.5s), and interrupts any active non-phase-transition attack
 *       into {@code WD_HIT_STAGGER} (48t).</li>
 *   <li>Damage multiplier precedence:
 *       {@code PHASE_TRANSITION (0.15F)} > {@code CORE_VENT (0.90F)} >
 *       {@code RESONANCE_SHATTER (0.65F)} > {@code DEFAULT (0.30F)}.</li>
 * </ul>
 */
public final class WardenDragonPoise {

    public static final float MAX_POISE = 100.0F;
    public static final int DECAY_DELAY_TICKS = 120;
    public static final float DECAY_PER_TICK = 0.25F;
    public static final int SHATTER_DURATION_TICKS = 90;
    public static final float DEFAULT_DAMAGE_MULTIPLIER = 0.24F;
    public static final float PHASE_TRANSITION_DAMAGE_MULTIPLIER = 0.15F;
    public static final float CORE_VENT_DAMAGE_MULTIPLIER = 0.90F;
    public static final float SHATTER_DAMAGE_MULTIPLIER = 0.62F;
    public static final int SONIC_ROAR_IMPACT_WINDOW_START = 36;
    public static final int SONIC_ROAR_IMPACT_WINDOW_END = 62;
    public static final float SONIC_ROAR_BISECT_POISE_DAMAGE = 45.0F;
    public static final String STAGGER_CLIP = "WD_HIT_STAGGER";

    private float poise;
    private int ticksSinceLastHit;
    private int shatterTicks;

    /**
     * Applies poise damage against the dragon.
     *
     * @return {@code true} if poise reached {@link #MAX_POISE} and triggered a Resonance Shatter break
     */
    public boolean applyPoiseDamage(float amount, WardenDragonCombat combat) {
        if (!Float.isFinite(amount) || amount <= 0.0F || combat == null) {
            return false;
        }
        WardenDragonState state = combat.state();
        if (state == WardenDragonState.PHASE_TRANSITION || state.isTerminal()) {
            return false;
        }

        this.ticksSinceLastHit = 0;
        float updated = this.poise + amount;
        if (updated < MAX_POISE) {
            this.poise = updated;
            return false;
        }

        // Poise break! Reset poise, open 4.5s Resonance Shatter window, and force WD_HIT_STAGGER.
        this.poise = 0.0F;
        this.shatterTicks = SHATTER_DURATION_TICKS;
        combat.beginPoiseBreakStagger(STAGGER_CLIP);
        return true;
    }

    /** Advances one server tick: counts down shatter duration and decays idle poise after 120t. */
    public void tick() {
        if (this.shatterTicks > 0) {
            this.shatterTicks--;
        }
        this.ticksSinceLastHit++;
        if (this.ticksSinceLastHit > DECAY_DELAY_TICKS && this.poise > 0.0F) {
            this.poise = Math.max(0.0F, this.poise - DECAY_PER_TICK);
        }
    }

    /** Clears poise and shatter state (used on death). */
    public void reset() {
        this.poise = 0.0F;
        this.ticksSinceLastHit = 0;
        this.shatterTicks = 0;
    }

    /** Restores saved poise and shatter ticks on NBT load. */
    public void restore(float savedPoise, int savedShatterTicks) {
        this.poise = Float.isFinite(savedPoise)
                ? Math.max(0.0F, Math.min(MAX_POISE, savedPoise))
                : 0.0F;
        this.shatterTicks = Math.max(0, Math.min(SHATTER_DURATION_TICKS, savedShatterTicks));
        this.ticksSinceLastHit = 0;
    }

    public float poise() {
        return this.poise;
    }

    public int shatterTicks() {
        return this.shatterTicks;
    }

    public boolean isShattered() {
        return this.shatterTicks > 0;
    }

    public int ticksSinceLastHit() {
        return this.ticksSinceLastHit;
    }

    /**
     * Resolves the incoming damage multiplier respecting exact boss armor precedence:
     * phase transition (0.15F) always wins, then core vent (0.90F), then resonance shatter (0.65F),
     * then outer sculk armor (0.30F).
     */
    public float resolveDamageMultiplier(WardenDragonState state, boolean coreVentOpen) {
        return resolveDamageMultiplier(state, coreVentOpen, this.isShattered());
    }

    public static float resolveDamageMultiplier(WardenDragonState state,
                                                boolean coreVentOpen,
                                                boolean resonanceShattered) {
        if (state == WardenDragonState.PHASE_TRANSITION) {
            return PHASE_TRANSITION_DAMAGE_MULTIPLIER;
        }
        if (coreVentOpen) {
            return CORE_VENT_DAMAGE_MULTIPLIER;
        }
        if (resonanceShattered) {
            return SHATTER_DAMAGE_MULTIPLIER;
        }
        return DEFAULT_DAMAGE_MULTIPLIER;
    }

    /**
     * Returns true when {@code combat} is actively attacking with {@code WD_SONIC_ROAR} inside the
     * bisect parry window ({@code 36..62}, covering primary impact tick 42 and secondary impact tick 56).
     */
    public static boolean isSonicRoarImpactWindow(WardenDragonCombat combat) {
        if (combat == null || !combat.state().isAttacking()) {
            return false;
        }
        if (!WardenDragonAttack.SONIC_ROAR.clipName().equals(combat.clipName())) {
            return false;
        }
        int elapsed = combat.elapsed();
        return elapsed >= SONIC_ROAR_IMPACT_WINDOW_START && elapsed <= SONIC_ROAR_IMPACT_WINDOW_END;
    }
}
