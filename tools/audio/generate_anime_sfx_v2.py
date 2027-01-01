#!/usr/bin/env python3
"""
Wave 14 — Studio-Grade Anime Capstone DSP SFX Engine v2 (NumPy + FFmpeg 9.0).

Synthesizes 30 bespoke mono 44.1 kHz Ogg Vorbis (-q:a 6) anime SFX using:
  - Exact FFT-shaped pink/brown/violet noise (eliminating harsh white-noise static)
  - Zero-zipper time-varying state-variable filters (SVF) for sweeping blade wind & Doppler
  - FFT convolution reverb with synthesized hall/cavern/temple impulse responses
  - Physical-model modal resonance (bronze temple bells, singing bowls, jade chimes, katana steel)
  - JJK/Bleach asymmetric wavefolder saturation & pitch-dropped sub-bass transients
  - FFmpeg mastering chain (DC/sub-rumble cut, warmth/air EQ, compression, -1.2 dBFS limiter)
"""

from __future__ import annotations

import math
import subprocess
import sys
import tempfile
import wave
from pathlib import Path
from typing import Callable, Dict, Tuple

import numpy as np

SR = 44100
TWO_PI = 2.0 * math.pi

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
OUT_DIR = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "anime"


# ---------------------------------------------------------------------------
# Vectorized Core DSP Building Blocks (NumPy)
# ---------------------------------------------------------------------------

def t_axis(duration_s: float) -> np.ndarray:
    n = max(1, int(round(duration_s * SR)))
    return np.arange(n, dtype=np.float64) / SR


def buf_like(t: np.ndarray) -> np.ndarray:
    return np.zeros(len(t), dtype=np.float64)


def mix_at(dst: np.ndarray, src: np.ndarray, offset_s: float = 0.0, gain: float = 1.0) -> None:
    start = int(round(offset_s * SR))
    if start >= len(dst):
        return
    if start < 0:
        src = src[-start:]
        start = 0
    end = min(len(dst), start + len(src))
    if end > start:
        dst[start:end] += src[: end - start] * gain


def colored_noise(n: int, rng: np.random.Generator, slope: float = -0.5) -> np.ndarray:
    """FFT spectral-slope noise: slope=0 white, -0.5 pink, -1.0 brown, +0.5 bright air."""
    white = rng.standard_normal(n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    freqs[0] = 1.0
    scale = (freqs / 440.0) ** slope
    scale[0] = 0.0
    out = np.fft.irfft(spec * scale, n=n)
    peak = np.max(np.abs(out)) + 1e-12
    return out / peak


def fft_bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, roll_oct: float = 0.4) -> np.ndarray:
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


def svf_sweep(
    x: np.ndarray,
    freq_arr: np.ndarray,
    q: float = 2.0,
    mode: str = "bp",
) -> np.ndarray:
    """Chamberlin-style oversampled SVF with smooth per-sample cutoff sweep."""
    n = len(x)
    y = np.zeros(n, dtype=np.float64)
    low = 0.0
    band = 0.0
    damp = 1.0 / max(0.45, q)
    sr2 = SR * 2.0
    # 2x oversampling stabilizes high-frequency sweeps near 8 kHz
    f_clamped = np.clip(freq_arr, 25.0, SR * 0.36)
    f_coef = 2.0 * np.sin(np.pi * f_clamped / sr2)
    is_bp = mode == "bp"
    is_lp = mode == "lp"
    is_hp = mode == "hp"
    for i in range(n):
        inp = x[i]
        fc = f_coef[i]
        # sub-step 1
        high = inp - low - damp * band
        band += fc * high
        low += fc * band
        # sub-step 2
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


def soft_sat(x: np.ndarray, drive: float = 2.0, asym: float = 0.0) -> np.ndarray:
    if drive <= 0.01:
        return x
    y = np.tanh((x + asym * (x * x)) * drive) / math.tanh(drive)
    y -= np.mean(y)
    return y


def phase_osc(freq_arr: np.ndarray, phase0: float = 0.0) -> np.ndarray:
    return phase0 + np.cumsum(TWO_PI * freq_arr / SR)


def exp_sweep(n: int, f0: float, f1: float, curve: float = 1.0) -> np.ndarray:
    u = np.linspace(0.0, 1.0, n) ** curve
    return f0 * ((f1 / max(1e-3, f0)) ** u)


def env_ad(t: np.ndarray, attack_s: float, decay_s: float, curve: float = 2.0) -> np.ndarray:
    a = np.clip(t / max(1e-4, attack_s), 0.0, 1.0)
    d = np.exp(-((np.maximum(0.0, t - attack_s) / max(1e-4, decay_s)) ** curve))
    return np.where(t < attack_s, a ** 0.85, d)


def env_window(t: np.ndarray, fade_in: float = 0.01, fade_out: float = 0.08) -> np.ndarray:
    dur = t[-1]
    e = np.ones_like(t)
    if fade_in > 0:
        e *= np.clip(t / fade_in, 0.0, 1.0) ** 1.4
    if fade_out > 0:
        e *= np.clip((dur - t) / fade_out, 0.0, 1.0) ** 1.6
    return e


def normalize_peak(x: np.ndarray, target: float = 0.92) -> np.ndarray:
    x = x - np.mean(x)
    pk = np.max(np.abs(x))
    return x * (target / pk) if pk > 1e-9 else x


def make_reverb_ir(
    rng: np.random.Generator,
    rt60_s: float = 1.2,
    predelay_s: float = 0.018,
    damp_hi_hz: float = 4800.0,
    damp_lo_hz: float = 130.0,
    early_taps: Tuple[Tuple[float, float], ...] = (
        (0.013, 0.45), (0.027, 0.34), (0.043, 0.26), (0.068, 0.20), (0.097, 0.14)
    ),
) -> np.ndarray:
    n = max(256, int(round((rt60_s + predelay_s) * SR)))
    t = np.arange(n, dtype=np.float64) / SR
    ir = np.zeros(n, dtype=np.float64)
    for delay_s, amp in early_taps:
        idx = int(round(delay_s * SR))
        if 0 <= idx < n:
            ir[idx] += amp
    pd = int(round(predelay_s * SR))
    tail_n = n - pd
    if tail_n > 32:
        noise = colored_noise(tail_n, rng, slope=-0.35)
        tail_t = np.arange(tail_n, dtype=np.float64) / SR
        decay = np.exp(-6.9 * tail_t / max(0.08, rt60_s))
        onset = np.clip(tail_t / 0.032, 0.0, 1.0)
        # Progressive high-frequency darkening simulated by blending LP version late
        tail_bright = fft_bandpass(noise, damp_lo_hz, damp_hi_hz, 0.45)
        tail_dark = fft_bandpass(noise, damp_lo_hz, max(damp_lo_hz + 400.0, damp_hi_hz * 0.36), 0.5)
        blend = np.clip(tail_t / max(0.15, rt60_s * 0.55), 0.0, 1.0)
        ir[pd:] += (tail_bright * (1.0 - blend) + tail_dark * blend) * decay * onset * 0.18
    return ir / (np.sqrt(np.sum(ir * ir)) + 1e-12)


