"""Synthesize all 18 bespoke mono 44.1 kHz Ogg Vorbis SFX for Duality v4.0.0.
Strictly capped at 0.78 peak in PCM so Vorbis encoding never clips above 0.0 dBFS.
Registers entries cleanly into assets/duality/sounds.json (preserving all existing entries).
"""
import json
import math
import random
import shutil
import subprocess
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOUNDS_DIR = ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds" / "v4"
SOUNDS_JSON = ROOT / "src" / "main" / "resources" / "assets" / "duality" / "sounds.json"
SR = 44100


def env_ad(t, dur, atk=0.01, p=1.8):
    if t < atk:
        return t / max(1e-5, atk)
    u = max(0.0, 1.0 - (t - atk) / max(1e-5, dur - atk))
    return u ** p


def write_ogg(name: str, samples: list[float]):
    SOUNDS_DIR.mkdir(parents=True, exist_ok=True)
    peak = max(1e-5, max(abs(x) for x in samples))
    gain = 0.74 / peak
    wav_path = SOUNDS_DIR / f"{name}.wav"
    ogg_path = SOUNDS_DIR / f"{name}.ogg"
    with wave.open(str(wav_path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        data = bytearray()
        for s in samples:
            val = int(max(-32767, min(32767, s * gain * 32767)))
            data += val.to_bytes(2, "little", signed=True)
        wf.writeframes(data)

    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg:
        subprocess.run([ffmpeg, "-y", "-i", str(wav_path), "-c:a", "libvorbis", "-q:a", "5", str(ogg_path)],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        wav_path.unlink(missing_ok=True)
    else:
        raise RuntimeError("ffmpeg not found on PATH — required for Ogg Vorbis encoding")
    return ogg_path


def synth(dur, fn):
    n = int(SR * dur)
    return [fn(i / SR, dur) for i in range(n)]


def chime_stack(t, dur, freqs, p=1.8, atk=0.01):
    s = 0.0
    for f, w in freqs:
        s += math.sin(2 * math.pi * f * t) * w
    return s * env_ad(t, dur, atk=atk, p=p)


def generate_all():
    rng = random.Random(4040)
    cues = {
        "equinox_forge_start": (2.2, lambda t, d: chime_stack(t, d, [(110 + 90 * (t / d), 0.5), (220 + 220 * (t / d), 0.35), (440 + 440 * (t / d), 0.25)], p=1.1, atk=0.12)),
        "equinox_forge_complete": (1.8, lambda t, d: chime_stack(t, d, [(523.25, 0.45), (783.99, 0.4), (1046.5, 0.35), (130.81, 0.55)], p=2.0, atk=0.008)),
        "imbue_apply": (0.7, lambda t, d: chime_stack(t, d, [(380 + 260 * (t / d), 0.45), (760, 0.3)], p=2.4) + (rng.uniform(-0.2, 0.2) * env_ad(t, d, 0.02, 3.0))),
        "imbue_purify": (0.8, lambda t, d: chime_stack(t, d, [(880, 0.4), (1320, 0.3), (1760, 0.2)], p=2.6)),
        "staff_scythe_transform": (0.55, lambda t, d: chime_stack(t, d, [(220 + 440 * (t / d), 0.5), (660 - 220 * (t / d), 0.35)], p=1.8, atk=0.006) + rng.uniform(-0.18, 0.18) * env_ad(t, d, 0.01, 2.8)),
        "staff_scythe_bolt": (0.42, lambda t, d: chime_stack(t, d, [(680 - 280 * (t / d), 0.6), (1360 - 500 * (t / d), 0.3)], p=2.6, atk=0.004)),
        "staff_scythe_reap": (0.65, lambda t, d: chime_stack(t, d, [(180 - 110 * (t / d), 0.7), (95, 0.5)], p=1.7, atk=0.008) + rng.uniform(-0.4, 0.4) * env_ad(t, d, 0.01, 2.0)),
        "staff_scythe_surge": (1.1, lambda t, d: chime_stack(t, d, [(440, 0.4), (659.25, 0.38), (880, 0.35), (1318.5, 0.2)], p=2.0, atk=0.01)),
        "wisp_ambient": (0.9, lambda t, d: chime_stack(t, d, [(520 + 40 * math.sin(t * 14), 0.35), (1040, 0.15)], p=1.6, atk=0.1)),
        "wisp_cast": (0.48, lambda t, d: chime_stack(t, d, [(420 + 360 * (t / d), 0.55), (840, 0.25)], p=2.2, atk=0.005)),
        "stalker_blink": (0.45, lambda t, d: chime_stack(t, d, [(150 - 90 * (t / d), 0.6), (310 - 180 * (t / d), 0.35)], p=2.1) + rng.uniform(-0.45, 0.45) * env_ad(t, d, 0.005, 2.6)),
        "sentinel_shield": (0.55, lambda t, d: chime_stack(t, d, [(320, 0.5), (645, 0.4), (968, 0.25)], p=2.3, atk=0.003)),
        "acolyte_chant": (1.4, lambda t, d: chime_stack(t, d, [(293.66, 0.4), (440, 0.35), (587.33, 0.25)], p=1.2, atk=0.18)),
        "solariel_phase": (2.6, lambda t, d: chime_stack(t, d, [(110, 0.6), (220, 0.45), (329.63, 0.4), (659.25, 0.3), (880, 0.22)], p=1.4, atk=0.05)),
        "solariel_lance": (0.75, lambda t, d: chime_stack(t, d, [(980 - 620 * (t / d), 0.55), (240 - 120 * (t / d), 0.5)], p=2.2, atk=0.005) + rng.uniform(-0.25, 0.25) * env_ad(t, d, 0.01, 2.6)),
        "solariel_barrage": (0.95, lambda t, d: chime_stack(t, d, [(720 + 260 * math.sin(t * 28), 0.5), (1440, 0.25)], p=1.8, atk=0.01)),
        "solariel_judgment": (2.4, lambda t, d: chime_stack(t, d, [(64, 0.7), (128, 0.5), (261.63, 0.35), (523.25, 0.3), (1046.5, 0.2)], p=1.5, atk=0.04) + rng.uniform(-0.22, 0.22) * env_ad(t, d, 0.06, 2.2)),
        "solariel_aegis_shatter": (1.25, lambda t, d: chime_stack(t, d, [(1400, 0.4), (2100, 0.35), (90, 0.65)], p=2.4, atk=0.003) + rng.uniform(-0.55, 0.55) * env_ad(t, d, 0.004, 2.2)),
    }

    sounds = json.loads(SOUNDS_JSON.read_text(encoding="utf-8"))
    for name, (dur, fn) in cues.items():
        write_ogg(name, synth(dur, fn))
        sounds[name] = {
            "subtitle": f"subtitles.duality.{name}",
            "sounds": [{"name": f"duality:v4/{name}", "volume": 1.0, "attenuation_distance": 32}]
        }
        print(f"  wrote duality:v4/{name}.ogg ({dur:.2f}s)")
    SOUNDS_JSON.write_text(json.dumps(sounds, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Updated sounds.json with {len(cues)} v4.0.0 cues.")


if __name__ == "__main__":
    generate_all()
