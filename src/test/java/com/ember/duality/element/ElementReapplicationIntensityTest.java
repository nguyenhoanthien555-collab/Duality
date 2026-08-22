package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Re-applying an element has to carry the requested intensity, not just push the clock forward.
 *
 * <p>{@code ElementIntensityScalingTest} documents the chain the Charm ladder's headline dimension
 * travels: the rung adds +0..+4, {@code ApplyElementEffect} adds that to the skill's base, and
 * {@code ElementManager} "stores it under a maxIntensity ceiling of 10". It only did so for the
 * <em>first</em> application. Every one of the nine built-in elements is {@link StackingBehavior#REFRESH},
 * and the {@code REFRESH} arm moved the duration and the source and nothing else — so the second cast
 * onto a target that still carried the aura threw the intensity away. A Masterwork charm re-hitting a
 * burning mob landed a Basic charm's burn, which is precisely the case a player meets most often and can
 * least easily attribute.
 *
 * <p>Two things are pinned here, because the bug had two halves. The rule itself, on the object that owns
 * it and can be constructed without bootstrapping Minecraft. And the fact that {@code ElementManager}'s
 * mutation arms actually invoke it — asserted against the source text, the same way this package's other
 * structural tests do, because {@code applyElement} needs a live {@code LivingEntity} and the Forge event
 * bus and so cannot be called from a unit test at all.
 */
class ElementReapplicationIntensityTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");

    private static final Path ELEMENT_MANAGER = Path.of(
            "src", "main", "java", "com", "ember", "duality", "element", "ElementManager.java");

    private static ElementAffliction burning(int intensity) {
        return new ElementAffliction(FIRE, 100, intensity, 1, AfflictionSource.unknown(), 0L, null);
    }

    // ═══════════════════════════════════════════
    // THE RULE: stronger wins, and nothing weakens a live aura
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("A stronger re-application raises intensity; the Charm rung's bonus survives the recast")
    void strongerReapplicationRaisesIntensity() {
        ElementAffliction affliction = burning(2);

        // A Masterwork charm (+4) recasting a skill whose base intensity is 2.
        assertEquals(6, affliction.escalatedIntensity(6, 10));

        affliction.setIntensity(affliction.escalatedIntensity(6, 10), 10);
        assertEquals(6, affliction.getIntensity());
    }

    @Test
    @DisplayName("A weaker re-application leaves the existing aura alone")
    void weakerReapplicationDoesNotStripTheAura() {
        ElementAffliction affliction = burning(6);

        // An ambient environmental tick, or a Basic charm, arriving second.
        assertEquals(6, affliction.escalatedIntensity(1, 10));
        assertEquals(6, affliction.escalatedIntensity(5, 10));

        affliction.setIntensity(affliction.escalatedIntensity(1, 10), 10);
        assertEquals(6, affliction.getIntensity(),
                "A weak source must not be able to strip an aura a player paid a Charm rung for");
    }

    @Test
    @DisplayName("Escalation is clamped by the element's ceiling and floored at 1")
    void escalationRespectsTheDefinitionLimits() {
        assertEquals(10, burning(2).escalatedIntensity(99, 10), "must not exceed maxIntensity");
        assertEquals(10, burning(10).escalatedIntensity(11, 10), "must not creep past a maxed aura");
        assertEquals(3, burning(3).escalatedIntensity(0, 10), "a zero request must not zero the aura");
        assertEquals(1, burning(1).escalatedIntensity(-5, 10), "intensity never drops below 1");
    }

    @Test
    @DisplayName("Escalation is a query, not a mutation")
    void escalationDoesNotMutate() {
        ElementAffliction affliction = burning(3);

        affliction.escalatedIntensity(9, 10);

        assertEquals(3, affliction.getIntensity(),
                "the pre-application event inspects this value before anything is allowed to change");
    }

    @Test
    @DisplayName("Repeated escalation is monotonic — intensity only ever climbs while the aura lives")
    void repeatedEscalationIsMonotonic() {
        ElementAffliction affliction = burning(1);
        int previous = affliction.getIntensity();

        for (int requested : new int[]{3, 2, 5, 1, 4, 7, 6}) {
            affliction.setIntensity(affliction.escalatedIntensity(requested, 10), 10);
            assertTrue(affliction.getIntensity() >= previous,
                    "intensity fell from " + previous + " to " + affliction.getIntensity()
                            + " on a request of " + requested);
            previous = affliction.getIntensity();
        }

        assertEquals(7, previous, "the strongest source seen should be what remains");
    }

    // ═══════════════════════════════════════════
    // THE WIRING: every arm that keeps an existing affliction must apply the rule
    // ═══════════════════════════════════════════

    private static String elementManagerSource() {
        assertTrue(Files.isRegularFile(ELEMENT_MANAGER),
                "Cannot read " + ELEMENT_MANAGER.toAbsolutePath() + " — tests must run from the project directory");
        try {
            return Files.readString(ELEMENT_MANAGER, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + ELEMENT_MANAGER, e);
        }
    }

    /** The body of a {@code case LABEL -> { ... }} arm, by brace counting from the arrow. */
    private static String switchArm(String source, String label) {
        String marker = "case " + label + " -> {";
        int start = source.indexOf(marker);
        assertTrue(start >= 0, "ElementManager no longer has a 'case " + label + " ->' arm");

        int cursor = start + marker.length();
        int depth = 1;
        while (cursor < source.length() && depth > 0) {
            char c = source.charAt(cursor);
            if (c == '{') depth++;
            else if (c == '}') depth--;
            cursor++;
        }
        assertEquals(0, depth, "Unbalanced braces while reading the " + label + " arm");
        return source.substring(start + marker.length(), cursor - 1);
    }

    @Test
    @DisplayName("The REFRESH arm applies the requested intensity, not only the duration")
    void refreshArmAppliesIntensity() {
        String arm = switchArm(elementManagerSource(), "REFRESH");

        assertTrue(arm.contains("setIntensity"),
                "REFRESH must carry the requested intensity. Without this, every built-in element "
                        + "(all nine are REFRESH) silently discards an Element Charm's intensity bonus "
                        + "on every application after the first. Arm body was:\n" + arm);
        assertTrue(arm.contains("escalatedIntensity"),
                "REFRESH must escalate rather than overwrite, so a weaker source cannot strip the aura");
        assertTrue(arm.contains("refresh("),
                "REFRESH must still move the duration");
    }

    @Test
    @DisplayName("The STACK arm applies intensity too, so its event snapshot stays honest")
    void stackArmAppliesIntensity() {
        String arm = switchArm(elementManagerSource(), "STACK");

        assertTrue(arm.contains("escalatedIntensity"),
                "STACK must resolve intensity the same way REFRESH does, or the proposed snapshot "
                        + "posted to ElementApplying describes a state that never lands. Arm body was:\n" + arm);
        assertTrue(arm.contains("addStacks"), "STACK must still add a stack");
    }

    @Test
    @DisplayName("The INTENSIFY arm still steps by exactly one under the ceiling")
    void intensifyArmStepsByOne() {
        String arm = switchArm(elementManagerSource(), "INTENSIFY");

        assertTrue(arm.contains("getIntensity() + 1"),
                "INTENSIFY's contract is a single step per application. Arm body was:\n" + arm);
        assertTrue(arm.contains("getMaxIntensity()"), "INTENSIFY must clamp to the element's ceiling");
    }

    @Test
    @DisplayName("The snapshot posted to the cancellable event is the state that will actually land")
    void proposedSnapshotMatchesTheMutation() {
        String source = elementManagerSource();

        int proposalSite = source.indexOf("int proposedIntensity");
        assertTrue(proposalSite >= 0,
                "ElementManager must derive the proposed intensity per stacking behavior. A proposal that "
                        + "hands ElementApplying a raw requested intensity shows listeners a state no arm of "
                        + "the mutation switch produces, so a listener cannot gate on it.");

        int eventPost = source.indexOf("new ElementEvents.ElementApplying");
        assertTrue(eventPost > proposalSite,
                "The proposal must be built before the cancellable event is posted");

        String proposal = source.substring(proposalSite, eventPost);
        assertTrue(proposal.contains("escalatedIntensity"),
                "The proposal must use the same escalation rule the REFRESH and STACK arms use");
        assertTrue(proposal.contains("StackingBehavior.INTENSIFY"),
                "The proposal must special-case INTENSIFY, whose arm steps by one rather than escalating");
        assertTrue(proposal.contains("StackingBehavior.STACK"),
                "The proposal must special-case STACK, whose arm also moves the stack count");
    }
}
