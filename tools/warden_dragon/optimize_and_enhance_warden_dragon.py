#!/usr/bin/env python3
"""Warden Dragon performance & visual upgrade pipeline.

1. Backs up original assets (if not already backed up) to an out-of-repo scratch directory.
2. Upgrades `assets/duality_warden_dragon/textures/entity/warden_dragon.png` (2048x2048)
   using exact per-triangle UV rasterization + material IDs (0..8) + 3D world-space shading
   + island distance-transform bevel/AO so every scale, stone plate, gold trim, crystal,
   horn, claw, spike, sculk vein, and soul core looks cohesive and handcrafted.
3. Generates `assets/duality_warden_dragon/textures/entity/warden_dragon_glow.png` (2048x2048)
   so the core, crystals, and glowing sculk seams pulse cleanly with zero washout.
4. Decimates `warden_dragon.weighted_mesh.json` from 125,436 triangles (~47 MB) down to
   ~20,000-25,000 triangles (~6-8 MB) via per-object, UV-aware spatial vertex clustering,
   preserving 111 bones, normalized weights, smooth unit normals, all 80 object records,
   exact parser invariants, and full SHA-256 component digests.
5. Compresses active animations to
   `assets/duality_warden_dragon/animations/entity/warden_dragon.animation.json`
   (~3-6 MB instead of 33.7 MB) while leaving rollback `assets/duality/...` untouched.
6. Updates `docs/WardenDragon/phase_g1_conversion_manifest.json` with exact byte counts,
   LF SHA-256 hashes, and updated contract counts.
"""
from __future__ import annotations

import hashlib
import json
import math
import os
import shutil
import sys
import time
from pathlib import Path
from typing import Dict, List, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[2]
BACKUP_DIR = Path(
    os.environ.get(
        "WD_BACKUP_DIR",
        "C:/Users/Hoan Thien/.gemini/antigravity-cli/brain/71d8aeb9-ad5c-4c75-b880-8ef4465b1632/scratch/warden_dragon_backup",
    )
)

WD_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality_warden_dragon"
MESH_PATH = WD_ROOT / "weighted_mesh" / "entity" / "warden_dragon.weighted_mesh.json"
GEO_PATH = WD_ROOT / "geo" / "entity" / "warden_dragon.geo.json"
TEX_PATH = WD_ROOT / "textures" / "entity" / "warden_dragon.png"
GLOW_PATH = WD_ROOT / "textures" / "entity" / "warden_dragon_glow.png"
ROLLBACK_ANIM_PATH = REPO_ROOT / "src" / "main" / "resources" / "assets" / "duality" / "animations" / "entity" / "warden_dragon.animation.json"
ACTIVE_ANIM_PATH = WD_ROOT / "animations" / "entity" / "warden_dragon.animation.json"
MANIFEST_PATH = REPO_ROOT / "docs" / "WardenDragon" / "phase_g1_conversion_manifest.json"

TEX_SIZE = 2048

# Target triangle ratio per material family (keeps focal anatomy & crystals super sharp
# while slashing bloated sculk blobs & stone tail rings!)
MAT_KEEP_RATIO = {
    0: 0.16,  # Stone armor (37,908 -> ~6,000)
    1: 0.11,  # Sculk (57,674 -> ~6,300)
    2: 0.36,  # Gold trim (8,392 -> ~3,000)
    3: 1.00,  # Crystal (1,532 -> 1,532)
    4: 0.48,  # Horn / Fangs (2,964 -> ~1,400)
    5: 0.42,  # Claws (4,832 -> ~2,000)
    6: 0.42,  # Spikes / CoreCage (4,138 -> ~1,750)
    7: 0.48,  # Body / Jaw (7,776 -> ~3,700)
    8: 1.00,  # Core (220 -> 220)
}

# Extra protection for iconic head/jaw/crown silhouettes
OBJECT_RATIO_OVERRIDE = {
    "WD_Core": 1.0,
    "WD_CoreRoot": 0.55,
    "WD_CoreCage": 0.55,
    "WD_Jaw": 0.85,
    "WD_ArmorG_Crown": 0.55,
    "WD_ArmorG_Cheek_L": 0.50,
    "WD_ArmorG_JawBand_L": 0.60,
    "WD_HornPrimary_L": 0.65,
    "WD_Fangs_Upper_L": 0.55,
    "WD_Fangs_Lower_L": 0.55,
    "WD_Sculk_Skull": 0.18,
    "WD_Sculk_Neck": 0.14,
}


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def ensure_backups() -> None:
    BACKUP_DIR.mkdir(parents=True, exist_ok=True)
    for src, name in [
        (MESH_PATH, "warden_dragon.weighted_mesh.json"),
        (TEX_PATH, "warden_dragon.png"),
        (MANIFEST_PATH, "phase_g1_conversion_manifest.json"),
    ]:
        dst = BACKUP_DIR / name
        if not dst.exists():
            shutil.copy2(src, dst)
            print(f"[backup] saved {dst}")
        else:
            print(f"[backup] using existing {dst}")


def load_backup_mesh() -> dict:
    with open(BACKUP_DIR / "warden_dragon.weighted_mesh.json", "r", encoding="utf-8") as f:
        return json.load(f)


def load_backup_manifest() -> dict:
    with open(BACKUP_DIR / "phase_g1_conversion_manifest.json", "r", encoding="utf-8") as f:
        return json.load(f)


# ---------------------------------------------------------------------------
# Fast vectorized 3D value noise (numpy) for seamless organic shading
# ---------------------------------------------------------------------------
def _hash3(ix: np.ndarray, iy: np.ndarray, iz: np.ndarray) -> np.ndarray:
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = n ^ (n >> 16)
    return (n.astype(np.float32)) / np.float32(4294967296.0)


def value_noise_3d(x: np.ndarray, y: np.ndarray, z: np.ndarray) -> np.ndarray:
    ix = np.floor(x).astype(np.int32)
    iy = np.floor(y).astype(np.int32)
    iz = np.floor(z).astype(np.int32)
    fx = x - ix
    fy = y - iy
    fz = z - iz
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    uz = fz * fz * (3.0 - 2.0 * fz)

    c000 = _hash3(ix, iy, iz)
    c100 = _hash3(ix + 1, iy, iz)
    c010 = _hash3(ix, iy + 1, iz)
    c110 = _hash3(ix + 1, iy + 1, iz)
    c001 = _hash3(ix, iy, iz + 1)
    c101 = _hash3(ix + 1, iy, iz + 1)
    c011 = _hash3(ix, iy + 1, iz + 1)
    c111 = _hash3(ix + 1, iy + 1, iz + 1)

    x00 = c000 + (c100 - c000) * ux
    x10 = c010 + (c110 - c010) * ux
    x01 = c001 + (c101 - c001) * ux
    x11 = c011 + (c111 - c011) * ux
    y0 = x00 + (x10 - x00) * uy
    y1 = x01 + (x11 - x01) * uy
    return y0 + (y1 - y0) * uz


