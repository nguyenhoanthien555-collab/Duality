#!/usr/bin/env python3
"""Redesign all 10 Primordial Trident 512x512 entity textures and 9 animated 32x192 item icons.

Honors every UV island across primordial_trident.geo.json and all 9 primordial_trident_<aspect>.geo.json
files so zero sampled UV texels touch unpainted void (0, 0, 0), while keeping the atlas fully opaque.
"""

from __future__ import annotations

import glob
import json
import math
from pathlib import Path
from typing import Dict, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO = Path(__file__).resolve().parents[2]
GEO_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality_trident" / "geo" / "entity"
ENTITY_TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "entity"
ITEM_TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "item"

# Palettes: metal_dark, metal_mid, metal_light, shaft_dark, shaft_light, accent_deep, accent_bright, core_hot, rune_tint
PALETTES: Dict[str, Dict[str, Tuple[int, int, int]]] = {
    "master": {
        "metal_dark": (28, 33, 44),
        "metal_mid": (122, 134, 152),
        "metal_light": (222, 232, 244),
        "shaft_dark": (62, 46, 30),
        "shaft_light": (152, 114, 72),
        "accent_deep": (44, 98, 146),
        "accent_bright": (118, 194, 238),
        "core_hot": (228, 248, 255),
        "rune": (162, 218, 248),
    },
    "water": {
        "metal_dark": (18, 38, 62),
        "metal_mid": (78, 138, 184),
        "metal_light": (198, 242, 255),
        "shaft_dark": (22, 40, 58),
        "shaft_light": (72, 108, 132),
        "accent_deep": (14, 94, 178),
        "accent_bright": (63, 216, 255),
        "core_hot": (226, 252, 255),
        "rune": (112, 236, 255),
    },
    "fire": {
        "metal_dark": (34, 20, 20),
        "metal_mid": (132, 72, 54),
        "metal_light": (244, 178, 116),
        "shaft_dark": (38, 24, 22),
        "shaft_light": (104, 52, 34),
        "accent_deep": (168, 42, 16),
        "accent_bright": (255, 118, 38),
        "core_hot": (255, 242, 168),
        "rune": (255, 174, 62),
    },
    "earth": {
        "metal_dark": (42, 32, 22),
        "metal_mid": (136, 108, 72),
        "metal_light": (228, 198, 146),
        "shaft_dark": (54, 40, 26),
        "shaft_light": (128, 96, 62),
        "accent_deep": (124, 78, 28),
        "accent_bright": (214, 152, 66),
        "core_hot": (255, 234, 174),
        "rune": (236, 186, 98),
    },
    "lightning": {
        "metal_dark": (24, 28, 42),
        "metal_mid": (102, 114, 142),
        "metal_light": (232, 236, 198),
        "shaft_dark": (28, 32, 46),
        "shaft_light": (84, 92, 112),
        "accent_deep": (152, 134, 18),
        "accent_bright": (246, 226, 66),
        "core_hot": (255, 255, 230),
        "rune": (146, 238, 255),
    },
    "ice": {
        "metal_dark": (28, 42, 66),
        "metal_mid": (134, 178, 208),
        "metal_light": (236, 249, 255),
        "shaft_dark": (30, 40, 68),
        "shaft_light": (92, 128, 168),
        "accent_deep": (52, 136, 196),
        "accent_bright": (168, 230, 255),
        "core_hot": (250, 255, 255),
        "rune": (204, 244, 255),
    },
    "nature": {
        "metal_dark": (22, 42, 26),
        "metal_mid": (82, 146, 86),
        "metal_light": (196, 238, 168),
        "shaft_dark": (48, 38, 24),
        "shaft_light": (96, 118, 62),
        "accent_deep": (26, 128, 42),
        "accent_bright": (94, 218, 84),
        "core_hot": (232, 255, 196),
        "rune": (148, 242, 112),
    },
    "light": {
        "metal_dark": (84, 72, 48),
        "metal_mid": (196, 178, 128),
        "metal_light": (255, 250, 228),
        "shaft_dark": (118, 102, 72),
        "shaft_light": (224, 208, 162),
        "accent_deep": (188, 146, 40),
        "accent_bright": (255, 234, 140),
        "core_hot": (255, 255, 248),
        "rune": (255, 242, 182),
    },
    "darkness": {
        "metal_dark": (18, 12, 28),
        "metal_mid": (78, 56, 114),
        "metal_light": (182, 146, 228),
        "shaft_dark": (22, 16, 34),
        "shaft_light": (64, 42, 92),
        "accent_deep": (72, 24, 152),
        "accent_bright": (148, 82, 238),
        "core_hot": (238, 198, 255),
        "rune": (196, 116, 255),
    },
    "wind": {
        "metal_dark": (28, 46, 48),
        "metal_mid": (122, 174, 172),
        "metal_light": (232, 250, 248),
        "shaft_dark": (36, 58, 58),
        "shaft_light": (98, 138, 136),
        "accent_deep": (38, 138, 126),
        "accent_bright": (152, 234, 222),
        "core_hot": (244, 255, 252),
        "rune": (194, 248, 240),
    },
}

