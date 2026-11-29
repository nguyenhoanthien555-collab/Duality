package com.ember.duality.item;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.DualityStateResolver;
import com.ember.duality.alignment.DualityStateResolver.ResonantState;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the bow still has three states, and whether it is still the alignment engine that picks one.
 *
 * <p>Two separate claims, and they fail in different ways. The first is that the state comes from the
 * player: {@link DualityStateResolver#fromCounts} is pure, so its branches are driven here for real. The
 * second is that the bow projects all three and routes each one somewhere different — a bow that resolved
 * Equilibrium correctly and then fired the Holy lance would pass every state test and still be wrong.
 * That half is a source contract, because {@code AethernoxBowItem} extends {@code BowItem} and cannot be
 * class-loaded outside ModLauncher; the shot ids are the exception, since {@code static final String}
 * constants are inlined by the compiler and need no class initialisation.
 *
 * <p>The resolver is shared with Eclipse Armor on purpose — the rule used to live only inside
 * {@code AethernoxBowItem.resolveState}, and a second copy is a second chance for the two to disagree
 * about what the player is. {@code ArmorAlignmentBehaviourTest} covers the armour's side of the same
 * authority; this file covers the bow's, and the resolver branches below are what both of them rest on.
 *
 * <p>CODE-PROVEN, not asserted here: that a drawn shot in a running game produces the state's projectile
 * and its particles. Particle spawning needs a {@code ServerLevel}. What is asserted is that each state
 * reaches its own handler and that no two handlers are the same one.
 */
class AethernoxBowStateRoutingTest {

    private static final Path BOW = Path.of("src", "main", "java", "com", "ember", "duality",
            "item", "AethernoxBowItem.java");

    /** Every shot id the bow can stamp on an arrow. */
    private static final List<String> SHOT_IDS = List.of(
            AethernoxBowItem.SHOT_BOLT_LIGHT,
            AethernoxBowItem.SHOT_BOLT_VOID,
            AethernoxBowItem.SHOT_LANCE,
            AethernoxBowItem.SHOT_EXECUTION,
            AethernoxBowItem.SHOT_EQUILIBRIUM);

    // ===== the shared authority, driven for real =====

    @Test
    @DisplayName("Worn alignment gear decides the state, and the three buckets stay three answers")
    void alignmentGearDecidesTheState() {
        // One item of gear is enough for dominance to be believed. Each bucket must come back as its own
        // state — if two of them collapsed, the bow would silently lose a profile.
        assertEquals(ResonantState.LIGHT,
                DualityStateResolver.fromCounts(1, 0, 0, AlignmentManager.Dominance.LIGHT, false));
        assertEquals(ResonantState.DARK,
                DualityStateResolver.fromCounts(0, 1, 0, AlignmentManager.Dominance.DARK, false));
        assertEquals(ResonantState.BALANCED,
                DualityStateResolver.fromCounts(0, 0, 1, AlignmentManager.Dominance.BALANCED, false));

        // Dominance outranks the relic, not the other way round: a player in Light gear whose relic reads
        // Unholy is playing Light. Without this the bow would answer to the item instead of the player.
        assertEquals(ResonantState.LIGHT,
                DualityStateResolver.fromCounts(1, 0, 0, AlignmentManager.Dominance.LIGHT, true));
        assertEquals(ResonantState.BALANCED,
                DualityStateResolver.fromCounts(0, 0, 1, AlignmentManager.Dominance.BALANCED, true));

        // Which slot the count sits in must not decide anything by itself — dominance is already the
        // engine's summary of the loadout, so a mixed loadout resolves to whatever it summarised to.
        assertEquals(ResonantState.DARK,
                DualityStateResolver.fromCounts(2, 3, 1, AlignmentManager.Dominance.DARK, false));

        assertEquals(3, EnumSet.allOf(ResonantState.class).size(), "ResonantState has gained or lost a "
                + "state. Every switch over it in the bow and the armour is exhaustive with no default, "
                + "so the compiler will find the call sites — but the tests below enumerate three.");
    }

    @Test
    @DisplayName("With no alignment gear the state falls back to the relic, and Equilibrium is unreachable")
    void withoutGearTheStateFallsBackToTheRelic() {
        // The reason the fallback exists at all: getItemCounts reads {0,0,0} for a player wearing
        // nothing, and dominance answers BALANCED for that. Trusting it would hand a brand new player the
        // Equilibrium skill on their first charged shot, so Equilibrium has to be something built toward.
        for (AlignmentManager.Dominance dominance : AlignmentManager.Dominance.values()) {
            assertEquals(ResonantState.LIGHT,
                    DualityStateResolver.fromCounts(0, 0, 0, dominance, false),
                    "A player with no alignment gear and a Holy relic resolved to something other than "
                            + "Light under dominance " + dominance + ".");
            assertEquals(ResonantState.DARK,
                    DualityStateResolver.fromCounts(0, 0, 0, dominance, true),
                    "A player with no alignment gear and an Unholy relic resolved to something other "
                            + "than Dark under dominance " + dominance + ".");
        }

        // Gear but no computed dominance yet — the same fallback, because an uncomputed loadout is not
        // evidence of balance either.
        assertEquals(ResonantState.LIGHT, DualityStateResolver.fromCounts(1, 0, 0, null, false));
        assertEquals(ResonantState.DARK, DualityStateResolver.fromCounts(0, 1, 0, null, true));

        // Stated as its own assertion because it is the rule, not a side effect: no combination that
        // lacks gear can produce Equilibrium.
        for (AlignmentManager.Dominance dominance : AlignmentManager.Dominance.values()) {
            for (boolean unholy : new boolean[]{false, true}) {
                assertNotEquals(ResonantState.BALANCED,
                        DualityStateResolver.fromCounts(0, 0, 0, dominance, unholy),
                        "Equilibrium became reachable by owning nothing (dominance " + dominance
                                + ", relic unholy " + unholy + ").");
            }
        }
    }

    @Test
    @DisplayName("The five shot ids are five distinct strings")
    void theFiveShotIdsAreDistinct() {
        for (String id : SHOT_IDS) {
            assertFalse(id == null || id.isBlank(), "A shot id is blank, so its arrows carry no routing "
                    + "tag and fall through onArrowHit's default arm doing nothing.");
        }
        assertEquals(SHOT_IDS.size(), Set.copyOf(SHOT_IDS).size(), "Two shot ids are the same string: "
                + SHOT_IDS + ". The id is what onArrowHit switches on, so a collision routes one state's "
                + "arrows into another state's handler.");
    }

    // ===== the bow's projection of it =====

    @Test
    @DisplayName("The bow projects all three resonant states onto three distinct profiles")
    void theBowProjectsAllThreeStates() throws IOException {
        String code = code();
        String resolve = body(code, "static BowState resolveState(Player player)");

        // The state must be asked for, not decided. One call, to the shared resolver.
        assertEquals(1, count(resolve, "DualityStateResolver.resolve(player)"),
                "resolveState no longer delegates to the shared resolver exactly once.");
        for (String arm : List.of("case LIGHT -> BowState.HOLY;", "case DARK -> BowState.UNHOLY;",
                "case BALANCED -> BowState.BALANCED;")) {
            assertEquals(1, count(resolve, arm), "resolveState is missing the arm `" + arm + "`, or "
                    + "declares it more than once. Three states must reach three profiles.");
        }
        assertFalse(resolve.contains("default"), "resolveState has gained a default arm. Exhaustiveness "
                + "is what makes a fourth resonant state a compile error here rather than a state that "
                + "silently plays as one of the other three.");

        String bowState = body(code, "enum BowState");
        for (String constant : List.of("HOLY(SHOT_LANCE", "UNHOLY(SHOT_EXECUTION",
                "BALANCED(SHOT_EQUILIBRIUM")) {
            assertEquals(1, count(bowState, constant), "BowState no longer declares `" + constant
                    + "`. Each profile owns exactly one charged shot; sharing one would give two states "
                    + "the same skill.");
        }
    }

    @Test
    @DisplayName("Every state-derived branch is exhaustive, so no state can quietly borrow another's cue")
    void everyStateDerivedBranchIsExhaustive() throws IOException {
        String code = code();

        // Each of these is a place the three states diverge: which mark a bolt places, which particle the
        // draw ring and release use, and which release sound plays. A default arm in any of them would
        // let a new state inherit whatever the fallback happened to be.
        for (String signature : List.of(
                "private static String boltShot(ItemStack bow, BowState state)",
                "private static ParticleOptions statePrimary(BowState state)",
                "private void playReleaseSound(Level level, Player player, BowState state)")) {
            String branch = body(code, signature);
            for (String arm : List.of("case HOLY ->", "case UNHOLY ->", "case BALANCED ->")) {
                assertEquals(1, count(branch, arm), signature + " is missing the arm `" + arm + "`.");
            }
            assertFalse(branch.contains("default ->") || branch.contains("default:"),
                    signature + " has gained a default arm.");
        }

        // The three release sounds are three events, not one played at three pitches.
        String sound = body(code, "private void playReleaseSound(Level level, Player player, BowState state)");
        for (String event : List.of("AETHERNOX_HOLY_RELEASE", "AETHERNOX_UNHOLY_RELEASE",
                "AETHERNOX_BALANCE_RELEASE")) {
            assertEquals(1, count(sound, event), "playReleaseSound no longer references " + event + ".");
        }

        // And three particles, so the draw ring reads as the state the player is in before they release.
        String particle = body(code, "private static ParticleOptions statePrimary(BowState state)");
        assertEquals(1, count(particle, "ParticleTypes.END_ROD"));
        assertEquals(1, count(particle, "ParticleTypes.SOUL"));
        assertEquals(1, count(particle, "ParticleTypes.ENCHANT"));
        assertEquals(1, count(code, "spawnDrawRing(serverLevel, player, resolveState(player))"),
                "The draw ring no longer takes the live state, so the cue would stop matching the shot.");
    }

    @Test
    @DisplayName("Each shot id reaches its own handler, and an arrow from an older build is harmless")
    void eachShotIdReachesItsOwnHandler() throws IOException {
        String code = code();
        String dispatch = body(code, "public static void onArrowHit(LivingHurtEvent event)");

        // Five arms, five different methods. Two ids sharing a handler is exactly how "distinct
        // projectile routing" stops being true without anything failing to compile.
        for (String arm : List.of(
                "case SHOT_BOLT_LIGHT -> onLightBolt(",
                "case SHOT_BOLT_VOID -> onVoidBolt(",
                "case SHOT_LANCE -> onJudgementLance(",
                "case SHOT_EXECUTION -> onAbyssalExecution(",
                "case SHOT_EQUILIBRIUM -> onEquilibrium(")) {
            assertEquals(1, count(dispatch, arm), "onArrowHit is missing the arm `" + arm + "`.");
        }

        // Every handler exists once, so none of the five arms points at a shared implementation.
        for (String handler : List.of("onLightBolt", "onVoidBolt", "onJudgementLance",
                "onAbyssalExecution", "onEquilibrium")) {
            assertTrue(code.contains("static void " + handler + "("),
                    handler + " is no longer declared, so its arm cannot be doing what it claims.");
        }

        // The switch is on a stack tag rather than an enum, so it needs the default arm the others must
        // not have: a bow from a previous build stamps ids this version does not know.
        assertTrue(dispatch.contains("default ->"), "onArrowHit lost its default arm. This switch reads a "
                + "string off an arrow's NBT, so an arrow stamped by an older build would throw instead "
                + "of just landing as a plain hit.");
        assertEquals(1, count(dispatch, "data.getString(TAG_SHOT)"),
                "onArrowHit no longer routes on the shot id the arrow carries.");
    }

    @Test
    @DisplayName("The bow reads the player's state through the resolver and never off the item")
    void theBowNeverDecidesTheStateItself() throws IOException {
        String code = code();

        // A relic-state constant read anywhere in the bow would be the item deciding what the player is,
        // which is the thing the resolver was extracted to stop. `DualityStateResolver` does not match
        // this fragment — the character after the class name is `R`, not a dot.
        assertEquals(0, count(code, "DualityState."), "The bow reads a DualityState constant directly. "
                + "The relic fallback belongs inside DualityStateResolver, where the armour sees the same "
                + "answer; read here it is a second copy of the rule.");

        // Nor does the bow query the alignment engine itself. Both of these live behind the resolver.
        assertEquals(0, count(code, "AlignmentManager."), "The bow calls AlignmentManager directly. The "
                + "gear-before-dominance ordering is the subtle half of the rule and must have exactly "
                + "one implementation.");

        // And the projection is the only route in: nothing else in the bow may manufacture a BowState.
        assertEquals(1, count(code, "static BowState resolveState(Player player)"));
        for (String literal : List.of("BowState.HOLY", "BowState.UNHOLY", "BowState.BALANCED")) {
            assertEquals(1, count(code, literal), literal + " is named " + count(code, literal)
                    + " times in the bow. Exactly one, inside resolveState, or some other path is "
                    + "choosing a profile without consulting the player.");
        }
    }

    @Test
    @DisplayName("Light purifies in a descending column, Dark answers in soul, and they share nothing")
    void eachSideKeepsItsOwnImpactCue() throws IOException {
        String code = code();

        String light = body(code, "private static void onLightBolt(Player player, LivingEntity target)");
        assertEquals(1, count(light, "spawnPurificationVfx(target)"),
                "The Light bolt no longer runs its purification VFX.");
        assertEquals(1, count(light, "MobEffects.GLOWING"),
                "The Light bolt no longer marks its target visibly, so a player cannot see the mark took.");

        String purify = body(code, "private static void spawnPurificationVfx(LivingEntity target)");
        // Descending rather than rising: the column falls onto the target, which is what makes it read as
        // something arriving from above instead of the target emitting it.
        assertTrue(purify.contains("dy -= "), "The purification column no longer descends. A rising "
                + "column reads as the target giving something off, not as judgement landing on it.");
        assertEquals(1, count(purify, "ParticleTypes.END_ROD"),
                "The purification column is no longer built from END_ROD.");
        assertTrue(purify.contains("SoundEvents.AMETHYST_BLOCK_CHIME")
                        && purify.contains("SoundEvents.BEACON_ACTIVATE"),
                "The purification impact lost one of its two holy layers.");

        String dark = body(code, "private static void onVoidBolt(Player player, LivingEntity target)");
        assertEquals(1, count(dark, "ParticleTypes.SOUL"),
                "The Void bolt no longer answers in soul particles.");
        assertTrue(dark.contains("SoundEvents.SOUL_ESCAPE"), "The Void bolt lost its soul audio.");
        assertEquals(1, count(dark, "MobEffects.DARKNESS"),
                "The Void bolt no longer darkens its target.");

        // The two sides must not converge on one look. Asserted rather than assumed, because both are
        // edited by hand and a copied line is the easy way for them to end up identical.
        assertFalse(dark.contains("ParticleTypes.END_ROD") || dark.contains("spawnPurificationVfx"),
                "The Void bolt has picked up the Light bolt's VFX.");
        assertFalse(light.contains("ParticleTypes.SOUL"),
                "The Light bolt has picked up the Void bolt's particles.");
    }

    // ===== helpers =====

    /**
     * The bow's source with comments and string-literal bodies blanked to spaces, same length as the
     * input.
     *
     * <p>The same technique {@code EclipseBladeBurstAuthorityTest} uses, and for the same reason: this
     * file's own subject matter is discussed by name in the bow's javadoc — {@code AlignmentManager} and
     * {@code DualityState} are both @link-ed there while explaining why the bow must not call them — so
     * counting occurrences in the raw text would count the explanation as a violation. Kept local rather
     * than shared because each test needs a different subset and a cross-package source-parsing utility
     * would be a new piece of architecture rather than a test helper.
     */
    private static String code() throws IOException {
        char[] out = Files.readString(BOW).toCharArray();
        String source = new String(out);
        int i = 0;
        while (i < out.length) {
            char c = out[i];
            if (c == '/' && i + 1 < out.length && out[i + 1] == '/') {
                while (i < out.length && out[i] != '\n') out[i++] = ' ';
            } else if (c == '/' && i + 1 < out.length && out[i + 1] == '*') {
                int end = source.indexOf("*/", i + 2);
                int stop = end < 0 ? out.length : end + 2;
                while (i < stop) {
                    if (out[i] != '\n') out[i] = ' ';
                    i++;
                }
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < out.length && source.charAt(j) != c) {
                    j += source.charAt(j) == '\\' ? 2 : 1;
                }
                for (int k = i + 1; k < Math.min(j, out.length); k++) out[k] = ' ';
                i = Math.min(j + 1, out.length);
            } else {
                i++;
            }
        }
        return new String(out);
    }

    /** The body of the member whose declaration contains {@code signature}, braces included. */
    private static String body(String code, String signature) {
        int at = code.indexOf(signature);
        assertTrue(at >= 0, "AethernoxBowItem no longer declares `" + signature + "`. The contract this "
                + "test checks has moved; point it at the new declaration rather than deleting it.");
        int open = code.indexOf('{', at + signature.length());
        assertTrue(open >= 0, "No body found for `" + signature + "`");
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            if (code.charAt(i) == '{') depth++;
            if (code.charAt(i) == '}' && --depth == 0) return code.substring(open, i + 1);
        }
        throw new IllegalStateException("Unbalanced body for `" + signature + "`");
    }

    private static int count(String haystack, String needle) {
        int total = 0;
        for (int at = haystack.indexOf(needle); at >= 0; at = haystack.indexOf(needle, at + 1)) total++;
        return total;
    }
}
