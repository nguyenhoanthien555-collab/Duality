#!/usr/bin/env python3
"""Deterministic HD Minecraft Pixel-Art Texture Overhaul for Duality Mod v2.0.0.

Upgrades:
  - All 169 16x16 item textures -> crisp 32x32 HD pixel-art (exact frame count & .mcmeta preserved)
  - Subtle audit/polish on all 72 existing 32x32 item textures (no blur, no destructive overwrite)
  - All 92 worn armor layer PNGs (11 sets) -> crisp 128x64 HD pixel-art (UV-face-isolated, binary alpha)

Zero bicubic/lanczos blur. Uses perceptual EPX/Scale2x with thin-line protection,
hue-tinted dark outer contours, directional top-left specular bevel + bottom-right occlusion,
category-aware tier/element polish, and custom 32x32 metallic elemental tridents matching
tools/trident/generate_aspect_textures.py.

Usage:
  python tools/textures/upgrade_all_hd_textures.py \
      --input <orig_textures_root> \
      --output <target_textures_root> \
      --sheets <scratch_dir>
"""

from __future__ import annotations

import argparse
import colorsys
import json
import math
import os
import shutil
import sys
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[2]
DEFAULT_TEX = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures"

# Import project palettes if available
sys.path.insert(0, str(REPO / "tools" / "armor"))
sys.path.insert(0, str(REPO / "tools" / "trident"))
try:
    from palettes import PALETTES as ARMOR_PALETTES
except Exception:
    ARMOR_PALETTES = {}
try:
    from generate_aspect_textures import ASPECTS as TRIDENT_ASPECTS
except Exception:
    TRIDENT_ASPECTS = {}

# ---------------------------------------------------------------------------
# Color helpers
# ---------------------------------------------------------------------------

def hex_to_rgb(h: int) -> Tuple[int, int, int]:
    return ((h >> 16) & 0xFF, (h >> 8) & 0xFF, h & 0xFF)


def rgb_to_hls_arr(rgb: np.ndarray) -> np.ndarray:
    """rgb float [0..1] (..., 3) -> hls (..., 3) h in [0..1)."""
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    maxc = np.maximum(np.maximum(r, g), b)
    minc = np.minimum(np.minimum(r, g), b)
    l = (minc + maxc) * 0.5
    s = np.zeros_like(l)
    h = np.zeros_like(l)
    diff = maxc - minc
    nz = diff > 1e-6
    lo = nz & (l <= 0.5)
    hi = nz & (l > 0.5)
    s[lo] = diff[lo] / np.maximum(maxc[lo] + minc[lo], 1e-6)
    s[hi] = diff[hi] / np.maximum(2.0 - maxc[hi] - minc[hi], 1e-6)
    rc = np.where(nz, (maxc - r) / np.maximum(diff, 1e-6), 0.0)
    gc = np.where(nz, (maxc - g) / np.maximum(diff, 1e-6), 0.0)
    bc = np.where(nz, (maxc - b) / np.maximum(diff, 1e-6), 0.0)
    mr = nz & (r == maxc)
    mg = nz & (g == maxc) & (~mr)
    mb = nz & (~mr) & (~mg)
    h[mr] = bc[mr] - gc[mr]
    h[mg] = 2.0 + rc[mg] - bc[mg]
    h[mb] = 4.0 + gc[mb] - rc[mb]
    h = np.mod(h / 6.0, 1.0)
    return np.stack([h, l, s], axis=-1)


def hls_to_rgb_tuple(h: float, l: float, s: float) -> Tuple[int, int, int]:
    r, g, b = colorsys.hls_to_rgb(h % 1.0, max(0.0, min(1.0, l)), max(0.0, min(1.0, s)))
    return (int(round(r * 255)), int(round(g * 255)), int(round(b * 255)))


def lum_rgb(c: Tuple[int, int, int] | np.ndarray) -> float:
    return (0.299 * float(c[0]) + 0.587 * float(c[1]) + 0.114 * float(c[2])) / 255.0


def color_dist(a: np.ndarray, b: np.ndarray) -> float:
    """Weighted perceptual RGBA distance (0..~450)."""
    da = float(a[3]) - float(b[3])
    if abs(da) > 85.0:
        return 1000.0 + abs(da)
    if a[3] < 16 and b[3] < 16:
        return 0.0
    dr = float(a[0]) - float(b[0])
    dg = float(a[1]) - float(b[1])
    db = float(a[2]) - float(b[2])
    rmean = 0.5 * (float(a[0]) + float(b[0]))
    wr = 2.0 + rmean / 256.0
    wg = 4.0
    wb = 2.0 + (255.0 - rmean) / 256.0
    return math.sqrt(wr * dr * dr + wg * dg * dg + wb * db * db + 2.5 * da * da)


def color_similar(a: np.ndarray, b: np.ndarray, thresh: float = 72.0) -> bool:
    if (a[3] == 0) != (b[3] == 0):
        return False
    return color_dist(a, b) <= thresh


def mix_rgba(a: np.ndarray, b: np.ndarray, t: float = 0.5) -> np.ndarray:
    if a[3] == 0 and b[3] == 0:
        return np.array([0, 0, 0, 0], dtype=np.uint8)
    # Alpha-weighted blend to prevent dark/white fringing
    wa = (1.0 - t) * (float(a[3]) / 255.0)
    wb = t * (float(b[3]) / 255.0)
    wt = wa + wb
    out_a = (1.0 - t) * float(a[3]) + t * float(b[3])
    if wt < 1e-6:
        return np.array([0, 0, 0, 0], dtype=np.uint8)
    r = (wa * float(a[0]) + wb * float(b[0])) / wt
    g = (wa * float(a[1]) + wb * float(b[1])) / wt
    bl = (wa * float(a[2]) + wb * float(b[2])) / wt
    return np.array([
        int(round(max(0.0, min(255.0, r)))),
        int(round(max(0.0, min(255.0, g)))),
        int(round(max(0.0, min(255.0, bl)))),
        int(round(max(0.0, min(255.0, out_a)))),
    ], dtype=np.uint8)


def shift_hls(rgb: np.ndarray, dl: float = 0.0, ds: float = 0.0, dh: float = 0.0) -> np.ndarray:
    r, g, b = float(rgb[0]) / 255.0, float(rgb[1]) / 255.0, float(rgb[2]) / 255.0
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    h = (h + dh) % 1.0
    l = max(0.0, min(1.0, l + dl))
    s = max(0.0, min(1.0, s + ds))
    nr, ng, nb = colorsys.hls_to_rgb(h, l, s)
    return np.array([int(round(nr * 255)), int(round(ng * 255)), int(round(nb * 255))], dtype=np.uint8)


def dominant_hue_and_sat(frame: np.ndarray, fallback_h: float = 0.62, fallback_s: float = 0.42) -> Tuple[float, float]:
    """Compute alpha-and-saturation-weighted dominant hue for tinted outlines."""
    a = frame[..., 3].astype(np.float32) / 255.0
    rgb = frame[..., :3].astype(np.float32) / 255.0
    hls = rgb_to_hls_arr(rgb)
    h, l, s = hls[..., 0], hls[..., 1], hls[..., 2]
    # Ignore near-white and near-black pixels when finding hue
    w = a * (s ** 1.6) * np.clip(1.0 - np.abs(l - 0.5) * 2.0, 0.05, 1.0)
    total_w = float(w.sum())
    if total_w < 1.2:
        return fallback_h, fallback_s
    ang = h * 2.0 * math.pi
    cx = float((np.cos(ang) * w).sum())
    cy = float((np.sin(ang) * w).sum())
    mean_h = (math.atan2(cy, cx) / (2.0 * math.pi)) % 1.0
    mean_s = float((s * w).sum() / total_w)
    return mean_h, max(0.32, min(0.82, mean_s))


