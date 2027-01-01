package com.ember.duality.alignment;

import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.artifact.ArtifactRegistry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which loadouts work, exhaustively, and why the two that do not are excluded structurally.
 *
 * <p>The five valid builds and the two invalid ones, from the brief:
 * <pre>
 *   VALID     LIGHT, DARK, BALANCE, BALANCE+LIGHT, BALANCE+DARK
 *   INVALID   LIGHT+DARK, LIGHT+BALANCE+DARK
 * </pre>
 *
 * <p>Nothing in the codebase enumerates that list, and this test is careful not to become the place that
 * does. The exclusion falls out of two independent rules — the stance is read from the two pole ledgers
 * ({@link AlignmentStance#of}), and an affinity is active only under a stance that backs it
 * ({@link Affinity#isActiveUnder}) — so committing to both poles produces CONTESTED, under which neither
 * pole pays. An invalid build is legal to wear and worth nothing, which is a balance answer rather than a
 * refusal, and it needs no special case to arrange.
 *
 * <p>Everything below is derived by walking real loadouts through the real engine over every combination of
 * counts, so a rule added anywhere in that path is caught here.
 */
public class ThreeWayExclusionTest {

    /** Three of each side, so ties, leads and margins of more than one are all reachable. */
    private static final int PER_SIDE = 3;

    private static final List<ResourceLocation> LIGHTS = new ArrayList<>();
    private static final List<ResourceLocation> DARKS = new ArrayList<>();
    private static final List<ResourceLocation> BALANCES = new ArrayList<>();

    private static ResourceLocation id(String path) {
        return new ResourceLocation("duality", path);
    }

    @BeforeEach
    public void registerProfiles() {
        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = true;
        ArtifactRegistry.clear();
        LIGHTS.clear();
        DARKS.clear();
        BALANCES.clear();
        for (int i = 0; i < PER_SIDE; i++) {
            LIGHTS.add(register(id("exclusion_light_" + i), "light", AlignmentWeight.light(8)));
            DARKS.add(register(id("exclusion_dark_" + i), "darkness", AlignmentWeight.dark(8)));
            BALANCES.add(register(id("exclusion_balance_" + i), "balanced", AlignmentWeight.balanced(6, 12)));
        }
    }

    @AfterEach
    public void clearProfiles() {
        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = false;
        ArtifactRegistry.clear();
    }

    private static ResourceLocation register(ResourceLocation itemId, String affinity, AlignmentWeight weight) {
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(itemId)
                .displayName(itemId.getPath())
                .rarity("COMMON")
                .elementAffinity(affinity)
                .alignmentWeight(weight)
                .build());
        return itemId;
    }

    /** A loadout of the given composition. */
    private static Set<ResourceLocation> build(int lights, int darks, int balances) {
        Set<ResourceLocation> set = new LinkedHashSet<>();
        for (int i = 0; i < lights; i++) set.add(LIGHTS.get(i));
        for (int i = 0; i < darks; i++) set.add(DARKS.get(i));
        for (int i = 0; i < balances; i++) set.add(BALANCES.get(i));
        return set;
    }

    // ===== THE FIVE VALID BUILDS PAY =====

    @Test
    public void everyValidBuildHasEveryItemActive() {
        // Valid means every worn item contributes. Checked at every size, not just at one item per side.
        for (int n = 1; n <= PER_SIDE; n++) {
            assertAllActive(build(n, 0, 0), "LIGHT x" + n);
            assertAllActive(build(0, n, 0), "DARK x" + n);
            assertAllActive(build(0, 0, n), "BALANCE x" + n);
        }
        for (int poles = 1; poles <= PER_SIDE; poles++) {
            for (int balances = 1; balances <= PER_SIDE; balances++) {
                assertAllActive(build(poles, 0, balances), "BALANCE+LIGHT " + poles + "/" + balances);
                assertAllActive(build(0, poles, balances), "BALANCE+DARK " + poles + "/" + balances);
            }
        }
    }

    @Test
    public void theHybridsCommitToTheirPole() {
        // BALANCE+LIGHT is a Light build, however much Balance is worn — that is what makes it a hybrid
        // rather than a third kind of balanced build. Balance used to cancel a pole item, so a single Balance
        // relic could drag the wearer back to balanced and switch their opposing items on.
        for (int balances = 1; balances <= PER_SIDE; balances++) {
            assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(build(1, 0, balances)));
            assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(build(0, 1, balances)));
        }
    }

    // ===== THE TWO INVALID BUILDS DO NOT =====

    @Test
    public void anEvenSplitContestsAndNeitherPolePays() {
        // LIGHT+DARK, and LIGHT+BALANCE+DARK: equal poles at every size, with and without Balance.
        for (int poles = 1; poles <= PER_SIDE; poles++) {
            for (int balances = 0; balances <= PER_SIDE; balances++) {
                Set<ResourceLocation> loadout = build(poles, poles, balances);
                String label = poles + "L/" + poles + "D/" + balances + "B";

                assertEquals(AlignmentStance.CONTESTED, AlignmentManager.stanceFrom(loadout),
                        "equal poles must contest: " + label);

                Set<ResourceLocation> active = AlignmentManager.resolveActive(loadout);
                for (int i = 0; i < poles; i++) {
                    assertFalse(active.contains(LIGHTS.get(i)), "Light must be inert in " + label);
                    assertFalse(active.contains(DARKS.get(i)), "Dark must be inert in " + label);
                }
                // Balance keeps working, which is what stops a contested wearer being locked out entirely
                // and is the reason CONTESTED is a bad build rather than a broken state.
                for (int i = 0; i < balances; i++) {
                    assertTrue(active.contains(BALANCES.get(i)), "Balance must survive " + label);
                }
                assertEquals(balances, active.size(), "only the Balance items may pay in " + label);
            }
        }
    }

    @Test
    public void theWeakerPoleIsAlwaysTheOneThatGoesInert() {
        // An unequal split is not invalid — it is a committed build carrying dead weight. The lead decides.
        for (int lights = 0; lights <= PER_SIDE; lights++) {
            for (int darks = 0; darks <= PER_SIDE; darks++) {
                if (lights == darks) continue;
                Set<ResourceLocation> loadout = build(lights, darks, 0);
                Set<ResourceLocation> active = AlignmentManager.resolveActive(loadout);
                boolean lightLeads = lights > darks;

                assertEquals(lightLeads ? AlignmentStance.LIGHT : AlignmentStance.DARK,
                        AlignmentManager.stanceFrom(loadout), lights + "L/" + darks + "D");
                assertEquals(lightLeads ? lights : darks, active.size(),
                        "only the leading side pays in " + lights + "L/" + darks + "D");
            }
        }
    }

    // ===== THE EXHAUSTIVE SWEEP =====

    @Test
    public void everyCompositionBehavesAsTheTwoRulesPredict() {
        // 4 x 4 x 4 compositions, each checked against the specification rather than against the code: the
        // stance follows from comparing the two pole totals, and an item is active exactly when its side is
        // backed. No composition may need an exception.
        int checked = 0;
        int contestedSeen = 0;
        for (int lights = 0; lights <= PER_SIDE; lights++) {
            for (int darks = 0; darks <= PER_SIDE; darks++) {
                for (int balances = 0; balances <= PER_SIDE; balances++) {
                    Set<ResourceLocation> loadout = build(lights, darks, balances);
                    String label = lights + "L/" + darks + "D/" + balances + "B";

                    // Predicted from the item counts alone, since every item of a side has equal weight here.
                    AlignmentStance expected;
                    if (lights > darks) expected = AlignmentStance.LIGHT;
                    else if (darks > lights) expected = AlignmentStance.DARK;
                    else expected = lights == 0 ? AlignmentStance.BALANCE : AlignmentStance.CONTESTED;

                    AlignmentStance actual = AlignmentManager.stanceFrom(loadout);
                    assertEquals(expected, actual, "stance for " + label);

                    int expectedActive = balances
                            + (expected == AlignmentStance.LIGHT ? lights : 0)
                            + (expected == AlignmentStance.DARK ? darks : 0);
                    assertEquals(expectedActive, AlignmentManager.resolveActive(loadout).size(),
                            "active count for " + label);

                    if (expected == AlignmentStance.CONTESTED) contestedSeen++;
                    checked++;
                }
            }
        }
        assertEquals(64, checked);
        assertTrue(contestedSeen >= PER_SIDE, "the sweep must reach the contested case at every pole size");
    }

    @Test
    public void noRuleAnywhereEnumeratesTheInvalidBuilds() {
        // The structural claim, asserted the only way it can be: the two invalid builds lose because of the
        // stance rule and the activity rule, so replaying those two rules by hand must reproduce the engine's
        // answer for every composition. If a special case existed, the hand-rolled prediction would diverge.
        for (int lights = 0; lights <= PER_SIDE; lights++) {
            for (int darks = 0; darks <= PER_SIDE; darks++) {
                for (int balances = 0; balances <= PER_SIDE; balances++) {
                    Set<ResourceLocation> loadout = build(lights, darks, balances);

                    AlignmentStance stance = AlignmentStance.of(lights * 8, darks * 8);
                    Set<ResourceLocation> predicted = new LinkedHashSet<>();
                    for (ResourceLocation item : loadout) {
                        Affinity affinity = AlignmentManager.affinityOf(item);
                        if (affinity.isActiveUnder(stance)) predicted.add(item);
                    }

                    assertEquals(predicted, AlignmentManager.resolveActive(loadout),
                            "engine diverged from the two stated rules at "
                                    + lights + "L/" + darks + "D/" + balances + "B");
                }
            }
        }
    }

    // ===== EQUIPMENT CHANGES =====

    @Test
    public void addingTheOpposingPoleCostsTheWholeBuild() {
        // The gameplay consequence, and the reason an invalid build does not need to be refused: a committed
        // Light wearer who puts on one Dark item loses every Light item at once.
        Set<ResourceLocation> committed = build(2, 0, 1);
        assertEquals(3, AlignmentManager.resolveActive(committed).size());

        Set<ResourceLocation> spoiled = build(2, 2, 1);
        assertEquals(1, AlignmentManager.resolveActive(spoiled).size(),
                "matching the pole exactly contests the stance and only Balance survives");
    }

    @Test
    public void removingTheOpposingPoleRestoresEverything() {
        // And it restores itself, with no state to reset and nothing re-equipped.
        assertEquals(1, AlignmentManager.resolveActive(build(1, 1, 1)).size());
        assertEquals(2, AlignmentManager.resolveActive(build(1, 0, 1)).size());
    }

    @Test
    public void tippingTheLeadRevivesOneSideAndKillsTheOther() {
        // A contested wearer has two ways out, and both work: drop the weaker pole, or outweigh it.
        Set<ResourceLocation> contested = build(2, 2, 0);
        assertTrue(AlignmentManager.resolveActive(contested).isEmpty());

        Set<ResourceLocation> tipped = build(3, 2, 0);
        Set<ResourceLocation> active = AlignmentManager.resolveActive(tipped);
        assertEquals(3, active.size());
        assertTrue(active.contains(LIGHTS.get(0)));
        assertFalse(active.contains(DARKS.get(0)));
    }

    // ===== THE GATE AGREES WITH THE ACTIVITY RULE =====

    @Test
    public void aContestedWearerMayNotAddToEitherPoleButMayAddBalance() {
        UUID pid = UUID.randomUUID();
        AlignmentManager.setClientStance(pid, AlignmentStance.CONTESTED);
        AlignmentManager.get(pid).setScores(24, 24, 24, 0);

        assertNotNull(AlignmentManager.checkEquip(pid, gateProfile("light", "RARE")),
                "a contested wearer must not be sold more Light");
        assertNotNull(AlignmentManager.checkEquip(pid, gateProfile("darkness", "RARE")),
                "nor more Dark");
        assertNull(AlignmentManager.checkEquip(pid, gateProfile("balanced", "RARE")),
                "Balance is the way out, so it must stay available");
    }

    @Test
    public void aHybridWearerMayAddBothItsPoleAndBalance() {
        UUID pid = UUID.randomUUID();
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);
        AlignmentManager.get(pid).setScores(24, 0, 24, 24);

        assertNull(AlignmentManager.checkEquip(pid, gateProfile("light", "LEGENDARY")));
        assertNull(AlignmentManager.checkEquip(pid, gateProfile("balanced", "LEGENDARY")));
        assertNotNull(AlignmentManager.checkEquip(pid, gateProfile("darkness", "RARE")),
                "the opposing pole stays shut while the wearer is committed");
    }

    private static ArtifactProfile gateProfile(String affinity, String rarity) {
        AlignmentWeight weight = switch (affinity) {
            case "light" -> AlignmentWeight.light(8);
            case "darkness" -> AlignmentWeight.dark(8);
            default -> AlignmentWeight.balanced(6, 12);
        };
        return ArtifactProfile.builder()
                .artifactId(id("exclusion_gate_" + affinity + "_" + rarity.toLowerCase(java.util.Locale.ROOT)))
                .displayName("gate " + affinity)
                .rarity(rarity)
                .elementAffinity(affinity)
                .alignmentWeight(weight)
                .build();
    }

    // ===== HELPERS =====

    private static void assertAllActive(Set<ResourceLocation> loadout, String label) {
        assertEquals(loadout, AlignmentManager.resolveActive(loadout),
                "every item in a valid build must pay: " + label);
    }
}
