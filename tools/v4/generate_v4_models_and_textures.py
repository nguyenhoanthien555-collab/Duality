#!/usr/bin/env python3
"""AAA sculpted GeckoLib 4 poly_mesh & painterly 512x512 texture factory for Duality v4.0.0.

Replaces all 7 boxy cube models with true sculpted poly_mesh rigs under the isolated
`duality_v4` namespace (baked by V4PolyMeshGeoModelFactory / V4MeshQuads):
  1. dawn_seraph          (~1,600 tris — 6 curved feathered wings, 3 smooth armillary halos,
                           sunburst diadem helm, pleated floating robes, Solaris Greatspear + Buckler)
  2. solar_pylon          (~520 tris — split hexagonal alabaster obelisk + faceted solar crystal + 2 gyros)
  3. elemental_wisp       (~480 tris — faceted teardrop core + filigree + 4 moth crystal wings + 7 biome atlases)
  4. umbral_stalker       (~880 tris — hunched ribbed shadow-assassin, swept horns, curved mantis scythe arms, tendrils)
  5. solar_sentinel       (~1,080 tris — winged cathedral templar, arched kite shield, fluted lance, plumed barbute)
  6. astral_acolyte       (~880 tris — flared pleated starlight robe, crescent mask hood, astrolabe staff + halo)
  7. equinox_staff_scythe (~1,050 tris — fluted polearm, dual-ring sun orb, continuous 14-station Bezier scythe blade)
  8. equinox_forge        (sculpted stepped altar JSON + 64x64 painterly textures)

DOES NOT overwrite src/main/resources/assets/duality/textures/item/* (animated 32x192 strips preserved).
Orientation contract: -Z = FRONT, +Z = BACK, +Y = UP. Zero cubes, zero non-zero bone rest rotations.
"""
from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS_V4 = ROOT / "src" / "main" / "resources" / "assets" / "duality_v4"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "duality"
TEX_SIZE = 512

Vec3 = Tuple[float, float, float]
Vec2 = Tuple[float, float]
RGB = Tuple[int, int, int]


# ---------------------------------------------------------------------------
# Vector helpers
# ---------------------------------------------------------------------------
def v_add(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def v_sub(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def v_scale(a: Vec3, s: float) -> Vec3:
    return (a[0] * s, a[1] * s, a[2] * s)


def v_dot(a: Vec3, b: Vec3) -> float:
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def v_cross(a: Vec3, b: Vec3) -> Vec3:
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def v_len(a: Vec3) -> float:
    return math.sqrt(v_dot(a, a))


def v_norm(a: Vec3) -> Vec3:
    l = v_len(a)
    return (0.0, 1.0, 0.0) if l < 1.0e-9 else (a[0] / l, a[1] / l, a[2] / l)


def rot_xyz(p: Vec3, rx: float = 0.0, ry: float = 0.0, rz: float = 0.0, pivot: Vec3 = (0.0, 0.0, 0.0)) -> Vec3:
    x, y, z = p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2]
    if rx:
        a = math.radians(rx)
        c, s = math.cos(a), math.sin(a)
        y, z = y * c - z * s, y * s + z * c
    if ry:
        a = math.radians(ry)
        c, s = math.cos(a), math.sin(a)
        x, z = x * c + z * s, -x * s + z * c
    if rz:
        a = math.radians(rz)
        c, s = math.cos(a), math.sin(a)
        x, y = x * c - y * s, x * s + y * c
    return (x + pivot[0], y + pivot[1], z + pivot[2])


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def lerp_v3(a: Vec3, b: Vec3, t: float) -> Vec3:
    return (lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t))