def clean_zero_alpha_rgb(arr: np.ndarray) -> np.ndarray:
    """Zero RGB on fully transparent pixels so GPU mipmaps/filters never leak white."""
    out = arr.copy()
    zero = out[..., 3] == 0
    out[zero, :3] = 0
    return out


# ---------------------------------------------------------------------------
# Edge-aware Perceptual EPX / Scale2x (with corner-rounding & thin-line guard)
# ---------------------------------------------------------------------------

def scale2x_epx_clean(
    src: np.ndarray,
    thresh: float = 68.0,
    clamp_bounds: Optional[Tuple[int, int, int, int]] = None,
    binary_alpha: bool = True,
    alpha_thresh: int = 96,
) -> np.ndarray:
    """Perceptual EPX/Scale2x 2x pixel-art upscaler with zero blur.

    If clamp_bounds=(x0, y0, x1, y1) is set, neighbor lookups never escape that box
    (critical for UV-isolated Minecraft armor faces).
    """
    H, W, _ = src.shape
    dst = np.zeros((H * 2, W * 2, 4), dtype=np.uint8)
    empty = np.array([0, 0, 0, 0], dtype=np.uint8)

    if clamp_bounds is None:
        x0, y0, x1, y1 = 0, 0, W, H
    else:
        x0, y0, x1, y1 = clamp_bounds

    def get(x: int, y: int) -> np.ndarray:
        if x < x0 or x >= x1 or y < y0 or y >= y1:
            return empty
        return src[y, x]

    for y in range(y0, y1):
        for x in range(x0, x1):
            P = src[y, x]
            U = get(x, y - 1)
            D = get(x, y + 1)
            L = get(x - 1, y)
            R = get(x + 1, y)
            UL = get(x - 1, y - 1)
            UR = get(x + 1, y - 1)
            DL = get(x - 1, y + 1)
            DR = get(x + 1, y + 1)

            p0 = P.copy()
            p1 = P.copy()
            p2 = P.copy()
            p3 = P.copy()

            # Check if P is part of a strict 1px horizontal or vertical bridge; preserve straight lines
            if not color_similar(U, D, thresh) and not color_similar(L, R, thresh):
                # Corner smoothing ONLY when diagonal matches the corner side cleanly,
                # avoiding mushy rounding on crisp 1px interior details
                if color_similar(L, U, thresh) and not (color_similar(P, UL, thresh * 0.65) and color_similar(P, L, thresh)):
                    # Round top-left corner toward the stronger matched pair
                    c = mix_rgba(L, U, 0.5)
                    # Don't eat solid opaque pixel with transparent unless it's a real stair step
                    if c[3] > 0 or (P[3] > 0 and color_dist(L, U) < thresh * 0.6):
                        if not (P[3] > 0 and c[3] == 0 and (UR[3] == 0 or DL[3] == 0)):
                            p0 = c
                if color_similar(U, R, thresh) and not (color_similar(P, UR, thresh * 0.65) and color_similar(P, R, thresh)):
                    c = mix_rgba(U, R, 0.5)
                    if c[3] > 0 or (P[3] > 0 and color_dist(U, R) < thresh * 0.6):
                        if not (P[3] > 0 and c[3] == 0 and (UL[3] == 0 or DR[3] == 0)):
                            p1 = c
                if color_similar(D, L, thresh) and not (color_similar(P, DL, thresh * 0.65) and color_similar(P, L, thresh)):
                    c = mix_rgba(D, L, 0.5)
                    if c[3] > 0 or (P[3] > 0 and color_dist(D, L) < thresh * 0.6):
                        if not (P[3] > 0 and c[3] == 0 and (UL[3] == 0 or DR[3] == 0)):
                            p2 = c
                if color_similar(R, D, thresh) and not (color_similar(P, DR, thresh * 0.65) and color_similar(P, R, thresh)):
                    c = mix_rgba(R, D, 0.5)
                    if c[3] > 0 or (P[3] > 0 and color_dist(R, D) < thresh * 0.6):
                        if not (P[3] > 0 and c[3] == 0 and (UR[3] == 0 or DL[3] == 0)):
                            p3 = c

                # Crisp diagonal fill: when transparent pixel sits inside an L-corner of opaque pixels,
                # fill the inner chamfer so curves look buttery smooth (classic HD pixel-art!)
                if P[3] == 0:
                    if L[3] >= alpha_thresh and U[3] >= alpha_thresh and UL[3] >= alpha_thresh:
                        p0 = mix_rgba(L, U, 0.5)
                        p0[3] = 255 if binary_alpha else max(L[3], U[3])
                    if U[3] >= alpha_thresh and R[3] >= alpha_thresh and UR[3] >= alpha_thresh:
                        p1 = mix_rgba(U, R, 0.5)
                        p1[3] = 255 if binary_alpha else max(U[3], R[3])
                    if D[3] >= alpha_thresh and L[3] >= alpha_thresh and DL[3] >= alpha_thresh:
                        p2 = mix_rgba(D, L, 0.5)
                        p2[3] = 255 if binary_alpha else max(D[3], L[3])
                    if R[3] >= alpha_thresh and D[3] >= alpha_thresh and DR[3] >= alpha_thresh:
                        p3 = mix_rgba(R, D, 0.5)
                        p3[3] = 255 if binary_alpha else max(R[3], D[3])

            # Keep isolated corners crisp instead of chopping off 1px tips
            if binary_alpha:
                for p in (p0, p1, p2, p3):
                    if p[3] >= alpha_thresh:
                        p[3] = 255
                    else:
                        p[:] = 0

            dst[y * 2, x * 2] = p0
            dst[y * 2, x * 2 + 1] = p1
            dst[y * 2 + 1, x * 2] = p2
            dst[y * 2 + 1, x * 2 + 1] = p3

    return clean_zero_alpha_rgb(dst)


def upscale_alpha_preserve_glow(src: np.ndarray, solid_thresh: int = 180) -> np.ndarray:
    """Upscale 16x16 -> 32x32 with ZERO blurry bilinear filtering.

    Uses crisp perceptual EPX/Scale2x on BOTH the solid core layer AND the
    translucent glow layer separately so runes, circles, and sigils stay
    100% razor-sharp Minecraft HD pixel-art while preserving clean alpha steps.
    """
    # 1. Crisp EPX on full RGBA with clean alpha preservation (never blurs!)
    full_up = scale2x_epx_clean(src, thresh=64.0, binary_alpha=False, alpha_thresh=16)

    # 2. Quantize semi-alpha softly into crisp pixel-art steps (keeps intentional rings clean,
    #    removes messy noise, preserves hard 255 solid runes & 0 empty pixels)
    a = full_up[..., 3]
    out = full_up.copy()
    semi = (a > 0) & (a < 255)
    if np.any(semi):
        qa = np.round(a[semi].astype(np.float32) / 16.0) * 16.0
        # Drop stray near-invisible specks (< 16)
        qa = np.where(qa < 16.0, 0.0, np.clip(qa, 0.0, 248.0))
        out[..., 3][semi] = qa.astype(np.uint8)
    # Snap near-opaque cores cleanly to 255 so runes never look faded
    out[..., 3] = np.where(out[..., 3] >= solid_thresh, 255, out[..., 3]).astype(np.uint8)
    return clean_zero_alpha_rgb(out)


def strip_faint_dirty_alpha(src: np.ndarray, min_alpha: int = 28) -> np.ndarray:
    """Remove ultra-faint dark-mud stray pixels (e.g. alpha=1..24 shadow garbage)."""
    out = src.copy()
    mask = (out[..., 3] > 0) & (out[..., 3] < min_alpha)
    out[mask] = 0
    return clean_zero_alpha_rgb(out)