def convolve_reverb(x: np.ndarray, ir: np.ndarray, wet: float = 0.32) -> np.ndarray:
    n_out = len(x)
    n_fft = 1 << (len(x) + len(ir) - 1).bit_length()
    y = np.fft.irfft(np.fft.rfft(x, n=n_fft) * np.fft.rfft(ir, n=n_fft), n=n_fft)[:n_out]
    return x * (1.0 - wet * 0.40) + y * wet


def modal_ring(
    t: np.ndarray,
    partials: Tuple[Tuple[float, float, float], ...],
    base_hz: float,
    attack_s: float = 0.0025,
    glide: float = 0.0,
) -> np.ndarray:
    """Physical-model sum of (ratio, amp, decay_s) inharmonic partials."""
    out = np.zeros_like(t)
    att = np.clip(t / max(1e-4, attack_s), 0.0, 1.0)
    for ratio, amp, dec in partials:
        f = base_hz * ratio * (1.0 + glide * np.exp(-t * 14.0))
        ph = TWO_PI * np.cumsum(f) / SR
        out += np.sin(ph) * amp * np.exp(-t / max(0.01, dec))
    return out * att


def sub_drop(t: np.ndarray, f_start: float, f_end: float, decay_s: float, drive: float = 2.2) -> np.ndarray:
    u = np.clip(t / max(0.04, decay_s * 0.85), 0.0, 1.0)
    f = f_end + (f_start - f_end) * np.exp(-u * 5.2)
    ph = phase_osc(f)
    env = env_ad(t, 0.004, decay_s, curve=1.25)
    body = np.sin(ph) + 0.25 * np.sin(2.0 * ph + 0.3)
    return soft_sat(body, drive=drive, asym=0.14) * env


def crackle_stream(
    t: np.ndarray,
    rng: np.random.Generator,
    density_per_s: float,
    f_lo: float = 1600.0,
    f_hi: float = 7800.0,
    env_arr: np.ndarray | None = None,
) -> np.ndarray:
    """Sparse electric/energy arc crackles shaped with bandpass impulses (zero static wall)."""
    n = len(t)
    out = np.zeros(n, dtype=np.float64)
    count = int(round(density_per_s * t[-1]))
    for _ in range(count):
        pos = int(rng.integers(0, max(1, n - 400)))
        if env_arr is not None and rng.random() > float(env_arr[pos]) * 1.15 + 0.06:
            continue
        dur_n = int(rng.integers(90, 520))
        end = min(n, pos + dur_n)
        m = end - pos
        tt = np.arange(m, dtype=np.float64) / SR
        amp = rng.uniform(0.35, 1.0) * (float(env_arr[pos]) if env_arr is not None else 1.0)
        f = rng.uniform(f_lo, f_hi)
        snap = np.sin(TWO_PI * f * tt + rng.uniform(0, 6.28)) * 0.45 + rng.standard_normal(m) * 0.55
        out[pos:end] += snap * np.exp(-tt * rng.uniform(110.0, 320.0)) * amp
    return fft_bandpass(out, f_lo * 0.7, min(14000.0, f_hi * 1.4), 0.35)


def wind_whoosh(
    t: np.ndarray,
    rng: np.random.Generator,
    f0: float,
    f_peak: float,
    f1: float,
    peak_frac: float = 0.28,
    q: float = 1.9,
    noise_slope: float = -0.55,
) -> np.ndarray:
    """Rich multi-layered anime aerodynamic wind slash (NO static white hiss!)."""
    n = len(t)
    u = t / max(1e-4, t[-1])
    freq = np.where(
        u < peak_frac,
        f0 + (f_peak - f0) * (u / max(1e-4, peak_frac)) ** 0.72,
        f1 + (f_peak - f1) * np.exp(-((u - peak_frac) / max(1e-4, 1.0 - peak_frac)) * 3.8),
    )
    # Blend pink noise core + subtle bright air edge
    core_n = colored_noise(n, rng, slope=noise_slope)
    air_n = colored_noise(n, rng, slope=noise_slope + 0.35)
    body = svf_sweep(core_n, freq, q=q, mode="bp")
    edge = svf_sweep(air_n, np.minimum(9500.0, freq * 2.15), q=max(1.2, q * 0.8), mode="bp")
    low = svf_sweep(colored_noise(n, rng, slope=-0.9), np.maximum(65.0, freq * 0.34), q=1.1, mode="lp")
    return body * 0.75 + edge * 0.42 + low * 0.45


def katana_draw_slice(t: np.ndarray, rng: np.random.Generator, base_hz: float = 1280.0) -> np.ndarray:
    """Crisp metallic zanpakuto/katana draw-slice transient."""
    partials = (
        (1.0, 0.45, 0.36),
        (1.58, 0.28, 0.25),
        (2.71, 0.22, 0.18),
        (3.92, 0.16, 0.12),
        (5.43, 0.11, 0.08),
    )
    ring = modal_ring(t, partials, base_hz, attack_s=0.0015, glide=0.04)
    z_f = exp_sweep(len(t), base_hz * 0.65, base_hz * 3.4, curve=0.5)
    scrape = svf_sweep(colored_noise(len(t), rng, -0.1), z_f, q=4.5, mode="bp")
    env = env_ad(t, 0.003, 0.19, curve=1.4)
    return ring * 0.62 + scrape * env * 0.52


# Shared precomputed IRs (deterministic seeds for reproducibility)
def build_irs() -> Dict[str, np.ndarray]:
    rng = np.random.default_rng(14001)
    return {
        "tight": make_reverb_ir(rng, rt60_s=0.45, predelay_s=0.010, damp_hi_hz=5800.0),
        "arena": make_reverb_ir(rng, rt60_s=1.35, predelay_s=0.022, damp_hi_hz=4800.0),
        "cavern": make_reverb_ir(rng, rt60_s=2.05, predelay_s=0.030, damp_hi_hz=3900.0),
        "temple": make_reverb_ir(rng, rt60_s=2.55, predelay_s=0.038, damp_hi_hz=3400.0),
    }


# ---------------------------------------------------------------------------
# 30 Bespoke Anime Capstone SFX Recipes (Wave 14 v2)
# ---------------------------------------------------------------------------

def sfx_flash_dash(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(0.68)
    snap = sub_drop(t, 210, 48, 0.18, drive=2.6) * 0.58
    whoosh = wind_whoosh(t, rng, 340, 2600, 420, peak_frac=0.14, q=2.2, noise_slope=-0.45)
    env = env_ad(t, 0.008, 0.24, curve=1.5)
    air_rip = fft_bandpass(colored_noise(len(t), rng, -0.15), 2200, 9500, 0.3) * env_ad(t, 0.003, 0.09)
    sig = snap + whoosh * env * 0.85 + air_rip * 0.35
    return normalize_peak(convolve_reverb(sig, irs["tight"], 0.18) * env_window(t, 0.003, 0.06))


def sfx_perfect_flash(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.05)
    # Slow-mo time-dip bass + crisp glass/steel harmonic ring
    dip = sub_drop(t, 165, 36, 0.55, drive=2.0) * 0.65
    ring = modal_ring(t, ((1.0, 0.55, 0.65), (2.01, 0.32, 0.48), (3.02, 0.22, 0.32), (4.76, 0.12, 0.18)), 1040.0, 0.002)
    whoosh = wind_whoosh(t, rng, 420, 3200, 320, peak_frac=0.18, q=2.4) * env_ad(t, 0.006, 0.36)
    sig = dip + ring * 0.48 + whoosh * 0.68
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.30) * env_window(t, 0.003, 0.09))


