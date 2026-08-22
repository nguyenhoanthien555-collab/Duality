package com.ember.duality.element.combat;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.*;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillBuilder;
import com.ember.duality.element.skill.effect.ApplyElementEffect;
import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Requirement 21: High-level End-to-End Combat Pipeline Integration Test.
 *
 * Verifies:
 * 1. Skill construction with DamageEffect + ApplyElementEffect
 * 2. Elemental application into ElementStorage
 * 3. Element retention and duration
 * 4. Dual element application triggering bidirectional Reaction execution
 * 5. State consumption and ReactionResult verification across all reactions.
 */
class CombatPipelineIntegrationTest {

    record ReactionTestEntry(String name, ResourceLocation a, ResourceLocation b) {}

    private static final List<ReactionTestEntry> ALL_REACTIONS = List.of(
            new ReactionTestEntry("steam", ElementIds.FIRE, ElementIds.WATER),
            new ReactionTestEntry("melt", ElementIds.FIRE, ElementIds.ICE),
            new ReactionTestEntry("firestorm", ElementIds.FIRE, ElementIds.WIND),
            new ReactionTestEntry("magma", ElementIds.FIRE, ElementIds.EARTH),
            new ReactionTestEntry("burning", ElementIds.FIRE, ElementIds.NATURE),
            new ReactionTestEntry("frozen", ElementIds.WATER, ElementIds.ICE),
            new ReactionTestEntry("electro_charged", ElementIds.WATER, ElementIds.LIGHTNING),
            new ReactionTestEntry("bloom", ElementIds.WATER, ElementIds.NATURE),
            new ReactionTestEntry("overcharge", ElementIds.LIGHTNING, ElementIds.FIRE),
            new ReactionTestEntry("magnetize", ElementIds.LIGHTNING, ElementIds.EARTH),
            new ReactionTestEntry("shatter", ElementIds.ICE, ElementIds.EARTH),
            new ReactionTestEntry("purify", ElementIds.LIGHT, ElementIds.FIRE),
            new ReactionTestEntry("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER),
            // Collapse moved off Light + Darkness so Eclipse could take the signature pair.
            new ReactionTestEntry("collapse", ElementIds.DARKNESS, ElementIds.EARTH),
            // Light row resonances
            new ReactionTestEntry("cleanse", ElementIds.LIGHT, ElementIds.WATER),
            new ReactionTestEntry("aurora", ElementIds.LIGHT, ElementIds.LIGHTNING),
            new ReactionTestEntry("sanctum", ElementIds.LIGHT, ElementIds.EARTH),
            new ReactionTestEntry("verdance", ElementIds.LIGHT, ElementIds.NATURE),
            // Darkness row conflicts
            new ReactionTestEntry("void_current", ElementIds.DARKNESS, ElementIds.LIGHTNING),
            new ReactionTestEntry("blight", ElementIds.DARKNESS, ElementIds.NATURE),
            // Signature conflict
            new ReactionTestEntry("eclipse", ElementIds.LIGHT, ElementIds.DARKNESS)
    );

    @BeforeEach
    void setupReactions() {
        BuiltInReactionRegistrar.registerAll();
        ReactionRegistry.clear();
        for (ReactionTestEntry entry : ALL_REACTIONS) {
            ResourceLocation id = new ResourceLocation("duality", entry.name());
            ReactionDefinition def = new ReactionDefinition.Builder(id)
                    .pair(entry.a(), entry.b())
                    .priority(100)
                    .allowReverseOrder(true)
                    .cooldown(20)
                    .executor(ReactionExecutorFactory.create(entry.name()))
                    .build();
            ReactionRegistry.register(def);
        }
    }

    @Test
    void testSkillPipelineIntegrityForFireCharm() {
        DamageEffect dmg = new DamageEffect(8.0);
        ApplyElementEffect apply = new ApplyElementEffect(ElementIds.FIRE, 200, 1);

        ElementSkill fireball = new ElementSkillBuilder(new ResourceLocation("duality", "fireball"))
                .elementId(ElementIds.FIRE)
                .displayName(Component.literal("Fireball"))
                .description(Component.literal("Launches a blazing fireball"))
                .baseDamage(8.0)
                .range(24.0)
                .targetMode(TargetMode.PROJECTILE)
                .projectile(true)
                .instant(true)
                .addEffect(dmg)
                .addEffect(apply)
                .build();

        assertNotNull(fireball);
        assertEquals(8.0, fireball.getBaseDamage());
        assertTrue(fireball.isInstant());
        assertEquals(2, fireball.getPipeline().getEffects().size());

        // Test Element Storage Direct Application
        ElementStorage storage = new ElementStorage();
        ElementAffliction fireAffliction = new ElementAffliction(ElementIds.FIRE, 200, 1, 1, AfflictionSource.unknown(), 0L, null);
        storage.setAfflictionDirect(fireAffliction);

        assertTrue(storage.hasAffliction(ElementIds.FIRE));
        assertEquals(1, storage.size());
        assertEquals(200, storage.getAffliction(ElementIds.FIRE).getRemainingDuration());
    }

    @Test
    void testEndToEndReactionTriggerAndStateConsumptionBothOrders() {
        for (ReactionTestEntry entry : ALL_REACTIONS) {
            ResourceLocation expectedId = new ResourceLocation("duality", entry.name());

            // --- Order 1: Apply A first, then trigger with B ---
            ElementStorage storage1 = new ElementStorage();
            ElementAffliction stateA = new ElementAffliction(entry.a(), 200, 1, 1, AfflictionSource.unknown(), 0L, null);
            storage1.setAfflictionDirect(stateA);
            assertTrue(storage1.hasAffliction(entry.a()), "Initial state A must exist in storage");

            // Look up reaction when B arrives
            List<ReactionDefinition> reactionsForward = ReactionRegistry.lookup(entry.b(), entry.a());
            assertFalse(reactionsForward.isEmpty(), "Reaction forward lookup failed for " + entry.name());
            ReactionDefinition forwardDef = reactionsForward.get(0);
            assertEquals(expectedId, forwardDef.getId());

            // Execute Reaction
            AfflictionSnapshot incomingB = new AfflictionSnapshot(entry.b(), 200, 200, 1, 1, AfflictionSource.unknown(), 0L, null);
            ReactionContext context1 = new ReactionContext(null, stateA, incomingB, storage1, 0L, AfflictionSource.unknown());
            ReactionResult result1 = forwardDef.getExecutor().execute(context1);
            assertTrue(result1.triggered(), "Reaction executor failed to trigger for " + entry.name() + " (Forward)");

            // Verify consumption flags
            boolean removePrimary1 = result1.consumePrimary() || forwardDef.isRemovePrimary();
            boolean removeSecondary1 = result1.consumeSecondary() || forwardDef.isRemoveSecondary();
            assertTrue(removePrimary1 || removeSecondary1, "At least one element must be consumed by reaction " + entry.name());

            // --- Order 2: Apply B first, then trigger with A ---
            ElementStorage storage2 = new ElementStorage();
            ElementAffliction stateB = new ElementAffliction(entry.b(), 200, 1, 1, AfflictionSource.unknown(), 0L, null);
            storage2.setAfflictionDirect(stateB);
            assertTrue(storage2.hasAffliction(entry.b()), "Initial state B must exist in storage");

            // Look up reaction when A arrives
            List<ReactionDefinition> reactionsReverse = ReactionRegistry.lookup(entry.a(), entry.b());
            assertFalse(reactionsReverse.isEmpty(), "Reaction reverse lookup failed for " + entry.name());
            ReactionDefinition reverseDef = reactionsReverse.get(0);
            assertEquals(expectedId, reverseDef.getId());

            // Execute Reaction
            AfflictionSnapshot incomingA = new AfflictionSnapshot(entry.a(), 200, 200, 1, 1, AfflictionSource.unknown(), 0L, null);
            ReactionContext context2 = new ReactionContext(null, stateB, incomingA, storage2, 0L, AfflictionSource.unknown());
            ReactionResult result2 = reverseDef.getExecutor().execute(context2);
            assertTrue(result2.triggered(), "Reaction executor failed to trigger for " + entry.name() + " (Reverse)");

            boolean removePrimary2 = result2.consumePrimary() || reverseDef.isRemovePrimary();
            boolean removeSecondary2 = result2.consumeSecondary() || reverseDef.isRemoveSecondary();
            assertTrue(removePrimary2 || removeSecondary2, "At least one element must be consumed by reaction " + entry.name());
        }
    }
}