def fbm_3d(x: np.ndarray, y: np.ndarray, z: np.ndarray, octaves: int = 3) -> np.ndarray:
    amp = 0.5
    freq = 1.0
    total = np.zeros_like(x, dtype=np.float32)
    norm = 0.0
    for _ in range(octaves):
        total += value_noise_3d(x * freq, y * freq, z * freq) * amp
        norm += amp
        freq *= 2.03
        amp *= 0.5
    return total / norm


def ridge_3d(x: np.ndarray, y: np.ndarray, z: np.ndarray) -> np.ndarray:
    n = value_noise_3d(x, y, z) * 2.0 - 1.0
    r = 1.0 - np.abs(n)
    return r * r


def dilate_rgb(rgb: np.ndarray, mask: np.ndarray, iterations: int = 5) -> np.ndarray:
    """Fast numpy 4/8-neighbor dilation to prevent white UV seam bleeding."""
    out = rgb.copy()
    filled = mask.copy()
    for _ in range(iterations):
        # Find empty pixels touching a filled pixel
        acc = np.zeros_like(out, dtype=np.float32)
        cnt = np.zeros(filled.shape, dtype=np.float32)
        for dy, dx in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            shifted_f = np.roll(np.roll(filled, dy, axis=0), dx, axis=1)
            shifted_c = np.roll(np.roll(out, dy, axis=0), dx, axis=1)
            # Prevent wraparound artifacts
            if dy == -1:
                shifted_f[-1, :] = False
            elif dy == 1:
                shifted_f[0, :] = False
            if dx == -1:
                shifted_f[:, -1] = False
            elif dx == 1:
                shifted_f[:, 0] = False
            add_m = shifted_f & (~filled)
            acc[add_m] += shifted_c[add_m]
            cnt[add_m] += 1.0
        upd = cnt > 0.0
        out[upd] = acc[upd] / cnt[upd, None]
        filled[upd] = True
    return out


