#!/usr/bin/env python3
"""
Milestone SFX Synthesizer (Nodes 5 / 10 / 15) for Duality (Forge 1.20.1).

Pure Python 3 stdlib (math, wave, struct, random, subprocess, pathlib) + ffmpeg/ffprobe.
Synthesizes 12 genuinely distinct, studio-clean, short snappy mono 44.1 kHz Ogg Vorbis (-q:a 5)
SFX normalized to -3.0 dBFS with DC removal, gentle highpass, anti-fatigue filtering, and
click-free raised-cosine fades.

ZERO pitch-shifted Capstone copies. ZERO repeating loops. ZERO harsh shrieking.
"""

from __future__ import annotations

import json
import math
import os
import random
import struct
import subprocess
import sys
import tempfile
import wave
from pathlib import Path
from typing import Callable, List, Tuple

SR = 44100
TWO_PI = 2.0 * math.pi
TARGET_PEAK_DB = -3.0
TARGET_PEAK = 10.0 ** (TARGET_PEAK_DB / 20.0)  # ~0.707946

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
OUT_DIR = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "milestone"
DEFAULT_SCRATCH = Path(tempfile.gettempdir())


# ---------------------------------------------------------------------------
# Core DSP Utilities
# ---------------------------------------------------------------------------

def make_buf(duration_s: float) -> List[float]:
    return [0.0] * max(1, int(round(duration_s * SR)))


def mix_into(dst: List[float], src: List[float], offset_s: float = 0.0, gain: float = 1.0) -> None:
    start = int(round(offset_s * SR))
    n_dst = len(dst)
    for i, s in enumerate(src):
        idx = start + i
        if 0 <= idx < n_dst:
            dst[idx] += s * gain


def white_noise(n: int, rng: random.Random) -> List[float]:
    uni = rng.uniform
    return [uni(-1.0, 1.0) for _ in range(n)]


def soft_clip(buf: List[float], drive: float = 1.8) -> List[float]:
    if drive <= 0.001:
        return buf[:]
    inv = 1.0 / math.tanh(drive)
    tanh = math.tanh
    return [tanh(x * drive) * inv for x in buf]


def biquad_filter(buf: List[float], ftype: str, freq: float, q: float = 0.707) -> List[float]:
    freq = max(20.0, min(freq, SR * 0.47))
    q = max(0.25, q)
    w0 = TWO_PI * freq / SR
    cw = math.cos(w0)
    sw = math.sin(w0)
    alpha = sw / (2.0 * q)

    if ftype == "lowpass":
        b0 = (1.0 - cw) * 0.5
        b1 = 1.0 - cw
        b2 = b0
    elif ftype == "highpass":
        b0 = (1.0 + cw) * 0.5
        b1 = -(1.0 + cw)
        b2 = b0
    elif ftype == "bandpass":
        b0 = alpha
        b1 = 0.0
        b2 = -alpha
    else:
        raise ValueError(f"Unsupported biquad type: {ftype}")

    a0 = 1.0 + alpha
    inv_a0 = 1.0 / a0
    b0 *= inv_a0
    b1 *= inv_a0
    b2 *= inv_a0
    a1 = (-2.0 * cw) * inv_a0
    a2 = (1.0 - alpha) * inv_a0

    out = [0.0] * len(buf)
    x1 = x2 = y1 = y2 = 0.0
    for i, x0 in enumerate(buf):
        y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out[i] = y0
        x2, x1 = x1, x0
        y2, y1 = y1, y0
    return out


def biquad_sweep(
    buf: List[float],
    ftype: str,
    freq_fn: Callable[[float], float],
    q: float = 2.0,
    update_step: int = 24,
) -> List[float]:
    n = len(buf)
    out = [0.0] * n
    x1 = x2 = y1 = y2 = 0.0
    b0 = b1 = b2 = a1 = a2 = 0.0
    q = max(0.3, q)
    inv_sr = 1.0 / SR
    cos = math.cos
    sin = math.sin

    for i, x0 in enumerate(buf):
        if i % update_step == 0:
            t = i * inv_sr
            freq = max(25.0, min(freq_fn(t), SR * 0.46))
            w0 = TWO_PI * freq * inv_sr
            cw = cos(w0)
            sw = sin(w0)
            alpha = sw / (2.0 * q)
            if ftype == "lowpass":
                nb0 = (1.0 - cw) * 0.5
                nb1 = 1.0 - cw
                nb2 = nb0
            elif ftype == "highpass":
                nb0 = (1.0 + cw) * 0.5
                nb1 = -(1.0 + cw)
                nb2 = nb0
            elif ftype == "bandpass":
                nb0 = alpha
                nb1 = 0.0
                nb2 = -alpha
            else:
                raise ValueError(f"Unsupported sweep type: {ftype}")
            inv_a0 = 1.0 / (1.0 + alpha)
            b0 = nb0 * inv_a0
            b1 = nb1 * inv_a0
            b2 = nb2 * inv_a0
            a1 = (-2.0 * cw) * inv_a0
            a2 = (1.0 - alpha) * inv_a0

        y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out[i] = y0
        x2, x1 = x1, x0
        y2, y1 = y1, y0
    return out


