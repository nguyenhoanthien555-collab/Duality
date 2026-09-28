package com.ember.duality.element.reaction;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.element.reaction.executor.ReactionSwirl;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the swirl primitive can be trusted to spread an aura without becoming the next abuse
 * route, as opposed to whether it compiles.
 *
 * <p><b>Why source-pinned.</b> A swirl needs a {@code LivingEntity} in a {@code Level} to run, and
 * neither can be constructed in this source set. What can be pinned headless is every property
 * that made {@link ReactionSplash} safe to add area to: the shared query (no private scan), the
 * shared cap (no private truncation), the immunity gate, the spectator skip, and the attribution
 * of the spread aura to the swirl's own reaction rather than to whoever applied the original
 * element. Those live in the source text, so the source text is what this suite reads — the same
 * discipline {@code ReactionAbuseResistanceTest} uses on the splash helper.
 *
 * <p><b>Boundaries.</b> The gather helper's own behaviour (nearest-first, origin exclusion, cap
 * truncation) is owned by {@code ReactionAbuseResistanceTest}'s splash assertions and is not
 * restated here. This suite owns only what is new: the spread.
 */
class ReactionSwirlTest {

    private static final Path SWIRL_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "executor", "ReactionSwirl.java");

    private static final ResourceLocation REACTION = new ResourceLocation("duality", "rime_gale");

    @Test
    @DisplayName("A null origin swirls nobody, and does so without throwing")
    void nullOriginIsRejected() {
        assertEquals(0, ReactionSwirl.swirl(null, ElementIds.ICE, REACTION, 5.0, 3, 100, 1, null),
                "The guard must return before any world access; a swirl fired from a null victim is "
                        + "the headless shape of every reaction context whose entity is null.");
    }

    @Test
    @DisplayName("Gathering is delegated to the shared helper, with the author threaded through")
    void gatheringHasOneImplementation() throws IOException {
        String body = codeOnly(source());

        assertTrue(body.contains("ReactionSplash.gather(origin, radius, maxTargets, author)"),
                "The swirl must hand its radius, cap and author to ReactionSplash.gather unchanged. A "
                        + "private copy of that query is a private target cap and a place the next audit "
                        + "misses - and dropping the author is how a spread starts hitting the player "
                        + "who triggered it.");
        assertFalse(body.contains("getEntitiesOfClass"),
                "ReactionSwirl scans for entities itself. Exactly one entity scan may exist in the "
                        + "reaction tree, and it is ReactionSplash's.");
        assertFalse(body.contains("subList"),
                "The swirl truncates its own target list. The cap belongs to the shared gather or it "
                        + "belongs to nobody.");
    }

    @Test
    @DisplayName("An element-immune body is skipped before the aura lands")
    void immunityIsConsulted() throws IOException {
        String body = codeOnly(source());

        assertTrue(body.contains("ReactionRules.canConsume(victim, elementId)"),
                "The swirl must gate each victim through ReactionRules.canConsume. Without it, an "
                        + "entity immune to the swirling element is handed an aura that every "
                        + "subsequent reaction on it will be vetoed against - noise for the trace, "
                        + "and a free aura refresh on a body the element cannot touch.");
        assertFalse(body.contains(".hurt("),
                "The swirl damages a victim. Spreading damage is ReactionSplash's job; a swirl that "
                        + "both spreads the aura and hurts for it is two reactions wearing one name.");
    }

    @Test
    @DisplayName("The spread aura is attributed to the swirl's reaction, not the original applier")
    void spreadAurasCarryTheSwirlsName() throws IOException {
        String body = codeOnly(source());

        assertTrue(body.contains("AfflictionSource.reaction(reactionId)"),
                "The spread aura's source must be AfflictionSource.reaction with the swirl's own "
                        + "reaction id. Passing the triggering context's source through would credit "
                        + "a weapon or skill with auras it never applied, which is exactly what the "
                        + "attribution record exists to prevent.");
        assertFalse(body.contains("context.source()"),
                "The swirl forwards the triggering source to its victims. The spread is the swirl's "
                        + "act, not the original applier's.");
    }

    @Test
    @DisplayName("A spectator in the radius is never a spread target")
    void spectatorsAreSkipped() throws IOException {
        assertTrue(codeOnly(source()).contains("victim.isSpectator()"),
                "ReactionSplash.gather excludes the dead and the allied but not spectators, and a "
                        + "player watching a fight through the swirl radius must not come out of it "
                        + "carrying an Ice aura.");
    }

    @Test
    @DisplayName("The re-entrancy reasoning is written down where the next editor will read it")
    void theReentrancyArgumentLivesInTheJavadoc() throws IOException {
        String body = source();

        assertTrue(body.contains("PROCESSING_ENTITIES"),
                "The swirl's javadoc must say why it needs no new re-entrancy guard of its own. "
                        + "Without that paragraph, the next reader adds one per reaction 'just to be "
                        + "safe', and the guard set drifts from the manager's.");
        assertTrue(body.contains("two-aura limit"),
                "The javadoc must name the two-aura limit as one of the bounds on swirl chains; it "
                        + "is the bound a reader is least likely to think of and the one that keeps a "
                        + "swirl from re-arming a pair forever.");
    }

    private static String source() throws IOException {
        assertTrue(Files.exists(SWIRL_SRC), "Missing source file " + SWIRL_SRC);
        return Files.readString(SWIRL_SRC, StandardCharsets.UTF_8);
    }

    /** Comments stripped, for the checks that mean "this file does not do X". */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }
}
