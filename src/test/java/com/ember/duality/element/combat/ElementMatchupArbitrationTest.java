package com.ember.duality.element.combat;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.combat.ElementMatchupCalculator.Alignment;
import com.ember.duality.element.monster.ElementalMonsterApi;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exactly one matchup per damage event.
 *
 * <p>A skill hit passes two matchup tables on the same class. {@code DamageEffect} multiplies by the
 * element-pair table and then calls {@code hurt}, which fires the {@code LivingHurtEvent} that
 * {@link ElementCombatMatchupHandler} answers by calling
 * {@link ElementMatchupCalculator#calculateMatchupMultiplier}, the alignment table. Compounded, a Light
 * skill against a Darkness monster took 2.0 twice for 4.0, and a Darkness skill against a Darkness monster
 * had its 0.5 cancelled back to 1.0 by an attacker of Light dominance. The per-event marker makes the two
 * mutually exclusive.
 *
 * <p><b>What these tests are.</b> {@link #effectiveMultiplier} composes the two production stages out of the
 * production primitives — the same table lookups and the same marker calls the two call sites make, in the
 * same order. It is a model of the chain, not the chain itself: executing the real chain needs a live
 * {@code LivingEntity}, a server level and the Forge event bus, none of which exist in a plain JVM. The
 * arithmetic of the arbitration is proven here; that the two call sites are wired to it is asserted at
 * source level below and stated as a coverage gap.
 */
class ElementMatchupArbitrationTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");

    private static final UUID VICTIM = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID OTHER_VICTIM = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    private static final List<ResourceLocation> ALL_NINE = List.copyOf(ElementIds.getBuiltInElements());
    private static final List<Alignment> ALL_ALIGNMENTS = List.of(Alignment.LIGHT, Alignment.DARK, Alignment.NEUTRAL);

    /** A marker left behind by one test would silently exempt the next one. */
    @BeforeEach
    @AfterEach
    void clearMarker() {
        ElementMatchupCalculator.consumePairMatchupApplied(VICTIM);
        ElementMatchupCalculator.consumePairMatchupApplied(OTHER_VICTIM);
    }

    /**
     * The multiplier one damage event ends up with, modelling both production stages in order.
     *
     * @param attackElement    the skill's element, which is what {@code DamageEffect} reads
     * @param defenderElement  the defender's declared element, or null when it has none
     * @param attackerAlignment the alignment the alignment engine resolves for the attacker
     * @param defenderAlignment the alignment the alignment engine resolves for the defender
     */
    private static float effectiveMultiplier(@Nullable ResourceLocation attackElement,
                                             @Nullable ResourceLocation defenderElement,
                                             Alignment attackerAlignment,
                                             Alignment defenderAlignment) {
        // Stage 1 — DamageEffect: scale by the element-pair table, arming the marker when it applied.
        float pair = ElementMatchupCalculator.getElementPairMultiplier(attackElement, defenderElement);
        if (pair != 1.0f) {
            ElementMatchupCalculator.markPairMatchupApplied(VICTIM);
        }

        // Stage 2 — the LivingHurtEvent handler: the alignment table, unless this hit already had a matchup.
        float alignment = ElementMatchupCalculator.consumePairMatchupApplied(VICTIM)
                ? 1.0f
                : ElementMatchupCalculator.getMatchupMultiplier(attackerAlignment, defenderAlignment);

        return pair * alignment;
    }

    /**
     * The same, for a defender whose alignment the engine derives from its declared element.
     *
     * <p>That derivation is what {@code getEntityAlignment} does for a monster: it reads the persistent
     * {@code duality:element} tag first and maps it through {@code getElementAlignment}.
     */
    private static float effectiveMultiplier(@Nullable ResourceLocation attackElement,
                                             @Nullable ResourceLocation defenderElement,
                                             Alignment attackerAlignment) {
        return effectiveMultiplier(attackElement, defenderElement, attackerAlignment,
                ElementMatchupCalculator.getElementAlignment(defenderElement));
    }

    private static String source(String... parts) {
        Path path = MAIN;
        for (String part : parts) path = path.resolve(part);
        assertTrue(Files.isRegularFile(path),
                "Cannot read " + path.toAbsolutePath() + " — tests must run from the project directory");
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    // ===== THE TABLE, AS ONE EVENT ACTUALLY RESOLVES IT =====

    @Test
    @DisplayName("Same element halves the damage once, whatever the attacker's alignment")
    void sameElementHalvesOnce() {
        for (ResourceLocation elementId : ALL_NINE) {
            for (Alignment attacker : ALL_ALIGNMENTS) {
                assertEquals(0.5f, effectiveMultiplier(elementId, elementId, attacker),
                        elementId + " against itself, attacker " + attacker);
            }
        }
    }

    @Test
    @DisplayName("A Darkness skill on a Darkness defender still halves even from a Light attacker")
    void sameElementIsNotCancelledByAlignment() {
        // Before arbitration this was the quieter half of the bug: darkness is DARK, a Light-dominant
        // attacker scored 2.0 from the alignment table, and 0.5 x 2.0 erased the same-element rule.
        assertEquals(Alignment.DARK, ElementMatchupCalculator.getElementAlignment(ElementIds.DARKNESS));
        assertEquals(2.0f, ElementMatchupCalculator.getMatchupMultiplier(Alignment.LIGHT, Alignment.DARK));
        assertEquals(0.5f, effectiveMultiplier(ElementIds.DARKNESS, ElementIds.DARKNESS, Alignment.LIGHT));
    }

    @Test
    @DisplayName("Fire against Ice doubles once, both directions, from any attacker alignment")
    void fireIceDoublesOnce() {
        for (Alignment attacker : ALL_ALIGNMENTS) {
            assertEquals(2.0f, effectiveMultiplier(ElementIds.FIRE, ElementIds.ICE, attacker),
                    "Fire on Ice, attacker " + attacker);
            assertEquals(2.0f, effectiveMultiplier(ElementIds.ICE, ElementIds.FIRE, attacker),
                    "Ice on Fire, attacker " + attacker);
        }
    }

    @Test
    @DisplayName("Light against Darkness doubles once, both directions, from any attacker alignment")
    void lightDarknessDoublesOnce() {
        for (Alignment attacker : ALL_ALIGNMENTS) {
            assertEquals(2.0f, effectiveMultiplier(ElementIds.LIGHT, ElementIds.DARKNESS, attacker),
                    "Light on Darkness, attacker " + attacker);
            assertEquals(2.0f, effectiveMultiplier(ElementIds.DARKNESS, ElementIds.LIGHT, attacker),
                    "Darkness on Light, attacker " + attacker);
        }
    }

    @Test
    @DisplayName("The 4.0 case is gone: a Light skill on a Darkness monster from a Light attacker is 2.0")
    void theReportedQuadrupleIsGone() {
        // The exact chain from the audit: radiant_beam (light) cast by a player of Light dominance at a
        // monster whose declared element is darkness.
        assertEquals(2.0f, ElementMatchupCalculator.getElementPairMultiplier(
                ElementIds.LIGHT, ElementIds.DARKNESS), "Element-pair stage still doubles");
        assertEquals(2.0f, ElementMatchupCalculator.getMatchupMultiplier(
                Alignment.LIGHT, ElementMatchupCalculator.getElementAlignment(ElementIds.DARKNESS)),
                "Alignment stage would still double on its own");

        float effective = effectiveMultiplier(ElementIds.LIGHT, ElementIds.DARKNESS, Alignment.LIGHT);
        assertEquals(2.0f, effective, "One event, one matchup");
        assertNotEquals(4.0f, effective);
    }

    @Test
    @DisplayName("No element pairing and no attacker alignment can produce a compounded multiplier")
    void noPairingCompounds() {
        for (ResourceLocation attackElement : ALL_NINE) {
            for (ResourceLocation defenderElement : ALL_NINE) {
                float pair = ElementMatchupCalculator.getElementPairMultiplier(attackElement, defenderElement);
                for (Alignment attacker : ALL_ALIGNMENTS) {
                    float effective = effectiveMultiplier(attackElement, defenderElement, attacker);
                    String where = attackElement + " on " + defenderElement + ", attacker " + attacker;

                    assertTrue(effective == 0.5f || effective == 1.0f || effective == 2.0f,
                            "Multiplier outside the specified table for " + where + ": " + effective);
                    assertNotEquals(4.0f, effective, where);
                    assertNotEquals(0.25f, effective, where);

                    if (pair != 1.0f) {
                        assertEquals(pair, effective,
                                "The element-pair table must be the only one that spoke for " + where);
                    }
                }
            }
        }
    }

    // ===== EXISTING BEHAVIOUR OUTSIDE THE FEATURE =====

    @Test
    @DisplayName("A defender with no declared element is scored by the alignment table exactly as before")
    void nonMonsterCombatUnchanged() {
        // No declared element means the element-pair table returns 1.0 and never arms the marker, so every
        // ordinary entity — every player, every non-elemental mob — keeps the multiplier it had.
        for (Alignment attacker : ALL_ALIGNMENTS) {
            for (Alignment defender : ALL_ALIGNMENTS) {
                float expected = ElementMatchupCalculator.getMatchupMultiplier(attacker, defender);
                for (ResourceLocation attackElement : ALL_NINE) {
                    assertEquals(expected, effectiveMultiplier(attackElement, null, attacker, defender),
                            attackElement + " on an elementless " + defender + " defender, attacker " + attacker);
                }
                assertEquals(expected, effectiveMultiplier(null, null, attacker, defender),
                        "Non-elemental damage, " + attacker + " on " + defender);
            }
        }
    }

    @Test
    @DisplayName("Light against Dark is still 2.0 for an ordinary victim")
    void alignmentMatchupStillAppliesWhereItAlwaysDid() {
        assertEquals(2.0f, effectiveMultiplier(null, null, Alignment.LIGHT, Alignment.DARK));
        assertEquals(2.0f, effectiveMultiplier(null, null, Alignment.DARK, Alignment.LIGHT));
        assertEquals(1.0f, effectiveMultiplier(null, null, Alignment.LIGHT, Alignment.LIGHT));
        assertEquals(1.0f, effectiveMultiplier(null, null, Alignment.NEUTRAL, Alignment.DARK));
    }

    @Test
    @DisplayName("An unopposed pairing between two monsters still falls through to the alignment table")
    void unopposedMonsterPairingKeepsAlignmentBehaviour() {
        // Fire on Water is neutral in the element-pair table, so nothing is suppressed and the pre-existing
        // DARK-attacks-LIGHT rule still applies. Suppressing here would have been a silent rebalance.
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(ElementIds.FIRE, ElementIds.WATER));
        assertEquals(Alignment.DARK, ElementMatchupCalculator.getElementAlignment(ElementIds.FIRE));
        assertEquals(Alignment.LIGHT, ElementMatchupCalculator.getElementAlignment(ElementIds.WATER));
        assertEquals(2.0f, effectiveMultiplier(ElementIds.FIRE, ElementIds.WATER, Alignment.DARK));
    }

    // ===== DIRECTIONALITY =====

    @Test
    @DisplayName("Monster against monster uses the same attacker-and-defender model")
    void monsterAgainstMonster() {
        // A monster's spell element is its own element — ElementalMonsterSpellcaster.matchesElement refuses
        // any other — so the attack element on this path is the attacking monster's identity.
        assertEquals(2.0f, effectiveMultiplier(ElementIds.FIRE, ElementIds.ICE, Alignment.DARK));
        assertEquals(2.0f, effectiveMultiplier(ElementIds.ICE, ElementIds.FIRE, Alignment.DARK));
        assertEquals(0.5f, effectiveMultiplier(ElementIds.FIRE, ElementIds.FIRE, Alignment.DARK));
        assertEquals(0.5f, effectiveMultiplier(ElementIds.LIGHT, ElementIds.LIGHT, Alignment.LIGHT));
    }

    @Test
    @DisplayName("Monster against player has no element-pair matchup, because a player has no declared element")
    void monsterAgainstPlayer() {
        // There is no canonical player element in the mod: ElementalMonsterApi.getElement is the only
        // entity-to-element resolver, it reads the Elemental Monster capability, and that capability is
        // attached to Mob only. A player therefore resolves to null and the alignment table governs the hit
        // exactly as it did before this feature existed.
        assertNull(ElementalMonsterApi.getElement(null));
        for (ResourceLocation monsterElement : ALL_NINE) {
            for (Alignment playerAlignment : ALL_ALIGNMENTS) {
                Alignment monsterAlignment = ElementMatchupCalculator.getElementAlignment(monsterElement);
                assertEquals(
                        ElementMatchupCalculator.getMatchupMultiplier(monsterAlignment, playerAlignment),
                        effectiveMultiplier(monsterElement, null, monsterAlignment, playerAlignment),
                        monsterElement + " monster against a " + playerAlignment + " player");
            }
        }
    }

    @Test
    @DisplayName("The capability that carries a declared element is attached to Mob only")
    void declaredElementIsMobOnly() {
        // Asserted at source level on purpose: the claim is that a Player can never carry a declared
        // element, and no plain-JVM runtime test can produce a Player to demonstrate it.
        String events = source("element", "monster", "ElementalMonsterEvents.java");
        int attachAt = events.indexOf("onAttachCapabilities");
        assertTrue(attachAt > 0, "onAttachCapabilities not found");
        String attachBody = events.substring(attachAt, Math.min(events.length(), attachAt + 400));
        assertTrue(attachBody.contains("instanceof Mob mob"),
                "Attachment must be gated on Mob, or a player could carry a declared element");
    }

    // ===== THE MARKER ITSELF =====

    @Test
    @DisplayName("The marker is consumed once and does not carry into the next event")
    void markerIsSingleUse() {
        ElementMatchupCalculator.markPairMatchupApplied(VICTIM);
        assertTrue(ElementMatchupCalculator.consumePairMatchupApplied(VICTIM));
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(VICTIM),
                "A second hit must not inherit the first hit's exemption");
    }

    @Test
    @DisplayName("A marker for one victim does not exempt another, and is left intact for its owner")
    void markerIsPerVictim() {
        ElementMatchupCalculator.markPairMatchupApplied(VICTIM);
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(OTHER_VICTIM),
                "A nested hit on another entity must not be exempted");
        assertTrue(ElementMatchupCalculator.consumePairMatchupApplied(VICTIM),
                "...and must not have stolen the exemption from the event that armed it");
    }

    @Test
    @DisplayName("An unmarked event is never exempt")
    void unmarkedEventIsNotExempt() {
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(VICTIM));
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(null));
    }

    @Test
    @DisplayName("Marking null is a no-op rather than a wildcard exemption")
    void markingNullIsInert() {
        ElementMatchupCalculator.markPairMatchupApplied(null);
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(VICTIM));
        assertFalse(ElementMatchupCalculator.consumePairMatchupApplied(null));
    }

    @Test
    @DisplayName("A suppressed event does not leak into a following ordinary one")
    void suppressionDoesNotLeak() {
        assertEquals(2.0f, effectiveMultiplier(ElementIds.FIRE, ElementIds.ICE, Alignment.LIGHT));
        // The next hit has no element-pair matchup, so the alignment table must be back in charge.
        assertEquals(2.0f, effectiveMultiplier(ElementIds.WATER, null, Alignment.LIGHT, Alignment.DARK));
    }

    // ===== THE CALL SITES =====

    @Test
    @DisplayName("DamageEffect arms the marker only when the element-pair table applied, and always clears it")
    void damageEffectIsWiredToTheMarker() {
        String damageEffect = source("element", "skill", "effect", "DamageEffect.java");
        assertTrue(damageEffect.contains("if (matchupMult != 1.0f) {"),
                "Arming must be conditional, or ordinary combat would lose its alignment matchup");
        assertTrue(damageEffect.contains("markPairMatchupApplied(target.getUUID())"));
        assertTrue(damageEffect.contains("} finally {"),
                "A hit the handler never sees must still clear the marker");
        assertTrue(damageEffect.contains("consumePairMatchupApplied(target.getUUID())"));
    }

    @Test
    @DisplayName("The alignment handler is unchanged and still reads the single authority")
    void handlerStillDelegatesToTheAuthority() {
        String handler = source("element", "combat", "ElementCombatMatchupHandler.java");
        assertTrue(handler.contains("ElementMatchupCalculator.calculateMatchupMultiplier(attacker, victim)"),
                "The handler must keep delegating rather than growing its own table");
        assertFalse(handler.contains("getElementPairMultiplier"),
                "The element-pair table must not be applied a second time here");
    }

    @Test
    @DisplayName("Only one matchup authority exists")
    void singleMatchupAuthority() {
        // The tables and the arbitration live on ElementMatchupCalculator; no parallel calculator was added.
        Path combat = MAIN.resolve("element").resolve("combat");
        for (String forbidden : List.of("MonsterMatchupCalculator.java", "MonsterDamageMatchup.java",
                "MonsterReactionMatchup.java")) {
            assertFalse(Files.exists(combat.resolve(forbidden)), forbidden + " must not exist");
        }
        String calculator = source("element", "combat", "ElementMatchupCalculator.java");
        assertEquals(1, calculator.split("OPPOSED_ELEMENTS = ", -1).length - 1,
                "The opposed-pair table must be declared exactly once");
    }
}