def chirp_sine(
    duration_s: float,
    f0: float,
    f1: float,
    curve: float = 1.0,
    amp_fn: Callable[[float, float], float] | None = None,
    harmonic2: float = 0.0,
    harmonic3: float = 0.0,
) -> List[float]:
    n = max(1, int(round(duration_s * SR)))
    out = [0.0] * n
    phase = 0.0
    inv_sr = 1.0 / SR
    inv_n = 1.0 / max(1, n - 1)
    sin = math.sin
    for i in range(n):
        u = i * inv_n
        t = i * inv_sr
        k = u ** curve
        freq = f0 * ((f1 / f0) ** k) if (f0 > 0 and f1 > 0) else (f0 + (f1 - f0) * k)
        phase += TWO_PI * freq * inv_sr
        val = sin(phase)
        if harmonic2:
            val += harmonic2 * sin(2.0 * phase)
        if harmonic3:
            val += harmonic3 * sin(3.0 * phase)
        amp = amp_fn(t, u) if amp_fn else 1.0
        out[i] = val * amp
    return out


def fm_tone(
    duration_s: float,
    carrier_hz: float,
    ratios: List[Tuple[float, float, float]],
    decay_s: float,
    attack_s: float = 0.004,
    pitch_mult_start: float = 1.0,
) -> List[float]:
    """Gentle FM chime/blade/glass synthesizer."""
    n = max(1, int(round(duration_s * SR)))
    out = [0.0] * n
    inv_sr = 1.0 / SR
    sin = math.sin
    exp = math.exp
    c_phase = 0.0
    m_phases = [0.0] * len(ratios)
    for i in range(n):
        t = i * inv_sr
        att = min(1.0, t / attack_s) if attack_s > 0 else 1.0
        env = att * exp(-t / max(0.004, decay_s))
        freq = carrier_hz * (1.0 + (pitch_mult_start - 1.0) * exp(-t / 0.032))
        mod_sum = 0.0
        for idx, (ratio, m_idx, p_dec) in enumerate(ratios):
            m_phases[idx] += TWO_PI * (freq * ratio) * inv_sr
            mod_sum += m_idx * exp(-t / max(0.004, p_dec)) * sin(m_phases[idx])
        c_phase += TWO_PI * freq * inv_sr
        out[i] = sin(c_phase + mod_sum) * env
    return out


def karplus_strong(
    duration_s: float,
    freq: float,
    damping: float = 0.9945,
    brightness: float = 0.42,
    rng: random.Random | None = None,
) -> List[float]:
    """Soft plucked-string resonator for serene jade tone."""
    r = rng or random.Random(7)
    n = max(1, int(round(duration_s * SR)))
    period = max(2, int(round(SR / freq)))
    ring = [r.uniform(-1.0, 1.0) for _ in range(period)]
    for _ in range(3):
        prev = ring[-1]
        for j in range(period):
            cur = ring[j]
            ring[j] = 0.5 * (cur + prev)
            prev = cur
    out = [0.0] * n
    pos = 0
    b_hi = brightness
    b_lo = 1.0 - brightness
    for i in range(n):
        val = ring[pos]
        out[i] = val
        nxt = ring[(pos + 1) % period]
        ring[pos] = damping * (b_hi * val + b_lo * nxt)
        pos = (pos + 1) % period
    return out


def tight_room_reverb(
    buf: List[float],
    wet: float = 0.14,
    decay: float = 0.36,
    damp: float = 0.42,
) -> List[float]:
    """Short, clean studio early-reflection room (no muddy cathedral wash)."""
    if wet <= 0.001:
        return buf[:]
    n = len(buf)
    combs = [743, 947, 1181, 1399]  # ~16.8ms .. 31.7ms
    comb_sum = [0.0] * n
    d1 = 1.0 - damp
    for d_len in combs:
        delay = [0.0] * d_len
        idx = 0
        lp = 0.0
        for i in range(n):
            y = delay[idx]
            lp = y * d1 + lp * damp
            delay[idx] = buf[i] + lp * decay
            comb_sum[i] += y * 0.25
            idx += 1
            if idx == d_len:
                idx = 0
    sig = comb_sum
    for ap_len, g in ((149, 0.45), (53, 0.45)):
        delay = [0.0] * ap_len
        idx = 0
        nxt = [0.0] * n
        for i in range(n):
            x = sig[i]
            d = delay[idx]
            y = -g * x + d
            delay[idx] = x + g * y
            nxt[i] = y
            idx += 1
            if idx == ap_len:
                idx = 0
        sig = nxt
    dry = 1.0 - wet * 0.25
    return [buf[i] * dry + sig[i] * wet for i in range(n)]


