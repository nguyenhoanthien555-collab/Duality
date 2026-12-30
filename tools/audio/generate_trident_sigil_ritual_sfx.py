#!/usr/bin/env python3
"""Generate v3.2.0 mono 44.1 kHz Ogg Vorbis SFX for Primordial Tridents, Sigils & Rituals.

Writes:
  - assets/duality/sounds/trident/trident_impact_kinetic.ogg  (Earth / Ice / Water heavy crystalline hit)
  - assets/duality/sounds/trident/trident_impact_arcana.ogg   (Lightning / Light / Wind / Nature resonant snap)
  - assets/duality/sounds/trident/trident_impact_abyssal.ogg  (Fire / Darkness deep roaring pierce)
  - assets/duality/sounds/element/sigil_chime.ogg             (upgraded luminous rune chime)
  - assets/duality/sounds/element/ritual_undertone.ogg        (upgraded grand sanctuary sub-choir drone)
"""

from __future__ import annotations

import math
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
    lerp_curve,
    make_rng,
    phase_from_freq,
    stft_filter,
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


def synth_trident_impact_kinetic() -> np.ndarray:
    dur = 0.42
    t = time_axis(dur)
    rng = make_rng("trident_impact_kinetic")
    sub = sub_punch(t, 185.0, 52.0, 0.14, 0.05) * 0.95
    crack = fft_bandpass(colored_noise(len(t), rng, -1.2), 900.0, 5200.0) * np.exp(-t / 0.032) * 0.80
    metal = metallic_partials(t, 520.0, [
        (1.0, 0.55, 0.18), (1.47, 0.42, 0.13), (2.72, 0.30, 0.09), (4.11, 0.18, 0.05),
    ]) * 0.55
    y = soft_clip(sub + crack + metal, 1.35)
    y = fft_peaking(y, 1900.0, 2.5, q=1.4)
    return finish(y, 0.002, 0.04)


def synth_trident_impact_arcana() -> np.ndarray:
    dur = 0.52
    t = time_axis(dur)
    rng = make_rng("trident_impact_arcana")
    snap = fft_bandpass(colored_noise(len(t), rng, -0.5), 1800.0, 9500.0) * np.exp(-t / 0.028) * 0.72
    chime = metallic_partials(t, 880.0, [
        (1.0, 0.65, 0.28), (1.5, 0.50, 0.22), (2.005, 0.42, 0.18), (2.99, 0.26, 0.12), (4.01, 0.16, 0.08),
    ]) * 0.65
    sweep_f = exp_sweep(t, 1600.0, 420.0, 0.18)
    zap = np.sin(phase_from_freq(sweep_f, len(t))) * np.exp(-t / 0.065) * 0.45
    y = soft_clip(snap + chime + zap, 1.25)
    y = fft_peaking(y, 3200.0, 2.8, q=1.6)
    return finish(y, 0.002, 0.06)


def synth_trident_impact_abyssal() -> np.ndarray:
    dur = 0.65
    t = time_axis(dur)
    rng = make_rng("trident_impact_abyssal")
    sub = sub_punch(t, 130.0, 34.0, 0.28, 0.09) * 1.05
    roar = stft_filter(colored_noise(len(t), rng, -3.5), exp_sweep(t, 950.0, 180.0, dur), bw_oct=1.2, q_boost=1.3)
    roar *= lerp_curve(t, [(0.0, 0.9), (0.08, 1.0), (0.35, 0.4), (0.65, 0.0)]) * 0.78
    bell = metallic_partials(t, 220.0, [
        (1.0, 0.48, 0.36), (1.19, 0.35, 0.30), (1.51, 0.30, 0.25), (2.37, 0.20, 0.18),
    ]) * 0.45
    y = soft_clip(sub + roar + bell, 1.55)
    y = fft_peaking(y, 260.0, 2.2, q=1.0)
    return finish(y, 0.003, 0.08)


