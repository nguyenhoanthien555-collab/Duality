#!/usr/bin/env python3
"""AAA 3D GeckoLib Weapon Factory for Duality v3.0.0.

Generates 4 sculpted, heroic, standard Bedrock 1.12.0 GeckoLib 4.8.6 GeoItem assets:
  1. godslayers_pride   (Monumental crimson-gold deicide greatsword + floating shattered crown halo)
  2. voidforged_aegis   (Sculpted obsidian-violet hexagonal kite shield-blade + central void gem)
  3. thunderheart       (Heavy storm-forged twin-prong greatsword + levitating lightning core)
  4. bloodfire_reaver   (Curved jagged crimson-flame warblade + glowing ember spine vents)

Outputs:
  - src/main/resources/assets/duality/geo/item/<id>.geo.json
  - src/main/resources/assets/duality/animations/item/<id>.animation.json
  - src/main/resources/assets/duality/textures/weapon3d/<id>.png (128x128 crisp painted UV atlas)
  - tools/scratch/weapon3d_preview.png (Front + 3/4 Isometric + Side software z-buffer render)
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[2]
GEO_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "geo" / "item"
ANIM_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "animations" / "item"
TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "weapon3d"
SCRATCH_DIR = REPO / "tools" / "scratch"

TEX_SIZE = 128
RGB = Tuple[int, int, int]


def hx(s: str) -> RGB:
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))


def lerp_rgb(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (
        int(round(a[0] + (b[0] - a[0]) * t)),
        int(round(a[1] + (b[1] - a[1]) * t)),
        int(round(a[2] + (b[2] - a[2]) * t)),
    )


# =============================================================================
# 128x128 Painted Material Swatch Atlas Builder (16x16 rich textured tiles)
# =============================================================================

class MaterialAtlas:
    """Packs named 16x16 hand-shaded pixel-art material tiles into a crisp 128x128 RGBA texture.
    Every cube face maps cleanly to a tile with specular bevels, metallic grain, or emissive core glow!
    """

    def __init__(self) -> None:
        self.img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.uint8)
        self.img[:, :, 3] = 255
        self.tiles: Dict[str, Tuple[int, int, int, int]] = {}
        self.next_slot = 0

    def add_tile(self, name: str, tile_rgba: np.ndarray) -> Tuple[int, int, int, int]:
        slot = self.next_slot
        self.next_slot += 1
        col = slot % 8
        row = slot // 8
        assert row < 8, "Atlas 8x8 tile grid full"
        u, v = col * 16, row * 16
        self.img[v:v + 16, u:u + 16] = tile_rgba
        rect = (u, v, 16, 16)
        self.tiles[name] = rect
        return rect

    def add_metal_tile(self, name: str, dark: RGB, mid: RGB, bright: RGB, spec: RGB, pattern: str = "bevel") -> None:
        arr = np.zeros((16, 16, 4), dtype=np.uint8)
        for y in range(16):
            for x in range(16):
                nx, ny = (x + 0.5) / 16.0, (y + 0.5) / 16.0
                edge = min(x, 15 - x, y, 15 - y)
                if pattern == "bevel":
                    # Top-left bright bevel, bottom-right dark bevel, brushed metallic diagonal sheen
                    sheen = 0.5 + 0.35 * math.sin((nx * 1.4 - ny * 1.2) * math.pi)
                    grain = 0.06 * math.sin(x * 2.1 + y * 0.7)
                    t = max(0.0, min(1.0, 0.35 + 0.45 * sheen + grain))
                    if edge == 0:
                        c = spec if (x == 0 or y == 0) else dark
                    elif edge == 1:
                        c = bright if (x == 1 or y == 1) else lerp_rgb(dark, mid, 0.55)
                    else:
                        c = lerp_rgb(dark, bright, t)
                elif pattern == "blade":
                    # Longitudinal fuller groove down center + razor specular edges on left & right
                    cx = abs(nx - 0.5) * 2.0
                    if cx > 0.78:
                        c = lerp_rgb(bright, spec, (cx - 0.78) / 0.22)
                    elif cx < 0.24:
                        c = lerp_rgb(dark, mid, 0.35 + 0.3 * (1.0 - ny))
                    else:
                        c = lerp_rgb(mid, bright, 0.45 + 0.35 * (1.0 - ny) + 0.08 * math.sin(y * 0.9))
                elif pattern == "grip":
                    # Diagonal cross-wrapped leather / corded hilt grip
                    wrap = (x + y * 2) % 6
                    shade = 0.25 if wrap == 0 else (0.78 if wrap == 2 else 0.50)
                    side = 0.16 * (1.0 - abs(nx - 0.45) * 2.0)
                    c = lerp_rgb(dark, bright, shade + side)
                elif pattern == "glow":
                    # Faceted glowing core crystal (bright white-tinted center, saturated mid, deep rim)
                    d = math.hypot(nx - 0.5, ny - 0.5) * 2.0
                    if d < 0.35:
                        c = lerp_rgb(spec, (255, 255, 255), 0.75 * (1.0 - d / 0.35))
                    elif d < 0.72:
                        c = lerp_rgb(bright, spec, 1.0 - (d - 0.35) / 0.37)
                    else:
                        c = lerp_rgb(dark, mid, max(0.0, 1.0 - (d - 0.72) / 0.45))
                elif pattern == "rune":
                    # Dark metal inlaid with glowing geometric central energy channel
                    cx = abs(nx - 0.5) * 2.0
                    cy = abs(ny - 0.5) * 2.0
                    on_rune = (cx < 0.22) or (abs(cx - cy) < 0.14 and cx < 0.65)
                    if on_rune:
                        c = lerp_rgb(bright, spec, 0.55 + 0.35 * (1.0 - cy))
                    elif edge == 0:
                        c = dark
                    else:
                        c = lerp_rgb(dark, mid, 0.35 + 0.25 * (1.0 - ny))
                else:
                    c = mid
                arr[y, x] = (c[0], c[1], c[2], 255)
        self.add_tile(name, arr)

    def face_uv(self, tile_name: str, inset: float = 0.5) -> dict:
        u, v, w, h = self.tiles[tile_name]
        uv_entry = {"uv": [u + inset, v + inset], "uv_size": [w - 2 * inset, h - 2 * inset]}
        return {face: dict(uv_entry) for face in ("north", "south", "east", "west", "up", "down")}

    def save(self, path: Path) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.img, mode="RGBA").save(path, optimize=True)


# =============================================================================
# Bedrock 1.12.0 Geo & Animation Builder Helpers
# =============================================================================

def make_cube(
    center: Tuple[float, float, float],
    size: Tuple[float, float, float],
    uv: dict,
    rotation: Tuple[float, float, float] | None = None,
    pivot: Tuple[float, float, float] | None = None,
    inflate: float = 0.0,
) -> dict:
    cx, cy, cz = center
    sx, sy, sz = size
    assert sx > 0 and sy > 0 and sz > 0, f"Invalid non-positive cube size {size}"
    c: dict = {
        "origin": [round(cx - sx * 0.5, 4), round(cy - sy * 0.5, 4), round(cz - sz * 0.5, 4)],
        "size": [round(sx, 4), round(sy, 4), round(sz, 4)],
        "uv": uv,
    }
    if rotation is not None and any(abs(r) > 1e-5 for r in rotation):
        p = pivot if pivot is not None else center
        c["pivot"] = [round(p[0], 4), round(p[1], 4), round(p[2], 4)]
        c["rotation"] = [round(rotation[0], 4), round(rotation[1], 4), round(rotation[2], 4)]
    if abs(inflate) > 1e-5:
        c["inflate"] = round(inflate, 4)
    return c


def make_geo(identifier: str, bones: List[dict], bounds: Tuple[float, float, float] = (3.0, 4.0, 1.5)) -> dict:
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": f"geometry.{identifier}",
                    "texture_width": TEX_SIZE,
                    "texture_height": TEX_SIZE,
                    "visible_bounds_width": bounds[0],
                    "visible_bounds_height": bounds[1],
                    "visible_bounds_offset": [0.0, bounds[2], 0.0],
                },
                "bones": bones,
            }
        ],
    }


def kf_sin(length: float, steps: int, fn) -> Dict[str, List[float]]:
    out: Dict[str, List[float]] = {}
    for i in range(steps + 1):
        t = length * i / steps
        val = fn(i / steps)
        out[f"{t:.4f}"] = [round(float(val[0]), 4), round(float(val[1]), 4), round(float(val[2]), 4)]
    return out


# =============================================================================
# 1. GODSLAYER'S PRIDE — Monumental Crimson-Gold Deicide Greatsword
# =============================================================================

def build_godslayers_pride() -> Tuple[dict, dict, MaterialAtlas]:
    at = MaterialAtlas()
    at.add_metal_tile("gold", hx("#4a2906"), hx("#b87c14"), hx("#f5c83b"), hx("#fff6bd"), "bevel")
    at.add_metal_tile("gold_edge", hx("#5c3608"), hx("#d4961c"), hx("#ffe066"), hx("#fffad1"), "blade")
    at.add_metal_tile("obsidian", hx("#0c0712"), hx("#241936"), hx("#42305c"), hx("#765d99"), "blade")
    at.add_metal_tile("crimson_rune", hx("#1a070c"), hx("#4a0e1a"), hx("#e02b3f"), hx("#ff997a"), "rune")
    at.add_metal_tile("crimson_glow", hx("#420710"), hx("#b8142b"), hx("#ff3d4d"), hx("#ffe2b8"), "glow")
    at.add_metal_tile("grip", hx("#21070b"), hx("#52121d"), hx("#852030"), hx("#b8394a"), "grip")

    uv_gold = at.face_uv("gold")
    uv_edge = at.face_uv("gold_edge")
    uv_obs = at.face_uv("obsidian")
    uv_rune = at.face_uv("crimson_rune")
    uv_glow = at.face_uv("crimson_glow")
    uv_grip = at.face_uv("grip")

    hilt_cubes = [
        # Tapered two-handed crimson grip + gold ferrule bands
        make_cube((0, -2.5, 0), (1.7, 7.6, 1.5), uv_grip),
        make_cube((0, -5.8, 0), (2.2, 1.0, 2.0), uv_gold),
        make_cube((0, 0.8, 0), (2.3, 1.2, 2.1), uv_gold),
        # Faceted royal pommel with crimson crystal counterweight
        make_cube((0, -7.6, 0), (2.8, 2.4, 2.4), uv_gold, rotation=(0, 0, 45)),
        make_cube((0, -9.2, 0), (1.6, 1.6, 1.6), uv_glow, rotation=(0, 0, 45)),
        # Monumental winged golden deicide crossguard (sculpted central hub + swept wings + talons!)
        make_cube((0, 2.6, 0), (5.2, 2.6, 2.6), uv_gold),
        make_cube((0, 4.4, 0), (3.8, 1.8, 2.2), uv_obs),
        # Left & right sweeping royal wings
        make_cube((-4.2, 3.2, 0), (4.6, 1.8, 1.9), uv_gold, rotation=(0, 0, 18)),
        make_cube((4.2, 3.2, 0), (4.6, 1.8, 1.9), uv_gold, rotation=(0, 0, -18)),
        make_cube((-7.2, 4.8, 0), (3.4, 1.4, 1.4), uv_edge, rotation=(0, 0, 38)),
        make_cube((7.2, 4.8, 0), (3.4, 1.4, 1.4), uv_edge, rotation=(0, 0, -38)),
        # Downward guard fang accents
        make_cube((-5.4, 1.4, 0), (2.2, 1.1, 1.2), uv_obs, rotation=(0, 0, -30)),
        make_cube((5.4, 1.4, 0), (2.2, 1.1, 1.2), uv_obs, rotation=(0, 0, 30)),
        # Center guard crimson jewel bezel
        make_cube((0, 2.6, 0), (2.0, 2.0, 3.1), uv_glow, rotation=(0, 0, 45)),
    ]

    blade_cubes = [
        # Heavy sculpted ricasso base with twin flared executioner wings
        make_cube((0, 7.6, 0), (3.6, 5.2, 1.6), uv_obs),
        make_cube((-2.6, 9.5, 0), (1.8, 5.0, 1.1), uv_gold, rotation=(0, 0, -12)),
        make_cube((2.6, 9.5, 0), (1.8, 5.0, 1.1), uv_gold, rotation=(0, 0, 12)),
        # Main broad obsidian-crimson fuller core (diamond-beveled thickness in Z!)
        make_cube((0, 17.0, 0), (3.4, 14.5, 1.5), uv_rune),
        make_cube((0, 17.0, 0), (1.8, 15.0, 1.95), uv_obs),
        # Radiant forged gold beveled cutting edges flanking both sides of the greatsword
        make_cube((-2.35, 17.2, 0), (1.6, 14.8, 0.9), uv_edge),
        make_cube((2.35, 17.2, 0), (1.6, 14.8, 0.9), uv_edge),
        # Upper tapered greatsword section
        make_cube((0, 27.2, 0), (2.8, 6.8, 1.3), uv_rune),
        make_cube((-1.9, 27.2, 0), (1.35, 6.8, 0.78), uv_edge, rotation=(0, 0, 5)),
        make_cube((1.9, 27.2, 0), (1.35, 6.8, 0.78), uv_edge, rotation=(0, 0, -5)),
        # Razor diamond greatsword point
        make_cube((0, 32.0, 0), (2.6, 3.6, 1.0), uv_edge, rotation=(0, 0, 45)),
        make_cube((0, 34.4, 0), (1.45, 2.8, 0.72), uv_edge),
        make_cube((0, 36.1, 0), (1.1, 1.1, 0.58), uv_glow, rotation=(0, 0, 45)),
    ]

    # Floating Shattered Sovereign Crown Halo (6 sculpted curved golden shards orbiting clearly around the ricasso!)
    crown_cubes = []
    for k in range(6):
        ang = k * (math.pi / 3.0)
        r = 6.8
        cx = r * math.cos(ang)
        cz = r * math.sin(ang)
        yaw = -math.degrees(ang)
        crown_cubes.append(make_cube((cx, 9.2 + (0.7 if k % 2 == 0 else -0.3), cz), (1.15, 2.5 if k % 2 == 0 else 1.6, 2.7), uv_gold, rotation=(0, yaw, 18 if k % 2 == 0 else -12)))
        if k % 2 == 0:
            crown_cubes.append(make_cube((cx * 1.06, 11.2, cz * 1.06), (0.9, 1.5, 0.9), uv_glow, rotation=(0, yaw, 45)))

    # Floating crimson-gold deicide aura core pulsing above the crossguard
    aura_cubes = [
        make_cube((0, 6.8, 0), (1.9, 1.9, 2.4), uv_glow, rotation=(0, 0, 45)),
        make_cube((0, 17.5, 0), (0.95, 12.5, 2.15), uv_glow),
    ]

    bones = [
        {"name": "root", "pivot": [0.0, 0.0, 0.0]},
        {"name": "hilt", "parent": "root", "pivot": [0.0, 0.0, 0.0], "cubes": hilt_cubes},
        {"name": "blade", "parent": "hilt", "pivot": [0.0, 4.0, 0.0], "cubes": blade_cubes},
        {"name": "crown_ring", "parent": "hilt", "pivot": [0.0, 9.2, 0.0], "cubes": crown_cubes},
        {"name": "aura_core", "parent": "hilt", "pivot": [0.0, 6.8, 0.0], "cubes": aura_cubes},
    ]

    geo = make_geo("godslayers_pride", bones, bounds=(3.5, 4.5, 1.6))

    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 3.0,
                "bones": {
                    "crown_ring": {
                        "rotation": kf_sin(3.0, 24, lambda u: [8.0 * math.sin(2 * math.pi * u), 360.0 * u, 6.0 * math.cos(2 * math.pi * u)]),
                        "position": kf_sin(3.0, 16, lambda u: [0.0, 0.45 * math.sin(2 * math.pi * u), 0.0]),
                    },
                    "aura_core": {
                        "scale": kf_sin(3.0, 16, lambda u: [1.0 + 0.08 * math.sin(4 * math.pi * u)] * 3),
                    },
                },
            },
            "cleave": {
                "loop": False,
                "animation_length": 0.6,
                "bones": {
                    "crown_ring": {
                        "rotation": kf_sin(0.6, 12, lambda u: [0.0, 540.0 * u, 0.0]),
                        "scale": kf_sin(0.6, 12, lambda u: [1.0 + 0.35 * math.sin(math.pi * u)] * 3),
                    },
                    "aura_core": {
                        "scale": kf_sin(0.6, 12, lambda u: [1.0 + 0.45 * math.sin(math.pi * u)] * 3),
                    },
                },
            },
        },
    }
    return geo, anim, at


# =============================================================================
# 2. VOIDFORGED AEGIS — Sculpted Obsidian-Violet Hexagonal Kite Shield-Blade
# =============================================================================

def build_voidforged_aegis() -> Tuple[dict, dict, MaterialAtlas]:
    at = MaterialAtlas()
    at.add_metal_tile("obsidian", hx("#090612"), hx("#1b132e"), hx("#362757"), hx("#674f99"), "bevel")
    at.add_metal_tile("steel_trim", hx("#1a1726"), hx("#433c59"), hx("#7d739e"), hx("#c8bff0"), "blade")
    at.add_metal_tile("void_rune", hx("#120621"), hx("#311054"), hx("#8c38e0"), hx("#e3a8ff"), "rune")
    at.add_metal_tile("void_core", hx("#2c094f"), hx("#8a2be2"), hx("#cf78ff"), hx("#ffffff"), "glow")
    at.add_metal_tile("grip", hx("#120c1c"), hx("#2b1e3d"), hx("#4c3766"), hx("#755a96"), "grip")

    uv_obs = at.face_uv("obsidian")
    uv_trim = at.face_uv("steel_trim")
    uv_rune = at.face_uv("void_rune")
    uv_core = at.face_uv("void_core")
    uv_grip = at.face_uv("grip")

    handle_cubes = [
        make_cube((0, 0.5, -2.5), (1.8, 7.5, 1.5), uv_grip),
        make_cube((0, 3.8, -1.6), (2.4, 1.3, 2.2), uv_trim),
        make_cube((0, -2.8, -1.6), (2.4, 1.3, 2.2), uv_trim),
    ]

    # Layered faceted hexagonal kite shield body (raised V-bevel front, angular obsidian shoulders!)
    shield_cubes = [
        # Core armored backing plate
        make_cube((0, 1.5, -0.3), (12.0, 14.5, 1.4), uv_obs),
        # Raised angled left & right front bevel armor plates forming a crisp central prow ridge
        make_cube((-3.2, 2.2, 0.7), (6.4, 13.5, 1.2), uv_obs, rotation=(0, -14, 0)),
        make_cube((3.2, 2.2, 0.7), (6.4, 13.5, 1.2), uv_obs, rotation=(0, 14, 0)),
        # Upper hexagonal crown crest & beveled shoulder pauldrons
        make_cube((0, 10.2, 0.4), (7.6, 3.4, 1.6), uv_trim),
        make_cube((-5.2, 8.6, 0.4), (5.2, 2.8, 1.5), uv_trim, rotation=(0, 0, -26)),
        make_cube((5.2, 8.6, 0.4), (5.2, 2.8, 1.5), uv_trim, rotation=(0, 0, 26)),
        # Lower converging armored hexagonal plates
        make_cube((-4.0, -7.2, 0.35), (5.8, 3.4, 1.4), uv_obs, rotation=(0, 0, 34)),
        make_cube((4.0, -7.2, 0.35), (5.8, 3.4, 1.4), uv_obs, rotation=(0, 0, -34)),
        make_cube((0, -8.2, 0.5), (5.4, 5.4, 1.5), uv_obs, rotation=(0, 0, 45)),
        # Glowing inlaid violet void energy bevel channels (X + vertical spine)
        make_cube((0, 2.0, 1.25), (1.3, 18.5, 0.7), uv_rune),
        make_cube((-3.8, 5.2, 1.15), (6.8, 1.1, 0.65), uv_rune, rotation=(0, 0, -35)),
        make_cube((3.8, 5.2, 1.15), (6.8, 1.1, 0.65), uv_rune, rotation=(0, 0, 35)),
        make_cube((-3.8, -1.6, 1.15), (6.4, 1.1, 0.65), uv_rune, rotation=(0, 0, 35)),
        make_cube((3.8, -1.6, 1.15), (6.4, 1.1, 0.65), uv_rune, rotation=(0, 0, -35)),
    ]

    # Sharp sculpted shield-blade prow & twin lateral wing-blades!
    edge_blades = [
        # Lower kite shield-blade point
        make_cube((0, -12.6, 0.3), (3.8, 5.2, 0.9), uv_trim, rotation=(0, 0, 45)),
        make_cube((0, -15.6, 0.3), (1.6, 3.6, 0.65), uv_core),
        # Twin razor outer hexagonal flank blades
        make_cube((-7.4, 1.8, 0.2), (2.2, 11.5, 0.85), uv_trim),
        make_cube((7.4, 1.8, 0.2), (2.2, 11.5, 0.85), uv_trim),
        make_cube((-8.8, 4.5, 0.2), (1.4, 5.8, 0.6), uv_rune, rotation=(0, 0, -14)),
        make_cube((8.8, 4.5, 0.2), (1.4, 5.8, 0.6), uv_rune, rotation=(0, 0, 14)),
        make_cube((-8.2, -3.5, 0.2), (1.5, 5.2, 0.6), uv_trim, rotation=(0, 0, 22)),
        make_cube((8.2, -3.5, 0.2), (1.5, 5.2, 0.6), uv_trim, rotation=(0, 0, -22)),
        # Top crest spear finial
        make_cube((0, 12.6, 0.4), (2.4, 2.4, 0.85), uv_trim, rotation=(0, 0, 45)),
    ]

    # Protruding faceted Void Core Gem + 4 obsidian containment claws
    void_core_cubes = [
        make_cube((0, 2.0, 2.1), (3.6, 3.6, 2.1), uv_core, rotation=(0, 0, 45)),
        make_cube((0, 2.0, 2.55), (2.1, 2.1, 1.8), uv_core, rotation=(45, 0, 0)),
        # 4 sculpted containment prongs hugging the gem
        make_cube((-2.3, 4.3, 1.75), (1.2, 2.0, 1.2), uv_trim, rotation=(0, 0, 45)),
        make_cube((2.3, 4.3, 1.75), (1.2, 2.0, 1.2), uv_trim, rotation=(0, 0, -45)),
        make_cube((-2.3, -0.3, 1.75), (1.2, 2.0, 1.2), uv_trim, rotation=(0, 0, -45)),
        make_cube((2.3, -0.3, 1.75), (1.2, 2.0, 1.2), uv_trim, rotation=(0, 0, 45)),
    ]

    bones = [
        {"name": "root", "pivot": [0.0, 0.0, 0.0]},
        {"name": "handle", "parent": "root", "pivot": [0.0, 0.0, 0.0], "cubes": handle_cubes},
        {"name": "shield_body", "parent": "handle", "pivot": [0.0, 2.0, 0.0], "cubes": shield_cubes},
        {"name": "edge_blades", "parent": "shield_body", "pivot": [0.0, 2.0, 0.2], "cubes": edge_blades},
        {"name": "void_core", "parent": "shield_body", "pivot": [0.0, 2.0, 2.1], "cubes": void_core_cubes},
    ]

    geo = make_geo("voidforged_aegis", bones, bounds=(3.0, 3.5, 0.5))

    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.8,
                "bones": {
                    "void_core": {
                        "rotation": kf_sin(2.8, 20, lambda u: [0.0, 0.0, 360.0 * u]),
                        "position": kf_sin(2.8, 16, lambda u: [0.0, 0.0, 0.35 * math.sin(2 * math.pi * u)]),
                    },
                },
            },
            "block": {
                "loop": True,
                "animation_length": 1.2,
                "bones": {
                    "void_core": {
                        "rotation": kf_sin(1.2, 16, lambda u: [0.0, 0.0, 360.0 * u]),
                        "scale": kf_sin(1.2, 12, lambda u: [1.14 + 0.08 * math.sin(2 * math.pi * u)] * 3),
                    },
                    "edge_blades": {
                        "scale": kf_sin(1.2, 12, lambda u: [1.06, 1.04, 1.0]),
                    },
                },
            },
            "slam": {
                "loop": False,
                "animation_length": 0.55,
                "bones": {
                    "void_core": {
                        "position": kf_sin(0.55, 10, lambda u: [0.0, 0.0, 1.8 * math.sin(math.pi * u)]),
                        "scale": kf_sin(0.55, 10, lambda u: [1.0 + 0.45 * math.sin(math.pi * u)] * 3),
                    },
                    "edge_blades": {
                        "scale": kf_sin(0.55, 10, lambda u: [1.0 + 0.14 * math.sin(math.pi * u)] * 3),
                    },
                },
            },
        },
    }
    return geo, anim, at


# =============================================================================
# 3. THUNDERHEART — Heavy Storm-Forged Greatsword + Twin Prongs + Lightning Core
# =============================================================================

def build_thunderheart() -> Tuple[dict, dict, MaterialAtlas]:
    at = MaterialAtlas()
    at.add_metal_tile("storm_steel", hx("#121d2e"), hx("#304969"), hx("#638ab8"), hx("#bddfff"), "blade")
    at.add_metal_tile("gold", hx("#4a2b06"), hx("#b87c14"), hx("#f5c940"), hx("#fff7bf"), "bevel")
    at.add_metal_tile("coil_dark", hx("#0c1321"), hx("#1d2f4a"), hx("#345582"), hx("#6aa0db"), "bevel")
    at.add_metal_tile("lightning_core", hx("#0e4785"), hx("#26a8ff"), hx("#8ef2ff"), hx("#ffffff"), "glow")
    at.add_metal_tile("storm_rune", hx("#0d1a2e"), hx("#1c3e6b"), hx("#3ec7ff"), hx("#d6fbff"), "rune")
    at.add_metal_tile("grip", hx("#0d1b30"), hx("#1c3c66"), hx("#2d619c"), hx("#4e8fd1"), "grip")

    uv_steel = at.face_uv("storm_steel")
    uv_gold = at.face_uv("gold")
    uv_dark = at.face_uv("coil_dark")
    uv_core = at.face_uv("lightning_core")
    uv_rune = at.face_uv("storm_rune")
    uv_grip = at.face_uv("grip")

    hilt_cubes = [
        # Heavy two-handed storm-wrapped grip
        make_cube((0, -3.0, 0), (1.85, 8.2, 1.65), uv_grip),
        make_cube((0, -6.8, 0), (2.4, 1.1, 2.2), uv_gold),
        # Hexagonal thunder-capacitor pommel
        make_cube((0, -8.6, 0), (3.0, 2.6, 2.6), uv_dark, rotation=(0, 0, 45)),
        make_cube((0, -8.6, 0), (1.4, 1.4, 3.0), uv_core, rotation=(0, 0, 45)),
        # Heavy tiered golden storm-conductor crossguard with twin Tesla coil pods!
        make_cube((0, 2.4, 0), (5.8, 2.8, 2.8), uv_dark),
        make_cube((0, 4.4, 0), (7.0, 1.8, 2.4), uv_gold),
        make_cube((-5.2, 3.4, 0), (4.0, 2.2, 2.1), uv_gold, rotation=(0, 0, 16)),
        make_cube((5.2, 3.4, 0), (4.0, 2.2, 2.1), uv_gold, rotation=(0, 0, -16)),
        # Outer Tesla coil insulator tips
        make_cube((-7.8, 4.6, 0), (2.0, 2.6, 2.0), uv_rune, rotation=(0, 0, 28)),
        make_cube((7.8, 4.6, 0), (2.0, 2.6, 2.0), uv_rune, rotation=(0, 0, -28)),
        make_cube((0, 2.4, 0), (2.2, 2.2, 3.2), uv_core, rotation=(0, 0, 45)),
    ]

    # TWIN HEAVY CONDUCTING PRONGS framing the open central Lightning Core bay!
    prong_cubes = [
        # Lower yoke splitting into left and right prongs
        make_cube((-2.2, 6.8, 0), (2.6, 3.4, 1.8), uv_gold, rotation=(0, 0, 15)),
        make_cube((2.2, 6.8, 0), (2.6, 3.4, 1.8), uv_gold, rotation=(0, 0, -15)),
        # Left & right massive conducting greatsword prongs (leaving x=[-1.6..1.6], y=[9..27] OPEN!)
        make_cube((-3.2, 18.2, 0), (2.2, 19.8, 1.45), uv_steel),
        make_cube((3.2, 18.2, 0), (2.2, 19.8, 1.45), uv_steel),
        # Golden outer razor bevels & serrated storm-fins along both prongs
        make_cube((-4.55, 18.2, 0), (0.95, 18.6, 0.85), uv_gold),
        make_cube((4.55, 18.2, 0), (0.95, 18.6, 0.85), uv_gold),
        make_cube((-5.2, 12.5, 0), (1.8, 3.0, 0.9), uv_gold, rotation=(0, 0, 28)),
        make_cube((5.2, 12.5, 0), (1.8, 3.0, 0.9), uv_gold, rotation=(0, 0, -28)),
        make_cube((-5.2, 22.8, 0), (1.8, 3.0, 0.9), uv_gold, rotation=(0, 0, 28)),
        make_cube((5.2, 22.8, 0), (1.8, 3.0, 0.9), uv_gold, rotation=(0, 0, -28)),
        # Inner glowing rune conductor rails facing the levitating core
        make_cube((-1.95, 18.2, 0), (0.65, 17.5, 1.05), uv_rune),
        make_cube((1.95, 18.2, 0), (0.65, 17.5, 1.05), uv_rune),
        # Converging storm-spear upper blade crown (y=28..37)
        make_cube((-2.0, 29.8, 0), (2.4, 4.4, 1.3), uv_steel, rotation=(0, 0, -24)),
        make_cube((2.0, 29.8, 0), (2.4, 4.4, 1.3), uv_steel, rotation=(0, 0, 24)),
        make_cube((0, 32.8, 0), (3.0, 3.6, 1.15), uv_steel, rotation=(0, 0, 45)),
        make_cube((0, 35.6, 0), (1.5, 3.2, 0.8), uv_gold),
        make_cube((0, 37.4, 0), (1.1, 1.1, 0.65), uv_core, rotation=(0, 0, 45)),
    ]

    # Levitating Lightning Core suspended right between the twin prongs at y=17.5!
    core_cubes = [
        make_cube((0, 17.5, 0), (2.3, 2.3, 2.3), uv_core, rotation=(45, 0, 45)),
        make_cube((0, 17.5, 0), (1.4, 4.4, 1.4), uv_core, rotation=(0, 45, 0)),
        # Subtle orbiting golden containment band fragments
        make_cube((0, 14.2, 0), (1.2, 0.7, 1.2), uv_gold, rotation=(0, 45, 0)),
        make_cube((0, 20.8, 0), (1.2, 0.7, 1.2), uv_gold, rotation=(0, 45, 0)),
    ]

    # Jagged electric arcs jumping between lightning_core and the twin conducting prongs!
    arc_cubes = [
        make_cube((-1.1, 19.6, 0), (2.0, 0.45, 0.45), uv_core, rotation=(0, 0, 26)),
        make_cube((1.1, 15.4, 0), (2.0, 0.45, 0.45), uv_core, rotation=(0, 0, 26)),
        make_cube((0, 24.5, 0), (2.8, 0.42, 0.42), uv_core, rotation=(0, 0, -18)),
        make_cube((0, 11.2, 0), (2.6, 0.42, 0.42), uv_core, rotation=(0, 0, 16)),
    ]

    bones = [
        {"name": "root", "pivot": [0.0, 0.0, 0.0]},
        {"name": "hilt", "parent": "root", "pivot": [0.0, 0.0, 0.0], "cubes": hilt_cubes},
        {"name": "prongs", "parent": "hilt", "pivot": [0.0, 5.0, 0.0], "cubes": prong_cubes},
        {"name": "lightning_core", "parent": "prongs", "pivot": [0.0, 17.5, 0.0], "cubes": core_cubes},
        {"name": "storm_arcs", "parent": "prongs", "pivot": [0.0, 17.5, 0.0], "cubes": arc_cubes},
    ]

    geo = make_geo("thunderheart", bones, bounds=(3.5, 4.5, 1.6))

    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.4,
                "bones": {
                    "lightning_core": {
                        "rotation": kf_sin(2.4, 24, lambda u: [12.0 * math.sin(2 * math.pi * u), 360.0 * u, 0.0]),
                        "position": kf_sin(2.4, 16, lambda u: [0.0, 0.65 * math.sin(2 * math.pi * u), 0.0]),
                    },
                    "storm_arcs": {
                        "scale": kf_sin(2.4, 16, lambda u: [1.0 + 0.12 * math.sin(6 * math.pi * u), 1.0, 1.0]),
                    },
                },
            },
            "armed": {
                "loop": True,
                "animation_length": 0.8,
                "bones": {
                    "lightning_core": {
                        "rotation": kf_sin(0.8, 16, lambda u: [20.0 * math.sin(4 * math.pi * u), 720.0 * u, 0.0]),
                        "scale": kf_sin(0.8, 12, lambda u: [1.22 + 0.14 * math.sin(4 * math.pi * u)] * 3),
                    },
                    "storm_arcs": {
                        "rotation": kf_sin(0.8, 16, lambda u: [0.0, 180.0 * u, 14.0 * math.sin(8 * math.pi * u)]),
                        "scale": kf_sin(0.8, 12, lambda u: [1.25 + 0.2 * math.sin(6 * math.pi * u)] * 3),
                    },
                },
            },
            "slam": {
                "loop": False,
                "animation_length": 0.5,
                "bones": {
                    "lightning_core": {
                        "position": kf_sin(0.5, 10, lambda u: [0.0, 3.0 * math.sin(math.pi * u), 0.0]),
                        "scale": kf_sin(0.5, 10, lambda u: [1.0 + 0.6 * math.sin(math.pi * u)] * 3),
                    },
                    "storm_arcs": {
                        "scale": kf_sin(0.5, 10, lambda u: [1.0 + 0.7 * math.sin(math.pi * u)] * 3),
                    },
                },
            },
        },
    }
    return geo, anim, at


# =============================================================================
# 4. BLOODFIRE REAVER — Curved Jagged Crimson-Flame Warblade + Ember Spine Vents
# =============================================================================

def build_bloodfire_reaver() -> Tuple[dict, dict, MaterialAtlas]:
    at = MaterialAtlas()
    at.add_metal_tile("charred_steel", hx("#0d080c"), hx("#241721"), hx("#47303d"), hx("#7d5a68"), "blade")
    at.add_metal_tile("crimson_edge", hx("#3d060e"), hx("#9e1124"), hx("#eb2f3b"), hx("#ff9e85"), "blade")
    at.add_metal_tile("ember_core", hx("#691205"), hx("#e04a0b"), hx("#ffb326"), hx("#fff9c2"), "glow")
    at.add_metal_tile("magma_rune", hx("#1a070a"), hx("#591016"), hx("#f26213"), hx("#ffe480"), "rune")
    at.add_metal_tile("grip", hx("#1f070b"), hx("#4f111c"), hx("#821d2d"), hx("#b03242"), "grip")

    uv_steel = at.face_uv("charred_steel")
    uv_crimson = at.face_uv("crimson_edge")
    uv_ember = at.face_uv("ember_core")
    uv_rune = at.face_uv("magma_rune")
    uv_grip = at.face_uv("grip")

    hilt_cubes = [
        # Predatory curved warblade grip + hooked iron-crimson pommel
        make_cube((0, -2.6, 0), (1.75, 7.6, 1.55), uv_grip),
        make_cube((0.3, -7.2, 0), (2.4, 2.2, 1.9), uv_steel, rotation=(0, 0, -24)),
        make_cube((1.6, -8.4, 0), (2.2, 1.2, 1.2), uv_crimson, rotation=(0, 0, -48)),
        # Asymmetric swept crimson flame-horn crossguard
        make_cube((0, 2.2, 0), (4.8, 2.4, 2.4), uv_steel),
        make_cube((-3.8, 3.6, 0), (4.2, 1.8, 1.7), uv_crimson, rotation=(0, 0, 30)),
        make_cube((3.6, 1.6, 0), (3.8, 1.6, 1.6), uv_steel, rotation=(0, 0, -26)),
        make_cube((5.8, 3.0, 0), (2.8, 1.2, 1.2), uv_crimson, rotation=(0, 0, -56)),
        # Brazier ember jewel at guard center
        make_cube((0, 2.4, 0), (2.0, 2.0, 2.85), uv_ember, rotation=(0, 0, 45)),
    ]

    # Sculpted CURVED jagged warblade (5 articulated curved segments arcing aggressively toward -X!)
    blade_cubes = []
    ember_cubes = []
    # Curve control points (center_x, center_y, width_x, seg_len, tilt_z_deg) — generously overlapped for seamless curve
    segs = [
        (-0.2, 6.8,  3.9, 6.1,  4.0),
        (-0.9, 11.8, 4.2, 6.3,  9.0),
        (-2.1, 16.8, 4.3, 6.3, 14.0),
        (-3.8, 21.6, 4.0, 6.3, 20.0),
        (-6.0, 26.2, 3.5, 6.0, 27.0),
        (-8.6, 30.2, 2.6, 5.2, 35.0),
    ]
    for i, (cx, cy, wx, sy, tilt) in enumerate(segs):
        rad = math.radians(tilt)
        # Outward normal along +X (spine) and -X (curved crimson cutting belly)
        nx, ny = math.cos(rad), math.sin(rad)
        # Dark charred steel spine body
        blade_cubes.append(make_cube((cx, cy, 0), (wx, sy, 1.35 - i * 0.08), uv_steel, rotation=(0, 0, tilt)))
        # Razor heated crimson cutting belly along outer curve (-nx)
        blade_cubes.append(make_cube(
            (cx - nx * (wx * 0.48), cy - ny * (wx * 0.48), 0),
            (1.35 - i * 0.08, sy + 0.4, 0.78 - i * 0.05),
            uv_crimson,
            rotation=(0, 0, tilt),
        ))
        # Jagged flame-tooth serration barb protruding off the inner spine (+nx)!
        if i < 5:
            tooth_x = cx + nx * (wx * 0.56 + 0.75)
            tooth_y = cy + ny * (wx * 0.56 + 0.75) + 0.4
            blade_cubes.append(make_cube(
                (tooth_x, tooth_y, 0),
                (2.1, 1.5, 0.95),
                uv_steel,
                rotation=(0, 0, tilt - 34),
            ))
            # Glowing molten ember vent tucked right beneath each jagged spine barb!
            vent_x = cx + nx * (wx * 0.34)
            vent_y = cy + ny * (wx * 0.34)
            ember_cubes.append(make_cube(
                (vent_x, vent_y, 0),
                (1.15, 2.2, 1.55),
                uv_ember,
                rotation=(0, 0, tilt),
            ))
            ember_cubes.append(make_cube(
                (tooth_x + nx * 0.45, tooth_y - 0.35, 0),
                (1.1, 0.9, 1.15),
                uv_ember,
                rotation=(0, 0, tilt - 34),
            ))

    # Wicked hooked warblade tip
    blade_cubes.append(make_cube((-11.2, 33.4, 0), (1.7, 3.8, 0.72), uv_crimson, rotation=(0, 0, 46)))
    ember_cubes.append(make_cube((-12.4, 34.6, 0), (1.0, 1.0, 0.85), uv_ember, rotation=(0, 0, 45)))
    # Glowing central magma fuller strip
    ember_cubes.append(make_cube((-1.5, 14.5, 0), (0.85, 11.5, 1.52), uv_rune, rotation=(0, 0, 12)))

    bones = [
        {"name": "root", "pivot": [0.0, 0.0, 0.0]},
        {"name": "hilt", "parent": "root", "pivot": [0.0, 0.0, 0.0], "cubes": hilt_cubes},
        {"name": "blade", "parent": "hilt", "pivot": [0.0, 4.0, 0.0], "cubes": blade_cubes},
        {"name": "ember_core", "parent": "blade", "pivot": [-2.0, 16.0, 0.0], "cubes": ember_cubes},
    ]

    geo = make_geo("bloodfire_reaver", bones, bounds=(3.5, 4.5, 1.5))

    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.0,
                "bones": {
                    "ember_core": {
                        "scale": kf_sin(2.0, 16, lambda u: [1.0, 1.0, 1.0 + 0.14 * math.sin(2 * math.pi * u)]),
                    },
                },
            },
            "overdrive": {
                "loop": True,
                "animation_length": 0.7,
                "bones": {
                    "ember_core": {
                        "scale": kf_sin(0.7, 14, lambda u: [1.08 + 0.10 * math.sin(4 * math.pi * u), 1.04, 1.25 + 0.20 * math.sin(4 * math.pi * u)]),
                    },
                    "blade": {
                        "rotation": kf_sin(0.7, 14, lambda u: [0.0, 0.0, 1.8 * math.sin(6 * math.pi * u)]),
                    },
                },
            },
        },
    }
    return geo, anim, at


# =============================================================================
# Software Z-Buffer Multi-Angle Preview Renderer (Directly Parses Exported JSON!)
# =============================================================================

def rot_matrix(rx_deg: float, ry_deg: float, rz_deg: float) -> np.ndarray:
    rx, ry, rz = map(math.radians, (rx_deg, ry_deg, rz_deg))
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def render_geo_preview(geo_dict: dict, tex_rgba: np.ndarray, width: int, height: int, yaw_deg: float, pitch_deg: float, title: str) -> Image.Image:
    """Rasterize every Bedrock cube from the exported .geo.json using software Z-buffer + per-face UV sampling."""
    bg = np.full((height, width, 3), (22, 24, 34), dtype=np.float32)
    zb = np.full((height, width), -1e9, dtype=np.float32)
    th, tw, _ = tex_rgba.shape

    # Collect world-space vertices of all cubes
    tris = []
    all_pts = []
    for bone in geo_dict["minecraft:geometry"][0]["bones"]:
        for cube in bone.get("cubes", []):
            ox, oy, oz = cube["origin"]
            sx, sy, sz = cube["size"]
            corners = np.array([
                [ox,      oy,      oz],       # 0
                [ox + sx, oy,      oz],       # 1
                [ox + sx, oy + sy, oz],       # 2
                [ox,      oy + sy, oz],       # 3
                [ox,      oy,      oz + sz],  # 4
                [ox + sx, oy,      oz + sz],  # 5
                [ox + sx, oy + sy, oz + sz],  # 6
                [ox,      oy + sy, oz + sz],  # 7
            ], dtype=np.float64)
            if "rotation" in cube:
                piv = np.array(cube.get("pivot", [ox + sx / 2, oy + sy / 2, oz + sz / 2]), dtype=np.float64)
                R = rot_matrix(*cube["rotation"])
                corners = (corners - piv) @ R.T + piv
            all_pts.append(corners)

            faces = [
                ("north", (0, 3, 2, 1)),
                ("south", (4, 5, 6, 7)),
                ("west",  (0, 4, 7, 3)),
                ("east",  (1, 2, 6, 5)),
                ("down",  (0, 1, 5, 4)),
                ("up",    (3, 7, 6, 2)),
            ]
            uv_map = cube["uv"]
            for fname, (i0, i1, i2, i3) in faces:
                fu = uv_map[fname]
                u0, v0 = fu["uv"]
                uw, vh = fu["uv_size"]
                uvs = [(u0, v0 + vh), (u0, v0), (u0 + uw, v0), (u0 + uw, v0 + vh)]
                tris.append((corners[i0], corners[i1], corners[i2], uvs[0], uvs[1], uvs[2]))
                tris.append((corners[i0], corners[i2], corners[i3], uvs[0], uvs[2], uvs[3]))

    pts_cat = np.vstack(all_pts)
    mid = 0.5 * (pts_cat.min(axis=0) + pts_cat.max(axis=0))
    span = max(float(np.max(pts_cat.max(axis=0) - pts_cat.min(axis=0))), 10.0)
    scale = min(width, height) * 0.78 / span

    Rcam = rot_matrix(pitch_deg, yaw_deg, 0.0)
    light_dir = np.array([-0.42, 0.62, 0.66])
    light_dir /= np.linalg.norm(light_dir)

    for v0, v1, v2, uv0, uv1, uv2 in tris:
        p0 = Rcam @ (v0 - mid)
        p1 = Rcam @ (v1 - mid)
        p2 = Rcam @ (v2 - mid)
        n = np.cross(p1 - p0, p2 - p0)
        nl = float(np.linalg.norm(n))
        if nl < 1e-8:
            continue
        n /= nl
        # Double-sided shading fallback for safety
        if n[2] < 0:
            n = -n
        shade = 0.42 + 0.68 * max(0.0, float(np.dot(n, light_dir)))

        sx0, sy0 = width * 0.5 + p0[0] * scale, height * 0.53 - p0[1] * scale
        sx1, sy1 = width * 0.5 + p1[0] * scale, height * 0.53 - p1[1] * scale
        sx2, sy2 = width * 0.5 + p2[0] * scale, height * 0.53 - p2[1] * scale

        minx = max(0, int(math.floor(min(sx0, sx1, sx2))))
        maxx = min(width - 1, int(math.ceil(max(sx0, sx1, sx2))))
        miny = max(0, int(math.floor(min(sy0, sy1, sy2))))
        maxy = min(height - 1, int(math.ceil(max(sy0, sy1, sy2))))
        if minx > maxx or miny > maxy:
            continue
        denom = (sy1 - sy2) * (sx0 - sx2) + (sx2 - sx1) * (sy0 - sy2)
        if abs(denom) < 1e-5:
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
        uu = np.clip((w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]).astype(np.int32), 0, tw - 1)
        vv = np.clip((w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]).astype(np.int32), 0, th - 1)
        rgb = np.clip(tex_rgba[vv, uu, :3].astype(np.float32) * shade, 0.0, 255.0)
        cbs = bg[miny:maxy + 1, minx:maxx + 1]
        cbs[mask] = rgb[mask]
        zbs[mask] = pz[mask]

    im = Image.fromarray(np.clip(bg, 0, 255).astype(np.uint8), mode="RGB")
    dr = ImageDraw.Draw(im)
    dr.rectangle([0, 0, width - 1, height - 1], outline=(52, 60, 82))
    dr.text((10, 8), title, fill=(230, 236, 248))
    return im


def validate_geo_json(path: Path) -> Tuple[int, List[str]]:
    raw = path.read_text(encoding="utf-8")
    assert "null" not in raw, f"Explicit null found in {path}"
    data = json.loads(raw)
    assert data["format_version"] == "1.12.0"
    geom = data["minecraft:geometry"][0]
    bones = geom["bones"]
    bone_names = [b["name"] for b in bones]
    cube_count = 0
    for b in bones:
        if "parent" in b:
            assert b["parent"] in bone_names, f"Missing parent {b['parent']} in {path}"
        for c in b.get("cubes", []):
            assert all(v > 0 for v in c["size"]), f"Non-positive cube size in {path}"
            cube_count += 1
    return cube_count, bone_names


def main() -> None:
    GEO_DIR.mkdir(parents=True, exist_ok=True)
    ANIM_DIR.mkdir(parents=True, exist_ok=True)
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    SCRATCH_DIR.mkdir(parents=True, exist_ok=True)

    builders = [
        ("godslayers_pride", build_godslayers_pride),
        ("voidforged_aegis", build_voidforged_aegis),
        ("thunderheart", build_thunderheart),
        ("bloodfire_reaver", build_bloodfire_reaver),
    ]

    pw, ph = 300, 400
    preview_sheet = Image.new("RGB", (pw * 3, ph * len(builders)), (18, 20, 28))

    for row_idx, (name, fn) in enumerate(builders):
        geo, anim, atlas = fn()
        geo_path = GEO_DIR / f"{name}.geo.json"
        anim_path = ANIM_DIR / f"{name}.animation.json"
        tex_path = TEX_DIR / f"{name}.png"

        geo_path.write_text(json.dumps(geo, indent=2) + "\n", encoding="utf-8")
        anim_path.write_text(json.dumps(anim, indent=2) + "\n", encoding="utf-8")
        atlas.save(tex_path)

        cubes, bone_names = validate_geo_json(geo_path)
        anim_names = list(anim["animations"].keys())
        print(f"  [{name}] {cubes:2d} sculpted cubes | bones={bone_names} | anims={anim_names}")

        # Reload from disk to verify JSON round-trip!
        reloaded = json.loads(geo_path.read_text(encoding="utf-8"))
        tex_arr = np.array(Image.open(tex_path).convert("RGBA"))
        views = [
            (0.0,   0.0, f"{name} — FRONT"),
            (32.0, -14.0, f"{name} — 3/4 ISO"),
            (72.0,  -8.0, f"{name} — SIDE"),
        ]
        for col_idx, (yaw, pitch, title) in enumerate(views):
            im = render_geo_preview(reloaded, tex_arr, pw, ph, yaw, pitch, title)
            preview_sheet.paste(im, (col_idx * pw, row_idx * ph))

    out_preview = SCRATCH_DIR / "weapon3d_preview.png"
    preview_sheet.save(out_preview)
    print(f"Saved 3D multi-angle preview: {out_preview} ({preview_sheet.width}x{preview_sheet.height})")


if __name__ == "__main__":
    main()