def master_buffer(
    buf: List[float],
    target_peak: float = TARGET_PEAK,
    fade_in_ms: float = 4.0,
    fade_out_ms: float = 18.0,
    lpf_hz: float = 9500.0,
) -> List[float]:
    """DC block + gentle 20 Hz HPF + anti-fatigue LPF + smooth fades + -3 dBFS normalize."""
    n = len(buf)
    if n == 0:
        return buf

    # DC removal + gentle 20 Hz 1-pole highpass
    mean = sum(buf) / n
    hp = [0.0] * n
    r = math.exp(-TWO_PI * 20.0 / SR)
    x_prev = 0.0
    y_prev = 0.0
    for i, raw in enumerate(buf):
        x = raw - mean
        y = x - x_prev + r * y_prev
        hp[i] = y
        x_prev = x
        y_prev = y

    # Gentle anti-fatigue lowpass to eliminate brittle digital sheen
    if lpf_hz > 0:
        hp = biquad_filter(hp, "lowpass", lpf_hz, q=0.707)

    # Smooth raised-cosine fades
    fi = min(n // 2, max(int(0.003 * SR), int(round(fade_in_ms * 0.001 * SR))))
    fo = min(n // 2, max(int(0.010 * SR), int(round(fade_out_ms * 0.001 * SR))))
    for i in range(fi):
        hp[i] *= 0.5 * (1.0 - math.cos(math.pi * i / fi))
    for i in range(fo):
        hp[n - 1 - i] *= 0.5 * (1.0 - math.cos(math.pi * i / fo))

    # Peak normalize to -3.0 dBFS
    peak = max((abs(x) for x in hp), default=0.0)
    if peak > 1e-9:
        scale = target_peak / peak
        hp = [max(-0.999, min(0.999, x * scale)) for x in hp]
    return hp


# ---------------------------------------------------------------------------
# 12 Bespoke Milestone SFX Generators (distinct from Capstone Ultimates)
# ---------------------------------------------------------------------------

def gen_ms_cursed_snap() -> List[float]:
    """Black Flash milestone: dry sharp high-voltage cursed snap + tight sub punch (~0.28s)."""
    rng = random.Random(501)
    dur = 0.28
    buf = make_buf(dur)

    # Tight dry sub punch (138 -> 48 Hz, fast decay, zero drone)
    sub = chirp_sine(
        0.15, 138.0, 48.0, curve=0.45,
        amp_fn=lambda t, u: min(1.0, t / 0.002) * math.exp(-t / 0.042),
        harmonic2=0.20,
    )
    mix_into(buf, soft_clip(sub, 2.2), 0.002, 0.92)

    # Two staggered dry dielectric snap clicks
    for dt, f_bp, q_bp, dec, gain in (
        (0.000, 2150.0, 2.8, 0.0045, 0.95),
        (0.014, 3850.0, 2.5, 0.0055, 0.88),
        (0.031, 2900.0, 3.2, 0.0040, 0.52),
    ):
        sn = int(0.028 * SR)
        snap = biquad_filter(white_noise(sn, rng), "bandpass", f_bp, q=q_bp)
        for i in range(sn):
            t = i / SR
            snap[i] *= min(1.0, t / 0.0008) * math.exp(-t / dec)
        mix_into(buf, soft_clip(snap, 3.8), dt, gain)

    # Compact high-voltage whip tail
    wn = int(0.085 * SR)
    whip = biquad_sweep(white_noise(wn, rng), "bandpass",
                        lambda t: 4600.0 * math.exp(-t / 0.024) + 1150.0, q=2.4)
    for i in range(wn):
        t = i / SR
        whip[i] *= min(1.0, t / 0.0015) * math.exp(-t / 0.024)
    mix_into(buf, soft_clip(whip, 2.6), 0.003, 0.54)

    # Tiny dry wooden knock transient for tactile hit feel
    knock = chirp_sine(0.026, 780.0, 290.0, 0.55,
                       lambda t, u: min(1.0, t / 0.001) * math.exp(-t / 0.007))
    mix_into(buf, soft_clip(knock, 2.4), 0.0, 0.42)

    buf = tight_room_reverb(buf, wet=0.06, decay=0.22, damp=0.52)
    return master_buffer(buf, fade_in_ms=3.0, fade_out_ms=16.0, lpf_hz=8200.0)


def gen_ms_phantom_graze() -> List[float]:
    """Heavenly Flash milestone: ultra-fast razor air-tear + thin silky tail (~0.24s)."""
    rng = random.Random(502)
    dur = 0.24
    buf = make_buf(dur)

    # Ultra-fast supersonic razor air-tear
    zn = int(0.14 * SR)
    tear = biquad_sweep(white_noise(zn, rng), "bandpass",
                        lambda t: 6400.0 * math.exp(-t / 0.026) + 920.0, q=2.3)
    for i in range(zn):
        t = i / SR
        tear[i] *= min(1.0, t / 0.002) * math.exp(-t / 0.036)
    mix_into(buf, soft_clip(tear, 1.8), 0.0, 0.96)

    # Thin whisper-light slipstream tail
    tn = int(0.20 * SR)
    tail = biquad_sweep(white_noise(tn, rng), "bandpass",
                        lambda t: 3600.0 * math.exp(-t / 0.065) + 1450.0, q=3.2)
    for i in range(tn):
        t = i / SR
        tail[i] *= min(1.0, t / 0.008) * math.exp(-t / 0.060)
    mix_into(buf, tail, 0.018, 0.46)

    # Subtle steel-edge glint (no harsh whistle)
    glint = fm_tone(0.12, 2380.0, [(1.62, 0.55, 0.028)], decay_s=0.040, attack_s=0.002, pitch_mult_start=1.10)
    mix_into(buf, glint, 0.006, 0.20)

    buf = tight_room_reverb(buf, wet=0.10, decay=0.30, damp=0.40)
    return master_buffer(buf, fade_in_ms=3.0, fade_out_ms=20.0, lpf_hz=9000.0)


def gen_ms_gravity_tug() -> List[float]:
    """Hollow Collapse milestone: reverse vacuum pull + crystalline glass hum (~0.38s)."""
    rng = random.Random(503)
    dur = 0.38
    buf = make_buf(dur)

    # Reverse-style inward vacuum pull (0.00 -> 0.145s)
    pn = int(0.15 * SR)
    pull = biquad_sweep(white_noise(pn, rng), "bandpass",
                        lambda t: 2100.0 * ((1.0 - min(1.0, t / 0.15)) ** 1.1) + 240.0, q=2.5)
    for i in range(pn):
        u = i / max(1, pn - 1)
        pull[i] *= (u ** 1.9) * (1.0 if u < 0.90 else (1.0 - u) / 0.10)
    mix_into(buf, pull, 0.0, 0.92)

    # Tight rising suction sub-pulse
    sub_in = chirp_sine(
        0.145, 58.0, 124.0, curve=1.5,
        amp_fn=lambda t, u: (u ** 1.6) * (1.0 if u < 0.88 else (1.0 - u) / 0.12),
        harmonic2=0.18,
    )
    mix_into(buf, soft_clip(sub_in, 1.8), 0.0, 0.58)

    # Subtle pinch pop at convergence
    pinch = chirp_sine(0.08, 128.0, 56.0, 0.5,
                       lambda t, u: min(1.0, t / 0.002) * math.exp(-t / 0.028))
    mix_into(buf, soft_clip(pinch, 1.6), 0.138, 0.52)

    # Crystalline glass harmonic hum blooming at pinch (A5 + E6 gentle shimmer)
    hum_n = int(0.25 * SR)
    hum = [0.0] * hum_n
    inv_sr = 1.0 / SR
    sin = math.sin
    exp = math.exp
    for i in range(hum_n):
        t = i * inv_sr
        env = min(1.0, t / 0.012) * exp(-t / 0.095)
        beat = 0.88 + 0.12 * sin(TWO_PI * 7.5 * t)
        val = (
            0.56 * sin(TWO_PI * 880.0 * t)
            + 0.34 * sin(TWO_PI * 1318.51 * t)
            + 0.18 * sin(TWO_PI * 1762.5 * t)
        )
        hum[i] = val * env * beat
    mix_into(buf, hum, 0.125, 0.56)

    buf = tight_room_reverb(buf, wet=0.16, decay=0.38, damp=0.36)
    return master_buffer(buf, fade_in_ms=6.0, fade_out_ms=26.0, lpf_hz=5600.0)


def gen_ms_crescent_nick() -> List[float]:
    """Getsuga Eclipse milestone: crisp thin scarlet blade-air slash (~0.26s)."""
    rng = random.Random(504)
    dur = 0.26
    buf = make_buf(dur)

    # Thin dual-band blade-air sweep
    wn = int(0.20 * SR)
    nz = white_noise(wn, rng)
    air_mid = biquad_sweep(nz, "bandpass", lambda t: 1850.0 * math.exp(-t / 0.055) + 410.0, q=2.1)
    air_hi = biquad_sweep(nz, "bandpass", lambda t: 4300.0 * math.exp(-t / 0.042) + 1280.0, q=2.8)
    for i in range(wn):
        t = i / SR
        u = i / wn
        env = min(1.0, t / 0.008) * math.exp(-t / 0.052) * (0.9 + 0.1 * math.sin(math.pi * u))
        mix_val = (air_mid[i] * 0.85 + air_hi[i] * 0.56) * env
        buf[i] += mix_val

    # Crisp thin steel nick harmonic
    nick = fm_tone(0.18, 1620.0, [(1.618, 0.85, 0.036)], decay_s=0.062, attack_s=0.002, pitch_mult_start=1.06)
    mix_into(buf, soft_clip(nick, 1.5), 0.008, 0.40)

    # Light tactile crescent body (no boom)
    body = chirp_sine(0.095, 220.0, 92.0, 0.55,
                      lambda t, u: min(1.0, t / 0.003) * math.exp(-t / 0.032))
    mix_into(buf, soft_clip(body, 1.6), 0.006, 0.28)

    buf = tight_room_reverb(buf, wet=0.10, decay=0.28, damp=0.40)
    return master_buffer(buf, fade_in_ms=3.0, fade_out_ms=18.0, lpf_hz=7600.0)


def gen_ms_petal_chime() -> List[float]:
    """Senbonzakura milestone: soft breeze brush + delicate high metallic petal chime (~0.40s)."""
    rng = random.Random(505)
    dur = 0.40
    buf = make_buf(dur)

    # Soft silky breeze brush
    bn = int(0.32 * SR)
    breeze = biquad_sweep(
        white_noise(bn, rng), "bandpass",
        lambda t: 720.0 + 760.0 * math.sin(math.pi * min(1.0, t / 0.32)), q=1.4,
    )
    for i in range(bn):
        u = i / max(1, bn - 1)
        breeze[i] *= math.sin(math.pi * u) ** 1.15
    mix_into(buf, breeze, 0.0, 0.58)

    # Three delicate high metallic petal chimes (warm B-pentatonic sparkle, gentle mod index)
    petals = (
        (0.025, 987.77, 0.46, 0.14),   # B5
        (0.072, 1318.51, 0.38, 0.13),  # E6
        (0.128, 1479.98, 0.30, 0.12),  # F#6
    )
    for dt, f0, g, dec in petals:
        ch = fm_tone(0.28, f0, [(2.0, 0.42, dec * 0.45), (2.76, 0.28, dec * 0.30)],
                     decay_s=dec, attack_s=0.004)
        mix_into(buf, ch, dt, g)

    buf = tight_room_reverb(buf, wet=0.18, decay=0.40, damp=0.35)
    return master_buffer(buf, fade_in_ms=6.0, fade_out_ms=32.0, lpf_hz=6400.0)


def gen_ms_wind_puff() -> List[float]:
    """Rasenshuriken milestone: compact smooth swirling gale burst, ZERO shrill sine whistle (~0.34s)."""
    rng = random.Random(506)
    dur = 0.34
    buf = make_buf(dur)
    n = len(buf)

    # Pure aerodynamic filtered noise — zero oscillators!
    nz1 = white_noise(n, rng)
    nz2 = white_noise(n, rng)
    nz3 = white_noise(n, rng)
    low_puff = biquad_sweep(nz1, "bandpass", lambda t: 310.0 + 340.0 * math.sin(math.pi * min(1.0, t / 0.28)), q=1.15)
    swirl_a = biquad_sweep(nz2, "bandpass", lambda t: 780.0 + 620.0 * (1.0 - t / dur), q=1.9)
    air_edge = biquad_sweep(nz3, "bandpass", lambda t: 2250.0 * math.exp(-t / 0.12) + 880.0, q=1.6)

    inv_sr = 1.0 / SR
    sin = math.sin
    for i in range(n):
        t = i * inv_sr
        u = i / max(1, n - 1)
        env = min(1.0, t / 0.018) * ((1.0 - u) ** 1.35)
        swirl = 0.72 + 0.28 * sin(TWO_PI * (15.0 - 5.0 * u) * t)
        buf[i] = (low_puff[i] * 0.92 + swirl_a[i] * 0.76 * swirl + air_edge[i] * 0.40) * env

    buf = soft_clip(buf, 1.3)
    buf = tight_room_reverb(buf, wet=0.12, decay=0.30, damp=0.40)
    return master_buffer(buf, fade_in_ms=5.0, fade_out_ms=26.0, lpf_hz=4400.0)


def gen_ms_arc_crackle() -> List[float]:
    """Chidori milestone: crisp taut electric plasma arc snap — ZERO bird sounds (~0.26s)."""
    rng = random.Random(507)
    dur = 0.26
    buf = make_buf(dur)
    inv_sr = 1.0 / SR

    # 1) Primary taut dielectric arc snap (filtered noise, no chirps)
    sn = int(0.055 * SR)
    arc = biquad_sweep(white_noise(sn, rng), "bandpass",
                       lambda t: 4800.0 * math.exp(-t / 0.016) + 1400.0, q=2.0)
    for i in range(sn):
        t = i * inv_sr
        arc[i] *= min(1.0, t / 0.001) * math.exp(-t / 0.014)
    mix_into(buf, soft_clip(arc, 3.8), 0.0, 0.95)

    # 2) Subtle grounded 120Hz/240Hz transformer arc hum core (55ms only)
    hn = int(0.075 * SR)
    hum = [0.0] * hn
    for i in range(hn):
        t = i * inv_sr
        raw = math.tanh((math.sin(TWO_PI * 120.0 * t) + 0.65 * math.sin(TWO_PI * 240.0 * t)) * 2.4)
        hum[i] = raw * min(1.0, t / 0.002) * math.exp(-t / 0.022)
    hum = biquad_filter(hum, "bandpass", 680.0, q=0.9)
    mix_into(buf, hum, 0.002, 0.28)

    # 3) Cluster of 10 dry erratic plasma spark pops
    for k in range(10):
        dt = 0.008 + k * 0.019 + rng.uniform(-0.005, 0.005)
        pn = int(rng.uniform(0.005, 0.014) * SR)
        pop = biquad_filter(white_noise(pn, rng), "bandpass", rng.uniform(1950.0, 5600.0), q=rng.uniform(1.8, 3.2))
        dec = rng.uniform(0.0018, 0.0042)
        for i in range(pn):
            t = i * inv_sr
            pop[i] *= min(1.0, t / 0.0006) * math.exp(-t / dec)
        mix_into(buf, soft_clip(pop, 4.0), dt, rng.uniform(0.36, 0.68) * (1.0 - k / 13.0))

    buf = tight_room_reverb(buf, wet=0.08, decay=0.24, damp=0.44)
    return master_buffer(buf, fade_in_ms=2.5, fade_out_ms=16.0, lpf_hz=7600.0)


def gen_ms_solar_zing() -> List[float]:
    """Solar Judgment milestone: hot steel cross-zing + warm bright ring (~0.36s)."""
    rng = random.Random(508)
    dur = 0.36
    buf = make_buf(dur)

    # Twin quick crossed steel zings (distinct X-cut rhythm)
    for dt, f_start, f_end, gain in (
        (0.000, 2300.0, 4900.0, 0.66),
        (0.044, 4200.0, 1750.0, 0.58),
    ):
        zn = int(0.095 * SR)
        z = biquad_sweep(white_noise(zn, rng), "bandpass",
                         lambda t, a=f_start, b=f_end: a + (b - a) * (t / 0.095), q=2.9)
        for i in range(zn):
            u = i / max(1, zn - 1)
            z[i] *= math.sin(math.pi * u) ** 0.85
        mix_into(buf, soft_clip(z, 1.8), dt, gain)

    # Warm bright golden harmonic ring (D5 + A5 + F#6 gentle bloom)
    rn = int(0.30 * SR)
    ring = [0.0] * rn
    inv_sr = 1.0 / SR
    sin = math.sin
    exp = math.exp
    for i in range(rn):
        t = i * inv_sr
        att = min(1.0, t / 0.008)
        ring[i] = att * (
            0.52 * sin(TWO_PI * 587.33 * t) * exp(-t / 0.13)
            + 0.36 * sin(TWO_PI * 880.00 * t) * exp(-t / 0.105)
            + 0.18 * sin(TWO_PI * 1479.98 * t) * exp(-t / 0.075)
        )
    mix_into(buf, ring, 0.022, 0.58)

    # Subtle heat-air puff underneath
    hn = int(0.14 * SR)
    heat = biquad_filter(white_noise(hn, rng), "bandpass", 520.0, q=1.2)
    for i in range(hn):
        t = i / SR
        heat[i] *= min(1.0, t / 0.006) * math.exp(-t / 0.048)
    mix_into(buf, heat, 0.015, 0.28)

    buf = tight_room_reverb(buf, wet=0.14, decay=0.36, damp=0.34)
    return master_buffer(buf, fade_in_ms=3.5, fade_out_ms=26.0, lpf_hz=6800.0)


def gen_ms_haki_thud() -> List[float]:
    """Conqueror's Wrath milestone: tight low chest-pressure bass thump (55-110 Hz) (~0.36s)."""
    rng = random.Random(509)
    dur = 0.36
    buf = make_buf(dur)

    # Primary chest-pressure thump strictly in 55-110 Hz band
    thump1 = chirp_sine(
        0.28, 108.0, 56.0, curve=0.50,
        amp_fn=lambda t, u: min(1.0, t / 0.005) * math.exp(-t / 0.095),
        harmonic2=0.16,
    )
    mix_into(buf, soft_clip(thump1, 1.9), 0.0, 1.05)

    # Subtle secondary pressure pulse (gives authoritative twin-ring weight)
    thump2 = chirp_sine(
        0.18, 86.0, 58.0, curve=0.60,
        amp_fn=lambda t, u: min(1.0, t / 0.006) * math.exp(-t / 0.068),
    )
    mix_into(buf, thump2, 0.024, 0.38)

    # Restrained low air-displacement cushion
    an = int(0.14 * SR)
    air = biquad_sweep(white_noise(an, rng), "lowpass",
                       lambda t: 420.0 * math.exp(-t / 0.05) + 120.0, q=0.8)
    for i in range(an):
        t = i / SR
        air[i] *= min(1.0, t / 0.005) * math.exp(-t / 0.045)
    mix_into(buf, soft_clip(air, 1.4), 0.0, 0.28)

    # Tight rolloff above 900 Hz keeps it purely chest-pressure
    buf = tight_room_reverb(buf, wet=0.07, decay=0.25, damp=0.60)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=26.0, lpf_hz=900.0)


def gen_ms_jade_dart() -> List[float]:
    """Azure Lotus milestone: swift spirit-sword whoosh + serene jade chime (~0.34s)."""
    rng = random.Random(510)
    dur = 0.34
    buf = make_buf(dur)

    # Swift spirit-sword aerodynamic dart whoosh
    wn = int(0.15 * SR)
    whoosh = biquad_sweep(
        white_noise(wn, rng), "bandpass",
        lambda t: 980.0 + 2100.0 * math.sin(math.pi * min(1.0, t / 0.15)), q=2.3,
    )
    for i in range(wn):
        u = i / max(1, wn - 1)
        whoosh[i] *= math.sin(math.pi * u) ** 0.9
    mix_into(buf, whoosh, 0.0, 0.72)

    # Soft silk-jade plucked string note (A4)
    pluck = karplus_strong(0.28, 440.0, damping=0.9942, brightness=0.38, rng=rng)
    mix_into(buf, pluck, 0.025, 0.44)

    # Serene translucent jade chime (E6 gentle harmonic)
    chime = fm_tone(0.26, 1318.51, [(2.0, 0.36, 0.055)], decay_s=0.11, attack_s=0.005)
    mix_into(buf, chime, 0.032, 0.40)

    buf = tight_room_reverb(buf, wet=0.16, decay=0.38, damp=0.36)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=28.0, lpf_hz=6000.0)


