#!/usr/bin/env python3
"""Generate 11 mastered AAA mono 44.1 kHz Ogg Vorbis SFX for Ritual cataclysms & backlash.

Writes under src/main/resources/assets/duality/sounds/element/:
  - ritual_fire_cataclysm.ogg      (Megumin Explosion: vacuum intake -> 38 Hz slam -> roaring sky pillar -> rumble)
  - ritual_water_cataclysm.ogg     (Abyssal Maelstrom: hydro-plunge -> sweeping tidal roar -> deep wave tail)
  - ritual_earth_cataclysm.ogg     (Tectonic Shatter: basalt crack -> monumental sub-drop -> grinding landslide)
  - ritual_lightning_cataclysm.ogg (Heavenly Rail-Tempest: whip-crack arc -> blinding thunderclap -> sky roll)
  - ritual_ice_cataclysm.ogg       (Glacier Cathedral: crystalline snap -> shattering spire chord -> icy echo)
  - ritual_nature_cataclysm.ogg    (World-Tree Bloom: booming root surge -> radiant harmonic bloom)
  - ritual_light_cataclysm.ogg     (Judgment of Dawn: celestial choir brass -> orbital lance beam -> golden chime)
  - ritual_darkness_cataclysm.ogg  (Event Horizon: reverse gravity suction -> abyssal bass drop -> void hum)
  - ritual_wind_cataclysm.ogg      (Sky-Splitter: tearing mach boom -> howling cyclone vortex)
  - ritual_incantation.ogg         (Deep ominous harmonic build-up for long Ritual channeling)
  - ritual_backlash.ogg            (Mild fractured arcane snap for interrupted Ritual backlash)
"""

from __future__ import annotations

import sys
import tempfile
from pathlib import Path

import numpy as np

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO_ROOT / "tools" / "audio"))
from generate_overhaul_sfx import (
    SR,
    SOUNDS_ROOT,
    colored_noise,
    exp_sweep,
    fft_bandpass,
    fft_peaking,
    make_rng,
    phase_from_freq,
    time_axis,
)
from generate_v3_sfx import (
    dbfs,
    decode_ogg_to_f32,
    encode_ogg_mono,
    finish,
    metallic_partials,
    probe_ogg,
    soft_clip,
    sub_punch,
    write_wav16,
)


def synth_fire_cataclysm() -> np.ndarray:
    """Megumin Explosion: brief silence vacuum -> colossal 38 Hz drop -> plasma pillar roar -> seismic rumble."""
    dur = 3.2
    t = time_axis(dur)
    rng = make_rng("ritual_fire_cataclysm")
    # 0.00 - 0.16s: vacuum intake rush
    intake = fft_bandpass(colored_noise(len(t), rng, -0.8), 600, 4800) * np.exp(-((t - 0.11) / 0.055) ** 2) * 0.55
    # 0.18s onward: colossal 38 Hz sub-bass impact + volcanic boom
    ts = np.maximum(0.0, t - 0.16)
    mask = (t >= 0.16).astype(np.float32)
    sub = sub_punch(ts, 165.0, 36.0, 0.42, 0.55) * mask * 1.45
    sub2 = np.sin(2.0 * np.pi * 44.0 * ts) * np.exp(-ts / 0.95) * mask * 0.55
    blast = fft_bandpass(colored_noise(len(t), rng, -1.7), 60, 1400) * np.exp(-ts / 0.72) * mask * 1.15
    crackle = fft_bandpass(colored_noise(len(t), rng, -0.4), 1600, 7200) * np.exp(-ts / 0.24) * mask * 0.70
    rumble = fft_bandpass(colored_noise(len(t), rng, -2.1), 38, 220) * np.exp(-ts / 1.45) * mask * 0.92
    y = soft_clip(intake + sub + sub2 + blast + crackle + rumble, 1.55)
    y = fft_peaking(y, 68.0, 3.2, q=0.9)
    y = fft_peaking(y, 1200.0, 2.0, q=1.1)
    return finish(y, 0.003, 0.25)