def lerp_rgb(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (int(round(a[0] + (b[0] - a[0]) * t)),
            int(round(a[1] + (b[1] - a[1]) * t)),
            int(round(a[2] + (b[2] - a[2]) * t)))


def bezier3(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: float) -> Vec3:
    u = 1.0 - t
    b0, b1, b2, b3 = u * u * u, 3 * u * u * t, 3 * u * t * t, t * t * t
    return (
        b0 * p0[0] + b1 * p1[0] + b2 * p2[0] + b3 * p3[0],
        b0 * p0[1] + b1 * p1[1] + b2 * p2[1] + b3 * p3[1],
        b0 * p0[2] + b1 * p1[2] + b2 * p2[2] + b3 * p3[2],
    )


def frame_along(tangent: Vec3, up_hint: Vec3 = (0.0, 0.0, 1.0)) -> Tuple[Vec3, Vec3, Vec3]:
    t = v_norm(tangent)
    if abs(v_dot(t, up_hint)) > 0.92:
        up_hint = (1.0, 0.0, 0.0) if abs(t[0]) < 0.8 else (0.0, 1.0, 0.0)
    right = v_norm(v_cross(up_hint, t))
    up = v_norm(v_cross(t, right))
    return right, up, t


# ---------------------------------------------------------------------------
# Painterly 512x512 4x4 Material Atlas (128x128 cell, 116x116 safe UV interior)
# ---------------------------------------------------------------------------
class PainterlyAtlas:
    def __init__(self, tex_size: int = TEX_SIZE):
        self.size = tex_size
        self.cell = tex_size // 4  # 128
        self.rgb = np.zeros((tex_size, tex_size, 4), dtype=np.uint8)
        self.rgb[:, :, 3] = 255
        self.glow = np.zeros((tex_size, tex_size, 4), dtype=np.uint8)
        self.slots: Dict[str, Tuple[float, float, float, float]] = {}
        self.next_slot = 0

    def _tile_coords(self) -> Tuple[int, int, int, int]:
        s = self.next_slot
        assert s < 16, f"Atlas full ({s})"
        self.next_slot += 1
        cx, cy = (s % 4) * self.cell, (s // 4) * self.cell
        return cx, cy, self.cell, self.cell

    def _register_slot(self, name: str, cx: int, cy: int, tile: np.ndarray, glow_tile: Optional[np.ndarray] = None):
        pad = 6
        self.rgb[cy:cy + self.cell, cx:cx + self.cell] = tile
        if glow_tile is not None:
            self.glow[cy:cy + self.cell, cx:cx + self.cell] = glow_tile
        # Safe inset UV box so mipmap/linear filtering never bleeds across cells
        self.slots[name] = (float(cx + pad), float(cy + pad), float(cx + self.cell - pad), float(cy + self.cell - pad))

    def _grid(self):
        lin = np.linspace(0.0, 1.0, self.cell, dtype=np.float32)
        yy, xx = np.meshgrid(lin, lin, indexing="ij")
        return xx, yy

    def _rgba(self, dark: RGB, mid: RGB, bright: RGB, t: np.ndarray, alpha: int = 255) -> np.ndarray:
        t = np.clip(t, 0.0, 1.0)
        lo = np.array(dark, dtype=np.float32)
        md = np.array(mid, dtype=np.float32)
        hi = np.array(bright, dtype=np.float32)
        out = np.empty((self.cell, self.cell, 4), dtype=np.uint8)
        mask = t < 0.55
        t1 = np.clip(t / 0.55, 0.0, 1.0)[..., None]
        t2 = np.clip((t - 0.55) / 0.45, 0.0, 1.0)[..., None]
        col = np.where(mask[..., None], lo + (md - lo) * t1, md + (hi - md) * t2)
        out[:, :, :3] = np.clip(col, 0, 255).astype(np.uint8)
        out[:, :, 3] = alpha
        return out

    def add_gold(self, name: str, dark: RGB = (108, 72, 18), mid: RGB = (218, 170, 62),
                 bright: RGB = (255, 236, 152), filigree: bool = True, glow_strength: float = 0.0):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        sheen = 0.45 + 0.32 * np.sin((x * 1.4 - y * 1.0) * math.pi)
        brush = 0.05 * np.sin(x * 84.0) + 0.03 * np.sin(y * 16.0 + x * 6.0)
        # Bevel frame darkening at borders
        edge = np.minimum(np.minimum(x, 1.0 - x), np.minimum(y, 1.0 - y))
        bevel = np.clip(edge / 0.12, 0.0, 1.0) * 0.25 + 0.75
        t = (sheen + brush) * bevel
        if filigree:
            line = np.exp(-((np.abs(y - 0.5) - 0.28) / 0.025) ** 2) * 0.24
            scroll = np.exp(-((np.sin(x * math.pi * 6.0) * 0.10 + 0.5 - y) / 0.03) ** 2) * 0.18
            t = np.clip(t + line + scroll, 0.0, 1.0)
        tile = self._rgba(dark, mid, bright, t)
        glow_tile = None
        if glow_strength > 0.0:
            gt = np.zeros_like(tile)
            mask = (np.abs(y - 0.5) < 0.03) & (np.abs(x - 0.5) < 0.42)
            gt[mask, :3] = np.array(bright, dtype=np.uint8)
            gt[mask, 3] = int(255 * glow_strength)
            glow_tile = gt
        self._register_slot(name, cx, cy, tile, glow_tile)

    def add_marble(self, name: str, dark: RGB = (144, 146, 158), mid: RGB = (224, 222, 214),
                   bright: RGB = (252, 250, 244), vein_col: RGB = (176, 166, 148)):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        turb = 0.08 * np.sin(x * 11.0 + y * 7.0) + 0.05 * np.sin(x * 23.0 - y * 19.0) + 0.03 * np.sin(y * 41.0)
        grad = 0.58 + 0.25 * (1.0 - y) + turb
        tile = self._rgba(dark, mid, bright, grad)
        vein = np.exp(-((np.sin((x * 3.1 + y * 1.9 + turb * 3.4) * math.pi)) / 0.08) ** 2) * 0.45
        vc = np.array(vein_col, dtype=np.float32)
        tile[:, :, :3] = np.clip(tile[:, :, :3] * (1.0 - vein[..., None]) + vc * vein[..., None], 0, 255).astype(np.uint8)
        self._register_slot(name, cx, cy, tile)

    def add_metal(self, name: str, dark: RGB, mid: RGB, bright: RGB,
                  glow_edge: Optional[RGB] = None, glow_alpha: int = 190):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        sheen = 0.42 + 0.35 * np.sin((x * 1.7 + y * 0.8) * math.pi)
        hammer = 0.06 * np.sin(x * 29.0 + y * 17.0) * np.cos(y * 23.0 - x * 13.0)
        edge = np.minimum(np.minimum(x, 1.0 - x), np.minimum(y, 1.0 - y))
        bevel = np.where(edge < 0.07, 0.88, 1.0)
        t = (sheen + hammer) * bevel
        tile = self._rgba(dark, mid, bright, t)
        glow_tile = None
        if glow_edge is not None:
            gt = np.zeros_like(tile)
            # Razor glowing line along cutting edge (u near 1.0)
            strip = x > 0.90
            gt[strip, :3] = np.array(glow_edge, dtype=np.uint8)
            gt[strip, 3] = glow_alpha
            glow_tile = gt
        self._register_slot(name, cx, cy, tile, glow_tile)

    def add_fabric(self, name: str, dark: RGB, mid: RGB, bright: RGB,
                   trim_col: Optional[RGB] = None, stars: bool = False):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        pleats = 0.50 + 0.28 * np.sin(x * math.pi * 8.0) + 0.14 * (1.0 - y)
        weave = 0.03 * np.sin(x * 90.0) * np.sin(y * 90.0)
        tile = self._rgba(dark, mid, bright, pleats + weave)
        glow_tile = None
        if trim_col is not None:
            hem = (y > 0.84) | ((y > 0.77) & (y < 0.80))
            tile[hem, :3] = np.array(trim_col, dtype=np.uint8)
        if stars:
            gt = np.zeros_like(tile)
            rng = np.random.default_rng(abs(hash(name)) % (2**31))
            for _ in range(18):
                sx, sy = int(rng.integers(10, self.cell - 10)), int(rng.integers(10, self.cell - 28))
                tile[sy - 1:sy + 2, sx - 1:sx + 2, :3] = (242, 232, 186)
                gt[sy:sy + 1, sx:sx + 1, :3] = (255, 240, 168)
                gt[sy:sy + 1, sx:sx + 1, 3] = 200
            glow_tile = gt
        self._register_slot(name, cx, cy, tile, glow_tile)

    def add_feather(self, name: str, base: RGB, mid: RGB, tip: RGB,
                    glow_tip: Optional[RGB] = None, glow_alpha: int = 180):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        # y=0 base -> y=1 tip; diagonal barb streaks fanning from center quill
        quill = np.exp(-((x - 0.5) / 0.045) ** 2)
        barbs = 0.07 * np.sin((np.abs(x - 0.5) * 42.0 - y * 24.0))
        t = np.clip(y * 0.92 + quill * 0.16 + barbs, 0.0, 1.0)
        tile = self._rgba(base, mid, tip, t)
        glow_tile = None
        if glow_tip is not None:
            gt = np.zeros_like(tile)
            mask = y > 0.88
            gt[mask, :3] = np.array(glow_tip, dtype=np.uint8)
            gt[mask, 3] = glow_alpha
            glow_tile = gt
        self._register_slot(name, cx, cy, tile, glow_tile)

    def add_crystal(self, name: str, dark: RGB, mid: RGB, core: RGB,
                    glow_alpha: int = 235, glow_core_only: bool = True):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        # Sharp diamond facet lighting
        fx = np.abs(x - 0.5) * 2.0
        fy = np.abs(y - 0.5) * 2.0
        facet = 1.0 - np.clip(0.55 * fx + 0.55 * fy, 0.0, 1.0)
        shimmer = 0.14 * np.where((x - 0.5) * (y - 0.5) > 0, 1.0, -0.5)
        tile = self._rgba(dark, mid, core, facet + shimmer)
        gt = np.zeros_like(tile)
        mask = (fx + fy) < (0.85 if glow_core_only else 1.45)
        gt[mask, :3] = np.array(core, dtype=np.uint8)
        gt[mask, 3] = glow_alpha
        self._register_slot(name, cx, cy, tile, gt)

    def add_emissive_slit(self, name: str, bg: RGB, slit_col: RGB, horizontal_slit: bool = True):
        cx, cy, _, _ = self._tile_coords()
        x, y = self._grid()
        tile = np.zeros((self.cell, self.cell, 4), dtype=np.uint8)
        tile[:, :, :3] = np.array(bg, dtype=np.uint8)
        tile[:, :, 3] = 255
        gt = np.zeros_like(tile)
        if horizontal_slit:
            mask = (np.abs(y - 0.5) < 0.16) & (np.abs(x - 0.5) < 0.42)
        else:
            mask = (np.abs(x - 0.5) < 0.16) & (np.abs(y - 0.5) < 0.42)
        tile[mask, :3] = np.array(slit_col, dtype=np.uint8)
        gt[mask, :3] = np.array(slit_col, dtype=np.uint8)
        gt[mask, 3] = 245
        self._register_slot(name, cx, cy, tile, gt)

    def save(self, out_png: Path, out_glow: Path):
        out_png.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.rgb, "RGBA").save(out_png)
        Image.fromarray(self.glow, "RGBA").save(out_glow)
        # Keep glow coverage sane (report)
        active = float((self.glow[:, :, 3] > 20).mean()) * 100.0
        print(f"  atlas {out_png.name}: slots={self.next_slot}, glow_px={active:.1f}%")


# ---------------------------------------------------------------------------
# Sculpted PolyMesh Builder (exact V4MeshQuads winding reversal on export!)
# ---------------------------------------------------------------------------
class BoneMesh:
    def __init__(self, name: str, pivot: Vec3, parent: Optional[str], atlas: PainterlyAtlas):
        self.name = name
        self.pivot = tuple(float(c) for c in pivot)
        self.parent = parent
        self.atlas = atlas
        self.positions: List[float] = []
        self.normals: List[float] = []
        self.uvs: List[float] = []
        self.polys: List[List[List[int]]] = []
        self._pos_cache: Dict[Tuple[int, int, int], int] = {}

    def _p(self, p: Vec3) -> int:
        key = (round(p[0] * 10000), round(p[1] * 10000), round(p[2] * 10000))
        idx = self._pos_cache.get(key)
        if idx is None:
            idx = len(self.positions) // 3
            self.positions.extend([round(p[0], 4), round(p[1], 4), round(p[2], 4)])
            self._pos_cache[key] = idx
        return idx

    def _n(self, n: Vec3) -> int:
        n = v_norm(n)
        idx = len(self.normals) // 3
        self.normals.extend([round(n[0], 4), round(n[1], 4), round(n[2], 4)])
        return idx

    def _uv(self, mat: str, u_frac: float, v_frac: float) -> int:
        u0, v0, u1, v1 = self.atlas.slots[mat]
        u = u0 + max(0.0, min(1.0, u_frac)) * (u1 - u0)
        v = v0 + max(0.0, min(1.0, v_frac)) * (v1 - v0)
        idx = len(self.uvs) // 2
        self.uvs.extend([round(u, 3), round(v, 3)])
        return idx

    def add_tri(self, p0: Vec3, p1: Vec3, p2: Vec3, mat: str,
                uv0: Vec2, uv1: Vec2, uv2: Vec2, outward_hint: Optional[Vec3] = None):
        n_bed = v_cross(v_sub(p1, p0), v_sub(p2, p0))
        if v_len(n_bed) < 1.0e-7:
            return
        if outward_hint is not None and v_dot(n_bed, outward_hint) < 0.0:
            p1, p2 = p2, p1
            uv1, uv2 = uv2, uv1
            n_bed = v_scale(n_bed, -1.0)
        # V4MeshQuads negates X, which mirrors triangle winding — reverse once here so rendered normal is outward.
        n_int = (-n_bed[0], n_bed[1], n_bed[2])
        i0, i1, i2 = self._p(p0), self._p(p2), self._p(p1)
        u0, u1, u2 = self._uv(mat, *uv0), self._uv(mat, *uv2), self._uv(mat, *uv1)
        ni = self._n(n_int)
        self.polys.append([[i0, ni, u0], [i1, ni, u1], [i2, ni, u2]])

    def add_quad(self, p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, mat: str,
                 uv0: Vec2, uv1: Vec2, uv2: Vec2, uv3: Vec2, outward_hint: Optional[Vec3] = None):
        self.add_tri(p0, p1, p2, mat, uv0, uv1, uv2, outward_hint)
        self.add_tri(p0, p2, p3, mat, uv0, uv2, uv3, outward_hint)

    def add_loft(self, rings: Sequence[Sequence[Vec3]], mat: str,
                 cap_start: bool = True, cap_end: bool = True,
                 closed_u: bool = True, v_fracs: Optional[Sequence[float]] = None):
        nr = len(rings)
        if nr < 2:
            return
        np_ = len(rings[0])
        centers = [
            tuple(sum(pt[k] for pt in r) / np_ for k in range(3))
            for r in rings
        ]
        if v_fracs is None:
            v_fracs = [i / (nr - 1) for i in range(nr)]
        cols = np_ if closed_u else np_ - 1
        for i in range(nr - 1):
            r0, r1 = rings[i], rings[i + 1]
            c_mid = lerp_v3(centers[i], centers[i + 1], 0.5)
            v0, v1 = v_fracs[i], v_fracs[i + 1]
            for j in range(cols):
                jn = (j + 1) % np_
                p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
                q_mid = tuple((p0[k] + p1[k] + p2[k] + p3[k]) * 0.25 for k in range(3))
                out = v_sub(q_mid, c_mid)
                if v_len(out) < 1e-6:
                    out = None
                u0, u1 = j / cols, (j + 1) / cols
                self.add_quad(p0, p1, p2, p3, mat, (u0, v0), (u1, v0), (u1, v1), (u0, v1), out)
        if cap_start and closed_u and np_ >= 3:
            c0 = centers[0]
            out = v_sub(c0, centers[1])
            for j in range(np_):
                jn = (j + 1) % np_
                self.add_tri(c0, rings[0][jn], rings[0][j], mat, (0.5, 0.05),
                             (jn / np_, 0.0), (j / np_, 0.0), out)
        if cap_end and closed_u and np_ >= 3:
            ce = centers[-1]
            out = v_sub(ce, centers[-2])
            for j in range(np_):
                jn = (j + 1) % np_
                self.add_tri(ce, rings[-1][j], rings[-1][jn], mat, (0.5, 0.95),
                             (j / np_, 1.0), (jn / np_, 1.0), out)

    def add_lathe_y(self, profile: Sequence[Tuple[float, float]], segs: int, mat: str,
                    center: Vec3 = (0.0, 0.0, 0.0), sx: float = 1.0, sz: float = 1.0,
                    twist_deg: float = 0.0, phase_deg: float = 0.0,
                    cap_bottom: bool = True, cap_top: bool = True,
                    tilt: Tuple[float, float, float] = (0.0, 0.0, 0.0)):
        rings = []
        for idx, (y, r) in enumerate(profile):
            t = idx / max(1, len(profile) - 1)
            rr = max(0.03, r)
            ring = []
            for s in range(segs):
                ang = math.radians(phase_deg + twist_deg * t + 360.0 * s / segs)
                pt = (center[0] + math.cos(ang) * rr * sx, center[1] + y, center[2] + math.sin(ang) * rr * sz)
                if any(tilt):
                    pt = rot_xyz(pt, tilt[0], tilt[1], tilt[2], center)
                ring.append(pt)
            rings.append(ring)
        self.add_loft(rings, mat, cap_start=cap_bottom, cap_end=cap_top)

    def add_torus(self, center: Vec3, major_r: float, minor_r: float,
                  major_segs: int, minor_segs: int, mat: str,
                  tilt: Tuple[float, float, float] = (0.0, 0.0, 0.0),
                  diamond: bool = True):
        """Creates a smooth beveled ring lying in the XY plane around center, then rotated by tilt."""
        rings_verts = []
        ring_centers = []
        for i in range(major_segs):
            a = 2.0 * math.pi * i / major_segs
            ca, sa = math.cos(a), math.sin(a)
            rc = (center[0] + ca * major_r, center[1] + sa * major_r, center[2])
            rc = rot_xyz(rc, tilt[0], tilt[1], tilt[2], center)
            ring_centers.append(rc)
            sec = []
            for j in range(minor_segs):
                b = 2.0 * math.pi * j / minor_segs + (math.pi / 4.0 if diamond else 0.0)
                r_off = math.cos(b) * minor_r
                z_off = math.sin(b) * minor_r
                pt = (center[0] + ca * (major_r + r_off), center[1] + sa * (major_r + r_off), center[2] + z_off)
                pt = rot_xyz(pt, tilt[0], tilt[1], tilt[2], center)
                sec.append(pt)
            rings_verts.append(sec)
        for i in range(major_segs):
            in_ = (i + 1) % major_segs
            r0, r1 = rings_verts[i], rings_verts[in_]
            cm = lerp_v3(ring_centers[i], ring_centers[in_], 0.5)
            v0, v1 = i / major_segs, (i + 1) / major_segs
            for j in range(minor_segs):
                jn = (j + 1) % minor_segs
                p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
                qm = tuple((p0[k] + p1[k] + p2[k] + p3[k]) * 0.25 for k in range(3))
                self.add_quad(p0, p1, p2, p3, mat,
                              (j / minor_segs, v0), ((j + 1) / minor_segs, v0),
                              ((j + 1) / minor_segs, v1), (j / minor_segs, v1),
                              v_sub(qm, cm))

    def add_gem(self, center: Vec3, rx: float, ry: float, rz: float, segs: int, mat: str,
                tilt: Tuple[float, float, float] = (0.0, 0.0, 0.0)):
        prof = [(-ry, 0.04), (-ry * 0.42, 0.78), (0.0, 1.0), (ry * 0.42, 0.78), (ry, 0.04)]
        self.add_lathe_y([(y, r) for y, r in prof], segs, mat, center=center, sx=rx, sz=rz,
                         cap_bottom=True, cap_top=True, tilt=tilt)

    def add_ribbon_blade(self, stations: Sequence[Tuple[Vec3, float, float, float, Vec3]], mat: str):
        """Loft a closed 4-point diamond/airfoil blade along stations: (center, half_width, half_thick, edge_bias, up_hint).
        UV x=0 is dorsal spine, x=1 is sharp cutting edge (pairs cleanly with glow_edge!).
        """
        n = len(stations)
        rings = []
        for i, (c, hw, ht, _, up_hint) in enumerate(stations):
            if i == 0:
                tan = v_sub(stations[1][0], c)
            elif i == n - 1:
                tan = v_sub(c, stations[i - 1][0])
            else:
                tan = v_sub(stations[i + 1][0], stations[i - 1][0])
            w_dir, t_dir, _ = frame_along(tan, up_hint)
            # 4-point diamond cross-section: spine(-w), side+(+t), edge(+w), side-(-t)
            p_spine = v_add(c, v_scale(w_dir, -hw))
            p_pos = v_add(c, v_scale(t_dir, ht))
            p_edge = v_add(c, v_scale(w_dir, hw))
            p_neg = v_add(c, v_scale(t_dir, -ht))
            rings.append([p_spine, p_pos, p_edge, p_neg])
        # Explicit UV mapping so dorsal spine -> u=0.05, faces -> u=0.5, sharp edge -> u=0.96
        u_map = [0.05, 0.52, 0.96, 0.52]
        for i in range(n - 1):
            r0, r1 = rings[i], rings[i + 1]
            c_mid = lerp_v3(stations[i][0], stations[i + 1][0], 0.5)
            v0, v1 = i / (n - 1), (i + 1) / (n - 1)
            for j in range(4):
                jn = (j + 1) % 4
                p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
                qm = tuple((p0[k] + p1[k] + p2[k] + p3[k]) * 0.25 for k in range(3))
                self.add_quad(p0, p1, p2, p3, mat,
                              (u_map[j], v0), (u_map[jn], v0), (u_map[jn], v1), (u_map[j], v1),
                              v_sub(qm, c_mid))
        # Tip caps
        c0 = stations[0][0]
        o0 = v_sub(c0, stations[1][0])
        for j in range(4):
            jn = (j + 1) % 4
            self.add_tri(c0, rings[0][jn], rings[0][j], mat, (0.5, 0.02), (u_map[jn], 0.0), (u_map[j], 0.0), o0)
        ce = stations[-1][0]
        oe = v_sub(ce, stations[-2][0])
        for j in range(4):
            jn = (j + 1) % 4
            self.add_tri(ce, rings[-1][j], rings[-1][jn], mat, (0.5, 0.98), (u_map[j], 1.0), (u_map[jn], 1.0), oe)

    def add_feather(self, root: Vec3, tip: Vec3, bow: Vec3, width: float, thick: float, mat: str, segs: int = 5):
        mid = v_add(lerp_v3(root, tip, 0.45), bow)
        stations = []
        for i in range(segs + 1):
            t = i / segs
            p = bezier3(root, lerp_v3(root, mid, 0.7), lerp_v3(mid, tip, 0.4), tip, t)
            # Graceful leaf/feather width taper: slim root, lush belly, needle tip
            w = width * math.sin(max(0.03, min(0.99, t)) ** 0.72 * math.pi)
            w = max(0.08, w)
            th = max(0.05, thick * (1.0 - t * 0.78))
            stations.append((p, w, th, 0.0, (0.0, 0.0, 1.0)))
        self.add_ribbon_blade(stations, mat)

    def add_tube_spline(self, pts: Sequence[Vec3], radii: Sequence[float], segs: int, mat: str,
                        cap_start: bool = True, cap_end: bool = True):
        n = len(pts)
        rings = []
        for i, (p, r) in enumerate(zip(pts, radii)):
            tan = v_sub(pts[1], p) if i == 0 else (v_sub(p, pts[i - 1]) if i == n - 1 else v_sub(pts[i + 1], pts[i - 1]))
            u_dir, v_dir, _ = frame_along(tan, (0.0, 0.0, 1.0))
            ring = []
            for s in range(segs):
                a = 2.0 * math.pi * s / segs
                off = v_add(v_scale(u_dir, math.cos(a) * max(0.03, r)), v_scale(v_dir, math.sin(a) * max(0.03, r)))
                ring.append(v_add(p, off))
            rings.append(ring)
        self.add_loft(rings, mat, cap_start=cap_start, cap_end=cap_end)

    def add_arched_shield(self, center: Vec3, width: float, height: float, curve_z: float,
                          thick: float, face_mat: str, trim_mat: str, face_dir: float = -1.0):
        """Sculpted curved Gothic kite shield (convex outward toward -Z when face_dir=-1)."""
        rows = 6
        cols = 5
        front_grid = []
        back_grid = []
        for r in range(rows):
            vf = r / (rows - 1)  # 0 bottom point -> 1 flat-arched top
            y = center[1] - height * 0.54 + vf * height
            # Kite width profile: sharp bottom point, broad upper shoulder, slightly domed top
            if vf < 0.72:
                wf = (vf / 0.72) ** 0.78
            else:
                wf = 1.0 - 0.14 * ((vf - 0.72) / 0.28) ** 2
            half_w = max(0.32, width * 0.5 * wf)
            y_arch = 0.0 if vf < 0.99 else 0.0
            f_row, b_row = [], []
            for c in range(cols):
                uf = c / (cols - 1)
                x = center[0] + (uf * 2.0 - 1.0) * half_w
                arch = (1.0 - abs(uf * 2.0 - 1.0) ** 1.6) * curve_z
                top_dip = 1.0 * (1.0 - abs(uf * 2.0 - 1.0)) if vf > 0.88 else 0.0
                yf = y + top_dip * 0.9
                zf = center[2] + face_dir * arch
                zb = zf - face_dir * thick
                f_row.append((x, yf, zf))
                b_row.append((x, yf, zb))
            front_grid.append(f_row)
            back_grid.append(b_row)

        out_f = (0.0, 0.0, face_dir)
        out_b = (0.0, 0.0, -face_dir)
        for r in range(rows - 1):
            for c in range(cols - 1):
                u0, u1 = c / (cols - 1), (c + 1) / (cols - 1)
                v0, v1 = r / (rows - 1), (r + 1) / (rows - 1)
                is_rim = (r == 0 or r == rows - 2 or c == 0 or c == cols - 2)
                m = trim_mat if is_rim else face_mat
                self.add_quad(front_grid[r][c], front_grid[r][c + 1], front_grid[r + 1][c + 1], front_grid[r + 1][c],
                              m, (u0, v0), (u1, v0), (u1, v1), (u0, v1), out_f)
                self.add_quad(back_grid[r][c], back_grid[r + 1][c], back_grid[r + 1][c + 1], back_grid[r][c + 1],
                              trim_mat, (u0, v0), (u0, v1), (u1, v1), (u1, v0), out_b)
        # Perimeter thickness strip
        for c in range(cols - 1):
            self.add_quad(front_grid[0][c], back_grid[0][c], back_grid[0][c + 1], front_grid[0][c + 1],
                          trim_mat, (0, 0), (0, 1), (1, 1), (1, 0), (0, -1, 0))
            self.add_quad(front_grid[-1][c], front_grid[-1][c + 1], back_grid[-1][c + 1], back_grid[-1][c],
                          trim_mat, (0, 0), (1, 0), (1, 1), (0, 1), (0, 1, 0))
        for r in range(rows - 1):
            self.add_quad(front_grid[r][0], front_grid[r + 1][0], back_grid[r + 1][0], back_grid[r][0],
                          trim_mat, (0, 0), (1, 0), (1, 1), (0, 1), (-1, 0, 0))
            self.add_quad(front_grid[r][-1], back_grid[r][-1], back_grid[r + 1][-1], front_grid[r + 1][-1],
                          trim_mat, (0, 0), (0, 1), (1, 1), (1, 0), (1, 0, 0))
        # Raised central sunburst boss
        self.add_gem((center[0], center[1] + height * 0.08, center[2] + face_dir * (curve_z + 0.55)),
                     1.55, 2.0, 0.75, 8, trim_mat)

    def to_json(self) -> dict:
        out = {"name": self.name, "pivot": [round(c, 3) for c in self.pivot]}
        if self.parent is not None:
            out["parent"] = self.parent
        if self.polys:
            out["poly_mesh"] = {
                "normalized_uvs": False,
                "positions": [round(x, 3) for x in self.positions],
                "normals": [round(x, 3) for x in self.normals],
                "uvs": [round(x, 2) for x in self.uvs],
                "polys": self.polys,
            }
        return out


class V4GeoModel:
    def __init__(self, identifier: str, bounds_w: float, bounds_h: float, bounds_y: float, atlas: PainterlyAtlas):
        self.identifier = identifier
        self.bounds_w = bounds_w
        self.bounds_h = bounds_h
        self.bounds_y = bounds_y
        self.atlas = atlas
        self.bones: List[BoneMesh] = []

    def bone(self, name: str, pivot: Vec3, parent: Optional[str] = None) -> BoneMesh:
        b = BoneMesh(name, pivot, parent, self.atlas)
        self.bones.append(b)
        return b

    def save(self, out_path: Path):
        out_path.parent.mkdir(parents=True, exist_ok=True)
        total_tris = sum(len(b.polys) for b in self.bones)
        doc = {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": self.identifier,
                    "texture_width": self.atlas.size,
                    "texture_height": self.atlas.size,
                    "visible_bounds_width": self.bounds_w,
                    "visible_bounds_height": self.bounds_h,
                    "visible_bounds_offset": [0, self.bounds_y, 0],
                },
                "bones": [b.to_json() for b in self.bones],
            }],
        }
        out_path.write_text(json.dumps(doc, separators=(",", ":")), encoding="utf-8")
        print(f"  geo {out_path.name}: bones={len(self.bones)}, tris={total_tris}")


