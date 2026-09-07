package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonTimings.Clip;

import java.util.function.Predicate;

/**
 * The four attacks of the first combat slice, and every tuning number they need, in one place.
 *
 * <p>WHY THIS FILE EXISTS. Phase 4 built a clock; it deliberately knows nothing about damage, reach or
 * cadence. Those are gameplay numbers, and the brief for this phase is explicit that they must be named
 * and centralised rather than buried at the call site that happens to need them. So every number a Phase 5
 * attack needs is a field of this enum, and the classes that act on them - {@link WardenDragonHitVolume}
 * for geometry, {@link WardenDragonImpact} for damage - hold none of their own.
 *
 * <p>WHERE THE NUMBERS COME FROM. Almost none of them were chosen here. The dragon's attributes were
 * already set at parity with the vanilla Warden, so the vanilla Warden is the source for the rest:
 * {@code WardenAi.MELEE_ATTACK_COOLDOWN} is 18, {@code SonicBoom.COOLDOWN} is 40, {@code SonicBoom} deals
 * {@code 10.0F} at {@code DISTANCE_XZ} 15 / {@code DISTANCE_Y} 20 and pushes by 2.5 horizontal / 0.5
 * vertical. Melee damage is not a number here at all: it is the {@code ATTACK_DAMAGE} attribute, spent
 * through vanilla's own {@code Mob.doHurtTarget}. The arc widths are the two thresholds the mod already
 * uses for cone and line selection in {@code SkillTargetSelector}, so a Warden Dragon cone means what a
 * Sigil cone means. What genuinely was decided here is listed in the Phase 5 report rather than hidden:
 * the four reaches, the four origin heights, the four vertical extents, and CLAW_L's axis offset.
 *
 * <p>NO TIMING IS RESTATED. Marker ticks, clip lengths and whether a clip carries a
 * {@code SECONDARY_IMPACT} are read from {@link WardenDragonTimings} every time they are needed. A
 * cooldown is therefore expressed as the <em>gap</em> after the clip rather than as a total, because a
 * total would be a clip length copied into a second file - exactly the drift the generated table exists to
 * prevent.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §9 (slice tick table), §12 (marker census)
 * docs/WardenDragon/PHASE5_FIRST_COMBAT_SLICE.md (the source of every number below)
 */
public enum WardenDragonAttack {

    /**
     * A close frontal bite. The shortest reach of the four, and the tightest vertical band, because a bite
     * is a point the head arrives at rather than a limb sweeping through a volume.
     *
     * <p>Centred low on the body rather than at the dragon's head height. The volume is where the attack
     * <em>lands</em>, and a head that bites a player has come down to the player; a band centred at 0.85 of
     * an eight-block dragon would sit almost three blocks above the tallest thing it is trying to eat.
     */
    BITE("WD_BITE", ReachBasis.BODY_SURFACE, 1.5, Arc.CONE, 0.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.MELEE),

    /**
     * A left forelimb sweep. Longer and taller than the bite - the whole limb travels, so more of the
     * vertical is dangerous - and biased to the side it swings from: the arc is the half-plane in front of
     * the dragon, turned an eighth of a turn to its left.
     */
    CLAW_L("WD_CLAW_L", ReachBasis.BODY_SURFACE, 2.5, Arc.HALF_PLANE, -45.0f, 0.35, 3.0,
            DamageKind.MELEE, Gap.MELEE),

    /**
     * A radial slam. The only attack with no facing at all, and the only one whose vertical extent is
     * deliberately tight: a shockwave travelling along the ground should miss something in the air.
     */
    GROUND_POUND("WD_GROUND_POUND", ReachBasis.BODY_SURFACE, 4.0, Arc.FULL_CIRCLE, 0.0f, 0.0, 2.0,
            DamageKind.MELEE, Gap.MELEE),

    /**
     * A forward sonic beam. Reach and vertical extent are the vanilla Warden's own 15 and 20, measured
     * from the entity rather than from its body for the same reason vanilla measures them that way.
     */
    SONIC_ROAR("WD_SONIC_ROAR", ReachBasis.ENTITY_CENTRE, 15.0, Arc.LINE, 0.0f, 0.55, 20.0,
            DamageKind.SONIC, Gap.SONIC);

