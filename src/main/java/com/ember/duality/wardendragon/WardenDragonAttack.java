package com.ember.duality.wardendragon;

import com.ember.duality.element.ElementIds;
import com.ember.duality.wardendragon.WardenDragonTimings.Clip;
import net.minecraft.resources.ResourceLocation;

/**
 * Every attack of the boss kit, and every tuning number they need, in one place.
 *
 * <p>WHY THIS FILE EXISTS. Phase 4 built a clock; it deliberately knows nothing about damage, reach or
 * cadence. Those are gameplay numbers, and the brief for this phase is explicit that they must be named
 * and centralised rather than buried at the call site that happens to need them. So every number an
 * attack needs is a field of this enum, and the classes that act on them - {@link WardenDragonHitVolume}
 * for geometry, {@link WardenDragonImpact} for damage, {@link WardenDragonBrain} for selection - hold
 * none of their own.
 *
 * <p>WHERE THE NUMBERS COME FROM. The Phase 5 slice took its numbers from the vanilla Warden, and those
 * are kept and named: {@code WardenAi.MELEE_ATTACK_COOLDOWN} is 18, {@code SonicBoom.COOLDOWN} is 40,
 * {@code SonicBoom} deals {@code 10.0F} at {@code DISTANCE_XZ} 15 / {@code DISTANCE_Y} 20 and pushes by
 * 2.5 horizontal / 0.5 vertical. Melee damage is not a number here at all: it is the
 * {@code ATTACK_DAMAGE} attribute, spent through vanilla's own {@code Mob.doHurtTarget}. The arc widths
 * are the two thresholds the mod already uses for cone and line selection in {@code SkillTargetSelector},
 * so a Warden Dragon cone means what a Sigil cone means. What the boss kit genuinely decided here - the
 * reaches, origin heights, vertical extents, axis offsets, gaps of the seventeen skills the slice did
 * not have, and the {@link Kit} identity of each - is listed in the master boss report rather than
 * hidden.
 *
 * <p>NO TIMING IS RESTATED. Marker ticks, clip lengths and whether a clip carries a
 * {@code SECONDARY_IMPACT} are read from {@link WardenDragonTimings} every time they are needed. A
 * cooldown is therefore expressed as the <em>gap</em> after the clip rather than as a total, because a
 * total would be a clip length copied into a second file - exactly the drift the generated table exists
 * to prevent.
 *
 * <p>DECLARATION ORDER IS THE ROTATION. The brain walks the constants in declaration order starting one
 * past whatever was used last, so the order below is the order a player meets the kit in: the Phase I
 * language first, the Wrath answers, the Warden's Fury arena skills, and the one ultimate last.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §9 (slice tick table), §12 (marker census)
 * docs/WardenDragon/PHASE5_FIRST_COMBAT_SLICE.md (the source of the slice numbers)
 */
public enum WardenDragonAttack {

    // ===== PHASE I - AWAKENED: the readable base language =====

    /**
     * A close frontal bite. The shortest reach of the kit, and the tightest vertical band, because a bite
     * is a point the head arrives at rather than a limb sweeping through a volume.
     *
     * <p>Centred low on the body rather than at the dragon's head height. The volume is where the attack
     * <em>lands</em>, and a head that bites a player has come down to the player; a band centred at 0.85 of
     * an eight-block dragon would sit almost three blocks above the tallest thing it is trying to eat.
     */
    BITE("WD_BITE", ReachBasis.BODY_SURFACE, 2.2, Arc.CONE, 0.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.MELEE),

    /**
     * A left forelimb sweep. Longer and taller than the bite - the whole limb travels, so more of the
     * vertical is dangerous - and biased to the side it swings from. On the det=-1 G1 mesh with the
     * 180-degree facing turn, {@code DEF_Arm1_L} (-X) renders on the -X side when facing +Z, which is
     * positive yaw offset ({@code directionFromRotation(0, +45)} = (-0.707, +0.707)). Opens the authored
     * claw-claw-bite chain.
     */
    CLAW_L("WD_CLAW_L", ReachBasis.BODY_SURFACE, 3.4, Arc.HALF_PLANE, 45.0f, 0.35, 3.0,
            DamageKind.MELEE, Gap.MELEE),

    /** The right forelimb sweep: {@link #CLAW_L} mirrored, and the middle link of the claw chain. */
    CLAW_R("WD_CLAW_R", ReachBasis.BODY_SURFACE, 3.4, Arc.HALF_PLANE, -45.0f, 0.35, 3.0,
            DamageKind.MELEE, Gap.MELEE, Kit.melee(WardenDragonBossPhase.AWAKENED)),

