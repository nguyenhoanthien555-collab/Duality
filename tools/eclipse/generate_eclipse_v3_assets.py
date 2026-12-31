"""
Duality Eclipse Blade v3.0 — Production 3D poly_mesh, PBR Atlas & Articulated Animation Exporter.

Generates all 4 approved sculpted 3D greatsword forms into:
  src/main/resources/assets/duality_eclipse/
    geo/entity/eclipse_blade.geo.json          (Stage I  — Base Damascus Dual-Halo, 8 bones)
    geo/entity/eclipse_blade_solar.geo.json    (Stage II — Solar Ascendant, 10 bones)
    geo/entity/eclipse_blade_lunar.geo.json    (Stage II — Lunar Eclipse, hollow fuller, 8 bones)
    geo/entity/eclipse_blade_absolute.geo.json (Stage III — Sovereign Absolute, 10 bones)
    textures/entity/eclipse_v3_{base,solar,lunar,absolute}.png           (512x512 RGBA atlas)
    textures/entity/eclipse_v3_{base,solar,lunar,absolute}_emissive.png  (512x512 RGBA glowmask)
    animations/entity/eclipse_blade.animation.json (idle, stance_switch, heavy_cleave, judgment_slam)

Also writes a quick atlas preview contact sheet to --preview if provided.
"""
from __future__ import annotations

import argparse
import json
import math
import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable, Dict, List, Sequence, Tuple

import numpy as np
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[2]
ASSETS_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality_eclipse"
GEO_DIR = ASSETS_ROOT / "geo" / "entity"
TEX_DIR = ASSETS_ROOT / "textures" / "entity"
ANIM_DIR = ASSETS_ROOT / "animations" / "entity"

ATLAS_SIZE = 512
GRID = 4
TILE = ATLAS_SIZE // GRID  # 128 px per material tile
PAD = 6                    # safe gutter to prevent linear filtering bleed

# 16 atlas material slots (row-major 4x4)
ATLAS_SLOTS = [
    "damascus_dark",   "damascus_mid",    "damascus_ivory",  "damascus_silver",
    "edge_platinum",   "edge_gold",       "gold_24k",        "gold_antique",
    "gold_dark",       "silver_astral",   "titanium_dark",   "obsidian",
    "leather_wrap",    "core_orb",        "halo_ring_a",     "rune_emissive",
]
SLOT_INDEX = {name: i for i, name in enumerate(ATLAS_SLOTS)}


def tile_uv_box(slot: str) -> Tuple[float, float, float, float]:
    """Return (u0, v0, u1, v1) in pixel coordinates (0..ATLAS_SIZE) inside safe gutter."""
    idx = SLOT_INDEX[slot]
    col = idx % GRID
    row = idx // GRID
    u0 = col * TILE + PAD
    v0 = row * TILE + PAD
    u1 = (col + 1) * TILE - PAD
    v1 = (row + 1) * TILE - PAD
    return float(u0), float(v0), float(u1), float(v1)


# ---------------------------------------------------------------------------
# Procedural Seamless 512x512 RGBA Texture Atlas + Emissive Glowmask Synthesis
# ---------------------------------------------------------------------------
def _tile_coords() -> Tuple[np.ndarray, np.ndarray]:
    y, x = np.mgrid[0:TILE, 0:TILE].astype(np.float32)
    u = x / TILE
    v = y / TILE
    return u, v


def _damascus_wave(u: np.ndarray, v: np.ndarray, freq_y: float = 4.0, freq_x: float = 3.0) -> np.ndarray:
    a = u * 2.0 * math.pi
    b = v * 2.0 * math.pi
    w = np.sin(b * freq_y + np.sin(a * freq_x + np.cos(b * 2.0)) * 1.65 + np.cos(b * 1.0 - a * 2.0) * 1.1)
    return 0.5 + 0.5 * w


def _put_tile(atlas: np.ndarray, slot: str, rgb: np.ndarray, alpha: np.ndarray | None = None):
    idx = SLOT_INDEX[slot]
    r, c = divmod(idx, GRID)
    y0, x0 = r * TILE, c * TILE
    tile = np.empty((TILE, TILE, 4), dtype=np.uint8)
    tile[:, :, :3] = np.clip(rgb * 255.0, 0, 255).astype(np.uint8)
    if alpha is None:
        tile[:, :, 3] = 255
    else:
        tile[:, :, 3] = np.clip(alpha * 255.0, 0, 255).astype(np.uint8)
    atlas[y0:y0 + TILE, x0:x0 + TILE] = tile


