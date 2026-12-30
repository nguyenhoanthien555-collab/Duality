#!/usr/bin/env python3
"""Procedural AAA Sound-Effects Generator for Duality v3.0.0.

Generates 21 mono 44.1 kHz Ogg Vorbis (-q:a 6) SFX with full ffprobe + ffmpeg decode verification:
  - assets/duality/sounds/eclipse/  (6 Eclipse Martial Arts SFX)
  - assets/duality/sounds/weapon/   (12 Faction Weapon Active/Impact SFX)
  - assets/duality/sounds/trident/  (3 Primordial Trident SFX)

Also renders a spectrogram + waveform verification sheet to tools/scratch/v3_audio_audit.png.
"""

from __future__ import annotations

import math
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, List, Tuple

import numpy as np

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO_ROOT / "tools" / "audio"))
from generate_overhaul_sfx import (
    SR,
    SOUNDS_ROOT,
    adsr,
    apply_fades,
    bandlimited_pulse,
    bandlimited_saw,
    colored_noise,
    comb_flanger,
    dc_block,
    exp_sweep,
    fft_bandpass,
    fft_peaking,
    fft_shelf,
    lerp_curve,
    make_rng,
    phase_from_freq,
    render_spectrogram_grid,
    stft_filter,
    time_axis,
)

# Check if encode/decode helpers exist in generate_overhaul_sfx or define lightweight wrappers
import json
import subprocess
import wave


def dbfs(val: float) -> float:
    return 20.0 * math.log10(max(val, 1e-12))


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
        "-ac", "1", "-ar", str(SR),
        "-c:a", "libvorbis", "-q:a", "6",
        str(ogg_path),
    ]
    subprocess.run(cmd, check=True)


def decode_ogg_to_f32(ogg_path: Path) -> np.ndarray:
    cmd = [
        "ffmpeg", "-hide_banner", "-loglevel", "error",
        "-i", str(ogg_path),
        "-f", "f32le", "-acodec", "pcm_f32le", "-ac", "1", "-ar", str(SR),
        "pipe:1",
    ]
    res = subprocess.run(cmd, check=True, stdout=subprocess.PIPE)
    return np.frombuffer(res.stdout, dtype="<f4").astype(np.float64)


def probe_ogg(ogg_path: Path) -> dict:
    cmd = [
        "ffprobe", "-v", "error",
        "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,channels,sample_rate,duration",
        "-of", "json",
        str(ogg_path),
    ]
    res = subprocess.run(cmd, check=True, stdout=subprocess.PIPE, text=True)
    data = json.loads(res.stdout)
    return data["streams"][0]


def soft_clip(x: np.ndarray, drive: float = 1.4) -> np.ndarray:
    return np.tanh(x * drive) / math.tanh(drive)


def metallic_partials(t: np.ndarray, f0: float, ratios: List[Tuple[float, float, float]]) -> np.ndarray:
    """Sum of decaying metallic partials: list of (freq_mult, amp, decay_s)."""
    out = np.zeros_like(t)
    for mult, amp, dec in ratios:
        out += amp * np.sin(2.0 * np.pi * (f0 * mult) * t) * np.exp(-t / max(dec, 1e-4))
    return out


def sub_punch(t: np.ndarray, f_start: float, f_end: float, decay_s: float, dur_sweep: float = 0.08) -> np.ndarray:
    f = f_end + (f_start - f_end) * np.exp(-t / max(dur_sweep, 1e-4))
    ph = phase_from_freq(f, len(t))
    return np.sin(ph) * np.exp(-t / max(decay_s, 1e-4))


def finish(x: np.ndarray, fade_in: float = 0.003, fade_out: float = 0.025) -> np.ndarray:
    y = dc_block(x, 24.0)
    y = apply_fades(y, fade_in_s=fade_in, fade_out_s=fade_out)
    pk = float(np.max(np.abs(y)))
    if pk > 1e-9:
        y = y / pk
    return y


# =============================================================================
# 6 ECLIPSE MARTIAL ARTS SFX (Where Winds Meet Wuxia + Solar-Lunar Steel)
# =============================================================================

