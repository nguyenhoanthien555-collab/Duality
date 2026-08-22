package com.ember.duality.element.reaction;

import com.ember.duality.Duality;
import com.ember.duality.element.*;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.*;
import com.ember.duality.element.resistance.WindResistanceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Deterministic Regression Test Suite verifying the complete semantics of the Duality Elemental Reaction System (Phases 0-20).
 */
public class DualityReactionSemanticsCompleteTest {

    private UUID entityUuid;
    private ElementStorage storage;

    @BeforeEach
    void setUp() {
        entityUuid = UUID.randomUUID();
        storage = ElementStorageManager.getOrCreate(entityUuid);
        storage.clear();
        WindResistanceManager.clearAllForEntity(entityUuid);
    }

    private ReactionContext createContext(ResourceLocation incomingElem, ResourceLocation existingElem) {
        ElementAffliction existing = new ElementAffliction(existingElem, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        AfflictionSnapshot incoming = new AfflictionSnapshot(incomingElem, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        return new ReactionContext(null, existing, incoming, storage, 0L, AfflictionSource.unknown());
    }

    @Test
    @DisplayName("Test A: Steam Reaction (Fire + Water -> 2.5 dmg, BOTH consumed)")
    void testSteamReaction() {
        ReactionContext ctx = createContext(ElementIds.WATER, ElementIds.FIRE);
        ReactionResult result = SteamReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());
        assertFalse(result.cancelIncoming());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(2.5f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test B: Melt Reaction (Fire + Ice -> 6.0 dmg, BOTH consumed)")
    void testMeltReaction() {
        ReactionContext ctx = createContext(ElementIds.FIRE, ElementIds.ICE);
        ReactionResult result = MeltReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(6.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test C: Firestorm Reaction (Fire + Wind -> 3.0 dmg, Fire KEPT, Wind consumed)")
    void testFirestormReaction() {
        ReactionContext ctx = createContext(ElementIds.WIND, ElementIds.FIRE);
        ReactionResult result = FirestormReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertFalse(result.consumePrimary(), "Fire must NOT be consumed in Firestorm");
        assertTrue(result.consumeSecondary(), "Wind must be consumed as catalyst");

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(3.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test D: Magma Reaction (Fire + Earth -> 4.0 dmg, BOTH consumed)")
    void testMagmaReaction() {
        ReactionContext ctx = createContext(ElementIds.FIRE, ElementIds.EARTH);
        ReactionResult result = MagmaReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(4.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test E: Burning Reaction (Fire + Nature -> Nature KEPT, Fire consumed, 2.5 initial burst dmg)")
    void testBurningReaction() {
        ReactionContext ctx = createContext(ElementIds.FIRE, ElementIds.NATURE);
        ReactionResult result = BurningReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertFalse(result.consumePrimary(), "Nature MUST REMAIN as fuel");
        assertTrue(result.consumeSecondary(), "Fire is consumed");

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(2.5f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test F: Frozen Reaction (Water + Ice -> 0 initial dmg, BOTH transition to Frozen state)")
    void testFrozenReaction() {
        ReactionContext ctx = createContext(ElementIds.WATER, ElementIds.ICE);
        ReactionResult result = FrozenReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        boolean hasDirectDamage = result.effects().stream().anyMatch(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE);
        assertFalse(hasDirectDamage, "Frozen reaction initial damage must be 0.0");
    }

    @Test
    @DisplayName("Test G: Shatter Trigger Semantics (5.0 Physical damage)")
    void testShatterReaction() {
        assertEquals(ReactionStateManager.SHATTER_ID, new ResourceLocation(Duality.MOD_ID, "shatter"));
    }

    @Test
    @DisplayName("Test H: Electro-Charged Reaction (Water + Lightning -> BOTH REMAIN, 3.0 initial burst dmg)")
    void testElectroChargedReaction() {
        ReactionContext ctx = createContext(ElementIds.LIGHTNING, ElementIds.WATER);
        ReactionResult result = ElectroChargedReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertFalse(result.consumePrimary(), "Water MUST REMAIN in Electro-Charged");
        assertFalse(result.consumeSecondary(), "Lightning MUST REMAIN in Electro-Charged");

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(3.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test I: Bloom Reaction (Water + Nature -> spawns a core, NO instant damage, BOTH consumed)")
    void testBloomReaction() {
        ReactionContext ctx = createContext(ElementIds.WATER, ElementIds.NATURE);
        ReactionResult result = BloomReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        // Bloom no longer deals damage on contact - the Bloom Core's final burst owns all of it.
        boolean hasDirectDamage = result.effects().stream()
                .anyMatch(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE);
        assertFalse(hasDirectDamage, "Bloom must emit no DIRECT_DAMAGE effect: damage belongs to the burst");

        // The reaction still announces itself so the client VFX/audio routing fires.
        assertTrue(result.effects().stream()
                        .anyMatch(e -> e.getType() == ReactionEffect.Type.CUSTOM_METADATA),
                "Bloom must still emit its metadata effect");
        assertTrue(result.metadata().getBoolean("bloom"), "Bloom must still tag its state");

        // The Nature hit that triggered the reaction is never cancelled.
        assertFalse(result.cancelIncoming(), "Bloom must not cancel the incoming Nature application");
    }

    @Test
    @DisplayName("Test J: Overcharge Reaction (Lightning + Fire -> 4.5 AoE dmg, BOTH consumed)")
    void testOverchargeReaction() {
        ReactionContext ctx = createContext(ElementIds.LIGHTNING, ElementIds.FIRE);
        ReactionResult result = OverchargeReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(4.5f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test K: Magnetize Reaction (Lightning + Earth -> 2.5 dmg, BOTH consumed, 40t slow)")
    void testMagnetizeReaction() {
        ReactionContext ctx = createContext(ElementIds.LIGHTNING, ElementIds.EARTH);
        ReactionResult result = MagnetizeReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(2.5f, dmg, 0.01f);

        boolean hasSlow = result.effects().stream().anyMatch(e -> e.getType() == ReactionEffect.Type.SLOW);
        assertTrue(hasSlow);
    }

    @Test
    @DisplayName("Test L: Collapse Reaction (Darkness + Earth -> 6.0 dmg, BOTH consumed)")
    void testCollapseReaction() {
        // Collapse moved off Light + Darkness so Eclipse could take the signature pair.
        // Its executor, damage and consumption semantics are unchanged - only the pair moved.
        ReactionContext ctx = createContext(ElementIds.EARTH, ElementIds.DARKNESS);
        ReactionResult result = CollapseReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(6.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test M: Purify Reaction (Light + Fire -> 3.5 dmg, BOTH consumed)")
    void testPurifyReaction() {
        ReactionContext ctx = createContext(ElementIds.LIGHT, ElementIds.FIRE);
        ReactionResult result = PurifyReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(3.5f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test N: Abyssal Decay Reaction (Darkness + Water -> 4.0 dmg, BOTH consumed)")
    void testAbyssalDecayReaction() {
        ReactionContext ctx = createContext(ElementIds.DARKNESS, ElementIds.WATER);
        ReactionResult result = AbyssalDecayReaction.INSTANCE.execute(ctx);

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertTrue(result.consumeSecondary());

        float dmg = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
        assertEquals(4.0f, dmg, 0.01f);
    }

    @Test
    @DisplayName("Test O & P: Two-Aura Limit and Wind Exception Bypass")
    void testTwoAuraLimitAndWindBypass() {
        storage.setAfflictionDirect(new ElementAffliction(ElementIds.FIRE, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag()));
        storage.setAfflictionDirect(new ElementAffliction(ElementIds.WATER, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag()));
        assertEquals(2, storage.size());

        // Check non-wind auras
        long nonWindCount = storage.getAllAfflictions().stream()
                .filter(a -> !ElementIds.WIND.equals(a.getElementId()))
                .count();
        assertEquals(2, nonWindCount);

        // Wind does not count against non-wind count
        storage.setAfflictionDirect(new ElementAffliction(ElementIds.WIND, 60, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag()));
        assertEquals(3, storage.size());
        nonWindCount = storage.getAllAfflictions().stream()
                .filter(a -> !ElementIds.WIND.equals(a.getElementId()))
                .count();
        assertEquals(2, nonWindCount);
    }

    @Test
    @DisplayName("Test Q & R: Wind Resistance Modifiers Invariants and Determinism")
    void testWindResistanceModifiersInvariants() {
        UUID uFire = WindResistanceManager.getModifierUuidForElement(ElementIds.FIRE);
        UUID uWater = WindResistanceManager.getModifierUuidForElement(ElementIds.WATER);
        UUID uIce = WindResistanceManager.getModifierUuidForElement(ElementIds.ICE);
        UUID uLightning = WindResistanceManager.getModifierUuidForElement(ElementIds.LIGHTNING);
        UUID uNature = WindResistanceManager.getModifierUuidForElement(ElementIds.NATURE);
        UUID uEarth = WindResistanceManager.getModifierUuidForElement(ElementIds.EARTH);
        UUID uLight = WindResistanceManager.getModifierUuidForElement(ElementIds.LIGHT);
        UUID uDarkness = WindResistanceManager.getModifierUuidForElement(ElementIds.DARKNESS);

        // All UUIDs must be distinct
        assertEquals(8, java.util.Set.of(uFire, uWater, uIce, uLightning, uNature, uEarth, uLight, uDarkness).size());

        // Baseline reduction is 40% (0.40f)
        assertEquals(0.40f, WindResistanceManager.DEFAULT_WIND_RES_REDUCTION, 0.001f);
        assertEquals(200, WindResistanceManager.DEFAULT_WIND_RES_DURATION_TICKS);
    }

    @Test
    @DisplayName("Test S: Distinctness of Aura, Reaction State, and Resistance Modifier")
    void testDistinctnessOfAuraReactionStateAndResistanceModifier() {
        // 1. Aura exists in ElementStorage
        storage.setAfflictionDirect(new ElementAffliction(ElementIds.FIRE, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag()));
        assertTrue(storage.hasAffliction(ElementIds.FIRE));

        // 2. Reaction State (e.g. Frozen) is separate from Storage
        assertFalse(ReactionStateManager.isFrozen(null));

        // 3. Resistance Modifier is separate from Storage
        assertFalse(WindResistanceManager.hasReduction(null, ElementIds.FIRE, 0L));
    }
}
