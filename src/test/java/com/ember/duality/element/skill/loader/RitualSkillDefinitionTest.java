package com.ember.duality.element.skill.loader;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.effect.ApplyElementEffect;
import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.effect.HealEffect;
import com.ember.duality.element.skill.effect.KnockbackEffect;
import com.ember.duality.element.skill.effect.ParticleEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SoundEffect;
import com.ember.duality.element.skill.effect.StatusEffect;
import com.ember.duality.element.skill.field.SkillField;
import com.ember.duality.element.skill.target.TargetMode;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a Ritual is at runtime, parsed by the production loader from the shipped JSON.
 *
 * <p>Same approach as the Sigil suite and for the same reason: every number asserted here is a number a
 * server will really cast with, because it came through {@link SkillLoader}, the real validator and the
 * real effect parsing. The tier's whole claim is that it differs from a Sigil in commitment and in
 * structure rather than in a multiplier, so most of these tests are comparisons against the Sigil of the
 * same element, and one of them is the pairwise check that no Ritual is simply the best one.
 *
 * <p>The reaction contract is asserted structurally: a Ritual must reach {@code ElementManager} through
 * exactly one ordinary {@code APPLY_ELEMENT} step per pipeline, and must contain nothing that could
 * resolve a reaction on its own.
 */
class RitualSkillDefinitionTest {

    /** A Ritual, its element, and the Sigil it sits above. */
    record RitualRow(ResourceLocation element, String ritual, String sigil) {}

    private static final List<RitualRow> RITUALS = List.of(
            new RitualRow(ElementIds.FIRE, "infernal_ritual", "infernal_sigil"),
            new RitualRow(ElementIds.WATER, "tidal_ritual", "tidal_sigil"),
            new RitualRow(ElementIds.NATURE, "verdant_ritual", "verdant_sigil"),
            new RitualRow(ElementIds.LIGHTNING, "storm_ritual", "storm_sigil"),
            new RitualRow(ElementIds.ICE, "frost_ritual", "frost_sigil"),
            new RitualRow(ElementIds.EARTH, "seismic_ritual", "seismic_sigil"),
            new RitualRow(ElementIds.WIND, "tempest_ritual", "tempest_sigil"),
            new RitualRow(ElementIds.LIGHT, "solar_ritual", "solar_sigil"),
            new RitualRow(ElementIds.DARKNESS, "abyssal_ritual", "abyssal_sigil")
    );

    /** Every skill file the mod ships, so a Ritual is measured against the real set. */
    private static final List<String> SHIPPED_SKILLS = List.of(
            "fireball", "fire_blast", "flame_pillar",
            "water_blade", "tidal_surge", "bubble_shield",
            "rock_spike", "seismic_slam", "earthen_shield",
            "lightning_strike", "chain_lightning", "thunder_step",
            "thorn_whip", "root_tangle", "healing_bloom",
            "ice_spear", "frost_nova", "blizzard",
            "wind_blade",
            "radiant_beam", "holy_nova", "divine_aegis",
            "void_burst", "shadow_bolt", "soul_drain",
            "infernal_sigil", "tidal_sigil", "verdant_sigil", "storm_sigil", "frost_sigil",
            "seismic_sigil", "tempest_sigil", "solar_sigil", "abyssal_sigil",
            "infernal_ritual", "tidal_ritual", "verdant_ritual", "storm_ritual", "frost_ritual",
            "seismic_ritual", "tempest_ritual", "solar_ritual", "abyssal_ritual"
    );

