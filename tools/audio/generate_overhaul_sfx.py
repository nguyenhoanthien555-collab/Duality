#!/usr/bin/env python3
"""Procedural AAA sound-effects synthesizer for Duality Overhaul.

Pure numpy + stdlib + ffmpeg (no scipy required).
Generates 21 mono 44.1 kHz Ogg Vorbis (-q:a 6) sound effects across:
  - assets/duality/sounds/saber/         (6 files)
  - assets/duality/sounds/warden_dragon/ (11 files)
  - assets/duality/sounds/depths/        (4 files)

Also performs full post-encode verification using ffprobe and ffmpeg decode:
codec, channels, sample_rate, duration, file size, peak dBFS, RMS dBFS, DC offset.
"""

from __future__ import annotations

import json
import math
import os
import re
import subprocess
import sys
import tempfile
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, List, Tuple

import numpy as np

SR = 44100
REPO_ROOT = Path(__file__).resolve().parents[2]
SOUNDS_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds"

# =============================================================================
# Core DSP Primitives (Pure NumPy)
# =============================================================================


def make_rng(seed_name: str) -> np.random.Generator:
    """Deterministic seed per sound name."""
    h = 2166136261
    for ch in seed_name.encode("utf-8"):
        h = ((h ^ ch) * 16777619) & 0xFFFFFFFF
    return np.random.default_rng(h)


def time_axis(duration: float, sr: int = SR) -> np.ndarray:
    n = max(1, int(round(duration * sr)))
    return np.arange(n, dtype=np.float64) / sr


def phase_from_freq(freq: np.ndarray | float, n: int, sr: int = SR) -> np.ndarray:
    if np.ndim(freq) == 0:
        return 2.0 * np.pi * float(freq) * np.arange(n, dtype=np.float64) / sr
    return 2.0 * np.pi * np.cumsum(np.asarray(freq, dtype=np.float64)) / sr


def lerp_curve(t: np.ndarray, points: List[Tuple[float, float]]) -> np.ndarray:
    """Piecewise linear envelope over normalized or absolute time points."""
    xs = np.array([p[0] for p in points], dtype=np.float64)
    ys = np.array([p[1] for p in points], dtype=np.float64)
    return np.interp(t, xs, ys)


def exp_sweep(t: np.ndarray, f0: float, f1: float, dur: float | None = None) -> np.ndarray:
    d = t[-1] if dur is None and len(t) > 1 else (dur if dur else 1.0)
    u = np.clip(t / max(d, 1e-9), 0.0, 1.0)
    return f0 * np.power(f1 / max(f0, 1e-6), u)


def adsr(t: np.ndarray, attack: float, decay: float, sustain: float = 0.0, release: float = 0.05) -> np.ndarray:
    """Smooth cosine-attack / exponential-decay / cosine-release envelope."""
    dur = t[-1] if len(t) > 1 else 0.0
    env = np.zeros_like(t)
    # Attack
    if attack > 0:
        m = t < attack
        env[m] = 0.5 - 0.5 * np.cos(np.pi * np.clip(t[m] / attack, 0.0, 1.0))
    # Decay -> sustain
    rel_start = max(attack, dur - release)
    m_dec = (t >= attack) & (t < rel_start)
    if decay > 0:
        env[m_dec] = sustain + (1.0 - sustain) * np.exp(-(t[m_dec] - attack) / max(decay, 1e-5))
    else:
        env[m_dec] = sustain
    # Release
    m_rel = t >= rel_start
    if release > 0 and np.any(m_rel):
        start_val = sustain + (1.0 - sustain) * np.exp(-max(0.0, rel_start - attack) / max(decay, 1e-5)) if decay > 0 else sustain
        if rel_start <= attack:
            start_val = 1.0
        u = np.clip((t[m_rel] - rel_start) / max(release, 1e-5), 0.0, 1.0)
        env[m_rel] = start_val * (0.5 + 0.5 * np.cos(np.pi * u))
    return env


def apply_fades(x: np.ndarray, fade_in_s: float = 0.004, fade_out_s: float = 0.015, sr: int = SR) -> np.ndarray:
    y = x.copy()
    n = len(y)
    fi = min(int(round(fade_in_s * sr)), n // 2)
    fo = min(int(round(fade_out_s * sr)), n // 2)
    if fi > 0:
        w = 0.5 - 0.5 * np.cos(np.pi * np.linspace(0.0, 1.0, fi))
        y[:fi] *= w
    if fo > 0:
        w = 0.5 + 0.5 * np.cos(np.pi * np.linspace(0.0, 1.0, fo))
        y[-fo:] *= w
    if n > 0:
        y[0] = 0.0
        y[-1] = 0.0
    return y


def colored_noise(n: int, rng: np.random.Generator, slope_db_per_oct: float = -3.0, min_freq: float = 20.0) -> np.ndarray:
    """FFT-shaped colored noise (white=0, pink=-3, brown=-6 dB/octave)."""
    white = rng.standard_normal(n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    power = slope_db_per_oct / 6.0  # -3 dB/oct -> -0.5 amplitude slope (1/sqrt(f))
    gain = np.ones_like(freqs)
    nz = freqs > 0
    gain[nz] = np.power(np.maximum(freqs[nz], min_freq) / 1000.0, power)
    gain[0] = 0.0
    y = np.fft.irfft(spec * gain, n=n)
    rms = np.sqrt(np.mean(y * y)) + 1e-12
    return y / rms


def fft_bandpass(x: np.ndarray, lo: float | None = None, hi: float | None = None,
                 slope_oct: float = 0.5, sr: int = SR) -> np.ndarray:
    """Smooth zero-phase Butterworth-like FFT filter (zero ringing)."""
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    mask = np.ones_like(freqs)
    if lo is not None and lo > 0:
        order = max(1.0, 2.0 / max(slope_oct, 0.15))
        ratio = lo / np.maximum(freqs, 1e-6)
        mask *= 1.0 / np.sqrt(1.0 + np.power(np.clip(ratio, 0.0, 1e4), 2.0 * order))
        mask[0] = 0.0
    if hi is not None and hi > 0:
        order = max(1.0, 2.0 / max(slope_oct, 0.15))
        ratio = freqs / hi
        mask *= 1.0 / np.sqrt(1.0 + np.power(np.clip(ratio, 0.0, 1e4), 2.0 * order))
    return np.fft.irfft(spec * mask, n=n)


def fft_shelf(x: np.ndarray, freq: float, gain_db: float, mode: str = "low", sr: int = SR) -> np.ndarray:
    """Smooth low/high shelving EQ in FFT domain."""
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    g = 10.0 ** (gain_db / 20.0)
    log_f = np.log2(np.maximum(freqs, 1.0) / max(freq, 1.0))
    if mode == "low":
        w = 0.5 - 0.5 * np.tanh(log_f * 1.8)
    else:
        w = 0.5 + 0.5 * np.tanh(log_f * 1.8)
    eq = 1.0 + (g - 1.0) * w
    eq[0] = 0.0
    return np.fft.irfft(spec * eq, n=n)


def fft_peaking(x: np.ndarray, freq: float, gain_db: float, q: float = 1.5, sr: int = SR) -> np.ndarray:
    """Smooth peaking bell EQ in FFT domain."""
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    bw = max(0.1, 1.0 / max(q, 0.2))
    log_f = np.log2(np.maximum(freqs, 1.0) / max(freq, 1.0))
    bell = np.exp(-0.5 * (log_f / (0.5 * bw)) ** 2)
    eq = np.power(10.0, (gain_db * bell) / 20.0)
    eq[0] = 0.0
    return np.fft.irfft(spec * eq, n=n)


def dc_block(x: np.ndarray, cutoff_hz: float = 20.0) -> np.ndarray:
    y = x - np.mean(x)
    return fft_bandpass(y, lo=cutoff_hz, hi=None, slope_oct=0.45)


def stft_filter(x: np.ndarray, fc_curve: np.ndarray, bw_oct: float | np.ndarray = 0.9,
                n_fft: int = 1024, hop: int = 256, q_boost: float = 0.0,
                circular: bool = False) -> np.ndarray:
    """Fast overlap-add STFT time-varying bandpass / resonant filter."""
    n = len(x)
    win = np.hanning(n_fft)
    # Periodic pad or zero pad
    if circular:
        pad = n_fft
        xp = np.concatenate([x[-pad:], x, x[:pad]])
        fc_p = np.concatenate([fc_curve[-pad:], fc_curve, fc_curve[:pad]])
        bw_arr = np.full(n, bw_oct) if np.ndim(bw_oct) == 0 else bw_oct
        bw_p = np.concatenate([bw_arr[-pad:], bw_arr, bw_arr[:pad]])
    else:
        pad = n_fft
        xp = np.pad(x, (pad, pad))
        fc_p = np.pad(fc_curve, (pad, pad), mode="edge")
        bw_arr = np.full(n, bw_oct) if np.ndim(bw_oct) == 0 else bw_oct
        bw_p = np.pad(bw_arr, (pad, pad), mode="edge")

    freqs = np.fft.rfftfreq(n_fft, 1.0 / SR)
    log_freqs = np.log2(np.maximum(freqs, 1.0))
    out = np.zeros_like(xp)
    wsum = np.zeros_like(xp)

    for start in range(0, len(xp) - n_fft + 1, hop):
        mid = start + n_fft // 2
        fc = max(25.0, min(float(fc_p[mid]), SR * 0.45))
        bw = max(0.08, float(bw_p[mid]))
        frame = xp[start:start + n_fft] * win
        spec = np.fft.rfft(frame)
        dist = (log_freqs - math.log2(fc)) / max(bw * 0.5, 0.05)
        filt = np.exp(-0.5 * dist * dist)
        if q_boost > 0.0:
            peak_d = (log_freqs - math.log2(fc)) / max(bw * 0.14, 0.02)
            filt = filt + q_boost * np.exp(-0.5 * peak_d * peak_d)
        filt[0] = 0.0
        rec = np.fft.irfft(spec * filt, n=n_fft) * win
        out[start:start + n_fft] += rec
        wsum[start:start + n_fft] += win * win

    res = out / np.maximum(wsum, 1e-8)
    return res[pad:pad + n]


def stft_formant_filter(x: np.ndarray, formants: List[Tuple[np.ndarray, float, float]],
                        n_fft: int = 1024, hop: int = 256) -> np.ndarray:
    """Apply parallel time-varying vocal/monster formant filter bank via STFT.

    Each formant is (freq_curve_hz, bandwidth_oct, linear_gain).
    """
    n = len(x)
    win = np.hanning(n_fft)
    pad = n_fft
    xp = np.pad(x, (pad, pad))
    freqs = np.fft.rfftfreq(n_fft, 1.0 / SR)
    log_freqs = np.log2(np.maximum(freqs, 1.0))
    padded_curves = [(np.pad(fc, (pad, pad), mode="edge"), bw, g) for fc, bw, g in formants]

    out = np.zeros_like(xp)
    wsum = np.zeros_like(xp)
    for start in range(0, len(xp) - n_fft + 1, hop):
        mid = start + n_fft // 2
        frame = xp[start:start + n_fft] * win
        spec = np.fft.rfft(frame)
        filt = np.zeros_like(freqs)
        for fc_p, bw, g in padded_curves:
            fc = max(30.0, min(float(fc_p[mid]), SR * 0.45))
            d = (log_freqs - math.log2(fc)) / max(bw * 0.5, 0.04)
            filt += g * np.exp(-0.5 * d * d)
        filt[0] = 0.0
        rec = np.fft.irfft(spec * filt, n=n_fft) * win
        out[start:start + n_fft] += rec
        wsum[start:start + n_fft] += win * win

    return (out / np.maximum(wsum, 1e-8))[pad:pad + n]


def bandlimited_saw(phase: np.ndarray, freq: np.ndarray | float, harmonics: int = 24,
                    rolloff: float = 0.0) -> np.ndarray:
    """Alias-free additive sawtooth wave with optional spectral tilt."""
    f_arr = np.broadcast_to(np.asarray(freq, dtype=np.float64), phase.shape)
    nyq = SR * 0.44
    out = np.zeros_like(phase)
    for k in range(1, harmonics + 1):
        kf = k * f_arr
        mask = np.clip((nyq - kf) / (SR * 0.06), 0.0, 1.0)
        if not np.any(mask > 0):
            break
        amp = (1.0 / (k ** (1.0 + rolloff))) * ((-1.0) ** (k + 1))
        out += amp * mask * np.sin(k * phase)
    return out * (2.0 / np.pi)


def bandlimited_pulse(phase: np.ndarray, freq: np.ndarray | float, harmonics: int = 20,
                      duty: float = 0.35) -> np.ndarray:
    """Alias-free additive pulse wave (great for lightsaber hums and monster glottis)."""
    f_arr = np.broadcast_to(np.asarray(freq, dtype=np.float64), phase.shape)
    nyq = SR * 0.44
    out = np.zeros_like(phase)
    for k in range(1, harmonics + 1):
        kf = k * f_arr
        mask = np.clip((nyq - kf) / (SR * 0.06), 0.0, 1.0)
        if not np.any(mask > 0):
            break
        amp = (2.0 / (k * math.pi)) * math.sin(k * math.pi * duty)
        out += amp * mask * np.cos(k * phase)
    return out


def comb_flanger(x: np.ndarray, delay_ms_curve: np.ndarray, feedback: float = 0.4, mix: float = 0.5) -> np.ndarray:
    """Vectorized time-varying fractional-delay feed-forward/feedback comb (phaser/Doppler sweep)."""
    n = len(x)
    idx = np.arange(n, dtype=np.float64)
    d_samples = np.clip(delay_ms_curve * SR * 0.001, 1.0, n - 1.0)
    read_pos = np.clip(idx - d_samples, 0.0, n - 1.0)
    delayed = np.interp(read_pos, idx, x)
    # Single-tap feed-forward comb avoids metallic runaway while giving huge Doppler swirl
    if feedback > 0.0:
        read_pos2 = np.clip(idx - 2.0 * d_samples, 0.0, n - 1.0)
        delayed = delayed + feedback * np.interp(read_pos2, idx, x)
    return (1.0 - mix) * x + mix * delayed


def make_cavern_ir(duration_s: float, rng: np.random.Generator,
                   t60_low: float = 1.6, t60_mid: float = 1.0, t60_high: float = 0.45,
                   predelay_ms: float = 14.0, density: float = 2800.0,
                   early_taps: int = 10) -> np.ndarray:
    """Hybrid early-reflection Schroeder taps + frequency-damped velvet cavern IR."""
    n = max(64, int(round(duration_s * SR)))
    t = np.arange(n, dtype=np.float64) / SR
    ir = np.zeros(n, dtype=np.float64)

    # Schroeder-inspired sparse stone chamber early reflections (primes-like timing)
    pd = int(round(predelay_ms * 0.001 * SR))
    base_delays_ms = [7.3, 13.1, 19.7, 27.9, 36.3, 47.1, 59.8, 73.4, 89.2, 108.5, 129.7, 154.3]
    for i, dm in enumerate(base_delays_ms[:early_taps]):
        idx = pd + int(round((dm + rng.uniform(-1.8, 1.8)) * 0.001 * SR))
        if 0 <= idx < n:
            sign = 1.0 if (i % 2 == 0) else -1.0
            amp = 0.42 * (0.78 ** i) * rng.uniform(0.8, 1.15)
            ir[idx] += sign * amp

    # Velvet noise diffuse late cavern tail split into 3 frequency bands for natural air absorption
    velvet = np.zeros(n, dtype=np.float64)
    grid = max(1, int(round(SR / max(density, 200.0))))
    num_cells = max(0, (n - pd) // grid)
    if num_cells > 0:
        offsets = rng.integers(0, grid, size=num_cells)
        positions = pd + np.arange(num_cells) * grid + offsets
        positions = positions[positions < n]
        signs = rng.choice([-1.0, 1.0], size=len(positions))
        velvet[positions] = signs * rng.uniform(0.6, 1.0, size=len(positions))

    low = fft_bandpass(velvet, lo=35.0, hi=320.0, slope_oct=0.7) * np.exp(-6.91 * t / max(t60_low, 0.05))
    mid = fft_bandpass(velvet, lo=280.0, hi=2200.0, slope_oct=0.7) * np.exp(-6.91 * t / max(t60_mid, 0.05))
    high = fft_bandpass(velvet, lo=1800.0, hi=9500.0, slope_oct=0.7) * np.exp(-6.91 * t / max(t60_high, 0.05))

    build = np.clip((t - predelay_ms * 0.001) / 0.035, 0.0, 1.0)
    tail = (low * 0.65 + mid * 0.90 + high * 0.55) * build
    # Combine early + diffuse tail
    ir = ir * 0.6 + tail / (np.sqrt(np.mean(tail * tail)) + 1e-9) * 0.085
    # Slight smooth end fade
    ir = apply_fades(ir, fade_in_s=0.0, fade_out_s=min(0.08, duration_s * 0.2))
    return ir


def schroeder_reverb(x: np.ndarray, ir: np.ndarray, wet: float = 0.28,
                     pre_hp: float = 75.0, pre_lp: float = 9000.0,
                     circular: bool = False) -> np.ndarray:
    """Fast exact FFT convolution with hybrid Schroeder/cavern IR."""
    if wet <= 0.0:
        return x
    if circular:
        n = len(x)
        ir_pad = ir[:n] if len(ir) >= n else np.pad(ir, (0, n - len(ir)))
        rev = np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(ir_pad), n=n)
    else:
        n_conv = len(x) + len(ir) - 1
        n_fft = 1 << int(math.ceil(math.log2(max(n_conv, 2))))
        rev = np.fft.irfft(np.fft.rfft(x, n=n_fft) * np.fft.rfft(ir, n=n_fft), n=n_fft)[:len(x)]
    rev = fft_bandpass(rev, lo=pre_hp, hi=pre_lp, slope_oct=0.6)
    dry_rms = np.sqrt(np.mean(x * x)) + 1e-12
    rev_rms = np.sqrt(np.mean(rev * rev)) + 1e-12
    rev = rev * (dry_rms / rev_rms)
    return (1.0 - wet * 0.45) * x + wet * rev


def add_at(dst: np.ndarray, src: np.ndarray, start_s: float, gain: float = 1.0) -> None:
    idx = int(round(start_s * SR))
    if idx >= len(dst) or idx + len(src) <= 0:
        return
    s0 = max(0, -idx)
    d0 = max(0, idx)
    count = min(len(src) - s0, len(dst) - d0)
    if count > 0:
        dst[d0:d0 + count] += src[s0:s0 + count] * gain


def sparse_crackle(n: int, rng: np.random.Generator, rate_hz_curve: np.ndarray | float,
                   amp_env: np.ndarray | None = None, spike_ms: float = 2.0,
                   lo: float = 1400.0, hi: float = 9500.0) -> np.ndarray:
    """Velocity-shaped electrical plasma crackles / sparks / fracture snaps."""
    rates = np.broadcast_to(np.asarray(rate_hz_curve, dtype=np.float64), (n,))
    probs = np.clip(rates / SR, 0.0, 0.25)
    hits = rng.random(n) < probs
    imp = np.zeros(n, dtype=np.float64)
    hit_idx = np.flatnonzero(hits)
    if len(hit_idx) > 0:
        amps = rng.uniform(0.3, 1.0, size=len(hit_idx)) ** 1.4
        signs = rng.choice([-1.0, 1.0], size=len(hit_idx))
        imp[hit_idx] = signs * amps
    # Tiny exponential burst kernel for crisp snap without single-sample clickiness
    klen = max(4, int(round(spike_ms * 0.001 * SR)))
    kt = np.arange(klen, dtype=np.float64) / SR
    kern = np.exp(-kt / max(spike_ms * 0.00028, 1e-4)) * (0.3 + 0.7 * np.sin(2.0 * np.pi * 2400.0 * kt))
    out = np.fft.irfft(np.fft.rfft(imp, n=n + klen) * np.fft.rfft(kern, n=n + klen), n=n + klen)[:n]
    out = fft_bandpass(out, lo=lo, hi=hi, slope_oct=0.55)
    if amp_env is not None:
        out *= amp_env
    return out


def stone_debris_tail(n: int, rng: np.random.Generator, start_s: float, dur_s: float,
                      count: int, lo_fc: float = 260.0, hi_fc: float = 2400.0) -> np.ndarray:
    """Cascading rock/granite debris clacks & pebbles."""
    out = np.zeros(n, dtype=np.float64)
    for _ in range(count):
        # Bias toward early dense cascade, thinning out over time
        u = rng.random() ** 1.7
        ts = start_s + u * dur_s
        clen = rng.uniform(0.012, 0.065)
        ct = time_axis(clen)
        fc = rng.uniform(lo_fc, hi_fc) * (1.0 - 0.35 * u)
        grain = rng.standard_normal(len(ct)) * np.exp(-ct / rng.uniform(0.004, 0.018))
        grain = fft_bandpass(grain, lo=max(80.0, fc * 0.55), hi=min(12000.0, fc * 1.9), slope_oct=0.4)
        # Small resonant body ping for hard stone
        grain += 0.25 * np.sin(2.0 * np.pi * fc * 0.7 * ct) * np.exp(-ct / 0.010)
        amp = (1.0 - 0.65 * u) * rng.uniform(0.25, 1.0)
        add_at(out, grain, ts, gain=amp)
    return out


def modal_bell(t: np.ndarray, fundamental: float, partials: List[Tuple[float, float, float]],
               strike_ms: float = 2.0, pitch_bend: float = 0.0,
               detune_cents: float = 3.5) -> np.ndarray:
    """Rich physical-modeled stone/crystal/metal bell with subtle beating pairs."""
    out = np.zeros_like(t)
    det_ratio = 2.0 ** (detune_cents / 1200.0)
    for ratio, amp, decay_s in partials:
        f = fundamental * ratio
        if f >= SR * 0.44:
            continue
        if pitch_bend != 0.0:
            fc = f * (1.0 + pitch_bend * np.exp(-t / 0.028))
            ph1 = phase_from_freq(fc, len(t))
            ph2 = phase_from_freq(fc * det_ratio, len(t))
        else:
            ph1 = 2.0 * np.pi * f * t
            ph2 = 2.0 * np.pi * (f * det_ratio) * t
        env = np.exp(-t / max(decay_s, 0.005)) * (1.0 - np.exp(-t / max(strike_ms * 0.001, 1e-4)))
        out += amp * env * (0.62 * np.sin(ph1) + 0.38 * np.sin(ph2))
    return out


def soft_master(x: np.ndarray, drive: float = 1.6, target_peak_db: float = -1.0,
                fade_in_s: float = 0.004, fade_out_s: float = 0.02,
                hp_hz: float = 22.0, apply_dc: bool = True) -> np.ndarray:
    """Warm soft-saturation mastering, DC removal, smooth fades, peak norm."""
    y = np.asarray(x, dtype=np.float64)
    if apply_dc:
        y = dc_block(y, cutoff_hz=hp_hz)
    # Normalize pre-drive gently so drive behaves consistently across sounds
    pre_peak = np.max(np.abs(y)) + 1e-12
    y = y / pre_peak
    if drive > 0.05:
        y = np.tanh(drive * y) / math.tanh(drive)
    # Re-remove any tiny asymmetric DC if any, then fade
    y -= np.mean(y)
    y = apply_fades(y, fade_in_s=fade_in_s, fade_out_s=fade_out_s)
    peak = np.max(np.abs(y)) + 1e-12
    target_lin = 10.0 ** (target_peak_db / 20.0)
    return y * (target_lin / peak)


# =============================================================================
# 1. ZERO SABERS (6 sounds)
# =============================================================================


def synth_saber_ignite() -> np.ndarray:
    """~0.55s: crisp plasma snap + ascending magnetic resonance lock-in."""
    rng = make_rng("saber_ignite")
    dur = 0.55
    t = time_axis(dur)
    n = len(t)

    # Layer 1: High-voltage ignition snap transient (0..45ms)
    snap_env = np.exp(-t / 0.009)
    snap_noise = fft_bandpass(rng.standard_normal(n), lo=1800, hi=12000, slope_oct=0.45) * snap_env
    snap_pop = np.sin(phase_from_freq(exp_sweep(t, 680.0, 92.0, 0.045), n)) * np.exp(-t / 0.014)
    spark = sparse_crackle(n, rng, lerp_curve(t, [(0, 950), (0.04, 420), (0.18, 60), (0.55, 10)]),
                           amp_env=adsr(t, 0.001, 0.09, 0.05, 0.08), spike_ms=1.6, lo=2200, hi=11500)

    # Layer 2: Ascending plasma bloom whoosh
    whoosh_src = colored_noise(n, rng, -2.5)
    whoosh_fc = lerp_curve(t, [(0.0, 210), (0.06, 620), (0.17, 1650), (0.28, 920), (0.55, 340)])
    whoosh = stft_filter(whoosh_src, whoosh_fc, bw_oct=0.75, n_fft=1024, hop=128, q_boost=0.55)
    whoosh *= adsr(t, 0.012, 0.16, 0.18, 0.16)

    # Layer 3: Ascending magnetic resonance lock-in + classic dual-detuned saber hum
    hum_f = lerp_curve(t, [(0.0, 58.0), (0.09, 142.0), (0.21, 102.0), (0.29, 98.0), (0.55, 96.5)])
    ph_a = phase_from_freq(hum_f, n)
    ph_b = phase_from_freq(hum_f * 1.028, n)  # classic beating warble
    hum = 0.55 * bandlimited_pulse(ph_a, hum_f, 18, duty=0.32) + 0.45 * bandlimited_saw(ph_b, hum_f * 1.028, 16, rolloff=0.35)
    hum = fft_bandpass(hum, lo=55.0, hi=1800.0, slope_oct=0.5)
    # Lock-in ring brightness sweep
    hum_bright = stft_filter(hum, lerp_curve(t, [(0.0, 180), (0.12, 1100), (0.26, 520), (0.55, 290)]),
                             bw_oct=1.2, n_fft=1024, hop=128, q_boost=0.4)
    hum_env = adsr(t, 0.025, 0.14, 0.34, 0.24)

    # Layer 4: High-tech crystal lock harmonic chime
    lock_t = np.maximum(0.0, t - 0.13)
    lock_on = (t >= 0.13).astype(np.float64)
    lock_freq = exp_sweep(lock_t, 520.0, 880.0, 0.08)
    lock_ph = phase_from_freq(lock_freq, n)
    lock = lock_on * (0.6 * np.sin(lock_ph) + 0.35 * np.sin(2.0 * lock_ph)) * np.exp(-lock_t / 0.13)

    # Mix
    mix = 0.55 * snap_noise + 0.72 * snap_pop + 0.36 * spark + 0.68 * whoosh + 0.70 * hum * hum_env + 0.55 * hum_bright * hum_env + 0.22 * lock
    mix = fft_peaking(mix, 240.0, 2.5, q=1.2)
    mix = fft_shelf(mix, 5500.0, 2.0, mode="high")
    ir = make_cavern_ir(0.32, rng, t60_low=0.18, t60_mid=0.15, t60_high=0.12, predelay_ms=6.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.11, pre_hp=180.0, pre_lp=8500.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.085)


def synth_saber_swing_z() -> np.ndarray:
    """~0.28s: sleek high-tech emerald energy Doppler whoosh."""
    rng = make_rng("saber_swing_z")
    dur = 0.28
    t = time_axis(dur)
    n = len(t)

    apex = 0.115
    bell = np.exp(-0.5 * ((t - apex) / 0.056) ** 2)
    # Asymmetric fast-in, clean-out air envelope
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.35), np.exp(-(t - apex) / 0.068))

    # Layer 1: Doppler plasma carrier (classic swing pitch bend + emerald magnetic warmth)
    f_dop = 112.0 + 72.0 * bell - 16.0 * (t / dur)
    ph1 = phase_from_freq(f_dop, n)
    ph2 = phase_from_freq(f_dop * 1.031, n)
    # Gentle FM shimmer for emerald energy sleekness
    mod = 0.45 * np.sin(phase_from_freq(f_dop * 2.5, n)) * bell
    core = 0.55 * bandlimited_pulse(ph1 + mod, f_dop, 18, duty=0.34) + 0.45 * bandlimited_saw(ph2, f_dop * 1.031, 14, rolloff=0.3)
    body = fft_bandpass(core, lo=110.0, hi=520.0, slope_oct=0.5) * (bell ** 0.9)
    core = stft_filter(core, lerp_curve(t, [(0.0, 260), (0.09, 980), (0.12, 1380), (0.28, 320)]),
                       bw_oct=1.0, n_fft=512, hop=128, q_boost=0.6)

    # Layer 2: Sleek sweeping air whoosh
    air_fc = lerp_curve(t, [(0.0, 340), (0.08, 1250), (0.12, 2250), (0.20, 980), (0.28, 390)])
    air = stft_filter(colored_noise(n, rng, -2.2), air_fc, bw_oct=0.85, n_fft=512, hop=128, q_boost=0.45)
    air = comb_flanger(air, 0.45 + 1.1 * (1.0 - bell), feedback=0.28, mix=0.45)

    # Layer 3: High-tech emerald laser edge whistle
    whistle_f = lerp_curve(t, [(0.0, 920), (0.115, 2050), (0.28, 1080)])
    whistle = np.sin(phase_from_freq(whistle_f, n)) * (bell ** 1.4)

    mix = (0.72 * core + 0.52 * body + 0.85 * air + 0.14 * whistle) * env
    mix = fft_shelf(mix, 4200.0, 2.2, mode="high")
    mix = fft_peaking(mix, 240.0, 3.0, q=1.0)
    return soft_master(mix, drive=1.7, target_peak_db=-1.0, fade_in_s=0.005, fade_out_s=0.032)


def synth_saber_swing_zx() -> np.ndarray:
    """~0.32s: darker, heavier void-plasma Doppler cut."""
    rng = make_rng("saber_swing_zx")
    dur = 0.32
    t = time_axis(dur)
    n = len(t)

    apex = 0.132
    bell = np.exp(-0.5 * ((t - apex) / 0.068) ** 2)
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.45), np.exp(-(t - apex) / 0.078))

    # Layer 1: Menacing low-pitched void plasma FM sweep
    f_dop = 68.0 + 48.0 * bell - 10.0 * (t / dur)
    ph1 = phase_from_freq(f_dop, n)
    ph2 = phase_from_freq(f_dop * 0.502, n)  # heavy sub-octave weight
    fm_mod = (0.65 + 0.9 * bell) * np.sin(phase_from_freq(f_dop * 1.5, n))
    core = (0.58 * bandlimited_saw(ph1 + fm_mod, f_dop, 20, rolloff=0.25)
            + 0.42 * np.sin(ph2)
            + 0.25 * bandlimited_pulse(ph1 * 1.02, f_dop * 1.02, 16, duty=0.25))
    core = stft_filter(core, lerp_curve(t, [(0.0, 140), (0.11, 680), (0.14, 860), (0.32, 170)]),
                       bw_oct=0.95, n_fft=512, hop=128, q_boost=0.7)

    # Layer 2: Heavy tearing air displacement
    air_fc = lerp_curve(t, [(0.0, 180), (0.10, 820), (0.14, 1380), (0.24, 520), (0.32, 190)])
    air = stft_filter(colored_noise(n, rng, -3.5), air_fc, bw_oct=0.9, n_fft=512, hop=128, q_boost=0.45)
    air = comb_flanger(air, 0.9 + 1.8 * (1.0 - bell), feedback=0.35, mix=0.5)

    # Layer 3: Razor dark void-edge grit
    edge = fft_bandpass(rng.standard_normal(n), lo=2400, hi=7800, slope_oct=0.5) * (bell ** 1.3)
    edge *= (0.65 + 0.35 * np.sin(2.0 * np.pi * 64.0 * t))

    # Layer 4: Subtle low-end punch right through apex
    sub = np.sin(phase_from_freq(exp_sweep(t, 125.0, 44.0, dur), n)) * (bell ** 1.8)

    mix = (0.85 * core + 0.72 * air + 0.22 * edge + 0.38 * sub) * env
    mix = fft_peaking(mix, 110.0, 3.0, q=1.1)
    mix = fft_peaking(mix, 3600.0, 1.8, q=1.3)
    return soft_master(mix, drive=2.4, target_peak_db=-1.0, fade_in_s=0.006, fade_out_s=0.030)