    /**
     * A hind claw at whatever is harassing the dragon's rear {@code _L} flank (positive yaw offset on
     * the rendered G1 mesh). Phase I teaches that the dragon's behind is not free: the hind claws and
     * tail sweeps answer flankers without the dragon having to turn first. Chains into the right hind claw.
     */
    HIND_CLAW_L("WD_HIND_CLAW_L", ReachBasis.BODY_SURFACE, 2.5, Arc.CONE, 150.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.SWEEP, Kit.melee(WardenDragonBossPhase.AWAKENED)),

    /** The rear {@code _R} hind claw. The second link of the rear answer. */
    HIND_CLAW_R("WD_HIND_CLAW_R", ReachBasis.BODY_SURFACE, 2.5, Arc.CONE, -150.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.SWEEP, Kit.melee(WardenDragonBossPhase.AWAKENED)),

    /**
     * A tail sweep across the rear {@code _L} side, twin impact by authorship. Longer than the hind claws
     * because the tail travels further, and a half-plane rather than a cone because a sweep is wide by nature.
     */
    TAIL_SWEEP_L("WD_TAIL_SWEEP_L", ReachBasis.BODY_SURFACE, 4.0, Arc.HALF_PLANE, 120.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.SWEEP, Kit.melee(WardenDragonBossPhase.AWAKENED)),

    /** The rear {@code _R} tail sweep. */
    TAIL_SWEEP_R("WD_TAIL_SWEEP_R", ReachBasis.BODY_SURFACE, 4.0, Arc.HALF_PLANE, -120.0f, 0.30, 2.5,
            DamageKind.MELEE, Gap.SWEEP, Kit.melee(WardenDragonBossPhase.AWAKENED)),

    /**
     * A radial slam. No facing at all, and the only Phase I attack whose vertical extent is deliberately
     * tight: a shockwave travelling along the ground should miss something in the air.
     */
    GROUND_POUND("WD_GROUND_POUND", ReachBasis.BODY_SURFACE, 4.0, Arc.FULL_CIRCLE, 0.0f, 0.0, 2.0,
            DamageKind.MELEE, Gap.MELEE),

    /**
     * A forward sonic beam. Reach and vertical extent are the vanilla Warden's own 15 and 20, measured
     * from the entity rather than from its body for the same reason vanilla measures them that way.
     * Phase I's one ranged skill, so the fight teaches distance exists before Wrath makes distance
     * dangerous.
     */
    SONIC_ROAR("WD_SONIC_ROAR", ReachBasis.ENTITY_CENTRE, 15.0, Arc.LINE, 0.0f, 0.55, 20.0,
            DamageKind.SONIC, Gap.SONIC),

    // ===== PHASE II - WRATH: escalation =====

    /**
     * The wing slam: a radial launch that answers a crowd. Both authored impacts launch, and the
     * selection brain reaches for it the moment two eligible targets stand in the melee band - the
     * multi-player answer, which is why it is not in the Phase I rotation where it would punish a
     * single player for the sin of having friends later.
     */
    PUNISHMENT_SWEEP("WD_PUNISHMENT_SWEEP", ReachBasis.BODY_SURFACE, 5.0, Arc.FULL_CIRCLE, 0.0f, 0.35,
            2.5, DamageKind.MELEE, Gap.SWEEP, Kit.wing(WardenDragonBossPhase.WRATH)),

    /**
     * The elemental breath stream. The impact marker is the opening blast; the sustain window from
     * impact to recovery then pulses flat sonic damage every six ticks, spent through the
     * invulnerability window so the artist's stream is not eaten by the blast's own immunity. Counterplay
     * is geometric and honest: the lane is telegraphed along the axis, and walking out of the cone ends
     * the damage - there is no lock, no slow and no tracking of the stream itself.
     *
     * <p>The stream is also the kit's one elemental affliction carrier through the authoritative element
     * system: each pulse inflicts the sculk dragon's own {@link ElementIds#DARKNESS darkness} aura, so the
     * mod's real stacking, capacity and reaction rules run for the breath exactly as they do for every
     * other source in the game. The element choice is the Warden's own identity - vanilla's Warden is the
     * darkness creature - and nothing about the stream's damage changes to carry it.
     */
    ELEMENTAL_BREATH("WD_ELEMENTAL_BREATH", ReachBasis.ENTITY_CENTRE, 18.0, Arc.LINE, 0.0f, 0.45, 5.0,
            DamageKind.SONIC, Gap.BREATH,
            Kit.sustained(WardenDragonBossPhase.WRATH, 6, 2.5F, ElementIds.DARKNESS)),

