package com.ember.duality.element.skill.audio;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.loader.ShippedSkills;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audio identity contract: nine elements that do not sound like each other, and two tiers that do not
 * sound like each other either.
 *
 * <p>All of it is assertable headlessly because a chord is data. What cannot be asserted here is whether a
 * chord sounds good, or whether the vanilla events it names still exist in the registry — nothing bootstraps
 * {@code BuiltInRegistries} in a plain unit test, and {@code SpellAudio} deliberately skips an unknown id
 * rather than crashing. So: the shape of the palette is TEST-PROVEN, the audition is not.
 *
 * <p>The shipped JSON is loaded as well as the library, because the tier a chord is chosen by comes from the
 * {@code tags} a skill declares. A Sigil that lost its {@code "sigil"} tag would silently fall back to Basic
 * Charm audio, which is the exact regression this pass exists to remove.
 */
class SpellAudioLibraryTest {

    private static final List<String> SIGILS = List.of(
            "infernal_sigil", "tidal_sigil", "verdant_sigil", "storm_sigil", "frost_sigil",
            "seismic_sigil", "tempest_sigil", "solar_sigil", "abyssal_sigil");

    private static final List<String> RITUALS = List.of(
            "infernal_ritual", "tidal_ritual", "verdant_ritual", "storm_ritual", "frost_ritual",
            "seismic_ritual", "tempest_ritual", "solar_ritual", "abyssal_ritual");

    /** Every shipped skill that is neither a Sigil nor a Ritual, read off the datapack rather than listed. */
    private static final List<String> BELOW_THE_TIERS = new ArrayList<>();

    @BeforeAll
    static void loadShippedSkills() {
        int loaded = ShippedSkills.loadAll();
        assertEquals(loaded, ElementSkillRegistry.getAll().size(), "A shipped skill failed validation");

        for (String name : ShippedSkills.names()) {
            if (!SIGILS.contains(name) && !RITUALS.contains(name)) BELOW_THE_TIERS.add(name);
        }
        assertEquals(loaded - SIGILS.size() - RITUALS.size(), BELOW_THE_TIERS.size());
        assertFalse(BELOW_THE_TIERS.isEmpty(), "The tier below the Sigils has to exist to be compared to");
    }

    @AfterAll
    static void clearRegistry() {
        ElementSkillRegistry.clear();
        BELOW_THE_TIERS.clear();
    }

    private static ElementSkill skill(String name) {
        ElementSkill skill = ElementSkillRegistry.get(new ResourceLocation("duality", name));
        assertNotNull(skill, name + " did not load");
        return skill;
    }

    private static Set<ResourceLocation> sounds(List<SpellAudioCue> chord) {
        return chord.stream().map(SpellAudioCue::sound).collect(Collectors.toSet());
    }

    private static float loudest(List<SpellAudioCue> chord) {
        return (float) chord.stream().mapToDouble(SpellAudioCue::volume).max().orElse(0.0);
    }

