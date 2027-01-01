#!/usr/bin/env python3
"""Author silky-smooth multi-keyframe animations for all new v4 mob & Solariel skills,
plus upgrade Umbral Stalker's idle/walk locomotion to true predatory shadow-assassin fluidity.

Preserves every existing attack clip bit-for-bit so MobAttackTimingTest, SolarielTimingTest,
and V4LocomotionAnimationTest remain 100% intact. Validates every bone name against .geo.json.
"""
from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Callable, Dict, List

ROOT = Path(__file__).resolve().parents[2]
ANIM_DIR = ROOT / "src/main/resources/assets/duality/animations/entity"
GEO_DIR = ROOT / "src/main/resources/assets/duality_v4/geo/entity"
TAU = math.tau


def r2(v: float) -> float:
    x = round(float(v), 2)
    return 0.0 if x == 0.0 else x


def fmt_time(t: float) -> str:
    s = f"{t:.4f}".rstrip("0").rstrip(".")
    return s if "." in s else s + ".0"


def ease_in_out(x: float) -> float:
    x = max(0.0, min(1.0, x))
    return 0.5 - 0.5 * math.cos(math.pi * x)


def bell(p: float, center: float, width: float) -> float:
    """Smooth C1 raised-cosine bell centered at `center` with half-width `width`."""
    d = abs(p - center) / max(1e-5, width)
    if d >= 1.0:
        return 0.0
    return 0.5 * (1.0 + math.cos(math.pi * d))


def ramp_hold_decay(p: float, t0: float, t1: float, t2: float, t3: float) -> float:
    if p <= t0 or p >= t3:
        return 0.0
    if p < t1:
        return ease_in_out((p - t0) / max(1e-5, t1 - t0))
    if p <= t2:
        return 1.0
    return 1.0 - ease_in_out((p - t2) / max(1e-5, t3 - t2))


def sample_track(length: float, steps: int, fn: Callable[[float], List[float]]) -> Dict[str, List[float]]:
    out: Dict[str, List[float]] = {}
    for i in range(steps + 1):
        p = i / steps
        t = p * length
        out[fmt_time(t)] = [r2(c) for c in fn(p)]
    return out


def bone_rot(length: float, steps: int, fn: Callable[[float], List[float]]) -> dict:
    return {"rotation": sample_track(length, steps, fn)}


def bone_pos_rot(
    length: float,
    steps: int,
    pos_fn: Callable[[float], List[float]],
    rot_fn: Callable[[float], List[float]],
) -> dict:
    return {
        "position": sample_track(length, steps, pos_fn),
        "rotation": sample_track(length, steps, rot_fn),
    }


def bone_pos_rot_scale(
    length: float,
    steps: int,
    pos_fn: Callable[[float], List[float]],
    rot_fn: Callable[[float], List[float]],
    scale_fn: Callable[[float], List[float]],
) -> dict:
    return {
        "position": sample_track(length, steps, pos_fn),
        "rotation": sample_track(length, steps, rot_fn),
        "scale": sample_track(length, steps, scale_fn),
    }


def validate_bones(entity: str, anim_data: dict):
    geo_path = GEO_DIR / f"{entity}.geo.json"
    geo = json.loads(geo_path.read_text(encoding="utf-8"))
    valid = {b["name"] for b in geo["minecraft:geometry"][0]["bones"]}
    for clip_name, clip in anim_data["animations"].items():
        for bn in clip.get("bones", {}):
            if bn not in valid:
                raise ValueError(f"{entity}.{clip_name} references missing bone '{bn}'")


def update_entity_anims(entity: str, new_clips: Dict[str, dict]):
    path = ANIM_DIR / f"{entity}.animation.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    for k, v in new_clips.items():
        data["animations"][k] = v
    validate_bones(entity, data)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print(f"[anim] {entity}.animation.json updated={list(new_clips.keys())} total={len(data['animations'])}")