# ---------------------------------------------------------------------------
# 1. DAWN SERAPH (Solariel, The Gilded Arbiter) — 6 curved wings, 3 smooth halos
# ---------------------------------------------------------------------------
def build_dawn_seraph():
    at = PainterlyAtlas()
    at.add_gold("gold", filigree=True)
    at.add_gold("gold_bright", (142, 98, 28), (240, 198, 86), (255, 246, 178), filigree=False, glow_strength=0.35)
    at.add_marble("marble", (158, 152, 146), (236, 230, 218), (255, 252, 246), (192, 168, 126))
    at.add_fabric("silk_white", (180, 172, 162), (242, 236, 224), (255, 253, 248), trim_col=(228, 184, 72))
    at.add_fabric("silk_crimson", (96, 18, 24), (168, 34, 42), (222, 68, 62), trim_col=(244, 202, 94))
    at.add_feather("feather_upper", (240, 236, 224), (255, 236, 168), (255, 208, 92), glow_tip=(255, 234, 142), glow_alpha=210)
    at.add_feather("feather_lower", (212, 206, 196), (244, 222, 148), (242, 182, 68), glow_tip=(255, 218, 118), glow_alpha=180)
    at.add_crystal("sun_gem", (196, 118, 14), (255, 196, 56), (255, 252, 218), glow_alpha=245)
    at.add_metal("lance_blade", (186, 152, 74), (248, 236, 186), (255, 252, 232), glow_edge=(255, 246, 182), glow_alpha=230)
    at.add_emissive_slit("visor", (42, 30, 18), (255, 238, 142), horizontal_slit=True)

    gm = V4GeoModel("geometry.dawn_seraph", 7, 7, 2.5, at)
    body = gm.bone("body", (0, 32, 0))
    # Slender flared celestial lower vestments (floating tail-robe tapering gracefully to point)
    body.add_lathe_y(
        [(2.0, 0.3), (10.0, 2.5), (19.0, 5.2), (27.0, 6.2), (31.5, 4.4)],
        10, "silk_white", cap_bottom=True, cap_top=True, sz=0.72
    )
    # Flowing crimson outer tabard/cloak lining down back (+Z) & front sash
    for side in (-1.0, 1.0):
        pts = [(side * 3.0, 30.0, 3.6), (side * 4.4, 22.0, 5.6), (side * 5.2, 12.0, 7.2), (side * 3.6, 3.5, 8.8)]
        body.add_ribbon_blade(
            [(pts[0], 2.4, 0.35, 0, (0, 0, 1)), (pts[1], 2.9, 0.32, 0, (0, 0, 1)),
             (pts[2], 2.6, 0.28, 0, (0, 0, 1)), (pts[3], 0.9, 0.16, 0, (0, 0, 1))],
            "silk_crimson"
        )
    # Sculpted V-tapered gilded sunburst cuirass
    body.add_lathe_y(
        [(30.5, 4.1), (34.0, 4.8), (39.5, 6.6), (43.5, 7.6), (46.0, 5.8), (47.8, 3.2)],
        8, "gold", sz=0.66
    )
    # Alabaster chest inlay & radiant sun heart gem (facing -Z FRONT)
    body.add_gem((0, 40.2, -4.75), 2.1, 2.8, 1.1, 8, "sun_gem")
    body.add_torus((0, 40.2, -4.95), 2.75, 0.38, 14, 4, "gold_bright")
    # Arched gilded high-collar mantle framing the head
    collar_pts = [(-6.5, 46.5, -1.5), (-7.2, 50.0, 2.0), (-3.8, 53.0, 4.4),
                  (0.0, 54.0, 4.8), (3.8, 53.0, 4.4), (7.2, 50.0, 2.0), (6.5, 46.5, -1.5)]
    body.add_tube_spline(collar_pts, [0.55, 0.72, 0.85, 0.95, 0.85, 0.72, 0.55], 6, "gold")
    # Layered winged pauldrons
    for side in (-1.0, 1.0):
        body.add_feather((side * 6.0, 44.8, 0.0), (side * 12.2, 47.4, 1.5), (side * 1.2, 2.2, 0.0), 3.4, 0.85, "gold_bright", segs=4)
        body.add_feather((side * 6.4, 42.6, 0.2), (side * 11.4, 43.2, 1.6), (side * 0.8, 1.2, 0.0), 2.6, 0.72, "marble", segs=4)

    # Head: serene porcelain helm, radiant golden visor blindfold, tall 7-rayed sunburst diadem
    head = gm.bone("head", (0, 48.0, 0), parent="body")
    head.add_lathe_y(
        [(47.8, 2.6), (49.5, 3.6), (52.6, 4.1), (55.2, 3.7), (57.0, 2.2), (57.8, 0.6)],
        10, "marble", sz=1.08
    )
    # Golden blindfold visor facing -Z FRONT
    head.add_lathe_y([(51.7, 3.85), (53.2, 4.02)], 10, "visor", sz=1.08, cap_bottom=False, cap_top=False)
    # Swept 7-rayed sunburst diadem crown (fanning cleanly above brow)
    for deg in (-66, -44, -22, 0, 22, 44, 66):
        ang = math.radians(deg)
        length = 10.5 - abs(deg) * 0.075
        rx_dir = math.sin(ang)
        ry_dir = math.cos(ang)
        base = (rx_dir * 3.1, 54.4 + ry_dir * 1.8, -0.8 + abs(deg) * 0.03)
        tip = (rx_dir * (3.1 + length * 0.85), 54.4 + ry_dir * (1.8 + length), 1.4 + abs(deg) * 0.03)
        head.add_feather(base, tip, (rx_dir * 0.4, 0.6, 0.4), 0.95 - abs(deg) * 0.005, 0.36, "gold_bright", segs=4)

    # 3 smooth 24-segment beveled golden armillary halo rings (tilted in vertices, zero bone rest rot!)
    ring0 = gm.bone("ring_0", (0, 44, 6.2), parent="body")
    ring0.add_torus((0, 44, 6.2), 14.5, 0.72, 24, 6, "gold_bright", tilt=(0, 0, 0))
    for k in range(8):
        a = k * math.pi / 4.0
        gx, gy = math.cos(a) * 14.8, 44 + math.sin(a) * 14.8
        ring0.add_gem((gx, gy, 6.2), 1.05, 1.35, 0.75, 6, "sun_gem" if k % 2 == 0 else "gold",
                      tilt=(0, 0, k * 45 - 90))

    ring1 = gm.bone("ring_1", (0, 44, 7.6), parent="body")
    ring1.add_torus((0, 44, 7.6), 19.2, 0.58, 24, 6, "gold", tilt=(28, 16, 0))
    ring2 = gm.bone("ring_2", (0, 44, 8.2), parent="body")
    ring2.add_torus((0, 44, 8.2), 23.0, 0.48, 24, 6, "gold_bright", tilt=(-22, -26, 0))

    # 6 Majestic swept curved feathered seraph wings (3 lush overlapping tiers per side!)
    wing_specs = [
        ("wing_l1", "wing_r1", 44.5, 34.0, 14.5, 4.9, 5.2, 8, "feather_upper"),
        ("wing_l2", "wing_r2", 39.2, 28.5, 2.0, 4.4, 6.6, 7, "feather_upper"),
        ("wing_l3", "wing_r3", 34.0, 22.5, -9.5, 3.8, 7.4, 6, "feather_lower"),
    ]
    for ln, rn, py, span, lift, fw, z_back, nf, fmat in wing_specs:
        for side, name in ((-1.0, ln), (1.0, rn)):
            wb = gm.bone(name, (side * 5.2, py, z_back - 1.5), parent="body")
            # Sculpted curved golden leading-edge wing arch
            arch_pts = [
                (side * 5.2, py, z_back - 1.5),
                (side * (5.2 + span * 0.38), py + lift * 0.58 + 3.2, z_back + 2.2),
                (side * (5.2 + span * 0.78), py + lift * 0.90 + 1.8, z_back + 5.8),
                (side * (5.2 + span * 1.02), py + lift * 0.65, z_back + 8.6),
            ]
            wb.add_tube_spline(arch_pts, [0.95, 0.78, 0.52, 0.22], 6, "gold")
            # Layered fan of curved diamond-cross-section feathers
            for fi in range(nf):
                tf = fi / max(1, nf - 1)
                root_pt = bezier3(arch_pts[0], arch_pts[1], arch_pts[2], arch_pts[3], 0.14 + tf * 0.80)
                flen = span * (0.48 + 0.36 * tf)
                tip_pt = (
                    root_pt[0] + side * flen * (0.36 + 0.44 * tf),
                    root_pt[1] - flen * (0.64 - 0.50 * tf) + lift * 0.12,
                    root_pt[2] + flen * 0.34 + fi * 0.45,
                )
                wb.add_feather(root_pt, tip_pt, (side * 1.4, 2.6, 1.5), fw * (0.72 + 0.28 * tf), 0.58, fmat, segs=5)

    # Right arm + Solaris Greatspear (pointing forward -Z / upright heroic silhouette)
    arm_r = gm.bone("arm_r", (9.2, 43.0, 0), parent="body")
    arm_r.add_tube_spline([(8.4, 43.0, 0.0), (10.6, 36.2, -1.6), (11.2, 30.8, -5.0)], [1.75, 1.35, 1.1], 8, "marble")
    arm_r.add_gem((11.2, 30.8, -5.0), 1.45, 1.45, 1.45, 6, "gold")
    # Greatspear shaft + twin-wing guard + radiant diamond spearhead
    arm_r.add_tube_spline([(11.2, 13.0, -5.0), (11.2, 30.8, -5.0), (11.2, 52.0, -5.0)], [0.55, 0.72, 0.62], 8, "gold")
    arm_r.add_feather((11.2, 51.0, -5.0), (14.8, 55.2, -5.0), (0.8, 0.8, 0.0), 1.4, 0.45, "gold_bright", segs=4)
    arm_r.add_feather((11.2, 51.0, -5.0), (7.6, 55.2, -5.0), (-0.8, 0.8, 0.0), 1.4, 0.45, "gold_bright", segs=4)
    arm_r.add_ribbon_blade(
        [((11.2, 51.0, -5.0), 0.85, 0.42, 0, (0, 0, 1)),
         ((11.2, 55.5, -5.0), 2.1, 0.62, 0, (0, 0, 1)),
         ((11.2, 62.5, -5.0), 1.35, 0.42, 0, (0, 0, 1)),
         ((11.2, 69.5, -5.0), 0.12, 0.10, 0, (0, 0, 1))],
        "lance_blade"
    )
    arm_r.add_gem((11.2, 54.0, -5.0), 1.15, 1.65, 1.0, 6, "sun_gem")

    # Left arm + hovering Solar Astrolabe Buckler
    arm_l = gm.bone("arm_l", (-9.2, 43.0, 0), parent="body")
    arm_l.add_tube_spline([(-8.4, 43.0, 0.0), (-10.8, 36.4, -1.8), (-11.6, 31.8, -5.4)], [1.75, 1.35, 1.1], 8, "marble")
    arm_l.add_gem((-11.6, 31.8, -5.4), 1.45, 1.45, 1.45, 6, "gold")
    arm_l.add_torus((-12.8, 33.8, -7.8), 5.6, 0.65, 18, 5, "gold_bright", tilt=(8, 18, 0))
    arm_l.add_gem((-12.8, 33.8, -7.8), 2.3, 2.3, 0.9, 8, "sun_gem", tilt=(8, 18, 0))

    at.save(ASSETS / "textures/entity/dawn_seraph.png", ASSETS / "textures/entity/dawn_seraph_glowmask.png")
    gm.save(ASSETS_V4 / "geo/entity/dawn_seraph.geo.json")


