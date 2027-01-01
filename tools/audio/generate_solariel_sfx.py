#!/usr/bin/env python3
"""
Wave 16 — Bespoke Heavenly Cathedral SFX Engine for Solariel, The Gilded Arbiter (Dawn Seraph).

Synthesizes 8 studio-grade mono 44.1 kHz Ogg Vorbis (-q:a 6) boss audio cues using pure NumPy + FFmpeg:
  - Cathedral hall FFT convolution reverb (rt60=2.4s) with architectural early reflections & air darkening
  - Formant-synthesized angelic choir ("Ah" / "Oh" parallel resonant formant filter banks, choral
    multi-voice detune, independent vibrato, aspirated breath, vowel morphing)
  - Cathedral pipe organ (16' Bourdon, 8' Principal, 4' Octave, warm brass Trumpet reed + windchest chiff)
  - Physical-model golden cathedral bells & celestial plucked harp/chimes
  - Crisp aerodynamic gilded spear & seraphic wing whooshes (zero 8-bit retro synth or laser pews!)
  - Warm transparent mastering (peak -3.5 to -5.5 dBFS, mean -16.0 to -22.0 dBFS, zero harsh clipping)
"""

from __future__ import annotations

import math
import re
import subprocess
import sys
import tempfile
import wave
from pathlib import Path
from typing import Callable, Dict, Sequence, Tuple

import numpy as np

SR = 44100
TWO_PI = 2.0 * math.pi

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
OUT_DIR = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "v4"


# ---------------------------------------------------------------------------
# Core DSP Utilities
# ---------------------------------------------------------------------------

def t_axis(duration_s: float) -> np.ndarray:
    n = max(1, int(round(duration_s * SR)))
    return np.arange(n, dtype=np.float64) / SR


def phase_osc(freq_arr: np.ndarray, phase0: float = 0.0) -> np.ndarray:
    return phase0 + np.cumsum(TWO_PI * freq_arr / SR)


def exp_sweep(n: int, f0: float, f1: float, curve: float = 1.0) -> np.ndarray:
    u = np.linspace(0.0, 1.0, n) ** curve
    return f0 * ((f1 / max(1e-3, f0)) ** u)


def env_ad(t: np.ndarray, attack_s: float, decay_s: float, curve: float = 1.6) -> np.ndarray:
    a = np.clip(t / max(1e-4, attack_s), 0.0, 1.0)
    d = np.exp(-((np.maximum(0.0, t - attack_s) / max(1e-4, decay_s)) ** curve))
    return np.where(t < attack_s, a ** 0.9, d)


def env_asr(t: np.ndarray, t0: float, attack_s: float, hold_s: float, release_s: float) -> np.ndarray:
    ts = t - t0
    att = np.clip(ts / max(1e-4, attack_s), 0.0, 1.0) ** 1.15
    rel_t = np.maximum(0.0, ts - attack_s - hold_s)
    rel = np.exp(-((rel_t / max(1e-4, release_s)) ** 1.35))
    return np.where(ts < 0.0, 0.0, np.where(ts < attack_s, att, rel))


def env_window(t: np.ndarray, fade_in: float = 0.008, fade_out: float = 0.14) -> np.ndarray:
    dur = t[-1]
    e = np.ones_like(t)
    if fade_in > 0:
        e *= np.clip(t / fade_in, 0.0, 1.0) ** 1.3
    if fade_out > 0:
        e *= np.clip((dur - t) / fade_out, 0.0, 1.0) ** 1.6
    return e


def soft_sat(x: np.ndarray, drive: float = 1.5, asym: float = 0.0) -> np.ndarray:
    if drive <= 0.05:
        return x
    y = np.tanh((x + asym * x * x) * drive) / math.tanh(drive)
    y -= np.mean(y)
    return y


def colored_noise(n: int, rng: np.random.Generator, slope: float = -0.55) -> np.ndarray:
    white = rng.standard_normal(n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    freqs[0] = 1.0
    scale = (freqs / 440.0) ** slope
    scale[0] = 0.0
    out = np.fft.irfft(spec * scale, n=n)
    pk = float(np.max(np.abs(out))) + 1e-12
    return out / pk


def fft_bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, roll_oct: float = 0.42) -> np.ndarray:
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    mask = np.ones_like(freqs)
    if lo_hz > 10.0:
        ratio = np.maximum(freqs, 1e-3) / lo_hz
        mask *= 1.0 / (1.0 + ratio ** (-2.0 / max(0.08, roll_oct)))
    if hi_hz < SR * 0.48:
        ratio = np.maximum(freqs, 1e-3) / hi_hz
        mask *= 1.0 / (1.0 + ratio ** (2.0 / max(0.08, roll_oct)))
    mask[0] = 0.0
    return np.fft.irfft(spec * mask, n=n)


def svf_sweep(x: np.ndarray, freq_arr: np.ndarray, q: float = 2.0, mode: str = "bp") -> np.ndarray:
    """2x oversampled Chamberlin SVF for smooth zero-zipper aerodynamic sweeps."""
    n = len(x)
    y = np.zeros(n, dtype=np.float64)
    low = 0.0
    band = 0.0
    damp = 1.0 / max(0.45, q)
    sr2 = SR * 2.0
    f_clamped = np.clip(freq_arr, 28.0, SR * 0.36)
    f_coef = 2.0 * np.sin(np.pi * f_clamped / sr2)
    is_bp = mode == "bp"
    is_lp = mode == "lp"
    is_hp = mode == "hp"
    for i in range(n):
        inp = x[i]
        fc = f_coef[i]
        high = inp - low - damp * band
        band += fc * high
        low += fc * band
        high = inp - low - damp * band
        band += fc * high
        low += fc * band
        if is_bp:
            y[i] = band
        elif is_lp:
            y[i] = low
        elif is_hp:
            y[i] = high
        else:
            y[i] = inp - damp * band
    return y


