#!/usr/bin/env python3
"""Generate 11 APOCALYPTIC mastered mono 44.1 kHz Ogg Vorbis SFX for Ritual cataclysms.

Design philosophy (anime / AAA boss-tier cataclysms):
  - Pre-detonation vacuum inhale + brief dread-silence beat before impact (makes drops hit 10x harder).
  - Deep 24-46 Hz seismic sub-drop + warm second harmonic (real physical chest-thump).
  - Heavily layered mid-band roar / fracture / choir / crack + multi-tap canyon/cathedral reverb tail.
  - Analog-style soft saturation + RMS loudness leveling + clean true-peak headroom (~ -0.35 dBFS).
  - 4.0 - 5.2s tails for Ritual cataclysms so every spell lingers and commands the battlefield.
"""

from __future__ import annotations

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
    make_rng,
    phase_from_freq,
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


def canyon_reverb(y: np.ndarray, rng: np.random.Generator, mix: float = 0.42,
                  decay: float = 0.62, max_delay_s: float = 0.72) -> np.ndarray:
    """Multi-tap low-passed delay network simulating colossal outdoor/cathedral reverberation."""
    out = y.copy()
    taps = [
        (0.085, 0.56),
        (0.147, 0.46),
        (0.231, 0.39),
        (0.349, 0.31),
        (0.491, 0.25),
        (max_delay_s, 0.19),
    ]
    wet = np.zeros_like(y)
    for d_sec, g in taps:
        d = int((d_sec + float(rng.uniform(-0.014, 0.014))) * SR)
        if d <= 0 or d >= len(y):
            continue
        wet[d:] += y[:-d] * (g * decay)
    # Darken tail naturally like real air absorption
    wet = fft_bandpass(wet, 32, 3400)
    return out * (1.0 - mix * 0.25) + wet * mix


def master_loud(y: np.ndarray, target_rms: float = 0.31, drive: float = 1.95,
                fade_in: float = 0.002, fade_out: float = 0.42) -> np.ndarray:
    """Punchy cinema mastering: saturation + gentle RMS lift + brickwall-safe peak cap."""
    y = soft_clip(y, drive)
    rms = float(np.sqrt(np.mean(y * y)) + 1e-9)
    if rms > 1e-5:
        gain = min(2.4, target_rms / rms)
        y = y * gain
    y = soft_clip(y, 1.35)
    y = finish(y, fade_in, fade_out)
    pk = float(np.max(np.abs(y)))
    if pk > 1e-6:
        y = y * (0.78 / pk)  # ~ -2.16 dBFS pre-encode headroom -> decoded Ogg stays < -0.5 dBFS (zero clipping)
    return y


def synth_fire_cataclysm() -> np.ndarray:
    """MEGUMIN EXPLOSION: swirling vacuum suck -> dread silence -> APOCALYPTIC 30 Hz detonation -> roaring plume."""
    dur = 5.0
    t = time_axis(dur)
    rng = make_rng("ritual_fire_cataclysm_v4")

    # 0.00-0.28s: violent inward vacuum rush sucking all air into the center
    in_env = np.clip(t / 0.24, 0.0, 1.0) ** 2.6 * (t < 0.27).astype(np.float32)
    suck_tone = np.sin(phase_from_freq(exp_sweep(t, 140.0, 720.0, 0.26), len(t))) * in_env * 0.55
    suck_noise = fft_bandpass(colored_noise(len(t), rng, -0.7), 320, 6200) * in_env * 0.90

    # 0.27-0.36s: tiny breath of silence that makes the explosion hit like a freight train!
    t0 = 0.36
    ts = np.maximum(0.0, t - t0)
    om = (t >= t0).astype(np.float32)

    # Colossal layered seismic drop (32 Hz + 48 Hz + 64 Hz)
    sub1 = sub_punch(ts, 195.0, 29.0, 0.55, 0.85) * om * 2.10
    sub2 = np.sin(2.0 * np.pi * 41.0 * ts) * np.exp(-ts / 1.45) * om * 0.95
    sub3 = sub_punch(ts, 92.0, 24.0, 0.85, 1.35) * om * 1.15

    # White-hot shockwave crack + roaring plasma fireball + boiling magma tail
    crack = fft_bandpass(colored_noise(len(t), rng, -0.15), 1100, 9800) * np.exp(-ts / 0.14) * om * 1.45
    boom = fft_bandpass(colored_noise(len(t), rng, -1.8), 45, 980) * np.exp(-ts / 1.05) * om * 1.75
    plume = fft_bandpass(colored_noise(len(t), rng, -2.0), 60, 480) * np.exp(-ts / 2.15) * om * 1.35
    after_boom = sub_punch(np.maximum(0.0, t - 0.92), 115.0, 32.0, 0.52, 0.95) * (t >= 0.92).astype(np.float32) * 0.95
    # High ember sizzle shimmer decaying across the smoke column
    sizzle = fft_bandpass(colored_noise(len(t), rng, -0.35), 2400, 8800) * (
        0.55 + 0.45 * np.sin(2.0 * np.pi * 11.5 * ts)
    ) * np.exp(-ts / 1.10) * om * 0.45

    y = suck_tone + suck_noise + sub1 + sub2 + sub3 + crack + boom + plume + after_boom + sizzle
    y = fft_peaking(y, 54.0, 4.8, q=0.8)
    y = fft_peaking(y, 185.0, 2.5, q=1.0)
    y = fft_peaking(y, 2600.0, 2.2, q=1.1)
    y = canyon_reverb(y, rng, mix=0.46, decay=0.68, max_delay_s=0.85)
    return master_loud(y, target_rms=0.36, drive=2.25, fade_in=0.004, fade_out=0.55)