def build_form_atlases(form: str) -> Tuple[Image.Image, Image.Image]:
    """Generate crisp painterly-PBR 512x512 diffuse atlas + matching emissive glowmask for form."""
    u, v = _tile_coords()
    diff = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), dtype=np.uint8)
    emis = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), dtype=np.uint8)
    zero_rgb = np.zeros((TILE, TILE, 3), dtype=np.float32)

    # Subtle anisotropic micro-brushing noise (deterministic)
    rng = np.random.default_rng(hash(form) & 0xFFFFFFFF)
    brush_h = rng.normal(0.0, 0.024, (TILE, 1)).astype(np.float32)
    brush_v = rng.normal(0.0, 0.018, (1, TILE)).astype(np.float32)
    micro = np.clip(brush_h + brush_v, -0.055, 0.055)

    # 1. Damascus dark steel (sleek velvety obsidian-slate ripples!)
    w_d = _damascus_wave(u, v, 4.0, 2.0)
    band_d = 0.72 + 0.44 * (w_d ** 1.6) + micro
    col_d = np.stack([band_d * 0.145, band_d * 0.158, band_d * 0.215], axis=-1)
    _put_tile(diff, "damascus_dark", col_d)
    _put_tile(emis, "damascus_dark", zero_rgb)

    # 2. Damascus mid steel (subtle brushed gunmetal inner bevels)
    w_m = _damascus_wave(u, v, 3.0, 2.0)
    band_m = 0.76 + 0.36 * (w_m ** 1.5) + micro
    col_m = np.stack([band_m * 0.23, band_m * 0.25, band_m * 0.32], axis=-1)
    _put_tile(diff, "damascus_mid", col_m)
    _put_tile(emis, "damascus_mid", zero_rgb)

    # 3. Ivory porcelain veined with fine delicate gold Damascus streaks
    w_i = _damascus_wave(u, v, 3.0, 2.0)
    vein = np.clip((np.abs(w_i - 0.5) - 0.455) / 0.045, 0.0, 1.0)
    ivory = np.stack([0.87 + 0.05 * w_i + micro * 0.5,
                      0.83 + 0.05 * w_i + micro * 0.5,
                      0.75 + 0.04 * w_i + micro * 0.5], axis=-1)
    gold_vein = np.array([0.84, 0.62, 0.22], dtype=np.float32)
    col_i = ivory * (1.0 - vein[:, :, None] * 0.62) + gold_vein * (vein[:, :, None] * 0.62)
    _put_tile(diff, "damascus_ivory", col_i)
    _put_tile(emis, "damascus_ivory", zero_rgb)

    # 4. Astral brushed silver-titanium
    w_s = _damascus_wave(u, v, 4.0, 2.0)
    band_s = 0.78 + 0.28 * w_s + micro
    col_s = np.stack([band_s * 0.62, band_s * 0.66, band_s * 0.78], axis=-1)
    _put_tile(diff, "damascus_silver", col_s)
    _put_tile(emis, "damascus_silver", zero_rgb)

    # 5. Razor platinum cutting edge
    edge_grad = 0.84 + 0.20 * (1.0 - np.abs(u * 2.0 - 1.0)) + micro * 0.6
    _put_tile(diff, "edge_platinum", np.stack([edge_grad * 0.86, edge_grad * 0.90, edge_grad * 0.98], axis=-1))
    _put_tile(emis, "edge_platinum", np.stack([edge_grad * 0.14, edge_grad * 0.15, edge_grad * 0.22], axis=-1))

    # 6. Razor solar gold cutting edge
    _put_tile(diff, "edge_gold", np.stack([edge_grad * 0.96, edge_grad * 0.82, edge_grad * 0.44], axis=-1))
    _put_tile(emis, "edge_gold", np.stack([edge_grad * 0.24, edge_grad * 0.16, edge_grad * 0.04], axis=-1))

    # 7-9. 24k burnished gold, antique bronze-gold, dark shadow gold (sleek brushed sheen!)
    fil = 0.94 + 0.06 * np.sin(v * 2.0 * math.pi * 2.0 + np.sin(u * 2.0 * math.pi) * 0.5) + micro * 0.9
    _put_tile(diff, "gold_24k",     np.stack([fil * 0.91, fil * 0.70, fil * 0.26], axis=-1))
    _put_tile(diff, "gold_antique", np.stack([fil * 0.63, fil * 0.46, fil * 0.19], axis=-1))
    _put_tile(diff, "gold_dark",    np.stack([fil * 0.36, fil * 0.26, fil * 0.12], axis=-1))
    _put_tile(emis, "gold_24k",     np.stack([fil * 0.08, fil * 0.055, fil * 0.01], axis=-1))
    _put_tile(emis, "gold_antique", zero_rgb)
    _put_tile(emis, "gold_dark",    zero_rgb)

    # 10. Astral silver trim (smooth brushed metallic sheen)
    sil = 0.93 + 0.07 * np.sin(v * 2.0 * math.pi * 2.0) + micro * 0.8
    _put_tile(diff, "silver_astral", np.stack([sil * 0.72, sil * 0.76, sil * 0.88], axis=-1))
    _put_tile(emis, "silver_astral", np.stack([sil * 0.09, sil * 0.10, sil * 0.18], axis=-1))

    # 11. Blackened titanium
    tit = 0.88 + 0.16 * np.sin(u * 2.0 * math.pi * 4.0) + micro
    _put_tile(diff, "titanium_dark", np.stack([tit * 0.21, tit * 0.22, tit * 0.29], axis=-1))
    _put_tile(emis, "titanium_dark", zero_rgb)

    # 12. Matte-polished obsidian
    obs = 0.72 + 0.38 * (w_d ** 2.2) + micro * 0.6
    _put_tile(diff, "obsidian", np.stack([obs * 0.075, obs * 0.072, obs * 0.115], axis=-1))
    _put_tile(emis, "obsidian", zero_rgb)

    # 13. Form-matched stitched wrapped leather grip!
    strap = np.sin((v * 8.0 + u * 2.0) * math.pi)
    groove = np.clip((strap + 0.80) / 0.32, 0.0, 1.0)
    stitch = np.exp(-((np.abs(strap + 0.45)) / 0.05) ** 2) * (0.5 + 0.5 * np.sin(u * 2.0 * math.pi * 16.0))
    if form == "solar":
        lbase = np.array([0.82, 0.77, 0.68], dtype=np.float32)
        ltrim = np.array([0.84, 0.66, 0.28], dtype=np.float32)
    elif form == "base":
        lbase = np.array([0.27, 0.19, 0.15], dtype=np.float32)
        ltrim = np.array([0.66, 0.50, 0.24], dtype=np.float32)
    else:  # lunar & absolute
        lbase = np.array([0.18, 0.15, 0.25], dtype=np.float32)
        ltrim = np.array([0.64, 0.62, 0.78], dtype=np.float32)
    lcol = lbase[None, None, :] * (0.48 + 0.58 * groove[:, :, None]) + ltrim[None, None, :] * (stitch[:, :, None] * 0.32)
    _put_tile(diff, "leather_wrap", lcol)
    _put_tile(emis, "leather_wrap", zero_rgb)

    # 14. Eclipse Core Orb (radial Fresnel glow!)
    rx = u * 2.0 - 1.0
    ry = v * 2.0 - 1.0
    rad = np.sqrt(rx * rx + ry * ry)
    rim = np.clip((rad - 0.52) / 0.38, 0.0, 1.0) ** 1.8
    if form == "solar":
        c_diff = np.stack([0.96 + 0.04 * (1 - rad), 0.88 - 0.12 * rim, 0.58 - 0.20 * rim], axis=-1)
        c_emis = np.stack([0.95 - 0.10 * rim, 0.74 - 0.20 * rim, 0.28 - 0.10 * rim], axis=-1)
    elif form == "lunar":
        c_diff = np.stack([0.18 + 0.38 * rim, 0.12 + 0.32 * rim, 0.34 + 0.56 * rim], axis=-1)
        c_emis = np.stack([0.28 + 0.30 * rim, 0.20 + 0.44 * rim, 0.74 + 0.24 * rim], axis=-1)
    else:  # base & absolute: matte total-eclipse black sun with split gold/violet rim!
        gold_side = np.clip((rx + 0.25) / 0.5, 0.0, 1.0)
        c_diff = (np.array([0.03, 0.03, 0.05])[None, None, :] * (1 - rim[:, :, None])
                  + (gold_side[:, :, None] * np.array([1.0, 0.80, 0.36])
                     + (1 - gold_side[:, :, None]) * np.array([0.66, 0.46, 1.0])) * rim[:, :, None])
        c_emis = ((gold_side[:, :, None] * np.array([0.92, 0.66, 0.20])
                   + (1 - gold_side[:, :, None]) * np.array([0.56, 0.34, 0.96])) * (rim[:, :, None] * 0.92))
    _put_tile(diff, "core_orb", c_diff)
    _put_tile(emis, "core_orb", c_emis)

    # 15. Etched Astrolabe Halo Ring texture (fine celestial tick marks!)
    ticks = (np.sin(u * 2.0 * math.pi * 24.0) > 0.84).astype(np.float32) * (np.abs(v - 0.5) < 0.28).astype(np.float32)
    if form == "lunar":
        h_diff = np.stack([0.66 + 0.24 * ticks, 0.58 + 0.22 * ticks, 0.90 + 0.10 * ticks], axis=-1)
        h_emis = np.stack([0.36 + 0.38 * ticks, 0.28 + 0.40 * ticks, 0.82 + 0.18 * ticks], axis=-1)
    else:
        h_diff = np.stack([0.88 + 0.12 * ticks, 0.68 + 0.22 * ticks, 0.26 + 0.32 * ticks], axis=-1)
        h_emis = np.stack([0.56 + 0.38 * ticks, 0.40 + 0.34 * ticks, 0.10 + 0.18 * ticks], axis=-1)
    _put_tile(diff, "halo_ring_a", h_diff)
    _put_tile(emis, "halo_ring_a", h_emis)

    # 16. Thin crisp Emissive Rune / Filament tile
    if form == "solar":
        rcol = np.array([1.00, 0.88, 0.46], dtype=np.float32)
    elif form == "lunar":
        rcol = np.array([0.50, 0.86, 1.00], dtype=np.float32)
    elif form == "absolute":
        rcol = np.array([0.98, 0.96, 1.00], dtype=np.float32)
    else:
        rcol = np.array([0.78, 0.62, 1.00], dtype=np.float32)
    pulse = 0.95 + 0.05 * np.sin(v * 2.0 * math.pi * 2.0)
    _put_tile(diff, "rune_emissive", rcol[None, None, :] * pulse[:, :, None])
    _put_tile(emis, "rune_emissive", rcol[None, None, :] * pulse[:, :, None])

    # Guarantee crisp zero-alpha on non-emissive tiles so additive glow never hazes leather/steel.
    emis[:, :, 3] = np.where(np.max(emis[:, :, :3], axis=2) > 4, 255, 0).astype(np.uint8)
    return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")


