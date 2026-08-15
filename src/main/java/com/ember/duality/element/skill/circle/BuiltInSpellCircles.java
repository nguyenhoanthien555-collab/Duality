package com.ember.duality.element.skill.circle;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;

import static com.ember.duality.element.skill.circle.SpellGlyphs.*;

/**
 * Registers the built-in magic circle grammar: one baseline per element, plus per-spell variants.
 *
 * <p>Follows the same built-in registrar pattern as {@code BuiltInReactionRegistrar} and
 * {@code BuiltInBehaviorProfiles} and runs from the same common-setup hook, so circles exist on the
 * client and the server without a sync packet.
 *
 * <p>Each element owns a distinct visual language — Fire is angular and fast, Water flows, Ice is
 * faceted, Earth is heavy and blocky, Lightning is fractured, Wind spirals, Nature branches, Light is
 * radial, Darkness is occult and counter-rotating — expressed only through the nine elements already
 * registered in {@link ElementIds}. Spells then vary their element's baseline (symbol, glyph
 * sequence, radii, spin) so two spells of one element never read as the same circle.
 */
public final class BuiltInSpellCircles {

    private static boolean registered = false;

    private BuiltInSpellCircles() {}

    public static synchronized void registerAll() {
        if (registered) return;
        registered = true;

        registerFire();
        registerWater();
        registerLightning();
        registerIce();
        registerEarth();
        registerWind();
        registerNature();
        registerLight();
        registerDarkness();
    }

    private static ResourceLocation circle(String path) {
        return new ResourceLocation(Duality.MOD_ID, "circle/" + path);
    }

    private static ResourceLocation skill(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }

    /**
     * A Sigil's circle: its own element's language, inscribed denser than any charm draws it.
     *
     * <p>A Sigil is the tier above a Basic Charm, so its circle has to read as the more advanced
     * figure without claiming more ground — the footprint is the anchor's, which the server stamped
     * from the skill, not something a definition can inflate. What separates a Sigil is therefore
     * inscription: twice the glyphs, a chord lattice where a charm has none or three, a far denser
     * tick fringe, and a high-order star where a charm has a triangle.
     *
     * <p>Shared here is only the finer arc subdivision, because those higher-order figures show the
     * seams of a coarse walk. Everything a player actually reads a circle by stays authored per
     * element, so nine Sigils never collapse into one look.
     */
    private static SpellCircleDefinition.Builder sigil(SpellCircleDefinition.Builder elementBase,
                                                       ResourceLocation id) {
        return elementBase.copyFor(id).arcSegments(144);
    }

    /**
     * A Ritual's circle: the same nine visual languages, drawn as apparatus rather than as a mark.
     *
     * <p>A Ritual is the tier above a Sigil, and the temptation is to answer that with radius. Radius is
     * not available — the footprint is the anchor's, resolved from the skill on the server — and it would
     * be the wrong answer anyway, because a Sigil circle scaled up is still a Sigil circle. What is
     * available is complexity, so every Ritual gets, against the Sigil of its own element: roughly twice
     * the glyphs, twice the tick fringe, a chord lattice half again as dense, a higher-order star, a
     * concentric ring stack the lower tiers do not have at all, and a finer arc walk to carry it.
     *
     * <p>Shared here is only what is structural to the tier — the subdivision, the stack, and opting into
     * layer-by-layer activation so the channel visibly forms, invokes and manifests. Palette, glyph
     * sequence, spin and symmetry stay authored per element, which is what stops nine Rituals reading as
     * one enormous generic circle.
     */
    private static SpellCircleDefinition.Builder ritual(SpellCircleDefinition.Builder elementBase,
                                                        ResourceLocation id) {
        return elementBase.copyFor(id)
                .arcSegments(216)
                .ringStack(4, 0.04f)
                .progressiveLayers(true);
    }

