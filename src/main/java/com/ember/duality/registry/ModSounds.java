package com.ember.duality.registry;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Duality.MOD_ID);

    public static final RegistryObject<SoundEvent> STATE_SWITCH = register("state_switch");
    public static final RegistryObject<SoundEvent> BALANCE_BREAK = register("balance_break");
    public static final RegistryObject<SoundEvent> EQUINOX_SLASH = register("equinox_slash");
    public static final RegistryObject<SoundEvent> OVERLOAD_PULSE = register("overload_pulse");
    public static final RegistryObject<SoundEvent> PERFECT_BALANCE_AMBIENT = register("perfect_balance_ambient");
    public static final RegistryObject<SoundEvent> RELIC_WHISPER = register("relic_whisper");

    // Eclipse Blade detonation — one event per detonation profile, so the three shapes are audibly
    // distinct. All three are composed from vanilla sound files in sounds.json; no custom .ogg exists.
    public static final RegistryObject<SoundEvent> ECLIPSE_DETONATE_HOLY = register("eclipse_detonate_holy");
    public static final RegistryObject<SoundEvent> ECLIPSE_DETONATE_UNHOLY = register("eclipse_detonate_unholy");
    public static final RegistryObject<SoundEvent> ECLIPSE_DETONATE_BALANCE = register("eclipse_detonate_balance");

    // Eclipse armour — the full set's Eclipse Ward burst. Its own event rather than a reused detonation
    // sound: the ward is a defensive moment and needs to be distinguishable from the blade going off.
    public static final RegistryObject<SoundEvent> ECLIPSE_WARD = register("eclipse_ward");

    // Aethernox Bow — draw, release, and the three charged-skill discharges.
    public static final RegistryObject<SoundEvent> AETHERNOX_DRAW = register("aethernox_draw");
    public static final RegistryObject<SoundEvent> AETHERNOX_CHARGE_READY = register("aethernox_charge_ready");
    public static final RegistryObject<SoundEvent> AETHERNOX_HOLY_RELEASE = register("aethernox_holy_release");
    public static final RegistryObject<SoundEvent> AETHERNOX_UNHOLY_RELEASE = register("aethernox_unholy_release");
    public static final RegistryObject<SoundEvent> AETHERNOX_BALANCE_RELEASE = register("aethernox_balance_release");

    // The eleven craftable weapons of the Light/Darkness/Balance line. One event per proc that a player has
    // to be able to hear happen, all composed from vanilla sound files in sounds.json — the mod ships no
    // .ogg of its own, and the integrity suite asserts none of these reference a duality: namespace file.
    public static final RegistryObject<SoundEvent> LEVIATHAN_PIERCE = register("leviathan_pierce");
    public static final RegistryObject<SoundEvent> STORMCHAIN_DISCHARGE = register("stormchain_discharge");
    public static final RegistryObject<SoundEvent> THUNDERHEART_SURGE = register("thunderheart_surge");
    public static final RegistryObject<SoundEvent> UMBRAL_VANISH = register("umbral_vanish");
    public static final RegistryObject<SoundEvent> SOULREAPER_EXECUTE = register("soulreaper_execute");
    public static final RegistryObject<SoundEvent> ABYSSAL_CARVE = register("abyssal_carve");
    public static final RegistryObject<SoundEvent> GODSLAYER_ASCEND = register("godslayer_ascend");
    public static final RegistryObject<SoundEvent> VOIDFORGED_BULWARK = register("voidforged_bulwark");
    public static final RegistryObject<SoundEvent> EVERGUARD_BRACE = register("everguard_brace");
    public static final RegistryObject<SoundEvent> BLOODFIRE_PHANTOM = register("bloodfire_phantom");

    // Primordial Trident — one event per beat of the strike arc (the weapon waking as it is charged,
    // the strike-launch, the mechanical detach of the head, impact, homecoming, the reassembly
    // flourish at the hand), all composed from vanilla sound files in sounds.json, no custom .ogg
    // (the integrity suite covers these too). The events are shared across all nine Aspects — the
    // "one weapon platform" has one mechanical voice; the per-Aspect character is carried by the VFX.
    public static final RegistryObject<SoundEvent> TRIDENT_COMMAND = register("trident_command");
    public static final RegistryObject<SoundEvent> TRIDENT_ATTACK = register("trident_attack");
    public static final RegistryObject<SoundEvent> TRIDENT_DETACH = register("trident_detach");
    public static final RegistryObject<SoundEvent> TRIDENT_IMPACT = register("trident_impact");
    public static final RegistryObject<SoundEvent> TRIDENT_RETURN = register("trident_return");
    public static final RegistryObject<SoundEvent> TRIDENT_REASSEMBLE = register("trident_reassemble");

    // Elemental reactions — one layered event per reaction FAMILY, not per reaction. Families share
    // a base cue (2-3 vanilla sounds, volume/pitch-spread, the established state_switch pattern) and
    // the 36 reactions each resolve to their family through ClientElementCache's map, so the matrix
    // stays audible without 36 hand-tuned events. The families follow each reaction's verb element —
    // the element whose character the reaction expresses — not merely the pair it was built from:
    // fire reactions roar regardless of what fed the fire, ice reactions crack and chime whether
    // the cold came with darkness or nature. reaction_signature is the one solo entry: light +
    // darkness colliding is the matrix's marquee pair and earns its own layered cue.
    public static final RegistryObject<SoundEvent> REACTION_FIRE = register("reaction_fire");
    public static final RegistryObject<SoundEvent> REACTION_WATER_STEAM = register("reaction_water_steam");
    public static final RegistryObject<SoundEvent> REACTION_ICE = register("reaction_ice");
    public static final RegistryObject<SoundEvent> REACTION_LIGHTNING = register("reaction_lightning");
    public static final RegistryObject<SoundEvent> REACTION_EARTH = register("reaction_earth");
    public static final RegistryObject<SoundEvent> REACTION_WIND = register("reaction_wind");
    public static final RegistryObject<SoundEvent> REACTION_NATURE = register("reaction_nature");
    public static final RegistryObject<SoundEvent> REACTION_LIGHT = register("reaction_light");
    public static final RegistryObject<SoundEvent> REACTION_DARKNESS = register("reaction_darkness");
    public static final RegistryObject<SoundEvent> REACTION_SIGNATURE = register("reaction_signature");

    // Nine Elements — bespoke mono 44.1 kHz Ogg Vorbis SFX (charge / release / impact + tier undertones).
    public static final RegistryObject<SoundEvent> ELEMENT_FIRE_CHARGE = register("element_fire_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_FIRE_RELEASE = register("element_fire_release");
    public static final RegistryObject<SoundEvent> ELEMENT_FIRE_IMPACT = register("element_fire_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_WATER_CHARGE = register("element_water_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_WATER_RELEASE = register("element_water_release");
    public static final RegistryObject<SoundEvent> ELEMENT_WATER_IMPACT = register("element_water_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_ICE_CHARGE = register("element_ice_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_ICE_RELEASE = register("element_ice_release");
    public static final RegistryObject<SoundEvent> ELEMENT_ICE_IMPACT = register("element_ice_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHTNING_CHARGE = register("element_lightning_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHTNING_RELEASE = register("element_lightning_release");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHTNING_IMPACT = register("element_lightning_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_EARTH_CHARGE = register("element_earth_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_EARTH_RELEASE = register("element_earth_release");
    public static final RegistryObject<SoundEvent> ELEMENT_EARTH_IMPACT = register("element_earth_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_WIND_CHARGE = register("element_wind_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_WIND_RELEASE = register("element_wind_release");
    public static final RegistryObject<SoundEvent> ELEMENT_WIND_IMPACT = register("element_wind_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_NATURE_CHARGE = register("element_nature_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_NATURE_RELEASE = register("element_nature_release");
    public static final RegistryObject<SoundEvent> ELEMENT_NATURE_IMPACT = register("element_nature_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHT_CHARGE = register("element_light_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHT_RELEASE = register("element_light_release");
    public static final RegistryObject<SoundEvent> ELEMENT_LIGHT_IMPACT = register("element_light_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_DARKNESS_CHARGE = register("element_darkness_charge");
    public static final RegistryObject<SoundEvent> ELEMENT_DARKNESS_RELEASE = register("element_darkness_release");
    public static final RegistryObject<SoundEvent> ELEMENT_DARKNESS_IMPACT = register("element_darkness_impact");
    public static final RegistryObject<SoundEvent> ELEMENT_SIGIL_CHIME = register("element_sigil_chime");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_UNDERTONE = register("element_ritual_undertone");

    // The six reaction hazard entities — each gets a distinct burst cue so a player who hears a
    // discharge knows whether it was the storm cell's zap or the spore battery's pop. Like every
    // other entry here, these are composed from vanilla sound files in sounds.json; no custom .ogg.
    public static final RegistryObject<SoundEvent> HAZARD_BLOOM_CORE = register("hazard_bloom_core");
    public static final RegistryObject<SoundEvent> HAZARD_STORM_CELL = register("hazard_storm_cell");
    public static final RegistryObject<SoundEvent> HAZARD_MAGMA_PUDDLE = register("hazard_magma_puddle");
    public static final RegistryObject<SoundEvent> HAZARD_VAPOR_CLOUD = register("hazard_vapor_cloud");
    public static final RegistryObject<SoundEvent> HAZARD_FROST_SPORE = register("hazard_frost_spore");
    public static final RegistryObject<SoundEvent> HAZARD_SPORE_BATTERY = register("hazard_spore_battery");

    // Voice sounds — replace .ogg files with real voice acting
    public static final RegistryObject<SoundEvent> RELIC_VOICE_FIRST = register("relic_voice_first");    public static final RegistryObject<SoundEvent> RELIC_VOICE_CURIOUS = register("relic_voice_curious");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_ANCIENT = register("relic_voice_ancient");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_WARM = register("relic_voice_warm");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_DARK = register("relic_voice_dark");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_LIGHT = register("relic_voice_light");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_BREAK = register("relic_voice_break");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_DEATH = register("relic_voice_death");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_VICTORY = register("relic_voice_victory");
    public static final RegistryObject<SoundEvent> RELIC_VOICE_OVERLOAD = register("relic_voice_overload");

    // Zero Sabers (Z / ZX) — custom mono 44.1 kHz Ogg Vorbis SFX
    public static final RegistryObject<SoundEvent> SABER_IGNITE = register("saber_ignite");
    public static final RegistryObject<SoundEvent> SABER_SWING_Z = register("saber_swing_z");
    public static final RegistryObject<SoundEvent> SABER_SWING_ZX = register("saber_swing_zx");
    public static final RegistryObject<SoundEvent> SABER_HIT_Z = register("saber_hit_z");
    public static final RegistryObject<SoundEvent> SABER_HIT_ZX = register("saber_hit_zx");
    public static final RegistryObject<SoundEvent> SABER_CRIT = register("saber_crit");
    public static final RegistryObject<SoundEvent> SABER_CLEAVE_Z = register("saber_cleave_z");
    public static final RegistryObject<SoundEvent> SABER_RUPTURE_ZX = register("saber_rupture_zx");

    // Warden Dragon — custom mono 44.1 kHz Ogg Vorbis boss SFX
    public static final RegistryObject<SoundEvent> WD_ROAR_PHASE = register("warden_dragon_roar_phase");
    public static final RegistryObject<SoundEvent> WD_SONIC_CHARGE = register("warden_dragon_sonic_charge");
    public static final RegistryObject<SoundEvent> WD_SONIC_BLAST = register("warden_dragon_sonic_blast");
    public static final RegistryObject<SoundEvent> WD_BREATH = register("warden_dragon_breath");
    public static final RegistryObject<SoundEvent> WD_CLAW_SWIPE = register("warden_dragon_claw_swipe");
    public static final RegistryObject<SoundEvent> WD_HEAVY_SLAM = register("warden_dragon_heavy_slam");
    public static final RegistryObject<SoundEvent> WD_WORLD_BREAK_CHARGE = register("warden_dragon_world_break_charge");
    public static final RegistryObject<SoundEvent> WD_WORLD_BREAK_IMPACT = register("warden_dragon_world_break_impact");
    public static final RegistryObject<SoundEvent> WD_STEP_HEAVY = register("warden_dragon_step_heavy");
    public static final RegistryObject<SoundEvent> WD_HURT = register("warden_dragon_hurt");
    public static final RegistryObject<SoundEvent> WD_DEATH = register("warden_dragon_death");
    public static final RegistryObject<SoundEvent> WD_ABYSSAL_BEAM_CHARGE = register("warden_dragon_abyssal_beam_charge");
    public static final RegistryObject<SoundEvent> WD_ABYSSAL_BEAM_FIRE = register("warden_dragon_abyssal_beam_fire");
    public static final RegistryObject<SoundEvent> WD_MONOLITH_ERUPT = register("warden_dragon_monolith_erupt");
    public static final RegistryObject<SoundEvent> WD_VOID_SPEAR_SALVO = register("warden_dragon_void_spear_salvo");
    public static final RegistryObject<SoundEvent> WD_SINGULARITY_COLLAPSE = register("warden_dragon_singularity_collapse");
    public static final RegistryObject<SoundEvent> WD_ECHO_NOVA = register("warden_dragon_echo_nova");

    // Warden Depths — custom mono 44.1 kHz Ogg Vorbis dungeon SFX
    public static final RegistryObject<SoundEvent> DEPTHS_AWAKEN = register("depths_awaken");
    public static final RegistryObject<SoundEvent> DEPTHS_SEAL_SHATTER = register("depths_seal_shatter");
    public static final RegistryObject<SoundEvent> DEPTHS_ROOM_CLEAR = register("depths_room_clear");
    public static final RegistryObject<SoundEvent> DEPTHS_ARENA_ENTER = register("depths_arena_enter");

    // v3.0.0 Eclipse Blade Martial Arts — custom mono 44.1 kHz Ogg Vorbis SFX
    public static final RegistryObject<SoundEvent> ECLIPSE_QI_CHARGE = register("eclipse_qi_charge");
    public static final RegistryObject<SoundEvent> ECLIPSE_PERFECT_PING = register("eclipse_perfect_ping");
    public static final RegistryObject<SoundEvent> ECLIPSE_PARRY = register("eclipse_parry");
    public static final RegistryObject<SoundEvent> ECLIPSE_DASH = register("eclipse_dash");
    public static final RegistryObject<SoundEvent> ECLIPSE_WAVE = register("eclipse_wave");
    public static final RegistryObject<SoundEvent> ECLIPSE_SHEATHE_POP = register("eclipse_sheathe_pop");

    // v3.0.0 Faction Weapons Active/Impact — custom mono 44.1 kHz Ogg Vorbis SFX
    public static final RegistryObject<SoundEvent> GODSLAYER_CLEAVE = register("godslayer_cleave");
    public static final RegistryObject<SoundEvent> GODSLAYER_HIT = register("godslayer_hit");
    public static final RegistryObject<SoundEvent> AEGIS_SLAM = register("aegis_slam");
    public static final RegistryObject<SoundEvent> THUNDERHEART_SLAM = register("thunderheart_slam");
    public static final RegistryObject<SoundEvent> BLOODFIRE_OVERDRIVE = register("bloodfire_overdrive");
    public static final RegistryObject<SoundEvent> STORMCHAIN_ARC = register("stormchain_arc");
    public static final RegistryObject<SoundEvent> ASTRAL_LUNGE = register("astral_lunge");
    public static final RegistryObject<SoundEvent> LEVIATHAN_RIPTIDE = register("leviathan_riptide");
    public static final RegistryObject<SoundEvent> UMBRAL_BLINK = register("umbral_blink");
    public static final RegistryObject<SoundEvent> SOULREAPER_ARC = register("soulreaper_arc");
    public static final RegistryObject<SoundEvent> ABYSSAL_SUNDER = register("abyssal_sunder");
    public static final RegistryObject<SoundEvent> EVERGUARD_RALLY = register("everguard_rally");

    // v3.0.0 Primordial Trident — custom mono 44.1 kHz Ogg Vorbis SFX
    public static final RegistryObject<SoundEvent> TRIDENT_THROW = register("trident_throw");
    public static final RegistryObject<SoundEvent> TRIDENT_IMPALE = register("trident_impale");

    // v3.2.0 Primordial Trident elemental impact timbre layers
    public static final RegistryObject<SoundEvent> TRIDENT_IMPACT_KINETIC = register("trident_impact_kinetic");
    public static final RegistryObject<SoundEvent> TRIDENT_IMPACT_ARCANA = register("trident_impact_arcana");
    public static final RegistryObject<SoundEvent> TRIDENT_IMPACT_ABYSSAL = register("trident_impact_abyssal");

    // v3.2.0 AAA Ritual Cataclysm & Interrupt Backlash SFX
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_FIRE_CATACLYSM = register("element_ritual_fire_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_WATER_CATACLYSM = register("element_ritual_water_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_EARTH_CATACLYSM = register("element_ritual_earth_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_LIGHTNING_CATACLYSM = register("element_ritual_lightning_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_ICE_CATACLYSM = register("element_ritual_ice_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_NATURE_CATACLYSM = register("element_ritual_nature_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_LIGHT_CATACLYSM = register("element_ritual_light_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_DARKNESS_CATACLYSM = register("element_ritual_darkness_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_WIND_CATACLYSM = register("element_ritual_wind_cataclysm");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_INCANTATION = register("element_ritual_incantation");
    public static final RegistryObject<SoundEvent> ELEMENT_RITUAL_BACKLASH = register("element_ritual_backlash");

    // v4.0.0 — Dawn & Equinox Expansion SFX (18 events)
    public static final RegistryObject<SoundEvent> EQUINOX_FORGE_START = register("equinox_forge_start");
    public static final RegistryObject<SoundEvent> EQUINOX_FORGE_COMPLETE = register("equinox_forge_complete");
    public static final RegistryObject<SoundEvent> IMBUE_APPLY = register("imbue_apply");
    public static final RegistryObject<SoundEvent> IMBUE_PURIFY = register("imbue_purify");
    public static final RegistryObject<SoundEvent> STAFF_SCYTHE_TRANSFORM = register("staff_scythe_transform");
    public static final RegistryObject<SoundEvent> STAFF_SCYTHE_BOLT = register("staff_scythe_bolt");
    public static final RegistryObject<SoundEvent> STAFF_SCYTHE_REAP = register("staff_scythe_reap");
    public static final RegistryObject<SoundEvent> STAFF_SCYTHE_SURGE = register("staff_scythe_surge");
    public static final RegistryObject<SoundEvent> WISP_AMBIENT = register("wisp_ambient");
    public static final RegistryObject<SoundEvent> WISP_CAST = register("wisp_cast");
    public static final RegistryObject<SoundEvent> STALKER_BLINK = register("stalker_blink");
    public static final RegistryObject<SoundEvent> SENTINEL_SHIELD = register("sentinel_shield");
    public static final RegistryObject<SoundEvent> ACOLYTE_CHANT = register("acolyte_chant");
    public static final RegistryObject<SoundEvent> SOLARIEL_PHASE = register("solariel_phase");
    public static final RegistryObject<SoundEvent> SOLARIEL_LANCE = register("solariel_lance");
    public static final RegistryObject<SoundEvent> SOLARIEL_BARRAGE = register("solariel_barrage");
    public static final RegistryObject<SoundEvent> SOLARIEL_JUDGMENT = register("solariel_judgment");
    public static final RegistryObject<SoundEvent> SOLARIEL_AEGIS_SHATTER = register("solariel_aegis_shatter");
    public static final RegistryObject<SoundEvent> SOLARIEL_SWEEP = register("solariel_sweep");
    public static final RegistryObject<SoundEvent> SOLARIEL_ZENITH_IMPACT = register("solariel_zenith_impact");
    public static final RegistryObject<SoundEvent> SOLARIEL_CROSS_LANCE = register("solariel_cross_lance");

    // Wave 5B / Wave 14 — Authentic Anime Custom DSP SFX (30 mono 44.1 kHz Ogg Vorbis events)
    public static final RegistryObject<SoundEvent> ANIME_FLASH_DASH = register("anime.flash_dash");
    public static final RegistryObject<SoundEvent> ANIME_PERFECT_FLASH = register("anime.perfect_flash");
    public static final RegistryObject<SoundEvent> ANIME_BLACK_FLASH_CHARGE = register("anime.black_flash_charge");
    public static final RegistryObject<SoundEvent> ANIME_BLACK_FLASH_IMPACT = register("anime.black_flash_impact");
    public static final RegistryObject<SoundEvent> ANIME_HEAVENLY_CHARGE = register("anime.heavenly_charge");
    public static final RegistryObject<SoundEvent> ANIME_HEAVENLY_SLASH = register("anime.heavenly_slash");
    public static final RegistryObject<SoundEvent> ANIME_HOLLOW_PURPLE_CHARGE = register("anime.hollow_purple_charge");
    public static final RegistryObject<SoundEvent> ANIME_HOLLOW_PURPLE_FIRE = register("anime.hollow_purple_fire");
    public static final RegistryObject<SoundEvent> ANIME_HOLLOW_PURPLE_BOOM = register("anime.hollow_purple_boom");
    public static final RegistryObject<SoundEvent> ANIME_GETSUGA_CHARGE = register("anime.getsuga_charge");
    public static final RegistryObject<SoundEvent> ANIME_GETSUGA_FIRE = register("anime.getsuga_fire");
    public static final RegistryObject<SoundEvent> ANIME_SENBONZAKURA_OPEN = register("anime.senbonzakura_open");
    public static final RegistryObject<SoundEvent> ANIME_SENBONZAKURA_LOOP = register("anime.senbonzakura_loop");
    public static final RegistryObject<SoundEvent> ANIME_SENBONZAKURA_CLOSE = register("anime.senbonzakura_close");
    public static final RegistryObject<SoundEvent> ANIME_RASENSHURIKEN_CHARGE = register("anime.rasenshuriken_charge");
    public static final RegistryObject<SoundEvent> ANIME_RASENSHURIKEN_THROW = register("anime.rasenshuriken_throw");
    public static final RegistryObject<SoundEvent> ANIME_RASENSHURIKEN_BOOM = register("anime.rasenshuriken_boom");
    public static final RegistryObject<SoundEvent> ANIME_CHIDORI_CHARGE = register("anime.chidori_charge");
    public static final RegistryObject<SoundEvent> ANIME_CHIDORI_LUNGE = register("anime.chidori_lunge");
    public static final RegistryObject<SoundEvent> ANIME_SOLAR_CHARGE = register("anime.solar_charge");
    public static final RegistryObject<SoundEvent> ANIME_SOLAR_JUDGMENT = register("anime.solar_judgment");
    public static final RegistryObject<SoundEvent> ANIME_CONQUEROR_CHARGE = register("anime.conqueror_charge");
    public static final RegistryObject<SoundEvent> ANIME_CONQUEROR_WRATH = register("anime.conqueror_wrath");
    public static final RegistryObject<SoundEvent> ANIME_AZURE_LOTUS_OPEN = register("anime.azure_lotus_open");
    public static final RegistryObject<SoundEvent> ANIME_AZURE_LOTUS_STRIKE = register("anime.azure_lotus_strike");
    public static final RegistryObject<SoundEvent> ANIME_AZURE_LOTUS_PLUNGE = register("anime.azure_lotus_plunge");
    public static final RegistryObject<SoundEvent> ANIME_FURY_LOTUS_CHARGE = register("anime.fury_lotus_charge");
    public static final RegistryObject<SoundEvent> ANIME_FURY_LOTUS_BOOM = register("anime.fury_lotus_boom");
    public static final RegistryObject<SoundEvent> ANIME_SOVEREIGN_AVATAR_OPEN = register("anime.sovereign_avatar_open");
    public static final RegistryObject<SoundEvent> ANIME_SOVEREIGN_AVATAR_WAVE = register("anime.sovereign_avatar_wave");

    // Milestone SFX (Nodes 5 / 10 / 15) — 12 bespoke mono 44.1 kHz Ogg Vorbis events (-3 dBFS)
    public static final RegistryObject<SoundEvent> MILESTONE_CURSED_SNAP = register("milestone.cursed_snap");
    public static final RegistryObject<SoundEvent> MILESTONE_PHANTOM_GRAZE = register("milestone.phantom_graze");
    public static final RegistryObject<SoundEvent> MILESTONE_GRAVITY_TUG = register("milestone.gravity_tug");
    public static final RegistryObject<SoundEvent> MILESTONE_CRESCENT_NICK = register("milestone.crescent_nick");
    public static final RegistryObject<SoundEvent> MILESTONE_PETAL_CHIME = register("milestone.petal_chime");
    public static final RegistryObject<SoundEvent> MILESTONE_WIND_PUFF = register("milestone.wind_puff");
    public static final RegistryObject<SoundEvent> MILESTONE_ARC_CRACKLE = register("milestone.arc_crackle");
    public static final RegistryObject<SoundEvent> MILESTONE_SOLAR_ZING = register("milestone.solar_zing");
    public static final RegistryObject<SoundEvent> MILESTONE_HAKI_THUD = register("milestone.haki_thud");
    public static final RegistryObject<SoundEvent> MILESTONE_JADE_DART = register("milestone.jade_dart");
    public static final RegistryObject<SoundEvent> MILESTONE_EMBER_POP = register("milestone.ember_pop");
    public static final RegistryObject<SoundEvent> MILESTONE_BELL_RIPPLE = register("milestone.bell_ripple");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Duality.MOD_ID, name)));
    }

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
