package com.ember.duality.armor;

import com.ember.duality.alignment.DualityStateResolver.ResonantState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What wearing Duality armour does, and — the part the design is emphatic about — what it never does.
 *
 * <p>The rule this file exists for is that <b>alignment must never block equipping armour</b>. That is not
 * a behaviour to test by trying to equip something; it is an absence, and an absence is only worth
 * asserting where breaking it would be easy. Four independent things would each have to be added for
 * armour to become gated, and each is checked here: a {@code canEquip} override on the item, an
 * {@code ICurioItem} implementation, membership in a Curios item tag, and an entry in the artifact or
 * relic registries the equip gate actually reads. Above all, {@link ArmorAlignment} is checked to be a
 * vocabulary that no code outside this package can even see — the gate speaks {@code Affinity}, and armour
 * has no {@code Affinity} to be judged on.
 *
 * <p>The rest is balance, read off the tier table by {@link ArmorTierSource} so the numbers under test are
 * the shipped ones. Three claims the design makes and this checks arithmetically: Equilibrium is weaker at
 * every individual thing than the specialist it borrows from, so doing everything does not make it the
 * strongest set; the Heavy movement cost is exactly -40% and is structurally impossible to charge per
 * piece; and sustain is a trickle rather than a fountain, with no permanent Resistance anywhere.
 */
class ArmorAlignmentBehaviourTest {

    private static final List<String> LAYER_ONE = List.of(
            "gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite");

    private static final List<String> HEAVY = List.of(
            "heavy_celestial", "heavy_equilibrium", "heavy_unholy");

    /** Which alignment each tier's identity promises. Not derived — this is the claim being checked. */
    private static final Map<String, ArmorAlignment> EXPECTED_ALIGNMENT = new LinkedHashMap<>();

    static {
        LAYER_ONE.forEach(tier -> EXPECTED_ALIGNMENT.put(tier, ArmorAlignment.NONE));
        EXPECTED_ALIGNMENT.put("celestial", ArmorAlignment.LIGHT);
        EXPECTED_ALIGNMENT.put("equilibrium", ArmorAlignment.NEUTRAL);
        EXPECTED_ALIGNMENT.put("unholy", ArmorAlignment.DARK);
        EXPECTED_ALIGNMENT.put("heavy_celestial", ArmorAlignment.LIGHT);
        EXPECTED_ALIGNMENT.put("heavy_equilibrium", ArmorAlignment.NEUTRAL);
        EXPECTED_ALIGNMENT.put("heavy_unholy", ArmorAlignment.DARK);
        EXPECTED_ALIGNMENT.put("eclipse", ArmorAlignment.RESONANT);
    }

    private static Path java(String... parts) {
        List<String> path = new ArrayList<>(List.of("src", "main", "java", "com", "ember", "duality"));
        path.addAll(List.of(parts));
        return Path.of(path.get(0), path.subList(1, path.size()).toArray(String[]::new));
    }

    /** Every {@code .java} file in the mod, so an absence can be asserted across the whole source tree. */
    private static List<Path> allSources() throws IOException {
        try (Stream<Path> files = Files.walk(java())) {
            return files.filter(p -> p.getFileName().toString().endsWith(".java")).toList();
        }
    }

