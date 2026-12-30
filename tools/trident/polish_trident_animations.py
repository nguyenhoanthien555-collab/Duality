#!/usr/bin/env python3
"""Polish Primordial Trident animations while strictly preserving all TridentAssetIntegrityTest contracts.

Preserves:
- All 11 locked action names & exact animation_length = (frames - 1) / 30.0
- Loop policy: only IDLE and SPIN loop
- All 11 bones keyed with both rotation and position
- Adjacent rotation deltas strictly < 90 degrees
- SPIN ROOT tumbles end-over-end about transverse X (Y=0, Z=0)
"""

from __future__ import annotations

import json
import math
from pathlib import Path

ANIM_PATH = (
    Path(__file__).resolve().parents[2]
    / "src" / "main" / "resources" / "assets" / "duality" / "animations" / "entity"
    / "primordial_trident.animation.json"
)


def fmt_t(t: float) -> str:
    return f"{t:.5f}"


def r3(x: float, y: float, z: float) -> list[float]:
    return [round(x, 4), round(y, 4), round(z, 4)]


def polish() -> None:
    data = json.loads(ANIM_PATH.read_text(encoding="utf-8"))
    anims = data["animations"]

    # 1. IDLE (60 frames, loop=true): smoother harmonic float, core pulse breathing, gentle prong hum
    idle_bones = anims["IDLE"]["bones"]
    idle_len = 59.0 / 30.0
    n = 12
    for bone_name, b in idle_bones.items():
        rot = {}
        pos = {}
        for i in range(n + 1):
            t = idle_len * (i / n)
            ph = (i / n) * math.tau
            if bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, math.sin(ph) * 8.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, math.sin(ph) * 0.14, 0.0)
            elif bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, -2.2 - math.sin(ph) * 2.0)
                pos[fmt_t(t)] = r3(-math.sin(ph) * 0.05, 0.0, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, 2.2 + math.sin(ph) * 2.0)
                pos[fmt_t(t)] = r3(math.sin(ph) * 0.05, 0.0, 0.0)
            elif bone_name == "HEAD":
                rot[fmt_t(t)] = r3(math.sin(ph * 2.0) * 1.2, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, math.sin(ph) * 0.08, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(math.sin(ph) * 1.2, math.cos(ph) * 1.5, 0.0)
                pos[fmt_t(t)] = r3(0.0, math.sin(ph) * 0.22, 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 2. COMMAND (14 frames, loop=false): dramatic prong flare + empowered charge stance
    cmd_len = 13.0 / 30.0
    cmd_steps = [0.0, 0.25, 0.55, 0.85, 1.0]
    for bone_name, b in anims["COMMAND"]["bones"].items():
        rot, pos = {}, {}
        for u in cmd_steps:
            t = cmd_len * u
            e = math.sin(u * math.pi * 0.5)
            trem = math.sin(u * math.pi * 4.0) * 0.6 * u
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, -4.0 * e, -14.5 * e + trem)
                pos[fmt_t(t)] = r3(-0.35 * e, 0.16 * e, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 4.0 * e, 14.5 * e - trem)
                pos[fmt_t(t)] = r3(0.35 * e, 0.16 * e, 0.0)
            elif bone_name in ("PRONG_L_TIP", "PRONG_R_TIP"):
                s = -1.0 if bone_name.startswith("PRONG_L") else 1.0
                rot[fmt_t(t)] = r3(0.0, 0.0, s * 6.5 * e)
                pos[fmt_t(t)] = r3(0.0, 0.12 * e, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, 24.0 * e, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.28 * e, 0.0)
            elif bone_name == "HEAD":
                rot[fmt_t(t)] = r3(-2.5 * e, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.22 * e, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(-4.0 * e, 0.0, trem)
                pos[fmt_t(t)] = r3(0.0, -0.35 * e, 0.40 * e)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 3. DETACH (12 frames, loop=false): aerodynamic prong snap-shut on throw launch
    det_len = 11.0 / 30.0
    det_steps = [0.0, 0.30, 0.65, 1.0]
    for bone_name, b in anims["DETACH"]["bones"].items():
        rot, pos = {}, {}
        for u in det_steps:
            t = det_len * u
            flare = math.sin(u * math.pi)
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, -14.0 * (1.0 - u) + 3.0 * flare)
                pos[fmt_t(t)] = r3(-0.30 * (1.0 - u), 0.18 * flare, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, 14.0 * (1.0 - u) - 3.0 * flare)
                pos[fmt_t(t)] = r3(0.30 * (1.0 - u), 0.18 * flare, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, 32.0 * u, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.35 * flare, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(4.0 * flare, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.65 * flare, -0.55 * flare)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 4. IMPACT (6 frames, loop=false): punchy recoil vibration + prong kick
    imp_len = 5.0 / 30.0
    imp_steps = [0.0, 0.25, 0.55, 0.80, 1.0]
    for bone_name, b in anims["IMPACT"]["bones"].items():
        rot, pos = {}, {}
        for u in imp_steps:
            t = imp_len * u
            damp = math.exp(-u * 2.6) * math.sin(u * math.pi * 2.2)
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, -10.5 * damp)
                pos[fmt_t(t)] = r3(-0.18 * abs(damp), 0.0, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, 10.5 * damp)
                pos[fmt_t(t)] = r3(0.18 * abs(damp), 0.0, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(5.5 * damp, 0.0, 2.2 * damp)
                pos[fmt_t(t)] = r3(0.0, -0.45 * math.sin(u * math.pi), 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, 28.0 * math.sin(u * math.pi), 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.25 * math.sin(u * math.pi), 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 5. RETURN (18 frames, loop=false): sleek magnetic pull-in
    ret_len = 17.0 / 30.0
    ret_steps = [0.0, 0.30, 0.65, 1.0]
    for bone_name, b in anims["RETURN"]["bones"].items():
        rot, pos = {}, {}
        for u in ret_steps:
            t = ret_len * u
            sw = math.sin(u * math.pi)
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, 6.0 * sw)
                pos[fmt_t(t)] = r3(0.12 * sw, -0.08 * sw, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, -6.0 * sw)
                pos[fmt_t(t)] = r3(-0.12 * sw, -0.08 * sw, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, -45.0 * u, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.12 * sw, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(-3.0 * sw, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.18 * sw, 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    ANIM_PATH.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print(f"polished animations written to {ANIM_PATH}")


if __name__ == "__main__":
    polish()