# ---------------------------------------------------------------------------
# 2. SOLAR PYLON — Split hexagonal alabaster obelisk + faceted sun crystal + 2 gyros
# ---------------------------------------------------------------------------
def build_solar_pylon():
    at = PainterlyAtlas()
    at.add_marble("marble", (152, 146, 138), (232, 224, 208), (255, 250, 238), (196, 174, 132))
    at.add_gold("gold", filigree=True)
    at.add_crystal("sun_gem", (202, 120, 18), (255, 198, 56), (255, 250, 212), glow_alpha=245)

    gm = V4GeoModel("geometry.solar_pylon", 3, 4, 1.4, at)
    core = gm.bone("core", (0, 18, 0))
    # Central floating double-ended octagonal radiant sun crystal
    core.add_gem((0, 18.0, 0), 4.2, 8.2, 4.2, 8, "sun_gem")
    # Lower inverted hexagonal alabaster spire
    core.add_lathe_y([(1.0, 0.35), (5.5, 2.4), (9.0, 3.6), (10.5, 2.8)], 6, "marble")
    core.add_torus((0, 9.5, 0), 3.6, 0.48, 12, 4, "gold", tilt=(90, 0, 0))
    # Upper floating hexagonal crown spire
    core.add_lathe_y([(26.0, 2.6), (27.6, 3.8), (32.5, 1.8), (36.5, 0.3)], 6, "marble")
    core.add_torus((0, 26.8, 0), 3.7, 0.48, 12, 4, "gold", tilt=(90, 0, 0))

    ring0 = gm.bone("ring0", (0, 18, 0), parent="core")
    ring0.add_torus((0, 18, 0), 8.2, 0.62, 20, 6, "gold", tilt=(20, 0, 0))
    for k in range(4):
        a = k * math.pi / 2.0
        p0 = (math.cos(a) * 8.4, 18 + math.sin(a) * 8.4, 0)
        p1 = (math.cos(a) * 11.4, 18 + math.sin(a) * 11.4, 0)
        ring0.add_feather(rot_xyz(p0, 20, 0, 0, (0, 18, 0)), rot_xyz(p1, 20, 0, 0, (0, 18, 0)), (0, 0, 0.3), 1.0, 0.42, "gold", segs=3)

    ring1 = gm.bone("ring1", (0, 18, 0), parent="core")
    ring1.add_torus((0, 18, 0), 10.6, 0.50, 20, 6, "gold", tilt=(-32, 65, 0))

    at.save(ASSETS / "textures/entity/solar_pylon.png", ASSETS / "textures/entity/solar_pylon_glowmask.png")
    gm.save(ASSETS_V4 / "geo/entity/solar_pylon.geo.json")