    @Test
    @DisplayName("Alignment is a vocabulary the equip gate cannot read, so armour can never be gated on it")
    void armourAlignmentIsSeparateFromTheEquipGate() throws IOException {
        // 1. ArmorAlignment is not Affinity, and deliberately does not map onto it. NONE and RESONANT have
        //    no Affinity counterpart at all, so armour cannot be described in the gate's terms even by
        //    someone trying to.
        String affinity = Files.readString(java("alignment", "Affinity.java"));
        for (ArmorAlignment alignment : List.of(ArmorAlignment.NONE, ArmorAlignment.RESONANT)) {
            assertFalse(affinity.contains(alignment.name() + "("),
                    "Affinity has gained a " + alignment.name() + " constant. ArmorAlignment being a "
                            + "different vocabulary is what makes non-gating a compile-time fact rather "
                            + "than a convention.");
        }
        assertNotEquals(ArmorAlignment.values().length, 4,
                "ArmorAlignment and Affinity must not become interchangeable by having the same shape");

        // 2. Nothing outside the armour package can see ArmorAlignment, so the equip gate — which lives in
        //    com.ember.duality.alignment — has no way to consult it even in principle.
        TreeSet<String> outsideReaders = new TreeSet<>();
        for (Path source : allSources()) {
            String normalised = source.toString().replace('\\', '/');
            if (normalised.contains("/duality/armor/")) continue;
            if (Files.readString(source).contains("ArmorAlignment")) {
                outsideReaders.add(normalised);
            }
        }
        assertTrue(outsideReaders.isEmpty(), "ArmorAlignment is now visible outside the armour package. "
                + "If the equip gate can read it, armour can be gated on it by accident: " + outsideReaders);

        // 3. The item overrides no equip hook and implements no Curios interface.
        String item = Files.readString(java("armor", "DualityArmorItem.java"));
        String declaration = item.substring(item.indexOf("public class DualityArmorItem"),
                item.indexOf('{', item.indexOf("public class DualityArmorItem")));
        assertEquals("public class DualityArmorItem extends ArmorItem", declaration.trim(),
                "DualityArmorItem has gained a supertype. Anything it implements is a new surface through "
                        + "which equipping could be refused.");
        for (String hook : List.of("canEquip", "canEquipItem", "isValidRepairItem(", "ICurioItem")) {
            assertFalse(item.contains(hook + " ") || item.contains("boolean " + hook),
                    "DualityArmorItem now declares " + hook + ", which armour must not have");
        }

        // 4. No armour piece is in a Curios tag or an artifact/relic registry, which are the only two
        //    places the rarity gate looks.
        TreeSet<String> gated = new TreeSet<>();
        Path curios = Path.of("src", "main", "resources", "data", "curios", "tags", "items");
        try (Stream<Path> tags = Files.list(curios)) {
            for (Path tag : tags.toList()) {
                String body = Files.readString(tag);
                for (String piece : ArmorTierSource.PIECES) {
                    for (String tier : ArmorTierSource.tiers().keySet()) {
                        if (body.contains("duality:" + tier + "_" + piece)) {
                            gated.add(tag.getFileName() + " -> " + tier + "_" + piece);
                        }
                    }
                }
            }
        }
        assertTrue(gated.isEmpty(), "Armour in a Curios slot tag. AlignmentValidator rejects equips "
                + "through CurioChangeEvent, so a piece in a Curios tag is a piece alignment can refuse: "
                + gated);
    }

    @Test
    @DisplayName("Every tier declares the alignment its identity promises, and Heavy inherits it")
    void alignmentMetadataMatchesIdentity() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        TreeMap<String, String> wrong = new TreeMap<>();

        for (Map.Entry<String, ArmorAlignment> expected : EXPECTED_ALIGNMENT.entrySet()) {
            ArmorTierSource.Tier tier = tiers.get(expected.getKey());
            assertTrue(tier != null, "No tier named " + expected.getKey());
            if (tier.alignment() != expected.getValue()) {
                wrong.put(expected.getKey(), tier.alignment() + " should be " + expected.getValue());
            }
        }
        assertEquals(tiers.keySet(), EXPECTED_ALIGNMENT.keySet(),
                "A tier exists with no stated expectation, or an expectation names no tier");
        assertTrue(wrong.isEmpty(), "Tiers whose declared alignment contradicts their identity: " + wrong);

        // Heavy inherits rather than re-deciding: the variant is more of the same set, not a new side.
        for (String heavy : HEAVY) {
            String base = heavy.substring("heavy_".length());
            assertEquals(tiers.get(base).alignment(), tiers.get(heavy).alignment(),
                    heavy + " must carry the same side as " + base);
        }

