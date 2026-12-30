package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.FrostSporeReaction;
import com.ember.duality.element.reaction.executor.GalvanicGrowthReaction;
import com.ember.duality.element.reaction.executor.PrismReaction;
import com.ember.duality.element.reaction.executor.SuperconductorReaction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The matrix-closing quartet's contracts: Prism (Ice + Light), Superconductor (Ice + Lightning),
 * Frost Spore (Ice + Nature) and Galvanic Growth (Lightning + Nature) take the reaction matrix to
 * all 36 unordered pairs.
 *
 * <p>{@code AllReactionsMatrixTest} owns the pair coverage; {@code ReactionDamageBalanceTest} owns
 * the figures and the frozen-double pin; the two hazard lifecycle suites own the entities' own
 * contracts. This suite owns the mechanisms: that Prism's refraction is a one-shot window spent by
 * the hit it amps (not a passive stacking multiplier), and that the two entity-bound reactions
 * delegate to their entities honestly - one spawn, no leftover interim verb in the executor,
 * TODO-free.
 */
class MatrixClosingQuartetTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path EXECUTOR_DIR = MAIN.resolve(Path.of("element", "reaction", "executor"));
    private static final Path STATE_MANAGER_SRC =
            MAIN.resolve(Path.of("element", "reaction", "ReactionStateManager.java"));
    private static final Path DAMAGE_EFFECT_SRC =
            MAIN.resolve(Path.of("element", "skill", "effect", "DamageEffect.java"));

    // ------------------------------------------------------------------
    // Shape: all four consume both auras and declare their pairs
    // ------------------------------------------------------------------

    @Test
    @DisplayName("All four consume both auras, declare their pairs, and deal only the pinned figures")
    void theQuartetConsumesBothAurasAndDeclaresItsPairs() throws IOException {
        for (String id : new String[]{"prism", "frost_spore", "superconductor", "galvanic_growth"}) {
            ReactionExecutor executor = executor(id);
            ResourceLocation primary = primaryOf(id);
            ResourceLocation secondary = secondaryOf(id);

            ReactionResult result = executor.execute(context(primary, secondary));
            assertTrue(result.triggered(), id + " must trigger");
            assertTrue(result.consumePrimary(), id + ": the primary aura must be consumed");
            assertTrue(result.consumeSecondary(), id + ": the secondary aura must be consumed");
            assertFalse(result.cancelIncoming(), id + " must not cancel the incoming application");

            float expected = switch (id) {
                case "superconductor" -> 1.5f;
                case "galvanic_growth" -> 1.0f;
                default -> 0.0f;
            };
            assertEquals(expected, damageOf(result), 0.001f,
                    id + " direct damage must stay at its pinned figure");

            String body = json(id);
            assertTrue(flag(body, "removePrimary"), id + ".json must declare \"removePrimary\": true");
            assertTrue(flag(body, "removeSecondary"), id + ".json must declare \"removeSecondary\": true");
            assertTrue(flag(body, "allowReverseOrder"), id + " must be reachable in reverse order");
            assertEquals(primary.toString(), element(body, "primaryElement"), id + " primary mismatch");
            assertEquals(secondary.toString(), element(body, "secondaryElement"), id + " secondary mismatch");
        }
    }

    // ------------------------------------------------------------------
    // Prism: the one-shot refraction window
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Prism opens a one-shot, any-element window - not a passive multiplier")
    void prismOpensAOneShotAnyElementWindow() throws IOException {
        String src = executorSrc("PrismReaction");
        assertTrue(src.contains("ReactionStateManager.startPrismWindow(target, WINDOW_TICKS)"),
                "Prism's entire payoff is the window; it must be opened with its pinned duration");
        assertEquals(60, intConstant(src, "WINDOW_TICKS"),
                "three seconds (60t) to land the follow-up cast at 1.20x");

        String manager = source(STATE_MANAGER_SRC);
        String start = method(manager, "startPrismWindow(");
        assertTrue(start.contains("ELEMENT_AMP_STATES.put("),
                "the prism window must live in the same slot map as Overgrowth's root window, so "
                        + "the two flavours can never stack on one target");
        assertTrue(start.contains("new ElementAmpState(null, expireTime, true, true)"),
                "the prism window must be any-element and one-shot - those two flags are the whole "
                        + "difference between a refraction and a passive multiplier");
    }

    @Test
    @DisplayName("The window is spent by the hit it amps; a fixed window survives")
    void theWindowIsSpentByTheHitItAmps() throws IOException {
        String effect = source(DAMAGE_EFFECT_SRC);
        assertTrue(effect.contains("consumeElementAmp(target, skill.getElementId())"),
                "DamageEffect must spend the window on the hit it amped, or Prism is a passive "
                        + "multiplier that stacks for the window's whole duration");
        int gate = effect.indexOf("failureCode=IMMUNE");
        int spend = effect.indexOf("consumeElementAmp");
        assertTrue(gate < spend,
                "the spend must sit after the immune gate, so a hit the target was immune to "
                        + "leaves the window open for a cast that can use it");

        String manager = source(STATE_MANAGER_SRC);
        String consume = method(manager, "consumeElementAmp(");
        assertTrue(consume.contains("!amp.consumedOnUse()"),
                "the spend must leave fixed windows (Overgrowth's root) alone - their duration, "
                        + "not a hit count, closes them");
        assertTrue(consume.contains("remove("),
                "a spent window must actually be removed");
    }

    // ------------------------------------------------------------------
    // Superconductor: doubling owned by the balance test, shape owned here
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Superconductor's double reads the Frozen state, and its headless shape is the base figure")
    void superconductorReadsTheFrozenState() throws IOException {
        String src = executorSrc("SuperconductorReaction");
        assertTrue(src.contains("ReactionStateManager.isFrozen(target)"),
                "the double must read the Frozen state - the Ice aura is consumed by this very "
                        + "reaction, so only the state remembers the freeze");
        // Headless executes with a null entity, so the effect list must carry the base figure:
        // that is exactly what the balance table pins, and the frozen branch is entity-gated.
        assertFalse(src.contains("EntityType") || src.contains("addFreshEntity"),
                "Superconductor is a burst, not a spawner - its entity ambitions belong to no task");
    }

    // ------------------------------------------------------------------
    // The entity pair: Task 7's swap-in landed
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Frost Spore plants its patch: one spawn, no spread left in the executor, TODO-free")
    void frostSporePlantsItsPatch() throws IOException {
        String src = executorSrc("FrostSporeReaction");
        assertFalse(src.contains("INTERIM SHAPE"),
                "Task 7's acceptance criterion was deleting the interim statement - it must be gone");
        assertEquals(1, count(src, "new FrostSpore(target.level())"),
                "exactly one patch per triggered reaction");
        assertEquals(1, count(src, "addFreshEntity(patch)"),
                "the patch must actually be added to the level");
        assertFalse(src.contains("ReactionSwirl.swirl"),
                "the instant spread is gone - the patch's seeding is the spread now, made spatial");
        assertFalse(src.contains("ReactionSplash.splash"),
                "no damage verb remains in the executor: the patch owns the reaction's entire payload");
        assertFalse(src.contains("TODO"),
                "the entity shape is shipped, not promised");
    }

    @Test
    @DisplayName("Galvanic Growth plants its battery: direct zap kept, chain delegated, TODO-free")
    void galvanicGrowthPlantsItsBattery() throws IOException {
        String src = executorSrc("GalvanicGrowthReaction");
        assertFalse(src.contains("INTERIM SHAPE"),
                "Task 7's acceptance criterion was deleting the interim statement - it must be gone");
        assertEquals(1, count(src, "new SporeBattery(target.level())"),
                "exactly one battery per triggered reaction");
        assertEquals(1, count(src, "addFreshEntity(battery)"),
                "the battery must actually be added to the level");
        assertFalse(src.contains("ReactionSplash.splash"),
                "the instant chain is gone - the battery's delayed discharge is the chain now");
        assertEquals(1.0f, constant(src, "ZAP_DAMAGE"), 0.001f,
                "the direct hit keeps 1.0f while the Spore Battery discharges 1.5f after 40t");
        assertFalse(src.contains("TODO"),
                "the entity shape is shipped, not promised");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static ReactionExecutor executor(String id) {
        return switch (id) {
            case "prism" -> PrismReaction.INSTANCE;
            case "superconductor" -> SuperconductorReaction.INSTANCE;
            case "frost_spore" -> FrostSporeReaction.INSTANCE;
            case "galvanic_growth" -> GalvanicGrowthReaction.INSTANCE;
            default -> throw new AssertionError("unknown reaction " + id);
        };
    }

    private static ResourceLocation primaryOf(String id) {
        return switch (id) {
            case "prism", "superconductor", "frost_spore" -> ElementIds.ICE;
            case "galvanic_growth" -> ElementIds.LIGHTNING;
            default -> throw new AssertionError("unknown reaction " + id);
        };
    }

    private static ResourceLocation secondaryOf(String id) {
        return switch (id) {
            case "prism" -> ElementIds.LIGHT;
            case "superconductor" -> ElementIds.LIGHTNING;
            case "frost_spore" -> ElementIds.NATURE;
            case "galvanic_growth" -> ElementIds.NATURE;
            default -> throw new AssertionError("unknown reaction " + id);
        };
    }

    /** Mirrors the context helper in {@code ReactionAlignmentTaxonomyTest}: no world, no entity. */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }

    private static float damageOf(ReactionResult result) {
        return result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst()
                .orElse(0.0f);
    }

    private static String json(String id) throws IOException {
        Path file = Path.of("src", "main", "resources", "data", "duality", "duality", "reactions", id + ".json");
        assertTrue(Files.exists(file), "Missing reaction definition: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static boolean flag(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(body);
        assertTrue(m.find(), "Missing boolean key \"" + key + "\"");
        return Boolean.parseBoolean(m.group(1));
    }

    private static String element(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertTrue(m.find(), "Missing string key \"" + key + "\"");
        return m.group(1);
    }

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String executorSrc(String simpleName) throws IOException {
        return source(EXECUTOR_DIR.resolve(simpleName + ".java"));
    }

    /** The body of the first method whose declaration contains {@code signature}. */
    private static String method(String body, String signature) {
        int start = body.indexOf(signature);
        assertTrue(start >= 0, "no method matching \"" + signature + "\"; the shape under test changed");
        int end = body.indexOf("\n    }", start);
        assertTrue(end > start, "no closing brace found for \"" + signature + "\"");
        return body.substring(start, end);
    }

    /** Reads a {@code private static final int NAME = N;} constant out of source text. */
    private static int intConstant(String src, String name) {
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(src);
        assertTrue(m.find(), "no int constant " + name + " is declared");
        return Integer.parseInt(m.group(1));
    }

    /** Reads a {@code private static final float NAME = N.Nf;} constant out of source text. */
    private static float constant(String src, String name) {
        Matcher m = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f").matcher(src);
        assertTrue(m.find(), "no float constant " + name + " is declared");
        return Float.parseFloat(m.group(1));
    }

    /** Counts literal occurrences of {@code needle} in source text. */
    private static int count(String src, String needle) {
        int total = 0;
        for (int i = src.indexOf(needle); i >= 0; i = src.indexOf(needle, i + needle.length())) {
            total++;
        }
        return total;
    }
}