ASPECTS = ["water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind"]


def lerp_rgb(a: Tuple[int, int, int], b: Tuple[int, int, int], t: np.ndarray | float) -> np.ndarray:
    a_arr = np.array(a, dtype=np.float32)
    b_arr = np.array(b, dtype=np.float32)
    if np.ndim(t) == 0:
        return a_arr + (b_arr - a_arr) * float(np.clip(t, 0.0, 1.0))
    t_c = np.clip(t, 0.0, 1.0)[..., None]
    return a_arr + (b_arr - a_arr) * t_c


def collect_uv_mask() -> np.ndarray:
    """Compute union UV mask of all 10 production geo files so every sampled texel is painted."""
    mask = np.zeros((512, 512), dtype=bool)
    mask[0:256, 0:512] = True  # preserve painted upper half envelope used by master atlas
    # Also explicitly mark every UV triangle vertex with generous padding
    img_mask = Image.new("L", (512, 512), 0)
    draw = ImageDraw.Draw(img_mask)
    for geo_path in sorted(glob.glob(str(GEO_DIR / "primordial_trident*.geo.json"))):
        if geo_path.endswith("_head.geo.json") or geo_path.endswith("_shaft.geo.json"):
            continue
        data = json.loads(Path(geo_path).read_text(encoding="utf-8"))
        for bone in data["minecraft:geometry"][0]["bones"]:
            pm = bone.get("poly_mesh")
            if not pm:
                continue
            uvs = pm["uvs"]
            for poly in pm["polys"]:
                pts = []
                for v in poly:
                    ui = v[2]
                    pts.append((uvs[ui * 2], uvs[ui * 2 + 1]))
                draw.polygon(pts, fill=255)
    dilated = np.array(img_mask.filter(ImageFilter.MaxFilter(9))) > 0
    return mask | dilated