# ---------------------------------------------------------------------------
# 1. UMBRAL STALKER — Ultra-Fluid Predatory Assassin Prowl + 3 New Skills
# ---------------------------------------------------------------------------
def build_umbral_stalker_clips() -> Dict[str, dict]:
    # IDLE (2.4s, 32 steps): coiled panther-like breathing crouch, keen predator head scan,
    # sinuous shoulder roll, floating dual-scythe poise, cascading 4-link cloak tendrils
    LI, NI = 2.4, 32
    idle_bones = {
        "pelvis": bone_pos_rot(
            LI, NI,
            lambda p: [0.35 * math.sin(TAU * p), -1.1 + 0.45 * math.sin(TAU * p), 0.18 * math.cos(TAU * p)],
            lambda p: [9.0 + 2.0 * math.sin(TAU * p), 5.0 * math.sin(TAU * p), -2.2 * math.cos(TAU * p)],
        ),
        "spine": bone_rot(LI, NI, lambda p: [11.0 + 3.0 * math.sin(TAU * p - 0.3), -4.5 * math.sin(TAU * p), 2.0 * math.cos(TAU * p)]),
        "chest": bone_rot(LI, NI, lambda p: [6.0 + 2.4 * math.sin(TAU * p - 0.6), -3.5 * math.sin(TAU * p - 0.3), 1.8 * math.cos(TAU * p)]),
        "collar": bone_rot(LI, NI, lambda p: [-4.0 - 1.5 * math.sin(TAU * p), 2.0 * math.sin(TAU * p), 0.0]),
        "neck": bone_rot(LI, NI, lambda p: [-9.0 - 2.0 * math.sin(TAU * p), 6.0 * math.sin(TAU * p * 0.5 + 0.2), 2.5 * math.sin(TAU * p)]),
        "head": bone_rot(LI, NI, lambda p: [-10.0 - 2.5 * math.sin(TAU * p), 11.0 * math.sin(TAU * p), -3.5 * math.cos(TAU * p)]),
        "jaw_mask": bone_rot(LI, NI, lambda p: [2.5 + 2.5 * math.sin(2 * TAU * p), 0.0, 0.0]),
        "thigh_l": bone_rot(LI, NI, lambda p: [-14.0 - 2.5 * math.sin(TAU * p), -5.0, -5.0]),
        "shin_l": bone_rot(LI, NI, lambda p: [24.0 + 4.0 * math.sin(TAU * p), 0.0, 0.0]),
        "foot_l": bone_rot(LI, NI, lambda p: [-10.0 - 1.5 * math.sin(TAU * p), 0.0, 0.0]),
        "thigh_r": bone_rot(LI, NI, lambda p: [-10.0 - 2.5 * math.sin(TAU * p), 6.0, 5.0]),
        "shin_r": bone_rot(LI, NI, lambda p: [20.0 + 4.0 * math.sin(TAU * p), 0.0, 0.0]),
        "foot_r": bone_rot(LI, NI, lambda p: [-10.0 - 1.5 * math.sin(TAU * p), 0.0, 0.0]),
        "shoulder_l": bone_rot(LI, NI, lambda p: [4.0 + 3.0 * math.sin(TAU * p), 8.0, -10.0 - 2.5 * math.cos(TAU * p)]),
        "upper_arm_l": bone_rot(LI, NI, lambda p: [14.0 + 5.0 * math.sin(TAU * p - 0.3), -10.0, -16.0 - 4.0 * math.sin(TAU * p)]),
        "blade_arm_l": bone_rot(LI, NI, lambda p: [-24.0 - 5.0 * math.sin(TAU * p - 0.6), 12.0, -6.0]),
        "shoulder_r": bone_rot(LI, NI, lambda p: [4.0 - 3.0 * math.sin(TAU * p), -8.0, 10.0 + 2.5 * math.cos(TAU * p)]),
        "upper_arm_r": bone_rot(LI, NI, lambda p: [12.0 - 5.0 * math.sin(TAU * p - 0.3), 10.0, 16.0 + 4.0 * math.sin(TAU * p)]),
        "blade_arm_r": bone_rot(LI, NI, lambda p: [-26.0 + 5.0 * math.sin(TAU * p - 0.6), -12.0, 6.0]),
        "tendril_0": bone_rot(LI, NI, lambda p: [18.0 + 7.0 * math.sin(TAU * p), 0.0, 8.0 * math.cos(TAU * p)]),
        "tendril_1": bone_rot(LI, NI, lambda p: [16.0 + 9.0 * math.sin(TAU * p - 0.6), 0.0, 10.0 * math.cos(TAU * p - 0.6)]),
        "tendril_2": bone_rot(LI, NI, lambda p: [14.0 + 11.0 * math.sin(TAU * p - 1.2), 0.0, 12.0 * math.cos(TAU * p - 1.2)]),
        "tendril_3": bone_rot(LI, NI, lambda p: [12.0 + 13.0 * math.sin(TAU * p - 1.8), 0.0, 14.0 * math.cos(TAU * p - 1.8)]),
    }

    # WALK (0.72s, 30 steps): lithe, low-slung predatory assassin prowl/sprint —
    # cat-like hip glide, sinuous S-curve spine twist, deep bent knees & springing ankles,
    # blades swept back in assassin glide, whipping shadow tendrils
    LW, NW = 0.72, 30
    walk_bones = {
        "pelvis": bone_pos_rot(
            LW, NW,
            lambda p: [0.85 * math.sin(TAU * p), -1.85 + 0.95 * math.cos(2 * TAU * p), 0.35 * math.sin(2 * TAU * p)],
            lambda p: [18.0 + 3.5 * math.cos(2 * TAU * p), 14.0 * math.sin(TAU * p), -5.5 * math.sin(TAU * p)],
        ),
        "spine": bone_rot(LW, NW, lambda p: [16.0 + 3.5 * math.cos(2 * TAU * p - 0.3), -12.0 * math.sin(TAU * p), 5.0 * math.sin(TAU * p)]),
        "chest": bone_rot(LW, NW, lambda p: [11.0 + 3.0 * math.sin(2 * TAU * p - 0.4), -14.0 * math.sin(TAU * p - 0.2), 4.0 * math.sin(TAU * p)]),
        "collar": bone_rot(LW, NW, lambda p: [-8.0, 4.0 * math.sin(TAU * p), 0.0]),
        "neck": bone_rot(LW, NW, lambda p: [-16.0 - 2.0 * math.cos(2 * TAU * p), 8.0 * math.sin(TAU * p), -2.5 * math.sin(TAU * p)]),
        "head": bone_rot(LW, NW, lambda p: [-20.0 - 3.0 * math.cos(2 * TAU * p), 11.0 * math.sin(TAU * p), -3.0 * math.sin(TAU * p)]),
        # Springy cat-like stride legs
        "thigh_l": bone_rot(LW, NW, lambda p: [-42.0 * math.sin(TAU * p) - 10.0, -4.0, -4.0 + 3.0 * math.sin(TAU * p)]),
        "shin_l": bone_rot(LW, NW, lambda p: [max(0.0, 56.0 * math.sin(TAU * p - 0.78)) + 14.0, 0.0, 0.0]),
        "foot_l": bone_rot(LW, NW, lambda p: [22.0 * math.sin(TAU * p + 0.55) - 10.0, 0.0, 0.0]),
        "thigh_r": bone_rot(LW, NW, lambda p: [42.0 * math.sin(TAU * p) - 10.0, 4.0, 4.0 - 3.0 * math.sin(TAU * p)]),
        "shin_r": bone_rot(LW, NW, lambda p: [max(0.0, -56.0 * math.sin(TAU * p - 0.78)) + 14.0, 0.0, 0.0]),
        "foot_r": bone_rot(LW, NW, lambda p: [-22.0 * math.sin(TAU * p + 0.55) - 10.0, 0.0, 0.0]),
        # Swept-back predatory assassin blades with fluid counter-pump
        "shoulder_l": bone_rot(LW, NW, lambda p: [14.0 + 10.0 * math.sin(TAU * p), 12.0, -14.0]),
        "upper_arm_l": bone_rot(LW, NW, lambda p: [26.0 + 22.0 * math.sin(TAU * p), -12.0, -22.0 - 5.0 * math.cos(TAU * p)]),
        "blade_arm_l": bone_rot(LW, NW, lambda p: [-28.0 - 14.0 * math.sin(TAU * p - 0.35), 14.0, -8.0]),
        "shoulder_r": bone_rot(LW, NW, lambda p: [14.0 - 10.0 * math.sin(TAU * p), -12.0, 14.0]),
        "upper_arm_r": bone_rot(LW, NW, lambda p: [26.0 - 22.0 * math.sin(TAU * p), 12.0, 22.0 + 5.0 * math.cos(TAU * p)]),
        "blade_arm_r": bone_rot(LW, NW, lambda p: [-28.0 + 14.0 * math.sin(TAU * p - 0.35), -14.0, 8.0]),
        # Cascading shadow-cloak whip
        "tendril_0": bone_rot(LW, NW, lambda p: [34.0 + 8.0 * math.cos(2 * TAU * p - 0.4), 0.0, 12.0 * math.sin(TAU * p - 0.3)]),
        "tendril_1": bone_rot(LW, NW, lambda p: [24.0 + 11.0 * math.cos(2 * TAU * p - 0.9), 0.0, 16.0 * math.sin(TAU * p - 0.8)]),
        "tendril_2": bone_rot(LW, NW, lambda p: [18.0 + 14.0 * math.cos(2 * TAU * p - 1.4), 0.0, 20.0 * math.sin(TAU * p - 1.3)]),
        "tendril_3": bone_rot(LW, NW, lambda p: [14.0 + 16.0 * math.cos(2 * TAU * p - 1.9), 0.0, 24.0 * math.sin(TAU * p - 1.8)]),
    }

    # CROSS_LUNGE (0.75s, 30 steps): predatory low coil -> blistering scissor-X lunge cleave at t=0.35s (tick 7) -> fluid spin recovery
    LC, NC = 0.75, 30
    cross_lunge_bones = {
        "pelvis": bone_pos_rot(
            LC, NC,
            lambda p: [
                0.0,
                -3.2 * bell(p, 0.16, 0.18) + 1.4 * bell(p, 0.46, 0.24) - 1.4 * bell(p, 0.75, 0.24),
                2.5 * bell(p, 0.16, 0.18) - 6.8 * bell(p, 0.46, 0.28),
            ],
            lambda p: [
                26.0 * bell(p, 0.16, 0.18) + 36.0 * bell(p, 0.46, 0.28),
                -22.0 * bell(p, 0.18, 0.20) + 28.0 * bell(p, 0.56, 0.30),
                -10.0 * bell(p, 0.46, 0.24),
            ],
        ),
        "spine": bone_rot(LC, NC, lambda p: [22.0 * bell(p, 0.42, 0.34), -18.0 * bell(p, 0.16, 0.18) + 22.0 * bell(p, 0.52, 0.32), 0.0]),
        "chest": bone_rot(LC, NC, lambda p: [14.0 * bell(p, 0.44, 0.34), -16.0 * bell(p, 0.16, 0.18) + 18.0 * bell(p, 0.52, 0.32), 0.0]),
        "head": bone_rot(LC, NC, lambda p: [-24.0 * bell(p, 0.44, 0.36), 10.0 * bell(p, 0.18, 0.18) - 12.0 * bell(p, 0.52, 0.30), 0.0]),
        # Both arms draw wide apart then scissor across chest in an X-cleave peak at p=0.467 (tick 7)
        "shoulder_l": bone_rot(LC, NC, lambda p: [28.0 * bell(p, 0.16, 0.18) - 42.0 * bell(p, 0.467, 0.24), -26.0 * bell(p, 0.16, 0.18) + 46.0 * bell(p, 0.467, 0.24), -32.0 * bell(p, 0.16, 0.18)]),
        "upper_arm_l": bone_rot(LC, NC, lambda p: [38.0 * bell(p, 0.16, 0.18) - 82.0 * bell(p, 0.467, 0.24), -34.0 * bell(p, 0.16, 0.18) + 64.0 * bell(p, 0.467, 0.26), -36.0 * bell(p, 0.16, 0.18) + 26.0 * bell(p, 0.467, 0.24)]),
        "blade_arm_l": bone_rot(LC, NC, lambda p: [18.0 * bell(p, 0.16, 0.18) - 56.0 * bell(p, 0.467, 0.24), 48.0 * bell(p, 0.467, 0.24), -28.0 * bell(p, 0.467, 0.24)]),
        "shoulder_r": bone_rot(LC, NC, lambda p: [28.0 * bell(p, 0.16, 0.18) - 42.0 * bell(p, 0.467, 0.24), 26.0 * bell(p, 0.16, 0.18) - 46.0 * bell(p, 0.467, 0.24), 32.0 * bell(p, 0.16, 0.18)]),
        "upper_arm_r": bone_rot(LC, NC, lambda p: [38.0 * bell(p, 0.16, 0.18) - 82.0 * bell(p, 0.467, 0.24), 34.0 * bell(p, 0.16, 0.18) - 64.0 * bell(p, 0.467, 0.26), 36.0 * bell(p, 0.16, 0.18) - 26.0 * bell(p, 0.467, 0.24)]),
        "blade_arm_r": bone_rot(LC, NC, lambda p: [18.0 * bell(p, 0.16, 0.18) - 56.0 * bell(p, 0.467, 0.24), -48.0 * bell(p, 0.467, 0.24), 28.0 * bell(p, 0.467, 0.24)]),
        "thigh_l": bone_rot(LC, NC, lambda p: [-48.0 * bell(p, 0.18, 0.20) + 34.0 * bell(p, 0.48, 0.26), 0.0, -8.0 * bell(p, 0.45, 0.30)]),
        "shin_l": bone_rot(LC, NC, lambda p: [64.0 * bell(p, 0.18, 0.20) + 28.0 * bell(p, 0.65, 0.28), 0.0, 0.0]),
        "thigh_r": bone_rot(LC, NC, lambda p: [28.0 * bell(p, 0.18, 0.20) - 52.0 * bell(p, 0.48, 0.26), 0.0, 8.0 * bell(p, 0.45, 0.30)]),
        "shin_r": bone_rot(LC, NC, lambda p: [24.0 * bell(p, 0.18, 0.20) + 58.0 * bell(p, 0.56, 0.28), 0.0, 0.0]),
        "tendril_0": bone_rot(LC, NC, lambda p: [54.0 * bell(p, 0.46, 0.34), 0.0, 18.0 * math.sin(TAU * p)]),
        "tendril_1": bone_rot(LC, NC, lambda p: [44.0 * bell(p, 0.52, 0.34), 0.0, -22.0 * math.sin(TAU * p)]),
        "tendril_2": bone_rot(LC, NC, lambda p: [36.0 * bell(p, 0.58, 0.34), 0.0, 26.0 * math.sin(TAU * p)]),
        "tendril_3": bone_rot(LC, NC, lambda p: [30.0 * bell(p, 0.64, 0.34), 0.0, -28.0 * math.sin(TAU * p)]),
    }

    # PHANTOM_DECOY (0.65s, 26 steps): feline corkscrew evasive side-spin & shadow-veil whip
    LD, ND = 0.65, 26
    decoy_bones = {
        "pelvis": bone_pos_rot(
            LD, ND,
            lambda p: [0.0, 2.8 * bell(p, 0.32, 0.28) - 2.2 * bell(p, 0.72, 0.25), 2.4 * bell(p, 0.35, 0.32)],
            lambda p: [-16.0 * bell(p, 0.30, 0.28) + 18.0 * bell(p, 0.72, 0.26), 360.0 * ease_in_out(min(1.0, p / 0.72)), 24.0 * bell(p, 0.34, 0.30)],
        ),
        "spine": bone_rot(LD, ND, lambda p: [18.0 * bell(p, 0.55, 0.38), -22.0 * bell(p, 0.35, 0.30), 14.0 * bell(p, 0.35, 0.30)]),
        "head": bone_rot(LD, ND, lambda p: [-14.0 * bell(p, 0.55, 0.36), 18.0 * bell(p, 0.35, 0.30), 0.0]),
        "upper_arm_l": bone_rot(LD, ND, lambda p: [-48.0 * bell(p, 0.32, 0.28), 32.0 * bell(p, 0.32, 0.28), -52.0 * bell(p, 0.32, 0.28)]),
        "upper_arm_r": bone_rot(LD, ND, lambda p: [-48.0 * bell(p, 0.32, 0.28), -32.0 * bell(p, 0.32, 0.28), 52.0 * bell(p, 0.32, 0.28)]),
        "thigh_l": bone_rot(LD, ND, lambda p: [-56.0 * bell(p, 0.32, 0.28), 0.0, -14.0 * bell(p, 0.32, 0.28)]),
        "shin_l": bone_rot(LD, ND, lambda p: [82.0 * bell(p, 0.32, 0.28), 0.0, 0.0]),
        "thigh_r": bone_rot(LD, ND, lambda p: [-42.0 * bell(p, 0.38, 0.28), 0.0, 14.0 * bell(p, 0.38, 0.28)]),
        "shin_r": bone_rot(LD, ND, lambda p: [68.0 * bell(p, 0.38, 0.28), 0.0, 0.0]),
        "tendril_0": bone_rot(LD, ND, lambda p: [60.0 * bell(p, 0.42, 0.36), 0.0, 32.0 * bell(p, 0.42, 0.36)]),
        "tendril_1": bone_rot(LD, ND, lambda p: [50.0 * bell(p, 0.48, 0.36), 0.0, 38.0 * bell(p, 0.48, 0.36)]),
        "tendril_2": bone_rot(LD, ND, lambda p: [42.0 * bell(p, 0.54, 0.36), 0.0, 42.0 * bell(p, 0.54, 0.36)]),
        "tendril_3": bone_rot(LD, ND, lambda p: [36.0 * bell(p, 0.60, 0.36), 0.0, 46.0 * bell(p, 0.60, 0.36)]),
    }

    # VOID_GUILLOTINE (1.0s, 40 steps): acrobatic spring leap -> skyward arched overhead twin-scythe apex (p=0.35)
    # -> devastating vertical drop-cleave peak at tick 10 (p=0.50) -> feline shock-absorb landing
    LG, NG = 1.0, 40
    guillotine_bones = {
        "pelvis": bone_pos_rot(
            LG, NG,
            lambda p: [
                0.0,
                -3.0 * bell(p, 0.12, 0.14) + 11.5 * bell(p, 0.36, 0.22) - 4.2 * bell(p, 0.62, 0.24),
                -4.8 * bell(p, 0.52, 0.32),
            ],
            lambda p: [
                20.0 * bell(p, 0.12, 0.14) - 24.0 * bell(p, 0.34, 0.18) + 46.0 * bell(p, 0.56, 0.24),
                0.0,
                0.0,
            ],
        ),
        "spine": bone_rot(LG, NG, lambda p: [-28.0 * bell(p, 0.34, 0.20) + 38.0 * bell(p, 0.54, 0.24), 0.0, 0.0]),
        "chest": bone_rot(LG, NG, lambda p: [-22.0 * bell(p, 0.34, 0.20) + 28.0 * bell(p, 0.54, 0.24), 0.0, 0.0]),
        "head": bone_rot(LG, NG, lambda p: [18.0 * bell(p, 0.34, 0.20) - 36.0 * bell(p, 0.56, 0.24), 0.0, 0.0]),
        "shoulder_l": bone_rot(LG, NG, lambda p: [-72.0 * bell(p, 0.34, 0.20) + 28.0 * bell(p, 0.54, 0.20), 0.0, -24.0 * bell(p, 0.34, 0.20)]),
        "upper_arm_l": bone_rot(LG, NG, lambda p: [-138.0 * bell(p, 0.34, 0.20) + 44.0 * bell(p, 0.52, 0.18), 18.0 * bell(p, 0.52, 0.20), -18.0 * bell(p, 0.34, 0.20)]),
        "blade_arm_l": bone_rot(LG, NG, lambda p: [-42.0 * bell(p, 0.34, 0.20) - 68.0 * bell(p, 0.50, 0.16), 14.0 * bell(p, 0.50, 0.18), 0.0]),
        "shoulder_r": bone_rot(LG, NG, lambda p: [-72.0 * bell(p, 0.34, 0.20) + 28.0 * bell(p, 0.54, 0.20), 0.0, 24.0 * bell(p, 0.34, 0.20)]),
        "upper_arm_r": bone_rot(LG, NG, lambda p: [-138.0 * bell(p, 0.34, 0.20) + 44.0 * bell(p, 0.52, 0.18), -18.0 * bell(p, 0.52, 0.20), 18.0 * bell(p, 0.34, 0.20)]),
        "blade_arm_r": bone_rot(LG, NG, lambda p: [-42.0 * bell(p, 0.34, 0.20) - 68.0 * bell(p, 0.50, 0.16), -14.0 * bell(p, 0.50, 0.18), 0.0]),
        "thigh_l": bone_rot(LG, NG, lambda p: [-52.0 * bell(p, 0.12, 0.14) - 44.0 * bell(p, 0.36, 0.18) - 58.0 * bell(p, 0.62, 0.24), 0.0, -10.0 * bell(p, 0.60, 0.26)]),
        "shin_l": bone_rot(LG, NG, lambda p: [68.0 * bell(p, 0.12, 0.14) + 84.0 * bell(p, 0.36, 0.18) + 82.0 * bell(p, 0.62, 0.24), 0.0, 0.0]),
        "thigh_r": bone_rot(LG, NG, lambda p: [-46.0 * bell(p, 0.12, 0.14) - 34.0 * bell(p, 0.36, 0.18) + 22.0 * bell(p, 0.62, 0.24), 0.0, 10.0 * bell(p, 0.60, 0.26)]),
        "shin_r": bone_rot(LG, NG, lambda p: [62.0 * bell(p, 0.12, 0.14) + 74.0 * bell(p, 0.36, 0.18) + 46.0 * bell(p, 0.62, 0.24), 0.0, 0.0]),
        "tendril_0": bone_rot(LG, NG, lambda p: [68.0 * bell(p, 0.38, 0.24) - 24.0 * bell(p, 0.64, 0.22), 0.0, 0.0]),
        "tendril_1": bone_rot(LG, NG, lambda p: [56.0 * bell(p, 0.44, 0.24) - 18.0 * bell(p, 0.70, 0.22), 0.0, 14.0 * math.sin(TAU * p)]),
        "tendril_2": bone_rot(LG, NG, lambda p: [46.0 * bell(p, 0.50, 0.24), 0.0, -16.0 * math.sin(TAU * p)]),
        "tendril_3": bone_rot(LG, NG, lambda p: [38.0 * bell(p, 0.56, 0.24), 0.0, 18.0 * math.sin(TAU * p)]),
    }

    return {
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
        "walk": {"loop": True, "animation_length": LW, "bones": walk_bones},
        "cross_lunge": {"loop": False, "animation_length": LC, "bones": cross_lunge_bones},
        "phantom_decoy": {"loop": False, "animation_length": LD, "bones": decoy_bones},
        "void_guillotine": {"loop": False, "animation_length": LG, "bones": guillotine_bones},
    }