    /**
     * The charge: a committed gap-closer. The target's position is captured at cast, the dragon dashes
     * at constant velocity through the charge-to-impact window, and the collision resolves in the lane
     * the dragon committed to. The capture is the counterplay - the dash homes on where the target
     * <em>stood</em>, not where it is, so the dodge is a sidestep during the telegraph.
     */
    DASH("WD_CHARGE_START_COMBAT", ReachBasis.ENTITY_CENTRE, 10.0, Arc.LINE, 0.0f, 0.40, 2.5,
            DamageKind.MELEE, Gap.DASH,
            Kit.dash(WardenDragonBossPhase.WRATH, 18.0, 1.05)),

    /**
     * The dive wind-up: a marker-less rise that exists to be the first half of one skill. It captures
     * the target at cast and arms its own second clip, which the entity starts the same tick the rise
     * releases. It carries no impact marker and no volume - the rise cannot hurt anybody, it can only
     * promise that something is coming, which is the whole idea of a telegraph.
     */
    DIVE_RISE("WD_CHARGE_START", ReachBasis.ENTITY_CENTRE, 0.0, Arc.FULL_CIRCLE, 0.0f, 0.0, 0.0,
            DamageKind.MELEE, Gap.DIVE,
            Kit.followUp(WardenDragonBossPhase.WRATH, "WD_CHARGE_IMPACT", 18.0)),

    /**
     * The dive impact: the committed second half of the dive. Started only by its own wind-up's follow-up
     * - the brain never selects it directly - so a player only ever meets it after watching the rise. Twin
     * impact, launch on both, and a dash that closes from the rise toward the captured position.
     */
    DIVE_IMPACT("WD_CHARGE_IMPACT", ReachBasis.EDGE_OFFSET, 5.5, Arc.FULL_CIRCLE, 0.0f, 0.25, 3.0,
            DamageKind.MELEE, Gap.DIVE, Kit.dive(WardenDragonBossPhase.WRATH, 1.3)),

    // ===== PHASE III - WARDEN'S FURY: arena control =====

    /**
     * A radial sculk burst around the body. Warden's Fury's simplest pressure skill: it makes standing
     * next to the dragon expensive at the exact phase the fight starts demanding the player move.
     */
    SCULK_BURST("WD_SCULK_BURST", ReachBasis.BODY_SURFACE, 7.0, Arc.FULL_CIRCLE, 0.0f, 0.0, 2.5,
            DamageKind.MELEE, Gap.BURST, Kit.melee(WardenDragonBossPhase.WARDENS_FURY)),

    /**
     * The elemental pound: a radial slam whose second marker is an expanding ring, from the first
     * impact's radius out to one and a half times it. The counterplay is the ring's own geometry - it
     * arrives on the second marker, at the position the first one made obvious.
     *
     * <p>The second marker is also the authored elemental moment - {@code EXPORT_MAPPING.md} marks this
     * clip "AoE @I, elemental @S" - so the ring inflicts the same {@link ElementIds#DARKNESS darkness}
     * aura the breath carries, through the same authoritative path. Dodging the ring dodges the element
     * with it.
     */
    ELEMENTAL_POUND("WD_ELEMENTAL_POUND", ReachBasis.BODY_SURFACE, 5.5, Arc.FULL_CIRCLE, 0.0f, 0.0, 2.0,
            DamageKind.MELEE, Gap.POUND,
            Kit.pound(WardenDragonBossPhase.WARDENS_FURY, 1.5, ElementIds.DARKNESS)),

    /**
     * A tendril snare cast at the target's captured position: a ground zone that slows what it catches
     * rather than locking them. The zone is anchored where the target stood at cast - moving is the
     * dodge - and the snare is a vanilla slowness effect, so cleansing and immunity behave the way
     * players already expect them to.
     */
    SCULK_TENDRIL_CAST("WD_SCULK_TENDRIL_CAST", ReachBasis.ENTITY_CENTRE, 3.5, Arc.FULL_CIRCLE, 0.0f,
            0.0, 3.0, DamageKind.MELEE, Gap.TENDRIL,
            Kit.anchored(WardenDragonBossPhase.WARDENS_FURY, 28.0, ImpactEffect.SNARE)),

