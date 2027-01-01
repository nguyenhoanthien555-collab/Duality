#!/usr/bin/env python3
"""Shared AAA Sculpting & 1024x1024 AO-Baked Painterly Material Library for Duality v4.1.0 (`duality_v4`).

Used by all 4 Neon sculpting workers:
  - tools/v4/build_equinox_staff_scythe.py
  - tools/v4/build_dawn_seraph_and_pylon.py
  - tools/v4/build_stalker_and_wisp.py
  - tools/v4/build_sentinel_and_acolyte.py

Strict GeckoLib 4 (`V4PolyMeshGeoModelFactory` / `V4MeshQuads`) contracts:
  - format_version "1.12.0", texture_width 1024, texture_height 1024
  - ZERO Bedrock cubes, ZERO non-zero bone rest rotations
  - Flat positions / normals / uvs arrays, normalized_uvs = false
  - X-mirrored internal space (-x/16, y/16, z/16) -> winding reversed once on export!
  - Orientation: -Z = FRONT, +Z = BACK, +Y = UP
"""
from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS_V4 = ROOT / "src" / "main" / "resources" / "assets" / "duality_v4"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "duality"
TEX_SIZE = 1024

Vec3 = Tuple[float, float, float]
Vec2 = Tuple[float, float]
RGB = Tuple[int, int, int]


# ---------------------------------------------------------------------------
# Vector & Curve Math
# ---------------------------------------------------------------------------
def v_add(a: Vec3, b: Vec3) -> Vec3: return (a[0] + b[0], a[1] + b[1], a[2] + b[2])
def v_sub(a: Vec3, b: Vec3) -> Vec3: return (a[0] - b[0], a[1] - b[1], a[2] - b[2])
def v_scale(a: Vec3, s: float) -> Vec3: return (a[0] * s, a[1] * s, a[2] * s)
def v_dot(a: Vec3, b: Vec3) -> float: return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def v_cross(a: Vec3, b: Vec3) -> Vec3:
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def v_len(a: Vec3) -> float: return math.sqrt(v_dot(a, a))
def v_norm(a: Vec3) -> Vec3:
    l = v_len(a)
    return (0.0, 1.0, 0.0) if l < 1.0e-9 else (a[0] / l, a[1] / l, a[2] / l)
def lerp(a: float, b: float, t: float) -> float: return a + (b - a) * t
def lerp_v3(a: Vec3, b: Vec3, t: float) -> Vec3: return (lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t))
def lerp_rgb(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (int(round(a[0] + (b[0] - a[0]) * t)),
            int(round(a[1] + (b[1] - a[1]) * t)),
            int(round(a[2] + (b[2] - a[2]) * t)))


def rot_xyz(p: Vec3, rx: float = 0.0, ry: float = 0.0, rz: float = 0.0, pivot: Vec3 = (0.0, 0.0, 0.0)) -> Vec3:
    x, y, z = p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2]
    if rx:
        a = math.radians(rx); c, s = math.cos(a), math.sin(a)
        y, z = y * c - z * s, y * s + z * c
    if ry:
        a = math.radians(ry); c, s = math.cos(a), math.sin(a)
        x, z = x * c + z * s, -x * s + z * c
    if rz:
        a = math.radians(rz); c, s = math.cos(a), math.sin(a)
        x, y = x * c - y * s, x * s + y * c
    return (x + pivot[0], y + pivot[1], z + pivot[2])


def bezier3(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: float) -> Vec3:
    u = 1.0 - t
    return (
        u**3 * p0[0] + 3 * u**2 * t * p1[0] + 3 * u * t**2 * p2[0] + t**3 * p3[0],
        u**3 * p0[1] + 3 * u**2 * t * p1[1] + 3 * u * t**2 * p2[1] + t**3 * p3[1],
        u**3 * p0[2] + 3 * u**2 * t * p1[2] + 3 * u * t**2 * p2[2] + t**3 * p3[2],
    )