def synth_eclipse_qi_charge() -> np.ndarray:
    dur = 1.35
    t = time_axis(dur)
    rng = make_rng("eclipse_qi_charge")
    # Rising internal Qi wind swirl
    n_pink = colored_noise(len(t), rng, -3.5)
    fc = exp_sweep(t, 240.0, 1450.0, dur)
    swirl = stft_filter(n_pink, fc, bw_oct=0.85, q_boost=1.4) * lerp_curve(t, [(0, 0), (0.2, 0.45), (1.05, 1.0), (1.35, 0.1)])
    # Singing bronze-bowl & solar-lunar sword harmonic hum
    f_hum = exp_sweep(t, 165.0, 293.66, dur)  # E3 -> D4
    ph = phase_from_freq(f_hum, len(t))
    bowl = (0.55 * np.sin(ph) + 0.30 * np.sin(ph * 2.004) + 0.18 * np.sin(ph * 3.01) + 0.10 * np.sin(ph * 4.52))
    bowl *= lerp_curve(t, [(0, 0), (0.15, 0.5), (1.1, 1.0), (1.35, 0.0)])
    # Subtle beating tremor
    trem = 0.85 + 0.15 * np.sin(2.0 * np.pi * (5.0 + 9.0 * t / dur) * t)
    y = (0.55 * swirl + 0.65 * bowl) * trem
    y = fft_peaking(y, 920.0, 3.0, q=1.5)
    return finish(y, 0.02, 0.06)


def synth_eclipse_perfect_ping() -> np.ndarray:
    dur = 0.55
    t = time_axis(dur)
    rng = make_rng("eclipse_perfect_ping")
    # Crisp solar-gold crystalline bell ping (A6 + E7 + harmonic shimmer)
    bell = metallic_partials(t, 1174.66, [
        (1.0, 0.85, 0.28), (1.5, 0.60, 0.22), (2.003, 0.50, 0.18),
        (2.756, 0.32, 0.11), (3.98, 0.20, 0.07), (5.42, 0.12, 0.04),
    ])
    # Razor flash air-snap transient at t=0
    snap = fft_bandpass(colored_noise(len(t), rng, 0.0), lo=2800.0, hi=12000.0) * np.exp(-t / 0.014)
    # Warm sub-harmonic body so it isn't thin
    body = np.sin(2.0 * np.pi * 587.33 * t) * np.exp(-t / 0.14)
    y = 0.72 * bell + 0.42 * snap + 0.28 * body
    return finish(y, 0.001, 0.04)


def synth_eclipse_parry() -> np.ndarray:
    dur = 0.60
    t = time_axis(dur)
    rng = make_rng("eclipse_parry")
    # Explosive forged-steel sword deflect clang!
    fm_mod = np.sin(2.0 * np.pi * 1340.0 * t) * np.exp(-t / 0.055) * 4.5
    clang = np.sin(2.0 * np.pi * 920.0 * t + fm_mod) * np.exp(-t / 0.09)
    ring = metallic_partials(t, 740.0, [
        (1.0, 0.55, 0.32), (1.414, 0.45, 0.24), (2.23, 0.40, 0.20),
        (3.18, 0.30, 0.14), (4.76, 0.22, 0.08),
    ])
    sparks = fft_bandpass(colored_noise(len(t), rng, 1.5), lo=3200.0, hi=13500.0) * np.exp(-t / 0.032)
    punch = sub_punch(t, 210.0, 62.0, 0.065, 0.025)
    y = soft_clip(0.85 * clang + 0.65 * ring + 0.60 * sparks + 0.75 * punch, 1.5)
    return finish(y, 0.001, 0.04)


def synth_eclipse_dash() -> np.ndarray:
    dur = 0.42
    t = time_axis(dur)
    rng = make_rng("eclipse_dash")
    # Silky martial wind-step whoosh with sharp Doppler sweep
    noise = colored_noise(len(t), rng, -2.5)
    fc = lerp_curve(t, [(0.0, 380.0), (0.09, 2700.0), (0.24, 950.0), (0.42, 260.0)])
    whoosh = stft_filter(noise, fc, bw_oct=1.05, q_boost=0.8) * adsr(t, 0.02, 0.14, 0.0, 0.10)
    # Subtle silk-steel edge whistle
    f_wh = exp_sweep(t, 1600.0, 520.0, dur)
    whistle = np.sin(phase_from_freq(f_wh, len(t))) * adsr(t, 0.015, 0.10, 0.0, 0.08) * 0.22
    punch = sub_punch(t, 145.0, 48.0, 0.07, 0.03) * 0.45
    y = whoosh + whistle + punch
    return finish(y, 0.003, 0.03)


def synth_eclipse_wave() -> np.ndarray:
    dur = 0.78
    t = time_axis(dur)
    rng = make_rng("eclipse_wave")
    # Crescent Sword Wave: sharp initial blade-air slice + soaring resonant energy arc
    noise = colored_noise(len(t), rng, -2.0)
    fc = lerp_curve(t, [(0.0, 2900.0), (0.14, 1650.0), (0.48, 640.0), (0.78, 260.0)])
    slice_air = stft_filter(noise, fc, bw_oct=0.95, q_boost=1.2) * adsr(t, 0.012, 0.26, 0.08, 0.16)
    # Resonant dual-tone crescent chord gliding downward
    f1 = exp_sweep(t, 680.0, 210.0, dur)
    f2 = exp_sweep(t, 1020.0, 315.0, dur)
    saw = bandlimited_saw(phase_from_freq(f1, len(t)), f1, harmonics=12, rolloff=0.5)
    harm = np.sin(phase_from_freq(f2, len(t)))
    arc = (0.55 * saw + 0.45 * harm) * adsr(t, 0.015, 0.28, 0.05, 0.18)
    arc = comb_flanger(arc, 2.0 + 3.5 * (t / dur), feedback=0.25, mix=0.45)
    sub = sub_punch(t, 170.0, 52.0, 0.14, 0.05) * 0.55
    y = soft_clip(0.75 * slice_air + 0.65 * arc + sub, 1.35)
    return finish(y, 0.002, 0.04)