def gen_ms_ember_pop() -> List[float]:
    """Equinox Fury Lotus milestone: compact twin-flame bloom pop + crystal crackle (~0.32s)."""
    rng = random.Random(511)
    dur = 0.32
    buf = make_buf(dur)

    # Twin staggered compact flame ignition pops
    for dt, f0, f1, f_air, g in (
        (0.000, 195.0, 72.0, 560.0, 0.80),
        (0.044, 240.0, 84.0, 820.0, 0.66),
    ):
        pop = chirp_sine(0.095, f0, f1, 0.48,
                         lambda t, u: min(1.0, t / 0.003) * math.exp(-t / 0.032),
                         harmonic2=0.18)
        mix_into(buf, soft_clip(pop, 2.0), dt, g)
        fn = int(0.09 * SR)
        puff = biquad_filter(white_noise(fn, rng), "bandpass", f_air, q=1.3)
        for i in range(fn):
            t = i / SR
            puff[i] *= min(1.0, t / 0.005) * math.exp(-t / 0.036)
        mix_into(buf, puff, dt, g * 0.56)

    # Warm flame bloom breath
    bl_n = int(0.20 * SR)
    bloom = biquad_sweep(white_noise(bl_n, rng), "lowpass",
                         lambda t: 2200.0 * math.exp(-t / 0.08) + 340.0, q=0.9)
    for i in range(bl_n):
        t = i / SR
        bloom[i] *= min(1.0, t / 0.008) * math.exp(-t / 0.070)
    mix_into(buf, soft_clip(bloom, 1.5), 0.015, 0.52)

    # 6 crisp delicate crystal-ember crackles
    for k in range(6):
        dt = 0.045 + k * 0.034 + rng.uniform(-0.007, 0.007)
        cn = int(rng.uniform(0.007, 0.015) * SR)
        crk = biquad_filter(white_noise(cn, rng), "bandpass", rng.uniform(2600.0, 5200.0), q=3.0)
        for i in range(cn):
            t = i / SR
            crk[i] *= min(1.0, t / 0.0008) * math.exp(-t / 0.0038)
        mix_into(buf, soft_clip(crk, 2.8), dt, 0.44 * (1.0 - k / 8.0))

    buf = tight_room_reverb(buf, wet=0.12, decay=0.32, damp=0.40)
    return master_buffer(buf, fade_in_ms=3.5, fade_out_ms=22.0, lpf_hz=7200.0)


