package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.AbyssalDecayReaction;
import com.ember.duality.element.reaction.executor.AshenBlightReaction;
import com.ember.duality.element.reaction.executor.AuroraReaction;
import com.ember.duality.element.reaction.executor.BlightReaction;
import com.ember.duality.element.reaction.executor.CleanseReaction;
import com.ember.duality.element.reaction.executor.CollapseReaction;
import com.ember.duality.element.reaction.executor.EclipseReaction;
import com.ember.duality.element.reaction.executor.HoarfrostCurseReaction;
import com.ember.duality.element.reaction.executor.MudslideReaction;
import com.ember.duality.element.reaction.executor.OvergrowthReaction;
import com.ember.duality.element.reaction.executor.PollenBurstReaction;
import com.ember.duality.element.reaction.executor.PurifyReaction;
import com.ember.duality.element.reaction.executor.RadiantGaleReaction;
import com.ember.duality.element.reaction.executor.RimeGaleReaction;
import com.ember.duality.element.reaction.executor.SanctumReaction;
import com.ember.duality.element.reaction.executor.SandstormReaction;
import com.ember.duality.element.reaction.executor.SquallReaction;
import com.ember.duality.element.reaction.executor.StormCellReaction;
import com.ember.duality.element.reaction.executor.UmbralMawReaction;
import com.ember.duality.element.reaction.executor.VerdanceReaction;
import com.ember.duality.element.reaction.executor.VoidCurrentReaction;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Asserts the Light / Darkness alignment taxonomy as a <em>rule</em>, not as a file inventory.
 *
 * <p>Same alignment is a RESONANCE: the signature aura survives and the partner is consumed.
 * Cross alignment is a CONFLICT: both auras are consumed.
 *
 * <p>The critical invariant here is that consumption is decided in <em>two</em> places.
 * {@code ReactionManager} computes {@code shouldRemovePrimary = result.consumePrimary() ||
 * reaction.isRemovePrimary()}, so an executor can only ever <em>add</em> consumption. A resonance
 * therefore needs {@code "removePrimary": false} in its JSON <em>and</em> {@code consumePrimary ==
 * false} from its executor. Checking only one half would pass here while the Legendary aura was
 * silently eaten in game, so both halves are asserted together.
 */
class ReactionAlignmentTaxonomyTest {

    private static final Path REACTIONS =
            Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");

    private static final int EXPECTED_REACTION_COUNT = 36;

    /** Light-row resonance: Light is the declared primary and always survives. */
    record Resonance(String id, ResourceLocation partner, ReactionExecutor executor) {}

    private static final List<Resonance> RESONANCES = List.of(
            new Resonance("cleanse", ElementIds.WATER, CleanseReaction.INSTANCE),
            new Resonance("aurora", ElementIds.LIGHTNING, AuroraReaction.INSTANCE),
            new Resonance("sanctum", ElementIds.EARTH, SanctumReaction.INSTANCE),
            new Resonance("verdance", ElementIds.NATURE, VerdanceReaction.INSTANCE)
    );

    /** Cross-alignment conflict: both participating auras are consumed. */
    record Conflict(String id, ResourceLocation primary, ResourceLocation secondary, ReactionExecutor executor) {}

