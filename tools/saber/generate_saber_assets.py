#!/usr/bin/env python3
"""Procedural sculpted poly_mesh & texture generator for Zero Sabers (Z Saber & ZX Saber).

Generates:
  - src/main/resources/assets/duality_saber/geo/entity/secret_saber.geo.json
  - src/main/resources/assets/duality_saber/animations/entity/secret_saber.animation.json
  - src/main/resources/assets/duality_saber/textures/entity/z_saber_hilt.png
  - src/main/resources/assets/duality_saber/textures/entity/zx_saber_hilt.png
  - src/main/resources/assets/duality_saber/textures/entity/z_saber_blade.png
  - src/main/resources/assets/duality_saber/textures/entity/z_saber_aura.png
  - src/main/resources/assets/duality_saber/textures/entity/zx_saber_blade.png
  - src/main/resources/assets/duality_saber/textures/entity/zx_saber_aura.png
  - tools/saber/preview/*.png (multi-angle z-buffer renders using the exported JSON + textures)

Contract notes (GeckoLib 4.8.4 + SaberMeshQuads):
  - Namespace: duality_saber, format_version 1.12.0
  - Zero Bedrock cubes, zero explicit JSON null members (no "parent": null)
  - Zero rest rotations on bones; 3 static top-level bones: HILT, BLADE_CORE, BLADE_AURA
  - Flat positions/normals/uvs arrays; polys are triangles [posIdx, normIdx, uvIdx]
  - Because SaberMeshQuads mirrors X (internal x = -bedrock_x / 16), triangle winding is
    reversed once at export so mirrored flat geometric normals point outward.
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import List, Tuple

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS_SABER = ROOT / "src" / "main" / "resources" / "assets" / "duality_saber"
GEO_OUT = ASSETS_SABER / "geo" / "entity" / "secret_saber.geo.json"
ANIM_OUT = ASSETS_SABER / "animations" / "entity" / "secret_saber.animation.json"
TEX_DIR = ASSETS_SABER / "textures" / "entity"
ITEM_MODEL_OUT = ROOT / "src" / "main" / "resources" / "assets" / "duality" / "models" / "item" / "secret_saber.json"
PREVIEW_DIR = ROOT / "tools" / "saber" / "preview"

TEX_SIZE = 256


# ---------------------------------------------------------------------------
# Mesh builder (Bedrock units, CCW outward in Bedrock RH space)
# ---------------------------------------------------------------------------

class PolyMeshBuilder:
    def __init__(self) -> None:
        self.positions: List[Tuple[float, float, float]] = []
        self.normals: List[Tuple[float, float, float]] = []
        self.uvs: List[Tuple[float, float]] = []
        self.tris: List[Tuple[Tuple[int, int, int], Tuple[int, int, int], Tuple[int, int, int]]] = []

    def add_pos(self, p: Tuple[float, float, float]) -> int:
        self.positions.append((float(p[0]), float(p[1]), float(p[2])))
        return len(self.positions) - 1

    def add_norm(self, n: np.ndarray) -> int:
        ln = float(np.linalg.norm(n))
        if ln < 1e-9:
            nn = (0.0, 1.0, 0.0)
        else:
            nn = (float(n[0] / ln), float(n[1] / ln), float(n[2] / ln))
        self.normals.append(nn)
        return len(self.normals) - 1

    def add_uv(self, u_px: float, v_px: float) -> int:
        self.uvs.append((float(u_px), float(v_px)))
        return len(self.uvs) - 1

    def add_tri(
        self,
        p0: Tuple[float, float, float],
        p1: Tuple[float, float, float],
        p2: Tuple[float, float, float],
        uv0: Tuple[float, float],
        uv1: Tuple[float, float],
        uv2: Tuple[float, float],
        ref_outward: np.ndarray | None = None,
    ) -> None:
        a = np.asarray(p0, dtype=np.float64)
        b = np.asarray(p1, dtype=np.float64)
        c = np.asarray(p2, dtype=np.float64)
        n = np.cross(b - a, c - a)
        if np.linalg.norm(n) < 1e-10:
            return
        if ref_outward is not None and float(np.dot(n, ref_outward)) < 0.0:
            p1, p2 = p2, p1
            uv1, uv2 = uv2, uv1
            n = -n
        ip0, ip1, ip2 = self.add_pos(p0), self.add_pos(p1), self.add_pos(p2)
        in0 = self.add_norm(n)
        iu0, iu1, iu2 = self.add_uv(*uv0), self.add_uv(*uv1), self.add_uv(*uv2)
        self.tris.append(((ip0, in0, iu0), (ip1, in0, iu1), (ip2, in0, iu2)))

    def add_quad(
        self,
        p0: Tuple[float, float, float],
        p1: Tuple[float, float, float],
        p2: Tuple[float, float, float],
        p3: Tuple[float, float, float],
        uv0: Tuple[float, float],
        uv1: Tuple[float, float],
        uv2: Tuple[float, float],
        uv3: Tuple[float, float],
        ref_outward: np.ndarray | None = None,
    ) -> None:
        self.add_tri(p0, p1, p2, uv0, uv1, uv2, ref_outward)
        self.add_tri(p0, p2, p3, uv0, uv2, uv3, ref_outward)

    def add_loft(
        self,
        rings: List[List[Tuple[float, float, float]]],
        u_rect: Tuple[float, float, float, float],
        cap_bottom: bool = True,
        cap_top: bool = True,
        u_coords: List[float] | None = None,
        v_coords: List[float] | None = None,
        cap_bottom_uv: Tuple[float, float, float, float] | None = None,
        cap_top_uv: Tuple[float, float, float, float] | None = None,
    ) -> None:
        """Loft a sequence of closed rings (each ring has M points ordered CCW viewed from +Y)."""
        u0, v0, u1, v1 = u_rect
        n_rings = len(rings)
        m = len(rings[0])
        if u_coords is None:
            u_coords = [j / m for j in range(m + 1)]
        if v_coords is None:
            v_coords = [i / max(1, n_rings - 1) for i in range(n_rings)]

        for i in range(n_rings - 1):
            r0, r1 = rings[i], rings[i + 1]
            c0 = np.mean(np.asarray(r0, dtype=np.float64), axis=0)
            c1 = np.mean(np.asarray(r1, dtype=np.float64), axis=0)
            center = 0.5 * (c0 + c1)
            va = v1 + (v0 - v1) * v_coords[i]
            vb = v1 + (v0 - v1) * v_coords[i + 1]
            for j in range(m):
                jn = (j + 1) % m
                p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
                ua = u0 + (u1 - u0) * u_coords[j]
                ub = u0 + (u1 - u0) * u_coords[j + 1]
                quad_center = 0.25 * (
                    np.asarray(p0) + np.asarray(p1) + np.asarray(p2) + np.asarray(p3)
                )
                outward = quad_center - center
                # Use radial-horizontal reference if ring is vertical, otherwise quad-to-center
                self.add_quad(p0, p1, p2, p3, (ua, va), (ub, va), (ub, vb), (ua, vb), outward)

        if cap_bottom:
            bu0, bv0, bu1, bv1 = cap_bottom_uv if cap_bottom_uv else u_rect
            rb = rings[0]
            cb = tuple(np.mean(np.asarray(rb, dtype=np.float64), axis=0))
            cu, cv = 0.5 * (bu0 + bu1), 0.5 * (bv0 + bv1)
            for j in range(m):
                jn = (j + 1) % m
                # outward is -Y (or away from rings[1])
                c_next = np.mean(np.asarray(rings[1], dtype=np.float64), axis=0)
                ref = np.asarray(cb) - c_next
                if np.linalg.norm(ref) < 1e-6:
                    ref = np.array([0.0, -1.0, 0.0])
                a0 = 2.0 * math.pi * j / m
                a1 = 2.0 * math.pi * jn / m
                self.add_tri(
                    cb, rb[jn], rb[j],
                    (cu, cv),
                    (cu + 0.45 * (bu1 - bu0) * math.cos(a1), cv + 0.45 * (bv1 - bv0) * math.sin(a1)),
                    (cu + 0.45 * (bu1 - bu0) * math.cos(a0), cv + 0.45 * (bv1 - bv0) * math.sin(a0)),
                    ref,
                )

        if cap_top:
            tu0, tv0, tu1, tv1 = cap_top_uv if cap_top_uv else u_rect
            rt = rings[-1]
            ct = tuple(np.mean(np.asarray(rt, dtype=np.float64), axis=0))
            cu, cv = 0.5 * (tu0 + tu1), 0.5 * (tv0 + tv1)
            for j in range(m):
                jn = (j + 1) % m
                c_prev = np.mean(np.asarray(rings[-2], dtype=np.float64), axis=0)
                ref = np.asarray(ct) - c_prev
                if np.linalg.norm(ref) < 1e-6:
                    ref = np.array([0.0, 1.0, 0.0])
                a0 = 2.0 * math.pi * j / m
                a1 = 2.0 * math.pi * jn / m
                self.add_tri(
                    ct, rt[j], rt[jn],
                    (cu, cv),
                    (cu + 0.45 * (tu1 - tu0) * math.cos(a0), cv + 0.45 * (tv1 - tv0) * math.sin(a0)),
                    (cu + 0.45 * (tu1 - tu0) * math.cos(a1), cv + 0.45 * (tv1 - tv0) * math.sin(a1)),
                    ref,
                )

    def add_faceted_box(
        self,
        corners_bot: List[Tuple[float, float, float]],
        corners_top: List[Tuple[float, float, float]],
        u_side: Tuple[float, float, float, float],
        u_cap: Tuple[float, float, float, float] | None = None,
    ) -> None:
        self.add_loft(
            [corners_bot, corners_top],
            u_side,
            cap_bottom=True,
            cap_top=True,
            cap_bottom_uv=u_cap or u_side,
            cap_top_uv=u_cap or u_side,
        )

    def export_dict(self) -> dict:
        """Export to GeckoLib poly_mesh dict, reversing triangle winding for X-mirror."""
        flat_pos = [round(c, 5) for p in self.positions for c in p]
        # Mirror normals X too so stored normals match mirrored internal space
        flat_norm = [round((-n[0] if k == 0 else n[k]), 5) for n in self.normals for k in range(3)]
        flat_uv = [round(c, 3) for uv in self.uvs for c in uv]
        # Reverse winding (v0, v2, v1) so after x -> -x mirror, geometric normal stays outward!
        polys = [
            [[t[0][0], t[0][1], t[0][2]], [t[2][0], t[2][1], t[2][2]], [t[1][0], t[1][1], t[1][2]]]
            for t in self.tris
        ]
        return {
            "normalized_uvs": False,
            "positions": flat_pos,
            "normals": flat_norm,
            "uvs": flat_uv,
            "polys": polys,
        }


def oval_oct_ring(rx: float, rz: float, y: float, cx: float = 0.0, cz: float = 0.0, chamfer: float = 0.42) -> List[Tuple[float, float, float]]:
    """8-sided beveled oval-octagon ring (looks like forged cyber-katana steel, never a round pipe)."""
    c = chamfer
    pts = [
        (-rx, -rz * c),
        (-rx * c, -rz),
        (rx * c, -rz),
        (rx, -rz * c),
        (rx, rz * c),
        (rx * c, rz),
        (-rx * c, rz),
        (-rx, rz * c),
    ]
    return [(cx + px, y, cz + pz) for px, pz in pts]


def hex_blade_ring(rx: float, rz: float, y: float, cx: float = 0.0, bevel_x: float = 0.52) -> List[Tuple[float, float, float]]:
    """6-sided sleek sword-collar hexagon elongated along X."""
    pts = [
        (-rx, 0.0),
        (-rx * bevel_x, -rz),
        (rx * bevel_x, -rz),
        (rx, 0.0),
        (rx * bevel_x, rz),
        (-rx * bevel_x, rz),
    ]
    return [(cx + px, y, pz) for px, pz in pts]


# ---------------------------------------------------------------------------
# Hilt Atlas UV regions (256x256):
#   [4,4 -> 124,108]   : Brushed dark titanium / carbon armor plates + edge wear
#   [132,4 -> 252,108] : Grip wrap with diagonal cyber-tsuka ribs & fine diamond knurling
#   [4,116 -> 124,188] : Handguard / tsuba bevel metal with recessed machined grooves
#   [132,116 -> 252,188]: Emitter shroud metal with silver chamfer strips & vent louvers
#   [4,196 -> 92,252]  : Silver/gunmetal chamfer trim strip
#   [100,196 -> 176,252]: Emitter energy crystal lens / vent core (emerald for Z, violet-white for ZX!)
#   [184,196 -> 252,252]: Dark recessed vent/pommel cavity
# ---------------------------------------------------------------------------

UV_HILT_PLATE = (6.0, 6.0, 122.0, 106.0)
UV_HILT_GRIP = (134.0, 6.0, 250.0, 106.0)
UV_HILT_GUARD = (6.0, 118.0, 122.0, 186.0)
UV_HILT_SHROUD = (134.0, 118.0, 250.0, 186.0)
UV_HILT_TRIM = (6.0, 198.0, 90.0, 250.0)
UV_HILT_LENS = (102.0, 198.0, 174.0, 250.0)
UV_HILT_VENT = (186.0, 198.0, 250.0, 250.0)


def build_hilt() -> PolyMeshBuilder:
    m = PolyMeshBuilder()

    # 1. Tapered pommel spike finial (y = 0.00 -> 1.18)
    pommel_rings = [
        oval_oct_ring(0.08, 0.06, 0.00, chamfer=0.45),
        oval_oct_ring(0.40, 0.30, 0.30, chamfer=0.45),
        oval_oct_ring(0.74, 0.56, 0.68, chamfer=0.44),
        oval_oct_ring(0.82, 0.60, 0.90, chamfer=0.42),
        oval_oct_ring(0.60, 0.46, 1.18, chamfer=0.44),
    ]
    m.add_loft(pommel_rings, UV_HILT_PLATE, cap_bottom=True, cap_top=False, cap_bottom_uv=UV_HILT_TRIM)

    # Subtle slim pommel energy ring accent (recessed jewel collar at y = 0.78 -> 0.88)
    jewel_ring = [
        oval_oct_ring(0.84, 0.61, 0.76, chamfer=0.42),
        oval_oct_ring(0.86, 0.62, 0.82, chamfer=0.42),
        oval_oct_ring(0.84, 0.61, 0.88, chamfer=0.42),
    ]
    m.add_loft(jewel_ring, UV_HILT_LENS, cap_bottom=False, cap_top=False)

    # Pommel silver bevel trim band (y = 1.06 -> 1.24)
    m.add_loft([
        oval_oct_ring(0.68, 0.52, 1.06, chamfer=0.44),
        oval_oct_ring(0.72, 0.54, 1.14, chamfer=0.44),
        oval_oct_ring(0.58, 0.45, 1.24, chamfer=0.44),
    ], UV_HILT_TRIM, cap_bottom=False, cap_top=False)

    # 2. Ergonomic ribbed oval-hex cyber-katana grip (y = 1.22 -> 5.05)
    # 5 crisp raised ridges with subtle waist swell in the palm
    grip_profile = []
    y_start, y_end = 1.22, 5.02
    n_ribs = 5
    steps = n_ribs * 3 + 1
    for i in range(steps):
        t = i / (steps - 1)
        y = y_start + (y_end - y_start) * t
        # Ergonomic swell slightly wider near upper palm & pommel
        swell = 1.0 + 0.08 * math.sin(t * math.pi) - 0.04 * (t - 0.5)
        phase = i % 3
        rib = 1.04 if phase == 1 else (0.93 if phase == 2 else 0.99)
        rx = 0.59 * swell * rib
        rz = 0.44 * swell * rib
        # Very subtle katana tsuka reverse curve hint (-0.08 toward spine at top)
        cx = 0.08 * (1.0 - t) * (1.0 - t)
        grip_profile.append(oval_oct_ring(rx, rz, y, cx=cx, chamfer=0.48))
    m.add_loft(grip_profile, UV_HILT_GRIP, cap_bottom=False, cap_top=False)

    # 3. Upper ferrule / collar (fuchi) transitioning grip -> guard (y = 4.96 -> 5.42)
    m.add_loft([
        oval_oct_ring(0.62, 0.47, 4.96, chamfer=0.46),
        oval_oct_ring(0.84, 0.60, 5.14, chamfer=0.44),
        oval_oct_ring(0.92, 0.64, 5.30, chamfer=0.44),
        oval_oct_ring(0.82, 0.58, 5.42, chamfer=0.44),
    ], UV_HILT_TRIM, cap_bottom=True, cap_top=False, cap_bottom_uv=UV_HILT_VENT)

    # 4. Sculpted asymmetrical Zero-style winged handguard (tsuba) (y = 5.36 -> 6.26)
    # Cutting edge is -X (longer aggressive forward wing sweeping up); spine is +X (compact swept wing).
    def guard_ring(y_bot: float, y_top_edge: float, y_top_spine: float, sx: float, sz: float) -> List[Tuple[float, float, float]]:
        return [
            (-2.38 * sx, y_top_edge, 0.0),
            (-1.52 * sx, y_bot, -0.44 * sz),
            (-0.62 * sx, y_bot, -0.74 * sz),
            (0.62 * sx, y_bot, -0.68 * sz),
            (1.52 * sx, y_top_spine, 0.0),
            (0.62 * sx, y_bot, 0.68 * sz),
            (-0.62 * sx, y_bot, 0.74 * sz),
            (-1.52 * sx, y_bot, 0.44 * sz),
        ]

    guard_rings = [
        guard_ring(5.36, 5.56, 5.46, 0.74, 0.78),
        guard_ring(5.52, 5.92, 5.74, 1.00, 1.00),
        guard_ring(5.86, 6.18, 5.94, 0.96, 0.94),
        guard_ring(6.04, 6.24, 6.06, 0.80, 0.78),
    ]
    m.add_loft(guard_rings, UV_HILT_GUARD, cap_bottom=True, cap_top=True, cap_bottom_uv=UV_HILT_VENT, cap_top_uv=UV_HILT_TRIM)

    # Solid inner collar gusset bridging the guard top smoothly into the shroud (zero notch gap!)
    m.add_loft([
        hex_blade_ring(1.22, 0.66, 5.92, cx=-0.10, bevel_x=0.56),
        hex_blade_ring(1.16, 0.62, 6.16, cx=-0.06, bevel_x=0.52),
    ], UV_HILT_TRIM, cap_bottom=False, cap_top=False)

    # Subtle glowing side energy slits embedded cleanly in the guard flanks (+Z / -Z)
    for sign_z in (-1.0, 1.0):
        z_in = sign_z * 0.68
        z_out = sign_z * 0.78
        p0 = (-1.12, 5.66, z_out)
        p1 = (-0.16, 5.64, z_out)
        p2 = (-0.16, 5.82, z_out)
        p3 = (-1.12, 5.87, z_out)
        ref = np.array([0.0, 0.0, sign_z])
        lu0, lv0, lu1, lv1 = UV_HILT_LENS
        m.add_quad(p0, p1, p2, p3, (lu0, lv1), (lu1, lv1), (lu1, lv0), (lu0, lv0), ref)
        m.add_quad((p0[0], p0[1], z_in), p0, p3, (p3[0], p3[1], z_in), (190, 240), (240, 240), (240, 205), (190, 205), np.array([-1.0, 0.0, 0.0]))
        m.add_quad(p1, (p1[0], p1[1], z_in), (p2[0], p2[1], z_in), p2, (190, 240), (240, 240), (240, 205), (190, 205), np.array([1.0, 0.0, 0.0]))

    # 5. Sculpted emitter shroud / habaki blade-socket with angled cheek fins (y = 6.00 -> 7.52)
    shroud_rings = [
        hex_blade_ring(1.06, 0.62, 6.00, cx=-0.05, bevel_x=0.52),
        hex_blade_ring(1.22, 0.59, 6.34, cx=-0.06, bevel_x=0.50),
        hex_blade_ring(1.28, 0.55, 6.74, cx=-0.04, bevel_x=0.46),
        hex_blade_ring(1.20, 0.49, 7.14, cx=-0.02, bevel_x=0.44),
        hex_blade_ring(1.10, 0.42, 7.50, cx=0.00, bevel_x=0.42),
    ]
    m.add_loft(shroud_rings, UV_HILT_SHROUD, cap_bottom=False, cap_top=True, cap_top_uv=UV_HILT_VENT)

    # Smoothly tapered twin emitter cheek prongs embracing the blade base (-X edge side & +X spine side)
    for side, x_base, x_mid, x_tip, y_tip in [(-1.0, -0.96, -1.18, -1.36, 8.20), (1.0, 0.80, 0.94, 1.06, 7.86)]:
        bot_r = [
            (x_base - 0.14 * side, 6.36, -0.38),
            (x_base + 0.30 * side, 6.36, -0.25),
            (x_base + 0.38 * side, 6.36, 0.00),
            (x_base + 0.30 * side, 6.36, 0.25),
            (x_base - 0.14 * side, 6.36, 0.38),
            (x_base - 0.22 * side, 6.36, 0.00),
        ]
        mid_r = [
            (x_mid - 0.10 * side, 7.20, -0.28),
            (x_mid + 0.20 * side, 7.22, -0.17),
            (x_mid + 0.26 * side, 7.22, 0.00),
            (x_mid + 0.20 * side, 7.22, 0.17),
            (x_mid - 0.10 * side, 7.20, 0.28),
            (x_mid - 0.16 * side, 7.20, 0.00),
        ]
        top_r = [
            (x_tip - 0.08 * side, y_tip - 0.24, -0.11),
            (x_tip + 0.02 * side, y_tip, -0.05),
            (x_tip + 0.06 * side, y_tip + 0.05, 0.00),
            (x_tip + 0.02 * side, y_tip, 0.05),
            (x_tip - 0.08 * side, y_tip - 0.24, 0.11),
            (x_tip - 0.13 * side, y_tip - 0.22, 0.00),
        ]
        m.add_loft([bot_r, mid_r, top_r], UV_HILT_PLATE, cap_bottom=True, cap_top=True, cap_top_uv=UV_HILT_TRIM)

    # Proud central crystal focusing collar lens on both Z faces (unobstructed!)
    lu0, lv0, lu1, lv1 = UV_HILT_LENS
    for sign_z in (-1.0, 1.0):
        z_bot = sign_z * 0.65
        z_top = sign_z * 0.56
        # Bevel frame around crystal lens
        m.add_quad(
            (-0.34, 6.40, sign_z * 0.60), (0.30, 6.40, sign_z * 0.60),
            (0.24, 7.36, sign_z * 0.51), (-0.28, 7.36, sign_z * 0.51),
            (UV_HILT_TRIM[0], UV_HILT_TRIM[3]), (UV_HILT_TRIM[2], UV_HILT_TRIM[3]),
            (UV_HILT_TRIM[2], UV_HILT_TRIM[1]), (UV_HILT_TRIM[0], UV_HILT_TRIM[1]),
            np.array([0.0, 0.0, sign_z]),
        )
        # Glowing crystal core raised clearly above the frame
        m.add_quad(
            (-0.22, 6.48, z_bot), (0.18, 6.48, z_bot),
            (0.14, 7.28, z_top), (-0.18, 7.28, z_top),
            (lu0, lv1), (lu1, lv1), (lu1, lv0), (lu0, lv0),
            np.array([0.0, 0.0, sign_z]),
        )

    # Twin side cooling fin ribs FLANKING left/right of the central crystal (never covering it!)
    for sign_z in (-1.0, 1.0):
        for yf in (6.52, 6.86):
            zb = sign_z * 0.54
            zt = sign_z * 0.66
            for x0, x1 in [(-0.84, -0.36), (0.32, 0.74)]:
                m.add_quad(
                    (x0, yf, zt), (x1, yf, zt), (x1 * 0.96, yf + 0.11, zt), (x0 * 0.96, yf + 0.11, zt),
                    (UV_HILT_TRIM[0], UV_HILT_TRIM[3]), (UV_HILT_TRIM[2], UV_HILT_TRIM[3]),
                    (UV_HILT_TRIM[2], UV_HILT_TRIM[1]), (UV_HILT_TRIM[0], UV_HILT_TRIM[1]),
                    np.array([0.0, 0.0, sign_z]),
                )
                m.add_quad(
                    (x0, yf, zb), (x1, yf, zb), (x1, yf, zt), (x0, yf, zt),
                    (UV_HILT_VENT[0], UV_HILT_VENT[3]), (UV_HILT_VENT[2], UV_HILT_VENT[3]),
                    (UV_HILT_VENT[2], UV_HILT_VENT[1]), (UV_HILT_VENT[0], UV_HILT_VENT[1]),
                    np.array([0.0, -1.0, 0.0]),
                )
                m.add_quad(
                    (x0 * 0.96, yf + 0.11, zt), (x1 * 0.96, yf + 0.11, zt), (x1 * 0.96, yf + 0.11, zb), (x0 * 0.96, yf + 0.11, zb),
                    (UV_HILT_TRIM[0], UV_HILT_TRIM[3]), (UV_HILT_TRIM[2], UV_HILT_TRIM[3]),
                    (UV_HILT_TRIM[2], UV_HILT_TRIM[1]), (UV_HILT_TRIM[0], UV_HILT_TRIM[1]),
                    np.array([0.0, 1.0, 0.0]),
                )

    return m


# ---------------------------------------------------------------------------
# Blade geometry (ONE seamless, continuously swept diamond-section energy katana)
# ---------------------------------------------------------------------------

def blade_centerline_and_dims(t: float, aura: bool = False) -> Tuple[float, float, float, float, float]:
    """Return (y, x_center, w_edge, w_spine, half_thick) for normalized station t in [0, 1].

    Orientation in Bedrock space:
      - Cutting edge sits at x = x_center - w_edge (internal +X, leads forward/down in hand & lower-right in GUI).
      - Spine curves gently backward toward +X as t -> 1 (graceful katana sweep!).
    """
    if aura:
        y = 7.22 + (30.10 - 7.22) * t
        x_center = 2.82 * (t ** 2.15)
        # Tight emergence inside emitter socket so zero aura shoulder pokes out edge-on!
        ramp = min(1.0, t / 0.10) ** 0.75
        wrap = 0.98 + (0.34 * math.sin(min(1.0, t * 1.06) * math.pi)) * ramp
        t_eff = max(0.0, min(1.0, t))
    else:
        y = 7.12 + (29.50 - 7.12) * t
        x_center = 2.68 * (t ** 2.12)
        wrap = 1.0
        t_eff = max(0.0, min(1.0, t))

    # Heroic katana width profile: bold emergence flare, long sleek taper, sharp curved kissaki needle tip
    flare = 1.0 + 0.16 * math.exp(-((t_eff - 0.09) / 0.11) ** 2)
    if t_eff < 0.70:
        taper = 1.0 - 0.36 * (t_eff / 0.70) ** 1.15
    else:
        u = (t_eff - 0.70) / 0.30
        taper = 0.64 * (1.0 - u ** 1.55)

    w_edge = 1.12 * flare * taper * wrap
    w_spine = 0.80 * flare * taper * wrap
    half_thick = 0.33 * (1.0 - 0.62 * t_eff) * (1.0 - max(0.0, (t_eff - 0.72) / 0.28) ** 1.4)
    if aura:
        # Smooth envelope converging cleanly to 0 at tip (no toothpick spike!)
        tip_env = 1.0 - max(0.0, (t_eff - 0.70) / 0.30) ** 1.35
        half_thick = half_thick * (1.05 + 0.42 * min(1.0, t_eff / 0.12)) + 0.045 * tip_env * (min(1.0, t_eff / 0.12))
    else:
        half_thick = max(0.0, half_thick)

    return y, x_center, max(0.0, w_edge), max(0.0, w_spine), max(0.0, half_thick)


def build_blade(aura: bool = False) -> PolyMeshBuilder:
    m = PolyMeshBuilder()
    n_seg = 32
    rings: List[List[Tuple[float, float, float]]] = []
    ts = [i / n_seg for i in range(n_seg)]  # last ring at tip handled separately as true point

    for t in ts:
        y, xc, we, ws, hz = blade_centerline_and_dims(t, aura=aura)
        # Sharp 4-point asymmetric katana diamond cross-section:
        #   0: Razor cutting edge (-X)
        #   1: Front bevel ridge (shinogi) slightly toward spine, +Z
        #   2: Back spine edge (+X)
        #   3: Rear bevel ridge (shinogi), -Z
        xr = xc + 0.18 * ws
        rings.append([
            (xc - we, y, 0.0),
            (xr, y, hz),
            (xc + ws, y, 0.0),
            (xr, y, -hz),
        ])

    y_tip, x_tip, _, _, _ = blade_centerline_and_dims(1.0, aura=aura)
    tip = (x_tip, y_tip, 0.0)

    # UV layout across entire 256x256 blade/aura texture:
    #   U = 0.02 (cutting edge) -> 0.50 (shinogi ridge / hottest core) -> 0.96 (spine)
    #   V = 0.98 (base near emitter) -> 0.02 (razor tip)
    # Note: we map each half-face cleanly across edge(0)->ridge(0.5)->spine(1.0) on BOTH sides!
    margin = 4.0
    span = TEX_SIZE - 2.0 * margin
    # 4 facets mapped bilaterally: 0->1 (edge to ridge), 1->2 (ridge to spine), 2->3 (spine to ridge), 3->0 (ridge to edge)
    facet_u = [
        (margin + span * 0.02, margin + span * 0.52),
        (margin + span * 0.52, margin + span * 0.98),
        (margin + span * 0.98, margin + span * 0.52),
        (margin + span * 0.52, margin + span * 0.02),
    ]

    for i in range(n_seg - 1):
        r0, r1 = rings[i], rings[i + 1]
        t0, t1 = ts[i], ts[i + 1]
        va = margin + span * (1.0 - t0)
        vb = margin + span * (1.0 - t1)
        c0 = np.mean(np.asarray(r0), axis=0)
        c1 = np.mean(np.asarray(r1), axis=0)
        center = 0.5 * (c0 + c1)
        for j in range(4):
            jn = (j + 1) % 4
            ua, ub = facet_u[j]
            p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
            q_mid = 0.25 * (np.asarray(p0) + np.asarray(p1) + np.asarray(p2) + np.asarray(p3))
            m.add_quad(p0, p1, p2, p3, (ua, va), (ub, va), (ub, vb), (ua, vb), q_mid - center)

    # Tip fan (last ring converges smoothly to ONE true sharp point!)
    rl = rings[-1]
    tl = ts[-1]
    va = margin + span * (1.0 - tl)
    vb = margin + span * 0.0
    cl = np.mean(np.asarray(rl), axis=0)
    for j in range(4):
        jn = (j + 1) % 4
        ua, ub = facet_u[j]
        um = 0.5 * (ua + ub)
        tri_mid = (np.asarray(rl[j]) + np.asarray(rl[jn]) + np.asarray(tip)) / 3.0
        m.add_tri(rl[j], rl[jn], tip, (ua, va), (ub, va), (um, vb), tri_mid - cl)

    # Cap base inside emitter so no hollow seam ever shows from below
    rb = rings[0]
    cb = tuple(np.mean(np.asarray(rb), axis=0))
    vb_cap = margin + span * 0.99
    for j in range(4):
        jn = (j + 1) % 4
        ua, ub = facet_u[j]
        m.add_tri(cb, rb[jn], rb[j], (margin + span * 0.52, vb_cap), (ub, vb_cap), (ua, vb_cap), np.array([0.0, -1.0, 0.0]))

    return m


# ---------------------------------------------------------------------------
# Procedural 256x256 Texture Generators (numpy + PIL)
# ---------------------------------------------------------------------------

def _hash_noise(h: int, w: int, seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    return rng.random((h, w), dtype=np.float32)


def generate_hilt_texture(is_zx: bool) -> Image.Image:
    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.float32)
    img[:, :, 3] = 255.0

    yy, xx = np.mgrid[0:TEX_SIZE, 0:TEX_SIZE].astype(np.float32)
    rng = np.random.default_rng(1337 if not is_zx else 7331)

    # Subtle directional brushed metal grain (horizontal & fine micro grain)
    streak_h = rng.normal(0.0, 1.0, (TEX_SIZE, 16)).astype(np.float32)
    streak_h = np.asarray(Image.fromarray(((streak_h - streak_h.min()) / (np.ptp(streak_h) + 1e-6) * 255).astype(np.uint8)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR), dtype=np.float32) / 255.0 - 0.5
    fine = rng.normal(0.0, 1.0, (TEX_SIZE, TEX_SIZE)).astype(np.float32) * 0.03

    def fill_rect(rect, rgb_arr):
        x0, y0, x1, y1 = int(rect[0]) - 2, int(rect[1]) - 2, int(rect[2]) + 2, int(rect[3]) + 2
        img[y0:y1, x0:x1, :3] = np.clip(rgb_arr[y0:y1, x0:x1], 0.0, 255.0)

    if not is_zx:
        # Z Saber: Brushed dark titanium + crisp silver chamfers + subtle emerald lens
        plate_base = np.array([46.0, 52.0, 62.0], dtype=np.float32)
        trim_base = np.array([156.0, 168.0, 184.0], dtype=np.float32)
        grip_a = np.array([26.0, 29.0, 36.0], dtype=np.float32)
        grip_b = np.array([50.0, 56.0, 68.0], dtype=np.float32)
        guard_base = np.array([40.0, 46.0, 56.0], dtype=np.float32)
        shroud_base = np.array([58.0, 65.0, 76.0], dtype=np.float32)
        lens_core = np.array([200.0, 255.0, 212.0], dtype=np.float32)
        lens_edge = np.array([24.0, 232.0, 74.0], dtype=np.float32)
        accent_line = np.array([175.0, 188.0, 204.0], dtype=np.float32)
    else:
        # ZX Saber: Matte obsidian-carbon + gunmetal chamfers + cold violet-white emitter lens
        # STRICTLY ZERO green pixels anywhere (keep g <= max(r, b) everywhere!)
        plate_base = np.array([22.0, 21.0, 29.0], dtype=np.float32)
        trim_base = np.array([98.0, 96.0, 118.0], dtype=np.float32)
        grip_a = np.array([13.0, 12.0, 18.0], dtype=np.float32)
        grip_b = np.array([34.0, 32.0, 44.0], dtype=np.float32)
        guard_base = np.array([20.0, 19.0, 27.0], dtype=np.float32)
        shroud_base = np.array([30.0, 28.0, 39.0], dtype=np.float32)
        lens_core = np.array([244.0, 228.0, 255.0], dtype=np.float32)
        lens_edge = np.array([162.0, 62.0, 248.0], dtype=np.float32)
        accent_line = np.array([128.0, 116.0, 152.0], dtype=np.float32)

    # Background filled with dark neutral titanium/obsidian (zero stray green)
    img[:, :, :3] = plate_base * 0.72

    # 1. Brushed plate region
    u_n = (xx - UV_HILT_PLATE[0]) / (UV_HILT_PLATE[2] - UV_HILT_PLATE[0])
    v_n = (yy - UV_HILT_PLATE[1]) / (UV_HILT_PLATE[3] - UV_HILT_PLATE[1])
    sheen = 1.0 + 0.25 * np.exp(-((u_n - 0.35) / 0.22) ** 2) + 0.22 * streak_h + fine
    plate = plate_base[None, None, :] * sheen[:, :, None]
    # Crisp chamfer border highlight
    border = (u_n < 0.08) | (u_n > 0.92) | (v_n < 0.08) | (v_n > 0.92)
    plate[border] = trim_base * 0.95
    # Subtle machined seam lines
    seam = (np.abs(v_n - 0.50) < 0.025)
    plate[seam] = plate_base * 0.45
    fill_rect(UV_HILT_PLATE, plate)

    # 2. Grip region (clean sculpted diagonal cyber-tsuka wrap — zero speckled noise!)
    u_g = (xx - UV_HILT_GRIP[0]) / (UV_HILT_GRIP[2] - UV_HILT_GRIP[0])
    v_g = (yy - UV_HILT_GRIP[1]) / (UV_HILT_GRIP[3] - UV_HILT_GRIP[1])
    diag1 = np.abs(np.sin((u_g * 4.0 + v_g * 6.0) * math.pi))
    diag2 = np.abs(np.sin((u_g * 4.0 - v_g * 6.0) * math.pi))
    rib = np.clip(0.5 + 0.5 * np.sin(v_g * 10.0 * math.pi), 0.0, 1.0)
    seam = np.minimum(diag1, diag2)
    cord_mask = np.clip((seam - 0.14) / 0.22, 0.0, 1.0)
    blend = np.clip(0.10 + 0.52 * rib * cord_mask + 0.18 * cord_mask, 0.0, 1.0)
    grip = grip_a[None, None, :] * (1.0 - blend[:, :, None]) + grip_b[None, None, :] * blend[:, :, None]
    grip *= (1.0 + 0.06 * streak_h[:, :, None])
    # Subtle continuous metallic seam highlight right along bevel edge of each raised cord
    edge_sheen = np.exp(-((seam - 0.22) / 0.06) ** 2) * (0.18 * rib)
    grip += (trim_base - grip) * edge_sheen[:, :, None]
    fill_rect(UV_HILT_GRIP, grip)

    # 3. Handguard region (machined grooves + beveled edges + subtle crisp panel line)
    u_t = (xx - UV_HILT_GUARD[0]) / (UV_HILT_GUARD[2] - UV_HILT_GUARD[0])
    v_t = (yy - UV_HILT_GUARD[1]) / (UV_HILT_GUARD[3] - UV_HILT_GUARD[1])
    guard = guard_base[None, None, :] * (1.0 + 0.28 * np.exp(-((v_t - 0.30) / 0.20) ** 2) + 0.16 * streak_h)[:, :, None]
    gb = (u_t < 0.07) | (u_t > 0.93) | (v_t < 0.10) | (v_t > 0.90)
    guard[gb] = accent_line
    groove = (np.abs(v_t - 0.56) < 0.05) & (u_t > 0.12) & (u_t < 0.88)
    guard[groove] = guard_base * 0.48
    fill_rect(UV_HILT_GUARD, guard)

    # 4. Emitter shroud region (layered armor + chamfer silver strips + horizontal cooling vents)
    u_s = (xx - UV_HILT_SHROUD[0]) / (UV_HILT_SHROUD[2] - UV_HILT_SHROUD[0])
    v_s = (yy - UV_HILT_SHROUD[1]) / (UV_HILT_SHROUD[3] - UV_HILT_SHROUD[1])
    shroud = shroud_base[None, None, :] * (1.0 + 0.24 * np.exp(-((u_s - 0.5) / 0.32) ** 2) + 0.18 * streak_h)[:, :, None]
    sb = (v_s < 0.12) | (v_s > 0.88) | (np.abs(u_s - 0.06) < 0.04) | (np.abs(u_s - 0.94) < 0.04)
    shroud[sb] = trim_base
    vent_band = ((np.abs(v_s - 0.38) < 0.05) | (np.abs(v_s - 0.58) < 0.05)) & (u_s > 0.18) & (u_s < 0.82)
    shroud[vent_band] = plate_base * 0.30
    fill_rect(UV_HILT_SHROUD, shroud)

    # 5. Silver/gunmetal trim strip
    u_tr = (xx - UV_HILT_TRIM[0]) / (UV_HILT_TRIM[2] - UV_HILT_TRIM[0])
    v_tr = (yy - UV_HILT_TRIM[1]) / (UV_HILT_TRIM[3] - UV_HILT_TRIM[1])
    trim = trim_base[None, None, :] * (0.85 + 0.28 * np.exp(-((v_tr - 0.35) / 0.25) ** 2) + 0.10 * streak_h)[:, :, None]
    trim[(v_tr < 0.10) | (v_tr > 0.90)] *= 0.65
    fill_rect(UV_HILT_TRIM, trim)

    # 6. Crystal emitter lens (glowing emerald on Z, cold violet-white on ZX)
    u_l = (xx - UV_HILT_LENS[0]) / (UV_HILT_LENS[2] - UV_HILT_LENS[0])
    v_l = (yy - UV_HILT_LENS[1]) / (UV_HILT_LENS[3] - UV_HILT_LENS[1])
    d_l = np.sqrt(((u_l - 0.5) / 0.48) ** 2 + ((v_l - 0.5) / 0.48) ** 2)
    f_l = np.clip(1.0 - d_l, 0.0, 1.0) ** 0.9
    lens = lens_edge[None, None, :] * (1.0 - f_l[:, :, None]) + lens_core[None, None, :] * f_l[:, :, None]
    frame_l = (u_l < 0.08) | (u_l > 0.92) | (v_l < 0.08) | (v_l > 0.92)
    lens[frame_l] = trim_base * 0.72
    fill_rect(UV_HILT_LENS, lens)

    # 7. Dark vent cavity
    u_v = (xx - UV_HILT_VENT[0]) / (UV_HILT_VENT[2] - UV_HILT_VENT[0])
    v_v = (yy - UV_HILT_VENT[1]) / (UV_HILT_VENT[3] - UV_HILT_VENT[1])
    slats = 0.5 + 0.5 * np.sin(v_v * 12.0 * math.pi)
    vent = (plate_base * (0.28 + 0.25 * slats[:, :, None]))
    fill_rect(UV_HILT_VENT, vent)

    out = np.clip(img, 0.0, 255.0).astype(np.uint8)
    if is_zx:
        # Hard invariant guarantee: ZERO green pixels anywhere on ZX hilt!
        # Enforce g <= max(r, b) - 1 on every pixel where r or b > 0, and g <= 255 everywhere.
        r = out[:, :, 0].astype(np.int16)
        g = out[:, :, 1].astype(np.int16)
        b = out[:, :, 2].astype(np.int16)
        max_rb = np.maximum(r, b)
        bad = g > max_rb
        out[:, :, 1] = np.where(bad, max_rb, g).astype(np.uint8)
        # Also verify no subtle olive/greenish cast: keep g <= b strictly on violet-tinted pixels
        green_mask = (out[:, :, 1].astype(np.int16) > out[:, :, 0].astype(np.int16)) & (
            out[:, :, 1].astype(np.int16) > out[:, :, 2].astype(np.int16)
        )
        assert not green_mask.any(), f"ZX hilt leaked {int(green_mask.sum())} green pixels!"

    return Image.fromarray(out, mode="RGBA")


def generate_blade_texture(is_zx: bool, aura: bool) -> Image.Image:
    """256x256 longitudinal blade core or additive plasma aura texture.

    Horizontal axis u in [0, 1]:
      0.00 = razor cutting edge
      0.52 = shinogi ridge (center-spine peak)
      1.00 = back spine edge
    Vertical axis v in [0, 1]:
      0.00 = needle tip
      1.00 = blade base (inside emitter)
    """
    yy, xx = np.mgrid[0:TEX_SIZE, 0:TEX_SIZE].astype(np.float32)
    u = xx / (TEX_SIZE - 1.0)
    v = yy / (TEX_SIZE - 1.0)

    rng = np.random.default_rng((900 if is_zx else 400) + (11 if aura else 0))
    # Subtle lengthwise plasma streaks (stretched vertically)
    low = rng.random((24, 64), dtype=np.float32)
    streaks = np.asarray(
        Image.fromarray((low * 255).astype(np.uint8)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR),
        dtype=np.float32,
    ) / 255.0
    streak_mod = 0.88 + 0.24 * streaks

    # Distances from key lines
    d_edge = u  # 0 at cutting edge
    d_ridge = np.abs(u - 0.52)
    d_spine = 1.0 - u
    base_boost = np.exp(-((1.0 - v) / 0.16) ** 2)
    tip_glow = np.exp(-(v / 0.12) ** 2)

    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.float32)

    if not is_zx and not aura:
        # Z Saber BLADE_CORE: crisp white-hot cutting edge & shinogi ridge fading into rich vivid emerald
        edge_hot = np.exp(-(d_edge / 0.095) ** 1.7)
        ridge_hot = np.exp(-(d_ridge / 0.080) ** 1.9)
        spine_hot = np.exp(-(d_spine / 0.060) ** 2.0)
        white_heat = np.clip(0.96 * edge_hot + 0.86 * ridge_hot + 0.28 * spine_hot + 0.35 * base_boost + 0.50 * tip_glow, 0.0, 1.0)

        emerald_deep = np.array([10.0, 168.0, 42.0], dtype=np.float32)
        emerald_mid = np.array([32.0, 240.0, 74.0], dtype=np.float32)
        white_core = np.array([242.0, 255.0, 244.0], dtype=np.float32)

        body_mix = np.clip(0.42 + 0.58 * streak_mod * (1.0 - 0.38 * np.abs(u - 0.40)), 0.0, 1.0)
        col = emerald_deep[None, None, :] * (1.0 - body_mix[:, :, None]) + emerald_mid[None, None, :] * body_mix[:, :, None]
        col = col * (1.0 - white_heat[:, :, None]) + white_core[None, None, :] * white_heat[:, :, None]
        img[:, :, :3] = col
        img[:, :, 3] = 255.0

    elif not is_zx and aura:
        # Z Saber BLADE_AURA: ultra-soft additive emerald plasma halo (zero hard polygon edges!)
        edge_fade = np.clip(u / 0.08, 0.0, 1.0) ** 0.7 * np.clip((1.0 - u) / 0.08, 0.0, 1.0) ** 0.7
        edge_band = np.exp(-(np.abs(u - 0.12) / 0.22) ** 1.5)
        ridge_band = np.exp(-(d_ridge / 0.28) ** 1.5)
        intensity = np.clip(0.55 * edge_band + 0.78 * ridge_band, 0.0, 1.0) * streak_mod * edge_fade
        v_env = np.clip(v / 0.07, 0.0, 1.0) ** 0.7 * np.clip((1.0 - v) / 0.07, 0.0, 1.0)
        alpha = np.clip((0.06 + 0.68 * intensity) * v_env * edge_fade, 0.0, 0.80)
        col = np.array([24.0, 248.0, 70.0], dtype=np.float32)[None, None, :] * (1.0 - 0.35 * edge_band[:, :, None]) \
            + np.array([180.0, 255.0, 192.0], dtype=np.float32)[None, None, :] * (0.35 * edge_band[:, :, None])
        img[:, :, :3] = col
        img[:, :, 3] = alpha * 255.0

    elif is_zx and not aura:
        # ZX Saber BLADE_CORE: abyssal obsidian-black core with razor-crisp white-violet edge line!
        abyss = np.array([6.0, 4.0, 12.0], dtype=np.float32)
        dark_vein = np.array([26.0, 10.0, 48.0], dtype=np.float32)
        violet_rim = np.array([170.0, 62.0, 255.0], dtype=np.float32)
        white_edge = np.array([255.0, 242.0, 255.0], dtype=np.float32)

        edge_violet = np.exp(-(d_edge / 0.130) ** 2.2)
        edge_white = np.exp(-(d_edge / 0.058) ** 2.3)
        spine_violet = np.exp(-(d_spine / 0.078) ** 2.3)
        ridge_glint = 0.24 * np.exp(-(d_ridge / 0.022) ** 2.6) * streak_mod
        tip_flare = np.exp(-(v / 0.09) ** 2.0)

        vein_mix = np.clip((streaks - 0.56) * 1.35, 0.0, 0.42) * (1.0 - edge_violet)
        col = abyss[None, None, :] * (1.0 - vein_mix[:, :, None]) + dark_vein[None, None, :] * vein_mix[:, :, None]

        rim_amt = np.clip(edge_violet + 0.78 * spine_violet + ridge_glint + 0.48 * base_boost * np.exp(-(d_edge / 0.35) ** 1.5) + 0.68 * tip_flare, 0.0, 1.0)
        col = col * (1.0 - rim_amt[:, :, None]) + violet_rim[None, None, :] * rim_amt[:, :, None]

        white_amt = np.clip(edge_white + 0.52 * tip_flare * np.exp(-(d_edge / 0.42) ** 1.3), 0.0, 1.0)
        col = col * (1.0 - white_amt[:, :, None]) + white_edge[None, None, :] * white_amt[:, :, None]

        img[:, :, :3] = col
        img[:, :, 3] = 255.0

    else:
        # ZX Saber BLADE_AURA: vivid royal-violet & white-hot EDGE plasma with soft outer falloff!
        # Center core stays near-transparent so additive purple NEVER washes out the black obsidian core!
        edge_fade = np.clip(u / 0.07, 0.0, 1.0) ** 0.65 * np.clip((1.0 - u) / 0.07, 0.0, 1.0) ** 0.65
        edge_halo = np.exp(-(np.abs(u - 0.10) / 0.16) ** 1.8)
        spine_halo = np.exp(-(np.abs(u - 0.90) / 0.13) ** 2.0)
        core_hollow = 0.04
        intensity = np.clip(core_hollow + 0.96 * edge_halo + 0.70 * spine_halo, 0.0, 1.0) * streak_mod
        v_env = np.clip(v / 0.07, 0.0, 1.0) ** 0.7 * np.clip((1.0 - v) / 0.06, 0.0, 1.0)
        alpha = np.clip(intensity * 0.86 * v_env * edge_fade, 0.0, 0.88)

        violet_plasma = np.array([162.0, 48.0, 255.0], dtype=np.float32)
        white_hot = np.array([250.0, 232.0, 255.0], dtype=np.float32)
        hot_mix = np.clip(np.exp(-(np.abs(u - 0.09) / 0.06) ** 1.9) * 0.88 + 0.48 * tip_glow, 0.0, 1.0)
        col = violet_plasma[None, None, :] * (1.0 - hot_mix[:, :, None]) + white_hot[None, None, :] * hot_mix[:, :, None]
        img[:, :, :3] = col
        img[:, :, 3] = alpha * 255.0

    return Image.fromarray(np.clip(img, 0.0, 255.0).astype(np.uint8), mode="RGBA")


# ---------------------------------------------------------------------------
# Display Transform Calculator (exact Minecraft ItemTransform.apply + GeoItemRenderer)
# ---------------------------------------------------------------------------

def _rot_xyz(rx_deg: float, ry_deg: float, rz_deg: float) -> np.ndarray:
    rx, ry, rz = math.radians(rx_deg), math.radians(ry_deg), math.radians(rz_deg)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], dtype=np.float64)
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], dtype=np.float64)
    return Rx @ Ry @ Rz


def _bbox_of_meshes(meshes: List[PolyMeshBuilder]) -> Tuple[np.ndarray, np.ndarray]:
    """Bounds in internal render units (x negated, divided by 16)."""
    pts = []
    for mb in meshes:
        for (x, y, z) in mb.positions:
            pts.append((-x / 16.0, y / 16.0, z / 16.0))
    arr = np.asarray(pts, dtype=np.float64)
    return arr.min(axis=0), arr.max(axis=0)


def compute_display_transforms(meshes: List[PolyMeshBuilder]) -> dict:
    bmin, bmax = _bbox_of_meshes(meshes)
    center = 0.5 * (bmin + bmax)
    # GeoItemRenderer.preRender applies (0, +0.01, 0) net after ItemRenderer's (-0.5,-0.5,-0.5)
    geo_offset = np.array([0.0, 0.01, 0.0], dtype=np.float64)
    pts_all = []
    for mb in meshes:
        for (x, y, z) in mb.positions:
            pts_all.append(np.array([-x / 16.0, y / 16.0, z / 16.0]) + geo_offset)
    pts_arr = np.asarray(pts_all, dtype=np.float64)

    def center_transform(rot, scale, target_center=np.zeros(3)):
        R = _rot_xyz(*rot)
        pts_rs = (pts_arr @ R.T) * scale
        c_rs = 0.5 * (pts_rs.min(axis=0) + pts_rs.max(axis=0))
        t = (target_center - c_rs) * 16.0
        return {
            "rotation": [round(float(v), 3) for v in rot],
            "translation": [round(float(v), 3) for v in t],
            "scale": [round(float(scale), 4)] * 3,
        }, pts_rs + t / 16.0

    def grip_transform(rot, scale, grip_bedrock_y, target_grip):
        R = _rot_xyz(*rot)
        grip_local = np.array([0.0, grip_bedrock_y / 16.0, 0.0]) + geo_offset
        g_rs = (R @ grip_local) * scale
        t = (np.asarray(target_grip, dtype=np.float64) - g_rs) * 16.0
        pts_out = (pts_arr @ R.T) * scale + t / 16.0
        return {
            "rotation": [round(float(v), 3) for v in rot],
            "translation": [round(float(v), 3) for v in t],
            "scale": [round(float(scale), 4)] * 3,
        }, pts_out

    # Compute exact max diagonal scale keeping gui & fixed comfortably inside [-0.46, +0.46] -> [0.04, 0.96]!
    def fit_scale(rot, half_box=0.44):
        R = _rot_xyz(*rot)
        p = pts_arr @ R.T
        ext = p.max(axis=0) - p.min(axis=0)
        return half_box * 2.0 / max(ext[0], ext[1], 1e-6)

    gui_rot = [0, 0, -45]
    gui_scale = min(0.62, fit_scale(gui_rot, half_box=0.44))
    gui_tf, gui_pts = center_transform(gui_rot, gui_scale, target_center=np.zeros(3))

    fixed_rot = [0, 0, -45]
    fixed_scale = min(0.60, fit_scale(fixed_rot, half_box=0.43))
    fixed_tf, fixed_pts = center_transform(fixed_rot, fixed_scale, target_center=np.zeros(3))

    # Ground: upright slightly angled katana resting low near y ≈ 0.14 (never floating 0.86 blocks!)
    ground_rot = [0, 0, -25]
    ground_scale = 0.42
    Rg = _rot_xyz(*ground_rot)
    gp = (pts_arr @ Rg.T) * ground_scale
    gmin, gmax = gp.min(axis=0), gp.max(axis=0)
    gcx = 0.5 * (gmin[0] + gmax[0])
    gcz = 0.5 * (gmin[2] + gmax[2])
    ground_t = np.array([-gcx, 0.08 - gmin[1], -gcz]) * 16.0
    ground_tf = {
        "rotation": ground_rot,
        "translation": [round(float(v), 3) for v in ground_t],
        "scale": [round(ground_scale, 4)] * 3,
    }
    ground_pts = gp + ground_t / 16.0

    # Hand grip center sits at y = 3.15 Bedrock units (middle of cyber-tsuka grip!)
    # In SaberMeshQuads internal space (x_i = -x_b / 16): cutting edge & longer front tsuba wing
    # sit at +X_i (-X_b). Ry(+90) maps +X_i -> -Z (forward away from the player!) and -X_i (spine)
    # -> +Z (backward). Rz(-14) before Ry(+90) tilts the blade forward along -Z!
    def clean_zero(val: float) -> float:
        r = round(float(val), 3)
        return 0.0 if r == 0.0 else r

    tp_rot_r = [0.0, 90.0, -14.0]
    tp_scale = 0.68  # 30.25/16 * 0.68 = 1.286 blocks total — heroic!
    tp_r_tf, tp_pts = grip_transform(tp_rot_r, tp_scale, 3.15, (0.0, -0.03, 0.07))
    tp_r_tf["translation"] = [clean_zero(v) for v in tp_r_tf["translation"]]
    tp_l_tf = {
        "rotation": [0.0, -90.0, 14.0],
        "translation": [clean_zero(-tp_r_tf["translation"][0]), tp_r_tf["translation"][1], tp_r_tf["translation"][2]],
        "scale": list(tp_r_tf["scale"]),
    }

    # First-person right hand: crisp upright katana angled forward on right side of view,
    # cutting edge & longer front tsuba wing facing forward (z < 0), tip sweeping slightly up/forward.
    fp_rot_r = [0.0, 90.0, -12.0]
    fp_scale = 0.56
    fp_r_tf, fp_pts = grip_transform(fp_rot_r, fp_scale, 3.15, (0.07, -0.04, -0.01))
    fp_r_tf["translation"] = [clean_zero(v) for v in fp_r_tf["translation"]]
    fp_l_tf = {
        "rotation": [0.0, -90.0, 12.0],
        "translation": [clean_zero(-fp_r_tf["translation"][0]), fp_r_tf["translation"][1], fp_r_tf["translation"][2]],
        "scale": list(fp_r_tf["scale"]),
    }

    head_tf, head_pts = center_transform([0, 0, -45], 0.55, target_center=np.array([0.0, 0.55, 0.0]))

    display = {
        "thirdperson_righthand": tp_r_tf,
        "thirdperson_lefthand": tp_l_tf,
        "firstperson_righthand": fp_r_tf,
        "firstperson_lefthand": fp_l_tf,
        "gui": gui_tf,
        "ground": ground_tf,
        "fixed": fixed_tf,
        "head": head_tf,
    }

    # Mathematical orientation verification in exact SaberMeshQuads + ItemTransform space
    def xform_bedrock_pt(bedrock_pt, tf):
        p = np.array([-bedrock_pt[0] / 16.0, bedrock_pt[1] / 16.0, bedrock_pt[2] / 16.0]) + geo_offset
        R = _rot_xyz(*tf["rotation"])
        t = np.asarray(tf["translation"], dtype=np.float64) / 16.0
        s = np.asarray(tf["scale"], dtype=np.float64)
        return (R @ p) * s + t

    y_mid, xc_mid, we_mid, ws_mid, _ = blade_centerline_and_dims(0.5, aura=False)
    y_tip, xc_tip, _, _, _ = blade_centerline_and_dims(1.0, aura=False)
    guard_front_wing_b = (-2.38, 5.92, 0.0)
    guard_back_wing_b = (1.52, 5.74, 0.0)
    mid_edge_b = (xc_mid - we_mid, y_mid, 0.0)
    mid_spine_b = (xc_mid + ws_mid, y_mid, 0.0)
    grip_center_b = (0.0, 3.15, 0.0)
    blade_tip_b = (xc_tip, y_tip, 0.0)

    print("=== ORIENTATION VERIFICATION (forward = -Z) ===")
    for name, tf in [("1P_right", fp_r_tf), ("3P_right", tp_r_tf)]:
        g_front = xform_bedrock_pt(guard_front_wing_b, tf)
        g_back = xform_bedrock_pt(guard_back_wing_b, tf)
        m_edge = xform_bedrock_pt(mid_edge_b, tf)
        m_spine = xform_bedrock_pt(mid_spine_b, tf)
        grip = xform_bedrock_pt(grip_center_b, tf)
        tip = xform_bedrock_pt(blade_tip_b, tf)
        print(
            f"  {name:8s}: rot={tf['rotation']} | guard_front_wing.z={g_front[2]:+.4f} "
            f"(back.z={g_back[2]:+.4f}) | mid_edge.z={m_edge[2]:+.4f} < mid_spine.z={m_spine[2]:+.4f} "
            f"| grip=({grip[0]:+.3f},{grip[1]:+.3f},{grip[2]:+.3f}) tip=({tip[0]:+.3f},{tip[1]:+.3f},{tip[2]:+.3f})"
        )
        assert g_front[2] < 0.0, f"{name}: guard_front_wing must point forward (z < 0), got {g_front[2]}"
        assert g_front[2] < g_back[2], f"{name}: guard_front_wing must be forward of back wing"
        assert m_edge[2] < m_spine[2], f"{name}: mid_edge must be more forward (smaller z) than mid_spine"
        assert tip[1] > grip[1], f"{name}: blade tip must sweep above grip"
        assert tip[2] < grip[2], f"{name}: blade tip must tilt forward (smaller z than grip)"

    print("=== TRANSFORMED BOUNDS (slot [0..1] = [-0.5..+0.5]) ===")
    for name, pts in [("gui", gui_pts), ("fixed", fixed_pts), ("ground", ground_pts), ("3P_right", tp_pts), ("1P_right", fp_pts), ("head", head_pts)]:
        lo, hi = pts.min(axis=0), pts.max(axis=0)
        lo01, hi01 = lo + 0.5, hi + 0.5
        print(f"  {name:10s}: x=[{lo[0]:+.3f}, {hi[0]:+.3f}] y=[{lo[1]:+.3f}, {hi[1]:+.3f}] z=[{lo[2]:+.3f}, {hi[2]:+.3f}] | slot01 x=[{lo01[0]:.3f}, {hi01[0]:.3f}] y=[{lo01[1]:.3f}, {hi01[1]:.3f}]")
    print(f"  3P total height = {np.linalg.norm(tp_pts.max(axis=0) - tp_pts.min(axis=0)):.3f} blocks (y_span={(tp_pts[:,1].max()-tp_pts[:,1].min()):.3f}, z_span={(tp_pts[:,2].max()-tp_pts[:,2].min()):.3f})")

    return display


# ---------------------------------------------------------------------------
# Software Z-Buffer Renderer (reads back exported JSON + real PNG textures!)
# ---------------------------------------------------------------------------

def render_preview(
    geo_dict: dict,
    tex_hilt: np.ndarray,
    tex_blade: np.ndarray,
    tex_aura: np.ndarray,
    width: int,
    height: int,
    yaw_deg: float,
    pitch_deg: float,
    roll_deg: float = 0.0,
    zoom_y_range: Tuple[float, float] = (-1.5, 31.8),
    bg_rgb: Tuple[int, int, int] = (20, 22, 30),
    show_slot_box: bool = False,
    title: str = "",
) -> Image.Image:
    # Subtle vertical studio gradient background
    bg = np.zeros((height, width, 3), dtype=np.float32)
    yy = np.linspace(0.0, 1.0, height, dtype=np.float32)[:, None]
    bg[:, :, 0] = bg_rgb[0] * (0.75 + 0.45 * (1.0 - yy))
    bg[:, :, 1] = bg_rgb[1] * (0.75 + 0.45 * (1.0 - yy))
    bg[:, :, 2] = bg_rgb[2] * (0.80 + 0.55 * (1.0 - yy))
    color_buf = bg.copy()
    z_buf = np.full((height, width), -1e9, dtype=np.float32)

    R = _rot_xyz(pitch_deg, yaw_deg, roll_deg)
    light_dir = np.array([0.45, 0.55, 0.70], dtype=np.float64)
    light_dir /= np.linalg.norm(light_dir)

    y_lo, y_hi = zoom_y_range
    span_y = y_hi - y_lo
    scale = (height * 0.88) / span_y
    cx_screen = width * 0.5
    cy_model = 0.5 * (y_lo + y_hi)

    def draw_bone(bone_name: str, tex: np.ndarray, unlit: bool, additive: bool, cull: bool):
        bone = next(b for b in geo_dict["minecraft:geometry"][0]["bones"] if b["name"] == bone_name)
        pm = bone["poly_mesh"]
        pos = np.asarray(pm["positions"], dtype=np.float64).reshape(-1, 3)
        # Convert from Bedrock back to internal mirrored space (matching SaberMeshQuads!)
        pos_i = pos.copy()
        pos_i[:, 0] = -pos_i[:, 0]
        uvs = np.asarray(pm["uvs"], dtype=np.float64).reshape(-1, 2)
        polys = pm["polys"]
        th, tw = tex.shape[0], tex.shape[1]

        for tri in polys:
            p0 = R @ (pos_i[tri[0][0]] - np.array([0.0, cy_model, 0.0]))
            p1 = R @ (pos_i[tri[1][0]] - np.array([0.0, cy_model, 0.0]))
            p2 = R @ (pos_i[tri[2][0]] - np.array([0.0, cy_model, 0.0]))

            n = np.cross(p1 - p0, p2 - p0)
            ln = np.linalg.norm(n)
            if ln < 1e-10:
                continue
            n /= ln
            if cull and n[2] < -0.05:
                continue

            # Orthographic projection (matches clear silhouette evaluation & MC GUI)
            sx0, sy0 = cx_screen + p0[0] * scale, height * 0.5 - p0[1] * scale
            sx1, sy1 = cx_screen + p1[0] * scale, height * 0.5 - p1[1] * scale
            sx2, sy2 = cx_screen + p2[0] * scale, height * 0.5 - p2[1] * scale

            minx = max(0, int(math.floor(min(sx0, sx1, sx2))))
            maxx = min(width - 1, int(math.ceil(max(sx0, sx1, sx2))))
            miny = max(0, int(math.floor(min(sy0, sy1, sy2))))
            maxy = min(height - 1, int(math.ceil(max(sy0, sy1, sy2))))
            if minx > maxx or miny > maxy:
                continue

            denom = (sy1 - sy2) * (sx0 - sx2) + (sx2 - sx1) * (sy0 - sy2)
            if abs(denom) < 1e-6:
                continue

            px, py = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
            w0 = ((sy1 - sy2) * (px - sx2) + (sx2 - sx1) * (py - sy2)) / denom
            w1 = ((sy2 - sy0) * (px - sx2) + (sx0 - sx2) * (py - sy2)) / denom
            w2 = 1.0 - w0 - w1
            inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            if not inside.any():
                continue

            pz = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
            zb_slice = z_buf[miny:maxy + 1, minx:maxx + 1]
            mask = inside & (pz >= zb_slice)
            if not mask.any():
                continue

            uv0, uv1, uv2 = uvs[tri[0][2]], uvs[tri[1][2]], uvs[tri[2][2]]
            uu = np.clip((w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]).astype(np.int32), 0, tw - 1)
            vv = np.clip((w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]).astype(np.int32), 0, th - 1)
            sampled = tex[vv, uu].astype(np.float32)

            if unlit:
                lit_rgb = sampled[:, :, :3]
            else:
                ndotl = max(0.0, float(np.dot(n, light_dir)))
                spec = max(0.0, float(np.dot(n, np.array([0.2, 0.3, 0.93])))) ** 18 * 48.0
                shade = 0.36 + 0.72 * ndotl
                lit_rgb = np.clip(sampled[:, :, :3] * shade + spec, 0.0, 255.0)

            cb_slice = color_buf[miny:maxy + 1, minx:maxx + 1]
            if additive:
                a = (sampled[:, :, 3] / 255.0) * 0.86
                add_mask = mask & (a > 0.01)
                if add_mask.any():
                    cb_slice[add_mask] = np.clip(cb_slice[add_mask] + lit_rgb[add_mask] * a[add_mask, None], 0.0, 255.0)
            else:
                a = sampled[:, :, 3] / 255.0
                solid = mask & (a > 0.5)
                if solid.any():
                    cb_slice[solid] = lit_rgb[solid]
                    zb_slice[solid] = pz[solid]

    # Pass 1: HILT (lit, culled)
    draw_bone("HILT", tex_hilt, unlit=False, additive=False, cull=True)
    # Pass 2: BLADE_CORE (fullbright unlit, culled)
    draw_bone("BLADE_CORE", tex_blade, unlit=True, additive=False, cull=True)
    # Pass 3: BLADE_AURA (additive SRC_ALPHA, ONE, NO_CULL, no depth write)
    draw_bone("BLADE_AURA", tex_aura, unlit=True, additive=True, cull=False)

    img = Image.fromarray(np.clip(color_buf, 0, 255).astype(np.uint8), mode="RGB")
    draw = ImageDraw.Draw(img)
    if show_slot_box:
        # 1.0-block slot box mapped at scale 0.62 -> 16/0.62 = 25.81 Bedrock units wide
        slot_px = (16.0 / 0.62) * scale
        x0 = cx_screen - slot_px * 0.5
        y0 = height * 0.5 - slot_px * 0.5
        draw.rectangle([x0, y0, x0 + slot_px, y0 + slot_px], outline=(110, 125, 160), width=2)
    if title:
        draw.text((12, 10), title, fill=(220, 226, 240))
    return img


def main() -> None:
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    GEO_OUT.parent.mkdir(parents=True, exist_ok=True)
    ANIM_OUT.parent.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)

    # 1. Build 3 clean static poly_mesh bones
    hilt = build_hilt()
    blade_core = build_blade(aura=False)
    blade_aura = build_blade(aura=True)

    print(f"HILT:       {len(hilt.positions):4d} verts, {len(hilt.tris):4d} tris")
    print(f"BLADE_CORE: {len(blade_core.positions):4d} verts, {len(blade_core.tris):4d} tris")
    print(f"BLADE_AURA: {len(blade_aura.positions):4d} verts, {len(blade_aura.tris):4d} tris")
    total_v = len(hilt.positions) + len(blade_core.positions) + len(blade_aura.positions)
    total_t = len(hilt.tris) + len(blade_core.tris) + len(blade_aura.tris)
    print(f"TOTAL:      {total_v:4d} verts, {total_t:4d} tris")

    # 2. Export Geo JSON (NO explicit null members, NO cubes, NO rest rotations!)
    geo_dict = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.secret_saber",
                    "texture_width": TEX_SIZE,
                    "texture_height": TEX_SIZE,
                    "visible_bounds_width": 2.5,
                    "visible_bounds_height": 3.0,
                    "visible_bounds_offset": [0, 1.4, 0],
                },
                "bones": [
                    {"name": "HILT", "pivot": [0, 0, 0], "poly_mesh": hilt.export_dict()},
                    {"name": "BLADE_CORE", "pivot": [0, 0, 0], "poly_mesh": blade_core.export_dict()},
                    {"name": "BLADE_AURA", "pivot": [0, 0, 0], "poly_mesh": blade_aura.export_dict()},
                ],
            }
        ],
    }
    GEO_OUT.write_text(json.dumps(geo_dict, separators=(",", ":")), encoding="utf-8")
    print(f"Wrote {GEO_OUT} ({GEO_OUT.stat().st_size:,} bytes)")

    # 3. Export empty static animations JSON (ZERO slash/swing clips!)
    anim_dict = {"format_version": "1.8.0", "animations": {}}
    ANIM_OUT.write_text(json.dumps(anim_dict, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {ANIM_OUT}")

    # 4. Generate 6 crisp 256x256 textures
    z_hilt = generate_hilt_texture(is_zx=False)
    zx_hilt = generate_hilt_texture(is_zx=True)
    z_blade = generate_blade_texture(is_zx=False, aura=False)
    z_aura = generate_blade_texture(is_zx=False, aura=True)
    zx_blade = generate_blade_texture(is_zx=True, aura=False)
    zx_aura = generate_blade_texture(is_zx=True, aura=True)

    for fname, im in [
        ("z_saber_hilt.png", z_hilt),
        ("zx_saber_hilt.png", zx_hilt),
        ("z_saber_blade.png", z_blade),
        ("z_saber_aura.png", z_aura),
        ("zx_saber_blade.png", zx_blade),
        ("zx_saber_aura.png", zx_aura),
    ]:
        out_p = TEX_DIR / fname
        im.save(out_p)
        print(f"Wrote {out_p.name} ({im.size[0]}x{im.size[1]} {im.mode})")

    # 5. Compute & write item display transforms JSON
    display = compute_display_transforms([hilt, blade_core, blade_aura])
    item_model = {"parent": "builtin/entity", "display": display}
    ITEM_MODEL_OUT.write_text(json.dumps(item_model, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {ITEM_MODEL_OUT}")

    # 6. Software-rasterized multi-angle previews from exported JSON + PNGs
    reloaded = json.loads(GEO_OUT.read_text(encoding="utf-8"))
    z_h_arr, z_b_arr, z_a_arr = np.asarray(z_hilt), np.asarray(z_blade), np.asarray(z_aura)
    zx_h_arr, zx_b_arr, zx_a_arr = np.asarray(zx_hilt), np.asarray(zx_blade), np.asarray(zx_aura)

    views = [
        ("front", 0.0, 0.0, 0.0),
        ("side", 90.0, 0.0, 0.0),
        ("3q", 35.0, -14.0, 0.0),
    ]
    for vname, yaw, pitch, roll in views:
        im_z = render_preview(reloaded, z_h_arr, z_b_arr, z_a_arr, 520, 760, yaw, pitch, roll, title=f"Z SABER ({vname})")
        im_z.save(PREVIEW_DIR / f"z_{vname}.png")
        im_zx = render_preview(reloaded, zx_h_arr, zx_b_arr, zx_a_arr, 520, 760, yaw, pitch, roll, title=f"ZX SABER ({vname})")
        im_zx.save(PREVIEW_DIR / f"zx_{vname}.png")

    # Side-by-side 45-degree GUI slot preview (matching exact gui rotation [0, 0, -45]!)
    def render_gui_slot(tex_hilt, tex_blade, tex_aura, title):
        """Render the EXACT transformed gui display pose from secret_saber.json inside [0..1] slot box!"""
        tf = display["gui"]
        bg = np.full((520, 520, 3), (24, 26, 36), dtype=np.float32)
        zb = np.full((520, 520), -1e9, dtype=np.float32)
        R = _rot_xyz(*tf["rotation"])
        t = np.asarray(tf["translation"], dtype=np.float64) / 16.0
        s = tf["scale"][0]
        # slot [-0.5, +0.5] spans 380 px centered in 520x520
        px_per_block = 380.0
        cx, cy = 260.0, 260.0
        light_dir = np.array([0.45, 0.55, 0.70])
        light_dir /= np.linalg.norm(light_dir)

        for bname, tex, unlit, additive, cull in [
            ("HILT", tex_hilt, False, False, True),
            ("BLADE_CORE", tex_blade, True, False, True),
            ("BLADE_AURA", tex_aura, True, True, False),
        ]:
            bone = next(b for b in reloaded["minecraft:geometry"][0]["bones"] if b["name"] == bname)
            pm = bone["poly_mesh"]
            pos = np.asarray(pm["positions"], dtype=np.float64).reshape(-1, 3)
            pos_i = pos.copy()
            pos_i[:, 0] = -pos_i[:, 0]
            pos_i = pos_i / 16.0 + np.array([0.0, 0.01, 0.0])
            uvs = np.asarray(pm["uvs"], dtype=np.float64).reshape(-1, 2)
            th, tw = tex.shape[0], tex.shape[1]
            for tri in pm["polys"]:
                p0 = (R @ pos_i[tri[0][0]]) * s + t
                p1 = (R @ pos_i[tri[1][0]]) * s + t
                p2 = (R @ pos_i[tri[2][0]]) * s + t
                n = np.cross(p1 - p0, p2 - p0)
                ln = np.linalg.norm(n)
                if ln < 1e-10:
                    continue
                n /= ln
                if cull and n[2] < -0.05:
                    continue
                sx0, sy0 = cx + p0[0] * px_per_block, cy - p0[1] * px_per_block
                sx1, sy1 = cx + p1[0] * px_per_block, cy - p1[1] * px_per_block
                sx2, sy2 = cx + p2[0] * px_per_block, cy - p2[1] * px_per_block
                minx, maxx = max(0, int(math.floor(min(sx0, sx1, sx2)))), min(519, int(math.ceil(max(sx0, sx1, sx2))))
                miny, maxy = max(0, int(math.floor(min(sy0, sy1, sy2)))), min(519, int(math.ceil(max(sy0, sy1, sy2))))
                if minx > maxx or miny > maxy:
                    continue
                denom = (sy1 - sy2) * (sx0 - sx2) + (sx2 - sx1) * (sy0 - sy2)
                if abs(denom) < 1e-6:
                    continue
                px, py = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
                w0 = ((sy1 - sy2) * (px - sx2) + (sx2 - sx1) * (py - sy2)) / denom
                w1 = ((sy2 - sy0) * (px - sx2) + (sx0 - sx2) * (py - sy2)) / denom
                w2 = 1.0 - w0 - w1
                inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
                if not inside.any():
                    continue
                pz = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
                zbs = zb[miny:maxy + 1, minx:maxx + 1]
                mask = inside & (pz >= zbs)
                if not mask.any():
                    continue
                uv0, uv1, uv2 = uvs[tri[0][2]], uvs[tri[1][2]], uvs[tri[2][2]]
                uu = np.clip((w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]).astype(np.int32), 0, tw - 1)
                vv = np.clip((w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]).astype(np.int32), 0, th - 1)
                samp = tex[vv, uu].astype(np.float32)
                rgb = samp[:, :, :3] if unlit else np.clip(samp[:, :, :3] * (0.36 + 0.72 * max(0.0, float(np.dot(n, light_dir)))), 0.0, 255.0)
                cbs = bg[miny:maxy + 1, minx:maxx + 1]
                if additive:
                    a = (samp[:, :, 3] / 255.0) * 0.85
                    m = mask & (a > 0.01)
                    if m.any():
                        cbs[m] = np.clip(cbs[m] + rgb[m] * a[m, None], 0.0, 255.0)
                else:
                    m = mask & ((samp[:, :, 3] / 255.0) > 0.5)
                    if m.any():
                        cbs[m] = rgb[m]
                        zbs[m] = pz[m]
        im = Image.fromarray(np.clip(bg, 0, 255).astype(np.uint8), mode="RGB")
        dr = ImageDraw.Draw(im)
        dr.rectangle([cx - 190, cy - 190, cx + 190, cy + 190], outline=(115, 130, 170), width=2)
        dr.text((12, 10), title, fill=(220, 226, 240))
        return im

    gui_z = render_gui_slot(z_h_arr, z_b_arr, z_a_arr, "Z GUI exact slot [0..1]")
    gui_zx = render_gui_slot(zx_h_arr, zx_b_arr, zx_a_arr, "ZX GUI exact slot [0..1]")
    gui_cmp = Image.new("RGB", (1040, 520))
    gui_cmp.paste(gui_z, (0, 0))
    gui_cmp.paste(gui_zx, (520, 0))
    gui_cmp.save(PREVIEW_DIR / "z_zx_gui_compare.png")

    # Hilt + blade-base close-up comparison
    hz = render_preview(reloaded, z_h_arr, z_b_arr, z_a_arr, 480, 620, 22.0, -8.0, 0.0, zoom_y_range=(-0.5, 11.5), title="Z HILT CLOSEUP")
    hzx = render_preview(reloaded, zx_h_arr, zx_b_arr, zx_a_arr, 480, 620, 22.0, -8.0, 0.0, zoom_y_range=(-0.5, 11.5), title="ZX HILT CLOSEUP")
    h_cmp = Image.new("RGB", (960, 620))
    h_cmp.paste(hz, (0, 0))
    h_cmp.paste(hzx, (480, 0))
    h_cmp.save(PREVIEW_DIR / "hilt_closeup.png")

    print(f"Saved preview PNGs to {PREVIEW_DIR}")


if __name__ == "__main__":
    main()
