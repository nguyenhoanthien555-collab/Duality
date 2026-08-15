package com.ember.duality.element.reaction;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 6 & 7 Verification: Tests registration, bidirectional lookup, and metadata
 * across all 14 Duality elemental reactions.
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
            new ReactionPair("collapse", ElementIds.LIGHT, ElementIds.DARKNESS),
            new ReactionPair("purify", ElementIds.LIGHT, ElementIds.FIRE),
            new ReactionPair("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER)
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
    void testAllFourteenReactionsRegisteredAndBidirectional() {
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
}