# ---------------------------------------------------------------------------
# 3. ELEMENTAL WISP (7 biome variants sharing one sculpted teardrop-moth mesh!)
# ---------------------------------------------------------------------------
def build_elemental_wisp():
    variants = {
        "fire":      ((186, 44, 14), (255, 132, 32), (255, 240, 162), (218, 162, 54)),
        "water":     ((16, 78, 178), (58, 176, 248), (206, 248, 255), (176, 212, 232)),
        "ice":       ((64, 142, 204), (156, 224, 252), (242, 254, 255), (202, 228, 244)),
        "lightning": ((104, 34, 182), (188, 102, 255), (248, 228, 255), (236, 206, 102)),
        "earth":     ((98, 66, 28), (188, 140, 68), (248, 220, 152), (178, 148, 86)),
        "nature":    ((24, 108, 42), (76, 206, 94), (212, 255, 184), (188, 212, 108)),
        "wind":      ((46, 132, 128), (138, 232, 214), (236, 255, 250), (208, 236, 230)),
    }
    gm_ref = None
    for el, (dk, md, cr, fil) in variants.items():
        at = PainterlyAtlas()
        at.add_crystal("core", dk, md, cr, glow_alpha=235)
        at.add_feather("wing", dk, md, cr, glow_tip=cr, glow_alpha=200)
        at.add_gold("filigree", lerp_rgb(fil, (28, 26, 36), 0.55), fil, lerp_rgb(fil, (255, 255, 255), 0.45), filigree=False)
        if gm_ref is None:
            gm = V4GeoModel("geometry.elemental_wisp", 2.5, 2.5, 0.7, at)
            core = gm.bone("core", (0, 8, 0))
            # Sculpted teardrop crystal heart
            core.add_lathe_y(
                [(-4.6, 0.25), (-2.2, 2.2), (0.6, 3.6), (3.0, 3.1), (4.8, 1.3), (5.8, 0.25)],
                10, "core", center=(0, 8.0, 0)
            )
            # Delicate filigree cradle ribs around core
            for deg in (0, 120, 240):
                a = math.radians(deg)
                pts = [
                    (math.cos(a) * 1.4, 4.0, math.sin(a) * 1.4),
                    (math.cos(a) * 4.3, 8.2, math.sin(a) * 4.3),
                    (math.cos(a) * 1.8, 12.6, math.sin(a) * 1.8),
                ]
                core.add_tube_spline(pts, [0.40, 0.56, 0.34], 6, "filigree")
            # 3 trailing energy wisps downward-back
            for ox, oz, ln in ((0.0, 0.5, 5.6), (-1.4, 1.0, 4.2), (1.4, 1.0, 4.2)):
                core.add_feather((ox, 5.4, oz), (ox * 1.3, 5.4 - ln, oz + 2.8), (0, -0.6, 0.8), 1.15, 0.34, "wing", segs=5)
            # 4 sculpted crystal butterfly/moth wings (upper large + lower delicate)
            for side in (-1.0, 1.0):
                core.add_feather((side * 3.0, 9.2, 0.8), (side * 12.2, 14.8, 3.6), (side * 0.8, 2.4, 0.8), 3.3, 0.42, "wing", segs=6)
                core.add_feather((side * 2.8, 7.6, 1.0), (side * 8.8, 4.4, 3.2), (side * 0.5, 0.9, 0.6), 2.1, 0.34, "wing", segs=5)
            orbit = gm.bone("orbit", (0, 8, 0), parent="core")
            orbit.add_torus((0, 8.0, 0), 6.2, 0.30, 18, 5, "filigree", tilt=(68, 18, 0))
            for k in range(3):
                a = k * 2.0 * math.pi / 3.0
                pt = rot_xyz((math.cos(a) * 6.4, 8.0 + math.sin(a) * 6.4, 0), 68, 18, 0, (0, 8.0, 0))
                orbit.add_gem(pt, 0.85, 1.15, 0.85, 6, "core")
            gm.save(ASSETS_V4 / "geo/entity/elemental_wisp.geo.json")
            gm_ref = True
        at.save(ASSETS / f"textures/entity/elemental_wisp_{el}.png",
                ASSETS / f"textures/entity/elemental_wisp_{el}_glowmask.png")