def synth_water_cataclysm() -> np.ndarray:
    """ABYSSAL MAELSTROM: deep oceanic plunge -> roaring tsunami wall -> swirling whirlpool."""
    dur = 4.4
    t = time_axis(dur)
    rng = make_rng("ritual_water_cataclysm_v4")
    in_env = np.clip(t / 0.16, 0.0, 1.0) * (t < 0.20).astype(np.float32)
    plunge = fft_bandpass(colored_noise(len(t), rng, -1.2), 180, 2800) * in_env * 0.85
    ts = np.maximum(0.0, t - 0.18)
    om = (t >= 0.18).astype(np.float32)
    sub = sub_punch(ts, 145.0, 31.0, 0.55, 0.90) * om * 1.95
    roar = fft_bandpass(colored_noise(len(t), rng, -1.6), 95, 1800) * np.exp(-ts / 1.55) * om * 1.65
    churn = fft_bandpass(colored_noise(len(t), rng, -0.9), 420, 4200) * (
        0.55 + 0.45 * np.sin(2.0 * np.pi * 2.4 * ts)
    ) * np.exp(-ts / 1.95) * om * 0.95
    horn = (np.sin(2.0 * np.pi * 65.4 * ts) * 0.7 + np.sin(2.0 * np.pi * 98.0 * ts) * 0.45) * np.exp(-ts / 1.8) * om
    y = plunge + sub + roar + churn + horn
    y = fft_peaking(y, 58.0, 4.2, q=0.9)
    y = canyon_reverb(y, rng, mix=0.48, decay=0.66, max_delay_s=0.78)
    return master_loud(y, target_rms=0.33, drive=1.95)


def synth_earth_cataclysm() -> np.ndarray:
    """TECTONIC RUPTURE: violent crust snap -> colossal 26 Hz quake -> grinding basalt collapse."""
    dur = 4.6
    t = time_axis(dur)
    rng = make_rng("ritual_earth_cataclysm_v4")
    crack1 = fft_bandpass(colored_noise(len(t), rng, -0.4), 520, 5600) * np.exp(-t / 0.11) * 1.45
    sub1 = sub_punch(t, 130.0, 26.0, 0.65, 1.15) * 2.15
    sub2 = sub_punch(np.maximum(0.0, t - 0.34), 98.0, 24.0, 0.58, 1.25) * (t >= 0.34).astype(np.float32) * 1.55
    grind = fft_bandpass(colored_noise(len(t), rng, -2.2), 34, 340) * np.exp(-t / 2.20) * 1.85
    boulder = fft_bandpass(colored_noise(len(t), rng, -1.1), 160, 1400) * (
        0.5 + 0.5 * np.abs(np.sin(2.0 * np.pi * 5.2 * t))
    ) * np.exp(-t / 1.60) * 1.05
    y = crack1 + sub1 + sub2 + grind + boulder
    y = fft_peaking(y, 46.0, 5.2, q=0.8)
    y = canyon_reverb(y, rng, mix=0.44, decay=0.65, max_delay_s=0.80)
    return master_loud(y, target_rms=0.35, drive=2.15)


