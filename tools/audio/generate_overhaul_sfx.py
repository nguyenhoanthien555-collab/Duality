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


# =============================================================================
# Encoding & Verification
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


def main() -> int:
    print(f"Synthesizing {len(MANIFEST)} SFX into {SOUNDS_ROOT} ...")
    rows = []
    errors = []

    with tempfile.TemporaryDirectory(prefix="duality_sfx_") as tmp:
        tmp_dir = Path(tmp)
        for spec in MANIFEST:
            validate_rel_path(spec.rel_path)
            out_path = SOUNDS_ROOT / spec.rel_path
            raw = spec.synth_fn()
            if not np.all(np.isfinite(raw)):
                raise RuntimeError(f"Non-finite samples in {spec.rel_path}")

            # Encode at -1.0 dBFS target; if Vorbis lossy overshoot pushes decoded peak > -0.5 dBFS, auto-trim and re-encode
            target_db = -1.0
            for attempt in range(4):
                scaled = raw * (10.0 ** ((target_db - dbfs(float(np.max(np.abs(raw))))) / 20.0))
                scaled = apply_fades(scaled, fade_in_s=0.0, fade_out_s=0.0)  # keep endpoints exact 0
                wav_path = tmp_dir / f"{spec.const_name.lower()}.wav"
                write_wav16(wav_path, scaled, SR)
                encode_ogg_mono(wav_path, out_path)
                dec = decode_ogg_to_f32(out_path)
                peak_db = dbfs(float(np.max(np.abs(dec))))
                if peak_db <= -0.55:
                    break
                target_db -= max(0.35, peak_db - (-0.8))

            info = probe_ogg(out_path)
            size_bytes = out_path.stat().st_size
            rms_db = dbfs(float(np.sqrt(np.mean(dec * dec))))
            dc = float(np.mean(dec))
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
            if peak_db > -0.5:
                ok = False; reasons.append(f"peak={peak_db:.2f}dBFS")
            if rms_db <= -32.0:
                ok = False; reasons.append(f"rms={rms_db:.2f}dBFS")
            if abs(dc) > 0.005:
                ok = False; reasons.append(f"dc={dc:.5f}")

            if not ok:
                errors.append(f"{spec.rel_path}: {', '.join(reasons)}")

            rows.append({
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
                "subtitle": spec.subtitle,
                "ok": ok,
            })

    print("\n| Const | Path | Codec/Ch/SR | Dur (s) | Size (B) | Peak (dBFS) | RMS (dBFS) | DC Offset | OK |")
    print("|---|---|---|---|---|---|---|---|---|")
    for r in rows:
        print(
            f"| `{r['const']}` | `{r['path']}` | {r['codec']}/{r['ch']}/{r['sr']} "
            f"| {r['dur']:.3f} | {r['bytes']} | {r['peak_db']:.2f} | {r['rms_db']:.2f} "
            f"| {r['dc']:+.6f} | {'PASS' if r['ok'] else 'FAIL'} |"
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
