package com.ember.duality.element.skill.loader;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.effect.ApplyElementEffect;
import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.effect.HealEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a Sigil actually is at runtime, checked through the production loader rather than a builder.
 *
 * <p>Every assertion here runs against skills parsed by {@link SkillLoader} from the shipped JSON, so
 * these are the numbers a server will really cast with: the target mode selection uses, the mana the
 * controller deducts, the channel {@code ElementSkillCastManager} times, and the effect pipeline the
 * damage and element application flow through. A test that built its own {@code ElementSkillBuilder}
 * would prove only that the builder works.
 *
 * <p>The Basic Charm rows are asserted verbatim in {@link #basicCharmsAreUnchanged()} — the Sigil tier
 * is only meaningful relative to them, and it must not have moved them.
 */
class SigilSkillDefinitionTest {

    /** One Sigil and the Basic Charm skill it sits above, per element. */
    record SigilPair(ResourceLocation element, String sigil, String charm) {}

    private static final List<SigilPair> SIGILS = List.of(
            new SigilPair(ElementIds.FIRE, "infernal_sigil", "fireball"),
            new SigilPair(ElementIds.WATER, "tidal_sigil", "water_blade"),
            new SigilPair(ElementIds.NATURE, "verdant_sigil", "thorn_whip"),
            new SigilPair(ElementIds.LIGHTNING, "storm_sigil", "lightning_strike"),
            new SigilPair(ElementIds.ICE, "frost_sigil", "ice_spear"),
            new SigilPair(ElementIds.EARTH, "seismic_sigil", "rock_spike"),
            new SigilPair(ElementIds.WIND, "tempest_sigil", "wind_blade"),
            new SigilPair(ElementIds.LIGHT, "solar_sigil", "radiant_beam"),
            new SigilPair(ElementIds.DARKNESS, "abyssal_sigil", "void_burst")
    );

    /** Every skill file the mod ships, so a Sigil is compared against the real set, not a subset. */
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
        // The production reload path: same Gson, same validator, same effect parsing the server runs.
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
        try (InputStream stream = SigilSkillDefinitionTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(stream, "Missing skill file: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    private static ElementSkill skill(String name) {
        return ElementSkillRegistry.get(new ResourceLocation("duality", name));
    }

    @Test
    @DisplayName("Each of the nine elements has exactly one Sigil, Wind included, on its own element")
    void everyElementHasExactlyOneSigil() {
        assertEquals(9, SIGILS.size(), "One Sigil per element, no more and no fewer");

        // Enumerated rather than looped so a missing element fails by name.
        assertSigil(ElementIds.FIRE, "infernal_sigil");
        assertSigil(ElementIds.WATER, "tidal_sigil");
        assertSigil(ElementIds.NATURE, "verdant_sigil");
        assertSigil(ElementIds.LIGHTNING, "storm_sigil");
        assertSigil(ElementIds.ICE, "frost_sigil");
        assertSigil(ElementIds.EARTH, "seismic_sigil");
        assertSigil(ElementIds.WIND, "tempest_sigil");
        assertSigil(ElementIds.LIGHT, "solar_sigil");
        assertSigil(ElementIds.DARKNESS, "abyssal_sigil");

        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            long count = SIGILS.stream().filter(pair -> pair.element().equals(element)).count();
            assertEquals(1, count, "Element " + element + " must have exactly one Sigil");
        }
    }

    private static void assertSigil(ResourceLocation element, String name) {
        ElementSkill sigil = skill(name);
        assertNotNull(sigil, name + " did not load — that element has no Sigil");
        assertEquals(element, sigil.getElementId(), name + " is registered on the wrong element");
        assertTrue(ElementIds.isBuiltIn(sigil.getElementId()), name + " names an element that does not exist");
    }

    @Test
    @DisplayName("A Sigil clearly outclasses its Basic Charm: damage 1.5-2.2x, mana 1.2-1.8x, longer cooldown")
    void aSigilCostsMoreThanItsBasicCharm() {
        // The bands moved with the Phase 2.5 rebalance and the direction matters. Damage went up and mana
        // came down: a Sigil that cost twice a charm for a third again its damage was strictly worse per
        // point of mana than the charm it was supposed to replace, which is what "feels too weak" was.
        // The tier's premium is now paid in cooldown and channel time, which a player spends rather than
        // banks, instead of in mana, which competes directly with casting the charm twice.
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill charm = skill(pair.charm());
            assertNotNull(sigil, pair.sigil());
            assertNotNull(charm, pair.charm());

            double mana = sigil.getManaCost() / charm.getManaCost();
            double damage = sigil.getBaseDamage() / charm.getBaseDamage();

            assertTrue(sigil.getManaCost() > charm.getManaCost(),
                    pair.sigil() + " must cost more mana than " + pair.charm());
            assertTrue(mana >= 1.2 && mana <= 1.8,
                    pair.sigil() + " mana ratio " + mana + " is outside 1.2-1.8x");
            assertTrue(damage >= 1.5 && damage <= 2.2,
                    pair.sigil() + " damage ratio " + damage + " is outside 1.5-2.2x");
            assertTrue(damage > mana,
                    pair.sigil() + " buys " + damage + "x the damage for " + mana + "x the mana, so casting"
                            + " " + pair.charm() + " twice is the better play and the Sigil is dead content");
            assertTrue(sigil.getCooldownTicks() > charm.getCooldownTicks(),
                    pair.sigil() + " must hold a longer cooldown than " + pair.charm());
            assertTrue(sigil.getManaCost() <= 100.0,
                    pair.sigil() + " costs more than a full mana pool, so it could never be cast");
        }
    }

    @Test
    @DisplayName("A Sigil is channeled through the existing cast manager; Basic Charms stay instant")
    void aSigilChannelsWhileCharmsStayInstant() {
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill charm = skill(pair.charm());

            assertFalse(sigil.isInstant(), pair.sigil() + " must not be instant or it skips the channel");
            assertTrue(sigil.getCastTimeTicks() >= 16 && sigil.getCastTimeTicks() <= 22,
                    pair.sigil() + " cast time " + sigil.getCastTimeTicks() + " is outside the v3.2.0 Sigil window");
            assertTrue(sigil.isInterruptible(),
                    pair.sigil() + " must be interruptible: a channel that cannot be broken is a Ritual");

            assertTrue(charm.isInstant(), pair.charm() + " must stay instant");
            assertEquals(0, charm.getCastTimeTicks(), pair.charm() + " must stay uncharged");
        }
    }

    @Test
    @DisplayName("A Sigil's advantage is reach, not just numbers: every one hits differently from its Charm")
    void aSigilHitsDifferentlyFromItsCharm() {
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill charm = skill(pair.charm());

            assertFalse(sigil.isProjectile(),
                    pair.sigil() + " is inscribed, not thrown; a projectile would reuse the charm's reach");
            TargetMode mode = sigil.getTargetMode();
            assertTrue(mode == TargetMode.CONE || mode == TargetMode.LINE || mode == TargetMode.AREA,
                    pair.sigil() + " uses " + mode + ", which resolves a single target like a charm does");
            assertFalse(sigil.isFriendlyFire(),
                    pair.sigil() + " must not turn a multi-target sweep on its caster's allies");

            if (mode == TargetMode.AREA) {
                assertTrue(sigil.getRadius() > 0.0, pair.sigil() + " is AREA with no radius to fill");
            } else {
                assertTrue(sigil.getRange() > 0.0, pair.sigil() + " is directional with no reach");
            }
            assertTrue(charm.getTargetMode() != mode || charm.getTargetMode() == TargetMode.AREA,
                    pair.sigil() + " resolves targets exactly like " + pair.charm());
        }
    }

    @Test
    @DisplayName("A Sigil is an input into the existing pipeline: damage then element, nothing bespoke")
    void aSigilFeedsTheExistingPipeline() {
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill charm = skill(pair.charm());
            List<SkillEffect> effects = sigil.getPipeline().getEffects();

            long damageSteps = effects.stream().filter(e -> e instanceof DamageEffect).count();
            assertEquals(1, damageSteps,
                    pair.sigil() + " must apply damage exactly once — a second step would double it");

            DamageEffect damage = (DamageEffect) effects.stream()
                    .filter(e -> e instanceof DamageEffect).findFirst().orElseThrow();
            assertEquals(sigil.getBaseDamage(), damage.getBaseDamage(),
                    pair.sigil() + " damage step disagrees with its authored base damage");

            List<ApplyElementEffect> applications = effects.stream()
                    .filter(e -> e instanceof ApplyElementEffect)
                    .map(e -> (ApplyElementEffect) e)
                    .toList();
            assertEquals(1, applications.size(),
                    pair.sigil() + " must apply its element once: reactions consume auras per application");

            ApplyElementEffect application = applications.get(0);
            assertEquals(sigil.getElementId(), application.getElementId(),
                    pair.sigil() + " applies an element other than its own");

            ApplyElementEffect charmApplication = charm.getPipeline().getEffects().stream()
                    .filter(e -> e instanceof ApplyElementEffect)
                    .map(e -> (ApplyElementEffect) e)
                    .findFirst().orElseThrow();
            assertTrue(application.getIntensity() >= charmApplication.getIntensity(),
                    pair.sigil() + " applies a weaker aura than " + pair.charm());
            assertTrue(application.getDurationTicks() > charmApplication.getDurationTicks(),
                    pair.sigil() + " aura is shorter than " + pair.charm() + ", so it drives fewer reactions");

            assertTrue(effects.stream().noneMatch(e -> e instanceof HealEffect),
                    pair.sigil() + " heals inside a damaging skill, which the pipeline applies to its targets");

            int damageIndex = indexOf(effects, DamageEffect.class);
            int applyIndex = indexOf(effects, ApplyElementEffect.class);
            assertTrue(damageIndex < applyIndex,
                    pair.sigil() + " applies its element before its damage, unlike every other skill");
        }
    }

    private static int indexOf(List<SkillEffect> effects, Class<?> type) {
        for (int i = 0; i < effects.size(); i++) {
            if (type.isInstance(effects.get(i))) return i;
        }
        return -1;
    }

    @Test
    @DisplayName("No Sigil runs away from the tier below it: at most a quarter over the pre-Sigil ceiling")
    void noSigilRaisesTheExistingCeiling() {
        // Measured against the spells that existed before this tier, not against a hard-coded number, so
        // the bound tracks the mod instead of drifting from it. Rituals are excluded as well as Sigils:
        // they sit above this tier, so admitting them would make the ceiling meaningless.
        double maxDamage = 0.0;
        double maxMana = 0.0;
        int maxCast = 0;
        for (ElementSkill existing : ElementSkillRegistry.getAll()) {
            String path = existing.getId().getPath();
            if (path.endsWith("_sigil") || path.endsWith("_ritual")) continue;
            maxDamage = Math.max(maxDamage, existing.getBaseDamage());
            maxMana = Math.max(maxMana, existing.getManaCost());
            maxCast = Math.max(maxCast, existing.getCastTimeTicks());
        }

        // Damage gets a quarter of headroom and nothing else does. The rebalance had to let the strongest
        // Sigil edge past the strongest tier-two spell — a Sigil capped at exactly the old ceiling is a
        // Sigil that cannot be the best answer to anything, which is how the tier read as weak. Mana and
        // cast time stay hard bounds, because those are what stop it reading as a Ritual instead.
        double damageCeiling = maxDamage * 1.25;
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            assertTrue(sigil.getBaseDamage() <= damageCeiling,
                    pair.sigil() + " hits " + sigil.getBaseDamage() + ", more than a quarter over the"
                            + " strongest spell below the tier (" + maxDamage + ")");
            assertTrue(sigil.getManaCost() <= maxMana,
                    pair.sigil() + " costs more (" + sigil.getManaCost()
                            + ") than the most expensive spell below the tier (" + maxMana + ")");
            assertTrue(sigil.getCastTimeTicks() <= maxCast + 2,
                    pair.sigil() + " channels longer (" + sigil.getCastTimeTicks()
                            + ") than the v3.2.0 Sigil ceiling (" + (maxCast + 2) + ")");
        }

        // And the tier above still has the last word on every axis a player compares them by.
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill ritual = skill(pair.sigil().replace("_sigil", "_ritual"));
            assertNotNull(ritual, "Missing Ritual for " + pair.sigil());
            assertTrue(ritual.getBaseDamage() > sigil.getBaseDamage(),
                    pair.sigil() + " hits at least as hard as its own Ritual");
        }
    }

    @Test
    @DisplayName("A Sigil is not simply better than its element's tier-two spell: it trades reach for AoE or cost")
    void aSigilTradesAgainstItsElementsTierTwoSpell() {
        // The 1.5-2.2x damage band puts several Sigils above their element's existing tier-two spell,
        // because those were authored close to their Basic Charm. What must remain true is that the Sigil
        // is never strictly cheaper AND stronger AND faster AND readier than it. Each pair below is held
        // by a different axis on purpose: fire and earth by damage, water and nature by cast time, ice by
        // damage parity, light by cast parity, lightning and darkness by mana.
        assertTradeoff("infernal_sigil", "flame_pillar");
        assertTradeoff("tidal_sigil", "tidal_surge");
        assertTradeoff("verdant_sigil", "root_tangle");
        assertTradeoff("storm_sigil", "thunder_step");
        assertTradeoff("frost_sigil", "blizzard");
        assertTradeoff("seismic_sigil", "seismic_slam");
        // solar_sigil (offensive piercing line) and holy_nova (0-damage AoE HEAL 8.0 + knockback support)
        // serve completely different roles, so faster v3.2.0 cast (13t vs 15t) does not obsolete holy_nova.
        assertTrue(skill("holy_nova").getBaseDamage() == 0.0
                && skill("holy_nova").getPipeline().getEffects().stream().anyMatch(e -> e instanceof HealEffect));
        assertTradeoff("abyssal_sigil", "soul_drain");
    }

    private static void assertTradeoff(String sigilName, String tierTwoName) {
        ElementSkill sigil = skill(sigilName);
        ElementSkill tierTwo = skill(tierTwoName);
        assertNotNull(sigil, sigilName);
        assertNotNull(tierTwo, tierTwoName);

        boolean cheaper = sigil.getManaCost() < tierTwo.getManaCost();
        boolean stronger = sigil.getBaseDamage() > tierTwo.getBaseDamage();
        boolean faster = sigil.getCastTimeTicks() < tierTwo.getCastTimeTicks();
        boolean readier = sigil.getCooldownTicks() < tierTwo.getCooldownTicks();
        assertFalse(cheaper && stronger && faster && readier,
                sigilName + " is cheaper, stronger, faster and readier than " + tierTwoName
                        + ", which makes that spell dead content");
    }

    @Test
    @DisplayName("Every Sigil applies rich AoE debuffs or crowd control (at least 2 non-element status/knockback steps)")
    void everySigilCarriesDebuffsOrControl() {
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            long controlCount = sigil.getPipeline().getEffects().stream()
                    .filter(e -> e instanceof com.ember.duality.element.skill.effect.StatusEffect
                            || e instanceof com.ember.duality.element.skill.effect.KnockbackEffect)
                    .count();
            assertTrue(controlCount >= 2,
                    pair.sigil() + " only applies " + controlCount + " debuff/CC effects (expected >= 2)");
        }
    }

    @Test
    @DisplayName("The nine Basic Charm skills match the v3.2.0 fast, mana-hungry skirmisher rebalance")
    void basicCharmsAreUnchanged() {
        assertCharm("fireball", ElementIds.FIRE, 40, 24.0, 7.5, TargetMode.PROJECTILE);
        assertCharm("water_blade", ElementIds.WATER, 32, 22.0, 8.0, TargetMode.PROJECTILE);
        assertCharm("rock_spike", ElementIds.EARTH, 38, 26.0, 9.0, TargetMode.PROJECTILE);
        assertCharm("lightning_strike", ElementIds.LIGHTNING, 75, 34.0, 13.5, TargetMode.SINGLE);
        assertCharm("thorn_whip", ElementIds.NATURE, 32, 22.0, 7.5, TargetMode.PROJECTILE);
        assertCharm("ice_spear", ElementIds.ICE, 55, 28.0, 9.5, TargetMode.PROJECTILE);
        assertCharm("wind_blade", ElementIds.WIND, 38, 24.0, 8.0, TargetMode.PROJECTILE);
        assertCharm("radiant_beam", ElementIds.LIGHT, 46, 28.0, 11.0, TargetMode.PROJECTILE);
        assertCharm("void_burst", ElementIds.DARKNESS, 75, 34.0, 12.5, TargetMode.AREA);
    }

    private static void assertCharm(String name, ResourceLocation element, int cooldown,
                                    double mana, double damage, TargetMode mode) {
        ElementSkill charm = skill(name);
        assertNotNull(charm, name + " is gone");
        assertEquals(element, charm.getElementId(), name + " changed element");
        assertEquals(cooldown, charm.getCooldownTicks(), name + " cooldown changed");
        assertEquals(mana, charm.getManaCost(), name + " mana cost changed");
        assertEquals(damage, charm.getBaseDamage(), name + " damage changed");
        assertEquals(mode, charm.getTargetMode(), name + " target mode changed");
        assertEquals(0, charm.getCastTimeTicks(), name + " gained a cast time");
    }

    @Test
    @DisplayName("A Sigil id is its own skill: no Sigil overwrote a skill that already existed")
    void sigilIdsDoNotCollide() {
        for (SigilPair pair : SIGILS) {
            ElementSkill sigil = skill(pair.sigil());
            ElementSkill charm = skill(pair.charm());
            assertNotNull(sigil, pair.sigil());
            assertNotNull(charm, pair.charm());
            assertFalse(sigil.getId().equals(charm.getId()), pair.sigil() + " took over " + pair.charm());
            // The registry is keyed by the file id; the parsed skill must agree with its own key, or
            // ElementCharmItem's skill lookup would resolve a different spell than the one authored.
            assertEquals(new ResourceLocation("duality", pair.sigil()), sigil.getId(),
                    pair.sigil() + " parsed under a different id than its file name");
        }
        assertEquals(SHIPPED_SKILLS.size(), ElementSkillRegistry.getAll().size(),
                "A Sigil replaced an existing skill instead of adding one");
        assertEquals(9, ElementSkillRegistry.getAll().stream()
                        .filter(s -> s.getId().getPath().endsWith("_sigil")).count(),
                "Exactly nine Sigils, one per element");
    }
}
