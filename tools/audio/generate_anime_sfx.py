#!/usr/bin/env python3
"""
Wave 5B — Authentic Anime Custom DSP SFX Synthesizer for Duality (Forge 1.20.1).

Pure Python 3 stdlib (math, wave, struct, random, subprocess, pathlib) + ffmpeg/ffprobe.
Generates 24 bespoke mono 44.1 kHz Ogg Vorbis (-q:a 5) SFX normalized to -1.5 dBFS
with DC removal, click-free fade envelopes (>= 4ms), and layered anime DSP synthesis.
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
TARGET_PEAK_DB = -1.5
TARGET_PEAK = 10.0 ** (TARGET_PEAK_DB / 20.0)  # ~0.841395

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
OUT_DIR = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "anime"
DEFAULT_SCRATCH = Path(tempfile.gettempdir())


# ---------------------------------------------------------------------------
# Core DSP Utilities
# ---------------------------------------------------------------------------

def make_buf(duration_s: float) -> List[float]:
    return [0.0] * max(1, int(round(duration_s * SR)))


def mix_into(dst: List[float], src: List[float], offset_s: float = 0.0, gain: float = 1.0) -> None:
    start = int(round(offset_s * SR))
    n_dst = len(dst)
    n_src = len(src)
    for i in range(n_src):
        idx = start + i
        if 0 <= idx < n_dst:
            dst[idx] += src[i] * gain


def white_noise(n: int, rng: random.Random) -> List[float]:
    uni = rng.uniform
    return [uni(-1.0, 1.0) for _ in range(n)]


def soft_clip(buf: List[float], drive: float = 2.0) -> List[float]:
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
        b2 = (1.0 - cw) * 0.5
        a0 = 1.0 + alpha
        a1 = -2.0 * cw
        a2 = 1.0 - alpha
    elif ftype == "highpass":
        b0 = (1.0 + cw) * 0.5
        b1 = -(1.0 + cw)
        b2 = (1.0 + cw) * 0.5
        a0 = 1.0 + alpha
        a1 = -2.0 * cw
        a2 = 1.0 - alpha
    elif ftype == "bandpass":
        b0 = alpha
        b1 = 0.0
        b2 = -alpha
        a0 = 1.0 + alpha
        a1 = -2.0 * cw
        a2 = 1.0 - alpha
    else:
        raise ValueError(f"Unsupported biquad type: {ftype}")

    b0 /= a0
    b1 /= a0
    b2 /= a0
    a1 /= a0
    a2 /= a0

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
    update_step: int = 32,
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
            a0 = 1.0 + alpha
            inv_a0 = 1.0 / a0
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


def fm_metallic(
    duration_s: float,
    carrier_hz: float,
    ratios: List[Tuple[float, float, float]],
    decay_s: float,
    attack_s: float = 0.004,
    pitch_drop: float = 1.0,
) -> List[float]:
    """FM metallic bell/blade/gong synthesizer.
    ratios: list of (mod_ratio, mod_index, partial_decay_s)
    """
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
        env = att * exp(-t / max(0.005, decay_s))
        freq = carrier_hz * (1.0 + (pitch_drop - 1.0) * exp(-t / 0.045))
        mod_sum = 0.0
        for idx, (ratio, m_idx, p_dec) in enumerate(ratios):
            m_phases[idx] += TWO_PI * (freq * ratio) * inv_sr
            mod_sum += m_idx * exp(-t / max(0.005, p_dec)) * sin(m_phases[idx])
        c_phase += TWO_PI * freq * inv_sr
        out[i] = sin(c_phase + mod_sum) * env
    return out


def karplus_strong(
    duration_s: float,
    freq: float,
    damping: float = 0.9965,
    brightness: float = 0.55,
    rng: random.Random | None = None,
) -> List[float]:
    """Physical plucked-string synthesis (authentic synthetic guzheng)."""
    r = rng or random.Random(42)
    n = max(1, int(round(duration_s * SR)))
    period = max(2, int(round(SR / freq)))
    ring = [r.uniform(-1.0, 1.0) for _ in range(period)]
    # Smooth initial pluck burst for warm nylon/silk guzheng attack
    for _ in range(2):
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


def schroeder_reverb(
    buf: List[float],
    wet: float = 0.28,
    decay: float = 0.62,
    damp: float = 0.35,
) -> List[float]:
    """4-comb + 2-allpass Schroeder reverberator for cavernous anime weight."""
    n = len(buf)
    comb_delays = [1277, 1559, 1787, 2089]  # ~29ms, 35ms, 40.5ms, 47.4ms
    comb_sum = [0.0] * n

    for d_len in comb_delays:
        delay = [0.0] * d_len
        idx = 0
        lp = 0.0
        fb = decay
        d1 = 1.0 - damp
        for i in range(n):
            y = delay[idx]
            lp = y * d1 + lp * damp
            delay[idx] = buf[i] + lp * fb
            comb_sum[i] += y * 0.25
            idx += 1
            if idx == d_len:
                idx = 0

    sig = comb_sum
    for ap_len, g in ((227, 0.5), (79, 0.5)):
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

    dry = 1.0 - wet * 0.35
    return [buf[i] * dry + sig[i] * wet for i in range(n)]


def master_buffer(
    buf: List[float],
    target_peak: float = TARGET_PEAK,
    fade_in_ms: float = 5.0,
    fade_out_ms: float = 16.0,
) -> List[float]:
    n = len(buf)
    if n == 0:
        return buf

    # Remove DC offset + gentle 20 Hz 1-pole highpass (preserves 28 Hz sub-bass!)
    mean = sum(buf) / n
    hp = [0.0] * n
    r = math.exp(-TWO_PI * 18.0 / SR)
    x_prev = 0.0
    y_prev = 0.0
    for i, raw in enumerate(buf):
        x = raw - mean
        y = x - x_prev + r * y_prev
        hp[i] = y
        x_prev = x
        y_prev = y

    # Smooth raised-cosine fade-in & fade-out (>= 4ms guaranteed)
    fi = min(n // 2, max(int(0.004 * SR), int(round(fade_in_ms * 0.001 * SR))))
    fo = min(n // 2, max(int(0.008 * SR), int(round(fade_out_ms * 0.001 * SR))))
    for i in range(fi):
        g = 0.5 * (1.0 - math.cos(math.pi * i / fi))
        hp[i] *= g
    for i in range(fo):
        g = 0.5 * (1.0 - math.cos(math.pi * i / fo))
        hp[n - 1 - i] *= g

    # Peak normalize to -1.5 dBFS
    peak = max((abs(x) for x in hp), default=0.0)
    if peak > 1e-9:
        scale = target_peak / peak
        hp = [max(-0.999, min(0.999, x * scale)) for x in hp]
    return hp


# ---------------------------------------------------------------------------
# 24 Signature Anime SFX Generators
# ---------------------------------------------------------------------------

def gen_flash_dash() -> List[float]:
    """1. Toji Flash Step: crisp air-suction -> tight 105Hz->36Hz sonic vacuum pop + whip noise (~0.36s)."""
    rng = random.Random(101)
    dur = 0.36
    buf = make_buf(dur)

    # 1) Crisp 48ms air-suction transient (rising high-pass noise)
    suck_n = int(0.052 * SR)
    suck = white_noise(suck_n, rng)
    suck = biquad_sweep(suck, "bandpass", lambda t: 700.0 + 3600.0 * (t / 0.052) ** 1.6, q=2.4)
    for i in range(suck_n):
        u = i / suck_n
        suck[i] *= (u ** 1.7) * (1.0 if u < 0.88 else (1.0 - u) / 0.12)
    mix_into(buf, suck, 0.0, 0.65)

    # 2) Tight low-mid sonic vacuum pop: 105Hz -> 36Hz
    pop = chirp_sine(
        0.24, 108.0, 36.0, curve=0.55,
        amp_fn=lambda t, u: min(1.0, t / 0.004) * math.exp(-t / 0.075),
        harmonic2=0.22,
    )
    pop = soft_clip(pop, 2.2)
    mix_into(buf, pop, 0.048, 1.05)

    # 3) Filtered whip air-slice
    whip_n = int(0.28 * SR)
    whip = white_noise(whip_n, rng)
    whip = biquad_sweep(whip, "bandpass", lambda t: 3200.0 * math.exp(-t / 0.065) + 420.0, q=2.8)
    for i in range(whip_n):
        t = i / SR
        whip[i] *= min(1.0, t / 0.006) * math.exp(-t / 0.078)
    mix_into(buf, whip, 0.050, 0.90)

    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=18.0)


def gen_perfect_flash() -> List[float]:
    """2. Perfect Flash: resonant crystalline bell harmonic + crisp electric snap (~0.56s)."""
    rng = random.Random(102)
    dur = 0.56
    buf = make_buf(dur)

    # Crisp electric snap transient
    snap_n = int(0.11 * SR)
    snap = white_noise(snap_n, rng)
    snap = biquad_filter(snap, "bandpass", 4200.0, q=2.2)
    for i in range(snap_n):
        t = i / SR
        snap[i] *= min(1.0, t / 0.003) * math.exp(-t / 0.018)
    snap = soft_clip(snap, 2.8)
    mix_into(buf, snap, 0.0, 0.95)

    # Micro punch
    thump = chirp_sine(0.14, 175.0, 52.0, 0.5, lambda t, u: math.exp(-t / 0.035))
    mix_into(buf, soft_clip(thump, 1.8), 0.0, 0.72)

    # Crystalline bell harmonics (D6 + A6)
    bell1 = fm_metallic(0.52, 1174.66, [(2.756, 1.6, 0.14), (5.404, 0.7, 0.08)], decay_s=0.17, attack_s=0.003)
    bell2 = fm_metallic(0.50, 1760.0, [(2.0, 1.1, 0.16), (3.99, 0.5, 0.09)], decay_s=0.19, attack_s=0.006)
    mix_into(buf, bell1, 0.006, 0.85)
    mix_into(buf, bell2, 0.018, 0.55)

    buf = schroeder_reverb(buf, wet=0.26, decay=0.55, damp=0.25)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=25.0)


def gen_black_flash_charge() -> List[float]:
    """3. Black Flash Charge: tight rising cursed-static tension hum (~0.88s)."""
    rng = random.Random(103)
    dur = 0.88
    buf = make_buf(dur)

    # Tight rising sub-tension hum
    hum = chirp_sine(
        dur, 58.0, 148.0, curve=1.5,
        amp_fn=lambda t, u: min(1.0, t / 0.08) * (0.40 + 0.60 * (u ** 1.35)) * (1.0 + 0.16 * math.sin(TWO_PI * (9.0 + 22.0 * u) * t)),
        harmonic2=0.30, harmonic3=0.14,
    )
    mix_into(buf, soft_clip(hum, 2.2), 0.0, 0.72)

    # Crisp dry static crackle pulses accelerating toward impact
    pulse_times = [0.06, 0.17, 0.27, 0.36, 0.44, 0.51, 0.58, 0.64, 0.69, 0.74, 0.78, 0.82]
    for pt in pulse_times:
        u = pt / dur
        pn = int(0.032 * SR)
        crk = white_noise(pn, rng)
        crk = biquad_filter(crk, "bandpass", 2200.0 + 2600.0 * u + rng.uniform(-300, 300), q=4.8)
        for i in range(pn):
            t = i / SR
            crk[i] *= math.exp(-t / 0.008)
        crk = soft_clip(crk, 3.6)
        mix_into(buf, crk, pt, 0.42 + 0.56 * u)

    buf = schroeder_reverb(buf, wet=0.10, decay=0.28, damp=0.45)
    return master_buffer(buf, fade_in_ms=6.0, fade_out_ms=14.0)


def gen_black_flash_impact() -> List[float]:
    """4. SIGNATURE JJK BLACK FLASH: ultra-fast, razor-sharp, brutal bone-cracking impact (~0.52s).
    Dry transient snap + layered bone-fracture crunch bursts + tight punch sub-thud + black-lightning whip."""
    rng = random.Random(104)
    dur = 0.52
    buf = make_buf(dur)

    # Ultra-short 10ms air-bite transient right at punch contact
    bite_n = int(0.010 * SR)
    bite = biquad_filter(white_noise(bite_n, rng), "highpass", 1800.0, q=0.9)
    for i in range(bite_n):
        bite[i] *= (i / max(1, bite_n)) ** 1.4
    mix_into(buf, soft_clip(bite, 3.0), 0.0, 0.55)

    t0 = 0.008

    # 1) Brutal dry chest-punch sub-thud (148Hz -> 32Hz, ultra-tight decay, ZERO muddy drone!)
    sub = chirp_sine(
        0.26, 148.0, 32.0, curve=0.38,
        amp_fn=lambda t, u: min(1.0, t / 0.002) * math.exp(-t / 0.075),
        harmonic2=0.34, harmonic3=0.18,
    )
    mix_into(buf, soft_clip(sub, 3.4), t0, 1.28)

    # 2) Sharp physical bone-crack / dry-fracture crunch bursts (4 crisp staggered snaps)
    bone_cracks = (
        (0.000, 0.036, 1280.0, 4.2, 0.006, 1.25),
        (0.011, 0.042, 2350.0, 3.8, 0.007, 1.32),
        (0.026, 0.038, 3420.0, 4.6, 0.006, 1.05),
        (0.049, 0.034, 1820.0, 5.2, 0.005, 0.85),
        (0.068, 0.028, 4380.0, 4.0, 0.005, 0.72),
    )
    for dt, cdur, f_bp, q_bp, dec, gain in bone_cracks:
        cn = int(cdur * SR)
        crk = biquad_filter(white_noise(cn, rng), "bandpass", f_bp, q=q_bp)
        for i in range(cn):
            t = i / SR
            crk[i] *= min(1.0, t / 0.0012) * math.exp(-t / dec)
        # Hard-drive transient to sound like crisp snapping bone/hardwood
        mix_into(buf, soft_clip(crk, 5.5), t0 + dt, gain)

    # Dry wooden/bone resonant knock transient (~920Hz -> 310Hz in 22ms)
    knock = chirp_sine(
        0.045, 920.0, 310.0, curve=0.55,
        amp_fn=lambda t, u: min(1.0, t / 0.001) * math.exp(-t / 0.010),
        harmonic2=0.45,
    )
    mix_into(buf, soft_clip(knock, 3.8), t0, 0.82)
    mix_into(buf, soft_clip(knock, 3.8), t0 + 0.019, 0.56)

    # 3) Razor-sharp black-lightning whip crack (5.8kHz -> 1.3kHz fast sweep)
    whip_n = int(0.16 * SR)
    whip = biquad_sweep(white_noise(whip_n, rng), "bandpass", lambda t: 5800.0 * math.exp(-t / 0.028) + 1250.0, q=2.6)
    for i in range(whip_n):
        t = i / SR
        whip[i] *= min(1.0, t / 0.0015) * math.exp(-t / 0.036)
    mix_into(buf, soft_clip(whip, 4.4), t0 + 0.002, 0.96)

    # 4) Ultra-short dry metallic fracture glint (NO lingering screech!)
    glint = fm_metallic(
        0.16, 2180.0, [(2.43, 3.1, 0.032), (4.17, 1.8, 0.018)],
        decay_s=0.042, attack_s=0.0015, pitch_drop=1.35,
    )
    mix_into(buf, soft_clip(glint, 2.2), t0 + 0.003, 0.42)

    # Minimal tight room tail — ZERO cavernous mud!
    buf = schroeder_reverb(buf, wet=0.09, decay=0.26, damp=0.48)
    return master_buffer(buf, fade_in_ms=2.0, fade_out_ms=22.0)


def gen_heavenly_slash() -> List[float]:
    """5. Heavenly Slash: supersonic razor steel zip + delayed double-snap spatial cut (~0.66s)."""
    rng = random.Random(105)
    dur = 0.66
    buf = make_buf(dur)

    # Supersonic razor steel zip
    zip_n = int(0.24 * SR)
    z = white_noise(zip_n, rng)
    z = biquad_sweep(z, "bandpass", lambda t: 6200.0 * math.exp(-t / 0.055) + 750.0, q=4.5)
    for i in range(zip_n):
        t = i / SR
        z[i] *= min(1.0, t / 0.005) * math.exp(-t / 0.068)
    mix_into(buf, soft_clip(z, 2.0), 0.0, 0.95)

    # Razor steel harmonic *shing*
    shing = fm_metallic(0.42, 2340.0, [(1.92, 2.4, 0.10), (3.73, 1.2, 0.06)], decay_s=0.14, attack_s=0.004, pitch_drop=1.18)
    mix_into(buf, shing, 0.008, 0.65)

    # Delayed double-snap spatial cuts
    for dt, g, f0 in ((0.16, 0.95, 3600.0), (0.28, 0.78, 4400.0)):
        sn = int(0.11 * SR)
        s = white_noise(sn, rng)
        s = biquad_filter(s, "bandpass", f0, q=3.2)
        for i in range(sn):
            t = i / SR
            s[i] *= min(1.0, t / 0.002) * math.exp(-t / 0.015)
        mix_into(buf, soft_clip(s, 3.4), dt, g)
        ping = fm_metallic(0.22, f0 * 0.58, [(2.41, 1.5, 0.06)], decay_s=0.075, attack_s=0.002)
        mix_into(buf, ping, dt + 0.002, g * 0.45)

    buf = schroeder_reverb(buf, wet=0.22, decay=0.55, damp=0.30)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=24.0)


def gen_hollow_purple_charge() -> List[float]:
    """6. Hollow Purple Charge: dual beating oscillators (crystalline Azure + buzzing Crimson) converging (~1.32s)."""
    rng = random.Random(106)
    dur = 1.32
    buf = make_buf(dur)
    n = len(buf)
    inv_sr = 1.0 / SR
    sin = math.sin

    # High crystalline Azure (descending slightly into convergence)
    p_az1 = p_az2 = 0.0
    # Low buzzing Crimson (rising into unstable singularity)
    p_cr1 = p_cr2 = 0.0
    for i in range(n):
        t = i * inv_sr
        u = i / n
        env = min(1.0, t / 0.09) * (0.4 + 0.6 * (u ** 1.15))
        beat = 0.72 + 0.28 * sin(TWO_PI * (4.5 + 24.0 * (u ** 1.8)) * t)

        f_az = 1480.0 - 420.0 * (u ** 1.4)
        p_az1 += TWO_PI * f_az * inv_sr
        p_az2 += TWO_PI * (f_az * 1.503) * inv_sr
        azure = (sin(p_az1) + 0.45 * sin(p_az2)) * 0.45

        f_cr = 62.0 + 78.0 * (u ** 1.5)
        p_cr1 += TWO_PI * f_cr * inv_sr
        p_cr2 += TWO_PI * (f_cr * 2.01) * inv_sr
        crimson = math.tanh((sin(p_cr1) + 0.55 * sin(p_cr2) + 0.25 * sin(3.0 * p_cr1)) * 2.2) * 0.65

        buf[i] += (azure + crimson) * env * beat

    # Singularity air-compression pressure noise
    nz = white_noise(n, rng)
    nz = biquad_sweep(nz, "bandpass", lambda t: 320.0 + 1900.0 * ((t / dur) ** 1.7), q=3.2)
    for i in range(n):
        u = i / n
        buf[i] += nz[i] * (u ** 1.8) * 0.38

    buf = schroeder_reverb(buf, wet=0.28, decay=0.64, damp=0.32)
    return master_buffer(buf, fade_in_ms=10.0, fade_out_ms=22.0)


def gen_hollow_purple_fire() -> List[float]:
    """7. Hollow Purple Fire: reality-tearing vacuum snap -> crushing deep void bass roar +
    shattering spatial glass + crackling cosmic lightning + falling debris crunch (~1.55s)."""
    rng = random.Random(107)
    dur = 1.55
    buf = make_buf(dur)

    # Brief 28ms inward vacuum pull
    sn = int(0.028 * SR)
    suck = biquad_sweep(white_noise(sn, rng), "bandpass", lambda t: 2200.0 - 1700.0 * (t / 0.028), q=2.8)
    for i in range(sn):
        suck[i] *= (i / max(1, sn)) ** 1.5
    mix_into(buf, suck, 0.0, 0.58)

    t0 = 0.032

    # Reality-tearing spatial glass fracture (3 sharp staggered crystal cracks)
    for dt, f0, g in ((0.0, 2650.0, 0.85), (0.018, 3920.0, 0.62), (0.044, 1840.0, 0.55)):
        crack = fm_metallic(0.32, f0, [(2.31, 4.2, 0.07), (4.09, 2.6, 0.04)], decay_s=0.10, attack_s=0.0015, pitch_drop=1.42)
        mix_into(buf, soft_clip(crack, 3.0), t0 + dt, g)

    # Massive gravitational void sub-bass drop
    sub = chirp_sine(
        1.38, 122.0, 26.0, curve=0.44,
        amp_fn=lambda t, u: min(1.0, t / 0.004) * math.exp(-t / 0.44) * (1.0 + 0.16 * math.sin(TWO_PI * 17.0 * t)),
        harmonic2=0.36, harmonic3=0.18,
    )
    mix_into(buf, soft_clip(sub, 3.2), t0, 1.30)

    # Tearing void plasma roar (heavy low-mid vortex + searing cosmic high-end)
    rn = int(1.42 * SR)
    roar = white_noise(rn, rng)
    roar_lo = biquad_sweep(roar, "bandpass", lambda t: 520.0 * math.exp(-t / 0.55) + 115.0, q=1.5)
    roar_mid = biquad_sweep(roar, "bandpass", lambda t: 1850.0 * math.exp(-t / 0.35) + 460.0, q=2.2)
    roar_hi = biquad_sweep(roar, "bandpass", lambda t: 4800.0 * math.exp(-t / 0.25) + 1400.0, q=2.6)
    for i in range(rn):
        t = i / SR
        env = min(1.0, t / 0.012) * math.exp(-t / 0.44)
        wob = 0.76 + 0.24 * math.sin(TWO_PI * 15.0 * t)
        buf[int(t0 * SR) + i] += (roar_lo[i] * 1.15 + roar_mid[i] * 0.65 + roar_hi[i] * 0.42) * env * wob

    # Disintegrating debris crackles
    for k in range(10):
        pt = t0 + 0.08 + k * 0.085 + rng.uniform(-0.02, 0.02)
        dn = int(0.030 * SR)
        deb = biquad_filter(white_noise(dn, rng), "bandpass", rng.uniform(900.0, 2800.0), q=3.2)
        for i in range(dn):
            deb[i] *= math.exp(-(i / SR) / 0.008)
        mix_into(buf, soft_clip(deb, 3.0), pt, 0.28 + 0.22 * (1.0 - k / 10.0))

    buf = schroeder_reverb(buf, wet=0.28, decay=0.62, damp=0.38)
    return master_buffer(buf, fade_in_ms=3.0, fade_out_ms=42.0)


def gen_getsuga_fire() -> List[float]:
    """8. Getsuga Tensho (Kuroi Getsuga): colossal metallic Zangetsu SHING -> ferocious dark-wind
    crescent cleave roar tearing straight through the air (~0.98s)."""
    rng = random.Random(108)
    dur = 0.98
    buf = make_buf(dur)

    # 1) Massive dark-steel Zangetsu SHING harmonic + crisp air-snap blade whip
    shing1 = fm_metallic(0.42, 1860.0, [(1.62, 2.8, 0.13), (3.11, 1.6, 0.08)], decay_s=0.16, attack_s=0.003, pitch_drop=0.84)
    shing2 = fm_metallic(0.36, 3380.0, [(1.41, 1.8, 0.09)], decay_s=0.11, attack_s=0.004, pitch_drop=1.16)
    mix_into(buf, soft_clip(shing1, 1.9), 0.0, 0.95)
    mix_into(buf, shing2, 0.005, 0.68)

    # 2) Heavy spiritual slash sub-cleave roar
    boom = chirp_sine(
        0.58, 152.0, 34.0, curve=0.45,
        amp_fn=lambda t, u: min(1.0, t / 0.004) * math.exp(-t / 0.19),
        harmonic2=0.34, harmonic3=0.16,
    )
    mix_into(buf, soft_clip(boom, 3.1), 0.018, 1.18)

    # 3) Ferocious ripping crescent air-gale (wide dual-band sweep for true power + edge!)
    wn = int(0.88 * SR)
    nz = white_noise(wn, rng)
    gale_lo = biquad_sweep(nz, "bandpass", lambda t: 1450.0 * math.exp(-t / 0.22) + 210.0, q=1.5)
    gale_hi = biquad_sweep(nz, "bandpass", lambda t: 5200.0 * math.exp(-t / 0.16) + 980.0, q=2.3)
    for i in range(wn):
        t = i / SR
        env = min(1.0, t / 0.009) * math.exp(-t / 0.24)
        buf[int(0.015 * SR) + i] += (gale_lo[i] * 1.18 + gale_hi[i] * 0.72) * env

    # Gritty black-reiatsu flame crackle along the crescent wake
    crk_n = int(0.45 * SR)
    crk = biquad_filter(white_noise(crk_n, rng), "bandpass", 2900.0, q=1.8)
    for i in range(crk_n):
        t = i / SR
        crk[i] *= min(1.0, t / 0.006) * math.exp(-t / 0.14) * (0.65 + 0.35 * math.sin(TWO_PI * 38.0 * t))
    mix_into(buf, soft_clip(crk, 3.4), 0.028, 0.56)

    buf = schroeder_reverb(buf, wet=0.20, decay=0.45, damp=0.34)
    return master_buffer(buf, fade_in_ms=3.0, fade_out_ms=30.0)


def gen_senbonzakura_open() -> List[float]:
    """9. Senbonzakura Open: deep sword-sink ripple -> massive surging gale-force wind burst
    carrying a roaring tornado of shimmering steel sakura blades (~1.24s)."""
    rng = random.Random(109)
    dur = 1.24
    buf = make_buf(dur)
    n = len(buf)

    # 1) Low resonant sword-drop ripple (subtle weight anchoring the burst)
    drop = chirp_sine(0.42, 165.0, 52.0, 0.55, lambda t, u: min(1.0, t / 0.008) * math.exp(-t / 0.14), harmonic2=0.24)
    mix_into(buf, soft_clip(drop, 1.8), 0.0, 0.65)

    # 2) Massive surging gale-force wind whoosh carrying thousands of petals!
    nz1 = white_noise(n, rng)
    nz2 = white_noise(n, rng)
    gale_body = biquad_sweep(nz1, "bandpass", lambda t: 380.0 + 1850.0 * math.sin(math.pi * min(1.0, t / 0.92)), q=1.4)
    gale_edge = biquad_sweep(nz2, "bandpass", lambda t: 2600.0 + 2800.0 * math.sin(math.pi * min(1.0, t / 0.85)), q=2.2)
    for i in range(n):
        t = i / SR
        u = i / n
        swell = min(1.0, t / 0.14) * (1.0 - 0.55 * max(0.0, (u - 0.72) / 0.28))
        flutter = 0.72 + 0.28 * math.sin(TWO_PI * (11.0 + 8.0 * u) * t)
        buf[i] += (gale_body[i] * 1.35 + gale_edge[i] * 0.78) * swell * flutter

    # 3) Dense whipping steel-blade shimmer bursts sweeping past ears
    for k in range(14):
        dt = 0.08 + k * 0.072 + rng.uniform(-0.015, 0.015)
        sw_n = int(0.16 * SR)
        sw = biquad_sweep(white_noise(sw_n, rng), "bandpass",
                          lambda t, f=rng.uniform(2200.0, 4800.0): f * (0.65 + 0.7 * (t / 0.16)), q=5.5)
        for i in range(sw_n):
            u = i / sw_n
            sw[i] *= math.sin(math.pi * u)
        mix_into(buf, sw, dt, rng.uniform(0.32, 0.54))

    # Subtle steel-petal sparkle chimes layered quietly under the rushing wind
    for dt, f0, g in ((0.14, 1975.5, 0.22), (0.28, 2960.0, 0.20), (0.44, 3322.4, 0.18), (0.62, 2637.0, 0.16)):
        ch = fm_metallic(0.38, f0, [(2.76, 0.9, 0.10)], decay_s=0.14, attack_s=0.006)
        mix_into(buf, ch, dt, g)

    buf = schroeder_reverb(buf, wet=0.26, decay=0.56, damp=0.26)
    return master_buffer(buf, fade_in_ms=5.0, fade_out_ms=34.0)


def gen_senbonzakura_loop() -> List[float]:
    """10. Senbonzakura Loop: relentless sweeping wind gale carrying thousands of razor-sharp
    cherry-blossom blades rushing past (~1.32s seamless loop feel)."""
    rng = random.Random(110)
    dur = 1.32
    buf = make_buf(dur)
    n = len(buf)

    # Rich canyon-gale wind rushing continuously (multiple swirling bands!)
    nz1 = white_noise(n, rng)
    nz2 = white_noise(n, rng)
    nz3 = white_noise(n, rng)
    wind_lo = biquad_sweep(nz1, "bandpass", lambda t: 460.0 + 340.0 * math.sin(TWO_PI * 1.52 * t), q=1.5)
    wind_mid = biquad_sweep(nz2, "bandpass", lambda t: 1380.0 + 780.0 * math.cos(TWO_PI * 2.27 * t), q=2.0)
    blade_air = biquad_sweep(nz3, "bandpass", lambda t: 3600.0 + 1600.0 * math.sin(TWO_PI * 3.03 * t + 0.8), q=2.8)
    for i in range(n):
        t = i / SR
        g1 = 0.72 + 0.28 * math.sin(TWO_PI * 1.52 * t)
        g2 = 0.65 + 0.35 * math.sin(TWO_PI * 3.03 * t + 1.1)
        g3 = 0.58 + 0.42 * math.sin(TWO_PI * 6.06 * t + 0.4)
        buf[i] += wind_lo[i] * 1.25 * g1 + wind_mid[i] * 0.96 * g2 + blade_air[i] * 0.68 * g3

    # Subtle steel-petal shimmer glints buried gracefully inside the gale
    for k in range(10):
        dt = 0.04 + k * 0.122
        sw_n = int(0.11 * SR)
        sw = biquad_sweep(white_noise(sw_n, rng), "bandpass", lambda t, f=2800.0 + (k % 3) * 1100.0: f * (1.2 - 0.5 * (t / 0.11)), q=6.0)
        for i in range(sw_n):
            sw[i] *= math.sin(math.pi * (i / sw_n))
        mix_into(buf, sw, dt, 0.36)

    buf = schroeder_reverb(buf, wet=0.20, decay=0.42, damp=0.28)
    return master_buffer(buf, fade_in_ms=32.0, fade_out_ms=36.0)


def gen_senbonzakura_close() -> List[float]:
    """11. Senbonzakura Close: rushing inward wind recall collapsing cleanly into blade-sheath lock (~0.68s)."""
    rng = random.Random(111)
    dur = 0.68
    buf = make_buf(dur)

    wn = int(0.32 * SR)
    w = biquad_sweep(white_noise(wn, rng), "bandpass", lambda t: 3200.0 * math.exp(-t / 0.11) + 480.0, q=2.0)
    for i in range(wn):
        w[i] *= math.sin(math.pi * (i / wn))
    mix_into(buf, w, 0.0, 0.98)

    click = biquad_filter(white_noise(int(0.03 * SR), rng), "bandpass", 3800.0, q=2.5)
    for i in range(len(click)):
        click[i] *= math.exp(-(i / SR) / 0.006)
    mix_into(buf, soft_clip(click, 2.2), 0.24, 0.72)

    chime = fm_metallic(0.42, 1760.0, [(2.0, 1.3, 0.10), (3.5, 0.6, 0.06)], decay_s=0.14, attack_s=0.003)
    mix_into(buf, chime, 0.242, 0.80)

    buf = schroeder_reverb(buf, wet=0.22, decay=0.46, damp=0.24)
    return master_buffer(buf, fade_in_ms=6.0, fade_out_ms=25.0)


def gen_rasenshuriken_charge() -> List[float]:
    """12. Rasenshuriken Charge: clean cinematic rushing wind-vortex spin-up (smooth swirling
    Fūton blade air, ZERO harsh piercing siren oscillators) (~1.12s)."""
    rng = random.Random(112)
    dur = 1.12
    buf = make_buf(dur)
    n = len(buf)

    # Rich swirling broadband wind bands (warm body + airy slicing blade edge)
    nz1 = white_noise(n, rng)
    nz2 = white_noise(n, rng)
    nz3 = white_noise(n, rng)
    low_gale = biquad_sweep(nz1, "bandpass", lambda t: 280.0 + 460.0 * (t / dur), q=1.3)
    mid_vortex = biquad_sweep(nz2, "bandpass", lambda t: 720.0 + 980.0 * ((t / dur) ** 1.1), q=2.1)
    blade_air = biquad_sweep(nz3, "bandpass", lambda t: 2100.0 + 1850.0 * ((t / dur) ** 1.05), q=2.8)

    inv_sr = 1.0 / SR
    sin = math.sin
    for i in range(n):
        t = i * inv_sr
        u = i / n
        env = min(1.0, t / 0.10) * (0.42 + 0.58 * math.sin(min(1.0, u / 0.92) * math.pi * 0.5))
        # Soft aerodynamic 4-blade whoosh pulse (10Hz -> 24Hz, pleasant rushing air!)
        spin_rate = 10.0 + 14.0 * u
        chop = 0.62 + 0.38 * sin(TWO_PI * spin_rate * t)
        buf[i] = (low_gale[i] * 0.95 + mid_vortex[i] * 0.88 * chop + blade_air[i] * 0.44 * chop) * env

    buf = soft_clip(buf, 1.35)
    buf = schroeder_reverb(buf, wet=0.14, decay=0.36, damp=0.34)
    return master_buffer(buf, target_peak=0.72, fade_in_ms=10.0, fade_out_ms=28.0)


def gen_rasenshuriken_boom() -> List[float]:
    """13. Rasenshuriken Boom: deep wind-vortex implosion boom + wide rushing cyclone dome
    (clean cinematic air roar, ZERO ear-splitting sine whistle!) (~1.38s)."""
    rng = random.Random(113)
    dur = 1.38
    buf = make_buf(dur)
    n = len(buf)

    # Warm sub-bass pressure drop
    sub = chirp_sine(
        0.92, 108.0, 28.0, curve=0.45,
        amp_fn=lambda t, u: min(1.0, t / 0.008) * math.exp(-t / 0.32),
        harmonic2=0.22,
    )
    mix_into(buf, soft_clip(sub, 2.0), 0.010, 1.02)

    # Smooth wide cyclone wind roar + airy blade hiss tapering naturally
    nz1 = white_noise(n, rng)
    nz2 = white_noise(n, rng)
    gale = biquad_sweep(nz1, "bandpass", lambda t: 1280.0 * math.exp(-t / 0.52) + 260.0, q=1.4)
    swirl = biquad_sweep(nz2, "bandpass", lambda t: 2200.0 * math.exp(-t / 0.42) + 640.0, q=2.6)
    mist = biquad_sweep(nz2, "bandpass", lambda t: 4800.0 * math.exp(-t / 0.38) + 1800.0, q=1.8)

    inv_sr = 1.0 / SR
    for i in range(n):
        t = i * inv_sr
        u = i / n
        env = min(1.0, t / 0.020) * math.exp(-t / 0.48)
        spin_hz = 20.0 - 11.0 * u
        chop = 0.72 + 0.28 * math.sin(TWO_PI * spin_hz * t)
        buf[i] += (gale[i] * 1.12 + swirl[i] * 0.68 * chop + mist[i] * 0.38) * env

    buf = soft_clip(buf, 1.45)
    buf = schroeder_reverb(buf, wet=0.22, decay=0.48, damp=0.36)
    return master_buffer(buf, target_peak=0.78, fade_in_ms=6.0, fade_out_ms=42.0)


def gen_chidori_charge() -> List[float]:
    """14. Chidori Charge: raw crackling high-voltage plasma arc & Tesla static surge
    (real electrical sparks + tight mains buzz — NO flock of bird chirps!) (~1.05s)."""
    rng = random.Random(114)
    dur = 1.05
    buf = make_buf(dur)
    n = len(buf)
    inv_sr = 1.0 / SR

    # 1) Grounded 100Hz/200Hz electrical transformer arc buzz (gritty ionized air core)
    buzz_nz = biquad_filter(white_noise(n, rng), "bandpass", 1650.0, q=1.5)
    for i in range(n):
        t = i * inv_sr
        u = i / n
        env = min(1.0, t / 0.05) * (0.50 + 0.50 * (u ** 0.8))
        # Saw/clipped transformer hum
        hum = math.tanh((math.sin(TWO_PI * 100.0 * t) + 0.72 * math.sin(TWO_PI * 200.0 * t)
                         + 0.40 * math.sin(TWO_PI * 300.0 * t)) * 2.6) * 0.24
        # Ionized air flutter at 60Hz
        mod = 0.55 + 0.45 * abs(math.sin(TWO_PI * 30.0 * t))
        buf[i] += (hum + buzz_nz[i] * 0.32) * env * mod

    # 2) Sharp erratic high-voltage spark pops & lightning crackles (true electricity!)
    for k in range(52):
        dt = rng.uniform(0.01, dur - 0.035)
        u = dt / dur
        pn = int(rng.uniform(0.004, 0.018) * SR)
        f_bp = rng.uniform(1800.0, 6800.0)
        pop = biquad_filter(white_noise(pn, rng), "bandpass", f_bp, q=rng.uniform(1.6, 3.6))
        for i in range(pn):
            t = i * inv_sr
            pop[i] *= min(1.0, t / 0.0008) * math.exp(-t / rng.uniform(0.0018, 0.0055))
        mix_into(buf, soft_clip(pop, 4.8), dt, rng.uniform(0.45, 0.95) * (0.65 + 0.35 * u))

    # 3) Just 4 crisp short electrostatic plasma zaps (subtle signature sheen, ZERO bird flock!)
    for dt in (0.14, 0.36, 0.62, 0.84):
        zn = int(0.055 * SR)
        zap_nz = biquad_sweep(white_noise(zn, rng), "bandpass",
                              lambda t: 4200.0 - 2200.0 * (t / 0.055), q=4.5, update_step=16)
        for i in range(zn):
            t = i * inv_sr
            zap_nz[i] *= math.exp(-t / 0.018)
        mix_into(buf, soft_clip(zap_nz, 3.4), dt, 0.58)

    buf = schroeder_reverb(buf, wet=0.14, decay=0.32, damp=0.35)
    return master_buffer(buf, target_peak=0.80, fade_in_ms=4.0, fade_out_ms=22.0)


def gen_chidori_lunge() -> List[float]:
    """15. Chidori Lunge: explosive high-voltage thunderbolt spear crack + sizzling plasma arc
    rip + punchy sub-bass lightning impact (ZERO bird whistle!) (~0.72s)."""
    rng = random.Random(115)
    dur = 0.72
    buf = make_buf(dur)
    inv_sr = 1.0 / SR

    # 1) Sharp blinding lightning bolt whip-crack
    cn = int(0.16 * SR)
    crack = biquad_sweep(white_noise(cn, rng), "bandpass", lambda t: 5400.0 * math.exp(-t / 0.030) + 1150.0, q=1.5)
    for i in range(cn):
        t = i * inv_sr
        crack[i] *= min(1.0, t / 0.0015) * math.exp(-t / 0.028)
    mix_into(buf, soft_clip(crack, 4.6), 0.0, 1.18)

    # 2) Heavy thunderclap sub-punch
    punch = chirp_sine(0.36, 165.0, 34.0, 0.42, lambda t, u: min(1.0, t / 0.002) * math.exp(-t / 0.095),
                       harmonic2=0.34, harmonic3=0.16)
    mix_into(buf, soft_clip(punch, 2.9), 0.0, 1.08)

    # 3) Sizzling electric arc discharge trailing through ionized air
    sn = int(0.56 * SR)
    sizzle = biquad_sweep(white_noise(sn, rng), "bandpass", lambda t: 4600.0 * math.exp(-t / 0.14) + 880.0, q=2.0)
    for i in range(sn):
        t = i * inv_sr
        sizzle[i] *= min(1.0, t / 0.004) * math.exp(-t / 0.16) * (0.55 + 0.45 * abs(math.sin(TWO_PI * 44.0 * t)))
    mix_into(buf, soft_clip(sizzle, 3.6), 0.012, 0.86)

    # Erratic follow-up spark pops
    for k in range(18):
        dt = 0.04 + k * 0.026 + rng.uniform(-0.008, 0.008)
        pn = int(0.012 * SR)
        pop = biquad_filter(white_noise(pn, rng), "bandpass", rng.uniform(2200.0, 6200.0), q=2.8)
        for i in range(pn):
            pop[i] *= math.exp(-(i * inv_sr) / 0.0032)
        mix_into(buf, soft_clip(pop, 4.5), dt, 0.55 * (1.0 - k / 20.0))

    buf = schroeder_reverb(buf, wet=0.18, decay=0.40, damp=0.34)
    return master_buffer(buf, target_peak=0.82, fade_in_ms=3.0, fade_out_ms=26.0)


def gen_solar_judgment() -> List[float]:
    """16. Solar Judgment: roaring sun-flame dragon sweep + crystalline dimensional glass-shatter slash chimes (~1.26s)."""
    rng = random.Random(116)
    dur = 1.26
    buf = make_buf(dur)
    n = len(buf)

    # Roaring sun-flame dragon sweep
    nz = white_noise(n, rng)
    flame_lo = biquad_sweep(nz, "bandpass", lambda t: 220.0 + 480.0 * math.sin(math.pi * min(1.0, t / 0.85)), q=1.5)
    flame_hi = biquad_sweep(nz, "bandpass", lambda t: 1600.0 * math.exp(-t / 0.45) + 450.0, q=2.0)
    for i in range(n):
        t = i / SR
        env = min(1.0, t / 0.05) * math.exp(-t / 0.42)
        buf[i] += (flame_lo[i] * 0.95 + flame_hi[i] * 0.45) * env

    # Heat-wave sub boom
    sub = chirp_sine(0.75, 96.0, 34.0, 0.55, lambda t, u: min(1.0, t / 0.01) * math.exp(-t / 0.26), harmonic2=0.25)
    mix_into(buf, soft_clip(sub, 2.2), 0.03, 0.88)

    # Crystalline dimensional glass-shatter slash chimes
    shards = [
        (0.08, 2637.0, 0.52),
        (0.14, 3520.0, 0.48),
        (0.21, 4186.0, 0.45),
        (0.30, 3136.0, 0.42),
        (0.40, 4698.6, 0.36),
    ]
    for dt, f0, g in shards:
        sh = fm_metallic(0.48, f0, [(2.41, 2.1, 0.10), (4.18, 1.1, 0.06)], decay_s=0.16, attack_s=0.002)
        mix_into(buf, sh, dt, g)

    buf = schroeder_reverb(buf, wet=0.34, decay=0.68, damp=0.26)
    return master_buffer(buf, fade_in_ms=5.0, fade_out_ms=42.0)


def gen_conqueror_wrath() -> List[float]:
    """17. Conqueror Wrath: menacing deep sub-bass Haki thrum -> sky-splitting thunder crack & heavy shockwave slam (~1.42s)."""
    rng = random.Random(117)
    dur = 1.42
    buf = make_buf(dur)

    # 0.00 - 0.38s: Menacing deep sub-bass Haki thrum
    thrum = chirp_sine(
        0.40, 34.0, 56.0, curve=1.2,
        amp_fn=lambda t, u: min(1.0, t / 0.06) * (0.65 + 0.35 * math.sin(TWO_PI * 11.0 * t)),
        harmonic2=0.38, harmonic3=0.18,
    )
    mix_into(buf, soft_clip(thrum, 2.5), 0.0, 0.78)

    t0 = 0.36

    # Sky-splitting thunder crack
    tn = int(0.95 * SR)
    thunder = white_noise(tn, rng)
    crack = biquad_filter(thunder[: int(0.14 * SR)], "bandpass", 2800.0, q=1.4)
    for i in range(len(crack)):
        t = i / SR
        crack[i] *= min(1.0, t / 0.002) * math.exp(-t / 0.025)
    mix_into(buf, soft_clip(crack, 4.2), t0, 1.12)

    rumble = biquad_sweep(thunder, "lowpass", lambda t: 900.0 * math.exp(-t / 0.30) + 140.0, q=1.0)
    for i in range(tn):
        t = i / SR
        rumble[i] *= min(1.0, t / 0.012) * math.exp(-t / 0.34)
    mix_into(buf, soft_clip(rumble, 2.0), t0 + 0.01, 0.92)

    # Heavy Haki shockwave slam
    slam = chirp_sine(0.95, 125.0, 28.0, 0.42, lambda t, u: min(1.0, t / 0.004) * math.exp(-t / 0.32), harmonic2=0.30)
    mix_into(buf, soft_clip(slam, 2.8), t0, 1.20)

    buf = schroeder_reverb(buf, wet=0.20, decay=0.46, damp=0.40)
    return master_buffer(buf, fade_in_ms=6.0, fade_out_ms=32.0)


def gen_azure_lotus_open() -> List[float]:
    """18. Azure Lotus Open: synthetic pentatonic guzheng plucked arpeggio + ringing jade sword resonance (~1.16s)."""
    rng = random.Random(118)
    dur = 1.16
    buf = make_buf(dur)

    # D major pentatonic guzheng arpeggio (D4, E4, F#4, A4, B4, D5, E5, A5)
    notes = [
        (0.00, 293.66, 0.55),
        (0.06, 329.63, 0.58),
        (0.12, 369.99, 0.62),
        (0.18, 440.00, 0.66),
        (0.24, 493.88, 0.68),
        (0.30, 587.33, 0.72),
        (0.37, 659.25, 0.68),
        (0.45, 880.00, 0.75),
    ]
    for dt, f0, g in notes:
        pl = karplus_strong(0.68, f0, damping=0.9968, brightness=0.58, rng=rng)
        mix_into(buf, pl, dt, g)

    # Ringing jade sword resonance
    jade1 = fm_metallic(0.85, 1174.66, [(2.0, 0.85, 0.22), (3.01, 0.4, 0.14)], decay_s=0.30, attack_s=0.015)
    jade2 = fm_metallic(0.75, 1760.0, [(2.0, 0.6, 0.18)], decay_s=0.25, attack_s=0.020)
    mix_into(buf, jade1, 0.18, 0.50)
    mix_into(buf, jade2, 0.30, 0.36)

    buf = schroeder_reverb(buf, wet=0.32, decay=0.66, damp=0.22)
    return master_buffer(buf, fade_in_ms=5.0, fade_out_ms=38.0)


def gen_azure_lotus_strike() -> List[float]:
    """19. Azure Lotus Strike: clean whistling flying-sword zip + sharp metallic ping (~0.46s)."""
    rng = random.Random(119)
    dur = 0.46
    buf = make_buf(dur)

    # Whistling flying-sword zip
    wn = int(0.26 * SR)
    whistle_nz = biquad_sweep(white_noise(wn, rng), "bandpass", lambda t: 3100.0 * math.exp(-t / 0.085) + 650.0, q=9.0)
    whistle_sn = chirp_sine(0.22, 2900.0, 720.0, 0.65, lambda t, u: math.sin(math.pi * u) * 0.42)
    for i in range(wn):
        u = i / wn
        whistle_nz[i] *= math.sin(math.pi * u)
    mix_into(buf, whistle_nz, 0.0, 0.78)
    mix_into(buf, whistle_sn, 0.0, 0.65)

    # Sharp metallic jade-steel ping
    ping = fm_metallic(0.36, 2349.3, [(2.12, 1.8, 0.08), (3.85, 0.9, 0.05)], decay_s=0.11, attack_s=0.002)
    mix_into(buf, ping, 0.075, 0.90)

    buf = schroeder_reverb(buf, wet=0.22, decay=0.50, damp=0.22)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=22.0)


def gen_azure_lotus_plunge() -> List[float]:
    """20. Azure Lotus Plunge: razor-sharp descending celestial sword wind scream -> colossal
    crystalline-jade impact boom + heroic steel resonance (NO dull temple bell!) (~1.18s)."""
    rng = random.Random(120)
    dur = 1.18
    buf = make_buf(dur)

    # 0.00 - 0.24s: Fast descending celestial sword air-cleave
    dn = int(0.26 * SR)
    air = biquad_sweep(white_noise(dn, rng), "bandpass", lambda t: 3800.0 * math.exp(-t / 0.11) + 460.0, q=3.2)
    for i in range(dn):
        u = i / dn
        air[i] *= (0.35 + 0.65 * u)
    mix_into(buf, air, 0.0, 0.82)

    t0 = 0.23

    # Heavy sub-bass earth-cleaving shockwave
    sub = chirp_sine(0.84, 132.0, 28.0, 0.42, lambda t, u: min(1.0, t / 0.003) * math.exp(-t / 0.28),
                       harmonic2=0.30, harmonic3=0.14)
    mix_into(buf, soft_clip(sub, 2.8), t0, 1.18)

    # Sharp steel-blade heaven-cleave roar + crystalline jade ring
    roar_n = int(0.76 * SR)
    roar = biquad_sweep(white_noise(roar_n, rng), "bandpass", lambda t: 1850.0 * math.exp(-t / 0.26) + 280.0, q=1.6)
    for i in range(roar_n):
        t = i / SR
        roar[i] *= min(1.0, t / 0.006) * math.exp(-t / 0.24)
    mix_into(buf, soft_clip(roar, 2.1), t0, 0.88)

    blade_ring = fm_metallic(0.68, 1318.5, [(1.99, 1.6, 0.14), (3.02, 0.8, 0.09)], decay_s=0.22, attack_s=0.002)
    mix_into(buf, blade_ring, t0 + 0.002, 0.52)

    buf = schroeder_reverb(buf, wet=0.24, decay=0.52, damp=0.32)
    return master_buffer(buf, target_peak=0.80, fade_in_ms=4.0, fade_out_ms=36.0)


def gen_fury_lotus_charge() -> List[float]:
    """21. Fury Lotus Charge: volatile sub-bass flame compression + crackling spatial glass stress (~1.32s)."""
    rng = random.Random(121)
    dur = 1.32
    buf = make_buf(dur)
    n = len(buf)

    # Volatile sub-bass flame compression
    sub = chirp_sine(
        dur, 52.0, 108.0, curve=1.5,
        amp_fn=lambda t, u: min(1.0, t / 0.10) * (0.45 + 0.55 * u) * (0.8 + 0.2 * math.sin(TWO_PI * (9.0 + 16.0 * u) * t)),
        harmonic2=0.32,
    )
    mix_into(buf, soft_clip(sub, 2.3), 0.0, 0.85)

    # Turbulent flame pressure roar
    nz = white_noise(n, rng)
    fl = biquad_sweep(nz, "bandpass", lambda t: 260.0 + 720.0 * ((t / dur) ** 1.4), q=1.8)
    for i in range(n):
        u = i / n
        buf[i] += fl[i] * (0.30 + 0.70 * (u ** 1.2)) * 0.55

    # Accelerating spatial glass stress cracks
    cracks = [0.14, 0.31, 0.46, 0.59, 0.70, 0.80, 0.88, 0.95, 1.02, 1.08, 1.13, 1.18, 1.22]
    for pt in cracks:
        u = pt / dur
        gl = fm_metallic(0.08, 2800.0 + 1800.0 * u + rng.uniform(-300, 300), [(2.31, 2.6, 0.02)], decay_s=0.022, attack_s=0.001)
        mix_into(buf, soft_clip(gl, 2.4), pt, 0.30 + 0.45 * u)

    buf = schroeder_reverb(buf, wet=0.25, decay=0.58, damp=0.35)
    return master_buffer(buf, fade_in_ms=10.0, fade_out_ms=22.0)


def gen_fury_lotus_boom() -> List[float]:
    """22. Fury Lotus Boom: 40ms silence vacuum -> cataclysmic fiery shockwave boom + roaring flame echo (~1.62s)."""
    rng = random.Random(122)
    dur = 1.62
    buf = make_buf(dur)

    # 0.000 - 0.040s: dramatic silence/vacuum micro-suction
    vn = int(0.028 * SR)
    vac = biquad_sweep(white_noise(vn, rng), "bandpass", lambda t: 1200.0 - 900.0 * (t / 0.028), q=2.2)
    for i in range(vn):
        vac[i] *= (1.0 - i / vn) * 0.25
    mix_into(buf, vac, 0.0, 0.35)

    t0 = 0.042  # Cataclysmic detonation after 40ms vacuum

    # Massive fiery sub shockwave
    sub = chirp_sine(
        1.35, 118.0, 28.0, curve=0.40,
        amp_fn=lambda t, u: min(1.0, t / 0.004) * math.exp(-t / 0.44),
        harmonic2=0.34, harmonic3=0.16,
    )
    mix_into(buf, soft_clip(sub, 3.0), t0, 1.25)

    # Broadband fiery blast + billowing flame echo
    rn = int(1.54 * SR)
    nz = white_noise(rn, rng)
    blast = biquad_sweep(nz, "lowpass", lambda t: 2800.0 * math.exp(-t / 0.22) + 260.0, q=0.9)
    crackle = biquad_filter(nz, "bandpass", 3600.0, q=2.0)
    for i in range(rn):
        t = i / SR
        b_env = min(1.0, t / 0.008) * math.exp(-t / 0.46)
        c_env = min(1.0, t / 0.004) * math.exp(-t / 0.18)
        billow = 0.82 + 0.18 * math.sin(TWO_PI * 7.5 * t)
        buf[int(t0 * SR) + i] += (blast[i] * b_env * billow * 0.98 + crackle[i] * c_env * 0.42)

    buf = schroeder_reverb(buf, wet=0.38, decay=0.76, damp=0.40)
    return master_buffer(buf, fade_in_ms=4.0, fade_out_ms=55.0)


def gen_sovereign_avatar_open() -> List[float]:
    """23. Sovereign Avatar Open: heroic golden-qi armor ascension surge + deep resonant
    sub-bass shockwave + warm brass-harmonic aura ignition (NO monotonous temple bell!) (~1.18s)."""
    rng = random.Random(123)
    dur = 1.18
    buf = make_buf(dur)
    n = len(buf)
    inv_sr = 1.0 / SR
    sin = math.sin

    # 1) Grounded heroic sub-bass barrier drop (142Hz -> 36Hz)
    boom = chirp_sine(0.72, 142.0, 36.0, 0.44, lambda t, u: min(1.0, t / 0.006) * math.exp(-t / 0.26),
                      harmonic2=0.26)
    mix_into(buf, soft_clip(boom, 2.3), 0.0, 1.05)

    # 2) Rising golden qi wind-surge sweeping upward into barrier lock
    wn = int(0.88 * SR)
    wind = biquad_sweep(white_noise(wn, rng), "bandpass", lambda t: 320.0 + 1850.0 * ((t / 0.88) ** 0.8), q=1.8)
    for i in range(wn):
        u = i / wn
        wind[i] *= math.sin(math.pi * min(1.0, u / 0.92)) * (0.45 + 0.55 * u)
    mix_into(buf, wind, 0.0, 0.72)

    # 3) Warm heroic fifth-chord harmonic swell (A2 + E3 + A3 + E4 — noble golden aura, zero clangy bell!)
    pad = make_buf(dur)
    chord = [110.0, 164.81, 220.0, 329.63]
    for f in chord:
        for detune in (-0.004, 0.004):
            freq = f * (1.0 + detune)
            for i in range(n):
                t = i * inv_sr
                u = i / n
                env = min(1.0, t / 0.14) * math.exp(-max(0.0, u - 0.22) * 2.8)
                pad[i] += (sin(TWO_PI * freq * t) + 0.28 * sin(TWO_PI * 2.0 * freq * t)) * env * 0.14
    pad = biquad_filter(pad, "lowpass", 1250.0, q=0.9)
    mix_into(buf, pad, 0.02, 1.10)

    buf = schroeder_reverb(buf, wet=0.28, decay=0.58, damp=0.34)
    return master_buffer(buf, target_peak=0.78, fade_in_ms=6.0, fade_out_ms=40.0)


def gen_sovereign_avatar_wave() -> List[float]:
    """24. Sovereign Avatar Wave: crisp seismic golden shockwave slam + earthen crunch (~0.56s)."""
    rng = random.Random(124)
    dur = 0.56
    buf = make_buf(dur)

    # Crisp seismic shockwave thud
    thud = chirp_sine(0.42, 128.0, 32.0, 0.42, lambda t, u: min(1.0, t / 0.003) * math.exp(-t / 0.14), harmonic2=0.28)
    mix_into(buf, soft_clip(thud, 2.5), 0.0, 1.15)

    # Earthen sweep crunch
    cn = int(0.32 * SR)
    crunch = biquad_sweep(white_noise(cn, rng), "bandpass", lambda t: 1450.0 * math.exp(-t / 0.08) + 220.0, q=1.4)
    for i in range(cn):
        t = i / SR
        crunch[i] *= min(1.0, t / 0.004) * math.exp(-t / 0.095)
    mix_into(buf, soft_clip(crunch, 2.1), 0.0, 0.85)

    # Subtle airy shimmer tail (no temple bell ring!)
    shimmer = biquad_sweep(white_noise(int(0.28 * SR), rng), "bandpass",
                           lambda t: 2800.0 * math.exp(-t / 0.12) + 950.0, q=3.2)
    for i in range(len(shimmer)):
        shimmer[i] *= math.exp(-(i / SR) / 0.10)
    mix_into(buf, shimmer, 0.01, 0.36)

    buf = schroeder_reverb(buf, wet=0.18, decay=0.40, damp=0.38)
    return master_buffer(buf, target_peak=0.78, fade_in_ms=4.0, fade_out_ms=26.0)


# ---------------------------------------------------------------------------
# Registry of all 24 Anime SFX
# ---------------------------------------------------------------------------

SOUNDS: List[Tuple[str, Callable[[], List[float]]]] = [
    ("flash_dash", gen_flash_dash),
    ("perfect_flash", gen_perfect_flash),
    ("black_flash_charge", gen_black_flash_charge),
    ("black_flash_impact", gen_black_flash_impact),
    ("heavenly_slash", gen_heavenly_slash),
    ("hollow_purple_charge", gen_hollow_purple_charge),
    ("hollow_purple_fire", gen_hollow_purple_fire),
    ("getsuga_fire", gen_getsuga_fire),
    ("senbonzakura_open", gen_senbonzakura_open),
    ("senbonzakura_loop", gen_senbonzakura_loop),
    ("senbonzakura_close", gen_senbonzakura_close),
    ("rasenshuriken_charge", gen_rasenshuriken_charge),
    ("rasenshuriken_boom", gen_rasenshuriken_boom),
    ("chidori_charge", gen_chidori_charge),
    ("chidori_lunge", gen_chidori_lunge),
    ("solar_judgment", gen_solar_judgment),
    ("conqueror_wrath", gen_conqueror_wrath),
    ("azure_lotus_open", gen_azure_lotus_open),
    ("azure_lotus_strike", gen_azure_lotus_strike),
    ("azure_lotus_plunge", gen_azure_lotus_plunge),
    ("fury_lotus_charge", gen_fury_lotus_charge),
    ("fury_lotus_boom", gen_fury_lotus_boom),
    ("sovereign_avatar_open", gen_sovereign_avatar_open),
    ("sovereign_avatar_wave", gen_sovereign_avatar_wave),
]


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


def probe_ogg(ogg_path: Path) -> Tuple[str, float, int]:
    cmd = [
        "ffprobe", "-v", "error",
        "-select_streams", "a:0",
        "-show_entries", "stream=codec_name:format=duration",
        "-of", "json",
        str(ogg_path),
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"ffprobe failed for {ogg_path.name}: {res.stderr}")
    data = json.loads(res.stdout)
    codec = data["streams"][0]["codec_name"]
    duration = float(data["format"]["duration"])
    size = ogg_path.stat().st_size
    return codec, duration, size


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    scratch = Path(os.environ.get("ANIME_SFX_SCRATCH", str(DEFAULT_SCRATCH)))
    scratch.mkdir(parents=True, exist_ok=True)

    print(f"Synthesizing {len(SOUNDS)} anime SFX -> {OUT_DIR}")
    failures = 0
    for idx, (name, gen_fn) in enumerate(SOUNDS, start=1):
        wav_path = scratch / f"_tmp_anime_{name}.wav"
        ogg_path = OUT_DIR / f"{name}.ogg"
        try:
            samples = gen_fn()
            write_wav(wav_path, samples)
            encode_ogg(wav_path, ogg_path)
            codec, dur, size = probe_ogg(ogg_path)
            ok = (codec == "vorbis") and (dur > 0.30) and (size > 4096)
            status = "OK" if ok else "FAIL"
            if not ok:
                failures += 1
            print(f"[{idx:02d}/24] {name:24s} | {codec:6s} | {dur:5.2f}s | {size:6d} B | {status}")
        finally:
            if wav_path.exists():
                wav_path.unlink()

    if failures:
        print(f"ERROR: {failures} files failed verification!", file=sys.stderr)
        return 1
    print("All 24 anime SFX generated and verified successfully.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