# ---------------------------------------------------------------------------
# Sculpted Multi-Bone 3D Mesh Builder (FPS-tuned ~2.1k–3.1k tris/form!)
# ---------------------------------------------------------------------------
@dataclass
class GeoMesh:
    # per bone: dict of positions, uvs, tris (each tri = (v0,v1,v2, uv0,uv1,uv2))
    bones: Dict[str, dict] = field(default_factory=dict)
    pivots: Dict[str, Tuple[float, float, float]] = field(default_factory=dict)

    def _bone(self, name: str) -> dict:
        if name not in self.bones:
            self.bones[name] = {"pos": [], "uv": [], "norm": [], "tris": []}
        return self.bones[name]

    def set_pivot(self, name: str, p: Tuple[float, float, float]):
        self.pivots[name] = (float(p[0]), float(p[1]), float(p[2]))

    def add_tri(self, p0, p1, p2, slot: str, bone: str = "HILT",
                uv0=(0.0, 0.0), uv1=(1.0, 0.0), uv2=(0.5, 1.0)):
        b = self._bone(bone)
        u0, v0, u1, v1 = tile_uv_box(slot)
        du, dv = u1 - u0, v1 - v0

        # Mirror X once during winding check so GeckoLib (-x/16) keeps outward normals!
        a = np.asarray(p0, dtype=np.float64)
        c1 = np.asarray(p1, dtype=np.float64)
        c2 = np.asarray(p2, dtype=np.float64)
        # Pre-reverse winding (a, c2, c1) for EclipseBladeMeshQuads X-mirror
        n = np.cross(np.array([-c2[0] + a[0], c2[1] - a[1], c2[2] - a[2]]),
                     np.array([-c1[0] + a[0], c1[1] - a[1], c1[2] - a[2]]))
        nl = np.linalg.norm(n)
        if nl < 1e-8:
            return
        n /= nl

        ip = len(b["pos"]) // 3
        iu = len(b["uv"]) // 2
        inm = len(b["norm"]) // 3
        for p in (a, c2, c1):
            b["pos"].extend([round(float(p[0]), 4), round(float(p[1]), 4), round(float(p[2]), 4)])
        for uv in (uv0, uv2, uv1):
            b["uv"].extend([round(u0 + uv[0] * du, 2), round(v0 + uv[1] * dv, 2)])
        b["norm"].extend([round(float(n[0]), 4), round(float(n[1]), 4), round(float(n[2]), 4)])
        b["tris"].append([[ip, inm, iu], [ip + 1, inm, iu + 1], [ip + 2, inm, iu + 2]])

    def add_quad(self, p0, p1, p2, p3, slot: str, bone: str = "HILT",
                 uv0=(0.0, 0.0), uv1=(1.0, 0.0), uv2=(1.0, 1.0), uv3=(0.0, 1.0)):
        self.add_tri(p0, p1, p2, slot, bone, uv0, uv1, uv2)
        self.add_tri(p0, p2, p3, slot, bone, uv0, uv2, uv3)

    def tri_count(self) -> int:
        return sum(len(b["tris"]) for b in self.bones.values())

    def to_geo_json(self, identifier: str = "geometry.eclipse_blade") -> dict:
        bones_out = []
        # Deterministic ordering: HILT first so base material always resolves cleanly
        order = sorted(self.bones.keys(), key=lambda k: (0 if k == "HILT" else 1, k))
        for name in order:
            b = self.bones[name]
            pv = self.pivots.get(name, (0.0, 0.0, 0.0))
            bones_out.append({
                "name": name,
                "pivot": [round(pv[0], 4), round(pv[1], 4), round(pv[2], 4)],
                "poly_mesh": {
                    "normalized_uvs": False,
                    "positions": b["pos"],
                    "normals": b["norm"],
                    "uvs": b["uv"],
                    "polys": b["tris"],
                },
            })
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [
                {
                    "description": {
                        "identifier": identifier,
                        "texture_width": ATLAS_SIZE,
                        "texture_height": ATLAS_SIZE,
                        "visible_bounds_width": 3.5,
                        "visible_bounds_height": 4.0,
                        "visible_bounds_offset": [0, 1.6, 0],
                    },
                    "bones": bones_out,
                }
            ],
        }


def rot_matrix(rx_deg: float = 0.0, ry_deg: float = 0.0, rz_deg: float = 0.0) -> np.ndarray:
    rx, ry, rz = math.radians(rx_deg), math.radians(ry_deg), math.radians(rz_deg)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], dtype=np.float64)
    my = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    mz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], dtype=np.float64)
    return mz @ my @ mx


def add_loft(mesh: GeoMesh, rings: List[np.ndarray], slot: str, bone: str,
             cap_start: bool = True, cap_end: bool = True,
             slot_fn: Callable[[int, int], str] | None = None):
    n_rings = len(rings)
    n_seg = len(rings[0])
    for r in range(n_rings - 1):
        r0, r1 = rings[r], rings[r + 1]
        v0 = r / max(1, n_rings - 1)
        v1 = (r + 1) / max(1, n_rings - 1)
        for s in range(n_seg):
            sn = (s + 1) % n_seg
            u0 = s / n_seg
            u1 = (s + 1) / n_seg
            m = slot_fn(r, s) if slot_fn else slot
            mesh.add_quad(r0[s], r0[sn], r1[sn], r1[s], m, bone, (u0, v0), (u1, v0), (u1, v1), (u0, v1))
    if cap_start:
        c = np.mean(rings[0], axis=0)
        for s in range(n_seg):
            sn = (s + 1) % n_seg
            mesh.add_tri(c, rings[0][sn], rings[0][s], slot, bone)
    if cap_end:
        c = np.mean(rings[-1], axis=0)
        for s in range(n_seg):
            sn = (s + 1) % n_seg
            mesh.add_tri(c, rings[-1][s], rings[-1][sn], slot, bone)


def add_cylinder_y(mesh: GeoMesh, y0: float, y1: float,
                   rx0: float, rz0: float, rx1: float, rz1: float,
                   segs: int, slot: str, bone: str):
    t = np.linspace(0, 2 * math.pi, segs, endpoint=False)
    r0 = np.stack([rx0 * np.cos(t), np.full(segs, y0), rz0 * np.sin(t)], axis=1)
    r1 = np.stack([rx1 * np.cos(t), np.full(segs, y1), rz1 * np.sin(t)], axis=1)
    add_loft(mesh, [r0, r1], slot, bone, True, True)