    @BeforeAll
    static void loadShippedSkills() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        for (String name : SHIPPED_SKILLS) {
            files.put(new ResourceLocation("duality", name), read(name));
        }
        SkillLoader.INSTANCE.apply(files, null, null);
        assertEquals(SHIPPED_SKILLS.size(), ElementSkillRegistry.getAll().size(),
                "Every shipped skill file must survive validation and parsing");
    }

    @AfterAll
    static void clearRegistry() {
        ElementSkillRegistry.clear();
    }
    private static JsonElement read(String name) {
        String path = "data/duality/duality/skills/" + name + ".json";
        try (InputStream stream = RitualSkillDefinitionTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(stream, "Missing skill file: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    private static ElementSkill skill(String name) {
        ElementSkill skill = ElementSkillRegistry.get(new ResourceLocation("duality", name));
        assertNotNull(skill, name + " did not load");
        return skill;
    }

    private static List<ApplyElementEffect> applications(List<SkillEffect> effects) {
        return effects.stream()
                .filter(e -> e instanceof ApplyElementEffect)
                .map(e -> (ApplyElementEffect) e)
                .toList();
    }

    private static int indexOf(List<SkillEffect> effects, Class<?> type) {
        for (int i = 0; i < effects.size(); i++) {
            if (type.isInstance(effects.get(i))) return i;
        }
        return -1;
    }

    @Test
    @DisplayName("Each of the nine elements has exactly one Ritual, on its own element, under its own id")
    void everyElementHasExactlyOneRitual() {
        assertEquals(9, RITUALS.size(), "One Ritual per element, no more and no fewer");

        // Enumerated so a missing element fails by name rather than by shrinking a loop.
        assertRitual(ElementIds.FIRE, "infernal_ritual");
        assertRitual(ElementIds.WATER, "tidal_ritual");
        assertRitual(ElementIds.NATURE, "verdant_ritual");
        assertRitual(ElementIds.LIGHTNING, "storm_ritual");
        assertRitual(ElementIds.ICE, "frost_ritual");
        assertRitual(ElementIds.EARTH, "seismic_ritual");
        assertRitual(ElementIds.WIND, "tempest_ritual");
        assertRitual(ElementIds.LIGHT, "solar_ritual");
        assertRitual(ElementIds.DARKNESS, "abyssal_ritual");

        assertEquals(9, ElementSkillRegistry.getAll().stream()
                        .filter(s -> s.getId().getPath().endsWith("_ritual")).count(),
                "Exactly nine Rituals, one per element");
        assertEquals(SHIPPED_SKILLS.size(), ElementSkillRegistry.getAll().size(),
                "A Ritual replaced an existing skill instead of adding one");
    }
    private static void assertRitual(ResourceLocation element, String name) {
        ElementSkill ritual = skill(name);
        assertEquals(element, ritual.getElementId(), name + " is registered on the wrong element");
        assertTrue(ElementIds.isBuiltIn(ritual.getElementId()), name + " names an element that does not exist");
        assertEquals(new ResourceLocation("duality", name), ritual.getId(),
                name + " parsed under a different id than its file name, so its item would cast something else");
    }

    @Test
    @DisplayName("A Ritual is a clearly higher commitment than its Sigil: longer channel, more mana, longer cooldown")
    void aRitualCommitsMoreThanItsSigil() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());
            ElementSkill sigil = skill(row.sigil());

            assertFalse(ritual.isInstant(), row.ritual() + " is instant, so it never channels at all");
            assertTrue(ritual.getCastTimeTicks() >= 65 && ritual.getCastTimeTicks() <= 85,
                    row.ritual() + " cast time " + ritual.getCastTimeTicks() + " is outside the v3.2.0 Ritual window");
            assertTrue(ritual.getCastTimeTicks() > sigil.getCastTimeTicks() * 2,
                    row.ritual() + " does not channel meaningfully longer than " + row.sigil());
            assertTrue(ritual.getManaCost() > sigil.getManaCost(),
                    row.ritual() + " costs no more mana than " + row.sigil());
            assertTrue(ritual.getManaCost() >= 130.0 && ritual.getManaCost() <= 160.0,
                    row.ritual() + " mana " + ritual.getManaCost() + " outside all-in Ritual window (130..160)");
            assertTrue(ritual.getCooldownTicks() >= 600 && ritual.getCooldownTicks() > sigil.getCooldownTicks() * 2,
                    row.ritual() + " comes back too fast for an all-in Ritual: " + ritual.getCooldownTicks());
            assertTrue(ritual.isInterruptible(),
                    row.ritual() + " cannot be interrupted, which the brief allows only with a stated reason");
        }
    }

    @Test
    @DisplayName("A Ritual is not its Sigil times three, and not its Sigil plus a rounding error either")
    void aRitualIsNotItsSigilScaledUp() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());
            ElementSkill sigil = skill(row.sigil());

            assertTrue(ritual.getBaseDamage() > sigil.getBaseDamage(),
                    row.ritual() + " hits no harder than " + row.sigil() + " despite the commitment");
            double ratio = ritual.getBaseDamage() / sigil.getBaseDamage();
            // A floor as well as a ceiling since Phase 2.5: raising the Sigils closed this gap, and a
            // Ritual only a few points above a Sigil it channels five times as long for is not a tier.
            assertTrue(ratio >= 1.8,
                    row.ritual() + " hits only " + ratio + "x " + row.sigil() + " for several times the"
                            + " channel, mana and cooldown, so the tier above is not worth reaching");
            assertTrue(ratio < 4.0,
                    row.ritual() + " release damage is " + ratio + "x its Sigil, exceeding the cataclysm band");
            assertTrue(ritual.hasField(),
                    row.ritual() + " has no field, so its only difference from a Sigil would be numbers");
        }
    }
    @Test
    @DisplayName("Every Ritual resolves targets from its own anchored footprint, inside what the anchor can draw")
    void everyRitualIsAnchoredArea() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());

            assertEquals(TargetMode.AREA, ritual.getTargetMode(),
                    row.ritual() + " is not AREA, so its hitbox would not be the circle the player watched");
            assertFalse(ritual.isProjectile(), row.ritual() + " is performed, not thrown");
            assertFalse(ritual.isFriendlyFire(),
                    row.ritual() + " would turn its own field on its caster's allies");
            assertTrue(ritual.getRadius() > 0.0, row.ritual() + " is AREA with no radius to fill");
            assertTrue(ritual.getRadius() <= SpellCircleAnchor.MAX_RADIUS,
                    row.ritual() + " asks for a footprint of " + ritual.getRadius()
                            + ", larger than the anchor can draw (" + SpellCircleAnchor.MAX_RADIUS + ")");
            assertTrue(ritual.getRadius() >= SpellCircleAnchor.MIN_RADIUS,
                    row.ritual() + " footprint would be clamped up by the anchor, breaking centre-equals-hitbox");
        }
    }

    @Test
    @DisplayName("A Ritual's release is ordinary pipeline: damage once, its own element once, no healing")
    void aRitualReleaseFeedsTheExistingPipeline() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());
            ElementSkill sigil = skill(row.sigil());
            List<SkillEffect> effects = ritual.getPipeline().getEffects();

            assertEquals(1, effects.stream().filter(e -> e instanceof DamageEffect).count(),
                    row.ritual() + " applies damage more than once, which would double its release");
            DamageEffect damage = (DamageEffect) effects.stream()
                    .filter(e -> e instanceof DamageEffect).findFirst().orElseThrow();
            assertEquals(ritual.getBaseDamage(), damage.getBaseDamage(),
                    row.ritual() + " damage step disagrees with its authored base damage");

            List<ApplyElementEffect> applied = applications(effects);
            assertEquals(1, applied.size(),
                    row.ritual() + " must apply its element exactly once: reactions consume auras per application");
            assertEquals(ritual.getElementId(), applied.get(0).getElementId(),
                    row.ritual() + " applies an element other than its own");

            ApplyElementEffect sigilApplication = applications(sigil.getPipeline().getEffects()).get(0);
            assertTrue(applied.get(0).getIntensity() >= sigilApplication.getIntensity(),
                    row.ritual() + " applies a weaker aura than " + row.sigil());
            assertTrue(applied.get(0).getDurationTicks() > sigilApplication.getDurationTicks(),
                    row.ritual() + " aura is shorter than " + row.sigil() + "'s, so it drives fewer reactions");

            assertTrue(effects.stream().noneMatch(e -> e instanceof HealEffect),
                    row.ritual() + " heals inside a damaging skill, which the pipeline applies to its targets");
            assertTrue(indexOf(effects, DamageEffect.class) < indexOf(effects, ApplyElementEffect.class),
                    row.ritual() + " applies its element before its damage, unlike every other skill");
        }
    }
    @Test
    @DisplayName("A Ritual's field is sustained pressure, not a second release: weaker pulse, own element, inside the circle")
    void aRitualFieldSustainsPressureWithoutDoubleHitting() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());
            SkillField field = ritual.getField();
            assertNotNull(field, row.ritual() + " lost its field between hasField() and getField()");
            assertFalse(field.isEmpty(), row.ritual() + " declares a field that pulses nothing");

            List<SkillEffect> pulse = field.pipeline().getEffects();
            assertTrue(pulse.stream().filter(e -> e instanceof DamageEffect).count() <= 1,
                    row.ritual() + " field damages twice per pulse");
            DamageEffect pulseDamage = (DamageEffect) pulse.stream()
                    .filter(e -> e instanceof DamageEffect).findFirst().orElse(null);
            if (pulseDamage != null) {
                assertTrue(pulseDamage.getBaseDamage() < ritual.getBaseDamage(),
                        row.ritual() + " pulse hits as hard as its release, so standing in it beats the release");
            }

            List<ApplyElementEffect> applied = applications(pulse);
            assertEquals(1, applied.size(),
                    row.ritual() + " field must apply its element exactly once per pulse, or auras stack per tick");
            assertEquals(ritual.getElementId(), applied.get(0).getElementId(),
                    row.ritual() + " field applies an element other than the Ritual's own");

            ApplyElementEffect release = applications(ritual.getPipeline().getEffects()).get(0);
            assertTrue(applied.get(0).getIntensity() <= release.getIntensity(),
                    row.ritual() + " field applies a stronger aura than its own release");
            assertTrue(applied.get(0).getDurationTicks() < release.getDurationTicks(),
                    row.ritual() + " field aura outlasts its release aura");

            assertTrue(pulse.stream().noneMatch(e -> e instanceof HealEffect),
                    row.ritual() + " field heals whatever stands in it");
            assertTrue(field.radius() <= ritual.getRadius(),
                    row.ritual() + " field is wider than the circle that spawned it, breaking centre-equals-hitbox");
            assertTrue(field.intervalTicks() >= SkillField.MIN_INTERVAL_TICKS,
                    row.ritual() + " field pulses faster than the schema's floor");
            assertTrue(field.durationTicks() <= SkillField.MAX_DURATION_TICKS,
                    row.ritual() + " field outlives the schema's ceiling");
            assertTrue(field.pulseCount() >= 4,
                    row.ritual() + " field pulses only " + field.pulseCount()
                            + " times, which reads as an afterthought rather than sustained pressure");
        }
    }
    @Test
    @DisplayName("Nothing in a Ritual can resolve a reaction: only the shared effect vocabulary, only APPLY_ELEMENT reaches ElementManager")
    void noRitualResolvesAReactionItself() {
        for (RitualRow row : RITUALS) {
            ElementSkill ritual = skill(row.ritual());

            List<SkillEffect> all = new ArrayList<>(ritual.getPipeline().getEffects());
            all.addAll(ritual.getField().pipeline().getEffects());

            for (SkillEffect effect : all) {
                boolean known = effect instanceof DamageEffect
                        || effect instanceof ApplyElementEffect
                        || effect instanceof StatusEffect
                        || effect instanceof KnockbackEffect
                        || effect instanceof ParticleEffect
                        || effect instanceof SoundEffect;
                assertTrue(known, row.ritual() + " carries " + effect.getClass().getSimpleName()
                        + ", which is not part of the effect vocabulary every other skill shares");
                assertFalse(effect.getClass().getName().toLowerCase().contains("reaction"),
                        row.ritual() + " carries an effect that resolves a reaction itself: "
                                + effect.getClass().getName());
                assertNotNull(effect.getType(), effect.getClass() + " has no effect type");
            }
        }
    }
    @Test
    @DisplayName("No Ritual is simply the best one: every pair trades something over the seven axes a player feels")
    void noRitualIsStrictlyBetterThanAnother() {
        for (RitualRow a : RITUALS) {
            for (RitualRow b : RITUALS) {
                if (a == b) continue;
                assertFalse(dominates(skill(a.ritual()), skill(b.ritual())),
                        a.ritual() + " is better than or equal to " + b.ritual() + " on every axis,"
                                + " so " + b.ritual() + " is a strictly worse spell than one the player already owns");
            }
        }
    }

    /**
     * True when {@code a} is at least as good as {@code b} on every axis and better on at least one.
     *
     * <p>Cheaper mana, more damage, faster cast, faster cooldown, wider footprint, longer field and a
     * harder pulse: the axes a player compares two Rituals by. Pareto dominance over exactly these is the
     * strongest form of "strictly better" the authored numbers can be checked against.
     */
    private static boolean dominates(ElementSkill a, ElementSkill b) {
        double[] worseIsLower = {b.getManaCost() - a.getManaCost(), b.getCastTimeTicks() - a.getCastTimeTicks(),
                b.getCooldownTicks() - a.getCooldownTicks()};
        double[] worseIsHigher = {a.getBaseDamage() - b.getBaseDamage(), a.getRadius() - b.getRadius(),
                a.getField().durationTicks() - b.getField().durationTicks(), pulse(a) - pulse(b)};

        boolean strictlyBetterSomewhere = false;
        for (double margin : worseIsLower) {
            if (margin < 0.0) return false;
            if (margin > 0.0) strictlyBetterSomewhere = true;
        }
        for (double margin : worseIsHigher) {
            if (margin < 0.0) return false;
            if (margin > 0.0) strictlyBetterSomewhere = true;
        }
        return strictlyBetterSomewhere;
    }

    /** Per-pulse field damage, or zero for a field that only applies pressure. */
    private static double pulse(ElementSkill skill) {
        return skill.getField().pipeline().getEffects().stream()
                .filter(e -> e instanceof DamageEffect)
                .mapToDouble(e -> ((DamageEffect) e).getBaseDamage())
                .findFirst().orElse(0.0);
    }
    @Test
    @DisplayName("Adding a tier changed nothing below it: the nine Sigils and the basic spells load exactly as before")
    void theTiersBelowAreUntouched() {
        for (RitualRow row : RITUALS) {
            ElementSkill sigil = skill(row.sigil());
            assertEquals(row.element(), sigil.getElementId(), row.sigil() + " changed element");
            assertFalse(sigil.isInstant(), row.sigil() + " stopped channelling");
            assertTrue(sigil.getCastTimeTicks() >= 16 && sigil.getCastTimeTicks() <= 22,
                    row.sigil() + " cast time moved out of the v3.2.0 Sigil window: " + sigil.getCastTimeTicks());
            assertFalse(sigil.hasField(),
                    row.sigil() + " gained a field, which is the Ritual tier's own mechanic");
        }

        // A basic spell, one per shape, still parses as the instant skill it has always been.
        ElementSkill fireball = skill("fireball");
        assertTrue(fireball.isInstant(), "fireball stopped being instant");
        assertTrue(fireball.isProjectile(), "fireball stopped being a projectile");
        assertFalse(fireball.hasField(), "fireball gained a field");
        assertEquals(ElementIds.FIRE, fireball.getElementId(), "fireball changed element");

        ElementSkill healingBloom = skill("healing_bloom");
        assertTrue(healingBloom.getPipeline().getEffects().stream().anyMatch(e -> e instanceof HealEffect),
                "healing_bloom lost the heal the Ritual tier is not allowed to borrow");

        assertEquals(9, ElementSkillRegistry.getAll().stream()
                        .filter(s -> s.getId().getPath().endsWith("_sigil")).count(),
                "A Ritual displaced a Sigil");
    }
}