def sfx_black_flash_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.40)
    u = t / t[-1]
    # Rising cursed-energy throb + vacuum inward pull + electric sparks intensifying
    pulse_f = 58.0 + 72.0 * (u ** 1.6)
    ph = phase_osc(pulse_f)
    lfo = 0.65 + 0.35 * np.sin(TWO_PI * (4.5 + 11.0 * u) * t)
    sub = soft_sat(np.sin(ph) + 0.35 * np.sin(ph * 1.5), drive=1.9) * lfo * (u ** 0.75) * 0.55
    air = wind_whoosh(t, rng, 180, 1450, 2600, peak_frac=0.92, q=2.3, noise_slope=-0.65) * (u ** 1.1) * 0.72
    sparks = crackle_stream(t, rng, 34.0, 1800, 8200, env_arr=u ** 1.3) * 0.58
    sig = sub + air + sparks
    # Sharp breath cutoff in final 65ms right before impact!
    cut = np.where(t < 1.33, 1.0, np.clip((1.39 - t) / 0.06, 0.0, 1.0) ** 2.0)
    return normalize_peak(convolve_reverb(sig * cut, irs["tight"], 0.20) * env_window(t, 0.02, 0.03))


def sfx_black_flash_impact(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.05)
    # 75ms vacuum silence-suck -> catastrophic JJK distorted bass drop + bone crunch + spatial lightning!
    vac = np.zeros_like(t)
    vm = t < 0.075
    vac[vm] = fft_bandpass(colored_noise(len(t), rng, -0.7), 90, 900)[vm] * (t[vm] / 0.075) ** 2.2 * 0.42
    t_hit = np.maximum(0.0, t - 0.075)
    hit_mask = (t >= 0.075).astype(np.float64)

    # Brutal bone/concrete transient crunch
    crunch_env = env_ad(t_hit, 0.0015, 0.085, curve=1.6) * hit_mask
    crunch = soft_sat(fft_bandpass(colored_noise(len(t), rng, -0.15), 220, 4600, 0.3), drive=4.2) * crunch_env * 0.92
    punch = sub_drop(t_hit, 280, 32, 0.42, drive=3.6) * hit_mask * 0.85

    # Signature JJK distorted sub-bass space-warp boom (chest-rattling!)
    boom_f = 135.0 * np.exp(-t_hit * 3.8) + 27.5
    bph = phase_osc(boom_f)
    boom = soft_sat(np.sin(bph) + 0.55 * np.sin(bph * 2.02) + 0.25 * np.sin(bph * 3.01), drive=3.8, asym=0.22)
    boom *= env_ad(t_hit, 0.006, 1.05, curve=1.35) * hit_mask * 0.95

    # Violent crimson-black spatial lightning arcs snapping outward
    arc_env = env_ad(t_hit, 0.004, 0.95, curve=1.1) * hit_mask
    arcs = crackle_stream(t, rng, 58.0, 1400, 9200, env_arr=arc_env) * 0.82

    # High-pitched eerie spatial distortion ring hanging in the air
    s_ring = modal_ring(t_hit, ((1.0, 0.35, 0.92), (1.414, 0.22, 0.72), (2.73, 0.14, 0.48)), 780.0, 0.012) * hit_mask

    sig = vac + crunch + punch + boom + arcs + s_ring * 0.24
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.34) * env_window(t, 0.004, 0.18))


def sfx_heavenly_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(0.88)
    u = t / t[-1]
    # Zero magic: raw muscular coil, leather/air pull, cold steel click
    pull = wind_whoosh(t, rng, 150, 920, 1800, peak_frac=0.9, q=1.5, noise_slope=-0.8) * (u ** 1.2) * 0.55
    heart = sub_drop(np.maximum(0.0, t - 0.18), 95, 38, 0.26, drive=1.8) * (t >= 0.18) * 0.60
    click = modal_ring(np.maximum(0.0, t - 0.66), ((1.0, 0.5, 0.11), (2.3, 0.3, 0.07)), 2150.0, 0.001) * (t >= 0.66)
    sig = pull + heart + click * 0.42
    return normalize_peak(convolve_reverb(sig, irs["tight"], 0.15) * env_window(t, 0.01, 0.04))


def sfx_heavenly_slash(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.32)
    # Supersonic industrial split + heavy kinetic shock thud + cold metallic blade ring
    boom = sub_drop(t, 240, 34, 0.46, drive=3.4) * 0.90
    zip_w = wind_whoosh(t, rng, 460, 4200, 310, peak_frac=0.10, q=2.5, noise_slope=-0.35) * env_ad(t, 0.004, 0.38)
    steel = katana_draw_slice(t, rng, base_hz=1520.0) * 0.72
    tear = fft_bandpass(colored_noise(len(t), rng, -0.2), 1800, 10500, 0.3) * env_ad(t, 0.002, 0.14)
    sig = boom + zip_w * 0.92 + steel + tear * 0.45
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.26) * env_window(t, 0.003, 0.12))


def sfx_hollow_purple_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.90)
    u = t / t[-1]
    # Dual opposing detuned harmonics converging (Blue high shimmer + Red low rumble) -> tense silence notch
    blue_f = 330.0 + 390.0 * (u ** 1.4) + 14.0 * np.sin(TWO_PI * 7.2 * t)
    red_f = 165.0 - 52.0 * (u ** 0.9) + 9.0 * np.sin(TWO_PI * 5.3 * t)
    b_ph = phase_osc(blue_f)
    r_ph = phase_osc(red_f)
    blue = (np.sin(b_ph) * 0.5 + np.sin(b_ph * 1.503) * 0.28 + np.sin(b_ph * 2.006) * 0.18) * (u ** 0.7)
    red = soft_sat(np.sin(r_ph) + 0.45 * np.sin(r_ph * 0.5), drive=2.4) * (u ** 0.8)
    air = wind_whoosh(t, rng, 140, 1100, 2900, peak_frac=0.94, q=2.6, noise_slope=-0.6) * (u ** 1.1)
    arcs = crackle_stream(t, rng, 28.0, 2000, 8800, env_arr=u ** 1.5)
    # Converging chime shimmer near 70-95%
    fuse = modal_ring(np.maximum(0.0, t - 1.25), ((1.0, 0.4, 0.55), (1.498, 0.3, 0.42), (2.0, 0.2, 0.32)), 620.0, 0.04) * (t >= 1.25)
    sig = blue * 0.36 + red * 0.52 + air * 0.62 + arcs * 0.50 + fuse * 0.40
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.30) * env_window(t, 0.03, 0.05))


