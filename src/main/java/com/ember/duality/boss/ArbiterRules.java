package com.ember.duality.boss;

/**
 * The Arbiter's fight numbers and arena geometry, written down once — the {@code ParryRules} /
 * {@code LegendaryRules} pattern, so the encounter's contracts are assertable headlessly.
 *
 * <p>B2 carries the Threshold's geometry (doc 09 §4: a circular platform with the Anchor at its
 * center) and the manifestation distances. B3 adds the attack table — every telegraph window,
 * every counterplay verb, the state-matching multipliers, the Equinox Annihilation's
 * reachability arithmetic, and the Balance Inversion cap. B4 adds the arena evolution — the
 * phase radii, the rim-break fairness window, the final moment's stage timeline, and the
 * remembrance site's geometry. Nothing here may import Minecraft: the constants are the design,
 * and the design must
 * be checkable without bootstrapping the game. {@code ArbiterAttackEngine} is the plumbing that
 * executes this table; every number it uses lives here.
 *
 * <h2>The fairness table (doc 09 §17, rule #4: no unavoidable damage)</h2>
 * One line per attack. The enum below is this table, assertable; a change to any telegraph or
 * counter is a change to this file.
 * <pre>
 *   attack               phases  element     dmg  telegraph (p1/p2/p3)  counter
 *   PROXY MELEE          1-3     neutral     9.0  the swing itself       parry (A1) or move
 *   SWEEPING_BEAM        1-3     Light/Dark  6.0  30 / 23 / 15           move off the line
 *   GROUND_SLAM          1-3     neutral     8.0  25 / 19 / 13           move out of the ring
 *   SLOW_PROJECTILE      1-3     Light/Dark  7.0  25 / 19 / 13           strafe the marker
 *   LIGHT_DARK_BEAM      2-3     Light/Dark  5.0  35 / 26 / 18           move with the sweep
 *   TELEPORT_STRIKE      2-3     neutral     9.0  20 / 15 / 10 + windup  move off the circle
 *   CORRUPTION_PULSE     2-3     neutral     2.0  30 / 23 / 15           move out of the ring
 *   EQUINOX_ANNIHILATION 3       neutral     30.0 100 (the channel)      reach the Anchor's glow
 *   BALANCE_INVERSION    3       none        0.0  60 (distinct tell)     parry or state-switch
 * </pre>
 * Light/Dark attacks also halve against the matching defensive state (§7.2) — the counter to
 * any element-colored tell is <em>state-switch</em>, halving the hit before it lands.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §4 — Arena (the Threshold, the Anchor)
 * 09_THE_ARBITER.md §6 — Phase Design (the moveset per phase)
 * 09_THE_ARBITER.md §7 — Combat Mechanics (drift, state matching, overload, break)
 * 09_THE_ARBITER.md §8 — Adaptive AI (the response table)
 * 09_THE_ARBITER.md §12.2 — 40-block diameter platform
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules
 */
public final class ArbiterRules {

    private ArbiterRules() {}

    // ===== THE THRESHOLD (B2: geometry) =====

    /** Platform radius in blocks. Doc 09 §12.2: a 40-block diameter platform. */
    public static final int ARENA_RADIUS_BLOCKS = 20;

    /**
     * How far from the Anchor the manifesting player is placed: the arena's edge, facing the
     * center — doc 09 §5.1 Preparation, "The player stands at the arena's edge. The Arbiter is
     * visible in the distance." Two blocks in from the rim so the edge itself stays walkable.
     */
    public static final int PLAYER_EDGE_OFFSET_BLOCKS = ARENA_RADIUS_BLOCKS - 2;

    /** The Arbiter spawns beside the Anchor it is bound to (doc 09 §4.2), not on top of it. */
    public static final int ARBITER_SPAWN_OFFSET_BLOCKS = 2;

    /**
     * Distance at which a player is counted as having seen the Arbiter — the doc's "Seeing the
     * Arbiter" moment ("I remember."). Generous rather than exact: a figure visible across the
     * arena at manifestation is a sight, whenever the player first looks its way.
     */
    public static final double SIGHT_DISTANCE_BLOCKS = 24.0;

