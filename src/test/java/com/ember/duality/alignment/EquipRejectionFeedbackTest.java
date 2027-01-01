package com.ember.duality.alignment;

import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a player is told when an item refuses them, and that they are told enough to act on it.
 *
 * <p>The old answer was a single sentence with no numbers in it — "Requires at least 24 Light Alignment
 * (Legendary)." at best, "Your soul rejects the darkness." at worst — which said that they had failed but
 * not by how much, nor which of the two rules had refused, nor whether grinding would ever fix it. These
 * tests pin the structured answer that replaced it.
 *
 * <p>Asserted on {@link EquipRejection}'s fields rather than on rendered text. {@code Component.translatable}
 * resolves against a language file that a plain unit test never loads, so the sentence is not the
 * specification — the record is. The lang keys are checked separately, as keys, against {@code en_us.json}.
 */
public class EquipRejectionFeedbackTest {

    private UUID pid;

    @BeforeEach
    public void setUp() {
        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = true;
        pid = UUID.randomUUID();
        AlignmentManager.setClientStance(pid, AlignmentStance.BALANCE);
        PlayerAlignmentData data = AlignmentManager.get(pid);
        data.setScores(0, 0, 0, 0);
        data.setItemCounts(0, 0, 0);
    }

    @org.junit.jupiter.api.AfterEach
    public void tearDown() {
        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = false;
    }

    private static EquipmentProfile profile(String path, String affinity, String rarity, AlignmentWeight weight) {
        return ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", path))
                .displayName(path)
                .rarity(rarity)
                .elementAffinity(affinity)
                .alignmentWeight(weight)
                .build();
    }

    // ===== THE SHORTFALL CASE =====

    @Test
    public void shortfallCarriesRequirementCurrentAndGap() {
        // The worked example from the brief: Dark requirement 8, current Dark 6, missing 2, Rare.
        AlignmentManager.get(pid).setScores(0, 6, 0, 6);
        AlignmentManager.setClientStance(pid, AlignmentStance.DARK);

        EquipRejection rejection = AlignmentManager.checkEquip(pid,
                profile("feedback_rare_dark", "darkness", "RARE", AlignmentWeight.dark(8)));

        assertNotNull(rejection);
        assertEquals(EquipRejection.Kind.SHORTFALL, rejection.kind());
        assertEquals(Affinity.DARK, rejection.affinity());
        assertEquals(EquipmentRarity.RARE, rejection.rarity());
        assertEquals(8, rejection.required());
        assertEquals(6, rejection.current());
        assertEquals(2, rejection.missing());
    }

    @Test
    public void theShortfallIsReadFromTheItemsOwnLedger() {
        // A Light item is priced against Light and must not be credited with the wearer's Dark score, nor
        // the reverse. The ledgers were interchangeable while a Balanced item paid into both.
        AlignmentManager.get(pid).setScores(20, 0, 0, 20);
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);

        assertNull(AlignmentManager.checkEquip(pid,
                profile("feedback_epic_light", "light", "EPIC", AlignmentWeight.light(8))),
                "20 Light clears the EPIC requirement of 16");