# ---------------------------------------------------------------------------
# Contour tinting, directional bevel/rim, readability lift
# ---------------------------------------------------------------------------

def is_outer_edge(alpha: np.ndarray, thresh: int = 180) -> np.ndarray:
    H, W = alpha.shape
    op = alpha >= thresh
    pad = np.pad(op, 1, mode="constant", constant_values=False)
    touch_empty = (~pad[:-2, 1:-1]) | (~pad[2:, 1:-1]) | (~pad[1:-1, :-2]) | (~pad[1:-1, 2:])
    return op & touch_empty


def tint_outer_contour(
    frame: np.ndarray,
    hue: Optional[float] = None,
    sat: Optional[float] = None,
    target_lum: float = 0.095,
    only_dark_pixels: bool = True,
    dark_thresh: float = 0.24,
    add_missing_contour: bool = False,
    contour_rgb: Optional[Tuple[int, int, int]] = None,
) -> np.ndarray:
    """Convert raw black/muddy outer borders into cohesive hue-tinted dark contours."""
    out = frame.copy()
    H, W, _ = out.shape
    if contour_rgb is None:
        dh, ds = dominant_hue_and_sat(frame)
        ch = dh if hue is None else hue
        cs = max(0.45, min(0.78, ds * 1.05)) if sat is None else sat
        contour_rgb = hls_to_rgb_tuple(ch, target_lum, cs)

    cr = np.array(contour_rgb, dtype=np.uint8)
    edge = is_outer_edge(out[..., 3], thresh=190)

    for y in range(H):
        for x in range(W):
            if edge[y, x]:
                l = lum_rgb(out[y, x, :3])
                if not only_dark_pixels or l < dark_thresh:
                    # Preserve relative tiny shading variations inside dark borders
                    blend = 0.85 if l < 0.06 else 0.72 if l < 0.14 else 0.55
                    # Never brighten an already darker intentional line excessively, never flatten bright tips
                    mixed = (
                        out[y, x, :3].astype(np.float32) * (1.0 - blend)
                        + cr.astype(np.float32) * blend
                    )
                    out[y, x, :3] = np.clip(np.round(mixed), 0, 255).astype(np.uint8)

    if add_missing_contour:
        op = out[..., 3] >= 190
        pad = np.pad(op, 1, mode="constant", constant_values=False)
        adj_op = pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]
        ring = (~op) & (out[..., 3] < 40) & adj_op
        # Only add ring where pixel is empty (don't overwrite real translucent glows)
        for y in range(H):
            for x in range(W):
                if ring[y, x]:
                    out[y, x, :3] = cr
                    out[y, x, 3] = 255

    return clean_zero_alpha_rgb(out)


def apply_bevel_and_rim(
    frame: np.ndarray,
    tl_boost: float = 0.085,
    br_drop: float = 0.075,
    sat_boost: float = 0.04,
    skip_contour_lum: float = 0.145,
) -> np.ndarray:
    """Directional top-left specular bevel & bottom-right occlusion shadow inside silhouette."""
    out = frame.copy()
    H, W, _ = out.shape
    op = out[..., 3] >= 190
    if int(op.sum()) < 8:
        return out

    # Interior = opaque pixel that is NOT the darkest outer outline (if thick)
    lums = (0.299 * out[..., 0] + 0.587 * out[..., 1] + 0.114 * out[..., 2]) / 255.0
    is_outline = op & (lums < skip_contour_lum) & is_outer_edge(out[..., 3], 190)
    solid = op & (~is_outline)
    pad = np.pad(solid, 1, mode="constant", constant_values=False)

    u_open = ~pad[:-2, 1:-1]
    l_open = ~pad[1:-1, :-2]
    d_open = ~pad[2:, 1:-1]
    r_open = ~pad[1:-1, 2:]

    for y in range(H):
        for x in range(W):
            if not solid[y, x]:
                continue
            tl = int(u_open[y, x]) + int(l_open[y, x])
            br = int(d_open[y, x]) + int(r_open[y, x])
            if tl > br:
                dl = tl_boost * (1.15 if tl == 2 else 0.85)
                # Slightly cooler-white specular tip on high-lum pixels, vibrant on midtones
                dh = -0.006 if lum_rgb(out[y, x, :3]) > 0.55 else 0.0
                out[y, x, :3] = shift_hls(out[y, x, :3], dl=dl, ds=sat_boost * 0.5, dh=dh)
            elif br > tl:
                dl = -br_drop * (1.1 if br == 2 else 0.85)
                out[y, x, :3] = shift_hls(out[y, x, :3], dl=dl, ds=sat_boost * 0.7, dh=0.012)
    return clean_zero_alpha_rgb(out)


def lift_dark_readability(frame: np.ndarray, min_med_lum: float = 0.23, max_lift: float = 0.12) -> np.ndarray:
    """Subtly lift overly dark sprites so they pop cleanly on #1a1b26 dark UI backgrounds."""
    out = frame.copy()
    op = out[..., 3] >= 180
    if int(op.sum()) < 4:
        return out
    lums = (0.299 * out[..., 0] + 0.587 * out[..., 1] + 0.114 * out[..., 2]) / 255.0
    med = float(np.median(lums[op]))
    if med >= min_med_lum:
        return out
    lift = min(max_lift, (min_med_lum - med) * 0.78)
    H, W, _ = out.shape
    for y in range(H):
        for x in range(W):
            if op[y, x]:
                l = lums[y, x]
                # Lift shadows & midtones proportionally; keep outer contour darker for contrast
                factor = 0.35 if l < 0.08 else 1.0 if l < 0.5 else 0.55
                out[y, x, :3] = shift_hls(out[y, x, :3], dl=lift * factor, ds=0.08 * factor)
    return out


# ---------------------------------------------------------------------------
# Element & Tier Palettes
# ---------------------------------------------------------------------------

ELEMENT_PALETTES = {
    "fire":      {"h": 0.045, "glow": (255, 168, 72),  "core": (255, 240, 185), "outline": (48, 16, 10)},
    "water":     {"h": 0.575, "glow": (78, 186, 255),  "core": (210, 244, 255), "outline": (12, 26, 52)},
    "ice":       {"h": 0.530, "glow": (146, 238, 255), "core": (236, 252, 255), "outline": (16, 38, 54)},
    "lightning": {"h": 0.140, "glow": (255, 232, 86),  "core": (255, 252, 214), "outline": (44, 34, 10)},
    "nature":    {"h": 0.335, "glow": (98, 235, 126),  "core": (216, 255, 218), "outline": (14, 40, 18)},
    "earth":     {"h": 0.085, "glow": (222, 162, 86),  "core": (255, 228, 178), "outline": (42, 26, 14)},
    "wind":      {"h": 0.485, "glow": (132, 238, 224), "core": (228, 255, 250), "outline": (16, 40, 40)},
    "light":     {"h": 0.128, "glow": (255, 242, 162), "core": (255, 255, 236), "outline": (56, 46, 20)},
    "darkness":  {"h": 0.765, "glow": (176, 98, 255),  "core": (234, 204, 255), "outline": (26, 10, 46)},
}

CHARM_TIERS = {
    "basic":      {"rim_tint": None,             "rim_blend": 0.00, "pulse": 0.08, "glints": 0},
    "improved":   {"rim_tint": (196, 206, 224),  "rim_blend": 0.18, "pulse": 0.12, "glints": 1},
    "advanced":   {"rim_tint": (226, 188, 112),  "rim_blend": 0.24, "pulse": 0.16, "glints": 2},
    "superior":   {"rim_tint": (255, 222, 122),  "rim_blend": 0.30, "pulse": 0.20, "glints": 3},
    "masterwork": {"rim_tint": (255, 244, 192),  "rim_blend": 0.34, "pulse": 0.26, "glints": 4},
}