def synth_generic_cataclysm(slug: str) -> np.ndarray:
    rng = make_rng(f"ritual_{slug}_cataclysm")
    dur = 2.6
    t = time_axis(dur)
    if slug == "water":
        sub = sub_punch(t, 125.0, 42.0, 0.35, 0.45) * 1.25
        roar = fft_bandpass(colored_noise(len(t), rng, -1.5), 140, 2200) * np.exp(-t / 0.92) * 1.05
        wash = fft_bandpass(colored_noise(len(t), rng, -0.8), 600, 4500) * (np.sin(t * 2.1) * 0.35 + 0.65) * np.exp(-t / 1.25) * 0.55
        y = sub + roar + wash
    elif slug == "earth":
        sub = sub_punch(t, 130.0, 34.0, 0.40, 0.60) * 1.45
        crack = fft_bandpass(colored_noise(len(t), rng, -0.6), 400, 3800) * np.exp(-t / 0.14) * 0.95
        grind = fft_bandpass(colored_noise(len(t), rng, -2.2), 42, 360) * np.exp(-t / 1.35) * 1.15
        y = sub + crack + grind
    elif slug == "lightning":
        zap_f = exp_sweep(t, 3800.0, 180.0, 0.22)
        whip = np.sin(phase_from_freq(zap_f, len(t))) * np.exp(-t / 0.12) * 0.85
        snap = fft_bandpass(colored_noise(len(t), rng, -0.2), 1400, 9500) * np.exp(-t / 0.08) * 1.05
        thunder = sub_punch(t, 110.0, 38.0, 0.38, 0.72) * 1.35 + fft_bandpass(colored_noise(len(t), rng, -1.9), 48, 420) * np.exp(-t / 1.2) * 0.95
        y = whip + snap + thunder
    elif slug == "ice":
        sub = sub_punch(t, 150.0, 48.0, 0.28, 0.36) * 1.05
        chimes = metallic_partials(t, 1046.5, [(1.0, 0.65, 0.85), (1.5, 0.48, 0.65), (2.25, 0.40, 0.55), (3.14, 0.32, 0.42)]) * 0.78
        shatter = fft_bandpass(colored_noise(len(t), rng, -0.3), 2400, 9800) * np.exp(-t / 0.22) * 0.82
        y = sub + chimes + shatter
    elif slug == "nature":
        sub = sub_punch(t, 120.0, 44.0, 0.35, 0.52) * 1.20
        chord = (
            np.sin(2.0 * np.pi * 196.0 * t) * 0.45
            + np.sin(2.0 * np.pi * 293.7 * t) * 0.36
            + np.sin(2.0 * np.pi * 392.0 * t) * 0.28
        ) * np.exp(-t / 1.15)
        rustle = fft_bandpass(colored_noise(len(t), rng, -1.2), 300, 2800) * np.exp(-t / 0.75) * 0.65
        y = sub + chord + rustle
    elif slug == "light":
        sub = sub_punch(t, 140.0, 52.0, 0.32, 0.48) * 1.12
        choir = metallic_partials(t, 523.25, [(1.0, 0.70, 1.10), (1.25, 0.52, 0.95), (1.5, 0.58, 1.02), (2.0, 0.45, 0.88), (3.0, 0.28, 0.65)]) * 0.82
        lance = fft_bandpass(colored_noise(len(t), rng, -0.7), 900, 6200) * np.exp(-t / 0.42) * 0.65
        y = sub + choir + lance
    elif slug == "darkness":
        in_mask = (t < 0.22).astype(np.float32)
        suck = fft_bandpass(colored_noise(len(t), rng, -1.4), 120, 1800) * (t / 0.22) * in_mask * 0.75
        ts = np.maximum(0.0, t - 0.20)
        om = (t >= 0.20).astype(np.float32)
        sub = sub_punch(ts, 110.0, 30.0, 0.50, 0.85) * om * 1.50
        drone = (np.sin(2.0 * np.pi * 55.0 * ts) * 0.6 + np.sin(2.0 * np.pi * 82.4 * ts) * 0.4) * np.exp(-ts / 1.35) * om
        void_n = fft_bandpass(colored_noise(len(t), rng, -1.8), 60, 650) * np.exp(-ts / 1.1) * om * 0.85
        y = suck + sub + drone + void_n
    else:  # wind
        sub = sub_punch(t, 145.0, 46.0, 0.26, 0.34) * 1.00
        whoosh_f = exp_sweep(t, 920.0, 180.0, 1.4)
        tone = np.sin(phase_from_freq(whoosh_f, len(t))) * np.exp(-t / 0.75) * 0.42
        howl = fft_bandpass(colored_noise(len(t), rng, -1.1), 240, 3400) * np.exp(-t / 1.15) * 1.12
        y = sub + tone + howl
    y = soft_clip(y, 1.48)
    y = fft_peaking(y, 72.0, 2.8, q=1.0)
    return finish(y, 0.003, 0.22)


