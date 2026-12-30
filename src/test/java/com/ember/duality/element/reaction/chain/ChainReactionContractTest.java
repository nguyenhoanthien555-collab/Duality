package com.ember.duality.element.reaction.chain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The chain-reaction subsystem, once dead code, is now wired and shipped. This pins three things:
 * the registry/registrar contract (register, look up by parent, freeze, reject duplicates), that every
 * shipped rule points at reactions that actually exist (a typo'd id is a rule that silently never fires),
 * and - source-pinned, because the manager needs a live {@code Level} and cannot be built here - the two
 * fixes that made a follow-up correct: it runs against its own element pair, and a chain terminates once.
 *
 * <p>Registry state is static, so each test clears it before and after to stay independent of suite order.
 */
class ChainReactionContractTest {

    private static final Path MANAGER = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "chain", "ChainReactionManager.java");
    private static final Path REGISTRY = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "chain", "ChainReactionRegistry.java");
    private static final Path REACTIONS_DIR = Path.of("src", "main", "resources", "data", "duality",
            "duality", "reactions");

    private static ResourceLocation duality(String path) {
        return new ResourceLocation("duality", path);
    }

    @BeforeEach
    void reset() {
        ChainReactionRegistry.clearForTesting();
    }

    @AfterEach
    void tearDown() {
        ChainReactionRegistry.clearForTesting();
    }

    // ---- Registry / registrar contract --------------------------------

    @Test
    @DisplayName("the built-in registrar registers the shipped cascades and indexes them by parent")
    void registrarRegistersAndIndexesByParent() {
        BuiltInChainRegistrar.registerAll();

        assertFalse(ChainReactionRegistry.getAll().isEmpty(),
                "the registrar shipped no rules; the subsystem is dead again");

        assertEquals(8, ChainReactionRegistry.getAll().size(),
                "the registrar must ship all 8 working tactical cascades");

        List<ChainReactionRule> firestormFollowUps = ChainReactionRegistry.lookup(duality("firestorm"));
        assertEquals(1, firestormFollowUps.size(),
                "firestorm must index its one shipped follow-up");

        ChainReactionRule rule = firestormFollowUps.get(0);
        assertEquals(duality("firestorm_sparks_ashen_blight"), rule.getId());
        assertEquals(duality("firestorm"), rule.getParentReactionId());
        assertEquals(duality("ashen_blight"), rule.getNextReactionId());
        assertEquals(0.30f, rule.getProbability(), 1e-6, "the shipped cascade must stay sub-1.0 probability");
        assertEquals(10, rule.getDelayTicks(), "the shipped cascade must be delayed, not instantaneous");
        assertFalse(rule.isAllowRepeat(), "a shipped cascade link must not revisit a reaction already in the chain");

        for (ChainReactionRule shipped : ChainReactionRegistry.getAll()) {
            assertTrue(shipped.getProbability() >= 0.20f && shipped.getProbability() <= 0.35f,
                    shipped.getId() + " probability must stay in the low-noise 0.20-0.35 band");
            assertTrue(shipped.getDelayTicks() >= 6 && shipped.getDelayTicks() <= 12,
                    shipped.getId() + " delay must stay in the crisp 6-12 tick band");
            assertFalse(shipped.isAllowRepeat(),
                    shipped.getId() + " must not allow repeating a reaction already in the chain");
            assertFalse(duality("burning").equals(shipped.getNextReactionId())
                            || duality("electro_charged").equals(shipped.getNextReactionId()),
                    shipped.getId() + " must not blindly chain into DoT reactions");
        }
        List<ChainReactionRule> eclipseFollowUps = ChainReactionRegistry.lookup(duality("eclipse"));
        assertEquals(1, eclipseFollowUps.size(),
                "eclipse must be capped to at most 1 utility chain (no double-chain burst spike)");
        assertEquals(duality("void_current"), eclipseFollowUps.get(0).getNextReactionId(),
                "eclipse's single utility follow-up must be void_current, not collapse");
    }

    @Test
    @DisplayName("lookup of an unknown parent is an empty list, never null")
    void lookupOfUnknownParentIsEmpty() {
        BuiltInChainRegistrar.registerAll();
        assertTrue(ChainReactionRegistry.lookup(duality("no_such_reaction")).isEmpty());
        assertTrue(ChainReactionRegistry.lookup(null).isEmpty());
    }

    @Test
    @DisplayName("freeze locks the registry and a duplicate id is rejected before it")
    void freezeLocksAndDuplicatesAreRejected() {
        ChainReactionRule rule = new ChainReactionRule.Builder(
                duality("dup"), duality("firestorm"), duality("burning")).build();
        ChainReactionRegistry.register(rule);

        // Duplicate id, still unfrozen: IllegalArgumentException (this used to throw via an offensively
        // named helper; the name is gone, the exception type is what the contract cares about).
        ChainReactionRule duplicate = new ChainReactionRule.Builder(
                duality("dup"), duality("steam"), duality("melt")).build();
        assertThrows(IllegalArgumentException.class, () -> ChainReactionRegistry.register(duplicate));

        ChainReactionRegistry.freeze();
        assertTrue(ChainReactionRegistry.isFrozen());

        ChainReactionRule afterFreeze = new ChainReactionRule.Builder(
                duality("late"), duality("magma"), duality("burning")).build();
        assertThrows(IllegalStateException.class, () -> ChainReactionRegistry.register(afterFreeze));
    }

    // ---- Data contract: rules must point at real reactions ------------

    @Test
    @DisplayName("every shipped chain rule references reactions that actually exist")
    void shippedRulesReferenceRealReactions() {
        BuiltInChainRegistrar.registerAll();

        for (ChainReactionRule rule : ChainReactionRegistry.getAll()) {
            assertReactionExists(rule.getParentReactionId(), rule.getId() + " parent");
            assertReactionExists(rule.getNextReactionId(), rule.getId() + " next");
        }
    }

    private static void assertReactionExists(ResourceLocation reactionId, String role) {
        Path json = REACTIONS_DIR.resolve(reactionId.getPath() + ".json");
        assertTrue(Files.isRegularFile(json),
                role + " points at " + reactionId + ", but " + json + " does not exist; a chain rule "
                        + "whose reaction id is a typo is a rule that silently never fires");
    }

    // ---- Source-pinned: the two fixes that made a follow-up correct ---

    @Test
    @DisplayName("a follow-up executes against its own element pair, not the parent's context")
    void followUpRunsAgainstItsOwnContext() throws IOException {
        String body = stripped(MANAGER);
        assertTrue(body.contains("buildFollowUpContext("),
                "the follow-up context builder is gone; a chain step ran the parent's element pair through "
                        + "the follow-up's executor, reading the wrong intensity/source and consuming the wrong auras");
        assertTrue(body.contains("executor.execute(followUpContext)"),
                "executeFollowUp must run the follow-up executor against followUpContext, not the parent context");
        assertFalse(body.contains("executor.execute(context)"),
                "executeFollowUp still runs the follow-up against the parent context - the original bug");
    }

    @Test
    @DisplayName("a chain terminates exactly once, centrally, and only when nothing is still queued")
    void chainTerminatesOnceCentrally() throws IOException {
        String body = stripped(MANAGER);
        assertTrue(body.contains("if (state.terminated)"),
                "terminateChain must be idempotent; without the guard, several unwinding branches each "
                        + "post a duplicate ChainReactionFinishedEvent for one chain");
        assertTrue(body.contains("private static void maybeTerminate(") && body.contains("hasPendingDelayed("),
                "termination must be centralized in maybeTerminate, gated on no delayed link still pending, "
                        + "or a chain with deferred links finishes early or leaks its state");
        // The per-branch/leaf terminate calls that leaked state on refused branches are gone: the only
        // terminate call left in processChainStep's expansion is none - it just returns.
        assertFalse(body.contains("\"Natural chain completion\""),
                "processChainStep still terminates per-leaf; a refused or filtered branch then leaks its "
                        + "ChainState until the entity dies");
    }

    @Test
    @DisplayName("the offensive registry helper is gone")
    void offensiveHelperIsGone() throws IOException {
        assertFalse(stripped(REGISTRY).contains("Caucasian"),
                "the duplicate-registration path must throw IllegalArgumentException directly, with no "
                        + "offensively named helper");
    }

    /** File text with block and line comments stripped, so prose cannot satisfy a source check. */
    private static String stripped(Path path) throws IOException {
        assertTrue(Files.isRegularFile(path), path + " is missing");
        return Files.readString(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }
}