def parse_charm(name: str) -> Tuple[str, str]:
    if name == "pilgrims_charm":
        return "basic", "light"
    for tier in ("masterwork", "superior", "advanced", "improved"):
        pref = tier + "_"
        if name.startswith(pref):
            el = name[len(pref):-len("_charm")]
            return tier, el
    el = name[:-len("_charm")]
    return "basic", el


# ---------------------------------------------------------------------------
# Custom 32x32 HD Pixel-Art Elemental Tridents (matching primordial_trident)
# ---------------------------------------------------------------------------

def render_hd_trident(aspect: str) -> np.ndarray:
    """Hand-crafted crisp 32x32 metallic elemental trident matching ASPECTS hues."""
    spec = TRIDENT_ASPECTS.get(aspect)
    if spec is None:
        # Fallback
        accent = ELEMENT_PALETTES.get(aspect, ELEMENT_PALETTES["water"])["glow"]
        grey = (160, 170, 185)
        light = accent
        wood = (52, 46, 42)
        hl_hue, hl_sat = 0.1, 0.25
    else:
        accent = spec["targets"]["accent"]
        grey = spec["targets"]["grey"]
        light = spec["targets"]["light"]
        wood = spec["targets"]["wood"]
        hl_hue, hl_sat = spec["highlight"][0] / 360.0, spec["highlight"][1]

    # Build crisp material ramps
    ah, al, as_ = colorsys.rgb_to_hls(*(c / 255.0 for c in accent))
    gh, gl, gs = colorsys.rgb_to_hls(*(c / 255.0 for c in grey))
    wh, wl, ws = colorsys.rgb_to_hls(*(c / 255.0 for c in wood))

    # Metal prong ramp: deep hue-tinted outline -> shadow -> mid -> crisp light -> razor specular
    metal_out  = hls_to_rgb_tuple(gh, max(0.06, min(0.11, gl * 0.24)), max(0.35, min(0.75, gs + 0.15)))
    metal_dark = hls_to_rgb_tuple(gh, max(0.16, gl * 0.56), max(0.20, gs + 0.05))
    metal_mid  = hls_to_rgb_tuple(gh, max(0.34, min(0.68, gl * 0.96)), max(0.15, gs))
    metal_hi   = hls_to_rgb_tuple(gh, max(0.56, min(0.84, gl * 1.24)), max(0.12, gs * 0.95))
    metal_spec = hls_to_rgb_tuple(ah, max(0.82, min(0.95, 0.88)), max(0.12, min(0.45, as_ * 0.45)))

    # Glowing elemental inlay/core ramp
    glow_deep = hls_to_rgb_tuple(ah, max(0.24, al * 0.65), min(1.0, as_ + 0.12))
    glow_mid  = hls_to_rgb_tuple(ah, max(0.46, min(0.68, al * 1.12)), min(1.0, as_ + 0.18))
    glow_hi   = hls_to_rgb_tuple(ah, max(0.70, min(0.88, al * 1.48)), min(1.0, as_ * 0.72 + 0.18))
    glow_core = hls_to_rgb_tuple(ah, 0.93, max(0.15, min(0.5, as_ * 0.4)))

    # Shaft ramp: dark contour -> wood base -> highlight grain
    wood_out  = hls_to_rgb_tuple(wh, max(0.05, wl * 0.42), max(0.25, ws + 0.1))
    wood_dark = hls_to_rgb_tuple(wh, max(0.13, wl * 0.85), max(0.18, ws))
    wood_mid  = hls_to_rgb_tuple(wh, max(0.21, wl * 1.22), max(0.16, ws))
    wood_hi   = hls_to_rgb_tuple(hl_hue, max(0.32, min(0.52, wl + 0.20)), max(0.14, hl_sat))

    # Special brighten for darkness/ice/light readability
    if aspect == "darkness":
        metal_dark = hls_to_rgb_tuple(ah, 0.22, 0.50)
        metal_mid  = hls_to_rgb_tuple(ah, 0.40, 0.58)
        metal_hi   = hls_to_rgb_tuple(ah, 0.66, 0.68)
        glow_mid   = hls_to_rgb_tuple(ah, 0.58, 0.92)
        glow_hi    = hls_to_rgb_tuple(ah, 0.78, 0.95)
        wood_mid   = hls_to_rgb_tuple(ah, 0.22, 0.34)
    elif aspect == "light":
        metal_out  = (58, 44, 16)
        metal_dark = (146, 120, 48)
        metal_mid  = (208, 184, 88)
        metal_hi   = (244, 232, 162)
        metal_spec = (255, 253, 230)
    elif aspect == "fire":
        metal_out  = (46, 14, 10)
        glow_mid   = (255, 118, 32)
        glow_hi    = (255, 204, 78)
    elif aspect == "lightning":
        metal_out  = (38, 30, 8)
        glow_mid   = (255, 224, 48)
        glow_hi    = (255, 248, 162)

    img = np.zeros((32, 32, 4), dtype=np.uint8)

    def put(x: int, y: int, c: Tuple[int, int, int]):
        if 0 <= x < 32 and 0 <= y < 32:
            img[y, x] = (c[0], c[1], c[2], 255)

    # Diagonal orientation from bottom-left (shaft butt at x=3..4, y=28..27) to top-right
    # trident head (center spear tip at x=28, y=3)!
    # Matches vanilla Minecraft trident/weapon diagonal silhouette — feels HUGE & heroic at 32x32!
    # Center shaft axis: y = 31 - x  (along t from 0 at butt to 25 at tip)
    # Build pixel-art coordinate grid along (u = axis NE, v = perp SE)
    # Map cleanly to discrete pixels:
    # 1. Long forged shaft (diagonal from (4,27) to (18,13))
    for i in range(0, 15):
        cx = 4 + i
        cy = 27 - i
        # 2px-wide core shaft
        put(cx, cy, wood_mid)
        put(cx - 1, cy - 1, wood_hi if i % 4 != 2 else wood_mid)
        put(cx, cy + 1, wood_dark)
        # Wrapped grip bands near lower handle & mid-collar
        if i in (3, 4, 8, 9, 13, 14):
            put(cx, cy, metal_mid)
            put(cx - 1, cy - 1, metal_hi)
            put(cx, cy + 1, metal_dark)
        # Buttcap spike
        if i == 0:
            put(3, 28, metal_hi)
            put(2, 29, metal_spec)
            put(4, 28, metal_dark)
            put(3, 27, metal_mid)

    # 2. Ornate crossguard / crown fork (centered around (19,12))
    guard_pts = [
        # (x, y, col)
        (14, 7, metal_hi), (15, 8, metal_hi), (16, 9, metal_mid), (17, 10, metal_mid),
        (18, 11, metal_hi), (19, 12, glow_hi), (20, 13, metal_mid), (21, 14, metal_dark),
        (22, 15, metal_dark), (23, 16, metal_dark), (24, 17, metal_dark),
        (15, 7, metal_spec), (16, 8, metal_hi), (17, 9, glow_mid), (18, 10, glow_hi),
        (19, 11, glow_core), (20, 12, glow_hi), (21, 13, glow_mid), (22, 14, metal_mid),
        (23, 15, metal_mid), (24, 16, metal_dark),
        (18, 12, glow_mid), (19, 13, glow_deep), (20, 14, glow_deep),
    ]
    for x, y, c in guard_pts:
        put(x, y, c)

    # Outer prong flares from crossguard — mathematically mirror-symmetric across diagonal y = 31 - x!
    # Reflection of (x, y) across y = 31 - x is (31 - y, 31 - x).
    # Upper-left prong curves NE -> tip at (22, 2); mirror lower-right tip lands at (29, 9)!
    prong_ul_raw = [
        (14, 8, metal_dark), (14, 7, metal_mid), (13, 6, metal_hi), (14, 6, metal_hi),
        (14, 5, metal_spec), (15, 5, metal_hi), (15, 6, glow_mid), (16, 5, metal_hi),
        (17, 4, metal_hi), (18, 4, metal_spec), (19, 3, metal_spec), (20, 3, metal_hi),
        (21, 3, metal_spec), (22, 2, metal_spec),
        (16, 6, metal_mid), (17, 5, glow_hi), (18, 5, metal_mid), (19, 4, metal_hi),
        (20, 4, metal_mid), (21, 4, metal_dark),
        # crisp lower bevel & barbed inner tooth
        (17, 6, metal_dark), (18, 6, metal_dark),
        (19, 5, metal_dark), (20, 5, metal_dark),
    ]
    # Draw UL prong with top-left highlight lighting
    for x, y, c in prong_ul_raw:
        put(x, y, c)
    # Mirror to LR prong with slightly darker directional shading on lower face
    shade_map = {
        metal_spec: metal_hi,
        metal_hi: metal_mid,
        metal_mid: metal_mid,
        metal_dark: metal_dark,
        glow_hi: glow_mid,
        glow_mid: glow_mid,
    }
    for x, y, c in prong_ul_raw:
        mx, my = 31 - y, 31 - x
        # Keep razor specular tip bright!
        mc = metal_spec if (x, y) in ((22, 2), (21, 3)) else shade_map.get(c, c)
        put(mx, my, mc)

    # Center spearhead (thick, gleaming, razor-sharp -> tip at (29, 2))
    for i in range(0, 10):
        bx = 20 + i
        by = 11 - i
        if i <= 3:
            put(bx - 1, by - 1, metal_hi)
            put(bx, by, glow_hi if i >= 1 else glow_core)
            put(bx + 1, by + 1, metal_dark)
            put(bx - 1, by, metal_spec if i == 2 else metal_hi)
            put(bx, by + 1, metal_mid)
        elif i <= 6:
            put(bx - 1, by - 1, metal_spec if i == 5 else metal_hi)
            put(bx, by, glow_mid if i == 4 else metal_hi)
            put(bx + 1, by + 1, metal_dark)
            put(bx, by - 1, metal_spec)
            put(bx + 1, by, metal_mid)
        elif i == 7:
            put(bx - 1, by, metal_spec)
            put(bx, by, metal_spec)
            put(bx, by + 1, metal_mid)
        elif i == 8:
            put(bx, by, metal_spec)
            put(bx, by + 1, metal_hi)
        else:
            put(bx, by, metal_spec)

    # Elemental core crystal diamond in fork
    put(19, 11, glow_core)
    put(18, 11, glow_hi)
    put(20, 11, glow_hi)
    put(19, 10, glow_hi)
    put(19, 12, glow_mid)

    # Add crisp hue-tinted 1px outer contour around all opaque pixels
    op = img[..., 3] == 255
    pad = np.pad(op, 1, mode="constant", constant_values=False)
    ring = (~op) & (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:])
    for y in range(32):
        for x in range(32):
            if ring[y, x]:
                # Use metal outline around upper-right head, wood outline along lower-left shaft
                is_head = (x + (31 - y)) >= 27
                c = metal_out if is_head else wood_out
                put(x, y, c)

    return clean_zero_alpha_rgb(img)