def synth_saber_hit_z() -> np.ndarray:
    """~0.32s: razor energy-slice sizzle + crisp harmonic zing."""
    rng = make_rng("saber_hit_z")
    dur = 0.32
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Crisp slice punch
    thump = np.sin(phase_from_freq(exp_sweep(t, 210.0, 58.0, 0.14), n)) * np.exp(-t / 0.048)

    # Layer 2: Hot plasma sizzle + high-tech sparks
    sizzle_env = adsr(t, 0.001, 0.095, 0.06, 0.09)
    sizzle = stft_filter(rng.standard_normal(n), lerp_curve(t, [(0.0, 6200), (0.04, 4200), (0.20, 2600), (0.32, 1800)]),
                         bw_oct=1.2, n_fft=512, hop=128) * sizzle_env
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1200), (0.05, 520), (0.2, 80), (0.32, 20)]),
                            amp_env=np.exp(-t / 0.11), spike_ms=1.5, lo=2600, hi=12000)

    # Layer 3: Crisp harmonic emerald zing (FM pitch drop)
    z_freq = lerp_curve(t, [(0.0, 2100), (0.03, 1480), (0.14, 960), (0.32, 740)])
    z_mod = 1.4 * np.exp(-t / 0.045) * np.sin(phase_from_freq(z_freq * 1.498, n))
    zing = (0.65 * np.sin(phase_from_freq(z_freq, n) + z_mod)
            + 0.35 * np.sin(phase_from_freq(z_freq * 0.5, n))) * np.exp(-t / 0.095)

    # Layer 4: Quick emerald bite body
    bite = np.sin(phase_from_freq(exp_sweep(t, 440.0, 118.0, 0.11), n)) * np.exp(-t / 0.028)

    mix = 0.85 * thump + 0.58 * bite + 0.62 * sizzle + 0.50 * sparks + 0.44 * zing
    mix = fft_peaking(mix, 3200.0, 2.5, q=1.2)
    ir = make_cavern_ir(0.20, rng, t60_low=0.12, t60_mid=0.10, t60_high=0.08, predelay_ms=5.0, early_taps=5)
    mix = schroeder_reverb(mix, ir, wet=0.09, pre_hp=250.0, pre_lp=9000.0)
    return soft_master(mix, drive=2.0, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.036)


def synth_saber_hit_zx() -> np.ndarray:
    """~0.36s: heavier void-tear slash + high-voltage crack."""
    rng = make_rng("saber_hit_zx")
    dur = 0.36
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Brutal sub-impact slam
    slam_f = exp_sweep(t, 165.0, 38.0, 0.22)
    slam = (0.75 * np.sin(phase_from_freq(slam_f, n)) + 0.25 * np.sin(phase_from_freq(slam_f * 2.0, n))) * np.exp(-t / 0.085)

    # Layer 2: High-voltage electric arc crack
    hv_env = adsr(t, 0.001, 0.12, 0.04, 0.09)
    hv = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1800), (0.04, 900), (0.15, 220), (0.36, 30)]),
                        amp_env=hv_env, spike_ms=2.2, lo=1500, hi=12000)
    crack_burst = fft_bandpass(rng.standard_normal(n), lo=900, hi=9500, slope_oct=0.4) * np.exp(-t / 0.016)

    # Layer 3: Dark downward void-tear FM rip
    tear_f = exp_sweep(t, 640.0, 118.0, 0.26)
    tear_mod = (2.2 * np.exp(-t / 0.09)) * np.sin(phase_from_freq(tear_f * 2.41, n))
    tear = np.sin(phase_from_freq(tear_f, n) + tear_mod) * adsr(t, 0.002, 0.13, 0.05, 0.08)
    tear = fft_bandpass(tear, lo=120, hi=5200, slope_oct=0.5)

    # Layer 4: Razor dark plasma hiss
    hiss = stft_filter(colored_noise(n, rng, -1.5), lerp_curve(t, [(0.0, 4800), (0.12, 1800), (0.36, 650)]),
                       bw_oct=1.1, n_fft=512, hop=128) * np.exp(-t / 0.13)

    mix = 0.95 * slam + 0.68 * crack_burst + 0.72 * hv + 0.56 * tear + 0.42 * hiss
    mix = fft_peaking(mix, 95.0, 2.8, q=1.0)
    mix = fft_peaking(mix, 2600.0, 2.2, q=1.2)
    ir = make_cavern_ir(0.28, rng, t60_low=0.18, t60_mid=0.15, t60_high=0.11, predelay_ms=7.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.13, pre_hp=120.0, pre_lp=8500.0)
    return soft_master(mix, drive=2.2, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.042)


def synth_saber_crit() -> np.ndarray:
    """~0.42s: resonant crystalline-plasma double-slash impact."""
    rng = make_rng("saber_crit")
    dur = 0.42
    t = time_axis(dur)
    n = len(t)
    mix = np.zeros(n, dtype=np.float64)

    # Twin rapid cross-slash hits (0ms and 56ms)
    for hit_t, gain, f_hi in [(0.0, 0.85, 1950.0), (0.056, 1.0, 2480.0)]:
        lt = np.maximum(0.0, t - hit_t)
        on = (t >= hit_t).astype(np.float64)
        # Punch
        punch = np.sin(phase_from_freq(exp_sweep(lt, 230.0, 52.0, 0.16), n)) * np.exp(-lt / 0.055)
        # Slash noise burst
        burst = fft_bandpass(rng.standard_normal(n), lo=1500, hi=11000, slope_oct=0.45) * np.exp(-lt / 0.022)
        # Plasma zing
        zf = exp_sweep(lt, f_hi, f_hi * 0.42, 0.16)
        zing = np.sin(phase_from_freq(zf, n) + 0.9 * np.exp(-lt / 0.04) * np.sin(phase_from_freq(zf * 1.5, n))) * np.exp(-lt / 0.09)
        mix += gain * on * (0.78 * punch + 0.52 * burst + 0.36 * zing)

    # Resonant crystalline chord shimmer (D5-A5-E6 glassy partials blooming on second slash)
    ct = np.maximum(0.0, t - 0.052)
    con = (t >= 0.052).astype(np.float64)
    partials = [(1.0, 0.7, 0.24), (1.498, 0.55, 0.21), (2.245, 0.42, 0.19), (2.996, 0.28, 0.16), (4.03, 0.20, 0.13)]
    crystal = con * modal_bell(ct, 587.33, partials, strike_ms=1.5, pitch_bend=0.04, detune_cents=5.0)
    crystal = fft_bandpass(crystal, lo=450, hi=12000, slope_oct=0.4)

    # Electric plasma crackle tail
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 700), (0.06, 1400), (0.20, 320), (0.42, 40)]),
                            amp_env=adsr(t, 0.002, 0.18, 0.05, 0.08), spike_ms=1.7, lo=2400, hi=12000)

    mix += 0.55 * crystal + 0.45 * sparks
    mix = fft_shelf(mix, 4800.0, 2.2, mode="high")
    ir = make_cavern_ir(0.32, rng, t60_low=0.19, t60_mid=0.22, t60_high=0.18, predelay_ms=6.0, early_taps=7)
    mix = schroeder_reverb(mix, ir, wet=0.18, pre_hp=240.0, pre_lp=10500.0)
    return soft_master(mix, drive=1.8, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.055)


# =============================================================================
# 2. WARDEN DRAGON (11 sounds)
# =============================================================================


def synth_wd_roar_phase() -> np.ndarray:
    """~2.20s: cavernous sub-bass ancient dragon roar + eerie sculk harmonic overtones."""
    rng = make_rng("wd_roar_phase")
    dur = 2.20
    t = time_axis(dur)
    n = len(t)

    # Breath/roar macroscopic envelope: violent swell -> fierce sustained peak -> cavern fade
    env = lerp_curve(t, [
        (0.0, 0.0), (0.11, 0.72), (0.24, 1.0), (0.68, 0.94),
        (1.18, 0.78), (1.58, 0.42), (1.92, 0.14), (2.20, 0.0)
    ])

    # Layer 1: Ancient guttural vocal-fold pulse + FM chest growl
    f0 = lerp_curve(t, [
        (0.0, 56.0), (0.18, 92.0), (0.45, 114.0), (0.90, 96.0),
        (1.38, 72.0), (1.85, 52.0), (2.20, 44.0)
    ])
    # Rough organic vibrato & jitter
    jitter = 3.2 * np.sin(2.0 * np.pi * 6.5 * t) + 1.8 * fft_bandpass(rng.standard_normal(n), lo=4.0, hi=26.0, slope_oct=0.4)
    f_gl = np.maximum(30.0, f0 + jitter)
    ph = phase_from_freq(f_gl, n)
    ph2 = phase_from_freq(f_gl * 0.503, n)  # colossal sub-octave fold
    growl_am = 0.62 + 0.38 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 26), (0.5, 34), (1.5, 21), (2.2, 16)]), n))
    glottis = (0.58 * bandlimited_saw(ph, f_gl, 32, rolloff=0.22)
               + 0.45 * bandlimited_pulse(ph2, f_gl * 0.5, 24, duty=0.28))
    glottis = np.tanh(2.1 * glottis) * growl_am

    # Add turbulent breath rasp fed into the same formant tract
    rasp = colored_noise(n, rng, -2.0) * (0.55 + 0.45 * growl_am)
    vocal_src = glottis + 0.58 * rasp

    # Monster vocal-tract formants (deep chest + roaring jaw opening + metallic hiss)
    f1 = lerp_curve(t, [(0.0, 180), (0.25, 290), (0.8, 340), (1.5, 230), (2.2, 150)])
    f2 = lerp_curve(t, [(0.0, 420), (0.28, 760), (0.85, 860), (1.6, 540), (2.2, 360)])
    f3 = lerp_curve(t, [(0.0, 1080), (0.35, 1680), (1.1, 1480), (2.2, 890)])
    f4 = lerp_curve(t, [(0.0, 2100), (0.4, 2900), (1.3, 2400), (2.2, 1500)])
    roar = stft_formant_filter(vocal_src, [
        (f1, 0.75, 1.0),
        (f2, 0.65, 0.85),
        (f3, 0.58, 0.48),
        (f4, 0.55, 0.25),
    ], n_fft=1024, hop=256)

    # Layer 2: Sub-bass tectonic chest rumble
    sub = (0.68 * np.sin(phase_from_freq(f_gl * 0.5, n)) + 0.32 * np.sin(phase_from_freq(f_gl * 0.5 * 1.015, n)))
    sub_env = lerp_curve(t, [(0.0, 0.0), (0.14, 0.9), (0.9, 1.0), (1.7, 0.35), (2.2, 0.0)])

    # Layer 3: Eerie sculk harmonic overtones (ghostly glassy chorus drifting over the roar)
    sculk_env = lerp_curve(t, [(0.0, 0.0), (0.28, 0.3), (0.72, 1.0), (1.45, 0.72), (2.15, 0.0)])
    sculk_f = lerp_curve(t, [(0.0, 293.66), (0.6, 311.13), (1.4, 277.18), (2.2, 220.0)])
    sculk = np.zeros(n, dtype=np.float64)
    for ratio, amp in [(1.0, 0.55), (1.498, 0.38), (2.378, 0.26), (3.11, 0.18)]:
        sculk += amp * np.sin(phase_from_freq(sculk_f * ratio * (1.0 + 0.008 * np.sin(2.0 * np.pi * 4.3 * t)), n))
    sculk *= (0.7 + 0.3 * np.sin(2.0 * np.pi * 8.5 * t))

    mix = 1.05 * roar * env + 0.34 * sub * sub_env + 0.30 * sculk * sculk_env
    mix = fft_peaking(mix, 78.0, 1.5, q=0.9)
    mix = fft_peaking(mix, 760.0, 2.8, q=1.0)
    mix = fft_peaking(mix, 1850.0, 1.8, q=1.2)
    ir = make_cavern_ir(1.35, rng, t60_low=1.35, t60_mid=1.00, t60_high=0.52, predelay_ms=22.0, early_taps=11)
    mix = schroeder_reverb(mix, ir, wet=0.36, pre_hp=60.0, pre_lp=7200.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.025, fade_out_s=0.180)


def synth_wd_sonic_charge() -> np.ndarray:
    """~1.00s: rising resonant vacuum pull + crystalline sculk tension."""
    rng = make_rng("wd_sonic_charge")
    dur = 1.00
    t = time_axis(dur)
    n = len(t)

    # Exponential suction build peaking sharply at 0.93s then razor cut to vacuum silence
    u = np.clip(t / 0.94, 0.0, 1.0)
    swell = np.power(u, 2.15)
    cut = np.where(t <= 0.94, 1.0, np.cos(np.pi * 0.5 * np.clip((t - 0.94) / 0.055, 0.0, 1.0)) ** 2)
    env = swell * cut

    # Layer 1: Rising vacuum noise vortex
    n_src = colored_noise(n, rng, -2.2)
    v_fc = exp_sweep(t, 160.0, 3800.0, 0.94)
    vac = stft_filter(n_src, v_fc, bw_oct=0.85, n_fft=1024, hop=128, q_boost=0.85)
    vac = comb_flanger(vac, 3.2 - 2.6 * u, feedback=0.42, mix=0.55)

    # Layer 2: Rising resonant FM tension turbine
    f_res = exp_sweep(t, 68.0, 560.0, 0.94)
    pulse_lfo = 0.65 + 0.35 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 6.0), (0.6, 16.0), (0.94, 34.0), (1.0, 34.0)]), n))
    fm_idx = 0.3 + 2.1 * (u ** 1.6)
    fm_tone = np.sin(phase_from_freq(f_res, n) + fm_idx * np.sin(phase_from_freq(f_res * 1.498, n)))
    fm_tone += 0.4 * bandlimited_saw(phase_from_freq(f_res * 0.5, n), f_res * 0.5, 16, rolloff=0.4)
    fm_tone = fft_bandpass(fm_tone, lo=55.0, hi=5500.0, slope_oct=0.5) * pulse_lfo

    # Layer 3: Crystalline sculk harmonic shimmer tightening upward
    crys_f = exp_sweep(t, 587.33, 1760.0, 0.94)
    crys = (0.55 * np.sin(phase_from_freq(crys_f, n))
            + 0.38 * np.sin(phase_from_freq(crys_f * 1.335, n))
            + 0.25 * np.sin(phase_from_freq(crys_f * 2.012, n)))
    crys *= (0.55 + 0.45 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 10.0), (0.94, 28.0), (1.0, 28.0)]), n)))

    # Layer 4: Sub-bass pressure draw
    sub = np.sin(phase_from_freq(exp_sweep(t, 38.0, 96.0, 0.94), n))

    mix = (0.78 * vac + 0.72 * fm_tone + 0.32 * crys + 0.55 * sub) * env
    mix = fft_peaking(mix, 2400.0, 2.0, q=1.1)
    ir = make_cavern_ir(0.45, rng, t60_low=0.35, t60_mid=0.32, t60_high=0.25, predelay_ms=10.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.16, pre_hp=120.0, pre_lp=8500.0)
    return soft_master(mix, drive=2.0, target_peak_db=-1.0, fade_in_s=0.015, fade_out_s=0.018)


def synth_wd_sonic_blast() -> np.ndarray:
    """~1.40s: massive sub-bass concussive shockwave + sharp harmonic crack."""
    rng = make_rng("wd_sonic_blast")
    dur = 1.40
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Shattering supersonic whip-crack transient
    crack_noise = fft_bandpass(rng.standard_normal(n), lo=1200, hi=12000, slope_oct=0.4) * np.exp(-t / 0.022)
    crack_ring = np.sin(phase_from_freq(exp_sweep(t, 2800.0, 420.0, 0.12), n)) * np.exp(-t / 0.025)

    # Layer 2: Titanic sub-bass concussive boom drop
    boom_f = lerp_curve(t, [(0.0, 175.0), (0.06, 78.0), (0.28, 42.0), (0.95, 29.0), (1.40, 26.0)])
    boom = (0.72 * np.sin(phase_from_freq(boom_f, n))
            + 0.35 * np.sin(phase_from_freq(boom_f * 1.98, n))) * adsr(t, 0.002, 0.42, 0.06, 0.25)

    # Layer 3: Eerie Warden sonic-shriek harmonic shockwave
    shriek_f = exp_sweep(t, 1080.0, 215.0, 0.92)
    shriek_mod = (3.0 * np.exp(-t / 0.26)) * np.sin(phase_from_freq(shriek_f * 1.62, n))
    shriek = np.sin(phase_from_freq(shriek_f, n) + shriek_mod) * adsr(t, 0.004, 0.34, 0.04, 0.22)
    shriek = comb_flanger(shriek, 0.8 + 3.4 * (t / dur), feedback=0.45, mix=0.55)
    shriek = fft_bandpass(shriek, lo=160, hi=6800, slope_oct=0.5)

    # Layer 4: Roaring pressure-wave tail
    roar = stft_filter(colored_noise(n, rng, -2.8),
                       lerp_curve(t, [(0.0, 3200), (0.12, 1150), (0.55, 420), (1.40, 180)]),
                       bw_oct=1.25, n_fft=1024, hop=256) * adsr(t, 0.003, 0.45, 0.04, 0.25)

    mix = 0.88 * crack_noise + 0.42 * crack_ring + 1.05 * boom + 0.56 * shriek + 0.72 * roar
    mix = fft_peaking(mix, 65.0, 3.2, q=0.9)
    ir = make_cavern_ir(1.10, rng, t60_low=1.15, t60_mid=0.82, t60_high=0.42, predelay_ms=16.0, early_taps=10)
    mix = schroeder_reverb(mix, ir, wet=0.33, pre_hp=48.0, pre_lp=7800.0)
    return soft_master(mix, drive=2.6, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.090)


