#!/usr/bin/env python3
"""Remaster 10 quiet, velvet-pure celestial angelic & Spire mob SFX for Duality v4.3.0.

Grounded in real Minecraft audio engineering (LUFS / RMS comfort, zero ear fatigue):
  - Quiet spacious loudness: target RMS ~ -19.5 dBFS (strictly -23.0..-14.5 dBFS decoded!).
  - Zero clipping / overshoot: decoded Ogg True Peak strictly <= -2.2 dBFS.
  - Anti-fatigue de-harsh EQ: -3.8 dB cut @ 3.6 kHz, smooth LPF @ 8.2 kHz, warm HPF @ 170..260 Hz.
  - 40 ms reverb pre-delay + damped tail (LPF 4.2 kHz) so chimes & voices stay velvety and clear.
  - Zero static hiss: pure harmonic bells, harp, cathedral soprano choir formants & velvet silk sweep.

Regenerates 10 cues in src/main/resources/assets/duality/sounds/v4/:
  solariel_lance, solariel_barrage, solariel_phase, solariel_judgment,
  solariel_aegis_shatter, sentinel_shield, acolyte_chant, wisp_cast,
  stalker_blink, staff_scythe_surge.
"""
from __future__ import annotations

import json
import math
import sys
import tempfile
from pathlib import Path
from typing import Callable

import numpy as np

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO_ROOT / "tools" / "audio"))
from generate_overhaul_sfx import (
    SR,
    SOUNDS_ROOT,
    apply_fades,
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
    probe_ogg,
    soft_clip,
    write_wav16,
)

V4_DIR = SOUNDS_ROOT / "v4"
SOUNDS_JSON = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds.json"


def fft_highpass(x: np.ndarray, cutoff_hz: float, slope: float = 2.0) -> np.ndarray:
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    ratio = freqs / max(cutoff_hz, 1.0)
    mag = 1.0 / np.sqrt(1.0 + np.power(np.where(ratio > 1e-6, 1.0 / np.maximum(ratio, 1e-6), 1e6), 2.0 * slope))
    mag[0] = 0.0
    return np.fft.irfft(spec * mag, n=len(x))


def fft_lowpass(x: np.ndarray, cutoff_hz: float, slope: float = 2.0) -> np.ndarray:
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    ratio = freqs / max(cutoff_hz, 1.0)
    mag = 1.0 / np.sqrt(1.0 + np.power(ratio, 2.0 * slope))
    return np.fft.irfft(spec * mag, n=len(x))


def formant_filter(x: np.ndarray, formants: list[tuple[float, float, float]]) -> np.ndarray:
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    resp = np.zeros_like(freqs)
    for fc, bw, g in formants:
        resp += g * np.exp(-0.5 * ((freqs - fc) / max(bw, 20.0)) ** 2)
    return np.fft.irfft(spec * resp, n=len(x))


VOWELS = {
    "oo": [(420.0, 75.0, 1.0), (860.0, 105.0, 0.52), (2260.0, 170.0, 0.22)],
    "ah": [(740.0, 90.0, 1.0), (1140.0, 120.0, 0.65), (2420.0, 200.0, 0.30)],
    "ee": [(330.0, 68.0, 0.85), (2080.0, 165.0, 0.68), (2900.0, 220.0, 0.34)],
}