def synth_eclipse_sheathe_pop() -> np.ndarray:
    dur = 0.68
    t = time_axis(dur)
    rng = make_rng("eclipse_sheathe_pop")
    # 1) Crisp steel scabbard click at t=0.0..0.14s
    click_ring = metallic_partials(t, 1980.0, [(1.0, 0.8, 0.055), (1.73, 0.5, 0.04), (2.82, 0.35, 0.025)])
    click_snap = fft_bandpass(colored_noise(len(t), rng, 0.0), lo=2400.0, hi=9500.0) * np.exp(-t / 0.012)
    sheathe = (0.65 * click_ring + 0.50 * click_snap) * (t < 0.22)
    # 2) Dramatic silent beat (0.14..0.24s) then sudden dimensional Eclipse POP burst at t=0.24s!
    tp = np.maximum(0.0, t - 0.24)
    active = (t >= 0.24).astype(np.float64)
    pop_sub = sub_punch(tp, 195.0, 38.0, 0.22, 0.055) * active
    pop_crack = fft_bandpass(colored_noise(len(t), rng, -1.5), lo=800.0, hi=8500.0) * np.exp(-tp / 0.055) * active
    pop_bell = metallic_partials(tp, 523.25, [(1.0, 0.5, 0.30), (1.5, 0.4, 0.25), (2.0, 0.35, 0.22), (3.0, 0.2, 0.14)]) * active
    y = soft_clip(0.75 * sheathe + 1.05 * pop_sub + 0.65 * pop_crack + 0.55 * pop_bell, 1.45)
    return finish(y, 0.001, 0.04)


# =============================================================================
# 12 FACTION WEAPON ACTIVE / IMPACT SFX
# =============================================================================

def synth_godslayer_cleave() -> np.ndarray:
    dur = 0.95
    t = time_axis(dur)
    rng = make_rng("godslayer_cleave")
    # Monumental heavy deicide greatsword air-cleave + golden-crimson wrath roar
    noise = colored_noise(len(t), rng, -3.2)
    fc = lerp_curve(t, [(0.0, 260.0), (0.14, 1850.0), (0.38, 720.0), (0.95, 190.0)])
    cleave = stft_filter(noise, fc, bw_oct=1.1, q_boost=1.0) * adsr(t, 0.03, 0.34, 0.08, 0.20)
    # Brassy regal deicide harmonic chord (D2 + A2 + F#3)
    f_root = exp_sweep(t, 146.83, 110.0, dur)
    brass = (
        0.55 * bandlimited_saw(phase_from_freq(f_root, len(t)), f_root, harmonics=16, rolloff=0.45)
        + 0.35 * bandlimited_saw(phase_from_freq(f_root * 1.5, len(t)), f_root * 1.5, harmonics=12, rolloff=0.6)
    )
    brass = fft_bandpass(brass, lo=90.0, hi=2800.0) * adsr(t, 0.04, 0.38, 0.1, 0.22)
    # Metallic crown chime shimmer on release
    chime = metallic_partials(np.maximum(0.0, t - 0.08), 880.0, [(1.0, 0.45, 0.32), (1.5, 0.35, 0.26), (2.4, 0.2, 0.16)]) * (t >= 0.08)
    sub = sub_punch(t, 130.0, 36.0, 0.24, 0.09)
    y = soft_clip(0.80 * cleave + 0.65 * brass + 0.40 * chime + 0.75 * sub, 1.5)
    return finish(y, 0.004, 0.05)


def synth_godslayer_hit() -> np.ndarray:
    dur = 0.52
    t = time_axis(dur)
    rng = make_rng("godslayer_hit")
    # Titanic deicide impact: sub-thump + shattered golden metal crunch
    sub = sub_punch(t, 165.0, 34.0, 0.18, 0.045)
    crunch = fft_bandpass(colored_noise(len(t), rng, -1.2), lo=350.0, hi=6800.0) * np.exp(-t / 0.055)
    metal = metallic_partials(t, 620.0, [(1.0, 0.6, 0.22), (1.62, 0.45, 0.16), (2.71, 0.35, 0.10), (4.15, 0.25, 0.06)])
    y = soft_clip(1.05 * sub + 0.72 * crunch + 0.58 * metal, 1.65)
    return finish(y, 0.001, 0.03)