# ---------------------------------------------------------------------------
# Category processors (16x16 frame -> 32x32 frame)
# ---------------------------------------------------------------------------

def process_charm_frame(src: np.ndarray, name: str, f_idx: int, n_frames: int) -> np.ndarray:
    tier, el = parse_charm(name)
    epal = ELEMENT_PALETTES.get(el, ELEMENT_PALETTES["light"])
    tcfg = CHARM_TIERS[tier]

    out = scale2x_epx_clean(src, thresh=56.0, binary_alpha=True, alpha_thresh=110)

    # Lift dark charms (especially darkness_charm!) for crisp visibility on dark & light UI
    if el == "darkness":
        out = lift_dark_readability(out, min_med_lum=0.29, max_lift=0.14)
    elif el in ("earth", "water", "nature"):
        out = lift_dark_readability(out, min_med_lum=0.25, max_lift=0.06)

    # Hue-tinted outer contour derived from element palette
    out = tint_outer_contour(out, contour_rgb=epal["outline"], only_dark_pixels=True, dark_thresh=0.25)

    # Tactile top-left bevel & bottom-right occlusion
    out = apply_bevel_and_rim(out, tl_boost=0.09, br_drop=0.08, sat_boost=0.06, skip_contour_lum=0.16)

    # Metallic rim tint for higher tiers (improved -> masterwork)
    if tcfg["rim_tint"] is not None:
        rt = np.array(tcfg["rim_tint"], dtype=np.float32)
        op = out[..., 3] == 255
        edge = is_outer_edge(out[..., 3], 190)
        pad_e = np.pad(edge, 1, mode="constant", constant_values=False)
        inner_rim = op & (~edge) & (pad_e[:-2, 1:-1] | pad_e[2:, 1:-1] | pad_e[1:-1, :-2] | pad_e[1:-1, 2:])
        b = tcfg["rim_blend"]
        for y in range(32):
            for x in range(32):
                if inner_rim[y, x]:
                    l = lum_rgb(out[y, x, :3])
                    # Only tint bezel/metal edges (avoid overwriting core bright gem center)
                    if 0.22 <= l <= 0.78 and y <= 24:
                        out[y, x, :3] = np.clip(
                            np.round(out[y, x, :3].astype(np.float32) * (1 - b * 0.55) + rt * (b * 0.55)),
                            0, 255
                        ).astype(np.uint8)

    # Inner elemental glow pulse across animation frames (centered on gem belly around x=16, y=20)
    phase = 0.5 + 0.5 * math.sin(2.0 * math.pi * f_idx / max(1, n_frames))
    glow_c = np.array(epal["glow"], dtype=np.float32)
    core_c = np.array(epal["core"], dtype=np.float32)
    op = out[..., 3] == 255
    for y in range(12, 29):
        for x in range(9, 23):
            if not op[y, x]:
                continue
            d = math.hypot((x - 15.5) / 5.2, (y - 19.5) / 5.2)
            if d < 1.0:
                l = lum_rgb(out[y, x, :3])
                if l > 0.17:
                    w = (1.0 - d) * (tcfg["pulse"] * (0.45 + 0.85 * phase))
                    target = core_c if d < 0.42 else glow_c
                    out[y, x, :3] = np.clip(
                        np.round(out[y, x, :3].astype(np.float32) * (1.0 - w) + target * w),
                        0, 255
                    ).astype(np.uint8)

    # Crisp specular pixel glint on gem upper-left facet (+ tier corner sparkles)
    if op[17, 13]:
        out[17, 13, :3] = tuple(int(round(0.35 * out[17, 13, c] + 0.65 * epal["core"][c])) for c in range(3))
    if op[18, 13] and tier in ("advanced", "superior", "masterwork"):
        out[18, 13, :3] = epal["core"]
    if tier in ("superior", "masterwork") and (f_idx % max(1, n_frames) in (0, 2)):
        for gx, gy in ((16, 19), (15, 19))[: 1 if tier == "superior" else 2]:
            if op[gy, gx]:
                out[gy, gx, :3] = epal["core"]
    if tier == "masterwork":
        # Crisp tucked diagonal glint inside upper bezel aura (no stray floating corner dot!)
        twinkle_pts = [(10, 12), (21, 12), (10, 26), (21, 26)]
        tx, ty = twinkle_pts[f_idx % len(twinkle_pts)]
        if out[ty, tx, 3] == 0:
            out[ty, tx] = (epal["core"][0], epal["core"][1], epal["core"][2], 255)

    return clean_zero_alpha_rgb(out)