def wind_whoosh(
    t: np.ndarray,
    rng: np.random.Generator,
    f0: float,
    f_peak: float,
    f1: float,
    peak_frac: float = 0.25,
    q: float = 1.75,
    noise_slope: float = -0.60,
) -> np.ndarray:
    n = len(t)
    u = t / max(1e-4, t[-1])
    freq = np.where(
        u < peak_frac,
        f0 + (f_peak - f0) * (u / max(1e-4, peak_frac)) ** 0.75,
        f1 + (f_peak - f1) * np.exp(-((u - peak_frac) / max(1e-4, 1.0 - peak_frac)) * 3.6),
    )
    core = svf_sweep(colored_noise(n, rng, slope=noise_slope), freq, q=q, mode="bp")
    air = svf_sweep(
        colored_noise(n, rng, slope=noise_slope + 0.32),
        np.minimum(8400.0, freq * 2.05),
        q=max(1.15, q * 0.78),
        mode="bp",
    )
    low = svf_sweep(colored_noise(n, rng, slope=-0.92), np.maximum(70.0, freq * 0.38), q=1.05, mode="lp")
    return core * 0.72 + air * 0.36 + low * 0.42


# ---------------------------------------------------------------------------
# Cathedral Hall Convolution Reverb (rt60 = 2.4s)
# ---------------------------------------------------------------------------

def build_cathedral_ir(rng: np.random.Generator, rt60_s: float = 2.4) -> np.ndarray:
    """Synthesized grand stone cathedral hall IR (early nave reflections + lush darkening tail)."""
    predelay_s = 0.028
    n = int(round((rt60_s + predelay_s) * SR))
    ir = np.zeros(n, dtype=np.float64)

    # Architectural early stone reflections (alternating polarities prevent comb coloration)
    early_taps = (
        (0.015,  0.46), (0.024, -0.38), (0.036,  0.34), (0.051, -0.29),
        (0.069,  0.25), (0.088, -0.21), (0.112,  0.17), (0.141, -0.13),
    )
    for delay_s, amp in early_taps:
        idx = int(round(delay_s * SR))
        if 0 <= idx < n:
            ir[idx] += amp

    # Diffused vaulted tail with smooth progressive air absorption darkening
    pd = int(round(predelay_s * SR))
    tail_n = n - pd
    tail_t = np.arange(tail_n, dtype=np.float64) / SR
    noise = colored_noise(tail_n, rng, slope=-0.38)
    decay = np.exp(-6.9078 * tail_t / max(0.2, rt60_s))
    onset = np.clip(tail_t / 0.048, 0.0, 1.0) ** 1.3
    bright = fft_bandpass(noise, 110.0, 5200.0, 0.48)
    warm = fft_bandpass(noise, 100.0, 2100.0, 0.55)
    dark = fft_bandpass(noise, 90.0, 1050.0, 0.60)
    b1 = np.clip(tail_t / (rt60_s * 0.35), 0.0, 1.0)
    b2 = np.clip((tail_t - rt60_s * 0.30) / (rt60_s * 0.55), 0.0, 1.0)
    shaped = bright * (1.0 - b1) + warm * (b1 * (1.0 - b2)) + dark * b2
    ir[pd:] += shaped * decay * onset * 0.24
    return ir / (float(np.sqrt(np.sum(ir * ir))) + 1e-12)


def convolve_cathedral(x: np.ndarray, ir: np.ndarray, wet: float = 0.42) -> np.ndarray:
    n_out = len(x)
    n_fft = 1 << (len(x) + len(ir) - 1).bit_length()
    y = np.fft.irfft(np.fft.rfft(x, n=n_fft) * np.fft.rfft(ir, n=n_fft), n=n_fft)[:n_out]
    return x * (1.0 - wet * 0.36) + y * wet


# ---------------------------------------------------------------------------
# Formant-Synthesized Angelic Choir ("Ah" / "Oh" Filter Banks + Detune/Vibrato)
# ---------------------------------------------------------------------------

# Parallel vocal tract formants: (center_hz, bandwidth_hz, relative_gain)
FORMANTS_AH: Tuple[Tuple[float, float, float], ...] = (
    (680.0, 95.0, 1.00),
    (1180.0, 130.0, 0.64),
    (2620.0, 210.0, 0.24),
    (3450.0, 260.0, 0.11),
)

FORMANTS_OH: Tuple[Tuple[float, float, float], ...] = (
    (440.0, 80.0, 1.00),
    (820.0, 110.0, 0.54),
    (2480.0, 200.0, 0.16),
    (3250.0, 250.0, 0.07),
)


def apply_formant_bank(x: np.ndarray, formants: Sequence[Tuple[float, float, float]]) -> np.ndarray:
    """Exact FFT parallel resonant formant filter bank (zero zipper, natural vocal timbre)."""
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    resp = np.zeros_like(freqs)
    for fc, bw, gain in formants:
        # 2nd-order resonant Lorentzian/bandpass magnitude response
        q = fc / max(20.0, bw)
        u = (freqs / fc) - (fc / np.maximum(freqs, 1.0))
        mag = 1.0 / np.sqrt(1.0 + (q * u) ** 2)
        resp += gain * mag
    # Gentle lip-radiation shelf & high-end silk rolloff
    resp *= 1.0 / (1.0 + (freqs / 5400.0) ** 4)
    resp[0] = 0.0
    out = np.fft.irfft(spec * resp, n=n)
    rms = float(np.sqrt(np.mean(out * out))) + 1e-12
    return out / rms * 0.25