def synth_lightning_cataclysm() -> np.ndarray:
    """HEAVENLY RAIL-TEMPEST: screaming railgun snap -> blinding ozone crack -> rolling sky thunder."""
    dur = 4.6
    t = time_axis(dur)
    rng = make_rng("ritual_lightning_cataclysm_v4")
    zap = np.sin(phase_from_freq(exp_sweep(t, 5200.0, 95.0, 0.24), len(t))) * np.exp(-t / 0.16) * 1.35
    crack = fft_bandpass(colored_noise(len(t), rng, -0.05), 1400, 11500) * np.exp(-t / 0.09) * 1.85
    crack2 = fft_bandpass(colored_noise(len(t), rng, -0.1), 1200, 10000) * np.exp(-np.maximum(0.0, t - 0.18) / 0.12) * (t >= 0.18).astype(np.float32) * 1.25
    thunder = sub_punch(t, 125.0, 29.0, 0.58, 1.15) * 2.10
    roll = fft_bandpass(colored_noise(len(t), rng, -2.0), 38, 420) * (
        0.65 + 0.35 * np.sin(2.0 * np.pi * 3.1 * t)
    ) * np.exp(-t / 2.35) * 1.65
    arc_buzz = fft_bandpass(colored_noise(len(t), rng, -0.5), 2200, 7400) * np.exp(-t / 0.65) * 0.72
    y = zap + crack + crack2 + thunder + roll + arc_buzz
    y = fft_peaking(y, 55.0, 4.5, q=0.9)
    y = fft_peaking(y, 3800.0, 3.0, q=1.0)
    y = canyon_reverb(y, rng, mix=0.50, decay=0.72, max_delay_s=0.92)
    return master_loud(y, target_rms=0.35, drive=2.25)


def synth_ice_cataclysm() -> np.ndarray:
    """GLACIER CATHEDRAL: razor flash-freeze crack -> monumental glass-spire chord -> arctic howl."""
    dur = 4.2
    t = time_axis(dur)
    rng = make_rng("ritual_ice_cataclysm_v4")
    sub = sub_punch(t, 160.0, 36.0, 0.44, 0.72) * 1.75
    snap = fft_bandpass(colored_noise(len(t), rng, -0.2), 2400, 12000) * np.exp(-t / 0.18) * 1.55
    spire = metallic_partials(t, 1046.5, [
        (0.5, 0.65, 1.9), (1.0, 0.85, 1.55), (1.498, 0.62, 1.35),
        (2.0, 0.55, 1.15), (2.996, 0.42, 0.92), (4.24, 0.30, 0.68),
    ]) * 1.10
    arctic = fft_bandpass(colored_noise(len(t), rng, -0.9), 420, 3800) * np.exp(-t / 1.85) * 0.95
    y = sub + snap + spire + arctic
    y = fft_peaking(y, 62.0, 3.8, q=0.9)
    y = fft_peaking(y, 3100.0, 2.8, q=1.2)
    y = canyon_reverb(y, rng, mix=0.52, decay=0.70, max_delay_s=0.84)
    return master_loud(y, target_rms=0.32, drive=1.85)


def synth_nature_cataclysm() -> np.ndarray:
    """WORLD-TREE AWAKENING: deep ancient horn/root surge -> majestic harmonic bloom."""
    dur = 4.2
    t = time_axis(dur)
    rng = make_rng("ritual_nature_cataclysm_v4")
    sub = sub_punch(t, 125.0, 34.0, 0.52, 0.92) * 1.85
    wood = fft_bandpass(colored_noise(len(t), rng, -1.5), 110, 950) * np.exp(-t / 0.85) * 1.25
    bloom = (
        np.sin(2.0 * np.pi * 130.8 * t) * 0.72
        + np.sin(2.0 * np.pi * 196.0 * t) * 0.65
        + np.sin(2.0 * np.pi * 246.9 * t) * 0.50
        + np.sin(2.0 * np.pi * 293.7 * t) * 0.48
        + np.sin(2.0 * np.pi * 392.0 * t) * 0.36
    ) * (1.0 - np.exp(-t / 0.14)) * np.exp(-t / 1.85)
    canopy = fft_bandpass(colored_noise(len(t), rng, -1.0), 340, 4200) * np.exp(-t / 1.45) * 0.85
    y = sub + wood + bloom + canopy
    y = canyon_reverb(y, rng, mix=0.48, decay=0.68, max_delay_s=0.78)
    return master_loud(y, target_rms=0.32, drive=1.80)


