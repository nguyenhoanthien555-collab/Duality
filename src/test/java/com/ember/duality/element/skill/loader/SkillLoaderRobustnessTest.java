package com.ember.duality.element.skill.loader;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillEffectType;
import com.ember.duality.element.skill.effect.SpawnProjectileEffect;
import com.ember.duality.element.skill.target.TargetMode;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What {@link SkillLoader} does with a definition an author got wrong.
 *
 * <p>Skills are datapack content, so every field is something a person typed, and the loader's job on a
 * bad value is to be legible about it. Three ways it was not:
 *
 * <ul>
 *   <li>an unrecognised {@code target} was swallowed and became {@code SINGLE}, so a skill written as
 *       {@code "aoe"} hit one entity instead of a radius and read as a balance problem;
 *   <li>{@code SPAWN_ENTITY} — the type {@link SpawnProjectileEffect} itself reports — was the one
 *       spelling the parser rejected, because only the {@code SPAWN_PROJECTILE} keyword was matched;
 *   <li>{@code CUSTOM} has no effect class, and parsed to null, which the caller skips in silence.
 * </ul>
 *
 * <p>The shipped-content tests are the other half: they assert the 43 definitions the mod ships actually
 * round-trip through the loader, so a fallback that now logs is also never silently taken in production.
 */
class SkillLoaderRobustnessTest {

    private static final String DIR = "data/duality/duality/skills";
    private static final ResourceLocation SYNTHETIC = new ResourceLocation("duality", "synthetic_skill");

    @AfterAll
    static void clearRegistry() {
        ElementSkillRegistry.clear();
    }

    /** Loads one synthetic definition through the real loader; {@code fields} is appended JSON. */
    private static ElementSkill load(String fields) {
        String json = "{\"id\":\"duality:synthetic_skill\",\"element_id\":\"duality:fire\"" + fields + "}";
        SkillLoader.INSTANCE.apply(
                Map.of(SYNTHETIC, JsonParser.parseString(json)), null, null);
        ElementSkill skill = ElementSkillRegistry.get(SYNTHETIC);
        assertNotNull(skill, "the definition did not load at all: " + json);
        return skill;
    }