def sfx_hollow_purple_fire(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.20)
    # Tearing void launch: deep sub-bass gravitational warp + roaring plasma wind + howling harmonic
    warp = sub_drop(t, 185, 31, 0.92, drive=3.6) * 0.95
    roar = wind_whoosh(t, rng, 180, 1650, 280, peak_frac=0.20, q=2.0, noise_slope=-0.65) * env_ad(t, 0.015, 1.35, curve=1.2)
    # Hollow eerie resonant chord tearing through space
    f_void = 110.0 * np.exp(-t * 0.55) + 46.0
    vph = phase_osc(f_void)
    hum = soft_sat(np.sin(vph) + 0.5 * np.sin(vph * 1.498) + 0.3 * np.sin(vph * 2.99), drive=2.9)
    hum *= (0.72 + 0.28 * np.sin(TWO_PI * 16.0 * t)) * env_ad(t, 0.018, 1.25)
    sparks = crackle_stream(t, rng, 38.0, 1500, 8800, env_arr=env_ad(t, 0.01, 1.25))
    sig = warp + roar * 0.90 + hum * 0.48 + sparks * 0.52
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.38) * env_window(t, 0.006, 0.22))


def sfx_hollow_purple_boom(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.75)
    # Split-second void implosion -> earth-erasing sub-bass shockwave + cosmic roar + shattering space
    impl = fft_bandpass(colored_noise(len(t), rng, -0.7), 120, 1600) * (t < 0.11) * (t / 0.11) ** 2.4 * 0.45
    t_h = np.maximum(0.0, t - 0.11)
    hm = (t >= 0.11).astype(np.float64)
    drop = sub_drop(t_h, 195, 26, 1.55, drive=4.0) * hm * 1.05
    blast = wind_whoosh(t_h, rng, 220, 2100, 210, peak_frac=0.09, q=1.5, noise_slope=-0.72) * env_ad(t_h, 0.01, 1.65, curve=1.2) * hm
    shatter = crackle_stream(t_h, rng, 52.0, 1600, 10500, env_arr=env_ad(t_h, 0.005, 1.15) * hm)
    tone = modal_ring(t_h, ((1.0, 0.30, 1.55), (1.33, 0.22, 1.25), (2.01, 0.14, 0.9)), 146.8, 0.025) * hm
    sig = impl + drop + blast * 0.98 + shatter * 0.65 + tone * 0.42
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.42) * env_window(t, 0.005, 0.26))


def sfx_getsuga_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.30)
    u = t / t[-1]
    # Heavy Bleach spiritual-pressure draw: rising steel whine + swirling air vacuum + dark sub-rumble
    wind = wind_whoosh(t, rng, 150, 950, 2200, peak_frac=0.92, q=2.1, noise_slope=-0.62) * (u ** 1.05) * 0.78
    sub = soft_sat(np.sin(phase_osc(48.0 + 44.0 * u * u)), drive=2.2) * (u ** 0.85) * 0.52
    whine = modal_ring(t, ((1.0, 0.22, 1.3), (1.98, 0.14, 1.2)), 660.0 + 0.0, 0.25)
    # Pitch-bend the steel shimmer upward slightly using a rising harmonic carrier
    shimmer_f = 520.0 + 840.0 * (u ** 1.6)
    shimmer = np.sin(phase_osc(shimmer_f)) * (u ** 1.4) * 0.20
    arcs = crackle_stream(t, rng, 20.0, 1600, 7200, env_arr=u ** 1.5) * 0.35
    sig = wind + sub + whine * (u ** 1.1) * 0.25 + shimmer + arcs
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.24) * env_window(t, 0.025, 0.04))


def sfx_getsuga_fire(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    """
    ICONIC Bleach TYBW Getsuga Tensho:
      1) Crisp heavy Zanpakuto steel-draw slice transient (0-90ms)
      2) HUGE sweeping hurricane crescent WIND WHOOSH ripping across space (150-900ms)
      3) Chest-rattling dark-reiatsu sub-wave roar + rushing arc energy wash tail (0-2.3s)
    """
    t = t_axis(2.35)
    n = len(t)

    # Layer 1: Razor Zanpakuto edge slice right as blade clears the arc
    steel = katana_draw_slice(t, rng, base_hz=1240.0) * 0.72

    # Layer 2: Unmistakable sweeping hurricane crescent WIND SLASH (dual wide wind bands tearing air!)
    w_main = wind_whoosh(t, rng, 280, 2450, 310, peak_frac=0.12, q=1.55, noise_slope=-0.46)
    w_main *= env_ad(t, 0.010, 1.42, curve=1.20)
    w_high = wind_whoosh(t, rng, 1100, 5600, 740, peak_frac=0.09, q=1.85, noise_slope=-0.12)
    w_high *= env_ad(t, 0.006, 0.78, curve=1.32)
    # Rushing blade-wake gale sweeping past the viewer
    w_gale = wind_whoosh(t, rng, 520, 3100, 440, peak_frac=0.22, q=1.65, noise_slope=-0.38)
    w_gale *= env_ad(t, 0.025, 1.15, curve=1.25)
    # Rushing low hurricane tail that keeps tearing forward as the crescent flies
    w_low = svf_sweep(colored_noise(n, rng, -0.88), exp_sweep(n, 500.0, 125.0, curve=0.7), q=1.15, mode="lp")
    w_low *= env_ad(t, 0.018, 1.55, curve=1.18)

    # Layer 3: TYBW deep dark-crimson reiatsu roar + sub-bass boom!
    boom = sub_drop(t, 200, 31, 0.84, drive=3.4) * 0.82
    roar_f = 92.0 * np.exp(-t * 2.1) + 42.0
    rph = phase_osc(roar_f)
    roar = soft_sat(np.sin(rph) + 0.50 * np.sin(rph * 1.51) + 0.22 * np.sin(rph * 2.98), drive=3.2, asym=0.16)
    roar *= env_ad(t, 0.016, 1.24, curve=1.25) * 0.44

    # Layer 4: Crackling dark energy filaments trailing off the crescent horns
    arc_env = env_ad(t, 0.015, 1.15, curve=1.15)
    arcs = crackle_stream(t, rng, 34.0, 1500, 8200, env_arr=arc_env) * 0.44

    sig = steel + w_main * 1.28 + w_high * 0.82 + w_gale * 0.65 + w_low * 0.82 + boom + roar + arcs
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.34) * env_window(t, 0.004, 0.24))


def sfx_senbonzakura_open(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.40)
    # Soft aristocratic singing-bowl chime ("Chire") -> silky delicate petal breeze (zero harshness!)
    chime = modal_ring(
        t,
        ((1.0, 0.34, 1.55), (2.76, 0.14, 0.95), (5.40, 0.06, 0.55)),
        587.3,
        attack_s=0.012,
    ) * 0.42
    t_sh = np.maximum(0.0, t - 0.18)
    sh_mask = (t >= 0.18).astype(np.float64)
    # Delicate low-amplitude floating petal chimes
    shimmer = np.zeros_like(t)
    for i in range(12):
        off = 0.20 + i * 0.12 + rng.uniform(-0.02, 0.03)
        f = rng.choice([880.0, 1046.5, 1174.7, 1318.5, 1760.0]) * rng.uniform(0.99, 1.01)
        tt = np.maximum(0.0, t - off)
        m = t >= off
        shimmer += np.sin(TWO_PI * f * tt) * np.exp(-tt / rng.uniform(0.18, 0.38)) * m * rng.uniform(0.018, 0.036)
    # Gentle airy sakura breeze (240..1350 Hz smooth pink/brown sweep — calm & soothing)
    breeze = wind_whoosh(t_sh, rng, 240, 1350, 420, peak_frac=0.30, q=1.15, noise_slope=-0.82) * env_ad(t_sh, 0.22, 1.65) * sh_mask
    sub = sub_drop(t, 110, 48, 0.50, drive=1.0) * 0.15
    sig = chime + shimmer + breeze * 0.58 + sub
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.46) * env_window(t, 0.02, 0.34), target=0.72)


