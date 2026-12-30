package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stormchain's discharge: how far the arc reaches, how many it takes, and what each link is worth.
 *
 * <p>The fall-off is the whole balance of the weapon and it was untested -- the audit found the constants
 * asserted and the curve they produce never checked, which is the shape of test that passes while the multiply
 * runs the wrong way round. Each link is pinned to its exact value here, with a tolerance, because 12 x 0.8^n
 * is not representable in binary and an equality assertion on it would be a test that fails for arithmetic
 * reasons rather than behavioural ones.
 *
 * <p>Target count and jump range are checked against the discharge's own source. They are enforced by
 * {@code StormchainItem}'s loop and its {@code getEntitiesOfClass} radius, neither of which can be reached
 * without a level, so the assertion is that the loop is still bounded by the constants rather than a
 * restatement of what the constants are.
 */
@DisplayName("Stormchain - chain discharge")
class StormchainChainFalloffTest {

    private static final String STORMCHAIN_SOURCE =
            "com/ember/duality/item/StormchainItem.java";

    // ----------------------------------------------------------------------------------------------------
    // Fall-off
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("each link is worth 80% of the one before it")
    void linkDamageFallsOffByTwentyPercent() {
        assertEquals(12f, LegendaryRules.Stormchain.linkDamage(0), 1.0e-4f,
                "The struck target is link 0 and takes the full base");
        assertEquals(9.6f, LegendaryRules.Stormchain.linkDamage(1), 1.0e-4f);
        assertEquals(7.68f, LegendaryRules.Stormchain.linkDamage(2), 1.0e-4f);
        assertEquals(6.144f, LegendaryRules.Stormchain.linkDamage(3), 1.0e-4f);
        assertEquals(4.9152f, LegendaryRules.Stormchain.linkDamage(4), 1.0e-4f);
        assertEquals(3.93216f, LegendaryRules.Stormchain.linkDamage(5), 1.0e-4f);
    }

    @Test
    @DisplayName("the curve is monotonically decreasing and never reaches zero")
    void curveDecreasesWithoutReachingZero() {
        float previous = Float.MAX_VALUE;
        for (int link = 0; link < LegendaryRules.Stormchain.MAX_TARGETS; link++) {
            float damage = LegendaryRules.Stormchain.linkDamage(link);
            assertTrue(damage < previous,
                    "Link " + link + " is worth at least as much as link " + (link - 1)
                            + ", so the fall-off is not falling off");
            assertTrue(damage > 0f,
                    "Link " + link + " is worth nothing, so the chain is silently free damage for the mobs "
                            + "at the end of it");
            previous = damage;
        }
    }

    @Test
    @DisplayName("a full chain is 44.3, which is the figure the weapon is balanced against")
    void fullChainTotal() {
        float total = 0f;
        for (int link = 0; link < LegendaryRules.Stormchain.MAX_TARGETS; link++) {
            total += LegendaryRules.Stormchain.linkDamage(link);
        }

        assertEquals(44.27136f, total, 1.0e-4f,
                "The full-chain total moved. It is the number that keeps Stormchain below Thunderheart's "
                        + "single-target payoff, which is the line that keeps the two weapons apart");
        assertTrue(total < LegendaryRules.Thunderheart.ENERGIZED_DAMAGE * 2.05f,
                "A full chain now pays more than twice Thunderheart's Energized strike, so the crowd weapon "
                        + "has overtaken the single-target one on its own ground");
    }

    @Test
    @DisplayName("a negative link is worth nothing rather than throwing or amplifying")
    void negativeLinkIsZero() {
        assertEquals(0f, LegendaryRules.Stormchain.linkDamage(-1), 1.0e-6f);
        assertEquals(0f, LegendaryRules.Stormchain.linkDamage(Integer.MIN_VALUE), 1.0e-6f,
                "A negative link index must not run the multiply loop backwards");
    }

    // ----------------------------------------------------------------------------------------------------
    // The bounds the discharge is written against
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the chain takes no more than six targets, and the loop is what enforces it")
    void chainIsBoundedAtSixTargets() throws Exception {
        assertEquals(6, LegendaryRules.Stormchain.MAX_TARGETS);

        String source = javaSource(STORMCHAIN_SOURCE);
        assertTrue(source.contains("MAX_TARGETS"),
                "The discharge no longer mentions its own target ceiling, so nothing bounds the chain");
        assertTrue(source.contains("for (int link = 0; link < MAX_TARGETS; link++)"),
                "The target ceiling is no longer the discharge loop's bound. A constant that is read but "
                        + "never compared is a comment");
    }

    @Test
    @DisplayName("the chain does not jump beyond 6.5 blocks")
    void chainJumpRangeIsBounded() throws Exception {
        assertEquals(6.5, LegendaryRules.Stormchain.CHAIN_JUMP_RANGE, 1.0e-9);

        String source = javaSource(STORMCHAIN_SOURCE);
        assertTrue(source.contains("inflate(jumpRange)") && source.contains("CHAIN_JUMP_RANGE"),
                "The discharge no longer bounds its own search radius by the jump range, so the arc can "
                        + "cross a room");
        assertFalse(source.contains("inflate(32.0)"),
                "The chain's search radius was widened to a room-sized box. The jump range is the reason "
                        + "Stormchain is a crowd weapon rather than an area-of-effect one");
    }

    @Test
    @DisplayName("the fall-off is applied per link by the discharge, not once for the whole chain")
    void dischargeAppliesFalloffPerLink() throws Exception {
        String source = javaSource(STORMCHAIN_SOURCE);

        assertTrue(source.contains("LegendaryRules.Stormchain.linkDamage(link)"),
                "The discharge stopped asking LegendaryRules for its per-link damage, which is where the "
                        + "fall-off curve this suite pins actually lives");
    }

    // ----------------------------------------------------------------------------------------------------
    // Dead code
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("totalDischarge is gone and has not come back")
    void totalDischargeStaysRemoved() throws Exception {
        String rules = javaSource("com/ember/duality/item/LegendaryRules.java");

        assertFalse(rules.contains("totalDischarge"),
                "totalDischarge is back. It computed a whole-chain total that nothing in the mod ever asked "
                        + "for -- the discharge damages each link as it reaches it -- and a second, unused "
                        + "implementation of the fall-off is a second place for the curve to drift");
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
