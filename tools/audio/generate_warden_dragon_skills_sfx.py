#!/usr/bin/env python3
"""
Studio-Grade Deep-Abyssal Boss SFX Engine for Warden Dragon — Sovereign of the Deep Dark.

Synthesizes 6 cinematic mono 44.1 kHz Ogg Vorbis (-q:a 6) SFX with Deep-Dark Cavern FFT
convolution reverb, tectonic sub-bass sweeps, crystalline sculk-obsidian harmonics,
abyssal formant choir undertones, and warm transparent mastering (peak ~ -3.2 dBFS):
  1. wd_abyssal_beam_charge.ogg
  2. wd_abyssal_beam_fire.ogg
  3. wd_monolith_erupt.ogg
  4. wd_void_spear_volley.ogg
  5. wd_singularity_collapse.ogg
  6. wd_echo_nova.ogg
"""

from __future__ import annotations

import json
import math
import subprocess
import tempfile
import wave
from pathlib import Path
from typing import Callable, Dict

import numpy as np

SR = 44100
TWO_PI = 2.0 * math.pi

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
OUT_DIR = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "warden_dragon"


def t_axis(dur_s: float) -> np.ndarray:
    return np.arange(max(1, int(round(dur_s * SR))), dtype=np.float64) / SR


def phase_osc(freq_arr: np.ndarray, phase0: float = 0.0) -> np.ndarray:
    return phase0 + np.cumsum(TWO_PI * freq_arr / SR)


def exp_sweep(n: int, f0: float, f1: float, curve: float = 1.0) -> np.ndarray:
    u = np.linspace(0.0, 1.0, n) ** curve
    return f0 * ((f1 / max(1e-3, f0)) ** u)


def env_ad(t: np.ndarray, att: float, dec: float, curve: float = 1.4) -> np.ndarray:
    a = np.clip(t / max(1e-4, att), 0.0, 1.0)
    d = np.exp(-((np.maximum(0.0, t - att) / max(1e-4, dec)) ** curve))
    return np.where(t < att, a ** 0.9, d)


def env_window(t: np.ndarray, fade_in: float = 0.006, fade_out: float = 0.14) -> np.ndarray:
    dur = t[-1]
    e = np.ones_like(t)
    if fade_in > 0:
        e *= np.clip(t / fade_in, 0.0, 1.0) ** 1.25
    if fade_out > 0:
        e *= np.clip((dur - t) / fade_out, 0.0, 1.0) ** 1.65
    return e


def colored_noise(n: int, rng: np.random.Generator, slope: float = -0.6) -> np.ndarray:
    white = rng.standard_normal(n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    freqs[0] = 1.0
    scale = (freqs / 400.0) ** slope
    scale[0] = 0.0
    out = np.fft.irfft(spec * scale, n=n)
    return out / (float(np.max(np.abs(out))) + 1e-12)


def fft_bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, roll: float = 0.42) -> np.ndarray:
    n = len(x)
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    mask = np.ones_like(freqs)
    if lo_hz > 10.0:
        r = np.maximum(freqs, 1e-3) / lo_hz
        mask *= 1.0 / (1.0 + r ** (-2.0 / max(0.08, roll)))
    if hi_hz < SR * 0.48:
        r = np.maximum(freqs, 1e-3) / hi_hz
        mask *= 1.0 / (1.0 + r ** (2.0 / max(0.08, roll)))
    mask[0] = 0.0
    return np.fft.irfft(spec * mask, n=n)


def soft_sat(x: np.ndarray, drive: float = 1.6) -> np.ndarray:
    y = np.tanh(x * drive) / math.tanh(drive)
    return y - np.mean(y)


