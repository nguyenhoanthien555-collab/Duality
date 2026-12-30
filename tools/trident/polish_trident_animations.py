#!/usr/bin/env python3
"""Overhaul Primordial Trident GeckoLib animations so every state is unmistakably alive.

Verified right-handed sign convention (matches both GeckoLib X-mirror and 3D preview):
- PRONG_L (at -X): POSITIVE +Z rotation flares OUTWARD, NEGATIVE -Z pinches INWARD.
- PRONG_R (at +X): NEGATIVE -Z rotation flares OUTWARD, POSITIVE +Z pinches INWARD.
- PRONG_L_TIP / PRONG_R_TIP keep zero positional gap so blades never detach at the joint.
- CORE is parent of HEAD/PRONG_* so CORE lifts/breathes gently instead of helicopter-spinning.

Strictly preserves TridentAssetIntegrityTest contracts.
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

    # 1. IDLE (60 frames, loop=true): regal breathing outward flare & harmonic levitation
    idle_bones = anims["IDLE"]["bones"]
    idle_len = 59.0 / 30.0
    n = 12
    for bone_name, b in idle_bones.items():
        rot, pos = {}, {}
        for i in range(n + 1):
            t = idle_len * (i / n)
            ph = (i / n) * math.tau
            s = math.sin(ph)
            c = math.cos(ph)
            s2 = math.sin(ph * 2.0)
            flare = 4.0 + s * 4.5  # gently breathes from -0.5° to +8.5° outward
            if bone_name == "ROOT":
                rot[fmt_t(t)] = r3(s * 1.8, c * 3.0, s * 1.2)
                pos[fmt_t(t)] = r3(0.0, s * 0.45, 0.0)
            elif bone_name == "POMMEL":
                rot[fmt_t(t)] = r3(0.0, s * 12.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, -s * 0.06, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(s * 1.8, s * 3.5, 0.0)
                pos[fmt_t(t)] = r3(0.0, s * 0.30, 0.0)
            elif bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, -s * 2.5, flare)
                pos[fmt_t(t)] = r3(0.0, s * 0.06, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, s * 2.5, -flare)
                pos[fmt_t(t)] = r3(0.0, s * 0.06, 0.0)
            elif bone_name == "PRONG_L_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, 2.0 + s2 * 2.5)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_R_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, -(2.0 + s2 * 2.5))
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_C_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.14 + s * 0.14, 0.0)
            elif bone_name == "HEAD":
                rot[fmt_t(t)] = r3(s2 * 1.2, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, s * 0.06, 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 2. COMMAND (14 frames, loop=false): dramatic empowered charge-up — prongs flare WIDE OUTWARD!
    cmd_len = 13.0 / 30.0
    cmd_steps = [0.0, 0.20, 0.45, 0.72, 0.88, 1.0]
    for bone_name, b in anims["COMMAND"]["bones"].items():
        rot, pos = {}, {}
        for u in cmd_steps:
            t = cmd_len * u
            e = math.sin(u * math.pi * 0.5)
            trem = math.sin(u * math.pi * 6.0) * 1.2 * u
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, -3.5 * e, 15.0 * e + trem)
                pos[fmt_t(t)] = r3(-0.14 * e, 0.08 * e, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 3.5 * e, -15.0 * e - trem)
                pos[fmt_t(t)] = r3(0.14 * e, 0.08 * e, 0.0)
            elif bone_name == "PRONG_L_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, 5.0 * e + trem * 0.5)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_R_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, -5.0 * e - trem * 0.5)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_C_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.28 * e, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(-2.0 * e, 0.0, trem * 0.3)
                pos[fmt_t(t)] = r3(0.0, 0.25 * e, 0.0)
            elif bone_name == "HEAD":
                rot[fmt_t(t)] = r3(-1.5 * e, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.10 * e, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(-4.0 * e, 0.0, trem * 0.4)
                pos[fmt_t(t)] = r3(0.0, -0.35 * e, -0.10 * e)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 3. ATTACK_SLASH (20 frames, loop=false): wind-up flare OUTWARD -> whip strike SNAP INWARD -> settle
    atk_len = 19.0 / 30.0
    atk_kf = [0.0, 0.18, 0.42, 0.70, 1.0]
    for bone_name, b in anims["ATTACK_SLASH"]["bones"].items():
        rot, pos = {}, {}
        for u in atk_kf:
            t = atk_len * u
            # +1 windup flare outward (0.18), -1 strike snap inward (0.42), 0 rest
            if u <= 0.18:
                k = u / 0.18
            elif u <= 0.42:
                k = 1.0 - 2.0 * ((u - 0.18) / 0.24)
            elif u <= 0.70:
                k = -1.0 + 0.7 * ((u - 0.42) / 0.28)
            else:
                k = -0.3 * (1.0 - (u - 0.70) / 0.30)
            if bone_name == "ROOT":
                rot[fmt_t(t)] = r3(-14.0 * k, 5.0 * k, -3.5 * k)
                pos[fmt_t(t)] = r3(0.0, -1.0 * k, 0.40 * k)
            elif bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, 16.0 * k)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, -16.0 * k)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_C_TIP":
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.42 * max(0.0, -k), 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(-3.5 * k, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.28 * max(0.0, -k), 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 4. DETACH (12 frames, loop=false): explosive flare OUTWARD then aerodynamic lock-shut INWARD
    det_len = 11.0 / 30.0
    det_steps = [0.0, 0.22, 0.55, 0.80, 1.0]
    for bone_name, b in anims["DETACH"]["bones"].items():
        rot, pos = {}, {}
        for u in det_steps:
            t = det_len * u
            # Start & end cleanly at 0 so spawn/transition never snaps.
            flare = math.sin(u * math.pi) * math.exp(-((u - 0.25) / 0.28) ** 2)
            shut = math.sin(u * math.pi) * min(1.0, max(0.0, (u - 0.30) / 0.70))
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, 18.0 * flare - 6.0 * shut)
                pos[fmt_t(t)] = r3(0.0, 0.08 * flare, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, -18.0 * flare + 6.0 * shut)
                pos[fmt_t(t)] = r3(0.0, 0.08 * flare, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.35 * flare, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(4.0 * flare, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.65 * flare, -0.45 * flare)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 5. IMPACT (6 frames, loop=false): heavy recoil kick — prongs whip OPEN OUTWARD & ring back
    imp_len = 5.0 / 30.0
    imp_steps = [0.0, 0.20, 0.45, 0.72, 1.0]
    for bone_name, b in anims["IMPACT"]["bones"].items():
        rot, pos = {}, {}
        for u in imp_steps:
            t = imp_len * u
            damp = (1.0 - u) * math.exp(-u * 1.8) * math.sin(u * math.pi * 2.0)
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, 20.0 * damp)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, -20.0 * damp)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(5.5 * damp, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, -0.55 * math.sin(u * math.pi), 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(7.5 * damp, 0.0, 3.0 * damp)
                pos[fmt_t(t)] = r3(0.0, -0.65 * math.sin(u * math.pi), 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    # 6. RETURN (18 frames, loop=false): sleek magnetic sweep back to hand (prongs tuck INWARD)
    ret_len = 17.0 / 30.0
    ret_steps = [0.0, 0.25, 0.55, 0.80, 1.0]
    for bone_name, b in anims["RETURN"]["bones"].items():
        rot, pos = {}, {}
        for u in ret_steps:
            t = ret_len * u
            sw = math.sin(u * math.pi)
            if bone_name == "PRONG_L":
                rot[fmt_t(t)] = r3(0.0, 0.0, -10.0 * sw)
                pos[fmt_t(t)] = r3(0.0, -0.10 * sw, 0.0)
            elif bone_name == "PRONG_R":
                rot[fmt_t(t)] = r3(0.0, 0.0, 10.0 * sw)
                pos[fmt_t(t)] = r3(0.0, -0.10 * sw, 0.0)
            elif bone_name == "CORE":
                rot[fmt_t(t)] = r3(-3.5 * sw, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.25 * sw, 0.0)
            elif bone_name == "ROOT":
                rot[fmt_t(t)] = r3(-4.5 * sw, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.38 * sw, 0.0)
            else:
                rot[fmt_t(t)] = r3(0.0, 0.0, 0.0)
                pos[fmt_t(t)] = r3(0.0, 0.0, 0.0)
        b["rotation"] = rot
        b["position"] = pos

    ANIM_PATH.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print(f"fixed-sign animations written to {ANIM_PATH}")


if __name__ == "__main__":
    polish()
