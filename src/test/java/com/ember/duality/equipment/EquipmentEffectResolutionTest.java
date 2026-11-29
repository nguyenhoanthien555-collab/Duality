package com.ember.duality.equipment;

import com.ember.duality.artifact.effect.ArtifactEffect;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.artifact.effect.ArtifactEffectType;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.AttributeEffectType;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ElementScope;
import com.ember.duality.equipment.effect.builtin.ExperienceBonusEffectType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sections K and L — the artifact and relic equip-to-effect path, as far as it is testable headlessly.
 *
 * <p>The profile tables themselves live inside {@code ArtifactEffectRegistry.onCommonSetup}, a Forge
 * lifecycle handler that cannot run outside ModLauncher, so the built profiles are out of reach here.
 * What is reachable is the seam every one of them passes through: a profile declares behaviour as
 * legacy string ids and element scope tokens, and {@link EquipmentEffectResolver} turns those into the
 * typed {@link EquipmentEffect}s the engine executes. That conversion is pure, so it can be driven
 * directly, and the declarations themselves can be read out of the source that authors them.
 *
 * <p>Both failure modes this guards are silent. An id the registry does not know is logged at warn
 * level and dropped, and an element scope token with a typo in it falls through to the neutral
 * alignment — in each case the item ships wearable, tooltipped, and doing nothing it claims to do.
 */
class EquipmentEffectResolutionTest {

    /** Root of the mod sources, relative to the gradle test working directory. */
    private static final Path SOURCE_ROOT = Path.of("src", "main", "java", "com", "ember", "duality");

    /** {@code addEffect("some_id")} — a profile claiming a legacy effect. */
    private static final Pattern ADD_EFFECT = Pattern.compile("addEffect\\(\"([^\"]+)\"\\)");

    /**
     * Every place an element scope token is authored: {@code relicDamage("universal", …)} and the
     * {@code param("element", "light")} form used by directly-declared typed effects.
     */
    private static final Pattern ELEMENT_TOKEN = Pattern.compile(
            "relicDamage\\(\"([^\"]+)\"|param\\(\"element\",\\s*\"([^\"]+)\"\\)");

    /** Reads every {@code .java} file under the mod source root as one string. */
    private static String allSources() throws IOException {
        StringBuilder sb = new StringBuilder(1 << 20);
        try (Stream<Path> paths = Files.walk(SOURCE_ROOT)) {
            for (Path p : paths.filter(p -> p.getFileName().toString().endsWith(".java")).toList()) {
                sb.append(Files.readString(p)).append('\n');
            }
        }
        return sb.toString();
    }

    /** A profile carrying exactly the legacy ids under test and nothing else. */
    private record TestProfile(List<String> effects) implements EquipmentProfile {
        @Nonnull
        @Override
        public ResourceLocation getEquipmentId() {
            return new ResourceLocation("duality", "test_profile");
        }

        @Nonnull
        @Override
        public String getDisplayName() {
            return "Test Profile";
        }

        @Nonnull
        @Override
        public String getRarity() {
            return "EPIC";
        }

        @Nonnull
        @Override
        public List<String> getEffects() {
            return effects;
        }

        @Nonnull
        @Override
        public List<EquipmentEffect> getEquipmentEffects() {
            return List.of();
        }
    }

    private static EquipmentEffect resolveOne(String legacyId) {
        List<EquipmentEffect> resolved = EquipmentEffectResolver.resolve(new TestProfile(List.of(legacyId)));
        assertEquals(1, resolved.size(), legacyId + " must resolve to exactly one typed effect");
        return resolved.get(0);
    }

    // ═══════════════════════════════════════════
    // NOTHING IS SILENTLY DROPPED
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Every legacy id the shipped profiles declare resolves to a typed effect")
    void everyDeclaredLegacyIdResolves() throws IOException {
        TreeSet<String> declared = new TreeSet<>();
        Matcher m = ADD_EFFECT.matcher(allSources());
        while (m.find()) {
            declared.add(m.group(1));
        }
        assertFalse(declared.isEmpty(), "No addEffect(\"...\") declarations found — did the profiles move?");

        List<String> unresolvable = new ArrayList<>();
        for (String id : declared) {
            if (ArtifactEffectRegistry.get(id) == null) {
                unresolvable.add(id);
            }
        }
        assertTrue(unresolvable.isEmpty(),
                "These declared effect ids resolve to nothing, so the items carrying them wear inert: "
                        + unresolvable);

        // Registered is not the same as convertible: each must also survive the switch.
        for (String id : declared) {
            assertNotNull(resolveOne(id), id + " is registered but produced no typed effect");
        }
    }

    @Test
    @DisplayName("An unknown id is dropped without taking the rest of the profile with it")
    void unknownIdDoesNotAbortResolution() {
        List<EquipmentEffect> resolved = EquipmentEffectResolver.resolve(
                new TestProfile(List.of("max_health", "no_such_effect_id", "movement_speed")));
        assertEquals(2, resolved.size(), "the two known ids must still resolve around the unknown one");
    }