def cavern_reverb(x: np.ndarray, wet: float = 0.30, rt60: float = 1.85, seed: int = 77) -> np.ndarray:
    """Deep-Dark Ancient Cavern FFT convolution reverb with dark air absorption."""
    rng = np.random.default_rng(seed)
    ir_len = int(round(min(rt60, 2.2) * SR))
    t_ir = np.arange(ir_len, dtype=np.float64) / SR
    ir = rng.standard_normal(ir_len) * np.exp(-6.9 * t_ir / max(0.2, rt60))
    # Early stone cavern reflections
    for delay_ms, gain in [(19, 0.55), (37, 0.42), (61, 0.34), (97, 0.25), (143, 0.18)]:
        idx = int(delay_ms * 0.001 * SR)
        if idx < ir_len:
            ir[idx] += gain
    ir = fft_bandpass(ir, 55.0, 4200.0, roll=0.55)
    ir /= (np.sqrt(np.sum(ir * ir)) + 1e-12)

    n_conv = len(x) + ir_len - 1
    n_fft = 1 << (n_conv - 1).bit_length()
    y_wet = np.fft.irfft(np.fft.rfft(x, n=n_fft) * np.fft.rfft(ir, n=n_fft), n=n_fft)[:len(x)]
    return (1.0 - wet) * x + wet * y_wet


def abyssal_choir_drone(t: np.ndarray, f0: float, rng: np.random.Generator) -> np.ndarray:
    """Dark resonant abyssal choir undertone ('Oo'/'Uh' deep cavern formant voices)."""
    out = np.zeros_like(t)
    # 3 detuned bass voices
    for detune, ph0 in [(0.994, 0.0), (1.000, 1.3), (1.007, 2.7)]:
        vib = 1.0 + 0.006 * np.sin(TWO_PI * 4.2 * t + ph0)
        f = f0 * detune * vib
        ph = phase_osc(f, ph0)
        raw = (np.sin(ph) + 0.55 * np.sin(2 * ph) + 0.35 * np.sin(3 * ph)
               + 0.22 * np.sin(4 * ph) + 0.14 * np.sin(5 * ph))
        out += raw
    # Formant filter for dark cavernous "Oh/Oo" vowels (310 Hz & 780 Hz)
    f1 = fft_bandpass(out, 210.0, 440.0, roll=0.35)
    f2 = fft_bandpass(out, 620.0, 1020.0, roll=0.38) * 0.55
    breath = fft_bandpass(colored_noise(len(t), rng, -0.5), 400.0, 1800.0) * 0.08
    return f1 + f2 + breath


def sculk_crystal_chimes(t: np.ndarray, base_hz: float, t0: float, decay_s: float) -> np.ndarray:
    """Inharmonic crystalline obsidian-amethyst resonant partials."""
    ts = np.maximum(0.0, t - t0)
    mask = (t >= t0).astype(np.float64)
    out = np.zeros_like(t)
    ratios = [(1.0, 0.45, 1.0), (1.51, 0.35, 0.85), (2.37, 0.28, 0.65),
              (3.19, 0.20, 0.50), (4.62, 0.14, 0.38), (6.11, 0.09, 0.28)]
    for ratio, amp, dm in ratios:
        env = np.exp(-ts / max(0.02, decay_s * dm)) * np.clip(ts / 0.004, 0.0, 1.0)
        out += mask * amp * env * np.sin(TWO_PI * (base_hz * ratio) * ts)
    return out


def master_audio(x: np.ndarray, target_peak_db: float = -3.2) -> np.ndarray:
    x = x - np.mean(x)
    x = fft_bandpass(x, 26.0, 16500.0, roll=0.25)
    x = soft_sat(x, drive=1.25)
    pk = float(np.max(np.abs(x))) + 1e-12
    target = 10.0 ** (target_peak_db / 20.0)
    return np.clip(x * (target / pk), -0.98, 0.98)


# ---------------------------------------------------------------------------
# 6 Signature Warden Dragon Boss SFX
# ---------------------------------------------------------------------------

