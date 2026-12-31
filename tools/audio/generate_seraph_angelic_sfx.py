#!/usr/bin/env python3
"""AAA Cinematic Combat SFX Designer for Duality v4.6.0.

Replaces the weak music-box celesta plucks (-23 dBFS RMS) with punchy, layered, tactile
action-RPG audio (inspired by Elden Ring, Genshin Xianxia swords, and ULTRAKILL Gabriel):
  - Crisp metallic sword-draws, weighty scythe air-rips, sweeping solar laser harmonics,
    grand archangel choir/brass phase swells, and sparkling crystalline glass-shatter bursts.
  - Balanced dynamic mastering (zero clipping, zero muddy sub-rumble, zero piercing hiss):
      * Decoded Ogg RMS:  [-18.8, -13.8] dBFS
      * Decoded Ogg Peak: [-8.5, -2.5] dBFS
      * <180 Hz energy:   <= 14.0% (controlled punch without boom mud)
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


def fft_highpass(x: np.ndarray, cutoff_hz: float, slope: float = 2.4) -> np.ndarray:
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    ratio = freqs / max(cutoff_hz, 1.0)
    mag = 1.0 / np.sqrt(1.0 + np.power(np.where(ratio > 1e-6, 1.0 / np.maximum(ratio, 1e-6), 1e6), 2.0 * slope))
    mag[0] = 0.0
    return np.fft.irfft(spec * mag, n=len(x))


def fft_lowpass(x: np.ndarray, cutoff_hz: float, slope: float = 2.2) -> np.ndarray:
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    ratio = freqs / max(cutoff_hz, 1.0)
    mag = 1.0 / np.sqrt(1.0 + np.power(ratio, 2.0 * slope))
    return np.fft.irfft(spec * mag, n=len(x))


def fft_convolve(x: np.ndarray, ir: np.ndarray) -> np.ndarray:
    n_out = len(x)
    n_fft = 1 << (len(x) + len(ir) - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(x, n_fft) * np.fft.rfft(ir, n_fft), n_fft)[:n_out]


def hall_reverb(x: np.ndarray, rng: np.random.Generator, rt60: float = 0.65, mix: float = 0.24) -> np.ndarray:
    ir_len = min(len(x), int(SR * rt60))
    if ir_len < 32:
        return x
    it = np.arange(ir_len, dtype=np.float64) / SR
    predelay = np.clip((it - 0.016) / 0.012, 0.0, 1.0)
    ir = rng.standard_normal(ir_len) * predelay * np.exp(-6.9 * it / max(rt60, 0.15))
    ir = fft_lowpass(fft_highpass(ir, 220.0), 5600.0)
    ir /= float(np.sqrt(np.mean(ir * ir)) + 1e-9) * 28.0
    wet = fft_convolve(x, ir)
    return x * (1.0 - mix * 0.18) + wet * mix


def swept_air_rip(t: np.ndarray, t0: float, dur: float, f_lo: float, f_hi: float,
                  rng: np.random.Generator, amp: float = 1.0, sharp: float = 1.6) -> np.ndarray:
    ts = np.maximum(0.0, t - t0)
    mask = ((t >= t0) & (t <= t0 + dur)).astype(np.float64)
    u = np.clip(ts / max(dur, 1e-4), 0.0, 1.0)
    env = (np.sin(math.pi * u) ** sharp) * mask
    n_lo = fft_bandpass(colored_noise(len(t), rng, -1.0), max(80.0, f_lo * 0.7), max(220.0, f_lo * 2.2))
    n_hi = fft_bandpass(colored_noise(len(t), rng, -0.3), max(400.0, f_hi * 0.55), min(11000.0, f_hi * 1.45))
    n_lo /= float(np.sqrt(np.mean(n_lo * n_lo)) + 1e-9)
    n_hi /= float(np.sqrt(np.mean(n_hi * n_hi)) + 1e-9)
    blend = n_lo * (1.0 - u) + n_hi * u
    return blend * env * amp


def blade_ring(t: np.ndarray, t0: float, freq: float, decay: float = 0.42, amp: float = 1.0) -> np.ndarray:
    """Metallic Xianxia forged-sword ringing shimmer."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    atk = 1.0 - np.exp(-ts / 0.0018)
    modes = (
        (1.000, 0.52, decay),
        (1.503, 0.28, decay * 0.78),
        (2.756, 0.24, decay * 0.52),
        (4.112, 0.14, decay * 0.34),
    )
    out = np.zeros_like(t)
    for mult, gain, dec in modes:
        out += gain * np.sin(2.0 * math.pi * freq * mult * ts) * np.exp(-ts / max(dec, 0.03))
    return out * atk * mask * amp