# ---------------------------------------------------------------------------
# 2. ELEMENTAL WISP — Fluid Elemental Signature Cast
# ---------------------------------------------------------------------------
def build_elemental_wisp_clips() -> Dict[str, dict]:
    L, N = 0.90, 36
    sig_bones = {
        "core": bone_pos_rot_scale(
            L, N,
            lambda p: [0.0, 2.2 * bell(p, 0.30, 0.26) - 0.8 * bell(p, 0.62, 0.22), 2.0 * bell(p, 0.24, 0.22) - 4.2 * bell(p, 0.444, 0.22)],
            lambda p: [16.0 * bell(p, 0.444, 0.26), 360.0 * ease_in_out(p), 12.0 * math.sin(TAU * p)],
            lambda p: [1.0 + 0.32 * bell(p, 0.444, 0.20), 1.0 + 0.32 * bell(p, 0.444, 0.20), 1.0 + 0.32 * bell(p, 0.444, 0.20)],
        ),
        "calyx": bone_rot(L, N, lambda p: [0.0, -180.0 * ease_in_out(p), 0.0]),
        "wing_ul": bone_rot(L, N, lambda p: [-18.0 * bell(p, 0.26, 0.24), 48.0 * bell(p, 0.26, 0.24) - 62.0 * bell(p, 0.46, 0.22), 26.0 * bell(p, 0.26, 0.24) - 20.0 * bell(p, 0.46, 0.22)]),
        "wing_ur": bone_rot(L, N, lambda p: [-18.0 * bell(p, 0.26, 0.24), -48.0 * bell(p, 0.26, 0.24) + 62.0 * bell(p, 0.46, 0.22), -26.0 * bell(p, 0.26, 0.24) + 20.0 * bell(p, 0.46, 0.22)]),
        "wing_ll": bone_rot(L, N, lambda p: [14.0 * bell(p, 0.30, 0.24), 42.0 * bell(p, 0.30, 0.24) - 54.0 * bell(p, 0.50, 0.22), 18.0 * bell(p, 0.30, 0.24)]),
        "wing_lr": bone_rot(L, N, lambda p: [14.0 * bell(p, 0.30, 0.24), -42.0 * bell(p, 0.30, 0.24) + 54.0 * bell(p, 0.50, 0.22), -18.0 * bell(p, 0.30, 0.24)]),
        "tail_0": bone_rot(L, N, lambda p: [28.0 * bell(p, 0.45, 0.32), 0.0, 22.0 * math.sin(2 * TAU * p)]),
        "tail_1": bone_rot(L, N, lambda p: [24.0 * bell(p, 0.52, 0.32), 0.0, -28.0 * math.sin(2 * TAU * p - 0.6)]),
        "tail_2": bone_rot(L, N, lambda p: [20.0 * bell(p, 0.58, 0.32), 0.0, 34.0 * math.sin(2 * TAU * p - 1.2)]),
        "orbit_a": bone_rot(L, N, lambda p: [36.0 * bell(p, 0.444, 0.30), 540.0 * ease_in_out(p), 28.0 * bell(p, 0.444, 0.30)]),
        "motes": bone_rot(L, N, lambda p: [0.0, -720.0 * ease_in_out(p), 0.0]),
    }
    return {"signature": {"loop": False, "animation_length": L, "bones": sig_bones}}