# ---------------------------------------------------------------------------
# 4. UMBRAL STALKER — Lean hunched void assassin, curved horns, mantis scythe-blades
# ---------------------------------------------------------------------------
def build_umbral_stalker():
    at = PainterlyAtlas()
    at.add_metal("obsidian", (24, 18, 40), (68, 48, 102), (146, 108, 198))
    at.add_metal("void_blade", (34, 18, 56), (118, 58, 196), (222, 166, 255), glow_edge=(236, 164, 255), glow_alpha=245)
    at.add_fabric("cloak", (18, 12, 32), (48, 30, 74), (96, 58, 142), trim_col=(182, 102, 252))
    at.add_gold("brass", (72, 48, 102), (152, 108, 198), (226, 192, 255), filigree=False)
    at.add_crystal("void_heart", (76, 24, 146), (168, 72, 252), (248, 214, 255), glow_alpha=245)
    at.add_emissive_slit("eyes", (24, 14, 38), (236, 148, 255), horizontal_slit=True)

    gm = V4GeoModel("geometry.umbral_stalker", 3, 3.5, 1.1, at)
    body = gm.bone("body", (0, 15, 0))
    # Lean sculpted ribbed obsidian torso (leaning slightly forward -Z for predatory hunch)
    body.add_lathe_y([(13.5, 2.2), (17.5, 3.2), (22.0, 4.4), (25.5, 4.8), (27.2, 2.8)], 8, "obsidian", sz=0.68, tilt=(8, 0, 0))
    body.add_gem((0, 21.8, -3.1), 1.4, 2.1, 0.85, 6, "void_heart")
    # Jagged high shoulder collar / pauldrons
    for side in (-1.0, 1.0):
        body.add_feather((side * 3.6, 25.0, -0.6), (side * 8.2, 27.6, 2.8), (side * 0.6, 1.4, 0.5), 2.4, 0.72, "obsidian", segs=4)
    # Tattered cowl collar behind head
    body.add_tube_spline([(-4.5, 26.2, -1.0), (-4.0, 29.5, 2.4), (0, 31.2, 3.4), (4.0, 29.5, 2.4), (4.5, 26.2, -1.0)],
                         [0.55, 0.75, 0.90, 0.75, 0.55], 5, "cloak")

    # Angular demonic hooded helm + sweeping curved crescent horns + glowing violet visor eyes
    head = gm.bone("head", (0, 27.5, -1.2), parent="body")
    head.add_lathe_y([(26.8, 2.3), (28.8, 3.1), (31.8, 3.3), (34.0, 2.2), (35.2, 0.6)], 8, "obsidian", sz=1.18, tilt=(10, 0, 0))
    head.add_gem((-1.15, 30.2, -3.55), 0.72, 0.42, 0.45, 6, "void_heart")
    head.add_gem((1.15, 30.2, -3.55), 0.72, 0.42, 0.45, 6, "void_heart")
    # Twin long smooth curved horns sweeping back-and-up (+Z, +Y)
    for side in (-1.0, 1.0):
        hpts = [
            (side * 2.2, 32.6, -0.6),
            (side * 4.4, 36.2, 1.6),
            (side * 5.2, 40.4, 4.4),
            (side * 3.8, 43.2, 7.6),
        ]
        head.add_tube_spline(hpts, [1.05, 0.78, 0.48, 0.14], 6, "brass")

    # Digitigrade armored greaves (leg_l / leg_r)
    for side, name in ((-1.0, "leg_l"), (1.0, "leg_r")):
        lg = gm.bone(name, (side * 2.8, 14.0, 0), parent="body")
        lpts = [(side * 2.8, 14.0, 0.0), (side * 3.2, 9.2, -1.6), (side * 2.9, 4.5, 1.2), (side * 2.9, 0.4, -0.8)]
        lg.add_tube_spline(lpts, [1.75, 1.25, 0.95, 1.15], 7, "obsidian")
        # Foot talon
        lg.add_feather((side * 2.9, 1.2, -0.6), (side * 2.9, 0.3, -3.4), (0, 0.3, 0), 0.85, 0.38, "brass", segs=3)

    # Arms fused into sweeping curved diamond-beveled Void Mantis Scythe-Blades (sweeping forward -Z!)
    for side, name in ((-1.0, "arm_l"), (1.0, "arm_r")):
        arm = gm.bone(name, (side * 5.2, 24.5, -0.6), parent="body")
        arm.add_tube_spline([(side * 5.0, 24.5, -0.6), (side * 6.8, 19.6, -1.4), (side * 6.6, 15.8, -3.6)],
                            [1.45, 1.12, 0.92], 7, "obsidian")
        # Sweeping mantis scythe blade extending forward (-Z) and curving downward/inward
        st = [
            ((side * 6.6, 16.0, -3.2), 1.35, 0.42, 0, (0, 1, 0)),
            ((side * 7.2, 13.8, -7.8), 1.75, 0.46, 0, (0, 1, 0)),
            ((side * 6.4, 9.8, -12.6), 1.35, 0.38, 0, (0, 1, 0)),
            ((side * 4.8, 5.2, -16.2), 0.68, 0.25, 0, (0, 1, 0)),
            ((side * 3.4, 2.2, -18.0), 0.14, 0.12, 0, (0, 1, 0)),
        ]
        arm.add_ribbon_blade(st, "void_blade")

    # 3 gracefully tapering sweeping shadow cloak tendrils trailing behind (+Z)
    for idx, (ox, ln, lift) in enumerate(((-3.0, 16.0, -1.0), (0.0, 19.0, 0.2), (3.0, 16.0, -1.0))):
        td = gm.bone(f"tendril_{idx}", (ox, 17.5, 2.4), parent="body")
        td.add_feather((ox, 18.0, 2.4), (ox * 1.45, 5.0 + lift, 2.4 + ln * 0.72), (ox * 0.2, 1.8, 3.0), 1.9, 0.32, "cloak", segs=5)

    at.save(ASSETS / "textures/entity/umbral_stalker.png", ASSETS / "textures/entity/umbral_stalker_glowmask.png")
    gm.save(ASSETS_V4 / "geo/entity/umbral_stalker.geo.json")


# ---------------------------------------------------------------------------
# 5. SOLAR SENTINEL — Winged Cathedral Templar Knight, kite shield, fluted lance
# ---------------------------------------------------------------------------
def build_solar_sentinel():
    at = PainterlyAtlas()
    at.add_marble("marble", (152, 146, 140), (232, 224, 212), (255, 250, 242), (186, 166, 128))
    at.add_gold("gold", filigree=True)
    at.add_gold("gold_bright", (142, 98, 28), (242, 198, 86), (255, 244, 174), filigree=False)
    at.add_fabric("surcoat", (112, 22, 28), (182, 38, 44), (228, 72, 68), trim_col=(244, 204, 96))
    at.add_crystal("sun_gem", (196, 118, 16), (255, 196, 56), (255, 250, 212), glow_alpha=240)
    at.add_metal("lance", (166, 152, 120), (238, 226, 188), (255, 252, 232), glow_edge=(255, 236, 142), glow_alpha=190)
    at.add_emissive_slit("visor", (42, 30, 18), (255, 236, 134), horizontal_slit=True)

    gm = V4GeoModel("geometry.solar_sentinel", 3.5, 4.0, 1.3, at)
    body = gm.bone("body", (0, 16, 0))
    # Heroic sculpted gilded-marble cuirass
    body.add_lathe_y([(16.0, 3.8), (20.0, 4.6), (25.5, 6.2), (29.5, 6.9), (31.5, 4.6)], 8, "marble", sz=0.72)
    body.add_torus((0, 22.8, 0), 5.3, 0.72, 14, 4, "gold", tilt=(90, 0, 0))
    body.add_gem((0, 25.8, -4.65), 1.85, 2.35, 0.9, 6, "sun_gem")
    # Draped crimson-gold front & back surcoat tabards
    for fz in (-1.0, 1.0):
        body.add_ribbon_blade(
            [((0, 17.0, fz * 3.5), 3.3, 0.36, 0, (0, 0, fz)),
             ((0, 11.2, fz * 3.9), 3.7, 0.32, 0, (0, 0, fz)),
             ((0, 6.0, fz * 4.2), 2.5, 0.24, 0, (0, 0, fz))],
            "surcoat"
        )
    # Winged cathedral pauldrons
    for side in (-1.0, 1.0):
        body.add_gem((side * 7.2, 29.0, 0.0), 2.8, 2.4, 2.6, 8, "gold")
        body.add_feather((side * 6.8, 30.2, 0.4), (side * 12.2, 34.4, 2.4), (side * 1.0, 1.8, 0.6), 2.2, 0.55, "gold_bright", segs=4)

    # Pointed Gothic sallet/barbute helm + swept crimson-gold horsehair plume
    head = gm.bone("head", (0, 32.0, 0), parent="body")
    head.add_lathe_y([(31.2, 2.8), (33.5, 3.6), (36.8, 3.8), (39.6, 2.8), (41.6, 0.7)], 8, "gold", sz=1.12)
    head.add_lathe_y([(34.6, 3.72), (35.9, 3.82)], 8, "visor", sz=1.12, cap_bottom=False, cap_top=False)
    head.add_feather((0, 40.5, -0.2), (0, 38.2, 11.4), (0, 4.4, 2.2), 2.4, 0.85, "surcoat", segs=5)

    # Armored tapered greaves + knee guards
    for side, name in ((-1.0, "leg_l"), (1.0, "leg_r")):
        lg = gm.bone(name, (side * 3.1, 16.0, 0), parent="body")
        lg.add_tube_spline([(side * 3.1, 16.0, 0.0), (side * 3.2, 8.8, 0.2), (side * 3.2, 1.0, -0.4)],
                           [2.35, 1.75, 1.95], 8, "marble")
        lg.add_gem((side * 3.2, 9.2, -1.75), 1.5, 1.8, 0.85, 6, "gold")
        lg.add_feather((side * 3.2, 1.6, 0.0), (side * 3.2, 0.5, -4.0), (0, 0.6, 0), 1.6, 0.75, "gold", segs=3)

    # Left arm bearing curved convex Arched Gothic Kite Greatshield (facing -Z FRONT!)
    arm_l = gm.bone("arm_l", (-8.0, 28.0, 0), parent="body")
    arm_l.add_tube_spline([(-7.4, 28.0, 0.0), (-8.4, 21.6, -1.6), (-8.0, 17.6, -4.6)], [1.85, 1.45, 1.25], 8, "marble")
    arm_l.add_arched_shield((-7.6, 19.6, -6.5), 10.4, 20.0, 2.2, 1.15, "marble", "gold", face_dir=-1.0)

    # Right arm bearing Fluted Conical Sun-Lance + vamplate guard seated right on grip
    arm_r = gm.bone("arm_r", (8.0, 28.0, 0), parent="body")
    arm_r.add_tube_spline([(7.4, 28.0, 0.0), (8.8, 21.4, -1.6), (8.8, 17.2, -4.6)], [1.85, 1.45, 1.25], 8, "marble")
    # Vamplate guard cone centered properly at the lance grip (9.4, 17.4, -5.2)
    arm_r.add_lathe_y([(-1.6, 0.9), (0.6, 2.6), (1.8, 1.6)], 8, "gold", center=(9.4, 17.4, -5.2), tilt=(-78, 0, 0))
    # Fluted radiant lance pointing forward (-Z) and slightly upward
    arm_r.add_tube_spline([(9.4, 15.8, 4.4), (9.4, 17.4, -5.2), (9.4, 21.2, -26.5)], [0.85, 1.48, 0.14], 8, "lance")

    at.save(ASSETS / "textures/entity/solar_sentinel.png", ASSETS / "textures/entity/solar_sentinel_glowmask.png")
    gm.save(ASSETS_V4 / "geo/entity/solar_sentinel.geo.json")


