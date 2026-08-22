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
 * <p>An artifact whose alignment opposes the current dominance of its wearer keeps its slot and loses
 * its effects. These tests pin both halves of that: that the item goes inert, and that nothing ever
 * takes it away from the player in order to achieve it.
 *
 * <p>The activation rule is exercised through {@link AlignmentManager#resolveActive} rather than
 * through the poll, because the poll needs a live {@code ServerPlayer}. It is the same code path —
 * the poll calls it — and it is where the interesting property lives.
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
     * A loadout that produces Light dominance while a Balance artifact is worn.
     *
     * <p>Two Light artifacts, not one. Dominance is decided by counting items, and a Balance item
     * cancels a Light one: {@code lightItems - balanceItems} must exceed zero, so one Light against
     * one Balance reads as BALANCED rather than as Light. Suppression is only interesting once the
     * wearer has actually committed, which takes the second Light artifact.
     */
    private static Set<ResourceLocation> lightWearingBalance() {
        return worn(LIGHT, LIGHT_TWO, BALANCE);
    }

    /** The Dark mirror of {@link #lightWearingBalance()}. */
    private static Set<ResourceLocation> darkWearingBalance() {
        return worn(DARK, DARK_TWO, BALANCE);
    }

    // ===== ACTIVATION =====

    @Test
    public void compatibleItemIsActive() {
        // Two Light artifacts and nothing opposing them: dominance is Light and both keep working.
        Set<ResourceLocation> equipped = worn(LIGHT, LIGHT_TWO);

        assertEquals(AlignmentManager.Dominance.LIGHT, AlignmentManager.dominanceFrom(equipped));
        assertEquals(equipped, AlignmentManager.resolveActive(equipped));
    }

    @Test
    public void incompatibleItemHasZeroGameplayEffect() {
        // The reported case: a Balance artifact worn by someone who has committed to Light. It is
        // absent from the active set, and the active set is what the effect engine and the resonance
        // manager are handed — so it carries no attributes, no triggers and no bonuses.
        Set<ResourceLocation> equipped = lightWearingBalance();
        assertEquals(AlignmentManager.Dominance.LIGHT, AlignmentManager.dominanceFrom(equipped));

        Set<ResourceLocation> active = AlignmentManager.resolveActive(equipped);
        assertFalse(active.contains(BALANCE), "a Balance artifact must go inert under Light dominance");
        assertTrue(active.contains(LIGHT));
        assertTrue(active.contains(LIGHT_TWO));
    }

    @Test
    public void balancedItemIsSuppressedOffBalanceInBothDirections() {
        assertFalse(AlignmentManager.resolveActive(lightWearingBalance()).contains(BALANCE));
        assertFalse(AlignmentManager.resolveActive(darkWearingBalance()).contains(BALANCE));

        // ...and works when the wearer really is balanced.
        assertEquals(AlignmentManager.Dominance.BALANCED, AlignmentManager.dominanceFrom(worn(BALANCE)));
        assertTrue(AlignmentManager.resolveActive(worn(BALANCE)).contains(BALANCE));
    }

    @Test
    public void opposingSidesAreSuppressed() {
        // Two Light against one Dark: Light dominates, so the Dark artifact goes inert.
        Set<ResourceLocation> lightHeavy = worn(LIGHT, LIGHT_TWO, DARK);
        assertEquals(AlignmentManager.Dominance.LIGHT, AlignmentManager.dominanceFrom(lightHeavy));
        assertFalse(AlignmentManager.resolveActive(lightHeavy).contains(DARK));

        Set<ResourceLocation> darkHeavy = worn(DARK, DARK_TWO, LIGHT);
        assertEquals(AlignmentManager.Dominance.DARK, AlignmentManager.dominanceFrom(darkHeavy));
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
        // Wearing the Light artifact suppresses the Balance one; taking the Light artifact off brings
        // it back, with no re-equip and no state left over to reset.
        assertFalse(AlignmentManager.resolveActive(lightWearingBalance()).contains(BALANCE));
        assertTrue(AlignmentManager.resolveActive(worn(BALANCE)).contains(BALANCE));

        // Dropping to one Light artifact is enough on its own: the wearer is no longer committed, so
        // the Balance artifact is live again without being touched.
        assertTrue(AlignmentManager.resolveActive(worn(LIGHT, BALANCE)).contains(BALANCE));
    }

    @Test
    public void suppressedItemsContributeNothingToTheScores() {
        // An inactive item stops counting entirely, so the dominance and the HUD figures are computed
        // from the active set. A Balance artifact worn under Light must not soften the Light score the
        // way it would if it were still counted.
        assertEquals(AlignmentManager.Dominance.LIGHT,
                AlignmentManager.dominanceFrom(AlignmentManager.resolveActive(lightWearingBalance())));
        assertEquals(worn(LIGHT, LIGHT_TWO), AlignmentManager.resolveActive(lightWearingBalance()));
    }

    // ===== CONVERGENCE =====

    @Test
    public void activationReachesAFixedPointInOnePass() {
        // The claim that makes a single filtering pass correct: filtering never changes the dominance
        // it was filtered under, so a second filter is a no-op. Checked over every loadout of three
        // items drawn from the six kinds that behave differently. Both Light artifacts are in the
        // pool so that loadouts which genuinely commit to a side are covered, not only ones that
        // cancel out.
        ResourceLocation[] kinds = {LIGHT, LIGHT_TWO, DARK, BALANCE, NEUTRAL, UNMANAGED};
        int checked = 0;
        for (ResourceLocation a : kinds) {
            for (ResourceLocation b : kinds) {
                for (ResourceLocation c : kinds) {
                    Set<ResourceLocation> equipped = worn(a, b, c);
                    Set<ResourceLocation> once = AlignmentManager.resolveActive(equipped);
                    Set<ResourceLocation> twice = AlignmentManager.resolveActive(once);

                    assertEquals(once, twice, "second pass changed the active set for " + equipped);
                    assertEquals(AlignmentManager.dominanceFrom(equipped),
                            AlignmentManager.dominanceFrom(once),
                            "filtering changed the dominance it filtered under, for " + equipped);
                    checked++;
                }
            }
        }
        assertEquals(216, checked);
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
    public void tooltipWarnsExactlyWhenSuppressed() {
        // The tooltip renders its warning on this predicate and nothing else, so the truth table is
        // the specification for that line. Twelve cases, stated rather than derived.
        AlignmentManager.Dominance light = AlignmentManager.Dominance.LIGHT;
        AlignmentManager.Dominance dark = AlignmentManager.Dominance.DARK;
        AlignmentManager.Dominance balanced = AlignmentManager.Dominance.BALANCED;

        assertFalse(Affinity.LIGHT.isSuppressedBy(light));
        assertTrue(Affinity.LIGHT.isSuppressedBy(dark));
        assertFalse(Affinity.LIGHT.isSuppressedBy(balanced));

        assertTrue(Affinity.DARK.isSuppressedBy(light));
        assertFalse(Affinity.DARK.isSuppressedBy(dark));
        assertFalse(Affinity.DARK.isSuppressedBy(balanced));

        assertTrue(Affinity.BALANCED.isSuppressedBy(light));
        assertTrue(Affinity.BALANCED.isSuppressedBy(dark));
        assertFalse(Affinity.BALANCED.isSuppressedBy(balanced));

        assertFalse(Affinity.NEUTRAL.isSuppressedBy(light));
        assertFalse(Affinity.NEUTRAL.isSuppressedBy(dark));
        assertFalse(Affinity.NEUTRAL.isSuppressedBy(balanced));
    }

    @Test
    public void suppressionDoesNotChangeWhatCanBeEquipped() {
        // Suppression is a separate and wider rule. The equip gate keeps its own answer, and Balance
        // in particular stays equippable under every dominance — this fix must not quietly become a
        // second way to reject an item.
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
        assertTrue(tooltips.contains("isSuppressedBy(dom)"),
                "the warning must be conditional on suppression, not shown unconditionally");

        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        assertTrue(lang.contains("\"tooltip.duality.alignment.incompatible\""),
                "the translation key must be defined in en_us.json");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