def add_torus(mesh: GeoMesh, center, major_r: float, minor_rx: float, minor_ry: float,
              major_segs: int, minor_segs: int, R: np.ndarray,
              slot: str, bone: str, arc_start_deg: float = 0.0, arc_end_deg: float = 360.0):
    c = np.asarray(center, dtype=np.float64)
    closed = abs((arc_end_deg - arc_start_deg) - 360.0) < 1e-3
    n_u = major_segs if closed else major_segs + 1
    u_angles = np.linspace(math.radians(arc_start_deg), math.radians(arc_end_deg), n_u, endpoint=not closed)
    v_angles = np.linspace(0, 2 * math.pi, minor_segs, endpoint=False)
    rings = []
    for u in u_angles:
        cu, su = math.cos(u), math.sin(u)
        ring = []
        for v in v_angles:
            rr = major_r + minor_rx * math.cos(v)
            zz = minor_ry * math.sin(v)
            ring.append(R @ np.array([rr * cu, rr * su, zz]) + c)
        rings.append(np.asarray(ring))
    n_seg = len(rings) - (0 if closed else 1)
    for i in range(n_seg):
        r0 = rings[i]
        r1 = rings[(i + 1) % len(rings)]
        uu0 = i / max(1, len(rings))
        uu1 = (i + 1) / max(1, len(rings))
        for s in range(minor_segs):
            sn = (s + 1) % minor_segs
            vv0 = s / minor_segs
            vv1 = (s + 1) / minor_segs
            mesh.add_quad(r0[s], r1[s], r1[sn], r0[sn], slot, bone, (uu0, vv0), (uu1, vv0), (uu1, vv1), (uu0, vv1))
    if not closed:
        c0, c1 = np.mean(rings[0], axis=0), np.mean(rings[-1], axis=0)
        for s in range(minor_segs):
            sn = (s + 1) % minor_segs
            mesh.add_tri(c0, rings[0][sn], rings[0][s], slot, bone)
            mesh.add_tri(c1, rings[-1][s], rings[-1][sn], slot, bone)


def add_sphere(mesh: GeoMesh, center, radius: float, lat_segs: int, lon_segs: int, slot: str, bone: str):
    c = np.asarray(center, dtype=np.float64)
    rings = []
    for i in range(1, lat_segs):
        phi = math.pi * i / lat_segs
        sp, cp = math.sin(phi), math.cos(phi)
        rings.append(np.asarray([
            np.array([sp * math.cos(2 * math.pi * j / lon_segs), cp, sp * math.sin(2 * math.pi * j / lon_segs)]) * radius + c
            for j in range(lon_segs)
        ]))
    north = c + np.array([0.0, radius, 0.0])
    south = c + np.array([0.0, -radius, 0.0])
    for j in range(lon_segs):
        jn = (j + 1) % lon_segs
        mesh.add_tri(north, rings[0][jn], rings[0][j], slot, bone, (0.5, 0.05), (0.7, 0.25), (0.3, 0.25))
        mesh.add_tri(south, rings[-1][j], rings[-1][jn], slot, bone, (0.5, 0.95), (0.3, 0.75), (0.7, 0.75))
    # Map sphere UV cleanly around radial tile so core orb Fresnel glow shows properly!
    for r in range(len(rings) - 1):
        r0, r1 = rings[r], rings[r + 1]
        for s in range(lon_segs):
            sn = (s + 1) % lon_segs
            p0, p1, p2, p3 = r0[s], r0[sn], r1[sn], r1[s]
            def _uv(p):
                rel = (p - c) / max(radius, 1e-6)
                return (float(0.5 + 0.48 * rel[0]), float(0.5 - 0.48 * rel[1]))
            mesh.add_quad(p0, p1, p2, p3, slot, bone, _uv(p0), _uv(p1), _uv(p2), _uv(p3))


def add_diamond_shard(mesh: GeoMesh, center, h: float, w: float, d: float, R: np.ndarray, slot: str, bone: str):
    c = np.asarray(center, dtype=np.float64)
    top = R @ np.array([0, h, 0]) + c
    bot = R @ np.array([0, -h * 0.78, 0]) + c
    mid = [R @ np.array([w, 0, 0]) + c, R @ np.array([0, 0, d]) + c,
           R @ np.array([-w, 0, 0]) + c, R @ np.array([0, 0, -d]) + c]
    for i in range(4):
        ni = (i + 1) % 4
        mesh.add_tri(top, mid[ni], mid[i], slot, bone)
        mesh.add_tri(bot, mid[i], mid[ni], slot, bone)


def add_curved_wing_blade(mesh: GeoMesh, origin, length: float, width: float, thick: float,
                          angle_z_deg: float, arch_y: float, droop_y: float, side: float,
                          slot_body: str, slot_trim: str, bone: str, segs: int = 6):
    o = np.asarray(origin, dtype=np.float64)
    R = rot_matrix(0, 0, angle_z_deg * side)
    rings = []
    for k in range(segs):
        t = k / (segs - 1)
        x = side * length * t
        y = arch_y * math.sin(t * math.pi * 0.92) + droop_y * (t ** 2.1)
        w = width * (0.58 + 0.48 * math.sin(t * math.pi * 0.78)) * (1.0 - 0.88 * (t ** 2.6))
        th = thick * (1.0 - 0.76 * (t ** 1.1))
        pts = np.array([[x, y + w * 0.88, 0.0], [x, y + w * 0.14, th],
                        [x, y - w * 0.72, 0.0], [x, y + w * 0.14, -th]])
        rings.append(np.array([R @ p + o for p in pts]))
    tip = R @ np.array([side * (length * 1.10), arch_y * 0.18 + droop_y * 1.18, 0.0]) + o
    add_loft(mesh, rings, slot_body, bone, True, False,
             slot_fn=lambda r, s: slot_trim if (s in (0, 3) and r >= 1) else slot_body)
    last = rings[-1]
    for s in range(4):
        sn = (s + 1) % 4
        mesh.add_tri(tip, last[s], last[sn], slot_trim if s == 0 else slot_body, bone)


def add_faceted_strut(mesh: GeoMesh, p0, p1, r0: float, r1: float, slot: str, bone: str, segs: int = 4):
    a, b = np.asarray(p0, dtype=np.float64), np.asarray(p1, dtype=np.float64)
    d = b - a
    L = np.linalg.norm(d)
    if L < 1e-6:
        return
    u = d / L
    up = np.array([0.0, 0.0, 1.0]) if abs(u[2]) < 0.9 else np.array([1.0, 0.0, 0.0])
    v = np.cross(u, up); v /= np.linalg.norm(v)
    w = np.cross(u, v)
    ang = np.linspace(0, 2 * math.pi, segs, endpoint=False)
    ring0 = np.array([a + r0 * (math.cos(t) * v + math.sin(t) * w) for t in ang])
    ring1 = np.array([b + r1 * (math.cos(t) * v + math.sin(t) * w) for t in ang])
    add_loft(mesh, [ring0, ring1], slot, bone, True, True)


