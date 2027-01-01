package com.ember.duality.alignment;

import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.artifact.ArtifactRegistry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Three ledgers, and no item funding two of them.
 *
 * <p>The defect this pins shut: {@link AlignmentWeight#balanced(int, int)} builds {@code (side, side, balance)},
 * so summing the raw triples credited every Balance item to Light <i>and</i> Dark at once. With eleven items
 * authored at {@code balanced(6, 12)}, four Balance relics were simultaneously worth 24 Light — a LEGENDARY
 * Light requirement — and 24 Dark, from a loadout that had committed to neither pole. Three ledgers only mean
 * anything if a single item cannot pay into two.
 *
 * <p>The fix is at the calculation layer, not in the content: the 24 authored {@code balanced(...)} call sites
 * are untouched and still describe a Balance item as holding both poles, which is what the tooltip and the
 * audit read. {@link AlignmentWeight#ledger()} decides what is actually summed.
 */
public class AlignmentLedgerTest {

    private static final ResourceLocation LIGHT = id("ledger_light");
    private static final ResourceLocation DARK = id("ledger_dark");
    private static final ResourceLocation BALANCE = id("ledger_balance");
    private static final ResourceLocation BALANCE_TWO = id("ledger_balance_two");
    private static final ResourceLocation NEUTRAL = id("ledger_neutral");

    private static ResourceLocation id(String path) {
        return new ResourceLocation("duality", path);
    }

    @BeforeEach
    public void registerProfiles() {
        ArtifactRegistry.clear();
        register(LIGHT, "light", AlignmentWeight.light(8));
        register(DARK, "darkness", AlignmentWeight.dark(8));
        // The real shape of the eleven heaviest Balance items in current content.
        register(BALANCE, "balanced", AlignmentWeight.balanced(6, 12));
        register(BALANCE_TWO, "balanced", AlignmentWeight.balanced(6, 12));
        register(NEUTRAL, "neutral", AlignmentWeight.NONE);
    }

    @AfterEach
    public void clearProfiles() {
        ArtifactRegistry.clear();
    }

    private static void register(ResourceLocation itemId, String affinity, AlignmentWeight weight) {
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(itemId)
                .displayName(itemId.getPath())
                .rarity("COMMON")
                .elementAffinity(affinity)
                .alignmentWeight(weight)
                .build());
    }

    private static Set<ResourceLocation> worn(ResourceLocation... ids) {
        Set<ResourceLocation> set = new LinkedHashSet<>();
        for (ResourceLocation id : ids) set.add(id);
        return set;
    }

    // ===== ONE ITEM, ONE LEDGER =====

    @Test
    public void aBalanceItemPaysBalanceAndNeitherPole() {
        AlignmentWeight authored = AlignmentWeight.balanced(6, 12);
        assertEquals(6, authored.light(), "the authored triple is untouched");
        assertEquals(6, authored.dark());
        assertEquals(12, authored.balance());

        AlignmentWeight paid = authored.ledger();
        assertEquals(0, paid.light(), "a Balance item must not advance the Light ladder");
        assertEquals(0, paid.dark(), "a Balance item must not advance the Dark ladder");
        assertEquals(12, paid.balance());
    }

    @Test
    public void aPoleItemPaysOnlyItsOwnLedger() {
        AlignmentWeight light = AlignmentWeight.light(8).ledger();
        assertEquals(8, light.light());
        assertEquals(0, light.dark());
        assertEquals(0, light.balance());

        AlignmentWeight dark = AlignmentWeight.dark(8).ledger();
        assertEquals(0, dark.light());
        assertEquals(8, dark.dark());
        assertEquals(0, dark.balance());
    }

    @Test
    public void aNeutralItemPaysNothing() {
        assertTrue(AlignmentWeight.NONE.ledger().isNone());
        assertTrue(AlignmentWeight.of(0, 0, 0).ledger().isNone());
    }

    @Test
    public void normalisingIsIdempotent() {
        // What the engine sums must itself be already normalised, or a second tally over an active set would
        // shrink the totals again.
        for (AlignmentWeight weight : List.of(
                AlignmentWeight.light(8), AlignmentWeight.dark(8),
                AlignmentWeight.balanced(6, 12), AlignmentWeight.balanced(4, 8),
                AlignmentWeight.balanced(1, 3), AlignmentWeight.NONE,
                AlignmentWeight.of(3, 7, 2), AlignmentWeight.of(9, 9, 0))) {
            AlignmentWeight once = weight.ledger();
            assertEquals(once, once.ledger(), "normalising twice changed " + weight);
        }
    }

    @Test
    public void normalisingNeverInflatesALedger() {
        // The normalisation only ever removes. No authored shape may end up paying more into any ledger than
        // it declared, in any direction.
        for (int light = 0; light <= 12; light += 3) {
            for (int dark = 0; dark <= 12; dark += 3) {
                for (int balance = 0; balance <= 12; balance += 3) {
                    AlignmentWeight authored = AlignmentWeight.of(light, dark, balance);
                    AlignmentWeight paid = authored.ledger();
                    assertTrue(paid.light() <= authored.light(), "inflated Light for " + authored);
                    assertTrue(paid.dark() <= authored.dark(), "inflated Dark for " + authored);
                    assertTrue(paid.balance() <= authored.balance(), "inflated Balance for " + authored);
                }
            }
        }
    }

    @Test
    public void theAffinityIsUnchangedByNormalising() {
        // Which ledger an item pays into is decided by its affinity, so normalising must not be able to move
        // the affinity — that would make the rule self-referential.
        for (int light = 0; light <= 9; light += 3) {
            for (int dark = 0; dark <= 9; dark += 3) {
                for (int balance = 0; balance <= 9; balance += 3) {
                    AlignmentWeight authored = AlignmentWeight.of(light, dark, balance);
                    if (authored.isNone()) continue;
                    // A weight whose only figure is a pole share drops to nothing when normalised, and
                    // nothing has no side; every other shape keeps its side.
                    AlignmentWeight paid = authored.ledger();
                    if (!paid.isNone()) {
                        assertEquals(authored.affinity(), paid.affinity(),
                                "normalising moved the affinity of " + authored);
                    }
                }
            }
        }
    }

    // ===== THE ENGINE SUMS THE NORMALISED VALUES =====

    @Test
    public void aPureBalanceLoadoutHasZeroInBothPoles() {
        // Directly the old bug: two relics at balanced(6, 12) used to total 12 Light and 12 Dark.
        Set<ResourceLocation> equipped = worn(BALANCE, BALANCE_TWO);
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.stanceFrom(equipped),
                "a pure Balance loadout must read as BALANCE, not as a tie between two funded poles");

        // Read through the gate, which is what a player actually meets: a LEGENDARY Light item wants 24 Light,
        // and 24 Balance must not pay for it.
        java.util.UUID pid = java.util.UUID.randomUUID();
        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = true;
        try {
            AlignmentManager.setClientStance(pid, AlignmentStance.BALANCE);
            AlignmentManager.get(pid).setScores(0, 0, 24, 0);

            EquipRejection light = AlignmentManager.checkEquip(pid, ArtifactProfile.builder()
                    .artifactId(id("ledger_leg_light"))
                    .displayName("leg light")
                    .rarity("LEGENDARY")
                    .elementAffinity("light")
                    .alignmentWeight(AlignmentWeight.light(12))
                    .build());

            assertNotNull(light, "24 Balance must not satisfy a 24 Light requirement");
            assertEquals(24, light.required());
            assertEquals(0, light.current());
        } finally {
            AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = false;
        }
    }

    @Test
    public void balanceDoesNotDecideTheStance() {
        // Balance is never a contender. However much of it is worn, the stance comes from the two poles.
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(worn(LIGHT, BALANCE, BALANCE_TWO)));
        assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(worn(DARK, BALANCE, BALANCE_TWO)));
        assertEquals(AlignmentStance.CONTESTED,
                AlignmentManager.stanceFrom(worn(LIGHT, DARK, BALANCE, BALANCE_TWO)));
    }

    @Test
    public void balanceStillCountsAsAnItem() {
        // The ledger change is about weight, not about item counts. Gameplay that scales per-Balance-item
        // still needs the count, and it cannot be recovered from the score because weights are not uniform.
        assertTrue(AlignmentWeight.balanced(6, 12).countsToward(AlignmentManager.Dominance.BALANCED));
        assertFalse(AlignmentWeight.balanced(6, 12).countsToward(AlignmentManager.Dominance.LIGHT));
        assertFalse(AlignmentWeight.balanced(6, 12).countsToward(AlignmentManager.Dominance.DARK));
    }

    @Test
    public void theTooltipSideOfTheContractIsPreserved() {
        // A Balance item may still describe itself as holding both poles — that is authored flavour and the
        // tooltip and audit read it. Only the arithmetic was normalised.
        AlignmentWeight authored = AlignmentWeight.balanced(6, 12);
        assertEquals(Affinity.BALANCED, authored.affinity());
        assertEquals("balanced", authored.affinityToken());
        assertEquals(6, authored.light(), "the authored Light share must survive for display");
    }

    // ===== THE AUDIT SEES THE NORMALISATION =====

    @Test
    public void theAuditReportsEveryNormalisedItemAndNoPoleItem() {
        List<AlignmentAudit.Normalisation> normalised = AlignmentAudit.collectNormalisations();

        Set<ResourceLocation> reported = new LinkedHashSet<>();
        for (AlignmentAudit.Normalisation entry : normalised) reported.add(entry.id());

        assertTrue(reported.contains(BALANCE), "a Balance item's authored weight differs from what it pays");
        assertTrue(reported.contains(BALANCE_TWO));
        assertFalse(reported.contains(LIGHT), "a Light item pays exactly what it declares");
        assertFalse(reported.contains(DARK));
        assertFalse(reported.contains(NEUTRAL));

        for (AlignmentAudit.Normalisation entry : normalised) {
            assertNotEquals(entry.authored(), entry.paid());
            assertEquals(entry.authored().ledger(), entry.paid());
            assertFalse(entry.describe().isEmpty());
        }
    }
}