    /**
     * The dot-product thresholds an arc accepts.
     *
     * <p>A holder class rather than six fields of the enum for a language reason, not a design one: an
     * enum's constants are declared first, and a constant declared after them cannot be named by their
     * initialisers even though it is a compile-time constant. Qualifying through a nested class is the
     * shortest way to keep the numbers named and keep them in this file.
     *
     * <p>The values are the ones {@code SkillTargetSelector} already uses, so "cone" and "line" mean one
     * thing across the mod. {@code SkillTargetShapeTest} asserts what angles they actually are, which
     * matters because a threshold named for the wrong angle is a silent mistake: {@code dot >= 0.5} is a
     * 120-degree cone, not a 60-degree one.
     */
    static final class Arc {
        /** Everything, in every direction. The sentinel that makes an attack facing-independent. */
        static final double FULL_CIRCLE = -1.0;
        /** Everything in front of the axis: a 180-degree sweep. */
        static final double HALF_PLANE = 0.0;
        /** {@code SkillTargetSelector}'s CONE: 120 degrees wide. */
        static final double CONE = 0.5;
        /** {@code SkillTargetSelector}'s LINE: about 61 degrees wide. */
        static final double LINE = 0.86;

        private Arc() {
        }
    }

    /** Ticks of idle between a clip finishing and the same attack being allowed again. */
    static final class Gap {
        /** Vanilla {@code WardenAi.MELEE_ATTACK_COOLDOWN}. */
        static final int MELEE = 18;
        /** Vanilla {@code SonicBoom.COOLDOWN}. */
        static final int SONIC = 40;

        private Gap() {
        }
    }

    // ===== SONIC DAMAGE AND PUSH =====
    // Verbatim from vanilla SonicBoom.tick(). Kept flat rather than scaled off ATTACK_DAMAGE because
    // minecraft:sonic_boom is in the bypasses_armor tag and melee is not: the same number through the two
    // paths is not the same hit, and 30 unarmoured-equivalent damage is three times the melee value
    // against anything wearing armour.

    /** Vanilla sonic boom damage. */
    public static final float SONIC_DAMAGE = 10.0F;
    /** Vanilla sonic boom horizontal push, before the target's knockback resistance is applied. */
    public static final double SONIC_PUSH_HORIZONTAL = 2.5;
    /** Vanilla sonic boom vertical push, before the target's knockback resistance is applied. */
    public static final double SONIC_PUSH_VERTICAL = 0.5;

    /** Whether a reach is measured from the dragon's collision box or from its position. */
    public enum ReachBasis {
        /**
         * Out from the edge of the collision box. Melee reaches use this so that resolving blocker B2 -
         * the entity's size is still undecided - moves the volumes with the body instead of leaving a
         * bigger dragon unable to reach past its own snout.
         */
        BODY_SURFACE,
        /** Out from the entity's position, ignoring its width. Only the sonic beam, which copies vanilla. */
        ENTITY_CENTRE
    }

    /** Which damage pipeline an impact spends. */
    public enum DamageKind {
        /** Vanilla {@code Mob.doHurtTarget}: the {@code ATTACK_DAMAGE} attribute, with its knockback. */
        MELEE,
        /** Vanilla's sonic boom source and its flat damage, which armour does not reduce. */
        SONIC
    }

    private final String clipName;
    private final ReachBasis reachBasis;
    private final double reach;
    private final double arcDot;
    private final float axisOffsetDegrees;
    private final double originHeightFraction;
    private final double verticalReach;
    private final DamageKind damageKind;
    private final int cooldownGapTicks;

    WardenDragonAttack(String clipName, ReachBasis reachBasis, double reach, double arcDot,
                       float axisOffsetDegrees, double originHeightFraction, double verticalReach,
                       DamageKind damageKind, int cooldownGapTicks) {
        this.clipName = clipName;
        this.reachBasis = reachBasis;
        this.reach = reach;
        this.arcDot = arcDot;
        this.axisOffsetDegrees = axisOffsetDegrees;
        this.originHeightFraction = originHeightFraction;
        this.verticalReach = verticalReach;
        this.damageKind = damageKind;
        this.cooldownGapTicks = cooldownGapTicks;
    }

    /** The authored clip this attack plays. One of the 43, and never a looping one. */
    public String clipName() {
        return this.clipName;
    }

    /**
     * The authored timing, looked up rather than cached, so this enum holds no copy of it. Never null for
     * the four slice attacks; {@code WardenDragonAttackTest} is what keeps that true.
     */
    public Clip clip() {
        return WardenDragonTimings.of(this.clipName);
    }