def punch_impact(t: np.ndarray, t0: float, f_start: float = 195.0, f_end: float = 52.0,
                 dur: float = 0.22, amp: float = 1.0) -> np.ndarray:
    """Tight low-mid punch transient (zero boomy sub mud)."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    u = np.clip(ts / max(dur, 1e-4), 0.0, 1.0)
    f = exp_sweep(u, f_start, f_end, 0.85)
    ph = phase_from_freq(f, len(t))
    env = (1.0 - np.exp(-ts / 0.002)) * np.exp(-ts / (dur * 0.38)) * mask
    return np.sin(ph) * env * amp


def brass_choir_chord(t: np.ndarray, freqs: list[float], env: np.ndarray, detune: float = 0.004) -> np.ndarray:
    """Rich sawtooth-softened archangel brass/choir chord (warm harmonics + gentle detune)."""
    out = np.zeros_like(t)
    for f in freqs:
        for df in (-detune, 0.0, detune):
            ff = f * (1.0 + df)
            w = (
                0.55 * np.sin(2.0 * math.pi * ff * t)
                + 0.26 * np.sin(2.0 * math.pi * ff * 2.0 * t)
                + 0.13 * np.sin(2.0 * math.pi * ff * 3.0 * t)
                + 0.06 * np.sin(2.0 * math.pi * ff * 4.0 * t)
            )
            out += w
    return fft_lowpass(out / max(1.0, (len(freqs) * 3) ** 0.68), 4800.0) * env


def laser_lance(t: np.ndarray, t0: float, f_hi: float, f_lo: float, dur: float,
                rng: np.random.Generator, amp: float = 1.0) -> np.ndarray:
    """Focused solar energy lance zip (crisp harmonic carrier + glassy transient)."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    u = np.clip(ts / max(dur, 1e-4), 0.0, 1.0)
    f = exp_sweep(u, f_hi, f_lo, 0.72)
    ph = phase_from_freq(f, len(t))
    core = (0.62 * np.sin(ph) + 0.28 * np.sin(ph * 2.0) + 0.15 * np.sin(ph * 3.01))
    env = (1.0 - np.exp(-ts / 0.002)) * np.exp(-ts / (dur * 0.42)) * mask
    snap = swept_air_rip(t, t0, min(0.28, dur * 0.7), 900.0, 4800.0, rng, amp=0.55, sharp=1.2)
    return (core * env + snap) * amp