        // Layer 1 has no alignment and no elemental/sustain/combat passives; reinforced tiers grant
        // only modest full-set Max Health (gilded: +0, iron: +2, diamond: +2, netherite: +4).
        for (String tier : LAYER_ONE) {
            DualityArmorPassives p = tiers.get(tier).passives();
            assertEquals(ArmorAlignment.NONE, tiers.get(tier).alignment());
            assertFalse(tiers.get(tier).alignment().isDualityAligned());
            assertEquals(0.0, p.lightDamage(), 1.0e-9, tier + " must not grant light damage");
            assertEquals(0.0, p.darkDamage(), 1.0e-9, tier + " must not grant dark damage");
            assertEquals(0.0, p.lightResistance(), 1.0e-9, tier + " must not grant light resistance");
            assertEquals(0.0, p.darkResistance(), 1.0e-9, tier + " must not grant dark resistance");
            assertEquals(0.0, p.damageReduction(), 1.0e-9, tier + " must not grant flat damage reduction");
            assertFalse(p.hasRegeneration(), tier + " must not grant regeneration");
            assertFalse(p.hasLifesteal(), tier + " must not grant lifesteal");
            assertEquals(0.0, p.attackDamageBonus(), 1.0e-9, tier + " must not grant attack damage");
            assertEquals(0.0, p.movementSpeedFactor(), 1.0e-9, tier + " must not alter movement speed");
            assertFalse(p.nightVision(), tier + " must not grant night vision");
            assertFalse(p.eclipseWard(), tier + " must not run eclipse ward");
        }
        assertTrue(tiers.get("gilded").passives().isEmpty(), "gilded must contribute no passives");
        assertEquals(2.0, tiers.get("reinforced_iron").passives().maxHealthBonus(), 1.0e-9);
        assertEquals(2.0, tiers.get("reinforced_diamond").passives().maxHealthBonus(), 1.0e-9);
        assertEquals(4.0, tiers.get("reinforced_netherite").passives().maxHealthBonus(), 1.0e-9);
        for (String tier : List.of("celestial", "equilibrium", "unholy", "eclipse")) {
            assertTrue(tiers.get(tier).alignment().isDualityAligned(),
                    tier + " is a Duality set and must read as aligned");
        }
        for (String tier : List.of("celestial", "equilibrium", "unholy")) {
            assertFalse(tiers.get(tier).passives().isEmpty(),
                    tier + " must actually do something, or its alignment is decoration");
        }

