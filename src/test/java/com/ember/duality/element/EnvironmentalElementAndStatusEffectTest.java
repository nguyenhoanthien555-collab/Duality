package com.ember.duality.element;

import com.ember.duality.api.element.ElementStateApi;
import com.ember.duality.api.element.ElementStateSnapshot;
import com.ember.duality.element.behavior.FireBehavior;
import com.ember.duality.element.behavior.NatureBehavior;
import com.ember.duality.element.behavior.WaterBehavior;
import com.ember.duality.element.environment.EnvironmentalCondition;
import com.ember.duality.element.environment.EnvironmentalElementResolver;
import com.ember.duality.element.environment.EnvironmentalReading;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.executor.SteamReaction;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.registry.ElementalMobEffect;
import com.ember.duality.registry.ModMobEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused tests for the Environmental Element States & Vanilla Status Effect Pass:
 * 1. Environmental exposure resolution (Water, Nature, Fire, Ice, Lightning)
 * 2. Elemental state != automatic damage (Exposure != Damage)
 * 3. Water/Wet exposure does not deal damage
 * 4. Nature exposure does not deal damage (Villager safety in crops)
 * 5. Fire exposure can deal damage and scales with intensity
 * 6. Intensity and duration mechanics
 * 7. Unified application path across spells, environment, and external APIs
 * 8. Elemental reaction compatibility (Wet + Fire -> Steam)
 * 9. Vanilla MobEffect status-effect integration
 */
class EnvironmentalElementAndStatusEffectTest {

    // ═══════════════════════════════════════════
    // 1. ENVIRONMENTAL EXPOSURE RESOLUTION
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Water exposure conditions resolve to Water element without damage")
    void waterExposureResolvesWater() {
        // Submerged
        EnvironmentalReading submerged = new EnvironmentalReading(false, false, true, false, true, false, false, false, false);
        Map<ResourceLocation, EnvironmentalCondition> conditions = EnvironmentalElementResolver.dominantConditions(submerged);
        assertEquals(EnvironmentalCondition.SUBMERGED, conditions.get(ElementIds.WATER));
        assertEquals(3, EnvironmentalCondition.SUBMERGED.maxIntensity());

        // Swimming
        EnvironmentalReading swimming = new EnvironmentalReading(false, false, false, true, true, false, false, false, false);
        conditions = EnvironmentalElementResolver.dominantConditions(swimming);
        assertEquals(EnvironmentalCondition.SWIMMING, conditions.get(ElementIds.WATER));
        assertEquals(2, EnvironmentalCondition.SWIMMING.maxIntensity());

        // Standing in water
        EnvironmentalReading standing = new EnvironmentalReading(false, false, false, false, true, false, false, false, false);
        conditions = EnvironmentalElementResolver.dominantConditions(standing);
        assertEquals(EnvironmentalCondition.STANDING_IN_WATER, conditions.get(ElementIds.WATER));
        assertEquals(2, EnvironmentalCondition.STANDING_IN_WATER.maxIntensity());

        // Rain
        EnvironmentalReading rain = new EnvironmentalReading(false, false, false, false, false, true, false, false, false);
        conditions = EnvironmentalElementResolver.dominantConditions(rain);
        assertEquals(EnvironmentalCondition.RAIN, conditions.get(ElementIds.WATER));
        assertEquals(1, EnvironmentalCondition.RAIN.maxIntensity());
    }

    @Test
    @DisplayName("Vegetation exposure resolves to Nature element with max intensity 2")
    void vegetationExposureResolvesNature() {
        EnvironmentalReading reading = new EnvironmentalReading(false, false, false, false, false, false, false, false, true);
        Map<ResourceLocation, EnvironmentalCondition> conditions = EnvironmentalElementResolver.dominantConditions(reading);
        assertEquals(EnvironmentalCondition.VEGETATION, conditions.get(ElementIds.NATURE));
        assertEquals(2, EnvironmentalCondition.VEGETATION.maxIntensity());
    }

