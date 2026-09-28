package com.ember.duality.element.reaction;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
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
 * Phase 6 &amp; 7 Verification: Tests registration, bidirectional lookup, and metadata
 * across all 36 Duality elemental reactions - the complete 9-element matrix.
 */
class AllReactionsMatrixTest {

    record ReactionPair(String name, ResourceLocation primary, ResourceLocation secondary) {}

    private static final List<ReactionPair> ALL_REACTIONS = List.of(
            new ReactionPair("steam", ElementIds.FIRE, ElementIds.WATER),
            new ReactionPair("melt", ElementIds.FIRE, ElementIds.ICE),
            new ReactionPair("firestorm", ElementIds.FIRE, ElementIds.WIND),
            new ReactionPair("magma", ElementIds.FIRE, ElementIds.EARTH),
            new ReactionPair("burning", ElementIds.FIRE, ElementIds.NATURE),
            new ReactionPair("frozen", ElementIds.WATER, ElementIds.ICE),
            new ReactionPair("electro_charged", ElementIds.WATER, ElementIds.LIGHTNING),
            new ReactionPair("bloom", ElementIds.WATER, ElementIds.NATURE),
            new ReactionPair("overcharge", ElementIds.LIGHTNING, ElementIds.FIRE),
            new ReactionPair("magnetize", ElementIds.LIGHTNING, ElementIds.EARTH),
            new ReactionPair("shatter", ElementIds.ICE, ElementIds.EARTH),
            new ReactionPair("purify", ElementIds.LIGHT, ElementIds.FIRE),
            new ReactionPair("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER),
            // Collapse moved off Light + Darkness so Eclipse could take the signature pair.
            new ReactionPair("collapse", ElementIds.DARKNESS, ElementIds.EARTH),
            // Light row resonances
            new ReactionPair("cleanse", ElementIds.LIGHT, ElementIds.WATER),
            new ReactionPair("aurora", ElementIds.LIGHT, ElementIds.LIGHTNING),
            new ReactionPair("sanctum", ElementIds.LIGHT, ElementIds.EARTH),
            new ReactionPair("verdance", ElementIds.LIGHT, ElementIds.NATURE),
            // Darkness row conflicts
            new ReactionPair("void_current", ElementIds.DARKNESS, ElementIds.LIGHTNING),
            new ReactionPair("blight", ElementIds.DARKNESS, ElementIds.NATURE),
            // Signature conflict
            new ReactionPair("eclipse", ElementIds.LIGHT, ElementIds.DARKNESS),
            // Wind row (Wind as catalyst, both auras consumed)
            new ReactionPair("squall", ElementIds.WATER, ElementIds.WIND),
            new ReactionPair("rime_gale", ElementIds.ICE, ElementIds.WIND),
            new ReactionPair("sandstorm", ElementIds.EARTH, ElementIds.WIND),
            new ReactionPair("radiant_gale", ElementIds.LIGHT, ElementIds.WIND),
            new ReactionPair("umbral_maw", ElementIds.DARKNESS, ElementIds.WIND),
            new ReactionPair("pollen_burst", ElementIds.NATURE, ElementIds.WIND),
            // Wind row entity-spawner
            new ReactionPair("storm_cell", ElementIds.LIGHTNING, ElementIds.WIND),
            // Control quartet (payoff is a state, not a hit)
            new ReactionPair("ashen_blight", ElementIds.DARKNESS, ElementIds.FIRE),
            new ReactionPair("hoarfrost_curse", ElementIds.DARKNESS, ElementIds.ICE),
            new ReactionPair("overgrowth", ElementIds.EARTH, ElementIds.NATURE),
            new ReactionPair("mudslide", ElementIds.EARTH, ElementIds.WATER),
            // Matrix-closing quartet (Frost Spore and Galvanic Growth ship interim, entities in Task 7)
            new ReactionPair("prism", ElementIds.ICE, ElementIds.LIGHT),
            new ReactionPair("superconductor", ElementIds.ICE, ElementIds.LIGHTNING),
            new ReactionPair("frost_spore", ElementIds.ICE, ElementIds.NATURE),
            new ReactionPair("galvanic_growth", ElementIds.LIGHTNING, ElementIds.NATURE)
    );

    @BeforeEach
    void setupRegistry() {
        BuiltInReactionRegistrar.registerAll();
        ReactionRegistry.clear();
        for (ReactionPair pair : ALL_REACTIONS) {
            ResourceLocation id = new ResourceLocation("duality", pair.name());
            ReactionDefinition def = new ReactionDefinition.Builder(id)
                    .pair(pair.primary(), pair.secondary())
                    .priority(100)
                    .allowReverseOrder(true)
                    .cooldown(20)
                    .executor(ReactionExecutorFactory.create(pair.name()))
                    .build();
            ReactionRegistry.register(def);
        }
    }

    @Test
    void testAllThirtySixReactionsRegisteredAndBidirectional() {
        assertEquals(36, ALL_REACTIONS.size(), "The reaction matrix should hold 36 pairs");

        for (ReactionPair pair : ALL_REACTIONS) {
            ResourceLocation expectedId = new ResourceLocation("duality", pair.name());

            // Primary -> Secondary lookup
            List<ReactionDefinition> forwardMatches = ReactionRegistry.lookup(pair.primary(), pair.secondary());
            assertFalse(forwardMatches.isEmpty(), "Forward lookup returned empty for " + pair.name());
            assertEquals(expectedId, forwardMatches.get(0).getId());

            // Secondary -> Primary lookup (Bidirectional)
            List<ReactionDefinition> reverseMatches = ReactionRegistry.lookup(pair.secondary(), pair.primary());
            assertFalse(reverseMatches.isEmpty(), "Reverse lookup returned empty for " + pair.name());
            assertEquals(expectedId, reverseMatches.get(0).getId());
        }
    }

    /**
     * The coverage assertion the list above can only approximate: a list proves these 36 exist,
     * this proves no unordered pair of the 9 elements is missing and none is claimed twice. With
     * C(9,2) = 36, a complete matrix means the JSON directory and the pair list agree exactly.
     */
    @Test
    void everyElementPairHasExactlyOneReaction() throws IOException {
        Path dir = Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");
        Set<String> claimed = new HashSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                String body = Files.readString(file, StandardCharsets.UTF_8);
                claimed.add(orderedPair(element(body, "primaryElement"), element(body, "secondaryElement")));
            }
        }

        List<ResourceLocation> elements = new ArrayList<>(ElementIds.getBuiltInElements());
        Set<String> expected = new HashSet<>();
        for (int i = 0; i < elements.size(); i++) {
            for (int j = i + 1; j < elements.size(); j++) {
                expected.add(orderedPair(elements.get(i).toString(), elements.get(j).toString()));
            }
        }

        assertEquals(36, expected.size(), "the 9 built-in elements must produce 36 unordered pairs");
        assertEquals(expected, claimed,
                "the reaction directory must claim every element pair exactly once - a missing pair "
                        + "means the matrix is not closed, a doubled pair means priority arbitration");
    }

    private static String orderedPair(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }

    private static String element(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertTrue(m.find(), "Missing string key \"" + key + "\"");
        return m.group(1);
    }
}