def synth_light_cataclysm() -> np.ndarray:
    """JUDGMENT OF DAWN: radiant heavenly brass/choir blast -> orbital solar beam -> golden ring."""
    dur = 4.6
    t = time_axis(dur)
    rng = make_rng("ritual_light_cataclysm_v4")
    in_env = np.clip(t / 0.18, 0.0, 1.0) * (t < 0.20).astype(np.float32)
    rise = np.sin(phase_from_freq(exp_sweep(t, 260.0, 1046.5, 0.19), len(t))) * in_env * 0.75
    ts = np.maximum(0.0, t - 0.18)
    om = (t >= 0.18).astype(np.float32)
    sub = sub_punch(ts, 145.0, 36.0, 0.50, 0.88) * om * 1.90
    brass = metallic_partials(ts, 261.63, [
        (1.0, 0.88, 2.05), (1.498, 0.72, 1.85), (2.0, 0.68, 1.75),
        (2.519, 0.52, 1.48), (3.0, 0.45, 1.32), (4.0, 0.34, 1.10),
    ]) * om * 1.18
    beam = fft_bandpass(colored_noise(len(t), rng, -0.55), 750, 7200) * np.exp(-ts / 0.85) * om * 1.15
    y = rise + sub + brass + beam
    y = fft_peaking(y, 58.0, 4.0, q=0.9)
    y = canyon_reverb(y, rng, mix=0.54, decay=0.72, max_delay_s=0.88)
    return master_loud(y, target_rms=0.34, drive=1.95)


def synth_darkness_cataclysm() -> np.ndarray:
    """EVENT HORIZON: terrifying reverse-gravity void suck -> 24 Hz singularity drop -> eldritch warp."""
    dur = 5.0
    t = time_axis(dur)
    rng = make_rng("ritual_darkness_cataclysm_v4")
    in_env = np.clip(t / 0.30, 0.0, 1.0) ** 3.0 * (t < 0.32).astype(np.float32)
    suck = fft_bandpass(colored_noise(len(t), rng, -1.3), 80, 2600) * in_env * 1.15
    suck_t = np.sin(phase_from_freq(exp_sweep(t, 420.0, 52.0, 0.31), len(t))) * in_env * 0.90
    t0 = 0.40
    ts = np.maximum(0.0, t - t0)
    om = (t >= t0).astype(np.float32)
    sub = sub_punch(ts, 125.0, 24.0, 0.72, 1.35) * om * 2.25
    warp = (
        np.sin(2.0 * np.pi * 41.2 * ts + 0.8 * np.sin(2.0 * np.pi * 3.8 * ts)) * 0.95
        + np.sin(2.0 * np.pi * 61.7 * ts) * 0.65
        + np.sin(2.0 * np.pi * 92.5 * ts) * 0.42
    ) * np.exp(-ts / 2.20) * om
    abyss = fft_bandpass(colored_noise(len(t), rng, -2.0), 40, 580) * np.exp(-ts / 1.85) * om * 1.45
    y = suck + suck_t + sub + warp + abyss
    y = fft_peaking(y, 42.0, 5.5, q=0.8)
    y = canyon_reverb(y, rng, mix=0.52, decay=0.72, max_delay_s=0.90)
    return master_loud(y, target_rms=0.35, drive=2.20, fade_in=0.004, fade_out=0.58)


def synth_wind_cataclysm() -> np.ndarray:
    """SKY-SPLITTER CYCLONE: tearing sonic boom -> screaming turbine vortex."""
    dur = 4.4
    t = time_axis(dur)
    rng = make_rng("ritual_wind_cataclysm_v4")
    boom = sub_punch(t, 165.0, 34.0, 0.42, 0.72) * 1.85
    rip = fft_bandpass(colored_noise(len(t), rng, -0.35), 950, 9200) * np.exp(-t / 0.24) * 1.50
    howl_f = exp_sweep(t, 1180.0, 165.0, 2.2)
    howl_t = np.sin(phase_from_freq(howl_f, len(t))) * np.exp(-t / 1.35) * 0.72
    vortex = fft_bandpass(colored_noise(len(t), rng, -1.0), 220, 4200) * (
        0.55 + 0.45 * np.sin(2.0 * np.pi * 3.8 * t)
    ) * np.exp(-t / 1.95) * 1.65
    y = boom + rip + howl_t + vortex
    y = canyon_reverb(y, rng, mix=0.48, decay=0.68, max_delay_s=0.80)
    return master_loud(y, target_rms=0.33, drive=2.05)