def gen_ms_bell_ripple() -> List[float]:
    """Sovereign Astral milestone: single warm gentle bronze bell tap, short clean decay (~0.46s)."""
    rng = random.Random(512)
    dur = 0.46
    buf = make_buf(dur)
    n = len(buf)
    inv_sr = 1.0 / SR
    sin = math.sin
    exp = math.exp

    # Warm soft wooden striker tap (no harsh metal click)
    tn = int(0.025 * SR)
    tap = biquad_filter(white_noise(tn, rng), "bandpass", 640.0, q=1.5)
    for i in range(tn):
        t = i * inv_sr
        tap[i] *= min(1.0, t / 0.0012) * math.exp(-t / 0.0055)
    mix_into(buf, soft_clip(tap, 1.4), 0.0, 0.42)

    # Authentic warm bronze bell partials (G4 base = 392.0 Hz)
    # (ratio, amp, decay_s)
    partials = (
        (0.50, 0.22, 0.19),   # warm hum
        (1.00, 0.62, 0.17),   # prime (G4)
        (1.20, 0.28, 0.13),   # minor third tierce
        (1.50, 0.26, 0.11),   # quint
        (2.00, 0.24, 0.09),   # nominal octave
        (2.74, 0.10, 0.055),  # gentle bronze shimmer
    )
    base = 392.0
    bell = [0.0] * n
    for i in range(n):
        t = i * inv_sr
        att = min(1.0, t / 0.005)
        s = 0.0
        for ratio, amp, dec in partials:
            s += amp * sin(TWO_PI * (base * ratio) * t) * exp(-t / dec)
        bell[i] = s * att
    mix_into(buf, bell, 0.002, 0.88)

    buf = tight_room_reverb(buf, wet=0.16, decay=0.38, damp=0.45)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=34.0, lpf_hz=3600.0)