    /**
     * A crystal eruption at the target's captured position: an anchored zone whose second marker is an
     * expanding ring, the arena-control twin of the elemental pound. Cast from real range, so Warden's
     * Fury can punish a player who thinks distance is safety.
     */
    CRYSTAL_ERUPTION("WD_CRYSTAL_ERUPTION", ReachBasis.ENTITY_CENTRE, 4.0, Arc.FULL_CIRCLE, 0.0f,
            0.0, 3.0, DamageKind.MELEE, Gap.CRYSTAL,
            Kit.anchoredScaled(WardenDragonBossPhase.WARDENS_FURY, 24.0, 1.4)),

    /**
     * The stone grab: a frontal cone that pulls on the first marker and hurls on the second. The pull
     * is resisted by knockback resistance like every displacement in the kit, and the gap between the
     * two markers is the window the grabbed player has to break out - movement, ender pearls and
     * knockback resistance all work, because nothing here is a lock.
     */
    STONE_GRAB("WD_STONE_GRAB", ReachBasis.BODY_SURFACE, 3.6, Arc.CONE, 0.0f, 0.35, 3.0,
            DamageKind.MELEE, Gap.GRAB, Kit.grab(WardenDragonBossPhase.WARDENS_FURY)),

    /**
     * The core vent: the kit's defensive skill and its one deliberate risk. While the vent window is
     * open the dragon pulses a damaging aura, so melee players must leave - and the dragon itself takes
     * extra damage in that same window, which is the decision: run in and punish the vent, or respect
     * the aura and wait it out. No resistance buff, no shield, no damage reduction - only a denial zone
     * with a price on both sides of it.
     */
    CORE_VENT("WD_CORE_VENT", ReachBasis.BODY_SURFACE, 6.0, Arc.FULL_CIRCLE, 0.0f, 0.40, 4.0,
            DamageKind.SONIC, Gap.VENT,
            Kit.sustained(WardenDragonBossPhase.WARDENS_FURY, 10, 6.0F)),

    // ===== FINAL - ENRAGED: the one signature ultimate =====

    /**
     * World Break. The longest clip in the asset, the heaviest gap in the table, and the only skill the
     * final phase adds. It is a single radial cataclysm whose second marker is an expanding ring to
     * twice the first radius, launching on both - and it is counterable by exactly the geometry it
     * publishes: eleven telegraph ticks, then a committed charge sixty-one ticks in, then two rings a
     * player standing at melee range has four and a half seconds of warnings to clear.
     */
    WORLD_BREAK("WD_WORLD_BREAK", ReachBasis.ENTITY_CENTRE, 10.0, Arc.FULL_CIRCLE, 0.0f, 0.0, 4.0,
            DamageKind.MELEE, Gap.ULTIMATE, Kit.ultimate());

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
        /**
         * The heavier melee arcs - tails, hind claws, the wing slam. One and two thirds of the vanilla
         * melee gap: the same discipline, scaled to skills that hit twice or hit a crowd.
         */
        static final int SWEEP = 30;
        /** The breath stream. Long, because the sustain window is itself most of the clip. */
        static final int BREATH = 80;
        /** The charge. */
        static final int DASH = 60;
        /** The two-clip dive; the gap is paid by the impact half, which is the half that hurts. */
        static final int DIVE = 90;
        /** The radial sculk burst. */
        static final int BURST = 50;
        /** The expanding-ring pound. */
        static final int POUND = 60;
        /** The anchored tendril snare. */
        static final int TENDRIL = 90;
        /** The anchored crystal eruption. */
        static final int CRYSTAL = 100;
        /** The grab. */
        static final int GRAB = 70;
        /** The core vent's aura and vulnerability window. */
        static final int VENT = 110;
        /**
         * The ultimate. Sixteen seconds of idle after World Break before it can come again - the rarity
         * of a signature moment, expressed as the one number that controls it.
         */
        static final int ULTIMATE = 320;