def synth_aegis_slam() -> np.ndarray:
    dur = 0.82
    t = time_axis(dur)
    rng = make_rng("aegis_slam")
    # Heavy obsidian shield slam + gravity-well violet dome implosion
    slam_sub = sub_punch(t, 145.0, 30.0, 0.28, 0.07)
    shield_clang = metallic_partials(t, 310.0, [(1.0, 0.7, 0.24), (1.47, 0.5, 0.18), (2.19, 0.35, 0.12)])
    # Gravity dome shimmer sweeping down then blooming
    n_br = colored_noise(len(t), rng, -4.0)
    fc = lerp_curve(t, [(0.0, 1400.0), (0.18, 320.0), (0.45, 980.0), (0.82, 220.0)])
    dome = stft_filter(n_br, fc, bw_oct=0.85, q_boost=1.6) * adsr(t, 0.01, 0.35, 0.12, 0.20)
    void_hum = np.sin(phase_from_freq(exp_sweep(t, 196.0, 73.4, dur), len(t))) * adsr(t, 0.02, 0.32, 0.1, 0.18)
    y = soft_clip(1.0 * slam_sub + 0.55 * shield_clang + 0.65 * dome + 0.50 * void_hum, 1.5)
    return finish(y, 0.002, 0.05)


def synth_thunderheart_slam() -> np.ndarray:
    dur = 0.95
    t = time_axis(dur)
    rng = make_rng("thunderheart_slam")
    # Immediate tick-0 Skybreaker lightning crack + plasma snap + rolling bass thunder!
    crack = fft_bandpass(colored_noise(len(t), rng, 0.5), lo=900.0, hi=14000.0) * np.exp(-t / 0.032)
    # Jagged electric spark bursts across 0.02..0.28s
    zaps = np.zeros_like(t)
    for zt in (0.02, 0.07, 0.13, 0.21):
        dt = np.maximum(0.0, t - zt)
        m = (t >= zt)
        zf = exp_sweep(dt, 3400.0, 420.0, 0.055)
        zaps += np.sin(phase_from_freq(zf, len(t))) * np.exp(-dt / 0.018) * m * 0.45
    # Deep rolling thunder boom
    rumble_n = fft_bandpass(colored_noise(len(t), rng, -5.5), lo=35.0, hi=320.0)
    rumble = rumble_n * lerp_curve(t, [(0.0, 0.9), (0.12, 1.0), (0.45, 0.65), (0.95, 0.0)])
    sub = sub_punch(t, 155.0, 32.0, 0.26, 0.06)
    y = soft_clip(0.90 * crack + 0.65 * zaps + 0.85 * rumble + 0.95 * sub, 1.7)
    return finish(y, 0.001, 0.06)


def synth_bloodfire_overdrive() -> np.ndarray:
    dur = 0.88
    t = time_axis(dur)
    rng = make_rng("bloodfire_overdrive")
    # Fierce crimson furnace ignition + roaring flame rush + blade heat-hiss
    n_fire = colored_noise(len(t), rng, -2.8)
    fc = lerp_curve(t, [(0.0, 220.0), (0.16, 1750.0), (0.50, 1100.0), (0.88, 340.0)])
    roar = stft_filter(n_fire, fc, bw_oct=1.25, q_boost=0.9) * adsr(t, 0.03, 0.36, 0.14, 0.20)
    # Double crimson blood-pulse thump
    hb1 = sub_punch(t, 140.0, 42.0, 0.11, 0.04)
    t2 = np.maximum(0.0, t - 0.16)
    hb2 = sub_punch(t2, 165.0, 38.0, 0.16, 0.045) * (t >= 0.16)
    # Fiery metallic blade sear
    hiss = fft_bandpass(colored_noise(len(t), rng, 1.0), lo=2800.0, hi=10500.0) * adsr(t, 0.05, 0.28, 0.08, 0.18)
    # Rising furnace saw growl
    f_g = exp_sweep(t, 92.0, 185.0, dur)
    growl = fft_bandpass(bandlimited_saw(phase_from_freq(f_g, len(t)), f_g, 14, 0.4), lo=80.0, hi=1200.0) * adsr(t, 0.04, 0.35, 0.1, 0.2)
    y = soft_clip(0.80 * roar + 0.85 * (hb1 + hb2) + 0.42 * hiss + 0.50 * growl, 1.55)
    return finish(y, 0.002, 0.05)