def add_beveled_half_blade(mesh: GeoMesh, y_vals, x_outer, x_inner, z_ridge, z_inner,
                           side: float, slot_edge: str, slot_face: str, slot_inner: str, bone: str = "BLADE"):
    rings = []
    for i, y in enumerate(y_vals):
        xo, xi = side * x_outer[i], side * x_inner[i]
        xr = side * (x_inner[i] + (x_outer[i] - x_inner[i]) * 0.42)
        zr, zi = z_ridge[i], z_inner[i]
        if side > 0:
            rings.append(np.array([[xo, y, 0.0], [xr, y, zr], [xi, y, zi], [xi, y, -zi], [xr, y, -zr]]))
        else:
            rings.append(np.array([[xo, y, 0.0], [xr, y, -zr], [xi, y, -zi], [xi, y, zi], [xr, y, zr]]))
    add_loft(mesh, rings, slot_face, bone, True, False,
             slot_fn=lambda r, s: slot_edge if s in (0, 4) else (slot_inner if s == 2 else slot_face))
    c = np.mean(rings[-1], axis=0)
    for s in range(5):
        sn = (s + 1) % 5
        mesh.add_tri(c, rings[-1][s], rings[-1][sn], slot_edge, bone)


def add_blade_tip_spear(mesh: GeoMesh, y_start: float, y_tip: float, half_w: float, z_ridge: float,
                        slot_left: str, slot_right: str, slot_edge: str, bone: str = "BLADE"):
    p_tip = np.array([0.0, y_tip, 0.0])
    y_mid = y_start + (y_tip - y_start) * 0.44
    hw_m, zr_m = half_w * 0.72, z_ridge * 0.72
    r0 = np.array([[half_w, y_start, 0.0], [0.0, y_start, z_ridge], [-half_w, y_start, 0.0], [0.0, y_start, -z_ridge]])
    r1 = np.array([[hw_m, y_mid, 0.0], [0.0, y_mid, zr_m], [-hw_m, y_mid, 0.0], [0.0, y_mid, -zr_m]])
    mats = [slot_right, slot_left, slot_left, slot_right]
    for s in range(4):
        sn = (s + 1) % 4
        m = mats[s]
        mesh.add_quad(r0[s], r0[sn], r1[sn], r1[s], m, bone)
        mesh.add_tri(p_tip, r1[s], r1[sn], slot_edge if s in (0, 2) else m, bone)
    c0 = np.mean(r0, axis=0)
    for s in range(4):
        sn = (s + 1) % 4
        mesh.add_tri(c0, r0[sn], r0[s], slot_edge, bone)


def add_grip_and_collars(mesh: GeoMesh, y_bot: float, y_top: float, slot_ring: str, slot_accent: str,
                         rx: float = 0.56, rz: float = 0.44, rings_n: int = 3):
    n_seg, steps = 8, 6
    rings = []
    for i in range(steps + 1):
        t = i / steps
        y = y_bot + (y_top - y_bot) * t
        bulge = 1.0 + 0.08 * math.sin(t * math.pi)
        ang = np.linspace(0, 2 * math.pi, n_seg, endpoint=False)
        rings.append(np.stack([rx * bulge * np.cos(ang), np.full(n_seg, y), rz * bulge * np.sin(ang)], axis=1))
    add_loft(mesh, rings, "leather_wrap", "HILT", True, True)
    for k in range(rings_n):
        yk = y_bot + (y_top - y_bot) * (k + 0.5) / rings_n
        add_cylinder_y(mesh, yk - 0.14, yk + 0.14, rx * 1.18, rz * 1.22, rx * 1.18, rz * 1.22, 8, slot_ring, "HILT")
    add_cylinder_y(mesh, y_top - 0.34, y_top + 0.24, rx * 1.30, rz * 1.32, rx * 1.62, rz * 1.56, 8, slot_ring, "HILT")
    add_cylinder_y(mesh, y_bot - 0.26, y_bot + 0.26, rx * 1.38, rz * 1.36, rx * 1.20, rz * 1.20, 8, slot_accent, "HILT")


def add_crossguard_bezel(mesh: GeoMesh, cy: float, r_outer: float, z_half: float,
                         slot_outer: str, core_r: float):
    add_torus(mesh, [0, cy, 0], r_outer, 0.28, z_half * 0.58, 18, 4, np.eye(3), slot_outer, "CROSSGUARD")
    add_sphere(mesh, [0, cy, 0], core_r, 8, 12, "core_orb", "CORE_ORB")
    add_torus(mesh, [0, cy, 0], core_r + 0.11, 0.08, 0.15, 16, 4, np.eye(3), "rune_emissive", "CORE_ORB")


def add_filigree_rib(mesh: GeoMesh, y0: float, y1: float, x_base: float, z_off: float,
                     side: float, slot: str, bone: str = "BLADE"):
    pts = [np.array([side * (x_base * (1.0 - 0.36 * (k / 7.0)) + 0.14 * math.sin((k / 7.0) * math.pi * 2.0)),
                     y0 + (y1 - y0) * (k / 7.0), z_off * (1.0 - 0.28 * (k / 7.0))])
           for k in range(8)]
    for k in range(len(pts) - 1):
        r0 = 0.085 * (1.0 - k / 12.0)
        r1 = 0.085 * (1.0 - (k + 1) / 12.0)
        add_faceted_strut(mesh, pts[k], pts[k + 1], r0, r1, slot, bone, 4)
        p0, p1 = pts[k].copy(), pts[k + 1].copy()
        p0[2] = -p0[2]; p1[2] = -p1[2]
        add_faceted_strut(mesh, p0, p1, r0, r1, slot, bone, 4)