def angelic_choir(
    t: np.ndarray,
    notes_hz: Sequence[float],
    env: np.ndarray,
    rng: np.random.Generator,
    vowel_morph: np.ndarray | float = 0.65,
    voices_per_note: int = 5,
    detune_cents: float = 11.0,
) -> np.ndarray:
    """
    Lush multi-singer angelic cathedral choir:
      - Bandlimited glottal source (14 natural harmonics with -11 dB/oct vocal slope)
      - Choral unison detune + independent human vibrato (4.8..5.9 Hz) & slow drift
      - Aspirated breath layer blended before the vocal tract
      - Parallel "Oh" <-> "Ah" formant filter banks with smooth vowel crossfade
    """
    n = len(t)
    raw = np.zeros(n, dtype=np.float64)
    for base_f in notes_hz:
        max_h = min(16, int(7200.0 / max(80.0, base_f)))
        for v in range(voices_per_note):
            cents = rng.uniform(-detune_cents, detune_cents)
            if v == 0:
                cents *= 0.2
            f_v = base_f * (2.0 ** (cents / 1200.0))
            vib_rate = rng.uniform(4.7, 5.85)
            vib_depth = rng.uniform(0.0042, 0.0078)
            vib_phase = rng.uniform(0.0, TWO_PI)
            # Vibrato blooms gently over the first 0.25s like real singers
            vib_ramp = np.clip(t / 0.28, 0.0, 1.0)
            f_inst = f_v * (1.0 + vib_depth * vib_ramp * np.sin(TWO_PI * vib_rate * t + vib_phase))
            ph = phase_osc(f_inst, phase0=rng.uniform(0.0, TWO_PI))

            voice = np.zeros(n, dtype=np.float64)
            for k in range(1, max_h + 1):
                amp_k = 1.0 / (k ** 1.28)
                voice += amp_k * np.sin(k * ph + rng.uniform(0.0, 0.35))
            # Subtle per-singer amplitude undulation
            sway = 0.90 + 0.10 * np.sin(TWO_PI * rng.uniform(0.35, 0.95) * t + rng.uniform(0.0, TWO_PI))
            raw += voice * sway

    raw /= max(1.0, (len(notes_hz) * voices_per_note) ** 0.65)
    # Add natural vocal air / choral breath prior to formant shaping
    breath = fft_bandpass(colored_noise(n, rng, -0.45), 320.0, 4800.0, 0.45) * 0.14
    source = (raw + breath) * env

    ah = apply_formant_bank(source, FORMANTS_AH)
    oh = apply_formant_bank(source, FORMANTS_OH)
    morph = np.clip(vowel_morph, 0.0, 1.0)
    choir = oh * (1.0 - morph) + ah * morph
    return choir * np.clip(env * 1.15, 0.0, 1.0)


# ---------------------------------------------------------------------------
# Cathedral Pipe Organ (16' Bourdon + 8' Principal + 4' Octave + Warm Brass Reed)
# ---------------------------------------------------------------------------

def cathedral_pipe_organ(
    t: np.ndarray,
    notes_hz: Sequence[float],
    env: np.ndarray,
    rng: np.random.Generator,
    reed_mix: float = 0.38,
) -> np.ndarray:
    """Rich multi-rank cathedral pipe organ with subtle windchest detune & pipe-mouth chiff."""
    n = len(t)
    principals = np.zeros(n, dtype=np.float64)
    reeds = np.zeros(n, dtype=np.float64)

    for f0 in notes_hz:
        # 16' Sub-Bourdon + 8' Principal + 4' Octave + 2-2/3' Nazard
        ranks = (
            (0.5, 0.50, 4),   # 16' Bourdon (warm foundational weight)
            (1.0, 0.62, 7),   # 8' Principal
            (2.0, 0.28, 5),   # 4' Octave
            (3.0, 0.11, 3),   # 2-2/3' Quint
        )
        for mult, r_gain, n_h in ranks:
            f_pipe = f0 * mult * (2.0 ** (rng.uniform(-2.8, 2.8) / 1200.0))
            if f_pipe > 4200.0:
                continue
            # Slight authentic windchest pitch dip at pipe speech onset
            f_inst = f_pipe * (1.0 - 0.004 * np.exp(-t * 18.0))
            ph = phase_osc(f_inst, rng.uniform(0.0, TWO_PI))
            for h in range(1, n_h + 1):
                if f_pipe * h > 6800.0:
                    break
                principals += (r_gain / (h ** 1.45)) * np.sin(h * ph)

        # Warm Cathedral Trumpet / Brass Reed stop (bandlimited saw-like body shaped warmly)
        f_reed = f0 * (2.0 ** (rng.uniform(-3.5, 3.5) / 1200.0))
        ph_r = phase_osc(np.full(n, f_reed), rng.uniform(0.0, TWO_PI))
        for h in range(1, 13):
            if f_reed * h > 5200.0:
                break
            reeds += (1.0 / (h ** 1.08)) * np.sin(h * ph_r)

    norm = max(1.0, len(notes_hz) ** 0.7)
    principals /= norm
    reeds = fft_bandpass(reeds / norm, 140.0, 3400.0, 0.45)
    # Pipe-mouth air chiff on speech onset
    chiff = fft_bandpass(colored_noise(n, rng, -0.5), 420.0, 2600.0, 0.4) * env_ad(t, 0.015, 0.10) * 0.14
    body = principals + reeds * reed_mix + chiff
    return fft_bandpass(body, 42.0, 5600.0, 0.45) * env


# ---------------------------------------------------------------------------
# Physical-Model Golden Cathedral Bells, Gong, Harp, & Spear Steel-Gold Ring
# ---------------------------------------------------------------------------