# ---------------------------------------------------------------------------
# 3. SOLAR SENTINEL — Consecrated Slam, Sun-Lance Javelin, Phalanx Aura
# ---------------------------------------------------------------------------
def build_solar_sentinel_clips() -> Dict[str, dict]:
    # SLAM (1.0s, 40 steps): mighty overhead weapon raise -> crushing slam at tick 10 (p=0.50)
    LS, NS = 1.0, 40
    slam_bones = {
        "pelvis": bone_pos_rot(
            LS, NS,
            lambda p: [0.0, 1.4 * bell(p, 0.26, 0.22) - 3.6 * bell(p, 0.52, 0.20), -1.8 * bell(p, 0.52, 0.24)],
            lambda p: [-10.0 * bell(p, 0.26, 0.22) + 26.0 * bell(p, 0.52, 0.22), 0.0, 0.0],
        ),
        "torso": bone_rot(LS, NS, lambda p: [-16.0 * bell(p, 0.26, 0.22) + 28.0 * bell(p, 0.52, 0.22), 0.0, 0.0]),
        "chest": bone_rot(LS, NS, lambda p: [-12.0 * bell(p, 0.26, 0.22) + 20.0 * bell(p, 0.52, 0.22), 0.0, 0.0]),
        "head": bone_rot(LS, NS, lambda p: [10.0 * bell(p, 0.26, 0.22) - 22.0 * bell(p, 0.52, 0.24), 0.0, 0.0]),
        "shoulder_r": bone_rot(LS, NS, lambda p: [-64.0 * bell(p, 0.28, 0.22) + 32.0 * bell(p, 0.52, 0.18), 0.0, 16.0 * bell(p, 0.28, 0.22)]),
        "upper_arm_r": bone_rot(LS, NS, lambda p: [-122.0 * bell(p, 0.28, 0.22) + 52.0 * bell(p, 0.52, 0.18), 14.0 * bell(p, 0.52, 0.20), 12.0 * bell(p, 0.28, 0.22)]),
        "forearm_r": bone_rot(LS, NS, lambda p: [-34.0 * bell(p, 0.28, 0.22) + 16.0 * bell(p, 0.52, 0.18), 0.0, 0.0]),
        "lance": bone_rot(LS, NS, lambda p: [-36.0 * bell(p, 0.28, 0.22) + 74.0 * bell(p, 0.50, 0.16), 0.0, 0.0]),
        "shoulder_l": bone_rot(LS, NS, lambda p: [-24.0 * bell(p, 0.28, 0.22) + 18.0 * bell(p, 0.52, 0.20), 14.0 * bell(p, 0.52, 0.22), -14.0 * bell(p, 0.28, 0.22)]),
        "upper_arm_l": bone_rot(LS, NS, lambda p: [-42.0 * bell(p, 0.28, 0.22) + 28.0 * bell(p, 0.52, 0.20), 20.0 * bell(p, 0.52, 0.22), -12.0 * bell(p, 0.28, 0.22)]),
        "shield": bone_rot(LS, NS, lambda p: [22.0 * bell(p, 0.52, 0.22), 18.0 * bell(p, 0.52, 0.22), 0.0]),
        "thigh_l": bone_rot(LS, NS, lambda p: [-34.0 * bell(p, 0.52, 0.22), 0.0, -6.0 * bell(p, 0.52, 0.22)]),
        "shin_l": bone_rot(LS, NS, lambda p: [52.0 * bell(p, 0.52, 0.22), 0.0, 0.0]),
        "thigh_r": bone_rot(LS, NS, lambda p: [18.0 * bell(p, 0.52, 0.22), 0.0, 6.0 * bell(p, 0.52, 0.22)]),
        "shin_r": bone_rot(LS, NS, lambda p: [28.0 * bell(p, 0.52, 0.22), 0.0, 0.0]),
        "cape_0": bone_rot(LS, NS, lambda p: [46.0 * bell(p, 0.56, 0.26), 0.0, 0.0]),
        "cape_1": bone_rot(LS, NS, lambda p: [38.0 * bell(p, 0.62, 0.26), 0.0, 0.0]),
        "plume_base": bone_rot(LS, NS, lambda p: [32.0 * bell(p, 0.56, 0.24), 0.0, 0.0]),
        "plume_tip": bone_rot(LS, NS, lambda p: [38.0 * bell(p, 0.62, 0.24), 0.0, 0.0]),
    }

    # JAVELIN (0.85s, 34 steps): athletic side-coil -> full radiant lance hurl at tick 9 (p=0.529)
    LJ, NJ = 0.85, 34
    javelin_bones = {
        "pelvis": bone_rot(LJ, NJ, lambda p: [6.0 * bell(p, 0.54, 0.26), -36.0 * bell(p, 0.24, 0.22) + 34.0 * bell(p, 0.56, 0.26), 0.0]),
        "torso": bone_rot(LJ, NJ, lambda p: [-10.0 * bell(p, 0.24, 0.22) + 18.0 * bell(p, 0.54, 0.24), -24.0 * bell(p, 0.24, 0.22) + 28.0 * bell(p, 0.56, 0.26), 0.0]),
        "chest": bone_rot(LJ, NJ, lambda p: [-8.0 * bell(p, 0.24, 0.22) + 14.0 * bell(p, 0.54, 0.24), -18.0 * bell(p, 0.24, 0.22) + 22.0 * bell(p, 0.56, 0.26), 0.0]),
        "head": bone_rot(LJ, NJ, lambda p: [0.0, 34.0 * bell(p, 0.24, 0.22) - 34.0 * bell(p, 0.56, 0.26), 0.0]),
        "shoulder_r": bone_rot(LJ, NJ, lambda p: [-48.0 * bell(p, 0.24, 0.22) - 24.0 * bell(p, 0.529, 0.20), -28.0 * bell(p, 0.24, 0.22) + 24.0 * bell(p, 0.529, 0.22), 26.0 * bell(p, 0.24, 0.22)]),
        "upper_arm_r": bone_rot(LJ, NJ, lambda p: [-96.0 * bell(p, 0.24, 0.22) - 54.0 * bell(p, 0.529, 0.20), -34.0 * bell(p, 0.24, 0.22) + 32.0 * bell(p, 0.529, 0.22), 28.0 * bell(p, 0.24, 0.22)]),
        "forearm_r": bone_rot(LJ, NJ, lambda p: [-56.0 * bell(p, 0.24, 0.22) + 18.0 * bell(p, 0.529, 0.18), 0.0, 0.0]),
        "lance": bone_rot(LJ, NJ, lambda p: [-88.0 * bell(p, 0.24, 0.22) - 72.0 * bell(p, 0.529, 0.18), 0.0, 0.0]),
        "shoulder_l": bone_rot(LJ, NJ, lambda p: [-24.0 * bell(p, 0.36, 0.32), 26.0 * bell(p, 0.36, 0.32), -14.0 * bell(p, 0.36, 0.32)]),
        "upper_arm_l": bone_rot(LJ, NJ, lambda p: [-48.0 * bell(p, 0.36, 0.32), 34.0 * bell(p, 0.36, 0.32), -12.0 * bell(p, 0.36, 0.32)]),
        "cape_0": bone_rot(LJ, NJ, lambda p: [28.0 * bell(p, 0.58, 0.26), 0.0, -24.0 * bell(p, 0.58, 0.26)]),
        "cape_1": bone_rot(LJ, NJ, lambda p: [24.0 * bell(p, 0.64, 0.26), 0.0, -28.0 * bell(p, 0.64, 0.26)]),
    }

    # PHALANX (1.10s, 44 steps): cathedral shield-plant brace + golden aura channel
    LP, NP = 1.10, 44
    phalanx_bones = {
        "pelvis": bone_pos_rot(
            LP, NP,
            lambda p: [0.0, -2.2 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0],
            lambda p: [10.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 18.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0],
        ),
        "torso": bone_rot(LP, NP, lambda p: [8.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), -12.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0]),
        "head": bone_rot(LP, NP, lambda p: [-8.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), -6.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0]),
        "shoulder_l": bone_rot(LP, NP, lambda p: [-24.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 34.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), -10.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0)]),
        "upper_arm_l": bone_rot(LP, NP, lambda p: [-54.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 42.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 0.0]),
        "forearm_l": bone_rot(LP, NP, lambda p: [-28.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 18.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 0.0]),
        "shield": bone_rot(LP, NP, lambda p: [8.0 * math.sin(3 * TAU * p) * ramp_hold_decay(p, 0.15, 0.25, 0.75, 0.90), 28.0 * ramp_hold_decay(p, 0.0, 0.20, 0.80, 1.0), 0.0]),
        "upper_arm_r": bone_rot(LP, NP, lambda p: [-48.0 * ramp_hold_decay(p, 0.0, 0.24, 0.76, 1.0), -14.0 * ramp_hold_decay(p, 0.0, 0.24, 0.76, 1.0), 20.0 * ramp_hold_decay(p, 0.0, 0.24, 0.76, 1.0)]),
        "lance": bone_rot(LP, NP, lambda p: [-42.0 * ramp_hold_decay(p, 0.0, 0.24, 0.76, 1.0), 0.0, 0.0]),
        "thigh_l": bone_rot(LP, NP, lambda p: [-26.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), -8.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), -6.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0)]),
        "shin_l": bone_rot(LP, NP, lambda p: [42.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0, 0.0]),
        "thigh_r": bone_rot(LP, NP, lambda p: [18.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 10.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 8.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0)]),
        "shin_r": bone_rot(LP, NP, lambda p: [22.0 * ramp_hold_decay(p, 0.0, 0.22, 0.78, 1.0), 0.0, 0.0]),
        "cape_0": bone_rot(LP, NP, lambda p: [24.0 * ramp_hold_decay(p, 0.1, 0.25, 0.75, 0.95) + 6.0 * math.sin(4 * TAU * p), 0.0, 0.0]),
        "cape_1": bone_rot(LP, NP, lambda p: [28.0 * ramp_hold_decay(p, 0.1, 0.25, 0.75, 0.95) + 9.0 * math.sin(4 * TAU * p - 0.8), 0.0, 0.0]),
    }

    return {
        "slam": {"loop": False, "animation_length": LS, "bones": slam_bones},
        "javelin": {"loop": False, "animation_length": LJ, "bones": javelin_bones},
        "phalanx": {"loop": False, "animation_length": LP, "bones": phalanx_bones},
    }