# ---------------------------------------------------------------------------
# The 4 Approved Sculpted Greatsword Builders
# ---------------------------------------------------------------------------
def build_base() -> GeoMesh:
    m = GeoMesh()
    cy = 7.7
    for b in ("HALO_SOLAR", "HALO_LUNAR", "SHARDS", "CORE_ORB", "CROSSGUARD"):
        m.set_pivot(b, (0.0, cy, 0.0))
    m.set_pivot("POMMEL_SHARD", (0.0, -0.78, 0.0))

    add_grip_and_collars(m, 0.2, 6.1, "gold_antique", "gold_24k", 0.56, 0.44, 3)
    add_sphere(m, [0, -0.78, 0], 0.54, 6, 8, "obsidian", "POMMEL_SHARD")
    for s in (-1.0, 1.0):
        add_curved_wing_blade(m, [s * 0.16, -0.18, 0], 1.25, 0.32, 0.20, -68, 0.14, 0.36, s, "gold_24k", "gold_antique", "POMMEL_SHARD", 5)

    add_crossguard_bezel(m, cy, 1.48, 0.96, "gold_antique", 0.96)
    for s in (-1.0, 1.0):
        add_curved_wing_blade(m, [s * 1.15, cy + 0.14, 0], 3.70, 0.66, 0.42, 18, 0.35, 0.95, s, "gold_antique", "gold_24k", "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.10, cy - 0.14, 0], 3.05, 0.46, 0.32, -26, -0.18, -0.58, s, "gold_dark", "gold_24k", "CROSSGUARD", 6)
        add_diamond_shard(m, [s * 1.50, cy + 1.08, 0], 0.66, 0.24, 0.20, rot_matrix(0, 0, -16 * s), "rune_emissive", "CROSSGUARD")

    y_vals = [8.8, 11.2, 15.0, 20.0, 25.0, 29.2]
    xo =     [2.16, 1.96, 1.84, 1.68, 1.52, 1.32]
    xi =     [0.52, 0.44, 0.38, 0.32, 0.25, 0.14]
    zr =     [0.64, 0.56, 0.49, 0.42, 0.35, 0.26]
    zi =     [0.34, 0.29, 0.24, 0.20, 0.16, 0.12]
    for s in (-1.0, 1.0):
        add_beveled_half_blade(m, y_vals, xo, xi, zr, zi, s, "edge_platinum", "damascus_dark", "damascus_mid")
        add_filigree_rib(m, 9.2, 18.2, 0.92, 0.52, s, "gold_24k")
    add_cylinder_y(m, 8.8, 29.2, 0.44, 0.34, 0.22, 0.22, 6, "damascus_dark", "BLADE")
    add_cylinder_y(m, 9.4, 27.6, 0.13, 0.38, 0.08, 0.28, 4, "gold_24k", "BLADE")
    for s in (-1.0, 1.0):
        add_faceted_strut(m, [0, 14.0, 0.46], [s * 0.62, 9.6, 0.48], 0.13, 0.19, "gold_24k", "BLADE")
        add_faceted_strut(m, [0, 14.0, -0.46], [s * 0.62, 9.6, -0.48], 0.13, 0.19, "gold_24k", "BLADE")
    add_blade_tip_spear(m, 29.1, 33.9, 1.33, 0.32, "damascus_dark", "damascus_mid", "edge_platinum")

    add_torus(m, [0, cy, 0], 3.20, 0.17, 0.14, 24, 4, rot_matrix(36, 18, -28), "halo_ring_a", "HALO_SOLAR")
    add_torus(m, [0, cy, 0], 2.75, 0.14, 0.12, 24, 4, rot_matrix(-38, -16, 30), "silver_astral", "HALO_LUNAR")

    for idx in range(6):
        ang = math.radians(idx * 60 + 25)
        r = 3.95 if idx % 2 == 0 else 3.55
        pos = [r * math.cos(ang), cy + r * math.sin(ang) * 0.85, 0.45 * math.sin(ang * 2)]
        add_diamond_shard(m, pos, 0.46, 0.16, 0.14, rot_matrix(12, idx * 35, math.degrees(ang) - 90),
                          "silver_astral" if idx % 2 else "gold_24k", "SHARDS")
    return m


def build_solar() -> GeoMesh:
    m = GeoMesh()
    cy = 7.8
    for b in ("HALO_SOLAR", "HALO_LUNAR", "HALO_ARMILLARY", "SHARDS", "CORE_ORB", "CROSSGUARD"):
        m.set_pivot(b, (0.0, cy, 0.0))
    m.set_pivot("RICASSO_FINS", (0.0, 13.0, 0.0))
    m.set_pivot("POMMEL_SHARD", (0.0, -1.35, 0.0))

    add_grip_and_collars(m, 0.2, 6.2, "gold_24k", "gold_antique", 0.56, 0.44, 4)
    add_diamond_shard(m, [0, -1.35, 0], 1.15, 0.42, 0.30, np.eye(3), "gold_24k", "POMMEL_SHARD")
    for s in (-1.0, 1.0):
        add_curved_wing_blade(m, [s * 0.16, -0.35, 0], 1.55, 0.32, 0.20, -60, 0.18, 0.42, s, "gold_antique", "gold_24k", "POMMEL_SHARD", 5)

    add_crossguard_bezel(m, cy, 1.56, 1.05, "gold_antique", 0.98)
    for s in (-1.0, 1.0):
        add_curved_wing_blade(m, [s * 1.15, cy + 0.52, 0.10], 5.15, 0.82, 0.44, 24, 0.55, 1.55, s, "gold_antique", "damascus_ivory", "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.25, cy + 0.08, -0.06], 4.45, 0.68, 0.38, 8, 0.32, 0.92, s, "gold_24k", "gold_dark", "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.15, cy - 0.32, 0.08], 3.55, 0.52, 0.32, -12, -0.10, 0.28, s, "gold_dark", "gold_24k", "CROSSGUARD", 5)

    y_vals = [8.9, 11.4, 15.6, 20.6, 25.6, 29.8]
    xo =     [2.32, 2.12, 1.96, 1.78, 1.60, 1.38]
    xi =     [0.54, 0.46, 0.40, 0.33, 0.26, 0.14]
    zr =     [0.68, 0.60, 0.52, 0.44, 0.37, 0.28]
    zi =     [0.36, 0.31, 0.26, 0.22, 0.17, 0.12]
    for s in (-1.0, 1.0):
        add_beveled_half_blade(m, y_vals, xo, xi, zr, zi, s, "edge_gold", "damascus_ivory", "gold_dark")
        add_filigree_rib(m, 9.4, 21.8, 0.98, 0.54, s, "gold_antique")
        add_faceted_strut(m, [s * 0.26, 9.8, 0.38], [s * 0.12, 28.2, 0.24], 0.06, 0.04, "rune_emissive", "BLADE")
        add_faceted_strut(m, [s * 0.26, 9.8, -0.38], [s * 0.12, 28.2, -0.24], 0.06, 0.04, "rune_emissive", "BLADE")
    add_cylinder_y(m, 8.9, 29.8, 0.46, 0.34, 0.20, 0.22, 6, "gold_dark", "BLADE")
    add_cylinder_y(m, 9.8, 28.6, 0.10, 0.40, 0.06, 0.28, 4, "rune_emissive", "BLADE")
    add_blade_tip_spear(m, 29.7, 34.8, 1.40, 0.34, "damascus_ivory", "gold_24k", "edge_gold")

    add_torus(m, [0, cy, 0], 3.70, 0.17, 0.14, 24, 4, rot_matrix(28, 16, -18), "halo_ring_a", "HALO_SOLAR")
    add_torus(m, [0, cy, 0], 3.05, 0.14, 0.12, 24, 4, rot_matrix(-34, -20, 24), "gold_antique", "HALO_LUNAR")
    add_torus(m, [0, cy, 0], 2.28, 0.08, 0.08, 22, 4, rot_matrix(10, 0, 0), "rune_emissive", "HALO_ARMILLARY")

    for s in (-1.0, 1.0):
        add_diamond_shard(m, [s * 2.90, 11.8, 0.22], 1.85, 0.36, 0.18, rot_matrix(0, 0, -10 * s), "gold_24k", "RICASSO_FINS")
        add_diamond_shard(m, [s * 2.68, 15.6, -0.18], 1.35, 0.26, 0.14, rot_matrix(0, 0, -6 * s), "damascus_ivory", "RICASSO_FINS")
        add_diamond_shard(m, [s * 4.45, cy + 2.35, 0.35], 0.54, 0.18, 0.15, rot_matrix(12, 20, -32 * s), "rune_emissive", "SHARDS")
    return m