def synth_incantation() -> np.ndarray:
    """Deep ominous ritual charge swell rising steadily into apocalyptic dread."""
    dur = 3.2
    t = time_axis(dur)
    rng = make_rng("ritual_incantation_v4")
    swell = np.clip(t / dur, 0.0, 1.0) ** 1.65 * np.sin(np.clip(t / dur, 0.0, 1.0) * np.pi * 0.96)
    f_rise = 55.0 + 42.0 * (t / dur) ** 1.4
    drone = (
        np.sin(phase_from_freq(f_rise, len(t))) * 0.90
        + np.sin(phase_from_freq(f_rise * 1.5, len(t))) * 0.62
        + np.sin(phase_from_freq(f_rise * 2.0, len(t))) * 0.44
        + np.sin(phase_from_freq(f_rise * 3.0, len(t))) * 0.25
    ) * swell
    shimmer = fft_bandpass(colored_noise(len(t), rng, -1.2), 260, 2800) * swell * 0.65
    y = canyon_reverb(drone + shimmer, rng, mix=0.45, decay=0.60, max_delay_s=0.55)
    return master_loud(y, target_rms=0.28, drive=1.55, fade_in=0.12, fade_out=0.25)


def synth_backlash() -> np.ndarray:
    """Sharp fractured arcane recoil pop when a Ritual is interrupted."""
    dur = 0.85
    t = time_axis(dur)
    rng = make_rng("ritual_backlash_v4")
    pop = sub_punch(t, 220.0, 52.0, 0.22, 0.28) * 1.45
    fracture = fft_bandpass(colored_noise(len(t), rng, -0.5), 550, 6200) * np.exp(-t / 0.16) * 1.20
    glass = metallic_partials(t, 740.0, [(1.0, 0.55, 0.28), (1.38, 0.45, 0.22), (2.15, 0.35, 0.16)]) * 0.72
    return master_loud(canyon_reverb(pop + fracture + glass, rng, mix=0.32, decay=0.48, max_delay_s=0.35),
                       target_rms=0.30, drive=1.70, fade_in=0.002, fade_out=0.14)


def main() -> None:
    out_dir = SOUNDS_ROOT / "element"
    out_dir.mkdir(parents=True, exist_ok=True)
    jobs = [
        ("ritual_fire_cataclysm.ogg", synth_fire_cataclysm),
        ("ritual_water_cataclysm.ogg", synth_water_cataclysm),
        ("ritual_earth_cataclysm.ogg", synth_earth_cataclysm),
        ("ritual_lightning_cataclysm.ogg", synth_lightning_cataclysm),
        ("ritual_ice_cataclysm.ogg", synth_ice_cataclysm),
        ("ritual_nature_cataclysm.ogg", synth_nature_cataclysm),
        ("ritual_light_cataclysm.ogg", synth_light_cataclysm),
        ("ritual_darkness_cataclysm.ogg", synth_darkness_cataclysm),
        ("ritual_wind_cataclysm.ogg", synth_wind_cataclysm),
        ("ritual_incantation.ogg", synth_incantation),
        ("ritual_backlash.ogg", synth_backlash),
    ]
    with tempfile.TemporaryDirectory() as tmp:
        for fname, fn in jobs:
            y = fn()
            wav = Path(tmp) / (fname + ".wav")
            write_wav16(wav, y)
            ogg = out_dir / fname
            encode_ogg_mono(wav, ogg)
            info = probe_ogg(ogg)
            dec = decode_ogg_to_f32(ogg)
            rms_db = dbfs(float(np.sqrt(np.mean(dec * dec)) + 1e-9))
            print(f"  {fname:34s} peak={dbfs(float(np.max(np.abs(dec)))):6.2f} dBFS  rms={rms_db:6.2f} dBFS  dur={float(info['duration']):.2f}s")
    print("Generated 11 APOCALYPTIC Ritual Ogg Vorbis SFX.")


if __name__ == "__main__":
    main()
