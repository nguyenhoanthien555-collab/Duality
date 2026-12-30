package com.ember.duality.wardendragon;

import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;

/**
 * The four encounter phases of the Warden Dragon fight, and everything the fight layers on top of a
 * phase that is not a per-attack tuning number.
 *
 * <p>WHAT LIVES HERE AND WHAT DOES NOT. A phase owns three things: the clip its transition plays,
 * the boss bar colour it turns, and the two global dials the fight escalates with - how much of the
 * cross-attack cadence is relieved, and how fast the dragon closes. It deliberately does
 * <em>not</em> own the health fraction that triggers it: the thresholds are the entity's, pinned
 * where the transition logic lives by {@code WardenDragonBossContractTest}, so that the fraction and
 * the branch that compares against it cannot drift into different files.
 *
 * <p>THE TRANSITION CLIPS ARE THE AUTHORED ROARS. Wrath announces with {@code WD_TERRITORIAL_ROAR}
 * and Warden's Fury with {@code WD_PRIMORDIAL_ROAR}, which is what the three-phase system already
 * did. The final phase announces with {@code WD_CORE_VENT}: the dragon visibly vents its own core,
 * which is the same clip the defensive skill plays in Warden's Fury. Playing it as a transition is
 * safe because damage dispatch requires the machine to be in {@code ATTACKING}, and a transition
 * runs in {@code PHASE_TRANSITION} - the moment is presentation and lock, not the skill itself.
 *
 * <p>CADENCE RELIEF, NOT ATTRIBUTE INFLATION. A phase does not raise health, damage or armour. It
 * shortens the idle between attacks by {@link #cadenceReliefTicks} and quickens the approach by
 * {@link #approachSpeed}. The per-clip cooldowns the machine enforces are never relieved, so a
 * phase cannot make one attack spammable; relief only lets the dragon reach for the <em>next</em>
 * different skill sooner.
 */
public enum WardenDragonBossPhase {

    /**
     * Phase I - the base language. Every attack is readable, frontal or radial, and teaches the
     * telegraph grammar every later phase assumes: something glows and rumbles, then it lands.
     */
    AWAKENED(0, null, BossEvent.BossBarColor.PURPLE, 2, 1.08D),

    /**
     * Phase II - escalation. The wing slam, the breath stream, the dash and the dive arrive; the
     * dragon begins answering crowds and gaps rather than only what stands in front of it.
     */
    WRATH(1, "WD_TERRITORIAL_ROAR", BossEvent.BossBarColor.PINK, 6, 1.16D),

    /**
     * Phase III - arena control. Ground zones, the grab, and the core vent arrive; the fight stops
     * being about the dragon's body and starts being about where standing is safe.
     */
    WARDENS_FURY(2, "WD_PRIMORDIAL_ROAR", BossEvent.BossBarColor.RED, 10, 1.24D),

    /**
     * The final phase. Deterministic, visually unmistakable, and terminal in every sense but the
     * machine's: it does not scale anything infinitely, it adds exactly one skill - the ultimate -
     * and it relieves cadence by the largest bounded amount the table defines.
     */
    ENRAGED(3, "WD_CORE_VENT", BossEvent.BossBarColor.WHITE, 14, 1.32D);

    private final int syncId;
    private final String transitionClip;
    private final BossEvent.BossBarColor barColor;
    private final int cadenceReliefTicks;
    private final double approachSpeed;

    WardenDragonBossPhase(int syncId, String transitionClip, BossEvent.BossBarColor barColor,
                          int cadenceReliefTicks, double approachSpeed) {
        this.syncId = syncId;
        this.transitionClip = transitionClip;
        this.barColor = barColor;
        this.cadenceReliefTicks = cadenceReliefTicks;
        this.approachSpeed = approachSpeed;
    }

    /** The synched {@code BOSS_PHASE} value. Contiguous from zero and stable: it is save data. */
    public int syncId() {
        return this.syncId;
    }

    /**
     * The clip the transition into this phase plays, or null for the base phase a fight starts in.
     * Always one of the 43 canonical clips; {@code WardenDragonBossPhaseTest} keeps that true.
     */
    public String transitionClip() {
        return this.transitionClip;
    }

    public BossEvent.BossBarColor barColor() {
        return this.barColor;
    }

    /** Ticks subtracted from the cross-attack decision gap while this phase runs. */
    public int cadenceReliefTicks() {
        return this.cadenceReliefTicks;
    }

    /** The approach speed multiplier the attack goal passes to navigation in this phase. */
    public double approachSpeed() {
        return this.approachSpeed;
    }

    /** Whether the fight has reached at least {@code other}. Phase order is declaration order. */
    public boolean atLeast(WardenDragonBossPhase other) {
        return this.ordinal() >= other.ordinal();
    }

    /**
     * The phase a synched id names. Clamped rather than thrown: the id crosses a network and a save
     * file, and a corrupt value must not take a tick down with it - it lands on the nearest real
     * phase instead.
     */
    public static WardenDragonBossPhase bySyncId(int syncId) {
        WardenDragonBossPhase[] values = values();
        return values[Mth.clamp(syncId, 0, values.length - 1)];
    }
}