def sfx_senbonzakura_loop(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.20)
    # Ultra-soft silky sakura wind gliding gently (seamless fade-in/out for non-overlapping 2.2s plays)
    env = 0.62 + 0.38 * np.sin(TWO_PI * 0.55 * t - 0.5)
    g1 = wind_whoosh(t, rng, 240, 1120, 340, peak_frac=0.48, q=1.10, noise_slope=-0.88) * env * 0.52
    g2 = wind_whoosh(t, rng, 460, 1250, 520, peak_frac=0.62, q=1.20, noise_slope=-0.78) * (1.0 - 0.30 * env) * 0.24
    sparkle = np.zeros_like(t)
    for i in range(8):
        off = rng.uniform(0.18, 1.80)
        f = rng.choice([1046.5, 1174.7, 1318.5, 1568.0]) * rng.uniform(0.99, 1.01)
        tt = np.maximum(0.0, t - off)
        m = t >= off
        sparkle += np.sin(TWO_PI * f * tt) * np.exp(-tt / rng.uniform(0.12, 0.24)) * m * rng.uniform(0.012, 0.026)
    sig = g1 + g2 + sparkle
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.44) * env_window(t, 0.32, 0.32), target=0.62)


def sfx_senbonzakura_close(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.55)
    # Soft petals recalling inward into a delicate singing-bell finish
    swish = wind_whoosh(t, rng, 1180, 520, 240, peak_frac=0.22, q=1.20, noise_slope=-0.82) * env_ad(t, 0.14, 0.78) * 0.50
    lock_t = np.maximum(0.0, t - 0.52)
    lock_m = (t >= 0.52).astype(np.float64)
    chime = modal_ring(lock_t, ((1.0, 0.38, 0.90), (2.76, 0.16, 0.52), (5.40, 0.06, 0.28)), 880.0, 0.008) * lock_m * 0.46
    click = sub_drop(lock_t, 130, 54, 0.20, drive=1.0) * lock_m * 0.14
    sig = swish + chime + click
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.44) * env_window(t, 0.08, 0.28), target=0.68)


def sfx_rasenshuriken_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.75)
    u = t / t[-1]
    # Clean piercing spinning wind-turbine whistle (NOT harsh white noise static!)
    n = len(t)
    f_spin = 680.0 + 1850.0 * (u ** 1.3)
    # Rotational blade flutter amplitude modulation (14 Hz -> 42 Hz!)
    blade_ph = phase_osc(14.0 + 28.0 * u)
    flutter = 0.72 + 0.28 * np.sin(blade_ph)
    # Smooth pink wind driven through tight resonant SVF whistle
    whirl = svf_sweep(colored_noise(n, rng, -0.58), f_spin, q=3.8, mode="bp") * flutter
    whirl2 = svf_sweep(colored_noise(n, rng, -0.40), np.minimum(9200.0, f_spin * 1.95), q=3.2, mode="bp") * flutter
    # Harmonic whistling core tone (soft, glassy turbine whine)
    w_tone = (np.sin(phase_osc(f_spin * 0.5)) * 0.22 + np.sin(phase_osc(f_spin * 0.75)) * 0.14) * flutter * (u ** 0.7)
    sub = soft_sat(np.sin(phase_osc(55.0 + 38.0 * u)), drive=1.8) * 0.45 * (u ** 0.6)
    sig = (whirl * 0.72 + whirl2 * 0.34 + w_tone + sub) * (0.28 + 0.72 * (u ** 0.65))
    return normalize_peak(convolve_reverb(sig, irs["tight"], 0.18) * env_window(t, 0.03, 0.06))


def sfx_rasenshuriken_throw(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.38)
    n = len(t)
    u = t / t[-1]
    # Classic Doppler jet-shuriken flying away across the battlefield
    f_dop = 2450.0 * np.exp(-u * 1.45) + 420.0
    flutter = 0.68 + 0.32 * np.sin(phase_osc(38.0 - 18.0 * u))
    whistle = svf_sweep(colored_noise(n, rng, -0.50), f_dop, q=3.4, mode="bp") * flutter
    wind = wind_whoosh(t, rng, 650, 2900, 380, peak_frac=0.14, q=1.85, noise_slope=-0.52)
    whine = np.sin(phase_osc(f_dop * 0.55)) * 0.16 * flutter
    env = env_ad(t, 0.015, 0.95, curve=1.2)
    sig = (whistle * 0.78 + wind * 0.72 + whine) * env
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.28) * env_window(t, 0.008, 0.16))


def sfx_rasenshuriken_boom(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.50)
    # Iconic Rasenshuriken: 90ms air-suck implosion -> expanding screaming wind-vortex dome!
    impl = wind_whoosh(t, rng, 260, 1400, 2800, peak_frac=0.04, q=2.2) * (t < 0.09) * (t / 0.09) ** 2.0 * 0.55
    th = np.maximum(0.0, t - 0.09)
    hm = (t >= 0.09).astype(np.float64)
    n = len(t)
    # Giant hollow wind-tunnel cyclone dome roar
    sub = sub_drop(th, 190, 29, 1.35, drive=3.1) * hm * 0.92
    dome_f = 1900.0 * np.exp(-th * 1.15) + 460.0
    flutter = 0.76 + 0.24 * np.sin(TWO_PI * 22.0 * th)
    vortex = svf_sweep(colored_noise(n, rng, -0.58), dome_f, q=2.8, mode="bp") * flutter * env_ad(th, 0.025, 1.65) * hm
    rush = wind_whoosh(th, rng, 260, 2300, 260, peak_frac=0.12, q=1.55, noise_slope=-0.68) * env_ad(th, 0.02, 1.75) * hm
    # Microscopic razor-blade air shearing (soft, airy, zero harsh clipping)
    shear = fft_bandpass(colored_noise(n, rng, -0.15), 2600, 8200, 0.35) * env_ad(th, 0.015, 0.95) * hm * 0.26
    sig = impl + sub + vortex * 0.86 + rush * 0.88 + shear
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.38) * env_window(t, 0.005, 0.25))