def cathedral_choir(
    t: np.ndarray,
    freqs_hz: list[float],
    env: np.ndarray,
    vowel_start: str,
    vowel_end: str,
    rng: np.random.Generator,
    breath_amt: float = 0.03,
    detune_spread: float = 0.0045,
) -> np.ndarray:
    raw = np.zeros_like(t)
    for idx, f0 in enumerate(freqs_hz):
        for v in range(5):
            det = (v - 2.0) * (detune_spread * 0.5) + float(rng.uniform(-0.001, 0.001))
            vib_rate = 4.6 + float(rng.uniform(-0.4, 0.5))
            vib_depth = 0.0038 * np.clip((t - 0.14) / 0.35, 0.0, 1.0)
            ph0 = float(rng.uniform(0.0, 2.0 * math.pi))
            inst_f = f0 * (1.0 + det) * (1.0 + vib_depth * np.sin(2.0 * math.pi * vib_rate * t + ph0))
            ph = phase_from_freq(inst_f, len(t))
            voice = np.zeros_like(t)
            for h in range(1, 8):
                if f0 * h > 5800.0:
                    break
                amp = 1.0 / (h ** 1.32)
                voice += amp * np.sin(ph * h)
            raw += voice / (5.0 * max(1.0, len(freqs_hz) ** 0.55))

    breath = fft_bandpass(colored_noise(len(t), rng, -1.2), 900.0, 3800.0) * breath_amt
    raw = raw + breath

    v_a = formant_filter(raw, VOWELS[vowel_start])
    if vowel_start == vowel_end:
        morphed = v_a
    else:
        v_b = formant_filter(raw, VOWELS[vowel_end])
        mix = np.clip(t / max(t[-1], 1e-6), 0.0, 1.0)
        mix = 0.5 - 0.5 * np.cos(math.pi * mix)
        morphed = v_a * (1.0 - mix) + v_b * mix

    return fft_highpass(morphed, 200.0, slope=2.2) * env


def crystal_fm_bell(
    t: np.ndarray,
    t0: float,
    freq: float,
    decay: float = 1.05,
    mod_ratio: float = 1.41421356,
    mod_index: float = 1.4,
    amp: float = 1.0,
    atk: float = 0.0022,
) -> np.ndarray:
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    env = (1.0 - np.exp(-ts / max(atk, 1e-5))) * np.exp(-ts / max(decay, 1e-4)) * mask
    mod_env = np.exp(-ts / max(decay * 0.35, 1e-4)) * mask
    mod = mod_index * mod_env * np.sin(2.0 * math.pi * (freq * mod_ratio) * ts)
    carrier = np.sin(2.0 * math.pi * freq * ts + mod)
    over = (
        0.34 * np.sin(2.0 * math.pi * freq * 2.000 * ts) * np.exp(-ts / (decay * 0.72))
        + 0.14 * np.sin(2.0 * math.pi * freq * 2.756 * ts) * np.exp(-ts / (decay * 0.42))
        + 0.06 * np.sin(2.0 * math.pi * freq * 4.070 * ts) * np.exp(-ts / (decay * 0.25))
    ) * (1.0 - np.exp(-ts / max(atk, 1e-5))) * mask
    return (carrier * env + over) * amp


def tubular_bell(t: np.ndarray, t0: float, freq: float, decay: float = 1.85, amp: float = 1.0) -> np.ndarray:
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    atk = 1.0 - np.exp(-ts / 0.0028)
    partials = [
        (1.000, 0.85, decay * 1.00),
        (1.498, 0.36, decay * 0.82),
        (2.000, 0.70, decay * 0.86),
        (2.760, 0.28, decay * 0.45),
        (3.000, 0.38, decay * 0.58),
        (4.070, 0.16, decay * 0.28),
    ]
    out = np.zeros_like(t)
    for mult, a, dec in partials:
        out += a * np.sin(2.0 * math.pi * (freq * mult) * ts) * np.exp(-ts / max(dec, 1e-4))
    return out * atk * mask * amp


def razor_light_shing(
    t: np.ndarray,
    t0: float,
    base_freq: float,
    rng: np.random.Generator,
    dur_dec: float = 0.22,
    amp: float = 1.0,
) -> np.ndarray:
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    f_sweep = exp_sweep(np.clip(ts / max(dur_dec, 1e-4), 0.0, 1.0), base_freq * 1.24, base_freq * 0.96, 1.0)
    ph = phase_from_freq(f_sweep, len(t))
    glint = (
        0.65 * np.sin(ph)
        + 0.32 * np.sin(ph * 1.498)
        + 0.16 * np.sin(ph * 2.0)
    ) * (1.0 - np.exp(-ts / 0.0022)) * np.exp(-ts / dur_dec) * mask
    # Minimal velvet shimmer air (no noisy hiss!)
    air = fft_bandpass(colored_noise(len(t), rng, -0.8), 2400.0, 6200.0)
    air_env = (1.0 - np.exp(-ts / 0.0018)) * np.exp(-ts / (dur_dec * 0.50)) * mask
    return (glint + air * air_env * 0.10) * amp


