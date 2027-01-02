package com.ember.duality;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the sounds the mod declares can actually be heard.
 *
 * <p>This exists because of a failure that is completely silent in every sense. A {@code sounds.json}
 * entry whose {@code name} has no {@code "type": "event"} is a <em>file path</em>, resolved against
 * {@code assets/<namespace>/sounds/}. Fifteen entries were written as though vanilla's sound files were
 * laid out to mirror its sound event ids — {@code minecraft:block/note_block/harp} for the event
 * {@code block.note_block.harp}, and so on. Vanilla's file tree is nothing like that: the file is
 * {@code note/harp.ogg}, the dragon growl is {@code mob/enderdragon/growl1.ogg}, and there is no
 * {@code block/amethyst_block/} directory at all. Every one of those references resolved to a file that
 * does not exist, so Minecraft logged a line at resource load and the layer never played. The mod
 * appeared to have sound design; six events and every relic voice line were partly or wholly mute.
 *
 * <p>The fix, and what this test pins, is that vanilla sounds are referenced by <em>event id</em> in dot
 * form with {@code "type": "event"}. An event id is a registry key, so it either exists or fails loudly,
 * and it is stable across versions in a way the private file layout is not.
 *
 * <p>File-form references are still legitimate for the mod's own {@code .ogg} files, and ten of them
 * remain: the relic voice lines, which {@code assets/duality/sounds/relic/README.txt} documents as a
 * slot for a player or maintainer to drop recordings into. Those are allowed by name and no others, so a
 * genuinely forgotten sound file cannot hide among them.
 */
class SoundRegistryIntegrityTest {