    private static JsonObject shipped(String name) {
        String path = DIR + "/" + name + ".json";
        try (InputStream stream = SkillLoaderRobustnessTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(stream, "missing shipped skill: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static String effect(String type) {
        return "{\"type\":\"" + type + "\"}";
    }

    private static String effects(String... entries) {
        return ",\"effects\":[" + String.join(",", entries) + "]";
    }

    // ═══════════════════════════════════════════
    // TARGET MODE
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("A definition with no target declared casts at a single entity")
    void omittedTargetDefaultsToSingle() {
        assertSame(TargetMode.SINGLE, load("").getTargetMode());
    }

    @Test
    @DisplayName("An authored target is matched regardless of case")
    void authoredTargetIsCaseInsensitive() {
        assertSame(TargetMode.AREA, load(",\"target\":\"area\"").getTargetMode(),
                "the shipped files are upper-case, but nothing stops a datapack from being lower-case");
        assertSame(TargetMode.PROJECTILE, load(",\"target\":\"Projectile\"").getTargetMode());
    }

    @Test
    @DisplayName("An unrecognised target falls back without discarding the rest of the skill")
    void unknownTargetFallsBackWithoutDroppingTheSkill() {
        ElementSkill skill = load(",\"target\":\"aoe\",\"base_damage\":7.5,\"range\":12.0");

        assertSame(TargetMode.SINGLE, skill.getTargetMode(),
                "SINGLE is the documented fallback; the point of the fix is that it is now logged");
        // Falling back must not cost the definition anything else — the skill is still castable, which is
        // exactly why the mistake was invisible before: nothing about it looked broken.
        assertEquals(7.5, skill.getBaseDamage(), 1.0e-9);
        assertEquals(12.0, skill.getRange(), 1.0e-9);
        assertEquals(new ResourceLocation("duality", "fire"), skill.getElementId());
    }

    @Test
    @DisplayName("Every shipped skill round-trips the target mode it declares")
    void everyShippedSkillKeepsItsAuthoredTargetMode() {
        ShippedSkills.loadAll();
        List<String> wrong = new ArrayList<>();
        int checked = 0;

        for (String name : ShippedSkills.names()) {
            JsonObject raw = shipped(name);
            if (!raw.has("target")) {
                continue;
            }
            String authored = raw.get("target").getAsString();
            ElementSkill skill = ElementSkillRegistry.get(new ResourceLocation(raw.get("id").getAsString()));
            if (skill == null) {
                wrong.add(name + " did not register");
                continue;
            }
            if (!skill.getTargetMode().name().equals(authored.toUpperCase(Locale.ROOT))) {
                wrong.add(name + " declares target '" + authored + "' but loaded as "
                        + skill.getTargetMode());
            }
            checked++;
        }
        assertTrue(checked > 0, "no shipped skill declares a target");
        assertTrue(wrong.isEmpty(),
                "These shipped skills do not cast the way their JSON says, because the target name is "
                        + "not a TargetMode constant: " + wrong);
    }

    // ═══════════════════════════════════════════
    // EFFECT TYPES
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("SPAWN_ENTITY and the SPAWN_PROJECTILE keyword build the same effect")
    void bothSpawnSpellingsBuildTheSameEffect() {
        // SPAWN_ENTITY is what SpawnProjectileEffect.getType() returns, so an author reading the enum
        // would write it — and it was the only spelling that produced nothing.
        List<SkillEffect> viaConstant = load(effects(effect("SPAWN_ENTITY"))).getPipeline().getEffects();
        List<SkillEffect> viaKeyword = load(effects(effect("SPAWN_PROJECTILE"))).getPipeline().getEffects();

        assertEquals(1, viaConstant.size(), "SPAWN_ENTITY must produce an effect, not be skipped");
        assertEquals(1, viaKeyword.size());
        assertSame(viaKeyword.get(0).getClass(), viaConstant.get(0).getClass(),
                "the two spellings must build the same effect class");
        assertSame(SkillEffectType.SPAWN_ENTITY, viaConstant.get(0).getType());
        assertTrue(viaConstant.get(0) instanceof SpawnProjectileEffect);
    }

    @Test
    @DisplayName("A spawn effect honours the projectile it names, whichever spelling declared it")
    void spawnEffectsReadTheSameProjectileField() {
        String named = ",\"effects\":[{\"type\":\"%s\",\"element\":\"duality:ice_spear\"}]";
        assertEquals(1, load(String.format(named, "SPAWN_ENTITY")).getPipeline().getEffects().size());
        assertEquals(1, load(String.format(named, "SPAWN_PROJECTILE")).getPipeline().getEffects().size());
        // Both go through the same projectileId(), so a change to one cannot silently skip the other.
        assertSame(SkillEffectType.SPAWN_ENTITY,
                load(String.format(named, "SPAWN_ENTITY")).getPipeline().getEffects().get(0).getType());
    }

    @Test
    @DisplayName("CUSTOM is skipped without taking the rest of the pipeline with it")
    void customEffectIsSkipped() {
        List<SkillEffect> pipeline = load(effects(effect("CUSTOM"),
                "{\"type\":\"DAMAGE\",\"value\":6.0}")).getPipeline().getEffects();

        assertEquals(1, pipeline.size(), "the DAMAGE effect must survive the skipped CUSTOM");
        assertSame(SkillEffectType.DAMAGE, pipeline.get(0).getType());
    }

    @Test
    @DisplayName("A skill whose only effect is unusable registers with an empty pipeline")
    void unusableSoleEffectLeavesAnEmptyPipeline() {
        // Documents why the CUSTOM branch logs: an explicit effects array suppresses the default
        // damage-and-apply fallback, so this really is a cast that fires and does nothing.
        assertTrue(load(effects(effect("CUSTOM"))).getPipeline().getEffects().isEmpty());
    }

    @Test
    @DisplayName("An effect type that is not a constant at all is skipped, not fatal")
    void unknownEffectTypeIsSkipped() {
        List<SkillEffect> pipeline = load(effects(effect("NOT_A_REAL_EFFECT"),
                "{\"type\":\"HEAL\",\"value\":4.0}")).getPipeline().getEffects();

        assertEquals(1, pipeline.size(), "the HEAL effect must survive the unknown type");
        assertSame(SkillEffectType.HEAL, pipeline.get(0).getType());
    }

    @Test
    @DisplayName("No shipped skill declares an effect type the loader cannot build")
    void noShippedSkillDeclaresAnUnusableEffectType() {
        List<String> unusable = new ArrayList<>();
        for (String name : ShippedSkills.names()) {
            JsonObject raw = shipped(name);
            collectUnusable(raw.get("effects"), name, unusable);
            if (raw.has("field") && raw.get("field").isJsonObject()) {
                collectUnusable(raw.getAsJsonObject("field").get("effects"), name + " (field)", unusable);
            }
        }
        assertTrue(unusable.isEmpty(),
                "These declared effects are dropped at load, so the skill casts without them: " + unusable);
    }

    private static void collectUnusable(JsonElement effects, String where, List<String> out) {
        if (effects == null || !effects.isJsonArray()) {
            return;
        }
        for (JsonElement element : effects.getAsJsonArray()) {
            JsonElement type = element.getAsJsonObject().get("type");
            if (type == null) {
                out.add(where + ": an effect with no type");
                continue;
            }
            String name = type.getAsString().toUpperCase(Locale.ROOT);
            if (name.equals("SPAWN_PROJECTILE")) {
                continue;
            }
            if (name.equals("CUSTOM")) {
                out.add(where + ": CUSTOM has no effect class");
                continue;
            }
            try {
                SkillEffectType.valueOf(name);
            } catch (IllegalArgumentException e) {
                out.add(where + ": '" + type.getAsString() + "' is not a SkillEffectType");
            }
        }
    }
}
