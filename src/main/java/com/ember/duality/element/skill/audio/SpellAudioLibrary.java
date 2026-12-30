package com.ember.duality.element.skill.audio;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What each element sounds like at each tier, and at which moment of a cast.
 *
 * <p>Uses Duality's bespoke {@code ModSounds.ELEMENT_*} events ({@code duality:element_<el>_{charge,
 * release,impact}}) layered with {@code duality:element_sigil_chime} and
 * {@code duality:element_ritual_undertone}. Referenced via {@link ResourceLocation} strings matching
 * {@code ModSounds} verbatim so headless unit tests can inspect chords without bootstrapping Forge
 * registries. Volumes remain intentionally restrained so layered spells stay crisp rather than
 * clipping or fatiguing the ear.
 *
 * <p>Basic Charms return {@code null} here and keep their own authored {@code sound_id}.
 */
public final class SpellAudioLibrary {

    private static final String SIGIL_CHIME = "duality:element_sigil_chime";
    private static final String RITUAL_UNDERTONE = "duality:element_ritual_undertone";
    private static final String RITUAL_INCANTATION = "duality:element_ritual_incantation";

    private SpellAudioLibrary() {}

    /** A moment in a cast that gets its own chord. */
    public enum Moment {
        /** The channel opening. Quiet cue: must not fatigue. */
        CHARGE,
        /** The spell resolving. The strongest beat of the cast, still restrained. */
        RELEASE,
        /** A lingering Ritual field's periodic beat. Quietest of all. */
        PULSE
    }

    private record Key(ResourceLocation element, SpellAudioTier tier, Moment moment) {}

    private static final Map<Key, List<SpellAudioCue>> CHORDS = new HashMap<>();

    private static void put(ResourceLocation element, SpellAudioTier tier, Moment moment, SpellAudioCue... cues) {
        CHORDS.put(new Key(element, tier, moment), List.of(cues));
    }

    private static SpellAudioCue cue(String sound, float volume, float pitch) {
        return new SpellAudioCue(new ResourceLocation(sound), volume, pitch);
    }

    private static void registerElement(ResourceLocation element, String slug,
                                        float chimePitch, float undertonePitch) {
        String charge = "duality:element_" + slug + "_charge";
        String release = "duality:element_" + slug + "_release";
        String impact = "duality:element_" + slug + "_impact";

        // Sigil: crisp charge + release layered with element-tuned sigil chime.
        put(element, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue(charge, 0.32f, 1.00f));
        put(element, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue(release, 0.62f, 1.00f),
                cue(SIGIL_CHIME, 0.34f, chimePitch));

        // Ritual: ominous incantation build-up; monumental bespoke cataclysm release.
        String cataclysm = "duality:element_ritual_" + slug + "_cataclysm";
        put(element, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue(charge, 0.45f, 0.84f),
                cue(RITUAL_INCANTATION, 0.52f, undertonePitch),
                cue(RITUAL_UNDERTONE, 0.38f, undertonePitch * 0.90f));
        put(element, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue(cataclysm, 0.85f, 1.00f),
                cue(RITUAL_UNDERTONE, 0.68f, undertonePitch * 0.88f),
                cue(SIGIL_CHIME, 0.40f, chimePitch * 0.82f),
                cue(impact, 0.58f, 0.90f));
        put(element, SpellAudioTier.RITUAL, Moment.PULSE,
                cue(charge, 0.24f, 0.82f));
    }

    @Nullable
    public static List<SpellAudioCue> chord(@Nullable ResourceLocation element, @Nonnull SpellAudioTier tier,
                                            @Nonnull Moment moment) {
        if (element == null) return null;
        return CHORDS.get(new Key(element, tier, moment));
    }

    public static boolean has(@Nullable ResourceLocation element, @Nonnull SpellAudioTier tier,
                              @Nonnull Moment moment) {
        return chord(element, tier, moment) != null;
    }

    @Nonnull
    public static Map<ResourceLocation, List<SpellAudioCue>> allFor(@Nonnull SpellAudioTier tier,
                                                                    @Nonnull Moment moment) {
        Map<ResourceLocation, List<SpellAudioCue>> out = new HashMap<>();
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            List<SpellAudioCue> chord = chord(element, tier, moment);
            if (chord != null) out.put(element, chord);
        }
        return out;
    }

    static {
        registerElement(ElementIds.FIRE,      "fire",      0.88f, 0.92f);
        registerElement(ElementIds.WATER,     "water",     1.02f, 0.96f);
        registerElement(ElementIds.NATURE,    "nature",    0.96f, 0.95f);
        registerElement(ElementIds.LIGHTNING, "lightning", 1.28f, 1.04f);
        registerElement(ElementIds.ICE,       "ice",       1.36f, 1.08f);
        registerElement(ElementIds.EARTH,     "earth",     0.72f, 0.82f);
        registerElement(ElementIds.WIND,      "wind",      1.18f, 1.02f);
        registerElement(ElementIds.LIGHT,     "light",     1.42f, 1.06f);
        registerElement(ElementIds.DARKNESS,  "darkness",  0.66f, 0.78f);
    }
}
