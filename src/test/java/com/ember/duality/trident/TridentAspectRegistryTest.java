package com.ember.duality.trident;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Aspect registry contract: nine identities and one shared behaviour surface, and ALL NINE
 * are implemented. This is the load-bearing seam of the whole architecture, so the invariants it
 * promises are pinned here: registration order, the id-to-item-id resolution every entry point
 * relies on, truthful implementation flags, and the completeness of the nine-concrete-behaviour
 * surface.
 */
@DisplayName("Trident Aspect registry")
class TridentAspectRegistryTest {

    private static final List<String> EXPECTED_ORDER = List.of(
            "water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind");

    @Test
    @DisplayName("nine Aspects in registry order, Water first as the reference implementation")
    void nineAspectsInOrder() {
        List<TridentAspect> all = List.copyOf(TridentAspectRegistry.all());
        assertEquals(9, all.size(), "there are exactly nine Aspects");
        for (int i = 0; i < 9; i++) {
            assertEquals(EXPECTED_ORDER.get(i), all.get(i).id().getPath(),
                    "registration order is the display order");
            assertEquals("duality", all.get(i).id().getNamespace());
        }
        assertSame(TridentAspectRegistry.WATER, all.get(0),
                "Water is first: it is the Phase 3 reference implementation");
    }