def golden_cathedral_bell(
    t: np.ndarray,
    t0: float,
    base_hz: float,
    decay_s: float = 2.0,
    major_tierce: bool = True,
    rng: np.random.Generator | None = None,
) -> np.ndarray:
    """Physical-model European cathedral bronze-gold bell with warm acoustic beating & clapper."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    tierce = 1.260 if major_tierce else 1.188
    partials = (
        (0.500, 0.46, decay_s * 1.28),  # Hum tone (octave below)
        (1.000, 0.65, decay_s * 1.00),  # Prime
        (1.0024, 0.28, decay_s * 0.96), # Warm bronze beating twin
        (tierce, 0.26, decay_s * 0.78), # Radiant tierce
        (1.500, 0.22, decay_s * 0.68),  # Quint
        (2.000, 0.28, decay_s * 0.56),  # Nominal
        (2.004, 0.11, decay_s * 0.52),  # Nominal shimmer twin
        (2.996, 0.12, decay_s * 0.36),  # Superquint
        (4.000, 0.07, decay_s * 0.24),  # Upper octave shimmer
    )
    att = np.clip(ts / 0.0045, 0.0, 1.0)
    out = np.zeros_like(t)
    for ratio, amp, dec in partials:
        if base_hz * ratio > 9000.0:
            continue
        f = base_hz * ratio * (1.0 + 0.009 * np.exp(-ts * 22.0))
        ph = TWO_PI * np.cumsum(f) / SR
        out += np.sin(ph) * amp * np.exp(-ts / max(0.04, dec))
    out *= att * mask

    # Soft bronze mallet/clapper strike knock
    if rng is not None:
        clapper = fft_bandpass(colored_noise(len(t), rng, -0.55), base_hz * 1.2, min(4200.0, base_hz * 7.5), 0.4)
        clapper *= env_ad(ts, 0.0018, 0.022, curve=1.5) * mask * 0.26
        out += clapper
    return out


def celestial_harp_pluck(
    t: np.ndarray,
    t0: float,
    freq_hz: float,
    decay_s: float = 0.95,
    rng: np.random.Generator | None = None,
) -> np.ndarray:
    """Warm plucked golden concert harp / celesta-chime string with progressive damping."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    att = np.clip(ts / 0.0032, 0.0, 1.0)
    out = np.zeros_like(t)
    for k in range(1, 9):
        fk = freq_hz * k
        if fk > 8500.0:
            break
        amp = 1.0 / (k ** 1.48)
        dec_k = decay_s / (1.0 + 0.36 * (k ** 1.32))
        out += amp * np.sin(TWO_PI * fk * ts) * np.exp(-ts / max(0.025, dec_k))
    # Subtle delicate chime halo harmonic
    if freq_hz * 2.756 < 9500.0:
        out += 0.08 * np.sin(TWO_PI * freq_hz * 2.756 * ts) * np.exp(-ts / (decay_s * 0.45))
    out *= att * mask
    if rng is not None:
        pluck = fft_bandpass(colored_noise(len(t), rng, -0.45), freq_hz * 1.2, min(5800.0, freq_hz * 3.5), 0.4)
        pluck *= env_ad(ts, 0.001, 0.012, curve=1.6) * mask * 0.09
        out += pluck
    return out


def gilded_steel_ring(
    t: np.ndarray,
    t0: float,
    base_hz: float,
    decay_s: float = 0.58,
    glide: float = 0.018,
) -> np.ndarray:
    """Harmonic forged steel-gold ring (bright, pure, non-harsh, zero Atari sweep)."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    att = np.clip(ts / 0.0025, 0.0, 1.0)
    partials = (
        (1.000, 0.46, decay_s),
        (1.003, 0.18, decay_s * 0.94),
        (1.500, 0.25, decay_s * 0.72),
        (2.002, 0.20, decay_s * 0.56),
        (2.756, 0.14, decay_s * 0.38),
        (3.990, 0.07, decay_s * 0.22),
    )
    out = np.zeros_like(t)
    for ratio, amp, dec in partials:
        if base_hz * ratio > 9200.0:
            continue
        f = base_hz * ratio * (1.0 + glide * np.exp(-ts * 18.0))
        ph = TWO_PI * np.cumsum(f) / SR
        out += amp * np.sin(ph) * np.exp(-ts / max(0.02, dec))
    return out * att * mask


def thunder_impact(
    t: np.ndarray,
    t0: float,
    f_start: float = 130.0,
    f_end: float = 32.0,
    decay_s: float = 1.15,
    rng: np.random.Generator | None = None,
    drive: float = 2.0,
) -> np.ndarray:
    """Authoritative sky-splitting thunder sub-drop + warm rolling atmospheric rumble."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    u = np.clip(ts / max(0.08, decay_s * 0.85), 0.0, 1.0)
    f = f_end + (f_start - f_end) * np.exp(-u * 4.8)
    ph = phase_osc(f)
    env = env_ad(ts, 0.005, decay_s, curve=1.25) * mask
    body = soft_sat(np.sin(ph) + 0.26 * np.sin(2.0 * ph + 0.2) + 0.10 * np.sin(3.0 * ph), drive=drive, asym=0.08) * env
    if rng is not None:
        # Sky-crack + distant rolling cathedral thunder
        crack = fft_bandpass(colored_noise(len(t), rng, -0.35), 260.0, 3800.0, 0.4) * env_ad(ts, 0.002, 0.09) * mask * 0.42
        roll = fft_bandpass(colored_noise(len(t), rng, -1.05), 42.0, 420.0, 0.5) * env_ad(ts, 0.02, decay_s * 1.15) * mask * 0.65
        return body * 0.85 + crack + roll
    return body


# ---------------------------------------------------------------------------
# 8 Bespoke Dawn Seraph (Solariel) Heavenly Audio Recipes
# ---------------------------------------------------------------------------

