package com.ember.duality.element.skill.audio;

import com.ember.duality.element.skill.ElementSkill;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Plays a spell's chord at a point in the world, server-side.
 *
 * <p>Every method takes the position explicitly and none of them read the caster. That is deliberate:
 * the position a spell sounds from is its anchor, not its caster, and a Ritual dropped on the ground
 * twelve blocks away that whumps in the player's ear is the same bug as one that damages the wrong
 * place. The caller passes the authoritative anchor and this plays there.
 *
 * <p>Each method answers whether it played anything. False means the tier or element has no authored
 * voice — a Basic Charm, or a modded element — and the caller falls back to the skill's own
 * {@code sound_id}, which is what keeps the lower tiers sounding exactly as they always have.
 */
public final class SpellAudio {

    private SpellAudio() {}

    /**
     * The channel opening. Quiet, single-cue for a Sigil: it fires on every cast and must not fatigue.
     */
    public static boolean playCharge(@Nonnull ServerLevel level, @Nonnull Vec3 at, @Nullable ElementSkill skill) {
        return play(level, at, skill, SpellAudioLibrary.Moment.CHARGE, 1.0f);
    }

    /** The spell resolving: the loudest chord a spell has. */
    public static boolean playRelease(@Nonnull ServerLevel level, @Nonnull Vec3 at, @Nullable ElementSkill skill) {
        return play(level, at, skill, SpellAudioLibrary.Moment.RELEASE, 1.0f);
    }

    /**
     * A lingering field's periodic beat, already quiet in the library and quieter still here.
     *
     * <p>Throttling is the caller's job — a field ticks far more often than it should be heard — but the
     * extra attenuation is applied here so no caller can make a pulse as loud as a release.
     */
    public static boolean playPulse(@Nonnull ServerLevel level, @Nonnull Vec3 at, @Nullable ElementSkill skill) {
        return play(level, at, skill, SpellAudioLibrary.Moment.PULSE, PULSE_ATTENUATION);
    }

    /** How much of its authored volume a field pulse keeps. */
    private static final float PULSE_ATTENUATION = 0.75f;

    /**
     * Plays every cue in a chord on the same tick at the same point.
     *
     * <p>An unresolvable sound id is skipped rather than thrown: the library names vanilla events by
     * string, and a wrong name should cost one layer of one chord, not a cast.
     */
    private static boolean play(@Nonnull ServerLevel level, @Nonnull Vec3 at, @Nullable ElementSkill skill,
                                @Nonnull SpellAudioLibrary.Moment moment, float volumeScale) {
        if (skill == null) return false;

        SpellAudioTier tier = SpellAudioTier.of(skill);
        if (tier == SpellAudioTier.CHARM) return false;

        List<SpellAudioCue> chord = SpellAudioLibrary.chord(skill.getElementId(), tier, moment);
        if (chord == null || chord.isEmpty()) return false;

        boolean played = false;
        for (SpellAudioCue c : chord) {
            SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(c.sound());
            if (event == null) continue;
            float pitch = c.pitch() * (0.94f + level.random.nextFloat() * 0.12f);
            level.playSound(null, at.x, at.y, at.z, event, SoundSource.PLAYERS,
                    c.volume() * volumeScale, pitch);
            played = true;
        }
        return played;
    }
}
