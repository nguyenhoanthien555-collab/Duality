#!/usr/bin/env python3
"""AAA Sculptor for the Redesigned 3D Equinox Forge Altar (`duality_v4`).

Generates:
  - src/main/resources/assets/duality_v4/geo/block/equinox_forge.geo.json
  - src/main/resources/assets/duality/textures/block/equinox_forge_altar.png (1024x1024)
  - src/main/resources/assets/duality/textures/block/equinox_forge_altar_glowmask.png
  - src/main/resources/assets/duality/animations/block/equinox_forge.animation.json

Strict GeckoLib 4 contracts:
  - format_version "1.12.0", ZERO Bedrock cubes, ZERO non-zero bone rest rotations.
  - Articulated bones: base_plinth, arches, crystal_core, anvil_basin,
    ring_solar, ring_lunar, ring_crown.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aaa_mesh_lib import (
    ASSETS,
    ASSETS_V4,
    AAABoneMesh,
    AAAGeoModel,
    StudioAtlas1024,
    rot_xyz,
    write_json,
)


def make_altar_atlas() -> StudioAtlas1024:
    atlas = StudioAtlas1024(1024)
    # Obsidian carved stone with subtle royal violet veins
    atlas.add_marble(
        "obsidian_stone",
        dk=(14, 12, 22), md=(34, 30, 48), hi=(68, 60, 92),
        vein=(112, 74, 168), gold_trim=False,
    )
    # Brushed antique cathedral gold with embossed filigree
    atlas.add_gold(
        "gold_filigree",
        dk=(98, 62, 16), md=(224, 174, 62), hi=(255, 240, 172),
        filigree=True, glow=0.32,
    )
    # Polished alabaster inlaid marble for the basin top & Solar trim
    atlas.add_marble(
        "alabaster_solar",
        dk=(146, 138, 128), md=(226, 218, 206), hi=(252, 248, 238),
        vein=(214, 172, 82), gold_trim=True,
    )
    # Cool brushed astral silver for the tilted Lunar armillary ring
    atlas.add_metal(
        "astral_silver",
        dk=(74, 80, 108), md=(164, 172, 204), hi=(232, 238, 255),
        glow_edge=(182, 132, 255), scratched=False,
    )
    # Luminous Eclipse crystal core (gold/violet duality glow)
    atlas.add_crystal(
        "eclipse_gem",
        dk=(28, 14, 48), md=(156, 86, 242), core=(255, 232, 164), glow_amt=225,
    )
    # Solar-gold rune accent crystal
    atlas.add_crystal(
        "solar_gem",
        dk=(132, 78, 18), md=(244, 186, 62), core=(255, 250, 212), glow_amt=210,
    )
    # Lunar-amethyst rune accent crystal
    atlas.add_crystal(
        "lunar_gem",
        dk=(48, 18, 86), md=(168, 96, 248), core=(238, 212, 255), glow_amt=210,
    )
    # Split Solar-Lunar compass tile for the top altar basin
    x, y = atlas._grid()
    cx, cy = x - 0.5, y - 0.5
    r = np.sqrt(cx * cx + cy * cy) * 2.0
    ang = np.arctan2(cy, cx)
    base = np.zeros((atlas.cell, atlas.cell, 4), dtype=np.uint8)
    glow = np.zeros((atlas.cell, atlas.cell, 4), dtype=np.uint8)
    solar_side = cx >= 0.0
    col_s = np.array([228, 216, 194], np.float32)
    col_l = np.array([34, 28, 52], np.float32)
    rgb = np.where(solar_side[..., None], col_s, col_l)
    # Concentric carved gold rings & 8 compass ticks
    ring_outer = np.exp(-((r - 0.88) / 0.032) ** 2)
    ring_mid = np.exp(-((r - 0.56) / 0.025) ** 2)
    ring_inner = np.exp(-((r - 0.24) / 0.025) ** 2)
    ticks = np.exp(-((np.sin(ang * 4.0)) / 0.08) ** 2) * ((r > 0.26) & (r < 0.88))
    divider = np.exp(-((cx) / 0.018) ** 2) * (r < 0.90)
    gold_mask = np.clip(ring_outer + ring_mid + ring_inner + ticks * 0.65 + divider * 0.75, 0.0, 1.0)
    gold_col = np.array([242, 196, 86], np.float32)
    rgb = rgb * (1.0 - gold_mask[..., None]) + gold_col * gold_mask[..., None]
    base[:, :, :3] = np.clip(rgb, 0, 255).astype(np.uint8)
    base[:, :, 3] = 255
    glow_m = np.clip(ring_mid * 0.75 + ring_inner + ticks * 0.45, 0.0, 1.0)
    glow_col = np.where(solar_side[..., None],
                        np.array([255, 224, 128], np.float32),
                        np.array([196, 132, 255], np.float32))
    glow[:, :, :3] = np.clip(glow_col, 0, 255).astype(np.uint8)
    glow[:, :, 3] = np.clip(glow_m * 190.0, 0, 255).astype(np.uint8)
    atlas.add_custom_tile("compass_dial", base, glow)
    return atlas


def build_equinox_forge():
    atlas = make_altar_atlas()
    geo = AAAGeoModel("geometry.equinox_forge", 2.4, 2.8, 1.0, atlas)

    # 1) Stepped octagonal obsidian & gilded base plinth (Y = 0..4.2)
    base = geo.bone("base_plinth", (0, 0, 0))
    base.lathe(
        [(0.0, 8.2), (1.3, 8.2), (2.2, 7.1), (3.4, 6.2), (4.2, 5.2)],
        segs=7, mat="obsidian_stone",
    )
    # Ornate lower gilded bevel collar
    base.torus((0, 1.7, 0), major_r=7.6, minor_r=0.52, major_segs=12, minor_segs=3,
               mat="gold_filigree", tilt=(90, 0, 0), diamond=True)
    base.torus((0, 3.6, 0), major_r=5.8, minor_r=0.40, major_segs=12, minor_segs=3,
               mat="gold_filigree", tilt=(90, 0, 0), diamond=True)

    # 2) Four curved Gothic flying-buttress arches cradling the central Eclipse core
    arches = geo.bone("arches", (0, 4.0, 0), parent="base_plinth")
    for k in range(4):
        ang = math.radians(45 + k * 90)
        ca, sa = math.cos(ang), math.sin(ang)
        ctrl = [
            (ca * 5.8, 3.2, sa * 5.8),
            (ca * 7.6, 6.4, sa * 7.6),
            (ca * 6.8, 10.4, sa * 6.8),
            (ca * 5.0, 13.0, sa * 5.0),
        ]
        arches.spline_tube(ctrl, [1.05, 0.90, 0.80, 0.72], segs=4, mat="obsidian_stone")
        # Outer gilded arch rib
        rib_ctrl = [
            (ca * 6.4, 3.6, sa * 6.4),
            (ca * 8.1, 6.6, sa * 8.1),
            (ca * 7.2, 10.4, sa * 7.2),
            (ca * 5.6, 13.4, sa * 5.6),
        ]
        arches.spline_tube(rib_ctrl, [0.42, 0.36, 0.32, 0.28], segs=4, mat="gold_filigree")
        # Pointed corner cradle spire prong rising past the anvil rim (Y=13..18.4)
        prong = [
            (ca * 5.6, 13.0, sa * 5.6),
            (ca * 6.8, 15.8, sa * 6.8),
            (ca * 6.0, 18.2, sa * 6.0),
        ]
        arches.spline_tube(prong, [0.68, 0.42, 0.14], segs=4, mat="gold_filigree")
        arches.gem((ca * 6.3, 16.0, sa * 6.3), 0.55, 1.05, 0.55, 6,
                   "solar_gem" if k % 2 == 0 else "lunar_gem")
        # Grounded corner foot pad
        arches.gem((ca * 7.4, 1.4, sa * 7.4), 0.85, 1.35, 0.85, 6, "obsidian_stone")

    # 3) Floating sculpted Eclipse crystal core suspended inside the arches (Y=8.2)
    core = geo.bone("crystal_core", (0, 8.2, 0), parent="base_plinth")
    core.gem((0, 8.2, 0), 2.15, 3.10, 2.15, 6, "eclipse_gem")
    core.torus((0, 8.2, 0), major_r=3.15, minor_r=0.22, major_segs=10, minor_segs=3,
               mat="gold_filigree", tilt=(32, 18, 0), diamond=True)

    # 4) Beveled octagonal anvil basin & Solar-Lunar compass tabletop (Y=11.8..15.2)
    basin = geo.bone("anvil_basin", (0, 12.6, 0), parent="base_plinth")
    basin.lathe(
        [(11.6, 4.4), (12.6, 6.2), (13.8, 7.6), (14.7, 7.3), (15.1, 6.6)],
        segs=7, mat="alabaster_solar",
    )
    # Recessed compass dial plate on the tabletop
    basin.lathe([(15.05, 6.45), (15.18, 6.45)], segs=7, mat="compass_dial", cap_bottom=False, cap_top=True)
    # Outer ornate rim ring
    basin.torus((0, 14.2, 0), major_r=7.65, minor_r=0.42, major_segs=12, minor_segs=3,
                mat="gold_filigree", tilt=(90, 0, 0), diamond=True)

    # 5) Horizontal 3D beveled Solar Armillary Ring hovering around the weapon showcase
    r_solar = geo.bone("ring_solar", (0, 19.2, 0), parent="base_plinth")
    r_solar.torus((0, 19.2, 0), major_r=9.6, minor_r=0.38, major_segs=12, minor_segs=3,
                  mat="gold_filigree", tilt=(90, 0, 0), diamond=True)
    for k in range(4):
        ang = math.radians(k * 90)
        r_solar.gem((math.cos(ang) * 10.4, 19.2, math.sin(ang) * 10.4),
                    0.48, 0.72, 0.48, 6, "solar_gem")

    # 6) Tilted counter-rotating 3D Lunar Armillary Ring
    r_lunar = geo.bone("ring_lunar", (0, 21.8, 0), parent="base_plinth")
    r_lunar.torus((0, 21.8, 0), major_r=7.8, minor_r=0.32, major_segs=12, minor_segs=3,
                  mat="astral_silver", tilt=(68, 0, 18), diamond=True)
    for k in range(4):
        ang = math.radians(45 + k * 90)
        gp = rot_xyz((math.cos(ang) * 8.15, 21.8 + math.sin(ang) * 8.15, 0.0), 68, 0, 18, (0, 21.8, 0))
        r_lunar.gem(gp, 0.42, 0.65, 0.42, 6, "lunar_gem")

    # 7) Four delicate orbiting rune prisms hovering above the cradle prongs
    crown = geo.bone("ring_crown", (0, 24.5, 0), parent="base_plinth")
    for k in range(4):
        ang = math.radians(45 + k * 90)
        crown.gem((math.cos(ang) * 6.8, 24.5, math.sin(ang) * 6.8),
                  0.45, 0.92, 0.45, 6, "eclipse_gem")

    geo_path = ASSETS_V4 / "geo" / "block" / "equinox_forge.geo.json"
    tex_path = ASSETS / "textures" / "block" / "equinox_forge_altar.png"
    glow_path = ASSETS / "textures" / "block" / "equinox_forge_altar_glowmask.png"
    anim_path = ASSETS / "animations" / "block" / "equinox_forge.animation.json"

    geo.save(geo_path)
    atlas.save(tex_path, glow_path)

    anims = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 8.0,
                "bones": {
                    "crystal_core": {
                        "rotation": {"0.0": [0, 0, 0], "8.0": [0, 360, 0]},
                        "position": {"0.0": [0, 0, 0], "4.0": [0, 0.9, 0], "8.0": [0, 0, 0]},
                    },
                    "ring_solar": {
                        "rotation": {"0.0": [0, 0, 0], "8.0": [0, 360, 0]},
                    },
                    "ring_lunar": {
                        "rotation": {"0.0": [0, 0, 0], "8.0": [0, -360, 0]},
                    },
                    "ring_crown": {
                        "rotation": {"0.0": [0, 0, 0], "8.0": [0, 180, 0]},
                        "position": {"0.0": [0, 0, 0], "4.0": [0, 0.8, 0], "8.0": [0, 0, 0]},
                    },
                },
            },
            "ritual": {
                "loop": True,
                "animation_length": 2.0,
                "bones": {
                    "crystal_core": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [0, 720, 0]},
                        "position": {"0.0": [0, 0.4, 0], "1.0": [0, 2.2, 0], "2.0": [0, 0.4, 0]},
                    },
                    "ring_solar": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [0, 720, 0]},
                        "position": {"0.0": [0, 0.0, 0], "1.0": [0, 1.8, 0], "2.0": [0, 0.0, 0]},
                    },
                    "ring_lunar": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [0, -720, 0]},
                        "position": {"0.0": [0, 0.5, 0], "1.0": [0, 2.4, 0], "2.0": [0, 0.5, 0]},
                    },
                    "ring_crown": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [0, -720, 0]},
                        "position": {"0.0": [0, 1.2, 0], "1.0": [0, 3.6, 0], "2.0": [0, 1.2, 0]},
                    },
                },
            },
        },
    }
    write_json(anim_path, anims)
    print(f"Saved redesigned Equinox Forge: {geo_path.name}, {anim_path.name}")


if __name__ == "__main__":
    build_equinox_forge()