    /**
     * True for a column offset inside the arena disc. Squared-distance comparison against the
     * radius, so the rim blocks that are exactly {@code radius} away are platform — the diameter
     * is the full 40 blocks doc §12.2 names, edge inclusive.
     */
    public static boolean inDisc(int dx, int dz, int radius) {
        return dx * dx + dz * dz <= radius * radius;
    }

    /** Number of columns the platform covers — the placement loop's expected iteration count. */
    public static int discColumnCount(int radius) {
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (inDisc(dx, dz, radius)) count++;
            }
        }
        return count;
    }

    // ===== ARENA EVOLUTION (B4: doc 09 §4.3 — the Threshold decays with the fight) =====

    /**
     * The phase-3 radius: doc 09 §4.3 — "sections of the platform break away" as the Arbiter
     * enters the Shattering. The rim annulus between this and {@link #ARENA_RADIUS_BLOCKS} is
     * removed, 20 → 14, only ever touching blocks the manifest route placed (D4).
     */
    public static final int ARENA_RADIUS_PHASE_3_BLOCKS = 14;

    /**
     * The remembrance radius: doc 09 §4.3 Final Phase — after the victory, "only a small central
     * area remains." Everything beyond this is void; the Anchor's dark glow marks the site.
     */
    public static final int REMEMBRANCE_RADIUS_BLOCKS = 8;

    /**
     * The platform radius a fight phase actually has — the leash and the rim-break both read this
     * so the Arbiter never stands on (or pulls players toward) floor that no longer exists.
     * Phases 1–2 keep the full disc (§4.3: phase 2's decay is cosmetic); phase 3 shrinks it.
     */
    public static int arenaRadiusForPhase(int phase) {
        return phase >= 3 ? ARENA_RADIUS_PHASE_3_BLOCKS : ARENA_RADIUS_BLOCKS;
    }

    /**
     * True for a platform column that falls when the disc shrinks to {@code toRadius}: inside the
     * original disc, outside the new one. The victory lock uses the same function with
     * {@link #REMEMBRANCE_RADIUS_BLOCKS}.
     */
    public static boolean rimBreaksAway(int dx, int dz, int toRadius) {
        return inDisc(dx, dz, ARENA_RADIUS_BLOCKS) && !inDisc(dx, dz, toRadius);
    }

    /**
     * Phase-2 crack density: doc 09 §4.3 — "cracks appear in the stone." Cosmetic decay only;
     * roughly one column in seven, deterministic so the scar is the same for every player.
     */
    public static final int CRACK_SPACING = 7;

    /**
     * The phase-2 crack pattern as one pure function: a deterministic sparse subset of the
     * platform disc. The floor mix stays walkable end stone — the cracks are what the platform
     * is becoming, not holes.
     */
    public static boolean cracksAt(int dx, int dz) {
        return inDisc(dx, dz, ARENA_RADIUS_BLOCKS)
                && Math.floorMod(dx * 31 + dz * 17, CRACK_SPACING) == 0;
    }

    /**
     * Ticks between a rim break being announced and the blocks actually falling — the fairness
     * window for anyone standing on the annulus. 40 ticks at walk speed covers the full
     * 6-block annulus width from its worst corner (see the test that pins this), so the break
     * is always escapable by walking, doc 09 §17 rule 4.
     */
    public static final int RIM_BREAK_DELAY_TICKS = 40;

    /**
     * The rim break's fairness rule: can a player standing at the annulus's worst corner walk
     * inside {@code toRadius} before the blocks fall? Same shape as
     * {@link #annihilationSurvivableFrom} — no unavoidable loss, this time of footing rather
     * than health.
     */
    public static boolean rimBreakSurvivable(int fromRadius, int toRadius,
                                             int delayTicks, double blocksPerTick) {
        double distance = Math.max(0.0, fromRadius - toRadius);
        return Math.ceil(distance / blocksPerTick) <= delayTicks;
    }

    // ===== THE FINAL MOMENT (B4: doc 09 §6.4 — the scripted beats, as tick offsets from death) =====

    /**
     * Doc 09 §6.4, as stage-start offsets in ticks from the death: the form stops and the
     * swirling slows (0), it looks at its wielder and speaks (30), Light and Dark separate and
     * swirl around the arena once, then fade (60), the Anchor goes dark and the platform locks
     * to the remembrance disc (120), the Relic's whisper lands ("It is done.", 140), the
     * aftermath beat follows (185). Monotonic — the test pins that ordering.
     */
    public static final int FINALE_LINE_AT_TICKS = 30;
    /** When the dissolution orbit begins: the two halves part, sweep the rim once, and fade. */
    public static final int FINALE_ORBIT_AT_TICKS = 60;
    /** When the Anchor goes dark and the remembrance lock's tell begins. */
    public static final int FINALE_SEAL_AT_TICKS = 120;
    /** When the Relic speaks the whisper that ends the fight (doc 09 §6.4's closing line). */
    public static final int FINALE_WHISPER_AT_TICKS = 140;
    /** When the aftermath voice beat lands — "It is free. We are free." (§9.1). */
    public static final int FINALE_AFTERMATH_AT_TICKS = 185;
    /** One past the last beat — the finale runner is done and forgets the fight. */
    public static final int FINALE_DONE_AT_TICKS = FINALE_AFTERMATH_AT_TICKS + 1;

    /** The Arbiter's one direct line — §6.4's exact words, spoken to the wielder who ended it. */
    public static final String FINALE_DIRECT_LINE = "You... have done... what I could not.";

    // ===== REMEMBRANCE (B4: doc 09 §13.3 — the permanent scar) =====

    /**
     * Doc 09 §13.3: the Anchor glows faintly forever, and the Relic "may offer a rare reflection"
     * when a wielder revisits. Rare means throttled — once per player per visit window, not once
     * per tick spent standing in the glow. 6000 ticks (5 minutes).
     */
    public static final int REMEMBRANCE_REFLECTION_COOLDOWN_TICKS = 6000;

    // ===== THE HP BUDGET (doc 09 §17, rule #3: no damage sponge) =====

    /**
     * The Arbiter's health pool. 400 sits between the Wither (300) and the Warden (500) — the
     * difficulty of this fight is its mechanics, not the pool. A mid-tier wielder puts out
     * roughly 8–12 effective damage per second, so 400 HP is 35–50 seconds of damage uptime:
     * long enough to demand all three phases of the moveset, short enough that the fight ends
     * by execution rather than attrition. Raising this number is a design change, not a tuning
     * knob — see the test that pins it.
     */
    public static final float ARBITER_MAX_HEALTH = 400.0f;

    /**
     * The proxy body's melee touch — the always-available pressure between scheduled attacks.
     * Counterable two ways: never be in reach, or perfect-parry the swing (A1 staggers it).
     */
    public static final double PROXY_MELEE_DAMAGE = 9.0;

    // ===== THE ATTACK TABLE (doc 09 §6) =====

    /**
     * The scheduled moveset. One constant per attack, the fairness table as an enum: the phase
     * the attack appears in, whether it comes in Light and Dark variants (rolled per cast and
     * shown in the tell), its base damage (before the profile's phase attackModifier and §7.2
     * state matching), its base telegraph, the length of its active window, and the counterplay
     * verb that answers it.
     *
     * <p>Telegraph times below are phase-1 values; phases 2 and 3 scale them down (§6.2 "faster
     * attacks", §6.3 "shorter tells") but never under {@link #MIN_TELEGRAPH_TICKS}. The two
     * ultimates are exempt from scaling — their windows are already the minimum the fairness
     * arithmetic allows.
     */
    public enum Attack {
        /** §6.1: a lazy arc of light or darkness from the Arbiter's hand, aimed where you stood. */
        SWEEPING_BEAM(1, true, 6.0, 30, 24, "move", true),
        /** §6.1: the Arbiter strikes the platform; the ring shows where. */
        GROUND_SLAM(1, false, 8.0, 25, 1, "move", true),
        /** §6.1: a slow marker that flies straight — walk out of its line. */
        SLOW_PROJECTILE(1, true, 7.0, 25, 46, "move", true),
        /** §6.2: a Light/Dark line through the Anchor, rotating — the arena-wide movement test. */
        LIGHT_DARK_BEAM(2, true, 5.0, 35, 80, "move", true),
        /** §6.2: vanish, reappear beside you, wind up the strike — leave the circle. */
        TELEPORT_STRIKE(2, false, 9.0, 20, 12, "move", true),
        /** §6.2/§7.3: the corruption AoE — out of the ring before it lands. */
        CORRUPTION_PULSE(2, false, 2.0, 30, 1, "move", true),
        /** §6.3: the channel, the marked safe zone, the blast that fills the rest. */
        EQUINOX_ANNIHILATION(3, false, 30.0, 100, 1, "reach-anchor", false),
        /** §6.3: the gauge reversal — no damage, ends early on parry or state-switch (D7). */
        BALANCE_INVERSION(3, false, 0.0, 60, 1, "parry/state-switch", false);

        /** The first phase (1–3) the attack is available in; it stays available after. */
        public final int firstPhase;
        /** True when the attack is cast as either Light or Dark, rolled at telegraph time. */
        public final boolean lightDarkVariants;
        /** Base damage before the phase modifier and state matching. */
        public final double baseDamage;
        /** Phase-1 telegraph length in ticks, before {@link #phaseTelegraphScale}. */
        public final int baseTelegraphTicks;
        /** Length of the active window after the telegraph (sweep duration, flight time…). */
        public final int activeDurationTicks;
        /** The verb that answers this attack — the fairness contract, one word. */
        public final String counterVerb;
        /** Whether later phases shorten this attack's telegraph. Ultimates never shorten. */
        public final boolean telegraphScalesWithPhase;

        Attack(int firstPhase, boolean lightDarkVariants, double baseDamage, int baseTelegraphTicks,
               int activeDurationTicks, String counterVerb, boolean telegraphScalesWithPhase) {
            this.firstPhase = firstPhase;
            this.lightDarkVariants = lightDarkVariants;
            this.baseDamage = baseDamage;
            this.baseTelegraphTicks = baseTelegraphTicks;
            this.activeDurationTicks = activeDurationTicks;
            this.counterVerb = counterVerb;
            this.telegraphScalesWithPhase = telegraphScalesWithPhase;
        }

        /** True from the attack's {@link #firstPhase} onward. */
        public boolean availableIn(int phase) {
            return phase >= firstPhase;
        }
    }

    /**
     * The element of a given cast. Most attacks are single-element; the LIGHT_DARK ones roll
     * this at telegraph time and color the tell with it (§12.1's visual language: End Rod for
     * Light, Soul Fire for Dark).
     */
    public enum Element { LIGHT, DARK, NEUTRAL }

    /**
     * Which way a player leans, for state matching. {@code NONE} is a player with no active
     * state (no Relic, or no stance chosen): no element matches them and nothing is halved.
     */
    public enum PlayerLean { HOLY, UNHOLY, NONE }

    // ===== TELEGRAPHS (doc 09 §6.1 long tells → §6.3 shorter tells) =====

    /**
     * The absolute floor on any telegraph, after phase scaling. 10 ticks (0.5 s) is the
     * shortest window a human can still read and answer; nothing in the moveset may telegraph
     * for less, in any phase.
     */
    public static final int MIN_TELEGRAPH_TICKS = 10;

    /** Telegraph length scale per phase: 1.0 / 0.75 / 0.5 for awakening / reckoning / shattering. */
    public static double phaseTelegraphScale(int phase) {
        return switch (phase) {
            case 1 -> 1.0;
            case 2 -> 0.75;
            default -> 0.5;
        };
    }

    /**
     * The telegraph an attack actually gets in a given phase: the base, scaled, floored at
     * {@link #MIN_TELEGRAPH_TICKS}. Ultimates (whose windows are fixed by fairness arithmetic)
     * ignore the scaling entirely.
     */
    public static int telegraphTicks(Attack attack, int phase) {
        if (!attack.telegraphScalesWithPhase) return attack.baseTelegraphTicks;
        int scaled = (int) Math.round(attack.baseTelegraphTicks * phaseTelegraphScale(phase));
        return Math.max(MIN_TELEGRAPH_TICKS, scaled);
    }

    /** Ticks of breathing room between attacks, per phase — the pace the doc calls "lazy" to "maximum aggression". */
    public static int attackCooldownTicks(int phase) {
        return switch (phase) {
            case 1 -> 60;
            case 2 -> 40;
            default -> 25;
        };
    }

    /** The context phase name ("awakening"/"reckoning"/"shattering") as the 1/2/3 the table speaks. */
    public static int phaseIndexFor(String phaseName) {
        return switch (phaseName == null ? "" : phaseName) {
            case "reckoning" -> 2;
            case "shattering" -> 3;
            default -> 1;
        };
    }

    /** Seconds between a repeated hit from the same sweeping attack — it herds, it does not blender. */
    public static final int SWEEP_REHIT_COOLDOWN_TICKS = 20;

    // ===== STATE MATCHING (doc 09 §7.1/§7.2) =====

    /**
     * Damage multiplier when the attack's element matches the player's defensive state: a Light
     * attack into a Holy player, a Dark attack into an Unholy one. Half damage — the reward for
     * reading the tell and switching before it lands.
     */
    public static final double STATE_MATCHED_MULTIPLIER = 0.5;

    /**
     * §7.1: "The Arbiter's attacks deal bonus damage to Overloaded players." Overload is the
     * unstable pole; the Arbiter punishes it on every hit, melee included.
     */
    public static final double OVERLOAD_INCOMING_MULTIPLIER = 1.3;

    /**
     * §7.2's table as one function: Light halves into Holy, Dark halves into Unholy, everything
     * else — neutral attacks, or a player with no state at all — lands whole.
     */
    public static double stateMultiplier(Element element, PlayerLean lean) {
        return switch (element) {
            case LIGHT -> lean == PlayerLean.HOLY ? STATE_MATCHED_MULTIPLIER : 1.0;
            case DARK -> lean == PlayerLean.UNHOLY ? STATE_MATCHED_MULTIPLIER : 1.0;
            case NEUTRAL -> 1.0;
        };
    }

    /** The full incoming-damage rule for one Arbiter hit: element matching, then the Overload penalty. */
    public static double incomingMultiplier(Element element, PlayerLean lean, boolean overloaded) {
        double m = stateMultiplier(element, lean);
        if (overloaded) m *= OVERLOAD_INCOMING_MULTIPLIER;
        return m;
    }

    /** A scheduled attack's damage: base, × the profile's phase attackModifier, × the state/overload rule. */
    public static double damageFor(Attack attack, double attackModifier, Element castElement,
                                   PlayerLean lean, boolean overloaded) {
        return attack.baseDamage * attackModifier * incomingMultiplier(castElement, lean, overloaded);
    }

    // ===== BALANCE BREAK (doc 09 §7.1/§8.2) =====

    /**
     * §7.1: "The Arbiter takes significantly increased damage during the player's Balance Break
     * window." 1.5× — with the Overload-tier buffs it is what makes Break the key to victory.
     */
    public static final double BREAK_VULNERABILITY_MULTIPLIER = 1.5;

    /** §8.2: the Arbiter staggers briefly when the player achieves Balance Break. */
    public static final int BREAK_STAGGER_TICKS = 40;

    // ===== GAUGE DRIFT (doc 09 §7.1) =====

    /**
     * "Gauge drift is accelerated. The Arbiter's presence destabilizes the Relic. Drift is 1.5×
     * normal speed." Applied by {@code BalanceManager} while the player is inside the arena
     * disc — a per-tick query, so leaving the arena (or the fight ending) restores normal drift
     * with nothing to clean up.
     */
    public static final double ARENA_DRIFT_MULTIPLIER = 1.5;

    // ===== ADAPTATION (doc 09 §8) =====

    /** Observations needed before the Arbiter commits to a read — matches CombatManager's history gate. */
    public static final int ADAPT_MIN_SAMPLES = 5;

    /** Holy-usage ratio at or above which the player reads as Light-heavy (§8.2 row 1). */
    public static final double LIGHT_HEAVY_HOLY_RATIO = 0.7;

    /** Holy-usage ratio at or below which the player reads as Dark-heavy (§8.2 row 2). */
    public static final double DARK_HEAVY_HOLY_RATIO = 0.3;

    /**
     * How strongly the counter-response biases element choice: with a Light-heavy read, this is
     * the chance each LIGHT_DARK cast comes out DARK ("Deploys more Dark attacks").
     */
    public static final double ADAPT_COUNTER_BIAS = 0.75;

    /**
     * Consecutive attack selections spent in Perfect Balance before the "You understand."
     * response (§8.2 row 3) — after which the Arbiter stops punishing the lean and tests instead.
     */
    public static final int PERFECT_BALANCE_STREAK = 3;

    /** §8.2 Overload row: while the target is Overloaded, attack pacing multiplies by this (faster). */
    public static final double OVERLOAD_HASTE_MULTIPLIER = 0.7;

    // ===== ATTACK GEOMETRY =====

    /** Half the story of a beam: players within this many blocks of the line's center are hit. */
    public static final double BEAM_WIDTH_BLOCKS = 1.0;

    /** How far the phase-1 sweeping beam reaches from the Arbiter. */
    public static final double SWEEPING_BEAM_LENGTH_BLOCKS = 24.0;

    /** The phase-1 beam's lazy angular speed, radians per tick. */
    public static final double SWEEPING_BEAM_RAD_PER_TICK = 0.012;

    /** The phase-2 arena beam's angular speed about the Anchor — slow enough to out-walk at the rim. */
    public static final double ARENA_BEAM_RAD_PER_TICK = 0.004;

    /** Ground slam: damage radius around the Arbiter, drawn as a ring during the telegraph. */
    public static final double GROUND_SLAM_RADIUS = 5.0;

    /** Ground slam knockback strength — pushed away from the impact, not into the void. */
    public static final double GROUND_SLAM_KNOCKBACK = 1.2;

    /** Slow projectile flight speed, blocks per tick. Walk speed is 0.216 — this is outrunnable sideways. */
    public static final double SLOW_PROJECTILE_BLOCKS_PER_TICK = 0.35;

    /** A player this close to the projectile marker takes the hit. */
    public static final double SLOW_PROJECTILE_HIT_RADIUS = 1.2;

    /** Teleport strike: where the Arbiter reappears, relative to the player it chooses. */
    public static final double TELEPORT_STRIKE_OFFSET = 3.0;

    /** The reappear position's strike circle — drawn during the windup, damage lands inside it. */
    public static final double TELEPORT_STRIKE_RADIUS = 2.5;

    /** The visible windup after the reappear, before the strike lands at the marked spot. */
    public static final int TELEPORT_STRIKE_WINDUP_TICKS = 10;

    /** Corruption pulse: corruption radius around the Arbiter (§6.2, §7.3). */
    public static final double CORRUPTION_PULSE_RADIUS = 8.0;

    /** Corruption added by one pulse — a real chunk of the 100-point gauge, not a nuisance. */
    public static final int CORRUPTION_PULSE_AMOUNT = 15;

    /**
     * Beam collision as one pure function: is the point within {@code beamWidth} of the line
     * through the pivot at angle {@code angleRad}? Distance to that line is
     * {@code |dx·sin(a) − dz·cos(a)|} with dx/dz measured from the pivot.
     */
    public static boolean beamHits(double px, double pz, double pivotX, double pivotZ,
                                   double angleRad, double beamWidth) {
        double dx = px - pivotX;
        double dz = pz - pivotZ;
        double distance = Math.abs(dx * Math.sin(angleRad) - dz * Math.cos(angleRad));
        return distance <= beamWidth;
    }

    // ===== EQUINOX ANNIHILATION (doc 09 §6.3) =====

    /**
     * The channel — the whole warning. 100 ticks (5 s) from the tell to the blast. This number
     * is not a feel number: it is the reachability contract (see {@link #PLAYER_WALK_BLOCKS_PER_TICK}),
     * which is why the test sweeps every arena ring against it.
     */
    public static final int ANNIHILATION_CHANNEL_TICKS = 100;

    /**
     * The Anchor's glow: the radius around the Anchor that the blast does not touch. Small
     * enough that the doc's "small safe zone" holds, large enough that four players can share it.
     */
    public static final double ANNIHILATION_SAFE_RADIUS = 4.0;

    /** The blast's damage to anyone still inside the arena and outside the glow. */
    public static final double ANNIHILATION_DAMAGE = 30.0;

    /** Ticks before the next channel may begin — roughly once per phase-3 attempt window. */
    public static final int ANNIHILATION_COOLDOWN_TICKS = 500;

    /** Chance the phase-3 attack slot spends its pick on the ultimate, cooldown permitting. */
    public static final double ANNIHILATION_SELECT_CHANCE = 0.35;

    /**
     * Vanilla walking speed on flat ground, blocks per tick (4.317 b/s ÷ 20). The fairness bar
     * for the annihilation: the safe zone must be reachable at <em>walk</em> speed — no sprint,
     * no dash, no Relic movement assumed — from every ring of the arena.
     */
    public static final double PLAYER_WALK_BLOCKS_PER_TICK = 0.216;

    /**
     * Ticks a player needs to walk from radius {@code fromRadius} to the edge of the safe zone
     * at {@code safeRadius}. The distance is to the zone's <em>edge</em> — reaching the border
     * counts, the glow is inclusive.
     */
    public static int ticksToReachSafety(double fromRadius, double safeRadius, double blocksPerTick) {
        double distance = Math.max(0.0, fromRadius - safeRadius);
        return (int) Math.ceil(distance / blocksPerTick);
    }

    /** The annihilation's fairness rule as one question: can this player have made it, walking? */
    public static boolean annihilationSurvivableFrom(double fromRadius, int channelTicks,
                                                     double safeRadius, double blocksPerTick) {
        return ticksToReachSafety(fromRadius, safeRadius, blocksPerTick) <= channelTicks;
    }

    // ===== BALANCE INVERSION (doc 09 §6.3, AD7/D7) =====

    /**
     * The distinct tell before the reversal lands — 3 full seconds of sound and particles, long
     * enough to register that the gauge is about to lie. Never a surprise reversal.
     */
    public static final int INVERSION_TELEGRAPH_TICKS = 60;

    /** The hard cap on the reversal: 10 seconds, then the gauge returns to truth. */
    public static final int INVERSION_MAX_TICKS = 200;

    /** Ticks after an inversion ends before another may be telegraphed. */
    public static final int INVERSION_COOLDOWN_TICKS = 400;

    /** Chance the phase-3 attack slot spends its pick on the inversion, cooldown permitting. */
    public static final double INVERSION_SELECT_CHANCE = 0.30;

    /**
     * The never-twice rule as a function: an inversion may start only when the previous one is
     * fully over (active <em>and</em> telegraphed), and the cooldown has elapsed. AD7's whole
     * counterplay package hangs off this guard.
     */
    public static boolean inversionMayStart(boolean alreadyActive, boolean telegraphPending,
                                            boolean cooldownElapsed) {
        return cooldownElapsed && !alreadyActive && !telegraphPending;
    }
}
