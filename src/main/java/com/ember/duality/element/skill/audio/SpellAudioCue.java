package com.ember.duality.element.skill.audio;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * One sound in a spell's chord: which event, how loud, at what pitch.
 *
 * <p>Layering has to happen here rather than in {@code sounds.json} because a {@code sounds} array is a
 * weighted random pool — Minecraft picks one entry and plays it. A recognisable elemental voice needs two
 * or three sounds at once (a body, an edge, a low resonance), so a chord is a list of cues the server
 * plays on the same tick at the same point.
 *
 * <p>Volume is capped rather than trusted. A chord multiplies what a single sound used to do, and the
 * brief this exists to answer asks for controlled intensity, not louder spells.
 */
public record SpellAudioCue(@Nonnull ResourceLocation sound, float volume, float pitch) {

    /** Nothing in a spell chord may be louder than this. Vanilla combat sits around 1.0. */
    public static final float MAX_VOLUME = 0.85f;
    /** Vanilla's own clamp on the pitch argument. */
    public static final float MIN_PITCH = 0.5f;
    /** @see #MIN_PITCH */
    public static final float MAX_PITCH = 2.0f;

    public SpellAudioCue {
        Objects.requireNonNull(sound, "Cue sound cannot be null");
        volume = Math.max(0.0f, Math.min(MAX_VOLUME, volume));
        pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));
    }

    /** The same cue at a fraction of its volume, for a distant or repeated beat. */
    @Nonnull
    public SpellAudioCue quieter(float factor) {
        return new SpellAudioCue(sound, volume * Math.max(0.0f, factor), pitch);
    }
}