def synth_wd_breath_loop() -> np.ndarray:
    """~1.20s: roaring subterranean energy stream (seamless gentle edges)."""
    rng = make_rng("wd_breath_loop")
    dur = 1.20
    n = int(round(dur * SR))
    t = np.arange(n, dtype=np.float64) / SR
    tau = 2.0 * np.pi * t / dur  # strictly periodic angle [0, 2*pi)

    # Generate strictly periodic colored noise via random-phase FFT spectrum!
    def periodic_noise(slope_db: float, lo: float, hi: float) -> np.ndarray:
        freqs = np.fft.rfftfreq(n, 1.0 / SR)
        mag = np.zeros_like(freqs)
        nz = freqs > 0
        mag[nz] = np.power(np.maximum(freqs[nz], 20.0) / 1000.0, slope_db / 6.0)
        # Smooth bandpass envelope
        order = 4.0
        mag[nz] *= 1.0 / np.sqrt(1.0 + np.power(lo / freqs[nz], 2.0 * order))
        mag[nz] *= 1.0 / np.sqrt(1.0 + np.power(freqs[nz] / hi, 2.0 * order))
        phases = rng.uniform(0.0, 2.0 * np.pi, size=len(freqs))
        phases[0] = 0.0
        if n % 2 == 0:
            phases[-1] = 0.0
        sig = np.fft.irfft(mag * np.exp(1j * phases), n=n)
        return sig / (np.sqrt(np.mean(sig * sig)) + 1e-12)

    # Layer 1: Turbulent low-mid roaring stream with periodic eddies (3, 5, 7 cycles/loop)
    eddy_lfo = 0.72 + 0.16 * np.sin(3.0 * tau + 0.4) + 0.09 * np.sin(5.0 * tau + 1.8) + 0.05 * np.sin(7.0 * tau)
    low_roar = periodic_noise(-4.0, 85.0, 620.0) * eddy_lfo

    # Layer 2: Swirling mid/high plasma-flame hiss (circular STFT sweep!)
    swirl_fc = 1450.0 + 580.0 * np.sin(2.0 * tau) + 290.0 * np.sin(5.0 * tau + 1.1)
    hiss = stft_filter(periodic_noise(-1.8, 700.0, 8500.0), swirl_fc, bw_oct=1.25,
                       n_fft=1024, hop=256, q_boost=0.35, circular=True)
    hiss *= (0.78 + 0.22 * np.sin(4.0 * tau + 0.9))

    # Layer 3: Subterranean droning energy fundamental (exact integer cycles per 1.2s!)
    # 1.2s * 45 = 54.0 Hz, * 88 = 73.33 Hz (D2), * 176 = 146.67 Hz (D3), * 264 = 220 Hz (A3)
    sub = 0.65 * np.sin(66.0 * tau) + 0.35 * np.sin(88.0 * tau + 0.3 * np.sin(3.0 * tau))
    drone = (0.55 * np.sin(176.0 * tau + 0.5 * np.sin(4.0 * tau))
             + 0.32 * np.sin(264.0 * tau + 0.2 * np.sin(2.0 * tau))
             + 0.18 * np.sin(352.0 * tau)) * (0.75 + 0.25 * np.sin(6.0 * tau))

    # Layer 4: Sparse periodic-friendly micro crackles inside stream
    crack = sparse_crackle(n, rng, 110.0, spike_ms=1.6, lo=1800, hi=8500)
    # Circular crossfade just the ends of crackle so zero discontinuity at wrap
    crack = crack * (0.5 - 0.5 * np.cos(np.clip(t / 0.03, 0.0, 1.0) * np.pi)) * (0.5 - 0.5 * np.cos(np.clip((dur - t) / 0.03, 0.0, 1.0) * np.pi))

    mix = 0.85 * low_roar + 0.56 * hiss + 0.42 * sub + 0.26 * drone + 0.20 * crack
    mix = fft_peaking(mix, 130.0, 2.2, q=0.9)
    ir = make_cavern_ir(0.45, rng, t60_low=0.35, t60_mid=0.28, t60_high=0.16, predelay_ms=10.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.22, pre_hp=65.0, pre_lp=6800.0, circular=True)
    # Seamless gentle edges (5ms cosine taper so both looping and one-shot playback stay click-free)
    return soft_master(mix, drive=1.50, target_peak_db=-1.0, fade_in_s=0.005, fade_out_s=0.005)


def synth_wd_claw_swipe() -> np.ndarray:
    """~0.45s: heavy tearing air-rip + low punch."""
    rng = make_rng("wd_claw_swipe")
    dur = 0.45
    t = time_axis(dur)
    n = len(t)

    apex = 0.165
    bell = np.exp(-0.5 * ((t - apex) / 0.072) ** 2)
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.5), np.exp(-(t - apex) / 0.105))

    # Layer 1: Colossal sweeping air-rip
    air_fc = lerp_curve(t, [(0.0, 110), (0.12, 680), (0.18, 1250), (0.31, 410), (0.45, 145)])
    air = stft_filter(colored_noise(n, rng, -3.2), air_fc, bw_oct=0.95, n_fft=512, hop=128, q_boost=0.55)
    # Tearing serrated modulation simulating colossal talons splitting air
    rasp = 0.65 + 0.35 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 42), (0.17, 78), (0.45, 34)]), n))
    rip = fft_bandpass(rng.standard_normal(n), lo=1600, hi=7500, slope_oct=0.5) * rasp * (bell ** 1.25)

    # Layer 2: Visceral heavy low punch at strike apex
    pt = np.maximum(0.0, t - 0.11)
    pon = (t >= 0.11).astype(np.float64)
    punch = pon * np.sin(phase_from_freq(exp_sweep(pt, 160.0, 42.0, 0.18), n)) * np.exp(-pt / 0.068)

    # Layer 3: Low ominous chest whoosh body
    body_f = 58.0 + 44.0 * bell
    body = bandlimited_saw(phase_from_freq(body_f, n), body_f, 12, rolloff=0.55)
    body = fft_bandpass(body, lo=45, hi=520, slope_oct=0.6)

    mix = (0.95 * air + 0.42 * rip + 0.55 * body) * env + 0.85 * punch
    mix = fft_peaking(mix, 95.0, 2.8, q=1.0)
    ir = make_cavern_ir(0.45, rng, t60_low=0.38, t60_mid=0.28, t60_high=0.16, predelay_ms=10.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.20, pre_hp=65.0, pre_lp=6500.0)
    return soft_master(mix, drive=2.5, target_peak_db=-1.0, fade_in_s=0.008, fade_out_s=0.045)


def synth_wd_heavy_slam() -> np.ndarray:
    """~0.85s: seismic stone-shattering bass thud + crumbling rock tail."""
    rng = make_rng("wd_heavy_slam")
    dur = 0.85
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Seismic floor-crater sub-bass drop
    sub_f = lerp_curve(t, [(0.0, 148.0), (0.045, 62.0), (0.22, 34.0), (0.85, 25.0)])
    sub = (0.78 * np.sin(phase_from_freq(sub_f, n))
           + 0.30 * np.sin(phase_from_freq(sub_f * 2.02, n))) * adsr(t, 0.002, 0.25, 0.04, 0.14)

    # Layer 2: Hard granite crack impact transient
    snap = fft_bandpass(rng.standard_normal(n), lo=420, hi=6800, slope_oct=0.45) * np.exp(-t / 0.026)
    low_crunch = fft_bandpass(colored_noise(n, rng, -3.8), lo=60, hi=480, slope_oct=0.5) * np.exp(-t / 0.11)

    # Layer 3: Crumbling rock debris cascade tail
    debris = stone_debris_tail(n, rng, start_s=0.035, dur_s=0.72, count=42, lo_fc=240, hi_fc=2900)

    # Layer 4: Subtle subterranean ground rumble
    rumble = fft_bandpass(colored_noise(n, rng, -5.0), lo=32, hi=190, slope_oct=0.55) * adsr(t, 0.01, 0.32, 0.03, 0.18)

    mix = 1.05 * sub + 0.72 * snap + 0.65 * low_crunch + 0.48 * debris + 0.45 * rumble
    mix = fft_peaking(mix, 58.0, 3.0, q=0.9)
    ir = make_cavern_ir(0.75, rng, t60_low=0.72, t60_mid=0.50, t60_high=0.28, predelay_ms=13.0, early_taps=8)
    mix = schroeder_reverb(mix, ir, wet=0.28, pre_hp=45.0, pre_lp=5800.0)
    return soft_master(mix, drive=2.1, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.085)


def synth_wd_world_break_charge() -> np.ndarray:
    """~2.00s: ominous deep-bass gravity warp + escalating harmonic dread."""
    rng = make_rng("wd_world_break_charge")
    dur = 2.00
    t = time_axis(dur)
    n = len(t)

    u = np.clip(t / 1.94, 0.0, 1.0)
    cut = np.where(t <= 1.94, 1.0, np.cos(np.pi * 0.5 * np.clip((t - 1.94) / 0.055, 0.0, 1.0)) ** 2)
    env = np.power(u, 1.45) * cut

    # Layer 1: Tectonic gravity-warp sub-bass bend (sinks first, then surges violently!)
    warp_f = lerp_curve(t, [(0.0, 52.0), (0.55, 33.0), (1.15, 41.0), (1.94, 84.0), (2.00, 88.0)])
    pulse_rate = lerp_curve(t, [(0.0, 3.5), (1.0, 7.5), (1.94, 22.0), (2.0, 22.0)])
    pulse = 0.62 + 0.38 * np.sin(phase_from_freq(pulse_rate, n))
    sub = (0.72 * np.sin(phase_from_freq(warp_f, n))
           + 0.38 * bandlimited_saw(phase_from_freq(warp_f, n), warp_f, 12, rolloff=0.6)) * pulse

    # Layer 2: Escalating harmonic dread chord (rising ominous tritone/minor-2nd tension)
    chord_env = np.power(u, 1.75) * cut
    rise = np.power(2.0, 0.85 * u)  # glides up nearly a major sixth
    dread = np.zeros(n, dtype=np.float64)
    for base_f, amp in [(73.42, 0.55), (103.83, 0.45), (155.56, 0.36), (220.0, 0.25), (293.66, 0.20)]:  # D-Ab-Eb-A-D
        fc = base_f * rise
        ph = phase_from_freq(fc, n)
        dread += amp * bandlimited_saw(ph, fc, 14, rolloff=0.55)
    dread = stft_filter(dread, exp_sweep(t, 140.0, 1850.0, 1.94), bw_oct=1.35, n_fft=1024, hop=256, q_boost=0.5)

    # Layer 3: Inward-sucking dark vortex wind + levitating stone shimmer
    vortex = stft_filter(colored_noise(n, rng, -2.5), exp_sweep(t, 110.0, 2900.0, 1.94),
                         bw_oct=0.95, n_fft=1024, hop=256, q_boost=0.65)
    vortex = comb_flanger(vortex, 4.2 - 3.6 * u, feedback=0.45, mix=0.5)

    # Layer 4: Sparse ascending sculk fracture ticks
    ticks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 4), (1.0, 28), (1.94, 140), (2.0, 10)]),
                           amp_env=chord_env, spike_ms=3.0, lo=900, hi=7500)

    mix = 0.72 * sub * env + 0.78 * dread * chord_env + 0.62 * vortex * env + 0.35 * ticks
    mix = fft_peaking(mix, 58.0, 2.0, q=0.9)
    ir = make_cavern_ir(1.05, rng, t60_low=1.0, t60_mid=0.78, t60_high=0.38, predelay_ms=16.0, early_taps=9)
    mix = schroeder_reverb(mix, ir, wet=0.28, pre_hp=42.0, pre_lp=7200.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.050, fade_out_s=0.025)


def synth_wd_world_break_impact() -> np.ndarray:
    """~2.20s: cataclysmic tectonic detonation + echoing sculk shockwave."""
    rng = make_rng("wd_world_break_impact")
    dur = 2.20
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Double-layered tectonic detonation (0ms shock crack + 24ms earth-core blast)
    crack = fft_bandpass(rng.standard_normal(n), lo=650, hi=12000, slope_oct=0.4) * np.exp(-t / 0.032)
    t2 = np.maximum(0.0, t - 0.024)
    on2 = (t >= 0.024).astype(np.float64)
    sub_f = lerp_curve(t2, [(0.0, 165.0), (0.08, 62.0), (0.38, 32.0), (1.40, 23.0), (2.20, 21.0)])
    det = on2 * (0.85 * np.sin(phase_from_freq(sub_f, n)) + 0.28 * np.sin(phase_from_freq(sub_f * 2.0, n)))
    det *= adsr(t2, 0.003, 0.65, 0.05, 0.38)
    # Slow seismic shudder tremor modulating low tail
    tremor = 0.78 + 0.22 * np.sin(2.0 * np.pi * 11.5 * t)
    det *= tremor

    # Layer 2: Shattering granite & falling cavern avalanche
    avalanche = stone_debris_tail(n, rng, start_s=0.04, dur_s=1.65, count=78, lo_fc=180, hi_fc=3200)
    blast_wind = stft_filter(colored_noise(n, rng, -3.2),
                             lerp_curve(t, [(0.0, 3800), (0.18, 920), (0.85, 290), (2.20, 120)]),
                             bw_oct=1.35, n_fft=1024, hop=256) * adsr(t, 0.004, 0.62, 0.06, 0.42)

    # Layer 3: Haunting echoing sculk-bell shockwave ring
    sculk_ring = modal_bell(np.maximum(0.0, t - 0.03), 146.83, [
        (1.0, 0.65, 1.35), (1.498, 0.42, 1.15), (2.11, 0.32, 0.95),
        (2.828, 0.22, 0.78), (3.95, 0.14, 0.62)
    ], strike_ms=4.0, pitch_bend=-0.06, detune_cents=7.0)
    sculk_ring *= (t >= 0.03).astype(np.float64)

    mix = 0.92 * crack + 1.15 * det + 0.78 * blast_wind + 0.56 * avalanche + 0.36 * sculk_ring
    mix = fft_peaking(mix, 48.0, 3.5, q=0.85)
    mix = fft_peaking(mix, 1800.0, 1.6, q=1.1)
    ir = make_cavern_ir(1.80, rng, t60_low=1.85, t60_mid=1.35, t60_high=0.62, predelay_ms=20.0, early_taps=12)
    mix = schroeder_reverb(mix, ir, wet=0.40, pre_hp=42.0, pre_lp=7500.0)
    return soft_master(mix, drive=2.3, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.220)


def synth_wd_step_heavy() -> np.ndarray:
    """~0.40s: massive grounded stone footfall."""
    rng = make_rng("wd_step_heavy")
    dur = 0.40
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Massive stone thud
    thud_f = exp_sweep(t, 118.0, 33.0, 0.19)
    thud = (0.82 * np.sin(phase_from_freq(thud_f, n)) + 0.25 * np.sin(phase_from_freq(thud_f * 1.9, n))) * np.exp(-t / 0.068)

    # Layer 2: Heel granite scrape / gravel crunch
    scrape = fft_bandpass(colored_noise(n, rng, -2.8), lo=180, hi=2800, slope_oct=0.5) * adsr(t, 0.004, 0.065, 0.02, 0.05)
    gravel = stone_debris_tail(n, rng, start_s=0.01, dur_s=0.18, count=14, lo_fc=360, hi_fc=2600)

    mix = 1.0 * thud + 0.50 * scrape + 0.34 * gravel
    mix = fft_peaking(mix, 68.0, 3.0, q=1.0)
    ir = make_cavern_ir(0.32, rng, t60_low=0.28, t60_mid=0.20, t60_high=0.12, predelay_ms=10.0, early_taps=6)
    mix = schroeder_reverb(mix, ir, wet=0.18, pre_hp=55.0, pre_lp=4500.0)
    return soft_master(mix, drive=2.4, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.035)


def synth_wd_hurt_roar() -> np.ndarray:
    """~0.70s: guttural metallic-sculk snarl."""
    rng = make_rng("wd_hurt_roar")
    dur = 0.70
    t = time_axis(dur)
    n = len(t)

    env = lerp_curve(t, [(0.0, 0.0), (0.028, 1.0), (0.19, 0.85), (0.42, 0.48), (0.70, 0.0)])

    # Layer 1: Sharp wincing guttural FM bark
    f0 = lerp_curve(t, [(0.0, 195.0), (0.07, 232.0), (0.28, 138.0), (0.55, 82.0), (0.70, 62.0)])
    fry = 0.55 + 0.45 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 52), (0.3, 40), (0.7, 24)]), n))
    fm_mod = (1.8 * np.exp(-t / 0.25)) * np.sin(phase_from_freq(f0 * 2.17, n))
    raw = bandlimited_saw(phase_from_freq(f0, n) + fm_mod, f0, 24, rolloff=0.2) * fry
    raw += 0.52 * colored_noise(n, rng, -1.8) * fry

    snarl = stft_formant_filter(raw, [
        (lerp_curve(t, [(0.0, 320), (0.16, 480), (0.70, 220)]), 0.65, 0.9),
        (lerp_curve(t, [(0.0, 980), (0.14, 1350), (0.70, 560)]), 0.58, 0.85),
        (lerp_curve(t, [(0.0, 2100), (0.2, 2650), (0.70, 1250)]), 0.55, 0.48),
    ], n_fft=512, hop=128)

    # Layer 2: Metallic-sculk ring-mod shriek overlay
    sculk_m = np.sin(phase_from_freq(exp_sweep(t, 760.0, 290.0, 0.58), n)) * np.sin(phase_from_freq(exp_sweep(t, 415.0, 158.0, 0.58), n))
    sculk_m = fft_bandpass(sculk_m, lo=320, hi=4600, slope_oct=0.5) * np.exp(-t / 0.24)

    # Layer 3: Sharp damage hit impact
    hit = np.sin(phase_from_freq(exp_sweep(t, 165.0, 54.0, 0.12), n)) * np.exp(-t / 0.045)

    mix = 0.92 * snarl * env + 0.38 * sculk_m + 0.52 * hit
    mix = fft_peaking(mix, 1150.0, 2.2, q=1.1)
    ir = make_cavern_ir(0.60, rng, t60_low=0.55, t60_mid=0.40, t60_high=0.22, predelay_ms=14.0, early_taps=8)
    mix = schroeder_reverb(mix, ir, wet=0.26, pre_hp=80.0, pre_lp=6800.0)
    return soft_master(mix, drive=2.6, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.055)


def synth_wd_death_collapse() -> np.ndarray:
    """~2.60s: descending power-down harmonic wail + crystalline shatter + deep echo."""
    rng = make_rng("wd_death_collapse")
    dur = 2.60
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Long agonizing descending harmonic power-down wail
    wail_env = lerp_curve(t, [(0.0, 0.0), (0.08, 0.95), (0.72, 0.85), (1.35, 0.45), (2.05, 0.10), (2.60, 0.0)])
    wf = exp_sweep(t, 440.0, 44.0, 2.25)
    vib_rate = lerp_curve(t, [(0.0, 7.5), (1.2, 4.0), (2.6, 1.8)])
    wf_v = wf * (1.0 + 0.025 * np.sin(phase_from_freq(vib_rate, n)))
    wail = np.zeros(n, dtype=np.float64)
    for ratio, amp in [(0.5, 0.65), (1.0, 0.58), (1.498, 0.34), (2.012, 0.25), (2.828, 0.16)]:
        ph = phase_from_freq(wf_v * ratio, n)
        wail += amp * (0.65 * np.sin(ph) + 0.35 * bandlimited_saw(ph, wf_v * ratio, 12, rolloff=0.6))
    wail = stft_filter(wail, exp_sweep(t, 2200.0, 140.0, 2.3), bw_oct=1.3, n_fft=1024, hop=256, q_boost=0.5)

    # Layer 2: Colossal body collapse ground slam at 0.92s
    ct = np.maximum(0.0, t - 0.92)
    con = (t >= 0.92).astype(np.float64)
    slam_f = exp_sweep(ct, 138.0, 28.0, 0.65)
    slam = con * (0.9 * np.sin(phase_from_freq(slam_f, n)) * np.exp(-ct / 0.24)
                  + 0.45 * fft_bandpass(colored_noise(n, rng, -3.5), lo=55, hi=550, slope_oct=0.5) * np.exp(-ct / 0.19))
    debris = stone_debris_tail(n, rng, start_s=0.95, dur_s=1.25, count=48, lo_fc=220, hi_fc=2500)

    # Layer 3: Sparkling sculk crystalline shatter cascade (0.72..2.15s)
    shatter = np.zeros(n, dtype=np.float64)
    for _ in range(58):
        u = rng.random() ** 1.25
        ts = 0.72 + u * 1.40
        slen = rng.uniform(0.08, 0.38)
        st = time_axis(slen)
        sf = rng.uniform(1150.0, 6200.0)
        shard = (0.65 * np.sin(2.0 * np.pi * sf * st)
                 + 0.35 * np.sin(2.0 * np.pi * sf * rng.uniform(1.42, 2.31) * st))
        shard *= np.exp(-st / rng.uniform(0.025, 0.13)) * (1.0 - np.exp(-st / 0.0012))
        add_at(shatter, shard, ts, gain=(1.0 - 0.55 * u) * rng.uniform(0.10, 0.32))
    shatter = fft_bandpass(shatter, lo=900, hi=11500, slope_oct=0.45)

    # Layer 4: Initial death roar crack (0..0.35s)
    init_roar = fft_bandpass(colored_noise(n, rng, -2.5), lo=220, hi=2800, slope_oct=0.5) * np.exp(-t / 0.22)

    mix = 0.85 * wail * wail_env + 0.42 * init_roar + 0.92 * slam + 0.38 * debris + 0.46 * shatter
    mix = fft_peaking(mix, 62.0, 2.6, q=0.9)
    ir = make_cavern_ir(1.90, rng, t60_low=1.95, t60_mid=1.45, t60_high=0.72, predelay_ms=22.0, early_taps=12)
    mix = schroeder_reverb(mix, ir, wet=0.42, pre_hp=45.0, pre_lp=9000.0)
    return soft_master(mix, drive=2.1, target_peak_db=-1.0, fade_in_s=0.008, fade_out_s=0.220)


# =============================================================================
# 3. WARDEN DEPTHS (4 sounds)
# =============================================================================


