package com.ember.duality.wardendragon;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-side animation timing for the Warden Dragon, in ticks.
 *
 * <p>GENERATED FILE - DO NOT EDIT BY HAND. Produced by
 * {@code WardenDragon/blender/wd_mc_export.py} from a read-only audit of
 * {@code warden_dragon_phaseE4_animation_polish.blend} (sha256 {@code 41c4a596a46835f03a2698036e434846cdce3a16cdb201e0b814c1abfd2ec497},
 * 40192979 bytes). Regenerate rather than patch.
 *
 * <p>WHY THIS EXISTS. GeckoLib keyframe events fire while the <em>client</em>
 * processes an animation, inside the renderer. Damage, hitbox windows, state
 * transitions and cooldowns have to be server-authoritative, so they cannot read
 * those events. This table is the server's copy of the same 156 pose markers that
 * {@code assets/duality/animations/entity/warden_dragon.animation.json} publishes
 * to the client as {@code timeline} instructions. Both files are emitted from one
 * list in one pass, so the tick the server applies damage on and the tick the
 * client shows the impact on are two renderings of one number rather than two
 * numbers that have to be kept in agreement.
 *
 * <p>UNITS. The source is authored at 30 fps and the server ticks at 20 Hz, so a
 * marker at 1-based frame {@code f} sits at {@code (f-1)*2/3} ticks, which is
 * usually fractional. Rounding happens exactly once, in the generator, half-up.
 * The client never rounds at all - it reads unrounded seconds out of the JSON.
 * The generator verifies that no two markers in any clip round to the same tick
 * and that rounding never reorders them.
 *
 * <p>ABSENT. Markers are not uniform across the set, and requiring them all would
 * fault on real clips: three carry no {@code IMPACT} ({@code WD_COMBAT_READY},
 * {@code WD_ATTACK_RECOVER}, {@code WD_HEAVY_RECOVER} are pure recovery), and two
 * carry {@code CHARGE} with no {@code TELEGRAPH} ({@code WD_CHARGE_IMPACT} and
 * {@code WD_PRIMORDIAL_CHARGE_END} are the resolution halves of two-clip attacks
 * whose telegraph lives in the start clip). Any marker field may therefore be
 * {@link #ABSENT}; use the {@code has*} accessors rather than comparing to zero,
 * because tick 0 is a legitimate value.
 *
 * <p>{@code RECOVERY} and {@code END} are the two markers present on every
 * marker-bearing clip, which is why the state machine can rely on them
 * unconditionally to open the punish window and to release the state.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §7-§9, §12 - loop policy, tick table, census
 */
public final class WardenDragonTimings {

    /** A marker the source clip does not carry. Never a valid tick. */
    public static final int ABSENT = -1;

    /** Authoring frame rate of the source .blend. */
    public static final int SOURCE_FPS = 30;

    /** The .blend the table was measured from. */
    public static final String SOURCE_FILE = "warden_dragon_phaseE4_animation_polish.blend";

    /** sha256 of {@link #SOURCE_FILE} at generation time. */
    public static final String SOURCE_SHA256 = "41c4a596a46835f03a2698036e434846cdce3a16cdb201e0b814c1abfd2ec497";

    /**
     * One clip's timing. Every tick is relative to the tick the clip started, so
     * a controller only has to remember one start tick to place all six markers.
     *
     * @param name            the Blender action name, which is also the GeckoLib
     *                        animation name - they are deliberately identical
     * @param lengthTicks     {@code animation_length * 20}, always exact
     * @param loop            true for the eight cycling locomotion/stance clips
     * @param telegraph       player-read window opens, or {@link #ABSENT}
     * @param charge          commitment point past which the attack should not be
     *                        cancelled by ordinary retargeting, or {@link #ABSENT}
     * @param impact          the one tick damage is applied, or {@link #ABSENT}
     * @param secondaryImpact a second, distinct damage application - not a repeat
     *                        of the first - or {@link #ABSENT}
     * @param recovery        punish window opens and interruption becomes legal
     * @param end             clip complete, state releases to idle or moving
     */
    public record Clip(String name, int lengthTicks, boolean loop,
                       int telegraph, int charge, int impact,
                       int secondaryImpact, int recovery, int end) {

        public boolean hasTelegraph() {
            return this.telegraph != ABSENT;
        }

        public boolean hasCharge() {
            return this.charge != ABSENT;
        }

        public boolean hasImpact() {
            return this.impact != ABSENT;
        }

        public boolean hasSecondaryImpact() {
            return this.secondaryImpact != ABSENT;
        }

        public boolean hasRecovery() {
            return this.recovery != ABSENT;
        }

        /**
         * True if the clip carries pose markers at all. The ten locomotion and
         * stance clips do not; they are driven by movement state, not a timeline.
         */
        public boolean hasMarkers() {
            return this.end != ABSENT;
        }
    }

    private static final Map<String, Clip> CLIPS;

    static {
        Map<String, Clip> m = new LinkedHashMap<>(43);
        add(m, new Clip("WD_ATTACK_RECOVER", 32, false, ABSENT, ABSENT, ABSENT, ABSENT,      9,     32));
        add(m, new Clip("WD_BITE", 48, false,      4,     15,     25, ABSENT,     33,     48));
        add(m, new Clip("WD_CHARGE_IMPACT", 52, false, ABSENT,      5,     13,     20,     29,     52));
        add(m, new Clip("WD_CHARGE_START", 30, false, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_CHARGE_START_COMBAT", 40, false,      3,     15,     24, ABSENT,     33,     40));
        add(m, new Clip("WD_CLAW_L", 56, false,      4,     17,     28, ABSENT,     38,     56));
        add(m, new Clip("WD_CLAW_R", 56, false,      5,     18,     30, ABSENT,     40,     56));
        add(m, new Clip("WD_COMBAT_IDLE", 100, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_COMBAT_READY", 36, false, ABSENT, ABSENT, ABSENT, ABSENT,     22,     36));
        add(m, new Clip("WD_CORE_VENT", 124, false,      7,     27,     42, ABSENT,     89,    124));
        add(m, new Clip("WD_CRYSTAL_ERUPTION", 76, false,      7,     27,     41,     49,     56,     76));
        add(m, new Clip("WD_ELEMENTAL_BREATH", 104, false,      6,     27,     44, ABSENT,     81,    104));
        add(m, new Clip("WD_ELEMENTAL_POUND", 92, false,      5,     33,     51,     61,     70,     92));
        add(m, new Clip("WD_ENRAGED_READY", 80, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_GROUND_POUND", 80, false,      5,     27,     44,     51,     59,     80));
        add(m, new Clip("WD_HEAVY_RECOVER", 52, false, ABSENT, ABSENT, ABSENT, ABSENT,     18,     52));
        add(m, new Clip("WD_HEAVY_WALK", 88, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_HIND_CLAW_L", 44, false,      5,     15,     24, ABSENT,     31,     44));
        add(m, new Clip("WD_HIND_CLAW_R", 44, false,      5,     16,     25, ABSENT,     32,     44));
        add(m, new Clip("WD_HIT_BODY", 24, false, ABSENT, ABSENT,      3, ABSENT,     11,     24));
        add(m, new Clip("WD_HIT_HEAD", 20, false, ABSENT, ABSENT,      3, ABSENT,      9,     20));
        add(m, new Clip("WD_HIT_HEAVY", 32, false, ABSENT, ABSENT,      5, ABSENT,     15,     32));
        add(m, new Clip("WD_HIT_LIGHT", 16, false, ABSENT, ABSENT,      3, ABSENT,      8,     16));
        add(m, new Clip("WD_HIT_STAGGER", 48, false, ABSENT, ABSENT,      6,     16,     28,     48));
        add(m, new Clip("WD_IDLE", 100, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_KNOCKBACK_RECOVER", 64, false, ABSENT, ABSENT,      7,     19,     33,     64));
        add(m, new Clip("WD_PRIMORDIAL_CHARGE_END", 60, false, ABSENT,      5,     15,     21,     33,     60));
        add(m, new Clip("WD_PRIMORDIAL_CHARGE_START", 44, false,      3,     15,     25, ABSENT,     35,     44));
        add(m, new Clip("WD_PRIMORDIAL_ROAR", 112, false,      7,     29,     47,     63,     87,    112));
        add(m, new Clip("WD_PUNISHMENT_SWEEP", 92, false,      5,     29,     55,     57,     68,     92));
        add(m, new Clip("WD_RUN", 32, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_SCULK_BURST", 68, false,      5,     23,     35, ABSENT,     47,     68));
        add(m, new Clip("WD_SCULK_TENDRIL_CAST", 64, false,      7,     24,     36, ABSENT,     47,     64));
        add(m, new Clip("WD_SONIC_ROAR", 96, false,      7,     27,     42,     56,     73,     96));
        add(m, new Clip("WD_STONE_GRAB", 100, false,      8,     30,     46,     62,     78,    100));
        add(m, new Clip("WD_STOP_FROM_RUN", 30, false, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_TAIL_SWEEP_L", 72, false,      4,     20,     41,     43,     51,     72));
        add(m, new Clip("WD_TAIL_SWEEP_R", 72, false,      5,     21,     43,     45,     52,     72));
        add(m, new Clip("WD_TERRITORIAL_ROAR", 88, false,      7,     23,     35, ABSENT,     65,     88));
        add(m, new Clip("WD_TURN_LEFT", 128, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_TURN_RIGHT", 128, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_WALK", 64, true, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT, ABSENT));
        add(m, new Clip("WD_WORLD_BREAK", 152, false,     11,     61,     88,    100,    119,    152));
        CLIPS = Collections.unmodifiableMap(m);
    }

    private static void add(Map<String, Clip> m, Clip c) {
        m.put(c.name(), c);
    }

    /**
     * Timing for one animation, or null if the name is not one of the 43 canonical
     * clips. Null rather than a throw, so a controller can fall back rather than
     * crash a server tick on a typo.
     */
    public static Clip of(String animationName) {
        return CLIPS.get(animationName);
    }

    /** True if {@code animationName} is one of the 43 canonical clips. */
    public static boolean has(String animationName) {
        return CLIPS.containsKey(animationName);
    }

    /** All 43 clips, in ascending name order. */
    public static Collection<Clip> all() {
        return CLIPS.values();
    }

    /** Number of clips in the table. Always 43 for the E4 asset. */
    public static int count() {
        return CLIPS.size();
    }

    private WardenDragonTimings() {
    }
}