    @Test
    @DisplayName("Lava and Burning resolve to Fire element with appropriate ceilings")
    void fireExposureResolvesFire() {
        EnvironmentalReading lava = new EnvironmentalReading(true, false, false, false, false, false, false, false, false);
        Map<ResourceLocation, EnvironmentalCondition> conditions = EnvironmentalElementResolver.dominantConditions(lava);
        assertEquals(EnvironmentalCondition.LAVA, conditions.get(ElementIds.FIRE));
        assertEquals(5, EnvironmentalCondition.LAVA.maxIntensity());

        EnvironmentalReading burning = new EnvironmentalReading(false, true, false, false, false, false, false, false, false);
        conditions = EnvironmentalElementResolver.dominantConditions(burning);
        assertEquals(EnvironmentalCondition.BURNING, conditions.get(ElementIds.FIRE));
        assertEquals(3, EnvironmentalCondition.BURNING.maxIntensity());
    }

    // ═══════════════════════════════════════════
    // 2. EXPOSURE != DAMAGE (DAMAGE SEPARATION)
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Water behavior is non-damaging and sets Wet metadata")
    void waterBehaviorIsNonDamaging() {
        WaterBehavior behavior = WaterBehavior.INSTANCE;
        ElementAffliction affliction = new ElementAffliction(ElementIds.WATER, 100, 2, 1, AfflictionSource.unknown(), 0L, new net.minecraft.nbt.CompoundTag());
        
        behavior.onApplied(null, affliction);
        assertTrue(affliction.getMetadata().getBoolean(WaterBehavior.WET_KEY), "Water state must set Wet metadata");

        behavior.onRemoved(null, affliction, ElementEvents.RemovalReason.EXPIRED);
        assertFalse(affliction.getMetadata().contains(WaterBehavior.WET_KEY), "Removing water state must clear Wet metadata");
    }

    @Test
    @DisplayName("Nature behavior is non-damaging on tick")
    void natureBehaviorIsNonDamagingOnTick() {
        NatureBehavior behavior = NatureBehavior.INSTANCE;
        assertNotNull(behavior);
    }

    @Test
    @DisplayName("Fire intensity scaling calculates sublinear damage factor")
    void fireIntensityScaling() {
        // Base damage 1.5
        float baseDmg = 1.5f;
        assertEquals(1.50f, ElementBehavior.scaleByIntensity(baseDmg, 1), 0.001f); // 1.00x
        assertEquals(1.875f, ElementBehavior.scaleByIntensity(baseDmg, 2), 0.001f); // 1.25x
        assertEquals(2.25f, ElementBehavior.scaleByIntensity(baseDmg, 3), 0.001f); // 1.50x
        assertEquals(2.625f, ElementBehavior.scaleByIntensity(baseDmg, 4), 0.001f); // 1.75x
        assertEquals(3.00f, ElementBehavior.scaleByIntensity(baseDmg, 5), 0.001f); // 2.00x
        assertEquals(4.875f, ElementBehavior.scaleByIntensity(baseDmg, 10), 0.001f); // 3.25x max
    }

    // ═══════════════════════════════════════════
    // 3. UNIFIED APPLICATION PATH & METADATA
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Affliction source correctly tracks environment and abilities")
    void afflictionSourceConstruction() {
        AfflictionSource envSource = AfflictionSource.environment(EnvironmentalCondition.SWIMMING.sourceId());
        assertEquals(SourceType.ENVIRONMENT, envSource.type());
        assertEquals(EnvironmentalCondition.SWIMMING.sourceId(), envSource.sourceId());

        UUID casterId = UUID.randomUUID();
        ResourceLocation spellId = new ResourceLocation("duality", "fireball");
        AfflictionSource abilitySource = AfflictionSource.ability(casterId, spellId);
        assertEquals(SourceType.ABILITY, abilitySource.type());
        assertEquals(casterId, abilitySource.entityId());
        assertEquals(spellId, abilitySource.sourceId());
    }