# ---------------------------------------------------------------------------
# 4. ASTRAL ACOLYTE — Singularity Repulse, Orbiting Star-Orbs, Gravity Well
# ---------------------------------------------------------------------------
def build_astral_acolyte_clips() -> Dict[str, dict]:
    # REPULSE (0.75s, 30 steps): swift gather -> sweeping outward astral palm push at tick 6 (p=0.40)
    LR, NR = 0.75, 30
    repulse_bones = {
        "root": bone_pos_rot(
            LR, NR,
            lambda p: [0.0, 2.4 * bell(p, 0.42, 0.34), 3.6 * bell(p, 0.48, 0.34)],
            lambda p: [-16.0 * bell(p, 0.45, 0.34), 0.0, 0.0],
        ),
        "torso": bone_rot(LR, NR, lambda p: [14.0 * bell(p, 0.18, 0.18) - 22.0 * bell(p, 0.42, 0.26), 0.0, 0.0]),
        "chest": bone_rot(LR, NR, lambda p: [-14.0 * bell(p, 0.42, 0.26), 0.0, 0.0]),
        "sleeve_l": bone_rot(LR, NR, lambda p: [-34.0 * bell(p, 0.16, 0.18) - 72.0 * bell(p, 0.40, 0.24), 48.0 * bell(p, 0.16, 0.18) - 42.0 * bell(p, 0.40, 0.24), -48.0 * bell(p, 0.40, 0.24)]),
        "hand_l": bone_rot(LR, NR, lambda p: [-32.0 * bell(p, 0.40, 0.22), 0.0, -24.0 * bell(p, 0.40, 0.22)]),
        "sleeve_r": bone_rot(LR, NR, lambda p: [-34.0 * bell(p, 0.16, 0.18) - 72.0 * bell(p, 0.40, 0.24), -48.0 * bell(p, 0.16, 0.18) + 42.0 * bell(p, 0.40, 0.24), 48.0 * bell(p, 0.40, 0.24)]),
        "hand_r": bone_rot(LR, NR, lambda p: [-32.0 * bell(p, 0.40, 0.22), 0.0, 24.0 * bell(p, 0.40, 0.22)]),
        "staff": bone_rot(LR, NR, lambda p: [42.0 * bell(p, 0.40, 0.24), 0.0, 22.0 * bell(p, 0.40, 0.24)]),
        "prayer_ring": bone_rot(LR, NR, lambda p: [0.0, 360.0 * ease_in_out(p), 28.0 * bell(p, 0.40, 0.28)]),
        "cloak_0": bone_rot(LR, NR, lambda p: [34.0 * bell(p, 0.48, 0.30), 0.0, 0.0]),
        "cloak_1": bone_rot(LR, NR, lambda p: [44.0 * bell(p, 0.56, 0.30), 0.0, 0.0]),
    }

    # STAR_ORBS (1.10s, 44 steps): levitating celestial conductor flourish with 3 rhythmic launch beats
    LO, NO = 1.10, 44
    def three_beats(p: float) -> float:
        return bell(p, 0.36, 0.11) + bell(p, 0.60, 0.11) + bell(p, 0.82, 0.11)

    orbs_bones = {
        "root": bone_pos_rot(
            LO, NO,
            lambda p: [0.0, 2.8 * ramp_hold_decay(p, 0.0, 0.18, 0.82, 1.0) + 0.5 * math.sin(3 * TAU * p), 0.0],
            lambda p: [-4.0 * ramp_hold_decay(p, 0.0, 0.18, 0.82, 1.0), 10.0 * math.sin(2 * TAU * p), 0.0],
        ),
        "torso": bone_rot(LO, NO, lambda p: [-8.0 * ramp_hold_decay(p, 0.0, 0.18, 0.82, 1.0) + 12.0 * three_beats(p), 12.0 * math.sin(2 * TAU * p), 0.0]),
        "sleeve_l": bone_rot(LO, NO, lambda p: [-86.0 * ramp_hold_decay(p, 0.0, 0.20, 0.84, 1.0) + 26.0 * three_beats(p), 22.0 * math.sin(3 * TAU * p), -24.0 * ramp_hold_decay(p, 0.0, 0.20, 0.84, 1.0)]),
        "sleeve_r": bone_rot(LO, NO, lambda p: [-94.0 * ramp_hold_decay(p, 0.0, 0.18, 0.84, 1.0) + 34.0 * three_beats(p), -18.0 * math.sin(3 * TAU * p), 24.0 * ramp_hold_decay(p, 0.0, 0.18, 0.84, 1.0)]),
        "staff": bone_rot(LO, NO, lambda p: [-24.0 * ramp_hold_decay(p, 0.0, 0.18, 0.84, 1.0) + 46.0 * three_beats(p), 0.0, 14.0 * math.sin(3 * TAU * p)]),
        "prayer_ring": bone_rot(LO, NO, lambda p: [16.0 * math.sin(TAU * p), 720.0 * ease_in_out(p), 12.0 * math.cos(TAU * p)]),
        "cloak_0": bone_rot(LO, NO, lambda p: [18.0 + 10.0 * three_beats(p), 0.0, 10.0 * math.sin(2 * TAU * p)]),
        "cloak_1": bone_rot(LO, NO, lambda p: [22.0 + 12.0 * three_beats(p), 0.0, -14.0 * math.sin(2 * TAU * p)]),
    }

    # GRAVITY_WELL (1.0s, 40 steps): levitating spiral convergence gesture peaking at tick 10 (p=0.50)
    LG, NG = 1.0, 40
    gravity_bones = {
        "root": bone_pos_rot(
            LG, NG,
            lambda p: [0.0, 4.2 * bell(p, 0.45, 0.40), 0.0],
            lambda p: [-10.0 * bell(p, 0.30, 0.28) + 12.0 * bell(p, 0.56, 0.26), 0.0, 0.0],
        ),
        "torso": bone_rot(LG, NG, lambda p: [-12.0 * bell(p, 0.28, 0.26) + 18.0 * bell(p, 0.54, 0.26), 0.0, 0.0]),
        "head": bone_rot(LG, NG, lambda p: [-16.0 * bell(p, 0.30, 0.26) + 12.0 * bell(p, 0.54, 0.24), 0.0, 0.0]),
        "sleeve_l": bone_rot(LG, NG, lambda p: [-64.0 * bell(p, 0.28, 0.24) - 84.0 * bell(p, 0.50, 0.24), -38.0 * bell(p, 0.28, 0.24) + 56.0 * bell(p, 0.50, 0.24), -44.0 * bell(p, 0.28, 0.24) + 22.0 * bell(p, 0.50, 0.24)]),
        "sleeve_r": bone_rot(LG, NG, lambda p: [-64.0 * bell(p, 0.28, 0.24) - 84.0 * bell(p, 0.50, 0.24), 38.0 * bell(p, 0.28, 0.24) - 56.0 * bell(p, 0.50, 0.24), 44.0 * bell(p, 0.28, 0.24) - 22.0 * bell(p, 0.50, 0.24)]),
        "staff": bone_rot(LG, NG, lambda p: [-48.0 * bell(p, 0.28, 0.24) + 38.0 * bell(p, 0.52, 0.22), 0.0, 0.0]),
        "prayer_ring": bone_rot(LG, NG, lambda p: [42.0 * bell(p, 0.50, 0.32), -540.0 * ease_in_out(p), 28.0 * bell(p, 0.50, 0.32)]),
        "robe_lower": bone_rot(LG, NG, lambda p: [14.0 * bell(p, 0.45, 0.36), 0.0, 0.0]),
        "cloak_0": bone_rot(LG, NG, lambda p: [28.0 * bell(p, 0.46, 0.34), 0.0, 0.0]),
        "cloak_1": bone_rot(LG, NG, lambda p: [36.0 * bell(p, 0.54, 0.34), 0.0, 0.0]),
    }

    return {
        "repulse": {"loop": False, "animation_length": LR, "bones": repulse_bones},
        "star_orbs": {"loop": False, "animation_length": LO, "bones": orbs_bones},
        "gravity_well": {"loop": False, "animation_length": LG, "bones": gravity_bones},
    }