def sfx_chidori_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.88)
    n = len(t)
    u = t / t[-1]
    # Authentic Chidori: jagged high-voltage Tesla arc whips & ragged electric plasma snaps (NO bird-whistle grid!)
    raw_hum = (
        np.sin(TWO_PI * 108.0 * t + 0.4 * np.sin(TWO_PI * 52.0 * t)) * 0.48
        + np.sin(TWO_PI * 217.0 * t + 0.6 * np.sin(TWO_PI * 95.0 * t)) * 0.32
        + np.sin(TWO_PI * 432.0 * t) * 0.16
    )
    hum = soft_sat(raw_hum, drive=3.1, asym=0.15) * (0.42 + 0.58 * u) * 0.36
    # Sparse chaotic high-voltage jumping arc bursts (filtered noise + brief unstable frequency jitter)
    plasma = np.zeros(n, dtype=np.float64)
    off = 0.02
    while off < 1.78:
        dur = rng.uniform(0.035, 0.115)
        tt = np.maximum(0.0, t - off)
        m = (t >= off) & (t < off + dur)
        if np.any(m):
            lt = tt[m] / dur
            f_center = rng.uniform(1400.0, 4600.0)
            mod = 1.0 + 0.38 * np.sin(TWO_PI * rng.uniform(42.0, 115.0) * tt[m])
            burst = soft_sat(np.sin(TWO_PI * np.cumsum(f_center * mod) / SR), drive=2.8)
            hiss = fft_bandpass(rng.standard_normal(int(np.sum(m))), f_center * 0.65, min(12000.0, f_center * 1.9), 0.35)
            env_b = (np.sin(np.pi * lt) ** 0.9) * (0.55 + 0.45 * u[m])
            plasma[m] += (burst * 0.28 + hiss * 0.72) * env_b * rng.uniform(0.18, 0.36)
        off += rng.uniform(0.06, 0.16)
    arcs = crackle_stream(t, rng, 72.0, 1900, 10800, env_arr=0.45 + 0.55 * u) * 0.78
    air = fft_bandpass(colored_noise(n, rng, -0.35), 900, 5200, 0.4) * (0.20 + 0.35 * u) * 0.30
    sig = hum + plasma + arcs + air
    return normalize_peak(convolve_reverb(sig, irs["tight"], 0.20) * env_window(t, 0.025, 0.07))


def sfx_chidori_lunge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.48)
    # Supersonic lightning thrust: thunderclap transient + high-voltage plasma shriek + Doppler air whip!
    clap = sub_drop(t, 320, 38, 0.44, drive=3.6) * 0.90
    whip = wind_whoosh(t, rng, 650, 4400, 520, peak_frac=0.09, q=2.2, noise_slope=-0.32) * env_ad(t, 0.004, 0.52)
    # Sharp soaring electric spear scream
    f_arc = exp_sweep(len(t), 2800.0, 740.0, curve=0.65)
    arc_tone = soft_sat(np.sin(phase_osc(f_arc + 190.0 * np.sin(TWO_PI * 86.0 * t))), drive=2.6)
    arc_tone *= env_ad(t, 0.004, 0.46) * 0.32
    arcs = crackle_stream(t, rng, 64.0, 1800, 10200, env_arr=env_ad(t, 0.004, 0.85)) * 0.82
    sig = clap + whip * 0.88 + arc_tone + arcs
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.30) * env_window(t, 0.003, 0.14))


def sfx_solar_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.18)
    u = t / t[-1]
    # Sun Breathing inhale: warm roaring flame draw + crisp nichirin blade ring
    flame = wind_whoosh(t, rng, 140, 820, 1950, peak_frac=0.9, q=1.6, noise_slope=-0.72) * (u ** 1.0) * 0.78
    sizzle = crackle_stream(t, rng, 28.0, 1800, 7800, env_arr=u ** 1.2) * 0.38
    steel = katana_draw_slice(np.maximum(0.0, t - 0.52), rng, base_hz=1440.0) * (t >= 0.52) * 0.58
    sub = soft_sat(np.sin(phase_osc(56.0 + 48.0 * u)), drive=1.9) * (u ** 0.8) * 0.46
    sig = flame + sizzle + steel + sub
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.24) * env_window(t, 0.02, 0.05))


def sfx_solar_judgment(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.90)
    # Yoriichi Sun Breathing x Vergil Judgment Cut: scorching flame-whoosh + razor katana steel + glass cuts!
    flame = wind_whoosh(t, rng, 200, 1800, 260, peak_frac=0.14, q=1.65, noise_slope=-0.68) * env_ad(t, 0.01, 1.15)
    steel = katana_draw_slice(t, rng, base_hz=1360.0) * 0.82
    boom = sub_drop(t, 220, 38, 0.62, drive=3.0) * 0.82
    # Dimensional Vergil glass-cut shimmer chimes
    cuts = np.zeros_like(t)
    for i, off in enumerate((0.08, 0.20, 0.33, 0.48)):
        tt = np.maximum(0.0, t - off)
        m = t >= off
        f = 1864.0 + i * 240.0
        cuts += modal_ring(tt, ((1.0, 0.32, 0.22), (1.92, 0.20, 0.14)), f, 0.001) * m * 0.34
    embers = crackle_stream(t, rng, 40.0, 1600, 8600, env_arr=env_ad(t, 0.02, 1.1)) * 0.48
    sig = flame * 0.96 + steel + boom + cuts + embers
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.34) * env_window(t, 0.004, 0.20))


def sfx_conqueror_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.20)
    u = t / t[-1]
    # Oppressive atmospheric silence-drop + heavy taiko heartbeat + creeping crimson static
    beat = sub_drop(np.maximum(0.0, t - 0.12), 115, 36, 0.40, drive=2.6) * (t >= 0.12) * 0.72
    beat2 = sub_drop(np.maximum(0.0, t - 0.62), 125, 34, 0.44, drive=2.9) * (t >= 0.62) * 0.86
    drone = soft_sat(np.sin(TWO_PI * 46.0 * t) + 0.4 * np.sin(TWO_PI * 69.0 * t), drive=2.2) * (u ** 1.1) * 0.45
    haki = crackle_stream(t, rng, 26.0, 1200, 7400, env_arr=u ** 1.4) * 0.42
    sig = beat + beat2 + drone + haki
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.32) * env_window(t, 0.015, 0.04))


def sfx_conqueror_wrath(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    """Iconic One Piece Conqueror's Haki: deep bass-gong ripple + psychic ear-ring + black-red lightning!"""
    t = t_axis(2.50)
    # Massive oppressive low-frequency bass pulse shockwave
    sub = sub_drop(t, 155, 25, 1.55, drive=4.0) * 1.10
    # Signature metallic deep bronze Haki gong ripple
    gong = modal_ring(
        t,
        ((1.0, 0.62, 1.75), (1.38, 0.35, 1.35), (2.11, 0.24, 0.92), (3.17, 0.14, 0.55)),
        118.0,
        attack_s=0.008,
        glide=0.06,
    ) * 0.58
    # Subtle piercing psychic pressure ring (classic anime fainting cue!)
    psy = np.sin(TWO_PI * 1980.0 * t) * env_ad(t, 0.04, 1.05, curve=1.2) * 0.09
    # Sky-splitting crimson-black Haki thunder whips
    bolt_env = env_ad(t, 0.005, 1.30)
    bolts = crackle_stream(t, rng, 56.0, 1100, 9200, env_arr=bolt_env) * 0.78
    # Expanding atmospheric pressure wave
    wave_w = wind_whoosh(t, rng, 150, 980, 180, peak_frac=0.14, q=1.35, noise_slope=-0.82) * env_ad(t, 0.012, 1.65)
    sig = sub + gong + psy + bolts + wave_w * 0.88
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.42) * env_window(t, 0.004, 0.24))