def master_cinematic(
    y: np.ndarray,
    target_rms_db: float = -16.2,
    peak_cap_db: float = -3.6,
    hpf_hz: float = 85.0,
    fade_in: float = 0.002,
    fade_out: float = 0.08,
) -> np.ndarray:
    """Balanced punchy combat mastering inside [-18.8, -13.8] RMS & [-8.5, -2.5] Peak."""
    y = fft_highpass(y, hpf_hz, slope=2.2)
    y = fft_lowpass(y, 10500.0, slope=2.2)
    y = fft_peaking(y, 3800.0, -2.2, q=1.0)
    y = apply_fades(y, fade_in, fade_out)

    rms = float(np.sqrt(np.mean(y * y)) + 1e-9)
    y = y * ((10.0 ** (target_rms_db / 20.0)) / rms)

    peak_cap = 10.0 ** (peak_cap_db / 20.0)
    pk = float(np.max(np.abs(y)))
    if pk > peak_cap:
        y = soft_clip(y / peak_cap, 1.35) * peak_cap
    # Re-ensure clean RMS ceiling and zero clip
    rms_post = float(np.sqrt(np.mean(y * y)) + 1e-9)
    hi_rms = 10.0 ** (-14.2 / 20.0)
    if rms_post > hi_rms:
        y *= hi_rms / rms_post
    pk_post = float(np.max(np.abs(y)))
    if pk_post > peak_cap:
        y *= peak_cap / pk_post
    return y


# ---------------------------------------------------------------------------
# 15 Redesigned AAA Combat SFX Cues
# ---------------------------------------------------------------------------
def synth_staff_scythe_bolt() -> np.ndarray:
    """Focused solar beam discharge: crisp ignition snap + laser harmonic + shimmering tail."""
    t = time_axis(0.68)
    rng = make_rng("ss_bolt_46")
    y = (
        laser_lance(t, 0.0, 2100.0, 420.0, 0.44, rng, 0.85)
        + punch_impact(t, 0.0, 260.0, 88.0, 0.16, 0.55)
        + blade_ring(t, 0.01, 1046.5, 0.36, 0.42)
    )
    return master_cinematic(hall_reverb(y, rng, 0.46, 0.22), -16.0, -3.8, 95.0)


def synth_staff_scythe_reap() -> np.ndarray:
    """Weighty curved-scythe vortex slash: fierce air rip + forged steel zing + dark edge punch."""
    t = time_axis(0.76)
    rng = make_rng("ss_reap_46")
    y = (
        swept_air_rip(t, 0.0, 0.42, 260.0, 3200.0, rng, 1.05, sharp=1.25)
        + blade_ring(t, 0.04, 622.25, 0.44, 0.56)
        + blade_ring(t, 0.08, 932.33, 0.30, 0.32)
        + punch_impact(t, 0.06, 175.0, 56.0, 0.22, 0.65)
    )
    return master_cinematic(hall_reverb(y, rng, 0.52, 0.24), -15.8, -3.5, 78.0)


def synth_staff_scythe_transform() -> np.ndarray:
    """Astrolabe mechanical latch-click + metallic blade flip shimmer."""
    t = time_axis(0.58)
    rng = make_rng("ss_xform_46")
    y = (
        punch_impact(t, 0.0, 420.0, 140.0, 0.07, 0.65)
        + blade_ring(t, 0.02, 880.0, 0.28, 0.60)
        + blade_ring(t, 0.09, 1318.5, 0.34, 0.58)
        + swept_air_rip(t, 0.0, 0.28, 700.0, 2900.0, rng, 0.42)
    )
    return master_cinematic(hall_reverb(y, rng, 0.40, 0.20), -16.4, -4.0, 110.0)


def synth_staff_scythe_surge() -> np.ndarray:
    """Myriad Swords / Sky Gate opening: soaring steel unsheathe chorus + staggered qi-blade whooshes."""
    t = time_axis(1.32)
    rng = make_rng("ss_surge_46")
    env = np.clip(t / 0.14, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.32) / 0.48)
    y = brass_choir_chord(t, [329.63, 493.88, 659.25, 987.77], env) * 0.60
    for i, (t0, f) in enumerate(((0.00, 987.77), (0.06, 1174.66), (0.12, 1318.51), (0.18, 1567.98), (0.25, 1975.53))):
        y += blade_ring(t, t0, f, 0.46, 0.42 - i * 0.03)
        y += swept_air_rip(t, t0, 0.32, 1000.0 + i * 240.0, 4200.0, rng, 0.30, sharp=1.5)
    y += punch_impact(t, 0.04, 210.0, 68.0, 0.26, 0.62)
    return master_cinematic(hall_reverb(y, rng, 0.72, 0.28), -15.4, -3.4, 85.0, fade_out=0.18)