def octave_up_resample(x: np.ndarray) -> np.ndarray:
    n = len(x)
    idx = np.arange(0, n, dtype=np.float64) * 2.0
    half = np.interp(idx, np.arange(n, dtype=np.float64), x, right=0.0)
    out = np.zeros(n, dtype=np.float64)
    seg = max(1, n // 2)
    win = np.hanning(seg)
    for off in range(0, n - seg // 2, seg // 2):
        end = min(n, off + seg)
        ln = end - off
        out[off:end] += half[:ln] * win[:ln] * 0.45
    return out


def fft_convolve(x: np.ndarray, ir: np.ndarray) -> np.ndarray:
    n_out = len(x)
    n_fft = 1 << (len(x) + len(ir) - 1).bit_length()
    y = np.fft.irfft(np.fft.rfft(x, n_fft) * np.fft.rfft(ir, n_fft), n_fft)
    return y[:n_out]


def cathedral_shimmer_reverb(
    x: np.ndarray,
    rng: np.random.Generator,
    rt60: float = 1.65,
    mix: float = 0.32,
    shimmer_mix: float = 0.16,
) -> np.ndarray:
    """Velvety cathedral IR with 40 ms pre-delay and 4.2 kHz high-frequency damping."""
    ir_len = min(len(x), int(SR * rt60))
    it = np.arange(ir_len, dtype=np.float64) / SR
    predelay = np.clip((it - 0.040) / 0.022, 0.0, 1.0)
    ir = rng.standard_normal(ir_len) * predelay * np.exp(-6.9 * it / max(rt60, 0.2))
    ir = fft_highpass(ir, 220.0, slope=2.0)
    ir = fft_lowpass(ir, 4200.0, slope=2.2)
    ir_rms = float(np.sqrt(np.mean(ir * ir)) + 1e-9)
    ir = ir / (ir_rms * 38.0)

    wet = fft_convolve(x, ir)
    if shimmer_mix > 0.0:
        shim_src = octave_up_resample(fft_highpass(x, 380.0, slope=2.0))
        shim_wet = fft_convolve(shim_src, ir)
        shim_wet = fft_lowpass(fft_highpass(shim_wet, 650.0, slope=2.0), 4800.0, slope=2.0)
        wet = wet + shim_wet * shimmer_mix
    return x * (1.0 - mix * 0.18) + wet * mix


def master_celestial(
    y: np.ndarray,
    target_rms: float = 0.105,
    drive: float = 1.06,
    hpf_hz: float = 190.0,
    fade_in: float = 0.004,
    fade_out: float = 0.22,
) -> np.ndarray:
    """Quiet, spacious, non-fatiguing Minecraft mastering (~ -19.5 dBFS RMS, peak <= -2.2 dBFS)."""
    y = fft_highpass(y, hpf_hz, slope=2.2)
    y = fft_lowpass(y, 8200.0, slope=2.0)
    y = fft_peaking(y, 3600.0, -3.8, q=0.95)
    y = soft_clip(y, drive)
    y = apply_fades(y, fade_in, fade_out)

    # Normalize directly to quiet target RMS without brickwall compression, then hard-cap peak cleanly!
    rms = float(np.sqrt(np.mean(y * y)) + 1e-9)
    if rms > 1e-6:
        y = y * (target_rms / rms)
    pk = float(np.max(np.abs(y)))
    if pk > 0.48:
        y = y * (0.48 / pk)
    return y


# ---------------------------------------------------------------------------
# 10 Quiet, Pure Angelic & Spire Mob Sound Synthesizers
# ---------------------------------------------------------------------------
def synth_solariel_lance() -> np.ndarray:
    dur = 1.15
    t = time_axis(dur)
    rng = make_rng("solariel_lance_v43")
    shing = razor_light_shing(t, 0.0, 1760.0, rng, dur_dec=0.20, amp=0.72)
    f_whistle = exp_sweep(np.clip(t / 0.38, 0.0, 1.0), 1760.0, 880.0, 1.0)
    ph = phase_from_freq(f_whistle, len(t))
    beam = (0.68 * np.sin(ph) + 0.26 * np.sin(ph * 1.5)) * (1.0 - np.exp(-t / 0.004)) * np.exp(-t / 0.28)
    bell = crystal_fm_bell(t, 0.0, 880.0, decay=0.62, mod_ratio=1.4142, mod_index=1.2, amp=0.75)
    sparkle = crystal_fm_bell(t, 0.04, 1760.0, decay=0.45, mod_ratio=2.0, mod_index=0.9, amp=0.32)
    y = shing + beam * 0.60 + bell + sparkle
    y = cathedral_shimmer_reverb(y, rng, rt60=0.95, mix=0.30, shimmer_mix=0.14)
    return master_celestial(y, target_rms=0.105, hpf_hz=230.0, fade_out=0.18)


def synth_solariel_barrage() -> np.ndarray:
    dur = 1.55
    t = time_axis(dur)
    rng = make_rng("solariel_barrage_v43")
    notes = [587.33, 659.25, 739.99, 880.00, 1174.66]
    y = np.zeros_like(t)
    for i, f in enumerate(notes):
        t0 = 0.01 + i * 0.095
        y += crystal_fm_bell(t, t0, f * 1.5, decay=0.46, mod_ratio=1.4142, mod_index=1.35, amp=0.58)
        y += razor_light_shing(t, t0 + 0.005, f * 2.0, rng, dur_dec=0.12, amp=0.22)
    choir_env = np.clip(t / 0.16, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.35) / 0.48)
    y += cathedral_choir(t, [440.00, 659.25, 880.00], choir_env, "oo", "ah", rng, breath_amt=0.02) * 0.35
    y = cathedral_shimmer_reverb(y, rng, rt60=1.15, mix=0.32, shimmer_mix=0.16)
    return master_celestial(y, target_rms=0.105, hpf_hz=230.0, fade_out=0.22)


def synth_solariel_phase() -> np.ndarray:
    dur = 3.10
    t = time_axis(dur)
    rng = make_rng("solariel_phase_v43")
    bells = (
        tubular_bell(t, 0.02, 440.00, decay=2.0, amp=0.72)
        + tubular_bell(t, 0.10, 659.25, decay=1.8, amp=0.55)
        + tubular_bell(t, 0.18, 880.00, decay=1.6, amp=0.44)
    )
    c_env = np.clip(t / 0.35, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.85) / 1.0)
    choir = cathedral_choir(
        t, [293.66, 440.00, 587.33, 739.99, 880.00],
        c_env, "oo", "ah", rng, breath_amt=0.025, detune_spread=0.0045,
    ) * 1.15
    harp_notes = [587.33, 659.25, 739.99, 880.00, 1108.73, 1174.66, 1479.98]
    harp = np.zeros_like(t)
    for i, f in enumerate(harp_notes):
        harp += crystal_fm_bell(t, 0.05 + i * 0.06, f, decay=0.85, mod_ratio=2.0, mod_index=0.65, amp=0.24)
    y = bells + choir + harp
    y = cathedral_shimmer_reverb(y, rng, rt60=2.10, mix=0.36, shimmer_mix=0.20)
    return master_celestial(y, target_rms=0.11, hpf_hz=180.0, fade_in=0.01, fade_out=0.42)