def hash_noise(h: int, w: int, seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    return rng.random((h, w), dtype=np.float32)


def smooth_noise(h: int, w: int, seed: int, blur_r: float = 2.0) -> np.ndarray:
    n = (hash_noise(h, w, seed) * 255.0).astype(np.uint8)
    im = Image.fromarray(n, mode="L").filter(ImageFilter.GaussianBlur(blur_r))
    return np.array(im, dtype=np.float32) / 255.0


def build_entity_texture(name: str, pal: Dict[str, Tuple[int, int, int]], uv_mask: np.ndarray, seed: int) -> Image.Image:
    h, w = 512, 512
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    un = xx / 511.0
    vn = yy / 255.0

    grain = smooth_noise(h, w, seed + 1, 1.8)
    micro = smooth_noise(h, w, seed + 2, 0.7)
    brush_h = smooth_noise(h, w, seed + 3, 0.9)
    brush_h = np.array(Image.fromarray((brush_h * 255).astype(np.uint8)).resize((w // 8, h)).resize((w, h), Image.BILINEAR), dtype=np.float32) / 255.0

    canvas = np.zeros((h, w, 3), dtype=np.float32)

    # 1. Base brushed metallic backdrop covering the entire upper atlas (0..255)
    base_t = 0.25 + 0.45 * np.sin(un * math.pi * 2.0 + grain * 0.8) * 0.5 + 0.35 * brush_h + 0.15 * (micro - 0.5)
    canvas = lerp_rgb(pal["metal_dark"], pal["metal_mid"], np.clip(base_t, 0.0, 1.0))

    # 2. SHAFT region (v 0..64): carved wood/composite grip with spiral leather wraps + brass/element rings
    s_mask = (yy >= 0) & (yy < 66)
    shaft_t = 0.35 + 0.5 * np.sin((yy / 64.0) * math.pi) + 0.22 * (brush_h - 0.5) + 0.10 * (micro - 0.5)
    shaft_col = lerp_rgb(pal["shaft_dark"], pal["shaft_light"], shaft_t)
    # Spiral wrap seams & metallic collar inlays
    wrap = np.abs(np.sin((xx * 0.095 + yy * 0.16) * math.pi * 0.5))
    seam = np.exp(-((wrap) / 0.10) ** 2)
    shaft_col = lerp_rgb(shaft_col, pal["metal_dark"], seam * 0.55)
    # Glowing inlaid rune channel down center of shaft band
    rune_band = np.exp(-((yy - 30.0) / 3.2) ** 2)
    rune_dash = (np.sin(xx * 0.24) > 0.18).astype(np.float32) * (0.5 + 0.5 * np.cos(xx * 0.05))
    shaft_col = lerp_rgb(shaft_col, pal["rune"], rune_band * rune_dash * 0.72)
    # Bevel trim bands at v=6 and v=54
    trim = np.exp(-((yy - 7.0) / 2.2) ** 2) + np.exp(-((yy - 53.0) / 2.2) ** 2)
    trim_col = lerp_rgb(pal["metal_mid"], pal["metal_light"], 0.65 + 0.3 * np.sin(xx * 0.08))
    shaft_col = lerp_rgb(shaft_col, trim_col, np.clip(trim, 0.0, 1.0) * 0.90)
    canvas[s_mask] = shaft_col[s_mask]

    # 3. HEAD forged blade inlay overlay (u 128..452, v 0..64)
    h_mask = (xx >= 126) & (xx <= 454) & (yy >= 2) & (yy <= 62)
    # Crisp katana-style metallic gradient with fuller vein
    edge_v = np.abs((yy - 30.0) / 28.0)
    head_t = 0.28 + 0.65 * (edge_v ** 0.75) + 0.14 * (brush_h - 0.5)
    head_col = lerp_rgb(pal["metal_mid"], pal["metal_light"], head_t)
    # Elemental glowing fuller seam
    fuller = np.exp(-((yy - 30.0) / 4.8) ** 2)
    head_col = lerp_rgb(head_col, pal["accent_bright"], fuller * (0.72 + 0.22 * np.sin(xx * 0.11)))
    fuller_core = np.exp(-((yy - 30.0) / 1.7) ** 2)
    head_col = lerp_rgb(head_col, pal["core_hot"], fuller_core * 0.85)
    # Damascus micro-waves
    damascus = 0.5 + 0.5 * np.sin(xx * 0.14 + grain * 7.5 + yy * 0.08)
    head_col = lerp_rgb(head_col, pal["metal_dark"], (1.0 - damascus) * 0.18 * (1.0 - fuller))
    # Subtle bevel border rivets
    collar = (np.abs(xx - 134) < 5) | (np.abs(xx - 442) < 5)
    head_col[collar] = lerp_rgb(pal["metal_dark"], pal["accent_bright"], 0.6)
    canvas[h_mask] = head_col[h_mask]

    # 4. POMMEL ornate counterweight & filigree band (v 66..167)
    p_mask = (yy >= 66) & (yy < 168)
    p_center = (yy - 127.0) / 42.0
    pom_t = 0.22 + 0.58 * (1.0 - np.abs(p_center)) + 0.18 * (brush_h - 0.5)
    pom_col = lerp_rgb(pal["metal_dark"], pal["metal_mid"], pom_t)
    # Ornamental chevron filigree pattern
    chev = np.abs(((xx * 0.075 + np.abs(yy - 127.0) * 0.085) % 2.0) - 1.0)
    filigree = np.exp(-((chev - 0.5) / 0.09) ** 2)
    pom_col = lerp_rgb(pom_col, pal["metal_light"], filigree * 0.36)
    # Elemental jewel stripe across pommel equator
    stripe = np.exp(-((yy - 127.0) / 6.5) ** 2)
    pom_col = lerp_rgb(pom_col, pal["accent_deep"], stripe * 0.85)
    stripe_hot = np.exp(-((yy - 127.0) / 2.6) ** 2)
    gem_mod = 0.55 + 0.45 * np.cos(xx * 0.105)
    pom_col = lerp_rgb(pom_col, pal["accent_bright"], stripe_hot * gem_mod)
    pom_col = lerp_rgb(pom_col, pal["core_hot"], np.exp(-((yy - 127.0) / 1.2) ** 2) * (gem_mod ** 2) * 0.8)
    # Highlight ridges at borders
    ridge = np.exp(-((yy - 92.0) / 2.0) ** 2) + np.exp(-((yy - 162.0) / 2.0) ** 2)
    pom_col = lerp_rgb(pom_col, pal["metal_light"], np.clip(ridge, 0.0, 1.0) * 0.85)
    canvas[p_mask] = pom_col[p_mask]

    # 5. PRONG_L_TIP / PRONG_R_TIP razor specular steel (u 0..64, v 164..198)
    tip_mask = (xx < 64) & (yy >= 164) & (yy < 198)
    tip_dx = np.abs((xx - 20.0) / 16.0)
    tip_dy = 1.0 - np.clip((yy - 168.0) / 24.0, 0.0, 1.0)
    tip_col = lerp_rgb(pal["metal_mid"], pal["metal_light"], 0.45 + 0.55 * tip_dy)
    tip_edge = np.exp(-((tip_dx - 0.65) / 0.18) ** 2)
    tip_col = lerp_rgb(tip_col, pal["core_hot"], tip_edge * 0.72)
    tip_vein = np.exp(-((xx - 20.0) / 2.8) ** 2)
    tip_col = lerp_rgb(tip_col, pal["accent_bright"], tip_vein * 0.85)
    canvas[tip_mask] = tip_col[tip_mask]

    # 6. CORE / PRONG_L / PRONG_R / PRONG_C_TIP radiant inlaid matrix (u 56..136, v 192..256)
    c_mask = (xx >= 56) & (xx <= 136) & (yy >= 192) & (yy < 256)
    cx, cy = 94.0, 226.0
    dist = np.sqrt(((xx - cx) / 34.0) ** 2 + ((yy - cy) / 30.0) ** 2)
    core_base = lerp_rgb(pal["accent_deep"], pal["accent_bright"], np.clip(1.0 - dist * 0.85 + 0.2 * (grain - 0.5), 0.0, 1.0))
    # Faceted crystalline shimmer veins inside the core
    facet = np.abs(np.sin((xx - cx) * 0.18 + (yy - cy) * 0.14)) * np.abs(np.cos((xx - cx) * 0.11 - (yy - cy) * 0.19))
    core_base = lerp_rgb(core_base, pal["core_hot"], np.clip((1.0 - dist * 0.9) * (0.45 + 0.55 * facet), 0.0, 1.0))
    # Framed outer metal collar on core border
    collar_ring = np.exp(-((dist - 0.92) / 0.14) ** 2)
    core_base = lerp_rgb(core_base, pal["metal_light"], collar_ring * 0.78)
    # Intense gem center
    gem_hot = np.exp(-((dist) / 0.28) ** 2)
    core_base = lerp_rgb(core_base, pal["core_hot"], gem_hot * 0.95)
    canvas[c_mask] = core_base[c_mask]

    # 7. Guarantee painted crisp edge highlights across all non-region sub-areas of v 168..255
    sub_mask = (yy >= 168) & (yy < 256) & (~tip_mask) & (~c_mask)
    sub_t = np.clip(0.32 + 0.12 * np.sin(yy * 0.16) + 0.25 * grain + 0.12 * (brush_h - 0.5), 0.0, 1.0)
    sub_col = lerp_rgb(pal["metal_dark"], pal["metal_mid"], sub_t)
    sub_col = lerp_rgb(sub_col, pal["accent_deep"], 0.22 + 0.14 * np.sin(yy * 0.08))
    sub_bevel = np.exp(-((yy - 170.0) / 2.2) ** 2) + np.exp(-((yy - 252.0) / 2.2) ** 2)
    sub_col = lerp_rgb(sub_col, pal["metal_light"], np.clip(sub_bevel, 0.0, 1.0) * 0.45)
    canvas[sub_mask] = sub_col[sub_mask]

    # Element-specific micro-accents on upper atlas for instant silhouette recognition
    if name == "fire":
        cracks = np.exp(-((np.abs(np.sin(xx * 0.045 + grain * 5.0)) ) / 0.06) ** 2) * (yy < 168)
        canvas = lerp_rgb(canvas, (255, 196, 68), cracks * 0.35)
    elif name == "lightning":
        zig = np.exp(-((np.abs(np.sin(xx * 0.11 + np.floor(yy / 18.0) * 1.4))) / 0.05) ** 2) * (yy < 256)
        canvas = lerp_rgb(canvas, (240, 255, 255), zig * 0.42)
    elif name == "ice":
        frost = np.clip((grain - 0.56) * 2.5, 0.0, 1.0) * (yy < 256)
        canvas = lerp_rgb(canvas, (255, 255, 255), frost * 0.36)
    elif name == "nature":
        leaf = np.clip(np.sin(xx * 0.08 + grain * 4.0) * np.cos(yy * 0.10), 0.0, 1.0) * (yy < 168)
        canvas = lerp_rgb(canvas, pal["rune"], leaf * 0.32)
    elif name == "darkness":
        void_r = np.exp(-((np.sin(xx * 0.05 + grain * 4.0)) / 0.12) ** 2) * (yy < 168)
        canvas = lerp_rgb(canvas, (218, 128, 255), void_r * 0.30)

    # Mask unpainted atlas void strictly outside uv_mask (all opaque alpha=255)
    out_rgb = np.zeros((h, w, 3), dtype=np.uint8)
    clipped = np.clip(canvas, 1, 255).astype(np.uint8)  # never accidentally hit (0,0,0) inside painted mask
    out_rgb[uv_mask] = clipped[uv_mask]
    alpha = np.full((h, w, 1), 255, dtype=np.uint8)
    return Image.fromarray(np.concatenate([out_rgb, alpha], axis=2), mode="RGBA")


def draw_trident_icon_frame(pal: Dict[str, Tuple[int, int, int]], aspect: str, frame: int, n_frames: int = 6) -> Image.Image:
    """Render one crisp 4x-supersampled frame of a 32x32 diagonal ornate elemental trident icon."""
    S = 128  # 4x supersample
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    phase = (frame / n_frames) * math.tau
    pulse = 0.5 + 0.5 * math.sin(phase)

    def mix(c1, c2, t):
        t = max(0.0, min(1.0, t))
        return (int(c1[0] + (c2[0] - c1[0]) * t),
                int(c1[1] + (c2[1] - c1[1]) * t),
                int(c1[2] + (c2[2] - c1[2]) * t), 255)

    # Coordinate frame along diagonal: bottom-left (18, 110) -> top-right (104, 24)
    ang = -math.pi * 0.25
    ux, uy = math.cos(ang), math.sin(ang)   # up-right along shaft
    nx, ny = -uy, ux                        # perpendicular

    def pt(s: float, w: float) -> Tuple[float, float]:
        return (18.0 + ux * s + nx * w, 110.0 + uy * s + ny * w)

    # Soft elemental aura halo around head (subtle, clean alpha)
    aura = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ad = ImageDraw.Draw(aura)
    hx, hy = pt(96, 0)
    r_aura = 22 + 5 * pulse
    ad.ellipse((hx - r_aura, hy - r_aura, hx + r_aura, hy + r_aura),
               fill=(*pal["accent_bright"], int(42 + 28 * pulse)))
    img = Image.alpha_composite(img, aura.filter(ImageFilter.GaussianBlur(7)))
    d = ImageDraw.Draw(img)

    # Helper: outline + inner fill
    def poly(pts, fill, outline=None, width=2):
        d.polygon(pts, fill=fill, outline=outline)
        if outline and width > 1:
            d.line(pts + [pts[0]], fill=outline, width=width, joint="curve")

    outline_col = (*pal["metal_dark"], 255)

    # Pommel crystal & spike
    poly([pt(-4, 0), pt(8, -7), pt(16, 0), pt(8, 7)], mix(pal["metal_dark"], pal["metal_mid"], 0.65), outline_col, 3)
    poly([pt(2, 0), pt(8, -3.5), pt(13, 0), pt(8, 3.5)], mix(pal["accent_deep"], pal["accent_bright"], 0.5 + 0.45 * pulse))

    # Shaft (two-tone shaded cylinder + grip wraps)
    poly([pt(12, -3.8), pt(80, -3.8), pt(80, 0.4), pt(12, 0.4)], (*pal["shaft_light"], 255), outline_col, 2)
    poly([pt(12, 0.4), pt(80, 0.4), pt(80, 3.8), pt(12, 3.8)], (*pal["shaft_dark"], 255), outline_col, 2)
    # Travelling energy pulse vein along shaft
    pulse_s = 16.0 + (frame / n_frames) * 60.0
    for s in range(18, 76, 12):
        d.line([pt(s, -3.6), pt(s + 3, 3.6)], fill=(*pal["metal_light"], 255), width=2)
    d.line([pt(pulse_s, 0), pt(min(78.0, pulse_s + 14.0), 0)],
           fill=(*pal["core_hot"], 230), width=3)

    # Ornate crossguard collar
    guard_pts = [pt(76, -15), pt(84, -18), pt(90, -10), pt(88, 0),
                 pt(90, 10), pt(84, 18), pt(76, 15), pt(72, 0)]
    poly(guard_pts, mix(pal["metal_mid"], pal["metal_light"], 0.35), outline_col, 3)
    # Crossguard swept highlight wing
    poly([pt(78, -14), pt(84, -16), pt(86, -6), pt(79, -5)], (*pal["metal_light"], 255))
    poly([pt(78, 14), pt(84, 16), pt(86, 6), pt(79, 5)], (*pal["metal_dark"], 255))

    # Left & Right aspect-sculpted side prongs
    flare = 1.0 if aspect not in ("earth", "ice") else (1.14 if aspect == "earth" else 0.94)
    curve = 3.0 if aspect in ("water", "wind", "fire") else (0.0 if aspect in ("lightning", "ice") else 1.8)
    for side in (-1, 1):
        prong_outer = [
            pt(84, side * 12 * flare),
            pt(98, side * (17 + curve) * flare),
            pt(118, side * 14 * flare),
            pt(109, side * 9 * flare),
            pt(88, side * 8 * flare),
        ]
        fill_p = mix(pal["metal_mid"], pal["metal_light"], 0.65 if side < 0 else 0.25)
        poly(prong_outer, fill_p, outline_col, 3)
        # Elemental glowing inner bevel edge
        d.line([pt(90, side * 11 * flare), pt(114, side * 13 * flare)],
               fill=mix(pal["accent_bright"], pal["core_hot"], 0.35 + 0.5 * pulse), width=3)

    # Central sovereign blade prong
    poly([pt(84, -6.5), pt(106, -5.5), pt(126, 0), pt(106, 5.5), pt(84, 6.5)],
         mix(pal["metal_mid"], pal["metal_light"], 0.55), outline_col, 3)
    # Lit top bevel vs shadow lower bevel
    poly([pt(88, -4.5), pt(106, -4.0), pt(122, 0), pt(88, 0)], (*pal["metal_light"], 255))
    poly([pt(88, 0), pt(122, 0), pt(106, 4.0), pt(88, 4.5)], (*pal["metal_mid"], 255))
    # Glowing elemental fuller down center blade
    d.line([pt(88, 0), pt(118, 0)], fill=mix(pal["accent_bright"], pal["core_hot"], 0.55 + 0.4 * pulse), width=3)

    # Central floating/inlaid elemental core jewel
    cx, cy = pt(84, 0)
    r_c = 7.2 + 0.8 * pulse
    d.polygon([pt(84 - r_c, 0), pt(84, -r_c), pt(84 + r_c, 0), pt(84, r_c)],
              fill=mix(pal["accent_deep"], pal["accent_bright"], 0.55 + 0.45 * pulse), outline=outline_col)
    d.polygon([pt(84 - 4, 0), pt(84, -4), pt(84 + 4, 0), pt(84, 4)], fill=(*pal["core_hot"], 255))

    # 2 orbiting tiny elemental motes per frame
    for m in range(2):
        ma = phase + m * math.pi
        mx, my = pt(96 + math.cos(ma) * 14, math.sin(ma) * 19)
        d.ellipse((mx - 2.6, my - 2.6, mx + 2.6, my + 2.6), fill=(*pal["core_hot"], 210))

    # Downsample crisp to 32x32
    return img.resize((32, 32), Image.LANCZOS)


def main() -> None:
    uv_mask = collect_uv_mask()
    print(f"UV mask painted pixels: {int(uv_mask.sum())} / {512 * 512}")

    # 10 entity textures (neutral master + 9 aspects)
    for i, (name, pal) in enumerate(PALETTES.items()):
        tex = build_entity_texture(name, pal, uv_mask, seed=1000 + i * 37)
        fname = "primordial_trident.png" if name == "master" else f"primordial_trident_{name}.png"
        out = ENTITY_TEX_DIR / fname
        tex.save(out, optimize=True)
        print(f"wrote entity texture: {out.name} ({tex.size})")

    # 9 animated 32x192 item icons (6 frames) + .mcmeta
    for aspect in ASPECTS:
        pal = PALETTES[aspect]
        strip = Image.new("RGBA", (32, 32 * 6), (0, 0, 0, 0))
        for f in range(6):
            frame_img = draw_trident_icon_frame(pal, aspect, f, 6)
            strip.paste(frame_img, (0, f * 32))
        out = ITEM_TEX_DIR / f"{aspect}_trident.png"
        strip.save(out, optimize=True)
        mcmeta = ITEM_TEX_DIR / f"{aspect}_trident.png.mcmeta"
        mcmeta.write_text(json.dumps({
            "animation": {
                "frametime": 3,
                "interpolate": True,
                "frames": [0, 1, 2, 3, 4, 5],
            }
        }, indent=2) + "\n", encoding="utf-8")
        print(f"wrote animated icon: {out.name} ({strip.size}) + .mcmeta")


if __name__ == "__main__":
    main()