    @Test
    @DisplayName("each Aspect binds its element and its item id, with matching display keys")
    void aspectIdentityIsConsistent() {
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertEquals("duality:" + aspect.id().getPath(), aspect.elementId().toString(),
                    "the element binding must be duality:<aspect name>");
            assertEquals("duality:" + aspect.id().getPath() + "_trident",
                    aspect.itemId().toString(),
                    "the item id must be duality:<aspect name>_trident - the nine registered "
                            + "items depend on this derivation");
            assertEquals("item.duality." + aspect.id().getPath() + "_trident",
                    aspect.displayKey(), "the display key must match the lang file entries");
        }
        assertEquals(0x3FD8FF, TridentAspectRegistry.WATER.accentColor(),
                "Water's accent is the cyan the textures and icons were generated from");
    }

    @Test
    @DisplayName("all nine Aspects are implemented; every flag matches a concrete behavior")
    void implementationFlagsMatchBehaviors() {
        assertEquals(9, TridentAspectRegistry.implementedCount(),
                "Phase 2.27 ships all nine Aspects: Tideborn, Emberheart, Stormcall, Frostveil, "
                        + "Worldshard, Voidreaver, Dawnpiercer, Verdant and Skydancer gameplay");
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertEquals(aspect.implemented(), aspect.behavior() != null,
                    aspect.id() + " must never promise gameplay without a behavior");
            if (aspect == TridentAspectRegistry.WATER) {
                assertSame(WaterTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Water's reference behavior remains the singleton");
            } else if (aspect == TridentAspectRegistry.FIRE) {
                assertSame(FireTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Fire's minimal behavior is the singleton");
                assertEquals(ElementIds.FIRE, aspect.elementId());
                assertEquals(0xFF6A2A, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.LIGHTNING) {
                assertSame(LightningTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Lightning's gated-discharge behavior is the singleton");
                assertEquals(ElementIds.LIGHTNING, aspect.elementId());
                assertEquals(0xF3E14A, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.ICE) {
                assertSame(IceTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Ice's setup-and-shatter behavior is the singleton");
                assertEquals(ElementIds.ICE, aspect.elementId());
                assertEquals(0xA8E6FF, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.EARTH) {
                assertSame(EarthTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Earth's wielder-cadence heavy-strike behavior is the singleton");
                assertEquals(ElementIds.EARTH, aspect.elementId());
                assertEquals(0xA0784A, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.DARKNESS) {
                assertSame(DarknessTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Darkness's brand-and-tithe behavior is the singleton");
                assertEquals(ElementIds.DARKNESS, aspect.elementId());
                assertEquals(0x6A4A9C, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.LIGHT) {
                assertSame(LightTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Light's friend/foe and anti-corruption behavior is the singleton");
                assertEquals(ElementIds.LIGHT, aspect.elementId());
                assertEquals(0xFFF2B0, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.NATURE) {
                assertSame(NatureTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Nature's wielder-sustain behavior is the singleton");
                assertEquals(ElementIds.NATURE, aspect.elementId());
                assertEquals(0x5ACB54, aspect.accentColor());
            } else if (aspect == TridentAspectRegistry.WIND) {
                assertSame(WindTridentAspectBehavior.INSTANCE, aspect.behavior(),
                        "Wind's grounded-gale spacing behavior is the singleton");
                assertEquals(ElementIds.WIND, aspect.elementId());
                assertEquals(0xB8E8E0, aspect.accentColor());
            } else {
                // Unreachable now that all nine are implemented — kept as the invariant's safety
                // net: no future tenth Aspect may promise gameplay without a behavior.
                assertFalse(aspect.implemented(), aspect.id() + " must never promise gameplay "
                        + "without a behavior");
            }
        }
    }

    @Test
    @DisplayName("Fire's application constants are the audited Element contract")
    void fireDesignConstants() {
        assertEquals(1, FireTridentAspectBehavior.FIRE_INTENSITY);
        assertEquals(100, FireTridentAspectBehavior.FIRE_DURATION_TICKS);
        assertEquals("duality:primordial_trident_fire",
                FireTridentAspectBehavior.FIRE_TRIDENT_ABILITY_ID.toString());
    }

    @Test
    @DisplayName("Lightning's constants are the audited Element contract, distinct from Tideborn's arc")
    void lightningDesignConstants() {
        assertEquals(1, LightningTridentAspectBehavior.LIGHTNING_INTENSITY);
        assertEquals(80, LightningTridentAspectBehavior.LIGHTNING_DURATION_TICKS,
                "80 ticks is Lightning's own registry default duration");
        assertEquals("duality:primordial_trident_lightning",
                LightningTridentAspectBehavior.LIGHTNING_TRIDENT_ABILITY_ID.toString());
        assertEquals("duality_lightning_discharge",
                LightningTridentAspectBehavior.DISCHARGE_COOLDOWN_KEY);
        assertEquals(40, LightningTridentAspectBehavior.DISCHARGE_COOLDOWN_TICKS);
        assertEquals(0.25f, LightningTridentAspectBehavior.DISCHARGE_CHANCE, 1.0e-6f);
        assertEquals(3.0f, LightningTridentAspectBehavior.DISCHARGE_DAMAGE, 1.0e-6f);
        // Differentiation from Tideborn's arc is a design invariant, not a coincidence to drift on.
        assertNotEquals(WaterTridentAspectBehavior.ARC_CHANCE,
                LightningTridentAspectBehavior.DISCHARGE_CHANCE, 1.0e-6f,
                "the discharge must not be Tideborn's arc re-skinned");
        assertNotEquals(WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS,
                LightningTridentAspectBehavior.DISCHARGE_COOLDOWN_TICKS);
        assertNotEquals(WaterTridentAspectBehavior.ARC_DAMAGE,
                LightningTridentAspectBehavior.DISCHARGE_DAMAGE, 1.0e-6f);
    }

    @Test
    @DisplayName("Ice's constants are the audited Element contract, deterministic against the procs")
    void iceDesignConstants() {
        assertEquals(1, IceTridentAspectBehavior.ICE_INTENSITY);
        assertEquals(100, IceTridentAspectBehavior.ICE_DURATION_TICKS,
                "100 ticks is Ice's own registry default duration");
        assertEquals("duality:primordial_trident_ice",
                IceTridentAspectBehavior.ICE_TRIDENT_ABILITY_ID.toString());
        assertEquals("duality_ice_chill", IceTridentAspectBehavior.CHILL_KEY);
        assertEquals(3, IceTridentAspectBehavior.CHILL_MAX,
                "two hits bank rime, the third shatters — the cap IS the threshold");
        assertEquals(200, IceTridentAspectBehavior.CHILL_WINDOW_TICKS);
        assertEquals(5.0f, IceTridentAspectBehavior.SHATTER_DAMAGE, 1.0e-6f);
    }

    @Test
    @DisplayName("Earth's constants are the audited Element contract, the heaviest proc at the slowest cadence")
    void earthDesignConstants() {
        assertEquals(1, EarthTridentAspectBehavior.EARTH_INTENSITY);
        assertEquals(100, EarthTridentAspectBehavior.EARTH_DURATION_TICKS,
                "100 ticks is Earth's own registry default duration");
        assertEquals("duality:primordial_trident_earth",
                EarthTridentAspectBehavior.EARTH_TRIDENT_ABILITY_ID.toString());
        assertEquals("duality_earth_heavy", EarthTridentAspectBehavior.HEAVY_COOLDOWN_KEY);
        assertEquals(100, EarthTridentAspectBehavior.HEAVY_COOLDOWN_TICKS,
                "the trident plants itself for five seconds between heavy strikes");
        assertEquals(6.0f, EarthTridentAspectBehavior.HEAVY_DAMAGE, 1.0e-6f);
        // The heavy strike is the heaviest single proc of the implemented Aspects — weight is the
        // identity — and every implemented proc's numbers stay distinct so none is a reskin.
        assertTrue(EarthTridentAspectBehavior.HEAVY_DAMAGE
                        > WaterTridentAspectBehavior.ARC_DAMAGE,
                "the heavy strike must hit harder than Tideborn's incidental arc");
        assertTrue(EarthTridentAspectBehavior.HEAVY_DAMAGE
                        > IceTridentAspectBehavior.SHATTER_DAMAGE,
                "the heavy strike must hit harder than Frostveil's shatter");
        assertTrue(EarthTridentAspectBehavior.HEAVY_COOLDOWN_TICKS
                        > WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS,
                "the heaviest proc pays with the slowest cadence — not a reskinned arc");
    }

    @Test
    @DisplayName("Darkness's constants are the audited Element contract — a capped, expiring brand ramp")
    void darknessDesignConstants() {
        assertEquals(1, DarknessTridentAspectBehavior.DARKNESS_INTENSITY);
        assertEquals(100, DarknessTridentAspectBehavior.DARKNESS_DURATION_TICKS,
                "100 ticks is Darkness's own registry default duration");
        assertEquals("duality:primordial_trident_darkness",
                DarknessTridentAspectBehavior.DARKNESS_TRIDENT_ABILITY_ID.toString());
        assertEquals("duality_darkness_brand", DarknessTridentAspectBehavior.BRAND_KEY);
        assertEquals(5, DarknessTridentAspectBehavior.BRAND_MAX, "the brand is capped at 5");
        assertEquals(200, DarknessTridentAspectBehavior.BRAND_WINDOW_TICKS,
                "the brand lapses whole when the wielder stops striking");
        assertEquals(0.5f, DarknessTridentAspectBehavior.EROSION_PER_STACK, 1.0e-6f);
        // The tithe is a bounded ramp, not a spike: 0 on the marking hit, at most 2.5 sustained.
        // Distinct from Frostveil's consumed-at-cap shatter and from every random proc.
        assertNotEquals(IceTridentAspectBehavior.CHILL_MAX, DarknessTridentAspectBehavior.BRAND_MAX,
                "the brand is not Frostveil's rime ladder at a different cap");
        assertTrue(DarknessTridentAspectBehavior.EROSION_PER_STACK
                        * DarknessTridentAspectBehavior.BRAND_MAX <= 2.5f,
                "the sustained toll is capped at 2.5 per hit");
    }

    @Test
    @DisplayName("Light's constants are the audited Element contract — stateless, category-gated")
    void lightDesignConstants() {
        assertEquals(1, LightTridentAspectBehavior.LIGHT_INTENSITY);
        assertEquals(100, LightTridentAspectBehavior.LIGHT_DURATION_TICKS,
                "100 ticks is Light's own registry default duration");
        assertEquals("duality:primordial_trident_light",
                LightTridentAspectBehavior.LIGHT_TRIDENT_ABILITY_ID.toString());
        assertEquals(3.0f, LightTridentAspectBehavior.VERDICT_DAMAGE, 1.0e-6f);
        // The verdict is deterministic and conditional on the target's corruption — distinct from
        // every roll (Tideborn/Stormcall), stack ladder (Frostveil/Voidreaver) and wielder
        // cadence (Worldshard): the gate is what the TARGET is and carries, nothing else.
    }

    @Test
    @DisplayName("Nature's constants are the audited Element contract — stateless, wielder-directed")
    void natureDesignConstants() {
        assertEquals(1, NatureTridentAspectBehavior.NATURE_INTENSITY);
        assertEquals(100, NatureTridentAspectBehavior.NATURE_DURATION_TICKS,
                "100 ticks is Nature's own registry default duration");
        assertEquals("duality:primordial_trident_nature",
                NatureTridentAspectBehavior.NATURE_TRIDENT_ABILITY_ID.toString());
        assertEquals(1.0f, NatureTridentAspectBehavior.REGROWTH_HEAL, 1.0e-6f);
        // The regrowth is measured sustain on the WIELDER — the only Aspect whose payoff lands on
        // the owner — distinct from every target-directed gate: roll (Tideborn/Stormcall), stack
        // ladder (Frostveil/Voidreaver), wielder cadence (Worldshard) and target-state read
        // (Dawnpiercer). It is bounded by the wielder's own missing health, never by a stack count.
    }

    @Test
    @DisplayName("Wind's constants are the audited Element contract — stateless, grounded-gated motion")
    void windDesignConstants() {
        assertEquals(1, WindTridentAspectBehavior.WIND_INTENSITY);
        assertEquals(60, WindTridentAspectBehavior.WIND_DURATION_TICKS,
                "60 ticks is Wind's own registry default — the short catalyst aura, not the 100t "
                        + "most elements use");
        assertEquals("duality:primordial_trident_wind",
                WindTridentAspectBehavior.WIND_TRIDENT_ABILITY_ID.toString());
        assertEquals(0.5, WindTridentAspectBehavior.GALE_STRENGTH, 1.0e-9);
        // The gale is bounded MOTION on the target — the only Aspect whose payoff is displacement.
        // Distinct from every payoff before it: roll (Tideborn/Stormcall), stack ladder
        // (Frostveil/Voidreaver), wielder cadence (Worldshard), target-state read (Dawnpiercer),
        // wielder sustain (Verdant). 0.5 sits between a vanilla base hit (0.4) and a sprint hit.
    }

    @Test
    @DisplayName("9/9 wired and truthful: every registered Aspect carries gameplay and a behavior")
    void allNineAspectsAreWiredAndTruthful() {
        assertEquals(9, TridentAspectRegistry.all().size(),
                "the architecture ships exactly nine Aspects");
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertTrue(aspect.implemented(),
                    aspect.id() + " must be implemented — Phase 2.27 completes the nine");
            assertTrue(aspect.behavior() != null,
                    aspect.id() + " must be wired to a concrete behavior");
        }
    }

    @Test
    @DisplayName("get() resolves by aspect id and by item id, and rejects the unknown")
    void getResolvesBothIdShapes() {
        assertSame(TridentAspectRegistry.WATER,
                TridentAspectRegistry.get(new ResourceLocation("duality", "water")));
        assertSame(TridentAspectRegistry.WATER,
                TridentAspectRegistry.get(new ResourceLocation("duality", "water_trident")),
                "the events layer sees the ITEM id; get() must fold it back to the Aspect");
        assertSame(TridentAspectRegistry.DARKNESS,
                TridentAspectRegistry.get(new ResourceLocation("duality", "darkness_trident")));
        assertNull(TridentAspectRegistry.get(new ResourceLocation("duality", "not_an_aspect")));
        assertNull(TridentAspectRegistry.get(new ResourceLocation("minecraft", "water")),
                "a foreign namespace must not resolve to our Aspect");
    }

    @Test
    @DisplayName("get() tolerates a null id — the malformed-save path, not a crash loop")
    void getToleratesNullId() {
        // The strike entity's synched aspect id comes from save NBT unvalidated; tryParse hands
        // back null for a malformed string. The lookup must answer null like any unknown id, or a
        // corrupted entity tag crash-loops the entity's tick instead of falling back to no Aspect.
        assertNull(TridentAspectRegistry.get(null),
                "a null id is an unknown Aspect, never a NullPointerException");
        assertNull(TridentAspectRegistry.get(ResourceLocation.tryParse("duality:not!an!aspect")),
                "a malformed saved id must resolve to no Aspect, not throw");
    }

    @Test
    @DisplayName("Water's numbers are the design's numbers")
    void waterDesignConstants() {
        assertEquals("duality_water_soaked", WaterTridentAspectBehavior.SOAK_KEY);
        assertEquals(10, WaterTridentAspectBehavior.SOAK_MAX, "Soaked is capped at 10");
        assertEquals(200, WaterTridentAspectBehavior.SOAK_WINDOW_TICKS);
        assertEquals(3, WaterTridentAspectBehavior.SOAK_DOT_THRESHOLD, "drowning pressure at 3+");
        assertEquals(5, WaterTridentAspectBehavior.SOAK_SLIPPERY_THRESHOLD, "slippery at 5+");
        assertEquals(0.05f, WaterTridentAspectBehavior.SLIPPERY_CHANCE_PER_SECOND, 1.0e-6f);
        assertEquals(60, WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS);
        assertEquals(0.15f, WaterTridentAspectBehavior.ARC_CHANCE, 1.0e-6f);
        assertEquals(4.0f, WaterTridentAspectBehavior.ARC_DAMAGE, 1.0e-6f);
    }
}
