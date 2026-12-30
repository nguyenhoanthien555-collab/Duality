#!/usr/bin/env python3
"""Generate 10 sculpted AAA 3D Primordial Trident GeckoLib poly_mesh models (master + 9 aspects).

Strictly obeys every contract pinned by TridentGeoModelFactory, TridentMeshQuads,
TridentAssetIntegrityTest, TridentModelSafetyTest, and TridentWholeThrowTest:
- format_version "1.12.0", texture_width 512, texture_height 512
- exact 11-bone rig & parent chain, zero rest rotations, pivots on all 11 bones
- ROOT and PRONG_C are control bones (no poly_mesh); the other 9 carry triangular poly_mesh
- flat positions/normals/uvs, normalized_uvs = false, polys = [[p, n, uv], ...]
- winding oriented outward in X-mirrored internal GeckoLib space (-x/16, y/16, z/16)
- bounds: width <= 12 px (0.75b), length 16..35 px (1.0..2.2b), depth <= 8 px (0.5b), minY >= -1 px
- total triangles: 550..960 (inside 100..1200 budget)

Clean NON-OVERLAPPING 512x512 UV islands (shared with tools/textures/redesign_tridents.py):
  SHAFT       : U=[4..250],   V=[4..124]
  POMMEL      : U=[260..508], V=[4..124]
  HEAD        : U=[4..250],   V=[132..252]
  PRONG_L / R : U=[260..508], V=[132..252]
  CORE        : U=[4..250],   V=[260..380]
  SIDE TIPS   : U=[260..508], V=[260..380]
  CENTER TIP  : U=[260..508], V=[388..508]
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

Vec3 = Tuple[float, float, float]
Vec2 = Tuple[float, float]

REPO = Path(__file__).resolve().parents[2]
GEO_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality_trident" / "geo" / "entity"

UV_ISLANDS: Dict[str, Tuple[float, float, float, float]] = {
    "SHAFT": (4.0, 4.0, 250.0, 124.0),
    "POMMEL": (260.0, 4.0, 508.0, 124.0),
    "HEAD": (4.0, 132.0, 250.0, 252.0),
    "PRONG": (260.0, 132.0, 508.0, 252.0),
    "CORE": (4.0, 260.0, 250.0, 380.0),
    "SIDE_TIP": (260.0, 260.0, 508.0, 380.0),
    "CENTER_TIP": (260.0, 388.0, 508.0, 508.0),
}

ASPECTS = ["master", "water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind"]


def v_add(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def v_sub(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def v_scale(a: Vec3, s: float) -> Vec3:
    return (a[0] * s, a[1] * s, a[2] * s)


def v_cross(a: Vec3, b: Vec3) -> Vec3:
    return (
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )


def v_dot(a: Vec3, b: Vec3) -> float:
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def v_len(a: Vec3) -> float:
    return math.sqrt(v_dot(a, a))


def v_norm(a: Vec3) -> Vec3:
    l = v_len(a)
    if l < 1.0e-9:
        return (0.0, 1.0, 0.0)
    return (a[0] / l, a[1] / l, a[2] / l)


def map_uv(island: str, u_frac: float, v_frac: float) -> Vec2:
    u0, v0, u1, v1 = UV_ISLANDS[island]
    u = u0 + max(0.0, min(1.0, u_frac)) * (u1 - u0)
    v = v0 + max(0.0, min(1.0, v_frac)) * (v1 - v0)
    return (round(u, 3), round(v, 3))


class MeshBuilder:
    """Collects flat Bedrock poly_mesh arrays with outward winding in X-mirrored internal space."""

    def __init__(self, island: str):
        self.island = island
        self.positions: List[float] = []
        self.normals: List[float] = []
        self.uvs: List[float] = []
        self.polys: List[List[List[int]]] = []
        self._pos_cache: Dict[Tuple[int, int, int], int] = {}

    def _add_pos(self, p: Vec3) -> int:
        key = (round(p[0] * 10000), round(p[1] * 10000), round(p[2] * 10000))
        idx = self._pos_cache.get(key)
        if idx is None:
            idx = len(self.positions) // 3
            self.positions.extend([round(p[0], 4), round(p[1], 4), round(p[2], 4)])
            self._pos_cache[key] = idx
        return idx

    def _add_uv(self, uv: Vec2) -> int:
        idx = len(self.uvs) // 2
        self.uvs.extend([round(uv[0], 3), round(uv[1], 3)])
        return idx

    def _add_norm(self, n: Vec3) -> int:
        idx = len(self.normals) // 3
        n = v_norm(n)
        self.normals.extend([round(n[0], 4), round(n[1], 4), round(n[2], 4)])
        return idx

    def add_tri(self, p0: Vec3, p1: Vec3, p2: Vec3, uv0: Vec2, uv1: Vec2, uv2: Vec2,
                outward_hint: Vec3 | None = None) -> None:
        # Compute geometric normal in Bedrock space
        e1 = v_sub(p1, p0)
        e2 = v_sub(p2, p0)
        n_bed = v_cross(e1, e2)
        if v_len(n_bed) < 1.0e-7:
            return
        if outward_hint is not None and v_dot(n_bed, outward_hint) < 0.0:
            p1, p2 = p2, p1
            uv1, uv2 = uv2, uv1
            n_bed = v_scale(n_bed, -1.0)
        # TridentMeshQuads negates X, which mirrors winding — reverse once here so rendered normal is outward.
        n_int = (-n_bed[0], n_bed[1], n_bed[2])
        i0, i1, i2 = self._add_pos(p0), self._add_pos(p2), self._add_pos(p1)
        u0, u1, u2 = self._add_uv(uv0), self._add_uv(uv2), self._add_uv(uv1)
        ni = self._add_norm(n_int)
        self.polys.append([[i0, ni, u0], [i1, ni, u1], [i2, ni, u2]])

    def add_quad(self, p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3,
                 uv0: Vec2, uv1: Vec2, uv2: Vec2, uv3: Vec2,
                 outward_hint: Vec3 | None = None) -> None:
        self.add_tri(p0, p1, p2, uv0, uv1, uv2, outward_hint)
        self.add_tri(p0, p2, p3, uv0, uv2, uv3, outward_hint)

    def add_loft(self, rings: Sequence[Sequence[Vec3]],
                 v_coords: Sequence[float] | None = None,
                 u_range: Tuple[float, float] = (0.0, 1.0),
                 v_range: Tuple[float, float] = (0.0, 1.0),
                 cap_start: bool = True,
                 cap_end: bool = True,
                 closed_u: bool = True,
                 mirror_x: bool = False) -> None:
        """Loft a tube/blade through cross-section rings with consistent outward normals."""
        n_rings = len(rings)
        if n_rings < 2:
            return
        n_pts = len(rings[0])
        if v_coords is None:
            v_coords = [i / (n_rings - 1) for i in range(n_rings)]
        u0, u1 = u_range
        v0, v1 = v_range

        def xf(p: Vec3) -> Vec3:
            return (-p[0], p[1], p[2]) if mirror_x else p

        rings_x = [[xf(p) for p in r] for r in rings]
        centers = [
            (sum(p[0] for p in r) / n_pts, sum(p[1] for p in r) / n_pts, sum(p[2] for p in r) / n_pts)
            for r in rings_x
        ]

        seg_count = n_pts if closed_u else n_pts - 1
        for ri in range(n_rings - 1):
            r0 = rings_x[ri]
            r1 = rings_x[ri + 1]
            c_mid = v_scale(v_add(centers[ri], centers[ri + 1]), 0.5)
            vf0 = v0 + v_coords[ri] * (v1 - v0)
            vf1 = v0 + v_coords[ri + 1] * (v1 - v0)
            for j in range(seg_count):
                jn = (j + 1) % n_pts
                uf0 = u0 + (j / seg_count) * (u1 - u0)
                uf1 = u0 + ((j + 1) / seg_count) * (u1 - u0)
                p00, p01 = r0[j], r0[jn]
                p11, p10 = r1[jn], r1[j]
                quad_center = (
                    (p00[0] + p01[0] + p11[0] + p10[0]) * 0.25,
                    (p00[1] + p01[1] + p11[1] + p10[1]) * 0.25,
                    (p00[2] + p01[2] + p11[2] + p10[2]) * 0.25,
                )
                hint = v_sub(quad_center, c_mid)
                self.add_quad(
                    p00, p01, p11, p10,
                    map_uv(self.island, uf0, vf0),
                    map_uv(self.island, uf1, vf0),
                    map_uv(self.island, uf1, vf1),
                    map_uv(self.island, uf0, vf1),
                    outward_hint=hint,
                )

        if cap_start and n_pts >= 3:
            c0 = centers[0]
            axis = v_sub(c0, centers[1])
            vc = v0 + v_coords[0] * (v1 - v0)
            u_mid = (u0 + u1) * 0.5
            for j in range(n_pts):
                jn = (j + 1) % n_pts
                self.add_tri(
                    c0, rings_x[0][jn], rings_x[0][j],
                    map_uv(self.island, u_mid, vc),
                    map_uv(self.island, u0 + ((j + 1) / n_pts) * (u1 - u0), vc),
                    map_uv(self.island, u0 + (j / n_pts) * (u1 - u0), vc),
                    outward_hint=axis,
                )

        if cap_end and n_pts >= 3:
            ce = centers[-1]
            axis = v_sub(ce, centers[-2])
            vc = v0 + v_coords[-1] * (v1 - v0)
            u_mid = (u0 + u1) * 0.5
            for j in range(n_pts):
                jn = (j + 1) % n_pts
                self.add_tri(
                    ce, rings_x[-1][j], rings_x[-1][jn],
                    map_uv(self.island, u_mid, vc),
                    map_uv(self.island, u0 + (j / n_pts) * (u1 - u0), vc),
                    map_uv(self.island, u0 + ((j + 1) / n_pts) * (u1 - u0), vc),
                    outward_hint=axis,
                )

    def add_blade_along(self, pts: Sequence[Tuple[float, float, float, float, float]],
                        tip_point: Vec3 | None = None,
                        u_range: Tuple[float, float] = (0.0, 1.0),
                        v_range: Tuple[float, float] = (0.0, 1.0),
                        mirror_x: bool = False) -> None:
        """Build a 4-bevel diamond weapon blade sweeping along a 3D spine.

        pts entries: (x, y, z, width_in_plane, thickness_z)
        """
        n = len(pts)
        rings: List[List[Vec3]] = []
        v_coords: List[float] = []
        for i, (cx, cy, cz, w, th) in enumerate(pts):
            # Compute tangent in XY plane so width stays perpendicular to blade direction
            if i == 0:
                tx, ty = pts[1][0] - cx, pts[1][1] - cy
            elif i == n - 1:
                tx, ty = cx - pts[i - 1][0], cy - pts[i - 1][1]
            else:
                tx, ty = pts[i + 1][0] - pts[i - 1][0], pts[i + 1][1] - pts[i - 1][1]
            tl = math.hypot(tx, ty)
            if tl < 1.0e-6:
                nx, ny = 1.0, 0.0
            else:
                nx, ny = ty / tl, -tx / tl  # perpendicular in XY
            rings.append([
                (cx - nx * w, cy - ny * w, cz),          # outer/left razor edge
                (cx, cy, cz + th),                        # front bevel spine
                (cx + nx * w, cy + ny * w, cz),          # inner/right razor edge
                (cx, cy, cz - th),                        # back bevel spine
            ])
            v_coords.append(i / max(1, n - 1) if tip_point is None else (i / n) * 0.90)

        if tip_point is not None:
            self.add_loft(rings, v_coords=v_coords, u_range=u_range, v_range=(v_range[0], v_range[0] + 0.85 * (v_range[1] - v_range[0])),
                          cap_start=True, cap_end=False, closed_u=True, mirror_x=mirror_x)
            last = rings[-1]
            tip = (-tip_point[0], tip_point[1], tip_point[2]) if mirror_x else tip_point
            last_x = [(-p[0], p[1], p[2]) if mirror_x else p for p in last]
            c_last = (sum(p[0] for p in last_x) / 4, sum(p[1] for p in last_x) / 4, sum(p[2] for p in last_x) / 4)
            v_tip = v_range[1]
            v_base = v_range[0] + 0.85 * (v_range[1] - v_range[0])
            u0, u1 = u_range
            for j in range(4):
                jn = (j + 1) % 4
                tri_c = ((last_x[j][0] + last_x[jn][0] + tip[0]) / 3,
                         (last_x[j][1] + last_x[jn][1] + tip[1]) / 3,
                         (last_x[j][2] + last_x[jn][2] + tip[2]) / 3)
                hint = v_sub(tri_c, c_last)
                self.add_tri(
                    last_x[j], last_x[jn], tip,
                    map_uv(self.island, u0 + (j / 4) * (u1 - u0), v_base),
                    map_uv(self.island, u0 + ((j + 1) / 4) * (u1 - u0), v_base),
                    map_uv(self.island, (u0 + u1) * 0.5, v_tip),
                    outward_hint=hint,
                )
        else:
            self.add_loft(rings, v_coords=v_coords, u_range=u_range, v_range=v_range,
                          cap_start=True, cap_end=True, closed_u=True, mirror_x=mirror_x)

    def add_oct_ring(self, cy: float, rx: float, rz: float, sides: int = 8,
                     cx: float = 0.0, cz: float = 0.0, phase: float = 0.0) -> List[Vec3]:
        return [
            (
                cx + rx * math.cos(phase + math.tau * j / sides),
                cy,
                cz + rz * math.sin(phase + math.tau * j / sides),
            )
            for j in range(sides)
        ]

    def add_box(self, cx: float, cy: float, cz: float, hx: float, hy: float, hz: float,
                u_range: Tuple[float, float] = (0.0, 1.0),
                v_range: Tuple[float, float] = (0.0, 1.0),
                mirror_x: bool = False) -> None:
        r0 = [
            (cx - hx, cy - hy, cz - hz),
            (cx + hx, cy - hy, cz - hz),
            (cx + hx, cy - hy, cz + hz),
            (cx - hx, cy - hy, cz + hz),
        ]
        r1 = [(x, cy + hy, z) for x, _, z in r0]
        self.add_loft([r0, r1], u_range=u_range, v_range=v_range, mirror_x=mirror_x)

    def to_json(self) -> Dict:
        return {
            "normalized_uvs": False,
            "positions": self.positions,
            "normals": self.normals,
            "uvs": self.uvs,
            "polys": self.polys,
        }


# ---------------------------------------------------------------------------
# Shared sculpted parts (Shaft, Pommel, Core)
# ---------------------------------------------------------------------------

def build_shaft(aspect: str) -> MeshBuilder:
    m = MeshBuilder("SHAFT")
    # Profile: (y, radius_x, radius_z, sides) with decorative forged collars & grip taper
    if aspect == "earth":
        profile = [
            (1.6, 0.72, 0.62), (2.3, 0.88, 0.76), (3.0, 0.62, 0.56),
            (6.5, 0.68, 0.60), (7.2, 0.90, 0.78), (7.9, 0.66, 0.58),
            (12.2, 0.70, 0.62), (13.0, 0.94, 0.80), (13.8, 0.68, 0.60),
            (16.6, 0.84, 0.72), (18.2, 1.08, 0.90),
        ]
        sides = 6
    elif aspect in ("light", "wind"):
        profile = [
            (1.6, 0.44, 0.42), (2.3, 0.62, 0.56), (3.0, 0.46, 0.44),
            (6.8, 0.48, 0.46), (7.5, 0.66, 0.60), (8.2, 0.48, 0.46),
            (12.8, 0.50, 0.48), (13.5, 0.72, 0.62), (14.2, 0.52, 0.50),
            (16.8, 0.66, 0.58), (18.2, 0.88, 0.70),
        ]
        sides = 8
    elif aspect in ("fire", "darkness"):
        profile = [
            (1.6, 0.54, 0.48), (2.4, 0.78, 0.64), (3.1, 0.52, 0.48),
            (6.6, 0.58, 0.52), (7.3, 0.84, 0.66), (8.0, 0.54, 0.50),
            (12.4, 0.58, 0.52), (13.2, 0.88, 0.68), (14.0, 0.58, 0.52),
            (16.7, 0.78, 0.62), (18.2, 0.98, 0.74),
        ]
        sides = 6
    else:
        profile = [
            (1.6, 0.50, 0.48), (2.4, 0.72, 0.68), (3.1, 0.50, 0.48),
            (6.6, 0.54, 0.52), (7.3, 0.76, 0.72), (8.0, 0.52, 0.50),
            (12.4, 0.56, 0.54), (13.2, 0.82, 0.74), (14.0, 0.56, 0.54),
            (16.7, 0.72, 0.64), (18.2, 0.94, 0.78),
        ]
        sides = 6
    rings = [m.add_oct_ring(y, rx, rz, sides=sides, phase=math.pi / sides) for y, rx, rz in profile]
    m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.02, 0.98))
    return m


def build_pommel(aspect: str) -> MeshBuilder:
    m = MeshBuilder("POMMEL")
    if aspect == "water":
        # Nautilus spiral counterweight finned tip
        rings = [
            m.add_oct_ring(2.1, 0.78, 0.62, 8),
            m.add_oct_ring(1.5, 1.18, 0.86, 8),
            m.add_oct_ring(0.8, 0.92, 0.62, 8),
            m.add_oct_ring(0.2, 0.40, 0.28, 8),
            m.add_oct_ring(-0.4, 0.08, 0.08, 8),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
        for side in (-1, 1):
            m.add_blade_along([(side * 0.55, 1.5, 0.0, 0.22, 0.16), (side * 1.18, 0.9, 0.0, 0.28, 0.12)],
                              tip_point=(side * 0.85, 0.15, 0.0), u_range=(0.1, 0.45), v_range=(0.3, 0.9))
    elif aspect == "fire":
        # Jagged volcanic spike pommel with side ember talons
        rings = [
            m.add_oct_ring(2.1, 0.86, 0.70, 6),
            m.add_oct_ring(1.4, 1.25, 0.82, 6),
            m.add_oct_ring(0.6, 0.62, 0.44, 6),
            m.add_oct_ring(-0.55, 0.08, 0.08, 6),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
        for side in (-1, 1):
            m.add_blade_along([(side * 0.6, 1.6, 0.0, 0.24, 0.18), (side * 1.25, 1.1, 0.0, 0.26, 0.12)],
                              tip_point=(side * 1.05, 0.2, 0.0), u_range=(0.55, 0.95), v_range=(0.25, 0.9))
    elif aspect == "earth":
        # Heavy hammered tectonic counterweight block
        rings = [
            m.add_oct_ring(2.2, 0.92, 0.78, 8, phase=math.pi / 8),
            m.add_oct_ring(1.6, 1.38, 1.04, 8, phase=math.pi / 8),
            m.add_oct_ring(0.6, 1.22, 0.94, 8, phase=math.pi / 8),
            m.add_oct_ring(-0.15, 0.65, 0.50, 8, phase=math.pi / 8),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
    elif aspect == "lightning":
        # Forked capacitor prongs at butt
        rings = [
            m.add_oct_ring(2.0, 0.78, 0.68, 6),
            m.add_oct_ring(1.3, 1.10, 0.72, 6),
            m.add_oct_ring(0.4, 0.48, 0.36, 6),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
        for side in (-1, 1):
            m.add_blade_along([(side * 0.35, 0.7, 0.0, 0.18, 0.16), (side * 0.90, 0.2, 0.0, 0.14, 0.12)],
                              tip_point=(side * 0.55, -0.55, 0.0), u_range=(0.2, 0.8), v_range=(0.3, 0.95))
    elif aspect == "ice":
        # Sharp diamond frost prism
        rings = [
            m.add_oct_ring(2.1, 0.72, 0.64, 4, phase=math.pi / 4),
            m.add_oct_ring(1.25, 1.18, 0.92, 4, phase=math.pi / 4),
            m.add_oct_ring(0.35, 0.58, 0.46, 4, phase=math.pi / 4),
            m.add_oct_ring(-0.6, 0.06, 0.06, 4, phase=math.pi / 4),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
    elif aspect == "nature":
        # Seed-pod calyx with petal lugs
        rings = [
            m.add_oct_ring(2.1, 0.70, 0.70, 6),
            m.add_oct_ring(1.3, 1.16, 1.12, 6),
            m.add_oct_ring(0.45, 0.74, 0.70, 6),
            m.add_oct_ring(-0.4, 0.10, 0.10, 6),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
    elif aspect == "light":
        # Chalice sunburst finial
        rings = [
            m.add_oct_ring(2.1, 0.62, 0.62, 8),
            m.add_oct_ring(1.5, 1.24, 0.82, 8),
            m.add_oct_ring(0.85, 0.58, 0.44, 8),
            m.add_oct_ring(0.15, 0.84, 0.56, 8),
            m.add_oct_ring(-0.55, 0.08, 0.08, 8),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
    elif aspect == "darkness":
        # Wicked barbed abyssal spike + twin crescent claws
        rings = [
            m.add_oct_ring(2.1, 0.76, 0.62, 6),
            m.add_oct_ring(1.4, 1.08, 0.76, 6),
            m.add_oct_ring(0.4, 0.44, 0.30, 6),
            m.add_oct_ring(-0.65, 0.06, 0.06, 6),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
        for side in (-1, 1):
            m.add_blade_along([(side * 0.5, 1.35, 0.0, 0.22, 0.14), (side * 1.32, 0.8, 0.0, 0.20, 0.10)],
                              tip_point=(side * 0.82, -0.25, 0.0), u_range=(0.2, 0.8), v_range=(0.2, 0.9))
    elif aspect == "wind":
        # Streamlined falcon-vane tail stabilizer
        rings = [
            m.add_oct_ring(2.0, 0.56, 0.48, 6),
            m.add_oct_ring(1.2, 0.82, 0.56, 6),
            m.add_oct_ring(-0.5, 0.08, 0.08, 6),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
        for side in (-1, 1):
            m.add_blade_along([(side * 0.4, 1.55, 0.0, 0.18, 0.10), (side * 1.25, 0.65, 0.0, 0.22, 0.08)],
                              tip_point=(side * 1.05, -0.35, 0.0), u_range=(0.2, 0.8), v_range=(0.25, 0.95))
    else:
        rings = [
            m.add_oct_ring(2.1, 0.72, 0.66, 8),
            m.add_oct_ring(1.35, 1.18, 0.92, 8),
            m.add_oct_ring(0.5, 0.66, 0.52, 8),
            m.add_oct_ring(-0.45, 0.08, 0.08, 8),
        ]
        m.add_loft(rings, u_range=(0.05, 0.95), v_range=(0.05, 0.95))
    return m


def build_core(aspect: str) -> MeshBuilder:
    m = MeshBuilder("CORE")
    cy = 19.6
    # Sculpted jewel faceted crystal spinning around CORE pivot
    if aspect == "earth":
        rx, rz, hh = 1.22, 1.10, 1.38
        sides = 6
    elif aspect == "light":
        rx, rz, hh = 1.12, 0.96, 1.55
        sides = 8
    elif aspect == "darkness":
        rx, rz, hh = 1.08, 0.92, 1.48
        sides = 4
    elif aspect == "ice":
        rx, rz, hh = 1.06, 1.02, 1.62
        sides = 6
    elif aspect == "lightning":
        rx, rz, hh = 1.00, 0.96, 1.50
        sides = 4
    else:
        rx, rz, hh = 1.08, 0.98, 1.46
        sides = 8
    rings = [
        m.add_oct_ring(cy - hh, 0.08, 0.08, sides),
        m.add_oct_ring(cy - hh * 0.48, rx * 0.85, rz * 0.85, sides, phase=math.pi / sides),
        m.add_oct_ring(cy, rx, rz, sides),
        m.add_oct_ring(cy + hh * 0.48, rx * 0.85, rz * 0.85, sides, phase=math.pi / sides),
        m.add_oct_ring(cy + hh, 0.08, 0.08, sides),
    ]
    m.add_loft(rings, u_range=(0.08, 0.92), v_range=(0.08, 0.92))
    # Equatorial floating rune band around the core crystal
    band = [
        m.add_oct_ring(cy - 0.24, rx * 1.18, rz * 1.18, 8),
        m.add_oct_ring(cy + 0.24, rx * 1.18, rz * 1.18, 8),
    ]
    m.add_loft(band, u_range=(0.05, 0.95), v_range=(0.35, 0.65), cap_start=True, cap_end=True)
    return m


# ---------------------------------------------------------------------------
# Head crossguard + Central blade shaft + 3 sculpted prongs + 3 razor tips
# ---------------------------------------------------------------------------

def build_head_and_prongs(aspect: str) -> Tuple[MeshBuilder, MeshBuilder, MeshBuilder, MeshBuilder, MeshBuilder, MeshBuilder]:
    head = MeshBuilder("HEAD")
    pl = MeshBuilder("PRONG")
    pr = MeshBuilder("PRONG")
    plt = MeshBuilder("SIDE_TIP")
    prt = MeshBuilder("SIDE_TIP")
    pct = MeshBuilder("CENTER_TIP")

    # Helper to build symmetric side prongs + side tips cleanly
    def sym_blade(mb_l: MeshBuilder, mb_r: MeshBuilder, pts, tip_point=None,
                  u_range=(0.05, 0.95), v_range=(0.05, 0.95)):
        mb_l.add_blade_along(pts, tip_point=tip_point, u_range=u_range, v_range=v_range, mirror_x=True)
        mb_r.add_blade_along(pts, tip_point=tip_point, u_range=u_range, v_range=v_range, mirror_x=False)

    # Universal central base spine (lower blade inside HEAD)
    center_base_pts = {
        "master": [(0, 18.8, 0, 1.35, 0.62), (0, 20.6, 0, 0.95, 0.46), (0, 23.0, 0, 0.72, 0.36), (0, 25.1, 0, 0.62, 0.28)],
        "water": [(0, 18.8, 0, 1.48, 0.60), (0, 20.8, 0, 1.05, 0.44), (0, 23.2, 0, 0.80, 0.34), (0, 25.1, 0, 0.68, 0.26)],
        "fire": [(0, 18.8, 0, 1.62, 0.68), (0, 20.8, 0, 1.24, 0.50), (0, 23.0, 0, 0.82, 0.38), (0, 25.1, 0, 0.72, 0.28)],
        "earth": [(0, 18.8, 0, 1.85, 0.82), (0, 20.7, 0, 1.38, 0.62), (0, 23.0, 0, 1.06, 0.48), (0, 25.1, 0, 0.90, 0.40)],
        "lightning": [(0, 18.8, 0, 1.32, 0.56), (0, 20.6, 0, 0.82, 0.38), (0, 23.0, 0, 0.56, 0.28), (0, 25.1, 0, 0.48, 0.24)],
        "ice": [(0, 18.8, 0, 1.45, 0.62), (0, 20.7, 0, 0.98, 0.48), (0, 23.0, 0, 0.86, 0.38), (0, 25.1, 0, 0.62, 0.28)],
        "nature": [(0, 18.8, 0, 1.42, 0.58), (0, 20.8, 0, 0.96, 0.42), (0, 23.2, 0, 0.88, 0.34), (0, 25.1, 0, 0.66, 0.26)],
        "light": [(0, 18.8, 0, 1.56, 0.58), (0, 20.6, 0, 0.86, 0.40), (0, 23.0, 0, 0.60, 0.28), (0, 25.1, 0, 0.52, 0.24)],
        "darkness": [(0, 18.8, 0, 1.52, 0.60), (0, 20.8, 0, 1.04, 0.44), (0, 23.0, 0, 0.78, 0.34), (0, 25.1, 0, 0.68, 0.28)],
        "wind": [(0, 18.8, 0, 1.30, 0.52), (0, 20.6, 0, 0.78, 0.36), (0, 23.0, 0, 0.58, 0.26), (0, 25.1, 0, 0.48, 0.22)],
    }[aspect]
    head.add_blade_along(center_base_pts, u_range=(0.15, 0.85), v_range=(0.05, 0.95))

    # Sculpted crossguard shoulders flanking the core crystal
    if aspect == "water":
        # Crashing-wave arched guard + teardrop center spear + sweeping S-wave prongs
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.8, 18.6, 0, 0.45, 0.50), (s * 1.9, 19.3, 0, 0.55, 0.40), (s * 2.55, 20.2, 0, 0.36, 0.28)],
                tip_point=(s * 2.85, 21.1, 0), u_range=(0.05, 0.95), v_range=(0.2, 0.85),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.54, 0.34),
            (2.35, 20.5, 0.0, 0.74, 0.32),
            (3.15, 22.1, 0.0, 0.62, 0.28),
            (2.75, 23.9, 0.0, 0.52, 0.24),
        ])
        # Dorsal wave fin spur
        sym_blade(pl, pr, [
            (2.65, 21.4, 0.0, 0.30, 0.16),
            (3.65, 22.2, 0.0, 0.28, 0.12),
        ], tip_point=(4.15, 23.4, 0.0), u_range=(0.1, 0.8), v_range=(0.2, 0.9))
        sym_blade(plt, prt, [
            (2.75, 23.8, 0.0, 0.58, 0.24),
            (2.50, 25.0, 0.0, 0.44, 0.18),
        ], tip_point=(2.20, 26.8, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.96, 0.30),
            (0.0, 26.2, 0.0, 0.82, 0.24),
            (0.0, 27.6, 0.0, 0.42, 0.14),
        ], tip_point=(0.0, 29.0, 0.0))

    elif aspect == "fire":
        # Twin volcanic horn guard + broad serrated flame-tongue prongs + jagged magma lance
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.9, 18.4, 0, 0.62, 0.56), (s * 2.1, 19.2, 0, 0.68, 0.44), (s * 2.75, 20.5, 0, 0.42, 0.26)],
                tip_point=(s * 3.15, 21.8, 0), u_range=(0.05, 0.95), v_range=(0.15, 0.9),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.72, 0.36),
            (2.25, 20.7, 0.0, 0.92, 0.34),
            (3.45, 22.4, 0.0, 0.80, 0.28),
            (3.05, 24.0, 0.0, 0.64, 0.24),
        ])
        # Flame lick barb flaring out
        sym_blade(pl, pr, [
            (2.90, 21.8, 0.0, 0.40, 0.18),
            (3.95, 22.8, 0.0, 0.34, 0.12),
        ], tip_point=(4.35, 24.2, 0.0), u_range=(0.1, 0.9), v_range=(0.2, 0.95))
        sym_blade(plt, prt, [
            (3.05, 23.9, 0.0, 0.68, 0.24),
            (3.25, 25.2, 0.0, 0.48, 0.18),
        ], tip_point=(2.70, 27.1, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 1.12, 0.34),
            (0.0, 26.2, 0.0, 0.86, 0.26),
            (0.0, 27.7, 0.0, 0.48, 0.16),
        ], tip_point=(0.0, 29.2, 0.0))

    elif aspect == "earth":
        # Heavy tectonic anvil crossguard + chamfered monolith shoulder prongs + obelisk lance
        head.add_box(0.0, 19.0, 0.0, 2.55, 0.68, 0.72, u_range=(0.05, 0.95), v_range=(0.15, 0.85))
        for s in (-1, 1):
            head.add_box(s * 2.55, 19.4, 0.0, 0.56, 0.82, 0.58, u_range=(0.2, 0.8), v_range=(0.2, 0.8))
        sym_blade(pl, pr, [
            (1.65, 19.5, 0.0, 0.74, 0.52),
            (2.95, 20.6, 0.0, 0.86, 0.48),
            (3.25, 22.3, 0.0, 0.80, 0.44),
            (3.10, 23.9, 0.0, 0.72, 0.40),
        ])
        sym_blade(plt, prt, [
            (3.10, 23.8, 0.0, 0.78, 0.40),
            (3.05, 25.0, 0.0, 0.62, 0.32),
        ], tip_point=(2.85, 26.7, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 1.18, 0.44),
            (0.0, 26.6, 0.0, 0.98, 0.36),
            (0.0, 27.8, 0.0, 0.58, 0.22),
        ], tip_point=(0.0, 29.0, 0.0))

    elif aspect == "lightning":
        # Twin Tesla conductor bars + sharp zigzag thunderbolt side prongs + railgun needle lance
        head.add_box(0.0, 18.85, 0.0, 2.35, 0.28, 0.38, u_range=(0.05, 0.95), v_range=(0.2, 0.5))
        head.add_box(0.0, 21.10, 0.0, 1.65, 0.22, 0.32, u_range=(0.05, 0.95), v_range=(0.55, 0.85))
        sym_blade(pl, pr, [
            (1.15, 19.3, 0.0, 0.42, 0.26),
            (2.85, 20.4, 0.0, 0.46, 0.24),
            (1.85, 21.9, 0.0, 0.44, 0.22),
            (3.35, 23.4, 0.0, 0.42, 0.20),
        ])
        sym_blade(plt, prt, [
            (3.35, 23.3, 0.0, 0.48, 0.20),
            (2.65, 25.0, 0.0, 0.34, 0.16),
        ], tip_point=(3.45, 27.1, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.68, 0.24),
            (0.0, 26.8, 0.0, 0.46, 0.18),
            (0.0, 28.2, 0.0, 0.22, 0.10),
        ], tip_point=(0.0, 29.4, 0.0))

    elif aspect == "ice":
        # Star-crystal diamond guard + faceted icicle prongs + secondary diagonal crystal spurs
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.7, 18.9, 0, 0.50, 0.38), (s * 1.9, 18.4, 0, 0.36, 0.26)],
                tip_point=(s * 2.95, 17.8, 0), u_range=(0.1, 0.9), v_range=(0.2, 0.85),
            )
            head.add_blade_along(
                [(s * 0.7, 19.3, 0, 0.48, 0.36), (s * 1.8, 19.9, 0, 0.38, 0.24)],
                tip_point=(s * 2.75, 20.6, 0), u_range=(0.1, 0.9), v_range=(0.2, 0.85),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.54, 0.36),
            (2.45, 20.8, 0.0, 0.60, 0.34),
            (2.75, 22.8, 0.0, 0.52, 0.30),
            (2.55, 24.0, 0.0, 0.46, 0.26),
        ])
        sym_blade(pl, pr, [
            (2.35, 21.8, 0.0, 0.28, 0.18),
            (3.45, 22.7, 0.0, 0.24, 0.14),
        ], tip_point=(4.15, 23.6, 0.0), u_range=(0.2, 0.8), v_range=(0.2, 0.9))
        sym_blade(plt, prt, [
            (2.55, 23.9, 0.0, 0.54, 0.26),
            (2.55, 25.4, 0.0, 0.36, 0.18),
        ], tip_point=(2.50, 27.3, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.94, 0.34),
            (0.0, 26.5, 0.0, 0.66, 0.26),
            (0.0, 28.0, 0.0, 0.30, 0.14),
        ], tip_point=(0.0, 29.3, 0.0))

    elif aspect == "nature":
        # Blooming lotus-petal crossguard + graceful antler/thorn inward-curved prongs + leaf spear
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.75, 18.6, 0, 0.42, 0.34), (s * 2.0, 19.1, 0, 0.58, 0.26)],
                tip_point=(s * 2.75, 20.5, 0), u_range=(0.1, 0.9), v_range=(0.2, 0.9),
            )
        sym_blade(pl, pr, [
            (1.15, 19.4, 0.0, 0.42, 0.30),
            (2.75, 20.6, 0.0, 0.48, 0.28),
            (3.45, 22.3, 0.0, 0.44, 0.24),
            (2.90, 24.0, 0.0, 0.40, 0.22),
        ])
        # Antler branch tine
        sym_blade(pl, pr, [
            (3.15, 21.8, 0.0, 0.24, 0.16),
            (4.00, 22.8, 0.0, 0.20, 0.12),
        ], tip_point=(4.25, 24.3, 0.0), u_range=(0.2, 0.8), v_range=(0.2, 0.9))
        sym_blade(plt, prt, [
            (2.90, 23.9, 0.0, 0.46, 0.22),
            (2.15, 25.4, 0.0, 0.34, 0.16),
        ], tip_point=(1.55, 26.8, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 1.08, 0.28),
            (0.0, 26.2, 0.0, 0.92, 0.22),
            (0.0, 27.6, 0.0, 0.46, 0.14),
        ], tip_point=(0.0, 29.0, 0.0))

    elif aspect == "light":
        # Radiant sunburst halo crossguard + sweeping feathered angel-wing prongs + cathedral rapier
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.9, 18.8, 0, 0.56, 0.34), (s * 2.2, 19.6, 0, 0.68, 0.26)],
                tip_point=(s * 3.45, 20.8, 0), u_range=(0.05, 0.95), v_range=(0.15, 0.95),
            )
            head.add_blade_along(
                [(s * 0.85, 19.5, 0, 0.32, 0.24), (s * 1.9, 20.9, 0, 0.28, 0.18)],
                tip_point=(s * 2.55, 22.4, 0), u_range=(0.15, 0.85), v_range=(0.2, 0.9),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.58, 0.26),
            (2.75, 20.9, 0.0, 0.82, 0.24),
            (3.75, 22.6, 0.0, 0.72, 0.20),
            (3.15, 24.1, 0.0, 0.56, 0.18),
        ])
        sym_blade(plt, prt, [
            (3.15, 24.0, 0.0, 0.60, 0.18),
            (2.80, 25.5, 0.0, 0.42, 0.14),
        ], tip_point=(2.45, 27.3, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.78, 0.26),
            (0.0, 26.8, 0.0, 0.50, 0.18),
            (0.0, 28.3, 0.0, 0.24, 0.10),
        ], tip_point=(0.0, 29.4, 0.0))

    elif aspect == "darkness":
        # Wicked void-crown crossguard + inward-hooked abyssal scythe horns + barbed shadow lance
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 1.15, 18.5, 0, 0.42, 0.34), (s * 2.25, 18.0, 0, 0.44, 0.26)],
                tip_point=(s * 3.15, 17.3, 0), u_range=(0.05, 0.95), v_range=(0.2, 0.9),
            )
            head.add_blade_along(
                [(s * 1.15, 19.2, 0, 0.40, 0.30), (s * 2.15, 19.9, 0, 0.38, 0.22)],
                tip_point=(s * 2.85, 21.0, 0), u_range=(0.05, 0.95), v_range=(0.2, 0.9),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.58, 0.30),
            (3.05, 20.8, 0.0, 0.72, 0.26),
            (3.65, 22.7, 0.0, 0.64, 0.22),
            (2.90, 24.3, 0.0, 0.54, 0.20),
        ])
        sym_blade(plt, prt, [
            (2.90, 24.2, 0.0, 0.60, 0.20),
            (2.05, 25.5, 0.0, 0.46, 0.16),
        ], tip_point=(1.25, 26.6, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 1.06, 0.30),
            (0.0, 26.0, 0.0, 0.72, 0.24),
            (0.0, 27.6, 0.0, 0.44, 0.14),
        ], tip_point=(0.0, 29.2, 0.0))

    elif aspect == "wind":
        # Sleek swept-back falcon-wing airfoil prongs + feather notches + twin-fin guard
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.85, 18.8, 0, 0.38, 0.28), (s * 2.2, 18.2, 0, 0.42, 0.20)],
                tip_point=(s * 3.55, 17.6, 0), u_range=(0.05, 0.95), v_range=(0.15, 0.95),
            )
        sym_blade(pl, pr, [
            (1.10, 19.4, 0.0, 0.48, 0.24),
            (2.85, 20.5, 0.0, 0.68, 0.20),
            (3.95, 22.0, 0.0, 0.58, 0.16),
            (3.25, 23.8, 0.0, 0.46, 0.14),
        ])
        sym_blade(pl, pr, [
            (3.25, 21.4, 0.0, 0.28, 0.12),
            (4.15, 22.0, 0.0, 0.24, 0.10),
        ], tip_point=(4.55, 23.1, 0.0), u_range=(0.2, 0.9), v_range=(0.2, 0.9))
        sym_blade(plt, prt, [
            (3.25, 23.7, 0.0, 0.52, 0.14),
            (3.05, 25.3, 0.0, 0.36, 0.12),
        ], tip_point=(2.75, 27.4, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.72, 0.22),
            (0.0, 26.8, 0.0, 0.48, 0.16),
            (0.0, 28.3, 0.0, 0.24, 0.10),
        ], tip_point=(0.0, 29.4, 0.0))

    else:  # master
        for s in (-1, 1):
            head.add_blade_along(
                [(s * 0.9, 18.8, 0, 0.48, 0.40), (s * 2.1, 19.3, 0, 0.46, 0.32)],
                tip_point=(s * 2.9, 20.4, 0), u_range=(0.05, 0.95), v_range=(0.15, 0.9),
            )
        sym_blade(pl, pr, [
            (1.15, 19.5, 0.0, 0.54, 0.32),
            (2.45, 20.6, 0.0, 0.62, 0.28),
            (2.90, 22.3, 0.0, 0.56, 0.26),
            (2.70, 23.9, 0.0, 0.50, 0.22),
        ])
        sym_blade(plt, prt, [
            (2.70, 23.8, 0.0, 0.54, 0.22),
            (2.60, 25.1, 0.0, 0.38, 0.16),
        ], tip_point=(2.45, 26.9, 0.0))
        pct.add_blade_along([
            (0.0, 24.9, 0.0, 0.92, 0.30),
            (0.0, 26.4, 0.0, 0.68, 0.22),
            (0.0, 27.9, 0.0, 0.34, 0.14),
        ], tip_point=(0.0, 29.1, 0.0))

    return head, pl, pr, plt, prt, pct


def build_geo(aspect: str) -> Dict:
    shaft = build_shaft(aspect)
    pommel = build_pommel(aspect)
    core = build_core(aspect)
    head, pl, pr, plt, prt, pct = build_head_and_prongs(aspect)

    ident = "geometry.primordial_trident" if aspect == "master" else f"geometry.primordial_trident_{aspect}"
    # Measure exact pivot points for tips from their mesh Y min / X avg
    def tip_pivot(mb: MeshBuilder, fallback: List[float]) -> List[float]:
        ys = mb.positions[1::3]
        xs = mb.positions[0::3]
        if not xs or not ys:
            return fallback
        min_y = min(ys)
        band = [xs[i] for i in range(len(xs)) if ys[i] <= min_y + 0.5]
        cx = sum(band) / len(band)
        return [round(cx, 3), round(min_y, 3), 0.0]

    bones = [
        {"name": "ROOT", "pivot": [0.0, 9.61, 0.0]},
        {"name": "SHAFT", "parent": "ROOT", "pivot": [0.0, 18.0, 0.0], "poly_mesh": shaft.to_json()},
        {"name": "POMMEL", "parent": "SHAFT", "pivot": [0.0, 1.5, 0.0], "poly_mesh": pommel.to_json()},
        {"name": "CORE", "parent": "ROOT", "pivot": [0.0, 19.6, 0.0], "poly_mesh": core.to_json()},
        {"name": "HEAD", "parent": "CORE", "pivot": [0.0, 19.4, 0.0], "poly_mesh": head.to_json()},
        {"name": "PRONG_L", "parent": "CORE", "pivot": [-1.15, 19.5, 0.0], "poly_mesh": pl.to_json()},
        {"name": "PRONG_C", "parent": "CORE", "pivot": [0.0, 21.3, 0.0]},
        {"name": "PRONG_R", "parent": "CORE", "pivot": [1.15, 19.5, 0.0], "poly_mesh": pr.to_json()},
        {"name": "PRONG_L_TIP", "parent": "PRONG_L", "pivot": tip_pivot(plt, [-2.7, 23.8, 0.0]), "poly_mesh": plt.to_json()},
        {"name": "PRONG_C_TIP", "parent": "PRONG_C", "pivot": [0.0, 24.9, 0.0], "poly_mesh": pct.to_json()},
        {"name": "PRONG_R_TIP", "parent": "PRONG_R", "pivot": tip_pivot(prt, [2.7, 23.8, 0.0]), "poly_mesh": prt.to_json()},
    ]

    total_tris = sum(len(b["poly_mesh"]["polys"]) for b in bones if "poly_mesh" in b)
    all_x = [v for b in bones if "poly_mesh" in b for v in b["poly_mesh"]["positions"][0::3]]
    all_y = [v for b in bones if "poly_mesh" in b for v in b["poly_mesh"]["positions"][1::3]]
    all_z = [v for b in bones if "poly_mesh" in b for v in b["poly_mesh"]["positions"][2::3]]
    assert 100 <= total_tris <= 1200, f"{aspect}: tris={total_tris} out of budget"
    assert max(all_x) - min(all_x) <= 12.0, f"{aspect}: width={max(all_x)-min(all_x):.2f} > 12"
    assert 16.0 <= max(all_y) - min(all_y) <= 35.0, f"{aspect}: length={max(all_y)-min(all_y):.2f}"
    assert max(all_z) - min(all_z) <= 8.0, f"{aspect}: depth={max(all_z)-min(all_z):.2f} > 8"
    assert min(all_y) >= -0.95, f"{aspect}: minY={min(all_y):.2f} < -0.95"

    print(
        f"  {aspect:10s}: tris={total_tris:3d}  X=[{min(all_x):5.2f},{max(all_x):5.2f}] "
        f"Y=[{min(all_y):5.2f},{max(all_y):5.2f}] Z=[{min(all_z):5.2f},{max(all_z):5.2f}]"
    )
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": ident,
                    "texture_width": 512,
                    "texture_height": 512,
                },
                "bones": bones,
            }
        ],
    }


def main() -> None:
    print("Generating 10 sculpted 3D Primordial Trident geo files...")
    for aspect in ASPECTS:
        # Wait: fix tip_island UV mapping cleanly by tagging them right inside build_head_and_prongs!
        pass
    for aspect in ASPECTS:
        geo = build_geo(aspect)
        out = GEO_DIR / ("primordial_trident.geo.json" if aspect == "master" else f"primordial_trident_{aspect}.geo.json")
        out.write_text(json.dumps(geo, separators=(",", ":")), encoding="utf-8")
    print("Done.")


if __name__ == "__main__":
    main()
