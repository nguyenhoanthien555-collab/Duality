#!/usr/bin/env python3
"""Procedural sculpted poly_mesh & texture generator for the Eclipse Blade (3D Solar-Lunar Greatsword).

Generates:
  - src/main/resources/assets/duality_eclipse/geo/entity/eclipse_blade.geo.json
  - src/main/resources/assets/duality_eclipse/animations/entity/eclipse_blade.animation.json
  - src/main/resources/assets/duality_eclipse/textures/entity/eclipse_hilt_{solar,lunar,balanced}.png
  - src/main/resources/assets/duality_eclipse/textures/entity/eclipse_blade_{solar,lunar,balanced}.png
  - src/main/resources/assets/duality_eclipse/textures/entity/eclipse_aura_{solar,lunar,balanced}.png
  - src/main/resources/assets/duality_eclipse/textures/entity/eclipse_crown.png
  - src/main/resources/assets/duality_eclipse/models/item/eclipse_blade.json
  - src/main/resources/assets/duality/models/item/eclipse_blade.json (keeps textures.layer0 for resource test!)
  - tools/eclipse/preview/*.png (multi-angle software z-buffer renders for visual inspection)

Contract (GeckoLib 4.8.4 + EclipseBladeMeshQuads):
  - Namespace: duality_eclipse, format_version 1.12.0
  - Zero Bedrock cubes, zero explicit JSON null members, zero rest rotations on bones
  - 4 static top-level bones: HILT, BLADE_CORE, BLADE_AURA, CROWN_RING
  - Flat positions/normals/uvs arrays; polys are triangles [posIdx, normIdx, uvIdx]
  - Because EclipseBladeMeshQuads mirrors X (internal x = -bedrock_x / 16), triangle winding is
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
ASSETS_ECLIPSE = ROOT / "src" / "main" / "resources" / "assets" / "duality_eclipse"
GEO_OUT = ASSETS_ECLIPSE / "geo" / "entity" / "eclipse_blade.geo.json"
ANIM_OUT = ASSETS_ECLIPSE / "animations" / "entity" / "eclipse_blade.animation.json"
TEX_DIR = ASSETS_ECLIPSE / "textures" / "entity"
ITEM_MODEL_ECLIPSE = ASSETS_ECLIPSE / "models" / "item" / "eclipse_blade.json"
ITEM_MODEL_DUALITY = ROOT / "src" / "main" / "resources" / "assets" / "duality" / "models" / "item" / "eclipse_blade.json"
PREVIEW_DIR = ROOT / "tools" / "eclipse" / "preview"

TEX_SIZE = 256


# ---------------------------------------------------------------------------
# PolyMesh builder (Bedrock 16ths, CCW outward before X-mirror export reversal)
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
                q_mid = 0.25 * (
                    np.asarray(p0) + np.asarray(p1) + np.asarray(p2) + np.asarray(p3)
                )
                self.add_quad(p0, p1, p2, p3, (ua, va), (ub, va), (ub, vb), (ua, vb), q_mid - center)

        if cap_bottom:
            bu0, bv0, bu1, bv1 = cap_bottom_uv if cap_bottom_uv else u_rect
            rb = rings[0]
            cb = tuple(np.mean(np.asarray(rb, dtype=np.float64), axis=0))
            cu, cv = 0.5 * (bu0 + bu1), 0.5 * (bv0 + bv1)
            c_next = np.mean(np.asarray(rings[1], dtype=np.float64), axis=0)
            ref = np.asarray(cb) - c_next
            if np.linalg.norm(ref) < 1e-6:
                ref = np.array([0.0, -1.0, 0.0])
            for j in range(m):
                jn = (j + 1) % m
                a0 = 2.0 * math.pi * j / m
                a1 = 2.0 * math.pi * jn / m
                self.add_tri(
                    cb, rb[jn], rb[j],
                    (cu, cv),
                    (cu + 0.44 * (bu1 - bu0) * math.cos(a1), cv + 0.44 * (bv1 - bv0) * math.sin(a1)),
                    (cu + 0.44 * (bu1 - bu0) * math.cos(a0), cv + 0.44 * (bv1 - bv0) * math.sin(a0)),
                    ref,
                )

        if cap_top:
            tu0, tv0, tu1, tv1 = cap_top_uv if cap_top_uv else u_rect
            rt = rings[-1]
            ct = tuple(np.mean(np.asarray(rt, dtype=np.float64), axis=0))
            cu, cv = 0.5 * (tu0 + tu1), 0.5 * (tv0 + tv1)
            c_prev = np.mean(np.asarray(rings[-2], dtype=np.float64), axis=0)
            ref = np.asarray(ct) - c_prev
            if np.linalg.norm(ref) < 1e-6:
                ref = np.array([0.0, 1.0, 0.0])
            for j in range(m):
                jn = (j + 1) % m
                a0 = 2.0 * math.pi * j / m
                a1 = 2.0 * math.pi * jn / m
                self.add_tri(
                    ct, rt[j], rt[jn],
                    (cu, cv),
                    (cu + 0.44 * (tu1 - tu0) * math.cos(a0), cv + 0.44 * (tv1 - tv0) * math.sin(a0)),
                    (cu + 0.44 * (tu1 - tu0) * math.cos(a1), cv + 0.44 * (tv1 - tv0) * math.sin(a1)),
                    ref,
                )

    def add_disc_xy(
        self,
        cx: float,
        cy: float,
        cz: float,
        radius_outer: float,
        half_thick: float,
        sides: int,
        u_rect: Tuple[float, float, float, float],
        edge_uv: Tuple[float, float, float, float],
    ) -> None:
        """Extruded beveled medallion disc lying in the XY plane (facing +/-Z)."""
        u0, v0, u1, v1 = u_rect
        cu, cv = 0.5 * (u0 + u1), 0.5 * (v0 + v1)
        ru, rv = 0.46 * (u1 - u0), 0.46 * (v1 - v0)
        eu0, ev0, eu1, ev1 = edge_uv

        front = []
        back = []
        angles = [2.0 * math.pi * i / sides for i in range(sides)]
        for a in angles:
            px = cx + math.cos(a) * radius_outer
            py = cy + math.sin(a) * radius_outer
            front.append((px, py, cz + half_thick))
            back.append((px, py, cz - half_thick))

        c_front = (cx, cy, cz + half_thick * 1.18)
        c_back = (cx, cy, cz - half_thick * 1.18)
        for i in range(sides):
            inext = (i + 1) % sides
            a0, a1 = angles[i], angles[inext]
            uv_a = (cu + ru * math.cos(a0), cv - rv * math.sin(a0))
            uv_b = (cu + ru * math.cos(a1), cv - rv * math.sin(a1))
            self.add_tri(c_front, front[i], front[inext], (cu, cv), uv_a, uv_b, np.array([0.0, 0.0, 1.0]))
            self.add_tri(c_back, back[inext], back[i], (cu, cv), uv_b, uv_a, np.array([0.0, 0.0, -1.0]))
            mid_ang = 0.5 * (a0 + a1)
            out_r = np.array([math.cos(mid_ang), math.sin(mid_ang), 0.0])
            self.add_quad(
                back[i], back[inext], front[inext], front[i],
                (eu0, ev1), (eu1, ev1), (eu1, ev0), (eu0, ev0),
                out_r,
            )

    def add_crescent_xy(
        self,
        cx: float,
        cy: float,
        cz: float,
        r_mid: float,
        width_mid: float,
        thick_mid: float,
        start_deg: float,
        end_deg: float,
        segs: int,
        u_rect: Tuple[float, float, float, float],
        cap_uv: Tuple[float, float, float, float],
    ) -> None:
        """Sculpted tapered crescent-moon arc sweeping in the XY plane."""
        rings: List[List[Tuple[float, float, float]]] = []
        for i in range(segs + 1):
            t = i / segs
            ang = math.radians(start_deg + (end_deg - start_deg) * t)
            env = math.sin(t * math.pi) ** 0.72
            w = max(0.05, width_mid * env)
            hz = max(0.04, thick_mid * (0.30 + 0.70 * env))
            ca, sa = math.cos(ang), math.sin(ang)
            r_in = r_mid - w * 0.52
            r_out = r_mid + w * 0.48
            # Sharp diamond cross-section for forged crescent horn
            rings.append([
                (cx + ca * r_out, cy + sa * r_out, cz),
                (cx + ca * r_mid, cy + sa * r_mid, cz + hz),
                (cx + ca * r_in, cy + sa * r_in, cz),
                (cx + ca * r_mid, cy + sa * r_mid, cz - hz),
            ])
        self.add_loft(rings, u_rect, cap_bottom=True, cap_top=True, cap_bottom_uv=cap_uv, cap_top_uv=cap_uv)

    def export_dict(self) -> dict:
        """Export to GeckoLib poly_mesh dict, reversing triangle winding for X-mirror."""
        flat_pos = [round(c, 5) for p in self.positions for c in p]
        flat_norm = [round((-n[0] if k == 0 else n[k]), 5) for n in self.normals for k in range(3)]
        flat_uv = [round(c, 3) for uv in self.uvs for c in uv]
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


def oval_oct_ring(rx: float, rz: float, y: float, cx: float = 0.0, cz: float = 0.0, chamfer: float = 0.44) -> List[Tuple[float, float, float]]:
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


def hex_collar_ring(rx: float, rz: float, y: float, bevel_x: float = 0.56) -> List[Tuple[float, float, float]]:
    pts = [
        (-rx, 0.0),
        (-rx * bevel_x, -rz),
        (rx * bevel_x, -rz),
        (rx, 0.0),
        (rx * bevel_x, rz),
        (-rx * bevel_x, rz),
    ]
    return [(px, y, pz) for px, pz in pts]


# ---------------------------------------------------------------------------
# Hilt Atlas UV layout (256x256):
#   [4,4 -> 124,104]    : Dark forged armor / crossguard body metal
#   [132,4 -> 252,104]  : Leather/silk diamond-stitched greatsword grip wrap
#   [4,112 -> 124,188]  : Gold/Silver solar trim plates & bevel edges
#   [132,112 -> 252,188]: Obsidian/Violet lunar crescent metal & quillon sheen
#   [4,196 -> 92,252]   : Bright specular metallic chamfer strip
#   [100,196 -> 176,252]: Central Sun-Disc / Eclipse Medallion core jewel
#   [184,196 -> 252,252]: Dark recessed fuller / socket cavity
# ---------------------------------------------------------------------------

UV_ARMOR = (6.0, 6.0, 122.0, 102.0)
UV_GRIP = (134.0, 6.0, 250.0, 102.0)
UV_SOLAR = (6.0, 114.0, 122.0, 186.0)
UV_LUNAR = (134.0, 114.0, 250.0, 186.0)
UV_TRIM = (6.0, 198.0, 90.0, 250.0)
UV_SUN_GEM = (102.0, 198.0, 174.0, 250.0)
UV_CAVITY = (186.0, 198.0, 250.0, 250.0)


def build_hilt() -> PolyMeshBuilder:
    m = PolyMeshBuilder()

    # 1. Sculpted faceted pommel spear finial + eclipse ring cradle (y = -0.35 -> 1.85)
    m.add_loft([
        oval_oct_ring(0.10, 0.08, -0.35, chamfer=0.45),
        oval_oct_ring(0.54, 0.40, 0.18, chamfer=0.44),
        oval_oct_ring(0.96, 0.68, 0.68, chamfer=0.42),
        oval_oct_ring(1.06, 0.72, 1.05, chamfer=0.40),
        oval_oct_ring(0.76, 0.56, 1.50, chamfer=0.44),
        oval_oct_ring(0.62, 0.46, 1.82, chamfer=0.46),
    ], UV_ARMOR, cap_bottom=True, cap_top=False, cap_bottom_uv=UV_TRIM)

    # Pommel sun-gem collar
    m.add_loft([
        oval_oct_ring(1.09, 0.74, 0.76, chamfer=0.42),
        oval_oct_ring(1.14, 0.78, 0.90, chamfer=0.42),
        oval_oct_ring(1.09, 0.74, 1.04, chamfer=0.42),
    ], UV_SUN_GEM, cap_bottom=False, cap_top=False)

    # Small sculpted pommel trim flare
    m.add_loft([
        oval_oct_ring(0.84, 0.60, 1.38, chamfer=0.44),
        oval_oct_ring(0.92, 0.64, 1.50, chamfer=0.44),
        oval_oct_ring(0.66, 0.48, 1.72, chamfer=0.44),
    ], UV_SOLAR, cap_bottom=False, cap_top=False)

    # 2. Long tapered greatsword grip with 6 ergonomic palm ribs (y = 1.75 -> 6.45)
    grip_rings = []
    y0, y1 = 1.75, 6.45
    n_ribs = 6
    steps = n_ribs * 3 + 1
    for i in range(steps):
        t = i / (steps - 1)
        y = y0 + (y1 - y0) * t
        swell = 1.0 + 0.10 * math.sin(t * math.pi)
        waist = 1.0 - 0.06 * math.cos(t * 2.0 * math.pi)
        phase = i % 3
        rib = 1.05 if phase == 1 else (0.93 if phase == 2 else 0.99)
        rx = 0.62 * swell * waist * rib
        rz = 0.46 * swell * waist * rib
        grip_rings.append(oval_oct_ring(rx, rz, y, chamfer=0.48))
    m.add_loft(grip_rings, UV_GRIP, cap_bottom=False, cap_top=False)

    # Center grip ring band (gold/silver regal divider at y = 3.92 -> 4.28)
    m.add_loft([
        oval_oct_ring(0.72, 0.54, 3.88, chamfer=0.46),
        oval_oct_ring(0.80, 0.59, 4.08, chamfer=0.46),
        oval_oct_ring(0.72, 0.54, 4.28, chamfer=0.46),
    ], UV_TRIM, cap_bottom=False, cap_top=False)

    # 3. Upper ferrule / collar rising cleanly behind the Sun-Disc hub (no Z poke-through!)
    m.add_loft([
        oval_oct_ring(0.68, 0.48, 6.28, chamfer=0.46),
        oval_oct_ring(0.96, 0.58, 6.56, chamfer=0.44),
        oval_oct_ring(1.12, 0.58, 6.86, chamfer=0.44),
        oval_oct_ring(0.98, 0.52, 7.12, chamfer=0.44),
    ], UV_SOLAR, cap_bottom=True, cap_top=False, cap_bottom_uv=UV_CAVITY)

    # 4. Ornate central Sun-Disc crossguard hub (y = 7.65, radius 1.56!)
    m.add_disc_xy(0.0, 7.65, 0.0, radius_outer=1.60, half_thick=0.66, sides=12, u_rect=UV_SOLAR, edge_uv=UV_TRIM)
    # Recessed dark eclipse bezel ring framing the radiant core gem
    m.add_disc_xy(0.0, 7.65, 0.0, radius_outer=1.18, half_thick=0.73, sides=12, u_rect=UV_ARMOR, edge_uv=UV_TRIM)
    # Proud glowing solar-eclipse jewel lens on both Z faces
    m.add_disc_xy(0.0, 7.65, 0.0, radius_outer=0.80, half_thick=0.82, sides=12, u_rect=UV_SUN_GEM, edge_uv=UV_TRIM)

    # 5. Swept asymmetrical Solar-Lunar Crossguard Quillons:
    #    -X_b (internal +X_i = FORWARD!): heroic gilded SUN-WING primary blade quillon + upper sun ray!
    #    +X_b (internal -X_i = REAR): sculpted crescent-moon quillon seated solidly into the hub!
    sun_main = [
        [(-1.05, 7.30, -0.46), (-1.45, 7.30, 0.0), (-1.05, 7.30, 0.46), (-0.70, 7.30, 0.0)],
        [(-2.35, 7.56, -0.36), (-2.75, 7.68, 0.0), (-2.35, 7.56, 0.36), (-1.95, 7.82, 0.0)],
        [(-3.60, 8.26, -0.22), (-4.02, 8.50, 0.0), (-3.60, 8.26, 0.22), (-3.18, 8.62, 0.0)],
        [(-4.35, 9.48, -0.07), (-4.58, 9.78, 0.0), (-4.35, 9.48, 0.07), (-4.18, 9.60, 0.0)],
    ]
    m.add_loft(sun_main, UV_SOLAR, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)
    # Secondary swept solar ray spur springing cleanly from the main quillon root
    sun_spur = [
        [(-1.25, 7.95, -0.32), (-1.55, 7.95, 0.0), (-1.25, 7.95, 0.32), (-0.98, 7.95, 0.0)],
        [(-2.22, 8.68, -0.20), (-2.48, 8.76, 0.0), (-2.22, 8.68, 0.20), (-1.98, 8.88, 0.0)],
        [(-2.85, 9.68, -0.06), (-3.00, 9.86, 0.0), (-2.85, 9.68, 0.06), (-2.74, 9.76, 0.0)],
    ]
    m.add_loft(sun_spur, UV_SOLAR, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)
    # Lower solar anchor barb curving gently around the lower hub
    sun_lower = [
        [(-0.98, 7.12, -0.34), (-1.35, 7.12, 0.0), (-0.98, 7.12, 0.34), (-0.70, 7.12, 0.0)],
        [(-2.15, 6.72, -0.22), (-2.48, 6.72, 0.0), (-2.15, 6.72, 0.22), (-1.85, 6.86, 0.0)],
        [(-3.08, 7.04, -0.06), (-3.28, 7.22, 0.0), (-3.08, 7.04, 0.06), (-2.94, 7.12, 0.0)],
    ]
    m.add_loft(sun_lower, UV_SOLAR, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)

    # Rear (+X_b) sweeping lunar crescent-moon quillon seated solidly into the hub bezel
    m.add_crescent_xy(
        cx=1.72, cy=8.18, cz=0.0, r_mid=2.12, width_mid=0.76, thick_mid=0.50,
        start_deg=-108.0, end_deg=88.0, segs=16, u_rect=UV_LUNAR, cap_uv=UV_TRIM
    )
    # Inner lunar horn brace locking crescent solidly into hub
    moon_brace = [
        [(0.95, 7.36, -0.36), (0.65, 7.36, 0.0), (0.95, 7.36, 0.36), (1.30, 7.36, 0.0)],
        [(2.10, 7.52, -0.28), (1.82, 7.66, 0.0), (2.10, 7.52, 0.28), (2.42, 7.62, 0.0)],
        [(3.18, 8.05, -0.14), (2.98, 8.20, 0.0), (3.18, 8.05, 0.14), (3.38, 8.15, 0.0)],
    ]
    m.add_loft(moon_brace, UV_LUNAR, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)

    # Subtle ornamental sun-ray barbs flanking the crossguard downward (-Y)
    for sign_x, u_r in [(-1.0, UV_SOLAR), (1.0, UV_LUNAR)]:
        m.add_loft([
            [(sign_x * 1.05, 7.05, -0.24), (sign_x * 1.42, 7.05, 0.0), (sign_x * 1.05, 7.05, 0.24), (sign_x * 0.78, 7.05, 0.0)],
            [(sign_x * 1.56, 6.18, -0.14), (sign_x * 1.82, 6.14, 0.0), (sign_x * 1.56, 6.18, 0.14), (sign_x * 1.32, 6.26, 0.0)],
            [(sign_x * 1.82, 5.48, -0.04), (sign_x * 1.92, 5.38, 0.0), (sign_x * 1.82, 5.48, 0.04), (sign_x * 1.74, 5.56, 0.0)],
        ], u_r, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)

    # 6. Sleek tapered winged habaki / ricasso collar rising sharply into the blade (zero bulbous dome!)
    m.add_loft([
        hex_collar_ring(1.56, 0.56, 8.65, bevel_x=0.58),
        hex_collar_ring(1.66, 0.48, 9.25, bevel_x=0.52),
        hex_collar_ring(1.48, 0.42, 9.95, bevel_x=0.46),
        hex_collar_ring(1.18, 0.34, 10.65, bevel_x=0.40),
    ], UV_ARMOR, cap_bottom=False, cap_top=True, cap_top_uv=UV_CAVITY)

    # Twin sculpted V-wing cheek flanges embracing the blade base (-X solar gold, +X lunar obsidian-violet)
    for sign_x, u_r, y_tip in [(-1.0, UV_SOLAR, 11.75), (1.0, UV_LUNAR, 11.20)]:
        m.add_loft([
            [(sign_x * 1.32, 8.60, -0.32), (sign_x * 1.72, 8.60, 0.0), (sign_x * 1.32, 8.60, 0.32), (sign_x * 1.02, 8.60, 0.0)],
            [(sign_x * 1.62, 9.85, -0.22), (sign_x * 1.96, 9.90, 0.0), (sign_x * 1.62, 9.85, 0.22), (sign_x * 1.34, 9.85, 0.0)],
            [(sign_x * 1.34, y_tip, -0.05), (sign_x * 1.50, y_tip + 0.20, 0.0), (sign_x * 1.34, y_tip, 0.05), (sign_x * 1.22, y_tip, 0.0)],
        ], u_r, cap_bottom=True, cap_top=True, cap_top_uv=UV_TRIM)

    return m


# ---------------------------------------------------------------------------
# Blade geometry — iconic broad double-edged greatsword with sculpted FULLER!
# Cross-section: 8-point double-edged diamond with recessed central fuller groove
#   0: Front/Solar cutting edge (-X_b -> internal +X_i = FORWARD!)
#   1: Front solar bevel ridge (+Z)
#   2: Fuller recessed valley (+Z)
#   3: Rear lunar bevel ridge (+Z)
#   4: Back/Lunar cutting edge (+X_b -> internal -X_i = REAR)
#   5: Rear lunar bevel ridge (-Z)
#   6: Fuller recessed valley (-Z)
#   7: Front solar bevel ridge (-Z)
# ---------------------------------------------------------------------------

def blade_dims(t: float, aura: bool = False) -> Tuple[float, float, float, float, float, float]:
    """Return (y, x_center, w_front, w_back, hz_ridge, hz_fuller) for station t in [0, 1]."""
    if aura:
        y = 9.05 + (33.15 - 9.05) * t
        ramp = min(1.0, t / 0.10) ** 0.72
        wrap = 0.98 + 0.34 * math.sin(min(1.0, t * 1.04) * math.pi) * ramp
    else:
        y = 8.95 + (32.40 - 8.95) * t
        wrap = 1.0

    # Gentle forward-leaning regal saber sweep near upper third (mostly straight heroic greatsword!)
    x_center = 0.38 * (t ** 2.4)

    # Heroic greatsword silhouette: strong ricasso waist flare, proud broad belly, sharp needle tip
    flare = 1.0 + 0.22 * math.exp(-((t - 0.11) / 0.12) ** 2)
    belly = 1.0 + 0.16 * math.exp(-((t - 0.56) / 0.26) ** 2)
    if t < 0.72:
        taper = 1.0 - 0.20 * (t / 0.72) ** 1.25
    else:
        u = (t - 0.72) / 0.28
        taper = 0.80 * (1.0 - u ** 1.52)

    w_front = 1.48 * flare * belly * taper * wrap
    w_back = 1.32 * flare * belly * taper * wrap

    hz_ridge = 0.42 * (1.0 - 0.54 * t) * (1.0 - max(0.0, (t - 0.74) / 0.26) ** 1.45)
    # Recessed sculpted fuller runs along t in [0.06, 0.72], smoothly blending into diamond ridge toward tip
    fuller_env = math.sin(max(0.0, min(1.0, (t - 0.04) / 0.68)) * math.pi) ** 0.65 if t < 0.72 else 0.0
    if aura:
        tip_env = 1.0 - max(0.0, (t - 0.72) / 0.28) ** 1.35
        hz_ridge = hz_ridge * (1.12 + 0.44 * min(1.0, t / 0.12)) + 0.06 * tip_env * min(1.0, t / 0.12)
        hz_fuller = hz_ridge * 0.96
    else:
        hz_fuller = max(0.03, hz_ridge * (1.0 - 0.46 * fuller_env))

    return y, x_center, max(0.0, w_front), max(0.0, w_back), max(0.0, hz_ridge), max(0.0, hz_fuller)


def build_blade(aura: bool = False) -> PolyMeshBuilder:
    m = PolyMeshBuilder()
    n_seg = 30
    ts = [i / n_seg for i in range(n_seg)]
    rings: List[List[Tuple[float, float, float]]] = []

    for t in ts:
        y, xc, wf, wb, hzr, hzf = blade_dims(t, aura=aura)
        x_f_ridge = xc - wf * 0.36
        x_b_ridge = xc + wb * 0.36
        rings.append([
            (xc - wf, y, 0.0),         # 0: Front solar cutting edge (-X_b)
            (x_f_ridge, y, hzr),       # 1: Front ridge +Z
            (xc, y, hzf),              # 2: Fuller center +Z
            (x_b_ridge, y, hzr),       # 3: Back ridge +Z
            (xc + wb, y, 0.0),         # 4: Back lunar cutting edge (+X_b)
            (x_b_ridge, y, -hzr),      # 5: Back ridge -Z
            (xc, y, -hzf),             # 6: Fuller center -Z
            (x_f_ridge, y, -hzr),      # 7: Front ridge -Z
        ])

    y_tip, x_tip, _, _, _, _ = blade_dims(1.0, aura=aura)
    tip = (x_tip, y_tip, 0.0)

    # Bilateral UV mapping across 256x256 blade/aura texture:
    #   U = 0.02 (front solar edge) -> 0.50 (central fuller groove) -> 0.98 (back lunar edge)
    #   V = 0.98 (base at crossguard) -> 0.02 (razor needle tip)
    margin = 4.0
    span = TEX_SIZE - 2.0 * margin
    u_stations = [0.02, 0.28, 0.50, 0.72, 0.98, 0.72, 0.50, 0.28]
    u_px = [margin + span * u for u in u_stations]

    for i in range(n_seg - 1):
        r0, r1 = rings[i], rings[i + 1]
        va = margin + span * (1.0 - ts[i])
        vb = margin + span * (1.0 - ts[i + 1])
        c0 = np.mean(np.asarray(r0), axis=0)
        c1 = np.mean(np.asarray(r1), axis=0)
        center = 0.5 * (c0 + c1)
        for j in range(8):
            jn = (j + 1) % 8
            p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
            q_mid = 0.25 * (np.asarray(p0) + np.asarray(p1) + np.asarray(p2) + np.asarray(p3))
            m.add_quad(p0, p1, p2, p3, (u_px[j], va), (u_px[jn], va), (u_px[jn], vb), (u_px[j], vb), q_mid - center)

    # Tip fan converging cleanly to one razor tip
    rl = rings[-1]
    va = margin + span * (1.0 - ts[-1])
    vb = margin
    cl = np.mean(np.asarray(rl), axis=0)
    for j in range(8):
        jn = (j + 1) % 8
        um = 0.5 * (u_px[j] + u_px[jn])
        t_mid = (np.asarray(rl[j]) + np.asarray(rl[jn]) + np.asarray(tip)) / 3.0
        m.add_tri(rl[j], rl[jn], tip, (u_px[j], va), (u_px[jn], va), (um, vb), t_mid - cl)

    # Solid base cap tucked cleanly inside ricasso
    rb = rings[0]
    cb = tuple(np.mean(np.asarray(rb), axis=0))
    vb_cap = margin + span * 0.99
    for j in range(8):
        jn = (j + 1) % 8
        m.add_tri(cb, rb[jn], rb[j], (margin + span * 0.50, vb_cap), (u_px[jn], vb_cap), (u_px[j], vb_cap), np.array([0.0, -1.0, 0.0]))

    return m


# ---------------------------------------------------------------------------
# CROWN_RING bone — ornate eclipsed halo ring framing the crossguard (Stage II/III!)
# Rendered additively by EclipseBladeItemRenderer so Stage I stays sleek & grounded,
# Stage II reveals a subtle glowing crescent halo, and Stage III crowns the blade!
# ---------------------------------------------------------------------------

def build_crown_ring() -> PolyMeshBuilder:
    m = PolyMeshBuilder()
    cx, cy, cz = 0.0, 7.65, 0.0
    r_in, r_out = 2.65, 3.22
    segs = 28
    # Flat double-sided thin beveled ring lying slightly offset in XY plane
    for i in range(segs):
        a0 = 2.0 * math.pi * i / segs
        a1 = 2.0 * math.pi * (i + 1) / segs
        c0, s0 = math.cos(a0), math.sin(a0)
        c1, s1 = math.cos(a1), math.sin(a1)
        u0 = (i / segs) * (TEX_SIZE - 4) + 2
        u1 = ((i + 1) / segs) * (TEX_SIZE - 4) + 2
        for sign_z in (-1.0, 1.0):
            z = sign_z * 0.14
            p0 = (cx + c0 * r_in, cy + s0 * r_in, z)
            p1 = (cx + c0 * r_out, cy + s0 * r_out, z)
            p2 = (cx + c1 * r_out, cy + s1 * r_out, z)
            p3 = (cx + c1 * r_in, cy + s1 * r_in, z)
            m.add_quad(p0, p1, p2, p3, (u0, 240.0), (u0, 16.0), (u1, 16.0), (u1, 240.0), np.array([0.0, 0.0, sign_z]))
    return m


# ---------------------------------------------------------------------------
# Procedural 256x256 Textures (Solar / Lunar / Balanced + Crown Ring)
# ---------------------------------------------------------------------------

def generate_hilt_texture(mode: str) -> Image.Image:
    """mode in {'solar', 'lunar', 'balanced'}"""
    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.float32)
    img[:, :, 3] = 255.0
    yy, xx = np.mgrid[0:TEX_SIZE, 0:TEX_SIZE].astype(np.float32)
    rng = np.random.default_rng({"solar": 201, "lunar": 307, "balanced": 509}[mode])

    grain = rng.normal(0.0, 1.0, (TEX_SIZE, 20)).astype(np.float32)
    grain = np.asarray(
        Image.fromarray(((grain - grain.min()) / (np.ptp(grain) + 1e-6) * 255).astype(np.uint8)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR),
        dtype=np.float32,
    ) / 255.0 - 0.5

    def fill(rect, arr):
        x0, y0, x1, y1 = int(rect[0]) - 2, int(rect[1]) - 2, int(rect[2]) + 2, int(rect[3]) + 2
        img[y0:y1, x0:x1, :3] = np.clip(arr[y0:y1, x0:x1], 0.0, 255.0)

    if mode == "solar":
        # Faithful to original Eclipse Blade: dark obsidian grip + gold sun-wing left + violet lunar accents right!
        armor = np.array([32.0, 28.0, 38.0])
        grip_a = np.array([22.0, 18.0, 26.0])
        grip_b = np.array([62.0, 50.0, 60.0])
        solar = np.array([242.0, 192.0, 62.0])
        lunar = np.array([98.0, 52.0, 146.0])
        trim = np.array([232.0, 212.0, 178.0])
        gem_edge = np.array([255.0, 182.0, 42.0])
        gem_core = np.array([255.0, 246.0, 198.0])
    elif mode == "lunar":
        # Faithful to original Eclipse Blade: still keeps gold sun-wing left & balanced split medallion!
        armor = np.array([22.0, 20.0, 32.0])
        grip_a = np.array([14.0, 12.0, 22.0])
        grip_b = np.array([48.0, 32.0, 74.0])
        solar = np.array([212.0, 162.0, 62.0])
        lunar = np.array([104.0, 46.0, 168.0])
        trim = np.array([196.0, 180.0, 222.0])
        gem_edge = np.array([162.0, 56.0, 255.0])
        gem_core = np.array([244.0, 226.0, 255.0])
    else:  # balanced dual-tone eclipse — true heir to original eclipse_blade.png
        armor = np.array([26.0, 24.0, 36.0])
        grip_a = np.array([18.0, 15.0, 26.0])
        grip_b = np.array([58.0, 42.0, 78.0])
        solar = np.array([232.0, 180.0, 56.0])
        lunar = np.array([94.0, 48.0, 152.0])
        trim = np.array([218.0, 204.0, 208.0])
        gem_edge = np.array([164.0, 68.0, 250.0])
        gem_core = np.array([255.0, 232.0, 148.0])

    img[:, :, :3] = armor * 0.65

    # Armor plates
    u_a = (xx - UV_ARMOR[0]) / (UV_ARMOR[2] - UV_ARMOR[0])
    v_a = (yy - UV_ARMOR[1]) / (UV_ARMOR[3] - UV_ARMOR[1])
    arm = armor[None, None, :] * (0.95 + 0.28 * np.exp(-((u_a - 0.35) / 0.25) ** 2) + 0.20 * grain)[:, :, None]
    arm[(u_a < 0.08) | (u_a > 0.92) | (v_a < 0.08) | (v_a > 0.92)] = trim * 0.90
    fill(UV_ARMOR, arm)

    # Diamond-cord greatsword grip wrap
    u_g = (xx - UV_GRIP[0]) / (UV_GRIP[2] - UV_GRIP[0])
    v_g = (yy - UV_GRIP[1]) / (UV_GRIP[3] - UV_GRIP[1])
    d1 = np.abs(np.sin((u_g * 4.0 + v_g * 6.0) * math.pi))
    d2 = np.abs(np.sin((u_g * 4.0 - v_g * 6.0) * math.pi))
    cord = np.clip((np.minimum(d1, d2) - 0.14) / 0.22, 0.0, 1.0)
    rib = 0.5 + 0.5 * np.sin(v_g * 12.0 * math.pi)
    mix = np.clip(0.10 + 0.58 * rib * cord + 0.16 * cord, 0.0, 1.0)
    grip = grip_a[None, None, :] * (1.0 - mix[:, :, None]) + grip_b[None, None, :] * mix[:, :, None]
    sheen = np.exp(-((np.minimum(d1, d2) - 0.22) / 0.06) ** 2) * (0.20 * rib)
    grip += (trim - grip) * sheen[:, :, None]
    fill(UV_GRIP, grip)

    # Solar metal region
    u_s = (xx - UV_SOLAR[0]) / (UV_SOLAR[2] - UV_SOLAR[0])
    v_s = (yy - UV_SOLAR[1]) / (UV_SOLAR[3] - UV_SOLAR[1])
    sol = solar[None, None, :] * (0.86 + 0.34 * np.exp(-((v_s - 0.34) / 0.24) ** 2) + 0.18 * grain)[:, :, None]
    sol[(v_s < 0.09) | (v_s > 0.91)] = trim
    fill(UV_SOLAR, sol)

    # Lunar metal region
    u_l = (xx - UV_LUNAR[0]) / (UV_LUNAR[2] - UV_LUNAR[0])
    v_l = (yy - UV_LUNAR[1]) / (UV_LUNAR[3] - UV_LUNAR[1])
    lun = lunar[None, None, :] * (0.84 + 0.36 * np.exp(-((u_l - 0.5) / 0.26) ** 2) + 0.18 * grain)[:, :, None]
    lun[(v_l < 0.09) | (v_l > 0.91)] = trim * 0.85
    fill(UV_LUNAR, lun)

    # Specular trim strip
    v_t = (yy - UV_TRIM[1]) / (UV_TRIM[3] - UV_TRIM[1])
    trm = trim[None, None, :] * (0.82 + 0.32 * np.exp(-((v_t - 0.38) / 0.24) ** 2) + 0.12 * grain)[:, :, None]
    fill(UV_TRIM, trm)

    # Sun-Eclipse medallion jewel
    u_j = (xx - UV_SUN_GEM[0]) / (UV_SUN_GEM[2] - UV_SUN_GEM[0])
    v_j = (yy - UV_SUN_GEM[1]) / (UV_SUN_GEM[3] - UV_SUN_GEM[1])
    rad = np.sqrt(((u_j - 0.5) / 0.48) ** 2 + ((v_j - 0.5) / 0.48) ** 2)
    f_j = np.clip(1.0 - rad, 0.0, 1.0) ** 0.85
    gem = gem_edge[None, None, :] * (1.0 - f_j[:, :, None]) + gem_core[None, None, :] * f_j[:, :, None]
    # Iconic dark obsidian inner moon disc inside the sun-ring medallion across ALL modes!
    ec_rad = np.sqrt(((u_j - 0.54) / 0.24) ** 2 + ((v_j - 0.50) / 0.24) ** 2)
    ec_mask = np.clip((0.92 - ec_rad) / 0.18, 0.0, 1.0)
    disc_dark = {"solar": 0.72, "lunar": 0.90, "balanced": 0.86}[mode]
    gem = gem * (1.0 - disc_dark * ec_mask[:, :, None]) + np.array([14.0, 8.0, 26.0]) * (disc_dark * ec_mask[:, :, None])
    gem[rad > 0.90] = trim * 0.78
    fill(UV_SUN_GEM, gem)

    # Dark cavity
    cav = armor[None, None, :] * (0.30 + 0.14 * np.sin((yy / 4.0) * math.pi))[:, :, None]
    fill(UV_CAVITY, cav)

    return Image.fromarray(np.clip(img, 0.0, 255.0).astype(np.uint8), mode="RGBA")


def generate_blade_texture(mode: str, aura: bool) -> Image.Image:
    """u=0 front solar edge, u=0.50 central fuller groove, u=1.0 back lunar edge. v=0 tip, v=1 base."""
    yy, xx = np.mgrid[0:TEX_SIZE, 0:TEX_SIZE].astype(np.float32)
    u = xx / (TEX_SIZE - 1.0)
    v = yy / (TEX_SIZE - 1.0)

    rng = np.random.default_rng(hash((mode, aura)) & 0xFFFF)
    low = rng.random((22, 64), dtype=np.float32)
    streaks = np.asarray(
        Image.fromarray((low * 255).astype(np.uint8)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR),
        dtype=np.float32,
    ) / 255.0
    streak_mod = 0.88 + 0.24 * streaks

    d_front = u
    d_back = 1.0 - u
    d_fuller = np.abs(u - 0.50)
    base_glow = np.exp(-((1.0 - v) / 0.15) ** 2)
    tip_glow = np.exp(-(v / 0.11) ** 2)
    rune_wave = (np.sin(v * 34.0 * math.pi) * 0.5 + 0.5) * np.exp(-(d_fuller / 0.065) ** 2.2) * (v > 0.24) * (v < 0.86)

    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.float32)

    if not aura:
        # ALL THREE MODES preserve the original Eclipse Blade's unmistakable DARK + LIGHT + BALANCE soul:
        #   - u near 0 (front edge): moonlit pale silver-lavender / solar-gold LIGHT edge
        #   - u near 0.5 (spine): alternating radiant GOLD & VIOLET eclipsed rune-core (inspired by original!)
        #   - u near 1 (back edge): deep abyssal OBSIDIAN-BLACK DARK steel rimmed with violet
        # Active stance (SOLAR/LUNAR) shifts the glow balance ~70/30 without ever erasing the other half!
        light_bias = {"solar": 1.18, "balanced": 1.00, "lunar": 0.80}[mode]
        dark_bias = {"solar": 0.80, "balanced": 1.00, "lunar": 1.22}[mode]

        obsidian = np.array([16.0, 12.0, 26.0])
        dark_steel = np.array([42.0, 32.0, 56.0])
        moon_silver = np.array([224.0, 210.0, 242.0]) if mode != "solar" else np.array([252.0, 232.0, 174.0])
        gold_spine = np.array([246.0, 194.0, 48.0])
        violet_spine = np.array([154.0, 48.0, 244.0])
        tip_light = np.array([244.0, 232.0, 255.0]) if mode == "lunar" else np.array([255.0, 246.0, 224.0])

        # Base split steel: pale silver-lavender steel on light half (u<0.46), obsidian black on dark half (u>0.54)
        half_mix = np.clip((u - 0.44) / 0.14, 0.0, 1.0)
        core_tex = np.clip((streaks - 0.35) * 0.85, 0.0, 0.48)
        dark_side = obsidian[None, None, :] * (1.0 - core_tex[:, :, None]) + dark_steel[None, None, :] * core_tex[:, :, None]
        light_mid = np.array([118.0, 102.0, 138.0]) if mode != "solar" else np.array([156.0, 132.0, 96.0])
        light_side = light_mid[None, None, :] * (1.0 - 0.55 * streaks[:, :, None]) + moon_silver[None, None, :] * (0.55 * streaks[:, :, None])
        col = light_side * (1.0 - half_mix[:, :, None]) + dark_side * half_mix[:, :, None]

        # Crisp bright LIGHT bevel along the front edge (u near 0)
        front_edge = np.clip(np.exp(-(d_front / (0.20 * light_bias)) ** 1.9), 0.0, 1.0)
        front_hot = np.clip(np.exp(-(d_front / 0.068) ** 2.2), 0.0, 1.0)
        edge_tint = np.array([255.0, 218.0, 112.0]) if mode == "solar" else np.array([224.0, 206.0, 248.0])
        col = col * (1.0 - 0.82 * front_edge[:, :, None]) + edge_tint[None, None, :] * (0.82 * front_edge[:, :, None])
        col = col * (1.0 - 0.72 * front_hot[:, :, None]) + tip_light[None, None, :] * (0.72 * front_hot[:, :, None])

        # Deep obsidian void edge with subtle violet glint along the back edge (u near 1)
        back_void = np.clip(np.exp(-(d_back / (0.26 * dark_bias)) ** 1.5), 0.0, 1.0)
        back_rim = np.clip(np.exp(-(d_back / 0.055) ** 2.4), 0.0, 1.0)
        col = col * (1.0 - 0.78 * back_void[:, :, None]) + np.array([12.0, 8.0, 22.0])[None, None, :] * (0.78 * back_void[:, :, None])
        col = col * (1.0 - 0.58 * back_rim[:, :, None]) + (violet_spine * 0.92)[None, None, :] * (0.58 * back_rim[:, :, None])

        # ICONIC alternating GOLD & VIOLET Eclipse spine (directly inspired by original eclipse_blade.png!)
        spine_env = np.exp(-(np.abs(u - 0.50) / 0.072) ** 2.0) * np.clip((v - 0.03) / 0.05, 0.0, 1.0) * np.clip((0.97 - v) / 0.04, 0.0, 1.0)
        checker_phase = np.sin(v * 24.0 * math.pi)
        gold_seg = np.clip(0.5 + 0.5 * checker_phase, 0.0, 1.0) * light_bias
        viol_seg = np.clip(0.5 - 0.5 * checker_phase, 0.0, 1.0) * dark_bias
        seg_sum = np.maximum(1e-4, gold_seg + viol_seg)
        spine_col = (gold_spine[None, None, :] * gold_seg[:, :, None] + violet_spine[None, None, :] * viol_seg[:, :, None]) / seg_sum[:, :, None]
        # Crisp dark bezel framing the central rune spine so every diamond pops like pixel-art
        spine_frame = np.exp(-(np.abs(np.abs(u - 0.50) - 0.095) / 0.025) ** 2.0)
        col *= (1.0 - 0.55 * spine_frame[:, :, None])
        col = col * (1.0 - 0.92 * spine_env[:, :, None]) + spine_col * (0.92 * spine_env[:, :, None])

        # Subtle bright diamond highlight near tip
        tip_w = np.clip(tip_glow * 0.78, 0.0, 1.0)
        col = col * (1.0 - tip_w[:, :, None]) + tip_light[None, None, :] * tip_w[:, :, None]

        img[:, :, :3] = col
        img[:, :, 3] = 255.0
    else:
        edge_env = np.clip(u / 0.07, 0.0, 1.0) ** 0.7 * np.clip((1.0 - u) / 0.07, 0.0, 1.0) ** 0.7
        v_env = np.clip(v / 0.07, 0.0, 1.0) ** 0.7 * np.clip((1.0 - v) / 0.07, 0.0, 1.0)
        front_halo = np.exp(-(np.abs(u - 0.11) / 0.16) ** 1.7)
        back_halo = np.exp(-(np.abs(u - 0.89) / 0.16) ** 1.7)

        # Keep center hollow in ALL modes so the dark/light/spine duality stays razor crisp!
        gold_c = np.array([255.0, 198.0, 56.0])
        viol_c = np.array([158.0, 54.0, 255.0])
        if mode == "solar":
            intensity = np.clip(0.95 * front_halo + 0.58 * back_halo, 0.0, 1.0) * streak_mod
            alpha = np.clip(intensity * 0.58 * v_env * edge_env, 0.0, 0.60)
            blend_b = np.clip((u - 0.50) / 0.30, 0.0, 1.0)
        elif mode == "lunar":
            intensity = np.clip(0.58 * front_halo + 0.95 * back_halo, 0.0, 1.0) * streak_mod
            alpha = np.clip(intensity * 0.62 * v_env * edge_env, 0.0, 0.64)
            blend_b = np.clip((u - 0.22) / 0.30, 0.0, 1.0)
        else:
            intensity = np.clip(0.84 * front_halo + 0.84 * back_halo, 0.0, 1.0) * streak_mod
            alpha = np.clip(intensity * 0.56 * v_env * edge_env, 0.0, 0.58)
            blend_b = np.clip((u - 0.35) / 0.30, 0.0, 1.0)
        col = gold_c[None, None, :] * (1.0 - blend_b[:, :, None]) + viol_c[None, None, :] * blend_b[:, :, None]

        img[:, :, :3] = col
        img[:, :, 3] = alpha * 255.0

    return Image.fromarray(np.clip(img, 0.0, 255.0).astype(np.uint8), mode="RGBA")


def generate_crown_texture(mode: str = "balanced") -> Image.Image:
    """Eclipsed halo ring texture per visual state (solar gold / lunar violet / balanced dual-tone)."""
    yy, xx = np.mgrid[0:TEX_SIZE, 0:TEX_SIZE].astype(np.float32)
    u = xx / (TEX_SIZE - 1.0)
    v = yy / (TEX_SIZE - 1.0)

    # Radial feather across ring width (v=0 outer, v=1 inner) — clamp >= 0 to prevent NaN power!
    rad_env = np.maximum(0.0, np.sin(v * math.pi)) ** 1.3
    wave = 0.5 + 0.5 * np.sin(u * 2.0 * math.pi)
    if mode == "solar":
        col_a = np.array([255.0, 224.0, 108.0])
        col_b = np.array([255.0, 152.0, 28.0])
    elif mode == "lunar":
        col_a = np.array([224.0, 184.0, 255.0])
        col_b = np.array([138.0, 42.0, 245.0])
    else:
        col_a = np.array([255.0, 214.0, 86.0])
        col_b = np.array([172.0, 74.0, 255.0])
    col = col_a[None, None, :] * wave[:, :, None] + col_b[None, None, :] * (1.0 - wave[:, :, None])
    ticks = 0.72 + 0.28 * (np.cos(u * 24.0 * math.pi) * 0.5 + 0.5)
    alpha = np.clip(rad_env * ticks * 0.85, 0.0, 0.90)

    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.float32)
    img[:, :, :3] = col
    img[:, :, 3] = alpha * 255.0
    return Image.fromarray(np.clip(img, 0.0, 255.0).astype(np.uint8), mode="RGBA")


# ---------------------------------------------------------------------------
# Display Transform Calculator (exact MC ItemTransform.apply + GeoItemRenderer)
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


def compute_display_transforms(meshes: List[PolyMeshBuilder]) -> dict:
    geo_offset = np.array([0.0, 0.01, 0.0], dtype=np.float64)
    pts_all = []
    for mb in meshes:
        for (x, y, z) in mb.positions:
            pts_all.append(np.array([-x / 16.0, y / 16.0, z / 16.0]) + geo_offset)
    pts_arr = np.asarray(pts_all, dtype=np.float64)

    def clean_zero(val: float) -> float:
        r = round(float(val), 3)
        return 0.0 if r == 0.0 else r

    def center_tf(rot, scale, target=np.zeros(3)):
        R = _rot_xyz(*rot)
        pts_rs = (pts_arr @ R.T) * scale
        c_rs = 0.5 * (pts_rs.min(axis=0) + pts_rs.max(axis=0))
        t = (target - c_rs) * 16.0
        return {
            "rotation": [round(float(v), 3) for v in rot],
            "translation": [clean_zero(v) for v in t],
            "scale": [round(float(scale), 4)] * 3,
        }, pts_rs + t / 16.0

    def grip_tf(rot, scale, grip_y_bedrock, target_grip):
        R = _rot_xyz(*rot)
        grip_local = np.array([0.0, grip_y_bedrock / 16.0, 0.0]) + geo_offset
        g_rs = (R @ grip_local) * scale
        t = (np.asarray(target_grip, dtype=np.float64) - g_rs) * 16.0
        return {
            "rotation": [round(float(v), 3) for v in rot],
            "translation": [clean_zero(v) for v in t],
            "scale": [round(float(scale), 4)] * 3,
        }, (pts_arr @ R.T) * scale + t / 16.0

    def fit_scale(rot, half_box=0.43):
        R = _rot_xyz(*rot)
        p = pts_arr @ R.T
        ext = p.max(axis=0) - p.min(axis=0)
        return half_box * 2.0 / max(ext[0], ext[1], 1e-6)

    gui_rot = [0.0, 0.0, -45.0]
    gui_scale = min(0.56, fit_scale(gui_rot, half_box=0.43))
    gui_tf, gui_pts = center_tf(gui_rot, gui_scale)

    fixed_rot = [0.0, 0.0, -45.0]
    fixed_scale = min(0.54, fit_scale(fixed_rot, half_box=0.42))
    fixed_tf, fixed_pts = center_tf(fixed_rot, fixed_scale)

    ground_rot = [0.0, 0.0, -24.0]
    ground_scale = 0.39
    Rg = _rot_xyz(*ground_rot)
    gp = (pts_arr @ Rg.T) * ground_scale
    gmin, gmax = gp.min(axis=0), gp.max(axis=0)
    gt = np.array([-0.5 * (gmin[0] + gmax[0]), 0.08 - gmin[1], -0.5 * (gmin[2] + gmax[2])]) * 16.0
    ground_tf = {
        "rotation": ground_rot,
        "translation": [clean_zero(v) for v in gt],
        "scale": [round(ground_scale, 4)] * 3,
    }
    ground_pts = gp + gt / 16.0

    # Hand grip sits at y = 4.08 Bedrock units (right across the central grip band!)
    # Ry(+90) maps internal +X (-X_b solar front edge & sun quillon!) to -Z (FORWARD!).
    tp_r_tf, tp_pts = grip_tf([0.0, 90.0, -14.0], 0.64, 4.08, (0.0, -0.02, 0.06))
    tp_l_tf = {
        "rotation": [0.0, -90.0, 14.0],
        "translation": [clean_zero(-tp_r_tf["translation"][0]), tp_r_tf["translation"][1], tp_r_tf["translation"][2]],
        "scale": list(tp_r_tf["scale"]),
    }

    # Tilt 1P slightly (72 deg instead of flat 90) so the broad Dark/Spine/Light face shines in hand!
    fp_r_tf, fp_pts = grip_tf([0.0, 72.0, -14.0], 0.50, 4.08, (0.09, -0.02, -0.04))
    fp_l_tf = {
        "rotation": [0.0, -72.0, 14.0],
        "translation": [clean_zero(-fp_r_tf["translation"][0]), fp_r_tf["translation"][1], fp_r_tf["translation"][2]],
        "scale": list(fp_r_tf["scale"]),
    }

    head_tf, _ = center_tf([0.0, 0.0, -45.0], 0.50, target=np.array([0.0, 0.55, 0.0]))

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

    # Verify orientation invariants mathematically
    def xform(pt_b, tf):
        p = np.array([-pt_b[0] / 16.0, pt_b[1] / 16.0, pt_b[2] / 16.0]) + geo_offset
        return (_rot_xyz(*tf["rotation"]) @ p) * np.asarray(tf["scale"]) + np.asarray(tf["translation"]) / 16.0

    print("=== ECLIPSE BLADE ORIENTATION CHECK (forward = -Z) ===")
    for name, tf in [("1P_right", fp_r_tf), ("3P_right", tp_r_tf)]:
        sun_quillon = xform((-4.58, 9.78, 0.0), tf)
        moon_quillon = xform((3.84, 8.18, 0.0), tf)
        front_edge = xform((-1.48, 20.0, 0.0), tf)
        back_edge = xform((1.32, 20.0, 0.0), tf)
        grip = xform((0.0, 4.08, 0.0), tf)
        tip = xform((0.38, 32.40, 0.0), tf)
        print(f"  {name:8s}: sun_quillon.z={sun_quillon[2]:+.4f} moon_quillon.z={moon_quillon[2]:+.4f} "
              f"front_edge.z={front_edge[2]:+.4f} back_edge.z={back_edge[2]:+.4f} "
              f"tip.y={tip[1]:+.3f} grip.y={grip[1]:+.3f} tip.z={tip[2]:+.3f}")
        assert sun_quillon[2] < 0.0 and sun_quillon[2] < moon_quillon[2], f"{name}: sun quillon must face forward!"
        assert front_edge[2] < back_edge[2], f"{name}: solar front edge must be forward of lunar back edge!"
        assert tip[1] > grip[1] and tip[2] < grip[2], f"{name}: tip must sweep up and forward!"

    print("=== GUI / FIXED / GROUND BOUNDS (slot01 in [0..1]) ===")
    for name, pts in [("gui", gui_pts), ("fixed", fixed_pts), ("ground", ground_pts), ("3P_right", tp_pts), ("1P_right", fp_pts)]:
        lo, hi = pts.min(axis=0), pts.max(axis=0)
        print(f"  {name:10s}: x=[{lo[0]:+.3f},{hi[0]:+.3f}] y=[{lo[1]:+.3f},{hi[1]:+.3f}] z=[{lo[2]:+.3f},{hi[2]:+.3f}]")
        if name in ("gui", "fixed"):
            assert lo[0] >= -0.495 and hi[0] <= 0.495 and lo[1] >= -0.495 and hi[1] <= 0.495, f"{name} overflows slot!"

    return display


# ---------------------------------------------------------------------------
# Software Z-Buffer Preview Renderer
# ---------------------------------------------------------------------------

def render_preview(
    geo_dict: dict,
    tex_hilt: np.ndarray,
    tex_blade: np.ndarray,
    tex_aura: np.ndarray,
    tex_crown: np.ndarray,
    width: int,
    height: int,
    yaw_deg: float,
    pitch_deg: float,
    zoom_y_range: Tuple[float, float] = (-1.6, 34.6),
    show_crown: bool = True,
    title: str = "",
) -> Image.Image:
    bg = np.zeros((height, width, 3), dtype=np.float32)
    yy = np.linspace(0.0, 1.0, height, dtype=np.float32)[:, None]
    bg[:, :, 0] = 16.0 * (0.8 + 0.45 * (1.0 - yy))
    bg[:, :, 1] = 16.0 * (0.8 + 0.45 * (1.0 - yy))
    bg[:, :, 2] = 28.0 * (0.8 + 0.55 * (1.0 - yy))
    z_buf = np.full((height, width), -1e9, dtype=np.float32)

    R = _rot_xyz(pitch_deg, yaw_deg, 0.0)
    light_dir = np.array([0.45, 0.55, 0.70], dtype=np.float64)
    light_dir /= np.linalg.norm(light_dir)

    y_lo, y_hi = zoom_y_range
    scale = (height * 0.88) / (y_hi - y_lo)
    cx_s = width * 0.5
    cy_m = 0.5 * (y_lo + y_hi)

    def draw_bone(name: str, tex: np.ndarray, unlit: bool, additive: bool, cull: bool, alpha_mult: float = 0.85):
        bone = next(b for b in geo_dict["minecraft:geometry"][0]["bones"] if b["name"] == name)
        pm = bone["poly_mesh"]
        pos = np.asarray(pm["positions"], dtype=np.float64).reshape(-1, 3)
        pos_i = pos.copy()
        pos_i[:, 0] = -pos_i[:, 0]
        uvs = np.asarray(pm["uvs"], dtype=np.float64).reshape(-1, 2)
        th, tw = tex.shape[0], tex.shape[1]
        for tri in pm["polys"]:
            p0 = R @ (pos_i[tri[0][0]] - np.array([0.0, cy_m, 0.0]))
            p1 = R @ (pos_i[tri[1][0]] - np.array([0.0, cy_m, 0.0]))
            p2 = R @ (pos_i[tri[2][0]] - np.array([0.0, cy_m, 0.0]))
            n = np.cross(p1 - p0, p2 - p0)
            ln = np.linalg.norm(n)
            if ln < 1e-10:
                continue
            n /= ln
            if cull and n[2] < -0.05:
                continue
            sx0, sy0 = cx_s + p0[0] * scale, height * 0.5 - p0[1] * scale
            sx1, sy1 = cx_s + p1[0] * scale, height * 0.5 - p1[1] * scale
            sx2, sy2 = cx_s + p2[0] * scale, height * 0.5 - p2[1] * scale
            minx, maxx = max(0, int(math.floor(min(sx0, sx1, sx2)))), min(width - 1, int(math.ceil(max(sx0, sx1, sx2))))
            miny, maxy = max(0, int(math.floor(min(sy0, sy1, sy2)))), min(height - 1, int(math.ceil(max(sy0, sy1, sy2))))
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
            zb_s = z_buf[miny:maxy + 1, minx:maxx + 1]
            mask = inside & (pz >= zb_s)
            if not mask.any():
                continue
            uv0, uv1, uv2 = uvs[tri[0][2]], uvs[tri[1][2]], uvs[tri[2][2]]
            uu = np.clip((w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]).astype(np.int32), 0, tw - 1)
            vv = np.clip((w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]).astype(np.int32), 0, th - 1)
            samp = tex[vv, uu].astype(np.float32)
            if unlit:
                rgb = samp[:, :, :3]
            else:
                ndotl = max(0.0, float(np.dot(n, light_dir)))
                spec = max(0.0, float(np.dot(n, np.array([0.2, 0.3, 0.93])))) ** 18 * 48.0
                rgb = np.clip(samp[:, :, :3] * (0.38 + 0.72 * ndotl) + spec, 0.0, 255.0)
            cb_s = bg[miny:maxy + 1, minx:maxx + 1]
            if additive:
                a = (samp[:, :, 3] / 255.0) * alpha_mult
                m = mask & (a > 0.01)
                if m.any():
                    cb_s[m] = np.clip(cb_s[m] + rgb[m] * a[m, None], 0.0, 255.0)
            else:
                m = mask & ((samp[:, :, 3] / 255.0) > 0.5)
                if m.any():
                    cb_s[m] = rgb[m]
                    zb_s[m] = pz[m]

    draw_bone("HILT", tex_hilt, unlit=False, additive=False, cull=True)
    draw_bone("BLADE_CORE", tex_blade, unlit=True, additive=False, cull=True)
    draw_bone("BLADE_AURA", tex_aura, unlit=True, additive=True, cull=False, alpha_mult=0.82)
    if show_crown:
        draw_bone("CROWN_RING", tex_crown, unlit=True, additive=True, cull=False, alpha_mult=0.88)

    im = Image.fromarray(np.clip(bg, 0, 255).astype(np.uint8), mode="RGB")
    if title:
        ImageDraw.Draw(im).text((12, 10), title, fill=(230, 230, 245))
    return im


def render_gui_slot(geo_dict: dict, display: dict, tex_hilt, tex_blade, tex_aura, tex_crown, title: str) -> Image.Image:
    tf = display["gui"]
    bg = np.full((480, 480, 3), (24, 24, 34), dtype=np.float32)
    zb = np.full((480, 480), -1e9, dtype=np.float32)
    R = _rot_xyz(*tf["rotation"])
    t = np.asarray(tf["translation"], dtype=np.float64) / 16.0
    s = tf["scale"][0]
    px_per_block = 360.0
    cx, cy = 240.0, 240.0
    light_dir = np.array([0.45, 0.55, 0.70])
    light_dir /= np.linalg.norm(light_dir)

    for bname, tex, unlit, additive, cull in [
        ("HILT", tex_hilt, False, False, True),
        ("BLADE_CORE", tex_blade, True, False, True),
        ("BLADE_AURA", tex_aura, True, True, False),
        ("CROWN_RING", tex_crown, True, True, False),
    ]:
        bone = next(b for b in geo_dict["minecraft:geometry"][0]["bones"] if b["name"] == bname)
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
            minx, maxx = max(0, int(math.floor(min(sx0, sx1, sx2)))), min(479, int(math.ceil(max(sx0, sx1, sx2))))
            miny, maxy = max(0, int(math.floor(min(sy0, sy1, sy2)))), min(479, int(math.ceil(max(sy0, sy1, sy2))))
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
            rgb = samp[:, :, :3] if unlit else np.clip(samp[:, :, :3] * (0.38 + 0.72 * max(0.0, float(np.dot(n, light_dir)))), 0.0, 255.0)
            cbs = bg[miny:maxy + 1, minx:maxx + 1]
            if additive:
                a = (samp[:, :, 3] / 255.0) * 0.82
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
    dr.rectangle([cx - 180, cy - 180, cx + 180, cy + 180], outline=(120, 130, 175), width=2)
    dr.text((12, 10), title, fill=(230, 230, 245))
    return im


def main() -> None:
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    GEO_OUT.parent.mkdir(parents=True, exist_ok=True)
    ANIM_OUT.parent.mkdir(parents=True, exist_ok=True)
    ITEM_MODEL_ECLIPSE.parent.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)

    hilt = build_hilt()
    blade_core = build_blade(aura=False)
    blade_aura = build_blade(aura=True)
    crown = build_crown_ring()

    print(f"HILT:       {len(hilt.positions):4d} verts, {len(hilt.tris):4d} tris")
    print(f"BLADE_CORE: {len(blade_core.positions):4d} verts, {len(blade_core.tris):4d} tris")
    print(f"BLADE_AURA: {len(blade_aura.positions):4d} verts, {len(blade_aura.tris):4d} tris")
    print(f"CROWN_RING: {len(crown.positions):4d} verts, {len(crown.tris):4d} tris")
    print(f"TOTAL:      {len(hilt.tris) + len(blade_core.tris) + len(blade_aura.tris) + len(crown.tris)} tris")

    geo_dict = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.eclipse_blade",
                    "texture_width": TEX_SIZE,
                    "texture_height": TEX_SIZE,
                    "visible_bounds_width": 3.0,
                    "visible_bounds_height": 3.5,
                    "visible_bounds_offset": [0, 1.5, 0],
                },
                "bones": [
                    {"name": "HILT", "pivot": [0, 0, 0], "poly_mesh": hilt.export_dict()},
                    {"name": "BLADE_CORE", "pivot": [0, 0, 0], "poly_mesh": blade_core.export_dict()},
                    {"name": "BLADE_AURA", "pivot": [0, 0, 0], "poly_mesh": blade_aura.export_dict()},
                    {"name": "CROWN_RING", "pivot": [0, 0, 0], "poly_mesh": crown.export_dict()},
                ],
            }
        ],
    }
    GEO_OUT.write_text(json.dumps(geo_dict, separators=(",", ":")), encoding="utf-8")
    print(f"Wrote {GEO_OUT} ({GEO_OUT.stat().st_size:,} bytes)")

    ANIM_OUT.write_text(json.dumps({"format_version": "1.8.0", "animations": {}}, indent=2) + "\n", encoding="utf-8")

    # Generate 12 crisp 256x256 RGBA textures
    textures = {}
    crowns = {}
    for mode in ("solar", "lunar", "balanced"):
        h = generate_hilt_texture(mode)
        b = generate_blade_texture(mode, aura=False)
        a = generate_blade_texture(mode, aura=True)
        c = generate_crown_texture(mode)
        h.save(TEX_DIR / f"eclipse_hilt_{mode}.png")
        b.save(TEX_DIR / f"eclipse_blade_{mode}.png")
        a.save(TEX_DIR / f"eclipse_aura_{mode}.png")
        c.save(TEX_DIR / ("eclipse_crown.png" if mode == "balanced" else f"eclipse_crown_{mode}.png"))
        textures[mode] = (np.asarray(h), np.asarray(b), np.asarray(a))
        crowns[mode] = np.asarray(c)
        print(f"Wrote solar/lunar/balanced set + crown: {mode}")

    # Compute display transforms
    display = compute_display_transforms([hilt, blade_core, blade_aura, crown])
    eclipse_model = {"parent": "builtin/entity", "display": display}
    ITEM_MODEL_ECLIPSE.write_text(json.dumps(eclipse_model, indent=2) + "\n", encoding="utf-8")
    # Preserve textures.layer0 on duality:models/item/eclipse_blade.json so EclipseBladeResourceWiringTest stays green!
    duality_model = {
        "parent": "builtin/entity",
        "textures": {
            "particle": "duality:item/eclipse_blade",
            "layer0": "duality:item/eclipse_blade",
        },
        "display": display,
    }
    ITEM_MODEL_DUALITY.write_text(json.dumps(duality_model, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {ITEM_MODEL_ECLIPSE} and {ITEM_MODEL_DUALITY}")

    # Render previews from exported JSON
    reloaded = json.loads(GEO_OUT.read_text(encoding="utf-8"))
    views_3q = []
    for mode in ("solar", "lunar", "balanced"):
        h, b, a = textures[mode]
        views_3q.append(render_preview(reloaded, h, b, a, crowns[mode], 460, 740, 26.0, -10.0, show_crown=True, title=f"{mode.upper()} 3/4 (STG III)"))
    trio = Image.new("RGB", (460 * 3, 740))
    for i, im in enumerate(views_3q):
        trio.paste(im, (i * 460, 0))
    trio.save(PREVIEW_DIR / "eclipse_trio_3q.png")

    # GUI slot trio
    gui_strip = Image.new("RGB", (480 * 3, 480))
    for i, mode in enumerate(("solar", "lunar", "balanced")):
        h, b, a = textures[mode]
        gui_strip.paste(render_gui_slot(reloaded, display, h, b, a, crowns[mode], f"GUI {mode.upper()} [0..1]"), (i * 480, 0))
    gui_strip.save(PREVIEW_DIR / "eclipse_gui_compare.png")

    # Hilt + crossguard closeup (front & slight 3Q)
    closeup = Image.new("RGB", (520 * 3, 620))
    for i, mode in enumerate(("solar", "lunar", "balanced")):
        h, b, a = textures[mode]
        closeup.paste(render_preview(reloaded, h, b, a, crowns[mode], 520, 620, 20.0, -6.0, zoom_y_range=(-1.0, 14.5), show_crown=True, title=f"HILT {mode.upper()}"), (i * 520, 0))
    closeup.save(PREVIEW_DIR / "eclipse_hilt_closeup.png")

    # Side profile check (verifying diamond fuller cross-section & slimness!)
    h, b, a = textures["balanced"]
    fs = Image.new("RGB", (920, 740))
    fs.paste(render_preview(reloaded, h, b, a, crowns["balanced"], 460, 740, 0.0, 0.0, title="BALANCED FRONT"), (0, 0))
    fs.paste(render_preview(reloaded, h, b, a, crowns["balanced"], 460, 740, 90.0, 0.0, title="BALANCED SIDE"), (460, 0))
    fs.save(PREVIEW_DIR / "eclipse_front_side.png")

    print(f"Saved preview PNGs to {PREVIEW_DIR}")


if __name__ == "__main__":
    main()