def synth_depths_awaken() -> np.ndarray:
    """~2.40s: ancient subterranean war-drum + echoing sculk chime."""
    rng = make_rng("depths_awaken")
    dur = 2.40
    t = time_axis(dur)
    n = len(t)

    mix = np.zeros(n, dtype=np.float64)

    # Layer 1: Ceremonial ancient war-drum (deep grace hit at 0.0s + colossal strike at 0.16s)
    for dt, gain, base_f in [(0.0, 0.48, 72.0), (0.16, 1.05, 58.0)]:
        lt = np.maximum(0.0, t - dt)
        on = (t >= dt).astype(np.float64)
        # Membrane pitch drop + shell harmonic body
        mf = base_f * (1.0 + 1.35 * np.exp(-lt / 0.032))
        skin = (0.78 * np.sin(phase_from_freq(mf, n))
                + 0.32 * np.sin(phase_from_freq(mf * 1.59, n)) * np.exp(-lt / 0.14)
                + 0.18 * np.sin(phase_from_freq(mf * 2.14, n)) * np.exp(-lt / 0.09))
        skin *= np.exp(-lt / 0.48) * (1.0 - np.exp(-lt / 0.003))
        mallet = fft_bandpass(rng.standard_normal(n), lo=180, hi=2200, slope_oct=0.5) * np.exp(-lt / 0.018)
        mix += gain * on * (skin + 0.38 * mallet)

    # Layer 2: Echoing ancient sculk chime chord (D minor-9th hollow stone/glass bell: D4, A4, F5, E6)
    chime_notes = [(0.19, 293.66, 0.55), (0.34, 440.00, 0.46), (0.50, 698.46, 0.34), (0.64, 1318.51, 0.20)]
    bell_partials = [(1.0, 1.0, 1.02), (2.0, 0.28, 0.72), (2.756, 0.36, 0.62), (4.07, 0.18, 0.42), (5.43, 0.10, 0.28)]
    for onset, freq, gain in chime_notes:
        ct = np.maximum(0.0, t - onset)
        con = (t >= onset).astype(np.float64)
        mix += gain * con * modal_bell(ct, freq, bell_partials, strike_ms=3.5, detune_cents=4.5)

    # Layer 3: Deep ambient awakening breath under the chimes
    drone_env = lerp_curve(t, [(0.0, 0.0), (0.25, 0.6), (1.1, 0.45), (2.4, 0.0)])
    drone = fft_bandpass(colored_noise(n, rng, -4.5), lo=45, hi=320, slope_oct=0.6) * drone_env
    mix += 0.22 * drone

    mix = fft_peaking(mix, 65.0, 2.8, q=0.9)
    ir = make_cavern_ir(1.65, rng, t60_low=1.65, t60_mid=1.28, t60_high=0.72, predelay_ms=26.0, early_taps=12)
    mix = schroeder_reverb(mix, ir, wet=0.42, pre_hp=48.0, pre_lp=8500.0)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.280)


def synth_depths_seal_shatter() -> np.ndarray:
    """~1.30s: resonant stone seal cracking + releasing crystalline chord."""
    rng = make_rng("depths_seal_shatter")
    dur = 1.30
    t = time_axis(dur)
    n = len(t)

    mix = np.zeros(n, dtype=np.float64)

    # Layer 1: Tense escalating slate/stone cracks (0..0.19s)
    for ct_s, gain, lo, hi in [(0.005, 0.45, 700, 4800), (0.072, 0.58, 600, 5600), (0.135, 0.72, 500, 6500)]:
        ct = np.maximum(0.0, t - ct_s)
        on = (t >= ct_s).astype(np.float64)
        snap = fft_bandpass(rng.standard_normal(n), lo=lo, hi=hi, slope_oct=0.4) * np.exp(-ct / 0.015)
        mix += gain * on * snap

    # Layer 2: Main unsealing burst at 0.19s + stone chunks tumbling
    ut = np.maximum(0.0, t - 0.19)
    uon = (t >= 0.19).astype(np.float64)
    pop_f = exp_sweep(ut, 185.0, 44.0, 0.25)
    pop = uon * np.sin(phase_from_freq(pop_f, n)) * np.exp(-ut / 0.11)
    burst = uon * fft_bandpass(rng.standard_normal(n), lo=450, hi=8500, slope_oct=0.45) * np.exp(-ut / 0.04)
    debris = stone_debris_tail(n, rng, start_s=0.20, dur_s=0.62, count=36, lo_fc=320, hi_fc=3400)

    # Layer 3: Radiant releasing crystalline chord (D4-A4-D5-F#5-E6 bright release shimmer!)
    chord_env = np.where(t >= 0.19, 1.0 - np.exp(-ut / 0.028), 0.0)
    crystal_partials = [(1.0, 1.0, 0.85), (2.0, 0.35, 0.62), (3.01, 0.22, 0.48), (4.22, 0.14, 0.34)]
    for freq, gain in [(293.66, 0.36), (440.00, 0.30), (587.33, 0.32), (739.99, 0.24), (1318.51, 0.14)]:
        mix += gain * chord_env * modal_bell(ut, freq, crystal_partials, strike_ms=6.0, detune_cents=5.0)

    mix += 0.90 * pop + 0.62 * burst + 0.42 * debris
    ir = make_cavern_ir(1.05, rng, t60_low=0.95, t60_mid=0.88, t60_high=0.60, predelay_ms=16.0, early_taps=9)
    mix = schroeder_reverb(mix, ir, wet=0.34, pre_hp=90.0, pre_lp=10000.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.110)


def synth_depths_room_clear() -> np.ndarray:
    """~1.00s: crisp ancient stone-bell chord signaling victory & chest reveal."""
    rng = make_rng("depths_room_clear")
    dur = 1.00
    t = time_axis(dur)
    n = len(t)

    mix = np.zeros(n, dtype=np.float64)

    # Carved basalt/jade lithophone stone-bell open-fifth rising chord (D4 -> A4 -> D5 -> F#5)
    partials = [
        (1.0, 1.00, 0.38),
        (2.002, 0.32, 0.25),
        (2.76, 0.24, 0.20),
        (3.98, 0.12, 0.14),
        (5.40, 0.06, 0.10),
    ]
    notes = [
        (0.000, 293.66, 0.58),
        (0.055, 440.00, 0.52),
        (0.115, 587.33, 0.48),
        (0.175, 739.99, 0.34),
        (0.175, 1174.66, 0.20),
    ]
    for onset, freq, gain in notes:
        nt = np.maximum(0.0, t - onset)
        on = (t >= onset).astype(np.float64)
        tone = modal_bell(nt, freq, partials, strike_ms=1.8, pitch_bend=0.006, detune_cents=2.8)
        # Subtle wooden/jade mallet attack tap
        tap = fft_bandpass(rng.standard_normal(n), lo=max(400.0, freq * 1.8), hi=min(9500.0, freq * 5.0), slope_oct=0.45) * np.exp(-nt / 0.006)
        mix += gain * on * (tone + 0.14 * tap)

    mix = fft_shelf(mix, 4200.0, 1.8, mode="high")
    ir = make_cavern_ir(0.65, rng, t60_low=0.50, t60_mid=0.46, t60_high=0.34, predelay_ms=12.0, early_taps=8)
    mix = schroeder_reverb(mix, ir, wet=0.28, pre_hp=160.0, pre_lp=10000.0)
    return soft_master(mix, drive=1.2, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.240)


def synth_depths_arena_enter() -> np.ndarray:
    """~2.00s: vast cathedral sub-drone swelling into tense silence."""
    rng = make_rng("depths_arena_enter")
    dur = 2.00
    t = time_axis(dur)
    n = len(t)

    # Smooth monumental swell peaking at ~1.10s, pulling back into breathless silence by 2.00s
    env = lerp_curve(t, [
        (0.00, 0.00), (0.28, 0.34), (0.72, 0.78), (1.08, 1.00),
        (1.36, 0.62), (1.68, 0.16), (1.92, 0.02), (2.00, 0.00)
    ])
    # Smooth envelope rounding
    env = fft_bandpass(np.concatenate([np.zeros(256), env, np.zeros(256)]), lo=None, hi=6.0, slope_oct=0.5)[256:-256]
    env = np.clip(env / (np.max(env) + 1e-12), 0.0, 1.0)

    # Layer 1: Dark subterranean cathedral pipe-organ/sub drone (D1 + A1 + D2 + minor 3rd F2)
    drone = np.zeros(n, dtype=np.float64)
    voices = [
        (36.71, 0.85, 0.0),
        (55.00, 0.72, 0.4),
        (73.42, 0.56, 0.8),
        (73.78, 0.30, 1.2),  # slow cathedral detune beat
        (87.31, 0.24, 1.7),  # ominous minor third F2
        (110.00, 0.16, 2.2),
    ]
    for f, amp, ph0 in voices:
        vib = f * (1.0 + 0.0025 * np.sin(2.0 * np.pi * 0.8 * t + ph0))
        drone += amp * (0.80 * np.sin(phase_from_freq(vib, n) + ph0)
                        + 0.20 * bandlimited_saw(phase_from_freq(vib, n) + ph0, vib, 8, rolloff=0.9))
    drone = stft_filter(drone, lerp_curve(t, [(0.0, 80), (0.95, 250), (1.25, 195), (2.0, 72)]),
                        bw_oct=1.7, n_fft=1024, hop=256)

    # Layer 2: Distant cathedral draft / vaulted stone air
    air = stft_filter(colored_noise(n, rng, -3.8), lerp_curve(t, [(0.0, 120), (1.05, 420), (2.0, 110)]),
                      bw_oct=1.1, n_fft=1024, hop=256, q_boost=0.35)

    # Layer 3: Ghostly subtle metallic-stone shimmer blooming near the peak
    shimmer_env = np.exp(-0.5 * ((t - 1.05) / 0.30) ** 2)
    shimmer = (0.55 * np.sin(phase_from_freq(np.full(n, 293.66), n))
               + 0.45 * np.sin(phase_from_freq(np.full(n, 311.13), n))) * shimmer_env  # tense D4/Eb4 whisper

    mix = 1.05 * drone * env + 0.28 * air * env + 0.07 * shimmer
    mix = fft_peaking(mix, 52.0, 4.0, q=0.9)
    ir = make_cavern_ir(1.50, rng, t60_low=1.60, t60_mid=1.20, t60_high=0.55, predelay_ms=28.0, early_taps=12)
    mix = schroeder_reverb(mix, ir, wet=0.38, pre_hp=36.0, pre_lp=3800.0)
    # Enforce breathless tense silence right at the end
    return soft_master(mix, drive=1.4, target_peak_db=-1.0, fade_in_s=0.080, fade_out_s=0.280)


import argparse

# =============================================================================
# 4. ELEMENTAL OVERHAUL SFX HELPERS (Pure NumPy)
# =============================================================================


def _smooth_onset(lt: np.ndarray, attack_s: float = 0.003) -> np.ndarray:
    return 1.0 - np.exp(-np.maximum(0.0, lt) / max(attack_s, 1e-4))


def _pitched_thump(t: np.ndarray, f0: float, f1: float, sweep_s: float, decay_s: float,
                   attack_s: float = 0.0025, second_harm: float = 0.22) -> np.ndarray:
    f = exp_sweep(t, max(f0, 20.0), max(f1, 18.0), sweep_s)
    ph = phase_from_freq(f, len(t))
    env = np.exp(-t / max(decay_s, 0.006)) * _smooth_onset(t, attack_s)
    return (np.sin(ph) + second_harm * np.sin(2.0 * ph) * np.exp(-t / max(decay_s * 0.55, 0.004))) * env


def _ice_shards(n: int, rng: np.random.Generator, start_s: float, dur_s: float,
                count: int, f_lo: float = 1600.0, f_hi: float = 8200.0,
                decay_range: Tuple[float, float] = (0.014, 0.085),
                bias: float = 1.6) -> np.ndarray:
    """Delicate glassy crystal shards without piercing sine whistles."""
    out = np.zeros(n, dtype=np.float64)
    for _ in range(count):
        u = rng.random() ** bias
        ts = start_s + u * dur_s
        slen = rng.uniform(0.04, 0.20)
        st = time_axis(slen)
        sf = rng.uniform(f_lo, f_hi) * (1.0 - 0.18 * u)
        dec = rng.uniform(*decay_range)
        r2 = rng.uniform(1.48, 2.38)
        shard = 0.62 * np.sin(2.0 * np.pi * sf * st)
        if sf * r2 < SR * 0.42:
            shard += 0.30 * np.sin(2.0 * np.pi * sf * r2 * st)
        # Tiny glassy click
        click = fft_bandpass(rng.standard_normal(len(st)), lo=min(sf * 0.8, 12000.0),
                             hi=min(sf * 1.9, 14500.0), slope_oct=0.45) * np.exp(-st / 0.0022)
        env = np.exp(-st / dec) * _smooth_onset(st, 0.0009)
        add_at(out, shard * env + 0.18 * click, ts, gain=(1.0 - 0.52 * u) * rng.uniform(0.18, 0.55))
    return fft_bandpass(out, lo=1100.0, hi=13500.0, slope_oct=0.5)


def _harp_pluck(lt: np.ndarray, freq: float, decay_s: float = 0.22, brightness: float = 0.65) -> np.ndarray:
    """Warm organic botanical harp/kalimba pluck (alias-free harmonic stack)."""
    out = np.zeros_like(lt)
    env0 = _smooth_onset(lt, 0.0018)
    for k, amp, d_mul in [(1, 1.0, 1.0), (2, 0.42 * brightness, 0.58),
                          (3, 0.18 * brightness, 0.36), (4, 0.07 * brightness, 0.22)]:
        kf = freq * k
        if kf >= SR * 0.42:
            continue
        out += amp * np.sin(2.0 * np.pi * kf * lt) * np.exp(-lt / max(decay_s * d_mul, 0.01))
    return out * env0


def _hydro_resonator(n: int, rng: np.random.Generator, fc_curve: np.ndarray,
                     bw_oct: float = 0.45, q_boost: float = 1.1,
                     slope_db: float = -2.2) -> np.ndarray:
    """Pressurized magical hydro resonance (silky liquid swirl, zero bucket plops)."""
    src = colored_noise(n, rng, slope_db)
    band = stft_filter(src, fc_curve, bw_oct=bw_oct, n_fft=1024, hop=128, q_boost=q_boost)
    # Gentle second harmonic swirling eddy band an octave above
    eddy = stft_filter(colored_noise(n, rng, -1.6), np.minimum(fc_curve * 2.15, 9200.0),
                       bw_oct=0.72, n_fft=1024, hop=128, q_boost=0.45)
    return 0.78 * band + 0.38 * eddy


def _celestial_choir(t: np.ndarray, rng: np.random.Generator, notes: List[Tuple[float, float]],
                     f1_hz: float = 520.0, f2_hz: float = 1120.0, detune_cents: float = 5.5) -> np.ndarray:
    """Warm celestial vowel-formant chord swell."""
    n = len(t)
    det = 2.0 ** (detune_cents / 1200.0)
    raw = np.zeros(n, dtype=np.float64)
    for freq, amp in notes:
        vib = 1.0 + 0.0028 * np.sin(2.0 * np.pi * 4.8 * t + freq * 0.03)
        fc = freq * vib
        ph1 = phase_from_freq(fc, n)
        ph2 = phase_from_freq(fc * det, n)
        raw += amp * (0.55 * bandlimited_saw(ph1, fc, 14, rolloff=0.55)
                      + 0.45 * bandlimited_saw(ph2, fc * det, 14, rolloff=0.55))
    # Subtle airy breath fused through choir formants
    raw += 0.14 * colored_noise(n, rng, -2.6)
    f1 = np.full(n, f1_hz)
    f2 = np.full(n, f2_hz)
    f3 = np.full(n, min(2850.0, f2_hz * 2.25))
    pad = stft_formant_filter(raw, [(f1, 0.72, 0.85), (f2, 0.65, 0.70), (f3, 0.60, 0.25)],
                              n_fft=1024, hop=256)
    return fft_bandpass(pad, lo=160.0, hi=7800.0, slope_oct=0.5)


def _void_dip(t: np.ndarray, center_s: float, width_s: float, depth: float = 0.82) -> np.ndarray:
    """Smooth vacuum suction tuck before an abyssal implosion."""
    return 1.0 - depth * np.exp(-0.5 * ((t - center_s) / max(width_s, 1e-4)) ** 2)


def _room_tail(x: np.ndarray, rng: np.random.Generator, wet: float = 0.18,
               dur_s: float = 0.34, t60_low: float = 0.28, t60_mid: float = 0.24,
               t60_high: float = 0.18, predelay_ms: float = 7.0,
               pre_hp: float = 120.0, pre_lp: float = 9000.0) -> np.ndarray:
    ir = make_cavern_ir(dur_s, rng, t60_low=t60_low, t60_mid=t60_mid, t60_high=t60_high,
                        predelay_ms=predelay_ms, early_taps=6)
    return schroeder_reverb(x, ir, wet=wet, pre_hp=pre_hp, pre_lp=pre_lp)


# =============================================================================
# 4A. SABER EXPANSION (+2)
# =============================================================================


def synth_saber_cleave_z() -> np.ndarray:
    """~0.42s: crisp sweeping emerald energy crescent slash."""
    rng = make_rng("saber_cleave_z")
    dur = 0.42
    t = time_axis(dur)
    n = len(t)

    apex = 0.165
    bell = np.exp(-0.5 * ((t - apex) / 0.074) ** 2)
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.25), np.exp(-(t - apex) / 0.105))

    # Layer 1: Wide sweeping emerald plasma carrier with sleek Doppler arc
    f_dop = lerp_curve(t, [(0.0, 118.0), (0.11, 188.0), (0.17, 224.0), (0.31, 138.0), (0.42, 102.0)])
    ph1 = phase_from_freq(f_dop, n)
    ph2 = phase_from_freq(f_dop * 1.029, n)
    fm = 0.62 * bell * np.sin(phase_from_freq(f_dop * 2.5, n))
    plasma = (0.56 * bandlimited_pulse(ph1 + fm, f_dop, 18, duty=0.33)
              + 0.44 * bandlimited_saw(ph2, f_dop * 1.029, 14, rolloff=0.32))
    plasma = stft_filter(plasma, lerp_curve(t, [(0.0, 320), (0.11, 1280), (0.17, 1950), (0.30, 820), (0.42, 340)]),
                         bw_oct=0.95, n_fft=1024, hop=128, q_boost=0.58)

    # Layer 2: Energetic airy crescent whoosh with silky Doppler comb sweep
    air_fc = lerp_curve(t, [(0.0, 420), (0.10, 1650), (0.17, 2850), (0.28, 1320), (0.42, 460)])
    air = stft_filter(colored_noise(n, rng, -2.0), air_fc, bw_oct=0.88, n_fft=512, hop=128, q_boost=0.52)
    air = comb_flanger(air, 0.38 + 1.15 * (1.0 - bell), feedback=0.30, mix=0.45)

    # Layer 3: Shimmering high-plasma emerald slice edge (harmonic crescent sheen)
    edge_f = lerp_curve(t, [(0.0, 1320), (0.16, 2640), (0.42, 1480)])
    edge = (0.55 * np.sin(phase_from_freq(edge_f, n))
            + 0.30 * np.sin(phase_from_freq(edge_f * 1.498, n))) * (bell ** 1.3)
    edge = fft_bandpass(edge, lo=1000, hi=8800, slope_oct=0.5)

    # Layer 4: Subtle plasma arc sparks at slash apex
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 40), (0.15, 620), (0.24, 180), (0.42, 20)]),
                            amp_env=bell, spike_ms=1.5, lo=2400, hi=10800)

    # Layer 5: Gentle low-mid blade weight
    body = _pitched_thump(t, 160.0, 68.0, 0.24, 0.14, attack_s=0.015, second_harm=0.12) * 0.25

    mix = (0.76 * plasma + 0.88 * air + 0.24 * edge + 0.32 * sparks) * env + body
    mix = fft_peaking(mix, 280.0, 2.0, q=1.1)
    mix = fft_shelf(mix, 7200.0, -2.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.28, t60_low=0.18, t60_mid=0.16, t60_high=0.14, pre_hp=180.0)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.005, fade_out_s=0.040)


def synth_saber_rupture_zx() -> np.ndarray:
    """~0.58s: deep obsidian void crack + sub-bass reality shatter + icy white-violet snap."""
    rng = make_rng("saber_rupture_zx")
    dur = 0.58
    t = time_axis(dur)
    n = len(t)

    # Layer 1: Instant obsidian void crack transient + brief suction dip at 0.048s
    crack = fft_bandpass(rng.standard_normal(n), lo=900, hi=10500, slope_oct=0.45) * np.exp(-t / 0.014) * _smooth_onset(t, 0.001)
    rip_f = exp_sweep(t, 920.0, 128.0, 0.22)
    rip = np.sin(phase_from_freq(rip_f, n) + 1.65 * np.exp(-t / 0.08) * np.sin(phase_from_freq(rip_f * 2.27, n)))
    rip = fft_bandpass(rip, lo=160, hi=5600, slope_oct=0.5) * adsr(t, 0.002, 0.14, 0.04, 0.09)

    # Layer 2: Sub-bass reality shatter drop (strikes right after micro-vacuum tuck at 0.052s)
    bt = np.maximum(0.0, t - 0.048)
    bon = (t >= 0.048).astype(np.float64)
    sub_f = lerp_curve(bt, [(0.0, 148.0), (0.045, 58.0), (0.20, 34.0), (0.58, 26.0)])
    sub = bon * (0.85 * np.sin(phase_from_freq(sub_f, n))
                 + 0.28 * np.sin(phase_from_freq(sub_f * 1.98, n)) * np.exp(-bt / 0.11))
    sub *= np.exp(-bt / 0.19) * _smooth_onset(bt, 0.003)

    # Layer 3: Icy white-violet harmonic snap (crystalline cold chord right at rupture)
    ct = np.maximum(0.0, t - 0.046)
    con = (t >= 0.046).astype(np.float64)
    violet = con * modal_bell(ct, 622.25, [  # D#5 cold dissonant shimmer
        (1.0, 0.58, 0.24), (1.414, 0.36, 0.19), (2.245, 0.28, 0.16), (3.005, 0.18, 0.12)
    ], strike_ms=1.6, pitch_bend=0.055, detune_cents=7.5)
    shards = _ice_shards(n, rng, start_s=0.042, dur_s=0.34, count=22, f_lo=1900.0, f_hi=8800.0,
                         decay_range=(0.015, 0.075), bias=1.8)

    # Layer 4: Dark abyssal tear whoosh tail
    void_tail = stft_filter(colored_noise(n, rng, -3.0),
                            lerp_curve(t, [(0.0, 2600), (0.08, 1250), (0.28, 420), (0.58, 170)]),
                            bw_oct=1.0, n_fft=1024, hop=128, q_boost=0.55)
    void_tail = comb_flanger(void_tail, 1.1 + 2.4 * (t / dur), feedback=0.36, mix=0.48)
    void_tail *= adsr(t, 0.004, 0.22, 0.06, 0.16) * _void_dip(t, 0.040, 0.012, depth=0.55)

    mix = 0.65 * crack + 0.45 * rip + 1.05 * sub + 0.34 * violet + 0.36 * shards + 0.58 * void_tail
    mix = fft_peaking(mix, 72.0, 2.2, q=1.0)
    mix = fft_shelf(mix, 7800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.44, t60_low=0.36, t60_mid=0.30, t60_high=0.22, pre_hp=80.0)
    return soft_master(mix, drive=1.9, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.065)


# =============================================================================
# 4B. NINE ELEMENTS (9 x 3 = 27) + 2 UNDERTONES
# =============================================================================


# --- FIRE ---
def synth_el_fire_charge() -> np.ndarray:
    """~0.68s: restrained furnace draft rumble + awakening ember crackle."""
    rng = make_rng("el_fire_charge")
    dur = 0.68
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.63, 0.0, 1.0)
    env = np.power(u, 1.45) * np.where(t <= 0.63, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.63) / 0.05, 0.0, 1.0)) ** 2)

    rumble = fft_bandpass(colored_noise(n, rng, -5.2), lo=55, hi=320, slope_oct=0.55)
    draft = stft_filter(colored_noise(n, rng, -2.8), exp_sweep(t, 190.0, 1380.0, 0.63),
                        bw_oct=1.05, n_fft=1024, hop=128, q_boost=0.45)
    glow_f = exp_sweep(t, 110.0, 220.0, 0.63)
    glow = bandlimited_saw(phase_from_freq(glow_f, n), glow_f, 8, rolloff=0.95)
    glow = fft_bandpass(glow, lo=95, hi=720, slope_oct=0.6)
    embers = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 8), (0.35, 42), (0.63, 160), (0.68, 20)]),
                            amp_env=np.power(u, 1.2), spike_ms=1.8, lo=1600, hi=7600)

    mix = (0.78 * rumble + 0.72 * draft + 0.28 * glow) * env + 0.34 * embers
    mix = fft_peaking(mix, 140.0, 2.0, q=1.0)
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.30, t60_low=0.22, t60_mid=0.18, t60_high=0.12)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.018, fade_out_s=0.030)