        AlignmentManager.setClientStance(pid, AlignmentStance.BALANCE);
        EquipRejection dark = AlignmentManager.checkEquip(pid,
                profile("feedback_epic_dark", "darkness", "EPIC", AlignmentWeight.dark(8)));
        assertNotNull(dark, "20 Light must do nothing for a Dark item");
        assertEquals(0, dark.current());
        assertEquals(16, dark.missing());
    }

    @Test
    public void balanceIsPricedAgainstTheBalanceLedger() {
        // The Balance ladder reads the same numbers against its own ledger. Two relics at balanced(6, 12)
        // total 24 Balance, which clears LEGENDARY; three clear MYTHIC.
        AlignmentManager.get(pid).setScores(0, 0, 24, 0);

        assertNull(AlignmentManager.checkEquip(pid,
                profile("feedback_leg_balance", "balanced", "LEGENDARY", AlignmentWeight.balanced(6, 12))));

        EquipRejection mythic = AlignmentManager.checkEquip(pid,
                profile("feedback_myth_balance", "balanced", "MYTHIC", AlignmentWeight.balanced(6, 12)));
        assertNotNull(mythic);
        assertEquals(Affinity.BALANCED, mythic.affinity());
        assertEquals(32, mythic.required());
        assertEquals(24, mythic.current());
        assertEquals(8, mythic.missing());
    }

    @Test
    public void exactThresholdPassesAndOneBelowFails() {
        // Every rung, at the boundary and one under it. The ladder is 0/0/8/16/24/32.
        record Rung(String rarity, int required) {}
        Rung[] ladder = {
                new Rung("RARE", 8), new Rung("EPIC", 16),
                new Rung("LEGENDARY", 24), new Rung("MYTHIC", 32)
        };
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);
        for (Rung rung : ladder) {
            EquipmentProfile item = profile("feedback_ladder_" + rung.rarity().toLowerCase(java.util.Locale.ROOT),
                    "light", rung.rarity(), AlignmentWeight.light(8));

            AlignmentManager.get(pid).setScores(rung.required(), 0, 0, rung.required());
            assertNull(AlignmentManager.checkEquip(pid, item),
                    rung.rarity() + " must be equippable at exactly " + rung.required());

            AlignmentManager.get(pid).setScores(rung.required() - 1, 0, 0, rung.required() - 1);
            EquipRejection oneShort = AlignmentManager.checkEquip(pid, item);
            assertNotNull(oneShort, rung.rarity() + " must refuse at " + (rung.required() - 1));
            assertEquals(1, oneShort.missing(), "one below the rung is a gap of exactly one");
        }
    }

    @Test
    public void commonAndUncommonAskForNothing() {
        // The bottom two rungs have no requirement, so a new player can start somewhere.
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);
        assertEquals(0, AlignmentManager.requiredScore(EquipmentRarity.COMMON));
        assertEquals(0, AlignmentManager.requiredScore(EquipmentRarity.UNCOMMON));
        assertNull(AlignmentManager.checkEquip(pid,
                profile("feedback_common", "light", "COMMON", AlignmentWeight.light(2))));
        assertNull(AlignmentManager.checkEquip(pid,
                profile("feedback_uncommon", "light", "UNCOMMON", AlignmentWeight.light(4))));
    }

    // ===== THE STANCE CASE =====

    @Test
    public void stanceRefusalNamesTheStanceAndCarriesNoNumbers() {
        // A wrong-build refusal. The figures are deliberately absent, because there is no gap to close:
        // missing() is zero and the tooltip renders no Missing line for this kind.
        AlignmentManager.get(pid).setScores(30, 0, 0, 30);
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);

        EquipRejection rejection = AlignmentManager.checkEquip(pid,
                profile("feedback_stance_dark", "darkness", "RARE", AlignmentWeight.dark(8)));

        assertNotNull(rejection);
        assertEquals(EquipRejection.Kind.STANCE, rejection.kind());
        assertEquals(AlignmentStance.LIGHT, rejection.stance());
        assertEquals(Affinity.DARK, rejection.affinity());
        assertEquals(0, rejection.missing());
        assertNull(rejection.rarity(), "a stance refusal is not about the rarity");
    }

    @Test
    public void stanceOutranksShortfall() {
        // Both rules fire: Dark gear, a Light stance, zero Dark score. The stance answer is the useful one,
        // because clearing the shortfall would not let them wear it.
        AlignmentManager.setClientStance(pid, AlignmentStance.LIGHT);
        EquipRejection rejection = AlignmentManager.checkEquip(pid,
                profile("feedback_precedence", "darkness", "MYTHIC", AlignmentWeight.dark(12)));
        assertNotNull(rejection);
        assertEquals(EquipRejection.Kind.STANCE, rejection.kind());
    }

    @Test
    public void bothPolesAreRefusedWhenContested() {
        // The invalid build, from the equip gate's side. Wearing Light and Dark at once leaves neither pole
        // active, so neither may be added to — the gate and the activity rule give one answer.
        AlignmentManager.setClientStance(pid, AlignmentStance.CONTESTED);
        AlignmentManager.get(pid).setScores(30, 30, 0, 0);

        EquipRejection light = AlignmentManager.checkEquip(pid,
                profile("feedback_contested_light", "light", "RARE", AlignmentWeight.light(8)));
        EquipRejection dark = AlignmentManager.checkEquip(pid,
                profile("feedback_contested_dark", "darkness", "RARE", AlignmentWeight.dark(8)));

        assertNotNull(light);
        assertNotNull(dark);
        assertEquals(EquipRejection.Kind.STANCE, light.kind());
        assertEquals(EquipRejection.Kind.STANCE, dark.kind());

        // Balance is still welcome, which is what keeps a contested wearer from being locked out entirely.
        AlignmentManager.get(pid).setScores(30, 30, 8, 0);
        assertNull(AlignmentManager.checkEquip(pid,
                profile("feedback_contested_balance", "balanced", "RARE", AlignmentWeight.balanced(4, 8))));
    }

    @Test
    public void neutralItemsAreNeverRefused() {
        // Nothing without an affinity may be caught by either rule, under any stance, at any rarity.
        for (AlignmentStance stance : AlignmentStance.values()) {
            AlignmentManager.setClientStance(pid, stance);
            assertNull(AlignmentManager.checkEquip(pid,
                    profile("feedback_neutral_" + stance.token(), "neutral", "MYTHIC", AlignmentWeight.NONE)),
                    "a neutral item must be equippable under " + stance);
        }
    }

    @Test
    public void aNullProfileIsNotARefusal() {
        // Items with no profile at all — The Call of God, Element Charms — pass straight through.
        assertNull(AlignmentManager.checkEquip(pid, null));
        assertTrue(AlignmentManager.isEquippable(pid, null));
    }

    // ===== THE TOOLTIP WIRING =====

    @Test
    public void theTooltipRendersTheRejectionsFigures() throws IOException {
        // The tooltip must ask for the structured rejection and render its numbers, not fall back to the
        // string wrapper. Asserted against the source because ItemTooltipEvent needs a live client.
        String tooltips = code("src/main/java/com/ember/duality/client/tooltip/ModTooltips.java");

        assertTrue(tooltips.contains("AlignmentManager.checkEquip(pid, profile)"),
                "the tooltip must ask for the structured rejection");
        assertFalse(tooltips.contains("validateEquipment"),
                "the tooltip must not use the string wrapper, which discards the figures");
        assertTrue(tooltips.contains("rejection.message()"),
                "the localised sentence comes from the rejection itself");
        assertTrue(tooltips.contains("rejection.missing()"),
                "the gap must be rendered");
        assertTrue(tooltips.contains("AlignmentManager.ledgerScore(data, profile.affinity())"),
                "the wearer's own total in the item's ledger must be shown");
        assertTrue(tooltips.contains("EquipRejection.Kind.SHORTFALL"),
                "the Missing line is only meaningful for a shortfall");
    }

    @Test
    public void theTooltipReadsTheStanceNotTheDominance() throws IOException {
        // Four-valued, so a contested wearer is not shown the balanced build's permissions.
        String tooltips = code("src/main/java/com/ember/duality/client/tooltip/ModTooltips.java");
        assertTrue(tooltips.contains("AlignmentManager.getStance(pid)"));
        assertTrue(tooltips.contains("isSuppressedBy(stance)"),
                "the inert warning must be conditional on the stance");
        assertFalse(tooltips.contains("getDominance("),
                "the tooltip should read the authoritative four-valued stance");
    }

    @Test
    public void theTooltipHoldsNoPlayerFacingEnglish() throws IOException {
        // Every line is a lang key. These four sentences used to be Java string literals.
        String tooltips = code("src/main/java/com/ember/duality/client/tooltip/ModTooltips.java");
        assertFalse(tooltips.contains("\"Dominance: \""));
        assertFalse(tooltips.contains("\"Eff. Diff: \""));
        assertFalse(tooltips.contains("\"✓ Can equip\""));
        assertFalse(tooltips.contains("\"── Your Alignment ──\""));
    }

    @Test
    public void everyKeyTheRejectionPathEmitsIsDefined() throws IOException {
        // Both halves of the localisation contract: the rejection record's keys and the tooltip's own.
        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        for (String key : new String[]{
                "alignment.duality.reject.stance",
                "alignment.duality.reject.shortfall",
                "alignment.duality.affinity.light",
                "alignment.duality.affinity.dark",
                "alignment.duality.affinity.balanced",
                "alignment.duality.affinity.neutral",
                "alignment.duality.stance.light",
                "alignment.duality.stance.dark",
                "alignment.duality.stance.balance",
                "alignment.duality.stance.contested",
                "tooltip.duality.alignment.header",
                "tooltip.duality.alignment.stance",
                "tooltip.duality.alignment.your_score",
                "tooltip.duality.alignment.missing",
                "tooltip.duality.alignment.can_equip",
                "tooltip.duality.alignment.incompatible"}) {
            assertTrue(lang.contains('"' + key + '"'), key + " must be defined in en_us.json");
        }
    }

    @Test
    public void everyStanceAndAffinityKeyResolves() throws IOException {
        // The keys are built by string concatenation from enum tokens, so a renamed constant would emit a
        // key nobody wrote. Generated here the same way the production code generates them.
        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        for (AlignmentStance stance : AlignmentStance.values()) {
            assertTrue(lang.contains('"' + stance.langKey() + '"'),
                    "no lang entry for stance " + stance);
        }
        for (Affinity affinity : Affinity.values()) {
            assertTrue(lang.contains("\"alignment.duality.affinity." + affinity.token() + '"'),
                    "no lang entry for affinity " + affinity);
        }
    }

    @Test
    public void theShortfallKeyTakesAllFiveArguments() throws IOException {
        // The message names the ledger twice and then three numbers, so it must use positional arguments.
        // A plain %s sequence would silently print them in the wrong order.
        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        int start = lang.indexOf("\"alignment.duality.reject.shortfall\"");
        assertTrue(start >= 0);
        String line = lang.substring(start, lang.indexOf('\n', start));
        for (String arg : new String[]{"%1$s", "%2$s", "%3$s", "%4$s", "%5$s"}) {
            assertTrue(line.contains(arg), "the shortfall message must use " + arg);
        }
    }

    // ===== THE DEAD SYSTEM IS GONE =====

    @Test
    public void theSecondRequirementSystemHasBeenDeleted() {
        assertFalse(Files.exists(Path.of("src/main/java/com/ember/duality/alignment/AlignmentRequirement.java")),
                "AlignmentRequirement encoded a third, contradictory policy and was unreachable");
    }

    @Test
    public void theValidatorNoLongerCarriesItsOwnRules() throws IOException {
        // AlignmentValidator is now only the equip-time notification. Its 13-entry requirements map, its
        // register/check entry points, and its two arrays of hand-written rejection strings are gone.
        String validator = code("src/main/java/com/ember/duality/alignment/AlignmentValidator.java");

        assertFalse(validator.contains("AlignmentRequirement"), "the dead type must not be referenced");
        assertFalse(validator.contains("requirements"), "the parallel requirements map must be gone");
        assertFalse(validator.contains("LIGHT_REJECTS_DARK"));
        assertFalse(validator.contains("DARK_REJECTS_LIGHT"));
        assertFalse(validator.contains("static String check("));
        assertFalse(validator.contains("Random"), "the message randomiser has no remaining purpose");

        // What must remain: the subscriber, the one gate, and the refresh.
        assertTrue(validator.contains("onCurioChange"));
        assertTrue(validator.contains("AlignmentManager.checkEquip"));
        assertTrue(validator.contains("AlignmentManager.refreshImmediate(player)"));
    }

    @Test
    public void noLiveCodeReferencesTheDeletedType() throws IOException {
        // Comments are stripped first, deliberately. A javadoc that explains what was removed and why is
        // the point of removing it — AlignmentValidator carries exactly such a note — whereas a surviving
        // *reference* would be a second system creeping back. Only the latter is asserted against.
        //
        // The needle is assembled rather than written, and this file is skipped, because a test that names
        // the forbidden symbol in order to search for it would otherwise find itself.
        String needle = "Alignment" + "Requirement";
        String self = "EquipRejectionFeedbackTest.java";
        for (String dir : new String[]{"src/main/java", "src/test/java"}) {
            try (var paths = Files.walk(Path.of(dir))) {
                paths.filter(p -> p.toString().endsWith(".java"))
                        .filter(p -> !p.toString().endsWith(self))
                        .forEach(p -> {
                            try {
                                assertFalse(code(p.toString()).contains(needle),
                                        p + " still references the deleted type");
                            } catch (IOException e) {
                                throw new AssertionError(e);
                            }
                        });
            }
        }
    }

    @Test
    public void theEquipTimeMessageKeepsItsFigures() throws IOException {
        // The notification takes a Component, not a String. getString() would have resolved the translation
        // on the server, against whatever language the server happens to have, and dropped the styling.
        String validator = code("src/main/java/com/ember/duality/alignment/AlignmentValidator.java");
        assertTrue(validator.contains("notifyIncompatible(ServerPlayer player, Component message)"));
        assertFalse(validator.contains("message().getString()"));
        assertFalse(validator.contains("Component.literal(message)"));
    }

    // ===== HELPERS =====

    /** Source with comments stripped, so an assertion cannot match an explanation of what was removed. */
    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