def synth_solariel_judgment() -> np.ndarray:
    dur = 3.20
    t = time_axis(dur)
    rng = make_rng("solariel_judgment_v43")

    buildup_env = np.clip(t / 1.10, 0.0, 1.0) ** 1.4 * (t < 1.44).astype(np.float64)
    gap_fade = np.where((t >= 1.40) & (t < 1.44), (1.44 - t) / 0.04, 1.0)
    buildup_env *= gap_fade
    buildup_choir = cathedral_choir(
        t, [329.63, 493.88, 659.25, 987.77],
        buildup_env, "oo", "ah", rng, breath_amt=0.025, detune_spread=0.005,
    ) * 0.85
    f_rise = exp_sweep(np.clip(t / 1.44, 0.0, 1.0), 440.0, 1318.51, 1.0)
    bowl = np.sin(phase_from_freq(f_rise, len(t))) * (buildup_env ** 1.3) * 0.28

    t0 = 1.52
    ts = np.maximum(0.0, t - t0)
    om = (t >= t0).astype(np.float64)

    impact_bells = (
        tubular_bell(t, t0, 523.25, decay=1.55, amp=0.80)
        + tubular_bell(t, t0, 783.99, decay=1.40, amp=0.64)
        + tubular_bell(t, t0, 1046.50, decay=1.25, amp=0.52)
        + crystal_fm_bell(t, t0, 1567.98, decay=0.95, mod_ratio=1.4142, mod_index=1.2, amp=0.45)
    )
    release_env = np.clip(ts / 0.05, 0.0, 1.0) * np.exp(-ts / 0.90) * om
    release_choir = cathedral_choir(
        t, [261.63, 392.00, 523.25, 659.25, 783.99, 1046.50],
        release_env, "ah", "ee", rng, breath_amt=0.03, detune_spread=0.005,
    ) * 1.20
    release_shing = razor_light_shing(t, t0, 2093.00, rng, dur_dec=0.38, amp=0.42)

    y = buildup_choir + bowl + impact_bells + release_choir + release_shing
    y = cathedral_shimmer_reverb(y, rng, rt60=2.15, mix=0.36, shimmer_mix=0.20)
    return master_celestial(y, target_rms=0.11, hpf_hz=185.0, fade_in=0.015, fade_out=0.42)