    @Test
    @DisplayName("Every element has a voice at both tiers, and only Rituals have a field pulse")
    void everyElementHasAVoiceAtBothTiers() {
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            for (SpellAudioTier tier : List.of(SpellAudioTier.SIGIL, SpellAudioTier.RITUAL)) {
                for (SpellAudioLibrary.Moment moment : List.of(SpellAudioLibrary.Moment.CHARGE,
                        SpellAudioLibrary.Moment.RELEASE)) {
                    List<SpellAudioCue> chord = SpellAudioLibrary.chord(element, tier, moment);
                    assertNotNull(chord, element + " has no " + tier + " " + moment + " chord, so it would"
                            + " fall back to the single authored sound this pass exists to replace");
                    assertFalse(chord.isEmpty(), element + " " + tier + " " + moment + " is an empty chord");
                    assertTrue(SpellAudioLibrary.has(element, tier, moment),
                            "has() disagrees with chord() for " + element + " " + tier + " " + moment);
                }
            }

            assertNotNull(SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                    SpellAudioLibrary.Moment.PULSE), element + " Ritual field pulses silently");
            assertNull(SpellAudioLibrary.chord(element, SpellAudioTier.SIGIL,
                    SpellAudioLibrary.Moment.PULSE),
                    element + " has a Sigil pulse voice, but no Sigil has a field to pulse");
            assertNull(SpellAudioLibrary.chord(element, SpellAudioTier.CHARM,
                    SpellAudioLibrary.Moment.RELEASE),
                    element + " gives Basic Charms a chord; that tier keeps its authored sound_id");
        }

        assertEquals(9, SpellAudioLibrary.allFor(SpellAudioTier.SIGIL,
                SpellAudioLibrary.Moment.RELEASE).size(), "One Sigil release voice per element");
        assertEquals(9, SpellAudioLibrary.allFor(SpellAudioTier.RITUAL,
                SpellAudioLibrary.Moment.RELEASE).size(), "One Ritual release voice per element");
        assertTrue(SpellAudioLibrary.allFor(SpellAudioTier.CHARM,
                SpellAudioLibrary.Moment.RELEASE).isEmpty(), "Basic Charms must have no chords at all");
        assertNull(SpellAudioLibrary.chord(null, SpellAudioTier.RITUAL, SpellAudioLibrary.Moment.RELEASE),
                "A skill with no element must resolve to no chord rather than to some element's");
    }

    @Test
    @DisplayName("No two elements share a release voice: nine distinct sound sets per tier")
    void noTwoElementsShareAReleaseVoice() {
        for (SpellAudioTier tier : List.of(SpellAudioTier.SIGIL, SpellAudioTier.RITUAL)) {
            Map<ResourceLocation, List<SpellAudioCue>> all =
                    SpellAudioLibrary.allFor(tier, SpellAudioLibrary.Moment.RELEASE);

            Set<Set<ResourceLocation>> seen = new HashSet<>();
            for (Map.Entry<ResourceLocation, List<SpellAudioCue>> entry : all.entrySet()) {
                assertTrue(seen.add(sounds(entry.getValue())),
                        entry.getKey() + " releases with a sound set another element already uses at "
                                + tier + ", so those two spells are indistinguishable by ear");
            }
            assertEquals(9, seen.size(), "Nine elements, nine distinct " + tier + " release voices");

            // Stronger than set inequality: no element's lead voice belongs to another element.
            Set<ResourceLocation> leads = all.values().stream()
                    .map(chord -> chord.get(0).sound()).collect(Collectors.toSet());
            assertEquals(9, leads.size(), "Two elements lead their " + tier + " release with the same sound");
        }
    }

    @Test
    @DisplayName("A Ritual does not reuse its Sigil's release: bigger chord, its own lead, a low body under it")
    void aRitualDoesNotReuseItsSigilRelease() {
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            List<SpellAudioCue> sigil = SpellAudioLibrary.chord(element, SpellAudioTier.SIGIL,
                    SpellAudioLibrary.Moment.RELEASE);
            List<SpellAudioCue> ritual = SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                    SpellAudioLibrary.Moment.RELEASE);
            assertNotNull(sigil);
            assertNotNull(ritual);

            assertFalse(sounds(sigil).equals(sounds(ritual)),
                    element + " Rituals release with exactly the Sigil chord, which the brief rules out");
            assertFalse(sigil.get(0).sound().equals(ritual.get(0).sound()),
                    element + " Ritual leads with its own Sigil's lead sound");
            assertTrue(ritual.size() > sigil.size(),
                    element + " Ritual release is no broader than its Sigil's (" + ritual.size()
                            + " voices against " + sigil.size() + "), so the tier does not read as bigger");
            assertTrue(loudest(ritual) >= loudest(sigil),
                    element + " Ritual release is quieter than its Sigil's");

            // The charge chords have to differ too, or a listener cannot tell what is being cast at them
            // until it lands — which for a seventy-tick channel is the whole tell.
            assertFalse(sounds(SpellAudioLibrary.chord(element, SpellAudioTier.SIGIL,
                            SpellAudioLibrary.Moment.CHARGE))
                    .equals(sounds(SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                            SpellAudioLibrary.Moment.CHARGE))),
                    element + " charges identically at both tiers");
        }
    }

    @Test
    @DisplayName("Intensity is controlled: charge under release, pulse under both, nothing over the cap")
    void intensityStaysControlled() {
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            for (SpellAudioTier tier : List.of(SpellAudioTier.SIGIL, SpellAudioTier.RITUAL)) {
                List<SpellAudioCue> charge = SpellAudioLibrary.chord(element, tier,
                        SpellAudioLibrary.Moment.CHARGE);
                List<SpellAudioCue> release = SpellAudioLibrary.chord(element, tier,
                        SpellAudioLibrary.Moment.RELEASE);

                assertTrue(loudest(charge) < loudest(release),
                        element + " " + tier + " charges louder than it releases, so the payoff lands"
                                + " quieter than the wind-up");
                assertTrue(charge.size() <= release.size(),
                        element + " " + tier + " charge is a wider chord than its own release");

                for (List<SpellAudioCue> chord : List.of(charge, release)) {
                    for (SpellAudioCue c : chord) {
                        assertTrue(c.volume() > 0.0f && c.volume() <= SpellAudioCue.MAX_VOLUME,
                                element + " " + tier + " has a cue at volume " + c.volume());
                        assertTrue(c.pitch() >= SpellAudioCue.MIN_PITCH && c.pitch() <= SpellAudioCue.MAX_PITCH,
                                element + " " + tier + " has a cue at pitch " + c.pitch());
                        assertEquals("minecraft", c.sound().getNamespace(),
                                "The mod ships no sound assets, so every cue must name a vanilla event: "
                                        + c.sound());
                    }
                }
            }

            List<SpellAudioCue> pulse = SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                    SpellAudioLibrary.Moment.PULSE);
            assertEquals(1, pulse.size(),
                    element + " field pulse is a chord rather than a single beat, and it repeats every"
                            + " interval for the life of the field");
            assertTrue(loudest(pulse) < loudest(SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                            SpellAudioLibrary.Moment.CHARGE)),
                    element + " field pulse is louder than the ritual that placed it");
        }
    }

    @Test
    @DisplayName("Water is magical pressure, never a swimmer: no splash anywhere in the palette")
    void waterIsNeverASplash() {
        // Called out by name in the brief, so asserted by name here.
        Set<ResourceLocation> banned = Set.of(
                new ResourceLocation("minecraft:entity.generic.splash"),
                new ResourceLocation("minecraft:entity.player.splash"),
                new ResourceLocation("minecraft:entity.generic.swim"),
                new ResourceLocation("minecraft:item.bucket.empty"),
                new ResourceLocation("minecraft:item.bucket.fill"));

        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            for (SpellAudioTier tier : SpellAudioTier.values()) {
                for (SpellAudioLibrary.Moment moment : SpellAudioLibrary.Moment.values()) {
                    List<SpellAudioCue> chord = SpellAudioLibrary.chord(element, tier, moment);
                    if (chord == null) continue;
                    for (SpellAudioCue c : chord) {
                        assertFalse(banned.contains(c.sound()),
                                element + " " + tier + " " + moment + " uses " + c.sound()
                                        + ", which reads as a player in water rather than as a spell");
                    }
                }
            }
        }

        for (String name : List.of("tidal_sigil", "tidal_ritual")) {
            assertFalse(banned.contains(skill(name).getSoundId()),
                    name + " still names a splash as its authored fallback sound");
        }
    }

    @Test
    @DisplayName("Tier comes from the tags the datapack already declares, for every shipped skill")
    void tierIsReadFromTheShippedTags() {
        assertEquals(SpellAudioTier.CHARM, SpellAudioTier.of(null),
                "No skill means no chord, not some element's Ritual");

        for (String name : SIGILS) {
            assertEquals(SpellAudioTier.SIGIL, SpellAudioTier.of(skill(name)),
                    name + " does not resolve to the Sigil tier, so it would play Basic Charm audio");
        }
        for (String name : RITUALS) {
            assertEquals(SpellAudioTier.RITUAL, SpellAudioTier.of(skill(name)),
                    name + " does not resolve to the Ritual tier");
        }
        for (String name : BELOW_THE_TIERS) {
            assertEquals(SpellAudioTier.CHARM, SpellAudioTier.of(skill(name)),
                    name + " was pulled into a tier it does not belong to; the lower tiers are untouched");
        }
    }

    @Test
    @DisplayName("The authored sound_id agrees with the chord: the fallback cannot contradict the voice")
    void authoredSoundAgreesWithTheChord() {
        // SpellAudio plays the chord and only falls back to sound_id when there is none. The fallback still
        // has to be the right spell: these ids were the Basic Charm and tier-two sounds the Sigils and
        // Rituals were originally authored with, which is what "reuses Basic Charm audio" meant in data.
        for (String name : SIGILS) {
            ElementSkill sigil = skill(name);
            List<SpellAudioCue> chord = SpellAudioLibrary.chord(sigil.getElementId(),
                    SpellAudioTier.SIGIL, SpellAudioLibrary.Moment.RELEASE);
            assertNotNull(chord, name);
            assertEquals(chord.get(0).sound(), sigil.getSoundId(),
                    name + " falls back to a sound that is not its own tier's lead voice");
        }
        for (String name : RITUALS) {
            ElementSkill ritual = skill(name);
            List<SpellAudioCue> chord = SpellAudioLibrary.chord(ritual.getElementId(),
                    SpellAudioTier.RITUAL, SpellAudioLibrary.Moment.RELEASE);
            assertNotNull(chord, name);
            assertEquals(chord.get(0).sound(), ritual.getSoundId(),
                    name + " falls back to a sound that is not its own tier's lead voice");
        }

        // And no Sigil or Ritual borrows the authored sound of its own element's Basic Charm.
        for (int i = 0; i < SIGILS.size(); i++) {
            ResourceLocation sigilSound = skill(SIGILS.get(i)).getSoundId();
            ResourceLocation ritualSound = skill(RITUALS.get(i)).getSoundId();
            assertFalse(sigilSound.equals(ritualSound),
                    SIGILS.get(i) + " and " + RITUALS.get(i) + " fall back to the same sound");
        }
    }

    /**
     * The §7 headline, asserted rather than eyeballed: "the current Sigils reuse Basic Charm audio too
     * heavily".
     *
     * <p>A chord's first cue is its lead — the loudest voice, the one a player names the spell by — and
     * {@code authoredSoundAgreesWithTheChord} pins each tier skill's {@code sound_id} to it. So a tier spell
     * whose fallback equals a lower-tier skill's sound is a tier spell whose loudest voice is that charm,
     * with quieter layers behind it. Seven of the eighteen were exactly that before this pass: infernal,
     * tidal and storm Sigils, and the verdant, frost, seismic and solar Rituals.
     *
     * <p>Deliberately about leads only. A shared cue further down a chord is how an element keeps its
     * texture across tiers — the Solar Ritual still rings a beacon under its bell — and banning that would
     * mean nine unrelated palettes rather than nine elements at three sizes.
     */
    @Test
    @DisplayName("No Sigil or Ritual leads with a sound a lower tier already owns")
    void noTierSpellBorrowsALowerTierSound() {
        Map<ResourceLocation, String> lowerTier = new HashMap<>();
        for (String name : BELOW_THE_TIERS) {
            lowerTier.merge(skill(name).getSoundId(), name, (a, b) -> a + " and " + b);
        }
        assertFalse(lowerTier.isEmpty(), "The tier below has to have voices to be distinguished from");

        for (String name : SIGILS) assertLeadsWithItsOwnVoice(name, SpellAudioTier.SIGIL, lowerTier);
        for (String name : RITUALS) assertLeadsWithItsOwnVoice(name, SpellAudioTier.RITUAL, lowerTier);

        // And the eighteen do not collide with each other either, so no two tier spells are named by ear as
        // the same spell.
        Set<ResourceLocation> seen = new HashSet<>();
        for (String name : SIGILS) assertTrue(seen.add(skill(name).getSoundId()), name);
        for (String name : RITUALS) assertTrue(seen.add(skill(name).getSoundId()), name);
        assertEquals(SIGILS.size() + RITUALS.size(), seen.size());
    }

    private static void assertLeadsWithItsOwnVoice(String name, SpellAudioTier tier,
                                                   Map<ResourceLocation, String> lowerTier) {
        ElementSkill s = skill(name);
        String borrowedFallback = lowerTier.get(s.getSoundId());
        assertNull(borrowedFallback, name + " falls back to " + s.getSoundId() + ", which is what "
                + borrowedFallback + " already plays, so the tier is inaudible when the chord is missing");

        List<SpellAudioCue> chord = SpellAudioLibrary.chord(s.getElementId(), tier,
                SpellAudioLibrary.Moment.RELEASE);
        assertNotNull(chord, name);
        String borrowedLead = lowerTier.get(chord.get(0).sound());
        assertNull(borrowedLead, name + " leads its release with " + chord.get(0).sound() + ", the sound "
                + borrowedLead + " is authored with — so the spell a player hears is the lower tier with"
                + " layers behind it");
    }

    @Test
    @DisplayName("A Ritual is not its Sigil with one more sound: neither release chord contains the other")
    void neitherTierSwallowsTheOther() {
        // §8: "Rituals must NOT simply reuse Sigil release sounds." Unequal sets are not enough for that —
        // a Ritual holding every Sigil voice plus a bigger lead passes set inequality while being, in every
        // audible sense, the Sigil with something added. Each tier has to own at least one voice outright.
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            Set<ResourceLocation> sigil = sounds(SpellAudioLibrary.chord(element, SpellAudioTier.SIGIL,
                    SpellAudioLibrary.Moment.RELEASE));
            Set<ResourceLocation> ritual = sounds(SpellAudioLibrary.chord(element, SpellAudioTier.RITUAL,
                    SpellAudioLibrary.Moment.RELEASE));

            assertFalse(ritual.containsAll(sigil),
                    element + " Ritual contains every voice of its own Sigil, so it is that Sigil with a"
                            + " louder lead over it rather than its own spell");
            assertFalse(sigil.containsAll(ritual), element + " Sigil contains the whole Ritual chord");
        }
    }

    @Test
    @DisplayName("A cue clamps what it is given rather than trusting it")
    void cueClampsItsOwnArguments() {
        ResourceLocation any = new ResourceLocation("minecraft:block.beacon.activate");
        assertEquals(SpellAudioCue.MAX_VOLUME, new SpellAudioCue(any, 4.0f, 1.0f).volume(), 1.0e-6,
                "A chord multiplies voices, so no single cue may exceed the cap");
        assertEquals(0.0f, new SpellAudioCue(any, -1.0f, 1.0f).volume(), 1.0e-6);
        assertEquals(SpellAudioCue.MIN_PITCH, new SpellAudioCue(any, 0.5f, 0.0f).pitch(), 1.0e-6);
        assertEquals(SpellAudioCue.MAX_PITCH, new SpellAudioCue(any, 0.5f, 9.0f).pitch(), 1.0e-6);
        assertEquals(0.35f, new SpellAudioCue(any, 0.7f, 1.0f).quieter(0.5f).volume(), 1.0e-6);
        assertEquals(0.0f, new SpellAudioCue(any, 0.7f, 1.0f).quieter(-2.0f).volume(), 1.0e-6,
                "A negative attenuation must silence a cue, not invert it");
    }
}