def synth_stormchain_arc() -> np.ndarray:
    dur = 0.65
    t = time_axis(dur)
    rng = make_rng("stormchain_arc")
    # Whip-chain metallic rattle + multi-link crackling lightning tether arcs!
    whip_n = colored_noise(len(t), rng, -1.5)
    fc = lerp_curve(t, [(0.0, 500.0), (0.08, 4200.0), (0.28, 1800.0), (0.65, 650.0)])
    whip = stft_filter(whip_n, fc, bw_oct=0.9, q_boost=1.2) * adsr(t, 0.01, 0.22, 0.05, 0.12)
    # 5 rapid metallic chain clinks + electric snaps
    chains = np.zeros_like(t)
    for idx, ct in enumerate((0.0, 0.06, 0.13, 0.21, 0.31)):
        dt = np.maximum(0.0, t - ct)
        m = (t >= ct)
        chains += metallic_partials(dt, 1480.0 + idx * 140.0, [(1.0, 0.5, 0.045), (1.79, 0.35, 0.03), (2.63, 0.25, 0.02)]) * m
        # Electric arc buzz on each chain jump
        buzz = bandlimited_pulse(phase_from_freq(180.0 + idx * 55.0, len(t)), 180.0 + idx * 55.0, harmonics=16, duty=0.22)
        chains += fft_bandpass(buzz, lo=900.0, hi=7500.0) * np.exp(-dt / 0.042) * m * 0.48
    y = soft_clip(0.70 * whip + 0.85 * chains, 1.45)
    return finish(y, 0.001, 0.04)


def synth_astral_lunge() -> np.ndarray:
    dur = 0.48
    t = time_axis(dur)
    rng = make_rng("astral_lunge")
    # Sleek starlight rapier lunge: fast whistling thrust + shimmering constellation arpeggio
    noise = colored_noise(len(t), rng, -1.8)
    fc = lerp_curve(t, [(0.0, 750.0), (0.07, 4600.0), (0.22, 1800.0), (0.48, 520.0)])
    thrust = stft_filter(noise, fc, bw_oct=0.85, q_boost=1.0) * adsr(t, 0.008, 0.16, 0.02, 0.09)
    # Rising celestial star-glint chord (E5, B5, F#6, B6)
    stars = np.zeros_like(t)
    for k, freq in enumerate((659.25, 987.77, 1479.98, 1975.53)):
        st = k * 0.035
        dt = np.maximum(0.0, t - st)
        stars += np.sin(2.0 * np.pi * freq * dt) * np.exp(-dt / 0.15) * (t >= st) * (0.42 - k * 0.06)
    y = 0.72 * thrust + 0.78 * stars
    return finish(y, 0.002, 0.035)


def synth_leviathan_riptide() -> np.ndarray:
    dur = 0.85
    t = time_axis(dur)
    rng = make_rng("leviathan_riptide")
    # Abyssal sea-vortex riptide suction + crushing tidal surge + deep aquatic resonance
    water = colored_noise(len(t), rng, -3.5)
    fc = lerp_curve(t, [(0.0, 280.0), (0.24, 1550.0), (0.48, 2200.0), (0.85, 320.0)])
    surge = stft_filter(water, fc, bw_oct=1.15, q_boost=1.4) * adsr(t, 0.03, 0.36, 0.12, 0.22)
    surge = comb_flanger(surge, 3.0 + 4.5 * np.sin(2.0 * np.pi * 2.5 * t), feedback=0.35, mix=0.55)
    # Deep abyssal leviathan resonant glissando
    f_lev = exp_sweep(t, 220.0, 92.0, dur)
    call = (np.sin(phase_from_freq(f_lev, len(t))) + 0.4 * np.sin(phase_from_freq(f_lev * 2.0, len(t)))) * adsr(t, 0.05, 0.34, 0.1, 0.20)
    # Crisp splashing droplets
    spray = fft_bandpass(colored_noise(len(t), rng, 0.0), lo=2200.0, hi=9500.0) * (0.5 + 0.5 * np.sin(2.0 * np.pi * 16.0 * t)) * adsr(t, 0.06, 0.25, 0.04, 0.18)
    y = soft_clip(0.82 * surge + 0.55 * call + 0.38 * spray, 1.35)
    return finish(y, 0.004, 0.05)


def synth_umbral_blink() -> np.ndarray:
    dur = 0.45
    t = time_axis(dur)
    rng = make_rng("umbral_blink")
    # Snappy vacuum shadow-fold + razor dark-dagger reappearance
    # Reverse-suction shadow pull (0..0.14s)
    rev_n = colored_noise(len(t), rng, -2.5)
    fc = lerp_curve(t, [(0.0, 1800.0), (0.12, 260.0), (0.18, 3600.0), (0.45, 420.0)])
    whoosh = stft_filter(rev_n, fc, bw_oct=0.95, q_boost=1.4) * lerp_curve(t, [(0.0, 0.2), (0.13, 0.85), (0.18, 1.0), (0.45, 0.0)])
    # Shadow-fold sub pop at t=0.14s
    tp = np.maximum(0.0, t - 0.14)
    pop = sub_punch(tp, 185.0, 44.0, 0.11, 0.035) * (t >= 0.14)
    # Dark whisper metallic slice
    whisper = metallic_partials(tp, 1240.0, [(1.0, 0.4, 0.11), (1.37, 0.32, 0.09), (2.11, 0.2, 0.06)]) * (t >= 0.14)
    y = soft_clip(0.75 * whoosh + 0.90 * pop + 0.52 * whisper, 1.45)
    return finish(y, 0.003, 0.03)