def synth_solariel_aegis_shatter() -> np.ndarray:
    dur = 1.65
    t = time_axis(dur)
    rng = make_rng("solariel_aegis_shatter_v43")
    snap = fft_bandpass(colored_noise(len(t), rng, -0.3), 2200.0, 6800.0) * np.exp(-t / 0.045) * 0.25
    shing = razor_light_shing(t, 0.0, 2349.32, rng, dur_dec=0.22, amp=0.52)
    pent = [2637.02, 2349.32, 2093.00, 1760.00, 1567.98, 1318.51, 1174.66]
    shards = np.zeros_like(t)
    for i in range(12):
        t0 = 0.010 + i * 0.072 + float(rng.uniform(0.0, 0.024))
        f = pent[i % len(pent)] * float(rng.uniform(0.98, 1.02))
        if i > 6:
            f *= 0.78
        shards += crystal_fm_bell(t, t0, f, decay=0.30 + 0.12 * float(rng.random()),
                                  mod_ratio=1.4142, mod_index=1.6, amp=0.36 * (1.0 - 0.04 * i))
    sigh_env = np.clip(t / 0.05, 0.0, 1.0) * np.exp(-t / 0.55)
    sigh = cathedral_choir(t, [493.88, 739.99, 987.77], sigh_env, "ee", "oo", rng, breath_amt=0.025) * 0.42
    y = snap + shing + shards + sigh
    y = cathedral_shimmer_reverb(y, rng, rt60=1.20, mix=0.32, shimmer_mix=0.14)
    return master_celestial(y, target_rms=0.105, hpf_hz=260.0, fade_out=0.22)


def synth_sentinel_shield() -> np.ndarray:
    dur = 0.85
    t = time_axis(dur)
    rng = make_rng("sentinel_shield_v43")
    bell = tubular_bell(t, 0.0, 523.25, decay=0.50, amp=0.82)
    ring = crystal_fm_bell(t, 0.0, 1318.51, decay=0.34, mod_ratio=1.618, mod_index=1.4, amp=0.46)
    shing = razor_light_shing(t, 0.0, 1975.53, rng, dur_dec=0.14, amp=0.32)
    y = cathedral_shimmer_reverb(bell + ring + shing, rng, rt60=0.75, mix=0.28, shimmer_mix=0.10)
    return master_celestial(y, target_rms=0.105, hpf_hz=220.0, fade_out=0.14)