def gen_abyssal_beam_charge() -> np.ndarray:
    rng = np.random.default_rng(101)
    t = t_axis(1.15)
    n = len(t)
    # 1. Deep rising tectonic sub-bass resonance (34 Hz -> 108 Hz)
    f_sub = exp_sweep(n, 34.0, 108.0, curve=1.7)
    sub_env = (t / t[-1]) ** 1.4 * np.exp(-np.maximum(0.0, t - 1.02) / 0.08)
    sub = np.sin(phase_osc(f_sub)) * sub_env * 0.85

    # 2. Rotating sculk runic aperture harmonic shimmer
    f_ring = exp_sweep(n, 165.0, 520.0, curve=1.55)
    pulse = 0.65 + 0.35 * np.sin(TWO_PI * exp_sweep(n, 4.0, 18.0) * t)
    ring = (np.sin(phase_osc(f_ring)) * 0.45
            + np.sin(phase_osc(f_ring * 1.498)) * 0.30
            + np.sin(phase_osc(f_ring * 2.01)) * 0.18) * sub_env * pulse

    # 3. Abyssal choir inhale + filtered dark air suction
    choir = abyssal_choir_drone(t, 68.0, rng) * sub_env * 0.38
    air = fft_bandpass(colored_noise(n, rng, -0.45), 320.0, 2900.0) * ((t / t[-1]) ** 2.2) * 0.42

    # 4. Crisp crystalline lock-on ping right before fire
    lock = sculk_crystal_chimes(t, 520.0, 0.78, 0.28) * 0.35

    mix = (sub + ring * 0.55 + choir + air + lock) * env_window(t, 0.02, 0.08)
    return master_audio(cavern_reverb(mix, wet=0.28, rt60=1.5, seed=101), -3.5)


def gen_abyssal_beam_fire() -> np.ndarray:
    rng = np.random.default_rng(202)
    t = t_axis(1.90)
    n = len(t)
    # 1. Colossal sub-bass detonation drop (135 Hz -> 28 Hz)
    f_drop = 28.0 + 107.0 * np.exp(-t / 0.11)
    sub_boom = np.sin(phase_osc(f_drop)) * env_ad(t, 0.005, 0.72, curve=1.25) * 1.15

    # 2. Supersonic plasma-sculk cannon roar (saturated mid-bass + ripping white-cyan crack)
    f_roar = exp_sweep(n, 220.0, 72.0, curve=0.7)
    roar_osc = soft_sat(np.sin(phase_osc(f_roar)) * 1.4 + 0.65 * np.sin(phase_osc(f_roar * 1.505)), 2.2)
    roar_env = env_ad(t, 0.008, 0.92, curve=1.35)
    crack = fft_bandpass(colored_noise(n, rng, -0.20), 650.0, 6200.0) * env_ad(t, 0.003, 0.22, curve=1.5) * 0.90
    plasma_tail = fft_bandpass(colored_noise(n, rng, -0.55), 180.0, 2600.0) * env_ad(t, 0.03, 0.85, curve=1.2) * 0.55

    # 3. Resonant Warden-style harmonic sonic shriek ring
    f_sonic = 620.0 - 290.0 * (1.0 - np.exp(-t / 0.45))
    am = 0.70 + 0.30 * np.sin(TWO_PI * 24.0 * t)
    sonic = (np.sin(phase_osc(f_sonic)) * 0.55 + np.sin(phase_osc(f_sonic * 1.99)) * 0.28) * am * env_ad(t, 0.012, 0.68)

    # 4. Shattering sculk crystal overtones
    crys = sculk_crystal_chimes(t, 440.0, 0.02, 0.65) * 0.38

    mix = (sub_boom + roar_osc * roar_env * 0.65 + crack + plasma_tail + sonic * 0.45 + crys) * env_window(t, 0.003, 0.24)
    return master_audio(cavern_reverb(mix, wet=0.34, rt60=2.0, seed=202), -2.8)