def synth_incantation() -> np.ndarray:
    dur = 2.4
    t = time_axis(dur)
    rng = make_rng("ritual_incantation")
    swell = np.sin(np.clip(t / dur, 0, 1) * np.pi * 0.85) ** 1.3
    drone = (
        np.sin(2.0 * np.pi * 73.4 * t) * 0.50
        + np.sin(2.0 * np.pi * 110.0 * t) * 0.38
        + np.sin(2.0 * np.pi * 146.8 * t) * 0.28
        + np.sin(2.0 * np.pi * 220.0 * t) * 0.16
    ) * swell
    shimmer = fft_bandpass(colored_noise(len(t), rng, -1.3), 260, 1900) * swell * 0.32
    return finish(soft_clip(drone + shimmer, 1.25), 0.08, 0.18)


def synth_backlash() -> np.ndarray:
    dur = 0.62
    t = time_axis(dur)
    rng = make_rng("ritual_backlash")
    pop = sub_punch(t, 210.0, 64.0, 0.14, 0.18) * 1.05
    fracture = fft_bandpass(colored_noise(len(t), rng, -0.7), 650, 4800) * np.exp(-t / 0.12) * 0.85
    glass = metallic_partials(t, 740.0, [(1.0, 0.42, 0.16), (1.38, 0.34, 0.12), (2.15, 0.24, 0.09)]) * 0.48
    return finish(soft_clip(pop + fracture + glass, 1.35), 0.002, 0.08)


def main() -> None:
    out_dir = SOUNDS_ROOT / "element"
    out_dir.mkdir(parents=True, exist_ok=True)
    jobs = [
        ("ritual_fire_cataclysm.ogg", synth_fire_cataclysm),
        ("ritual_water_cataclysm.ogg", lambda: synth_generic_cataclysm("water")),
        ("ritual_earth_cataclysm.ogg", lambda: synth_generic_cataclysm("earth")),
        ("ritual_lightning_cataclysm.ogg", lambda: synth_generic_cataclysm("lightning")),
        ("ritual_ice_cataclysm.ogg", lambda: synth_generic_cataclysm("ice")),
        ("ritual_nature_cataclysm.ogg", lambda: synth_generic_cataclysm("nature")),
        ("ritual_light_cataclysm.ogg", lambda: synth_generic_cataclysm("light")),
        ("ritual_darkness_cataclysm.ogg", lambda: synth_generic_cataclysm("darkness")),
        ("ritual_wind_cataclysm.ogg", lambda: synth_generic_cataclysm("wind")),
        ("ritual_incantation.ogg", synth_incantation),
        ("ritual_backlash.ogg", synth_backlash),
    ]
    with tempfile.TemporaryDirectory() as tmp:
        for fname, fn in jobs:
            y = fn() * 0.78
            wav = Path(tmp) / (fname + ".wav")
            write_wav16(wav, y)
            ogg = out_dir / fname
            encode_ogg_mono(wav, ogg)
            info = probe_ogg(ogg)
            dec = decode_ogg_to_f32(ogg)
            print(f"  {fname:34s} peak={dbfs(float(np.max(np.abs(dec)))):6.2f} dBFS  sr={info['sample_rate']}  dur={float(info['duration']):.2f}s")
    print("Generated 11 AAA Ritual Ogg Vorbis SFX.")


if __name__ == "__main__":
    main()