def process_sigil_or_ritual_frame(src: np.ndarray, name: str, f_idx: int, n_frames: int) -> np.ndarray:
    is_ritual = name.endswith("_ritual")
    # Preserve clean translucent glow halos while keeping solid runes razor sharp!
    out = upscale_alpha_preserve_glow(src, solid_thresh=205)

    dh, ds = dominant_hue_and_sat(src)
    # Crisp hue-tinted outer dark contour (replaces harsh raw #000000 on rituals!)
    out = tint_outer_contour(
        out,
        hue=dh,
        sat=max(0.55, ds),
        target_lum=0.105,
        only_dark_pixels=True,
        dark_thresh=0.22,
    )

    # Sharpen rune glyph contrast & directional inner glint
    phase = 0.5 + 0.5 * math.sin(2.0 * math.pi * f_idx / max(1, n_frames))
    op = out[..., 3] >= 200
    for y in range(32):
        for x in range(32):
            if not op[y, x]:
                continue
            r, g, b = out[y, x, :3]
            l = lum_rgb((r, g, b))
            if l > 0.65:
                # Subtle rotating angular shimmer highlight across frames
                ang = math.atan2(y - 15.5, x - 15.5)
                sweep = 0.5 + 0.5 * math.cos(ang * 2.0 - 2.0 * math.pi * f_idx / max(1, n_frames))
                boost = (0.04 if is_ritual else 0.06) * (0.4 + 0.6 * sweep)
                out[y, x, :3] = shift_hls(out[y, x, :3], dl=boost, ds=0.05)
            elif l > 0.24:
                out[y, x, :3] = shift_hls(out[y, x, :3], dl=0.025 * phase, ds=0.08)

    out = apply_bevel_and_rim(out, tl_boost=0.065, br_drop=0.055, sat_boost=0.05, skip_contour_lum=0.15)
    return clean_zero_alpha_rgb(out)


def process_armor_item_frame(src: np.ndarray, name: str, f_idx: int, n_frames: int) -> np.ndarray:
    set_name = None
    for suf in ("_helmet", "_chestplate", "_leggings", "_boots"):
        if name.endswith(suf):
            set_name = name[:-len(suf)]
            break
    pal = ARMOR_PALETTES.get(set_name, {})
    k_rgb = hex_to_rgb(pal["K"]) if "K" in pal else None

    out = scale2x_epx_clean(src, thresh=60.0, binary_alpha=True, alpha_thresh=120)

    # Slight readability lift for dark metal sets (unholy, heavy_unholy, reinforced_netherite, eclipse)
    if set_name in ("unholy", "heavy_unholy", "reinforced_netherite", "eclipse"):
        out = lift_dark_readability(out, min_med_lum=0.25, max_lift=0.09)

    # Use exact set palette K outline color (cohesive with worn armor!)
    out = tint_outer_contour(
        out,
        contour_rgb=k_rgb,
        only_dark_pixels=True,
        dark_thresh=0.20,
    )
    # Crisp plate bevels & rim light
    out = apply_bevel_and_rim(out, tl_boost=0.08, br_drop=0.07, sat_boost=0.04, skip_contour_lum=0.13)

    # Subtle animated gem/trim pulse matching worn armor animation
    if pal and n_frames > 1 and "G" in pal:
        g_rgb = np.array(hex_to_rgb(pal["G"]), dtype=np.float32)
        phase = 0.5 + 0.5 * math.sin(2.0 * math.pi * f_idx / n_frames)
        op = out[..., 3] == 255
        for y in range(32):
            for x in range(32):
                if op[y, x]:
                    l = lum_rgb(out[y, x, :3])
                    if l > 0.72:
                        w = 0.08 * phase
                        out[y, x, :3] = np.clip(
                            np.round(out[y, x, :3].astype(np.float32) * (1 - w) + g_rgb * w), 0, 255
                        ).astype(np.uint8)

    return clean_zero_alpha_rgb(out)


def process_warden_heart_frame(src: np.ndarray, f_idx: int, n_frames: int) -> np.ndarray:
    out = scale2x_epx_clean(src, thresh=64.0, binary_alpha=True, alpha_thresh=110)
    out = lift_dark_readability(out, min_med_lum=0.28, max_lift=0.09)
    out = tint_outer_contour(out, contour_rgb=(10, 30, 38), only_dark_pixels=True, dark_thresh=0.22)
    out = apply_bevel_and_rim(out, tl_boost=0.095, br_drop=0.075, sat_boost=0.08, skip_contour_lum=0.15)
    # Sculpted pulsing sculk-soul core
    phase = 0.5 + 0.5 * math.sin(2.0 * math.pi * f_idx / max(1, n_frames))
    op = out[..., 3] == 255
    for y in range(8, 24):
        for x in range(8, 24):
            if not op[y, x]:
                continue
            d = math.hypot((x - 15.5) / 6.0, (y - 14.5) / 6.0)
            if d < 1.0 and lum_rgb(out[y, x, :3]) > 0.30:
                w = (1.0 - d) * (0.14 + 0.24 * phase)
                target = np.array([196, 255, 255], dtype=np.float32)
                out[y, x, :3] = np.clip(
                    np.round(out[y, x, :3].astype(np.float32) * (1 - w) + target * w), 0, 255
                ).astype(np.uint8)
    return clean_zero_alpha_rgb(out)


GLOW_OTHER_ITEMS = {
    "greater_essence", "light_piece", "dark_piece", "celestial_core",
    "darkness_core", "the_call_of_god", "transcendent_essence",
    "elemental_core", "artifact_core", "level_stone",
}


def process_other_frame(src: np.ndarray, name: str, f_idx: int, n_frames: int) -> np.ndarray:
    a = src[..., 3]
    has_real_glow = name in GLOW_OTHER_ITEMS or int(((a >= 30) & (a <= 220)).sum()) >= 12

    # Clean ultra-faint dark shadow mud on non-glow icons (morning_censer, kindled_wick, sunbead_rosary, etc.)
    cleaned = src if has_real_glow else strip_faint_dirty_alpha(src, min_alpha=36)

    if has_real_glow:
        # Elemental core & celestial core stay ultra-crisp when alpha thresholded cleanly
        if name in ("elemental_core", "celestial_core", "artifact_core"):
            out = scale2x_epx_clean(cleaned, thresh=58.0, binary_alpha=True, alpha_thresh=100)
        else:
            out = upscale_alpha_preserve_glow(cleaned, solid_thresh=175)
    else:
        out = scale2x_epx_clean(cleaned, thresh=62.0, binary_alpha=True, alpha_thresh=110)

    # Readability boost for very dark icons so they never disappear on dark UI
    if name in ("umbra_mote", "darkness_core"):
        out = lift_dark_readability(out, min_med_lum=0.44, max_lift=0.26)
    elif name in ("morning_censer", "abyssal_memory", "abyssal_crown", "the_isolation", "sextons_file", "grave_token", "shadow_fragment", "dirge_bell"):
        out = lift_dark_readability(out, min_med_lum=0.35, max_lift=0.16)
    else:
        out = lift_dark_readability(out, min_med_lum=0.22, max_lift=0.07)

    # Hue-tinted outer contour; warm subtle contour only for very thin un-outlined silhouettes
    thin_outlined = name in ("morning_censer", "kindled_wick", "sunbead_rosary", "sextons_file", "umbra_mote")
    contour_lum = 0.16 if name == "morning_censer" else 0.13 if thin_outlined else 0.10
    dh, ds = dominant_hue_and_sat(cleaned)
    out = tint_outer_contour(
        out,
        hue=dh,
        sat=max(0.45, ds),
        target_lum=contour_lum,
        only_dark_pixels=True,
        dark_thresh=0.22,
        add_missing_contour=thin_outlined and not has_real_glow,
    )

    out = apply_bevel_and_rim(out, tl_boost=0.08, br_drop=0.065, sat_boost=0.05, skip_contour_lum=0.15)

    # Subtle animated luminous focal pulse for cores, halos, crystals, essences
    if n_frames > 1 and any(k in name for k in ("core", "crystal", "halo", "essence", "piece", "crown", "soul", "ember", "mote")):
        phase = 0.5 + 0.5 * math.sin(2.0 * math.pi * f_idx / n_frames)
        op = out[..., 3] >= 200
        for y in range(32):
            for x in range(32):
                if op[y, x] and lum_rgb(out[y, x, :3]) > 0.62:
                    out[y, x, :3] = shift_hls(out[y, x, :3], dl=0.055 * phase, ds=0.03)

    return clean_zero_alpha_rgb(out)