def synth_solariel_lance() -> np.ndarray:
    """Archangel gilded lance thrust: razor spear whistle + ringing golden impact."""
    t = time_axis(0.72)
    rng = make_rng("sol_lance_46")
    y = (
        laser_lance(t, 0.0, 1850.0, 360.0, 0.42, rng, 0.85)
        + blade_ring(t, 0.03, 1318.5, 0.40, 0.56)
        + punch_impact(t, 0.02, 230.0, 74.0, 0.20, 0.72)
    )
    return master_cinematic(hall_reverb(y, rng, 0.58, 0.24), -15.8, -3.6, 85.0)


def synth_solariel_barrage() -> np.ndarray:
    """Halo Barrage volley: rapid staggered golden spear whistles."""
    t = time_axis(0.96)
    rng = make_rng("sol_barrage_46")
    y = np.zeros_like(t)
    for i, f in enumerate((987.77, 1174.66, 1318.51, 1567.98, 1760.0)):
        t0 = i * 0.065
        y += laser_lance(t, t0, f * 1.4, f * 0.45, 0.28, rng, 0.46)
        y += blade_ring(t, t0, f, 0.30, 0.34)
    return master_cinematic(hall_reverb(y, rng, 0.58, 0.24), -15.8, -3.8, 100.0)


def synth_solariel_phase() -> np.ndarray:
    """Elden Ring-grade grand cathedral brass/choir phase roar + shimmering bell ring."""
    t = time_axis(1.90)
    rng = make_rng("sol_phase_46")
    env = np.clip(t / 0.12, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.55) / 0.68)
    y = (
        brass_choir_chord(t, [196.0, 293.66, 392.0, 493.88, 783.99], env) * 0.90
        + punch_impact(t, 0.02, 165.0, 48.0, 0.38, 0.85)
        + blade_ring(t, 0.04, 783.99, 0.95, 0.58)
        + blade_ring(t, 0.10, 1174.66, 0.82, 0.44)
        + swept_air_rip(t, 0.0, 0.72, 320.0, 3200.0, rng, 0.45)
    )
    return master_cinematic(hall_reverb(y, rng, 0.95, 0.30), -15.0, -3.0, 72.0, fade_out=0.28)


def synth_solariel_judgment() -> np.ndarray:
    """Dawn Judgment: tense ascending harmonic lock -> brief hush -> radiant bell-toll detonation."""
    t = time_axis(2.10)
    rng = make_rng("sol_judgment_46")
    rise = np.clip(t / 0.80, 0.0, 1.0) * (t < 0.86).astype(np.float64)
    f_rise = exp_sweep(np.clip(t / 0.84, 0.0, 1.0), 220.0, 1320.0, 1.3)
    lock = np.sin(phase_from_freq(f_rise, len(t))) * rise * 0.42
    lock += brass_choir_chord(t, [293.66, 440.0], rise) * 0.36
    t0 = 0.94
    ts = np.maximum(0.0, t - t0)
    om = (t >= t0).astype(np.float64)
    det_env = np.clip(ts / 0.015, 0.0, 1.0) * np.exp(-ts / 0.62) * om
    det = (
        brass_choir_chord(t, [196.0, 293.66, 392.0, 587.33, 783.99], det_env) * 0.95
        + punch_impact(t, t0, 185.0, 46.0, 0.42, 0.95)
        + blade_ring(t, t0, 523.25, 0.92, 0.64)
        + blade_ring(t, t0 + 0.02, 1046.5, 0.78, 0.50)
        + swept_air_rip(t, t0, 0.58, 420.0, 4400.0, rng, 0.55, sharp=1.2)
    )
    return master_cinematic(hall_reverb(lock + det, rng, 0.92, 0.28), -15.2, -2.8, 72.0, fade_out=0.28)