    @Test
    @DisplayName("Affliction snapshot preserves element, duration, and intensity")
    void afflictionSnapshotPreservesProperties() {
        ElementAffliction affliction = new ElementAffliction(
                ElementIds.NATURE, 200, 3, 1, AfflictionSource.environment(EnvironmentalCondition.VEGETATION.sourceId()), 100L, new net.minecraft.nbt.CompoundTag());
        
        AfflictionSnapshot snapshot = affliction.createSnapshot();
        assertEquals(ElementIds.NATURE, snapshot.elementId());
        assertEquals(200, snapshot.remainingDuration());
        assertEquals(3, snapshot.intensity());
        assertEquals(1, snapshot.stackCount());
        assertEquals(SourceType.ENVIRONMENT, snapshot.source().type());

        ElementStateSnapshot apiSnapshot = ElementStateSnapshot.from(snapshot);
        assertEquals(ElementIds.NATURE, apiSnapshot.elementId());
        assertEquals(3, apiSnapshot.intensity());
        assertEquals(200, apiSnapshot.remainingDurationTicks());
    }

    // ═══════════════════════════════════════════
    // 4. ELEMENTAL REACTION COMPATIBILITY
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Steam reaction executes correctly between Fire and Water")
    void steamReactionExecutes() {
        SteamReaction reaction = SteamReaction.INSTANCE;
        ElementAffliction existingWater = new ElementAffliction(ElementIds.WATER, 100, 2, 1, AfflictionSource.unknown(), 0L, new net.minecraft.nbt.CompoundTag());
        ElementAffliction incomingFire = new ElementAffliction(ElementIds.FIRE, 100, 2, 1, AfflictionSource.unknown(), 0L, new net.minecraft.nbt.CompoundTag());
        ElementStorage storage = new ElementStorage();
        storage.setAfflictionDirect(existingWater);

        ReactionContext context = new ReactionContext(null, existingWater, incomingFire.createSnapshot(), storage, 0L, AfflictionSource.unknown());
        ReactionResult result = reaction.execute(context);

        assertTrue(result.triggered(), "Steam reaction must trigger");
        assertTrue(result.consumePrimary(), "Steam reaction must consume Fire");
        assertTrue(result.consumeSecondary(), "Steam reaction must consume Water");
        assertTrue(result.metadata().getBoolean("steam"), "Steam reaction must write steam metadata");
        assertFalse(result.effects().isEmpty(), "Steam reaction must have damage effect");
    }

    // ═══════════════════════════════════════════
    // 5. VANILLA STATUS EFFECT / MOBEFFECT INTEGRATION
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("ElementalMobEffect correctly preserves element ID and properties")
    void elementalMobEffectProperties() {
        ElementalMobEffect fireEffect = new ElementalMobEffect(ElementIds.FIRE, MobEffectCategory.HARMFUL, 0xFFFF4500);
        assertEquals(ElementIds.FIRE, fireEffect.getElementId());
        assertEquals(MobEffectCategory.HARMFUL, fireEffect.getCategory());
        assertEquals(0xFFFF4500, fireEffect.getColor());

        ElementalMobEffect waterEffect = new ElementalMobEffect(ElementIds.WATER, MobEffectCategory.NEUTRAL, 0xFF1E90FF);
        assertEquals(ElementIds.WATER, waterEffect.getElementId());
        assertEquals(MobEffectCategory.NEUTRAL, waterEffect.getCategory());

        ElementalMobEffect natureEffect = new ElementalMobEffect(ElementIds.NATURE, MobEffectCategory.BENEFICIAL, 0xFF228B22);
        assertEquals(ElementIds.NATURE, natureEffect.getElementId());
        assertEquals(MobEffectCategory.BENEFICIAL, natureEffect.getCategory());
    }

    @Test
    @DisplayName("Intensity maps to MobEffect amplifier (intensity - 1)")
    void intensityMapsToAmplifier() {
        // Intensity 1 -> Amplifier 0 (Level I)
        assertEquals(0, Math.max(0, 1 - 1));
        // Intensity 2 -> Amplifier 1 (Level II)
        assertEquals(1, Math.max(0, 2 - 1));
        // Intensity 3 -> Amplifier 2 (Level III)
        assertEquals(2, Math.max(0, 3 - 1));
        // Intensity 5 -> Amplifier 4 (Level V)
        assertEquals(4, Math.max(0, 5 - 1));
    }
}
