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
 * <p>Composed entirely from vanilla sound events, deliberately. The mod ships no {@code .ogg} files —
 * {@code assets/duality/sounds/} holds only READMEs — and every event in {@code assets/duality/sounds.json}
 * is itself built by layering vanilla audio at authored volumes and pitches. This follows that convention
 * one level up: the layering happens in code because a {@code sounds.json} array is a random pool rather
 * than a chord, and a spell needs its layers together.
 *
 * <p>The tiers are deliberately unalike. A Sigil sounds like the element under pressure; a Ritual adds a
 * low body under it and a longer resonance over it, so the same element two tiers apart is recognisable as
 * the same element and unmistakable as the same spell. Basic Charms appear nowhere here: they keep the
 * single authored {@code sound_id} they always had, which is what keeps this pass off the lower tier.
 */
public final class SpellAudioLibrary {

    private SpellAudioLibrary() {}

    /** A moment in a cast that gets its own chord. */
    public enum Moment {
        /** The channel opening. One quiet cue: it repeats for nothing and must not fatigue. */
        CHARGE,
        /** The spell resolving. The loudest thing a spell does. */
        RELEASE,
        /** A lingering field's periodic tick. Quietest of all, and throttled by its caller. */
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

    /**
     * The chord for an element at a tier and a moment, or null when there is none.
     *
     * <p>Null is the ordinary answer for a Basic Charm and for any element without an authored voice: the
     * caller falls back to the skill's own {@code sound_id} rather than going silent.
     */
    @Nullable
    public static List<SpellAudioCue> chord(@Nullable ResourceLocation element, @Nonnull SpellAudioTier tier,
                                            @Nonnull Moment moment) {
        if (element == null) return null;
        return CHORDS.get(new Key(element, tier, moment));
    }

    /** True when this element and tier have an authored voice for the moment. */
    public static boolean has(@Nullable ResourceLocation element, @Nonnull SpellAudioTier tier,
                              @Nonnull Moment moment) {
        return chord(element, tier, moment) != null;
    }