# ---------------------------------------------------------------------------
# 5. DAWN SERAPH (SOLARIEL) — Feather Storm, Solar Prism Beam, Gilded Dive-Judgment
# ---------------------------------------------------------------------------
def build_dawn_seraph_clips() -> Dict[str, dict]:
    # FEATHER_STORM (1.15s, 46 steps): 6-wing regal spread -> 2 razor wing-flick volleys at t=0.50s (tick 10) & t=0.80s (tick 16)
    LF, NF = 1.15, 46
    def volley_snap(p: float) -> float:
        return bell(p, 0.435, 0.12) + bell(p, 0.696, 0.12)

    feather_bones = {
        "pelvis": bone_pos_rot(
            LF, NF,
            lambda p: [0.0, 3.2 * bell(p, 0.32, 0.30) - 1.0 * volley_snap(p), 1.6 * bell(p, 0.28, 0.24) - 2.0 * volley_snap(p)],
            lambda p: [-12.0 * bell(p, 0.28, 0.24) + 14.0 * volley_snap(p), 0.0, 0.0],
        ),
        "spine": bone_rot(LF, NF, lambda p: [-14.0 * bell(p, 0.28, 0.24) + 16.0 * volley_snap(p), 0.0, 0.0]),
        "chest": bone_rot(LF, NF, lambda p: [-10.0 * bell(p, 0.28, 0.24) + 14.0 * volley_snap(p), 0.0, 0.0]),
        "head": bone_rot(LF, NF, lambda p: [-8.0 * bell(p, 0.28, 0.24) + 6.0 * volley_snap(p), 0.0, 0.0]),
        # All 6 wings draw wide open then snap forward in cascading wave beats
        "wing_l1_base": bone_rot(LF, NF, lambda p: [-12.0 * bell(p, 0.26, 0.24), 48.0 * bell(p, 0.26, 0.24) - 58.0 * volley_snap(p), 28.0 * bell(p, 0.26, 0.24)]),
        "wing_l1_tip": bone_rot(LF, NF, lambda p: [0.0, 32.0 * bell(p, 0.24, 0.22) - 46.0 * volley_snap(p - 0.04), 16.0 * bell(p, 0.24, 0.22)]),
        "wing_r1_base": bone_rot(LF, NF, lambda p: [-12.0 * bell(p, 0.26, 0.24), -48.0 * bell(p, 0.26, 0.24) + 58.0 * volley_snap(p), -28.0 * bell(p, 0.26, 0.24)]),
        "wing_r1_tip": bone_rot(LF, NF, lambda p: [0.0, -32.0 * bell(p, 0.24, 0.22) + 46.0 * volley_snap(p - 0.04), -16.0 * bell(p, 0.24, 0.22)]),
        "wing_l2_base": bone_rot(LF, NF, lambda p: [0.0, 44.0 * bell(p, 0.28, 0.24) - 54.0 * volley_snap(p - 0.03), 18.0 * bell(p, 0.28, 0.24)]),
        "wing_l2_tip": bone_rot(LF, NF, lambda p: [0.0, 28.0 * bell(p, 0.26, 0.22) - 42.0 * volley_snap(p - 0.06), 12.0 * bell(p, 0.26, 0.22)]),
        "wing_r2_base": bone_rot(LF, NF, lambda p: [0.0, -44.0 * bell(p, 0.28, 0.24) + 54.0 * volley_snap(p - 0.03), -18.0 * bell(p, 0.28, 0.24)]),
        "wing_r2_tip": bone_rot(LF, NF, lambda p: [0.0, -28.0 * bell(p, 0.26, 0.22) + 42.0 * volley_snap(p - 0.06), -12.0 * bell(p, 0.26, 0.22)]),
        "wing_l3_base": bone_rot(LF, NF, lambda p: [10.0 * bell(p, 0.30, 0.24), 38.0 * bell(p, 0.30, 0.24) - 46.0 * volley_snap(p - 0.06), 14.0 * bell(p, 0.30, 0.24)]),
        "wing_l3_tip": bone_rot(LF, NF, lambda p: [0.0, 24.0 * bell(p, 0.28, 0.22) - 36.0 * volley_snap(p - 0.09), 10.0 * bell(p, 0.28, 0.22)]),
        "wing_r3_base": bone_rot(LF, NF, lambda p: [10.0 * bell(p, 0.30, 0.24), -38.0 * bell(p, 0.30, 0.24) + 46.0 * volley_snap(p - 0.06), -14.0 * bell(p, 0.30, 0.24)]),
        "wing_r3_tip": bone_rot(LF, NF, lambda p: [0.0, -24.0 * bell(p, 0.28, 0.22) + 36.0 * volley_snap(p - 0.09), -10.0 * bell(p, 0.28, 0.22)]),
        "upper_arm_l": bone_rot(LF, NF, lambda p: [-42.0 * bell(p, 0.28, 0.26), -36.0 * bell(p, 0.28, 0.26) + 28.0 * volley_snap(p), -34.0 * bell(p, 0.28, 0.26)]),
        "upper_arm_r": bone_rot(LF, NF, lambda p: [-42.0 * bell(p, 0.28, 0.26), 36.0 * bell(p, 0.28, 0.26) - 28.0 * volley_snap(p), 34.0 * bell(p, 0.28, 0.26)]),
        "spear": bone_rot(LF, NF, lambda p: [-24.0 * bell(p, 0.28, 0.26) + 22.0 * volley_snap(p), 0.0, 0.0]),
        "ring_0": bone_rot(LF, NF, lambda p: [0.0, 0.0, 360.0 * ease_in_out(p)]),
        "ring_1": bone_rot(LF, NF, lambda p: [0.0, 0.0, -360.0 * ease_in_out(p)]),
        "ring_2": bone_rot(LF, NF, lambda p: [0.0, 0.0, 540.0 * ease_in_out(p)]),
        "robe_front": bone_rot(LF, NF, lambda p: [18.0 * volley_snap(p), 0.0, 0.0]),
        "robe_back_l": bone_rot(LF, NF, lambda p: [24.0 * bell(p, 0.55, 0.36), 0.0, -10.0 * volley_snap(p)]),
        "robe_back_r": bone_rot(LF, NF, lambda p: [24.0 * bell(p, 0.55, 0.36), 0.0, 10.0 * volley_snap(p)]),
    }

    # PRISM_BEAM (2.60s, 52 steps): serene solar focus -> sweeping 110-deg horizontal torso & spear beam sweep
    LP, NP = 2.60, 52
    def sweep_yaw(p: float) -> float:
        # Windup 0..0.38 (-55 deg), active sweep 0.38..0.88 (-55 -> +55 deg), recover 0.88..1.0 (+55 -> 0)
        if p < 0.38:
            return -55.0 * ease_in_out(p / 0.38)
        if p <= 0.88:
            return -55.0 + 110.0 * ease_in_out((p - 0.38) / 0.50)
        return 55.0 * (1.0 - ease_in_out((p - 0.88) / 0.12))

    prism_bones = {
        "pelvis": bone_pos_rot(
            LP, NP,
            lambda p: [0.0, 3.6 * ramp_hold_decay(p, 0.0, 0.22, 0.86, 1.0) + 0.6 * math.sin(4 * TAU * p), 0.0],
            lambda p: [-6.0 * ramp_hold_decay(p, 0.0, 0.22, 0.86, 1.0), 0.45 * sweep_yaw(p), 0.0],
        ),
        "spine": bone_rot(LP, NP, lambda p: [-8.0 * ramp_hold_decay(p, 0.0, 0.22, 0.86, 1.0), 0.30 * sweep_yaw(p), 0.0]),
        "chest": bone_rot(LP, NP, lambda p: [-6.0 * ramp_hold_decay(p, 0.0, 0.22, 0.86, 1.0), 0.25 * sweep_yaw(p), 0.0]),
        "head": bone_rot(LP, NP, lambda p: [6.0 * ramp_hold_decay(p, 0.0, 0.22, 0.86, 1.0), 0.15 * sweep_yaw(p), 0.0]),
        "upper_arm_r": bone_rot(LP, NP, lambda p: [-92.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0), 0.0, 12.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0)]),
        "forearm_r": bone_rot(LP, NP, lambda p: [-18.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0), 0.0, 0.0]),
        "spear": bone_rot(LP, NP, lambda p: [78.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0), 0.0, 0.0]),
        "upper_arm_l": bone_rot(LP, NP, lambda p: [-48.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0), 28.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0), -18.0 * ramp_hold_decay(p, 0.0, 0.24, 0.86, 1.0)]),
        "wing_l1_base": bone_rot(LP, NP, lambda p: [0.0, 32.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) + 8.0 * math.sin(6 * TAU * p), 18.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "wing_r1_base": bone_rot(LP, NP, lambda p: [0.0, -32.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) - 8.0 * math.sin(6 * TAU * p), -18.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "wing_l2_base": bone_rot(LP, NP, lambda p: [0.0, 26.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) + 7.0 * math.sin(6 * TAU * p - 0.6), 12.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "wing_r2_base": bone_rot(LP, NP, lambda p: [0.0, -26.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) - 7.0 * math.sin(6 * TAU * p - 0.6), -12.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "wing_l3_base": bone_rot(LP, NP, lambda p: [0.0, 20.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) + 6.0 * math.sin(6 * TAU * p - 1.2), 8.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "wing_r3_base": bone_rot(LP, NP, lambda p: [0.0, -20.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0) - 6.0 * math.sin(6 * TAU * p - 1.2), -8.0 * ramp_hold_decay(p, 0.0, 0.20, 0.86, 1.0)]),
        "ring_0": bone_rot(LP, NP, lambda p: [0.0, 0.0, 720.0 * ease_in_out(p)]),
        "ring_1": bone_rot(LP, NP, lambda p: [0.0, 0.0, -720.0 * ease_in_out(p)]),
        "ring_2": bone_rot(LP, NP, lambda p: [0.0, 0.0, 1080.0 * ease_in_out(p)]),
    }

    # DIVE_JUDGMENT (1.50s, 60 steps): soaring ascent (0..0.38) -> sleek folded-wing meteor dive (0.38..0.64, impact tick 18 p=0.60) -> angelic wing-flare shockwave recovery
    LD, ND = 1.50, 60
    dive_bones = {
        "pelvis": bone_pos_rot(
            LD, ND,
            lambda p: [0.0, 7.5 * bell(p, 0.26, 0.24) - 4.0 * bell(p, 0.64, 0.18), -3.5 * bell(p, 0.54, 0.22)],
            lambda p: [-24.0 * bell(p, 0.24, 0.22) + 52.0 * bell(p, 0.52, 0.18) + 18.0 * bell(p, 0.72, 0.18), 0.0, 0.0],
        ),
        "spine": bone_rot(LD, ND, lambda p: [-18.0 * bell(p, 0.24, 0.22) + 28.0 * bell(p, 0.54, 0.20), 0.0, 0.0]),
        "chest": bone_rot(LD, ND, lambda p: [-14.0 * bell(p, 0.24, 0.22) + 20.0 * bell(p, 0.54, 0.20), 0.0, 0.0]),
        "head": bone_rot(LD, ND, lambda p: [14.0 * bell(p, 0.24, 0.22) - 34.0 * bell(p, 0.54, 0.22), 0.0, 0.0]),
        "upper_arm_r": bone_rot(LD, ND, lambda p: [-148.0 * bell(p, 0.26, 0.22) - 102.0 * bell(p, 0.56, 0.20), 0.0, 18.0 * bell(p, 0.26, 0.22)]),
        "spear": bone_rot(LD, ND, lambda p: [-32.0 * bell(p, 0.26, 0.22) + 84.0 * bell(p, 0.58, 0.16), 0.0, 0.0]),
        "upper_arm_l": bone_rot(LD, ND, lambda p: [-56.0 * bell(p, 0.26, 0.24) + 24.0 * bell(p, 0.68, 0.20), 22.0 * bell(p, 0.56, 0.22), -32.0 * bell(p, 0.72, 0.20)]),
        # Wings spread high on ascent, fold razor-tight for dive, then explode open on landing shockwave!
        "wing_l1_base": bone_rot(LD, ND, lambda p: [-18.0 * bell(p, 0.24, 0.22), 42.0 * bell(p, 0.24, 0.22) - 52.0 * bell(p, 0.50, 0.16) + 56.0 * bell(p, 0.72, 0.20), 34.0 * bell(p, 0.24, 0.22) - 22.0 * bell(p, 0.50, 0.16) + 32.0 * bell(p, 0.72, 0.20)]),
        "wing_r1_base": bone_rot(LD, ND, lambda p: [-18.0 * bell(p, 0.24, 0.22), -42.0 * bell(p, 0.24, 0.22) + 52.0 * bell(p, 0.50, 0.16) - 56.0 * bell(p, 0.72, 0.20), -34.0 * bell(p, 0.24, 0.22) + 22.0 * bell(p, 0.50, 0.16) - 32.0 * bell(p, 0.72, 0.20)]),
        "wing_l2_base": bone_rot(LD, ND, lambda p: [0.0, 36.0 * bell(p, 0.26, 0.22) - 48.0 * bell(p, 0.50, 0.16) + 50.0 * bell(p, 0.74, 0.20), 22.0 * bell(p, 0.74, 0.20)]),
        "wing_r2_base": bone_rot(LD, ND, lambda p: [0.0, -36.0 * bell(p, 0.26, 0.22) + 48.0 * bell(p, 0.50, 0.16) - 50.0 * bell(p, 0.74, 0.20), -22.0 * bell(p, 0.74, 0.20)]),
        "wing_l3_base": bone_rot(LD, ND, lambda p: [0.0, 30.0 * bell(p, 0.28, 0.22) - 42.0 * bell(p, 0.50, 0.16) + 44.0 * bell(p, 0.76, 0.20), 16.0 * bell(p, 0.76, 0.20)]),
        "wing_r3_base": bone_rot(LD, ND, lambda p: [0.0, -30.0 * bell(p, 0.28, 0.22) + 42.0 * bell(p, 0.50, 0.16) - 44.0 * bell(p, 0.76, 0.20), -16.0 * bell(p, 0.76, 0.20)]),
        "ring_0": bone_rot(LD, ND, lambda p: [0.0, 0.0, 540.0 * ease_in_out(p)]),
        "ring_1": bone_rot(LD, ND, lambda p: [0.0, 0.0, -540.0 * ease_in_out(p)]),
        "ring_2": bone_rot(LD, ND, lambda p: [0.0, 0.0, 720.0 * ease_in_out(p)]),
        "robe_back_l": bone_rot(LD, ND, lambda p: [44.0 * bell(p, 0.54, 0.22) + 28.0 * bell(p, 0.74, 0.20), 0.0, -14.0 * bell(p, 0.74, 0.20)]),
        "robe_back_r": bone_rot(LD, ND, lambda p: [44.0 * bell(p, 0.54, 0.22) + 28.0 * bell(p, 0.74, 0.20), 0.0, 14.0 * bell(p, 0.74, 0.20)]),
    }

    return {
        "feather_storm": {"loop": False, "animation_length": LF, "bones": feather_bones},
        "prism_beam": {"loop": False, "animation_length": LP, "bones": prism_bones},
        "dive_judgment": {"loop": False, "animation_length": LD, "bones": dive_bones},
    }


def main():
    update_entity_anims("umbral_stalker", build_umbral_stalker_clips())
    update_entity_anims("elemental_wisp", build_elemental_wisp_clips())
    update_entity_anims("solar_sentinel", build_solar_sentinel_clips())
    update_entity_anims("astral_acolyte", build_astral_acolyte_clips())
    update_entity_anims("dawn_seraph", build_dawn_seraph_clips())
    print("ALL SKILL ANIMATIONS AUTHORED AND RIG-VALIDATED.")


if __name__ == "__main__":
    main()