    /** Fire — angular, aggressive, fast outward rotation and a jagged seven-point star. */
    private static void registerFire() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("fire"), ElementIds.FIRE)
                .colors(0xFF5A18, 0xFFC24A, 0xFFF0B0)
                .stroke(0.022f)
                .outerRing(0.22f, 12)
                .glyphRing(0.79f, -0.26f, 0.115f, KINDLE, SEVER, ASCEND, FRACTURE, KINDLE, SEVER)
                .innerRing(0.54f, 0.30f, 0)
                .symbol(7, 3, 0.36f, -0.14f)
                .core(0.17f, 1.6f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("fireball"), base.copyFor(circle("fireball"))
                .glyphRing(0.80f, -0.34f, 0.10f, KINDLE, SEVER, KINDLE, SEVER)
                .symbol(3, 1, 0.32f, -0.30f)
                .core(0.20f, 2.2f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("fire_blast"), base.copyFor(circle("fire_blast"))
                .glyphRing(0.76f, -0.20f, 0.13f, KINDLE, ASCEND, FRACTURE, KINDLE, ASCEND, FRACTURE)
                .innerRing(0.50f, 0.24f, 6)
                .symbol(6, 2, 0.34f, -0.10f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("flame_pillar"), base.copyFor(circle("flame_pillar"))
                .outerRing(0.14f, 24)
                .glyphRing(0.84f, -0.16f, 0.14f, GATE, KINDLE, ASCEND, GATE, KINDLE, ASCEND, GATE, KINDLE)
                .innerRing(0.44f, 0.20f, 8)
                .symbol(8, 3, 0.30f, -0.08f)
                .core(0.22f, 1.1f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("infernal_sigil"), sigil(base, circle("infernal_sigil"))
                .outerRing(0.18f, 36)
                .glyphRing(0.85f, -0.13f, 0.11f,
                        KINDLE, SEVER, ASCEND, FRACTURE, GATE, KINDLE, SEVER, ASCEND, FRACTURE, GATE)
                .innerRing(0.62f, 0.27f, 14)
                .symbol(14, 5, 0.42f, -0.09f)
                .core(0.19f, 1.9f)
                .build());

        // Infernal Ritual — the pyre laid out as apparatus: a stacked hearth ring, a long inscription and
        // a core that pulses like something being fed rather than something being struck.
        SpellCircleRegistry.registerForSkill(skill("infernal_ritual"), ritual(base, circle("infernal_ritual"))
                .stroke(0.020f)
                .outerRing(0.14f, 72)
                .glyphRing(0.76f, -0.10f, 0.10f,
                        KINDLE, SEVER, ASCEND, FRACTURE, GATE, CROWN,
                        KINDLE, SEVER, ASCEND, FRACTURE, GATE, CROWN,
                        KINDLE, SEVER, ASCEND, FRACTURE, GATE, CROWN)
                .innerRing(0.62f, 0.21f, 26)
                .symbol(26, 11, 0.43f, -0.07f)
                .core(0.20f, 2.2f)
                .build());
    }

    /** Water — flowing, slow, continuous; many fine ticks read as ripples rather than spokes. */
    private static void registerWater() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("water"), ElementIds.WATER)
                .colors(0x1E7FFF, 0x7FD8FF, 0xE6FBFF)
                .stroke(0.016f)
                .outerRing(0.07f, 40)
                .glyphRing(0.77f, -0.09f, 0.115f, FLOW, LENS, COIL, VEIL, FLOW, LENS)
                .innerRing(0.56f, 0.11f, 0)
                .symbol(6, 2, 0.35f, -0.05f)
                .core(0.16f, 0.6f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("water_blade"), base.copyFor(circle("water_blade"))
                .stroke(0.013f)
                .glyphRing(0.82f, -0.18f, 0.09f, SEVER, FLOW, SEVER, FLOW)
                .symbol(4, 1, 0.30f, -0.22f)
                .core(0.12f, 1.4f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("tidal_surge"), base.copyFor(circle("tidal_surge"))
                .outerRing(0.05f, 56)
                .glyphRing(0.85f, -0.07f, 0.14f, FLOW, FLOW, COIL, FLOW, FLOW, COIL, FLOW, FLOW)
                .innerRing(0.48f, 0.09f, 6)
                .symbol(12, 5, 0.33f, -0.04f)
                .core(0.20f, 0.5f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("bubble_shield"), base.copyFor(circle("bubble_shield"))
                .glyphRing(0.72f, 0.10f, 0.12f, WARD, LENS, WARD, LENS, WARD, LENS)
                .innerRing(0.58f, -0.10f, 12)
                .symbol(0, 1, 0.30f, 0.0f)
                .core(0.26f, 0.4f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("tidal_sigil"), sigil(base, circle("tidal_sigil"))
                .stroke(0.017f)
                .outerRing(0.055f, 72)
                .glyphRing(0.84f, -0.06f, 0.11f,
                        FLOW, LENS, COIL, VEIL, FLOW, LENS, COIL, VEIL, FLOW, LENS)
                .innerRing(0.63f, 0.09f, 16)
                .symbol(16, 7, 0.41f, -0.04f)
                .core(0.18f, 0.55f)
                .build());

        // Tidal Ritual — the densest tick fringe of any circle, so the outer edge reads as standing water
        // rather than as spokes, with the stack drifting under it at a different rate.
        SpellCircleRegistry.registerForSkill(skill("tidal_ritual"), ritual(base, circle("tidal_ritual"))
                .stroke(0.016f)
                .outerRing(0.045f, 108)
                .glyphRing(0.76f, -0.05f, 0.10f,
                        FLOW, LENS, COIL, VEIL, BIND, DESCEND,
                        FLOW, LENS, COIL, VEIL, BIND, DESCEND,
                        FLOW, LENS, COIL, VEIL, BIND, DESCEND)
                .innerRing(0.63f, 0.07f, 28)
                .symbol(28, 9, 0.42f, -0.03f)
                .core(0.19f, 0.5f)
                .build());
    }

    /** Lightning — fractured, thin, erratically fast; a five-point star reads as a discharge node. */
    private static void registerLightning() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("lightning"), ElementIds.LIGHTNING)
                .colors(0xFFD24A, 0xFFF7A0, 0xFFFFE0)
                .stroke(0.012f)
                .outerRing(0.34f, 16)
                .glyphRing(0.80f, 0.42f, 0.105f, FRACTURE, SEVER, NEXUS, FRACTURE, SEVER, NEXUS)
                .innerRing(0.52f, -0.46f, 5)
                .symbol(5, 2, 0.33f, 0.36f)
                .core(0.13f, 3.2f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("lightning_strike"), base.copyFor(circle("lightning_strike"))
                .glyphRing(0.84f, 0.50f, 0.10f, DESCEND, FRACTURE, DESCEND, FRACTURE)
                .symbol(4, 1, 0.28f, 0.44f)
                .core(0.15f, 4.0f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("chain_lightning"), base.copyFor(circle("chain_lightning"))
                .glyphRing(0.78f, 0.38f, 0.115f, NEXUS, FRACTURE, NEXUS, FRACTURE, NEXUS, FRACTURE, NEXUS, FRACTURE)
                .innerRing(0.56f, -0.40f, 8)
                .symbol(8, 3, 0.34f, 0.30f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("thunder_step"), base.copyFor(circle("thunder_step"))
                .outerRing(0.46f, 8)
                .glyphRing(0.70f, 0.56f, 0.13f, ASCEND, SEVER, ASCEND, SEVER)
                .innerRing(0.40f, -0.60f, 4)
                .symbol(3, 1, 0.26f, 0.50f)
                .core(0.18f, 4.5f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("storm_sigil"), sigil(base, circle("storm_sigil"))
                .stroke(0.013f)
                .outerRing(0.30f, 40)
                .glyphRing(0.85f, 0.36f, 0.105f,
                        FRACTURE, SEVER, NEXUS, ASCEND, FRACTURE, SEVER,
                        NEXUS, ASCEND, FRACTURE, SEVER, NEXUS, ASCEND)
                .innerRing(0.60f, -0.42f, 13)
                .symbol(13, 5, 0.40f, 0.32f)
                .core(0.16f, 3.6f)
                .build());

        // Storm Ritual — the fastest circle in the set, and the only one whose stack counter-rotates hard
        // enough to strobe: twenty glyphs at speed read as a charge building, not as a wheel turning.
        SpellCircleRegistry.registerForSkill(skill("storm_ritual"), ritual(base, circle("storm_ritual"))
                .stroke(0.012f)
                .outerRing(0.26f, 80)
                .glyphRing(0.76f, 0.30f, 0.095f,
                        FRACTURE, SEVER, NEXUS, ASCEND, COIL,
                        FRACTURE, SEVER, NEXUS, ASCEND, COIL,
                        FRACTURE, SEVER, NEXUS, ASCEND, COIL,
                        FRACTURE, SEVER, NEXUS, ASCEND, COIL)
                .innerRing(0.61f, -0.36f, 24)
                .symbol(24, 11, 0.41f, 0.28f)
                .core(0.17f, 4.2f)
                .build());
    }

    /** Ice — crystalline and faceted: hexagonal symmetry, dense chords, near-static rotation. */
    private static void registerIce() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("ice"), ElementIds.ICE)
                .colors(0x7FE8FF, 0xCFF6FF, 0xFFFFFF)
                .stroke(0.015f)
                .outerRing(0.04f, 36)
                .glyphRing(0.78f, -0.05f, 0.11f, NEXUS, WARD, BIND, LENS, NEXUS, WARD)
                .innerRing(0.55f, 0.06f, 6)
                .symbol(6, 2, 0.35f, -0.03f)
                .core(0.15f, 0.45f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("ice_spear"), base.copyFor(circle("ice_spear"))
                .glyphRing(0.83f, -0.12f, 0.095f, ASCEND, NEXUS, ASCEND, NEXUS)
                .innerRing(0.46f, 0.14f, 3)
                .symbol(3, 1, 0.29f, -0.10f)
                .core(0.11f, 0.9f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("frost_nova"), base.copyFor(circle("frost_nova"))
                .outerRing(0.03f, 48)
                .glyphRing(0.80f, -0.04f, 0.12f, NEXUS, NEXUS, WARD, NEXUS, NEXUS, WARD)
                .innerRing(0.58f, 0.05f, 12)
                .symbol(12, 5, 0.36f, -0.02f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("blizzard"), base.copyFor(circle("blizzard"))
                .outerRing(0.02f, 60)
                .glyphRing(0.86f, -0.03f, 0.145f, VEIL, NEXUS, FLOW, VEIL, NEXUS, FLOW, VEIL, NEXUS, FLOW)
                .innerRing(0.50f, 0.04f, 18)
                .symbol(18, 7, 0.32f, -0.02f)
                .core(0.21f, 0.3f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("frost_sigil"), sigil(base, circle("frost_sigil"))
                .stroke(0.016f)
                .outerRing(0.03f, 54)
                .glyphRing(0.83f, -0.04f, 0.11f,
                        NEXUS, WARD, BIND, LENS, VEIL, NEXUS, WARD, BIND, LENS, VEIL)
                .innerRing(0.63f, 0.05f, 18)
                .symbol(18, 5, 0.41f, -0.025f)
                .core(0.17f, 0.4f)
                .build());

        // Frost Ritual — near-static, thirty chords deep: the lattice, not the motion, is the threat, and
        // the slowest core pulse in the set makes the circle feel like it is setting rather than spinning.
        SpellCircleRegistry.registerForSkill(skill("frost_ritual"), ritual(base, circle("frost_ritual"))
                .stroke(0.015f)
                .outerRing(0.022f, 96)
                .glyphRing(0.76f, -0.03f, 0.10f,
                        NEXUS, WARD, BIND, LENS, VEIL, ANVIL,
                        NEXUS, WARD, BIND, LENS, VEIL, ANVIL,
                        NEXUS, WARD, BIND, LENS, VEIL, ANVIL)
                .innerRing(0.63f, 0.04f, 30)
                .symbol(30, 11, 0.42f, -0.02f)
                .core(0.18f, 0.3f)
                .build());
    }

    /** Earth — heavy and blocky: thick strokes, square symmetry, barely turning. */
    private static void registerEarth() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("earth"), ElementIds.EARTH)
                .colors(0x9A6B3A, 0xD2A46A, 0xFFE7BE)
                .stroke(0.030f)
                .outerRing(0.03f, 8)
                .glyphRing(0.75f, -0.04f, 0.125f, ANVIL, BIND, GATE, ROOT, ANVIL, BIND)
                .innerRing(0.52f, 0.05f, 4)
                .symbol(4, 1, 0.34f, -0.02f)
                .core(0.18f, 0.35f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("rock_spike"), base.copyFor(circle("rock_spike"))
                .stroke(0.026f)
                .glyphRing(0.81f, -0.08f, 0.10f, ASCEND, ANVIL, ASCEND, ANVIL)
                .symbol(3, 1, 0.28f, -0.06f)
                .core(0.13f, 0.7f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("seismic_slam"), base.copyFor(circle("seismic_slam"))
                .stroke(0.034f)
                .outerRing(0.02f, 12)
                .glyphRing(0.86f, -0.03f, 0.15f, ANVIL, DESCEND, GATE, ANVIL, DESCEND, GATE)
                .innerRing(0.46f, 0.04f, 8)
                .symbol(8, 3, 0.32f, -0.02f)
                .core(0.24f, 0.25f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("earthen_shield"), base.copyFor(circle("earthen_shield"))
                .glyphRing(0.71f, 0.05f, 0.13f, WARD, BIND, WARD, BIND, WARD, BIND)
                .innerRing(0.58f, -0.05f, 6)
                .symbol(6, 1, 0.33f, 0.03f)
                .core(0.20f, 0.3f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("seismic_sigil"), sigil(base, circle("seismic_sigil"))
                .stroke(0.032f)
                .outerRing(0.025f, 16)
                .glyphRing(0.82f, -0.035f, 0.12f,
                        ANVIL, BIND, GATE, ROOT, DESCEND, ANVIL, BIND, GATE, ROOT, DESCEND)
                .innerRing(0.60f, 0.04f, 12)
                .symbol(12, 5, 0.40f, -0.02f)
                .core(0.20f, 0.3f)
                .build());

        // Seismic Ritual — the heavy strokes cannot carry four thin rings without turning to mud, so this
        // one trades stack count for gap: three wide-set rings, sixteen glyphs, and a barely-turning fringe.
        SpellCircleRegistry.registerForSkill(skill("seismic_ritual"), ritual(base, circle("seismic_ritual"))
                .stroke(0.030f)
                .outerRing(0.018f, 40)
                .ringStack(3, 0.055f)
                .glyphRing(0.75f, -0.028f, 0.11f,
                        ANVIL, BIND, GATE, ROOT, DESCEND, WARD, ANVIL, ROOT,
                        ANVIL, BIND, GATE, ROOT, DESCEND, WARD, ANVIL, ROOT)
                .innerRing(0.61f, 0.03f, 22)
                .symbol(22, 9, 0.41f, -0.015f)
                .core(0.21f, 0.25f)
                .build());
    }

    /** Wind — spirals and speed: the fastest rotation of any element, no chords, thin strokes. */
    private static void registerWind() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("wind"), ElementIds.WIND)
                .colors(0x9FE8E0, 0xD8FFFA, 0xFFFFFF)
                .stroke(0.011f)
                .outerRing(0.52f, 20)
                .glyphRing(0.79f, 0.64f, 0.105f, COIL, FLOW, ASCEND, GATE, COIL, FLOW)
                .innerRing(0.53f, 0.76f, 0)
                .symbol(3, 1, 0.32f, 0.58f)
                .core(0.12f, 2.4f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("wind_blade"), base.copyFor(circle("wind_blade"))
                .glyphRing(0.84f, 0.72f, 0.09f, SEVER, COIL, SEVER, COIL)
                .symbol(4, 1, 0.27f, 0.66f)
                .core(0.10f, 3.0f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("tempest_sigil"), sigil(base, circle("tempest_sigil"))
                .stroke(0.012f)
                .outerRing(0.44f, 32)
                .glyphRing(0.85f, 0.56f, 0.105f,
                        COIL, FLOW, ASCEND, GATE, SEVER, COIL, FLOW, ASCEND, GATE, SEVER)
                .innerRing(0.61f, 0.68f, 11)
                .symbol(11, 4, 0.40f, 0.50f)
                .core(0.14f, 2.7f)
                .build());

        // Tempest Ritual — the thinnest stroke and the fastest inner ring: the whole circle is drawn as
        // slipstream, and the stack shearing against the glyph ring is the cyclone forming.
        SpellCircleRegistry.registerForSkill(skill("tempest_ritual"), ritual(base, circle("tempest_ritual"))
                .stroke(0.011f)
                .outerRing(0.38f, 64)
                .glyphRing(0.76f, 0.48f, 0.095f,
                        COIL, FLOW, ASCEND, GATE, SEVER, CROWN,
                        COIL, FLOW, ASCEND, GATE, SEVER, CROWN,
                        COIL, FLOW, ASCEND, GATE, SEVER, CROWN)
                .innerRing(0.62f, 0.58f, 24)
                .symbol(24, 7, 0.41f, 0.44f)
                .core(0.15f, 3.1f)
                .build());
    }

    /** Nature — branching growth: pentagonal symmetry, gentle drift, root and shoot glyphs. */
    private static void registerNature() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("nature"), ElementIds.NATURE)
                .colors(0x4FBF6A, 0xA8E88C, 0xEFFFE0)
                .stroke(0.017f)
                .outerRing(0.06f, 30)
                .glyphRing(0.76f, -0.08f, 0.12f, ROOT, KINDLE, ASCEND, LENS, ROOT, KINDLE)
                .innerRing(0.54f, 0.10f, 5)
                .symbol(5, 1, 0.35f, -0.06f)
                .core(0.16f, 0.55f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("thorn_whip"), base.copyFor(circle("thorn_whip"))
                .stroke(0.014f)
                .glyphRing(0.83f, -0.16f, 0.095f, SEVER, ROOT, SEVER, ROOT)
                .innerRing(0.44f, 0.18f, 0)
                .symbol(3, 1, 0.28f, -0.14f)
                .core(0.11f, 1.2f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("root_tangle"), base.copyFor(circle("root_tangle"))
                .glyphRing(0.84f, -0.06f, 0.14f, ROOT, BIND, ROOT, BIND, ROOT, BIND, ROOT, BIND)
                .innerRing(0.48f, 0.08f, 10)
                .symbol(10, 3, 0.33f, -0.05f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("healing_bloom"), base.copyFor(circle("healing_bloom"))
                .colors(0x6FDF8A, 0xC8F8A8, 0xFFFFF0)
                .glyphRing(0.72f, 0.09f, 0.13f, ASCEND, LENS, KINDLE, ASCEND, LENS, KINDLE)
                .innerRing(0.58f, -0.07f, 8)
                .symbol(8, 1, 0.36f, 0.05f)
                .core(0.24f, 0.5f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("verdant_sigil"), sigil(base, circle("verdant_sigil"))
                .stroke(0.018f)
                .outerRing(0.05f, 45)
                .glyphRing(0.84f, -0.055f, 0.11f,
                        ROOT, KINDLE, ASCEND, LENS, BIND, ROOT, KINDLE, ASCEND, LENS, BIND)
                .innerRing(0.62f, 0.085f, 15)
                .symbol(15, 4, 0.40f, -0.045f)
                .core(0.18f, 0.5f)
                .build());

        // Verdant Ritual — twenty-seven chords is deliberately an odd, unresolved lattice: growth, not
        // symmetry. Slow outward creep on the stack, and the glyph ring turns against it like a canopy.
        SpellCircleRegistry.registerForSkill(skill("verdant_ritual"), ritual(base, circle("verdant_ritual"))
                .stroke(0.017f)
                .outerRing(0.04f, 90)
                .glyphRing(0.76f, -0.045f, 0.10f,
                        ROOT, KINDLE, ASCEND, LENS, BIND, FLOW,
                        ROOT, KINDLE, ASCEND, LENS, BIND, FLOW,
                        ROOT, KINDLE, ASCEND, LENS, BIND, FLOW)
                .innerRing(0.62f, 0.07f, 27)
                .symbol(27, 11, 0.41f, -0.035f)
                .core(0.19f, 0.45f)
                .build());
    }

    /** Light — radial and celestial: a dense ray fringe and a high-order radiant star. */
    private static void registerLight() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("light"), ElementIds.LIGHT)
                .colors(0xFFF3C8, 0xFFFFFF, 0xFFFFFF)
                .stroke(0.014f)
                .outerRing(0.10f, 64)
                .glyphRing(0.78f, -0.11f, 0.115f, CROWN, NEXUS, ASCEND, GATE, LENS, CROWN)
                .innerRing(0.55f, 0.13f, 0)
                .symbol(12, 5, 0.35f, -0.07f)
                .core(0.19f, 0.8f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("radiant_beam"), base.copyFor(circle("radiant_beam"))
                .outerRing(0.13f, 48)
                .glyphRing(0.85f, -0.15f, 0.10f, ASCEND, LENS, ASCEND, LENS)
                .innerRing(0.42f, 0.16f, 0)
                .symbol(4, 1, 0.26f, -0.12f)
                .core(0.14f, 1.5f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("holy_nova"), base.copyFor(circle("holy_nova"))
                .outerRing(0.08f, 80)
                .glyphRing(0.86f, -0.09f, 0.145f, CROWN, GATE, CROWN, GATE, CROWN, GATE, CROWN, GATE)
                .innerRing(0.50f, 0.11f, 16)
                .symbol(16, 7, 0.34f, -0.06f)
                .core(0.26f, 0.65f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("divine_aegis"), base.copyFor(circle("divine_aegis"))
                .glyphRing(0.70f, 0.12f, 0.13f, WARD, CROWN, WARD, CROWN, WARD, CROWN)
                .innerRing(0.60f, -0.12f, 12)
                .symbol(6, 1, 0.34f, 0.09f)
                .core(0.23f, 0.45f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("solar_sigil"), sigil(base, circle("solar_sigil"))
                .stroke(0.015f)
                .outerRing(0.09f, 96)
                .glyphRing(0.84f, -0.10f, 0.11f,
                        CROWN, NEXUS, ASCEND, GATE, LENS, CROWN, NEXUS, ASCEND, GATE, LENS)
                .innerRing(0.62f, 0.12f, 20)
                .symbol(20, 9, 0.41f, -0.055f)
                .core(0.20f, 0.75f)
                .build());

        // Solar Ritual — the densest circle authored: five tight rings, a 120-tick fringe and a 32-point
        // star. Judgement is drawn as an instrument with no slack in it anywhere.
        SpellCircleRegistry.registerForSkill(skill("solar_ritual"), ritual(base, circle("solar_ritual"))
                .stroke(0.014f)
                .outerRing(0.075f, 120)
                .ringStack(5, 0.035f)
                .glyphRing(0.76f, -0.085f, 0.10f,
                        CROWN, NEXUS, ASCEND, GATE, LENS,
                        CROWN, NEXUS, ASCEND, GATE, LENS,
                        CROWN, NEXUS, ASCEND, GATE, LENS,
                        CROWN, NEXUS, ASCEND, GATE, LENS)
                .innerRing(0.62f, 0.10f, 32)
                .symbol(32, 13, 0.42f, -0.045f)
                .core(0.21f, 0.7f)
                .build());
    }

    /** Darkness — occult and counter-rotating: every layer turns against the others, veils over voids. */
    private static void registerDarkness() {
        SpellCircleDefinition.Builder base = SpellCircleDefinition.builder(circle("darkness"), ElementIds.DARKNESS)
                .colors(0x7A38C8, 0xC08AFF, 0xF2E0FF)
                .stroke(0.016f)
                .outerRing(-0.09f, 27)
                .glyphRing(0.77f, 0.14f, 0.12f, VEIL, DESCEND, FRACTURE, LENS, SEVER, VEIL)
                .innerRing(0.54f, -0.17f, 9)
                .symbol(9, 4, 0.35f, 0.08f)
                .core(0.17f, 0.7f);
        SpellCircleRegistry.registerElementDefault(base.build());

        SpellCircleRegistry.registerForSkill(skill("shadow_bolt"), base.copyFor(circle("shadow_bolt"))
                .glyphRing(0.83f, 0.20f, 0.10f, DESCEND, VEIL, DESCEND, VEIL)
                .innerRing(0.45f, -0.22f, 3)
                .symbol(3, 1, 0.28f, 0.16f)
                .core(0.13f, 1.3f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("soul_drain"), base.copyFor(circle("soul_drain"))
                .glyphRing(0.86f, 0.11f, 0.14f, LENS, DESCEND, COIL, LENS, DESCEND, COIL)
                .innerRing(0.40f, -0.30f, 12)
                .symbol(12, 5, 0.30f, 0.22f)
                .core(0.10f, 1.9f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("void_burst"), base.copyFor(circle("void_burst"))
                .colors(0x5A18B0, 0xA860FF, 0xE8C8FF)
                .outerRing(-0.06f, 36)
                .glyphRing(0.88f, 0.09f, 0.15f, FRACTURE, VEIL, GATE, FRACTURE, VEIL, GATE)
                .innerRing(0.48f, -0.13f, 18)
                .symbol(18, 7, 0.33f, 0.06f)
                .core(0.25f, 0.4f)
                .build());

        SpellCircleRegistry.registerForSkill(skill("abyssal_sigil"), sigil(base, circle("abyssal_sigil"))
                .stroke(0.017f)
                .outerRing(-0.075f, 45)
                .glyphRing(0.85f, 0.115f, 0.115f,
                        VEIL, DESCEND, FRACTURE, LENS, SEVER, GATE,
                        VEIL, DESCEND, FRACTURE, LENS, SEVER, GATE)
                .innerRing(0.63f, -0.145f, 21)
                .symbol(21, 8, 0.41f, 0.07f)
                .core(0.19f, 0.6f)
                .build());

        // Abyssal Ritual — the only circle whose outer ring runs backwards while its stack and glyphs run
        // forward, so nothing in it agrees with anything else. A 32/15 star is a near-degenerate figure on
        // purpose: it reads as a shape collapsing inward rather than a symbol resolving.
        SpellCircleRegistry.registerForSkill(skill("abyssal_ritual"), ritual(base, circle("abyssal_ritual"))
                .stroke(0.016f)
                .outerRing(-0.06f, 90)
                .glyphRing(0.76f, 0.095f, 0.105f,
                        VEIL, DESCEND, FRACTURE, LENS, SEVER, GATE, VEIL, DESCEND, FRACTURE, LENS,
                        VEIL, DESCEND, FRACTURE, LENS, SEVER, GATE, VEIL, DESCEND, FRACTURE, LENS)
                .innerRing(0.63f, -0.115f, 32)
                .symbol(32, 15, 0.42f, 0.055f)
                .core(0.20f, 0.55f)
                .build());
    }
}