        private Gap() {
        }
    }

    // ===== SONIC DAMAGE AND PUSH =====
    // Verbatim from vanilla SonicBoom.tick(). Kept flat rather than scaled off ATTACK_DAMAGE because
    // minecraft:sonic_boom is in the bypasses_armor tag and melee is not: the same number through the two
    // paths is not the same hit, and 30 unarmoured-equivalent damage is three times the melee value
    // against anything wearing armour.

    /** Tuned sonic boom damage (primary marker) — punishes fleeing/pillar-cheese fairly. */
    public static final float SONIC_DAMAGE = 8.0F;
    /** Reduced secondary shockwave damage to break the Phase I sonic knockback treadmill. */
    public static final float SONIC_SECONDARY_DAMAGE = 3.5F;
    /** Primary sonic boom horizontal push, tuned down from vanilla 2.5 so players can close distance. */
    public static final double SONIC_PUSH_HORIZONTAL = 1.2;
    /** Secondary sonic shockwave horizontal push. */
    public static final double SONIC_SECONDARY_PUSH_HORIZONTAL = 0.4;
    /** Sonic boom vertical push, before the target's knockback resistance is applied. */
    public static final double SONIC_PUSH_VERTICAL = 0.5;
    /** Secondary sonic shockwave vertical push. */
    public static final double SONIC_SECONDARY_PUSH_VERTICAL = 0.25;

    // ===== DISPLACEMENT AND SNARE NUMBERS =====
    // The kit's movement effects, held here for the same reason SONIC_DAMAGE is: the actors
    // (WardenDragonImpact) apply numbers, they do not own them. All pushes are horizontal magnitudes
    // before the victim's knockback resistance, matching how the vanilla sonic push is expressed.

    /** A grab's pull toward the attack's origin, per impact, before knockback resistance. */
    public static final double EFFECT_PULL_HORIZONTAL = 1.2;
    /** A grab's lift while pulling. */
    public static final double EFFECT_PULL_VERTICAL = 0.3;
    /** A launch away from the attack's origin, per impact, before knockback resistance. */
    public static final double EFFECT_LAUNCH_HORIZONTAL = 1.5;
    /** A launch's lift. Enough to feel thrown, not enough to deny control of the landing. */
    public static final double EFFECT_LAUNCH_VERTICAL = 0.6;
    /** A snare's duration: three seconds of vanilla Slowness. */
    public static final int EFFECT_SNARE_TICKS = 60;
    /** A snare's amplifier: Slowness II. */
    public static final int EFFECT_SNARE_AMPLIFIER = 1;

    // ===== MOUTH ORIGIN =====
    // Where a breath weapon leaves the body. The sonic roar and the elemental breath are cast from the
    // head, not from the dragon's centre - a beam that erupts from the middle of the torso reads as
    // coming from nowhere and lands its damage a body-length short of where the mouth points. These two
    // numbers move that origin forward of the position and up the height, and WardenDragonHitVolume
    // turns them into a world point so damage and every server VFX leave the same place.

    /** How far forward of the dragon's position a mouth-emitted skill originates, in blocks. */
    public static final double MOUTH_FORWARD = 5.2;
    /** How far up the dragon's height the mouth sits, as a fraction of its height. */
    public static final double MOUTH_HEIGHT_FRACTION = 0.35;

    /** Whether a reach is measured from the dragon's collision box or from its position. */
    public enum ReachBasis {
        /**
         * Out from the edge of the collision box. Melee reaches use this so that resolving blocker B2 -
         * the entity's size is still undecided - moves the volumes with the body instead of leaving a
         * bigger dragon unable to reach past its own snout.
         */
        BODY_SURFACE,
        /**
         * Explicit hitbox-edge offset (same {@code bbWidth * 0.5 + reach} expansion as
         * {@link #BODY_SURFACE}), used by dive impacts so the landing shockwave extends cleanly past
         * the registered 7.5x7.5 box edge.
         */
        EDGE_OFFSET,
        /** Out from the entity's position, ignoring its width. The sonic attacks, which copy vanilla. */
        ENTITY_CENTRE
    }

    /** Which damage pipeline an impact spends. */
    public enum DamageKind {
        /** Vanilla {@code Mob.doHurtTarget}: the {@code ATTACK_DAMAGE} attribute, with its knockback. */
        MELEE,
        /** Vanilla's sonic boom source and its flat damage, which armour does not reduce. */
        SONIC
    }

    /** What hitting a victim does beyond damage. Chosen per marker, so a grab can pull and then hurl. */
    public enum ImpactEffect {
        /** Damage only. */
        NONE,
        /** Push the victim toward the attack's origin. */
        PULL,
        /** Push the victim away from the attack's origin. */
        LAUNCH,
        /** Apply the vanilla slowness effect. */
        SNARE
    }

    /**
     * The boss-kit half of an attack: everything about a skill that is not its melee volume.
     *
     * <p>The Phase 5 slice needed none of this, which is why it is a separate record rather than ten
     * more fields on every constant - a plain melee attack declares {@code Kit.melee(AWAKENED)} and
     * reads exactly as plain as it is. The factories name the archetypes the kit is actually built
     * from, so a constant's declaration line says what kind of skill it is.
     *
     * @param minPhase            the first phase whose rotation may select this attack
     * @param sustainIntervalTicks ticks between sustained pulses in the impact-to-recovery window, or 0
     *                            for no sustain
     * @param sustainDamage       flat sonic damage per sustained pulse
     * @param followUpClip        the clip the entity starts the tick this one releases, or null
     * @param captureTarget       whether the goal captures the target's position when casting this
     * @param anchoredVolume      whether the volume is measured at the captured position, not the dragon
     * @param selectionReach      how far away the brain may choose this attack, or 0 for the volume's
     *                            own reach
     * @param secondaryReachScale what the second marker scales the volume's reach by, or 1 for none
     * @param impactEffect        the displacement or snare on the first marker
     * @param secondaryEffect     the displacement or snare on the second marker
     * @param dashSpeed           blocks per tick the dragon dashes toward the captured position through
     *                            the charge-to-impact window, or 0 for no dash
     * @param elementId           the element the attack afflicts through the authoritative element
     *                            system, or null for a purely physical skill
     */
    public record Kit(WardenDragonBossPhase minPhase,
                      int sustainIntervalTicks,
                      float sustainDamage,
                      String followUpClip,
                      boolean captureTarget,
                      boolean anchoredVolume,
                      double selectionReach,
                      double secondaryReachScale,
                      ImpactEffect impactEffect,
                      ImpactEffect secondaryEffect,
                      double dashSpeed,
                      ResourceLocation elementId) {

        /** The plain melee default: available from {@code minPhase}, nothing else. */
        static Kit melee(WardenDragonBossPhase minPhase) {
            return new Kit(minPhase, 0, 0.0F, null, false, false, 0.0, 1.0,
                    ImpactEffect.NONE, ImpactEffect.NONE, 0.0, null);
        }

        /** A sustained stream: pulses in the impact-to-recovery window. */
        static Kit sustained(WardenDragonBossPhase minPhase, int intervalTicks, float damage) {
            return sustained(minPhase, intervalTicks, damage, null);
        }

        /**
         * A sustained stream that also afflicts its element with every pulse, which is the authored
         * semantics of the elemental breath: the element rides the stream, not the opening blast.
         */
        static Kit sustained(WardenDragonBossPhase minPhase, int intervalTicks, float damage,
                             ResourceLocation elementId) {
            return new Kit(minPhase, intervalTicks, damage, null, false, false, 0.0, 1.0,
                    ImpactEffect.NONE, ImpactEffect.NONE, 0.0, elementId);
        }

        /** A gap-closer: captures the target, dashes at {@code dashSpeed}, selectable at range. */
        static Kit dash(WardenDragonBossPhase minPhase, double selectionReach, double dashSpeed) {
            return new Kit(minPhase, 0, 0, null, true, false, selectionReach, 1.0,
                    ImpactEffect.NONE, ImpactEffect.NONE, dashSpeed, null);
        }

        /** The wind-up half of a two-clip attack: captures the target and arms {@code followUpClip}. */
        static Kit followUp(WardenDragonBossPhase minPhase, String followUpClip, double selectionReach) {
            return new Kit(minPhase, 0, 0, followUpClip, true, false, selectionReach, 1.0,
                    ImpactEffect.NONE, ImpactEffect.NONE, 0.0, null);
        }

        /** The committed second half of a two-clip attack: dashes and launches. Never brain-selected. */
        static Kit dive(WardenDragonBossPhase minPhase, double dashSpeed) {
            return new Kit(minPhase, 0, 0, null, false, false, 0.0, 1.0,
                    ImpactEffect.LAUNCH, ImpactEffect.LAUNCH, dashSpeed, null);
        }

        /** A wing slam: the crowd answer, launching on both markers. */
        static Kit wing(WardenDragonBossPhase minPhase) {
            return new Kit(minPhase, 0, 0, null, false, false, 0.0, 1.0,
                    ImpactEffect.LAUNCH, ImpactEffect.LAUNCH, 0.0, null);
        }

        /** A slam whose second marker is an expanding ring scaled off the first radius. */
        static Kit pound(WardenDragonBossPhase minPhase, double secondaryReachScale) {
            return pound(minPhase, secondaryReachScale, null);
        }

        /**
         * A slam whose second marker is an expanding ring that also afflicts its element, which is the
         * authored semantics of the elemental pound: "AoE @I, elemental @S".
         */
        static Kit pound(WardenDragonBossPhase minPhase, double secondaryReachScale,
                         ResourceLocation elementId) {
            return new Kit(minPhase, 0, 0, null, false, false, 0.0, secondaryReachScale,
                    ImpactEffect.NONE, ImpactEffect.NONE, 0.0, elementId);
        }

        /** An anchored ground zone at the captured position, sized to the volume's own reach. */
        static Kit anchored(WardenDragonBossPhase minPhase, double selectionReach,
                            ImpactEffect impactEffect) {
            return new Kit(minPhase, 0, 0, null, true, true, selectionReach, 1.0,
                    impactEffect, ImpactEffect.NONE, 0.0, null);
        }

        /** An anchored zone whose second marker is an expanding ring. */
        static Kit anchoredScaled(WardenDragonBossPhase minPhase, double selectionReach,
                                  double secondaryReachScale) {
            return new Kit(minPhase, 0, 0, null, true, true, selectionReach, secondaryReachScale,
                    ImpactEffect.NONE, ImpactEffect.NONE, 0.0, null);
        }

        /** A grab: pulls on the first marker, launches on the second. */
        static Kit grab(WardenDragonBossPhase minPhase) {
            return new Kit(minPhase, 0, 0, null, false, false, 0.0, 1.0,
                    ImpactEffect.PULL, ImpactEffect.LAUNCH, 0.0, null);
        }

        /** The one signature ultimate: final phase only, expanding ring, launching on both markers. */
        static Kit ultimate() {
            return new Kit(WardenDragonBossPhase.ENRAGED, 0, 0, null, false, false, 0.0, 2.0,
                    ImpactEffect.LAUNCH, ImpactEffect.LAUNCH, 0.0, null);
        }

        /** What every attack is before the boss kit gives it an identity. */
        static final Kit DEFAULT = melee(WardenDragonBossPhase.AWAKENED);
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
    private final Kit kit;

    WardenDragonAttack(String clipName, ReachBasis reachBasis, double reach, double arcDot,
                       float axisOffsetDegrees, double originHeightFraction, double verticalReach,
                       DamageKind damageKind, int cooldownGapTicks) {
        this(clipName, reachBasis, reach, arcDot, axisOffsetDegrees, originHeightFraction,
                verticalReach, damageKind, cooldownGapTicks, Kit.DEFAULT);
    }

    WardenDragonAttack(String clipName, ReachBasis reachBasis, double reach, double arcDot,
                       float axisOffsetDegrees, double originHeightFraction, double verticalReach,
                       DamageKind damageKind, int cooldownGapTicks, Kit kit) {
        this.clipName = clipName;
        this.reachBasis = reachBasis;
        this.reach = reach;
        this.arcDot = arcDot;
        this.axisOffsetDegrees = axisOffsetDegrees;
        this.originHeightFraction = originHeightFraction;
        this.verticalReach = verticalReach;
        this.damageKind = damageKind;
        this.cooldownGapTicks = cooldownGapTicks;
        this.kit = kit;
    }

    /** The authored clip this attack plays. One of the 43, and never a looping one. */
    public String clipName() {
        return this.clipName;
    }

    /**
     * The authored timing, looked up rather than cached, so this enum holds no copy of it. Null only
     * for a name that is not one of the 43; {@code WardenDragonAttackTest} is what keeps that from
     * being reachable.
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
        return this.reachBasis == ReachBasis.ENTITY_CENTRE ? this.reach : bbWidth * 0.5 + this.reach;
    }

    /** The dot-product threshold the arc accepts, or {@link Arc#FULL_CIRCLE} for a radial attack. */
    public double arcDot() {
        return this.arcDot;
    }

    /** True when the attack has no facing, so nothing can step out of its way by standing behind it. */
    public boolean isRadial() {
        return this.arcDot == Arc.FULL_CIRCLE;
    }

    /** Degrees the arc's axis is turned from the dragon's body yaw (positive matches -X rendered side facing +Z). */
    public float axisOffsetDegrees() {
        return this.axisOffsetDegrees;
    }

    /**
     * True when the arc's axis points behind the dragon. The rear answers - hind claws and tail
     * sweeps - are the attacks this is true of, and the selection brain and the shape tests both read
     * it rather than each keeping a private list.
     */
    public boolean isRearArc() {
        return Math.abs(this.axisOffsetDegrees) > 90.0F;
    }

    /** True for ranged punishers unlocked only when the player flees, climbs high, or sits far away. */
    public boolean isRangedPunish() {
        return this == SONIC_ROAR
                || this == ELEMENTAL_BREATH
                || this == SCULK_TENDRIL_CAST
                || this == CRYSTAL_ERUPTION;
    }

    /** True for gap-closers prioritized during active pursuit and anti-kite pressure. */
    public boolean isGapCloser() {
        return this == DASH || this == DIVE_RISE;
    }

    /**
     * True for the breath weapons cast from the head - the sonic roar and the elemental breath. Their
     * volume and cues leave the mouth ({@link WardenDragonHitVolume#mouthOrigin}) instead of the torso
     * centre every other attack measures from, so both read as erupting from where the animation roars.
     */
    public boolean emitsFromMouth() {
        return this == SONIC_ROAR || this == ELEMENTAL_BREATH;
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

    /** The first phase whose rotation may select this attack. */
    public WardenDragonBossPhase minPhase() {
        return this.kit.minPhase();
    }

    /** Ticks between sustained pulses, or 0 when the attack has no sustain window. */
    public int sustainIntervalTicks() {
        return this.kit.sustainIntervalTicks();
    }

    /** Flat sonic damage per sustained pulse. */
    public float sustainDamage() {
        return this.kit.sustainDamage();
    }

    /**
     * The clip the entity starts the tick this attack's clip releases, or null. The follow-up is the
     * second half of one skill, not a new decision - nothing selects it, not even the brain.
     */
    public String followUpClip() {
        return this.kit.followUpClip();
    }

    /** Whether the goal captures the target's position when casting this attack. */
    public boolean capturesTarget() {
        return this.kit.captureTarget();
    }

    /**
     * Whether the volume is measured at the captured position rather than at the dragon. The anchor is
     * the telegraph: the zone lands where the target stood, so the dodge is movement.
     */
    public boolean isAnchoredVolume() {
        return this.kit.anchoredVolume();
    }

    /**
     * What the second marker scales the volume's reach by. 1 for no scaling; above 1 the second
     * application becomes an expanding ring whose inner hole is the first impact's radius, so nothing
     * the first marker hit is hit twice by the geometry it already survived.
     */
    public double secondaryReachScale() {
        return this.kit.secondaryReachScale();
    }

    /** The displacement or snare the first marker applies beyond damage. */
    public ImpactEffect impactEffect() {
        return this.kit.impactEffect();
    }

    /** The displacement or snare the second marker applies beyond damage. */
    public ImpactEffect secondaryEffect() {
        return this.kit.secondaryEffect();
    }

    /** Blocks per tick the dragon dashes toward the captured position, or 0 when it does not. */
    public double dashSpeed() {
        return this.kit.dashSpeed();
    }

    /**
     * The element this attack afflicts through the authoritative element system, or null for a purely
     * physical skill.
     *
     * <p>Only the identity lives here. {@link WardenDragonImpact} spends it through
     * {@code ElementManager.applyElement}, which owns the stacking, capacity, displacement and reaction
     * rules, at the authored application point: the second marker of a marker attack, and every pulse
     * of a sustained stream. The kit deliberately declares no duration or intensity of its own - the
     * element system's own defaults and clamps decide those, so the boss cannot tune its way around
     * the rules every other source plays by.
     */
    public ResourceLocation elementId() {
        return this.kit.elementId();
    }

    /**
     * How far away the brain may choose this attack.
     *
     * <p>Defaults to the volume's own reach, so an attack is only ever chosen where it can land. The
     * overrides are the skills whose value is closing distance - the dash, the dive, the casts - where
     * the selection distance is the dash's own geometry: far enough that the dash has somewhere to go,
     * near enough that the committed window actually arrives.
     */
    public double selectionReach(double bbWidth) {
        double override = this.kit.selectionReach();
        return override > 0.0 ? override : this.horizontalReach(bbWidth);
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
     * The attack that plays {@code clipName}, or null. The inverse of {@link #clipName()}.
     *
     * <p>The entity's tick dispatch and the follow-up consumer are the callers; keeping the lookup here
     * means an authored clip and its attack stay one mapping, in the one file that owns both halves.
     */
    public static WardenDragonAttack byClip(String clipName) {
        for (WardenDragonAttack attack : values()) {
            if (attack.clipName.equals(clipName)) {
                return attack;
            }
        }
        return null;
    }
}