    /**
     * Every sound event {@code ModSounds} registers. Listed rather than reflected because loading the
     * registry class headlessly throws {@code Not bootstrapped}, and listed rather than read from
     * {@code sounds.json} because then the two could drift together and this would still pass.
     */
    private static final Set<String> REGISTERED_EVENTS = new LinkedHashSet<>(List.of(
            "state_switch", "balance_break", "equinox_slash", "overload_pulse",
            "perfect_balance_ambient", "relic_whisper",
            "eclipse_detonate_holy", "eclipse_detonate_unholy", "eclipse_detonate_balance",
            "eclipse_ward",
            "aethernox_draw", "aethernox_charge_ready", "aethernox_holy_release",
            "aethernox_unholy_release", "aethernox_balance_release",
            "leviathan_pierce", "stormchain_discharge", "thunderheart_surge", "umbral_vanish",
            "soulreaper_execute", "abyssal_carve", "godslayer_ascend", "voidforged_bulwark",
            "everguard_brace", "bloodfire_phantom",
            "relic_voice_first", "relic_voice_curious", "relic_voice_ancient", "relic_voice_warm",
            "relic_voice_dark", "relic_voice_light", "relic_voice_break", "relic_voice_death",
            "relic_voice_victory", "relic_voice_overload",
            "trident_command", "trident_attack", "trident_detach", "trident_impact",
            "trident_return", "trident_reassemble",
            // Reaction families + hazard burst cues — bespoke mono 44.1 kHz Ogg Vorbis SFX.
            "reaction_fire", "reaction_water_steam", "reaction_ice", "reaction_lightning",
            "reaction_earth", "reaction_wind", "reaction_nature", "reaction_light",
            "reaction_darkness", "reaction_signature",
            "hazard_bloom_core", "hazard_storm_cell", "hazard_magma_puddle", "hazard_vapor_cloud",
            "hazard_frost_spore", "hazard_spore_battery",
            // Nine Elements bespoke cast/release/impact + tier undertone SFX.
            "element_fire_charge", "element_fire_release", "element_fire_impact",
            "element_water_charge", "element_water_release", "element_water_impact",
            "element_ice_charge", "element_ice_release", "element_ice_impact",
            "element_lightning_charge", "element_lightning_release", "element_lightning_impact",
            "element_earth_charge", "element_earth_release", "element_earth_impact",
            "element_wind_charge", "element_wind_release", "element_wind_impact",
            "element_nature_charge", "element_nature_release", "element_nature_impact",
            "element_light_charge", "element_light_release", "element_light_impact",
            "element_darkness_charge", "element_darkness_release", "element_darkness_impact",
            "element_sigil_chime", "element_ritual_undertone",
            // Bespoke custom .ogg SFX (Zero Sabers, Warden Dragon, Warden Depths).
            "saber_ignite", "saber_swing_z", "saber_swing_zx",
            "saber_hit_z", "saber_hit_zx", "saber_crit",
            "saber_cleave_z", "saber_rupture_zx",
            "warden_dragon_roar_phase", "warden_dragon_sonic_charge", "warden_dragon_sonic_blast",
            "warden_dragon_breath", "warden_dragon_claw_swipe", "warden_dragon_heavy_slam",
            "warden_dragon_world_break_charge", "warden_dragon_world_break_impact",
            "warden_dragon_step_heavy", "warden_dragon_hurt", "warden_dragon_death",
            "warden_dragon_abyssal_beam_charge", "warden_dragon_abyssal_beam_fire",
            "warden_dragon_monolith_erupt", "warden_dragon_void_spear_salvo",
            "warden_dragon_singularity_collapse", "warden_dragon_echo_nova",
            "depths_awaken", "depths_seal_shatter", "depths_room_clear", "depths_arena_enter",
            // v3.0.0 bespoke custom .ogg SFX (Eclipse Martial Arts, Faction Weapons, Primordial Tridents).
            "eclipse_qi_charge", "eclipse_perfect_ping", "eclipse_parry",
            "eclipse_dash", "eclipse_wave", "eclipse_sheathe_pop",
            "godslayer_cleave", "godslayer_hit", "aegis_slam", "thunderheart_slam",
            "bloodfire_overdrive", "stormchain_arc", "astral_lunge", "leviathan_riptide",
            "umbral_blink", "soulreaper_arc", "abyssal_sunder", "everguard_rally",
            "trident_throw", "trident_impale",
            "trident_impact_kinetic", "trident_impact_arcana", "trident_impact_abyssal",
            // v3.2.0 AAA Ritual SFX (incantation, interrupt backlash, 9 element cataclysms).
            "element_ritual_incantation", "element_ritual_backlash",
            "element_ritual_fire_cataclysm", "element_ritual_water_cataclysm",
            "element_ritual_ice_cataclysm", "element_ritual_lightning_cataclysm",
            "element_ritual_earth_cataclysm", "element_ritual_wind_cataclysm",
            "element_ritual_nature_cataclysm", "element_ritual_light_cataclysm",
            "element_ritual_darkness_cataclysm",
            // v4.0.0 + Wave 16 Dawn & Equinox Expansion SFX (21 events).
            "equinox_forge_start", "equinox_forge_complete",
            "imbue_apply", "imbue_purify",
            "staff_scythe_transform", "staff_scythe_bolt", "staff_scythe_reap", "staff_scythe_surge",
            "wisp_ambient", "wisp_cast", "stalker_blink", "sentinel_shield", "acolyte_chant",
            "solariel_phase", "solariel_lance", "solariel_barrage", "solariel_judgment", "solariel_aegis_shatter",
            "solariel_sweep", "solariel_zenith_impact", "solariel_cross_lance",
            // Wave 5B / Wave 14 Authentic Anime Custom DSP SFX (30 events).
            "anime.flash_dash", "anime.perfect_flash",
            "anime.black_flash_charge", "anime.black_flash_impact",
            "anime.heavenly_charge", "anime.heavenly_slash",
            "anime.hollow_purple_charge", "anime.hollow_purple_fire", "anime.hollow_purple_boom",
            "anime.getsuga_charge", "anime.getsuga_fire",
            "anime.senbonzakura_open", "anime.senbonzakura_loop", "anime.senbonzakura_close",
            "anime.rasenshuriken_charge", "anime.rasenshuriken_throw", "anime.rasenshuriken_boom",
            "anime.chidori_charge", "anime.chidori_lunge",
            "anime.solar_charge", "anime.solar_judgment",
            "anime.conqueror_charge", "anime.conqueror_wrath",
            "anime.azure_lotus_open", "anime.azure_lotus_strike", "anime.azure_lotus_plunge",
            "anime.fury_lotus_charge", "anime.fury_lotus_boom",
            "anime.sovereign_avatar_open", "anime.sovereign_avatar_wave",
            // Bespoke Milestone SFX (Nodes 5 / 10 / 15, 12 events).
            "milestone.cursed_snap", "milestone.phantom_graze",
            "milestone.gravity_tug", "milestone.crescent_nick",
            "milestone.petal_chime", "milestone.wind_puff",
            "milestone.arc_crackle", "milestone.solar_zing",
            "milestone.haki_thud", "milestone.jade_dart",
            "milestone.ember_pop", "milestone.bell_ripple"));