def build_lunar() -> GeoMesh:
    m = GeoMesh()
    cy = 7.8
    for b in ("HALO_SOLAR", "HALO_LUNAR", "SHARDS", "CORE_ORB", "CROSSGUARD"):
        m.set_pivot(b, (0.0, cy, 0.0))
    m.set_pivot("POMMEL_SHARD", (0.0, -1.55, 0.0))

    add_grip_and_collars(m, 0.2, 6.2, "silver_astral", "titanium_dark", 0.55, 0.43, 3)
    add_diamond_shard(m, [0, -1.55, 0], 0.96, 0.46, 0.36, np.eye(3), "rune_emissive", "POMMEL_SHARD")
    add_torus(m, [0, -1.55, 0], 0.72, 0.065, 0.065, 18, 4, rot_matrix(62, 18, 0), "silver_astral", "POMMEL_SHARD")

    add_crossguard_bezel(m, cy, 1.56, 1.04, "silver_astral", 0.98)
    for s in (-1.0, 1.0):
        add_torus(m, [s * 0.42, cy + 0.55, 0], 3.95, 0.26, 0.24, 14, 4, np.eye(3), "silver_astral", "CROSSGUARD",
                  arc_start_deg=(-58 if s > 0 else 128), arc_end_deg=(52 if s > 0 else 238))
        add_curved_wing_blade(m, [s * 1.38, cy - 0.10, 0], 4.25, 0.62, 0.38, 36, 0.42, 1.45, s, "titanium_dark", "silver_astral", "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.25, cy - 0.35, 0], 3.25, 0.42, 0.28, -22, -0.15, -0.45, s, "damascus_dark", "silver_astral", "CROSSGUARD", 5)

    y_vals = [8.9, 11.8, 16.0, 21.0, 26.0, 29.8]
    xo =     [2.28, 2.04, 1.90, 1.78, 1.60, 1.40]
    xi =     [0.64, 0.68, 0.64, 0.56, 0.42, 0.16]
    zr =     [0.64, 0.56, 0.50, 0.42, 0.35, 0.26]
    zi =     [0.32, 0.27, 0.24, 0.20, 0.16, 0.12]
    for s in (-1.0, 1.0):
        add_beveled_half_blade(m, y_vals, xo, xi, zr, zi, s, "edge_platinum", "damascus_dark", "silver_astral")
        add_filigree_rib(m, 9.6, 19.6, 1.15, 0.50, s, "silver_astral")
    for yb in (12.8, 18.6, 24.4):
        for s in (-1.0, 1.0):
            add_faceted_strut(m, [s * 0.66, yb, 0.16], [0, yb + 0.72, 0.0], 0.09, 0.07, "silver_astral", "BLADE")
            add_faceted_strut(m, [s * 0.66, yb, -0.16], [0, yb + 0.72, 0.0], 0.09, 0.07, "silver_astral", "BLADE")
    add_cylinder_y(m, 9.4, 29.2, 0.06, 0.06, 0.04, 0.04, 4, "rune_emissive", "BLADE")
    add_blade_tip_spear(m, 29.6, 34.8, 1.42, 0.34, "damascus_dark", "damascus_silver", "edge_platinum")

    add_torus(m, [0, cy, 0], 3.55, 0.15, 0.12, 24, 4, rot_matrix(36, -18, 28), "halo_ring_a", "HALO_LUNAR")
    add_torus(m, [0, cy, 0], 2.95, 0.12, 0.10, 24, 4, rot_matrix(-40, 14, -22), "silver_astral", "HALO_SOLAR")
    for idx in range(6):
        ang = math.radians(idx * 60 + 15)
        r = 4.25 if idx % 2 == 0 else 3.70
        pos = [r * math.cos(ang), cy + r * math.sin(ang) * 0.88, 0.55 * math.cos(ang * 2)]
        add_diamond_shard(m, pos, 0.54, 0.19, 0.16, rot_matrix(15, idx * 45, math.degrees(ang) - 90),
                          "rune_emissive" if idx % 2 else "silver_astral", "SHARDS")
    return m


def build_absolute() -> GeoMesh:
    m = GeoMesh()
    cy = 8.0
    for b in ("HALO_SOLAR", "HALO_LUNAR", "HALO_ARMILLARY", "SHARDS", "CORE_ORB", "CROSSGUARD"):
        m.set_pivot(b, (0.0, cy, 0.0))
    m.set_pivot("RICASSO_FINS", (0.0, 13.0, 0.0))
    m.set_pivot("POMMEL_SHARD", (0.0, -1.65, 0.0))

    add_grip_and_collars(m, 0.0, 6.4, "gold_24k", "silver_astral", 0.58, 0.46, 4)
    add_diamond_shard(m, [0, -1.65, 0], 1.12, 0.50, 0.36, np.eye(3), "obsidian", "POMMEL_SHARD")
    add_torus(m, [0, -1.65, 0], 0.90, 0.075, 0.065, 18, 4, rot_matrix(58, 22, -16), "gold_24k", "POMMEL_SHARD")
    add_torus(m, [0, -1.65, 0], 0.70, 0.055, 0.055, 18, 4, rot_matrix(-50, -18, 28), "silver_astral", "POMMEL_SHARD")

    add_crossguard_bezel(m, cy, 1.72, 1.18, "gold_antique", 1.10)
    for s in (-1.0, 1.0):
        mat_main = "gold_antique" if s > 0 else "titanium_dark"
        mat_trim = "damascus_ivory" if s > 0 else "silver_astral"
        add_curved_wing_blade(m, [s * 1.25, cy + 0.58, 0.12], 5.85, 0.92, 0.48, 24, 0.65, 1.90, s, mat_main, mat_trim, "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.35, cy + 0.10, -0.06], 5.05, 0.72, 0.42, 6, 0.35, 0.95, s,
                              "gold_24k" if s > 0 else "damascus_dark", "gold_dark" if s > 0 else "silver_astral", "CROSSGUARD", 6)
        add_curved_wing_blade(m, [s * 1.18, cy - 0.38, 0.08], 3.95, 0.52, 0.34, -18, -0.10, -0.18, s,
                              mat_trim, "gold_24k" if s > 0 else "silver_astral", "CROSSGUARD", 5)
        add_torus(m, [s * 0.45, cy + 0.45, 0], 4.20, 0.20, 0.18, 14, 4, np.eye(3),
                  "gold_24k" if s > 0 else "silver_astral", "CROSSGUARD",
                  arc_start_deg=(-54 if s > 0 else 132), arc_end_deg=(48 if s > 0 else 234))

    y_vals = [9.2, 12.2, 16.5, 21.6, 26.8, 30.8]
    xo =     [2.62, 2.34, 2.16, 1.98, 1.75, 1.48]
    xi =     [0.72, 0.76, 0.70, 0.59, 0.44, 0.16]
    zr =     [0.74, 0.66, 0.57, 0.48, 0.39, 0.28]
    zi =     [0.38, 0.33, 0.28, 0.23, 0.18, 0.13]
    add_beveled_half_blade(m, y_vals, xo, xi, zr, zi, +1.0, "edge_gold", "damascus_ivory", "gold_dark")
    add_beveled_half_blade(m, y_vals, xo, xi, zr, zi, -1.0, "edge_platinum", "damascus_dark", "silver_astral")
    add_filigree_rib(m, 9.8, 23.2, 1.32, 0.56, +1.0, "gold_antique")
    add_filigree_rib(m, 9.8, 23.2, 1.32, 0.56, -1.0, "silver_astral")
    for idx, yb in enumerate((12.4, 17.6, 22.8, 27.2)):
        mc = "gold_24k" if idx % 2 == 0 else "silver_astral"
        for s in (-1.0, 1.0):
            add_faceted_strut(m, [s * 0.70, yb, 0.18], [0, yb + 0.85, 0.0], 0.11, 0.08, mc, "BLADE")
            add_faceted_strut(m, [s * 0.70, yb, -0.18], [0, yb + 0.85, 0.0], 0.11, 0.08, mc, "BLADE")
    add_cylinder_y(m, 9.6, 30.2, 0.07, 0.07, 0.04, 0.04, 4, "rune_emissive", "BLADE")
    add_blade_tip_spear(m, 30.6, 36.6, 1.50, 0.36, "damascus_dark", "damascus_ivory", "edge_platinum")

    for s in (-1.0, 1.0):
        m_fin = "gold_24k" if s > 0 else "silver_astral"
        m_in = "damascus_ivory" if s > 0 else "damascus_dark"
        add_curved_wing_blade(m, [s * 2.55, 10.6, 0.24], 4.45, 0.68, 0.26, 74, 0.42, 0.55, s, m_fin, m_in, "RICASSO_FINS", 6)
        add_curved_wing_blade(m, [s * 2.75, 15.6, -0.18], 3.30, 0.48, 0.20, 78, 0.28, 0.35, s, m_in, m_fin, "RICASSO_FINS", 5)

    add_torus(m, [0, cy, 0], 4.45, 0.19, 0.15, 26, 4, rot_matrix(22, 14, -20), "halo_ring_a", "HALO_SOLAR")
    add_torus(m, [0, cy, 0], 3.70, 0.15, 0.12, 26, 4, rot_matrix(-38, -22, 28), "silver_astral", "HALO_LUNAR")
    add_torus(m, [0, cy, 0], 2.85, 0.13, 0.11, 24, 4, rot_matrix(58, -32, 12), "obsidian", "HALO_ARMILLARY")
    add_torus(m, [0, cy, 0], 2.15, 0.055, 0.055, 22, 4, np.eye(3), "rune_emissive", "HALO_ARMILLARY")

    for idx in range(10):
        ang = math.radians(idx * 36 + 18)
        r = 5.20 if idx % 2 == 0 else 4.70
        pos = [r * math.cos(ang), cy + r * math.sin(ang) * 0.90, 0.70 * math.sin(ang * 3)]
        m_sh = "gold_24k" if math.cos(ang) >= 0 else "silver_astral"
        add_diamond_shard(m, pos, 0.58 if idx % 2 == 0 else 0.42, 0.19, 0.15,
                          rot_matrix(14, idx * 28, math.degrees(ang) - 90), m_sh, "SHARDS")
    return m


# ---------------------------------------------------------------------------
# Articulated GeckoLib Animation Clip File
# ---------------------------------------------------------------------------
def build_animations() -> dict:
    return {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 4.0,
                "bones": {
                    "HALO_SOLAR": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, 360]},
                    },
                    "HALO_LUNAR": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, -360]},
                    },
                    "HALO_ARMILLARY": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [18, 180, 0], "4.0": [0, 360, 0]},
                    },
                    "SHARDS": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, 360]},
                    },
                    "POMMEL_SHARD": {
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 0.35, 0], "4.0": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 360, 0]},
                    },
                    "RICASSO_FINS": {
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 0.45, 0], "4.0": [0, 0, 0]},
                    },
                },
            },
            "stance_switch": {
                "animation_length": 0.45,
                "bones": {
                    "HALO_SOLAR": {"rotation": {"0.0": [0, 0, 0], "0.22": [22, 40, 180], "0.45": [0, 0, 360]}},
                    "HALO_LUNAR": {"rotation": {"0.0": [0, 0, 0], "0.22": [-26, -42, -180], "0.45": [0, 0, -360]}},
                    "RICASSO_FINS": {"position": {"0.0": [0, 0, 0], "0.22": [0, 0.9, 0], "0.45": [0, 0, 0]}},
                },
            },
            "heavy_cleave": {
                "animation_length": 0.55,
                "bones": {
                    "HALO_SOLAR": {"rotation": {"0.0": [0, 0, 0], "0.55": [0, 0, 540]}},
                    "HALO_LUNAR": {"rotation": {"0.0": [0, 0, 0], "0.55": [0, 0, -540]}},
                    "SHARDS": {"rotation": {"0.0": [0, 0, 0], "0.55": [0, 0, -360]}},
                    "RICASSO_FINS": {"position": {"0.0": [0, 0, 0], "0.25": [0, 1.2, 0], "0.55": [0, 0, 0]}},
                },
            },
            "judgment_slam": {
                "animation_length": 0.70,
                "bones": {
                    "HALO_SOLAR": {"rotation": {"0.0": [0, 0, 0], "0.35": [60, 0, 180], "0.70": [0, 0, 360]}},
                    "HALO_LUNAR": {"rotation": {"0.0": [0, 0, 0], "0.35": [-60, 0, -180], "0.70": [0, 0, -360]}},
                    "HALO_ARMILLARY": {"rotation": {"0.0": [0, 0, 0], "0.70": [0, 360, 0]}},
                    "POMMEL_SHARD": {"position": {"0.0": [0, 0, 0], "0.35": [0, -0.5, 0], "0.70": [0, 0, 0]}},
                },
            },
        },
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview", type=str, default="", help="Optional path for 4-atlas contact sheet")
    args = parser.parse_args()

    GEO_DIR.mkdir(parents=True, exist_ok=True)
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    ANIM_DIR.mkdir(parents=True, exist_ok=True)

    forms = [
        ("base",     "eclipse_blade.geo.json",          build_base),
        ("solar",    "eclipse_blade_solar.geo.json",    build_solar),
        ("lunar",    "eclipse_blade_lunar.geo.json",    build_lunar),
        ("absolute", "eclipse_blade_absolute.geo.json", build_absolute),
    ]
    previews = []
    for name, geo_file, builder in forms:
        mesh = builder()
        geo_path = GEO_DIR / geo_file
        with open(geo_path, "w", encoding="utf-8") as f:
            json.dump(mesh.to_geo_json("geometry.eclipse_blade_" + name), f, separators=(",", ":"))
        diff_img, emis_img = build_form_atlases(name)
        diff_img.save(TEX_DIR / f"eclipse_v3_{name}.png", "PNG")
        emis_img.save(TEX_DIR / f"eclipse_v3_{name}_emissive.png", "PNG")
        previews.append((name, diff_img, emis_img))
        print(f"Exported {name:8s}: {geo_file:32s} ({mesh.tri_count():4d} tris, {len(mesh.bones):2d} bones: {sorted(mesh.bones.keys())})")

    anim_path = ANIM_DIR / "eclipse_blade.animation.json"
    with open(anim_path, "w", encoding="utf-8") as f:
        json.dump(build_animations(), f, indent=2)
    print(f"Exported {anim_path.name}")

    if args.preview:
        sheet = Image.new("RGB", (ATLAS_SIZE * 2 + 32, ATLAS_SIZE * 2 + 32), (16, 18, 26))
        for i, (name, d_img, _) in enumerate(previews):
            r, c = divmod(i, 2)
            sheet.paste(d_img.convert("RGB"), (12 + c * (ATLAS_SIZE + 8), 12 + r * (ATLAS_SIZE + 8)))
        Path(args.preview).parent.mkdir(parents=True, exist_ok=True)
        sheet.save(args.preview, "PNG")
        print(f"Saved atlas preview -> {args.preview}")


if __name__ == "__main__":
    main()