# ---------------------------------------------------------------------------
# Registry of all 12 Milestone SFX
# ---------------------------------------------------------------------------

SOUNDS: List[Tuple[str, Callable[[], List[float]]]] = [
    ("ms_cursed_snap", gen_ms_cursed_snap),
    ("ms_phantom_graze", gen_ms_phantom_graze),
    ("ms_gravity_tug", gen_ms_gravity_tug),
    ("ms_crescent_nick", gen_ms_crescent_nick),
    ("ms_petal_chime", gen_ms_petal_chime),
    ("ms_wind_puff", gen_ms_wind_puff),
    ("ms_arc_crackle", gen_ms_arc_crackle),
    ("ms_solar_zing", gen_ms_solar_zing),
    ("ms_haki_thud", gen_ms_haki_thud),
    ("ms_jade_dart", gen_ms_jade_dart),
    ("ms_ember_pop", gen_ms_ember_pop),
    ("ms_bell_ripple", gen_ms_bell_ripple),
]


def measure_stats(samples: List[float]) -> Tuple[float, float]:
    peak = max((abs(s) for s in samples), default=0.0)
    rms = math.sqrt(sum(s * s for s in samples) / max(1, len(samples)))
    peak_db = 20.0 * math.log10(max(peak, 1e-9))
    rms_db = 20.0 * math.log10(max(rms, 1e-9))
    return peak_db, rms_db