    /** All 10 relic voice chimes are now shipped as bespoke mono 44.1 kHz Ogg Vorbis assets. */
    private static final Set<String> VOICE_PLACEHOLDERS = Set.of();

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = SoundRegistryIntegrityTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static String soundName(JsonElement element) {
        return element.isJsonObject()
                ? element.getAsJsonObject().get("name").getAsString()
                : element.getAsString();
    }

    private static boolean isEventReference(JsonElement element) {
        return element.isJsonObject()
                && element.getAsJsonObject().has("type")
                && "event".equals(element.getAsJsonObject().get("type").getAsString());
    }

    @Test
    @DisplayName("sounds.json defines exactly the events ModSounds registers")
    void everyRegisteredEventIsDefined() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");

        Set<String> defined = new TreeSet<>(sounds.keySet());
        Set<String> undefined = new TreeSet<>(REGISTERED_EVENTS);
        undefined.removeAll(defined);
        assertTrue(undefined.isEmpty(), "Registered sound events with no sounds.json entry, so playing "
                + "them is silence: " + undefined);

        Set<String> unregistered = new TreeSet<>(defined);
        unregistered.removeAll(REGISTERED_EVENTS);
        assertTrue(unregistered.isEmpty(), "sounds.json entries that ModSounds does not register, so "
                + "nothing can ever play them: " + unregistered);
    }

    @Test
    @DisplayName("No vanilla sound is referenced by file path, which never resolves")
    void vanillaSoundsAreReferencedByEventId() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        List<String> offenders = new ArrayList<>();

        for (String event : sounds.keySet()) {
            JsonArray list = sounds.getAsJsonObject(event).getAsJsonArray("sounds");
            assertNotNull(list, event + " defines no sounds at all");
            for (JsonElement element : list) {
                String name = soundName(element);
                if (name.startsWith("minecraft:") && !isEventReference(element)) {
                    offenders.add(event + " -> " + name);
                }
            }
        }

        assertTrue(offenders.isEmpty(), offenders.size() + " references treat a vanilla sound as a file "
                + "path. Vanilla's .ogg layout does not mirror its event ids, so each of these resolves "
                + "to a missing file and plays as silence. Add \"type\": \"event\" and use the dot-form "
                + "event id: " + offenders);
    }

    @Test
    @DisplayName("The only unshipped sound files are the documented relic voice placeholders")
    void modFileReferencesAreOnlyTheDocumentedPlaceholders() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        List<String> unexpected = new ArrayList<>();
        Set<String> seen = new TreeSet<>();

        for (String event : sounds.keySet()) {
            for (JsonElement element : sounds.getAsJsonObject(event).getAsJsonArray("sounds")) {
                String name = soundName(element);
                if (!name.startsWith("duality:") || isEventReference(element)) {
                    continue;
                }
                seen.add(name);
                if (!VOICE_PLACEHOLDERS.contains(name)) {
                    // Either a sound file the build forgot to ship, or a new placeholder nobody wrote
                    // down. Both are worth a failure, because both play as silence.
                    String resource = "assets/duality/sounds/"
                            + name.substring("duality:".length()) + ".ogg";
                    boolean shipped = SoundRegistryIntegrityTest.class.getClassLoader()
                            .getResource(resource) != null;
                    if (!shipped) {
                        unexpected.add(event + " -> " + name);
                    }
                }
            }
        }

        assertTrue(unexpected.isEmpty(), "References to Duality sound files that are neither shipped nor "
                + "listed as known placeholders: " + unexpected);
        Set<String> unshippedSeen = new TreeSet<>(seen);
        unshippedSeen.removeIf(name -> {
            String resource = "assets/duality/sounds/"
                    + name.substring("duality:".length()) + ".ogg";
            return SoundRegistryIntegrityTest.class.getClassLoader().getResource(resource) != null;
        });
        assertEquals(VOICE_PLACEHOLDERS, unshippedSeen, "The set of unshipped voice placeholders changed. If a "
                + "voice file was added, drop it from VOICE_PLACEHOLDERS; if one was added to "
                + "sounds.json, document it in assets/duality/sounds/relic/README.txt first.");
    }

    @Test
    @DisplayName("Every sound event has at least one layer that actually plays")
    void everyEventIsAudible() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        List<String> mute = new ArrayList<>();

        for (String event : sounds.keySet()) {
            boolean audible = false;
            for (JsonElement element : sounds.getAsJsonObject(event).getAsJsonArray("sounds")) {
                String name = soundName(element);
                if (VOICE_PLACEHOLDERS.contains(name)) {
                    continue;  // not shipped, so it contributes nothing until someone adds the file
                }
                audible = true;
            }
            if (!audible) {
                mute.add(event);
            }
        }

        // The relic voice events depend on this: their voice line is absent, so the vanilla layers under
        // it are the whole sound. When those layers were broken file paths the events were fully mute.
        assertTrue(mute.isEmpty(), "Sound events with no layer that resolves, so triggering them produces "
                + "nothing at all: " + mute);
    }

    @Test
    @DisplayName("Every sound event has a subtitle, and no subtitle is orphaned")
    void subtitlesMatchEvents() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        Set<String> used = new TreeSet<>();
        List<String> untranslated = new ArrayList<>();
        for (String event : sounds.keySet()) {
            JsonObject entry = sounds.getAsJsonObject(event);
            assertTrue(entry.has("subtitle"),
                    event + " has no subtitle, so it shows nothing with captions on");
            String key = entry.get("subtitle").getAsString();
            used.add(key);
            if (!lang.has(key)) {
                untranslated.add(event + " -> " + key);
            }
        }
        assertTrue(untranslated.isEmpty(), "Subtitles that would render as the raw key: " + untranslated);

        Set<String> orphaned = new TreeSet<>();
        for (String key : lang.keySet()) {
            if (key.startsWith("subtitles.duality.") && !used.contains(key)) {
                orphaned.add(key);
            }
        }
        assertTrue(orphaned.isEmpty(), "Translated subtitles no sound event names, which means either a "
                + "removed event or a typo in sounds.json: " + orphaned);
    }

    @Test
    @DisplayName("The flesh impact is a crisp pierce — a sharp transient, not a soft thunk")
    void tridentFleshImpactIsCrisp() throws IOException {
        // The user's brief: "nghe âm thanh sắc sảo khi gâm vào da thịt" — a crisp, sharp sound when it
        // pierces flesh. trident_impact is the entity-hit layer (TridentStrikeEntity.onHitEntity plays
        // it; a block hit uses the inherited dull item.trident.hit_ground instead), so it must carry a
        // sharp transient. This pins that so a future edit can't quietly dull it back to a soft pad.
        JsonObject sounds = json("assets/duality/sounds.json");
        JsonArray layers = sounds.getAsJsonObject("trident_impact").getAsJsonArray("sounds");
        Set<String> names = new TreeSet<>();
        for (JsonElement layer : layers) {
            names.add(soundName(layer));
        }
        assertTrue(names.contains("minecraft:entity.player.attack.crit"),
                "the flesh impact must layer a sharp crit transient so the pierce reads crisp, not the "
                        + "old soft thunk: " + names);
    }
}
