#!/usr/bin/env python3
"""Author silky-smooth sinusoidal locomotion (walk/move/fly) and idle clips for all Duality v4 entities.

Preserves EVERY existing attack/skill clip bit-for-bit so all contact-tick timing contracts
(MobAttackTimingTest, SolarielTimingTest) remain 100% intact. Validates every animated bone name
against its corresponding duality_v4 .geo.json rig.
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
    print(f"[anim] {entity}.animation.json updated clips={list(new_clips.keys())} total={list(data['animations'].keys())}")


# ---------------------------------------------------------------------------
# 1. SOLAR SENTINEL — Heavy Cathedral Knight Walk + Living Idle
# ---------------------------------------------------------------------------
def build_solar_sentinel_clips() -> Dict[str, dict]:
    # WALK (1.0s, 24 steps): weighty alternating bipedal march with realistic knee flex,
    # ankle plant, hip sway, counter-torso twist, braced shield, marching lance, flowing cape & plume
    L, N = 1.0, 24
    walk_bones = {
        "pelvis": bone_pos_rot(
            L, N,
            lambda p: [0.45 * math.sin(TAU * p), -0.35 + 0.65 * math.cos(2 * TAU * p), 0.0],
            lambda p: [4.5 + 1.5 * math.cos(2 * TAU * p), 7.0 * math.sin(TAU * p), -2.8 * math.sin(TAU * p)],
        ),
        "torso": bone_rot(L, N, lambda p: [4.0 + 1.5 * math.cos(2 * TAU * p), -5.0 * math.sin(TAU * p), 1.8 * math.sin(TAU * p)]),
        "chest": bone_rot(L, N, lambda p: [2.5 + 1.2 * math.sin(2 * TAU * p), -6.5 * math.sin(TAU * p), 1.5 * math.sin(TAU * p)]),
        "head": bone_rot(L, N, lambda p: [-5.0 - 1.5 * math.cos(2 * TAU * p), 5.0 * math.sin(TAU * p), 0.0]),
        # Left leg (phase 0)
        "thigh_l": bone_rot(L, N, lambda p: [-28.0 * math.sin(TAU * p) - 2.0, 0.0, 1.5 * math.sin(TAU * p)]),
        "shin_l": bone_rot(L, N, lambda p: [max(0.0, 38.0 * math.sin(TAU * p - 0.85)) + 5.0, 0.0, 0.0]),
        "foot_l": bone_rot(L, N, lambda p: [14.0 * math.sin(TAU * p + 0.45) - 3.0, 0.0, 0.0]),
        # Right leg (phase pi)
        "thigh_r": bone_rot(L, N, lambda p: [28.0 * math.sin(TAU * p) - 2.0, 0.0, -1.5 * math.sin(TAU * p)]),
        "shin_r": bone_rot(L, N, lambda p: [max(0.0, -38.0 * math.sin(TAU * p - 0.85)) + 5.0, 0.0, 0.0]),
        "foot_r": bone_rot(L, N, lambda p: [-14.0 * math.sin(TAU * p + 0.45) - 3.0, 0.0, 0.0]),
        # Shield arm braced forward with heavy counter-sway
        "shoulder_l": bone_rot(L, N, lambda p: [-4.0 + 4.0 * math.sin(TAU * p), 6.0, -3.0]),
        "upper_arm_l": bone_rot(L, N, lambda p: [-18.0 + 10.0 * math.sin(TAU * p), 14.0, -6.0]),
        "forearm_l": bone_rot(L, N, lambda p: [-14.0 + 4.0 * math.cos(2 * TAU * p), 12.0, 0.0]),
        "shield": bone_rot(L, N, lambda p: [0.0, 12.0 + 3.0 * math.sin(TAU * p), 0.0]),
        # Lance arm marching rhythmically opposite right leg
        "shoulder_r": bone_rot(L, N, lambda p: [-3.0 - 5.0 * math.sin(TAU * p), -4.0, 3.0]),
        "upper_arm_r": bone_rot(L, N, lambda p: [-12.0 - 16.0 * math.sin(TAU * p), -6.0, 5.0]),
        "forearm_r": bone_rot(L, N, lambda p: [-16.0 - 6.0 * math.sin(TAU * p - 0.4), 0.0, 0.0]),
        "lance": bone_rot(L, N, lambda p: [-18.0 - 5.0 * math.sin(TAU * p - 0.5), 0.0, 0.0]),
        # Secondary cloth & plume follow-through
        "tabard_f": bone_rot(L, N, lambda p: [-6.0 + 8.0 * math.cos(2 * TAU * p - 0.4), 0.0, 4.0 * math.sin(TAU * p)]),
        "cape_0": bone_rot(L, N, lambda p: [14.0 + 5.5 * math.cos(2 * TAU * p - 0.6), 0.0, 3.5 * math.sin(TAU * p - 0.4)]),
        "cape_1": bone_rot(L, N, lambda p: [12.0 + 7.5 * math.cos(2 * TAU * p - 1.2), 0.0, 5.0 * math.sin(TAU * p - 0.9)]),
        "plume_base": bone_rot(L, N, lambda p: [10.0 + 5.0 * math.cos(2 * TAU * p - 0.5), 0.0, 3.0 * math.sin(TAU * p)]),
        "plume_tip": bone_rot(L, N, lambda p: [12.0 + 8.0 * math.cos(2 * TAU * p - 1.1), 0.0, 5.0 * math.sin(TAU * p - 0.6)]),
    }

    # IDLE (2.8s, 28 steps): dignified breathing armored paladin
    LI, NI = 2.8, 28
    idle_bones = {
        "pelvis": bone_pos_rot(
            LI, NI,
            lambda p: [0.0, 0.35 * (1.0 - math.cos(TAU * p)), 0.0],
            lambda p: [0.8 * math.sin(TAU * p), 1.5 * math.sin(TAU * p), 0.0],
        ),
        "chest": bone_rot(LI, NI, lambda p: [2.2 * (0.5 - 0.5 * math.cos(TAU * p)), 0.0, 0.0]),
        "head": bone_rot(LI, NI, lambda p: [-1.5 * math.sin(TAU * p), 4.0 * math.sin(TAU * p), 0.0]),
        "upper_arm_l": bone_rot(LI, NI, lambda p: [-3.0 - 2.0 * math.sin(TAU * p), 4.0, -2.0 - 1.2 * math.sin(TAU * p)]),
        "upper_arm_r": bone_rot(LI, NI, lambda p: [-2.5 - 1.8 * math.sin(TAU * p), -2.0, 2.0 + 1.2 * math.sin(TAU * p)]),
        "tabard_f": bone_rot(LI, NI, lambda p: [-1.0 + 2.5 * math.sin(TAU * p - 0.4), 0.0, 0.0]),
        "cape_0": bone_rot(LI, NI, lambda p: [3.5 + 3.0 * math.sin(TAU * p - 0.5), 0.0, 0.0]),
        "cape_1": bone_rot(LI, NI, lambda p: [4.5 + 4.5 * math.sin(TAU * p - 1.0), 0.0, 0.0]),
        "plume_base": bone_rot(LI, NI, lambda p: [2.5 + 3.5 * math.sin(TAU * p - 0.3), 0.0, 2.0 * math.sin(TAU * p)]),
        "plume_tip": bone_rot(LI, NI, lambda p: [4.0 + 5.5 * math.sin(TAU * p - 0.9), 0.0, -3.0 * math.sin(TAU * p - 0.4)]),
    }
    return {
        "walk": {"loop": True, "animation_length": L, "bones": walk_bones},
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
    }


# ---------------------------------------------------------------------------
# 2. UMBRAL STALKER — Fluid Predatory Digitigrade Walk + Breathing Idle
# ---------------------------------------------------------------------------
def build_umbral_stalker_clips() -> Dict[str, dict]:
    L, N = 0.85, 24
    walk_bones = {
        "pelvis": bone_pos_rot(
            L, N,
            lambda p: [0.55 * math.sin(TAU * p), -0.45 + 0.85 * math.cos(2 * TAU * p), 0.0],
            lambda p: [6.0 + 2.0 * math.cos(2 * TAU * p), 10.0 * math.sin(TAU * p), -4.0 * math.sin(TAU * p)],
        ),
        "spine": bone_rot(L, N, lambda p: [13.0 + 2.5 * math.cos(2 * TAU * p), -8.0 * math.sin(TAU * p), 2.5 * math.sin(TAU * p)]),
        "chest": bone_rot(L, N, lambda p: [7.0 + 2.0 * math.sin(2 * TAU * p), -9.0 * math.sin(TAU * p), 2.0 * math.sin(TAU * p)]),
        "head": bone_rot(L, N, lambda p: [-17.0 - 2.5 * math.cos(2 * TAU * p), 9.0 * math.sin(TAU * p), 0.0]),
        "jaw_mask": bone_rot(L, N, lambda p: [4.0 + 3.5 * math.sin(2 * TAU * p), 0.0, 0.0]),
        # Digitigrade left leg (thigh -> knee/shin -> hock/foot)
        "thigh_l": bone_rot(L, N, lambda p: [-34.0 * math.sin(TAU * p) - 4.0, 0.0, 2.0 * math.sin(TAU * p)]),
        "shin_l": bone_rot(L, N, lambda p: [18.0 * math.sin(TAU * p - 1.1) + 14.0 * max(0.0, math.cos(TAU * p)), 0.0, 0.0]),
        "foot_l": bone_rot(L, N, lambda p: [18.0 * math.sin(TAU * p + 0.5) - 2.0, 0.0, 0.0]),
        # Digitigrade right leg (opposite phase)
        "thigh_r": bone_rot(L, N, lambda p: [34.0 * math.sin(TAU * p) - 4.0, 0.0, -2.0 * math.sin(TAU * p)]),
        "shin_r": bone_rot(L, N, lambda p: [-18.0 * math.sin(TAU * p - 1.1) + 14.0 * max(0.0, -math.cos(TAU * p)), 0.0, 0.0]),
        "foot_r": bone_rot(L, N, lambda p: [-18.0 * math.sin(TAU * p + 0.5) - 2.0, 0.0, 0.0]),
        # Predatory counter-swinging scythe arms
        "shoulder_l": bone_rot(L, N, lambda p: [6.0 * math.sin(TAU * p), 5.0 * math.sin(TAU * p), 4.0]),
        "upper_arm_l": bone_rot(L, N, lambda p: [-4.0 + 26.0 * math.sin(TAU * p), 6.0 * math.sin(TAU * p), 8.0]),
        "blade_arm_l": bone_rot(L, N, lambda p: [-16.0 + 12.0 * math.sin(TAU * p - 0.5), 4.0 * math.sin(TAU * p), -4.0]),
        "shoulder_r": bone_rot(L, N, lambda p: [-6.0 * math.sin(TAU * p), -5.0 * math.sin(TAU * p), -4.0]),
        "upper_arm_r": bone_rot(L, N, lambda p: [-4.0 - 26.0 * math.sin(TAU * p), -6.0 * math.sin(TAU * p), -8.0]),
        "blade_arm_r": bone_rot(L, N, lambda p: [-16.0 - 12.0 * math.sin(TAU * p - 0.5), -4.0 * math.sin(TAU * p), 4.0]),
        # Billowing tattered cloak tendrils
        "tendril_0": bone_rot(L, N, lambda p: [26.0 + 7.0 * math.sin(2 * TAU * p - 0.3), 0.0, -10.0 - 5.0 * math.sin(TAU * p)]),
        "tendril_1": bone_rot(L, N, lambda p: [24.0 + 7.0 * math.sin(2 * TAU * p - 0.8), 0.0, -3.0 + 4.0 * math.sin(TAU * p)]),
        "tendril_2": bone_rot(L, N, lambda p: [24.0 + 7.0 * math.sin(2 * TAU * p - 1.2), 0.0, 3.0 + 4.0 * math.sin(TAU * p)]),
        "tendril_3": bone_rot(L, N, lambda p: [26.0 + 7.0 * math.sin(2 * TAU * p - 0.5), 0.0, 10.0 - 5.0 * math.sin(TAU * p)]),
    }

    LI, NI = 2.4, 24
    idle_bones = {
        "pelvis": bone_pos_rot(
            LI, NI,
            lambda p: [0.0, -0.35 * (1.0 - math.cos(TAU * p)), 0.0],
            lambda p: [2.0 * math.sin(TAU * p), 2.5 * math.sin(TAU * p), 0.0],
        ),
        "spine": bone_rot(LI, NI, lambda p: [8.0 + 2.5 * math.sin(TAU * p), 0.0, 0.0]),
        "chest": bone_rot(LI, NI, lambda p: [5.5 + 2.5 * math.sin(TAU * p - 0.3), 0.0, 0.0]),
        "head": bone_rot(LI, NI, lambda p: [-8.0 - 2.5 * math.sin(TAU * p - 0.2), 5.0 * math.sin(TAU * p), 0.0]),
        "jaw_mask": bone_rot(LI, NI, lambda p: [3.5 * (0.5 - 0.5 * math.cos(TAU * p)), 0.0, 0.0]),
        "upper_arm_l": bone_rot(LI, NI, lambda p: [6.0 + 4.0 * math.sin(TAU * p), 0.0, 8.0 + 2.5 * math.sin(TAU * p)]),
        "upper_arm_r": bone_rot(LI, NI, lambda p: [6.0 + 4.0 * math.sin(TAU * p), 0.0, -8.0 - 2.5 * math.sin(TAU * p)]),
        "blade_arm_l": bone_rot(LI, NI, lambda p: [-12.0 - 4.0 * math.sin(TAU * p - 0.4), 3.0 * math.sin(TAU * p), -5.0]),
        "blade_arm_r": bone_rot(LI, NI, lambda p: [-12.0 - 4.0 * math.sin(TAU * p - 0.4), -3.0 * math.sin(TAU * p), 5.0]),
        "tendril_0": bone_rot(LI, NI, lambda p: [9.0 + 6.0 * math.sin(TAU * p), 0.0, -6.0 - 3.5 * math.sin(TAU * p)]),
        "tendril_1": bone_rot(LI, NI, lambda p: [7.0 + 5.0 * math.sin(TAU * p + 1.1), 0.0, -1.0 + 2.5 * math.sin(TAU * p)]),
        "tendril_2": bone_rot(LI, NI, lambda p: [7.0 + 5.0 * math.sin(TAU * p + 2.2), 0.0, 1.0 - 2.5 * math.sin(TAU * p)]),
        "tendril_3": bone_rot(LI, NI, lambda p: [9.0 + 6.0 * math.sin(TAU * p + 0.5), 0.0, 6.0 + 3.5 * math.sin(TAU * p)]),
    }
    return {
        "walk": {"loop": True, "animation_length": L, "bones": walk_bones},
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
    }


# ---------------------------------------------------------------------------
# 3. ASTRAL ACOLYTE — Ethereal Floating Move + Serene Idle
# ---------------------------------------------------------------------------
def build_astral_acolyte_clips() -> Dict[str, dict]:
    L, N = 1.4, 28
    move_bones = {
        "root": bone_pos_rot(
            L, N,
            lambda p: [0.35 * math.sin(TAU * p), 1.4 + 1.1 * math.sin(TAU * p), 0.0],
            lambda p: [11.0 + 2.5 * math.sin(TAU * p), 0.0, -2.5 * math.sin(TAU * p)],
        ),
        "robe_lower": bone_rot(L, N, lambda p: [15.0 + 4.5 * math.sin(TAU * p - 0.6), 0.0, 2.5 * math.sin(TAU * p - 0.4)]),
        "torso": bone_rot(L, N, lambda p: [2.0 + 1.5 * math.sin(TAU * p), 0.0, 0.0]),
        "chest": bone_rot(L, N, lambda p: [2.0 + 1.5 * math.sin(TAU * p - 0.3), 0.0, 0.0]),
        "head": bone_rot(L, N, lambda p: [-11.0 - 2.0 * math.sin(TAU * p - 0.2), 3.0 * math.sin(TAU * p), 0.0]),
        "hood_tip": bone_rot(L, N, lambda p: [16.0 + 6.0 * math.sin(TAU * p - 0.8), 0.0, 4.0 * math.sin(TAU * p - 0.5)]),
        "cloak_0": bone_rot(L, N, lambda p: [22.0 + 6.0 * math.sin(TAU * p - 0.5), 0.0, 3.0 * math.sin(TAU * p - 0.4)]),
        "cloak_1": bone_rot(L, N, lambda p: [24.0 + 8.5 * math.sin(TAU * p - 1.1), 0.0, 5.0 * math.sin(TAU * p - 0.9)]),
        "sleeve_l": bone_rot(L, N, lambda p: [12.0 + 5.0 * math.sin(TAU * p - 0.3), 0.0, -8.0 - 4.0 * math.sin(TAU * p)]),
        "sleeve_r": bone_rot(L, N, lambda p: [-10.0 + 4.0 * math.sin(TAU * p - 0.3), 0.0, 6.0 + 3.0 * math.sin(TAU * p)]),
        "staff": bone_pos_rot(
            L, N,
            lambda p: [0.0, 0.6 + 0.5 * math.sin(TAU * p - 0.4), 0.0],
            lambda p: [-12.0 - 3.0 * math.sin(TAU * p - 0.4), 0.0, 0.0],
        ),
        "prayer_ring": bone_rot(L, N, lambda p: [0.0, 0.0, 360.0 * p]),
    }

    LI, NI = 3.2, 32
    idle_bones = {
        "root": bone_pos_rot(
            LI, NI,
            lambda p: [0.0, 1.2 + 1.2 * math.sin(TAU * p), 0.0],
            lambda p: [1.5 * math.sin(TAU * p), 0.0, 1.2 * math.sin(TAU * p)],
        ),
        "robe_lower": bone_rot(LI, NI, lambda p: [2.5 + 2.5 * math.sin(TAU * p - 0.5), 0.0, 0.0]),
        "cloak_0": bone_rot(LI, NI, lambda p: [6.0 + 3.5 * math.sin(TAU * p - 0.4), 0.0, 0.0]),
        "cloak_1": bone_rot(LI, NI, lambda p: [8.0 + 4.5 * math.sin(TAU * p - 1.0), 0.0, 0.0]),
        "head": bone_rot(LI, NI, lambda p: [-1.5 * math.sin(TAU * p), 4.0 * math.sin(TAU * p), 0.0]),
        "hood_tip": bone_rot(LI, NI, lambda p: [3.0 + 3.0 * math.sin(TAU * p - 0.7), 0.0, 2.5 * math.sin(TAU * p)]),
        "sleeve_l": bone_rot(LI, NI, lambda p: [-2.5 * math.sin(TAU * p), 0.0, -4.0 - 2.5 * math.sin(TAU * p)]),
        "sleeve_r": bone_rot(LI, NI, lambda p: [-2.0 * math.sin(TAU * p), 0.0, 3.5 + 2.0 * math.sin(TAU * p)]),
        "staff": {"position": sample_track(LI, NI, lambda p: [0.0, 0.5 * (1.0 - math.cos(TAU * p)), 0.0])},
        "prayer_ring": bone_rot(LI, NI, lambda p: [0.0, 0.0, 360.0 * p]),
    }
    return {
        "move": {"loop": True, "animation_length": L, "bones": move_bones},
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
    }


# ---------------------------------------------------------------------------
# 4. ELEMENTAL WISP — Energetic Airy Flight + Figure-8 Floating Idle
# ---------------------------------------------------------------------------
def build_elemental_wisp_clips() -> Dict[str, dict]:
    L, N = 1.2, 24
    fly_bones = {
        "core": bone_pos_rot(
            L, N,
            lambda p: [0.5 * math.sin(TAU * p), 0.6 + 1.0 * math.sin(2 * TAU * p), 0.0],
            lambda p: [18.0 + 4.0 * math.sin(2 * TAU * p), 4.0 * math.sin(TAU * p), -5.0 * math.sin(TAU * p)],
        ),
        "wing_ul": bone_rot(L, N, lambda p: [6.0, -6.0 + 28.0 * math.sin(2 * TAU * p), 8.0 * math.sin(2 * TAU * p - 0.5)]),
        "wing_ur": bone_rot(L, N, lambda p: [6.0, 6.0 - 28.0 * math.sin(2 * TAU * p), -8.0 * math.sin(2 * TAU * p - 0.5)]),
        "wing_ll": bone_rot(L, N, lambda p: [4.0, -4.0 + 22.0 * math.sin(2 * TAU * p - 0.8), 6.0 * math.sin(2 * TAU * p - 1.2)]),
        "wing_lr": bone_rot(L, N, lambda p: [4.0, 4.0 - 22.0 * math.sin(2 * TAU * p - 0.8), -6.0 * math.sin(2 * TAU * p - 1.2)]),
        "calyx": bone_rot(L, N, lambda p: [8.0 + 3.0 * math.sin(2 * TAU * p - 0.4), 0.0, 0.0]),
        "tail_0": bone_rot(L, N, lambda p: [26.0 + 8.0 * math.sin(2 * TAU * p - 0.5), 0.0, 10.0 * math.sin(TAU * p - 0.3)]),
        "tail_1": bone_rot(L, N, lambda p: [20.0 + 10.0 * math.sin(2 * TAU * p - 1.1), 0.0, 14.0 * math.sin(TAU * p - 0.9)]),
        "tail_2": bone_rot(L, N, lambda p: [14.0 + 12.0 * math.sin(2 * TAU * p - 1.7), 0.0, 18.0 * math.sin(TAU * p - 1.5)]),
        "orbit_a": bone_rot(L, N, lambda p: [0.0, 360.0 * p, 0.0]),
        "motes": bone_pos_rot(
            L, N,
            lambda p: [0.0, 0.6 + 0.5 * math.sin(2 * TAU * p - 0.4), 0.8],
            lambda p: [0.0, -360.0 * p, 0.0],
        ),
    }

    LI, NI = 2.4, 24
    idle_bones = {
        "core": bone_pos_rot(
            LI, NI,
            lambda p: [0.4 * math.sin(TAU * p), 1.0 + 1.0 * math.sin(TAU * p), 0.0],
            lambda p: [3.0 * math.sin(TAU * p), 0.0, -2.5 * math.sin(TAU * p)],
        ),
        "wing_ul": bone_rot(LI, NI, lambda p: [0.0, -6.0 + 19.0 * math.sin(2 * TAU * p), 5.0 * math.sin(2 * TAU * p - 0.5)]),
        "wing_ur": bone_rot(LI, NI, lambda p: [0.0, 6.0 - 19.0 * math.sin(2 * TAU * p), -5.0 * math.sin(2 * TAU * p - 0.5)]),
        "wing_ll": bone_rot(LI, NI, lambda p: [0.0, -3.0 + 15.0 * math.sin(2 * TAU * p - 0.9), 4.0 * math.sin(2 * TAU * p - 1.3)]),
        "wing_lr": bone_rot(LI, NI, lambda p: [0.0, 3.0 - 15.0 * math.sin(2 * TAU * p - 0.9), -4.0 * math.sin(2 * TAU * p - 1.3)]),
        "tail_0": bone_rot(LI, NI, lambda p: [10.0 + 5.0 * math.sin(TAU * p - 0.3), 0.0, 8.0 * math.sin(TAU * p)]),
        "tail_1": bone_rot(LI, NI, lambda p: [4.0 + 7.0 * math.sin(TAU * p - 1.0), 0.0, -10.0 * math.sin(TAU * p - 0.6)]),
        "tail_2": bone_rot(LI, NI, lambda p: [5.0 + 9.0 * math.sin(TAU * p - 1.7), 0.0, 14.0 * math.sin(TAU * p - 1.2)]),
        "orbit_a": bone_rot(LI, NI, lambda p: [0.0, 360.0 * p, 0.0]),
        "motes": bone_pos_rot(
            LI, NI,
            lambda p: [0.0, 0.5 + 0.5 * math.sin(TAU * p - 0.4), 0.0],
            lambda p: [0.0, -360.0 * p, 0.0],
        ),
    }
    return {
        "fly": {"loop": True, "animation_length": L, "bones": fly_bones},
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
    }


# ---------------------------------------------------------------------------
# 5. DAWN SERAPH (SOLARIEL) — Majestic Phase-Cascaded 6-Wing Flight & Hover Idle
# ---------------------------------------------------------------------------
def build_dawn_seraph_clips() -> Dict[str, dict]:
    L, N = 1.6, 32
    fly_bones = {
        "pelvis": bone_pos_rot(
            L, N,
            lambda p: [0.0, 1.0 + 1.4 * math.sin(TAU * p), 0.0],
            lambda p: [11.0 + 2.5 * math.sin(TAU * p), 0.0, 0.0],
        ),
        "spine": bone_rot(L, N, lambda p: [3.0 + 1.5 * math.sin(TAU * p - 0.2), 0.0, 0.0]),
        "chest": bone_rot(L, N, lambda p: [2.0 + 1.5 * math.sin(TAU * p - 0.4), 0.0, 0.0]),
        "head": bone_rot(L, N, lambda p: [-13.0 - 2.0 * math.sin(TAU * p - 0.2), 0.0, 0.0]),
        # Phase-cascaded 6-wing seraphic flight beat (base leads, tip curls with phase lag!)
        "wing_l1_base": bone_rot(L, N, lambda p: [4.0, -14.0 + 24.0 * math.sin(TAU * p), 6.0 * math.sin(TAU * p - 0.4)]),
        "wing_l1_tip": bone_rot(L, N, lambda p: [0.0, -8.0 + 18.0 * math.sin(TAU * p - 0.7), 5.0 * math.sin(TAU * p - 0.9)]),
        "wing_r1_base": bone_rot(L, N, lambda p: [4.0, 14.0 - 24.0 * math.sin(TAU * p), -6.0 * math.sin(TAU * p - 0.4)]),
        "wing_r1_tip": bone_rot(L, N, lambda p: [0.0, 8.0 - 18.0 * math.sin(TAU * p - 0.7), -5.0 * math.sin(TAU * p - 0.9)]),

        "wing_l2_base": bone_rot(L, N, lambda p: [2.0, -10.0 + 20.0 * math.sin(TAU * p - 1.0), 5.0 * math.sin(TAU * p - 1.4)]),
        "wing_l2_tip": bone_rot(L, N, lambda p: [0.0, -6.0 + 15.0 * math.sin(TAU * p - 1.7), 4.0 * math.sin(TAU * p - 1.9)]),
        "wing_r2_base": bone_rot(L, N, lambda p: [2.0, 10.0 - 20.0 * math.sin(TAU * p - 1.0), -5.0 * math.sin(TAU * p - 1.4)]),
        "wing_r2_tip": bone_rot(L, N, lambda p: [0.0, 6.0 - 15.0 * math.sin(TAU * p - 1.7), -4.0 * math.sin(TAU * p - 1.9)]),

        "wing_l3_base": bone_rot(L, N, lambda p: [0.0, -8.0 + 16.0 * math.sin(TAU * p - 2.0), 4.0 * math.sin(TAU * p - 2.4)]),
        "wing_l3_tip": bone_rot(L, N, lambda p: [0.0, -5.0 + 12.0 * math.sin(TAU * p - 2.7), 3.0 * math.sin(TAU * p - 2.9)]),
        "wing_r3_base": bone_rot(L, N, lambda p: [0.0, 8.0 - 16.0 * math.sin(TAU * p - 2.0), -4.0 * math.sin(TAU * p - 2.4)]),
        "wing_r3_tip": bone_rot(L, N, lambda p: [0.0, 5.0 - 12.0 * math.sin(TAU * p - 2.7), -3.0 * math.sin(TAU * p - 2.9)]),

        # Trailing silk vestments
        "robe_front": bone_rot(L, N, lambda p: [18.0 + 6.0 * math.sin(TAU * p - 0.6), 0.0, 0.0]),
        "robe_back_l": bone_rot(L, N, lambda p: [22.0 + 7.5 * math.sin(TAU * p - 0.9), 0.0, -4.0]),
        "robe_back_r": bone_rot(L, N, lambda p: [22.0 + 7.5 * math.sin(TAU * p - 0.9), 0.0, 4.0]),

        # Poised aerial arm stance
        "upper_arm_l": bone_rot(L, N, lambda p: [-10.0 + 4.0 * math.sin(TAU * p), 10.0, -8.0]),
        "forearm_l": bone_rot(L, N, lambda p: [-14.0, 12.0, 0.0]),
        "upper_arm_r": bone_rot(L, N, lambda p: [8.0 + 4.0 * math.sin(TAU * p), -6.0, 10.0]),
        "forearm_r": bone_rot(L, N, lambda p: [-12.0, 0.0, 0.0]),
        "spear": bone_rot(L, N, lambda p: [18.0 + 3.0 * math.sin(TAU * p - 0.4), 0.0, 0.0]),

        # Counter-rotating celestial armillary rings
        "ring_0": bone_rot(L, N, lambda p: [0.0, 0.0, 360.0 * p]),
        "ring_1": bone_rot(L, N, lambda p: [0.0, 0.0, -360.0 * p]),
        "ring_2": bone_rot(L, N, lambda p: [12.0 * math.sin(TAU * p), 360.0 * p, 0.0]),
    }

    LI, NI = 4.0, 40
    idle_bones = {
        "pelvis": bone_pos_rot(
            LI, NI,
            lambda p: [0.0, 1.4 + 1.4 * math.sin(TAU * p), 0.0],
            lambda p: [1.5 * math.sin(TAU * p), 0.0, 0.0],
        ),
        "chest": bone_rot(LI, NI, lambda p: [1.8 * math.sin(TAU * p - 0.3), 0.0, 0.0]),
        "head": bone_rot(LI, NI, lambda p: [-1.5 * math.sin(TAU * p), 3.0 * math.sin(TAU * p), 0.0]),
        "wing_l1_base": bone_rot(LI, NI, lambda p: [0.0, -4.0 + 11.0 * math.sin(TAU * p), 3.0 * math.sin(TAU * p - 0.4)]),
        "wing_l1_tip": bone_rot(LI, NI, lambda p: [0.0, -2.0 + 9.0 * math.sin(TAU * p - 0.8), 2.5 * math.sin(TAU * p - 1.0)]),
        "wing_r1_base": bone_rot(LI, NI, lambda p: [0.0, 4.0 - 11.0 * math.sin(TAU * p), -3.0 * math.sin(TAU * p - 0.4)]),
        "wing_r1_tip": bone_rot(LI, NI, lambda p: [0.0, 2.0 - 9.0 * math.sin(TAU * p - 0.8), -2.5 * math.sin(TAU * p - 1.0)]),

        "wing_l2_base": bone_rot(LI, NI, lambda p: [0.0, -3.0 + 9.0 * math.sin(TAU * p - 1.0), 2.5 * math.sin(TAU * p - 1.4)]),
        "wing_l2_tip": bone_rot(LI, NI, lambda p: [0.0, -1.5 + 7.5 * math.sin(TAU * p - 1.8), 2.0 * math.sin(TAU * p - 2.0)]),
        "wing_r2_base": bone_rot(LI, NI, lambda p: [0.0, 3.0 - 9.0 * math.sin(TAU * p - 1.0), -2.5 * math.sin(TAU * p - 1.4)]),
        "wing_r2_tip": bone_rot(LI, NI, lambda p: [0.0, 1.5 - 7.5 * math.sin(TAU * p - 1.8), -2.0 * math.sin(TAU * p - 2.0)]),

        "wing_l3_base": bone_rot(LI, NI, lambda p: [0.0, -2.0 + 7.5 * math.sin(TAU * p - 2.0), 2.0 * math.sin(TAU * p - 2.4)]),
        "wing_l3_tip": bone_rot(LI, NI, lambda p: [0.0, -1.0 + 6.0 * math.sin(TAU * p - 2.8), 1.5 * math.sin(TAU * p - 3.0)]),
        "wing_r3_base": bone_rot(LI, NI, lambda p: [0.0, 2.0 - 7.5 * math.sin(TAU * p - 2.0), -2.0 * math.sin(TAU * p - 2.4)]),
        "wing_r3_tip": bone_rot(LI, NI, lambda p: [0.0, 1.0 - 6.0 * math.sin(TAU * p - 2.8), -1.5 * math.sin(TAU * p - 3.0)]),

        "robe_front": bone_rot(LI, NI, lambda p: [3.0 + 3.5 * math.sin(TAU * p - 0.6), 0.0, 0.0]),
        "robe_back_l": bone_rot(LI, NI, lambda p: [4.0 + 4.5 * math.sin(TAU * p - 0.9), 0.0, -1.5]),
        "robe_back_r": bone_rot(LI, NI, lambda p: [4.0 + 4.5 * math.sin(TAU * p - 0.9), 0.0, 1.5]),
        "upper_arm_l": bone_rot(LI, NI, lambda p: [-2.5 * math.sin(TAU * p), 0.0, -2.5 * math.sin(TAU * p)]),
        "upper_arm_r": bone_rot(LI, NI, lambda p: [-2.0 * math.sin(TAU * p), 0.0, 2.5 * math.sin(TAU * p)]),
        "ring_0": bone_rot(LI, NI, lambda p: [0.0, 0.0, 360.0 * p]),
        "ring_1": bone_rot(LI, NI, lambda p: [0.0, 0.0, -360.0 * p]),
        "ring_2": bone_rot(LI, NI, lambda p: [8.0 * math.sin(TAU * p), 360.0 * p, 0.0]),
    }
    return {
        "fly": {"loop": True, "animation_length": L, "bones": fly_bones},
        "idle": {"loop": True, "animation_length": LI, "bones": idle_bones},
    }


# ---------------------------------------------------------------------------
# 6. SOLAR PYLON — Smooth Orbiting Gimbal Rings & Breathing Lotus Petals
# ---------------------------------------------------------------------------
def build_solar_pylon_clips() -> Dict[str, dict]:
    L, N = 4.0, 40
    idle_bones = {
        "root": {"position": sample_track(L, N, lambda p: [0.0, 0.9 * math.sin(TAU * p), 0.0])},
        "core": bone_pos_rot(
            L, N,
            lambda p: [0.0, 0.45 * math.sin(TAU * p - 0.5), 0.0],
            lambda p: [0.0, 360.0 * p, 0.0],
        ),
        "cap_top": {"position": sample_track(L, N, lambda p: [0.0, 0.55 * math.sin(TAU * p - 0.8), 0.0])},
        "ring0": bone_rot(L, N, lambda p: [18.0 * math.sin(TAU * p), 360.0 * p, 12.0 * math.cos(TAU * p)]),
        "ring1": bone_rot(L, N, lambda p: [-18.0 * math.cos(TAU * p), -360.0 * p, 14.0 * math.sin(TAU * p)]),
        "petal_0": bone_rot(L, N, lambda p: [4.5 * math.sin(TAU * p), 0.0, 0.0]),
        "petal_1": bone_rot(L, N, lambda p: [0.0, 0.0, 4.5 * math.sin(TAU * p - 0.8)]),
        "petal_2": bone_rot(L, N, lambda p: [-4.5 * math.sin(TAU * p - 1.6), 0.0, 0.0]),
        "petal_3": bone_rot(L, N, lambda p: [0.0, 0.0, -4.5 * math.sin(TAU * p - 2.4)]),
    }
    return {"idle": {"loop": True, "animation_length": L, "bones": idle_bones}}


def main():
    update_entity_anims("solar_sentinel", build_solar_sentinel_clips())
    update_entity_anims("umbral_stalker", build_umbral_stalker_clips())
    update_entity_anims("astral_acolyte", build_astral_acolyte_clips())
    update_entity_anims("elemental_wisp", build_elemental_wisp_clips())
    update_entity_anims("dawn_seraph", build_dawn_seraph_clips())
    update_entity_anims("solar_pylon", build_solar_pylon_clips())
    print("ALL v4 locomotion & idle animations upgraded and validated!")


if __name__ == "__main__":
    main()