def gen_monolith_erupt() -> np.ndarray:
    rng = np.random.default_rng(303)
    t = t_axis(1.55)
    n = len(t)
    # 1. Subterranean tectonic slam + stone heave
    f_sub = 32.0 + 78.0 * np.exp(-t / 0.09)
    sub = np.sin(phase_osc(f_sub)) * env_ad(t, 0.006, 0.58, curve=1.35) * 1.05

    # 2. Multi-layered basalt/obsidian rock fracture bursts (3 staggered cracks)
    cracks = np.zeros_like(t)
    for dt, amp in [(0.0, 0.95), (0.055, 0.72), (0.125, 0.55)]:
        ts = np.maximum(0.0, t - dt)
        m = (t >= dt).astype(np.float64)
        burst = fft_bandpass(colored_noise(n, rng, -0.35), 140.0, 3800.0)
        cracks += m * amp * burst * np.exp(-ts / 0.14) * np.clip(ts / 0.003, 0.0, 1.0)

    # 3. Towering obsidian-sculk crystal chime eruption
    crys1 = sculk_crystal_chimes(t, 290.0, 0.01, 0.78) * 0.62
    crys2 = sculk_crystal_chimes(t, 435.0, 0.07, 0.65) * 0.45

    # 4. Deep seismic earth rumble tail
    rumble = fft_bandpass(colored_noise(n, rng, -0.95), 35.0, 190.0) * env_ad(t, 0.02, 0.72) * 0.65

    mix = (sub + cracks * 0.78 + crys1 + crys2 + rumble) * env_window(t, 0.004, 0.22)
    return master_audio(cavern_reverb(mix, wet=0.32, rt60=1.75, seed=303), -3.0)


def gen_void_spear_volley() -> np.ndarray:
    rng = np.random.default_rng(404)
    t = t_axis(1.30)
    n = len(t)
    # 1. Crystalline obsidian-void harmonic hum as spear locks & fires
    crys = sculk_crystal_chimes(t, 380.0, 0.0, 0.55) * 0.55

    # 2. Razor-sharp aerodynamic void-spear whistle sweep (2200 Hz -> 420 Hz)
    f_whoosh = exp_sweep(n, 2350.0, 410.0, curve=0.65)
    whoosh_env = env_ad(t, 0.018, 0.34, curve=1.4)
    whoosh_tone = np.sin(phase_osc(f_whoosh)) * 0.28 + np.sin(phase_osc(f_whoosh * 1.5)) * 0.16
    air_slice = fft_bandpass(colored_noise(n, rng, -0.25), 900.0, 6800.0) * env_ad(t, 0.012, 0.26, curve=1.5) * 0.78

    # 3. Punchy low-mid launch thump
    f_thump = 52.0 + 140.0 * np.exp(-t / 0.055)
    thump = np.sin(phase_osc(f_thump)) * env_ad(t, 0.004, 0.22) * 0.72

    mix = (crys + whoosh_tone * whoosh_env + air_slice + thump) * env_window(t, 0.004, 0.18)
    return master_audio(cavern_reverb(mix, wet=0.26, rt60=1.35, seed=404), -3.4)


def gen_singularity_collapse() -> np.ndarray:
    rng = np.random.default_rng(505)
    t = t_axis(2.00)
    n = len(t)
    climax = 1.05

    # 1. Pre-climax gravitational warp drone & reverse-suction vacuum swell (0.0 -> 1.05s)
    pre_u = np.clip(t / climax, 0.0, 1.0)
    pre_mask = (t < climax).astype(np.float64)
    f_warp = 42.0 + 96.0 * (pre_u ** 2.4)
    wobble = 1.0 + 0.08 * np.sin(TWO_PI * (5.0 + 14.0 * pre_u) * t)
    warp = np.sin(phase_osc(f_warp * wobble)) * (pre_u ** 1.35) * pre_mask * 0.85
    suck_noise = fft_bandpass(colored_noise(n, rng, -0.40), 220.0, 3400.0) * (pre_u ** 2.6) * pre_mask * 0.65
    choir = abyssal_choir_drone(t, 58.0, rng) * (pre_u ** 1.1) * pre_mask * 0.42

    # 2. Climax vacuum-collapse implosion pop & deep dark bell resonance (1.05 -> 2.00s)
    ts = np.maximum(0.0, t - climax)
    post_mask = (t >= climax).astype(np.float64)
    f_pop = 26.0 + 165.0 * np.exp(-ts / 0.075)
    pop = post_mask * np.sin(phase_osc(f_pop)) * np.exp(-ts / 0.55) * np.clip(ts / 0.004, 0.0, 1.0) * 1.25
    shock = post_mask * fft_bandpass(colored_noise(n, rng, -0.30), 240.0, 4800.0) * np.exp(-ts / 0.24) * 0.75
    dark_bell = sculk_crystal_chimes(t, 146.8, climax, 0.85) * 0.58

    mix = (warp + suck_noise + choir + pop + shock + dark_bell) * env_window(t, 0.02, 0.22)
    return master_audio(cavern_reverb(mix, wet=0.35, rt60=2.1, seed=505), -2.9)