def synth_el_fire_release() -> np.ndarray:
    """~0.56s: crisp roaring flame burst + golden ember scatter."""
    rng = make_rng("el_fire_release")
    dur = 0.56
    t = time_axis(dur)
    n = len(t)

    puff = _pitched_thump(t, 175.0, 52.0, 0.16, 0.085, attack_s=0.004, second_harm=0.22)
    ign = fft_bandpass(colored_noise(n, rng, -1.8), lo=600, hi=5400, slope_oct=0.45) * np.exp(-t / 0.055) * _smooth_onset(t, 0.003)
    roar_fc = lerp_curve(t, [(0.0, 320), (0.07, 1950), (0.22, 1180), (0.56, 360)])
    roar = stft_filter(colored_noise(n, rng, -3.2), roar_fc, bw_oct=1.25, n_fft=1024, hop=128, q_boost=0.35)
    roar *= adsr(t, 0.008, 0.20, 0.14, 0.16)
    embers = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 320), (0.09, 580), (0.28, 160), (0.56, 30)]),
                            amp_env=adsr(t, 0.004, 0.22, 0.08, 0.14), spike_ms=1.9, lo=1500, hi=8500)

    mix = 0.72 * puff + 0.58 * ign + 0.92 * roar + 0.44 * embers
    mix = fft_peaking(mix, 180.0, 1.8, q=1.0)
    mix = fft_shelf(mix, 6800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.34, t60_low=0.25, t60_mid=0.20, t60_high=0.14)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.060)


def synth_el_fire_impact() -> np.ndarray:
    """~0.38s: searing thermal punch + bright ember sizzle."""
    rng = make_rng("el_fire_impact")
    dur = 0.38
    t = time_axis(dur)
    n = len(t)

    punch = _pitched_thump(t, 205.0, 56.0, 0.12, 0.065, attack_s=0.002, second_harm=0.26)
    flare = stft_filter(colored_noise(n, rng, -2.2), lerp_curve(t, [(0.0, 3600), (0.06, 1850), (0.22, 720), (0.38, 320)]),
                        bw_oct=1.2, n_fft=512, hop=128) * adsr(t, 0.002, 0.12, 0.05, 0.10)
    crack = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 900), (0.07, 420), (0.25, 60), (0.38, 10)]),
                           amp_env=np.exp(-t / 0.12), spike_ms=1.7, lo=1700, hi=9000)

    mix = 0.88 * punch + 0.78 * flare + 0.48 * crack
    mix = fft_shelf(mix, 7200.0, -2.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.12, dur_s=0.24, t60_low=0.16, t60_mid=0.14, t60_high=0.10)
    return soft_master(mix, drive=1.80, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.045)


# --- WATER (pressurized magical hydro resonance, NO bucket splashes) ---
def synth_el_water_charge() -> np.ndarray:
    """~0.66s: gathering pressurized hydro vortex + liquid resonance."""
    rng = make_rng("el_water_charge")
    dur = 0.66
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.61, 0.0, 1.0)
    env = np.power(u, 1.35) * np.where(t <= 0.61, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.61) / 0.05, 0.0, 1.0)) ** 2)

    fc = exp_sweep(t, 280.0, 1650.0, 0.61) * (1.0 + 0.12 * np.sin(2.0 * np.pi * 7.5 * t))
    swirl = _hydro_resonator(n, rng, fc, bw_oct=0.46, q_boost=1.05, slope_db=-2.0)
    swirl = comb_flanger(swirl, 2.2 - 1.4 * u + 0.25 * np.sin(2.0 * np.pi * 6.0 * t), feedback=0.35, mix=0.45)

    # Smooth magical hydro harmonic chord (D4 + A4 + E5 gentle sine shimmer)
    hum_f = exp_sweep(t, 146.83, 220.0, 0.61)
    hum = (0.55 * np.sin(phase_from_freq(hum_f, n))
           + 0.32 * np.sin(phase_from_freq(hum_f * 1.498, n))
           + 0.18 * np.sin(phase_from_freq(hum_f * 2.245, n)))
    under = fft_bandpass(colored_noise(n, rng, -4.5), lo=80, hi=360, slope_oct=0.6)

    mix = (0.85 * swirl + 0.38 * hum + 0.42 * under) * env
    mix = fft_shelf(mix, 7600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.34, t60_low=0.25, t60_mid=0.24, t60_high=0.18)
    return soft_master(mix, drive=1.35, target_peak_db=-1.0, fade_in_s=0.018, fade_out_s=0.032)


def synth_el_water_release() -> np.ndarray:
    """~0.54s: pressurized hydro jet wave + resonant mist sweep."""
    rng = make_rng("el_water_release")
    dur = 0.54
    t = time_axis(dur)
    n = len(t)

    surge_fc = lerp_curve(t, [(0.0, 360), (0.08, 2250), (0.20, 1480), (0.54, 480)]) * (1.0 + 0.10 * np.sin(2.0 * np.pi * 11.0 * t))
    jet = _hydro_resonator(n, rng, surge_fc, bw_oct=0.52, q_boost=0.88, slope_db=-1.8)
    jet = comb_flanger(jet, 0.75 + 1.65 * (t / dur), feedback=0.32, mix=0.42)
    jet *= adsr(t, 0.010, 0.21, 0.12, 0.14)

    body = _pitched_thump(t, 195.0, 78.0, 0.18, 0.095, attack_s=0.005, second_harm=0.16)
    chime_f = exp_sweep(t, 523.25, 392.0, 0.36)
    chime = (0.55 * np.sin(phase_from_freq(chime_f, n)) + 0.32 * np.sin(phase_from_freq(chime_f * 1.498, n))) * np.exp(-t / 0.16) * _smooth_onset(t, 0.006)
    mist = fft_bandpass(colored_noise(n, rng, -1.5), lo=2200, hi=8200, slope_oct=0.55) * adsr(t, 0.012, 0.19, 0.06, 0.15)

    mix = 0.88 * jet + 0.52 * body + 0.22 * chime + 0.32 * mist
    mix = fft_shelf(mix, 7800.0, -2.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.19, dur_s=0.36, t60_low=0.25, t60_mid=0.25, t60_high=0.20)
    return soft_master(mix, drive=1.45, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.055)


def synth_el_water_impact() -> np.ndarray:
    """~0.36s: hydraulic wave impact + crisp pressurized spray."""
    rng = make_rng("el_water_impact")
    dur = 0.36
    t = time_axis(dur)
    n = len(t)

    thump = _pitched_thump(t, 215.0, 68.0, 0.13, 0.068, attack_s=0.0025, second_harm=0.15)
    burst_fc = lerp_curve(t, [(0.0, 2900), (0.06, 1550), (0.20, 740), (0.36, 420)])
    burst = _hydro_resonator(n, rng, burst_fc, bw_oct=0.62, q_boost=0.80, slope_db=-1.6)
    burst = comb_flanger(burst, 0.65 + 1.15 * (t / dur), feedback=0.28, mix=0.38) * adsr(t, 0.003, 0.12, 0.04, 0.09)
    mist = fft_bandpass(colored_noise(n, rng, -1.2), lo=2400, hi=8500, slope_oct=0.5) * np.exp(-t / 0.095) * _smooth_onset(t, 0.003)

    mix = 0.78 * thump + 0.80 * burst + 0.30 * mist
    mix = fft_shelf(mix, 7600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.26, t60_low=0.18, t60_mid=0.19, t60_high=0.15)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.045)


# --- ICE ---
def synth_el_ice_charge() -> np.ndarray:
    """~0.64s: glassy crystalline frost wind-up + delicate ice lattice."""
    rng = make_rng("el_ice_charge")
    dur = 0.64
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.59, 0.0, 1.0)
    env = np.power(u, 1.35) * np.where(t <= 0.59, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.59) / 0.05, 0.0, 1.0)) ** 2)

    wind = stft_filter(colored_noise(n, rng, -1.2), exp_sweep(t, 1250.0, 4800.0, 0.59),
                       bw_oct=0.72, n_fft=1024, hop=128, q_boost=0.65)
    lattice = _ice_shards(n, rng, start_s=0.04, dur_s=0.52, count=20, f_lo=1700.0, f_hi=6800.0,
                          decay_range=(0.04, 0.14), bias=0.8)
    # Soft ascending frost harmonic ring (D5 -> A5 -> D6 pure glassy sheen)
    chime = np.zeros(n, dtype=np.float64)
    for onset, freq, gain in [(0.08, 587.33, 0.25), (0.24, 880.0, 0.30), (0.40, 1174.66, 0.34)]:
        lt = np.maximum(0.0, t - onset)
        chime += gain * (t >= onset) * modal_bell(lt, freq, [(1.0, 0.7, 0.22), (2.76, 0.22, 0.12)], strike_ms=2.2, detune_cents=3.5)
    creak = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 6), (0.4, 34), (0.59, 95), (0.64, 15)]),
                           amp_env=u, spike_ms=1.6, lo=1600, hi=5400)

    mix = 0.56 * wind * env + 0.58 * lattice * (0.35 + 0.65 * u) + 0.45 * chime + 0.28 * creak
    mix = fft_shelf(mix, 8500.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.38, t60_low=0.22, t60_mid=0.30, t60_high=0.26, pre_hp=260.0)
    return soft_master(mix, drive=1.25, target_peak_db=-1.0, fade_in_s=0.015, fade_out_s=0.032)


def synth_el_ice_release() -> np.ndarray:
    """~0.52s: sharp glacial lance snap + crystalline slice shimmer."""
    rng = make_rng("el_ice_release")
    dur = 0.52
    t = time_axis(dur)
    n = len(t)

    snap = fft_bandpass(rng.standard_normal(n), lo=1800, hi=10500, slope_oct=0.45) * np.exp(-t / 0.014) * _smooth_onset(t, 0.001)
    knock = _pitched_thump(t, 540.0, 140.0, 0.09, 0.038, attack_s=0.0018, second_harm=0.14)
    whoosh = stft_filter(colored_noise(n, rng, -1.3),
                         lerp_curve(t, [(0.0, 4200), (0.07, 5600), (0.20, 2600), (0.52, 1200)]),
                         bw_oct=0.78, n_fft=512, hop=128, q_boost=0.55) * adsr(t, 0.004, 0.16, 0.06, 0.14)
    gleam = modal_bell(t, 1174.66, [(1.0, 0.58, 0.25), (1.498, 0.38, 0.20), (2.756, 0.22, 0.14)],
                       strike_ms=2.0, pitch_bend=0.03, detune_cents=4.5)
    shards = _ice_shards(n, rng, start_s=0.008, dur_s=0.34, count=22, f_lo=2000.0, f_hi=8400.0,
                         decay_range=(0.022, 0.095), bias=1.5)

    mix = 0.50 * snap + 0.52 * knock + 0.78 * whoosh + 0.48 * gleam + 0.54 * shards
    mix = fft_shelf(mix, 8800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.36, t60_low=0.20, t60_mid=0.28, t60_high=0.24, pre_hp=280.0)
    return soft_master(mix, drive=1.70, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.055)


def synth_el_ice_impact() -> np.ndarray:
    """~0.36s: brittle crystal crack + sparkling frost scatter."""
    rng = make_rng("el_ice_impact")
    dur = 0.36
    t = time_axis(dur)
    n = len(t)

    crack = fft_bandpass(rng.standard_normal(n), lo=1500, hi=11000, slope_oct=0.45) * np.exp(-t / 0.012) * _smooth_onset(t, 0.001)
    body = _pitched_thump(t, 420.0, 96.0, 0.08, 0.042, attack_s=0.002, second_harm=0.18)
    shards = _ice_shards(n, rng, start_s=0.003, dur_s=0.26, count=26, f_lo=1700.0, f_hi=8600.0,
                         decay_range=(0.012, 0.068), bias=1.8)
    ping = modal_bell(t, 1396.91, [(1.0, 0.48, 0.16), (2.41, 0.28, 0.10)], strike_ms=1.2, detune_cents=6.0)

    mix = 0.62 * crack + 0.56 * body + 0.72 * shards + 0.30 * ping
    mix = fft_shelf(mix, 8800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.26, t60_low=0.16, t60_mid=0.22, t60_high=0.19, pre_hp=260.0)
    return soft_master(mix, drive=1.50, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.045)


# --- LIGHTNING ---
def synth_el_lightning_charge() -> np.ndarray:
    """~0.66s: rising static plasma hum + accelerating coil sparks."""
    rng = make_rng("el_lightning_charge")
    dur = 0.66
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.61, 0.0, 1.0)
    env = np.power(u, 1.4) * np.where(t <= 0.61, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.61) / 0.05, 0.0, 1.0)) ** 2)

    f_hum = exp_sweep(t, 110.0, 340.0, 0.61)
    buzz = (0.55 * bandlimited_pulse(phase_from_freq(f_hum, n), f_hum, 16, duty=0.28)
            + 0.45 * bandlimited_saw(phase_from_freq(f_hum * 1.018, n), f_hum * 1.018, 12, rolloff=0.45))
    buzz = fft_bandpass(buzz, lo=95.0, hi=2800.0, slope_oct=0.55)
    buzz *= (0.72 + 0.28 * np.sin(2.0 * np.pi * 60.0 * t))
    ozone = stft_filter(colored_noise(n, rng, -1.0), exp_sweep(t, 1800.0, 5600.0, 0.61),
                        bw_oct=0.9, n_fft=512, hop=128)
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 28), (0.35, 160), (0.61, 680), (0.66, 40)]),
                            amp_env=np.power(u, 1.1), spike_ms=1.5, lo=1800, hi=9600)

    mix = (0.72 * buzz + 0.38 * ozone) * env + 0.56 * sparks
    mix = fft_shelf(mix, 8000.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.28, t60_low=0.18, t60_mid=0.16, t60_high=0.14)
    return soft_master(mix, drive=1.70, target_peak_db=-1.0, fade_in_s=0.015, fade_out_s=0.028)


def synth_el_lightning_release() -> np.ndarray:
    """~0.48s: snapping high-voltage arc discharge + compact thunder kick."""
    rng = make_rng("el_lightning_release")
    dur = 0.48
    t = time_axis(dur)
    n = len(t)

    whip = fft_bandpass(rng.standard_normal(n), lo=1400, hi=11500, slope_oct=0.45) * np.exp(-t / 0.016) * _smooth_onset(t, 0.001)
    arc_f = exp_sweep(t, 1680.0, 240.0, 0.28)
    arc_mod = (1.8 * np.exp(-t / 0.09)) * np.sin(phase_from_freq(arc_f * 1.93, n))
    arc = np.sin(phase_from_freq(arc_f, n) + arc_mod) * (0.68 + 0.32 * np.sin(2.0 * np.pi * 85.0 * t))
    arc = fft_bandpass(arc, lo=180, hi=6800, slope_oct=0.5) * adsr(t, 0.0015, 0.14, 0.04, 0.11)
    crackles = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1450), (0.06, 820), (0.22, 220), (0.48, 25)]),
                              amp_env=adsr(t, 0.001, 0.16, 0.05, 0.12), spike_ms=1.8, lo=1700, hi=10500)
    kick = _pitched_thump(t, 165.0, 44.0, 0.18, 0.095, attack_s=0.0025, second_harm=0.22)
    thunder = fft_bandpass(colored_noise(n, rng, -4.4), lo=45, hi=320, slope_oct=0.55) * adsr(t, 0.015, 0.20, 0.04, 0.14)

    mix = 0.65 * whip + 0.48 * arc + 0.72 * crackles + 0.78 * kick + 0.42 * thunder
    mix = fft_shelf(mix, 8500.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.34, t60_low=0.28, t60_mid=0.22, t60_high=0.16, pre_hp=80.0)
    return soft_master(mix, drive=1.85, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.050)


def synth_el_lightning_impact() -> np.ndarray:
    """~0.34s: crisp electric crack + tight ozone snap."""
    rng = make_rng("el_lightning_impact")
    dur = 0.34
    t = time_axis(dur)
    n = len(t)

    snap = fft_bandpass(rng.standard_normal(n), lo=1500, hi=11000, slope_oct=0.45) * np.exp(-t / 0.013) * _smooth_onset(t, 0.001)
    punch = _pitched_thump(t, 190.0, 56.0, 0.10, 0.055, attack_s=0.002, second_harm=0.20)
    zap_f = exp_sweep(t, 2100.0, 310.0, 0.16)
    zap = np.sin(phase_from_freq(zap_f, n) + 1.4 * np.exp(-t / 0.05) * np.sin(phase_from_freq(zap_f * 1.71, n)))
    zap = fft_bandpass(zap, lo=250, hi=6800, slope_oct=0.5) * np.exp(-t / 0.075) * _smooth_onset(t, 0.0015)
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1200), (0.05, 520), (0.20, 90), (0.34, 15)]),
                            amp_env=np.exp(-t / 0.095), spike_ms=1.6, lo=1900, hi=10500)

    mix = 0.54 * snap + 0.78 * punch + 0.56 * zap + 0.68 * sparks
    mix = fft_shelf(mix, 8600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.22, t60_low=0.16, t60_mid=0.14, t60_high=0.12)
    return soft_master(mix, drive=2.10, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.040)


# --- EARTH ---
def synth_el_earth_charge() -> np.ndarray:
    """~0.70s: sub-bass tectonic tremor + grinding basalt friction."""
    rng = make_rng("el_earth_charge")
    dur = 0.70
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.65, 0.0, 1.0)
    env = np.power(u, 1.35) * np.where(t <= 0.65, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.65) / 0.05, 0.0, 1.0)) ** 2)

    sub_f = exp_sweep(t, 42.0, 74.0, 0.65)
    trem = 0.74 + 0.26 * np.sin(phase_from_freq(lerp_curve(t, [(0.0, 10.0), (0.65, 22.0), (0.70, 22.0)]), n))
    sub = (0.78 * np.sin(phase_from_freq(sub_f, n)) + 0.25 * np.sin(phase_from_freq(sub_f * 2.0, n))) * trem
    grind = stft_filter(colored_noise(n, rng, -3.6), exp_sweep(t, 140.0, 620.0, 0.65),
                        bw_oct=1.0, n_fft=1024, hop=128, q_boost=0.45)
    pebbles = stone_debris_tail(n, rng, start_s=0.02, dur_s=0.60, count=22, lo_fc=320, hi_fc=2400)

    mix = (0.85 * sub + 0.72 * grind) * env + 0.34 * pebbles * np.power(u, 1.8)
    mix = fft_peaking(mix, 72.0, 2.2, q=1.0)
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.38, t60_low=0.32, t60_mid=0.22, t60_high=0.12, pre_hp=42.0)
    return soft_master(mix, drive=1.65, target_peak_db=-1.0, fade_in_s=0.020, fade_out_s=0.032)


def synth_el_earth_release() -> np.ndarray:
    """~0.58s: heavy basalt stone slam + granite fracture launch."""
    rng = make_rng("el_earth_release")
    dur = 0.58
    t = time_axis(dur)
    n = len(t)

    sub = _pitched_thump(t, 148.0, 38.0, 0.22, 0.125, attack_s=0.003, second_harm=0.24)
    crack = fft_bandpass(rng.standard_normal(n), lo=380, hi=5200, slope_oct=0.45) * np.exp(-t / 0.024) * _smooth_onset(t, 0.002)
    crunch = fft_bandpass(colored_noise(n, rng, -3.5), lo=80, hi=560, slope_oct=0.5) * adsr(t, 0.004, 0.16, 0.04, 0.12)
    debris = stone_debris_tail(n, rng, start_s=0.02, dur_s=0.46, count=30, lo_fc=280, hi_fc=2800)

    mix = 1.0 * sub + 0.62 * crack + 0.64 * crunch + 0.50 * debris
    mix = fft_peaking(mix, 68.0, 2.2, q=0.95)
    mix = _room_tail(mix, rng, wet=0.20, dur_s=0.40, t60_low=0.34, t60_mid=0.24, t60_high=0.14, pre_hp=45.0)
    return soft_master(mix, drive=1.80, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.060)


def synth_el_earth_impact() -> np.ndarray:
    """~0.40s: basalt fracture crunch + compact pebble debris."""
    rng = make_rng("el_earth_impact")
    dur = 0.40
    t = time_axis(dur)
    n = len(t)

    thud = _pitched_thump(t, 138.0, 40.0, 0.16, 0.085, attack_s=0.0025, second_harm=0.22)
    snap = fft_bandpass(rng.standard_normal(n), lo=500, hi=5800, slope_oct=0.45) * np.exp(-t / 0.018) * _smooth_onset(t, 0.0015)
    debris = stone_debris_tail(n, rng, start_s=0.012, dur_s=0.33, count=26, lo_fc=300, hi_fc=2900)
    grit = fft_bandpass(colored_noise(n, rng, -3.2), lo=120, hi=1200, slope_oct=0.5) * np.exp(-t / 0.085)

    mix = 0.92 * thud + 0.62 * snap + 0.58 * debris + 0.42 * grit
    mix = fft_peaking(mix, 78.0, 2.0, q=1.0)
    mix = _room_tail(mix, rng, wet=0.17, dur_s=0.30, t60_low=0.24, t60_mid=0.18, t60_high=0.12, pre_hp=50.0)
    return soft_master(mix, drive=1.80, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.048)


# --- WIND ---
def synth_el_wind_charge() -> np.ndarray:
    """~0.62s: airy swirling cyclone whistle + soft flute-like harmonic."""
    rng = make_rng("el_wind_charge")
    dur = 0.62
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.57, 0.0, 1.0)
    env = np.power(u, 1.25) * np.where(t <= 0.57, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.57) / 0.05, 0.0, 1.0)) ** 2)

    fc1 = exp_sweep(t, 360.0, 1850.0, 0.57) * (1.0 + 0.14 * np.sin(2.0 * np.pi * 6.5 * t))
    fc2 = exp_sweep(t, 760.0, 3100.0, 0.57) * (1.0 + 0.12 * np.sin(2.0 * np.pi * 8.2 * t + 1.2))
    swirl = (stft_filter(colored_noise(n, rng, -2.0), fc1, bw_oct=0.60, n_fft=1024, hop=128, q_boost=0.85)
             + 0.45 * stft_filter(colored_noise(n, rng, -1.6), fc2, bw_oct=0.55, n_fft=1024, hop=128, q_boost=0.65))
    swirl = comb_flanger(swirl, 0.8 + 1.2 * (1.0 - u), feedback=0.32, mix=0.45)
    wf = exp_sweep(t, 440.0, 880.0, 0.57) * (1.0 + 0.03 * np.sin(2.0 * np.pi * 7.0 * t))
    whistle = np.sin(phase_from_freq(wf, n)) * (0.4 + 0.6 * u)

    mix = (0.90 * swirl + 0.16 * whistle) * env
    mix = fft_shelf(mix, 7600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.30, t60_low=0.18, t60_mid=0.20, t60_high=0.18, pre_hp=200.0)
    return soft_master(mix, drive=1.35, target_peak_db=-1.0, fade_in_s=0.018, fade_out_s=0.032)


def synth_el_wind_release() -> np.ndarray:
    """~0.50s: razor gale shear whoosh."""
    rng = make_rng("el_wind_release")
    dur = 0.50
    t = time_axis(dur)
    n = len(t)

    apex = 0.135
    bell = np.exp(-0.5 * ((t - apex) / 0.072) ** 2)
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.2), np.exp(-(t - apex) / 0.14))

    fc = lerp_curve(t, [(0.0, 380), (0.12, 2750), (0.16, 3200), (0.34, 1180), (0.50, 440)])
    gust = stft_filter(colored_noise(n, rng, -1.8), fc, bw_oct=0.72, n_fft=512, hop=128, q_boost=0.82)
    gust = comb_flanger(gust, 0.45 + 1.45 * (1.0 - bell), feedback=0.34, mix=0.48)
    edge_f = lerp_curve(t, [(0.0, 720), (0.14, 1680), (0.50, 680)])
    edge = np.sin(phase_from_freq(edge_f, n)) * (bell ** 1.35)
    air_sub = _pitched_thump(t, 160.0, 62.0, 0.22, 0.085, attack_s=0.010, second_harm=0.08)

    mix = (0.95 * gust + 0.14 * edge) * env + 0.34 * air_sub
    mix = fft_shelf(mix, 7800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.28, t60_low=0.16, t60_mid=0.18, t60_high=0.16, pre_hp=180.0)
    return soft_master(mix, drive=1.45, target_peak_db=-1.0, fade_in_s=0.005, fade_out_s=0.055)