def polish_existing_32_frame(src: np.ndarray, name: str) -> np.ndarray:
    """Gentle, non-destructive audit polish on existing 32x32 textures.

    - Zeroes RGB on fully transparent pixels (zero mipmap halo leaks).
    - Tints raw pure-black outer outline pixels subtly toward dominant hue.
    - Tiny top-left specular contrast glint on ridge pixels (no blur, no mud!).
    """
    out = clean_zero_alpha_rgb(src)
    dh, ds = dominant_hue_and_sat(out)
    # Only touch strictly near-black outer contour pixels (l < 0.08) so existing crafted art stays intact!
    out = tint_outer_contour(
        out,
        hue=dh,
        sat=max(0.45, min(0.75, ds)),
        target_lum=0.085,
        only_dark_pixels=True,
        dark_thresh=0.09,
    )
    # Extremely subtle top-left bevel glint (+0.035 lum only on opaque internal rim pixels)
    out = apply_bevel_and_rim(out, tl_boost=0.035, br_drop=0.025, sat_boost=0.02, skip_contour_lum=0.14)
    return clean_zero_alpha_rgb(out)


# ---------------------------------------------------------------------------
# UV-Panel-Isolated Worn Armor Upscaler (64x32 -> 128x64, strictly binary alpha)
# ---------------------------------------------------------------------------

# Complete Minecraft humanoid armor UV bounding boxes on 64x32 sheet (x0, y0, x1, y1 exclusive).
# Separating every cube box prevents any cross-face bleed while guaranteeing exact 2x UV alignment.
ARMOR_UV_BOXES = [
    # Helmet (inner cube 0..32, 0..16)
    (0, 8, 8, 16), (8, 8, 16, 16), (16, 8, 24, 16), (24, 8, 32, 16),
    (8, 0, 16, 8), (16, 0, 24, 8),
    # Helmet hat/crown overlay (32..64, 0..16)
    (32, 8, 40, 16), (40, 8, 48, 16), (48, 8, 56, 16), (56, 8, 64, 16),
    (40, 0, 48, 8), (48, 0, 56, 8),
    # Right/Left Leg or Boot (0..16, 16..32)
    (0, 20, 4, 32), (4, 20, 8, 32), (8, 20, 12, 32), (12, 20, 16, 32),
    (4, 16, 8, 20), (8, 16, 12, 20),
    # Body / Chestplate / Waist (16..40, 16..32)
    (16, 20, 20, 32), (20, 20, 28, 32), (28, 20, 32, 32), (32, 20, 40, 32),
    (20, 16, 28, 20), (28, 16, 36, 20),
    # Right Arm / Pauldron (40..56, 16..32)
    (40, 20, 44, 32), (44, 20, 48, 32), (48, 20, 52, 32), (52, 20, 56, 32),
    (44, 16, 48, 20), (48, 16, 52, 20),
]


def upgrade_worn_armor(src: np.ndarray, set_name: str) -> np.ndarray:
    """Upscale 64x32 armor texture to crisp 128x64 with exact UV bounds & binary alpha."""
    H, W, _ = src.shape
    assert (W, H) == (64, 32), f"Unexpected armor size: {W}x{H}"
    dst = np.zeros((64, 128, 4), dtype=np.uint8)
    pal = ARMOR_PALETTES.get(set_name, {})
    k_rgb = hex_to_rgb(pal["K"]) if "K" in pal else None

    for (x0, y0, x1, y1) in ARMOR_UV_BOXES:
        sub = scale2x_epx_clean(
            src,
            thresh=58.0,
            clamp_bounds=(x0, y0, x1, y1),
            binary_alpha=True,
            alpha_thresh=128,
        )
        # Copy ONLY this UV box's 2x footprint
        dst[y0 * 2:y1 * 2, x0 * 2:x1 * 2] = sub[y0 * 2:y1 * 2, x0 * 2:x1 * 2]

        # Subtle micro-bevel within this face only
        face = dst[y0 * 2:y1 * 2, x0 * 2:x1 * 2]
        if int((face[..., 3] == 255).sum()) >= 6:
            face_pol = apply_bevel_and_rim(face, tl_boost=0.05, br_drop=0.045, sat_boost=0.03, skip_contour_lum=0.14)
            if k_rgb is not None:
                face_pol = tint_outer_contour(face_pol, contour_rgb=k_rgb, only_dark_pixels=True, dark_thresh=0.12)
            # Guarantee strictly binary alpha
            face_pol[..., 3] = np.where(face_pol[..., 3] >= 128, 255, 0).astype(np.uint8)
            dst[y0 * 2:y1 * 2, x0 * 2:x1 * 2] = clean_zero_alpha_rgb(face_pol)

    # Safety: preserve any opaque pixels that fell outside standard UV boxes via nearest 2x
    covered = np.zeros((32, 64), dtype=bool)
    for (x0, y0, x1, y1) in ARMOR_UV_BOXES:
        covered[y0:y1, x0:x1] = True
    extra = (~covered) & (src[..., 3] >= 128)
    for y in range(32):
        for x in range(64):
            if extra[y, x]:
                dst[y * 2:y * 2 + 2, x * 2:x * 2 + 2] = src[y, x]

    return clean_zero_alpha_rgb(dst)


# ---------------------------------------------------------------------------
# Classification
# ---------------------------------------------------------------------------

def classify_item(name: str) -> str:
    if name.endswith("_charm"):
        return "charm"
    if name.endswith("_sigil"):
        return "sigil"
    if name.endswith("_ritual"):
        return "ritual"
    if name.endswith("_trident") or name == "warden_heart":
        return "weapon"
    if any(name.endswith(s) for s in ("_helmet", "_chestplate", "_leggings", "_boots")):
        return "armor"
    return "other"


def armor_set_from_filename(fn: str) -> str:
    for marker in ("_layer_1", "_layer_2"):
        if marker in fn:
            return fn.split(marker)[0]
    return fn[:-4]


# ---------------------------------------------------------------------------
# Contact Sheet Renderer (Dark #1a1b26 & Light #d8dce8, Before vs After @ 4x)
# ---------------------------------------------------------------------------