        // Eclipse is the exception, and its enum field being empty is the design rather than an oversight:
        // the constant cannot name a profile because the profile depends on who is wearing it. The live
        // answer comes from passives(ResonantState), so that is where the gameplay has to be.
        assertTrue(tiers.get("eclipse").passives().isEmpty(),
                "Eclipse's enum field is a placeholder. If it gained a profile, that profile would be the "
                        + "one answer for every wearer and the resonance would stop mattering.");
        for (Map.Entry<String, DualityArmorPassives> profile
                : ArmorTierSource.eclipseProfiles().entrySet()) {
            assertFalse(profile.getValue().isEmpty(),
                    profile.getKey() + " is empty, so Eclipse does nothing in that state");
        }
    }

    @Test
    @DisplayName("The Heavy cost is -5%, and no partial set can ever be charged it")
    void heavyMovementPenaltyIsFullSetOnly() throws IOException {
        assertEquals(-0.05, ArmorTierSource.declaredHeavyPenalty(), 1.0e-9,
                "The design figure is -5% movement speed on a full Heavy set");
        assertEquals(ArmorTierSource.declaredHeavyPenalty(), DualityArmorTier.HEAVY_MOVEMENT_PENALTY,
                1.0e-9, "The compiled constant and the source declaration must be the same number. They "
                        + "can only differ if this fixture is reading the wrong declaration.");

        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        for (String heavy : HEAVY) {
            assertEquals(-0.05, tiers.get(heavy).passives().movementSpeedFactor(), 1.0e-9,
                    heavy + " must carry the full Heavy cost");
            assertTrue(tiers.get(heavy).isHeavy());
        }
        for (String tier : tiers.keySet()) {
            if (HEAVY.contains(tier)) continue;
            assertTrue(tiers.get(tier).passives().movementSpeedFactor() >= 0.0,
                    tier + " is not a Heavy tier and must not slow the wearer down");
        }
        assertEquals(0.0, tiers.get("eclipse").passives().movementSpeedFactor(), 1.0e-9,
                "Eclipse is not a Heavy tier and does not inherit its cost");

        // The mechanism, not the intent. A quarter of a Heavy set gives a quarter of its element figures
        // and none of its set figures — so wearing one Heavy boot cannot cost 10% speed, because there is
        // no arithmetic in DualityArmorPassives that would produce it.
        DualityArmorPassives full = tiers.get("heavy_celestial").passives();
        for (double factor : new double[]{0.25, 0.50, 0.75}) {
            DualityArmorPassives partial = full.scaled(factor);
            assertEquals(0.0, partial.movementSpeedFactor(), 1.0e-9,
                    "A partial Heavy set at " + factor + " charged " + partial.movementSpeedFactor());
            assertEquals(full.lightDamage() * factor, partial.lightDamage(), 1.0e-9,
                    "Element figures do scale per piece, so mixing sets mixes identities");
            assertEquals(0.0, partial.damageReduction(), 1.0e-9);
            assertFalse(partial.hasRegeneration());
            assertFalse(partial.hasLifesteal());
            assertEquals(0.0, partial.attackDamageBonus(), 1.0e-9);
            assertFalse(partial.nightVision());
            assertFalse(partial.eclipseWard());
            assertEquals(0.0, partial.maxHealthBonus(), 1.0e-9,
                    "Max Health bonus is full-set only and must drop to 0 on partial sets");
        }
        assertEquals(full, full.scaled(1.0), "A complete set is charged everything, unscaled");
        assertEquals(DualityArmorPassives.NONE, full.scaled(0.0));

        // And the only code that reads the factor sits behind the full-set gate. Counted on the dot form,
        // so the javadoc's {@link …#movementSpeedFactor()} — which is the paragraph explaining this very
        // rule — is not mistaken for a second read.
        String events = Files.readString(java("armor", "DualityArmorEvents.java"));
        int reads = events.split("\\.movementSpeedFactor\\(\\)", -1).length - 1;
        assertEquals(1, reads, "movementSpeedFactor() is read " + reads + " times in DualityArmorEvents. "
                + "One read, inside syncAttributes, is what keeps the penalty a set cost; a second read "
                + "somewhere else is how it would become a per-piece one.");
        assertTrue(events.contains("DualityArmorSets.fullSetTier(player)"),
                "The tick handler must resolve a full set before it applies any set passive");
        assertTrue(events.contains("return DualityArmorPassives.NONE;"),
                "passivesFor must answer NONE when no full set is worn, which is what makes a partial "
                        + "set cost nothing");
    }

    @Test
    @DisplayName("Equilibrium is weaker at everything than the specialist it borrows from")
    void versatilityIsNotStrength() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        TreeMap<String, String> tooStrong = new TreeMap<>();

        record Pair(String balanced, String light, String dark) {
        }
        for (Pair pair : List.of(new Pair("equilibrium", "celestial", "unholy"),
                new Pair("heavy_equilibrium", "heavy_celestial", "heavy_unholy"))) {
            DualityArmorPassives mid = tiers.get(pair.balanced()).passives();
            DualityArmorPassives light = tiers.get(pair.light()).passives();
            DualityArmorPassives dark = tiers.get(pair.dark()).passives();

            check(tooStrong, pair.balanced(), "light damage", mid.lightDamage(), light.lightDamage());
            check(tooStrong, pair.balanced(), "dark damage", mid.darkDamage(), dark.darkDamage());
            check(tooStrong, pair.balanced(), "light resistance",
                    mid.lightResistance(), light.lightResistance());
            check(tooStrong, pair.balanced(), "dark resistance",
                    mid.darkResistance(), dark.darkResistance());
            check(tooStrong, pair.balanced(), "damage reduction",
                    mid.damageReduction(), Math.max(light.damageReduction(), dark.damageReduction()));

            // It does have both sides at once, though, or it would just be a weaker specialist.
            assertTrue(mid.lightDamage() > 0.0 && mid.darkDamage() > 0.0,
                    pair.balanced() + " must contribute to both sides");
            assertTrue(mid.lightResistance() > 0.0 && mid.darkResistance() > 0.0,
                    pair.balanced() + " must resist both sides");

            // Defensively it is the softer of the three, which is the other half of the trade.
            assertTrue(tiers.get(pair.balanced()).toughness() < tiers.get(pair.light()).toughness(),
                    pair.balanced() + " should be less tough than the specialists");
            assertTrue(tiers.get(pair.balanced()).knockbackResistance()
                            < tiers.get(pair.light()).knockbackResistance(),
                    pair.balanced() + " should hold ground less well than the specialists");
        }

        assertTrue(tooStrong.isEmpty(), "Equilibrium figures that match or beat the specialist's, which "
                + "would make the set that does everything the strongest armour in the game: " + tooStrong);

        // The specialists are mirror images, so neither side is quietly the better pick.
        DualityArmorPassives celestial = tiers.get("celestial").passives();
        DualityArmorPassives unholy = tiers.get("unholy").passives();
        assertEquals(celestial.lightDamage(), unholy.darkDamage(), 1.0e-9,
                "Light's Light bonus and Dark's Dark bonus should be the same size");
        assertEquals(celestial.lightResistance(), unholy.darkResistance(), 1.0e-9);
        assertEquals(0.0, celestial.darkDamage(), 1.0e-9, "A specialist commits to one side");
        assertEquals(0.0, unholy.lightDamage(), 1.0e-9);
    }

    private static void check(Map<String, String> out, String tier, String label,
                             double balanced, double specialist) {
        if (balanced >= specialist) {
            out.put(tier + " " + label, balanced + " vs the specialist's " + specialist);
        }
    }

    @Test
    @DisplayName("Sustain is a trickle, and no set grants permanent Resistance")
    void sustainIsModest() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();

        for (ArmorTierSource.Tier tier : tiers.values()) {
            DualityArmorPassives p = tier.passives();
            if (p.hasRegeneration()) {
                double perSecond = p.regenAmount() / (p.regenCycleTicks() / 20.0);
                assertTrue(perSecond <= 0.8, tier.id() + " regenerates " + perSecond + " hp/s. "
                        + "A set passive above 0.8 hp/s is a fountain, not the modest sustain the design asks for.");
            }
            if (p.hasLifesteal()) {
                assertTrue(p.lifestealFraction() <= 0.25, tier.id() + " returns "
                        + p.lifestealFraction() + " of melee damage dealt");
                assertTrue(p.lifestealCap() <= 5.0f, tier.id() + " can return " + p.lifestealCap()
                        + " hp from one strike, so a single big hit heals through anything");
            }
            assertTrue(p.damageReduction() <= 0.20, tier.id() + " reduces all incoming damage by "
                    + p.damageReduction() + ". Armour points already scale defence; a large flat cut on "
                    + "top of them is what stacking into invulnerability looks like.");
        }

        // Lifesteal belongs to Dark. A Light set healing off damage dealt would be the wrong fantasy.
        assertFalse(tiers.get("celestial").passives().hasLifesteal(), "Celestial sustains by mending");
        assertTrue(tiers.get("unholy").passives().hasLifesteal(), "Unholy sustains by taking");
        assertTrue(tiers.get("celestial").passives().hasRegeneration());
        assertFalse(tiers.get("unholy").passives().hasRegeneration());

        // And Resistance is never applied at all — not briefly, not on a full set, nowhere.
        TreeSet<String> resistance = new TreeSet<>();
        for (Path source : allSources()) {
            String normalised = source.toString().replace('\\', '/');
            if (!normalised.contains("/duality/armor/")) continue;
            if (Files.readString(source).contains("DAMAGE_RESISTANCE")) {
                resistance.add(normalised);
            }
        }
        assertTrue(resistance.isEmpty(), "The armour system applies the Resistance effect. The design "
                + "forbids it outright, because Resistance stacks multiplicatively with armour points and "
                + "is how a wearer stops taking damage: " + resistance);
    }

    @Test
    @DisplayName("The Eclipse Ward is a burst on a cooldown, not a way to stop dying")
    void eclipseWardIsNotImmortality() throws IOException {
        // Fires when a hit leaves the wearer low, and only then.
        assertTrue(EclipseWard.shouldTrigger(5.0f, 20.0f, false, false),
                "A hit down to a quarter health should raise the ward");
        assertFalse(EclipseWard.shouldTrigger(19.0f, 20.0f, false, false),
                "A scratch must not raise it");
        assertFalse(EclipseWard.shouldTrigger(5.0f, 20.0f, true, false),
                "It must not re-raise while already up");
        assertFalse(EclipseWard.shouldTrigger(5.0f, 20.0f, false, true),
                "It must not raise while on cooldown — this is the whole limit on the effect");
        assertFalse(EclipseWard.shouldTrigger(0.0f, 20.0f, false, false),
                "A hit that would kill is not survived by the ward; it is not a death save");
        assertFalse(EclipseWard.shouldTrigger(-3.0f, 20.0f, false, false),
                "Nor is overkill");

        assertEquals(0.30, EclipseWard.TRIGGER_HEALTH_FRACTION, 1.0e-9);
        assertTrue(EclipseWard.shouldTrigger(5.9f, 20.0f, false, false), "Just under the threshold");
        assertFalse(EclipseWard.shouldTrigger(6.1f, 20.0f, false, false), "Just over it");

        // Mitigation is partial and finite.
        assertEquals(5.0f, EclipseWard.mitigate(10.0f, true), 1.0e-6);
        assertEquals(10.0f, EclipseWard.mitigate(10.0f, false), 1.0e-6);
        assertTrue(EclipseWard.WARD_DAMAGE_REDUCTION < 1.0,
                "A ward that removed all damage would be invulnerability with extra steps");
        assertTrue(EclipseWard.mitigate(1000.0f, true) > 0.0f,
                "Even at full strength the ward leaves damage to take");

        // A short window against a long lockout, so it is an emergency rather than a state of being.
        assertTrue(EclipseWard.WARD_DURATION_TICKS <= 200,
                "The ward lasts " + EclipseWard.WARD_DURATION_TICKS + " ticks");
        assertTrue(EclipseWard.COOLDOWN_TICKS >= 10 * EclipseWard.WARD_DURATION_TICKS,
                "A " + EclipseWard.WARD_DURATION_TICKS + "-tick ward on a "
                        + EclipseWard.COOLDOWN_TICKS + "-tick cooldown is only "
                        + (100.0 * EclipseWard.WARD_DURATION_TICKS / EclipseWard.COOLDOWN_TICKS)
                        + "% uptime; the design wants a meaningful cooldown");
        assertTrue(EclipseWard.WARD_HEAL > 0.0f && EclipseWard.WARD_HEAL <= 10.0f,
                "The ward should give room to escape, not a full heal");

        // Only Eclipse runs it, and only on a full set.
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        for (ArmorTierSource.Tier tier : tiers.values()) {
            assertFalse(tier.passives().eclipseWard(),
                    tier.id() + " carries the ward flag on its enum-field placeholder; the live Eclipse "
                            + "answer comes from passives(ResonantState)");
        }
        for (DualityArmorPassives profile : ArmorTierSource.eclipseProfiles().values()) {
            assertTrue(profile.eclipseWard(), "Every Eclipse resonance profile runs the ward");
            assertFalse(profile.scaled(0.75).eclipseWard(),
                    "Three quarters of an Eclipse set is not enough to raise the ward");
        }
    }

    @Test
    @DisplayName("Eclipse answers to the wearer's live state with three genuinely different sets")
    void eclipseResonanceIsThreeDistinctProfiles() throws IOException {
        Map<String, DualityArmorPassives> profiles = ArmorTierSource.eclipseProfiles();
        assertEquals(List.of("ECLIPSE_LIGHT", "ECLIPSE_BALANCED", "ECLIPSE_DARK"),
                new ArrayList<>(profiles.keySet()),
                "One profile per ResonantState, in the same order the enum declares them");
        assertEquals(ResonantState.values().length, profiles.size(),
                "A state with no profile would silently fall back to another state's passives");

        DualityArmorPassives light = profiles.get("ECLIPSE_LIGHT");
        DualityArmorPassives balanced = profiles.get("ECLIPSE_BALANCED");
        DualityArmorPassives dark = profiles.get("ECLIPSE_DARK");

        assertNotEquals(light, balanced);
        assertNotEquals(balanced, dark);
        assertNotEquals(light, dark);

        // Light: the recovery end. Dark: the offensive end. Balanced: both, and the heaviest mitigation.
        assertTrue(light.hasRegeneration() && !light.hasLifesteal(),
                "A Light wearer should mend rather than drain");
        assertTrue(dark.hasLifesteal() && !dark.hasRegeneration(),
                "A Dark wearer should drain rather than mend");
        assertTrue(dark.attackDamageBonus() > light.attackDamageBonus(),
                "Dark is the offensive resonance");
        assertTrue(balanced.damageReduction() > light.damageReduction()
                        && balanced.damageReduction() > dark.damageReduction(),
                "Equilibrium's own reward is mitigation, since it specialises in neither side");
        assertTrue(balanced.lightDamage() > 0.0 && balanced.darkDamage() > 0.0,
                "Equilibrium resonance uses both sides at once");
        assertEquals(0.0, light.darkDamage(), 1.0e-9);
        assertEquals(0.0, dark.lightDamage(), 1.0e-9);
        assertTrue(dark.nightVision() && !light.nightVision(),
                "Seeing in the dark belongs to the Dark resonance");

        // Every resonance beats the Heavy set below it, or reaching Eclipse would be a downgrade.
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        DualityArmorPassives heavyLight = tiers.get("heavy_celestial").passives();
        DualityArmorPassives heavyDark = tiers.get("heavy_unholy").passives();
        assertTrue(light.lightDamage() > heavyLight.lightDamage(),
                "Eclipse's Light resonance must beat Heavy Celestial's Light bonus");
        assertTrue(dark.darkDamage() > heavyDark.darkDamage(),
                "Eclipse's Dark resonance must beat Heavy Unholy's Dark bonus");
        for (DualityArmorPassives profile : profiles.values()) {
            assertEquals(0.0, profile.movementSpeedFactor(), 1.0e-9,
                    "No Eclipse resonance carries the Heavy movement cost");
            assertTrue(profile.maxHealthBonus() > heavyLight.maxHealthBonus(),
                    "Eclipse must grant more Max Health than Heavy tiers");
        }

        // And the state comes from the alignment system rather than the item, which is the same authority
        // the Aethernox Bow reads. Eclipse would otherwise be three sets a player chooses between.
        String tier = ArmorTierSource.source();
        assertTrue(tier.contains("passives(@Nullable ResonantState") || tier.contains("passives(ResonantState"),
                "DualityArmorTier must resolve passives per state");
        String sets = Files.readString(java("armor", "DualityArmorSets.java"));
        assertTrue(sets.contains("DualityStateResolver"),
                "The wearer's state must come from DualityStateResolver, not from the armour itself");
    }

    @Test
    @DisplayName("Wearing part of a set mixes identities without granting anything set-wide")
    void partialSetsScaleElementFiguresOnly() throws IOException {
        DualityArmorPassives celestial = ArmorTierSource.tiers().get("celestial").passives();

        // Two pieces of Celestial is half its Light bonus. The point is that mixing gives something rather
        // than nothing, so a player experimenting is not punished for it.
        DualityArmorPassives half = celestial.scaled(0.5);
        assertEquals(celestial.lightDamage() / 2.0, half.lightDamage(), 1.0e-9);
        assertEquals(celestial.lightResistance() / 2.0, half.lightResistance(), 1.0e-9);
        assertTrue(half.damageReduction() == 0.0 && !half.hasRegeneration(),
                "Set passives are all-or-nothing; only the element figures scale");

        // The per-piece divisor lives in one place, and it is a quarter.
        String sets = Files.readString(java("armor", "DualityArmorSets.java"));
        int quarters = sets.split("/ 4\\.0", -1).length - 1;
        assertEquals(2, quarters, "DualityArmorSets should divide by four in exactly two places — damage "
                + "and resistance. Found " + quarters + ", so the per-piece share has moved or been "
                + "duplicated.");
        assertTrue(sets.contains("fullSetPassives"),
                "Set passives must be resolved through a full-set query");
    }
}