def synth_el_wind_impact() -> np.ndarray:
    """~0.34s: compressed air thump + outward gust puff."""
    rng = make_rng("el_wind_impact")
    dur = 0.34
    t = time_axis(dur)
    n = len(t)

    thump = _pitched_thump(t, 195.0, 58.0, 0.13, 0.068, attack_s=0.003, second_harm=0.10)
    puff = stft_filter(colored_noise(n, rng, -2.0), lerp_curve(t, [(0.0, 2200), (0.08, 1250), (0.34, 480)]),
                       bw_oct=0.95, n_fft=512, hop=128, q_boost=0.55) * adsr(t, 0.003, 0.11, 0.04, 0.09)
    whip = np.sin(phase_from_freq(exp_sweep(t, 920.0, 320.0, 0.18), n)) * np.exp(-t / 0.06) * _smooth_onset(t, 0.004)

    mix = 0.85 * thump + 0.82 * puff + 0.14 * whip
    mix = fft_shelf(mix, 7200.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.13, dur_s=0.22, t60_low=0.15, t60_mid=0.15, t60_high=0.13)
    return soft_master(mix, drive=1.50, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.042)


# --- NATURE ---
def synth_el_nature_charge() -> np.ndarray:
    """~0.66s: organic leaf rustle + warm harp-like bloom shimmer."""
    rng = make_rng("el_nature_charge")
    dur = 0.66
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.61, 0.0, 1.0)
    env = np.power(u, 1.15) * np.where(t <= 0.61, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.61) / 0.05, 0.0, 1.0)) ** 2)

    # Gentle organic leaf rustle (modulated mid-high breath noise)
    rustle_lfo = 0.55 + 0.45 * np.sin(2.0 * np.pi * 11.0 * t) * np.cos(2.0 * np.pi * 4.3 * t)
    rustle = fft_bandpass(colored_noise(n, rng, -1.6), lo=1300, hi=5800, slope_oct=0.55) * rustle_lfo
    # Warm woody harmonic swell
    wood = _celestial_choir(t, rng, [(196.0, 0.45), (293.66, 0.35), (392.0, 0.25)], f1_hz=380.0, f2_hz=860.0)
    # Harp-like rising bloom arpeggio (G4 - B4 - D5 - F#5)
    harp = np.zeros(n, dtype=np.float64)
    for onset, freq, gain in [(0.08, 392.0, 0.34), (0.20, 493.88, 0.36), (0.33, 587.33, 0.38), (0.45, 739.99, 0.34)]:
        lt = np.maximum(0.0, t - onset)
        harp += gain * (t >= onset) * _harp_pluck(lt, freq, decay_s=0.22, brightness=0.65)

    mix = (0.50 * rustle + 0.56 * wood) * env + 0.68 * harp
    mix = fft_shelf(mix, 7400.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.20, dur_s=0.34, t60_low=0.20, t60_mid=0.26, t60_high=0.20, pre_hp=180.0)
    return soft_master(mix, drive=1.45, target_peak_db=-1.0, fade_in_s=0.015, fade_out_s=0.038)


def synth_el_nature_release() -> np.ndarray:
    """~0.52s: snapping vine whip + verdant bloom glint."""
    rng = make_rng("el_nature_release")
    dur = 0.52
    t = time_axis(dur)
    n = len(t)

    # Fibrous vine whoosh accelerating into crisp taut snap at 0.14s
    whoosh_env = np.where(t < 0.145, np.power(np.clip(t / 0.145, 0.0, 1.0), 1.6), np.exp(-(t - 0.145) / 0.095))
    whoosh = stft_filter(colored_noise(n, rng, -2.2),
                         lerp_curve(t, [(0.0, 320), (0.12, 1950), (0.15, 2400), (0.35, 720), (0.52, 420)]),
                         bw_oct=0.82, n_fft=512, hop=128, q_boost=0.55) * whoosh_env

    st = np.maximum(0.0, t - 0.138)
    son = (t >= 0.138).astype(np.float64)
    snap = son * fft_bandpass(rng.standard_normal(n), lo=900, hi=6400, slope_oct=0.45) * np.exp(-st / 0.020) * _smooth_onset(st, 0.0025)
    twang = son * _pitched_thump(st, 310.0, 118.0, 0.12, 0.072, attack_s=0.003, second_harm=0.22)
    bloom = son * (0.50 * _harp_pluck(st, 587.33, 0.25, 0.7) + 0.38 * _harp_pluck(st, 880.0, 0.22, 0.6))
    leaves = son * fft_bandpass(colored_noise(n, rng, -1.4), lo=1500, hi=6500, slope_oct=0.55) * np.exp(-st / 0.15)

    mix = 0.88 * whoosh + 0.52 * snap + 0.60 * twang + 0.46 * bloom + 0.38 * leaves
    mix = fft_shelf(mix, 7600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.28, t60_low=0.18, t60_mid=0.20, t60_high=0.16, pre_hp=160.0)
    return soft_master(mix, drive=1.70, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.052)


def synth_el_nature_impact() -> np.ndarray:
    """~0.35s: crisp botanical spore pop + soft woody knock."""
    rng = make_rng("el_nature_impact")
    dur = 0.35
    t = time_axis(dur)
    n = len(t)

    # Organic hollow wooden knock + upward pop transient (subtle, tactile, never cartoony)
    pop_f = lerp_curve(t, [(0.0, 210.0), (0.018, 390.0), (0.065, 165.0), (0.35, 110.0)])
    pop = np.sin(phase_from_freq(pop_f, n)) * np.exp(-t / 0.048) * _smooth_onset(t, 0.002)
    puff = fft_bandpass(colored_noise(n, rng, -1.8), lo=950, hi=5400, slope_oct=0.5) * np.exp(-t / 0.065) * _smooth_onset(t, 0.0025)
    dust = _harp_pluck(np.maximum(0.0, t - 0.02), 783.99, 0.16, 0.55) * (t >= 0.02)
    dust2 = _harp_pluck(np.maximum(0.0, t - 0.05), 1174.66, 0.14, 0.5) * (t >= 0.05)

    mix = 0.85 * pop + 0.62 * puff + 0.28 * dust + 0.20 * dust2
    mix = fft_shelf(mix, 7400.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.22, t60_low=0.14, t60_mid=0.16, t60_high=0.14, pre_hp=160.0)
    return soft_master(mix, drive=1.40, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.045)


# --- LIGHT ---
def synth_el_light_charge() -> np.ndarray:
    """~0.68s: warm celestial harmonic bell & choir swell."""
    rng = make_rng("el_light_charge")
    dur = 0.68
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.63, 0.0, 1.0)
    env = np.power(u, 1.35) * np.where(t <= 0.63, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.63) / 0.05, 0.0, 1.0)) ** 2)

    choir = _celestial_choir(t, rng, [(293.66, 0.42), (440.0, 0.36), (587.33, 0.28), (659.25, 0.20)],
                             f1_hz=560.0, f2_hz=1240.0, detune_cents=5.0)
    # Warm rising crystalline aura bell
    bell = np.zeros(n, dtype=np.float64)
    for onset, freq, gain in [(0.05, 587.33, 0.22), (0.20, 880.0, 0.28), (0.36, 1174.66, 0.32)]:
        lt = np.maximum(0.0, t - onset)
        bell += gain * (t >= onset) * modal_bell(lt, freq, [(1.0, 0.8, 0.28), (2.0, 0.28, 0.19), (3.0, 0.14, 0.12)],
                                                  strike_ms=4.5, detune_cents=3.0)
    halo = stft_filter(colored_noise(n, rng, -1.5), exp_sweep(t, 1200.0, 4200.0, 0.63),
                       bw_oct=0.95, n_fft=1024, hop=128) * 0.32

    mix = (0.76 * choir + halo) * env + 0.52 * bell
    mix = fft_peaking(mix, 3600.0, -2.0, q=1.5)
    mix = fft_shelf(mix, 8500.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.25, dur_s=0.42, t60_low=0.28, t60_mid=0.34, t60_high=0.26, pre_hp=180.0)
    return soft_master(mix, drive=1.20, target_peak_db=-1.0, fade_in_s=0.020, fade_out_s=0.042)


def synth_el_light_release() -> np.ndarray:
    """~0.54s: radiant laser-chime beam."""
    rng = make_rng("el_light_release")
    dur = 0.54
    t = time_axis(dur)
    n = len(t)

    # Focused luminous ignition transient
    focus = _pitched_thump(t, 520.0, 140.0, 0.12, 0.055, attack_s=0.0025, second_harm=0.14)
    # Radiant harmonic beam (D5 - A5 - F#6 shimmering clean laser chord)
    beam_env = adsr(t, 0.004, 0.20, 0.14, 0.18)
    b_f = lerp_curve(t, [(0.0, 783.99), (0.04, 587.33), (0.54, 587.33)])
    beam = (0.52 * np.sin(phase_from_freq(b_f, n))
            + 0.36 * np.sin(phase_from_freq(b_f * 1.498, n))
            + 0.22 * np.sin(phase_from_freq(b_f * 2.519, n))) * beam_env
    # Clean sunlit airy sweep
    sheen = stft_filter(colored_noise(n, rng, -1.6),
                        lerp_curve(t, [(0.0, 5200), (0.09, 3200), (0.54, 1500)]),
                        bw_oct=0.95, n_fft=512, hop=128) * adsr(t, 0.003, 0.18, 0.06, 0.15)
    chime = modal_bell(t, 880.0, [(1.0, 0.55, 0.28), (1.498, 0.32, 0.22), (2.0, 0.22, 0.18)],
                       strike_ms=2.2, pitch_bend=0.025, detune_cents=3.2)

    mix = 0.52 * focus + 0.65 * beam + 0.42 * sheen + 0.45 * chime
    mix = fft_peaking(mix, 3700.0, -2.2, q=1.5)
    mix = fft_shelf(mix, 8600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.38, t60_low=0.24, t60_mid=0.30, t60_high=0.24, pre_hp=180.0)
    return soft_master(mix, drive=1.35, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.065)


def synth_el_light_impact() -> np.ndarray:
    """~0.38s: pure golden ring with crisp tactile punch."""
    rng = make_rng("el_light_impact")
    dur = 0.38
    t = time_axis(dur)
    n = len(t)

    punch = _pitched_thump(t, 260.0, 82.0, 0.10, 0.055, attack_s=0.002, second_harm=0.14)
    bell = modal_bell(t, 739.99, [(1.0, 0.85, 0.22), (2.0, 0.35, 0.16), (2.996, 0.20, 0.12), (4.01, 0.09, 0.08)],
                      strike_ms=1.6, pitch_bend=0.015, detune_cents=3.0)
    shimmer = fft_bandpass(colored_noise(n, rng, -1.4), lo=2200, hi=8200, slope_oct=0.55) * np.exp(-t / 0.075) * _smooth_onset(t, 0.002)

    mix = 0.60 * punch + 0.82 * bell + 0.28 * shimmer
    mix = fft_peaking(mix, 3600.0, -1.8, q=1.5)
    mix = fft_shelf(mix, 8600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.20, dur_s=0.28, t60_low=0.18, t60_mid=0.24, t60_high=0.20, pre_hp=200.0)
    return soft_master(mix, drive=1.30, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.055)


# --- DARKNESS ---
def synth_el_darkness_charge() -> np.ndarray:
    """~0.70s: inverted sub-bass abyssal hum pulling inward."""
    rng = make_rng("el_darkness_charge")
    dur = 0.70
    t = time_axis(dur)
    n = len(t)
    u = np.clip(t / 0.64, 0.0, 1.0)
    # Inverted swell: long ominous ramp terminating into sharp vacuum cut
    cut = np.where(t <= 0.64, 1.0, np.cos(0.5 * np.pi * np.clip((t - 0.64) / 0.058, 0.0, 1.0)) ** 2)
    env = np.power(u, 2.0) * cut

    # Inverted sub hum descending slightly while swelling loud (eerie pull)
    sub_f = exp_sweep(t, 78.0, 46.0, 0.64)
    sub = 0.82 * np.sin(phase_from_freq(sub_f, n)) + 0.28 * np.sin(phase_from_freq(sub_f * 1.414, n))
    # Dark low vowel undertone (D2 + Eb2 subtle cold rub)
    choir = _celestial_choir(t, rng, [(73.42, 0.55), (77.78, 0.35), (146.83, 0.30)], f1_hz=240.0, f2_hz=560.0)
    # Inward-pulling shadow whisper
    vac = stft_filter(colored_noise(n, rng, -2.6), exp_sweep(t, 2600.0, 320.0, 0.64),
                      bw_oct=0.9, n_fft=1024, hop=128, q_boost=0.55)
    vac = comb_flanger(vac, 3.0 - 2.3 * u, feedback=0.40, mix=0.48)

    mix = (0.85 * sub + 0.58 * choir + 0.58 * vac) * env
    mix = fft_peaking(mix, 64.0, 2.0, q=1.0)
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.40, t60_low=0.35, t60_mid=0.26, t60_high=0.16, pre_hp=42.0)
    return soft_master(mix, drive=1.60, target_peak_db=-1.0, fade_in_s=0.025, fade_out_s=0.028)


def synth_el_darkness_release() -> np.ndarray:
    """~0.56s: shadow tear swoosh + cold abyssal drop."""
    rng = make_rng("el_darkness_release")
    dur = 0.56
    t = time_axis(dur)
    n = len(t)

    # Dark downward tearing blade sweep
    tear_fc = lerp_curve(t, [(0.0, 2200), (0.08, 1450), (0.24, 520), (0.56, 175)])
    tear = stft_filter(colored_noise(n, rng, -2.8), tear_fc, bw_oct=0.88, n_fft=1024, hop=128, q_boost=0.65)
    tear = comb_flanger(tear, 0.8 + 2.4 * (t / dur), feedback=0.38, mix=0.50)
    tear *= adsr(t, 0.005, 0.21, 0.08, 0.16)

    # Cold abyssal FM rip
    f0 = exp_sweep(t, 480.0, 74.0, 0.38)
    rip = np.sin(phase_from_freq(f0, n) + 1.5 * np.exp(-t / 0.12) * np.sin(phase_from_freq(f0 * 1.414, n)))
    rip = fft_bandpass(rip, lo=65, hi=3200, slope_oct=0.55) * adsr(t, 0.004, 0.19, 0.05, 0.14)
    sub = _pitched_thump(t, 125.0, 34.0, 0.24, 0.13, attack_s=0.005, second_harm=0.14)

    mix = 0.78 * tear + 0.56 * rip + 0.74 * sub
    mix = fft_peaking(mix, 64.0, 2.2, q=1.0)
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.42, t60_low=0.36, t60_mid=0.28, t60_high=0.18, pre_hp=45.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.065)


def synth_el_darkness_impact() -> np.ndarray:
    """~0.40s: hollow void implosion with subtle vacuum dip."""
    rng = make_rng("el_darkness_impact")
    dur = 0.40
    t = time_axis(dur)
    n = len(t)

    # Crisp inverted snap -> 16ms vacuum tuck -> heavy hollow sub implosion
    snap = fft_bandpass(rng.standard_normal(n), lo=900, hi=7200, slope_oct=0.45) * np.exp(-t / 0.011) * _smooth_onset(t, 0.001)
    bt = np.maximum(0.0, t - 0.022)
    bon = (t >= 0.022).astype(np.float64)
    sub = bon * _pitched_thump(bt, 128.0, 34.0, 0.18, 0.115, attack_s=0.003, second_harm=0.16)
    hollow = bon * modal_bell(bt, 164.81, [(1.0, 0.65, 0.20), (1.414, 0.35, 0.15), (2.12, 0.20, 0.11)],
                              strike_ms=2.5, pitch_bend=-0.04, detune_cents=6.5)
    air = stft_filter(colored_noise(n, rng, -3.2), lerp_curve(t, [(0.0, 1600), (0.04, 420), (0.20, 820), (0.40, 220)]),
                      bw_oct=1.0, n_fft=512, hop=128) * adsr(t, 0.003, 0.15, 0.04, 0.11) * _void_dip(t, 0.020, 0.008, depth=0.65)

    mix = 0.50 * snap + 1.0 * sub + 0.34 * hollow + 0.52 * air
    mix = fft_peaking(mix, 62.0, 2.2, q=1.0)
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.34, t60_low=0.30, t60_mid=0.24, t60_high=0.15, pre_hp=45.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.055)


# --- TIER UNDERTONES (+2) ---
def synth_el_sigil_chime() -> np.ndarray:
    """~0.55s: crisp arcane harmonic ring."""
    rng = make_rng("el_sigil_chime")
    dur = 0.55
    t = time_axis(dur)
    n = len(t)

    partials = [(1.0, 0.85, 0.28), (2.0, 0.30, 0.20), (2.756, 0.22, 0.16), (4.01, 0.10, 0.11)]
    mix = np.zeros(n, dtype=np.float64)
    for onset, freq, gain in [(0.00, 587.33, 0.56), (0.028, 880.00, 0.44), (0.058, 1318.51, 0.28)]:
        lt = np.maximum(0.0, t - onset)
        mix += gain * (t >= onset) * modal_bell(lt, freq, partials, strike_ms=1.8, detune_cents=3.0)
    spark = fft_bandpass(colored_noise(n, rng, -1.2), lo=2600, hi=8500, slope_oct=0.5) * np.exp(-t / 0.05) * _smooth_onset(t, 0.002)
    mix += 0.16 * spark
    mix = fft_peaking(mix, 3600.0, -1.8, q=1.5)
    mix = _room_tail(mix, rng, wet=0.24, dur_s=0.40, t60_low=0.22, t60_mid=0.30, t60_high=0.24, pre_hp=220.0)
    return soft_master(mix, drive=1.18, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.085)


def synth_el_ritual_undertone() -> np.ndarray:
    """~0.90s: deep resonant bass ritual swell."""
    rng = make_rng("el_ritual_undertone")
    dur = 0.90
    t = time_axis(dur)
    n = len(t)

    env = lerp_curve(t, [(0.0, 0.0), (0.18, 0.72), (0.36, 1.0), (0.62, 0.58), (0.90, 0.0)])
    # Smooth envelope corner rounding
    env = fft_bandpass(np.concatenate([np.zeros(256), env, np.zeros(256)]), lo=None, hi=7.0, slope_oct=0.5)[256:-256]
    env = np.clip(env / (np.max(env) + 1e-12), 0.0, 1.0)

    drone = np.zeros(n, dtype=np.float64)
    for freq, amp in [(73.42, 0.78), (110.0, 0.56), (146.83, 0.34), (174.61, 0.18)]:  # D2-A2-D3-F3
        ph = phase_from_freq(freq * (1.0 + 0.003 * np.sin(2.0 * np.pi * 2.2 * t)), n)
        drone += amp * (0.76 * np.sin(ph) + 0.24 * bandlimited_saw(ph, freq, 8, rolloff=0.85))
    drone = fft_bandpass(drone, lo=42.0, hi=900.0, slope_oct=0.6)
    breath = stft_filter(colored_noise(n, rng, -3.8), lerp_curve(t, [(0.0, 110), (0.35, 380), (0.90, 120)]),
                         bw_oct=1.2, n_fft=1024, hop=256)

    mix = (0.88 * drone + 0.32 * breath) * env
    mix = fft_peaking(mix, 78.0, 2.5, q=0.9)
    mix = _room_tail(mix, rng, wet=0.28, dur_s=0.60, t60_low=0.52, t60_mid=0.38, t60_high=0.22, pre_hp=42.0)
    return soft_master(mix, drive=1.35, target_peak_db=-1.0, fade_in_s=0.030, fade_out_s=0.110)


# =============================================================================
# 4C. REACTIONS (+10)
# =============================================================================


def synth_rx_fire() -> np.ndarray:
    """~0.40s: snappy thermal flare."""
    rng = make_rng("rx_fire")
    dur = 0.40
    t = time_axis(dur)
    n = len(t)

    puff = _pitched_thump(t, 220.0, 62.0, 0.11, 0.06, attack_s=0.0025, second_harm=0.22)
    flare = stft_filter(colored_noise(n, rng, -2.0), lerp_curve(t, [(0.0, 520), (0.06, 2600), (0.20, 1100), (0.40, 380)]),
                        bw_oct=1.15, n_fft=512, hop=128) * adsr(t, 0.003, 0.13, 0.05, 0.10)
    embers = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 650), (0.08, 420), (0.24, 90), (0.40, 15)]),
                            amp_env=np.exp(-t / 0.14), spike_ms=1.6, lo=1700, hi=9000)

    mix = 0.72 * puff + 0.90 * flare + 0.45 * embers
    mix = fft_shelf(mix, 7400.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.26, t60_low=0.18, t60_mid=0.16, t60_high=0.12)
    return soft_master(mix, drive=1.70, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.048)


def synth_rx_water_steam() -> np.ndarray:
    """~0.48s: pressurized scalding steam hiss."""
    rng = make_rng("rx_water_steam")
    dur = 0.48
    t = time_axis(dur)
    n = len(t)

    valve = _pitched_thump(t, 280.0, 92.0, 0.07, 0.038, attack_s=0.002, second_harm=0.14)
    steam_fc = lerp_curve(t, [(0.0, 2200), (0.07, 4400), (0.24, 3200), (0.48, 1750)])
    steam = stft_filter(colored_noise(n, rng, -1.0), steam_fc, bw_oct=1.25, n_fft=512, hop=128)
    steam *= adsr(t, 0.008, 0.22, 0.14, 0.16)
    boil = _hydro_resonator(n, rng, lerp_curve(t, [(0.0, 900), (0.14, 1550), (0.48, 650)]),
                            bw_oct=0.58, q_boost=0.65, slope_db=-2.0) * adsr(t, 0.006, 0.18, 0.06, 0.14)

    mix = 0.45 * valve + 0.85 * steam + 0.42 * boil
    mix = fft_peaking(mix, 4200.0, -2.5, q=1.2)
    mix = fft_shelf(mix, 8200.0, -3.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.28, t60_low=0.16, t60_mid=0.18, t60_high=0.16, pre_hp=240.0)
    return soft_master(mix, drive=1.45, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.060)


def synth_rx_ice() -> np.ndarray:
    """~0.42s: crystalline flash-freeze & shatter chime."""
    rng = make_rng("rx_ice")
    dur = 0.42
    t = time_axis(dur)
    n = len(t)

    zip_f = exp_sweep(t, 920.0, 3400.0, 0.09)
    freeze_zip = np.sin(phase_from_freq(zip_f, n)) * np.exp(-t / 0.045) * _smooth_onset(t, 0.002)
    st = np.maximum(0.0, t - 0.058)
    son = (t >= 0.058).astype(np.float64)
    snap = son * fft_bandpass(rng.standard_normal(n), lo=1800, hi=10800, slope_oct=0.45) * np.exp(-st / 0.015) * _smooth_onset(st, 0.001)
    shards = _ice_shards(n, rng, start_s=0.055, dur_s=0.30, count=24, f_lo=1900.0, f_hi=8400.0,
                         decay_range=(0.016, 0.085), bias=1.7)
    chime = son * modal_bell(st, 1318.51, [(1.0, 0.60, 0.20), (1.498, 0.34, 0.16), (2.41, 0.20, 0.11)],
                             strike_ms=1.4, detune_cents=5.0)

    mix = 0.42 * freeze_zip + 0.48 * snap + 0.74 * shards + 0.56 * chime
    mix = fft_shelf(mix, 8800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.20, dur_s=0.32, t60_low=0.18, t60_mid=0.24, t60_high=0.22, pre_hp=280.0)
    return soft_master(mix, drive=1.75, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.050)


def synth_rx_lightning() -> np.ndarray:
    """~0.38s: sharp electric snap & quick arc tail."""
    rng = make_rng("rx_lightning")
    dur = 0.38
    t = time_axis(dur)
    n = len(t)

    snap = fft_bandpass(rng.standard_normal(n), lo=1600, hi=11200, slope_oct=0.45) * np.exp(-t / 0.013) * _smooth_onset(t, 0.001)
    pop = _pitched_thump(t, 200.0, 58.0, 0.11, 0.052, attack_s=0.002, second_harm=0.20)
    arc_f = exp_sweep(t, 1850.0, 290.0, 0.22)
    arc = np.sin(phase_from_freq(arc_f, n) + 1.5 * np.exp(-t / 0.07) * np.sin(phase_from_freq(arc_f * 1.88, n)))
    arc = fft_bandpass(arc, lo=220, hi=6800, slope_oct=0.5) * np.exp(-t / 0.09) * _smooth_onset(t, 0.0015)
    sparks = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1400), (0.06, 620), (0.24, 120), (0.38, 18)]),
                            amp_env=adsr(t, 0.001, 0.13, 0.04, 0.09), spike_ms=1.7, lo=1800, hi=10200)

    mix = 0.54 * snap + 0.76 * pop + 0.56 * arc + 0.68 * sparks
    mix = fft_shelf(mix, 8500.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.15, dur_s=0.24, t60_low=0.16, t60_mid=0.15, t60_high=0.13)
    return soft_master(mix, drive=2.10, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.044)