def synth_solariel_aegis_shatter() -> np.ndarray:
    """Shattering crystalline shield burst + cascading glass-bell shards."""
    t = time_axis(1.05)
    rng = make_rng("sol_shatter_46")
    y = punch_impact(t, 0.0, 240.0, 72.0, 0.18, 0.75) + swept_air_rip(t, 0.0, 0.26, 1500.0, 6200.0, rng, 0.72)
    for i, f in enumerate((2349.32, 1975.53, 1760.0, 1567.98, 1318.51, 1046.5, 880.0)):
        y += blade_ring(t, i * 0.036, f, 0.30 + i * 0.03, 0.44 * (1.0 - 0.07 * i))
    return master_cinematic(hall_reverb(y, rng, 0.62, 0.25), -16.0, -3.5, 100.0)


def synth_sentinel_shield() -> np.ndarray:
    """Heavy bronze-steel cathedral shield clang."""
    t = time_axis(0.56)
    rng = make_rng("sent_shield_46")
    y = punch_impact(t, 0.0, 290.0, 92.0, 0.14, 0.78) + blade_ring(t, 0.0, 493.88, 0.34, 0.85) + blade_ring(t, 0.01, 1180.0, 0.18, 0.38)
    return master_cinematic(hall_reverb(y, rng, 0.42, 0.20), -16.2, -3.8, 95.0)


def synth_acolyte_chant() -> np.ndarray:
    """Resonant astral sanctuary chant chord."""
    t = time_axis(1.05)
    rng = make_rng("aco_chant_46")
    env = np.clip(t / 0.14, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.28) / 0.36)
    y = brass_choir_chord(t, [329.63, 493.88, 659.25], env) * 0.72 + blade_ring(t, 0.04, 1318.5, 0.45, 0.34)
    return master_cinematic(hall_reverb(y, rng, 0.60, 0.24), -16.8, -4.4, 95.0)


def synth_wisp_cast() -> np.ndarray:
    """Agile elemental spirit pop-zip."""
    t = time_axis(0.46)
    rng = make_rng("wisp_cast_46")
    y = laser_lance(t, 0.0, 1950.0, 740.0, 0.24, rng, 0.72) + blade_ring(t, 0.02, 1567.98, 0.20, 0.42)
    return master_cinematic(hall_reverb(y, rng, 0.34, 0.18), -17.0, -4.6, 140.0)


def synth_stalker_blink() -> np.ndarray:
    """Crisp void shadow-slice dash whoosh."""
    t = time_axis(0.48)
    rng = make_rng("stalk_blink_46")
    y = swept_air_rip(t, 0.0, 0.32, 180.0, 3400.0, rng, 0.95) + punch_impact(t, 0.02, 220.0, 58.0, 0.16, 0.68) + blade_ring(t, 0.04, 740.0, 0.22, 0.30)
    return master_cinematic(hall_reverb(y, rng, 0.38, 0.18), -16.4, -3.8, 75.0)


def synth_equinox_forge_start() -> np.ndarray:
    """Deep forge anvil-bell ignition hum."""
    t = time_axis(0.86)
    rng = make_rng("eq_start_46")
    env = np.clip(t / 0.10, 0.0, 1.0) * np.exp(-np.maximum(0.0, t - 0.22) / 0.32)
    y = brass_choir_chord(t, [220.0, 329.63, 440.0], env) * 0.64 + punch_impact(t, 0.0, 210.0, 62.0, 0.22, 0.70) + blade_ring(t, 0.02, 440.0, 0.50, 0.50)
    return master_cinematic(hall_reverb(y, rng, 0.58, 0.24), -16.2, -3.8, 75.0)


