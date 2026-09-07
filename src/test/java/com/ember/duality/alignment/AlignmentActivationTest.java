package com.ember.duality.alignment;

import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.artifact.ArtifactRegistry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Equipped is not the same as active.
 *
 * <p>An artifact whose alignment is inert under its wearer's stance keeps its slot and loses its effects.
 * These tests pin both halves of that: that the item goes inert, and that nothing ever takes it away from
 * the player in order to achieve it.
 *
 * <p>The activation rule is exercised through {@link AlignmentManager#resolveActive} rather than
 * through the poll, because the poll needs a live {@code ServerPlayer}. It is the same code path —
 * the poll calls it — and it is where the interesting property lives.
 *
 * <p>The expectations below are written from the activation table in {@link Affinity#isActiveUnder}, not
 * from what the code was observed to return. Two of them changed deliberately and a test that reads the
 * implementation back to itself would have ratified the old behaviour instead of catching it: a Balance
 * item is now active under every stance (which is what makes BALANCE+LIGHT and BALANCE+DARK playable), and
 * the stance itself is read from the Light and Dark ledger totals rather than by counting items and
 * subtracting the Balance count from the leader.
 */
public class AlignmentActivationTest {

    private static final ResourceLocation LIGHT = id("test_light");
    private static final ResourceLocation LIGHT_TWO = id("test_light_two");
    private static final ResourceLocation DARK = id("test_dark");
    private static final ResourceLocation DARK_TWO = id("test_dark_two");
    private static final ResourceLocation BALANCE = id("test_balance");
    private static final ResourceLocation NEUTRAL = id("test_neutral");
    private static final ResourceLocation UNMANAGED = id("test_unmanaged");

    private static ResourceLocation id(String path) {
        return new ResourceLocation("duality", path);
    }

    @BeforeEach
    public void registerProfiles() {
        ArtifactRegistry.clear();
        register(LIGHT, "light", AlignmentWeight.light(8));
        register(LIGHT_TWO, "light", AlignmentWeight.light(8));
        register(DARK, "darkness", AlignmentWeight.dark(8));
        register(DARK_TWO, "darkness", AlignmentWeight.dark(8));
        register(BALANCE, "balanced", AlignmentWeight.balanced(4, 8));
        register(NEUTRAL, "neutral", AlignmentWeight.NONE);
        // UNMANAGED is deliberately left unregistered.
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

    /**
     * Builds a worn set. Deliberately not {@code Set.of}, which throws on a repeated element — the
     * exhaustive loops below draw the same kind more than once on purpose.
     */
    private static Set<ResourceLocation> worn(ResourceLocation... ids) {
        Set<ResourceLocation> set = new LinkedHashSet<>();
        for (ResourceLocation id : ids) set.add(id);
        return set;
    }

    /**
     * The BALANCE+LIGHT hybrid: a Balance artifact worn alongside a committed Light loadout.
     *
     * <p>Light 16, Dark 0, Balance 8 — a LIGHT stance, because the stance is read from the two pole
     * ledgers and a Balance item pays into neither. It cannot drag a committed wearer back to balanced,
     * which is what it used to do when dominance counted items and subtracted the Balance count.
     */
    private static Set<ResourceLocation> lightWearingBalance() {
        return worn(LIGHT, LIGHT_TWO, BALANCE);
    }

    /** The BALANCE+DARK mirror of {@link #lightWearingBalance()}. */
    private static Set<ResourceLocation> darkWearingBalance() {
        return worn(DARK, DARK_TWO, BALANCE);
    }

    // ===== ACTIVATION =====

    @Test
    public void compatibleItemIsActive() {
        // Two Light artifacts and nothing opposing them: the stance is LIGHT and both keep working.
        Set<ResourceLocation> equipped = worn(LIGHT, LIGHT_TWO);

        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(equipped));
        assertEquals(AlignmentManager.Dominance.LIGHT, AlignmentManager.dominanceFrom(equipped));
        assertEquals(equipped, AlignmentManager.resolveActive(equipped));
    }

    @Test
    public void oneItemIsEnoughToCommit() {
        // A single Light artifact is a Light stance. The old item-counting rule needed two, because a
        // Balance item could cancel one — which is no longer how the stance is read.
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(worn(LIGHT)));
        assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(worn(DARK)));
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(worn(LIGHT, BALANCE)));
        assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(worn(DARK, BALANCE)));
    }

    @Test
    public void anEmptyLoadoutIsBalancedNotContested() {
        // Zero against zero is the one tie that is not a contest: nothing is worn, so nothing is opposed.
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.stanceFrom(worn()));
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.stanceFrom(worn(NEUTRAL, UNMANAGED)));
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.stanceFrom(worn(BALANCE)));
    }

    @Test
    public void incompatibleItemHasZeroGameplayEffect() {
        // The opposing-pole case: a Dark artifact worn by someone who has committed to Light. It is absent
        // from the active set, and the active set is what the effect engine and the resonance manager are
        // handed — so it carries no attributes, no triggers and no bonuses.
        Set<ResourceLocation> equipped = worn(LIGHT, LIGHT_TWO, DARK);
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(equipped));

        Set<ResourceLocation> active = AlignmentManager.resolveActive(equipped);
        assertFalse(active.contains(DARK), "a Dark artifact must go inert under a Light stance");
        assertTrue(active.contains(LIGHT));
        assertTrue(active.contains(LIGHT_TWO));
    }

    @Test
    public void balancedItemStaysActiveAlongsideEitherPole() {
        // The behaviour change. A Balance artifact used to switch off the instant its wearer picked up
        // anything Light or Dark, which left the two hybrid builds unplayable and eleven Balance relics
        // useful only in a loadout containing nothing else. Balance is now active under every stance.
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(lightWearingBalance()));
        assertTrue(AlignmentManager.resolveActive(lightWearingBalance()).contains(BALANCE),
                "BALANCE+LIGHT must be a playable hybrid");

        assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(darkWearingBalance()));
        assertTrue(AlignmentManager.resolveActive(darkWearingBalance()).contains(BALANCE),
                "BALANCE+DARK must be a playable hybrid");

        // ...and on its own, where the stance is BALANCE.
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.stanceFrom(worn(BALANCE)));
        assertTrue(AlignmentManager.resolveActive(worn(BALANCE)).contains(BALANCE));
    }

    @Test
    public void bothPolesGoInertWhenContested() {
        // What replaces the old "Balance is suppressed off balance" rule as the thing that makes an illegal
        // build lose. One Light against one Dark is CONTESTED, under which neither pole is active — so the
        // loadout is legal to wear and worth nothing, with no rule anywhere enumerating "Light plus Dark is
        // forbidden".
        Set<ResourceLocation> contested = worn(LIGHT, DARK);
        assertEquals(AlignmentStance.CONTESTED, AlignmentManager.stanceFrom(contested));

        Set<ResourceLocation> active = AlignmentManager.resolveActive(contested);
        assertFalse(active.contains(LIGHT));
        assertFalse(active.contains(DARK));
        assertTrue(active.isEmpty());
    }

    @Test
    public void theThreeWayBuildLosesBothPolesAndKeepsBalance() {
        // LIGHT+BALANCE+DARK, the other invalid build. Equal poles with Balance worn is still CONTESTED —
        // Balance is not a contender for the stance — so both poles go inert and only the Balance item pays.
        Set<ResourceLocation> threeWay = worn(LIGHT, DARK, BALANCE);
        assertEquals(AlignmentStance.CONTESTED, AlignmentManager.stanceFrom(threeWay));

        assertEquals(worn(BALANCE), AlignmentManager.resolveActive(threeWay));
    }

    @Test
    public void opposingSidesAreSuppressed() {
        // Two Light against one Dark: Light leads, so the Dark artifact goes inert.
        Set<ResourceLocation> lightHeavy = worn(LIGHT, LIGHT_TWO, DARK);
        assertEquals(AlignmentStance.LIGHT, AlignmentManager.stanceFrom(lightHeavy));
        assertFalse(AlignmentManager.resolveActive(lightHeavy).contains(DARK));

        Set<ResourceLocation> darkHeavy = worn(DARK, DARK_TWO, LIGHT);
        assertEquals(AlignmentStance.DARK, AlignmentManager.stanceFrom(darkHeavy));
        assertFalse(AlignmentManager.resolveActive(darkHeavy).contains(LIGHT));
    }

    @Test
    public void neutralAndUnmanagedItemsAreNeverSuppressed() {
        // Nothing without an affinity may be caught by this rule. The Call of God carries no profile
        // at all, and Element Charms are deliberately unrestricted; both read as neutral.
        for (AlignmentManager.Dominance dominance : AlignmentManager.Dominance.values()) {
            assertFalse(Affinity.NEUTRAL.isSuppressedBy(dominance));
        }

        Set<ResourceLocation> active = AlignmentManager.resolveActive(worn(LIGHT, NEUTRAL, UNMANAGED));
        assertTrue(active.contains(NEUTRAL));
        assertTrue(active.contains(UNMANAGED));
    }

    @Test
    public void switchingBackRestoresTheEffect() {
        // Suppression carries no state, so it undoes itself. Wearing a Light artifact alongside a Dark one
        // contests the stance and kills both; taking the Light one off brings the Dark one back, with no
        // re-equip and nothing to reset.
        assertFalse(AlignmentManager.resolveActive(worn(LIGHT, DARK)).contains(DARK));
        assertTrue(AlignmentManager.resolveActive(worn(DARK)).contains(DARK));

        // And in the other direction: adding a second Dark artifact commits the wearer to Dark, which
        // revives the Dark items and inerts the Light one instead.
        Set<ResourceLocation> darkLeaning = AlignmentManager.resolveActive(worn(LIGHT, DARK, DARK_TWO));
        assertTrue(darkLeaning.contains(DARK));
        assertTrue(darkLeaning.contains(DARK_TWO));
        assertFalse(darkLeaning.contains(LIGHT));
    }

    @Test
    public void suppressedItemsContributeNothingToTheScores() {
        // An inactive item stops counting entirely, so the stance and the HUD figures are computed from the
        // active set. A Dark artifact worn under Light must not soften the Light lead the way it would if it
        // were still totalled.
        Set<ResourceLocation> equipped = worn(LIGHT, LIGHT_TWO, DARK);
        assertEquals(worn(LIGHT, LIGHT_TWO), AlignmentManager.resolveActive(equipped));
        assertEquals(AlignmentStance.LIGHT,
                AlignmentManager.stanceFrom(AlignmentManager.resolveActive(equipped)));
    }

    // ===== CONVERGENCE =====

    @Test
    public void filteringNeverChangesTheStanceItFilteredUnder_exceptWhenContested() {
        // What makes one filtering pass correct, stated precisely rather than as blanket idempotence.
        //
        // For a committed or balanced loadout, filtering cannot move the stance: under LIGHT the Dark items
        // leave, which lowers the Dark total and leaves Light alone, so light > dark still holds; DARK
        // mirrors it; BALANCE suppresses nothing. A second pass is therefore a no-op.
        //
        // CONTESTED is the documented exception and the reason the poll caches the stance from the worn set.
        // Removing both poles drives both ledgers to zero, and zero-versus-zero reads as BALANCE — so a
        // second pass would revive the very items the first pass killed. Asserting plain idempotence here
        // would have demanded the wrong behaviour.
        ResourceLocation[] kinds = {LIGHT, LIGHT_TWO, DARK, BALANCE, NEUTRAL, UNMANAGED};
        int checked = 0;
        int contested = 0;
        for (ResourceLocation a : kinds) {
            for (ResourceLocation b : kinds) {
                for (ResourceLocation c : kinds) {
                    Set<ResourceLocation> equipped = worn(a, b, c);
                    AlignmentStance stance = AlignmentManager.stanceFrom(equipped);
                    Set<ResourceLocation> once = AlignmentManager.resolveActive(equipped);

                    if (stance == AlignmentStance.CONTESTED) {
                        // Both poles are gone, so what is left cannot be contested any more.
                        assertNotEquals(AlignmentStance.CONTESTED, AlignmentManager.stanceFrom(once),
                                "a contested loadout must not stay contested after filtering: " + equipped);
                        contested++;
                    } else {
                        assertEquals(once, AlignmentManager.resolveActive(once),
                                "second pass changed the active set for " + equipped);
                        assertEquals(stance, AlignmentManager.stanceFrom(once),
                                "filtering changed the stance it filtered under, for " + equipped);
                    }
                    checked++;
                }
            }
        }
        assertEquals(216, checked);
        assertTrue(contested > 0, "the exhaustive sweep must actually reach the contested case");
    }

    @Test
    public void suppressionOnlyEverRemoves() {
        // An inactive item contributes nothing, but activation must never invent an item either.
        ResourceLocation[] kinds = {LIGHT, LIGHT_TWO, DARK, BALANCE, NEUTRAL, UNMANAGED};
        for (ResourceLocation a : kinds) {
            for (ResourceLocation b : kinds) {
                Set<ResourceLocation> equipped = worn(a, b);
                assertTrue(equipped.containsAll(AlignmentManager.resolveActive(equipped)));
            }
        }
    }

    // ===== THE TOOLTIP CONDITION =====

    @Test
    public void theActivityTableInFull() {
        // The whole rule, all sixteen cells, stated rather than derived. This is the specification the rest
        // of the alignment system rests on, so it is written out longhand: a reader should be able to check
        // it against the table in Affinity.isActiveUnder without running anything.
        AlignmentStance light = AlignmentStance.LIGHT;
        AlignmentStance dark = AlignmentStance.DARK;
        AlignmentStance balance = AlignmentStance.BALANCE;
        AlignmentStance contested = AlignmentStance.CONTESTED;

        assertTrue(Affinity.LIGHT.isActiveUnder(light));
        assertFalse(Affinity.LIGHT.isActiveUnder(dark));
        assertTrue(Affinity.LIGHT.isActiveUnder(balance));
        assertFalse(Affinity.LIGHT.isActiveUnder(contested));

        assertFalse(Affinity.DARK.isActiveUnder(light));
        assertTrue(Affinity.DARK.isActiveUnder(dark));
        assertTrue(Affinity.DARK.isActiveUnder(balance));
        assertFalse(Affinity.DARK.isActiveUnder(contested));

        assertTrue(Affinity.BALANCED.isActiveUnder(light));
        assertTrue(Affinity.BALANCED.isActiveUnder(dark));
        assertTrue(Affinity.BALANCED.isActiveUnder(balance));
        assertTrue(Affinity.BALANCED.isActiveUnder(contested));

        assertTrue(Affinity.NEUTRAL.isActiveUnder(light));
        assertTrue(Affinity.NEUTRAL.isActiveUnder(dark));
        assertTrue(Affinity.NEUTRAL.isActiveUnder(balance));
        assertTrue(Affinity.NEUTRAL.isActiveUnder(contested));

        // Suppression is the negation, by construction rather than by a second table.
        for (AlignmentStance stance : AlignmentStance.values()) {
            for (Affinity affinity : Affinity.values()) {
                assertNotEquals(affinity.isActiveUnder(stance), affinity.isSuppressedBy(stance));
            }
        }
    }

    @Test
    public void tooltipWarnsExactlyWhenSuppressed() {
        // The tooltip renders its warning on this predicate and nothing else, so the truth table is
        // the specification for that line. Twelve cases, stated rather than derived.
        //
        // Read through Dominance, which is what the tooltip holds on the client. CONTESTED is absent from
        // that enum, so a contested wearer sees the BALANCED column — deliberately the permissive reading,
        // so the client never draws a restriction the server would not enforce.
        AlignmentManager.Dominance light = AlignmentManager.Dominance.LIGHT;
        AlignmentManager.Dominance dark = AlignmentManager.Dominance.DARK;
        AlignmentManager.Dominance balanced = AlignmentManager.Dominance.BALANCED;

        assertFalse(Affinity.LIGHT.isSuppressedBy(light));
        assertTrue(Affinity.LIGHT.isSuppressedBy(dark));
        assertFalse(Affinity.LIGHT.isSuppressedBy(balanced));

        assertTrue(Affinity.DARK.isSuppressedBy(light));
        assertFalse(Affinity.DARK.isSuppressedBy(dark));
        assertFalse(Affinity.DARK.isSuppressedBy(balanced));

        // Balance is never suppressed, under any stance. These three used to be true, true, false.
        assertFalse(Affinity.BALANCED.isSuppressedBy(light));
        assertFalse(Affinity.BALANCED.isSuppressedBy(dark));
        assertFalse(Affinity.BALANCED.isSuppressedBy(balanced));

        assertFalse(Affinity.NEUTRAL.isSuppressedBy(light));
        assertFalse(Affinity.NEUTRAL.isSuppressedBy(dark));
        assertFalse(Affinity.NEUTRAL.isSuppressedBy(balanced));
    }

    @Test
    public void theEquipGateAndTheActivityRuleAgree() {
        // These used to be two rules over the same question, and they disagreed: the equip gate let a
        // Balance item on under any dominance while the wider suppression rule then switched it off, so the
        // game permitted a loadout it would not honour. One rule now, so the answer a player gets at the
        // point of equipping is the answer they keep.
        for (AlignmentStance stance : AlignmentStance.values()) {
            for (Affinity affinity : Affinity.values()) {
                assertEquals(affinity.isSuppressedBy(stance), affinity.isBlockedBy(stance),
                        affinity + " under " + stance + ": equipping and activity must give one answer");
            }
        }

        // Balance in particular stays equippable under every stance.
        for (AlignmentStance stance : AlignmentStance.values()) {
            assertFalse(Affinity.BALANCED.isBlockedBy(stance),
                    "Balance must remain equippable under " + stance);
        }
        for (AlignmentManager.Dominance dominance : AlignmentManager.Dominance.values()) {
            assertFalse(Affinity.BALANCED.isBlockedBy(dominance),
                    "Balance must remain equippable under " + dominance);
        }
        assertTrue(Affinity.DARK.isBlockedBy(AlignmentManager.Dominance.LIGHT));
        assertTrue(Affinity.LIGHT.isBlockedBy(AlignmentManager.Dominance.DARK));
        assertFalse(Affinity.NEUTRAL.isBlockedBy(AlignmentManager.Dominance.LIGHT));
    }

    // ===== THE ITEM IS NEVER TAKEN AWAY =====

    @Test
    public void nothingEjectsDropsOrMovesAnEquippedItem() throws IOException {
        // The forbidden remedy, asserted against the source because the behaviour it describes cannot
        // be reached from a unit test. AlignmentValidator used to pull the item into the inventory,
        // drop it on the ground when the inventory was full, and blank the Curios slot.
        String validator = read("src/main/java/com/ember/duality/alignment/AlignmentValidator.java");
        assertFalse(validator.contains("getInventory().add"),
                "an incompatible item must never be moved to the inventory");
        assertFalse(validator.contains("player.drop"),
                "an incompatible item must never be dropped into the world");
        assertFalse(validator.contains("setStackInSlot"),
                "an incompatible item must never be cleared from its Curios slot");
    }

    @Test
    public void noAlignmentCodeWritesToACuriosSlot() throws IOException {
        // Wider than the validator: nothing in the alignment package, and nothing in the poller that
        // feeds it, may write to a Curios handler. Reading the slots is how the poll works; writing to
        // them is the behaviour this whole design exists to avoid.
        for (String path : new String[]{
                "src/main/java/com/ember/duality/alignment/AlignmentManager.java",
                "src/main/java/com/ember/duality/alignment/AlignmentValidator.java",
                "src/main/java/com/ember/duality/CuriosPoller.java"}) {
            String source = read(path);
            assertFalse(source.contains("setStackInSlot"), path + " must not write to a Curios slot");
            assertFalse(source.contains(".drop("), path + " must not drop an equipped item");
        }
    }

    @Test
    public void deactivationIsImmediateNotPolled() throws IOException {
        // An equip change must drive all three consumers, not just this one. The immediate refresh
        // used to call the alignment poll alone, which left attribute modifiers and resonance bonuses
        // live for up to a full poll interval after an item went inactive.
        String manager = read("src/main/java/com/ember/duality/alignment/AlignmentManager.java");
        assertTrue(manager.contains("CuriosPoller.refresh(player)"),
                "refreshImmediate must drive the whole poll");

        String poller = read("src/main/java/com/ember/duality/CuriosPoller.java");
        assertTrue(poller.contains("activeEquipment(player.getUUID(), equipped)"),
                "the poller must hand the active subset to the downstream consumers");
        assertFalse(poller.contains("onEquipmentPoll(player, equipped)"),
                "the effect engine must not be fed the raw worn set");
        assertFalse(poller.contains("ResonanceManager.onCuriosPoll(player, equipped)"),
                "the resonance manager must not be fed the raw worn set");
    }

    @Test
    public void theWarningTextIsLocalised() throws IOException {
        // The warning is authored in the language file, in the namespace the other tooltip lines use,
        // rather than written into the class.
        String tooltips = read("src/main/java/com/ember/duality/client/tooltip/ModTooltips.java");
        assertTrue(tooltips.contains("tooltip.duality.alignment.incompatible"),
                "the tooltip must emit the translation key");
        assertTrue(tooltips.contains("isSuppressedBy(stance)"),
                "the warning must be conditional on suppression, not shown unconditionally");

        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        assertTrue(lang.contains("\"tooltip.duality.alignment.incompatible\""),
                "the translation key must be defined in en_us.json");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