    private static final List<Conflict> CONFLICTS = List.of(
            new Conflict("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER, AbyssalDecayReaction.INSTANCE),
            new Conflict("void_current", ElementIds.DARKNESS, ElementIds.LIGHTNING, VoidCurrentReaction.INSTANCE),
            new Conflict("collapse", ElementIds.DARKNESS, ElementIds.EARTH, CollapseReaction.INSTANCE),
            new Conflict("blight", ElementIds.DARKNESS, ElementIds.NATURE, BlightReaction.INSTANCE),
            new Conflict("eclipse", ElementIds.LIGHT, ElementIds.DARKNESS, EclipseReaction.INSTANCE),
            new Conflict("purify", ElementIds.LIGHT, ElementIds.FIRE, PurifyReaction.INSTANCE)
    );

    /** Wind-catalyst gale: the element is the declared primary, Wind arrives as the catalyst, both are consumed. */
    record Gale(String id, ResourceLocation primary, ReactionExecutor executor) {}

    private static final List<Gale> GALES = List.of(
            new Gale("squall", ElementIds.WATER, SquallReaction.INSTANCE),
            new Gale("rime_gale", ElementIds.ICE, RimeGaleReaction.INSTANCE),
            new Gale("sandstorm", ElementIds.EARTH, SandstormReaction.INSTANCE),
            new Gale("radiant_gale", ElementIds.LIGHT, RadiantGaleReaction.INSTANCE),
            new Gale("umbral_maw", ElementIds.DARKNESS, UmbralMawReaction.INSTANCE),
            new Gale("pollen_burst", ElementIds.NATURE, PollenBurstReaction.INSTANCE),
            new Gale("storm_cell", ElementIds.LIGHTNING, StormCellReaction.INSTANCE)
    );

    /**
     * Control quartet: non-Wind pairs whose payoff is a state (wither, curse, root, mud), not a
     * hit. Both auras are consumed, like a conflict - but these never join the CONFLICTS list,
     * because that list's damage band (3.5-4.0) is what keeps the conflict row honest.
     */
    record Curse(String id, ResourceLocation primary, ResourceLocation secondary, ReactionExecutor executor) {}

    private static final List<Curse> CURSES = List.of(
            new Curse("ashen_blight", ElementIds.DARKNESS, ElementIds.FIRE, AshenBlightReaction.INSTANCE),
            new Curse("hoarfrost_curse", ElementIds.DARKNESS, ElementIds.ICE, HoarfrostCurseReaction.INSTANCE),
            new Curse("overgrowth", ElementIds.EARTH, ElementIds.NATURE, OvergrowthReaction.INSTANCE),
            new Curse("mudslide", ElementIds.EARTH, ElementIds.WATER, MudslideReaction.INSTANCE)
    );

    // ------------------------------------------------------------------
    // Resonance rule
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Resonance: the Light aura survives and the partner is consumed - in BOTH places")
    void resonancePreservesLightInJsonAndExecutor() throws IOException {
        for (Resonance res : RESONANCES) {
            // Executor half.
            ReactionResult forward = res.executor().execute(context(ElementIds.LIGHT, res.partner()));
            assertTrue(forward.triggered(), res.id() + " must trigger");
            assertFalse(forward.consumePrimary(),
                    res.id() + ": Light must NOT be consumed by the executor (resonance)");
            assertTrue(forward.consumeSecondary(),
                    res.id() + ": the partner aura must be consumed by the executor");

            // Order independence: primary/secondary resolve against the reaction's declared
            // primaryElement, never against which aura happened to arrive first.
            ReactionResult reverse = res.executor().execute(context(res.partner(), ElementIds.LIGHT));
            assertEquals(forward.consumePrimary(), reverse.consumePrimary(),
                    res.id() + ": consumption must not depend on application order");
            assertEquals(forward.consumeSecondary(), reverse.consumeSecondary(),
                    res.id() + ": consumption must not depend on application order");

            // JSON half. Both halves are OR'd, so this is the one that actually protects Light.
            String body = json(res.id());
            assertFalse(flag(body, "removePrimary"),
                    res.id() + ".json must declare \"removePrimary\": false or Light is consumed anyway");
            assertTrue(flag(body, "removeSecondary"),
                    res.id() + ".json must declare \"removeSecondary\": true");
        }
    }

    @Test
    @DisplayName("Resonance: every Light-row definition declares duality:light as its primary element")
    void resonanceDeclaresLightAsPrimary() throws IOException {
        for (Resonance res : RESONANCES) {
            String body = json(res.id());
            assertEquals(ElementIds.LIGHT.toString(), element(body, "primaryElement"),
                    res.id() + " must declare Light as primary - that is what makes survival order-independent");
            assertEquals(res.partner().toString(), element(body, "secondaryElement"),
                    res.id() + " is paired with the wrong partner element");
            assertTrue(flag(body, "allowReverseOrder"), res.id() + " must be reachable in reverse order");
        }
    }

    @Test
    @DisplayName("Resonance damage band: 2.0 - 3.0, except Cleanse which deals none")
    void resonanceDamageStaysInBand() {
        for (Resonance res : RESONANCES) {
            float dmg = damageOf(res.executor().execute(context(ElementIds.LIGHT, res.partner())));
            if (res.id().equals("cleanse")) {
                // Cleanse is the one supportive entry on the Light row: it strips the
                // healing-denial states and escalates Light. It shipped emitting a 4.0
                // DIRECT_DAMAGE effect as well, so cleansing a target cost that target four
                // health - the reported bug. A band floor here is what let that ship, so
                // Cleanse is now pinned at zero instead of banded. See CleanseReactionTest.
                assertEquals(0.0f, dmg, 0.001f,
                        "cleanse is supportive and must deal no reaction damage");
            } else {
                assertTrue(dmg >= 2.0f && dmg <= 3.0f,
                        res.id() + " resonance damage " + dmg + " is outside the 2.0-3.0 band");
            }
        }
    }

    // ------------------------------------------------------------------
    // Conflict rule
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Conflict: both participating auras are consumed - in BOTH places")
    void conflictConsumesBothAurasInJsonAndExecutor() throws IOException {
        for (Conflict con : CONFLICTS) {
            ReactionResult result = con.executor().execute(context(con.primary(), con.secondary()));
            assertTrue(result.triggered(), con.id() + " must trigger");
            assertTrue(result.consumePrimary(), con.id() + ": the primary aura must be consumed");
            assertTrue(result.consumeSecondary(), con.id() + ": the secondary aura must be consumed");
            assertFalse(result.cancelIncoming(), con.id() + " must not cancel the incoming application");

            String body = json(con.id());
            assertTrue(flag(body, "removePrimary"), con.id() + ".json must declare \"removePrimary\": true");
            assertTrue(flag(body, "removeSecondary"), con.id() + ".json must declare \"removeSecondary\": true");
        }
    }

    @Test
    @DisplayName("Conflict: the Darkness row declares duality:darkness as its primary element")
    void darknessRowDeclaresDarknessAsPrimary() throws IOException {
        for (Conflict con : CONFLICTS) {
            if (!ElementIds.DARKNESS.equals(con.primary())) continue;
            String body = json(con.id());
            assertEquals(ElementIds.DARKNESS.toString(), element(body, "primaryElement"),
                    con.id() + " must declare Darkness as primary");
            assertEquals(con.secondary().toString(), element(body, "secondaryElement"),
                    con.id() + " is paired with the wrong partner element");
        }
    }

    @Test
    @DisplayName("Conflict damage band: 3.5 - 4.0, with Collapse and Eclipse at their own 6.0")
    void conflictDamageStaysInBand() {
        for (Conflict con : CONFLICTS) {
            float dmg = damageOf(con.executor().execute(context(con.primary(), con.secondary())));
            if (con.id().equals("collapse") || con.id().equals("eclipse")) {
                // Both are signature-weight bursts. Eclipse inherits whatever the Light + Darkness
                // pair delivered as Collapse, so the re-pair does not nerf that matchup. The pair
                // moved 12.0 -> 6.0 in the balance pass; ReactionDamageBalanceTest owns the figure.
                assertEquals(6.0f, dmg, 0.01f, con.id() + " must deal its signature 6.0");
            } else {
                assertTrue(dmg >= 3.5f && dmg <= 4.0f,
                        con.id() + " conflict damage " + dmg + " is outside the 3.5-4.0 band");
            }
        }
    }

    // ------------------------------------------------------------------
    // Gale rule
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Gale: Wind arrives as the catalyst and both auras are consumed - in BOTH places")
    void galeReactionsConsumeBothAurasInJsonAndExecutor() throws IOException {
        for (Gale gale : GALES) {
            ReactionResult result = gale.executor().execute(context(gale.primary(), ElementIds.WIND));
            assertTrue(result.triggered(), gale.id() + " must trigger");
            assertTrue(result.consumePrimary(), gale.id() + ": the primary aura must be consumed");
            assertTrue(result.consumeSecondary(), gale.id() + ": the Wind catalyst must be consumed");
            assertFalse(result.cancelIncoming(), gale.id() + " must not cancel the incoming application");

            String body = json(gale.id());
            assertTrue(flag(body, "removePrimary"), gale.id() + ".json must declare \"removePrimary\": true");
            assertTrue(flag(body, "removeSecondary"), gale.id() + ".json must declare \"removeSecondary\": true");
        }
    }

    @Test
    @DisplayName("Gale: the element is the declared primary, so Wind is never the surviving aura")
    void galeReactionsDeclareTheElementAsPrimary() throws IOException {
        for (Gale gale : GALES) {
            String body = json(gale.id());
            assertEquals(gale.primary().toString(), element(body, "primaryElement"),
                    gale.id() + " must declare the non-Wind element as primary");
            assertEquals(ElementIds.WIND.toString(), element(body, "secondaryElement"),
                    gale.id() + " is paired with the wrong partner element");
            assertTrue(flag(body, "allowReverseOrder"), gale.id() + " must be reachable in reverse order");
        }
    }

    @Test
    @DisplayName("Gale damage band: Sandstorm chips 2.0, every other gale deals none")
    void galeDamageStaysInBand() {
        for (Gale gale : GALES) {
            float dmg = damageOf(gale.executor().execute(context(gale.primary(), ElementIds.WIND)));
            if (gale.id().equals("sandstorm")) {
                assertEquals(2.0f, dmg, 0.01f, "sandstorm must deal its 2.0 chip");
            } else {
                assertEquals(0.0f, dmg, 0.001f,
                        gale.id() + " is control-shaped and must deal no reaction damage");
            }
        }
    }

    // ------------------------------------------------------------------
    // Curse rule
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Curse: both auras are consumed and the payoff is a state, not a hit - in BOTH places")
    void curseReactionsConsumeBothAurasInJsonAndExecutor() throws IOException {
        for (Curse curse : CURSES) {
            ReactionResult result = curse.executor().execute(context(curse.primary(), curse.secondary()));
            assertTrue(result.triggered(), curse.id() + " must trigger");
            assertTrue(result.consumePrimary(), curse.id() + ": the primary aura must be consumed");
            assertTrue(result.consumeSecondary(), curse.id() + ": the secondary aura must be consumed");
            assertFalse(result.cancelIncoming(), curse.id() + " must not cancel the incoming application");

            String body = json(curse.id());
            assertTrue(flag(body, "removePrimary"), curse.id() + ".json must declare \"removePrimary\": true");
            assertTrue(flag(body, "removeSecondary"), curse.id() + ".json must declare \"removeSecondary\": true");
        }
    }

    @Test
    @DisplayName("Curse: the JSON pair matches the shipped pair")
    void curseReactionsDeclareTheirPairs() throws IOException {
        for (Curse curse : CURSES) {
            String body = json(curse.id());
            assertEquals(curse.primary().toString(), element(body, "primaryElement"),
                    curse.id() + " must declare " + curse.primary() + " as primary");
            assertEquals(curse.secondary().toString(), element(body, "secondaryElement"),
                    curse.id() + " is paired with the wrong partner element");
            assertTrue(flag(body, "allowReverseOrder"), curse.id() + " must be reachable in reverse order");
        }
    }

    @Test
    @DisplayName("Curse damage band: every control reaction deals none")
    void curseDamageStaysInBand() {
        for (Curse curse : CURSES) {
            float dmg = damageOf(curse.executor().execute(context(curse.primary(), curse.secondary())));
            assertEquals(0.0f, dmg, 0.001f,
                    curse.id() + " is control-shaped and must deal no reaction damage");
        }
    }

    // ------------------------------------------------------------------
    // Shipped content that must not drift
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Regression: Purify is still Light + Fire, and Collapse moved to Darkness + Earth")
    void shippedPairAssignmentsAreCorrect() throws IOException {
        String purify = json("purify");
        assertEquals(ElementIds.LIGHT.toString(), element(purify, "primaryElement"));
        assertEquals(ElementIds.FIRE.toString(), element(purify, "secondaryElement"),
                "Purify semantics were not to be repurposed: it stays Light + Fire");

        String collapse = json("collapse");
        assertEquals(ElementIds.DARKNESS.toString(), element(collapse, "primaryElement"));
        assertEquals(ElementIds.EARTH.toString(), element(collapse, "secondaryElement"));

        String eclipse = json("eclipse");
        assertEquals(ElementIds.LIGHT.toString(), element(eclipse, "primaryElement"));
        assertEquals(ElementIds.DARKNESS.toString(), element(eclipse, "secondaryElement"));

        String decay = json("abyssal_decay");
        assertEquals(ElementIds.DARKNESS.toString(), element(decay, "primaryElement"));
        assertEquals(ElementIds.WATER.toString(), element(decay, "secondaryElement"));
    }

    // ------------------------------------------------------------------
    // Matrix-wide properties
    // ------------------------------------------------------------------

    @Test
    @DisplayName("All 36 pairs are unique in both directions, which keeps priority inert")
    void allPairsAreUniqueInBothDirections() throws IOException {
        List<String[]> pairs = allPairs();
        assertEquals(EXPECTED_REACTION_COUNT, pairs.size(),
                "Expected exactly " + EXPECTED_REACTION_COUNT + " reaction definitions on disk");

        Set<String> seen = new HashSet<>();
        for (String[] pair : pairs) {
            String a = pair[1];
            String b = pair[2];
            String unordered = a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
            assertTrue(seen.add(unordered),
                    "Duplicate element pair " + unordered + " (from " + pair[0] + ") - "
                            + "duplicate pairs would make priority arbitrate and could shadow a reaction");
            assertNotEquals(a, b, pair[0] + " must not be a self-reaction");
        }
    }

    @Test
    @DisplayName("Every registered pair resolves to the same single definition in both orders")
    void everyPairIsReachableInBothOrders() throws IOException {
        BuiltInReactionRegistrar.registerAll();
        ReactionRegistry.clear();

        List<String[]> pairs = allPairs();
        for (String[] pair : pairs) {
            ResourceLocation id = new ResourceLocation("duality", pair[0]);
            ReactionDefinition def = new ReactionDefinition.Builder(id)
                    .pair(new ResourceLocation(pair[1]), new ResourceLocation(pair[2]))
                    .priority(100)
                    .allowReverseOrder(true)
                    .cooldown(0)
                    // Resolving the executor also proves every executorType on disk is registered,
                    // which is exactly what ReactionValidator would otherwise reject at load.
                    .executor(ReactionExecutorFactory.create(pair[3]))
                    .build();
            ReactionRegistry.register(def);
        }

        for (String[] pair : pairs) {
            ResourceLocation expected = new ResourceLocation("duality", pair[0]);
            ResourceLocation a = new ResourceLocation(pair[1]);
            ResourceLocation b = new ResourceLocation(pair[2]);

            List<ReactionDefinition> forward = ReactionRegistry.lookup(a, b);
            assertEquals(1, forward.size(), "Forward lookup for " + pair[0] + " must match exactly one definition");
            assertEquals(expected, forward.get(0).getId());

            List<ReactionDefinition> reverse = ReactionRegistry.lookup(b, a);
            assertEquals(1, reverse.size(), "Reverse lookup for " + pair[0] + " must match exactly one definition");
            assertEquals(expected, reverse.get(0).getId());
        }
    }

    @Test
    @DisplayName("Two-Aura Limit: every taxonomy context holds exactly one pre-existing non-Wind aura")
    void contextsRespectTheTwoAuraLimit() {
        // Applying a third non-Wind aura wipes both existing ones instead of reacting, so a test
        // that seeded two would pass for the wrong reason. Wind is the exempt catalyst and is
        // deliberately absent from every context built here.
        List<ResourceLocation[]> setups = new ArrayList<>();
        for (Resonance res : RESONANCES) setups.add(new ResourceLocation[]{ElementIds.LIGHT, res.partner()});
        for (Conflict con : CONFLICTS) setups.add(new ResourceLocation[]{con.primary(), con.secondary()});
        for (Curse curse : CURSES) setups.add(new ResourceLocation[]{curse.primary(), curse.secondary()});

        for (ResourceLocation[] setup : setups) {
            ReactionContext ctx = context(setup[0], setup[1]);
            assertEquals(1, ctx.storage().size(),
                    "Exactly one aura may pre-exist, or the third-aura reset path is exercised instead");
            assertTrue(ctx.storage().hasAffliction(setup[0]));
            assertNotEquals(ElementIds.WIND, setup[0], "Wind is a catalyst and must not seed a reaction context");
            assertNotEquals(ElementIds.WIND, setup[1], "Wind is a catalyst and must not seed a reaction context");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Builds a context with {@code existing} already on the target and {@code incoming} arriving.
     * The entity is deliberately {@code null}, matching the other reaction suites: every executor
     * must null-guard its imperative block.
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

    private static float damageOf(ReactionResult result) {
        return result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst()
                .orElse(0.0f);
    }

    /** Returns {@code [id, primaryElement, secondaryElement, executorType]} for every reaction on disk. */
    private static List<String[]> allPairs() throws IOException {
        List<String[]> pairs = new ArrayList<>();
        try (Stream<Path> files = Files.list(REACTIONS)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString();
                String id = name.substring(0, name.length() - ".json".length());
                String body = Files.readString(file, StandardCharsets.UTF_8);
                pairs.add(new String[]{
                        id,
                        element(body, "primaryElement"),
                        element(body, "secondaryElement"),
                        element(body, "executorType")
                });
            }
        }
        return pairs;
    }

    private static String json(String id) throws IOException {
        Path file = REACTIONS.resolve(id + ".json");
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
}
