package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;
import com.ember.duality.element.resistance.ResistanceProfile;
import com.ember.duality.element.skill.effect.RadialFalloff;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Whether the reaction table can be abused, as opposed to whether its numbers are pretty.
 *
 * <p><b>Why this suite exists.</b> {@code ReactionDamageBalanceTest} pins the size of every single
 * hit. That is necessary and not sufficient: a 6 damage hit is harmless once and a boss deleter
 * twenty times a second. The balance pass lowered the numbers; this suite proves the numbers cannot
 * be multiplied back up by playing the system rather than the fight. Every claim below is an abuse
 * route somebody could actually take, and the assertion is the reason they cannot.
 *
 * <p><b>What "abuse" means concretely.</b> Six routes, one section each:
 * <ol>
 *   <li><b>Cadence.</b> Attack faster. A multi-hit weapon, a sweep, a barrage of arrows, or a
 *       plain 20-attacks-per-second stream must not translate into 20 reactions per second.</li>
 *   <li><b>Chaining.</b> Let a reaction trigger a reaction. A follow-up must obey the same
 *       cooldown gate the primary path obeys, or a chain becomes a free extra rotation.</li>
 *   <li><b>Crowding.</b> Fight in a mob. Splash must be capped and must fall off, so pulling more
 *       bodies buys more targets rather than more damage per target.</li>
 *   <li><b>Stacking.</b> Run several reactions at once. Sustained damage per reaction, plus the
 *       damage-over-time it starts, must stay well under what a weapon does.</li>
 *   <li><b>Bossing.</b> Bring reactions to a boss. Resistance profiles must keep a proc to a
 *       rounding error against a health bar designed for a long fight.</li>
 *   <li><b>The Melt carve-out.</b> Melt keeps its amplifier identity by explicit instruction, so
 *       its exemption is verified rather than assumed: it may keep the big number, it may not
 *       become spammable, and it may not quietly grow an area component.</li>
 * </ol>
 *
 * <p><b>How the reactions under test are obtained.</b> Not from a table typed into this file. The
 * suite reads the shipped JSON in {@code data/duality/duality/reactions}, resolves the real
 * executor through {@link ReactionExecutorFactory}, and assembles a real
 * {@link ReactionDefinition} exactly the way {@code ReactionLoader#apply} does. Cooldowns and
 * damage figures therefore come from what the mod actually ships. Editing a JSON changes what this
 * suite tests, which is the point: the test cannot drift away from the data.
 *
 * <p><b>Boundaries with the neighbouring suites.</b> Damage-over-time cadence belongs to
 * {@code ReactionDotCadenceTest} and is not re-litigated here; this suite asserts only the single
 * fact that ties the two gates together, namely that the shortest reaction cooldown is the same
 * number as the periodic-effect floor. Absolute per-hit damage belongs to
 * {@code ReactionDamageBalanceTest}; this suite consumes {@code CEILING} as a given and reasons
 * about rate. Re-entrancy of the element pipeline belongs to
 * {@code ReactionReentrancySafetyTest}.
 */
class ReactionAbuseResistanceTest {

    // ------------------------------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------------------------------

    private static final Path REACTION_DIR =
            Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");

    private static final Path RESISTANCE_DIR =
            Path.of("src", "main", "resources", "data", "duality", "duality", "resistance");

    private static final Path CHAIN_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "chain", "ChainReactionManager.java");

    private static final Path SPLASH_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "executor", "ReactionSplash.java");

    private static final Path CONFIG_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "ElementConfig.java");

    private static final Path EXECUTOR_DIR = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "executor");

    /**
     * The whole reaction package, not just its executors. Sweeping only {@code executor/} is how the
     * last uncapped area loop stayed hidden through the entire balance pass: the Bloom core lives in
     * {@code entity/}, so it was never read, and it damaged everything in its radius with no cap and
     * no falloff while every executor beside it had both.
     */
    private static final Path REACTION_TREE = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction");

    /**
     * Files in the reaction tree permitted to name a damage call at all, each with the single reason
     * it is. Everything else must declare a damage effect or go through {@link ReactionSplash}.
     */
    private static final Map<String, String> DAMAGE_SITES = new LinkedHashMap<>() {{
        put("ReactionEffectExecutor.java",
                "the DIRECT_DAMAGE arm - the funnel every reaction declares its own damage into");
        put("ReactionSplash.java",
                "the shared splash helper - the one place a reaction may hit a body it did not fire on");
        put("ReactionStateManager.java",
                "the periodic drip and the Shatter payoff - single target, cadence gated, no radius");
    }};

    /** Ten seconds of an uninterrupted one-hit-per-tick stream. Faster than any real weapon. */
    private static final int SPAM_TICKS = 200;

    /** The hardest single reaction hit the balance pass allows. Owned by ReactionDamageBalanceTest. */
    private static final float CEILING = 6.0f;

    /** A vanilla diamond sword: 7 damage per swing at roughly 1.6 swings per second. */
    private static final double DIAMOND_SWORD_DPS = 7.0 * 1.6;

    /** The shortest and longest cooldowns the shipped table is allowed to contain. */
    private static final int SHORTEST_COOLDOWN = 20;
    private static final int LONGEST_COOLDOWN = 60;

    /**
     * A reaction that leaves one of its two elements on the target can be re-triggered by a single
     * fresh application of the other element rather than two, so it is cheaper to repeat and must
     * pay for that with a slower cadence. Forty ticks is the floor for that privilege.
     */
    private static final int PRESERVING_FLOOR = 40;

    /** The nine elements, needed to sweep a resistance profile for its worst-case multiplier. */
    private static final List<ResourceLocation> ELEMENTS = List.of(
            ElementIds.FIRE, ElementIds.WATER, ElementIds.LIGHTNING, ElementIds.ICE, ElementIds.EARTH,
            ElementIds.WIND, ElementIds.NATURE, ElementIds.LIGHT, ElementIds.DARKNESS);

    /**
     * Vanilla maximum health for the three bosses that ship a resistance profile. A headless test
     * has no attribute map to read these off, so they are stated here; they are vanilla constants
     * and change only if Mojang changes them.
     */
    private static final Map<String, Double> BOSS_HEALTH = new LinkedHashMap<>() {{
        put("ender_dragon", 200.0);
        put("wither", 300.0);
        put("warden", 500.0);
    }};

    /**
     * One shipped reaction, assembled from its JSON the way the runtime loader assembles it.
     *
     * @param id           file name without the extension, which is also the reaction id
     * @param executorType the {@code executorType} string, which is <em>not</em> always the id
     * @param definition   a real definition carrying the shipped cooldown, consumption and executor
     */
    private record Shipped(String id, String executorType, ReactionDefinition definition) {

        ResourceLocation reactionId() {
            return definition.getId();
        }

        int cooldownTicks() {
            return definition.getCooldownTicks();
        }

        double cooldownSeconds() {
            return cooldownTicks() / 20.0;
        }

        /** True when the reaction leaves one of its two elements behind on the target. */
        boolean preservesAnElement() {
            return !definition.isRemovePrimary() || !definition.isRemoveSecondary();
        }
    }

    private static final List<Shipped> SHIPPED = loadShipped();

    /**
     * Mirrors {@code ReactionLoader#apply}: read the JSON, resolve the executor out of the same
     * factory the runtime uses, build a real definition. Nothing about the table is retyped here.
     */
    private static List<Shipped> loadShipped() {
        BuiltInReactionRegistrar.registerAll();
        List<Shipped> loaded = new ArrayList<>();
        try (Stream<Path> files = Files.list(REACTION_DIR)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                String name = file.getFileName().toString();
                String id = name.substring(0, name.length() - ".json".length());
                JsonObject json = readJson(file);

                String executorType = json.get("executorType").getAsString();
                ReactionExecutor executor = ReactionExecutorFactory.create(executorType);
                if (executor == null) {
                    throw new IllegalStateException("Reaction " + id + " declares executorType '" + executorType
                            + "', which BuiltInReactionRegistrar does not register. Every assertion in "
                            + "ReactionAbuseResistanceTest would silently measure a no-op executor.");
                }

                ReactionDefinition definition = new ReactionDefinition.Builder(new ResourceLocation("duality", id))
                        .pair(new ResourceLocation(json.get("primaryElement").getAsString()),
                                new ResourceLocation(json.get("secondaryElement").getAsString()))
                        .priority(json.get("priority").getAsInt())
                        .cooldown(json.get("cooldownTicks").getAsInt())
                        .allowReverseOrder(json.get("allowReverseOrder").getAsBoolean())
                        .consumption(json.get("removePrimary").getAsBoolean(),
                                json.get("removeSecondary").getAsBoolean())
                        .executor(executor)
                        .build();

                loaded.add(new Shipped(id, executorType, definition));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the shipped reaction table", e);
        }
        return List.copyOf(loaded);
    }

    private static JsonObject readJson(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Shipped shipped(String id) {
        return SHIPPED.stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("No shipped reaction named " + id));
    }

    /**
     * A context with a null entity, so an executor's world-touching branches short-circuit and the
     * declared effect list is all that comes back. Same technique as ReactionDamageBalanceTest.
     */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }

    /** The single direct hit a reaction declares, or 0 for the reactions that deal none. */
    private static float directDamage(Shipped reaction) {
        ReactionDefinition definition = reaction.definition();
        ReactionResult result = definition.getExecutor()
                .execute(context(definition.getPrimaryElement(), definition.getSecondaryElement()));
        if (result.effects() == null) {
            return 0.0f;
        }
        return result.effects().stream()
                .filter(effect -> effect.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst()
                .orElse(0.0f);
    }

    /** Damage per second if the player re-triggers the reaction the instant its cooldown expires. */
    private static double sustainedDps(Shipped reaction) {
        return reaction.cooldownTicks() <= 0 ? Double.POSITIVE_INFINITY
                : directDamage(reaction) / reaction.cooldownSeconds();
    }

    /**
     * Replays {@code ReactionManager#processReactions}' gate order over a tick stream in which the
     * player lands a qualifying hit on <em>every single tick</em>, and counts the triggers.
     *
     * <p>Read the cooldown, run, then stamp: identical to the live path, so the number this returns
     * is the number a real 20-hits-per-second engine would produce. A fresh UUID per call keeps the
     * static cooldown map from leaking between tests.
     */
    private static int triggersUnderContinuousSpam(Shipped reaction, int ticks) {
        UUID victim = UUID.randomUUID();
        ResourceLocation id = reaction.reactionId();
        int triggers = 0;
        for (long tick = 0; tick < ticks; tick++) {
            if (ReactionManager.isCoolingDown(victim, id, tick)) {
                continue;
            }
            triggers++;
            ReactionManager.applyCooldown(victim, reaction.definition(), tick);
        }
        return triggers;
    }

    private static int expectedTriggers(int ticks, int cooldownTicks) {
        return (int) Math.ceil((double) ticks / cooldownTicks);
    }

    private static Path executorSrc(String simpleName) {
        return EXECUTOR_DIR.resolve(simpleName + ".java");
    }

    private static String source(Path path) throws IOException {
        assertTrue(Files.exists(path), "Missing source file " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /** Every Java source under the reaction package, at any depth. */
    private static List<Path> reactionSources() throws IOException {
        assertTrue(Files.isDirectory(REACTION_TREE), "Missing reaction package " + REACTION_TREE);
        try (Stream<Path> walk = Files.walk(REACTION_TREE)) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }
    }

    /**
     * Source with its comments removed, for the checks that mean "this file does not <em>do</em> X"
     * rather than "this file does not mention X". {@link ReactionSplash} names {@code invulnerableTime}
     * in the paragraph explaining that it deliberately leaves the frames alone, and that paragraph is
     * the note a future editor most needs to read - it must not be the thing that fails the build.
     * Callers sanity-check that stripping left recognisable code behind.
     */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    /** Reads a {@code float NAME = N.Nf;} constant out of a source file. */
    private static float floatConstant(String body, String where, String name) {
        Matcher matcher = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f?\\s*;")
                .matcher(body);
        assertTrue(matcher.find(), where + " no longer declares a float constant named " + name);
        return Float.parseFloat(matcher.group(1));
    }

    /**
     * Reads the per-tick damage a reaction hands to a {@code ReactionStateManager.start*} call.
     *
     * <p>Burning and Electro-Charged pass their drip inline rather than as a named constant, so the
     * third argument of the call is the number. Reading it out of the source keeps this suite
     * honest about what actually ships instead of restating a figure that could be retuned.
     */
    private static double periodicDrip(String body, String where, String startMethod) {
        Matcher matcher = Pattern.compile(Pattern.quote(startMethod) + "\\([^,]+,\\s*\\d+,\\s*([0-9.]+)f?\\s*,")
                .matcher(body);
        assertTrue(matcher.find(), where + " no longer calls " + startMethod
                + " with a literal per-tick damage, so its sustained damage is no longer auditable.");
        return Double.parseDouble(matcher.group(1));
    }

    private static int occurrences(String body, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = body.indexOf(needle, from);
            if (at < 0) {
                return count;
            }
            count++;
            from = at + needle.length();
        }
    }

    // ------------------------------------------------------------------------------------------
    // 1. The cooldown gate itself
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("A cooldown blocks every tick before it expires and none after")
    void cooldownBlocksExactlyItsWindow() {
        Shipped melt = shipped("melt");
        UUID victim = UUID.randomUUID();
        long start = 1_000L;

        ReactionManager.applyCooldown(victim, melt.definition(), start);
        int cooldown = melt.cooldownTicks();

        for (long tick = start; tick < start + cooldown; tick++) {
            assertTrue(ReactionManager.isCoolingDown(victim, melt.reactionId(), tick),
                    "Tick " + (tick - start) + " of a " + cooldown + " tick cooldown is not blocked.");
        }
        assertFalse(ReactionManager.isCoolingDown(victim, melt.reactionId(), start + cooldown),
                "The cooldown must expire exactly at start + cooldownTicks, not one tick later. An "
                        + "off-by-one here silently lengthens every reaction in the game.");
    }

    @Test
    @DisplayName("A cooldown is per entity, so one victim's proc does not shield another")
    void cooldownsDoNotLeakBetweenEntities() {
        Shipped collapse = shipped("collapse");
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        ReactionManager.applyCooldown(first, collapse.definition(), 0L);

        assertTrue(ReactionManager.isCoolingDown(first, collapse.reactionId(), 1L));
        assertFalse(ReactionManager.isCoolingDown(second, collapse.reactionId(), 1L),
                "Cooldowns are keyed per entity. If they leaked, killing one mob would put the "
                        + "reaction on cooldown for the whole arena.");
    }

    @Test
    @DisplayName("A cooldown is per reaction, so one proc does not shield the rest of the table")
    void cooldownsDoNotLeakBetweenReactions() {
        Shipped melt = shipped("melt");
        Shipped frozen = shipped("frozen");
        UUID victim = UUID.randomUUID();

        ReactionManager.applyCooldown(victim, melt.definition(), 0L);

        assertTrue(ReactionManager.isCoolingDown(victim, melt.reactionId(), 1L));
        assertFalse(ReactionManager.isCoolingDown(victim, frozen.reactionId(), 1L),
                "Each reaction owns its own timer. Sharing one would be a nerf, not a safety net, "
                        + "and would make the table's individual cooldown values meaningless.");
    }

    @Test
    @DisplayName("A zero cooldown is not stamped, so it cannot masquerade as a live gate")
    void zeroCooldownIsNotStamped() {
        ReactionDefinition ungated = new ReactionDefinition.Builder(new ResourceLocation("duality", "test_ungated"))
                .pair(ElementIds.FIRE, ElementIds.ICE)
                .cooldown(0)
                .build();
        UUID victim = UUID.randomUUID();

        ReactionManager.applyCooldown(victim, ungated, 0L);

        assertFalse(ReactionManager.isCoolingDown(victim, ungated.getId(), 0L),
                "A zero cooldown must leave no entry behind. The shipped table has no zero "
                        + "cooldowns, and this pins the behaviour so that a future one fails loudly "
                        + "in the table test rather than quietly being treated as gated here.");
    }

    @Test
    @DisplayName("A negative cooldown is clamped to zero rather than becoming a permanent block")
    void negativeCooldownIsClamped() {
        ReactionDefinition negative = new ReactionDefinition.Builder(new ResourceLocation("duality", "test_negative"))
                .pair(ElementIds.FIRE, ElementIds.ICE)
                .cooldown(-100)
                .build();

        assertEquals(0, negative.getCooldownTicks(),
                "A negative cooldown must clamp to 0. Left signed, 'currentTime < readyTime' would "
                        + "compare against a time in the past and behave unpredictably around tick 0.");
    }

    @Test
    @DisplayName("Re-triggering after expiry stamps a fresh full-length cooldown")
    void expiryIsFollowedByAFreshFullCooldown() {
        Shipped steam = shipped("steam");
        UUID victim = UUID.randomUUID();
        int cooldown = steam.cooldownTicks();

        ReactionManager.applyCooldown(victim, steam.definition(), 0L);
        assertFalse(ReactionManager.isCoolingDown(victim, steam.reactionId(), cooldown));

        ReactionManager.applyCooldown(victim, steam.definition(), cooldown);
        assertTrue(ReactionManager.isCoolingDown(victim, steam.reactionId(), cooldown + cooldown - 1),
                "The second proc must pay the full cooldown again. If the stamp were absolute "
                        + "rather than relative to the proc, a long fight would erode the gate.");
    }

    @Test
    @DisplayName("applyCooldown tolerates null arguments instead of killing the reaction tick")
    void applyCooldownIsNullTolerant() {
        Shipped melt = shipped("melt");
        assertDoesNotThrow(() -> ReactionManager.applyCooldown(null, melt.definition(), 0L));
        assertDoesNotThrow(() -> ReactionManager.applyCooldown(UUID.randomUUID(), null, 0L));
    }

    // ------------------------------------------------------------------------------------------
    // 2. The shipped table's cooldowns
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("The suite is reading the whole shipped table, not a subset")
    void theWholeTableIsUnderTest() {
        assertEquals(36, SHIPPED.size(),
                "The reaction table is 36 entries. If a reaction is added, it must be covered by "
                        + "every rate assertion in this file, so the count is pinned deliberately.");
        assertEquals(36, SHIPPED.stream().map(Shipped::id).distinct().count());
    }

    @Test
    @DisplayName("Every shipped reaction is gated; none can fire on consecutive ticks")
    void everyReactionIsGated() {
        for (Shipped reaction : SHIPPED) {
            assertTrue(reaction.cooldownTicks() > 0,
                    reaction.id() + " ships cooldownTicks=" + reaction.cooldownTicks()
                            + ". A zero there means applyCooldown no-ops and the reaction fires on "
                            + "every qualifying hit, which is the exact 20-per-second engine the "
                            + "balance pass removed.");
        }
    }

    @Test
    @DisplayName("The whole table sits inside the documented 20 to 60 tick band")
    void cooldownsStayInsideTheDocumentedBand() {
        for (Shipped reaction : SHIPPED) {
            assertTrue(reaction.cooldownTicks() >= SHORTEST_COOLDOWN,
                    reaction.id() + " at " + reaction.cooldownTicks() + " ticks is faster than the "
                            + SHORTEST_COOLDOWN + " tick floor, so it can fire more than once per second.");
            assertTrue(reaction.cooldownTicks() <= LONGEST_COOLDOWN,
                    reaction.id() + " at " + reaction.cooldownTicks() + " ticks is slower than the "
                            + LONGEST_COOLDOWN + " tick ceiling. Past three seconds a reaction stops "
                            + "reading as part of combat and starts reading as broken.");
        }
        assertEquals(SHORTEST_COOLDOWN, SHIPPED.stream().mapToInt(Shipped::cooldownTicks).min().orElseThrow());
        assertEquals(LONGEST_COOLDOWN, SHIPPED.stream().mapToInt(Shipped::cooldownTicks).max().orElseThrow());
    }

    @Test
    @DisplayName("A reaction that leaves an element behind pays at least 40 ticks for it")
    void elementPreservingReactionsPayForTheDiscount() {
        List<String> preserving = new ArrayList<>();
        for (Shipped reaction : SHIPPED) {
            if (!reaction.preservesAnElement()) {
                continue;
            }
            preserving.add(reaction.id());
            assertTrue(reaction.cooldownTicks() >= PRESERVING_FLOOR,
                    reaction.id() + " keeps one of its elements on the target yet only costs "
                            + reaction.cooldownTicks() + " ticks. A surviving element means one fresh "
                            + "application re-arms the pair instead of two, so the reaction is already "
                            + "half price to repeat; it must not also be quick.");
        }
        assertFalse(preserving.isEmpty(), "Some reactions do preserve an element; if none do, this rule is dead code.");
    }

    @Test
    @DisplayName("Any reaction faster than 40 ticks consumes both of its elements")
    void fastReactionsConsumeEverything() {
        for (Shipped reaction : SHIPPED) {
            if (reaction.cooldownTicks() >= PRESERVING_FLOOR) {
                continue;
            }
            assertTrue(reaction.definition().isRemovePrimary() && reaction.definition().isRemoveSecondary(),
                    reaction.id() + " fires every " + reaction.cooldownTicks() + " ticks and still leaves "
                            + "an element behind. That combination is the cheapest possible loop in the "
                            + "system: quick to come back and quick to re-arm.");
        }
    }

    @Test
    @DisplayName("The one reaction that consumes nothing sits at the slowest cooldown in the table")
    void theNonConsumingReactionIsTheSlowest() {
        List<Shipped> nonConsuming = SHIPPED.stream()
                .filter(r -> !r.definition().isRemovePrimary() && !r.definition().isRemoveSecondary())
                .toList();

        assertEquals(1, nonConsuming.size(),
                "Exactly one reaction is allowed to consume neither element. More than one is a "
                        + "design change that needs its own rate argument.");
        Shipped only = nonConsuming.get(0);
        assertEquals(LONGEST_COOLDOWN, only.cooldownTicks(),
                only.id() + " leaves both elements on the target, so nothing has to be re-applied at "
                        + "all before it can fire again. Its cooldown is the only thing standing "
                        + "between it and a permanent aura, and it must therefore be the table maximum.");
    }

    @Test
    @DisplayName("The reaction cooldown floor is the same number as the periodic-effect floor")
    void oneSecondMeansOneSecondEverywhere() {
        assertEquals(ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS, SHORTEST_COOLDOWN,
                "Two independent rate gates exist: how often a reaction may trigger, and how often "
                        + "a periodic effect may tick. Both are 'once per second'. Keeping them the "
                        + "same literal means a future change to one is visible as a failure here "
                        + "rather than as a quiet divergence. The cadence gate itself is tested by "
                        + "ReactionDotCadenceTest and is not duplicated in this file.");
    }

    // ------------------------------------------------------------------------------------------
    // 3. Multi-hit abuse
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Ten hits inside ten ticks produce one reaction, not ten")
    void aMultiHitFlurryProducesOneReaction() {
        for (Shipped reaction : SHIPPED) {
            assertEquals(1, triggersUnderContinuousSpam(reaction, 10),
                    reaction.id() + " triggered more than once during a ten tick flurry. A sweep "
                            + "attack, a multi-hit weapon or an arrow barrage all look like this.");
        }
    }

    @Test
    @DisplayName("Ten seconds of hitting every single tick yields exactly ceil(200 / cooldown) procs")
    void continuousSpamIsBoundedByTheCooldownAlone() {
        for (Shipped reaction : SHIPPED) {
            int expected = expectedTriggers(SPAM_TICKS, reaction.cooldownTicks());
            assertEquals(expected, triggersUnderContinuousSpam(reaction, SPAM_TICKS),
                    reaction.id() + " does not scale with its cooldown under a 20-attacks-per-second "
                            + "stream. The trigger count must depend on the cooldown and nothing else, "
                            + "so that tuning the JSON tunes the real rate.");
        }
    }

    @Test
    @DisplayName("No reaction can average more than one proc per second under any attack speed")
    void nothingBeatsOneProcPerSecond() {
        double seconds = SPAM_TICKS / 20.0;
        for (Shipped reaction : SHIPPED) {
            double procsPerSecond = triggersUnderContinuousSpam(reaction, SPAM_TICKS) / seconds;
            assertTrue(procsPerSecond <= 1.0 + 1.0e-9,
                    reaction.id() + " averages " + procsPerSecond + " procs per second at maximum "
                            + "attack speed. One per second is the ceiling for the fastest reaction "
                            + "in the table.");
        }
    }

    @Test
    @DisplayName("The removed 20-procs-per-second engine cannot come back through attack speed")
    void thePerTickEngineCannotReturn() {
        for (Shipped reaction : SHIPPED) {
            int triggers = triggersUnderContinuousSpam(reaction, SPAM_TICKS);
            assertTrue(triggers <= SPAM_TICKS / SHORTEST_COOLDOWN,
                    reaction.id() + " produced " + triggers + " procs in " + SPAM_TICKS + " ticks. The "
                            + "regression this guards against is the old behaviour where a reaction "
                            + "fired on every tick it was eligible, which is " + SPAM_TICKS + " procs.");
            assertTrue(triggers < SPAM_TICKS,
                    reaction.id() + " fired on every tick. That is the bug, exactly as it was.");
        }
    }

    @Test
    @DisplayName("Doubling the attack rate does not change the proc count")
    void attackSpeedIsIrrelevantOnceTheGateHolds() {
        for (Shipped reaction : SHIPPED) {
            // One hit per tick is already past any achievable attack speed, so the comparison is
            // between "fast" and "impossibly fast": both must land on the same number.
            int atEveryTick = triggersUnderContinuousSpam(reaction, SPAM_TICKS);
            int atEverySecondTick = triggersEverySecondTick(reaction, SPAM_TICKS);
            assertEquals(atEveryTick, atEverySecondTick,
                    reaction.id() + " produced " + atEveryTick + " procs at one hit per tick but "
                            + atEverySecondTick + " at one hit every other tick. Once the hit rate is "
                            + "faster than the cooldown, extra attack speed must buy nothing.");
        }
    }

    /** Same replay as the spam helper, but the player only lands a hit on even ticks. */
    private static int triggersEverySecondTick(Shipped reaction, int ticks) {
        UUID victim = UUID.randomUUID();
        int triggers = 0;
        for (long tick = 0; tick < ticks; tick += 2) {
            if (ReactionManager.isCoolingDown(victim, reaction.reactionId(), tick)) {
                continue;
            }
            triggers++;
            ReactionManager.applyCooldown(victim, reaction.definition(), tick);
        }
        return triggers;
    }

    // ------------------------------------------------------------------------------------------
    // 4. Sustained damage
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("No reaction sustains more than 2.5 damage per second from its direct hit")
    void sustainedDirectDamageIsSmall() {
        for (Shipped reaction : SHIPPED) {
            double dps = sustainedDps(reaction);
            assertTrue(dps <= 2.5 + 1.0e-6,
                    reaction.id() + " sustains " + dps + " damage per second (" + directDamage(reaction)
                            + " every " + reaction.cooldownSeconds() + "s). Reactions supplement a "
                            + "rotation; at this rate one would be a weapon.");
        }
    }

    @Test
    @DisplayName("Sustained reaction damage plus its own damage-over-time stays under a sword")
    void aReactionPlusItsDotIsStillNotAWeapon() throws IOException {
        // The three reactions that start a damaging periodic state, with the per-second drip each
        // one hands to ReactionStateManager. The drip is read from the executor source so a retune
        // there is visible here.
        Map<String, Double> drips = new LinkedHashMap<>();
        drips.put("burning", periodicDrip(source(executorSrc("BurningReaction")),
                "BurningReaction", "ReactionStateManager.startBurning"));
        drips.put("electro_charged", periodicDrip(source(executorSrc("ElectroChargedReaction")),
                "ElectroChargedReaction", "ReactionStateManager.startElectroCharged"));
        drips.put("blight", (double) floatConstant(source(executorSrc("BlightReaction")),
                "BlightReaction", "BLIGHT_TICK_DAMAGE"));

        for (Map.Entry<String, Double> entry : drips.entrySet()) {
            Shipped reaction = shipped(entry.getKey());
            double combined = sustainedDps(reaction) + entry.getValue();
            assertTrue(combined < DIAMOND_SWORD_DPS,
                    reaction.id() + " sustains " + combined + " damage per second once its own "
                            + "damage-over-time is counted, against " + DIAMOND_SWORD_DPS
                            + " for a diamond sword. A reaction must never out-damage the weapon "
                            + "that triggered it.");
            assertTrue(combined <= 4.0 + 1.0e-6,
                    reaction.id() + " sustains " + combined + " damage per second including its drip. "
                            + "Four is the working headroom; past that the reaction is carrying the fight.");
        }
    }

    @Test
    @DisplayName("Running the whole table at once is a support layer, not a kill engine")
    void thewholeTableStackedIsStillSupport() {
        double total = SHIPPED.stream().mapToDouble(ReactionAbuseResistanceTest::sustainedDps).sum();
        // Physically unreachable: it needs all 36 pairs live on one target simultaneously, each
        // re-armed the instant its cooldown expires. It is the absolute worst case, and even that
        // has to stay inside sane territory.
        assertTrue(total < 40.0,
                "Every reaction in the table sustained at once totals " + total + " damage per second. "
                        + "This is an unreachable upper bound, but if it ever approaches a boss health "
                        + "bar per few seconds the individual numbers have drifted.");
    }

    @Test
    @DisplayName("No single reaction hit exceeds the balance ceiling")
    void noReactionExceedsTheCeiling() {
        for (Shipped reaction : SHIPPED) {
            assertTrue(directDamage(reaction) <= CEILING,
                    reaction.id() + " hits for " + directDamage(reaction) + ", above the " + CEILING
                            + " ceiling. Rate safety is worthless if the single hit grows instead.");
        }
    }

    // ------------------------------------------------------------------------------------------
    // 5. Chain abuse
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("A chained follow-up is checked against resistance and cooldown before it runs")
    void chainedFollowUpsPassThroughBothGates() throws IOException {
        String body = source(CHAIN_SRC);

        assertTrue(Pattern.compile("canReact\\(entity,\\s*nextDefinition\\)").matcher(body).find(),
                "A chained follow-up must go through ReactionRules.canReact. Without it a chain is a "
                        + "hole in immunity: a boss immune to Darkness could still be hit by a "
                        + "Darkness reaction as long as something else started the chain.");
        assertTrue(Pattern.compile("isCoolingDown\\(uuid,\\s*nextDefinition\\.getId\\(\\),\\s*now\\)").matcher(body).find(),
                "A chained follow-up must go through ReactionManager.isCoolingDown. Without it a chain "
                        + "is a free second rotation that ignores every cooldown in the table.");
    }

    @Test
    @DisplayName("A blocked chain step returns without running the reaction")
    void blockedChainStepsReturn() throws IOException {
        String body = source(CHAIN_SRC);

        assertTrue(Pattern.compile("canReact\\(entity,\\s*nextDefinition\\)\\)\\s*\\{\\s*return;\\s*}").matcher(body).find(),
                "The resistance guard must return, not log and fall through.");
        assertTrue(Pattern.compile("isCoolingDown\\(uuid,\\s*nextDefinition\\.getId\\(\\),\\s*now\\)\\)\\s*\\{\\s*return;\\s*}")
                        .matcher(body).find(),
                "The cooldown guard must return, not log and fall through.");
    }

    @Test
    @DisplayName("A chain stamps the cooldown before running effects, so it cannot see itself as ready")
    void chainsStampBeforeTheyRun() throws IOException {
        String body = source(CHAIN_SRC);

        int stamp = body.indexOf("applyCooldown(uuid, nextDefinition, now)");
        int effects = body.indexOf("executeEffects");
        assertTrue(stamp >= 0, "The chain path no longer stamps a cooldown at all.");
        assertTrue(effects >= 0, "The chain path no longer runs reaction effects.");
        assertTrue(stamp < effects,
                "The cooldown is stamped after the effects run. A reaction whose own effects re-enter "
                        + "the element pipeline would then find itself off cooldown and fire again "
                        + "inside a single chain step, which is unbounded recursion by another name.");
    }

    @Test
    @DisplayName("The chain path owns no cooldown arithmetic of its own")
    void chainDoesNotDuplicateCooldownLogic() throws IOException {
        String body = source(CHAIN_SRC);

        assertEquals(1, occurrences(body, "applyCooldown"),
                "The chain path must stamp cooldowns in exactly one place. Two stamps means two "
                        + "different rates depending on which branch ran.");
        assertEquals(1, occurrences(body, "isCoolingDown"),
                "The chain path must read cooldowns in exactly one place.");
        for (String forbidden : List.of("COOLDOWNS", "setCooldown", "getCooldownTicks")) {
            assertFalse(body.contains(forbidden),
                    "ChainReactionManager references " + forbidden + ", so it is doing its own "
                            + "cooldown bookkeeping. ReactionManager is the single owner of that map; a "
                            + "second copy is how the two paths drift apart.");
        }
    }

    @Test
    @DisplayName("Chains are bounded in both depth and total activations")
    void chainsAreHardBounded() throws IOException {
        String body = source(CHAIN_SRC);

        assertTrue(body.contains("maxDepth"), "The chain path no longer bounds depth.");
        assertTrue(body.contains("maxActivations"), "The chain path no longer bounds total activations.");
        assertTrue(body.contains("terminateChain"),
                "Hitting a bound must terminate the chain, not merely skip one step.");
    }

    @Test
    @DisplayName("The chain bounds fall back to the same numbers the config defaults to")
    void chainBoundsAgreeWithTheirConfigDefaults() throws IOException {
        String chain = source(CHAIN_SRC);
        String config = source(CONFIG_SRC);

        assertEquals(configDefault(config, "max_chain_depth"), inlineFallback(chain, "maxChainDepth"),
                "The inline fallback for chain depth disagrees with the config default. A world "
                        + "loaded before the config exists would then behave differently from the same "
                        + "world afterwards, which makes chain bugs unreproducible.");
        assertEquals(configDefault(config, "max_chain_activations"), inlineFallback(chain, "maxChainActivations"),
                "The inline fallback for chain activations disagrees with the config default.");
    }

    private static int configDefault(String configSource, String key) {
        Matcher matcher = Pattern.compile("defineInRange\\(\"" + Pattern.quote(key) + "\",\\s*(\\d+),")
                .matcher(configSource);
        assertTrue(matcher.find(), "ElementConfig no longer defines " + key);
        return Integer.parseInt(matcher.group(1));
    }

    private static int inlineFallback(String chainSource, String field) {
        Matcher matcher = Pattern.compile(Pattern.quote(field) + "\\.get\\(\\)\\s*:\\s*(\\d+)\\s*;")
                .matcher(chainSource);
        assertTrue(matcher.find(), "ChainReactionManager no longer carries an inline fallback for " + field);
        return Integer.parseInt(matcher.group(1));
    }

    @Test
    @DisplayName("A chain will not revisit a reaction unless the rule explicitly allows a repeat")
    void chainsHaveCycleProtection() throws IOException {
        String body = source(CHAIN_SRC);
        assertTrue(body.contains("visitedReactions"),
                "Without a visited set, an A-triggers-B-triggers-A rule pair would loop until the "
                        + "activation bound stopped it, spending the whole budget on two reactions.");
        assertTrue(Pattern.compile("isAllowRepeat\\(\\)[\\s\\S]{0,200}?visitedReactions\\.contains").matcher(body).find(),
                "The visited set must be consulted for any rule that does not opt into repeating.");
    }

    // ------------------------------------------------------------------------------------------
    // 6. Area abuse
    // ------------------------------------------------------------------------------------------

    /**
     * The four reactions with an area component, with the source names of their damage and target
     * constants. Everything is read out of the executor, so a retune shows up as a failure here.
     */
    private record Splash(String reactionId, String executor, String damageConstant, String targetConstant) {}

    private static final List<Splash> SPLASHES = List.of(
            new Splash("firestorm", "FirestormReaction", "SPREAD_DAMAGE", "SPREAD_TARGETS"),
            new Splash("overcharge", "OverchargeReaction", "DISCHARGE_DAMAGE", "DISCHARGE_TARGETS"),
            new Splash("aurora", "AuroraReaction", "ARC_DAMAGE", "MAX_ARC_TARGETS"),
            new Splash("void_current", "VoidCurrentReaction", "FORK_DAMAGE", "MAX_FORK_TARGETS"));

    /** Reads a target cap that is either a literal or a reference to the shared default. */
    private static int targetCap(String body, String executor, String name) {
        Matcher literal = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(\\d+)\\s*;").matcher(body);
        if (literal.find()) {
            return Integer.parseInt(literal.group(1));
        }
        assertTrue(Pattern.compile("int\\s+" + Pattern.quote(name)
                        + "\\s*=\\s*ReactionSplash\\.DEFAULT_MAX_TARGETS\\s*;").matcher(body).find(),
                executor + " declares " + name + " as neither a literal nor the shared "
                        + "ReactionSplash.DEFAULT_MAX_TARGETS, so its area size is no longer auditable.");
        return ReactionSplash.DEFAULT_MAX_TARGETS;
    }

    @Test
    @DisplayName("Only the shared splash helper is allowed to damage or scan for entities")
    void areaDamageHasExactlyOneImplementation() throws IOException {
        List<Path> tree = reactionSources();
        assertTrue(tree.size() >= 40,
                "The sweep found only " + tree.size() + " sources under " + REACTION_TREE + ". It is "
                        + "supposed to walk the whole reaction package; a short list means it is "
                        + "silently auditing a fraction of it again.");
        assertTrue(tree.stream().anyMatch(p -> p.getFileName().toString().equals("BloomCore.java")),
                "BloomCore must be inside the sweep. It is the reason the sweep was widened: it sat in "
                        + "entity/, outside a scan that only ever listed executor/, and kept an "
                        + "uncapped area loop the whole balance pass missed.");

        int scanners = 0;
        for (Path file : tree) {
            String name = file.getFileName().toString();
            String body = codeOnly(source(file));

            if (body.contains("getEntitiesOfClass")) {
                scanners++;
                assertEquals("ReactionSplash.java", name,
                        name + " scans for entities itself instead of going through ReactionSplash. "
                                + "Every private scan is a private target cap, a private falloff rule, "
                                + "and a place the next audit will miss.");
            }
            if (body.contains(".hurt(")) {
                assertTrue(DAMAGE_SITES.containsKey(name),
                        name + " calls hurt directly instead of declaring a damage effect or using "
                                + "ReactionSplash. Direct calls bypass the effect funnel and therefore "
                                + "bypass resistance and the damage ceiling. Allowed sites: "
                                + DAMAGE_SITES.keySet());
            }
            if (body.contains("invulnerableTime")) {
                assertEquals("ReactionEffectExecutor.java", name,
                        name + " clears vanilla invulnerability frames. Only the DIRECT_DAMAGE arm may, "
                                + "and only on the reaction's own target: zeroing frames anywhere a "
                                + "radius is involved turns that radius into a damage-per-swing "
                                + "multiplier, which is the multi-hit abuse this suite exists to block.");
            }
        }
        assertEquals(1, scanners,
                "Exactly one entity scan may exist in the reaction system, and it is the shared helper's.");

        // The allowlist must stay a record of live sites rather than decay into a set of blanket
        // exemptions for names nothing damages through any more.
        for (Map.Entry<String, String> allowed : DAMAGE_SITES.entrySet()) {
            Path file = tree.stream()
                    .filter(p -> p.getFileName().toString().equals(allowed.getKey()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Allowlisted damage site " + allowed.getKey()
                            + " no longer exists in the reaction tree. Remove it from DAMAGE_SITES "
                            + "rather than leaving an exemption for a file that is gone."));
            assertTrue(codeOnly(source(file)).contains(".hurt("),
                    allowed.getKey() + " is allowlisted as " + allowed.getValue() + " but no longer "
                            + "damages anything. Drop the exemption before something else claims it.");
        }

        // The one allowlisted site that is neither the funnel nor the splash helper damages one body
        // at a time. Said out loud, because an area scan added there would inherit its exemption.
        String states = codeOnly(source(REACTION_TREE.resolve("ReactionStateManager.java")));
        assertTrue(states.contains("class ReactionStateManager"),
                "Comment stripping must leave ReactionStateManager's code intact");
        assertFalse(states.contains("inflate("),
                "ReactionStateManager is allowlisted for single-target damage only. An inflated box "
                        + "there is an area effect wearing the periodic drip's exemption.");
        assertFalse(states.contains("getEntitiesOfClass"),
                "ReactionStateManager must not gather victims; its damage is always to the afflicted "
                        + "entity it was handed.");
    }

    @Test
    @DisplayName("Splash gathers a bounded number of targets and never the reaction's own victim")
    void splashIsCappedAndSkipsTheOrigin() throws IOException {
        String body = source(SPLASH_SRC);

        assertTrue(body.contains("e != origin"),
                "The gather filter must exclude the origin. This is the structural reason a boss "
                        + "fought alone cannot be hit twice by the same reaction, once directly and "
                        + "once by its own splash.");
        assertTrue(body.contains("subList(0, maxTargets)"),
                "The gathered list must be truncated to the cap. Sorting by distance without "
                        + "truncating just makes an unbounded hit list tidy.");
        assertTrue(ReactionSplash.DEFAULT_MAX_TARGETS > 0 && ReactionSplash.DEFAULT_MAX_TARGETS <= 4,
                "The shared target cap is " + ReactionSplash.DEFAULT_MAX_TARGETS + ". Small enough "
                        + "that a big pull does not become a big number; above zero so splash exists.");
    }

    @Test
    @DisplayName("Every area reaction caps its targets with a named constant in the auditable range")
    void areaReactionsDeclareTheirCaps() throws IOException {
        for (Splash splash : SPLASHES) {
            String body = source(executorSrc(splash.executor()));
            int cap = targetCap(body, splash.executor(), splash.targetConstant());
            assertTrue(cap >= 1 && cap <= ReactionSplash.DEFAULT_MAX_TARGETS,
                    splash.reactionId() + " caps its splash at " + cap + " targets, outside the 1 to "
                            + ReactionSplash.DEFAULT_MAX_TARGETS + " band the shared helper documents.");
            assertTrue(body.contains("ReactionSplash."),
                    splash.executor() + " no longer routes through ReactionSplash, so its cap and "
                            + "falloff are its own business again.");
        }
    }

    @Test
    @DisplayName("Splash damage is always smaller than the direct hit that produced it")
    void splashIsWeakerThanTheHit() throws IOException {
        for (Splash splash : SPLASHES) {
            String body = source(executorSrc(splash.executor()));
            float splashDamage = floatConstant(body, splash.executor(), splash.damageConstant());
            float direct = directDamage(shipped(splash.reactionId()));

            assertTrue(splashDamage < direct,
                    splash.reactionId() + " splashes for " + splashDamage + " against a direct hit of "
                            + direct + ". Bystanders must take less than the target, or standing next "
                            + "to the fight would be worse than being in it.");
            assertTrue(splashDamage <= CEILING,
                    splash.reactionId() + "'s splash of " + splashDamage + " exceeds the " + CEILING
                            + " ceiling, which applies per victim regardless of how they were hit.");
        }
    }

    @Test
    @DisplayName("Pulling more bodies buys more victims, not more damage on any one of them")
    void crowdingDoesNotConcentrateDamage() throws IOException {
        for (Splash splash : SPLASHES) {
            String body = source(executorSrc(splash.executor()));
            int cap = targetCap(body, splash.executor(), splash.targetConstant());
            float splashDamage = floatConstant(body, splash.executor(), splash.damageConstant());
            float direct = directDamage(shipped(splash.reactionId()));

            // Falloff is at most 1.0 (proved below), so this is a true upper bound on one proc.
            double totalAcrossEveryone = direct + cap * (double) splashDamage;
            double worstOnAnySingleVictim = Math.max(direct, splashDamage);

            assertTrue(worstOnAnySingleVictim <= CEILING,
                    splash.reactionId() + " can land " + worstOnAnySingleVictim + " on one victim.");
            assertTrue(totalAcrossEveryone <= CEILING * (cap + 1),
                    splash.reactionId() + " totals " + totalAcrossEveryone + " across " + (cap + 1)
                            + " bodies, which is more than the per-victim ceiling permits even at full "
                            + "occupancy. That means the splash count is not actually capped.");
            assertTrue(totalAcrossEveryone / (cap + 1) <= CEILING,
                    splash.reactionId() + " averages more than the ceiling per body.");
        }
    }

    @Test
    @DisplayName("A boss fought alone takes the direct hit and nothing else")
    void aLoneTargetTakesOnlyTheDirectHit() throws IOException {
        String splashBody = source(SPLASH_SRC);
        assertTrue(splashBody.contains("e != origin"),
                "Established above, restated here because this is the claim that matters for solo "
                        + "boss fights: with no bystanders, gather returns an empty list, so the "
                        + "splash loop never runs and the boss takes exactly the direct hit.");

        for (Splash splash : SPLASHES) {
            float direct = directDamage(shipped(splash.reactionId()));
            assertTrue(direct <= CEILING,
                    splash.reactionId() + " would land " + direct + " on a solo target.");
        }
    }

    @Test
    @DisplayName("Area reactions are not also the fastest reactions")
    void areaReactionsAreNotAlsoQuick() {
        for (Splash splash : SPLASHES) {
            Shipped reaction = shipped(splash.reactionId());
            assertTrue(reaction.cooldownTicks() >= 35,
                    splash.reactionId() + " hits several targets every " + reaction.cooldownTicks()
                            + " ticks. An area reaction on a short cooldown is the strongest thing in "
                            + "the table by total damage and must not also be the most frequent.");
        }
    }

    // ------------------------------------------------------------------------------------------
    // 7. Falloff
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Falloff never amplifies, which is what makes the burst bounds above upper bounds")
    void falloffNeverAmplifies() {
        for (double distance = 0.0; distance <= 20.0; distance += 0.25) {
            for (double radius : List.of(1.0, 4.0, 5.0, 12.0)) {
                double multiplier = RadialFalloff.multiplier(distance, radius,
                        RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.DEFAULT_CURVE);
                assertTrue(multiplier <= 1.0 + 1.0e-9,
                        "Falloff returned " + multiplier + " at distance " + distance + " in radius "
                                + radius + ". Anything above 1.0 turns a distance check into a damage "
                                + "amplifier and invalidates every splash bound in this suite.");
                assertTrue(multiplier >= 0.0,
                        "Falloff returned a negative multiplier, which would heal the victim.");
            }
        }
    }

    @Test
    @DisplayName("Falloff decreases with distance and flattens at the edge value")
    void falloffIsMonotonic() {
        double radius = 4.0;
        double previous = Double.MAX_VALUE;
        for (double distance = 0.0; distance <= radius; distance += 0.05) {
            double multiplier = RadialFalloff.multiplier(distance, radius,
                    RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.DEFAULT_CURVE);
            assertTrue(multiplier <= previous + 1.0e-9,
                    "Falloff rose from " + previous + " to " + multiplier + " at distance " + distance
                            + ". Standing further away must never be worse.");
            previous = multiplier;
        }

        assertEquals(1.0, RadialFalloff.multiplier(0.0, radius,
                RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.DEFAULT_CURVE), 1.0e-9,
                "A victim at the centre takes the full splash.");
        assertEquals(RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.multiplier(radius, radius,
                RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.DEFAULT_CURVE), 1.0e-9,
                "A victim at the rim takes the edge multiplier.");
        assertEquals(RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.multiplier(radius * 4, radius,
                RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.DEFAULT_CURVE), 1.0e-9,
                "Beyond the rim the ratio is clamped rather than extrapolated, which is what stops a "
                        + "large distance from producing a negative or runaway multiplier.");
    }

    @Test
    @DisplayName("Falloff survives degenerate inputs instead of poisoning the damage number")
    void falloffHandlesDegenerateInput() {
        assertEquals(1.0, RadialFalloff.multiplier(1.0, 0.0, 0.45, 1.0), 1.0e-9,
                "A zero radius must fall back to 1.0, not divide by zero into NaN. A NaN multiplier "
                        + "would propagate into hurt() and produce undefined damage.");
        assertEquals(1.0, RadialFalloff.multiplier(Double.NaN, 4.0, 0.45, 1.0), 1.0e-9);
        assertEquals(1.0, RadialFalloff.multiplier(1.0, Double.NaN, 0.45, 1.0), 1.0e-9);

        assertEquals(1.0, RadialFalloff.multiplier(4.0, 4.0, 5.0, 1.0), 1.0e-9,
                "An edge multiplier above 1 must clamp to 1, or configuration alone could turn "
                        + "falloff into amplification.");
        assertEquals(0.0, RadialFalloff.multiplier(4.0, 4.0, -3.0, 1.0), 1.0e-9,
                "A negative edge multiplier must clamp to 0, not invert the damage.");

        assertEquals(RadialFalloff.multiplier(2.0, 4.0, 0.45, RadialFalloff.DEFAULT_CURVE),
                RadialFalloff.multiplier(2.0, 4.0, 0.45, 0.0), 1.0e-9,
                "A non-positive curve must fall back to the default rather than making pow() return "
                        + "a constant 1.0 and disabling falloff entirely.");
    }

    // ------------------------------------------------------------------------------------------
    // 8. Boss safety
    // ------------------------------------------------------------------------------------------

    /**
     * Mirrors {@code ResistanceManager#calculateMultiplier} for the worst element a boss is not
     * outright immune to: {@code generic * reaction * resistance * vulnerability}. The equipment
     * and wind layers are 1.0 here, which is correct for a mob wearing no Duality gear and under
     * no wind debuff, and is also the player-hostile direction to assume.
     */
    private static double worstCaseReactionMultiplier(ResistanceProfile profile) {
        double base = profile.getGenericDamageMultiplier() * profile.getReactionMultiplier();
        double worst = 0.0;
        for (ResourceLocation element : ELEMENTS) {
            if (profile.isImmune(element)) {
                continue;
            }
            worst = Math.max(worst, base * profile.getResistance(element) * profile.getVulnerability(element));
        }
        return worst;
    }

    /** Rebuilds a shipped resistance profile through the same builder the loader uses. */
    private static ResistanceProfile profile(String name) throws IOException {
        JsonObject json = readJson(RESISTANCE_DIR.resolve(name + ".json"));
        ResistanceProfile.Builder builder = new ResistanceProfile.Builder();

        if (json.has("genericDamageMultiplier")) {
            builder.genericDamageMultiplier(json.get("genericDamageMultiplier").getAsFloat());
        }
        if (json.has("reactionMultiplier")) {
            builder.reactionMultiplier(json.get("reactionMultiplier").getAsFloat());
        }
        if (json.has("damageOverTimeMultiplier")) {
            builder.damageOverTimeMultiplier(json.get("damageOverTimeMultiplier").getAsFloat());
        }
        if (json.has("healingMultiplier")) {
            builder.healingMultiplier(json.get("healingMultiplier").getAsFloat());
        }
        if (json.has("elementMultipliers")) {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("elementMultipliers").entrySet()) {
                builder.resistance(new ResourceLocation(entry.getKey()), entry.getValue().getAsFloat());
            }
        }
        if (json.has("vulnerabilities")) {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("vulnerabilities").entrySet()) {
                builder.vulnerability(new ResourceLocation(entry.getKey()), entry.getValue().getAsFloat());
            }
        }
        if (json.has("immunities")) {
            for (JsonElement element : json.getAsJsonArray("immunities")) {
                builder.immunity(new ResourceLocation(element.getAsString()));
            }
        }
        if (json.has("blockedReactions")) {
            for (JsonElement element : json.getAsJsonArray("blockedReactions")) {
                builder.blacklistReaction(new ResourceLocation(element.getAsString()));
            }
        }
        return builder.build();
    }

    @Test
    @DisplayName("Every boss halves reaction damage or better before elements are considered")
    void bossesResistReactionsAtTheProfileLevel() throws IOException {
        for (String boss : BOSS_HEALTH.keySet()) {
            ResistanceProfile profile = profile(boss);
            assertTrue(profile.getReactionMultiplier() <= 0.5f,
                    boss + " takes reaction damage at " + profile.getReactionMultiplier()
                            + ". A boss fight is paced around a long health bar; a boss that takes "
                            + "full reaction damage is a boss the table can delete.");
            assertTrue(profile.getGenericDamageMultiplier() <= 1.0f,
                    boss + " amplifies incoming elemental damage generically, which multiplies with "
                            + "the reaction layer rather than tempering it.");
        }
    }

    @Test
    @DisplayName("One reaction proc is under 2 percent of a boss health bar")
    void aSingleProcBarelyDentsABoss() throws IOException {
        for (Map.Entry<String, Double> boss : BOSS_HEALTH.entrySet()) {
            ResistanceProfile profile = profile(boss.getKey());
            double perProc = CEILING * worstCaseReactionMultiplier(profile);
            double percent = perProc / boss.getValue() * 100.0;

            assertTrue(percent < 2.0,
                    boss.getKey() + " loses " + percent + " percent of its health to a single "
                            + "worst-case proc (" + perProc + " of " + boss.getValue() + "). A reaction "
                            + "is meant to be a texture on a boss fight, not a chunk of it.");
        }
    }

    @Test
    @DisplayName("Killing a boss with reactions alone needs hundreds of procs")
    void bossesCannotBeProccedDown() throws IOException {
        for (Map.Entry<String, Double> boss : BOSS_HEALTH.entrySet()) {
            ResistanceProfile profile = profile(boss.getKey());
            double perProc = CEILING * worstCaseReactionMultiplier(profile);
            assertTrue(perProc > 0.0, boss.getKey() + " takes zero reaction damage, which is a different bug.");

            double procs = boss.getValue() / perProc;
            assertTrue(procs >= 100.0,
                    boss.getKey() + " dies to " + procs + " worst-case procs. At one proc per second "
                            + "at absolute best, fewer than a hundred would mean reactions alone are a "
                            + "viable kill strategy.");
        }
    }

    @Test
    @DisplayName("Reactions alone cannot kill a boss inside two minutes")
    void reactionOnlyTimeToKillIsLong() throws IOException {
        double fastestSustained = SHIPPED.stream()
                .mapToDouble(ReactionAbuseResistanceTest::sustainedDps)
                .max().orElseThrow();

        for (Map.Entry<String, Double> boss : BOSS_HEALTH.entrySet()) {
            ResistanceProfile profile = profile(boss.getKey());
            double dps = fastestSustained * worstCaseReactionMultiplier(profile);
            assertTrue(dps > 0.0, boss.getKey() + " takes no sustained reaction damage at all.");

            double seconds = boss.getValue() / dps;
            assertTrue(seconds > 120.0,
                    boss.getKey() + " would fall in " + seconds + " seconds to the table's strongest "
                            + "sustained reaction. Two minutes is the floor: below it, standing in a "
                            + "reaction loop out-performs actually fighting.");
        }
    }

    @Test
    @DisplayName("Boss profiles are still loaded and still veto reactions outright")
    void bossProfilesRetainTheirVetoes() throws IOException {
        ResistanceProfile dragon = profile("ender_dragon");
        assertFalse(dragon.getImmunities().isEmpty(),
                "The Ender Dragon's element immunities are the coarsest boss safety there is; an "
                        + "empty set means the profile stopped loading.");
        assertFalse(dragon.getReactionBlacklist().isEmpty(),
                "The Ender Dragon's blocked-reaction list is empty, so specific reactions it is "
                        + "designed to ignore now land on it.");

        assertFalse(profile("warden").getReactionBlacklist().isEmpty(),
                "The Warden's blocked-reaction list is empty.");
        assertFalse(profile("wither").getImmunities().isEmpty(),
                "The Wither's element immunities are empty.");
    }

    @Test
    @DisplayName("A blocked reaction is refused before the chain path can smuggle it in")
    void blockedReactionsCannotArriveByChain() throws IOException {
        ResistanceProfile dragon = profile("ender_dragon");
        for (ResourceLocation blocked : dragon.getReactionBlacklist()) {
            assertTrue(dragon.isReactionBlacklisted(blocked));
        }
        assertTrue(source(CHAIN_SRC).contains("canReact"),
                "The blacklist is only worth anything if the chain path consults it too, which is "
                        + "asserted structurally above and restated here as the boss-facing reason.");
    }

    // ------------------------------------------------------------------------------------------
    // 9. The Melt carve-out
    // ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Melt keeps the amplifier hit it was explicitly exempted from losing")
    void meltKeepsItsNumber() {
        assertEquals(CEILING, directDamage(shipped("melt")), 1.0e-6,
                "Melt is the table's amplifier and was deliberately excluded from the balance pass. "
                        + "It sits at the ceiling rather than above it, so it is the hardest hit "
                        + "available without being an outlier the ceiling does not cover.");
    }

    @Test
    @DisplayName("Melt pays for its number with the slowest cooldown in the table")
    void meltPaysWithCadence() {
        Shipped melt = shipped("melt");
        int slowest = SHIPPED.stream().mapToInt(Shipped::cooldownTicks).max().orElseThrow();

        assertEquals(slowest, melt.cooldownTicks(),
                "Melt's exemption is from the damage nerf, not from the rate gate. Keeping the big "
                        + "number is only defensible while it is also the least frequent, which is "
                        + "exactly the trade the carve-out is supposed to represent.");
        assertEquals(LONGEST_COOLDOWN, melt.cooldownTicks());
    }

    @Test
    @DisplayName("Melt cannot be spammed: a full ten seconds of hitting yields four procs")
    void meltCannotBeSpammed() {
        Shipped melt = shipped("melt");

        assertEquals(1, triggersUnderContinuousSpam(melt, 10),
                "A multi-hit flurry must not stack Melt procs.");
        assertEquals(expectedTriggers(SPAM_TICKS, melt.cooldownTicks()),
                triggersUnderContinuousSpam(melt, SPAM_TICKS),
                "Melt under maximum attack speed must obey its cooldown and nothing else. This is "
                        + "the 'verify it cannot be spam-abused' half of the carve-out.");
        assertEquals(4, triggersUnderContinuousSpam(melt, SPAM_TICKS),
                "Ten seconds of hitting every tick buys four Melts, which is 24 total damage, less "
                        + "than four diamond sword swings.");
    }

    @Test
    @DisplayName("Melt has no area component and did not grow one")
    void meltIsSingleTarget() throws IOException {
        String body = source(executorSrc("MeltReaction"));

        for (String forbidden : List.of("ReactionSplash", "getEntitiesOfClass", ".hurt(", "inflate(")) {
            assertFalse(body.contains(forbidden),
                    "MeltReaction references " + forbidden + ". Melt is exempt from the damage nerf "
                            + "on the understanding that it is a single hit on a single target; the "
                            + "ceiling-level number plus an area component would be a new outlier.");
        }
    }

    @Test
    @DisplayName("Melt's exemption is documented in the executor, not just in a test")
    void meltsExemptionIsWrittenDown() throws IOException {
        assertTrue(source(executorSrc("MeltReaction")).contains("deliberately untouched by the reaction balance pass"),
                "The next person to sweep the table for outliers will find Melt sitting at the "
                        + "ceiling and reach for it. The reason it is allowed to be there has to live "
                        + "next to the number.");
    }

    @Test
    @DisplayName("Melt is the hardest hit but not the highest sustained damage")
    void meltIsNotTheDpsLeader() {
        Shipped melt = shipped("melt");
        double meltDps = sustainedDps(melt);
        double highest = SHIPPED.stream()
                .mapToDouble(ReactionAbuseResistanceTest::sustainedDps)
                .max().orElseThrow();

        assertTrue(meltDps < highest,
                "Melt sustains " + meltDps + " damage per second against a table maximum of " + highest
                        + ". Its big number is bought with cadence rather than handed over: over any "
                        + "real stretch of combat, faster and weaker reactions out-damage it. That is "
                        + "what makes preserving the 2x amplifier safe.");
    }

    @Test
    @DisplayName("Melt keeps Fire on the target, which is why its cooldown has to be the longest")
    void meltPreservesFireAndIsPricedForIt() {
        Shipped melt = shipped("melt");

        assertTrue(melt.preservesAnElement(),
                "Melt leaves one element behind by design; if that changed, its cooldown could be "
                        + "revisited and this pricing argument would no longer apply.");
        assertTrue(melt.cooldownTicks() >= PRESERVING_FLOOR,
                "Melt is the element-preserving rule's most important case: a surviving element plus "
                        + "the table's hardest hit is the cheapest strong loop available.");
    }
}