def synth_acolyte_chant() -> np.ndarray:
    dur = 1.80
    t = time_axis(dur)
    rng = make_rng("acolyte_chant_v43")
    env = np.clip(t / 0.25, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.50) / 0.62)
    choir = cathedral_choir(t, [329.63, 493.88, 659.25, 987.77], env, "oo", "ah", rng, breath_amt=0.025) * 1.15
    chimes = (
        crystal_fm_bell(t, 0.04, 1318.51, decay=0.70, mod_ratio=1.4142, mod_index=1.1, amp=0.28)
        + crystal_fm_bell(t, 0.24, 1567.98, decay=0.65, mod_ratio=1.4142, mod_index=1.1, amp=0.24)
    )
    y = cathedral_shimmer_reverb(choir + chimes, rng, rt60=1.45, mix=0.34, shimmer_mix=0.16)
    return master_celestial(y, target_rms=0.10, hpf_hz=200.0, fade_in=0.02, fade_out=0.26)


def synth_wisp_cast() -> np.ndarray:
    dur = 0.70
    t = time_axis(dur)
    rng = make_rng("wisp_cast_v43")
    y = (
        crystal_fm_bell(t, 0.0, 1318.51, decay=0.28, mod_ratio=1.4142, mod_index=1.1, amp=0.62)
        + crystal_fm_bell(t, 0.055, 1760.00, decay=0.26, mod_ratio=1.4142, mod_index=1.0, amp=0.45)
        + razor_light_shing(t, 0.0, 2637.02, rng, dur_dec=0.10, amp=0.18)
    )
    y = cathedral_shimmer_reverb(y, rng, rt60=0.65, mix=0.28, shimmer_mix=0.14)
    return master_celestial(y, target_rms=0.095, hpf_hz=320.0, fade_out=0.12)


def synth_stalker_blink() -> np.ndarray:
    """Sleek dark-silk velvet phase-whoosh + subtle low crystal chime (zero harsh white noise!)."""
    dur = 0.65
    t = time_axis(dur)
    rng = make_rng("stalker_blink_v43")
    # Velvet bandpass-swept pink/brown whoosh
    env = np.clip(t / 0.035, 0.0, 1.0) * np.exp(-t / 0.16)
    silk = fft_bandpass(colored_noise(len(t), rng, -1.6), 420.0, 2400.0) * env * 0.65
    # Subtle obsidian crystalline pitch-drop glint
    f_drop = exp_sweep(np.clip(t / 0.22, 0.0, 1.0), 1174.66, 392.00, 1.0)
    tone = np.sin(phase_from_freq(f_drop, len(t))) * (1.0 - np.exp(-t / 0.005)) * np.exp(-t / 0.20) * 0.55
    ping = crystal_fm_bell(t, 0.01, 1567.98, decay=0.22, mod_ratio=1.5, mod_index=0.9, amp=0.24)
    y = cathedral_shimmer_reverb(silk + tone + ping, rng, rt60=0.70, mix=0.26, shimmer_mix=0.06)
    return master_celestial(y, target_rms=0.10, hpf_hz=170.0, fade_out=0.12)


def synth_staff_scythe_surge() -> np.ndarray:
    dur = 1.45
    t = time_axis(dur)
    rng = make_rng("staff_scythe_surge_v43")
    chord = (
        crystal_fm_bell(t, 0.0, 523.25, decay=0.95, mod_ratio=2.0, mod_index=0.9, amp=0.58)
        + crystal_fm_bell(t, 0.025, 783.99, decay=0.90, mod_ratio=1.4142, mod_index=1.1, amp=0.52)
        + crystal_fm_bell(t, 0.055, 1046.50, decay=0.82, mod_ratio=1.4142, mod_index=1.2, amp=0.45)
        + crystal_fm_bell(t, 0.085, 1567.98, decay=0.72, mod_ratio=1.4142, mod_index=1.3, amp=0.36)
    )
    env = np.clip(t / 0.14, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.25) / 0.55)
    choir = cathedral_choir(t, [523.25, 783.99, 1046.50], env, "ah", "ee", rng, breath_amt=0.02) * 0.45
    y = cathedral_shimmer_reverb(chord + choir, rng, rt60=1.20, mix=0.32, shimmer_mix=0.16)
    return master_celestial(y, target_rms=0.105, hpf_hz=200.0, fade_out=0.20)


