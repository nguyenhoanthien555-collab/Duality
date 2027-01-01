package com.ember.duality.element.monster;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.loader.ShippedSkills;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * §8: a monster's spell must be its own element's Basic Charm spell, and nothing else.
 *
 * <p>Read against the real shipped skill JSON through the real loader, so the element a Fire Monster would
 * cast is the element the Fire Basic Charm actually declares — not a value restated in the test.
 */
class ElementalMonsterSpellMatchTest {

    /** The Basic Charm skill each element's charm casts, as shipped. */
    private static final Map<ResourceLocation, ResourceLocation> BASIC_CHARM_SKILLS = new LinkedHashMap<>();

    static {
        BASIC_CHARM_SKILLS.put(ElementIds.FIRE, new ResourceLocation("duality", "fireball"));
        BASIC_CHARM_SKILLS.put(ElementIds.WATER, new ResourceLocation("duality", "water_blade"));
        BASIC_CHARM_SKILLS.put(ElementIds.EARTH, new ResourceLocation("duality", "rock_spike"));
        BASIC_CHARM_SKILLS.put(ElementIds.LIGHTNING, new ResourceLocation("duality", "lightning_strike"));
        BASIC_CHARM_SKILLS.put(ElementIds.NATURE, new ResourceLocation("duality", "thorn_whip"));
        BASIC_CHARM_SKILLS.put(ElementIds.ICE, new ResourceLocation("duality", "ice_spear"));
        BASIC_CHARM_SKILLS.put(ElementIds.WIND, new ResourceLocation("duality", "wind_blade"));
        BASIC_CHARM_SKILLS.put(ElementIds.LIGHT, new ResourceLocation("duality", "radiant_beam"));
        BASIC_CHARM_SKILLS.put(ElementIds.DARKNESS, new ResourceLocation("duality", "void_burst"));
    }

    @BeforeAll
    static void loadShippedSkills() {
        ElementSkillRegistry.clear();
        assertTrue(ShippedSkills.loadAll() > 0, "No shipped skills were loaded");
    }

    @AfterAll
    static void unloadShippedSkills() {
        ElementSkillRegistry.clear();
    }

    @Test
    @DisplayName("All nine elements are covered, so every monster element resolves to a spell")
    void everyElementHasABasicCharmSkill() {
        assertEquals(9, BASIC_CHARM_SKILLS.size());
        for (ResourceLocation elementId : ElementIds.getBuiltInElements()) {
            assertTrue(BASIC_CHARM_SKILLS.containsKey(elementId),
                    "No Basic Charm skill mapped for " + elementId);
        }
    }

    @Test
    @DisplayName("Each shipped Basic Charm skill declares the element it belongs to")
    void shippedSkillsDeclareTheirElement() {
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : BASIC_CHARM_SKILLS.entrySet()) {
            ElementSkill skill = ElementSkillRegistry.lookup(entry.getValue());
            assertNotNull(skill, "Missing shipped skill " + entry.getValue());
            assertEquals(entry.getKey(), skill.getElementId(),
                    entry.getValue() + " must declare element " + entry.getKey());
        }
    }

    @Test
    @DisplayName("A monster's own element matches its spell")
    void monsterElementMatchesItsOwnSpell() {
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : BASIC_CHARM_SKILLS.entrySet()) {
            ElementSkill skill = ElementSkillRegistry.lookup(entry.getValue());
            assertTrue(ElementalMonsterSpellcaster.matchesElement(skill, entry.getKey()),
                    "A " + entry.getKey() + " monster must be allowed to cast " + entry.getValue());
        }
    }

    @Test
    @DisplayName("A monster cannot cast another element's spell: 72 of 81 pairings are rejected")
    void crossElementCastsRejected() {
        int matched = 0;
        int rejected = 0;
        for (ResourceLocation monsterElement : BASIC_CHARM_SKILLS.keySet()) {
            for (Map.Entry<ResourceLocation, ResourceLocation> entry : BASIC_CHARM_SKILLS.entrySet()) {
                ElementSkill skill = ElementSkillRegistry.lookup(entry.getValue());
                boolean allowed = ElementalMonsterSpellcaster.matchesElement(skill, monsterElement);
                if (monsterElement.equals(entry.getKey())) {
                    assertTrue(allowed, monsterElement + " must match its own spell");
                    matched++;
                } else {
                    assertFalse(allowed,
                            "A " + monsterElement + " monster must not cast " + entry.getValue());
                    rejected++;
                }
            }
        }
        assertEquals(9, matched);
        assertEquals(72, rejected);
    }

    @Test
    @DisplayName("A missing element on either side is a mismatch, not a wildcard")
    void nullsAreMismatches() {
        ElementSkill fireball = ElementSkillRegistry.lookup(BASIC_CHARM_SKILLS.get(ElementIds.FIRE));
        assertNotNull(fireball);

        assertFalse(ElementalMonsterSpellcaster.matchesElement(fireball, null),
                "A monster with no element must not be allowed to cast");
        assertFalse(ElementalMonsterSpellcaster.matchesElement(null, ElementIds.FIRE),
                "A missing skill must not be allowed to cast");
        assertFalse(ElementalMonsterSpellcaster.matchesElement(null, null));
    }

    @Test
    @DisplayName("Every shipped skill the monster path can resolve has an element and a positive cooldown")
    void shippedSkillsAreCastable() {
        for (ResourceLocation skillId : BASIC_CHARM_SKILLS.values()) {
            ElementSkill skill = ElementSkillRegistry.lookup(skillId);
            assertNotNull(skill, "Missing shipped skill " + skillId);
            assertNotNull(skill.getElementId(), skillId + " has no element to match against");
            assertTrue(skill.getCooldownTicks() > 0,
                    skillId + " must have a cooldown for the monster multiplier to scale");
            assertTrue(skill.getRange() > 0.0, skillId + " must have a range for the target check");
        }
    }

    @Test
    @DisplayName("The monster cooldown for each shipped spell is longer than the player's")
    void everyShippedSpellIsSlowerForAMonster() {
        for (ResourceLocation skillId : BASIC_CHARM_SKILLS.values()) {
            ElementSkill skill = ElementSkillRegistry.lookup(skillId);
            assertNotNull(skill);
            int playerTicks = skill.getCooldownTicks();
            int monsterTicks = ElementalMonsterSpellcaster.monsterCooldownTicks(playerTicks, 1.5f);
            assertTrue(monsterTicks > playerTicks,
                    skillId + ": monster " + monsterTicks + " must exceed player " + playerTicks);
            assertEquals(
                    Math.max(ElementalMonsterSpellcaster.MIN_MONSTER_COOLDOWN_TICKS,
                            (int) Math.ceil(playerTicks * 1.5)),
                    monsterTicks, skillId.toString());
        }
    }

    @Test
    @DisplayName("No element maps to two different spells, so a monster's spell is unambiguous")
    void mappingIsInjective() {
        assertEquals(BASIC_CHARM_SKILLS.size(),
                BASIC_CHARM_SKILLS.values().stream().distinct().count(),
                "Two elements share a Basic Charm skill");
    }
}
