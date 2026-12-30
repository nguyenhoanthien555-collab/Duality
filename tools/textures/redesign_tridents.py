#!/usr/bin/env python3
"""Paint 10 bespoke 512x512 material atlases, 10 matching RGBA emissive glowmaps,
and 9 animated 32x192 6-frame item icons + .mcmeta for all Primordial Tridents.

Strictly aligned to the 7 NON-OVERLAPPING UV islands emitted by tools/trident/redesign_trident_models.py:
  SHAFT      : U=[4..250],   V=[4..124]
  POMMEL     : U=[260..508], V=[4..124]
  HEAD       : U=[4..250],   V=[132..252]
  PRONG      : U=[260..508], V=[132..252]
  CORE       : U=[4..250],   V=[260..380]
  SIDE_TIP   : U=[260..508], V=[260..380]
  CENTER_TIP : U=[260..508], V=[388..508]
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO = Path(__file__).resolve().parents[2]
ENTITY_TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "entity"
ITEM_TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "item"

UV_ISLANDS: Dict[str, Tuple[int, int, int, int]] = {
    "SHAFT": (4, 4, 250, 124),
    "POMMEL": (260, 4, 508, 124),
    "HEAD": (4, 132, 250, 252),
    "PRONG": (260, 132, 508, 252),
    "CORE": (4, 260, 250, 380),
    "SIDE_TIP": (260, 260, 508, 380),
    "CENTER_TIP": (260, 388, 508, 508),
}

ASPECTS = ["water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind"]

PALETTES: Dict[str, Dict[str, Tuple[int, int, int]]] = {
    "master": {
        "metal_dark": (34, 40, 52),
        "metal_mid": (130, 144, 162),
        "metal_light": (230, 238, 248),
        "shaft_dark": (54, 38, 26),
        "shaft_light": (146, 108, 70),
        "accent_deep": (38, 96, 152),
        "accent_bright": (110, 202, 246),
        "core_hot": (234, 250, 255),
        "glow": (110, 212, 255),
    },
    "water": {
        "metal_dark": (14, 38, 66),
        "metal_mid": (58, 132, 186),
        "metal_light": (196, 244, 255),
        "shaft_dark": (16, 36, 56),
        "shaft_light": (52, 102, 134),
        "accent_deep": (10, 96, 186),
        "accent_bright": (48, 224, 255),
        "core_hot": (230, 255, 255),
        "glow": (40, 228, 255),
    },
    "fire": {
        "metal_dark": (32, 16, 16),
        "metal_mid": (126, 60, 44),
        "metal_light": (246, 174, 104),
        "shaft_dark": (30, 16, 16),
        "shaft_light": (92, 42, 28),
        "accent_deep": (182, 36, 10),
        "accent_bright": (255, 118, 26),
        "core_hot": (255, 246, 178),
        "glow": (255, 128, 28),
    },
    "earth": {
        "metal_dark": (40, 30, 20),
        "metal_mid": (128, 98, 62),
        "metal_light": (228, 194, 136),
        "shaft_dark": (48, 34, 22),
        "shaft_light": (118, 86, 50),
        "accent_deep": (132, 82, 22),
        "accent_bright": (228, 168, 62),
        "core_hot": (255, 238, 172),
        "glow": (242, 184, 72),
    },
    "lightning": {
        "metal_dark": (20, 24, 38),
        "metal_mid": (90, 104, 136),
        "metal_light": (232, 238, 206),
        "shaft_dark": (22, 26, 40),
        "shaft_light": (78, 86, 112),
        "accent_deep": (162, 142, 14),
        "accent_bright": (255, 234, 58),
        "core_hot": (255, 255, 236),
        "glow": (255, 242, 92),
    },
    "ice": {
        "metal_dark": (26, 48, 78),
        "metal_mid": (134, 188, 224),
        "metal_light": (242, 252, 255),
        "shaft_dark": (28, 46, 76),
        "shaft_light": (92, 138, 182),
        "accent_deep": (44, 146, 214),
        "accent_bright": (168, 236, 255),
        "core_hot": (252, 255, 255),
        "glow": (152, 236, 255),
    },
    "nature": {
        "metal_dark": (18, 40, 22),
        "metal_mid": (74, 142, 76),
        "metal_light": (196, 242, 164),
        "shaft_dark": (48, 36, 20),
        "shaft_light": (92, 124, 52),
        "accent_deep": (22, 132, 36),
        "accent_bright": (92, 232, 78),
        "core_hot": (234, 255, 198),
        "glow": (96, 242, 86),
    },
    "light": {
        "metal_dark": (86, 70, 40),
        "metal_mid": (208, 184, 122),
        "metal_light": (255, 252, 230),
        "shaft_dark": (118, 98, 62),
        "shaft_light": (236, 214, 158),
        "accent_deep": (198, 148, 32),
        "accent_bright": (255, 238, 136),
        "core_hot": (255, 255, 250),
        "glow": (255, 238, 148),
    },
    "darkness": {
        "metal_dark": (14, 10, 24),
        "metal_mid": (68, 44, 108),
        "metal_light": (180, 138, 234),
        "shaft_dark": (16, 12, 28),
        "shaft_light": (58, 34, 92),
        "accent_deep": (72, 20, 164),
        "accent_bright": (164, 78, 255),
        "core_hot": (244, 204, 255),
        "glow": (176, 86, 255),
    },
    "wind": {
        "metal_dark": (22, 48, 48),
        "metal_mid": (116, 178, 174),
        "metal_light": (236, 252, 250),
        "shaft_dark": (30, 62, 60),
        "shaft_light": (94, 146, 142),
        "accent_deep": (28, 148, 132),
        "accent_bright": (146, 246, 228),
        "core_hot": (244, 255, 252),
        "glow": (132, 252, 232),
    },
}


def lerp_rgb(a: Tuple[int, int, int], b: Tuple[int, int, int], t: np.ndarray | float) -> np.ndarray:
    aa = np.array(a, dtype=np.float32)
    bb = np.array(b, dtype=np.float32)
    if np.ndim(t) == 0:
        return aa + (bb - aa) * float(np.clip(t, 0.0, 1.0))
    return aa + (bb - aa) * np.clip(t, 0.0, 1.0)[..., None]


def hash_noise(x: np.ndarray, y: np.ndarray, seed: int) -> np.ndarray:
    v = np.sin(x * 12.9898 + y * 78.233 + seed * 37.719) * 43758.5453
    return v - np.floor(v)


def paint_shaft(rgb: np.ndarray, glow: np.ndarray, p: Dict, aspect: str, seed: int) -> None:
    u0, v0, u1, v1 = UV_ISLANDS["SHAFT"]
    h, w = v1 - v0, u1 - u0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u = xx / max(1, w - 1)
    v = yy / max(1, h - 1)

    # Smooth brushed grain (zero high-frequency pixel speckle)
    cyl = 0.35 + 0.65 * (0.5 + 0.5 * np.cos((u - 0.32) * math.tau))
    grain = np.sin(xx * 0.14 + seed) * np.cos(yy * 0.28 + seed * 0.3) * 0.06
    base = lerp_rgb(p["shaft_dark"], p["shaft_light"], cyl + grain)

    # Diagonal leather grip wrapping along mid-shaft
    grip_mask = (v > 0.20) & (v < 0.78)
    wrap_wave = np.abs(np.sin((v * 22.0 + u * 2.5) * math.pi))
    leather = lerp_rgb(p["shaft_dark"], p["metal_dark"], 0.35 + 0.45 * wrap_wave)
    seam = np.exp(-((wrap_wave) ** 2) / 0.015) * 0.55
    base = np.where(grip_mask[..., None], leather * (1.0 - 0.35 * seam[..., None]), base)

    # Three sculpted metallic collar bands with bright chamfer highlights
    collar_pos = np.array([0.08, 0.48, 0.89])
    glow_a = np.zeros((h, w), dtype=np.float32)
    for cp in collar_pos:
        d = np.abs(v - cp)
        band = d < 0.055
        bevel = np.clip(1.0 - d / 0.055, 0.0, 1.0)
        metal = lerp_rgb(p["metal_mid"], p["metal_light"], cyl * 0.65 + bevel * 0.45)
        base = np.where(band[..., None], metal, base)
        # Glowing inlaid energy channel at collar center
        chan = np.exp(-((d / 0.012) ** 2))
        base = lerp_rgb(base, p["accent_bright"], chan * 0.90)
        glow_a = np.maximum(glow_a, chan * 0.88)

    # Aspect-specific etched surface motif spiraling up the shaft
    if aspect == "water":
        scales = np.abs(np.sin(u * 14.0 * math.pi + np.floor(v * 18.0) * 1.5)) * np.abs(np.sin(v * 18.0 * math.pi))
        vein = np.exp(-((scales - 0.92) / 0.08) ** 2) * (v > 0.14)
    elif aspect == "fire":
        cracks = np.abs(np.sin((u * 9.0 + np.sin(v * 14.0) * 0.8) * math.pi))
        vein = np.exp(-((cracks) / 0.06) ** 2)
    elif aspect == "lightning":
        zig = np.abs(((u * 6.0 + np.sin(v * 20.0) * 0.45) % 1.0) - 0.5)
        vein = np.exp(-((zig) / 0.05) ** 2)
    elif aspect == "nature":
        vine = np.abs(np.sin((u * 4.0 + v * 6.0) * math.pi))
        vein = np.exp(-((vine) / 0.07) ** 2)
    elif aspect == "darkness":
        crack = np.abs(np.sin((u * 7.0 - v * 9.0 + np.cos(u * 12.0) * 0.4) * math.pi))
        vein = np.exp(-((crack) / 0.065) ** 2)
    else:
        rune = np.exp(-(((u - 0.5) / 0.05) ** 2)) * (np.sin(v * 28.0 * math.pi) > 0.15)
        vein = rune.astype(np.float32)

    base = lerp_rgb(base, p["accent_bright"], vein * 0.55)
    glow_a = np.maximum(glow_a, vein * 0.65)

    rgb[v0:v1, u0:u1] = base
    glow[v0:v1, u0:u1, :3] = np.array(p["glow"], dtype=np.float32)
    glow[v0:v1, u0:u1, 3] = np.clip(glow_a * 255.0, 0, 255)


def paint_pommel(rgb: np.ndarray, glow: np.ndarray, p: Dict, seed: int) -> None:
    u0, v0, u1, v1 = UV_ISLANDS["POMMEL"]
    h, w = v1 - v0, u1 - u0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u = xx / max(1, w - 1)
    v = yy / max(1, h - 1)

    facet = 0.5 + 0.5 * np.cos(u * 8.0 * math.pi)
    noise = hash_noise(xx * 0.35, yy * 0.35, seed + 11) * 0.10 - 0.05
    base = lerp_rgb(p["metal_dark"], p["metal_light"], 0.25 + 0.55 * facet * (1.0 - 0.4 * v) + noise)

    # Recessed glowing jewel equatorial band
    d_gem = np.abs(v - 0.42)
    gem = np.exp(-((d_gem / 0.11) ** 2))
    hot = np.exp(-((d_gem / 0.04) ** 2))
    base = lerp_rgb(base, p["accent_bright"], gem * 0.85)
    base = lerp_rgb(base, p["core_hot"], hot * 0.85)

    # Tip sheen
    tip_glow = np.clip((v - 0.78) / 0.22, 0.0, 1.0)
    base = lerp_rgb(base, p["metal_light"], tip_glow * 0.6)

    rgb[v0:v1, u0:u1] = base
    glow[v0:v1, u0:u1, :3] = lerp_rgb(p["glow"], p["core_hot"], hot * 0.7)
    glow[v0:v1, u0:u1, 3] = np.clip((gem * 0.92 + tip_glow * 0.25) * 255.0, 0, 255)


def paint_head_or_prong(rgb: np.ndarray, glow: np.ndarray, island: str, p: Dict, aspect: str, seed: int) -> None:
    u0, v0, u1, v1 = UV_ISLANDS[island]
    h, w = v1 - v0, u1 - u0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u = xx / max(1, w - 1)
    v = yy / max(1, h - 1)

    # Diamond cross-section metallic bevels (smooth forged planes, crisp edges, recessed fuller)
    edge_dist = np.minimum(np.minimum(np.abs(u - 0.0), np.abs(u - 0.5)), np.abs(u - 1.0))
    spine_dist = np.minimum(np.abs(u - 0.25), np.abs(u - 0.75))
    edge_hi = np.exp(-((edge_dist / 0.048) ** 2))
    spine_hi = np.exp(-((spine_dist / 0.062) ** 2))
    facet_shade = 0.42 + 0.36 * np.cos(u * 4.0 * math.pi)
    noise = np.sin(xx * 0.11 + seed * 0.7) * np.cos(yy * 0.13 + seed * 0.4) * 0.045
    hammered = np.sin(xx * 0.09 + yy * 0.05) * np.cos(yy * 0.09 - xx * 0.04) * 0.055

    metal = lerp_rgb(p["metal_dark"], p["metal_mid"], facet_shade + noise + hammered)
    metal = lerp_rgb(metal, p["metal_light"], np.clip(edge_hi * 0.82 + spine_hi * 0.38 + v * 0.14, 0.0, 1.0))

    # Smooth recessed central glowing rune vein running cleanly along the weapon fuller
    fuller = np.exp(-((spine_dist / 0.020) ** 2)) * (0.40 + 0.60 * v)
    edge_energy = edge_hi * np.clip((v - 0.30) / 0.70, 0.0, 1.0) * 0.55
    rune_ticks = np.zeros_like(fuller)

    # Elemental texture flourish
    if aspect == "fire":
        fl = np.abs(np.sin(u * 10.0 * math.pi + np.sin(v * 12.0) * 0.9))
        extra = np.exp(-((fl) / 0.08) ** 2) * 0.6
    elif aspect == "ice":
        fl = np.abs(np.sin((u * 7.0 + v * 9.0) * math.pi))
        extra = np.exp(-((fl) / 0.05) ** 2) * 0.55
    elif aspect == "lightning":
        fl = np.abs(((v * 8.0 + u * 2.0) % 1.0) - 0.5)
        extra = np.exp(-((fl) / 0.04) ** 2) * (spine_dist < 0.12) * 0.75
    elif aspect == "darkness":
        fl = np.abs(np.sin((u * 8.0 - v * 11.0) * math.pi))
        extra = np.exp(-((fl) / 0.07) ** 2) * 0.62
    else:
        extra = np.zeros_like(fuller)

    glow_mask = np.clip(fuller * 0.95 + edge_energy + rune_ticks + extra, 0.0, 1.0)
    base = lerp_rgb(metal, p["accent_deep"], np.clip(glow_mask * 0.65, 0.0, 1.0))
    base = lerp_rgb(base, p["accent_bright"], np.clip(glow_mask * 0.85, 0.0, 1.0))
    base = lerp_rgb(base, p["core_hot"], np.clip((fuller ** 1.8) * 0.90, 0.0, 1.0))

    rgb[v0:v1, u0:u1] = base
    glow[v0:v1, u0:u1, :3] = lerp_rgb(p["glow"], p["core_hot"], np.clip(fuller * 0.65, 0.0, 1.0))
    glow[v0:v1, u0:u1, 3] = np.clip(glow_mask * 235.0, 0, 255)


def paint_core(rgb: np.ndarray, glow: np.ndarray, p: Dict) -> None:
    u0, v0, u1, v1 = UV_ISLANDS["CORE"]
    h, w = v1 - v0, u1 - u0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u = (xx / max(1, w - 1)) * 2.0 - 1.0
    v = (yy / max(1, h - 1)) * 2.0 - 1.0
    r = np.sqrt(u * u * 0.9 + v * v * 0.9)
    eq = np.exp(-((v / 0.22) ** 2))
    ang = np.arctan2(v, u)
    facets = 0.5 + 0.5 * np.cos(ang * 8.0)

    # Deep faceted crystalline jewel with soft glowing heart (no harsh white stripe)
    base = lerp_rgb(p["accent_deep"], p["accent_bright"], np.clip(1.0 - r * 0.52 + facets * 0.26, 0.0, 1.0))
    hot = np.clip(np.exp(-(r * r) / 0.26) * 0.72 + eq * 0.26, 0.0, 1.0)
    base = lerp_rgb(base, p["core_hot"], hot)
    # Dark obsidian ring bezel at extreme top/bottom Poles for crisp depth
    pole = np.clip((np.abs(v) - 0.70) / 0.30, 0.0, 1.0)
    base = lerp_rgb(base, p["metal_dark"], pole * 0.78)

    rgb[v0:v1, u0:u1] = base
    glow[v0:v1, u0:u1, :3] = lerp_rgb(p["glow"], p["core_hot"], hot * 0.72)
    glow[v0:v1, u0:u1, 3] = np.clip((0.68 + hot * 0.28 - pole * 0.52) * 255.0, 0, 255)


def paint_tip(rgb: np.ndarray, glow: np.ndarray, island: str, p: Dict) -> None:
    u0, v0, u1, v1 = UV_ISLANDS[island]
    h, w = v1 - v0, u1 - u0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u = xx / max(1, w - 1)
    v = yy / max(1, h - 1)

    edge_dist = np.minimum(np.minimum(np.abs(u - 0.0), np.abs(u - 0.5)), np.abs(u - 1.0))
    spine_dist = np.minimum(np.abs(u - 0.25), np.abs(u - 0.75))
    edge_hi = np.exp(-((edge_dist / 0.065) ** 2))
    vein = np.exp(-((spine_dist / 0.032) ** 2))
    tip_heat = np.clip(v ** 1.4, 0.0, 1.0)

    base = lerp_rgb(p["metal_mid"], p["accent_bright"], np.clip(tip_heat * 0.85 + edge_hi * 0.6 + vein * 0.7, 0.0, 1.0))
    base = lerp_rgb(base, p["core_hot"], np.clip((tip_heat ** 1.8) * 0.88 + (edge_hi * tip_heat) * 0.65, 0.0, 1.0))

    rgb[v0:v1, u0:u1] = base
    glow_a = np.clip(tip_heat * 0.90 + edge_hi * 0.65 + vein * 0.75, 0.0, 1.0)
    glow[v0:v1, u0:u1, :3] = lerp_rgb(p["glow"], p["core_hot"], tip_heat * 0.75)
    glow[v0:v1, u0:u1, 3] = np.clip(glow_a * 255.0, 0, 255)


def generate_atlas_and_glow(name: str, seed: int) -> None:
    p = PALETTES[name]
    rgb = np.zeros((512, 512, 3), dtype=np.float32)
    glow = np.zeros((512, 512, 4), dtype=np.float32)

    # Fill entire background (gutters) with deep brushed metallic tone — zero void (0,0,0) anywhere!
    yy, xx = np.mgrid[0:512, 0:512].astype(np.float32)
    bg_t = 0.25 + 0.35 * (0.5 + 0.5 * np.sin((xx * 0.015 + yy * 0.012)))
    rgb[:] = lerp_rgb(p["metal_dark"], p["metal_mid"], bg_t)

    paint_shaft(rgb, glow, p, name, seed)
    paint_pommel(rgb, glow, p, seed)
    paint_head_or_prong(rgb, glow, "HEAD", p, name, seed)
    paint_head_or_prong(rgb, glow, "PRONG", p, name, seed + 5)
    paint_core(rgb, glow, p)
    paint_tip(rgb, glow, "SIDE_TIP", p)
    paint_tip(rgb, glow, "CENTER_TIP", p)

    # Guarantee zero pure (0,0,0) texels anywhere
    rgb_u8 = np.clip(np.round(rgb), 2, 255).astype(np.uint8)
    alpha = np.full((512, 512, 1), 255, dtype=np.uint8)
    atlas = Image.fromarray(np.concatenate([rgb_u8, alpha], axis=2), mode="RGBA")
    glow_img = Image.fromarray(np.clip(np.round(glow), 0, 255).astype(np.uint8), mode="RGBA")

    stem = "primordial_trident" if name == "master" else f"primordial_trident_{name}"
    atlas.save(ENTITY_TEX_DIR / f"{stem}.png")
    glow_img.save(ENTITY_TEX_DIR / f"{stem}_glow.png")
    print(f"  saved {stem}.png + {stem}_glow.png")


def generate_item_icon(aspect: str) -> None:
    """Crisp 32x192 animated 6-frame diagonal pixel-art trident icon reflecting the new silhouette."""
    p = PALETTES[aspect]
    sheet = Image.new("RGBA", (32, 192), (0, 0, 0, 0))
    for frame in range(6):
        pulse = 0.5 + 0.5 * math.sin((frame / 6.0) * math.tau)
        tile = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(tile)
        md = p["metal_dark"] + (255,)
        mm = p["metal_mid"] + (255,)
        ml = p["metal_light"] + (255,)
        sd = p["shaft_dark"] + (255,)
        sl = p["shaft_light"] + (255,)
        ab = p["accent_bright"] + (255,)
        ch = tuple(int(p["accent_bright"][c] + (p["core_hot"][c] - p["accent_bright"][c]) * pulse) for c in range(3)) + (255,)

        # Diagonal forged shaft from (4,27) -> (20,11)
        d.line([(4, 27), (20, 11)], fill=md, width=4)
        d.line([(4, 27), (20, 11)], fill=sd, width=2)
        d.line([(5, 26), (19, 12)], fill=sl, width=1)
        # Pommel jewel
        d.ellipse([2, 26, 6, 30], fill=md)
        d.point((4, 28), fill=ch)
        # Sculpted crossguard & side prongs
        d.line([(16, 15), (21, 10)], fill=mm, width=3)
        d.line([(16, 12), (25, 3)], fill=md, width=3)  # upper/left prong
        d.line([(20, 16), (29, 7)], fill=md, width=3)  # lower/right prong
        d.line([(17, 11), (25, 3)], fill=ml, width=1)
        d.line([(21, 15), (29, 7)], fill=ml, width=1)
        # Aspect prong accents
        if aspect in ("fire", "darkness", "nature"):
            d.point((22, 4), fill=ab)
            d.point((28, 10), fill=ab)
        elif aspect in ("earth", "light"):
            d.line([(14, 13), (20, 19)], fill=ab, width=2)
        # Razor central spearhead
        d.line([(19, 13), (29, 3)], fill=md, width=4)
        d.line([(20, 12), (29, 3)], fill=mm, width=2)
        d.line([(22, 10), (29, 3)], fill=ch, width=1)
        # Core jewel
        d.ellipse([17, 11, 21, 15], fill=ab)
        d.point((19, 13), fill=ch)
        # Shimmer glint sweeping toward tip
        gx = int(20 + pulse * 8)
        gy = int(12 - pulse * 8)
        d.point((gx, gy), fill=(255, 255, 255, 230))
        sheet.paste(tile, (0, frame * 32))

    sheet.save(ITEM_TEX_DIR / f"{aspect}_trident.png")
    mcmeta = {
        "animation": {
            "frametime": 3,
            "interpolate": True,
            "frames": [0, 1, 2, 3, 4, 5],
        }
    }
    (ITEM_TEX_DIR / f"{aspect}_trident.png.mcmeta").write_text(
        json.dumps(mcmeta, indent=2) + "\n", encoding="utf-8"
    )
    print(f"  saved icon {aspect}_trident.png + .mcmeta")


def main() -> None:
    print("Generating 10 bespoke material 512x512 atlases + 10 emissive glowmaps...")
    generate_atlas_and_glow("master", 1)
    for idx, aspect in enumerate(ASPECTS, start=2):
        generate_atlas_and_glow(aspect, idx * 17)
    print("Generating 9 animated 32x192 item icons...")
    for aspect in ASPECTS:
        generate_item_icon(aspect)
    print("Done.")


if __name__ == "__main__":
    main()