def render_contact_sheet(
    title: str,
    entries: List[Tuple[str, Path, Path]],
    out_path: Path,
    cols: int = 4,
    icon_px: int = 128,
) -> None:
    """Render side-by-side Before | After on BOTH dark (#1a1b26) and light (#d8dce8)."""
    DARK = (26, 27, 38, 255)
    LIGHT = (216, 220, 232, 255)
    HEADER = (18, 19, 28, 255)
    pad = 8
    pair_w = icon_px * 2 + 6
    cell_w = pair_w + 14
    cell_h = icon_px + 28
    rows = (len(entries) + cols - 1) // cols
    half_w = cols * cell_w + pad * 2
    total_w = half_w * 2 + 12
    total_h = 40 + rows * cell_h + pad * 2

    canvas = Image.new("RGBA", (total_w, total_h), HEADER)
    draw = ImageDraw.Draw(canvas)
    draw.text((16, 12), f"{title}  |  LEFT: Dark (#1a1b26) [BEFORE | AFTER @ 4x]   RIGHT: Light (#d8dce8) [BEFORE | AFTER @ 4x]", fill=(235, 240, 250, 255))

    # Draw dark and light panel backgrounds
    draw.rectangle([0, 36, half_w, total_h], fill=DARK)
    draw.rectangle([half_w + 12, 36, total_w, total_h], fill=LIGHT)

    for panel_idx, (ox, txt_col, lbl_col) in enumerate([
        (pad, (220, 226, 242, 255), (148, 160, 190, 255)),
        (half_w + 12 + pad, (28, 32, 46, 255), (72, 82, 108, 255)),
    ]):
        for i, (label, before_p, after_p) in enumerate(entries):
            r = i // cols
            c = i % cols
            x = ox + c * cell_w + 4
            y = 44 + r * cell_h
            b_im = Image.open(before_p).convert("RGBA")
            bw = b_im.size[0]
            b_f0 = b_im.crop((0, 0, bw, bw)).resize((icon_px, icon_px), Image.NEAREST)
            a_im = Image.open(after_p).convert("RGBA")
            aw = a_im.size[0]
            a_f0 = a_im.crop((0, 0, aw, aw)).resize((icon_px, icon_px), Image.NEAREST)
            canvas.alpha_composite(b_f0, (x, y))
            canvas.alpha_composite(a_f0, (x + icon_px + 6, y))
            draw.line([x + icon_px + 3, y + 6, x + icon_px + 3, y + icon_px - 6], fill=lbl_col, width=1)
            draw.text((x + 2, y + icon_px + 4), label[:28], fill=txt_col)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(out_path)
    print(f"  Rendered contact sheet: {out_path} ({total_w}x{total_h})")


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main() -> int:
    ap = argparse.ArgumentParser(description="Upgrade Duality textures to crisp HD pixel-art")
    ap.add_argument("--input", type=Path, required=True, help="Source (original) textures root")
    ap.add_argument("--output", type=Path, default=DEFAULT_TEX, help="Target textures root")
    ap.add_argument("--sheets", type=Path, default=None, help="Directory to render before/after contact sheets")
    args = ap.parse_args()

    in_item = args.input / "item"
    out_item = args.output / "item"
    in_armor = args.input / "models" / "armor"
    out_armor = args.output / "models" / "armor"
    out_item.mkdir(parents=True, exist_ok=True)
    out_armor.mkdir(parents=True, exist_ok=True)

    counts = {"charm": 0, "sigil": 0, "ritual": 0, "weapon": 0, "armor": 0, "other": 0, "polished_32": 0, "worn_armor": 0}

    # --- 1. Item textures ---
    for fn in sorted(os.listdir(in_item)):
        if not fn.endswith(".png"):
            continue
        name = fn[:-4]
        src_p = in_item / fn
        dst_p = out_item / fn
        im = Image.open(src_p).convert("RGBA")
        w, h = im.size
        arr = np.array(im, dtype=np.uint8)

        if w == 16:
            assert h % 16 == 0, f"Bad height for {fn}: {h}"
            n_frames = h // 16
            cat = classify_item(name)
            counts[cat] += 1
            out_frames = []
            for fi in range(n_frames):
                fr = arr[fi * 16:(fi + 1) * 16, :, :]
                if cat == "charm":
                    of = process_charm_frame(fr, name, fi, n_frames)
                elif cat in ("sigil", "ritual"):
                    of = process_sigil_or_ritual_frame(fr, name, fi, n_frames)
                elif cat == "weapon":
                    if name.endswith("_trident"):
                        aspect = name[:-len("_trident")]
                        of = render_hd_trident(aspect)
                    else:
                        of = process_warden_heart_frame(fr, fi, n_frames)
                elif cat == "armor":
                    of = process_armor_item_frame(fr, name, fi, n_frames)
                else:
                    of = process_other_frame(fr, name, fi, n_frames)
                out_frames.append(of)
            strip = np.concatenate(out_frames, axis=0)
            Image.fromarray(strip, mode="RGBA").save(dst_p)
        elif w == 32:
            assert h % 32 == 0, f"Bad height for {fn}: {h}"
            n_frames = h // 32
            counts["polished_32"] += 1
            out_frames = [polish_existing_32_frame(arr[fi * 32:(fi + 1) * 32, :, :], name) for fi in range(n_frames)]
            strip = np.concatenate(out_frames, axis=0)
            Image.fromarray(strip, mode="RGBA").save(dst_p)
        else:
            raise ValueError(f"Unexpected item texture width for {fn}: {w}x{h}")

        # Preserve .mcmeta verbatim if present
        mc_src = in_item / (fn + ".mcmeta")
        mc_dst = out_item / (fn + ".mcmeta")
        if mc_src.exists() and mc_src.resolve() != mc_dst.resolve():
            shutil.copy2(mc_src, mc_dst)

    # --- 2. Worn armor layers ---
    for fn in sorted(os.listdir(in_armor)):
        if not fn.endswith(".png"):
            continue
        src_p = in_armor / fn
        dst_p = out_armor / fn
        im = Image.open(src_p).convert("RGBA")
        arr = np.array(im, dtype=np.uint8)
        set_name = armor_set_from_filename(fn)
        up = upgrade_worn_armor(arr, set_name)
        Image.fromarray(up, mode="RGBA").save(dst_p)
        counts["worn_armor"] += 1

    print("Upgrade complete! Counts:", json.dumps(counts, indent=2))

    # --- 3. Contact sheets ---
    if args.sheets is not None:
        args.sheets.mkdir(parents=True, exist_ok=True)
        def mk(names: List[str]) -> List[Tuple[str, Path, Path]]:
            return [(n, in_item / f"{n}.png", out_item / f"{n}.png") for n in names]

        charms_pick = [
            "fire_charm", "improved_fire_charm", "advanced_fire_charm", "superior_fire_charm", "masterwork_fire_charm",
            "water_charm", "masterwork_water_charm", "ice_charm", "masterwork_ice_charm", "lightning_charm",
            "masterwork_lightning_charm", "nature_charm", "earth_charm", "wind_charm", "light_charm",
            "darkness_charm", "masterwork_darkness_charm", "pilgrims_charm", "superior_light_charm", "advanced_wind_charm",
        ]
        render_contact_sheet("HD Charms (16->32)", mk(charms_pick), args.sheets / "hd_textures_charms.png", cols=4, icon_px=128)

        aw_pick = [
            "fire_trident", "water_trident", "earth_trident", "lightning_trident",
            "ice_trident", "nature_trident", "light_trident", "darkness_trident",
            "wind_trident", "warden_heart", "celestial_helmet", "celestial_chestplate",
            "eclipse_helmet", "eclipse_chestplate", "gilded_helmet", "gilded_chestplate",
            "heavy_unholy_helmet", "heavy_equilibrium_chestplate", "reinforced_diamond_helmet", "reinforced_netherite_chestplate",
        ]
        render_contact_sheet("HD Weapons & Armor Icons (16->32)", mk(aw_pick), args.sheets / "hd_textures_armor_weapons.png", cols=4, icon_px=128)

        rs_pick = [
            "abyssal_sigil", "frost_sigil", "infernal_sigil", "solar_sigil",
            "storm_sigil", "dawnblade_sigil", "abyssal_ritual", "infernal_ritual",
            "abyssal_crown", "saint_halo", "celestial_core", "darkness_core",
            "elemental_core", "void_crystal", "morning_censer", "dirge_bell",
            "duality_codex", "twin_coin", "umbra_mote", "eclipse_blade",
        ]
        render_contact_sheet("HD Sigils, Rituals, Relics & 32px Polish", mk(rs_pick), args.sheets / "hd_textures_relics_sigils.png", cols=4, icon_px=128)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