# ---------------------------------------------------------------------------
# 6. ASTRAL ACOLYTE — Flared pleated celestial seer, crescent mask hood, astrolabe staff
# ---------------------------------------------------------------------------
def build_astral_acolyte():
    at = PainterlyAtlas()
    at.add_fabric("robe_indigo", (20, 24, 58), (44, 52, 118), (82, 92, 172), trim_col=(236, 194, 86), stars=True)
    at.add_fabric("robe_ivory", (166, 160, 152), (232, 224, 212), (252, 248, 240), trim_col=(238, 196, 86))
    at.add_gold("gold", filigree=True)
    at.add_crystal("star_gem", (58, 112, 218), (138, 202, 255), (242, 252, 255), glow_alpha=245)
    at.add_emissive_slit("eyes", (16, 16, 36), (176, 226, 255), horizontal_slit=True)

    gm = V4GeoModel("geometry.astral_acolyte", 3, 3.6, 1.2, at)
    body = gm.bone("body", (0, 14, 0))
    # Gracefully flared pleated celestial bell-robe (hovering cleanly above ground)
    body.add_lathe_y(
        [(2.5, 7.6), (6.5, 6.2), (12.0, 4.8), (18.5, 4.1), (22.5, 5.2), (25.0, 3.4)],
        12, "robe_ivory", cap_bottom=True, cap_top=True
    )
    # Starry-indigo outer draped stole / cape over shoulders and back (+Z)
    body.add_ribbon_blade(
        [((0, 24.4, 2.2), 5.6, 0.45, 0, (0, 0, 1)),
         ((0, 17.5, 4.2), 6.2, 0.42, 0, (0, 0, 1)),
         ((0, 9.5, 5.8), 6.8, 0.36, 0, (0, 0, 1)),
         ((0, 3.2, 6.6), 4.2, 0.25, 0, (0, 0, 1))],
        "robe_indigo"
    )
    # Ceremonial golden waist sash & front starry-indigo stole accent
    body.add_torus((0, 15.6, 0), 4.45, 0.56, 14, 4, "gold", tilt=(90, 0, 0))
    body.add_ribbon_blade(
        [((0, 23.0, -3.6), 1.85, 0.30, 0, (0, 0, -1)),
         ((0, 14.0, -4.8), 2.15, 0.28, 0, (0, 0, -1)),
         ((0, 5.2, -6.5), 1.55, 0.22, 0, (0, 0, -1))],
        "robe_indigo"
    )
    # Ceremonial arched golden shoulder mantle
    body.add_tube_spline([(-6.2, 22.8, -0.8), (-5.2, 26.2, 1.8), (0, 27.6, 2.8), (5.2, 26.2, 1.8), (6.2, 22.8, -0.8)],
                         [0.65, 0.85, 1.0, 0.85, 0.65], 6, "gold")
    # Draped flared sleeve left
    body.add_tube_spline([(-5.2, 23.0, -0.2), (-7.2, 18.2, -1.8), (-6.8, 15.6, -4.4)], [1.85, 2.35, 1.35], 8, "robe_ivory")
    # Right draped sleeve reaching toward staff
    body.add_tube_spline([(5.2, 23.0, -0.2), (7.6, 18.8, -1.6), (8.2, 17.2, -3.6)], [1.85, 2.25, 1.25], 8, "robe_ivory")

    # Deep pointed astrologer hood + shadowed face + glowing star eyes
    head = gm.bone("head", (0, 25.5, 0), parent="body")
    head.add_lathe_y(
        [(24.6, 3.0), (26.8, 3.7), (29.8, 3.6), (32.4, 2.2), (34.8, 0.4)],
        10, "robe_indigo", center=(0, 0, 0.4), sz=1.18
    )
    # Visible twin starlight eyes placed outside front face plane (-Z)
    head.add_gem((-1.15, 28.0, -3.75), 0.58, 0.42, 0.42, 6, "star_gem")
    head.add_gem((1.15, 28.0, -3.75), 0.58, 0.42, 0.42, 6, "star_gem")
    # Sculpted golden halo crown around hood brim
    head.add_torus((0, 28.0, -2.5), 3.6, 0.40, 16, 4, "gold", tilt=(0, 0, 0))

    # Starlight Astrolabe Scepter (staff bone)
    staff = gm.bone("staff", (8.4, 16.0, -3.8), parent="body")
    staff.add_tube_spline([(8.4, 2.0, -3.8), (8.4, 16.0, -3.8), (8.4, 29.0, -3.8)], [0.42, 0.62, 0.48], 8, "gold")
    staff.add_torus((8.4, 32.0, -3.8), 3.4, 0.36, 18, 5, "gold", tilt=(15, 22, 0))
    staff.add_gem((8.4, 32.0, -3.8), 1.65, 2.45, 1.65, 8, "star_gem")

    # Floating Celestial Armillary Halo behind shoulders (prayer_ring)
    pr = gm.bone("prayer_ring", (0, 26.5, 5.2), parent="body")
    pr.add_torus((0, 26.5, 5.2), 10.6, 0.46, 20, 6, "gold", tilt=(14, 0, 0))
    for k in range(6):
        a = k * math.pi / 3.0
        pt = rot_xyz((math.cos(a) * 10.8, 26.5 + math.sin(a) * 10.8, 5.2), 14, 0, 0, (0, 26.5, 5.2))
        pr.add_gem(pt, 0.85, 1.25, 0.65, 6, "star_gem")

    at.save(ASSETS / "textures/entity/astral_acolyte.png", ASSETS / "textures/entity/astral_acolyte_glowmask.png")
    gm.save(ASSETS_V4 / "geo/entity/astral_acolyte.geo.json")


# ---------------------------------------------------------------------------
# 7. EQUINOX STAFF-SCYTHE — Fluted polearm, dual astrolabe orb, ONE continuous Bezier blade
# ---------------------------------------------------------------------------
def build_equinox_staff_scythe():
    at = PainterlyAtlas()
    at.add_metal("obsidian", (22, 16, 34), (58, 42, 86), (118, 86, 164))
    at.add_gold("gold", filigree=True)
    at.add_crystal("sun_gem", (206, 122, 18), (255, 198, 62), (255, 250, 214), glow_alpha=245)
    at.add_metal("scythe_blade", (38, 20, 68), (124, 62, 196), (226, 214, 248), glow_edge=(222, 136, 255), glow_alpha=240)
    at.add_fabric("grip", (48, 26, 34), (88, 48, 58), (138, 86, 78), trim_col=(236, 190, 76))

    gm = V4GeoModel("geometry.equinox_staff_scythe", 3.5, 4.5, 1.0, at)
    root = gm.bone("root", (0, 0, 0))
    # Fluted octagonal polearm shaft (-13..+24)
    root.add_lathe_y(
        [(-14.5, 0.25), (-11.0, 1.28), (-8.5, 0.88), (2.0, 0.82), (9.0, 0.92),
         (18.5, 0.88), (21.5, 1.48), (24.0, 1.15)],
        8, "obsidian"
    )
    # Wrapped leather-gold center grip & ornamental collars
    root.add_lathe_y([(-3.5, 1.02), (4.5, 1.02)], 8, "grip")
    root.add_torus((0, 4.8, 0), 1.15, 0.34, 12, 4, "gold", tilt=(90, 0, 0))
    root.add_torus((0, -3.8, 0), 1.15, 0.34, 12, 4, "gold", tilt=(90, 0, 0))
    root.add_torus((0, 21.8, 0), 1.65, 0.44, 12, 4, "gold", tilt=(90, 0, 0))
    # Twin-wing solar-lunar collar guard flanking the head
    for side in (-1.0, 1.0):
        root.add_feather((side * 0.9, 21.6, 0), (side * 5.2, 24.4, 0), (side * 0.5, 1.2, 0), 1.05, 0.35, "gold", segs=4)

    # Solar Sun-Orb + 2 intersecting 20-segment beveled golden astrolabe rings + 4 needle rays
    orb = gm.bone("solar_orb", (0, 27.5, 0), parent="root")
    orb.add_gem((0, 27.5, 0), 2.45, 2.45, 2.45, 10, "sun_gem")
    orb.add_torus((0, 27.5, 0), 4.6, 0.44, 20, 6, "gold", tilt=(0, 0, 0))
    orb.add_torus((0, 27.5, 0), 5.6, 0.34, 20, 6, "gold", tilt=(28, 72, 0))
    for k in range(4):
        a = k * math.pi / 2.0
        orb.add_feather((math.cos(a) * 4.8, 27.5 + math.sin(a) * 4.8, 0),
                        (math.cos(a) * 7.8, 27.5 + math.sin(a) * 7.8, 0),
                        (0, 0, 0.2), 0.55, 0.25, "gold", segs=3)

    # ONE CONTINUOUS 14-STATION BEZIER-LOFTED CRESCENT WAR-SCYTHE BLADE (zero detached bones!)
    blade = gm.bone("scythe_blade", (0, 24.0, 0), parent="root")
    stations = []
    p0, p1, p2, p3 = (0.0, 23.8, 0.0), (0.2, 32.0, 0.0), (4.8, 39.6, 0.0), (14.2, 40.6, 0.0)
    n_st = 14
    for i in range(n_st):
        t = i / (n_st - 1)
        pt = bezier3(p0, p1, p2, p3, t)
        # Heroic katana-scythe taper: slim tang -> broad crescent belly -> needle tip
        hw = 0.85 + 2.15 * math.sin(t ** 0.72 * math.pi)
        if t > 0.75:
            hw *= max(0.06, 1.0 - ((t - 0.75) / 0.25) ** 1.35)
        ht = max(0.08, 0.52 * (1.0 - t * 0.78))
        stations.append((pt, hw, ht, 0.0, (0.0, 0.0, 1.0)))
    blade.add_ribbon_blade(stations, "scythe_blade")
    # Ornate dorsal crescent spine rib along inner curve
    spine_pts = [bezier3((0.0, 23.8, 0.0), (-0.8, 31.6, 0.0), (3.4, 38.0, 0.0), (10.4, 39.4, 0.0), i / 8) for i in range(9)]
    blade.add_tube_spline(spine_pts, [0.48 - 0.04 * i for i in range(9)], 5, "gold")

    at.save(ASSETS / "textures/entity/equinox_staff_scythe.png",
            ASSETS / "textures/entity/equinox_staff_scythe_glowmask.png")
    gm.save(ASSETS_V4 / "geo/item/equinox_staff_scythe.geo.json")

    # Update animation JSON so scythe_blade collapses completely in Staff mode & unfolds cleanly in Scythe mode
    anim_path = ASSETS / "animations/item/equinox_staff_scythe.animation.json"
    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle_staff": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "solar_orb": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, 360, 0]}, "scale": [1, 1, 1]},
                    "scythe_blade": {"rotation": [0, 0, 0], "scale": [0.01, 0.01, 0.01]},
                },
            },
            "idle_scythe": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "solar_orb": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, -360, 0]}, "scale": [0.68, 0.68, 0.68]},
                    "scythe_blade": {"rotation": [0, 0, -82], "scale": [1.05, 1.05, 1.0]},
                },
            },
            "transform_to_scythe": {
                "animation_length": 0.45,
                "bones": {
                    "solar_orb": {"scale": {"0.0": [1, 1, 1], "0.45": [0.68, 0.68, 0.68]}},
                    "scythe_blade": {"rotation": {"0.0": [0, 0, 0], "0.45": [0, 0, -82]},
                                     "scale": {"0.0": [0.01, 0.01, 0.01], "0.45": [1.05, 1.05, 1.0]}},
                },
            },
            "transform_to_staff": {
                "animation_length": 0.45,
                "bones": {
                    "solar_orb": {"scale": {"0.0": [0.68, 0.68, 0.68], "0.45": [1, 1, 1]}},
                    "scythe_blade": {"rotation": {"0.0": [0, 0, -82], "0.45": [0, 0, 0]},
                                     "scale": {"0.0": [1.05, 1.05, 1.0], "0.45": [0.01, 0.01, 0.01]}},
                },
            },
            "cast_pulse": {
                "animation_length": 0.35,
                "bones": {"solar_orb": {"scale": {"0.0": [1, 1, 1], "0.18": [1.32, 1.32, 1.32], "0.35": [1, 1, 1]}}},
            },
        },
    }
    anim_path.write_text(json.dumps(anim, indent=2), encoding="utf-8")