    @Test
    @DisplayName("Every ArtifactEffectType has a conversion, so no type falls through")
    void everyEffectTypeConverts() {
        assertEquals(7, ArtifactEffectType.values().length,
                "A new ArtifactEffectType needs a case in EquipmentEffectResolver.convertLegacy "
                        + "and a representative id below");

        // convertLegacy's switch has no default, so a missing case is a compile error. This asserts the
        // runtime half: that each type is actually reachable from a registered id.
        for (ArtifactEffectType type : ArtifactEffectType.values()) {
            String representative = switch (type) {
                case DAMAGE_BONUS -> "darkness_damage";
                case DEFENSE_BONUS -> "defense_bonus";
                case EXPERIENCE_BONUS -> "experience_bonus";
                case MOVEMENT_SPEED -> "movement_speed";
                case MAX_HEALTH -> "max_health";
                case KNOCKBACK_RESIST -> "knockback_resist";
                case ARMOR_TOUGHNESS -> "armor_toughness";
            };
            ArtifactEffect legacy = ArtifactEffectRegistry.get(representative);
            assertNotNull(legacy, representative + " is not registered");
            assertSame(type, legacy.type(), representative + " no longer carries type " + type);
            assertNotNull(resolveOne(representative), type + " produced no typed effect");
        }
    }

    // ═══════════════════════════════════════════
    // DEFENSE IS PROPORTIONAL, NOT ARMOR POINTS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("defense_bonus reduces incoming damage proportionally")
    void defenseIsProportionalDamageReduction() {
        EquipmentEffect weak = resolveOne("defense_bonus");
        assertEquals(DamageScaleEffectType.ID, weak.typeId(),
                "defense must scale the damage exchange, not add armor points — 0.1 of a point against "
                        + "a netherite chestplate's 8 is not the advertised 10%");
        assertEquals(EquipmentTrigger.DAMAGE_TAKEN, weak.trigger());
        assertEquals(0.90, weak.params().getDouble("factor", -1), 1.0e-9);

        EquipmentEffect strong = resolveOne("defense_bonus_strong");
        assertEquals(DamageScaleEffectType.ID, strong.typeId());
        assertEquals(EquipmentTrigger.DAMAGE_TAKEN, strong.trigger());
        assertEquals(0.85, strong.params().getDouble("factor", -1), 1.0e-9);

        assertTrue(strong.params().getDouble("factor", 1) < weak.params().getDouble("factor", 1),
                "the strong variant must prevent more damage, not less");
    }

    // ═══════════════════════════════════════════
    // ATTRIBUTE OPERATIONS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Flat attribute bonuses use ADDITION and speed uses MULTIPLY_BASE")
    void attributeOperationsMatchTheirUnits() {
        // MULTIPLY_BASE multiplies the attribute's base value, so a flat bonus on an attribute whose
        // base is 0 — knockback resistance, armor toughness — would grant exactly nothing.
        assertAttribute("max_health", "minecraft:generic.max_health", "ADDITION", 4.0);
        assertAttribute("knockback_resist", "minecraft:generic.knockback_resistance", "ADDITION", 0.35);
        assertAttribute("armor_toughness", "minecraft:generic.armor_toughness", "ADDITION", 2.0);
        assertAttribute("movement_speed", "minecraft:generic.movement_speed", "MULTIPLY_BASE", 0.08);
    }

    private static void assertAttribute(String legacyId, String attribute, String operation, double value) {
        EquipmentEffect effect = resolveOne(legacyId);
        assertEquals(AttributeEffectType.ID, effect.typeId(), legacyId + " must be an attribute effect");
        assertEquals(EquipmentTrigger.PASSIVE, effect.trigger(), legacyId + " must apply while worn");
        assertEquals(attribute, effect.params().getString("attribute", ""), legacyId + " attribute");
        assertEquals(operation, effect.params().getString("operation", ""), legacyId + " operation");
        assertEquals(value, effect.params().getDouble("value", -1), 1.0e-9, legacyId + " value");
        assertFalse(effect.params().getString("slug", "").isEmpty(),
                legacyId + " needs a slug: it seeds the modifier UUID, and two attribute effects "
                        + "sharing one would overwrite each other");
    }

    @Test
    @DisplayName("Each attribute effect carries a distinct slug, so none overwrites another")
    void attributeSlugsAreDistinct() {
        Set<String> slugs = new TreeSet<>();
        for (String id : List.of("max_health", "knockback_resist", "armor_toughness", "movement_speed")) {
            String slug = resolveOne(id).params().getString("slug", "");
            assertTrue(slugs.add(slug),
                    id + " reuses slug '" + slug + "' — the modifier UUID is derived from it, so one "
                            + "of the two bonuses would silently replace the other on a wearer");
        }
    }