    /**
     * How far the volume reaches horizontally, resolved against the body width it is measured from.
     *
     * @param bbWidth the dragon's collision box width
     */
    public double horizontalReach(double bbWidth) {
        return this.reachBasis == ReachBasis.BODY_SURFACE ? bbWidth * 0.5 + this.reach : this.reach;
    }

    /** The dot-product threshold the arc accepts, or {@link Arc#FULL_CIRCLE} for a radial attack. */
    public double arcDot() {
        return this.arcDot;
    }

    /** True when the attack has no facing, so nothing can step out of its way by standing behind it. */
    public boolean isRadial() {
        return this.arcDot == Arc.FULL_CIRCLE;
    }

    /** Degrees the arc's axis is turned from the dragon's facing. Negative is left. */
    public float axisOffsetDegrees() {
        return this.axisOffsetDegrees;
    }

    /**
     * Where up the dragon the volume is centred, as a fraction of its height. 0 is its feet.
     *
     * <p>A fraction so the volumes move with the body if blocker B2 resolves to a different size, but the
     * fractions themselves are calibrated against the height registered today (8), together with
     * {@link #verticalReach} in blocks. {@code WardenDragonHitVolumeTest} asserts the property that
     * calibration exists for - a player standing on the ground is inside every melee volume - so a size
     * change in Phase 7 breaks a test rather than quietly lifting the dragon's attacks over its victims.
     */
    public double originHeightFraction() {
        return this.originHeightFraction;
    }

    /** Half-height of the volume around its origin. */
    public double verticalReach() {
        return this.verticalReach;
    }

    public DamageKind damageKind() {
        return this.damageKind;
    }

    /** Ticks of idle between this clip finishing and the same attack being allowed again. */
    public int cooldownGapTicks() {
        return this.cooldownGapTicks;
    }

    /**
     * What to pass {@link WardenDragonCombat#beginAttack}: the clip's own length plus the tick that closes
     * it plus the gap.
     *
     * <p>Phase 4 measures a cooldown from the tick the attack <em>starts</em>, so a cooldown shorter than
     * the clip is entirely swallowed by the clip and means nothing. The length is read from the generated
     * table on every call rather than restated, which is the whole reason the gap is the tunable number and
     * the total is not.
     */
    public int cooldownTicks() {
        return this.clip().lengthTicks() + 1 + this.cooldownGapTicks;
    }

    /** Whether the authored clip carries a second impact. Read from the table, never declared here. */
    public boolean hasSecondaryImpact() {
        return this.clip().hasSecondaryImpact();
    }

    /**
     * The attack to use, or null if none can be.
     *
     * <p>Deliberately not weighted, scored or random. It walks the four attacks in declaration order
     * starting one past whatever was used last and takes the first that both reaches the target and is off
     * cooldown. That is enough to satisfy every requirement this phase actually has - no spam, no
     * repetition, every attack exercised, a long-reach attack chosen when nothing else reaches - while
     * being a pure function of three arguments and so testable without a world. Scoring belongs with
     * {@code CombatAPI}, which needs an encounter id the dragon will not have until Phase 7.
     *
     * @param horizontalDistanceSqr squared horizontal distance from the dragon to the target's box
     * @param bbWidth               the dragon's collision box width
     * @param lastUsed              the previous attack, or null if none
     * @param ready                 whether an attack is off cooldown
     */
    public static WardenDragonAttack select(double horizontalDistanceSqr, double bbWidth,
                                            WardenDragonAttack lastUsed,
                                            Predicate<WardenDragonAttack> ready) {
        WardenDragonAttack[] all = values();
        int start = lastUsed == null ? 0 : (lastUsed.ordinal() + 1) % all.length;
        for (int i = 0; i < all.length; i++) {
            WardenDragonAttack candidate = all[(start + i) % all.length];
            double reach = candidate.horizontalReach(bbWidth);
            if (horizontalDistanceSqr <= reach * reach && ready.test(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** The attack that plays {@code clipName}, or null. The inverse of {@link #clipName()}. */
    public static WardenDragonAttack byClip(String clipName) {
        for (WardenDragonAttack attack : values()) {
            if (attack.clipName.equals(clipName)) {
                return attack;
            }
        }
        return null;
    }

    /** The longest reach any of the four has, which is how far a target is worth considering at all. */
    public static double maxHorizontalReach(double bbWidth) {
        double max = 0.0;
        for (WardenDragonAttack attack : values()) {
            max = Math.max(max, attack.horizontalReach(bbWidth));
        }
        return max;
    }
}