def synth_sigil_chime() -> np.ndarray:
    dur = 0.68
    t = time_axis(dur)
    rng = make_rng("sigil_chime_v32")
    # Crisp luminous fifth chord (D5 + A5 + E6) with subtle crystal air
    partials = (
        metallic_partials(t, 587.33, [(1.0, 0.55, 0.38), (2.002, 0.28, 0.25), (3.01, 0.14, 0.15)])
        + metallic_partials(t, 880.00, [(1.0, 0.46, 0.34), (2.003, 0.22, 0.20)])
        + metallic_partials(t, 1318.51, [(1.0, 0.30, 0.28)]) * lerp_curve(t, [(0, 0), (0.04, 1.0), (0.68, 0.0)])
    )
    air = fft_bandpass(colored_noise(len(t), rng, -1.5), 2400.0, 8200.0) * np.exp(-t / 0.09) * 0.18
    y = soft_clip(partials * 0.72 + air, 1.15)
    y = fft_peaking(y, 2600.0, 2.0, q=1.4)
    return finish(y, 0.004, 0.09)


def synth_ritual_undertone() -> np.ndarray:
    dur = 1.45
    t = time_axis(dur)
    rng = make_rng("ritual_undertone_v32")
    env = lerp_curve(t, [(0.0, 0.0), (0.14, 0.95), (0.65, 0.85), (1.15, 0.42), (1.45, 0.0)])
    # Deep sanctuary drone: D2 + A2 + F#3 beating choir harmonics
    d2 = (0.60 * np.sin(2 * math.pi * 73.42 * t)
          + 0.36 * np.sin(2 * math.pi * 73.92 * t)
          + 0.28 * np.sin(2 * math.pi * 110.00 * t)
          + 0.22 * np.sin(2 * math.pi * 146.83 * t)
          + 0.14 * np.sin(2 * math.pi * 185.00 * t))
    wind = stft_filter(colored_noise(len(t), rng, -4.0), exp_sweep(t, 220.0, 520.0, dur), bw_oct=1.1, q_boost=1.2)
    chime_tail = metallic_partials(t, 293.66, [(1.0, 0.22, 0.85), (1.5, 0.14, 0.72)])
    y = soft_clip((d2 * 0.75 + wind * 0.35 + chime_tail * 0.42) * env, 1.25)
    y = fft_peaking(y, 180.0, 2.4, q=1.1)
    return finish(y, 0.02, 0.15)


JOBS = [
    ("trident/trident_impact_kinetic.ogg", synth_trident_impact_kinetic),
    ("trident/trident_impact_arcana.ogg", synth_trident_impact_arcana),
    ("trident/trident_impact_abyssal.ogg", synth_trident_impact_abyssal),
    ("element/sigil_chime.ogg", synth_sigil_chime),
    ("element/ritual_undertone.ogg", synth_ritual_undertone),
]


def main() -> None:
    with tempfile.TemporaryDirectory() as td:
        tmp = Path(td)
        for rel, fn in JOBS:
            samples = fn() * 0.86  # safe headroom against Vorbis overshoot
            wav_p = tmp / (Path(rel).stem + ".wav")
            ogg_p = SOUNDS_ROOT / rel
            write_wav16(wav_p, samples, SR)
            encode_ogg_mono(wav_p, ogg_p)
            info = probe_ogg(ogg_p)
            dec = decode_ogg_to_f32(ogg_p)
            pk = float(np.max(np.abs(dec)))
            print(f"{rel:38s} ch={info['channels']} sr={info['sample_rate']} dur={float(info['duration']):.3f}s peak={dbfs(pk):.2f} dBFS")
            assert int(info["channels"]) == 1, f"{rel} not mono!"
            assert int(info["sample_rate"]) == 44100, f"{rel} not 44.1kHz!"
            assert pk < 0.999, f"{rel} clipped! peak={pk}"


if __name__ == "__main__":
    main()