def synth_soulreaper_arc() -> np.ndarray:
    dur = 0.78
    t = time_axis(dur)
    rng = make_rng("soulreaper_arc")
    # Massive sweeping death-scythe arc + ominous spectral soul bell toll!
    air = colored_noise(len(t), rng, -2.8)
    fc = lerp_curve(t, [(0.0, 320.0), (0.16, 2350.0), (0.42, 820.0), (0.78, 220.0)])
    sweep = stft_filter(air, fc, bw_oct=1.0, q_boost=1.1) * adsr(t, 0.025, 0.28, 0.06, 0.18)
    # Eerie minor spectral bell toll (D4 + F4 + A4 + C#5 inharmonic shimmer)
    tp = np.maximum(0.0, t - 0.08)
    bell = metallic_partials(tp, 293.66, [
        (1.0, 0.65, 0.42), (1.189, 0.50, 0.36), (1.498, 0.42, 0.30),
        (2.01, 0.35, 0.22), (2.82, 0.22, 0.15),
    ]) * (t >= 0.08)
    sub = sub_punch(t, 125.0, 38.0, 0.18, 0.06)
    y = soft_clip(0.78 * sweep + 0.75 * bell + 0.65 * sub, 1.4)
    return finish(y, 0.003, 0.05)


def synth_abyssal_sunder() -> np.ndarray:
    dur = 0.88
    t = time_axis(dur)
    rng = make_rng("abyssal_sunder")
    # Heavy brutal cleaver ground-slam + shattering obsidian fissure rumble
    sub = sub_punch(t, 150.0, 28.0, 0.30, 0.075)
    # Multi-burst rock/obsidian shatter cracks
    cracks = np.zeros_like(t)
    for k, ct in enumerate((0.0, 0.05, 0.12, 0.20, 0.31)):
        dt = np.maximum(0.0, t - ct)
        m = (t >= ct)
        c_n = fft_bandpass(colored_noise(len(t), rng, -1.0), lo=550.0 + k * 200, hi=7500.0)
        cracks += c_n * np.exp(-dt / (0.035 + k * 0.008)) * m * (0.65 - k * 0.08)
    # Deep seismic rumble tail
    rumble = fft_bandpass(colored_noise(len(t), rng, -5.0), lo=35.0, hi=380.0) * adsr(t, 0.01, 0.40, 0.10, 0.22)
    y = soft_clip(1.05 * sub + 0.78 * cracks + 0.75 * rumble, 1.65)
    return finish(y, 0.001, 0.05)


def synth_everguard_rally() -> np.ndarray:
    dur = 0.80
    t = time_axis(dur)
    rng = make_rng("everguard_rally")
    # Noble shield-strike ring + uplifting jade-gold heroic triad swell!
    strike = metallic_partials(t, 440.0, [(1.0, 0.65, 0.28), (1.5, 0.50, 0.24), (2.0, 0.40, 0.18), (3.01, 0.25, 0.12)])
    # Warm uplifting major-9th ward swell (D4, F#4, A4, E5)
    ward = np.zeros_like(t)
    for freq, amp in ((293.66, 0.45), (369.99, 0.38), (440.0, 0.40), (659.25, 0.32)):
        ward += amp * np.sin(2.0 * np.pi * freq * t)
    ward *= adsr(t, 0.04, 0.32, 0.18, 0.24)
    # Protective air-wave shockwave
    wave = fft_bandpass(colored_noise(len(t), rng, -3.0), lo=280.0, hi=2600.0) * adsr(t, 0.015, 0.22, 0.05, 0.16)
    sub = sub_punch(t, 145.0, 55.0, 0.14, 0.05) * 0.55
    y = soft_clip(0.75 * strike + 0.68 * ward + 0.45 * wave + sub, 1.3)
    return finish(y, 0.002, 0.05)


# =============================================================================
# 3 PRIMORDIAL TRIDENT SFX
# =============================================================================