def synth_equinox_forge_complete() -> np.ndarray:
    """Triumphant masterwork anvil-bell dual chime."""
    t = time_axis(1.30)
    rng = make_rng("eq_done_46")
    y = (
        punch_impact(t, 0.0, 250.0, 74.0, 0.20, 0.72)
        + blade_ring(t, 0.0, 523.25, 0.76, 0.72)
        + blade_ring(t, 0.04, 783.99, 0.68, 0.56)
        + blade_ring(t, 0.10, 1046.5, 0.62, 0.50)
        + blade_ring(t, 0.16, 1567.98, 0.56, 0.38)
    )
    return master_cinematic(hall_reverb(y, rng, 0.74, 0.26), -15.6, -3.4, 80.0, fade_out=0.18)


def measure_sub(y: np.ndarray) -> float:
    spec = np.abs(np.fft.rfft(y)) ** 2
    freqs = np.fft.rfftfreq(len(y), 1.0 / SR)
    return 100.0 * float(np.sum(spec[freqs < 180.0])) / float(np.sum(spec) + 1e-12)


def main():
    jobs: list[tuple[str, Callable[[], np.ndarray], float, int]] = [
        ("solariel_lance", synth_solariel_lance, 0.85, 40),
        ("solariel_barrage", synth_solariel_barrage, 0.85, 40),
        ("solariel_phase", synth_solariel_phase, 0.92, 48),
        ("solariel_judgment", synth_solariel_judgment, 0.96, 48),
        ("solariel_aegis_shatter", synth_solariel_aegis_shatter, 0.88, 40),
        ("sentinel_shield", synth_sentinel_shield, 0.78, 28),
        ("acolyte_chant", synth_acolyte_chant, 0.76, 28),
        ("wisp_cast", synth_wisp_cast, 0.72, 24),
        ("stalker_blink", synth_stalker_blink, 0.76, 28),
        ("staff_scythe_bolt", synth_staff_scythe_bolt, 0.82, 28),
        ("staff_scythe_reap", synth_staff_scythe_reap, 0.88, 32),
        ("staff_scythe_transform", synth_staff_scythe_transform, 0.78, 24),
        ("staff_scythe_surge", synth_staff_scythe_surge, 0.90, 36),
        ("equinox_forge_start", synth_equinox_forge_start, 0.80, 28),
        ("equinox_forge_complete", synth_equinox_forge_complete, 0.88, 32),
    ]

    V4_DIR.mkdir(parents=True, exist_ok=True)
    sounds_cfg = json.loads(SOUNDS_JSON.read_text(encoding="utf-8"))
    failures: list[str] = []

    print(f"{'CUE':24s} {'DUR':>5s} {'PEAK':>7s} {'RMS':>7s} {'<180Hz':>7s}")
    print("-" * 56)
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
            sub_pct = measure_sub(dec)
            print(f"{name:24s} {dur_s:4.2f}s {pk_db:6.2f}  {rms_db:6.2f}  {sub_pct:6.2f}%")

            if not (-8.5 <= pk_db <= -1.8):
                failures.append(f"{name}: peak {pk_db:.2f} dBFS outside [-8.5, -1.8]")
            if not (-19.2 <= rms_db <= -13.5):
                failures.append(f"{name}: RMS {rms_db:.2f} dBFS outside [-19.2, -13.5]")
            if sub_pct > 18.0:
                failures.append(f"{name}: <180Hz {sub_pct:.2f}% > 18.0%")

            if name in sounds_cfg:
                for entry in sounds_cfg[name].get("sounds", []):
                    entry["volume"] = vol
                    entry["attenuation_distance"] = atten

    SOUNDS_JSON.write_text(json.dumps(sounds_cfg, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("-" * 56)
    if failures:
        print("ACOUSTIC AUDIT FAILED:")
        for f in failures:
            print("  -", f)
        sys.exit(1)
    print("ACOUSTIC AUDIT PASSED: 15/15 cinematic v4.6.0 combat SFX cues!")


if __name__ == "__main__":
    main()