    /** Every chord in the library, for tests that assert the tiers and elements stay distinct. */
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
        // ---- FIRE: heat, ignition, pressure, a deep impact ----------------------------------------
        put(ElementIds.FIRE, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.furnace.fire_crackle", 0.45f, 0.8f));
        // Leads on a launch heavier than a fire charge: the Basic Charms fireball and fire_blast are both
        // authored to item.firecharge.use, so leading with it made the Sigil the charm with layers under it.
        put(ElementIds.FIRE, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:entity.ghast.shoot", 0.70f, 0.7f),
                cue("minecraft:item.firecharge.use", 0.50f, 0.6f),
                cue("minecraft:block.lava.pop", 0.35f, 0.5f));
        put(ElementIds.FIRE, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.furnace.fire_crackle", 0.55f, 0.6f),
                cue("minecraft:block.note_block.didgeridoo", 0.30f, 0.5f));
        put(ElementIds.FIRE, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:entity.dragon_fireball.explode", 0.80f, 0.8f),
                cue("minecraft:item.firecharge.use", 0.55f, 0.5f),
                cue("minecraft:block.note_block.basedrum", 0.50f, 0.5f),
                cue("minecraft:entity.blaze.shoot", 0.40f, 0.5f));
        put(ElementIds.FIRE, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.lava.pop", 0.30f, 0.7f));

        // ---- WATER: magical pressure and flow, never a swimmer's splash ---------------------------
        put(ElementIds.WATER, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.bubble_column.upwards_ambient", 0.50f, 0.8f));
        // The guardian's beam is the closest vanilla has to focused water under pressure. Its old lead,
        // block.conduit.attack.target, is what the Basic Charm chain_lightning plays — so the Tidal Sigil's
        // loudest voice belonged to a lightning spell.
        put(ElementIds.WATER, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:entity.guardian.attack", 0.70f, 0.9f),
                cue("minecraft:block.conduit.attack.target", 0.50f, 0.8f),
                cue("minecraft:block.bubble_column.whirlpool_inside", 0.35f, 0.8f));
        put(ElementIds.WATER, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.conduit.ambient", 0.55f, 0.7f),
                cue("minecraft:block.bubble_column.upwards_ambient", 0.40f, 0.6f));
        put(ElementIds.WATER, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:block.conduit.activate", 0.80f, 0.7f),
                cue("minecraft:block.conduit.attack.target", 0.55f, 0.6f),
                cue("minecraft:block.note_block.bass", 0.45f, 0.5f),
                cue("minecraft:item.trident.riptide_3", 0.40f, 0.6f));
        put(ElementIds.WATER, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.bubble_column.bubble_pop", 0.30f, 0.8f));

        // ---- NATURE: growth, vines, leaves, an earthy resonance -----------------------------------
        put(ElementIds.NATURE, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.growing_plant.crop", 0.50f, 0.7f));
        put(ElementIds.NATURE, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:block.vine.break", 0.70f, 0.8f),
                cue("minecraft:block.azalea_leaves.break", 0.50f, 0.7f),
                cue("minecraft:item.bone_meal.use", 0.40f, 0.6f));
        put(ElementIds.NATURE, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.composter.fill_success", 0.45f, 0.6f),
                cue("minecraft:block.growing_plant.crop", 0.50f, 0.5f));
        // Leads on a fibrous mass tearing rather than on roots: block.roots.break is the Basic Charm
        // root_tangle's own sound. The block it came from does not survive the mix; the weight does.
        put(ElementIds.NATURE, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:block.wart_block.break", 0.75f, 0.6f),
                cue("minecraft:block.roots.break", 0.55f, 0.6f),
                cue("minecraft:block.note_block.didgeridoo", 0.45f, 0.6f),
                cue("minecraft:block.azalea_leaves.break", 0.40f, 0.5f));
        put(ElementIds.NATURE, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.grass.hit", 0.30f, 0.7f));

        // ---- LIGHTNING: charge, crackle, a sharp discharge ----------------------------------------
        put(ElementIds.LIGHTNING, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.sculk_sensor.clicking", 0.50f, 1.4f));
        // The strike itself leads, not the trident: item.trident.thunder is the Basic Charm
        // lightning_strike's authored sound, so it cannot also be what the Sigil is loudest with.
        put(ElementIds.LIGHTNING, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:entity.lightning_bolt.impact", 0.65f, 1.3f),
                cue("minecraft:item.trident.thunder", 0.45f, 1.5f),
                cue("minecraft:block.note_block.bit", 0.40f, 1.9f));
        put(ElementIds.LIGHTNING, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.sculk.charge", 0.55f, 1.2f),
                cue("minecraft:block.sculk_sensor.clicking", 0.45f, 1.5f));
        // The distant thunder over it and a low body under it, which is what the tier is for. Keeping the
        // Sigil's bit-tone out of it stops the Ritual from being the Sigil with one sound added.
        put(ElementIds.LIGHTNING, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:entity.lightning_bolt.thunder", 0.80f, 1.1f),
                cue("minecraft:item.trident.thunder", 0.55f, 1.4f),
                cue("minecraft:entity.lightning_bolt.impact", 0.50f, 1.2f),
                cue("minecraft:block.note_block.bass", 0.45f, 0.6f));
        put(ElementIds.LIGHTNING, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.sculk_sensor.clicking", 0.30f, 1.6f));
        // ---- ICE: crystalline resonance, freezing pressure, a brittle release ---------------------
        put(ElementIds.ICE, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.amethyst_block.resonate", 0.50f, 1.3f));
        put(ElementIds.ICE, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:block.amethyst_cluster.break", 0.70f, 1.2f),
                cue("minecraft:block.powder_snow.break", 0.45f, 0.8f),
                cue("minecraft:block.amethyst_block.chime", 0.40f, 1.5f));
        put(ElementIds.ICE, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.amethyst_block.resonate", 0.55f, 0.9f),
                cue("minecraft:block.powder_snow.step", 0.40f, 0.6f));
        // A crystal mass shattering, not a pane: block.glass.break is what both frost_nova and ice_spear
        // already play, and it stayed the Ritual's loudest voice.
        put(ElementIds.ICE, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:block.amethyst_block.break", 0.75f, 0.7f),
                cue("minecraft:block.glass.break", 0.55f, 0.8f),
                cue("minecraft:block.note_block.chime", 0.45f, 0.6f),
                cue("minecraft:block.powder_snow.break", 0.40f, 0.6f));
        put(ElementIds.ICE, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.amethyst_block.chime", 0.28f, 1.4f));

        // ---- EARTH: low rumble, stone resonance, a heavy impact -----------------------------------
        put(ElementIds.EARTH, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.deepslate.hit", 0.50f, 0.6f));
        put(ElementIds.EARTH, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:block.deepslate.break", 0.70f, 0.6f),
                cue("minecraft:block.gravel.break", 0.50f, 0.5f),
                cue("minecraft:block.note_block.bass", 0.45f, 0.5f));
        put(ElementIds.EARTH, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:entity.warden.heartbeat", 0.50f, 0.7f),
                cue("minecraft:block.deepslate.hit", 0.45f, 0.5f));
        // A deep impact the ground makes, over the anvil the Basic Charm seismic_slam already lands. The
        // warden's heartbeat is this element's charge cue, so its impact belongs to the same voice.
        put(ElementIds.EARTH, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:entity.warden.attack_impact", 0.75f, 0.7f),
                cue("minecraft:block.deepslate.break", 0.55f, 0.5f),
                cue("minecraft:block.note_block.basedrum", 0.50f, 0.5f),
                cue("minecraft:block.anvil.land", 0.45f, 0.5f));
        put(ElementIds.EARTH, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.deepslate.hit", 0.30f, 0.5f));

        // ---- WIND: rushing air, vortex, pressure -------------------------------------------------
        put(ElementIds.WIND, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:entity.phantom.flap", 0.45f, 1.3f));
        put(ElementIds.WIND, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:entity.phantom.swoop", 0.65f, 1.2f),
                cue("minecraft:block.bubble_column.whirlpool_ambient", 0.45f, 1.4f),
                cue("minecraft:entity.phantom.flap", 0.40f, 1.5f));
        put(ElementIds.WIND, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.bubble_column.whirlpool_ambient", 0.50f, 0.9f),
                cue("minecraft:entity.phantom.flap", 0.40f, 0.8f));
        put(ElementIds.WIND, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:entity.ender_dragon.flap", 0.75f, 1.0f),
                cue("minecraft:entity.phantom.swoop", 0.55f, 0.9f),
                cue("minecraft:block.note_block.flute", 0.45f, 1.6f),
                cue("minecraft:block.bubble_column.whirlpool_ambient", 0.40f, 1.2f));
        put(ElementIds.WIND, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:entity.phantom.flap", 0.28f, 1.5f));

        // ---- LIGHT: radiant resonance, a celestial tone, a controlled release ---------------------
        put(ElementIds.LIGHT, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.beacon.ambient", 0.45f, 1.3f));
        put(ElementIds.LIGHT, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:block.beacon.power_select", 0.70f, 1.2f),
                cue("minecraft:block.amethyst_block.chime", 0.45f, 1.6f),
                cue("minecraft:block.note_block.bell", 0.40f, 1.5f));
        put(ElementIds.LIGHT, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.beacon.ambient", 0.55f, 0.9f),
                cue("minecraft:block.note_block.bell", 0.35f, 0.9f));
        // The long celestial ring leads. block.beacon.activate is the Basic Charm radiant_beam's own sound;
        // it stays in the chord, underneath, where it reads as the beacon behind the bell rather than as
        // the charm played louder.
        put(ElementIds.LIGHT, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:block.bell.resonate", 0.80f, 1.0f),
                cue("minecraft:block.beacon.activate", 0.55f, 0.9f),
                cue("minecraft:block.beacon.power_select", 0.50f, 0.8f),
                cue("minecraft:block.amethyst_block.chime", 0.40f, 1.4f));
        put(ElementIds.LIGHT, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.amethyst_block.chime", 0.28f, 1.7f));

        // ---- DARKNESS: deep resonance, void pressure, an ominous release --------------------------
        put(ElementIds.DARKNESS, SpellAudioTier.SIGIL, Moment.CHARGE,
                cue("minecraft:block.sculk.charge", 0.45f, 0.7f));
        put(ElementIds.DARKNESS, SpellAudioTier.SIGIL, Moment.RELEASE,
                cue("minecraft:block.sculk_catalyst.bloom", 0.70f, 0.7f),
                cue("minecraft:block.sculk.spread", 0.45f, 0.6f),
                cue("minecraft:block.note_block.bass", 0.40f, 0.5f));
        put(ElementIds.DARKNESS, SpellAudioTier.RITUAL, Moment.CHARGE,
                cue("minecraft:block.sculk.charge", 0.55f, 0.5f),
                cue("minecraft:block.sculk_shrieker.shriek", 0.35f, 0.6f));
        put(ElementIds.DARKNESS, SpellAudioTier.RITUAL, Moment.RELEASE,
                cue("minecraft:block.end_portal.spawn", 0.80f, 0.6f),
                cue("minecraft:entity.wither.spawn", 0.50f, 0.7f),
                cue("minecraft:block.sculk_catalyst.bloom", 0.50f, 0.5f),
                cue("minecraft:block.note_block.bass", 0.45f, 0.5f));
        put(ElementIds.DARKNESS, SpellAudioTier.RITUAL, Moment.PULSE,
                cue("minecraft:block.sculk.spread", 0.30f, 0.6f));
    }
}