def synth_trident_throw() -> np.ndarray:
    dur = 0.52
    t = time_axis(dur)
    rng = make_rng("trident_throw")
    # Aerodynamic spear-launch whoosh + crisp tuning-fork prong whistle!
    noise = colored_noise(len(t), rng, -2.2)
    fc = lerp_curve(t, [(0.0, 420.0), (0.09, 3100.0), (0.28, 1250.0), (0.52, 340.0)])
    whoosh = stft_filter(noise, fc, bw_oct=0.95, q_boost=1.2) * adsr(t, 0.015, 0.20, 0.04, 0.12)
    # Twin-prong resonant metallic whistle dropping via Doppler
    f_p = exp_sweep(t, 1420.0, 620.0, dur)
    prong = (0.6 * np.sin(phase_from_freq(f_p, len(t))) + 0.35 * np.sin(phase_from_freq(f_p * 1.5, len(t)))) * adsr(t, 0.01, 0.18, 0.03, 0.10)
    punch = sub_punch(t, 160.0, 58.0, 0.08, 0.03) * 0.48
    y = soft_clip(0.80 * whoosh + 0.55 * prong + punch, 1.35)
    return finish(y, 0.002, 0.035)


def synth_trident_impale() -> np.ndarray:
    dur = 0.56
    t = time_axis(dur)
    rng = make_rng("trident_impale")
    # Visceral trident impale: razor armor-pierce punch + resonant 3-prong shock ring!
    sub = sub_punch(t, 190.0, 42.0, 0.16, 0.04)
    pierce = fft_bandpass(colored_noise(len(t), rng, -0.8), lo=600.0, hi=9500.0) * np.exp(-t / 0.038)
    prongs = metallic_partials(t, 680.0, [
        (1.0, 0.70, 0.26), (1.33, 0.50, 0.22), (2.02, 0.42, 0.18),
        (2.96, 0.30, 0.12), (4.45, 0.18, 0.07),
    ])
    y = soft_clip(1.0 * sub + 0.70 * pierce + 0.68 * prongs, 1.55)
    return finish(y, 0.001, 0.035)


def synth_trident_return() -> np.ndarray:
    dur = 0.62
    t = time_axis(dur)
    rng = make_rng("trident_return")
    # Rising Loyalty spinning-spear Doppler recall -> crisp metallic catch-lock chime at t=0.44s!
    f_ret = exp_sweep(t, 240.0, 780.0, 0.46)
    hum = (0.55 * np.sin(phase_from_freq(f_ret, len(t))) + 0.30 * np.sin(phase_from_freq(f_ret * 2.0, len(t))))
    spin_mod = 0.7 + 0.3 * np.sin(2.0 * np.pi * (12.0 + 18.0 * t / dur) * t)
    flight = hum * spin_mod * lerp_curve(t, [(0.0, 0.1), (0.38, 0.85), (0.46, 0.4), (0.62, 0.0)])
    # Rising wind rush
    wind = stft_filter(colored_noise(len(t), rng, -2.5), exp_sweep(t, 350.0, 2200.0, 0.46), bw_oct=0.95, q_boost=1.0)
    wind *= lerp_curve(t, [(0.0, 0.0), (0.38, 0.75), (0.48, 0.15), (0.62, 0.0)])
    # Crisp catch-lock metallic chime at t=0.43s
    tc = np.maximum(0.0, t - 0.43)
    catch = metallic_partials(tc, 1046.5, [(1.0, 0.8, 0.14), (1.5, 0.6, 0.11), (2.0, 0.4, 0.08)]) * (t >= 0.43)
    catch_thud = sub_punch(tc, 180.0, 60.0, 0.06, 0.02) * (t >= 0.43) * 0.6
    y = soft_clip(0.65 * flight + 0.55 * wind + 0.85 * catch + catch_thud, 1.35)
    return finish(y, 0.005, 0.03)


# =============================================================================
# Manifest, Encoder & Strict Post-Encode Verification
# =============================================================================

@dataclass
class SfxSpec:
    const_name: str
    rel_path: str
    synth_fn: Callable[[], np.ndarray]