def synth_rx_earth() -> np.ndarray:
    """~0.48s: heavy stone crunch & collapse (zero squishy slime!)."""
    rng = make_rng("rx_earth")
    dur = 0.48
    t = time_axis(dur)
    n = len(t)

    slab = _pitched_thump(t, 142.0, 38.0, 0.18, 0.095, attack_s=0.0025, second_harm=0.24)
    crack = fft_bandpass(rng.standard_normal(n), lo=450, hi=5600, slope_oct=0.45) * np.exp(-t / 0.022) * _smooth_onset(t, 0.0015)
    grind = fft_bandpass(colored_noise(n, rng, -3.4), lo=120, hi=1400, slope_oct=0.5) * adsr(t, 0.004, 0.15, 0.05, 0.12)
    debris = stone_debris_tail(n, rng, start_s=0.015, dur_s=0.40, count=34, lo_fc=280, hi_fc=3000)

    mix = 0.96 * slab + 0.64 * crack + 0.56 * grind + 0.68 * debris
    mix = fft_peaking(mix, 72.0, 2.2, q=1.0)
    mix = _room_tail(mix, rng, wet=0.19, dur_s=0.34, t60_low=0.28, t60_mid=0.20, t60_high=0.13, pre_hp=48.0)
    return soft_master(mix, drive=1.80, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.052)


def synth_rx_wind() -> np.ndarray:
    """~0.38s: quick whistling razor gale sweep."""
    rng = make_rng("rx_wind")
    dur = 0.38
    t = time_axis(dur)
    n = len(t)

    apex = 0.105
    bell = np.exp(-0.5 * ((t - apex) / 0.056) ** 2)
    env = np.where(t < apex, np.power(np.clip(t / apex, 0.0, 1.0), 1.15), np.exp(-(t - apex) / 0.105))
    fc = lerp_curve(t, [(0.0, 480), (0.10, 3100), (0.24, 1280), (0.38, 480)])
    gust = stft_filter(colored_noise(n, rng, -1.7), fc, bw_oct=0.66, n_fft=512, hop=128, q_boost=0.90)
    gust = comb_flanger(gust, 0.42 + 1.25 * (1.0 - bell), feedback=0.34, mix=0.46)
    whistle = np.sin(phase_from_freq(lerp_curve(t, [(0.0, 820), (0.11, 1850), (0.38, 760)]), n)) * (bell ** 1.4)

    mix = (0.95 * gust + 0.15 * whistle) * env
    mix = fft_shelf(mix, 7800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.24, t60_low=0.15, t60_mid=0.17, t60_high=0.15, pre_hp=200.0)
    return soft_master(mix, drive=1.45, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.044)


def synth_rx_nature() -> np.ndarray:
    """~0.42s: crisp blooming chime & spore pop."""
    rng = make_rng("rx_nature")
    dur = 0.42
    t = time_axis(dur)
    n = len(t)

    pop_f = lerp_curve(t, [(0.0, 220.0), (0.016, 420.0), (0.065, 180.0), (0.42, 125.0)])
    pop = np.sin(phase_from_freq(pop_f, n)) * np.exp(-t / 0.044) * _smooth_onset(t, 0.002)
    rustle = fft_bandpass(colored_noise(n, rng, -1.5), lo=1400, hi=6000, slope_oct=0.55) * np.exp(-t / 0.085) * _smooth_onset(t, 0.003)
    chime = np.zeros(n, dtype=np.float64)
    for onset, freq, gain in [(0.02, 587.33, 0.40), (0.065, 739.99, 0.36), (0.115, 1174.66, 0.32)]:
        lt = np.maximum(0.0, t - onset)
        chime += gain * (t >= onset) * _harp_pluck(lt, freq, decay_s=0.20, brightness=0.68)

    mix = 0.66 * pop + 0.45 * rustle + 0.62 * chime
    mix = fft_shelf(mix, 7600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.28, t60_low=0.16, t60_mid=0.22, t60_high=0.18, pre_hp=180.0)
    return soft_master(mix, drive=1.25, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.055)


def synth_rx_light() -> np.ndarray:
    """~0.46s: clean celestial prism chime."""
    rng = make_rng("rx_light")
    dur = 0.46
    t = time_axis(dur)
    n = len(t)

    partials = [(1.0, 0.85, 0.24), (2.0, 0.28, 0.17), (3.005, 0.15, 0.12)]
    chime = np.zeros(n, dtype=np.float64)
    # Refracted prism arpeggio (F#5-A5-C#6-E6)
    for onset, freq, gain in [(0.000, 739.99, 0.42), (0.032, 880.00, 0.38), (0.064, 1108.73, 0.34), (0.098, 1318.51, 0.28)]:
        lt = np.maximum(0.0, t - onset)
        chime += gain * (t >= onset) * modal_bell(lt, freq, partials, strike_ms=1.6, detune_cents=3.2)
    glint = fft_bandpass(colored_noise(n, rng, -1.2), lo=2600, hi=8500, slope_oct=0.55) * np.exp(-t / 0.065) * _smooth_onset(t, 0.002)
    body = _pitched_thump(t, 320.0, 120.0, 0.08, 0.038, attack_s=0.002, second_harm=0.08)

    mix = 0.85 * chime + 0.20 * glint + 0.25 * body
    mix = fft_peaking(mix, 3600.0, -2.0, q=1.5)
    mix = fft_shelf(mix, 8800.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.34, t60_low=0.18, t60_mid=0.26, t60_high=0.22, pre_hp=240.0)
    return soft_master(mix, drive=1.20, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.065)


def synth_rx_darkness() -> np.ndarray:
    """~0.48s: dark void tear & subtle sub drop."""
    rng = make_rng("rx_darkness")
    dur = 0.48
    t = time_axis(dur)
    n = len(t)

    tear_fc = lerp_curve(t, [(0.0, 2100), (0.08, 1050), (0.28, 320), (0.48, 140)])
    tear = stft_filter(colored_noise(n, rng, -2.8), tear_fc, bw_oct=0.88, n_fft=512, hop=128, q_boost=0.58)
    tear = comb_flanger(tear, 0.9 + 2.0 * (t / dur), feedback=0.36, mix=0.45) * adsr(t, 0.004, 0.18, 0.06, 0.13)
    sub = _pitched_thump(t, 134.0, 36.0, 0.22, 0.13, attack_s=0.004, second_harm=0.14)
    hollow = modal_bell(t, 185.0, [(1.0, 0.50, 0.20), (1.414, 0.28, 0.15)], strike_ms=2.5, pitch_bend=-0.04, detune_cents=6.0)

    mix = 0.72 * tear + 0.85 * sub + 0.30 * hollow
    mix = fft_peaking(mix, 64.0, 2.0, q=1.0)
    mix = _room_tail(mix, rng, wet=0.22, dur_s=0.36, t60_low=0.30, t60_mid=0.24, t60_high=0.15, pre_hp=45.0)
    return soft_master(mix, drive=1.65, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.062)


def synth_rx_eclipse() -> np.ndarray:
    """~0.68s: marquee Light+Darkness polarity shockwave."""
    rng = make_rng("rx_eclipse")
    dur = 0.68
    t = time_axis(dur)
    n = len(t)

    # Phase 1 (0.00..0.24s): radiant celestial chime bloom rushing into polarity convergence
    p1_env = adsr(t, 0.004, 0.14, 0.25, 0.10) * np.where(t <= 0.24, 1.0, np.exp(-(t - 0.24) / 0.07))
    cel_partials = [(1.0, 0.80, 0.30), (1.498, 0.45, 0.24), (2.0, 0.32, 0.20), (3.0, 0.16, 0.14)]
    celestial = (0.55 * modal_bell(t, 587.33, cel_partials, strike_ms=2.0, detune_cents=3.5)
                 + 0.45 * modal_bell(np.maximum(0.0, t - 0.025), 880.0, cel_partials, strike_ms=2.0, detune_cents=4.0) * (t >= 0.025))
    celestial *= _void_dip(t, 0.225, 0.018, depth=0.78)
    halo = stft_filter(colored_noise(n, rng, -1.4), lerp_curve(t, [(0.0, 3800), (0.20, 1200), (0.26, 2600), (0.68, 260)]),
                       bw_oct=0.95, n_fft=1024, hop=128, q_boost=0.55) * (0.45 + 0.55 * p1_env)

    # Phase 2 (0.235s..0.68s): polarity flip collapse into deep sub-bass void shockwave
    ct = np.maximum(0.0, t - 0.235)
    con = (t >= 0.235).astype(np.float64)
    crack = con * fft_bandpass(rng.standard_normal(n), lo=800, hi=9500, slope_oct=0.45) * np.exp(-ct / 0.020) * _smooth_onset(ct, 0.0015)
    sub_f = lerp_curve(ct, [(0.0, 165.0), (0.055, 58.0), (0.20, 33.0), (0.45, 25.0)])
    void_drop = con * (0.95 * np.sin(phase_from_freq(sub_f, n))
                       + 0.28 * np.sin(phase_from_freq(sub_f * 1.99, n)) * np.exp(-ct / 0.12))
    void_drop *= np.exp(-ct / 0.23) * _smooth_onset(ct, 0.003)

    # Eerie bi-polar echo tail (low void ring + distant inverted golden overtone)
    bipolar = con * modal_bell(ct, 220.0, [(1.0, 0.55, 0.30), (1.414, 0.28, 0.22), (2.67, 0.20, 0.18)],
                               strike_ms=3.0, pitch_bend=-0.05, detune_cents=7.0)
    shock_air = con * stft_filter(colored_noise(n, rng, -3.0), exp_sweep(ct, 2200.0, 210.0, 0.44),
                                  bw_oct=1.1, n_fft=1024, hop=128) * np.exp(-ct / 0.19)

    mix = 0.68 * celestial + 0.30 * halo + 0.56 * crack + 1.08 * void_drop + 0.36 * bipolar + 0.54 * shock_air
    mix = fft_peaking(mix, 60.0, 2.4, q=0.95)
    mix = fft_peaking(mix, 3600.0, -1.8, q=1.5)
    mix = fft_shelf(mix, 8600.0, -2.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.26, dur_s=0.52, t60_low=0.45, t60_mid=0.38, t60_high=0.26, pre_hp=44.0)
    return soft_master(mix, drive=1.70, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.085)


# =============================================================================
# 4D. HAZARDS (+6)
# =============================================================================


def synth_hz_bloom_core() -> np.ndarray:
    """~0.34s: soft botanical air-pop & gentle shimmer."""
    rng = make_rng("hz_bloom_core")
    dur = 0.34
    t = time_axis(dur)
    n = len(t)

    pop_f = lerp_curve(t, [(0.0, 190.0), (0.018, 355.0), (0.075, 160.0), (0.34, 118.0)])
    pop = np.sin(phase_from_freq(pop_f, n)) * np.exp(-t / 0.052) * _smooth_onset(t, 0.003)
    petal = fft_bandpass(colored_noise(n, rng, -1.8), lo=900, hi=4600, slope_oct=0.55) * np.exp(-t / 0.08) * _smooth_onset(t, 0.004)
    shimmer = 0.42 * _harp_pluck(np.maximum(0.0, t - 0.018), 659.25, 0.19, 0.55) * (t >= 0.018)
    shimmer += 0.28 * _harp_pluck(np.maximum(0.0, t - 0.050), 987.77, 0.16, 0.5) * (t >= 0.050)

    mix = 0.72 * pop + 0.52 * petal + 0.55 * shimmer
    mix = fft_shelf(mix, 7000.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.22, t60_low=0.15, t60_mid=0.18, t60_high=0.14, pre_hp=180.0)
    return soft_master(mix, drive=1.25, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.050)


def synth_hz_storm_cell() -> np.ndarray:
    """~0.40s: compact electric crack + faint thunder bed."""
    rng = make_rng("hz_storm_cell")
    dur = 0.40
    t = time_axis(dur)
    n = len(t)

    crack = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 950), (0.04, 380), (0.18, 60), (0.40, 10)]),
                           amp_env=np.exp(-t / 0.085), spike_ms=1.6, lo=1700, hi=9500)
    snap = fft_bandpass(rng.standard_normal(n), lo=1400, hi=9200, slope_oct=0.45) * np.exp(-t / 0.012) * _smooth_onset(t, 0.001)
    thunder = fft_bandpass(colored_noise(n, rng, -4.6), lo=45, hi=260, slope_oct=0.55) * adsr(t, 0.012, 0.18, 0.04, 0.12)
    thump = _pitched_thump(t, 130.0, 44.0, 0.16, 0.085, attack_s=0.004, second_harm=0.12)

    mix = 0.72 * crack + 0.46 * snap + 0.70 * thunder + 0.56 * thump
    mix = fft_shelf(mix, 7800.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.18, dur_s=0.28, t60_low=0.24, t60_mid=0.18, t60_high=0.12, pre_hp=65.0)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.003, fade_out_s=0.055, hp_hz=32.0)


def synth_hz_magma_puddle() -> np.ndarray:
    """~0.36s: molten heavy bubble pop & warm sizzle."""
    rng = make_rng("hz_magma_puddle")
    dur = 0.36
    t = time_axis(dur)
    n = len(t)

    # Thick viscous magma bubble pop (weighted low-mid, warm & menacing, never cartoon bloop)
    bf = lerp_curve(t, [(0.0, 96.0), (0.048, 228.0), (0.072, 132.0), (0.36, 72.0)])
    bub_env = adsr(t, 0.006, 0.065, 0.02, 0.07)
    bubble = (0.78 * np.sin(phase_from_freq(bf, n)) + 0.24 * np.sin(phase_from_freq(bf * 2.0, n))) * bub_env
    st = np.maximum(0.0, t - 0.044)
    son = (t >= 0.044).astype(np.float64)
    sizzle = son * fft_bandpass(colored_noise(n, rng, -1.6), lo=1300, hi=6800, slope_oct=0.5) * adsr(st, 0.004, 0.13, 0.04, 0.10)
    ember = son * sparse_crackle(n, rng, lerp_curve(st, [(0.0, 420), (0.12, 120), (0.32, 20)]),
                                 amp_env=np.exp(-st / 0.12), spike_ms=1.7, lo=1600, hi=7800)

    mix = 0.88 * bubble + 0.62 * sizzle + 0.42 * ember
    mix = fft_peaking(mix, 135.0, 1.8, q=1.0)
    mix = fft_shelf(mix, 7000.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.22, t60_low=0.16, t60_mid=0.14, t60_high=0.10)
    return soft_master(mix, drive=1.55, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.050)


def synth_hz_vapor_cloud() -> np.ndarray:
    """~0.36s: soft wet steam hiss (velvety, low fatigue)."""
    rng = make_rng("hz_vapor_cloud")
    dur = 0.36
    t = time_axis(dur)
    n = len(t)

    fc = lerp_curve(t, [(0.0, 1500), (0.09, 2850), (0.36, 1250)])
    steam = stft_filter(colored_noise(n, rng, -1.8), fc, bw_oct=1.2, n_fft=512, hop=128)
    steam *= adsr(t, 0.018, 0.14, 0.10, 0.13)
    damp = _hydro_resonator(n, rng, lerp_curve(t, [(0.0, 620), (0.10, 1180), (0.36, 480)]),
                            bw_oct=0.65, q_boost=0.5, slope_db=-2.6) * adsr(t, 0.015, 0.13, 0.06, 0.12)

    mix = 0.78 * steam + 0.52 * damp
    mix = fft_peaking(mix, 4200.0, -2.5, q=1.2)
    mix = fft_shelf(mix, 6800.0, -3.5, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.22, t60_low=0.14, t60_mid=0.16, t60_high=0.14, pre_hp=220.0)
    return soft_master(mix, drive=1.25, target_peak_db=-1.0, fade_in_s=0.008, fade_out_s=0.060)


def synth_hz_frost_spore() -> np.ndarray:
    """~0.34s: delicate snow crunch & faint crystal chime."""
    rng = make_rng("hz_frost_spore")
    dur = 0.34
    t = time_axis(dur)
    n = len(t)

    # Powdery snow crunch (soft rapid high-mid noise micro-grains)
    crunch = np.zeros(n, dtype=np.float64)
    for _ in range(28):
        u = rng.random() ** 1.3
        ts = 0.005 + u * 0.16
        gl = rng.uniform(0.010, 0.032)
        gt = time_axis(gl)
        grain = fft_bandpass(rng.standard_normal(len(gt)), lo=950, hi=5400, slope_oct=0.5)
        grain *= np.exp(-gt / rng.uniform(0.004, 0.011)) * _smooth_onset(gt, 0.002)
        add_at(crunch, grain, ts, gain=(1.0 - 0.45 * u) * rng.uniform(0.28, 0.65))
    chime = modal_bell(np.maximum(0.0, t - 0.03), 1567.98, [(1.0, 0.55, 0.16), (2.41, 0.25, 0.10)],
                       strike_ms=1.8, detune_cents=4.5) * (t >= 0.03)
    puff = _pitched_thump(t, 240.0, 96.0, 0.08, 0.04, attack_s=0.004, second_harm=0.08)

    mix = 0.85 * crunch + 0.34 * chime + 0.36 * puff
    mix = fft_shelf(mix, 7600.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.16, dur_s=0.22, t60_low=0.14, t60_mid=0.18, t60_high=0.16, pre_hp=240.0)
    return soft_master(mix, drive=1.25, target_peak_db=-1.0, fade_in_s=0.004, fade_out_s=0.050)


def synth_hz_spore_battery() -> np.ndarray:
    """~0.34s: tight static spark pop & subtle dry rustle."""
    rng = make_rng("hz_spore_battery")
    dur = 0.34
    t = time_axis(dur)
    n = len(t)

    pop = _pitched_thump(t, 250.0, 74.0, 0.08, 0.042, attack_s=0.002, second_harm=0.18)
    spark = sparse_crackle(n, rng, lerp_curve(t, [(0.0, 1100), (0.04, 420), (0.18, 80), (0.34, 15)]),
                           amp_env=np.exp(-t / 0.075), spike_ms=1.4, lo=2000, hi=9600)
    rustle = fft_bandpass(colored_noise(n, rng, -1.2), lo=1600, hi=6400, slope_oct=0.5) * (0.55 + 0.45 * np.sin(2.0 * np.pi * 24.0 * t)) * adsr(t, 0.004, 0.11, 0.04, 0.09)
    zap = np.sin(phase_from_freq(exp_sweep(t, 1650.0, 540.0, 0.11), n)) * np.exp(-t / 0.042) * _smooth_onset(t, 0.0015)

    mix = 0.72 * pop + 0.62 * spark + 0.68 * rustle + 0.30 * zap
    mix = fft_shelf(mix, 8200.0, -3.0, mode="high")
    mix = _room_tail(mix, rng, wet=0.14, dur_s=0.22, t60_low=0.14, t60_mid=0.15, t60_high=0.13, pre_hp=180.0)
    return soft_master(mix, drive=1.80, target_peak_db=-1.0, fade_in_s=0.002, fade_out_s=0.044)


# =============================================================================
# Manifest
# =============================================================================


@dataclass(frozen=True)
class SoundSpec:
    rel_path: str
    const_name: str
    subtitle: str
    synth_fn: Callable[[], np.ndarray]


MANIFEST: List[SoundSpec] = [
    # Zero Sabers (6)
    SoundSpec("saber/saber_ignite.ogg", "SABER_IGNITE", "Saber ignites", synth_saber_ignite),
    SoundSpec("saber/saber_swing_z.ogg", "SABER_SWING_Z", "Z-Saber slashes", synth_saber_swing_z),
    SoundSpec("saber/saber_swing_zx.ogg", "SABER_SWING_ZX", "ZX-Saber rends the air", synth_saber_swing_zx),
    SoundSpec("saber/saber_hit_z.ogg", "SABER_HIT_Z", "Plasma blade slices", synth_saber_hit_z),
    SoundSpec("saber/saber_hit_zx.ogg", "SABER_HIT_ZX", "Void blade tears", synth_saber_hit_zx),
    SoundSpec("saber/saber_crit.ogg", "SABER_CRIT", "Critical saber strike", synth_saber_crit),
    # Warden Dragon (11)
    SoundSpec("warden_dragon/roar_phase.ogg", "WD_ROAR_PHASE", "Warden Dragon roars", synth_wd_roar_phase),
    SoundSpec("warden_dragon/sonic_charge.ogg", "WD_SONIC_CHARGE", "Warden Dragon draws a sonic charge", synth_wd_sonic_charge),
    SoundSpec("warden_dragon/sonic_blast.ogg", "WD_SONIC_BLAST", "Warden Dragon unleashes a sonic blast", synth_wd_sonic_blast),
    SoundSpec("warden_dragon/breath_loop.ogg", "WD_BREATH", "Warden Dragon breathes subterranean fire", synth_wd_breath_loop),
    SoundSpec("warden_dragon/claw_swipe.ogg", "WD_CLAW_SWIPE", "Warden Dragon swipes", synth_wd_claw_swipe),
    SoundSpec("warden_dragon/heavy_slam.ogg", "WD_HEAVY_SLAM", "Warden Dragon slams the ground", synth_wd_heavy_slam),
    SoundSpec("warden_dragon/world_break_charge.ogg", "WD_WORLD_BREAK_CHARGE", "The depths tremble violently", synth_wd_world_break_charge),
    SoundSpec("warden_dragon/world_break_impact.ogg", "WD_WORLD_BREAK_IMPACT", "The arena fractures", synth_wd_world_break_impact),
    SoundSpec("warden_dragon/step_heavy.ogg", "WD_STEP_HEAVY", "Heavy footsteps echo", synth_wd_step_heavy),
    SoundSpec("warden_dragon/hurt_roar.ogg", "WD_HURT", "Warden Dragon snarls", synth_wd_hurt_roar),
    SoundSpec("warden_dragon/death_collapse.ogg", "WD_DEATH", "Warden Dragon collapses", synth_wd_death_collapse),
    # Warden Depths (4)
    SoundSpec("depths/depths_awaken.ogg", "DEPTHS_AWAKEN", "The Warden Depths awaken", synth_depths_awaken),
    SoundSpec("depths/seal_shatter.ogg", "DEPTHS_SEAL_SHATTER", "Ancient seal shatters", synth_depths_seal_shatter),
    SoundSpec("depths/room_clear.ogg", "DEPTHS_ROOM_CLEAR", "Chamber cleared", synth_depths_room_clear),
    SoundSpec("depths/arena_enter.ogg", "DEPTHS_ARENA_ENTER", "A dread presence looms", synth_depths_arena_enter),
]