def sfx_azure_lotus_open(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    """Calm Xianxia domain opening (1.90s): warm 392 Hz jade singing bowl + 4 pentatonic plucks + soft pink mist breeze."""
    t = t_axis(1.90)
    # Warm 392 Hz (G4) jade singing bowl with subtle organic acoustic beating (zero harsh clang)
    bowl = modal_ring(
        t,
        (
            (1.000, 0.48, 1.65),
            (1.0032, 0.22, 1.60),
            (2.000, 0.14, 1.05),
            (2.756, 0.08, 0.68),
            (4.010, 0.03, 0.36),
        ),
        392.0,
        attack_s=0.022,
    ) * 0.58
    # 4 gentle guzheng/jade pentatonic plucks (G4, A4, C5, E5) with soft warm wooden decay
    pluck_notes = (392.0, 440.0, 523.25, 659.25)
    plucks = np.zeros_like(t)
    for i, f in enumerate(pluck_notes):
        off = 0.12 + i * 0.165
        tt = np.maximum(0.0, t - off)
        m = (t >= off).astype(np.float64)
        p_tone = modal_ring(
            tt,
            (
                (1.000, 0.44, 0.72),
                (2.000, 0.18, 0.38),
                (3.002, 0.07, 0.20),
                (4.005, 0.025, 0.11),
            ),
            f,
            attack_s=0.0045,
        )
        # Delicate silk-string finger transient
        finger = fft_bandpass(colored_noise(len(t), rng, -0.5), f * 1.4, min(4200.0, f * 3.8), 0.45)
        finger *= env_ad(tt, 0.0015, 0.018, curve=1.5) * 0.06
        plucks += (p_tone + finger) * m * (0.28 - i * 0.015)
    # Soft pink mist breeze drifting calmly across the lotus sanctuary
    mist = wind_whoosh(t, rng, 210, 940, 310, peak_frac=0.34, q=1.15, noise_slope=-0.84)
    mist *= env_ad(t, 0.20, 1.35, curve=1.35) * 0.42
    # Gentle warm foundation (non-distorted sine breath)
    warmth = np.sin(TWO_PI * 196.0 * t) * env_ad(t, 0.08, 1.25, curve=1.3) * 0.16
    sig = bowl + plucks + mist + warmth
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.44) * env_window(t, 0.015, 0.30), target=0.78)


def sfx_azure_lotus_strike(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    """Clean aerodynamic jade-spear thrust (0.56s): smooth 280->1480->360 Hz air cut + 659.25 Hz whisper ping + light taut thud."""
    t = t_axis(0.56)
    # Smooth aerodynamic spear-thrust air cut (zero katana_draw_slice metallic scrape!)
    air_cut = wind_whoosh(t, rng, 280, 1480, 360, peak_frac=0.22, q=1.65, noise_slope=-0.70)
    air_cut *= env_ad(t, 0.010, 0.26, curve=1.45) * 0.68
    # Subtle 659.25 Hz (E5) jade whisper ping
    ping = modal_ring(
        t,
        (
            (1.000, 0.36, 0.28),
            (1.003, 0.12, 0.26),
            (2.002, 0.10, 0.14),
            (3.010, 0.03, 0.07),
        ),
        659.25,
        attack_s=0.005,
    ) * 0.30
    # Light taut kinetic thud (warm, clean, non-distorted)
    thud = sub_drop(t, 148, 56, 0.15, drive=1.05) * 0.34
    sig = air_cut + ping + thud
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.26) * env_window(t, 0.005, 0.11), target=0.74)


def sfx_azure_lotus_plunge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    """Serene celestial jade sky-sword plunge (1.95s): smooth 920->260 Hz dive whistle -> warm bronze-jade impact + calm 196 Hz temple bell + airy sweep."""
    t = t_axis(1.95)
    n = len(t)
    # Smooth descending dive whistle (920 -> 260 Hz over 0..0.34s, airy & organic)
    dive_dur = 0.34
    u_dive = np.clip(t / dive_dur, 0.0, 1.0)
    dive_f = 920.0 * ((260.0 / 920.0) ** (u_dive ** 0.85))
    dive_env = env_ad(t, 0.05, 0.24, curve=1.5) * np.clip((0.36 - t) / 0.08, 0.0, 1.0)
    dive_air = svf_sweep(colored_noise(n, rng, -0.72), dive_f, q=2.6, mode="bp") * dive_env * 0.56
    dive_breath = np.sin(phase_osc(dive_f)) * dive_env * 0.14
    dive = dive_air + dive_breath

    # Impact onset at 0.28s (zero katana_draw_slice!)
    th = np.maximum(0.0, t - 0.28)
    hm = (t >= 0.28).astype(np.float64)

    # Warm bronze-jade impact (135 -> 36 Hz, round and authoritative without clipping)
    impact = sub_drop(th, 135, 36, 0.92, drive=1.55) * hm * 0.68
    # Calm 196 Hz (G3) temple bell resonance with gentle acoustic beating
    bell = modal_ring(
        th,
        (
            (1.000, 0.52, 1.48),
            (1.0038, 0.24, 1.42),
            (1.500, 0.18, 0.98),
            (2.000, 0.15, 0.76),
            (2.742, 0.08, 0.44),
        ),
        196.0,
        attack_s=0.010,
        glide=0.008,
    ) * hm * 0.60
    # Soft airy lotus wake sweeping outward
    airy = wind_whoosh(th, rng, 190, 980, 240, peak_frac=0.14, q=1.25, noise_slope=-0.80)
    airy *= env_ad(th, 0.025, 1.25, curve=1.3) * hm * 0.52
    sig = dive + impact + bell + airy
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.42) * env_window(t, 0.010, 0.28), target=0.82)


def sfx_fury_lotus_charge(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.90)
    u = t / t[-1]
    # Unstable dual Heavenly Flame fusion: warm fire rumble + rising crystalline violet compression
    fire = wind_whoosh(t, rng, 120, 680, 1800, peak_frac=0.92, q=1.6, noise_slope=-0.78) * (u ** 0.9) * 0.80
    f_whine = 220.0 + 760.0 * (u ** 1.65)
    ph = phase_osc(f_whine)
    hum = soft_sat(np.sin(ph) * 0.45 + np.sin(ph * 1.498) * 0.30, drive=2.2) * (u ** 1.1) * 0.36
    sub = soft_sat(np.sin(phase_osc(48.0 + 62.0 * u * u)), drive=2.4) * (u ** 0.75) * 0.56
    embers = crackle_stream(t, rng, 36.0, 1600, 8800, env_arr=u ** 1.3) * 0.48
    sig = fire + hum + sub + embers
    return normalize_peak(convolve_reverb(sig, irs["arena"], 0.28) * env_window(t, 0.025, 0.05))