V3_MANIFEST: List[SfxSpec] = [
    # 6 Eclipse Martial Arts SFX
    SfxSpec("ECLIPSE_QI_CHARGE", "eclipse/eclipse_qi_charge.ogg", synth_eclipse_qi_charge),
    SfxSpec("ECLIPSE_PERFECT_PING", "eclipse/eclipse_perfect_ping.ogg", synth_eclipse_perfect_ping),
    SfxSpec("ECLIPSE_PARRY", "eclipse/eclipse_parry.ogg", synth_eclipse_parry),
    SfxSpec("ECLIPSE_DASH", "eclipse/eclipse_dash.ogg", synth_eclipse_dash),
    SfxSpec("ECLIPSE_WAVE", "eclipse/eclipse_wave.ogg", synth_eclipse_wave),
    SfxSpec("ECLIPSE_SHEATHE_POP", "eclipse/eclipse_sheathe_pop.ogg", synth_eclipse_sheathe_pop),
    # 12 Faction Weapon Active/Impact SFX
    SfxSpec("GODSLAYER_CLEAVE", "weapon/godslayer_cleave.ogg", synth_godslayer_cleave),
    SfxSpec("GODSLAYER_HIT", "weapon/godslayer_hit.ogg", synth_godslayer_hit),
    SfxSpec("AEGIS_SLAM", "weapon/aegis_slam.ogg", synth_aegis_slam),
    SfxSpec("THUNDERHEART_SLAM", "weapon/thunderheart_slam.ogg", synth_thunderheart_slam),
    SfxSpec("BLOODFIRE_OVERDRIVE", "weapon/bloodfire_overdrive.ogg", synth_bloodfire_overdrive),
    SfxSpec("STORMCHAIN_ARC", "weapon/stormchain_arc.ogg", synth_stormchain_arc),
    SfxSpec("ASTRAL_LUNGE", "weapon/astral_lunge.ogg", synth_astral_lunge),
    SfxSpec("LEVIATHAN_RIPTIDE", "weapon/leviathan_riptide.ogg", synth_leviathan_riptide),
    SfxSpec("UMBRAL_BLINK", "weapon/umbral_blink.ogg", synth_umbral_blink),
    SfxSpec("SOULREAPER_ARC", "weapon/soulreaper_arc.ogg", synth_soulreaper_arc),
    SfxSpec("ABYSSAL_SUNDER", "weapon/abyssal_sunder.ogg", synth_abyssal_sunder),
    SfxSpec("EVERGUARD_RALLY", "weapon/everguard_rally.ogg", synth_everguard_rally),
    # 3 Primordial Trident SFX
    SfxSpec("TRIDENT_THROW", "trident/trident_throw.ogg", synth_trident_throw),
    SfxSpec("TRIDENT_IMPALE", "trident/trident_impale.ogg", synth_trident_impale),
    SfxSpec("TRIDENT_RETURN", "trident/trident_return.ogg", synth_trident_return),
]


def main() -> int:
    print(f"Synthesizing {len(V3_MANIFEST)} Duality v3.0.0 AAA SFX into {SOUNDS_ROOT} ...")
    rows = []
    audit_items: List[Tuple[dict, np.ndarray]] = []
    errors = []

    with tempfile.TemporaryDirectory(prefix="duality_v3_sfx_") as tmp:
        tmp_dir = Path(tmp)
        for spec in V3_MANIFEST:
            out_path = SOUNDS_ROOT / spec.rel_path
            raw = spec.synth_fn()
            if not np.all(np.isfinite(raw)):
                raise RuntimeError(f"Non-finite samples in {spec.rel_path}")

            target_db = -1.0
            dec = raw
            peak_db = -1.0
            for _ in range(6):
                cur_pk = float(np.max(np.abs(raw)))
                scaled = raw * (10.0 ** ((target_db - dbfs(cur_pk)) / 20.0))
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
            dur = float(info.get("duration", len(dec) / SR))
            codec = info.get("codec_name")
            ch = int(info.get("channels", 0))
            sr = int(info.get("sample_rate", 0))

            ok = True
            reasons = []
            if codec != "vorbis":
                ok = False; reasons.append(f"codec={codec}")
            if ch != 1:
                ok = False; reasons.append(f"ch={ch}")
            if sr != SR:
                ok = False; reasons.append(f"sr={sr}")
            if not (0.25 <= dur <= 1.80):
                ok = False; reasons.append(f"dur={dur:.3f}s")
            if size_bytes <= 2048:
                ok = False; reasons.append(f"size={size_bytes}")
            if not (-2.0 <= peak_db <= -0.5):
                ok = False; reasons.append(f"peak={peak_db:.2f}dBFS")
            if rms_db <= -30.0:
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
                "ok": ok,
            }
            rows.append(row)
            audit_items.append((row, dec))

    audit_png = REPO_ROOT / "tools" / "scratch" / "v3_audio_audit.png"
    audit_png.parent.mkdir(parents=True, exist_ok=True)
    render_spectrogram_grid(audit_items, audit_png)

    print("\n| Const | Path | Dur (s) | Size (B) | Peak (dBFS) | RMS (dBFS) | Clips | OK |")
    print("|---|---|---|---|---|---|---|---|")
    for r in rows:
        print(f"| `{r['const']}` | `{r['path']}` | {r['dur']:.3f} | {r['bytes']} | {r['peak_db']:.2f} | {r['rms_db']:.2f} | {r['clips']} | {'PASS' if r['ok'] else 'FAIL'} |")

    if errors:
        print("\nVERIFICATION FAILED:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1

    print(f"\nALL {len(rows)} DUALITY v3.0.0 SOUND EFFECTS GENERATED & VERIFIED.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