def sfx_solariel_phase(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """2.8s: Angelic D-major choir chord swell + deep golden cathedral bell (146.8 Hz) + rising heavenly wind."""
    t = t_axis(2.80)
    u = t / t[-1]
    # Angelic D-major choir chord (D3, A3, D4, F#4, A4, D5) swelling from warm "Oh" into radiant "Ah"
    choir_env = env_asr(t, 0.02, 0.52, 0.65, 1.35)
    vowel = np.clip((t - 0.18) / 0.85, 0.0, 1.0)
    choir = angelic_choir(t, [146.83, 220.0, 293.66, 369.99, 440.0, 587.33], choir_env, rng, vowel_morph=vowel)

    # Subtle warm cathedral pipe organ foundation supporting the choir
    organ_env = env_asr(t, 0.05, 0.45, 0.50, 1.15)
    organ = cathedral_pipe_organ(t, [146.83, 220.0, 293.66], organ_env, rng, reed_mix=0.22) * 0.34

    # Deep golden cathedral bell toll (D3 = 146.83 Hz) + shimmering upper harmonic octave bell
    bell_deep = golden_cathedral_bell(t, 0.04, 146.83, decay_s=2.20, major_tierce=True, rng=rng) * 0.78
    bell_hi = golden_cathedral_bell(t, 0.12, 587.33, decay_s=1.45, major_tierce=True) * 0.24

    # Rising heavenly wind halo sweeping up through the sanctuary
    wind = wind_whoosh(t, rng, 190.0, 1850.0, 540.0, peak_frac=0.42, q=1.45, noise_slope=-0.68)
    wind *= env_asr(t, 0.0, 0.40, 0.45, 1.20) * 0.42

    sig = choir * 0.88 + organ + bell_deep + bell_hi + wind
    return convolve_cathedral(sig, ir, wet=0.46) * env_window(t, 0.015, 0.30)


def sfx_solariel_lance(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.2s: Crisp gilded lance pierce: bright harmonic steel-gold ring + fast aerodynamic thrust whoosh + shimmering halo tail."""
    t = t_axis(1.20)
    # Fast aerodynamic spear thrust whoosh (crisp wind-cut, zero laser pew!)
    thrust = wind_whoosh(t, rng, 340.0, 3200.0, 480.0, peak_frac=0.14, q=1.95, noise_slope=-0.50)
    thrust *= env_ad(t, 0.008, 0.42, curve=1.40) * 0.86

    # Crisp gilded steel-gold harmonic ring (F#5 / A5 radiance)
    ring1 = gilded_steel_ring(t, 0.018, 739.99, decay_s=0.68, glide=0.022) * 0.56
    ring2 = gilded_steel_ring(t, 0.032, 1174.66, decay_s=0.52, glide=0.014) * 0.34

    # Clean kinetic spear-thrust weight
    punch = thunder_impact(t, 0.012, f_start=175.0, f_end=58.0, decay_s=0.22, rng=None, drive=1.45) * 0.46

    # Shimmering angelic halo tail (delicate high D-major choir breath + celestial chime)
    halo_env = env_asr(t, 0.04, 0.14, 0.18, 0.65)
    halo_choir = angelic_choir(t, [587.33, 739.99, 880.0], halo_env, rng, vowel_morph=0.75, voices_per_note=4) * 0.32
    halo_chime = celestial_harp_pluck(t, 0.06, 1479.98, decay_s=0.78, rng=rng) * 0.24

    sig = thrust + ring1 + ring2 + punch + halo_choir + halo_chime
    return convolve_cathedral(sig, ir, wet=0.38) * env_window(t, 0.005, 0.18)


def sfx_solariel_barrage(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.5s: Celestial golden harp/chime arpeggio (D5-F#5-A5-D6-F#6) + 5 staggered airy lance launches."""
    t = t_axis(1.50)
    notes = (587.33, 739.99, 880.00, 1174.66, 1479.98)  # D5, F#5, A5, D6, F#6
    sig = np.zeros_like(t)

    # Subtle angelic choir bed uniting the volley
    bed_env = env_asr(t, 0.02, 0.22, 0.42, 0.72)
    sig += angelic_choir(t, [293.66, 440.0, 587.33], bed_env, rng, vowel_morph=0.72, voices_per_note=4) * 0.38

    for i, f_note in enumerate(notes):
        t0 = 0.02 + i * 0.125
        # Golden harp/chime arpeggio note
        sig += celestial_harp_pluck(t, t0, f_note, decay_s=0.82, rng=rng) * (0.48 - i * 0.02)
        # Staggered airy lance launch whoosh + delicate gilded spear ring
        ts = np.maximum(0.0, t - t0)
        m = (t >= t0).astype(np.float64)
        w = wind_whoosh(ts, rng, 380.0 + i * 90.0, 2400.0 + i * 280.0, 420.0, peak_frac=0.10, q=1.9, noise_slope=-0.52)
        w *= env_ad(ts, 0.008, 0.26, curve=1.45) * m * 0.44
        spear = gilded_steel_ring(t, t0 + 0.012, f_note * 0.5, decay_s=0.38, glide=0.016) * 0.22
        sig += w + spear

    return convolve_cathedral(sig, ir, wet=0.42) * env_window(t, 0.008, 0.22)


def sfx_solariel_judgment(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """
    3.8s: Divine Judgment of Heaven:
      - 0..1.85s: Majestic Cathedral Pipe Organ + rising Angelic Choir chord (D3-A3-D4-F#4-A4) + halo shimmer
      - 1.85..3.80s: Sky-splitting thunder impact (130->32 Hz) + colossal golden cathedral gong + reverberating choir sustain!
    """
    t = t_axis(3.80)
    impact_t = 1.85

    # Phase 1 (0..1.85s): Majestic cathedral pipe organ + rising choir crescendo + golden halo shimmer
    build_u = np.clip(t / impact_t, 0.0, 1.0)
    # Brief dramatic 45ms breath-hush right before the sky splits (1.805..1.85s)
    pre_cut = np.where(t < 1.80, 1.0, np.clip((1.845 - t) / 0.045, 0.0, 1.0) ** 1.5)
    organ_env = (0.28 + 0.72 * (build_u ** 1.35)) * np.clip(t / 0.18, 0.0, 1.0) * pre_cut
    organ_notes = [146.83, 220.0, 293.66, 369.99, 440.0]  # D3, A3, D4, F#4, A4
    organ = cathedral_pipe_organ(t, organ_notes, organ_env, rng, reed_mix=0.44) * 0.74

    # Rising angelic choir across buildup AND soaring reverberant sustain after impact!
    choir_build_env = (0.22 + 0.78 * (build_u ** 1.25)) * np.clip(t / 0.24, 0.0, 1.0) * pre_cut
    choir_post_env = env_asr(t, impact_t + 0.03, 0.16, 0.55, 1.15)
    choir_env = np.clip(choir_build_env * 0.85 + choir_post_env * 0.98, 0.0, 1.15)
    vowel_morph = np.clip(0.25 + 0.75 * (build_u ** 0.9), 0.0, 1.0)
    choir = angelic_choir(
        t,
        [146.83, 220.0, 293.66, 369.99, 440.0, 587.33],
        choir_env,
        rng,
        vowel_morph=vowel_morph,
        voices_per_note=6,
        detune_cents=12.5,
    ) * 0.86

    # Ascending celestial halo chimes during buildup (D5-F#5-A5-D6)
    halo = np.zeros_like(t)
    for i, f in enumerate((587.33, 739.99, 880.0, 1174.66)):
        halo += celestial_harp_pluck(t, 0.25 + i * 0.34, f, decay_s=1.05, rng=rng) * (0.20 + i * 0.04)
    # Inward heavenly wind pull building up to 1.85s
    pull = wind_whoosh(t, rng, 160.0, 1350.0, 2400.0, peak_frac=0.47, q=1.55, noise_slope=-0.66)
    pull *= (build_u ** 1.5) * pre_cut * 0.38

    # Phase 2 (1.85..3.80s): Sky-splitting thunder impact (130->32 Hz) + colossal golden cathedral gong!
    thunder = thunder_impact(t, impact_t, f_start=130.0, f_end=32.0, decay_s=1.45, rng=rng, drive=2.25) * 0.96
    gong_low = golden_cathedral_bell(t, impact_t, 110.0, decay_s=2.15, major_tierce=True, rng=rng) * 0.68
    gong_d = golden_cathedral_bell(t, impact_t + 0.015, 293.66, decay_s=1.85, major_tierce=True) * 0.42
    # Radiant golden shockwave wash expanding outward
    ts = np.maximum(0.0, t - impact_t)
    hm = (t >= impact_t).astype(np.float64)
    radiant_wash = wind_whoosh(ts, rng, 260.0, 2400.0, 280.0, peak_frac=0.08, q=1.45, noise_slope=-0.62)
    radiant_wash *= env_ad(ts, 0.015, 1.35, curve=1.25) * hm * 0.64

    sig = organ + choir + halo + pull + thunder + gong_low + gong_d + radiant_wash
    return convolve_cathedral(sig, ir, wet=0.46) * env_window(t, 0.025, 0.34)


def sfx_solariel_aegis_shatter(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.5s: Radiant crystal-gold barrier fracture + cascading glass shards + resonant air release."""
    t = t_axis(1.50)
    # Initial radiant barrier fracture impact + resonant pressure release
    fracture = thunder_impact(t, 0.0, f_start=190.0, f_end=48.0, decay_s=0.34, rng=rng, drive=1.55) * 0.62
    air_rel = wind_whoosh(t, rng, 1800.0, 4600.0, 380.0, peak_frac=0.10, q=1.55, noise_slope=-0.42)
    air_rel *= env_ad(t, 0.005, 0.62, curve=1.35) * 0.68

    # Primary golden crystal bell fracture ring
    barrier_ring = golden_cathedral_bell(t, 0.004, 587.33, decay_s=0.92, major_tierce=True, rng=rng) * 0.42

    # Cascading sparkling glass/crystal shards (22 staggered inharmonic high-Q crystal pings)
    shards = np.zeros_like(t)
    shard_freqs = (
        2960.0, 2637.0, 2349.3, 2093.0, 1975.5, 1760.0, 1568.0, 1480.0,
        3520.0, 3136.0, 2489.0, 2217.5, 1864.7, 1661.2, 1318.5, 1174.7,
        3951.0, 2793.8, 2150.0, 1920.0, 1620.0, 1396.9,
    )
    for i, base_f in enumerate(shard_freqs):
        t0 = 0.006 + (i ** 1.18) * 0.017 + rng.uniform(0.0, 0.014)
        if t0 >= 1.15:
            continue
        ts = np.maximum(0.0, t - t0)
        m = (t >= t0).astype(np.float64)
        f = base_f * rng.uniform(0.97, 1.03)
        dec = rng.uniform(0.12, 0.34)
        amp = rng.uniform(0.10, 0.24) * (1.0 - 0.35 * (i / len(shard_freqs)))
        # Authentic crystalline glass modal ratios
        shard = (
            np.sin(TWO_PI * f * ts) * np.exp(-ts / dec)
            + 0.42 * np.sin(TWO_PI * min(9600.0, f * 1.48) * ts) * np.exp(-ts / (dec * 0.65))
            + 0.20 * np.sin(TWO_PI * min(9800.0, f * 2.31) * ts) * np.exp(-ts / (dec * 0.42))
        )
        shards += shard * np.clip(ts / 0.0012, 0.0, 1.0) * m * amp

    # Soft receding choir sigh as the aegis dissipates
    sigh_env = env_asr(t, 0.08, 0.14, 0.16, 0.78)
    sigh = angelic_choir(t, [440.0, 587.33, 739.99], sigh_env, rng, vowel_morph=0.40, voices_per_note=4) * 0.28

    sig = fracture + air_rel + barrier_ring + shards + sigh
    return convolve_cathedral(sig, ir, wet=0.42) * env_window(t, 0.004, 0.22)


def sfx_solariel_sweep(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.1s: Sweeping Seraphic wing-gust + singing golden blade crescent arc + warm air wake."""
    t = t_axis(1.10)
    # Sweeping majestic seraphic wing-gust (deep feathered air rush + warm mid-air wake)
    wing_gust = wind_whoosh(t, rng, 150.0, 1380.0, 240.0, peak_frac=0.22, q=1.35, noise_slope=-0.76)
    wing_gust *= env_ad(t, 0.025, 0.68, curve=1.30) * 0.88
    wing_feather = wind_whoosh(t, rng, 460.0, 2600.0, 420.0, peak_frac=0.28, q=1.65, noise_slope=-0.52)
    wing_feather *= env_ad(t, 0.035, 0.50, curve=1.35) * 0.46

    # Singing golden blade crescent arc (harmonic gilded resonance sweeping smoothly)
    arc1 = gilded_steel_ring(t, 0.05, 587.33, decay_s=0.62, glide=0.025) * 0.48
    arc2 = gilded_steel_ring(t, 0.08, 880.00, decay_s=0.50, glide=0.018) * 0.32

    # Warm air wake thump + faint celestial chime shimmer
    wake = thunder_impact(t, 0.04, f_start=125.0, f_end=44.0, decay_s=0.34, rng=None, drive=1.25) * 0.44
    chime = celestial_harp_pluck(t, 0.11, 1174.66, decay_s=0.65, rng=rng) * 0.22

    sig = wing_gust + wing_feather + arc1 + arc2 + wake + chime
    return convolve_cathedral(sig, ir, wet=0.40) * env_window(t, 0.010, 0.18)


def sfx_solariel_zenith_impact(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.6s: Descending sky-spear whistle -> thunderous radiant light-pillar detonation + bright choir chime tail."""
    t = t_axis(1.60)
    n = len(t)
    det_t = 0.32

    # Descending sky-spear whistle (0..0.34s: clean aerodynamic Doppler descent, zero cartoon whistle)
    u_d = np.clip(t / det_t, 0.0, 1.0)
    dive_f = 2200.0 * ((360.0 / 2200.0) ** (u_d ** 0.80))
    dive_env = env_ad(t, 0.03, 0.26, curve=1.45) * np.clip((0.35 - t) / 0.05, 0.0, 1.0)
    dive_air = svf_sweep(colored_noise(n, rng, -0.55), dive_f, q=2.5, mode="bp") * dive_env * 0.78
    dive_edge = gilded_steel_ring(t, 0.01, 1479.98, decay_s=0.28, glide=-0.03) * dive_env * 0.22

    # Thunderous radiant light-pillar detonation at 0.32s
    thunder = thunder_impact(t, det_t, f_start=155.0, f_end=34.0, decay_s=0.95, rng=rng, drive=2.15) * 0.94
    bell = golden_cathedral_bell(t, det_t, 293.66, decay_s=1.25, major_tierce=True, rng=rng) * 0.56
    ts = np.maximum(0.0, t - det_t)
    hm = (t >= det_t).astype(np.float64)
    pillar_rush = wind_whoosh(ts, rng, 280.0, 2900.0, 320.0, peak_frac=0.09, q=1.50, noise_slope=-0.58)
    pillar_rush *= env_ad(ts, 0.012, 0.92, curve=1.28) * hm * 0.66

    # Bright angelic choir + celestial chime tail blooming out of the light pillar
    tail_env = env_asr(t, det_t + 0.03, 0.14, 0.28, 0.82)
    tail_choir = angelic_choir(t, [293.66, 440.0, 587.33, 739.99], tail_env, rng, vowel_morph=0.80, voices_per_note=5) * 0.58
    chime1 = celestial_harp_pluck(t, det_t + 0.05, 1174.66, decay_s=0.95, rng=rng) * 0.28
    chime2 = celestial_harp_pluck(t, det_t + 0.14, 1479.98, decay_s=0.85, rng=rng) * 0.24

    sig = dive_air + dive_edge + thunder + bell + pillar_rush + tail_choir + chime1 + chime2
    return convolve_cathedral(sig, ir, wet=0.44) * env_window(t, 0.008, 0.24)


def sfx_solariel_cross_lance(rng: np.random.Generator, ir: np.ndarray) -> np.ndarray:
    """1.8s: Dual harmonic bell charge -> twin sky-cleaving heavenly light blades intersecting with deep cathedral boom."""
    t = t_axis(1.80)
    cross_t = 0.52

    # Phase 1 (0..0.52s): Dual harmonic golden bell charge (D4 & A4 sacred fifth) + gathering light air
    bell_a = golden_cathedral_bell(t, 0.02, 293.66, decay_s=0.85, major_tierce=True, rng=rng) * 0.44
    bell_b = golden_cathedral_bell(t, 0.16, 440.00, decay_s=0.85, major_tierce=True, rng=rng) * 0.44
    charge_u = np.clip(t / cross_t, 0.0, 1.0)
    gather = wind_whoosh(t, rng, 220.0, 1650.0, 2600.0, peak_frac=0.28, q=1.70, noise_slope=-0.62)
    gather *= (charge_u ** 1.3) * (t < cross_t + 0.04).astype(np.float64) * 0.46

    # Phase 2 (0.52s & 0.60s): Twin sky-cleaving heavenly light blades intersecting!
    ts1 = np.maximum(0.0, t - cross_t)
    m1 = (t >= cross_t).astype(np.float64)
    blade1 = wind_whoosh(ts1, rng, 420.0, 3400.0, 480.0, peak_frac=0.10, q=1.85, noise_slope=-0.48)
    blade1 *= env_ad(ts1, 0.007, 0.55, curve=1.35) * m1 * 0.72
    ring1 = gilded_steel_ring(t, cross_t, 739.99, decay_s=0.78, glide=0.024) * 0.48

    ts2 = np.maximum(0.0, t - (cross_t + 0.085))
    m2 = (t >= cross_t + 0.085).astype(np.float64)
    blade2 = wind_whoosh(ts2, rng, 520.0, 3900.0, 520.0, peak_frac=0.10, q=1.90, noise_slope=-0.44)
    blade2 *= env_ad(ts2, 0.007, 0.58, curve=1.35) * m2 * 0.74
    ring2 = gilded_steel_ring(t, cross_t + 0.085, 1174.66, decay_s=0.76, glide=0.020) * 0.46

    # Deep cathedral intersection boom + radiant choir harmonic bloom
    boom = thunder_impact(t, cross_t + 0.05, f_start=140.0, f_end=34.0, decay_s=1.05, rng=rng, drive=2.05) * 0.88
    gong = golden_cathedral_bell(t, cross_t + 0.06, 146.83, decay_s=1.40, major_tierce=True) * 0.48
    choir_env = env_asr(t, cross_t + 0.04, 0.14, 0.30, 0.82)
    choir = angelic_choir(t, [293.66, 369.99, 440.0, 587.33], choir_env, rng, vowel_morph=0.76, voices_per_note=5) * 0.52

    sig = bell_a + bell_b + gather + blade1 + ring1 + blade2 + ring2 + boom + gong + choir
    return convolve_cathedral(sig, ir, wet=0.44) * env_window(t, 0.008, 0.24)


RECIPES: Dict[str, Callable[[np.random.Generator, np.ndarray], np.ndarray]] = {
    "solariel_phase": sfx_solariel_phase,
    "solariel_lance": sfx_solariel_lance,
    "solariel_barrage": sfx_solariel_barrage,
    "solariel_judgment": sfx_solariel_judgment,
    "solariel_aegis_shatter": sfx_solariel_aegis_shatter,
    "solariel_sweep": sfx_solariel_sweep,
    "solariel_zenith_impact": sfx_solariel_zenith_impact,
    "solariel_cross_lance": sfx_solariel_cross_lance,
}


# ---------------------------------------------------------------------------
# Warm Mastering & Loudness Audit (Peak -3.5..-5.5 dBFS, Mean -16..-22 dBFS)
# ---------------------------------------------------------------------------

def measure_volumedetect(ogg_path: Path) -> Tuple[float, float]:
    cmd = ["ffmpeg", "-hide_banner", "-i", str(ogg_path), "-af", "volumedetect", "-f", "null", "-"]
    proc = subprocess.run(cmd, capture_output=True, text=True, check=True)
    mean_m = re.search(r"mean_volume:\s*([-0-9.]+)\s*dB", proc.stderr)
    max_m = re.search(r"max_volume:\s*([-0-9.]+)\s*dB", proc.stderr)
    mean_db = float(mean_m.group(1)) if mean_m else -99.0
    max_db = float(max_m.group(1)) if max_m else -99.0
    return mean_db, max_db


def warm_pre_level(samples: np.ndarray, target_rms_db: float = -18.2, target_peak_db: float = -4.4) -> np.ndarray:
    """Smooth transparent pre-leveling so decoded Ogg hits [-22,-16] mean & [-5.5,-3.5] peak cleanly."""
    y = samples - float(np.mean(samples))
    rms = float(np.sqrt(np.mean(y * y))) + 1e-12
    target_rms = 10.0 ** (target_rms_db / 20.0)
    y = y * (target_rms / rms)

    # Gentle soft-knee musical ceiling so peaks sit warmly around target_peak_db without harsh clipping
    peak_lim = 10.0 ** (target_peak_db / 20.0)
    pk = float(np.max(np.abs(y)))
    if pk > peak_lim:
        # Smooth cubic/tanh knee above 72% of peak_lim
        knee = peak_lim * 0.72
        over = np.maximum(0.0, np.abs(y) - knee)
        headroom = peak_lim - knee
        compressed = knee + headroom * np.tanh(over / max(1e-6, headroom * 1.35))
        y = np.sign(y) * np.where(np.abs(y) > knee, compressed, np.abs(y))

    # Exact peak guard
    pk2 = float(np.max(np.abs(y)))
    if pk2 > peak_lim:
        y *= peak_lim / pk2
    return y


def encode_mastered_ogg(samples: np.ndarray, out_ogg: Path) -> Tuple[float, float]:
    """Encode mono 44.1 kHz Ogg Vorbis (-q:a 6) with warm cathedral EQ and transparent limiter."""
    leveled = warm_pre_level(samples, target_rms_db=-18.0, target_peak_db=-4.3)
    pcm = np.clip(leveled * 32767.0, -32767.0, 32767.0).astype("<i2")
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = Path(tf.name)
    try:
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())

        # Warm transparent cathedral mastering (zero harshness, -4.4 dBFS ceiling ~ 0.602 linear)
        af = (
            "highpass=f=28,"
            "lowpass=f=11200,"
            "equalizer=f=180:width_type=q:width=0.9:g=1.2,"
            "equalizer=f=3200:width_type=q:width=1.3:g=-1.4,"
            "alimiter=limit=0.60:level=false:attack=4:release=55"
        )
        cmd = [
            "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
            "-i", str(wav_path),
            "-af", af,
            "-ac", "1", "-ar", str(SR),
            "-c:a", "libvorbis", "-q:a", "6",
            str(out_ogg),
        ]
        subprocess.run(cmd, check=True)
    finally:
        if wav_path.exists():
            wav_path.unlink(missing_ok=True)
    return measure_volumedetect(out_ogg)


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    only = set(sys.argv[1:])
    ir_rng = np.random.default_rng(16001)
    cathedral_ir = build_cathedral_ir(ir_rng, rt60_s=2.4)

    print(f"{'CUE':26s} {'DUR':>6s} {'MEAN dB':>9s} {'PEAK dB':>9s} {'SIZE':>10s}")
    print("-" * 66)
    failures = []
    done = 0
    for idx, (name, fn) in enumerate(RECIPES.items()):
        if only and name not in only:
            continue
        rng = np.random.default_rng(16200 + idx * 131)
        samples = fn(rng, cathedral_ir)
        out_path = OUT_DIR / f"{name}.ogg"
        mean_db, max_db = encode_mastered_ogg(samples, out_path)
        size = out_path.stat().st_size
        dur = len(samples) / SR
        print(f"{name:26s} {dur:5.2f}s {mean_db:8.2f}  {max_db:8.2f}  {size:8,d} B")
        if not (-5.5 <= max_db <= -3.5):
            failures.append(f"{name}: peak {max_db:.2f} dBFS outside [-5.5, -3.5]")
        if not (-22.0 <= mean_db <= -16.0):
            failures.append(f"{name}: mean {mean_db:.2f} dBFS outside [-22.0, -16.0]")
        done += 1
    print("-" * 66)
    if failures:
        print("LOUDNESS AUDIT WARNINGS:")
        for f in failures:
            print("  -", f)
        return 1
    print(f"DONE: synthesized & verified {done}/8 heavenly Solariel SFX in {OUT_DIR}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