ELEMENT_MANIFEST: List[SoundSpec] = [
    # Saber expansion (2)
    SoundSpec("saber/saber_cleave_z.ogg", "SABER_CLEAVE_Z", "Emerald crescent cleaves", synth_saber_cleave_z),
    SoundSpec("saber/saber_rupture_zx.ogg", "SABER_RUPTURE_ZX", "Reality ruptures in obsidian void", synth_saber_rupture_zx),
    # Elements (9 x 3 = 27)
    SoundSpec("element/fire_charge.ogg", "EL_FIRE_CHARGE", "Flames gather", synth_el_fire_charge),
    SoundSpec("element/fire_release.ogg", "EL_FIRE_RELEASE", "Flames surge", synth_el_fire_release),
    SoundSpec("element/fire_impact.ogg", "EL_FIRE_IMPACT", "Flame sears", synth_el_fire_impact),
    SoundSpec("element/water_charge.ogg", "EL_WATER_CHARGE", "Tides coalesce", synth_el_water_charge),
    SoundSpec("element/water_release.ogg", "EL_WATER_RELEASE", "Hydro surge erupts", synth_el_water_release),
    SoundSpec("element/water_impact.ogg", "EL_WATER_IMPACT", "Current crashes", synth_el_water_impact),
    SoundSpec("element/ice_charge.ogg", "EL_ICE_CHARGE", "Frost crystallizes", synth_el_ice_charge),
    SoundSpec("element/ice_release.ogg", "EL_ICE_RELEASE", "Glacial lance snaps", synth_el_ice_release),
    SoundSpec("element/ice_impact.ogg", "EL_ICE_IMPACT", "Ice shatters", synth_el_ice_impact),
    SoundSpec("element/lightning_charge.ogg", "EL_LIGHTNING_CHARGE", "Arc builds", synth_el_lightning_charge),
    SoundSpec("element/lightning_release.ogg", "EL_LIGHTNING_RELEASE", "Lightning discharges", synth_el_lightning_release),
    SoundSpec("element/lightning_impact.ogg", "EL_LIGHTNING_IMPACT", "Electric arc cracks", synth_el_lightning_impact),
    SoundSpec("element/earth_charge.ogg", "EL_EARTH_CHARGE", "Stone trembles", synth_el_earth_charge),
    SoundSpec("element/earth_release.ogg", "EL_EARTH_RELEASE", "Basalt erupts", synth_el_earth_release),
    SoundSpec("element/earth_impact.ogg", "EL_EARTH_IMPACT", "Stone fractures", synth_el_earth_impact),
    SoundSpec("element/wind_charge.ogg", "EL_WIND_CHARGE", "Gale spirals", synth_el_wind_charge),
    SoundSpec("element/wind_release.ogg", "EL_WIND_RELEASE", "Wind shears", synth_el_wind_release),
    SoundSpec("element/wind_impact.ogg", "EL_WIND_IMPACT", "Compressed air thumps", synth_el_wind_impact),
    SoundSpec("element/nature_charge.ogg", "EL_NATURE_CHARGE", "Flora awakens", synth_el_nature_charge),
    SoundSpec("element/nature_release.ogg", "EL_NATURE_RELEASE", "Vine whips", synth_el_nature_release),
    SoundSpec("element/nature_impact.ogg", "EL_NATURE_IMPACT", "Spore bursts", synth_el_nature_impact),
    SoundSpec("element/light_charge.ogg", "EL_LIGHT_CHARGE", "Radiance gathers", synth_el_light_charge),
    SoundSpec("element/light_release.ogg", "EL_LIGHT_RELEASE", "Radiant beam chimes", synth_el_light_release),
    SoundSpec("element/light_impact.ogg", "EL_LIGHT_IMPACT", "Golden light rings", synth_el_light_impact),
    SoundSpec("element/darkness_charge.ogg", "EL_DARKNESS_CHARGE", "Shadows draw inward", synth_el_darkness_charge),
    SoundSpec("element/darkness_release.ogg", "EL_DARKNESS_RELEASE", "Shadow tears", synth_el_darkness_release),
    SoundSpec("element/darkness_impact.ogg", "EL_DARKNESS_IMPACT", "Void implodes", synth_el_darkness_impact),
    # Tier undertones (2)
    SoundSpec("element/sigil_chime.ogg", "EL_SIGIL_CHIME", "Arcane sigil chimes", synth_el_sigil_chime),
    SoundSpec("element/ritual_undertone.ogg", "EL_RITUAL_UNDERTONE", "Ritual resonance swells", synth_el_ritual_undertone),
    # Reactions (10)
    SoundSpec("reaction/reaction_fire.ogg", "RX_FIRE", "Thermal reaction flares", synth_rx_fire),
    SoundSpec("reaction/reaction_water_steam.ogg", "RX_WATER_STEAM", "Steam hisses", synth_rx_water_steam),
    SoundSpec("reaction/reaction_ice.ogg", "RX_ICE", "Flash freeze shatters", synth_rx_ice),
    SoundSpec("reaction/reaction_lightning.ogg", "RX_LIGHTNING", "Arc reaction snaps", synth_rx_lightning),
    SoundSpec("reaction/reaction_earth.ogg", "RX_EARTH", "Stone crunches", synth_rx_earth),
    SoundSpec("reaction/reaction_wind.ogg", "RX_WIND", "Razor gale sweeps", synth_rx_wind),
    SoundSpec("reaction/reaction_nature.ogg", "RX_NATURE", "Bloom chimes", synth_rx_nature),
    SoundSpec("reaction/reaction_light.ogg", "RX_LIGHT", "Prism chimes", synth_rx_light),
    SoundSpec("reaction/reaction_darkness.ogg", "RX_DARKNESS", "Void tears", synth_rx_darkness),
    SoundSpec("reaction/reaction_eclipse.ogg", "RX_ECLIPSE", "Eclipse shockwave erupts", synth_rx_eclipse),
    # Hazards (6)
    SoundSpec("hazard/hazard_bloom_core.ogg", "HZ_BLOOM_CORE", "Bloom core pops", synth_hz_bloom_core),
    SoundSpec("hazard/hazard_storm_cell.ogg", "HZ_STORM_CELL", "Storm cell crackles", synth_hz_storm_cell),
    SoundSpec("hazard/hazard_magma_puddle.ogg", "HZ_MAGMA_PUDDLE", "Magma bubbles", synth_hz_magma_puddle),
    SoundSpec("hazard/hazard_vapor_cloud.ogg", "HZ_VAPOR_CLOUD", "Vapor hisses", synth_hz_vapor_cloud),
    SoundSpec("hazard/hazard_frost_spore.ogg", "HZ_FROST_SPORE", "Frost spore crunches", synth_hz_frost_spore),
    SoundSpec("hazard/hazard_spore_battery.ogg", "HZ_SPORE_BATTERY", "Spore battery sparks", synth_hz_spore_battery),
]


# =============================================================================
# Relic Voice Crystalline Chimes (10 optional files matching sounds.json)
# =============================================================================


def _synth_relic_voice_chime(seed_name: str, base_hz: float, ratios: List[float],
                             dur: float = 1.45, brightness: float = 0.5) -> np.ndarray:
    """Subtle resonant crystalline chime suitable for layering beneath relic voice events."""
    rng = make_rng(seed_name)
    t = time_axis(dur)
    partials = [
        (r, (0.72 if i == 0 else 0.42 * (brightness ** i)), 0.58 + 0.18 * (len(ratios) - i) / max(1, len(ratios)))
        for i, r in enumerate(ratios)
    ]
    chime = modal_bell(t, base_hz, partials, strike_ms=4.5, pitch_bend=0.008, detune_cents=4.5)
    # Faint breathy shimmer pad beneath the crystal bell
    pad_src = colored_noise(len(t), rng, -3.5)
    pad = fft_bandpass(pad_src, lo=max(120.0, base_hz * 0.7), hi=min(6200.0, base_hz * 5.0), slope_oct=0.55)
    pad *= adsr(t, 0.04, 0.42, 0.08, 0.45) * 0.16
    mix = chime + pad
    ir = make_cavern_ir(0.95, rng, t60_low=0.85, t60_mid=0.72, t60_high=0.42, predelay_ms=16.0, early_taps=9)
    mix = schroeder_reverb(mix, ir, wet=0.34, pre_hp=120.0, pre_lp=8500.0)
    return soft_master(mix, drive=1.15, target_peak_db=-1.0, fade_in_s=0.008, fade_out_s=0.14)


RELIC_VOICE_MANIFEST: List[SoundSpec] = [
    SoundSpec("relic/voice_first.ogg", "RELIC_VOICE_FIRST", "Relic awakens",
              lambda: _synth_relic_voice_chime("voice_first", 293.66, [1.0, 1.498, 2.0, 2.996], 1.75, 0.65)),
    SoundSpec("relic/voice_curious.ogg", "RELIC_VOICE_CURIOUS", "Relic murmurs curiously",
              lambda: _synth_relic_voice_chime("voice_curious", 392.00, [1.0, 1.26, 1.498, 2.245], 1.35, 0.72)),
    SoundSpec("relic/voice_ancient.ogg", "RELIC_VOICE_ANCIENT", "Relic resonates anciently",
              lambda: _synth_relic_voice_chime("voice_ancient", 220.00, [1.0, 1.498, 2.0, 2.667], 1.85, 0.52)),
    SoundSpec("relic/voice_warm.ogg", "RELIC_VOICE_WARM", "Relic hums warmly",
              lambda: _synth_relic_voice_chime("voice_warm", 329.63, [1.0, 1.25, 1.5, 2.0], 1.50, 0.62)),
    SoundSpec("relic/voice_dark.ogg", "RELIC_VOICE_DARK", "Relic tolls darkly",
              lambda: _synth_relic_voice_chime("voice_dark", 185.00, [1.0, 1.414, 1.888, 2.52], 1.70, 0.48)),
    SoundSpec("relic/voice_light.ogg", "RELIC_VOICE_LIGHT", "Relic gleams brightly",
              lambda: _synth_relic_voice_chime("voice_light", 523.25, [1.0, 1.25, 1.5, 2.0, 3.0], 1.40, 0.78)),
    SoundSpec("relic/voice_break.ogg", "RELIC_VOICE_BREAK", "Relic shatters in resonance",
              lambda: _synth_relic_voice_chime("voice_break", 261.63, [1.0, 1.498, 2.118, 2.828], 1.65, 0.75)),
    SoundSpec("relic/voice_death.ogg", "RELIC_VOICE_DEATH", "Relic mourns softly",
              lambda: _synth_relic_voice_chime("voice_death", 196.00, [1.0, 1.189, 1.498, 2.0], 1.85, 0.45)),
    SoundSpec("relic/voice_victory.ogg", "RELIC_VOICE_VICTORY", "Relic rings triumphant",
              lambda: _synth_relic_voice_chime("voice_victory", 440.00, [1.0, 1.25, 1.5, 2.0, 2.5], 1.55, 0.80)),
    SoundSpec("relic/voice_overload.ogg", "RELIC_VOICE_OVERLOAD", "Relic warns in dissonance",
              lambda: _synth_relic_voice_chime("voice_overload", 311.13, [1.0, 1.414, 1.782, 2.378], 1.35, 0.76)),
]


# =============================================================================
# Encoding, Verification & Spectrogram Audit
# =============================================================================


def write_wav16(path: Path, samples: np.ndarray, sr: int = SR) -> None:
    clipped = np.clip(samples, -1.0, 1.0)
    pcm = np.round(clipped * 32767.0).astype("<i2")
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sr)
        wf.writeframes(pcm.tobytes())


def encode_ogg_mono(wav_path: Path, ogg_path: Path) -> None:
    ogg_path.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
        "-i", str(wav_path),
        "-ac", "1",
        "-ar", str(SR),
        "-c:a", "libvorbis",
        "-q:a", "6",
        str(ogg_path),
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode != 0:
        raise RuntimeError(f"ffmpeg encode failed for {ogg_path}: {proc.stderr}")


def decode_ogg_to_f32(ogg_path: Path) -> np.ndarray:
    cmd = [
        "ffmpeg", "-hide_banner", "-loglevel", "error",
        "-i", str(ogg_path),
        "-f", "f32le",
        "-acodec", "pcm_f32le",
        "-ac", "1",
        "-ar", str(SR),
        "pipe:1",
    ]
    proc = subprocess.run(cmd, capture_output=True)
    if proc.returncode != 0:
        raise RuntimeError(f"ffmpeg decode failed for {ogg_path}: {proc.stderr.decode('utf-8', 'replace')}")
    return np.frombuffer(proc.stdout, dtype="<f4").astype(np.float64)


def probe_ogg(ogg_path: Path) -> dict:
    cmd = [
        "ffprobe", "-v", "error",
        "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,channels,sample_rate,duration",
        "-of", "json",
        str(ogg_path),
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode != 0:
        raise RuntimeError(f"ffprobe failed for {ogg_path}: {proc.stderr}")
    data = json.loads(proc.stdout)
    streams = data.get("streams", [])
    if not streams:
        raise RuntimeError(f"No audio stream found in {ogg_path}")
    return streams[0]


def dbfs(val: float) -> float:
    return 20.0 * math.log10(max(val, 1e-12))


def validate_rel_path(rel_path: str) -> None:
    if not re.fullmatch(r"[a-z0-9_/]+\.ogg", rel_path):
        raise ValueError(f"Invalid Minecraft resource path: {rel_path}")
    for part in rel_path.split("/"):
        if not re.fullmatch(r"[a-z0-9_.]+", part):
            raise ValueError(f"Invalid Minecraft path segment: {part}")


def _inferno_lut() -> np.ndarray:
    """256x3 uint8 perceptually readable studio spectrogram LUT."""
    stops = np.array([
        [0.00, 10, 12, 22],
        [0.18, 34, 18, 68],
        [0.40, 112, 30, 108],
        [0.62, 198, 64, 72],
        [0.82, 246, 152, 46],
        [1.00, 252, 248, 178],
    ], dtype=np.float64)
    idx = np.linspace(0.0, 1.0, 256)
    lut = np.zeros((256, 3), dtype=np.uint8)
    for c in range(3):
        lut[:, c] = np.clip(np.interp(idx, stops[:, 0], stops[:, c + 1]), 0, 255).astype(np.uint8)
    return lut


def render_spectrogram_grid(items: List[Tuple[dict, np.ndarray]], out_png: Path) -> None:
    """Render a crisp pure-numpy + PIL log-frequency spectrogram & waveform audit sheet."""
    from PIL import Image, ImageDraw, ImageFont

    out_png.parent.mkdir(parents=True, exist_ok=True)
    cols = 6
    rows = int(math.ceil((len(items) + 1) / cols))
    tile_w, tile_h = 390, 186
    header_h = 54
    pad = 10
    canvas_w = cols * tile_w + (cols + 1) * pad
    canvas_h = header_h + rows * tile_h + (rows + 1) * pad

    img = Image.new("RGB", (canvas_w, canvas_h), (14, 17, 23))
    draw = ImageDraw.Draw(img)
    try:
        font_title = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 19)
        font_label = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 12)
        font_small = ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 11)
    except OSError:
        font_title = font_label = font_small = ImageFont.load_default()

    draw.text(
        (pad + 4, 16),
        f"DUALITY AUDIO AUDIT  |  {len(items)} Mono 44.1 kHz Ogg Vorbis (-q:a 6)  |  Log Freq 40 Hz - 18 kHz  |  -80..0 dB",
        fill=(235, 240, 248),
        font=font_title,
    )

    lut = _inferno_lut()
    n_fft = 1024
    hop = 128
    win = np.hanning(n_fft)
    freqs = np.fft.rfftfreq(n_fft, 1.0 / SR)
    spec_w, spec_h = tile_w - 38, tile_h - 54
    f_lo, f_hi = 40.0, 18000.0
    log_edges = np.geomspace(f_lo, f_hi, spec_h)
    y_tick_freqs = [100.0, 1000.0, 10000.0]

    for i, (meta, sig) in enumerate(items):
        r = i // cols
        c = i % cols
        x0 = pad + c * (tile_w + pad)
        y0 = header_h + pad + r * (tile_h + pad)
        draw.rounded_rectangle([x0, y0, x0 + tile_w, y0 + tile_h], radius=5, fill=(22, 26, 35), outline=(48, 56, 72))

        # Compute STFT magnitude dB
        xp = np.pad(sig, (n_fft // 2, n_fft // 2))
        n_frames = max(1, (len(xp) - n_fft) // hop + 1)
        mag = np.zeros((len(freqs), n_frames), dtype=np.float64)
        for fi in range(n_frames):
            s = fi * hop
            seg = xp[s:s + n_fft] * win
            mag[:, fi] = np.abs(np.fft.rfft(seg)) / (np.sum(win) * 0.5)
        db = 20.0 * np.log10(np.maximum(mag, 1e-6))

        # Resample to (spec_h, spec_w) log-frequency grid (top = high freq)
        t_idx = np.linspace(0.0, n_frames - 1, spec_w)
        log_grid = np.zeros((spec_h, spec_w), dtype=np.float64)
        for ti, tx in enumerate(t_idx):
            lo_i = int(math.floor(tx))
            hi_i = min(n_frames - 1, lo_i + 1)
            frac = tx - lo_i
            col_db = db[:, lo_i] * (1.0 - frac) + db[:, hi_i] * frac
            log_grid[:, ti] = np.interp(log_edges, freqs, col_db)
        log_grid = np.flipud(log_grid)
        norm = np.clip((log_grid + 80.0) / 80.0, 0.0, 1.0)
        rgb = lut[(norm * 255.0).astype(np.uint8)]
        spec_img = Image.fromarray(rgb, mode="RGB")

        sx, sy = x0 + 30, y0 + 24
        img.paste(spec_img, (sx, sy))

        # Faint horizontal log-freq guide ticks
        for ft in y_tick_freqs:
            frac = (math.log(ft) - math.log(f_lo)) / (math.log(f_hi) - math.log(f_lo))
            yy = int(round(sy + (1.0 - frac) * (spec_h - 1)))
            draw.line([(sx, yy), (sx + spec_w - 1, yy)], fill=(70, 82, 102), width=1)
            lbl = "100" if ft < 500 else ("1k" if ft < 5000 else "10k")
            draw.text((x0 + 4, yy - 6), lbl, fill=(145, 158, 178), font=font_small)

        # Tiny waveform trace strip below spectrogram
        wy0 = sy + spec_h + 4
        wy_mid = wy0 + 11
        draw.rectangle([sx, wy0, sx + spec_w - 1, wy0 + 22], fill=(12, 15, 22))
        bins = np.array_split(sig, spec_w)
        for bx, b in enumerate(bins):
            if len(b) == 0:
                continue
            amp = min(1.0, float(np.max(np.abs(b))))
            h = max(1, int(round(amp * 10)))
            col_wf = (94, 210, 178) if meta["ok"] else (245, 92, 92)
            draw.line([(sx + bx, wy_mid - h), (sx + bx, wy_mid + h)], fill=col_wf, width=1)

        # Header text per tile
        short_name = Path(meta["path"]).name
        status_col = (108, 228, 155) if meta["ok"] else (255, 110, 110)
        draw.text((x0 + 8, y0 + 5), short_name, fill=(235, 240, 248), font=font_label)
        stats = f"{meta['dur']:.2f}s  P:{meta['peak_db']:.1f}  R:{meta['rms_db']:.1f}  C:{meta['clips']}"
        draw.text((x0 + tile_w - 196, y0 + 6), stats, fill=status_col, font=font_small)

    # Summary legend tile in final slot
    s_i = len(items)
    sr_r, sc_c = s_i // cols, s_i % cols
    lx = pad + sc_c * (tile_w + pad)
    ly = header_h + pad + sr_r * (tile_h + pad)
    draw.rounded_rectangle([lx, ly, lx + tile_w, ly + tile_h], radius=5, fill=(20, 26, 36), outline=(72, 112, 102))
    n_pass = sum(1 for m, _ in items if m["ok"])
    max_pk = max(m["peak_db"] for m, _ in items)
    min_pk = min(m["peak_db"] for m, _ in items)
    min_rm = min(m["rms_db"] for m, _ in items)
    max_rm = max(m["rms_db"] for m, _ in items)
    tot_clips = sum(m["clips"] for m, _ in items)
    lines = [
        "AUDIT SUMMARY",
        f"Files: {n_pass} / {len(items)} PASS",
        f"Format: vorbis / mono / 44100 Hz",
        f"Quality: libvorbis -q:a 6",
        f"Peak: {min_pk:.2f} .. {max_pk:.2f} dBFS",
        f"RMS:  {min_rm:.2f} .. {max_rm:.2f} dBFS",
        f"Total Clips (>=0.9999): {tot_clips}",
        "Legend: P=Peak dBFS, R=RMS dBFS, C=Clips",
    ]
    for k, line in enumerate(lines):
        draw.text((lx + 16, ly + 18 + k * 19), line,
                  fill=(110, 232, 165) if k in (0, 1) else (210, 220, 234),
                  font=font_label if k == 0 else font_small)

    img.save(out_png)
    print(f"Spectrogram audit saved: {out_png} ({img.width}x{img.height})")


def main(argv: List[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Duality procedural AAA SFX generator")
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--elements-only", action="store_true", help="Generate only the 47 new saber/element/reaction/hazard SFX")
    group.add_argument("--relic-voices", action="store_true", help="Generate 10 subtle resonant crystalline relic voice chimes (relic/voice_*.ogg)")
    group.add_argument("--all", action="store_true", help="Generate all 68 SFX (21 legacy + 47 new)")
    parser.add_argument("--audit-png", type=str, default="", help="Optional output PNG path for spectrogram audit sheet")
    args = parser.parse_args(argv)

    if args.elements_only:
        specs = ELEMENT_MANIFEST
    elif args.relic_voices:
        specs = RELIC_VOICE_MANIFEST
    elif args.all:
        specs = MANIFEST + ELEMENT_MANIFEST
    else:
        specs = MANIFEST

    print(f"Synthesizing {len(specs)} SFX into {SOUNDS_ROOT} ...")
    rows = []
    audit_items: List[Tuple[dict, np.ndarray]] = []
    errors = []

    with tempfile.TemporaryDirectory(prefix="duality_sfx_") as tmp:
        tmp_dir = Path(tmp)
        for spec in specs:
            validate_rel_path(spec.rel_path)
            out_path = SOUNDS_ROOT / spec.rel_path
            raw = spec.synth_fn()
            if not np.all(np.isfinite(raw)):
                raise RuntimeError(f"Non-finite samples in {spec.rel_path}")

            # Encode at -1.0 dBFS target; keep decoded Vorbis peak inside [-2.0, -0.55] dBFS
            target_db = -1.0
            dec = raw
            peak_db = -1.0
            for _ in range(6):
                scaled = raw * (10.0 ** ((target_db - dbfs(float(np.max(np.abs(raw))))) / 20.0))
                scaled = apply_fades(scaled, fade_in_s=0.0, fade_out_s=0.0)
                wav_path = tmp_dir / f"{spec.const_name.lower()}.wav"
                write_wav16(wav_path, scaled, SR)
                encode_ogg_mono(wav_path, out_path)
                dec = decode_ogg_to_f32(out_path)
                peak_db = dbfs(float(np.max(np.abs(dec))))
                if -2.0 <= peak_db <= -0.55:
                    break
                if peak_db > -0.55:
                    target_db -= max(0.30, peak_db - (-0.85))
                else:
                    target_db += min(1.0, (-1.0) - peak_db)

            info = probe_ogg(out_path)
            size_bytes = out_path.stat().st_size
            rms_db = dbfs(float(np.sqrt(np.mean(dec * dec))))
            dc = float(np.mean(dec))
            clips = int(np.sum(np.abs(dec) >= 0.9999))
            near_clips = int(np.sum(np.abs(dec) >= 0.99))
            dur = float(info.get("duration", len(dec) / SR))
            codec = info.get("codec_name")
            ch = int(info.get("channels", 0))
            sr = int(info.get("sample_rate", 0))

            ok = True
            reasons = []
            if codec != "vorbis":
                ok = False; reasons.append(f"codec={codec}")
            if ch != 1:
                ok = False; reasons.append(f"channels={ch}")
            if sr != SR:
                ok = False; reasons.append(f"sr={sr}")
            if dur <= 0.05:
                ok = False; reasons.append(f"dur={dur:.3f}")
            if size_bytes <= 2048:
                ok = False; reasons.append(f"size={size_bytes}")
            if peak_db > -0.5 or peak_db < -2.0:
                ok = False; reasons.append(f"peak={peak_db:.2f}dBFS")
            if rms_db <= -32.0:
                ok = False; reasons.append(f"rms={rms_db:.2f}dBFS")
            if clips > 0:
                ok = False; reasons.append(f"clips={clips}")
            if abs(dc) > 0.005:
                ok = False; reasons.append(f"dc={dc:.5f}")

            if not ok:
                errors.append(f"{spec.rel_path}: {', '.join(reasons)}")

            row = {
                "path": f"assets/duality/sounds/{spec.rel_path}",
                "const": spec.const_name,
                "codec": codec,
                "ch": ch,
                "sr": sr,
                "dur": dur,
                "bytes": size_bytes,
                "peak_db": peak_db,
                "rms_db": rms_db,
                "dc": dc,
                "clips": clips,
                "near_clips": near_clips,
                "subtitle": spec.subtitle,
                "ok": ok,
            }
            rows.append(row)
            audit_items.append((row, dec))

    if args.audit_png:
        render_spectrogram_grid(audit_items, Path(args.audit_png))

    print("\n| Const | Path | Codec/Ch/SR | Dur (s) | Size (B) | Peak (dBFS) | RMS (dBFS) | Clips | DC Offset | OK |")
    print("|---|---|---|---|---|---|---|---|---|---|")
    for r in rows:
        print(
            f"| `{r['const']}` | `{r['path']}` | {r['codec']}/{r['ch']}/{r['sr']} "
            f"| {r['dur']:.3f} | {r['bytes']} | {r['peak_db']:.2f} | {r['rms_db']:.2f} "
            f"| {r['clips']} | {r['dc']:+.6f} | {'PASS' if r['ok'] else 'FAIL'} |"
        )

    if errors:
        print("\nVERIFICATION FAILED:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1

    print(f"\nALL {len(rows)} SOUND EFFECTS GENERATED & VERIFIED SUCCESSFULLY.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