def gen_echo_nova() -> np.ndarray:
    rng = np.random.default_rng(606)
    t = t_axis(2.10)
    n = len(t)
    # 1. Gargantuan Sovereign Warden Dragon sub-gong + resonant drop
    f_gong = 30.0 + 95.0 * np.exp(-t / 0.14)
    sub = np.sin(phase_osc(f_gong)) * env_ad(t, 0.006, 0.95, curve=1.2) * 1.15

    # 2. Abyssal cavern brass/choir roar chord (D2 + A2 + F3 dark minor power)
    roar = (abyssal_choir_drone(t, 73.4, rng) * 0.55
            + abyssal_choir_drone(t, 110.0, rng) * 0.38
            + abyssal_choir_drone(t, 174.6, rng) * 0.22) * env_ad(t, 0.03, 1.15, curve=1.3)

    # 3. Crackling sculk-lightning arc sweeps (multiple snappy high-mid bursts)
    arcs = np.zeros_like(t)
    for dt in [0.02, 0.11, 0.23, 0.38, 0.56]:
        ts = np.maximum(0.0, t - dt)
        m = (t >= dt).astype(np.float64)
        zap = fft_bandpass(colored_noise(n, rng, -0.15), 1100.0, 7500.0)
        arcs += m * zap * np.exp(-ts / 0.085) * 0.42

    # 4. Deep obsidian cathedral bell shimmer
    bell = sculk_crystal_chimes(t, 220.0, 0.01, 1.05) * 0.48

    mix = (sub + roar + arcs + bell) * env_window(t, 0.005, 0.28)
    return master_audio(cavern_reverb(mix, wet=0.38, rt60=2.2, seed=606), -2.8)


GENERATORS: Dict[str, Callable[[], np.ndarray]] = {
    "wd_abyssal_beam_charge": gen_abyssal_beam_charge,
    "wd_abyssal_beam_fire": gen_abyssal_beam_fire,
    "wd_monolith_erupt": gen_monolith_erupt,
    "wd_void_spear_salvo": gen_void_spear_volley,
    "wd_singularity_collapse": gen_singularity_collapse,
    "wd_echo_nova": gen_echo_nova,
}


def write_and_encode(name: str, samples: np.ndarray) -> dict:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    ogg_path = OUT_DIR / f"{name}.ogg"
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = Path(tf.name)
    try:
        pcm = np.round(np.clip(samples, -1.0, 1.0) * 32767.0).astype("<i2")
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())
        subprocess.run([
            "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
            "-i", str(wav_path), "-ac", "1", "-ar", str(SR),
            "-c:a", "libvorbis", "-q:a", "6", str(ogg_path),
        ], check=True)
    finally:
        wav_path.unlink(missing_ok=True)

    probe = subprocess.run([
        "ffprobe", "-v", "error", "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,channels,sample_rate,duration",
        "-of", "json", str(ogg_path),
    ], check=True, stdout=subprocess.PIPE, text=True)
    info = json.loads(probe.stdout)["streams"][0]
    info["size_bytes"] = ogg_path.stat().st_size
    info["peak_db"] = round(20.0 * math.log10(max(float(np.max(np.abs(samples))), 1e-12)), 2)
    return info


def main() -> None:
    print(f"Synthesizing {len(GENERATORS)} Warden Dragon AAA boss SFX -> {OUT_DIR}")
    for name, fn in GENERATORS.items():
        samples = fn()
        info = write_and_encode(name, samples)
        print(f"  OK {name}.ogg: codec={info['codec_name']} ch={info['channels']} "
              f"sr={info['sample_rate']} dur={float(info['duration']):.2f}s "
              f"peak={info['peak_db']}dB size={info['size_bytes']}B")


if __name__ == "__main__":
    main()