def measure_spectrum(y: np.ndarray) -> tuple[float, float, float]:
    spec = np.abs(np.fft.rfft(y)) ** 2
    freqs = np.fft.rfftfreq(len(y), 1.0 / SR)
    total = float(np.sum(spec) + 1e-12)
    sub_pct = 100.0 * float(np.sum(spec[freqs < 180.0])) / total
    crys_pct = 100.0 * float(np.sum(spec[(freqs >= 1200.0) & (freqs <= 8500.0)])) / total
    mag = np.sqrt(spec)
    centroid = float(np.sum(freqs * mag) / (np.sum(mag) + 1e-12))
    return sub_pct, crys_pct, centroid


def main():
    jobs: list[tuple[str, Callable[[], np.ndarray], float, int]] = [
        ("solariel_lance", synth_solariel_lance, 0.78, 40),
        ("solariel_barrage", synth_solariel_barrage, 0.78, 40),
        ("solariel_phase", synth_solariel_phase, 0.85, 40),
        ("solariel_judgment", synth_solariel_judgment, 0.85, 40),
        ("solariel_aegis_shatter", synth_solariel_aegis_shatter, 0.78, 40),
        ("sentinel_shield", synth_sentinel_shield, 0.75, 28),
        ("acolyte_chant", synth_acolyte_chant, 0.75, 28),
        ("wisp_cast", synth_wisp_cast, 0.75, 28),
        ("stalker_blink", synth_stalker_blink, 0.75, 28),
        ("staff_scythe_surge", synth_staff_scythe_surge, 0.75, 28),
    ]

    V4_DIR.mkdir(parents=True, exist_ok=True)
    sounds_cfg = json.loads(SOUNDS_JSON.read_text(encoding="utf-8"))
    failures: list[str] = []

    print(f"{'CUE':24s} {'DUR':>5s} {'PEAK':>7s} {'RMS':>7s} {'<180Hz':>7s} {'1.2-8.5k':>8s} {'CENTROID':>9s}")
    print("-" * 74)
    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        for name, fn, vol, atten in jobs:
            samples = fn()
            wav_p = tmp_dir / f"{name}.wav"
            ogg_p = V4_DIR / f"{name}.ogg"
            write_wav16(wav_p, samples, SR)
            encode_ogg_mono(wav_p, ogg_p)

            dec = decode_ogg_to_f32(ogg_p)
            info = probe_ogg(ogg_p)
            dur_s = float(info["duration"])
            pk_db = dbfs(float(np.max(np.abs(dec))))
            rms_db = dbfs(float(np.sqrt(np.mean(dec * dec))))
            sub_pct, crys_pct, centroid = measure_spectrum(dec)
            print(f"{name:24s} {dur_s:4.2f}s {pk_db:6.2f}  {rms_db:6.2f}  {sub_pct:6.2f}%  {crys_pct:7.2f}%  {centroid:7.0f} Hz")

            if pk_db > -2.2:
                failures.append(f"{name}: peak {pk_db:.2f} dBFS > -2.2 dBFS")
            if not (-23.0 <= rms_db <= -14.5):
                failures.append(f"{name}: RMS {rms_db:.2f} dBFS outside [-23.0, -14.5]")
            if not (1100.0 <= centroid <= 4200.0):
                failures.append(f"{name}: centroid {centroid:.0f} Hz outside [1100, 4200]")
            if name.startswith("solariel_") and sub_pct >= 10.0:
                failures.append(f"{name}: <180Hz energy {sub_pct:.2f}% >= 10.0%")

            if name in sounds_cfg:
                for entry in sounds_cfg[name].get("sounds", []):
                    entry["volume"] = vol
                    entry["attenuation_distance"] = atten

    SOUNDS_JSON.write_text(json.dumps(sounds_cfg, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("-" * 74)
    if failures:
        print("ACOUSTIC AUDIT FAILED:")
        for f in failures:
            print("  -", f)
        sys.exit(1)
    print("ACOUSTIC AUDIT PASSED: 10/10 quiet, velvet-pure celestial & mob cues!")


if __name__ == "__main__":
    main()