# ---------------------------------------------------------------------------
# 8. EQUINOX FORGE — Sculpted stepped celestial altar + painterly 64x64 textures
# ---------------------------------------------------------------------------
def build_equinox_forge_block():
    tex_dir = ASSETS / "textures/block"
    tex_dir.mkdir(parents=True, exist_ok=True)

    # Top inlaid Solar-Lunar astrolabe disc (64x64 painterly)
    top = Image.new("RGBA", (64, 64), (22, 18, 34, 255))
    d = ImageDraw.Draw(top)
    d.rectangle([0, 0, 63, 63], outline=(232, 186, 76, 255), width=3)
    d.rectangle([4, 4, 59, 59], outline=(104, 72, 26, 255), width=1)
    d.ellipse([7, 7, 56, 56], outline=(246, 210, 108, 255), width=2)
    d.ellipse([12, 12, 51, 51], fill=(32, 24, 48, 255), outline=(188, 148, 62, 255), width=1)
    d.pieslice([15, 15, 48, 48], 90, 270, fill=(252, 216, 98, 255))
    d.pieslice([15, 15, 48, 48], 270, 90, fill=(144, 68, 232, 255))
    d.ellipse([25, 25, 38, 38], fill=(18, 12, 28, 255), outline=(255, 244, 198, 255), width=2)
    for k in range(8):
        a = k * math.pi / 4.0
        d.line([(31.5 + math.cos(a) * 20, 31.5 + math.sin(a) * 20),
                (31.5 + math.cos(a) * 26, 31.5 + math.sin(a) * 26)], fill=(255, 224, 124, 255), width=2)
    top.save(tex_dir / "equinox_forge_top.png")

    # Side carved obsidian & runic twilight inlay (64x64)
    side = Image.new("RGBA", (64, 64), (26, 22, 38, 255))
    ds = ImageDraw.Draw(side)
    for y in range(64):
        shade = 24 + int(10 * math.sin(y / 64.0 * math.pi))
        ds.line([(0, y), (63, y)], fill=(shade, shade - 4, shade + 14, 255))
    ds.rectangle([0, 0, 63, 6], fill=(228, 182, 74, 255))
    ds.rectangle([0, 6, 63, 8], fill=(122, 84, 26, 255))
    ds.rectangle([0, 56, 63, 63], fill=(196, 152, 58, 255))
    ds.rectangle([24, 14, 39, 50], fill=(18, 12, 30, 255), outline=(232, 186, 78, 255), width=2)
    ds.polygon([(31, 18), (36, 32), (31, 46), (27, 32)], fill=(182, 108, 255, 255))
    ds.polygon([(31, 22), (34, 32), (31, 42), (29, 32)], fill=(255, 232, 148, 255))
    side.save(tex_dir / "equinox_forge_side.png")

    # Core glowing crystal texture (32x32)
    core = Image.new("RGBA", (32, 32), (96, 48, 178, 255))
    dc = ImageDraw.Draw(core)
    dc.ellipse([4, 4, 27, 27], fill=(192, 118, 255, 255))
    dc.ellipse([10, 10, 21, 21], fill=(255, 238, 168, 255))
    core.save(tex_dir / "equinox_forge_core.png")

    # Burnished beveled gold (32x32)
    gold = Image.new("RGBA", (32, 32), (222, 174, 66, 255))
    dg = ImageDraw.Draw(gold)
    dg.rectangle([0, 0, 31, 31], outline=(255, 234, 142, 255), width=2)
    dg.rectangle([2, 2, 29, 29], outline=(138, 96, 26, 255), width=1)
    gold.save(tex_dir / "equinox_forge_gold.png")

    model = {
        "credit": "Duality v4.0.1 Sculpted Equinox Forge Altar",
        "textures": {
            "top": "duality:block/equinox_forge_top",
            "side": "duality:block/equinox_forge_side",
            "gold": "duality:block/equinox_forge_gold",
            "core": "duality:block/equinox_forge_core",
            "particle": "duality:block/equinox_forge_top",
        },
        "elements": [
            # Wide stepped base plinth
            {"from": [0.5, 0, 0.5], "to": [15.5, 2, 15.5],
             "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west", "down")} | {"up": {"texture": "#gold"}}},
            {"from": [2, 2, 2], "to": [14, 3.6, 14],
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "up")}},
            # Recessed central luminous twilight core
            {"from": [5.5, 3.6, 5.5], "to": [10.5, 11.4, 10.5],
             "faces": {f: {"texture": "#core"} for f in ("north", "south", "east", "west")}},
            # 4 corner carved gilded buttress pillars
            *[
                {"from": [x, 3.6, z], "to": [x + 2.6, 12.2, z + 2.6],
                 "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west")} | {"up": {"texture": "#gold"}}}
                for x, z in [(2.2, 2.2), (11.2, 2.2), (2.2, 11.2), (11.2, 11.2)]
            ],
            # Beveled overhanging upper altar dais
            {"from": [1.0, 11.4, 1.0], "to": [15.0, 13.0, 15.0],
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "down")}},
            {"from": [0.5, 13.0, 0.5], "to": [15.5, 15.2, 15.5],
             "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west")} | {"up": {"texture": "#top"}}},
            # Raised Solar-Lunar compass plate
            {"from": [2.5, 15.2, 2.5], "to": [13.5, 16.0, 13.5],
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west")} | {"up": {"texture": "#top"}}},
            # 4 angled gilded cradle prongs reaching gently up around the floating weapon
            {"from": [1.4, 14.8, 1.4], "to": [3.0, 18.8, 3.0],
             "rotation": {"origin": [2.2, 15.0, 2.2], "axis": "z", "angle": -22.5},
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "up", "down")}},
            {"from": [13.0, 14.8, 1.4], "to": [14.6, 18.8, 3.0],
             "rotation": {"origin": [13.8, 15.0, 2.2], "axis": "z", "angle": 22.5},
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "up", "down")}},
            {"from": [1.4, 14.8, 13.0], "to": [3.0, 18.8, 14.6],
             "rotation": {"origin": [2.2, 15.0, 13.8], "axis": "z", "angle": -22.5},
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "up", "down")}},
            {"from": [13.0, 14.8, 13.0], "to": [14.6, 18.8, 14.6],
             "rotation": {"origin": [13.8, 15.0, 13.8], "axis": "z", "angle": 22.5},
             "faces": {f: {"texture": "#gold"} for f in ("north", "south", "east", "west", "up", "down")}},
        ],
    }
    (ASSETS / "models/block/equinox_forge.json").write_text(json.dumps(model, indent=2), encoding="utf-8")
    print("  block equinox_forge.json + 64x64 painterly textures updated")


if __name__ == "__main__":
    print("Building Duality v4.0.1 sculpted poly_mesh GeckoLib models & painterly 512x512 atlases...")
    build_dawn_seraph()
    build_solar_pylon()
    build_elemental_wisp()
    build_umbral_stalker()
    build_solar_sentinel()
    build_astral_acolyte()
    build_equinox_staff_scythe()
    build_equinox_forge_block()
    print("DONE — zero cubes, zero non-zero bone rest rotations, animated 32x192 item icons untouched.")