# ---------------------------------------------------------------------------
# 1. Painterly 3D-Projected Texture Atlas + Emissive Glow Mask
# ---------------------------------------------------------------------------
def build_textures(mesh: dict) -> Tuple[bytes, bytes]:
    t0 = time.time()
    pv = np.asarray(mesh["packed_vertices"], dtype=np.float32).reshape(-1, 11)
    pt = np.asarray(mesh["packed_triangles"], dtype=np.int32).reshape(-1, 7)

    # Use original high-res triangles to paint exact UV material/position/normal maps!
    mat_img = Image.new("L", (TEX_SIZE, TEX_SIZE), 255)
    mat_draw = ImageDraw.Draw(mat_img)

    # Track per-object normalized height & UV-space bbox center using fast triangle rasterization
    # We encode mat_id (0..8) cleanly via PIL polygon draw, plus 3D pos/normal at reduced grid (1024)
    # interpolated up to 2048 for blazing speed + silky seam-free 3D shading!
    HALF = 1024
    pos_r = Image.new("RGB", (HALF, HALF), (128, 128, 128))
    nrm_r = Image.new("RGB", (HALF, HALF), (128, 255, 128))
    pos_draw = ImageDraw.Draw(pos_r)
    nrm_draw = ImageDraw.Draw(nrm_r)

    p_min = pv[:, 0:3].min(axis=0)
    p_max = pv[:, 0:3].max(axis=0)
    p_span = np.maximum(p_max - p_min, 1e-4)

    # First compute per-material average color from triangles' centroids so 3D noise is crisp
    tri_v0 = pt[:, 0]
    tri_v1 = pt[:, 1]
    tri_v2 = pt[:, 2]
    tri_mat = pt[:, 4]
    tri_mir = pt[:, 6]

    # Only need non-mirror triangles for UV coverage (mirrors share identical UVs)
    base_mask = tri_mir == 0
    v0 = tri_v0[base_mask]
    v1 = tri_v1[base_mask]
    v2 = tri_v2[base_mask]
    mats = tri_mat[base_mask]

    # Pixel coordinates (v is bottom-up in packed_vertices -> top-down in PNG)
    u0 = np.clip(pv[v0, 6] * TEX_SIZE, 0, TEX_SIZE - 1)
    w0 = np.clip((1.0 - pv[v0, 7]) * TEX_SIZE, 0, TEX_SIZE - 1)
    u1 = np.clip(pv[v1, 6] * TEX_SIZE, 0, TEX_SIZE - 1)
    w1 = np.clip((1.0 - pv[v1, 7]) * TEX_SIZE, 0, TEX_SIZE - 1)
    u2 = np.clip(pv[v2, 6] * TEX_SIZE, 0, TEX_SIZE - 1)
    w2 = np.clip((1.0 - pv[v2, 7]) * TEX_SIZE, 0, TEX_SIZE - 1)

    c_pos = (pv[v0, 0:3] + pv[v1, 0:3] + pv[v2, 0:3]) / 3.0
    c_nrm = (pv[v0, 3:6] + pv[v1, 3:6] + pv[v2, 3:6]) / 3.0
    n_len = np.maximum(np.linalg.norm(c_nrm, axis=1, keepdims=True), 1e-5)
    c_nrm = c_nrm / n_len

    p_enc = np.clip((c_pos - p_min) / p_span * 255.0, 0, 255).astype(np.uint8)
    n_enc = np.clip((c_nrm * 0.5 + 0.5) * 255.0, 0, 255).astype(np.uint8)

    u0h = u0 * 0.5
    w0h = w0 * 0.5
    u1h = u1 * 0.5
    w1h = w1 * 0.5
    u2h = u2 * 0.5
    w2h = w2 * 0.5

    for i in range(len(mats)):
        m = int(mats[i])
        mat_draw.polygon([(float(u0[i]), float(w0[i])), (float(u1[i]), float(w1[i])), (float(u2[i]), float(w2[i]))], fill=m)
        pe = (int(p_enc[i, 0]), int(p_enc[i, 1]), int(p_enc[i, 2]))
        ne = (int(n_enc[i, 0]), int(n_enc[i, 1]), int(n_enc[i, 2]))
        tri_h = [(float(u0h[i]), float(w0h[i])), (float(u1h[i]), float(w1h[i])), (float(u2h[i]), float(w2h[i]))]
        pos_draw.polygon(tri_h, fill=pe)
        nrm_draw.polygon(tri_h, fill=ne)

    # Smooth baked pos/normal slightly & upscale to 2048 so shading transitions across triangles seamlessly
    pos_2048 = np.asarray(pos_r.filter(ImageFilter.GaussianBlur(radius=1.5)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR), dtype=np.float32) / 255.0
    nrm_2048 = np.asarray(nrm_r.filter(ImageFilter.GaussianBlur(radius=1.5)).resize((TEX_SIZE, TEX_SIZE), Image.BILINEAR), dtype=np.float32) / 255.0
    mat_id = np.asarray(mat_img, dtype=np.uint8).copy()

    # Also sample original atlas coverage mask so we cover every single original UV pixel cleanly
    orig_tex = np.asarray(Image.open(BACKUP_DIR / "warden_dragon.png").convert("RGBA"), dtype=np.uint8)
    orig_cov = orig_tex[:, :, 3] > 16
    # Fill any tiny rasterization gap inside original coverage from nearest material
    cov = (mat_id < 9) | orig_cov

    # Expand material IDs 1-2px into original coverage gaps
    for _ in range(3):
        gap = (mat_id >= 9) & orig_cov
        if not np.any(gap):
            break
        for dy, dx in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            sm = np.roll(np.roll(mat_id, dy, axis=0), dx, axis=1)
            fill = gap & (sm < 9)
            mat_id[fill] = sm[fill]
            gap = (mat_id >= 9) & orig_cov

    # Fallback remaining tiny edge pixels by matching original atlas color hue/brightness
    rem = (mat_id >= 9) & orig_cov
    if np.any(rem):
        mat_id[rem] = 1  # dark sculk fallback

    # Approximate island interior factor (bevel edge vs inner plate) using blurred binary mask
    cov_img = Image.fromarray((mat_id < 9).astype(np.uint8) * 255, mode="L")
    edge_blur1 = np.asarray(cov_img.filter(ImageFilter.GaussianBlur(radius=2.5)), dtype=np.float32) / 255.0
    edge_blur2 = np.asarray(cov_img.filter(ImageFilter.GaussianBlur(radius=7.0)), dtype=np.float32) / 255.0
    # Bevel peaks right near island borders (0.55..0.85 blur1) and AO darkens deep seams
    bevel = np.clip((edge_blur1 - 0.45) / 0.50, 0.0, 1.0)
    rim = np.exp(-((edge_blur1 - 0.62) / 0.14) ** 2)
    ao = np.clip(0.58 + 0.42 * edge_blur2, 0.0, 1.0)

    # Reconstruct continuous 3D world coords (normalized -> meters) & normals
    wx = pos_2048[:, :, 0] * p_span[0] + p_min[0]
    wy = pos_2048[:, :, 1] * p_span[1] + p_min[1]
    wz = pos_2048[:, :, 2] * p_span[2] + p_min[2]
    nx = nrm_2048[:, :, 0] * 2.0 - 1.0
    ny = nrm_2048[:, :, 1] * 2.0 - 1.0
    nz = nrm_2048[:, :, 2] * 2.0 - 1.0
    nl = np.maximum(np.sqrt(nx * nx + ny * ny + nz * nz), 1e-4)
    nx /= nl
    ny /= nl
    nz /= nl

    # Lighting hint baked very subtly (upward sky bounce + directional dorsal lift)
    up_light = np.clip(ny * 0.5 + 0.5, 0.0, 1.0)
    height_norm = np.clip(pos_2048[:, :, 1], 0.0, 1.0)

    # Allocate output buffers
    rgb = np.zeros((TEX_SIZE, TEX_SIZE, 3), dtype=np.float32)
    glow = np.zeros((TEX_SIZE, TEX_SIZE, 3), dtype=np.float32)
    glow_a = np.zeros((TEX_SIZE, TEX_SIZE), dtype=np.float32)

    # Compute each material ONLY on its masked pixels for blazing speed & low RAM!
    def shade_mat(mid: int, fn) -> None:
        m = mat_id == mid
        if not np.any(m):
            return
        fn(m)

    # ------------------------------------------------------------------
    # MAT 0: Stone — Authentic Deep-Dark Deepslate Armor (clean, dark, regal)
    # ------------------------------------------------------------------
    def paint_stone(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        n1 = fbm_3d(x * 0.55, y * 0.55, z * 0.55, octaves=3)
        n2 = value_noise_3d(x * 1.8, y * 1.8, z * 1.8)
        cracks = ridge_3d(x * 0.65 + n1 * 0.30, y * 0.65, z * 0.65 + n1 * 0.30)
        crack_mask = np.clip((cracks - 0.935) / 0.055, 0.0, 1.0)
        b = bevel[m]
        r = rim[m]
        u = up_light[m]
        lum = (0.72 + 0.30 * u) * (0.80 + 0.28 * n1) * (0.92 + 0.12 * n2)
        lum = lum * (0.76 + 0.24 * ao[m]) + 0.16 * r
        # Authentic Minecraft Deepslate (cool dark slate, crisp beveled edges, zero muddy noise)
        col = np.stack([
            (28.0 + 28.0 * b) * lum,
            (32.0 + 31.0 * b) * lum,
            (40.0 + 36.0 * b) * lum,
        ], axis=-1)
        col *= (1.0 - 0.50 * crack_mask[:, None])
        teal_c = crack_mask * 0.55
        col[:, 0] += teal_c * 14.0
        col[:, 1] += teal_c * 155.0
        col[:, 2] += teal_c * 150.0
        rgb[m] = np.clip(col, 0, 255)
        gm = teal_c * 0.60
        glow[m, 0] = 24.0 * gm
        glow[m, 1] = 235.0 * gm
        glow[m, 2] = 225.0 * gm
        glow_a[m] = gm * 195.0

    # ------------------------------------------------------------------
    # MAT 1: Sculk — Deep Void Obsidian + Sparse Razor-Thin Soul Veins
    # ------------------------------------------------------------------
    def paint_sculk(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        macro = fbm_3d(x * 0.28, y * 0.28, z * 0.28, octaves=3)
        # Clean sparse winding cracks only — 88% sleek dark obsidian, 12% glowing soul fissures!
        vein1 = ridge_3d(x * 0.42 + macro * 1.1, y * 0.36 + macro * 0.7, z * 0.42 - macro * 1.0)
        veins_main = np.clip((vein1 - 0.915) / 0.075, 0.0, 1.0) ** 1.35
        em = veins_main
        u = up_light[m]
        base_mul = (0.68 + 0.36 * u) * (0.72 + 0.38 * macro) * (0.78 + 0.22 * ao[m])
        # Deep Warden abyssal navy-obsidian (cohesive with Minecraft's actual Warden!)
        col = np.stack([
            7.0 * base_mul + 20.0 * em + 110.0 * (em ** 3),
            16.0 * base_mul + 210.0 * em + 40.0 * (em ** 3),
            24.0 * base_mul + 215.0 * em + 35.0 * (em ** 3),
        ], axis=-1)
        # Subtle sea-teal sheen along raised edges only
        col[:, 1] += 10.0 * rim[m] * macro
        col[:, 2] += 15.0 * rim[m] * macro
        rgb[m] = np.clip(col, 0, 255)
        gm = np.clip((em - 0.16) / 0.84, 0.0, 1.0)
        glow[m, 0] = 35.0 * gm + 165.0 * (gm ** 2.6)
        glow[m, 1] = 245.0 * gm
        glow[m, 2] = 235.0 * gm
        glow_a[m] = gm * 235.0

    # ------------------------------------------------------------------
    # MAT 2: Gold — Blackened Ancient Sovereign Brass / Tarnished Bronze
    # ------------------------------------------------------------------
    def paint_gold(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        brush = fbm_3d(x * 1.2, y * 3.0, z * 1.2, octaves=2)
        patina = fbm_3d(x * 0.65, y * 0.65, z * 0.65, octaves=2)
        u = up_light[m]
        r = rim[m]
        spec = np.clip(0.36 + 0.50 * u + 0.44 * r, 0.0, 1.25)
        # Sleek dark tarnished antique brass/bronze (NO bright orange/yellow cheese!)
        col = np.stack([
            (62.0 + 44.0 * brush) * spec * (0.72 + 0.28 * ao[m]),
            (54.0 + 38.0 * brush) * spec * (0.70 + 0.28 * ao[m]),
            (38.0 + 24.0 * brush) * spec * (0.70 + 0.28 * ao[m]),
        ], axis=-1)
        # Deep forged iron-bronze shadow patina
        ox = np.clip((0.50 - patina) / 0.30, 0.0, 1.0) * 0.58
        col[:, 0] = col[:, 0] * (1.0 - ox) + 26.0 * ox
        col[:, 1] = col[:, 1] * (1.0 - ox) + 28.0 * ox
        col[:, 2] = col[:, 2] * (1.0 - ox) + 32.0 * ox
        # Fine pale champagne-silver bevel catch
        hi = (r ** 2.0) * 0.85
        col[:, 0] += 78.0 * hi
        col[:, 1] += 72.0 * hi
        col[:, 2] += 54.0 * hi
        rgb[m] = np.clip(col, 0, 255)
        # Zero gaudy gold glow (only very faint rim catch)
        gm = np.clip((r - 0.62) * 0.35, 0.0, 0.14)
        glow[m, 0] = 220.0 * gm
        glow[m, 1] = 205.0 * gm
        glow[m, 2] = 175.0 * gm
        glow_a[m] = gm * 80.0

    # ------------------------------------------------------------------
    # MAT 3: Crystal — Faceted Luminous Arcane Soul Crystal
    # ------------------------------------------------------------------
    def paint_crystal(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        facet = ridge_3d(x * 1.9, y * 1.9, z * 1.9)
        shimmer = fbm_3d(x * 2.8, y * 2.8, z * 2.8, octaves=2)
        core = np.clip(0.32 + 0.68 * facet * 0.85 + 0.28 * rim[m] + 0.22 * shimmer, 0.0, 1.0)
        col = np.stack([
            16.0 + 175.0 * (core ** 2.2),
            115.0 + 140.0 * core,
            138.0 + 117.0 * core,
        ], axis=-1)
        rgb[m] = np.clip(col, 0, 255)
        gm = np.clip(0.55 + 0.45 * core, 0.0, 1.0)
        glow[m, 0] = 85.0 * (gm ** 2)
        glow[m, 1] = 250.0 * gm
        glow[m, 2] = 248.0 * gm
        glow_a[m] = np.clip(gm * 245.0, 0, 255)

    # ------------------------------------------------------------------
    # MAT 4: Horn — Sculpted Obsidian Root -> Pale Bone-Ivory Tip
    # ------------------------------------------------------------------
    def paint_horn(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        # Subtle growth rings + height gradient (lower/root darker, outer/tip pale ivory)
        rings = 0.86 + 0.14 * np.sin((x * 1.4 + y * 2.2 + z * 1.4) * 3.2)
        grain = fbm_3d(x * 1.6, y * 1.6, z * 1.6, octaves=2)
        grad = np.clip(0.28 + 0.58 * height_norm[m] + 0.20 * rim[m] + 0.12 * grain, 0.0, 1.0)
        lum = rings * (0.76 + 0.34 * up_light[m])
        col = np.stack([
            (48.0 + 150.0 * grad) * lum,
            (46.0 + 142.0 * grad) * lum,
            (52.0 + 116.0 * grad) * lum,
        ], axis=-1)
        rgb[m] = np.clip(col, 0, 255)

    # ------------------------------------------------------------------
    # MAT 5: Claw — Tempered Obsidian Steel Claws
    # ------------------------------------------------------------------
    def paint_claw(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        grain = fbm_3d(x * 2.2, y * 2.2, z * 2.2, octaves=2)
        u = up_light[m]
        r = rim[m]
        col = np.stack([
            (38.0 + 58.0 * r + 24.0 * grain) * (0.78 + 0.38 * u),
            (44.0 + 62.0 * r + 24.0 * grain) * (0.78 + 0.38 * u),
            (56.0 + 68.0 * r + 26.0 * grain) * (0.78 + 0.38 * u),
        ], axis=-1)
        rgb[m] = np.clip(col, 0, 255)

    # ------------------------------------------------------------------
    # MAT 6: Spike — Basalt Obsidian Spikes w/ Faint Soul Charge Edge
    # ------------------------------------------------------------------
    def paint_spike(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        grain = fbm_3d(x * 1.4, y * 1.4, z * 1.4, octaves=2)
        u = up_light[m]
        r = rim[m]
        charge = np.clip((r - 0.35) * 0.85, 0.0, 0.7) * (0.5 + 0.5 * grain)
        col = np.stack([
            (30.0 + 36.0 * grain) * (0.76 + 0.38 * u) + 18.0 * charge,
            (34.0 + 42.0 * grain) * (0.76 + 0.38 * u) + 135.0 * charge,
            (46.0 + 48.0 * grain) * (0.76 + 0.38 * u) + 140.0 * charge,
        ], axis=-1)
        rgb[m] = np.clip(col, 0, 255)
        gm = charge * 0.65
        glow[m, 0] = 28.0 * gm
        glow[m, 1] = 235.0 * gm
        glow[m, 2] = 225.0 * gm
        glow_a[m] = gm * 175.0

    # ------------------------------------------------------------------
    # MAT 7: Body — Abyssal Midnight Indigo Dragon Scales
    # ------------------------------------------------------------------
    def paint_body(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        macro = fbm_3d(x * 0.45, y * 0.45, z * 0.45, octaves=3)
        # 3D overlapping reptilian diamond scale pattern!
        sx = np.abs(np.sin((x + y * 0.55) * 2.6))
        sz = np.abs(np.sin((z - y * 0.55) * 2.6))
        scales = (sx * sz) ** 0.42
        scale_rim = np.clip((scales - 0.58) / 0.38, 0.0, 1.0)
        u = up_light[m]
        lum = (0.72 + 0.42 * u) * (0.76 + 0.36 * macro) * (0.74 + 0.34 * scales) * (0.76 + 0.24 * ao[m])
        # Deep midnight indigo-slate with cool cyan-steel scale highlights (not flat muddy black!)
        col = np.stack([
            (24.0 + 18.0 * scale_rim) * lum,
            (34.0 + 26.0 * scale_rim) * lum,
            (52.0 + 36.0 * scale_rim) * lum,
        ], axis=-1)
        # Subtle underbelly cool teal undertone
        under = np.clip(-ny[m], 0.0, 1.0) * 0.55
        col[:, 1] += under * 24.0
        col[:, 2] += under * 34.0
        rgb[m] = np.clip(col, 0, 255)

    # ------------------------------------------------------------------
    # MAT 8: Core — Incandescent Soul Heart (White-Cyan-Aquamarine)
    # ------------------------------------------------------------------
    def paint_core(m: np.ndarray) -> None:
        x, y, z = wx[m], wy[m], wz[m]
        swirl = fbm_3d(x * 1.4, y * 1.4, z * 1.4, octaves=3)
        pulse = np.clip(0.55 + 0.45 * swirl + 0.25 * rim[m], 0.0, 1.0)
        col = np.stack([
            95.0 + 160.0 * (pulse ** 1.6),
            235.0 + 20.0 * pulse,
            238.0 + 17.0 * pulse,
        ], axis=-1)
        rgb[m] = np.clip(col, 0, 255)
        glow[m, 0] = 165.0 + 90.0 * pulse
        glow[m, 1] = 255.0
        glow[m, 2] = 252.0
        glow_a[m] = 255.0

    for mid, fn in [
        (0, paint_stone),
        (1, paint_sculk),
        (2, paint_gold),
        (3, paint_crystal),
        (4, paint_horn),
        (5, paint_claw),
        (6, paint_spike),
        (7, paint_body),
        (8, paint_core),
    ]:
        shade_mat(mid, fn)

    # Dilation beyond UV islands (5px) eliminates white edge seams under bilinear filtering!
    covered = mat_id < 9
    rgb_dil = dilate_rgb(rgb, covered, iterations=5)
    alpha_dil = np.zeros((TEX_SIZE, TEX_SIZE), dtype=np.uint8)
    alpha_dil[covered] = 255
    # Expand alpha by 4px to match original atlas contract (dilation_pixels: 4)
    a_img = Image.fromarray(alpha_dil, mode="L").filter(ImageFilter.MaxFilter(9))
    rgba = np.dstack([np.clip(rgb_dil, 0, 255).astype(np.uint8), np.asarray(a_img, dtype=np.uint8)])

    # Fill completely unused transparent background with dark abyssal slate (never glaring white!)
    bg = rgba[:, :, 3] == 0
    rgba[bg, 0] = 14
    rgba[bg, 1] = 22
    rgba[bg, 2] = 28

    # Glow mask PNG (black RGB + clean emissive intensity; RGB premult-friendly for additive eyes!)
    glow_dil = dilate_rgb(glow, glow_a > 10.0, iterations=3)
    glow_a_u8 = np.clip(glow_a, 0, 255).astype(np.uint8)
    # Soft bloom halo on emissive texture so veins look luminous even before shaders
    glow_img = Image.fromarray(np.clip(glow_dil, 0, 255).astype(np.uint8), mode="RGB")
    glow_blur = np.asarray(glow_img.filter(ImageFilter.GaussianBlur(radius=2.0)), dtype=np.float32)
    glow_final = np.clip(np.maximum(glow_dil, glow_blur * 0.65), 0, 255).astype(np.uint8)
    # Zero RGB outside emissive areas so additive blend never brightens dark scales
    glow_mask_on = np.max(glow_final, axis=2) > 4
    glow_out = np.dstack([glow_final, np.where(glow_mask_on, np.clip(np.maximum(glow_a_u8, np.max(glow_final, axis=2)), 0, 255), 0).astype(np.uint8)])

    from io import BytesIO
    b_tex = BytesIO()
    Image.fromarray(rgba, mode="RGBA").save(b_tex, format="PNG", optimize=True)
    tex_bytes = b_tex.getvalue()

    b_glow = BytesIO()
    Image.fromarray(glow_out, mode="RGBA").save(b_glow, format="PNG", optimize=True)
    glow_bytes = b_glow.getvalue()

    TEX_PATH.write_bytes(tex_bytes)
    GLOW_PATH.write_bytes(glow_bytes)
    print(f"[tex] wrote {TEX_PATH.name} ({len(tex_bytes):,} B) + {GLOW_PATH.name} ({len(glow_bytes):,} B) in {time.time() - t0:.1f}s")
    return tex_bytes, glow_bytes


# ---------------------------------------------------------------------------
# 2. Per-Object UV-Aware Spatial Vertex-Clustering Decimation
# ---------------------------------------------------------------------------
def _compute_cell_decimated_object(
    obj_verts: np.ndarray,
    obj_spans: np.ndarray,
    obj_infl: np.ndarray,
    obj_tris: np.ndarray,
    cell_size: float,
    uv_bins: int,
) -> Tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """Cluster vertices inside one object into spatial+UV-bucketed cells."""
    n_v = obj_verts.shape[0]
    if cell_size <= 1e-6 or obj_tris.shape[0] <= 24:
        # Return untouched (still remapped locally 0..n_v-1)
        return obj_verts.copy(), obj_spans.copy(), obj_infl.copy(), obj_tris.copy()

    px = obj_verts[:, 0]
    py = obj_verts[:, 1]
    pz = obj_verts[:, 2]
    u = obj_verts[:, 6]
    v = obj_verts[:, 7]

    inv = 1.0 / cell_size
    cx = np.floor(px * inv).astype(np.int64)
    cy = np.floor(py * inv).astype(np.int64)
    cz = np.floor(pz * inv).astype(np.int64)
    cu = np.clip(np.floor(u * uv_bins).astype(np.int64), 0, uv_bins - 1)
    cv = np.clip(np.floor(v * uv_bins).astype(np.int64), 0, uv_bins - 1)

    cluster_map: Dict[Tuple[int, int, int, int, int], int] = {}
    old_to_new = np.empty(n_v, dtype=np.int32)
    rep_members: List[List[int]] = []

    for i in range(n_v):
        k = (int(cx[i]), int(cy[i]), int(cz[i]), int(cu[i]), int(cv[i]))
        cid = cluster_map.get(k)
        if cid is None:
            cid = len(rep_members)
            cluster_map[k] = cid
            rep_members.append([i])
        else:
            rep_members[cid].append(i)
        old_to_new[i] = cid

    # Filter non-degenerate triangles & deduplicate oriented vertex triples
    t_seen = set()
    kept_tris_list = []
    used_clusters = set()
    for t in range(obj_tris.shape[0]):
        a = int(old_to_new[obj_tris[t, 0]])
        b = int(old_to_new[obj_tris[t, 1]])
        c = int(old_to_new[obj_tris[t, 2]])
        if a == b or b == c or c == a:
            continue
        # Canonical rotation for dedupe
        if a <= b and a <= c:
            key = (a, b, c)
        elif b <= a and b <= c:
            key = (b, c, a)
        else:
            key = (c, a, b)
        if key in t_seen:
            continue
        t_seen.add(key)
        kept_tris_list.append((a, b, c, int(obj_tris[t, 3]), int(obj_tris[t, 4]), int(obj_tris[t, 5]), int(obj_tris[t, 6])))
        used_clusters.add(a)
        used_clusters.add(b)
        used_clusters.add(c)

    if not kept_tris_list:
        return obj_verts.copy(), obj_spans.copy(), obj_infl.copy(), obj_tris.copy()

    # Compact cluster indices so zero orphan vertices remain
    sorted_used = sorted(used_clusters)
    remap = {old_c: new_i for new_i, old_c in enumerate(sorted_used)}
    n_out = len(sorted_used)

    out_verts = np.zeros((n_out, 11), dtype=np.float32)
    out_spans = np.zeros((n_out, 2), dtype=np.int32)
    infl_chunks: List[np.ndarray] = []
    infl_off = 0

    for new_i, old_c in enumerate(sorted_used):
        members = rep_members[old_c]
        arr = obj_verts[members]
        # Average position & normal; keep representative UV (first member) & integer provenance!
        out_verts[new_i, 0:3] = arr[:, 0:3].mean(axis=0)
        nsum = arr[:, 3:6].sum(axis=0)
        nlen = float(np.linalg.norm(nsum))
        if nlen > 1e-6:
            out_verts[new_i, 3:6] = nsum / nlen
        else:
            out_verts[new_i, 3:6] = arr[0, 3:6]
        out_verts[new_i, 6:8] = arr[0, 6:8]
        out_verts[new_i, 8:11] = arr[0, 8:11]

        # Keep representative vertex's exact normalized bone influence run!
        rep_v = members[0]
        sp_off = int(obj_spans[rep_v, 0])
        sp_cnt = int(obj_spans[rep_v, 1])
        chunk = obj_infl[sp_off : sp_off + sp_cnt]
        out_spans[new_i, 0] = infl_off
        out_spans[new_i, 1] = sp_cnt
        infl_chunks.append(chunk)
        infl_off += sp_cnt

    out_infl = np.concatenate(infl_chunks, axis=0) if infl_chunks else np.zeros((0, 2), dtype=np.float32)
    out_tris = np.asarray(
        [(remap[r[0]], remap[r[1]], remap[r[2]], r[3], r[4], r[5], r[6]) for r in kept_tris_list],
        dtype=np.int32,
    )

    # Filter out any sliver/zero-area triangles created by vertex averaging
    p0 = out_verts[out_tris[:, 0], 0:3]
    p1 = out_verts[out_tris[:, 1], 0:3]
    p2 = out_verts[out_tris[:, 2], 0:3]
    cross = np.cross(p1 - p0, p2 - p0)
    area2 = np.linalg.norm(cross, axis=1)
    good = area2 > 1e-7
    if np.any(good) and not np.all(good):
        out_tris = out_tris[good]

    return out_verts, out_spans, out_infl, out_tris


def decimate_object_to_target(
    obj_verts: np.ndarray,
    obj_spans: np.ndarray,
    obj_infl: np.ndarray,
    obj_tris: np.ndarray,
    target_tris: int,
    name: str,
) -> Tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    cur_t = obj_tris.shape[0]
    if target_tris >= cur_t or cur_t <= 24:
        return obj_verts.copy(), obj_spans.copy(), obj_infl.copy(), obj_tris.copy()

    # Estimate bounding span to seed binary search for cell_size
    span = obj_verts[:, 0:3].max(axis=0) - obj_verts[:, 0:3].min(axis=0)
    diag = float(np.linalg.norm(span))
    lo = diag * 0.002
    hi = diag * 0.14
    uv_bins = 24 if "Sculk" not in name else 18

    best = None
    best_diff = 10**9
    for _ in range(9):
        mid = (lo + hi) * 0.5
        cand = _compute_cell_decimated_object(obj_verts, obj_spans, obj_infl, obj_tris, mid, uv_bins)
        tc = cand[3].shape[0]
        diff = abs(tc - target_tris)
        if diff < best_diff and tc >= max(12, int(target_tris * 0.45)):
            best = cand
            best_diff = diff
        if tc > target_tris:
            lo = mid
        else:
            hi = mid

    if best is None:
        return _compute_cell_decimated_object(obj_verts, obj_spans, obj_infl, obj_tris, lo, uv_bins)
    return best


def round_f(v: float, nd: int = 5) -> float:
    r = round(float(v), nd)
    return 0.0 if r == 0.0 else r


def canonical_json_str(obj) -> str:
    return json.dumps(obj, separators=(",", ":"), sort_keys=True, ensure_ascii=True)


def decimate_mesh(mesh: dict, tex_bytes: bytes) -> bytes:
    t0 = time.time()
    pv = np.asarray(mesh["packed_vertices"], dtype=np.float32).reshape(-1, 11)
    ps = np.asarray(mesh["influence_spans"], dtype=np.int32).reshape(-1, 2)
    pi_raw = mesh["packed_influences"]
    pi = np.asarray(pi_raw, dtype=np.float64).reshape(-1, 2)
    pt = np.asarray(mesh["packed_triangles"], dtype=np.int32).reshape(-1, 7)

    new_objects = []
    out_verts_all: List[np.ndarray] = []
    out_spans_all: List[np.ndarray] = []
    out_infl_all: List[np.ndarray] = []
    out_tris_all: List[np.ndarray] = []

    v_cursor = 0
    sp_cursor = 0
    inf_cursor = 0
    t_cursor = 0
    source_fan_tris = 0
    gen_mirror_tris = 0

    for obj in mesh["objects"]:
        name = obj["name"]
        base_name = obj["source_object"]
        mat_i = int(obj["material_index"])
        v0, vc = obj["vertex_range"]
        s0, sc = obj["influence_span_range"]
        i0, ic = obj["influence_range"]
        tr0, trc = obj["triangle_range"]

        ov = pv[v0 : v0 + vc]
        osp = ps[s0 : s0 + sc].copy()
        osp[:, 0] -= i0
        oinf = pi[i0 : i0 + ic]
        ot = pt[tr0 : tr0 + trc].copy()
        ot[:, 0:3] -= v0

        ratio = OBJECT_RATIO_OVERRIDE.get(base_name, MAT_KEEP_RATIO.get(mat_i, 0.35))
        if ratio >= 0.999:
            dv, dsp, dinf, dt = ov.copy(), osp, oinf, ot
        else:
            target = max(16, int(round(trc * ratio)))
            dv, dsp, dinf, dt = decimate_object_to_target(ov, osp, oinf, ot, target, name)

        # Re-normalize weights per vertex cleanly (prevent float drift)
        for vi in range(dv.shape[0]):
            so = int(dsp[vi, 0])
            cnt = int(dsp[vi, 1])
            wsum = float(dinf[so : so + cnt, 1].sum())
            if wsum > 1e-8 and abs(wsum - 1.0) > 1e-6:
                dinf[so : so + cnt, 1] /= wsum

        # Shift ranges into global arrays
        dsp[:, 0] += inf_cursor
        dt[:, 0:3] += v_cursor

        new_obj = dict(obj)
        new_obj["vertex_range"] = [v_cursor, int(dv.shape[0])]
        new_obj["influence_span_range"] = [sp_cursor, int(dv.shape[0])]
        new_obj["influence_range"] = [inf_cursor, int(dinf.shape[0])]
        new_obj["triangle_range"] = [t_cursor, int(dt.shape[0])]
        new_objects.append(new_obj)

        out_verts_all.append(dv)
        out_spans_all.append(dsp)
        out_infl_all.append(dinf)
        out_tris_all.append(dt)

        if obj["generated_mirror"]:
            gen_mirror_tris += int(dt.shape[0])
        else:
            source_fan_tris += int(dt.shape[0])

        v_cursor += int(dv.shape[0])
        sp_cursor += int(dv.shape[0])
        inf_cursor += int(dinf.shape[0])
        t_cursor += int(dt.shape[0])

    all_v = np.concatenate(out_verts_all, axis=0)
    all_sp = np.concatenate(out_spans_all, axis=0)
    all_inf = np.concatenate(out_infl_all, axis=0)
    all_t = np.concatenate(out_tris_all, axis=0)

    # Format JSON arrays cleanly so Python canonical string == Java Gson.toString() bit-for-bit!
    packed_vertices = []
    for row in all_v:
        nx, ny, nz = float(row[3]), float(row[4]), float(row[5])
        nlen = math.sqrt(nx * nx + ny * ny + nz * nz)
        if nlen > 1e-8:
            nx, ny, nz = nx / nlen, ny / nlen, nz / nlen
        else:
            nx, ny, nz = 0.0, 1.0, 0.0
        packed_vertices.extend([
            round_f(row[0], 4), round_f(row[1], 4), round_f(row[2], 4),
            round_f(nx, 7), round_f(ny, 7), round_f(nz, 7),
            round_f(row[6], 5), round_f(row[7], 5),
            int(round(row[8])), int(round(row[9])), int(round(row[10])),
        ])

    influence_spans = [int(x) for x in all_sp.reshape(-1)]

    packed_influences = []
    for vi in range(all_sp.shape[0]):
        so = int(all_sp[vi, 0])
        sc = int(all_sp[vi, 1])
        ws = [round_f(float(all_inf[so + k, 1]), 6) for k in range(sc)]
        diff = 1.0 - sum(ws)
        if sc > 0 and abs(diff) > 1e-7:
            ws[-1] = round_f(max(0.0, ws[-1] + diff), 6)
        for k in range(sc):
            packed_influences.append(int(round(all_inf[so + k, 0])))
            packed_influences.append(ws[k])

    packed_triangles = [int(x) for x in all_t.reshape(-1)]

    mesh["objects"] = new_objects
    mesh["packed_vertices"] = packed_vertices
    mesh["influence_spans"] = influence_spans
    mesh["packed_influences"] = packed_influences
    mesh["packed_triangles"] = packed_triangles

    mesh["counts"]["packed_vertices"] = v_cursor
    mesh["counts"]["influence_spans"] = sp_cursor
    mesh["counts"]["packed_influences"] = inf_cursor
    mesh["counts"]["packed_triangles"] = t_cursor
    mesh["counts"]["source_fan_triangles"] = source_fan_tris
    mesh["counts"]["generated_mirror_triangles"] = gen_mirror_tris

    # Update texture + modified component digests!
    mesh["digests"]["texture_sha256"] = sha256_bytes(tex_bytes)
    mesh["digests"]["objects"] = sha256_bytes(canonical_json_str(new_objects).encode("ascii"))
    mesh["digests"]["vertices"] = sha256_bytes(canonical_json_str(packed_vertices).encode("ascii"))
    mesh["digests"]["influence_spans"] = sha256_bytes(canonical_json_str(influence_spans).encode("ascii"))
    mesh["digests"]["influences"] = sha256_bytes(canonical_json_str(packed_influences).encode("ascii"))
    mesh["digests"]["triangles"] = sha256_bytes(canonical_json_str(packed_triangles).encode("ascii"))

    # Compact JSON (saves massive whitespace + parse time!)
    encoded = json.dumps(mesh, separators=(",", ":"), ensure_ascii=True).encode("utf-8")
    MESH_PATH.write_bytes(encoded)

    # Also compute exact unique vertex count matching WeightedMeshParser.deduplicate()
    # (for manifest contract!)
    raw_v = v_cursor
    # Since spatial clustering already compacted per-object vertices, check exact duplicates per object
    import struct
    unique_total = 0
    for obj in new_objects:
        vs, vc = obj["vertex_range"]
        seen = set()
        for vi in range(vs, vs + vc):
            base = vi * 11
            so = influence_spans[vi * 2]
            sc = influence_spans[vi * 2 + 1]
            # Match Java VertexKey bit-exact float32 identity!
            key_parts = [struct.pack("<f", packed_vertices[base + k]) for k in range(8)]
            for k in range(sc):
                bi = packed_influences[(so + k) * 2]
                bw = packed_influences[(so + k) * 2 + 1]
                key_parts.append(struct.pack("<if", bi, bw))
            seen.add(b"".join(key_parts))
        unique_total += len(seen)

    print(
        f"[mesh] decimated 125,436 -> {t_cursor:,} tris | {raw_v:,} raw ({unique_total:,} unique) verts | "
        f"{len(encoded):,} B ({len(encoded)/1e6:.2f} MB) in {time.time() - t0:.1f}s"
    )
    return encoded, raw_v, unique_total, t_cursor, inf_cursor


# ---------------------------------------------------------------------------
# 3. Animation Compression (keep rollback untouched, write compact active copy)
# ---------------------------------------------------------------------------
def _vec_diff_max(a, b) -> float:
    if isinstance(a, list) and isinstance(b, list) and len(a) == len(b):
        return max(abs(float(x) - float(y)) for x, y in zip(a, b))
    return 999.0


def _prune_channel(ch: dict, tol: float, nd: int) -> dict:
    if not isinstance(ch, dict) or len(ch) <= 2:
        return ch
    # Sort numeric timestamps cleanly
    try:
        items = sorted(ch.items(), key=lambda kv: float(kv[0]))
    except Exception:
        return ch

    rounded = []
    for k, v in items:
        if isinstance(v, list) and all(isinstance(x, (int, float)) for x in v):
            rv = [round_f(x, nd) for x in v]
            rk = str(round_f(float(k), 4)).rstrip("0").rstrip(".") or "0"
            rounded.append((rk, float(k), rv))
        else:
            # Preserve complex dict keyframes (e.g. step/catmullrom) untouched
            return ch

    kept = [rounded[0]]
    for i in range(1, len(rounded) - 1):
        pk, pt, pv = kept[-1]
        ck, ct, cv = rounded[i]
        nk, nt, nv = rounded[i + 1]
        dt = nt - pt
        if dt <= 1e-6:
            continue
        alpha = (ct - pt) / dt
        interp = [pv[j] + (nv[j] - pv[j]) * alpha for j in range(len(cv))]
        if max(abs(cv[j] - interp[j]) for j in range(len(cv))) > tol:
            kept.append((ck, ct, cv))
    kept.append(rounded[-1])

    return {k: v for k, _t, v in kept}


def compress_animations() -> Tuple[int, int]:
    t0 = time.time()
    with open(ROLLBACK_ANIM_PATH, "r", encoding="utf-8") as f:
        data = json.load(f)

    orig_keys = 0
    kept_keys = 0
    for name, clip in data.get("animations", {}).items():
        bones = clip.get("bones", {})
        for bname, channels in bones.items():
            for ch_name, ch_val in list(channels.items()):
                if isinstance(ch_val, dict):
                    orig_keys += len(ch_val)
                    tol = 0.08 if ch_name == "rotation" else (0.015 if ch_name == "position" else 0.004)
                    nd = 2 if ch_name == "rotation" else 3
                    pruned = _prune_channel(ch_val, tol, nd)
                    channels[ch_name] = pruned
                    kept_keys += len(pruned)

    ACTIVE_ANIM_PATH.parent.mkdir(parents=True, exist_ok=True)
    raw = json.dumps(data, separators=(",", ":"), ensure_ascii=True).encode("utf-8")
    ACTIVE_ANIM_PATH.write_bytes(raw)
    print(f"[anim] {orig_keys:,} -> {kept_keys:,} keyframes ({100*kept_keys/max(1,orig_keys):.1f}%) | {len(raw)/1e6:.2f} MB in {time.time() - t0:.1f}s")
    return orig_keys, kept_keys


# ---------------------------------------------------------------------------
# 4. Update phase_g1_conversion_manifest.json
# ---------------------------------------------------------------------------
def update_manifest(raw_v: int, unique_v: int, tris: int, inf_count: int) -> None:
    manifest = load_backup_manifest()
    max_tris_per_batch = manifest["contracts"]["max_triangles_per_batch"]
    batches = (tris + max_tris_per_batch - 1) // max_tris_per_batch

    # Packed payload bytes matching WeightedMeshData.packedPayloadBytes():
    # positions (u*3*4) + normals (u*3*4) + uvs (u*2*4) + indices (t*3*4)
    # + offsets ((u+1)*4) + boneIndices (inf*4) + weights (inf*4)
    # + inverseBind (111*16*4) + boneNames (sum chars * 2)
    # Wait: compute exact value after dedupe inside Java-equivalent logic!
    with open(MESH_PATH, "r", encoding="utf-8") as f:
        m = json.load(f)
    bone_chars = sum(len(b["name"]) for b in m["bones"])
    # Unique influence count (exact dedupe)
    import struct
    pv = m["packed_vertices"]
    isp = m["influence_spans"]
    pi = m["packed_influences"]
    unique_inf = 0
    for obj in m["objects"]:
        vs, vc = obj["vertex_range"]
        seen = set()
        for vi in range(vs, vs + vc):
            base = vi * 11
            so = isp[vi * 2]
            sc = isp[vi * 2 + 1]
            key_parts = [struct.pack("<f", pv[base + k]) for k in range(8)]
            for k in range(sc):
                key_parts.append(struct.pack("<if", pi[(so + k) * 2], pi[(so + k) * 2 + 1]))
            k_bytes = b"".join(key_parts)
            if k_bytes not in seen:
                seen.add(k_bytes)
                unique_inf += sc

    payload = (
        unique_v * 3 * 4  # positions
        + unique_v * 3 * 4  # normals
        + unique_v * 2 * 4  # uvs
        + tris * 3 * 4  # indices
        + (unique_v + 1) * 4  # offsets
        + unique_inf * 4  # boneIndices
        + unique_inf * 4  # weights
        + len(m["bones"]) * 16 * 4  # inverseBindMatrices
        + bone_chars * 2  # bone name chars
    )

    manifest["contracts"]["vertices"] = raw_v
    manifest["contracts"]["unique_vertices"] = unique_v
    manifest["contracts"]["triangles"] = tris
    manifest["contracts"]["submitted_vertices"] = tris * 3
    manifest["contracts"]["batches"] = batches
    manifest["contracts"]["packed_payload_bytes"] = payload
    manifest["contracts"]["packed_payload_scope"] = (
        f"primitive array contents plus two bytes per bone-name character; decimated runtime mesh "
        f"({raw_v} raw packed vertices, {unique_v} unique after exact deduplication, {tris} triangles)"
    )

    # Recompute LF-normalized bytes + sha256 for all repository_files entries
    for entry in manifest["repository_files"]:
        p = REPO_ROOT / entry["path"]
        raw = p.read_bytes()
        if str(p).endswith(".json"):
            raw = raw.replace(b"\r\n", b"\n")
        entry["bytes"] = len(raw)
        entry["sha256"] = sha256_bytes(raw)

    MANIFEST_PATH.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"[manifest] updated: raw={raw_v:,}, unique={unique_v:,}, tris={tris:,}, batches={batches}, payload={payload:,} B")


def main() -> None:
    ensure_backups()
    mesh = load_backup_mesh()
    if "--tex-only" in sys.argv:
        tex_bytes, _glow_bytes = build_textures(mesh)
        with open(MESH_PATH, "r", encoding="utf-8") as f:
            cur_mesh = json.load(f)
        cur_mesh["digests"]["texture_sha256"] = sha256_bytes(tex_bytes)
        enc = json.dumps(cur_mesh, separators=(",", ":"), ensure_ascii=True).encode("utf-8")
        MESH_PATH.write_bytes(enc)
        # Update manifest repository_files hashes cleanly
        manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
        for entry in manifest["repository_files"]:
            p = REPO_ROOT / entry["path"]
            raw = p.read_bytes()
            if str(p).endswith(".json"):
                raw = raw.replace(b"\r\n", b"\n")
            entry["bytes"] = len(raw)
            entry["sha256"] = sha256_bytes(raw)
        MANIFEST_PATH.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        print(f"[done] updated textures + texture_sha256 + manifest!")
        return
    if "--mesh-only" in sys.argv and TEX_PATH.exists():
        tex_bytes = TEX_PATH.read_bytes()
        print(f"[tex] reusing existing {TEX_PATH.name} ({len(tex_bytes):,} B)")
    else:
        tex_bytes, _glow_bytes = build_textures(mesh)
    _enc, raw_v, unique_v, tris, inf_count = decimate_mesh(mesh, tex_bytes)
    if "--mesh-only" not in sys.argv or not ACTIVE_ANIM_PATH.exists():
        compress_animations()
    update_manifest(raw_v, unique_v, tris, inf_count)
    print("[done] Warden Dragon optimize + visual enhancement complete!")


if __name__ == "__main__":
    main()
