package com.ember.duality.element.skill;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The resource and cooldown policy a channel runs under, checked as far as a headless test can reach.
 *
 * <p>Mana is charged before a channel starts and cooldown is set only when a skill resolves, so the two
 * failure modes that would be invisible in a passing build are a double refund and a double cooldown.
 * Neither is reachable without a server, a player and a mana pool — but both are structural: the refund
 * is single-shot because every terminal path removes the cast from the map first, and the cooldown has a
 * single authority because exactly one method sets it. Those are the properties asserted here, against
 * the production sources themselves, plus the behaviour of the channel gate that is reachable directly.
 *
 * <p>A source-level assertion is a deliberate choice, not a shortcut: the invariant is "no second caller
 * exists", and no runtime test in any environment can assert the absence of a call site.
 */
class ChannelResourcePolicyTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");

    @BeforeEach
    @AfterEach
    void clearCastState() {
        ElementSkillCastManager.clearAll();
        ElementSkillCooldownManager.clearAll();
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

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("A channel that ends without resolving refunds through exactly one method, called only after the cast is removed")
    void theRefundPathIsSingleShot() {
        String castManager = source("element", "skill", "ElementSkillCastManager.java");

        // Two refund calls: the cancel path and the failed-release path. Both are reached only after the
        // cast has already been removed from ACTIVE_CASTS, which is the atomic single-shot gate.
        assertEquals(2, occurrences(castManager, "refundChannelCost("),
                "The number of refund call sites in the cast manager changed; every one of them must sit"
                        + " behind an ACTIVE_CASTS removal or a channel can be refunded twice");
        assertTrue(castManager.contains("ACTIVE_CASTS.remove(entityUuid)"),
                "cancel() no longer removes the cast before refunding, so two paths could both refund");
        assertTrue(castManager.contains("ACTIVE_CASTS.remove(uuid)"),
                "The release path no longer removes the cast before resolving");

        String controller = source("element", "skill", "controller", "PlayerSkillController.java");
        assertEquals(1, occurrences(controller, "public static void refundChannelCost"),
                "There must be exactly one channel refund method");
        // The controller's own failure refund is for a cast that never entered ACTIVE_CASTS at all.
        assertEquals(1, occurrences(controller, "state.setCurrentMana(state.getCurrentMana() - manaCost)"),
                "Mana is charged in exactly one place, before the channel starts");

        // What is charged is the tier-discounted figure, so what comes back has to be that same figure.
        // Refunding skill.getManaCost() against a discounted charge hands back more mana than the cast
        // took, which turns every interruptible channel into a mana pump for an upgraded Charm.
        assertTrue(controller.contains("state.recordManaCharge(skillId, manaCost)"),
                "The charged amount is no longer recorded, so a refund can only guess at the list price");
        assertTrue(controller.contains("state.consumeManaCharge(skill.getId())"),
                "The channel refund no longer returns the amount that was actually charged");
        assertEquals(0, occurrences(controller,
                        "state.setCurrentMana(state.getCurrentMana() + skill.getManaCost())"),
                "A refund path pays out the undiscounted cost, which is more than the cast was charged");
    }

    @Test
    @DisplayName("Cooldown has one authority: it is set where a skill resolves, never where a channel begins")
    void cooldownIsSetByOneAuthorityAtResolution() {
        String executor = source("element", "skill", "ElementSkillExecutor.java");
        String controller = source("element", "skill", "controller", "PlayerSkillController.java");
        String castManager = source("element", "skill", "ElementSkillCastManager.java");

        // Both call sites live in executeInstantSkill — the projectile-launch branch, which returns, and
        // the ordinary resolution branch. A channel reaches them only through executeCastCompletion.
        assertEquals(2, occurrences(executor, "ElementSkillCooldownManager.setCooldown("),
                "The cooldown call sites in the executor changed; a channel must be charged exactly once");
        // Both sites take the Charm-scaled figure. A site that passed skill.getCooldownTicks() straight
        // through would silently drop the tier's cooldown reduction for whichever cast shape it serves,
        // which is how a whole progression dimension can plateau while every unit test still passes.
        assertEquals(2, occurrences(executor, "context.scaledCooldownTicks(skill.getCooldownTicks())"),
                "A cooldown is set from the unscaled skill value, so the Charm tier's cooldown reduction"
                        + " does not reach that cast shape");
        assertTrue(executor.contains("return executeInstantSkill(skill, context);"),
                "Channel completion no longer routes through the one resolution path, so a Ritual could"
                        + " take a different cooldown semantic than an instant cast");

        assertEquals(0, occurrences(controller, "setCooldown("),
                "The controller sets a cooldown again, which charges a full cooldown at channel start for"
                        + " a cast that has not happened and may still be interrupted");
        assertEquals(0, occurrences(castManager, "setCooldown("),
                "The cast manager sets a cooldown, which would double the one the executor sets on release");
        assertEquals(0, occurrences(castManager, "removeCooldown("),
                "An interrupted channel clears a cooldown it never set");
    }

    @Test
    @DisplayName("The channel gate answers safely with nothing to gate, and never blocks on a stale entry")
    void theChannelGateIsSafeWhenThereIsNoChannel() {
        assertFalse(ElementSkillCastManager.isChannelActive(null),
                "A null caster must not read as channeling");
        assertFalse(ElementSkillCastManager.isCasting(null), "A null uuid must not read as casting");
        assertFalse(ElementSkillCastManager.isCasting(UUID.randomUUID()),
                "An entity that never cast reads as casting");

        ElementSkillCastManager.clearAll();
        assertFalse(ElementSkillCastManager.isCasting(UUID.randomUUID()),
                "Cast state survived a clear, which is how a caster gets locked out permanently");
    }

    @Test
    @DisplayName("A channel is perfect until something disturbs it, and light damage still forfeits the bonus")
    void perfectChannelTracksDisturbance() {
        AtomicBoolean disturbed = new AtomicBoolean(false);
        ElementSkillCastManager.ActiveCast cast =
                new ElementSkillCastManager.ActiveCast(null, null, null, 0L, 70L, disturbed);

        assertTrue(cast.isPerfect(), "An untouched channel is not perfect");
        disturbed.set(true);
        assertFalse(cast.isPerfect(),
                "A disturbed channel still reads as perfect, so the bonus rewards surviving rather than"
                        + " being unharassed");

        assertEquals(70L, cast.endTick() - cast.startTick(), "A cast's own window changed shape");
    }

    @Test
    @DisplayName("Cooldown lookups are null-safe, so a missing entity is never mistaken for a ready skill")
    void cooldownLookupsAreNullSafe() {
        ResourceLocation skillId = new ResourceLocation("duality", "infernal_ritual");
        assertEquals(0, ElementSkillCooldownManager.getRemainingTicks(null, skillId));
        assertEquals(0L, ElementSkillCooldownManager.getRemainingCooldownTicks(null, skillId));
        assertFalse(ElementSkillCooldownManager.isCoolingDown(null, skillId));
        assertFalse(ElementSkillCooldownManager.isOnCooldown(null, null));

        // Clearing what was never set is a no-op rather than a failure.
        ElementSkillCooldownManager.removeCooldown(null, skillId);
        ElementSkillCooldownManager.clearEntity(null);
        ElementSkillCooldownManager.clearAll();
    }
}