    // ═══════════════════════════════════════════
    // EXPERIENCE
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("experience_bonus binds to XP gain, not to a combat trigger")
    void experienceBonusBindsToXpGain() {
        EquipmentEffect effect = resolveOne("experience_bonus");
        assertEquals(ExperienceBonusEffectType.ID, effect.typeId());
        assertEquals(EquipmentTrigger.XP_GAIN, effect.trigger(),
                "on any other trigger the bonus never fires — nothing else reads it");
        assertEquals(0.15, effect.params().getDouble("value", -1), 1.0e-9);
    }

    // ═══════════════════════════════════════════
    // ELEMENT SCOPE — WHERE A DAMAGE BONUS LANDS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Damage bonuses carry their declared element on the skill-damage trigger")
    void damageBonusesAreElementScoped() {
        assertDamage("darkness_damage", "darkness", 0.10);
        assertDamage("light_damage", "light", 0.10);
        assertDamage("darkness_damage_epic", "darkness", 0.12);
        assertDamage("light_damage_epic", "light", 0.12);
        assertDamage("balanced_damage", "balanced", 0.08);
    }

    private static void assertDamage(String legacyId, String element, double value) {
        EquipmentEffect effect = resolveOne(legacyId);
        assertEquals(ElementDamageEffectType.ID, effect.typeId(), legacyId + " must be an element damage effect");
        assertEquals(EquipmentTrigger.SKILL_DAMAGE, effect.trigger(),
                legacyId + " must bind to SKILL_DAMAGE — that is the trigger the damage path reads");
        assertEquals(element, effect.params().getString("element", ""), legacyId + " element");
        assertEquals(value, effect.params().getDouble("value", -1), 1.0e-9, legacyId + " value");
    }

    @Test
    @DisplayName("Only universal scopes reach melee, which is what the tooltips promise")
    void alignmentScopedBonusesAreSpellsOnly() {
        // A sword swing carries no element, so there is nothing for an alignment-scoped bonus to match.
        assertTrue(ElementScope.isUniversal("balanced"), "balanced must reach every element");
        assertTrue(ElementScope.isUniversal("universal"), "universal must reach every element");
        assertFalse(ElementScope.isUniversal("darkness"), "darkness is alignment-scoped");
        assertFalse(ElementScope.isUniversal("dark"), "dark is alignment-scoped");
        assertFalse(ElementScope.isUniversal("light"), "light is alignment-scoped");
        assertFalse(ElementScope.isUniversal("duality:fire"), "a named element matches only itself");

        // The label is player-facing: it is what distinguishes the two cases on a tooltip.
        assertEquals("Universal", ElementScope.label("balanced"));
        assertEquals("Universal", ElementScope.label("universal"));
        assertEquals("Darkness", ElementScope.label("darkness"));
        assertEquals("Darkness", ElementScope.label("dark"));
    }

    @Test
    @DisplayName("Every authored element scope token is one the matcher recognises")
    void authoredElementTokensAreRecognised() throws IOException {
        TreeSet<String> tokens = new TreeSet<>();
        Matcher m = ELEMENT_TOKEN.matcher(allSources());
        while (m.find()) {
            String token = m.group(1) != null ? m.group(1) : m.group(2);
            tokens.add(token);
        }
        assertFalse(tokens.isEmpty(), "No element scope tokens found — did the declarations move?");

        // alignmentOf falls through to the neutral alignment for anything it does not know, so a typo
        // does not throw: it produces a bonus that quietly applies to neutral elements instead of the
        // intended one. Only a literal "neutral" is allowed to land there.
        String neutral = ElementScope.alignmentOf("neutral");
        List<String> suspect = new ArrayList<>();
        for (String token : tokens) {
            if (ElementScope.isUniversal(token) || token.indexOf(':') >= 0 || token.equals("neutral")) {
                continue;
            }
            if (ElementScope.alignmentOf(token).equals(neutral)) {
                suspect.add(token);
            }
        }
        assertTrue(suspect.isEmpty(),
                "These authored scope tokens fall through to the neutral alignment, so the bonuses "
                        + "declaring them apply to the wrong elements: " + suspect);
    }

    // ═══════════════════════════════════════════
    // PASS-THROUGH AND SHARING
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("A profile with no legacy ids and no curse resolves to nothing")
    void emptyProfileResolvesEmpty() {
        assertTrue(EquipmentEffectResolver.resolve(new TestProfile(List.of())).isEmpty(),
                "an empty profile must not fabricate effects");
    }

    @Test
    @DisplayName("Resolution is immutable, so one wearer cannot mutate a shared profile's effects")
    void resolvedListIsImmutable() {
        List<EquipmentEffect> resolved = EquipmentEffectResolver.resolve(new TestProfile(List.of("max_health")));
        // Effect instances are shared across every player wearing the item; a mutable list here would
        // let one wearer's dispatch edit another's.
        assertThrows(UnsupportedOperationException.class, () -> resolved.add(resolved.get(0)));
    }
}