def catmull_rom(ctrl: Sequence[Vec3], samples_per_seg: int = 5) -> List[Vec3]:
    if len(ctrl) < 3:
        return list(ctrl)
    pts = [ctrl[0]] + list(ctrl) + [ctrl[-1]]
    out: List[Vec3] = []
    for i in range(1, len(pts) - 2):
        p0, p1, p2, p3 = pts[i - 1], pts[i], pts[i + 1], pts[i + 2]
        for s in range(samples_per_seg):
            t = s / samples_per_seg
            t2, t3 = t * t, t * t * t
            out.append(tuple(
                0.5 * ((2 * p1[k]) + (-p0[k] + p2[k]) * t +
                       (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2 +
                       (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3)
                for k in range(3)
            ))
    out.append(ctrl[-1])
    return out


def frame_along(tangent: Vec3, up_hint: Vec3 = (0.0, 0.0, 1.0)) -> Tuple[Vec3, Vec3, Vec3]:
    t = v_norm(tangent)
    if abs(v_dot(t, up_hint)) > 0.92:
        up_hint = (1.0, 0.0, 0.0) if abs(t[0]) < 0.8 else (0.0, 1.0, 0.0)
    right = v_norm(v_cross(up_hint, t))
    up = v_norm(v_cross(t, right))
    return right, up, t


def write_json(path: Path, data: dict, compact: bool = False):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, separators=(",", ":")) if compact else json.dumps(data, indent=2)
    path.write_text(text, encoding="utf-8")


# ---------------------------------------------------------------------------
# 1024x1024 AO-Baked Painterly Material Atlas (4x4 grid of 256x256 tiles)
# ---------------------------------------------------------------------------
class StudioAtlas1024:
    """High-res 1024x1024 painterly material atlas (16 tiles x 256x256, 8px inset bleed guard)."""

    def __init__(self, tex_size: int = TEX_SIZE):
        self.size = tex_size
        self.cell = tex_size // 4  # 256
        self.rgb = np.zeros((tex_size, tex_size, 4), dtype=np.uint8)
        self.rgb[:, :, 3] = 255
        self.glow = np.zeros((tex_size, tex_size, 4), dtype=np.uint8)
        self.slots: Dict[str, Tuple[float, float, float, float]] = {}
        self.next_slot = 0

    def _slot(self, name: str, tile: np.ndarray, glow_tile: Optional[np.ndarray] = None):
        s = self.next_slot
        assert s < 16, f"Atlas full ({s})"
        self.next_slot += 1
        cx, cy = (s % 4) * self.cell, (s // 4) * self.cell
        self.rgb[cy:cy + self.cell, cx:cx + self.cell] = tile
        if glow_tile is not None:
            self.glow[cy:cy + self.cell, cx:cx + self.cell] = glow_tile
        pad = 8.0
        self.slots[name] = (cx + pad, cy + pad, cx + self.cell - pad, cy + self.cell - pad)

    def _grid(self):
        l = np.linspace(0.0, 1.0, self.cell, dtype=np.float32)
        return np.meshgrid(l, l, indexing="xy")

    def _ramp(self, dk: RGB, md: RGB, hi: RGB, t: np.ndarray) -> np.ndarray:
        t = np.clip(t, 0.0, 1.0)
        lo, m, h = [np.array(c, np.float32) for c in (dk, md, hi)]
        t1 = np.clip(t / 0.52, 0.0, 1.0)[..., None]
        t2 = np.clip((t - 0.52) / 0.48, 0.0, 1.0)[..., None]
        col = np.where((t < 0.52)[..., None], lo + (m - lo) * t1, m + (h - m) * t2)
        out = np.zeros((self.cell, self.cell, 4), np.uint8)
        out[:, :, :3] = np.clip(col, 0, 255).astype(np.uint8)
        out[:, :, 3] = 255
        return out

    def add_custom_tile(self, name: str, tile_rgba: np.ndarray, glow_rgba: Optional[np.ndarray] = None):
        assert tile_rgba.shape == (self.cell, self.cell, 4), f"Expected {(self.cell, self.cell, 4)}"
        self._slot(name, tile_rgba, glow_rgba)

    def add_gold(self, name: str, dk: RGB = (92, 58, 14), md: RGB = (218, 168, 56),
                 hi: RGB = (255, 240, 168), filigree: bool = True, glow: float = 0.0):
        x, y = self._grid()
        sheen = 0.48 + 0.30 * np.sin((x * 1.6 - y * 1.1) * math.pi)
        brush = 0.035 * np.sin(x * 140.0) + 0.02 * np.cos(y * 36.0 + x * 12.0)
        ao = 0.72 + 0.28 * np.sin(np.clip(y, 0.0, 1.0) * math.pi)
        t = (sheen + brush) * ao
        if filigree:
            band = np.exp(-((np.abs(y - 0.5) - 0.30) / 0.018) ** 2) * 0.30
            vine = np.exp(-((np.sin(x * math.pi * 6.0) * 0.095 + 0.5 - y) / 0.020) ** 2) * 0.26
            bead = np.exp(-(((np.sin(x * math.pi * 12.0) - 1.0) ** 2) * 0.4 + ((y - 0.5) / 0.04) ** 2)) * 0.20
            t = t + band + vine + bead
        tile = self._ramp(dk, md, hi, t)
        gt = None
        if glow > 0.0:
            gt = np.zeros_like(tile)
            mask = (np.abs(y - 0.5) < 0.024) & (np.abs(x - 0.5) < 0.44)
            gt[mask, :3] = hi
            gt[mask, 3] = int(255 * glow)
        self._slot(name, tile, gt)

    def add_marble(self, name: str, dk: RGB = (128, 122, 118), md: RGB = (228, 222, 210),
                   hi: RGB = (252, 248, 240), vein: RGB = (176, 152, 112), gold_trim: bool = False):
        x, y = self._grid()
        turb = (0.07 * np.sin(x * 11.0 + y * 8.0) + 0.04 * np.sin(x * 27.0 - y * 21.0)
                + 0.025 * np.sin(y * 52.0 + x * 19.0) + 0.015 * np.cos(x * 84.0 - y * 68.0))
        ao = 0.74 + 0.26 * (1.0 - np.abs(y - 0.46))
        tile = self._ramp(dk, md, hi, (0.58 + turb) * ao)
        vn1 = np.exp(-((np.sin((x * 3.1 + y * 2.0 + turb * 4.2) * math.pi)) / 0.055) ** 2) * 0.52
        vn2 = np.exp(-((np.sin((x * 5.3 - y * 3.4 + turb * 3.1) * math.pi)) / 0.04) ** 2) * 0.28
        vn = np.clip(vn1 + vn2, 0.0, 0.65)[..., None]
        vc = np.array(vein, np.float32)
        tile[:, :, :3] = np.clip(tile[:, :, :3] * (1.0 - vn) + vc * vn, 0, 255).astype(np.uint8)
        if gold_trim:
            edge = (x < 0.045) | (x > 0.955) | (y < 0.045) | (y > 0.955)
            tile[edge, :3] = (232, 188, 78)
        self._slot(name, tile)

    def add_metal(self, name: str, dk: RGB, md: RGB, hi: RGB,
                  glow_edge: Optional[RGB] = None, fuller: bool = False,
                  trim_hairline: Optional[RGB] = None, scratched: bool = True):
        x, y = self._grid()
        sheen = 0.36 + 0.32 * np.sin((x * 1.45 + y * 0.48) * math.pi)
        brush = 0.03 * np.sin(y * 120.0 + x * 9.0)
        hammer = 0.03 * np.sin(x * 26.0 + y * 17.0) * np.cos(y * 23.0 - x * 13.0) if scratched else 0.0
        t = sheen + brush + hammer
        if fuller:
            fuller_dip = np.exp(-((x - 0.28) / 0.12) ** 2) * 0.48
            edge_rise = np.clip((x - 0.60) / 0.40, 0.0, 1.0) ** 1.35 * 0.72
            t = t - fuller_dip + edge_rise
        tile = self._ramp(dk, md, hi, t)
        if trim_hairline is not None:
            hl = (np.exp(-((x - 0.13) / 0.012) ** 2) + np.exp(-((x - 0.43) / 0.010) ** 2))
            hl = np.clip(hl * 0.88, 0.0, 1.0)[..., None]
            tc = np.array(trim_hairline, np.float32)
            tile[:, :, :3] = np.clip(tile[:, :, :3] * (1.0 - hl) + tc * hl, 0, 255).astype(np.uint8)
        gt = None
        if glow_edge is not None:
            gt = np.zeros_like(tile)
            g_str = np.clip((x - 0.78) / 0.22, 0.0, 1.0) ** 1.5
            gt[:, :, :3] = np.array(glow_edge, np.uint8)
            gt[:, :, 3] = np.clip(g_str * 240.0, 0, 255).astype(np.uint8)
        self._slot(name, tile, gt)

    def add_fabric(self, name: str, dk: RGB, md: RGB, hi: RGB, trim: Optional[RGB] = None,
                   stars: bool = False, edge_trim: bool = False, embroidery: Optional[RGB] = None):
        x, y = self._grid()
        pleats = 0.44 + 0.30 * np.sin(x * math.pi * 10.0) + 0.16 * (1.0 - y * 0.65)
        weave = 0.02 * np.sin(x * 130.0) * np.sin(y * 130.0)
        tile = self._ramp(dk, md, hi, pleats + weave)
        gt = None
        if embroidery is not None:
            diamond = np.exp(-((np.abs((x * 6.0) % 1.0 - 0.5) + np.abs((y * 6.0) % 1.0 - 0.5) - 0.38) / 0.04) ** 2)
            em_mask = (y > 0.66) & (y < 0.86)
            em = np.where(em_mask, diamond * 0.85, 0.0)[..., None]
            ec = np.array(embroidery, np.float32)
            tile[:, :, :3] = np.clip(tile[:, :, :3] * (1.0 - em) + ec * em, 0, 255).astype(np.uint8)
        if trim is not None:
            hem = (y > 0.90) | ((y > 0.84) & (y < 0.862))
            if edge_trim:
                hem = hem | (x < 0.06) | (x > 0.94)
            tile[hem, :3] = trim
        if stars:
            gt = np.zeros_like(tile)
            rng = np.random.default_rng(abs(hash(name)) % (2**31))
            for _ in range(44):
                sx, sy = int(rng.integers(14, self.cell - 14)), int(rng.integers(12, self.cell - 38))
                r = int(rng.integers(1, 3))
                tile[sy - r:sy + r + 1, sx:sx + 1, :3] = (250, 240, 192)
                tile[sy:sy + 1, sx - r:sx + r + 1, :3] = (250, 240, 192)
                gt[sy:sy + 1, sx:sx + 1, :3] = (255, 244, 186)
                gt[sy:sy + 1, sx:sx + 1, 3] = 220
            pts = [(36, 42), (78, 72), (118, 46), (168, 92), (144, 146), (92, 134), (58, 108)]
            for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
                for s in np.linspace(0, 1, 48):
                    px, py = int(x0 + (x1 - x0) * s), int(y0 + (y1 - y0) * s)
                    tile[py, px, :3] = (212, 178, 98)
                    gt[py, px, :3] = (232, 198, 118)
                    gt[py, px, 3] = 95
        self._slot(name, tile, gt)

    def add_feather(self, name: str, base: RGB, mid: RGB, tip: RGB, glow_tip: Optional[RGB] = None):
        x, y = self._grid()
        quill = np.exp(-((x - 0.5) / 0.028) ** 2)
        barbs = 0.095 * np.sin(np.abs(x - 0.5) * 84.0 - y * 44.0)
        ao = 0.72 + 0.28 * y
        tile = self._ramp(base, mid, tip, (y * 0.90 + quill * 0.16 + barbs) * ao)
        gt = None
        if glow_tip is not None:
            gt = np.zeros_like(tile)
            g = np.clip((y - 0.78) / 0.22, 0.0, 1.0)
            gt[:, :, :3] = glow_tip
            gt[:, :, 3] = (g * 190.0).astype(np.uint8)
        self._slot(name, tile, gt)

    def add_wing_membrane(self, name: str, dk: RGB, md: RGB, tip: RGB, vein_col: RGB):
        x, y = self._grid()
        v1 = np.exp(-((np.sin(x * math.pi * 5.0)) / 0.08) ** 2) * np.clip(y * 1.4, 0, 1)
        v2 = np.exp(-((y - 0.52 - 0.12 * np.cos(x * math.pi * 4.0)) / 0.032) ** 2)
        v3 = np.exp(-((y - 0.78 + 0.09 * np.cos(x * math.pi * 3.0)) / 0.028) ** 2)
        t = np.clip(y * 0.85 + 0.22 * (1.0 - np.abs(x - 0.5) * 2.0), 0.0, 1.0)
        tile = self._ramp(dk, md, tip, t)
        vm = np.clip((v1 + v2 + v3) * 0.65, 0.0, 1.0)[..., None]
        vc = np.array(vein_col, np.float32)
        tile[:, :, :3] = np.clip(tile[:, :, :3] * (1.0 - vm) + vc * vm, 0, 255).astype(np.uint8)
        gt = np.zeros_like(tile)
        g = np.clip((y - 0.68) / 0.32, 0.0, 1.0) * 0.72 + np.clip((v1 + v2) * 0.28, 0.0, 0.38)
        gt[:, :, :3] = tip
        gt[:, :, 3] = np.clip(g * 195.0, 0, 255).astype(np.uint8)
        self._slot(name, tile, gt)

    def add_crystal(self, name: str, dk: RGB, md: RGB, core: RGB, glow_amt: int = 185):
        x, y = self._grid()
        fx, fy = np.abs(x - 0.5) * 2.0, np.abs(y - 0.5) * 2.0
        facet = 1.0 - np.clip(0.56 * fx + 0.56 * fy, 0.0, 1.0)
        sh = 0.22 * np.where((x - 0.5) * (y - 0.5) > 0, 1.0, -0.52)
        tile = self._ramp(dk, md, core, facet + sh)
        gt = np.zeros_like(tile)
        mask = (fx + fy) < 0.92
        gt[mask, :3] = core
        gt[mask, 3] = glow_amt
        self._slot(name, tile, gt)

    def add_eclipse_orb(self, name: str):
        x, y = self._grid()
        r = np.sqrt((x - 0.5) ** 2 + (y - 0.5) ** 2) * 2.0
        t = np.clip((r - 0.52) / 0.44, 0.0, 1.0)
        tile = self._ramp((12, 6, 22), (76, 36, 134), (232, 178, 255), t)
        gt = np.zeros_like(tile)
        ring = np.exp(-((r - 0.72) / 0.13) ** 2)
        gt[:, :, :3] = np.array([224, 158, 255], np.uint8)
        gt[:, :, 3] = np.clip(ring * 235.0, 0, 255).astype(np.uint8)
        self._slot(name, tile, gt)

    def add_leather_stitched(self, name: str, dk: RGB = (48, 16, 24), md: RGB = (108, 32, 42),
                             hi: RGB = (158, 62, 66), stitch: RGB = (232, 186, 78)):
        x, y = self._grid()
        wrap = 0.45 + 0.30 * np.sin((x + y * 2.0) * math.pi * 6.0)
        tile = self._ramp(dk, md, hi, wrap)
        seam = np.abs(np.sin((x - y * 2.0) * math.pi * 6.0)) < 0.045
        tile[seam, :3] = stitch
        self._slot(name, tile)

    def add_glow_slit(self, name: str, glow_col: RGB):
        tile = np.zeros((self.cell, self.cell, 4), np.uint8)
        tile[:, :, :3] = glow_col
        tile[:, :, 3] = 255
        self._slot(name, tile, tile.copy())

    def save(self, tex_png: Path, glow_png: Path):
        tex_png.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.rgb, "RGBA").save(tex_png)
        Image.fromarray(self.glow, "RGBA").save(glow_png)
        active = float((self.glow[:, :, 3] > 20).mean()) * 100.0
        print(f"  atlas {tex_png.name} ({self.size}x{self.size}): slots={self.next_slot}, glow_px={active:.1f}%")


# ---------------------------------------------------------------------------
# Sculpted PolyMesh Bone Builder (exact V4MeshQuads winding reversal on export!)
# ---------------------------------------------------------------------------
class AAABoneMesh:
    def __init__(self, name: str, pivot: Vec3, parent: Optional[str], atlas: StudioAtlas1024):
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
        key = (round(p[0] * 1000), round(p[1] * 1000), round(p[2] * 1000))
        idx = self._pos_cache.get(key)
        if idx is None:
            idx = len(self.positions) // 3
            self.positions.extend([round(p[0], 3), round(p[1], 3), round(p[2], 3)])
            self._pos_cache[key] = idx
        return idx

    def _n(self, n: Vec3) -> int:
        n = v_norm(n)
        idx = len(self.normals) // 3
        self.normals.extend([round(n[0], 3), round(n[1], 3), round(n[2], 3)])
        return idx

    def _uv(self, mat: str, uf: float, vf: float) -> int:
        u0, v0, u1, v1 = self.atlas.slots[mat]
        u = u0 + max(0.0, min(1.0, uf)) * (u1 - u0)
        v = v0 + max(0.0, min(1.0, vf)) * (v1 - v0)
        idx = len(self.uvs) // 2
        self.uvs.extend([round(u, 2), round(v, 2)])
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
        # V4MeshQuads negates X, mirroring winding -> reverse once here for outward rendered normals!
        n_int = (-n_bed[0], n_bed[1], n_bed[2])
        i0, i1, i2 = self._p(p0), self._p(p2), self._p(p1)
        u0, u1, u2 = self._uv(mat, *uv0), self._uv(mat, *uv2), self._uv(mat, *uv1)
        ni = self._n(n_int)
        self.polys.append([[i0, ni, u0], [i1, ni, u1], [i2, ni, u2]])

    def add_quad(self, p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, mat: str,
                 uv0: Vec2, uv1: Vec2, uv2: Vec2, uv3: Vec2, outward_hint: Optional[Vec3] = None):
        self.add_tri(p0, p1, p2, mat, uv0, uv1, uv2, outward_hint)
        self.add_tri(p0, p2, p3, mat, uv0, uv2, uv3, outward_hint)

    def _add_grid(self, rings: Sequence[Sequence[Vec3]], mat: str,
                  closed_u: bool = True, cap_start: bool = False, cap_end: bool = False,
                  u_map: Optional[Sequence[float]] = None, double_sided: bool = False,
                  out_override: Optional[Vec3] = None):
        nr = len(rings)
        if nr < 2:
            return
        np_ = len(rings[0])
        centers = [tuple(sum(pt[k] for pt in r) / np_ for k in range(3)) for r in rings]
        cols = np_ if closed_u else np_ - 1
        for i in range(nr - 1):
            r0, r1 = rings[i], rings[i + 1]
            cm = lerp_v3(centers[i], centers[i + 1], 0.5)
            v0, v1 = i / (nr - 1), (i + 1) / (nr - 1)
            for j in range(cols):
                jn = (j + 1) % np_
                p0, p1, p2, p3 = r0[j], r0[jn], r1[jn], r1[j]
                if out_override is not None:
                    out = out_override
                else:
                    # Exact per-ring radial outward normal (immune to curved Bezier/camber center drift!)
                    o0 = v_sub(lerp_v3(p0, p1, 0.5), centers[i])
                    o1 = v_sub(lerp_v3(p3, p2, 0.5), centers[i + 1])
                    out = v_add(o0, o1)
                    if v_len(out) < 1e-6:
                        qm = tuple((p0[k] + p1[k] + p2[k] + p3[k]) * 0.25 for k in range(3))
                        out = v_sub(qm, cm)
                if v_len(out) < 1e-6:
                    out = None
                u0 = u_map[j] if u_map else j / cols
                u1 = u_map[jn] if u_map else (j + 1) / cols
                self.add_quad(p0, p1, p2, p3, mat, (u0, v0), (u1, v0), (u1, v1), (u0, v1), out)
                if double_sided:
                    self.add_quad(p0, p3, p2, p1, mat, (u0, v0), (u0, v1), (u1, v1), (u1, v0),
                                  v_scale(out, -1.0) if out is not None else None)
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

    def lathe(self, profile: Sequence[Tuple[float, float]], segs: int, mat: str,
              center: Vec3 = (0, 0, 0), sx: float = 1.0, sz: float = 1.0,
              pleat_amp: float = 0.0, pleat_freq: int = 10, twist: float = 0.0,
              tilt: Tuple[float, float, float] = (0, 0, 0),
              cap_bottom: bool = True, cap_top: bool = True, keel_z: float = 0.0):
        segs = max(6, min(int(segs), 10))
        ys = [y for y, _ in profile]
        # Preserve rich anatomical curves up to 6 profile stations.
        if len(profile) > 6:
            step = (len(profile) - 1) / 5.0
            profile = [profile[round(k * step)] for k in range(6)]
        piv = (center[0], center[1] + (min(ys) + max(ys)) * 0.5, center[2])
        rings = []
        for idx, (y, r) in enumerate(profile):
            t = idx / max(1, len(profile) - 1)
            rr = max(0.03, r)
            ring = []
            for s in range(segs):
                a = 2.0 * math.pi * s / segs + math.radians(twist * t)
                pr = rr * (1.0 + pleat_amp * math.sin(pleat_freq * a) * (1.0 - 0.35 * t))
                ca, sa = math.cos(a), math.sin(a)
                kz = keel_z * max(0.0, -sa) ** 3 * math.sin(t * math.pi)
                pt = (center[0] + ca * pr * sx, center[1] + y, center[2] + sa * pr * sz - kz)
                if any(tilt):
                    pt = rot_xyz(pt, tilt[0], tilt[1], tilt[2], piv)
                ring.append(pt)
            rings.append(ring)
        self._add_grid(rings, mat, cap_start=cap_bottom, cap_end=cap_top)

    def add_rounded_cap(self, center: Vec3, rx: float, ry: float, rz: float, mat: str,
                        segs: int = 8, rings: int = 4, tilt: Tuple[float, float, float] = (0, 0, 0)):
        """Smooth organic ellipsoid joint/cap for elbows, knees, hands, shoulders, and heads."""
        segs = max(6, min(int(segs), 10))
        rings = max(4, min(int(rings), 5))
        profile = []
        for i in range(rings):
            ang = -math.pi * 0.45 + (math.pi * 0.90) * (i / (rings - 1))
            profile.append((math.sin(ang) * ry, max(0.04, math.cos(ang) * rx)))
        sz_ratio = rz / max(rx, 1e-4)
        self.lathe(profile, segs, mat, center=center, sx=1.0, sz=sz_ratio, tilt=tilt,
                   cap_bottom=True, cap_top=True)

    def cloth_drape(self, stations: Sequence[Tuple[Vec3, float, float]], mat: str,
                    cols: int = 7, pleats: int = 5, pleat_depth: float = 0.42,
                    thick: float = 0.24, face_dir: float = 1.0):
        cols = max(5, min(int(cols), 7))
        if len(stations) > 5:
            step = (len(stations) - 1) / 4.0
            stations = [stations[round(k * step)] for k in range(5)]
        front_g, back_g = [], []
        n = len(stations)
        for i, (c, hw, arch_z) in enumerate(stations):
            t = i / max(1, n - 1)
            fr, br = [], []
            for j in range(cols):
                uf = j / (cols - 1)
                sn = uf * 2.0 - 1.0
                x = c[0] + sn * hw
                wrap = (1.0 - sn * sn) * arch_z
                fold = math.sin(uf * math.pi * pleats) * pleat_depth * (0.25 + 0.75 * t)
                zf = c[2] + face_dir * (wrap + fold)
                fr.append((x, c[1], zf))
                br.append((x, c[1], zf - face_dir * thick))
            front_g.append(fr); back_g.append(br)
        # Separate front/back shells already give solid two-sided volume (no redundant 2x overdraw)
        self._add_grid(front_g, mat, closed_u=False, double_sided=False, out_override=(0, 0, face_dir))
        self._add_grid(back_g, mat, closed_u=False, double_sided=False, out_override=(0, 0, -face_dir))
        # Stitch side edges cleanly so capes/tabards have crisp thickness from side angles
        for side_col, out_x in ((0, -1.0), (cols - 1, 1.0)):
            for i in range(n - 1):
                self.add_quad(front_g[i][side_col], back_g[i][side_col],
                              back_g[i + 1][side_col], front_g[i + 1][side_col],
                              mat, (0.02, i / (n - 1)), (0.06, i / (n - 1)),
                              (0.06, (i + 1) / (n - 1)), (0.02, (i + 1) / (n - 1)), (out_x, 0, 0))

    def spline_tube(self, ctrl: Sequence[Vec3], radii: Sequence[float], segs: int, mat: str,
                    samples: int = 2, cap_start: bool = True, cap_end: bool = True,
                    sx: float = 1.0, sz: float = 1.0):
        segs = max(5, min(int(segs), 5))
        samples = max(1, min(int(samples), 2))
        pts = catmull_rom(ctrl, samples)
        rads = [lerp(radii[min(len(radii) - 1, int(i / max(1, len(pts) - 1) * (len(radii) - 1)))],
                     radii[min(len(radii) - 1, int(i / max(1, len(pts) - 1) * (len(radii) - 1)) + 1)],
                     (i / max(1, len(pts) - 1) * (len(radii) - 1)) % 1.0)
                for i in range(len(pts))]
        rings = []
        for i, (p, r) in enumerate(zip(pts, rads)):
            tan = v_sub(pts[1], p) if i == 0 else (v_sub(p, pts[i - 1]) if i == len(pts) - 1 else v_sub(pts[i + 1], pts[i - 1]))
            u_dir, v_dir, _ = frame_along(tan, (0, 0, 1))
            rings.append([v_add(p, v_add(v_scale(u_dir, math.cos(2 * math.pi * s / segs) * max(0.03, r) * sx),
                                         v_scale(v_dir, math.sin(2 * math.pi * s / segs) * max(0.03, r) * sz)))
                          for s in range(segs)])
        self._add_grid(rings, mat, cap_start=cap_start, cap_end=cap_end)

    def torus(self, center: Vec3, major_r: float, minor_r: float, major_segs: int, minor_segs: int, mat: str,
              tilt: Tuple[float, float, float] = (0, 0, 0), diamond: bool = False):
        major_segs = max(12, min(int(major_segs), 18))
        minor_segs = max(4, min(int(minor_segs), 4))
        rings_v = []
        for i in range(major_segs):
            a = 2.0 * math.pi * i / major_segs
            ca, sa = math.cos(a), math.sin(a)
            sec = []
            for j in range(minor_segs):
                b = 2.0 * math.pi * j / minor_segs + (math.pi / 4.0 if diamond else 0.0)
                ro, zo = math.cos(b) * minor_r, math.sin(b) * minor_r
                pt = (center[0] + ca * (major_r + ro), center[1] + sa * (major_r + ro), center[2] + zo)
                if any(tilt):
                    pt = rot_xyz(pt, tilt[0], tilt[1], tilt[2], center)
                sec.append(pt)
            rings_v.append(sec)
        rings_v.append(rings_v[0])
        self._add_grid(rings_v, mat)

    def gem(self, center: Vec3, rx: float, ry: float, rz: float, segs: int, mat: str,
            tilt: Tuple[float, float, float] = (0, 0, 0)):
        # Crisp true octahedron diamond crystal (8 triangles, razor highlights!)
        pts = [
            (0.0, ry, 0.0), (rx, 0.0, 0.0), (0.0, 0.0, rz),
            (-rx, 0.0, 0.0), (0.0, 0.0, -rz), (0.0, -ry, 0.0),
        ]
        if any(tilt):
            pts = [rot_xyz((center[0] + p[0], center[1] + p[1], center[2] + p[2]), *tilt, center) for p in pts]
        else:
            pts = [(center[0] + p[0], center[1] + p[1], center[2] + p[2]) for p in pts]
        top, e0, e1, e2, e3, bot = pts
        eq = [e0, e1, e2, e3]
        for k in range(4):
            a, b = eq[k], eq[(k + 1) & 3]
            out_u = v_sub(lerp_v3(a, b, 0.5), center)
            self.add_tri(top, a, b, mat, (0.5, 0.05), (0.15, 0.5), (0.85, 0.5), (out_u[0], ry * 0.5, out_u[2]))
            self.add_tri(bot, b, a, mat, (0.5, 0.95), (0.85, 0.5), (0.15, 0.5), (out_u[0], -ry * 0.5, out_u[2]))

    def airfoil_blade(self, stations: Sequence[Tuple[Vec3, float, float, Vec3]], mat: str,
                      spine_thick: float = 1.0):
        n = len(stations)
        rings = []
        full_profile = spine_thick >= 0.95
        for i, (c, hw, ht, up_hint) in enumerate(stations):
            tan = v_sub(stations[1][0], c) if i == 0 else (v_sub(c, stations[i - 1][0]) if i == n - 1 else v_sub(stations[i + 1][0], stations[i - 1][0]))
            w_dir, t_dir, _ = frame_along(tan, up_hint)
            if full_profile:
                rings.append([
                    v_add(c, v_scale(w_dir, -hw)),
                    v_add(c, v_add(v_scale(w_dir, -hw * 0.2), v_scale(t_dir, ht))),
                    v_add(c, v_add(v_scale(w_dir, hw * 0.4), v_scale(t_dir, ht * 0.55))),
                    v_add(c, v_scale(w_dir, hw)),
                    v_add(c, v_add(v_scale(w_dir, hw * 0.4), v_scale(t_dir, -ht * 0.55))),
                    v_add(c, v_add(v_scale(w_dir, -hw * 0.2), v_scale(t_dir, -ht))),
                ])
            else:
                # True 4-vertex razor diamond cross-section (crisp edges, 43% fewer tris!)
                rings.append([
                    v_add(c, v_scale(w_dir, -hw)),
                    v_add(c, v_scale(t_dir, ht)),
                    v_add(c, v_scale(w_dir, hw)),
                    v_add(c, v_scale(t_dir, -ht)),
                ])
        u_map = [0.04, 0.30, 0.68, 0.98, 0.68, 0.30] if full_profile else [0.04, 0.48, 0.98, 0.48]
        self._add_grid(rings, mat, cap_start=True, cap_end=True, u_map=u_map)

    def feather(self, root: Vec3, tip: Vec3, bow: Vec3, width: float, thick: float, mat: str, segs: int = 3):
        # Smoothly curved, organically tapered feather blade (3 segments along Bezier spine).
        n_segs = max(3, min(int(segs), 3))
        mid = v_add(lerp_v3(root, tip, 0.44), bow)
        st = []
        for i in range(n_segs + 1):
            t = i / n_segs
            p = bezier3(root, lerp_v3(root, mid, 0.72), lerp_v3(mid, tip, 0.45), tip, t)
            w_env = math.sin(max(0.08, min(0.99, t)) ** 0.78 * math.pi)
            w = max(0.05, width * (0.42 if i == 0 else (0.06 if i == n_segs else 0.98 * w_env)))
            th = max(0.03, thick * (1.0 - t * 0.78))
            st.append((p, w, th, (0, 0, 1)))
        self.airfoil_blade(st, mat, spine_thick=0.7)

    def wing_blade(self, root: Vec3, tip: Vec3, arch_mid: Vec3, max_w: float, thick: float, mat: str,
                   rows: int = 4, cols: int = 2):
        rows = max(4, min(int(rows), 4))
        cols = 2
        side_dir = v_norm(v_cross(v_sub(tip, root), (0, 0, 1)))
        if v_len(side_dir) < 1e-4:
            side_dir = (0, 1, 0)
        n_dir = v_norm(v_cross(v_sub(tip, root), side_dir))
        rings = []
        for i in range(rows):
            t = i / (rows - 1)
            c = bezier3(root, lerp_v3(root, arch_mid, 0.75), lerp_v3(arch_mid, tip, 0.45), tip, t)
            w = max(0.08, max_w * (math.sin(t * math.pi) ** 0.62) * (0.65 + 0.55 * t))
            th = max(0.04, thick * (1.0 - t * 0.72))
            ring = [v_add(c, v_add(v_scale(side_dir, math.cos(2 * math.pi * j / (cols * 2)) * w),
                                   v_scale(n_dir, math.sin(2 * math.pi * j / (cols * 2)) * th + 0.05 * w * (1 - math.cos(2 * math.pi * j / (cols * 2)) ** 2))))
                    for j in range(cols * 2)]
            rings.append(ring)
        self._add_grid(rings, mat, cap_start=True, cap_end=True)

    def starburst_relief(self, center: Vec3, inner_r: float, outer_r: float, rays: int, thick: float, mat: str,
                         face_dir: float = -1.0, tilt: Tuple[float, float, float] = (0, 0, 0)):
        """3D raised radiating golden sunburst relief emblem (chests, shields, halos!)."""
        self.gem(center, inner_r, inner_r, thick * 1.15, 6, mat, tilt=tilt)
        rays = min(rays, 8)
        for k in range(rays):
            a = k * 2.0 * math.pi / rays
            ln = outer_r if (k % 2 == 0) else outer_r * 0.72
            hw = max(0.20, inner_r * 0.24)
            pa = (-math.sin(a) * hw, math.cos(a) * hw)
            p_base1 = rot_xyz((center[0] + math.cos(a) * inner_r * 0.65 + pa[0], center[1] + math.sin(a) * inner_r * 0.65 + pa[1], center[2]), *tilt, center)
            p_base2 = rot_xyz((center[0] + math.cos(a) * inner_r * 0.65 - pa[0], center[1] + math.sin(a) * inner_r * 0.65 - pa[1], center[2]), *tilt, center)
            p_mid = rot_xyz((center[0] + math.cos(a) * (inner_r * 0.85), center[1] + math.sin(a) * (inner_r * 0.85), center[2] + face_dir * thick * 0.85), *tilt, center)
            p_tip = rot_xyz((center[0] + math.cos(a) * ln, center[1] + math.sin(a) * ln, center[2] + face_dir * thick * 0.1), *tilt, center)
            self.add_tri(p_base1, p_tip, p_mid, mat, (0.2, 0.2), (0.5, 0.95), (0.5, 0.2), (0, 0, face_dir))
            self.add_tri(p_base2, p_mid, p_tip, mat, (0.8, 0.2), (0.5, 0.2), (0.5, 0.95), (0, 0, face_dir))

    def filigree_scroll(self, pts: Sequence[Vec3], radius: float, mat: str, segs: int = 4):
        """Openwork curved 3D S-scroll filigree vine/bracket (scythe crest, wisp calyx, halos!)."""
        rads = [radius * (0.65 + 0.35 * math.sin(i / max(1, len(pts) - 1) * math.pi)) for i in range(len(pts))]
        self.spline_tube(pts, rads, 4, mat, samples=1)

    def kite_shield(self, center: Vec3, w: float, h: float, curve_z: float, thick: float,
                    face_mat: str, trim_mat: str, face_dir: float = -1.0, starburst: bool = True):
        rows, cols = 5, 4
        fg, bg = [], []
        for r in range(rows):
            vf = r / (rows - 1)
            y = center[1] - h * 0.56 + vf * h
            wf = (vf / 0.70) ** 0.72 if vf < 0.70 else 1.0 - 0.16 * ((vf - 0.70) / 0.30) ** 2
            hw = max(0.25, w * 0.5 * wf)
            fr, br = [], []
            for c in range(cols):
                uf = c / (cols - 1)
                x = center[0] + (uf * 2.0 - 1.0) * hw
                arch = (1.0 - abs(uf * 2.0 - 1.0) ** 1.7) * curve_z
                crown = 1.6 * (1.0 - abs(uf * 2.0 - 1.0)) * (max(0, vf - 0.78) / 0.22)
                zf = center[2] + face_dir * arch
                fr.append((x, y + crown, zf))
                br.append((x, y + crown, zf - face_dir * thick))
            fg.append(fr); bg.append(br)
        self._add_grid(fg, face_mat, closed_u=False, double_sided=False, out_override=(0, 0, face_dir))
        self._add_grid(bg, trim_mat, closed_u=False, double_sided=False, out_override=(0, 0, -face_dir))
        rim = fg[0][::-1] + [fg[r][0] for r in range(1, rows)] + fg[-1][1:] + [fg[r][-1] for r in range(rows - 2, -1, -1)]
        self.spline_tube(rim + [rim[0]], [0.58] * (len(rim) + 1), 5, trim_mat, samples=1, cap_start=False, cap_end=False)
        if starburst:
            self.starburst_relief((center[0], center[1] + h * 0.08, center[2] + face_dir * (curve_z + 0.55)),
                                  1.65, 4.6, 12, 0.82, trim_mat, face_dir=face_dir)

    def to_json(self) -> dict:
        out = {"name": self.name, "pivot": [round(c, 3) for c in self.pivot]}
        if self.parent is not None:
            out["parent"] = self.parent
        if self.polys:
            out["poly_mesh"] = {
                "normalized_uvs": False,
                "positions": self.positions,
                "normals": self.normals,
                "uvs": self.uvs,
                "polys": self.polys,
            }
        return out


class AAAGeoModel:
    def __init__(self, identifier: str, bounds_w: float, bounds_h: float, bounds_y: float, atlas: StudioAtlas1024):
        self.identifier = identifier
        self.bounds_w = bounds_w
        self.bounds_h = bounds_h
        self.bounds_y = bounds_y
        self.atlas = atlas
        self.bones: List[AAABoneMesh] = []

    def bone(self, name: str, pivot: Vec3, parent: Optional[str] = None) -> AAABoneMesh:
        b = AAABoneMesh(name, pivot, parent, self.atlas)
        self.bones.append(b)
        return b

    def save(self, out_path: Path):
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
        write_json(out_path, doc, compact=True)
        print(f"  geo {out_path.name}: bones={len(self.bones)}, tris={total_tris}")