def write_wav(path: Path, samples: List[float]) -> None:
    pcm = bytearray(len(samples) * 2)
    pack_into = struct.pack_into
    for i, s in enumerate(samples):
        v = int(round(max(-1.0, min(1.0, s)) * 32767.0))
        pack_into("<h", pcm, i * 2, v)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm)


def encode_ogg(wav_path: Path, ogg_path: Path) -> None:
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error",
        "-i", str(wav_path),
        "-c:a", "libvorbis", "-q:a", "5", "-ar", str(SR), "-ac", "1",
        str(ogg_path),
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"ffmpeg failed for {ogg_path.name}: {res.stderr}")


def probe_ogg(ogg_path: Path) -> Tuple[str, int, int, float, int]:
    cmd = [
        "ffprobe", "-v", "error",
        "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,sample_rate,channels:format=duration",
        "-of", "json",
        str(ogg_path),
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"ffprobe failed for {ogg_path.name}: {res.stderr}")
    data = json.loads(res.stdout)
    stream = data["streams"][0]
    codec = stream["codec_name"]
    sample_rate = int(stream["sample_rate"])
    channels = int(stream["channels"])
    duration = float(data["format"]["duration"])
    size = ogg_path.stat().st_size
    return codec, sample_rate, channels, duration, size


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    scratch = Path(os.environ.get("MILESTONE_SFX_SCRATCH", str(DEFAULT_SCRATCH)))
    scratch.mkdir(parents=True, exist_ok=True)

    print(f"Synthesizing {len(SOUNDS)} milestone SFX -> {OUT_DIR}")
    failures = 0
    for idx, (name, gen_fn) in enumerate(SOUNDS, start=1):
        wav_path = scratch / f"_tmp_ms_{name}.wav"
        ogg_path = OUT_DIR / f"{name}.ogg"
        try:
            samples = gen_fn()
            peak_db, rms_db = measure_stats(samples)
            write_wav(wav_path, samples)
            encode_ogg(wav_path, ogg_path)
            codec, sr, ch, dur, size = probe_ogg(ogg_path)
            ok = (
                codec == "vorbis"
                and sr == SR
                and ch == 1
                and 0.18 <= dur <= 0.60
                and size > 2048
                and -3.5 <= peak_db <= -2.5
            )
            status = "OK" if ok else "FAIL"
            if not ok:
                failures += 1
            print(
                f"[{idx:02d}/12] {name:18s} | {codec:6s} | {sr}Hz {ch}ch | "
                f"{dur:4.2f}s | pk {peak_db:5.1f}dB rms {rms_db:5.1f}dB | {size:6d} B | {status}"
            )
        finally:
            if wav_path.exists():
                wav_path.unlink()

    if failures:
        print(f"ERROR: {failures} files failed verification!", file=sys.stderr)
        return 1
    print("All 12 milestone SFX generated and verified successfully.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