def sfx_fury_lotus_boom(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.80)
    # Cataclysmic BTTH Angry Buddha Lotus: implosion -> thunder-crack -> earth-shaking firestorm roar!
    impl = wind_whoosh(t, rng, 190, 1100, 2600, peak_frac=0.04, q=2.1) * (t < 0.12) * (t / 0.12) ** 2.2 * 0.52
    th = np.maximum(0.0, t - 0.12)
    hm = (t >= 0.12).astype(np.float64)
    crack = soft_sat(fft_bandpass(colored_noise(len(t), rng, -0.1), 350, 6200, 0.3), drive=4.5) * env_ad(th, 0.002, 0.14) * hm * 0.88
    drop = sub_drop(th, 210, 26, 1.65, drive=4.1) * hm * 1.10
    firestorm = wind_whoosh(th, rng, 180, 1650, 170, peak_frac=0.10, q=1.35, noise_slope=-0.80) * env_ad(th, 0.015, 1.95, curve=1.18) * hm
    debris = crackle_stream(th, rng, 50.0, 1400, 9600, env_arr=env_ad(th, 0.01, 1.55) * hm) * 0.62
    sig = impl + crack + drop + firestorm * 1.02 + debris
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.44) * env_window(t, 0.005, 0.28))


def sfx_sovereign_avatar_open(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(2.60)
    # Colossal ancient bronze temple bell (authentic inharmonic partials + subtle beating!)
    bell_partials = (
        (0.50, 0.42, 2.50),
        (1.00, 0.65, 2.20),
        (1.004, 0.30, 2.15),  # warm acoustic beating!
        (1.19, 0.32, 1.65),
        (1.56, 0.24, 1.35),
        (2.00, 0.26, 1.10),
        (2.74, 0.16, 0.72),
        (3.76, 0.09, 0.46),
    )
    bell = modal_ring(t, bell_partials, 174.61, attack_s=0.004, glide=0.015) * 0.80
    strike = sub_drop(t, 190, 36, 0.85, drive=2.8) * 0.78
    aura = wind_whoosh(t, rng, 200, 1200, 360, peak_frac=0.22, q=1.55, noise_slope=-0.68) * env_ad(t, 0.04, 1.65)
    sig = bell + strike + aura * 0.68
    return normalize_peak(convolve_reverb(sig, irs["temple"], 0.46) * env_window(t, 0.005, 0.28))


def sfx_sovereign_avatar_wave(rng: np.random.Generator, irs: Dict[str, np.ndarray]) -> np.ndarray:
    t = t_axis(1.70)
    bell = modal_ring(t, ((1.0, 0.55, 1.25), (1.005, 0.24, 1.2), (1.56, 0.22, 0.75), (2.74, 0.14, 0.45)), 233.08, 0.003) * 0.58
    slam = sub_drop(t, 200, 34, 0.68, drive=3.0) * 0.86
    wave_w = wind_whoosh(t, rng, 220, 1380, 260, peak_frac=0.14, q=1.55, noise_slope=-0.70) * env_ad(t, 0.01, 0.92)
    sig = bell + slam + wave_w * 0.72
    return normalize_peak(convolve_reverb(sig, irs["cavern"], 0.36) * env_window(t, 0.004, 0.20))


RECIPES: Dict[str, Callable[[np.random.Generator, Dict[str, np.ndarray]], np.ndarray]] = {
    "flash_dash": sfx_flash_dash,
    "perfect_flash": sfx_perfect_flash,
    "black_flash_charge": sfx_black_flash_charge,
    "black_flash_impact": sfx_black_flash_impact,
    "heavenly_charge": sfx_heavenly_charge,
    "heavenly_slash": sfx_heavenly_slash,
    "hollow_purple_charge": sfx_hollow_purple_charge,
    "hollow_purple_fire": sfx_hollow_purple_fire,
    "hollow_purple_boom": sfx_hollow_purple_boom,
    "getsuga_charge": sfx_getsuga_charge,
    "getsuga_fire": sfx_getsuga_fire,
    "senbonzakura_open": sfx_senbonzakura_open,
    "senbonzakura_loop": sfx_senbonzakura_loop,
    "senbonzakura_close": sfx_senbonzakura_close,
    "rasenshuriken_charge": sfx_rasenshuriken_charge,
    "rasenshuriken_throw": sfx_rasenshuriken_throw,
    "rasenshuriken_boom": sfx_rasenshuriken_boom,
    "chidori_charge": sfx_chidori_charge,
    "chidori_lunge": sfx_chidori_lunge,
    "solar_charge": sfx_solar_charge,
    "solar_judgment": sfx_solar_judgment,
    "conqueror_charge": sfx_conqueror_charge,
    "conqueror_wrath": sfx_conqueror_wrath,
    "azure_lotus_open": sfx_azure_lotus_open,
    "azure_lotus_strike": sfx_azure_lotus_strike,
    "azure_lotus_plunge": sfx_azure_lotus_plunge,
    "fury_lotus_charge": sfx_fury_lotus_charge,
    "fury_lotus_boom": sfx_fury_lotus_boom,
    "sovereign_avatar_open": sfx_sovereign_avatar_open,
    "sovereign_avatar_wave": sfx_sovereign_avatar_wave,
}


GENTLE_RECIPES = {"senbonzakura_open", "senbonzakura_loop", "senbonzakura_close"}
CALM_XIANXIA_RECIPES = {"azure_lotus_open", "azure_lotus_strike", "azure_lotus_plunge"}


def encode_mastered_ogg(
    samples: np.ndarray,
    out_ogg: Path,
    gentle: bool = False,
    calm_xianxia: bool = False,
) -> None:
    """Write temp float/PCM16 WAV then master via FFmpeg -> mono 44.1kHz Ogg Vorbis (-q:a 6)."""
    pcm = np.clip(samples * 32767.0, -32767.0, 32767.0).astype("<i2")
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = Path(tf.name)
    try:
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())
        if calm_xianxia:
            # Calm Xianxia mastering chain (zero aggressive acompressor)
            af = (
                "highpass=f=65,"
                "lowpass=f=6400,"
                "volume=0.52,"
                "alimiter=limit=0.56:level=false:attack=5:release=60"
            )
        elif gentle:
            # Soft silky ambient chain (no aggressive compression/bass boost) for delicate petal wind
            af = (
                "highpass=f=85,"
                "lowpass=f=6800,"
                "volume=0.45,"
                "alimiter=limit=0.52:level=false:attack=5:release=60"
            )
        else:
            # Mastering chain: gentle DC/sub cut, warm body bump, crisp air sheen, punchy glue limiter
            af = (
                "highpass=f=24,"
                "equalizer=f=95:width_type=q:width=0.9:g=2.0,"
                "equalizer=f=3200:width_type=q:width=1.4:g=-1.2,"
                "acompressor=threshold=-14dB:ratio=3.2:attack=4:release=85:makeup=2.2,"
                "alimiter=limit=0.87:level=false:attack=2:release=40"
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


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    only = set(sys.argv[1:])
    irs = build_irs()
    done = 0
    for idx, (name, fn) in enumerate(RECIPES.items()):
        if only and name not in only:
            continue
        rng = np.random.default_rng(14100 + idx * 97)
        samples = fn(rng, irs)
        out_path = OUT_DIR / f"{name}.ogg"
        encode_mastered_ogg(
            samples,
            out_path,
            gentle=(name in GENTLE_RECIPES),
            calm_xianxia=(name in CALM_XIANXIA_RECIPES),
        )
        size = out_path.stat().st_size
        dur = len(samples) / SR
        print(f"  [{idx + 1:02d}/30] {name}.ogg  dur={dur:.2f}s  size={size:,} B")
        done += 1
    print(f"DONE: synthesized {done} mastered anime SFX into {OUT_DIR}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
