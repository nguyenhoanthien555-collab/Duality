#!/usr/bin/env python3
"""AAA Sculptor for Umbral Stalker & Elemental Wisp (Duality v4.1.0 / duality_v4).

Generates:
  - src/main/resources/assets/duality_v4/geo/entity/umbral_stalker.geo.json
  - src/main/resources/assets/duality/textures/entity/umbral_stalker.png & _glowmask.png (1024x1024)
  - src/main/resources/assets/duality/animations/entity/umbral_stalker.animation.json
  - src/main/resources/assets/duality_v4/geo/entity/elemental_wisp.geo.json
  - src/main/resources/assets/duality/textures/entity/elemental_wisp_{fire,water,ice,lightning,earth,nature,wind}.png & _glowmask.png (1024x1024)
  - src/main/resources/assets/duality/animations/entity/elemental_wisp.animation.json

Orientation: -Z = FRONT, +Z = BACK, +Y = UP.
Strict GeckoLib 4 contracts: ZERO Bedrock cubes, ZERO non-zero bone rest rotations.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import List, Sequence, Tuple

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aaa_mesh_lib import (
    ASSETS,
    ASSETS_V4,
    AAABoneMesh,
    AAAGeoModel,
    RGB,
    StudioAtlas1024,
    Vec3,
    bezier3,
    catmull_rom,
    frame_along,
    lerp,
    lerp_rgb,
    lerp_v3,
    rot_xyz,
    v_add,
    v_cross,
    v_len,
    v_norm,
    v_scale,
    v_sub,
    write_json,
)


# ===========================================================================
# Shared High-Craft Sculpting Primitives
# ===========================================================================
def add_lamellar_plate(
    bone: AAABoneMesh,
    center: Vec3,
    width: float,
    length: float,
    arch: float,
    thick: float,
    tilt: Tuple[float, float, float],
    mat: str,
    rows: int = 8,
    cols: int = 7,
    tip_sharpness: float = 1.4,
    keel: float = 0.35,
):
    """Curved, beveled, gothic-pointed armor plate (pauldrons, greaves, knee spurs, dorsal chevrons)."""
    fg, bg = [], []
    for r in range(rows):
        vf = r / (rows - 1)
        # Base wide at vf=0, swells slightly at vf=0.28, tapers sharply to a point at vf=1
        if vf < 0.25:
            wf = 0.72 + 0.28 * (vf / 0.25)
        else:
            wf = max(0.03, (1.0 - (vf - 0.25) / 0.75) ** (1.0 / tip_sharpness))
        hw = width * 0.5 * wf
        y_local = -vf * length
        # Slight outward flare along length
        z_curve = math.sin(vf * math.pi * 0.85) * arch * 0.45 - (vf ** 1.6) * arch * 0.35
        fr, br = [], []
        for c in range(cols):
            uf = c / (cols - 1)
            sn = uf * 2.0 - 1.0  # -1..+1
            x_local = sn * hw
            cross_arch = (1.0 - sn * sn) * arch
            ridge = (1.0 - abs(sn)) * keel * (1.0 - 0.4 * vf)
            pt_f = rot_xyz((center[0] + x_local, center[1] + y_local, center[2] - (z_curve + cross_arch + ridge)),
                           tilt[0], tilt[1], tilt[2], center)
            pt_b = rot_xyz((center[0] + x_local, center[1] + y_local, center[2] - (z_curve + cross_arch - thick * (1.0 - 0.5 * vf))),
                           tilt[0], tilt[1], tilt[2], center)
            fr.append(pt_f)
            br.append(pt_b)
        fg.append(fr)
        bg.append(br)
    bone._add_grid(fg, mat, closed_u=False, double_sided=False)
    bone._add_grid(bg, mat, closed_u=False, double_sided=False)
    # Stitch side edges cleanly
    for side_col in (0, cols - 1):
        for i in range(rows - 1):
            bone.add_quad(
                fg[i][side_col], bg[i][side_col], bg[i + 1][side_col], fg[i + 1][side_col],
                mat, (0.04, i / (rows - 1)), (0.12, i / (rows - 1)),
                (0.12, (i + 1) / (rows - 1)), (0.04, (i + 1) / (rows - 1)),
            )


def add_ribbed_horn(
    bone: AAABoneMesh,
    ctrl: Sequence[Vec3],
    radii: Sequence[float],
    mat: str,
    segs: int = 12,
    samples: int = 6,
    rib_count: int = 15,
    rib_amp: float = 0.13,
):
    """Curved anatomical demon horn with transverse bone/obsidian growth ridges."""
    pts = catmull_rom(ctrl, samples)
    n = len(pts)
    rings = []
    for i, p in enumerate(pts):
        t = i / max(1, n - 1)
        pos_f = t * (len(radii) - 1)
        idx = min(len(radii) - 2, int(pos_f))
        r_base = lerp(radii[idx], radii[idx + 1], pos_f - idx)
        # Ridges strongest in base-to-mid 78%, smooth razor tip
        ridge = 1.0 + rib_amp * math.sin(t * rib_count * 2.0 * math.pi) * max(0.0, 1.0 - max(0.0, (t - 0.68) / 0.32))
        r = max(0.04, r_base * ridge)
        tan = v_sub(pts[1], p) if i == 0 else (v_sub(p, pts[i - 1]) if i == n - 1 else v_sub(pts[i + 1], pts[i - 1]))
        u_dir, v_dir, _ = frame_along(tan, (0, 0, 1))
        ring = []
        for s in range(segs):
            a = 2.0 * math.pi * s / segs
            # Slightly oval & keeled front-to-back cross section
            oval_u = 1.0 + 0.12 * math.cos(2.0 * a)
            pt = v_add(p, v_add(v_scale(u_dir, math.cos(a) * r * oval_u), v_scale(v_dir, math.sin(a) * r * 0.92)))
            ring.append(pt)
        rings.append(ring)
    bone._add_grid(rings, mat, cap_start=True, cap_end=True)


def add_tattered_cloak_ribbon(
    bone: AAABoneMesh,
    root: Vec3,
    tip: Vec3,
    mid_bow: Vec3,
    base_hw: float,
    mat: str,
    rows: int = 16,
    cols: int = 7,
    seed: int = 1,
    thick: float = 0.22,
):
    """Frayed, jagged shadow-cloak ribbon tapering cleanly to a razor point."""
    mid = v_add(lerp_v3(root, tip, 0.45), mid_bow)
    front_g, back_g = [], []
    for i in range(rows):
        t = i / (rows - 1)
        c = bezier3(root, lerp_v3(root, mid, 0.78), lerp_v3(mid, tip, 0.48), tip, t)
        # Jagged ragged side profile that tapers to a sharp point at t=1
        fray_l = 1.0 - 0.24 * max(0.0, math.sin(t * 17.0 + seed * 2.1)) * (t ** 0.7)
        fray_r = 1.0 - 0.24 * max(0.0, math.cos(t * 19.0 + seed * 3.7)) * (t ** 0.7)
        taper = (1.0 - t ** 1.35) * (0.85 + 0.28 * math.sin(t * math.pi))
        hw = max(0.04, base_hw * taper)
        # Subtle billowing wind wave
        wave_z = math.sin(t * math.pi * 2.2 + seed) * 0.65 * t
        fr, br = [], []
        for j in range(cols):
            uf = j / (cols - 1)
            sn = uf * 2.0 - 1.0
            hw_side = hw * (fray_l if sn < 0 else fray_r)
            x = c[0] + sn * hw_side
            pleat = math.sin(uf * math.pi * 3.0 + seed * 0.5) * 0.28 * (0.3 + 0.7 * t) * (1.0 - t * 0.5)
            arch = (1.0 - sn * sn) * 0.42 * (1.0 - 0.6 * t)
            zf = c[2] + wave_z + arch + pleat
            fr.append((x, c[1], zf))
            br.append((x, c[1], zf - thick * (1.0 - 0.6 * t)))
        front_g.append(fr)
        back_g.append(br)
    bone._add_grid(front_g, mat, closed_u=False, double_sided=False, out_override=(0, 0, 1))
    bone._add_grid(back_g, mat, closed_u=False, double_sided=False, out_override=(0, 0, -1))
    for side_col, out_x in ((0, -1.0), (cols - 1, 1.0)):
        for i in range(rows - 1):
            bone.add_quad(
                front_g[i][side_col], back_g[i][side_col], back_g[i + 1][side_col], front_g[i + 1][side_col],
                mat, (0.03, i / (rows - 1)), (0.08, i / (rows - 1)),
                (0.08, (i + 1) / (rows - 1)), (0.03, (i + 1) / (rows - 1)), (out_x, 0, 0),
            )


def add_sinew_tile(atlas: StudioAtlas1024, name: str):
    """Dark striated purple-charcoal muscle/tendon fibers for gaunt shadow anatomy."""
    x, y = atlas._grid()
    fibers = 0.42 + 0.26 * np.sin(x * math.pi * 18.0 + 1.4 * np.sin(y * math.pi * 4.0))
    depth = 0.74 + 0.26 * np.sin(y * math.pi)
    micro = 0.04 * np.sin(y * 90.0 + x * 24.0)
    tile = atlas._ramp((16, 12, 24), (44, 32, 56), (82, 64, 96), (fibers + micro) * depth)
    atlas.add_custom_tile(name, tile)


def add_dark_bone_tile(atlas: StudioAtlas1024, name: str):
    """Aged obsidian-ash skull bone & ribbed horn material with crisp cool-silver highlights."""
    x, y = atlas._grid()
    grain = 0.48 + 0.24 * np.sin(y * math.pi * 14.0 + 0.6 * np.sin(x * 16.0))
    ao = 0.76 + 0.24 * np.sin(x * math.pi)
    scratches = 0.04 * np.sin(x * 110.0 + y * 14.0) + 0.025 * np.cos(y * 42.0 - x * 22.0)
    tile = atlas._ramp((34, 32, 46), (112, 108, 128), (206, 200, 222), (grain + scratches) * ao)
    atlas.add_custom_tile(name, tile)


def add_wisp_tail_tile(atlas: StudioAtlas1024, name: str, dk: RGB, md: RGB, hi: RGB):
    """Luminous flowing elemental energy ribbon texture for the wisp's 3-strand tail."""
    x, y = atlas._grid()
    wisps = 0.14 * np.sin(x * math.pi * 6.0 + y * 10.0) + 0.08 * np.cos(x * math.pi * 12.0 - y * 16.0)
    # Bright near root (y=0), rich saturated mid, glowing tip fade
    t = np.clip((1.0 - y * 0.72) + wisps + 0.18 * (1.0 - np.abs(x - 0.5) * 2.0), 0.0, 1.0)
    tile = atlas._ramp(dk, md, hi, t)
    gt = np.zeros_like(tile)
    g_str = np.clip((1.0 - y * 0.58) * (0.55 + 0.45 * (1.0 - np.abs(x - 0.5) * 2.0)), 0.0, 1.0)
    gt[:, :, :3] = hi
    gt[:, :, 3] = np.clip(g_str * 195.0, 0, 255).astype(np.uint8)
    atlas.add_custom_tile(name, tile, gt)


# ===========================================================================
# 1. UMBRAL STALKER — AAA Sculpted Shadow-Assassin (~11,500–13,500 tris, 23 bones)
# ===========================================================================
def build_umbral_stalker(geo_only: bool = False):
    print("\n=== Building UMBRAL STALKER ===")
    at = StudioAtlas1024()
    at.add_metal("obsidian", (20, 18, 30), (62, 58, 80), (144, 138, 168), scratched=True)
    at.add_metal("obsidian_dark", (12, 10, 20), (36, 32, 48), (94, 88, 114), scratched=True)
    add_dark_bone_tile(at, "dark_bone")
    add_sinew_tile(at, "sinew")
    at.add_fabric("cloak", (16, 16, 28), (44, 44, 68), (86, 86, 118))
    at.add_metal(
        "void_blade",
        (24, 20, 38),
        (82, 74, 108),
        (216, 206, 242),
        glow_edge=(216, 148, 255),
        fuller=True,
        scratched=True,
    )
    at.add_crystal("void_heart", (72, 18, 148), (168, 66, 255), (252, 224, 255), glow_amt=235)
    at.add_glow_slit("eyes", (236, 146, 255))

    gm = AAAGeoModel("geometry.umbral_stalker", 3.6, 4.2, 1.35, at)

    # -----------------------------------------------------------------------
    # PELVIS & GROIN ARMOR (root)
    # -----------------------------------------------------------------------
    pelvis = gm.bone("pelvis", (0.0, 16.5, 0.0), parent=None)
    pelvis.lathe(
        [(14.4, 1.8), (15.6, 3.1), (17.2, 3.6), (18.4, 3.1)],
        14, "sinew", sx=1.18, sz=0.78,
    )
    # V-shaped obsidian codpiece / pelvic armor front & back
    add_lamellar_plate(pelvis, (0.0, 18.2, -2.5), 4.6, 4.6, 1.15, 0.55, (10, 0, 0), "obsidian", rows=5, cols=5, keel=0.55)
    add_lamellar_plate(pelvis, (0.0, 18.2, 2.3), 4.4, 4.2, 0.95, 0.50, (-12, 180, 0), "obsidian", rows=5, cols=5, keel=0.45)
    # Hip flange plates (symmetric rx + mirrored ry, rz=0)
    for side in (-1.0, 1.0):
        add_lamellar_plate(
            pelvis, (side * 3.4, 18.0, -0.4), 3.0, 3.8, 0.75, 0.45,
            (18, -side * 74, 0), "obsidian", rows=4, cols=4, keel=0.35,
        )

    # -----------------------------------------------------------------------
    # SPINE (gaunt sinewy waist + overlapping dorsal spine chevrons)
    # -----------------------------------------------------------------------
    spine = gm.bone("spine", (0.0, 18.4, 0.2), parent="pelvis")
    spine.lathe(
        [(18.0, 2.95), (19.6, 2.65), (21.2, 2.85), (22.6, 3.25)],
        10, "sinew", sx=1.12, sz=0.76, tilt=(6, 0, 0),
    )
    # Central dorsal vertebral column + 4 sharp overlapping obsidian spine chevrons (visible in back view!)
    spine.spline_tube([(0.0, 17.8, 2.2), (0.0, 20.4, 2.5), (0.0, 23.0, 2.3)], [0.85, 0.78, 0.85], 6, "obsidian_dark", samples=1)
    for k, (cy, cz) in enumerate([(18.8, 2.4), (20.2, 2.55), (21.6, 2.5), (22.9, 2.35)]):
        add_lamellar_plate(
            spine, (0.0, cy + 0.9, cz + 0.3), 3.8 - k * 0.12, 2.1, 0.65, 0.38,
            (-16, 180, 0), "obsidian", rows=3, cols=4, tip_sharpness=1.8, keel=0.45,
        )

    # -----------------------------------------------------------------------
    # CHEST (anatomical 6-rib thoracic cage + glowing vertical violet sternum fissure!)
    # -----------------------------------------------------------------------
    chest = gm.bone("chest", (0.0, 22.5, -0.2), parent="spine")
    # Inner gaunt dark thoracic core (recessed behind ribs so ribs read with real 3D depth!)
    chest.lathe(
        [(22.0, 2.9), (24.0, 3.7), (26.2, 4.1), (27.8, 3.4)],
        10, "sinew", sx=1.16, sz=0.74, tilt=(9, 0, 0),
    )
    # 4 upper dorsal spine armor chevrons along upper back
    for k, (cy, cz) in enumerate([(24.1, 2.45), (25.4, 2.55), (26.7, 2.35), (27.8, 1.95)]):
        add_lamellar_plate(
            chest, (0.0, cy + 0.8, cz + 0.35), 4.4 + k * 0.18, 2.2, 0.72, 0.40,
            (-14, 180, 0), "obsidian", rows=3, cols=4, tip_sharpness=1.8, keel=0.48,
        )
    # 6 PAIRS of individually sculpted curved obsidian/dark-bone thoracic ribs wrapping to the sternum!
    rib_specs = [
        # (y_back, y_front, width_x, front_z, rad_base, rad_tip)
        (27.2, 26.8, 4.9, -3.5, 0.46, 0.28),
        (26.1, 25.6, 5.2, -3.7, 0.48, 0.28),
        (25.0, 24.5, 5.1, -3.7, 0.46, 0.26),
        (23.9, 23.4, 4.8, -3.5, 0.44, 0.24),
        (22.9, 22.4, 4.3, -3.1, 0.40, 0.22),
        (21.9, 21.5, 3.7, -2.7, 0.36, 0.20),
    ]
    for side in (-1.0, 1.0):
        for yb, yf, wx, fz, rb, rt in rib_specs:
            pts = [
                (side * 0.9, yb, 2.35),
                (side * (wx * 0.78), (yb + yf) * 0.5 + 0.25, 1.15),
                (side * wx, (yb + yf) * 0.5, -1.25),
                (side * (wx * 0.62), yf - 0.15, fz + 0.35),
                (side * 1.18, yf - 0.25, fz),
            ]
            chest.spline_tube(pts, [rb, rb * 0.95, rb * 0.88, rt * 1.1, rt], 4, "obsidian", samples=1)
    # Sternum obsidian frame flanking the abyssal crystal fissure
    for side in (-1.0, 1.0):
        chest.spline_tube(
            [(side * 0.95, 27.1, -3.35), (side * 1.35, 24.6, -3.85), (side * 0.75, 21.9, -3.0)],
            [0.36, 0.42, 0.30], 8, "obsidian_dark", samples=3,
        )
    # Blazing vertical diamond-fissure violet abyssal crystal in sternum!
    chest.gem((0.0, 24.6, -3.72), 1.05, 2.65, 0.68, 8, "void_heart", tilt=(10, 0, 0))
    chest.gem((0.0, 24.6, -3.95), 0.52, 1.75, 0.42, 8, "eyes", tilt=(10, 0, 0))

    # -----------------------------------------------------------------------
    # COLLAR / MANTLE (draped dark-indigo tattered shadow cowl)
    # -----------------------------------------------------------------------
    collar = gm.bone("collar", (0.0, 27.6, -0.6), parent="chest")
    # Heavy draped mantle cowl wrapping shoulders & upper back
    collar.lathe(
        [(26.8, 5.2), (27.8, 4.9), (28.9, 4.2), (29.8, 3.2)],
        18, "cloak", center=(0.0, 0.0, -0.3), sx=1.18, sz=0.92,
        pleat_amp=0.075, pleat_freq=8, tilt=(8, 0, 0),
    )
    # Sculpted cowl scarf folds around front throat
    collar.spline_tube(
        [(-4.2, 27.8, 0.6), (-3.2, 27.4, -2.6), (0.0, 26.8, -3.6), (3.2, 27.4, -2.6), (4.2, 27.8, 0.6)],
        [0.95, 1.10, 1.15, 1.10, 0.95], 10, "cloak", samples=4,
    )
    collar.spline_tube(
        [(-4.8, 28.4, 1.6), (-2.6, 28.8, 3.1), (0.0, 29.0, 3.5), (2.6, 28.8, 3.1), (4.8, 28.4, 1.6)],
        [0.85, 1.05, 1.15, 1.05, 0.85], 10, "cloak", samples=4,
    )

    # -----------------------------------------------------------------------
    # NECK, HEAD (hood + sculpted skull mask + ribbed S-curved horns) & JAW_MASK
    # -----------------------------------------------------------------------
    neck = gm.bone("neck", (0.0, 28.6, -1.2), parent="collar")
    neck.lathe([(28.2, 1.75), (29.6, 1.55), (30.8, 1.65)], 12, "sinew", center=(0.0, 0.0, -1.2), sz=0.92)

    head = gm.bone("head", (0.0, 30.4, -1.6), parent="neck")
    # 1. Deep pointed tattered shadow hood wrapping tightly around the skull (gothic pointed arch opening!)
    hood_rings = []
    hood_stations = [
        # (y, z_center, rx, rz, open_half_angle_deg)
        (28.0, -1.1, 3.55, 3.45, 58),
        (29.7, -1.2, 3.85, 3.85, 54),
        (31.5, -1.3, 3.95, 4.15, 50),
        (33.3, -1.1, 3.60, 4.15, 40),
        (34.9, -0.6, 2.55, 3.55, 22),
        (36.0,  0.3, 1.30, 2.35,  8),
        (36.8,  1.3, 0.32, 0.80,  0),
    ]
    n_arc = 11
    for idx, (hy, hz, rx, rz, open_deg) in enumerate(hood_stations):
        t = idx / (len(hood_stations) - 1)
        a_start = math.radians(-90.0 + open_deg)
        a_end = math.radians(270.0 - open_deg)
        ring = []
        for j in range(n_arc):
            uf = j / (n_arc - 1)
            a = lerp(a_start, a_end, uf)
            crease = 1.0 + 0.05 * math.sin(uf * math.pi * 6.0 + idx * 0.5) * (1.0 - t * 0.5)
            overhang_z = -0.65 * math.sin(t * math.pi) if (uf < 0.14 or uf > 0.86) else 0.0
            px = math.cos(a) * rx * crease
            pz = hz + math.sin(a) * rz * crease + overhang_z
            py = hy + (0.45 if (idx == 4 and (uf < 0.16 or uf > 0.84)) else 0.0)
            ring.append((px, py, pz))
        hood_rings.append(ring)
    head._add_grid(hood_rings, "cloak", closed_u=False, double_sided=True)
    # Sharp gothic pointed-arch front hood rim framing the skull mask cleanly
    rim_pts = [
        (-2.5, 28.1, -3.4),
        (-3.4, 30.8, -3.9),
        (-2.6, 33.4, -4.3),
        ( 0.0, 35.1, -4.7),
        ( 2.6, 33.4, -4.3),
        ( 3.4, 30.8, -3.9),
        ( 2.5, 28.1, -3.4),
    ]
    head.spline_tube(rim_pts, [0.42, 0.52, 0.54, 0.52, 0.54, 0.52, 0.42], 6, "cloak", samples=2)

    # 2. Angular Dark-Bone / Obsidian Skull Mask prominently framed inside the hood!
    head.lathe(
        [(30.0, 2.05), (31.4, 2.65), (32.8, 2.75), (34.0, 2.20), (34.6, 1.10)],
        10, "dark_bone", center=(0.0, 0.0, -2.35), sx=0.98, sz=1.08, keel_z=0.38,
    )
    # Deep recessed obsidian eye-socket band
    head.lathe(
        [(30.8, 1.95), (31.8, 2.35), (32.5, 1.95)],
        8, "obsidian_dark", center=(0.0, 0.0, -2.85), sx=1.04, sz=0.72,
    )
    # Sharp inward-sloping angular brow ridges + sculpted zygomatic cheekbones + blazing violet eye-slits!
    for side in (-1.0, 1.0):
        head.spline_tube(
            [(0.0, 32.05, -4.85), (side * 1.15, 32.58, -4.62), (side * 2.30, 32.85, -3.85), (side * 2.58, 31.80, -3.05)],
            [0.36, 0.46, 0.48, 0.36], 5, "dark_bone", samples=2,
        )
        head.spline_tube(
            [(side * 0.72, 30.95, -4.62), (side * 1.92, 31.18, -4.22), (side * 2.38, 30.35, -3.28), (side * 1.62, 29.50, -3.65)],
            [0.34, 0.46, 0.38, 0.28], 5, "dark_bone", samples=2,
        )
        # Blazing angled violet eye-slits seated cleanly forward so they pierce dark hood shadows!
        head.gem((side * 1.18, 31.82, -4.82), 0.90, 0.34, 0.38, 6, "eyes", tilt=(6, -side * 16, -side * 22))
    # Sharp sculpted nasal bridge & dark recessed nasal cavity
    head.spline_tube([(0.0, 32.25, -4.78), (0.0, 31.15, -4.92), (0.0, 30.60, -4.68)], [0.36, 0.32, 0.22], 5, "dark_bone", samples=1)
    head.gem((0.0, 30.62, -4.52), 0.36, 0.48, 0.26, 6, "obsidian_dark")

    # 3. Twin dramatic RIBBED S-curved crescent horns sweeping outward, up, and slightly forward at tips!
    for side in (-1.0, 1.0):
        horn_ctrl = [
            (side * 2.15, 33.4, -1.6),
            (side * 4.55, 35.6, -1.1),
            (side * 6.55, 38.6, -0.4),
            (side * 6.65, 41.8, -1.2),
            (side * 4.85, 44.6, -2.6),
        ]
        add_ribbed_horn(head, horn_ctrl, [1.18, 0.96, 0.72, 0.44, 0.10], "dark_bone", segs=6, samples=2, rib_count=10, rib_amp=0.12)

    # 4. Articulated elongated Skull Jaw Mask with vertical fang/jaw slits
    jaw = gm.bone("jaw_mask", (0.0, 29.8, -3.2), parent="head")
    for side in (-1.0, 1.0):
        jaw.spline_tube(
            [(side * 1.58, 30.2, -3.55), (side * 1.15, 28.9, -4.28), (side * 0.24, 27.6, -4.55)],
            [0.36, 0.38, 0.28], 5, "dark_bone", samples=2,
        )
    jaw.gem((0.0, 29.3, -4.02), 0.92, 1.15, 0.48, 6, "obsidian_dark")
    for tx, ty_top, ln in [(-0.74, 30.35, 0.92), (-0.37, 30.45, 1.12), (0.0, 30.45, 1.02), (0.37, 30.45, 1.12), (0.74, 30.35, 0.92)]:
        jaw.spline_tube(
            [(tx, ty_top, -4.55), (tx * 0.92, ty_top - ln * 0.55, -4.64), (tx * 0.85, ty_top - ln, -4.52)],
            [0.15, 0.12, 0.04], 4, "dark_bone", samples=1,
        )

    # -----------------------------------------------------------------------
    # ARMS: 3-Tiered Lamellar Pauldrons -> Sinewy Upper Arms + Elbow Spurs -> Void Mantis Scythe-Blades
    # -----------------------------------------------------------------------
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        sh = gm.bone(f"shoulder_{sfx}", (side * 5.6, 27.4, -0.4), parent="chest")
        # 3-tiered jagged obsidian lamellar shoulder pauldrons arching symmetrically OVER & OUTWARD!
        tiers = [
            # (ox, oy, oz, width, length, arch, tilt_x, tilt_y, tilt_z)
            (side * 4.6, 29.2, -0.3, 5.4, 4.6, 1.35, 62, -side * 86, 0),
            (side * 5.6, 27.8, -0.3, 5.0, 4.4, 1.25, 48, -side * 86, 0),
            (side * 6.4, 26.3, -0.3, 4.4, 3.8, 1.10, 34, -side * 86, 0),
        ]
        for ox, oy, oz, pw, pl, pa, tx, ty, tz in tiers:
            add_lamellar_plate(sh, (ox, oy, oz), pw, pl, pa, 0.40, (tx, ty, tz), "obsidian", rows=4, cols=4, tip_sharpness=1.5, keel=0.45)
        # Sharp upward-outward pauldron crown spur
        sh.feather((side * 5.0, 29.0, -0.2), (side * 8.8, 31.2, 0.4), (side * 0.5, 0.8, 0.2), 1.35, 0.34, "obsidian", segs=4)

        # Upper arm (gaunt striated sinew + rounded deltoid/elbow caps + outer obsidian bicep guard)
        ua = gm.bone(f"upper_arm_{sfx}", (side * 6.8, 25.0, -0.3), parent=f"shoulder_{sfx}")
        ua.add_rounded_cap((side * 6.4, 25.8, -0.3), 1.55, 1.55, 1.45, "sinew", segs=8, rings=4)
        ua.spline_tube(
            [(side * 6.6, 25.4, -0.3), (side * 7.6, 22.0, -0.6), (side * 8.3, 18.8, -1.1)],
            [1.48, 1.24, 1.12], 8, "sinew", samples=2,
        )
        ua.add_rounded_cap((side * 8.3, 18.8, -1.1), 1.18, 1.25, 1.18, "obsidian", segs=8, rings=4)
        add_lamellar_plate(
            ua, (side * 7.6, 24.4, -0.6), 2.4, 4.6, 0.70, 0.34,
            (14, -side * 82, 0), "obsidian", rows=4, cols=4, keel=0.35,
        )

        # Forearm + Dramatic Elbow Fin-Spur + Sleek Fullered Curved VOID MANTIS SCYTHE-BLADE!
        ba = gm.bone(f"blade_arm_{sfx}", (side * 8.3, 18.8, -1.1), parent=f"upper_arm_{sfx}")
        ba.spline_tube(
            [(side * 8.3, 19.2, -1.0), (side * 9.0, 16.4, -1.8), (side * 9.3, 13.6, -2.5)],
            [1.24, 1.05, 0.88], 8, "obsidian", samples=2,
        )
        ba.add_rounded_cap((side * 9.3, 13.8, -2.45), 0.96, 1.05, 0.96, "obsidian_dark", segs=8, rings=4)
        # Dramatic swept elbow fin-spur jutting upward-back from the elbow!
        ba.feather(
            (side * 8.6, 18.2, -0.6), (side * 10.8, 22.8, 1.2), (side * 0.5, 1.1, 0.5),
            1.35, 0.34, "obsidian", segs=3,
        )
        ba.feather(
            (side * 8.9, 16.5, -1.0), (side * 10.8, 19.4, 0.5), (side * 0.4, 0.6, 0.3),
            0.98, 0.26, "obsidian", segs=3,
        )
        # Wicked wrist recurved guard spur
        ba.feather(
            (side * 9.3, 14.0, -2.2), (side * 11.4, 15.2, -1.6), (side * 0.4, 0.5, 0.0),
            0.85, 0.24, "obsidian", segs=3,
        )
        # Sleek, dramatic crescent VOID MANTIS SCYTHE-BLADE (deep scythe curve readable from ALL angles!)
        blade_ctrl = [
            (side * 9.3, 14.0, -2.5),
            (side * 11.4, 11.2, -3.9),
            (side * 12.0,  7.2, -5.6),
            (side * 10.2,  3.2, -7.2),
            (side *  6.2,  0.4, -7.8),
        ]
        b_pts = catmull_rom(blade_ctrl, 2)
        blade_stations = []
        nb = len(b_pts)
        for i, pt in enumerate(b_pts):
            t = i / max(1, nb - 1)
            w = max(0.10, 2.28 * (math.sin(max(0.05, min(0.99, t)) ** 0.72 * math.pi) * 0.84 + (1.0 - t) * 0.34))
            th = max(0.08, 0.56 * (1.0 - t * 0.72))
            blade_stations.append((pt, w, th, (side * 0.42, 0.0, 0.91)))
        ba.airfoil_blade(blade_stations, "void_blade", spine_thick=1.0)
        ba.feather(
            (side * 9.2, 13.8, -2.6), (side * 7.6, 11.8, -3.8), (-side * 0.3, 0.3, -0.3),
            0.82, 0.22, "void_blade", segs=3,
        )

    # -----------------------------------------------------------------------
    # ARTICULATED SINEWY DIGITIGRADE LEGS + SMOOTH JOINT CAPS + GROUNDED 3-CLAW TALON FEET
    # -----------------------------------------------------------------------
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        # Thigh (muscular hip -> forward-angled sculpted knee with generous overlapping joint balls)
        th = gm.bone(f"thigh_{sfx}", (side * 3.2, 16.0, 0.0), parent="pelvis")
        th.add_rounded_cap((side * 3.1, 16.4, 0.0), 2.35, 2.55, 2.15, "sinew", segs=8, rings=4)
        th.spline_tube(
            [(side * 3.2, 16.4, 0.0), (side * 4.0, 13.4, -1.0), (side * 4.5, 10.4, -2.0)],
            [2.32, 1.92, 1.54], 8, "sinew", samples=2,
        )
        th.add_rounded_cap((side * 4.5, 10.6, -2.0), 1.62, 1.68, 1.65, "obsidian", segs=8, rings=4)
        # Sleek armored obsidian thigh plate wrapping front-outer thigh
        add_lamellar_plate(
            th, (side * 4.1, 16.4, -1.35), 3.7, 6.4, 1.12, 0.45,
            (18, -side * 28, 0), "obsidian", rows=5, cols=4, tip_sharpness=1.35, keel=0.52,
        )
        # Swept knee armor cap & sharp upward knee spur!
        add_lamellar_plate(
            th, (side * 4.5, 11.4, -3.05), 2.6, 3.0, 0.85, 0.40,
            (-16, -side * 16, 0), "obsidian", rows=4, cols=4, keel=0.45,
        )
        th.feather((side * 4.5, 11.0, -2.8), (side * 4.8, 13.6, -4.0), (side * 0.1, 0.4, -0.3), 0.92, 0.30, "obsidian", segs=3)

        # Shin (muscular digitigrade backward sweep from knee -> robust hock/ankle + rear hock spur)
        sh_b = gm.bone(f"shin_{sfx}", (side * 4.5, 10.6, -2.0), parent=f"thigh_{sfx}")
        sh_b.spline_tube(
            [(side * 4.5, 10.8, -2.0), (side * 4.4, 7.6, 0.1), (side * 4.2, 4.8, 1.4)],
            [1.48, 1.24, 0.98], 8, "obsidian", samples=2,
        )
        sh_b.add_rounded_cap((side * 4.2, 4.8, 1.4), 1.02, 1.08, 1.05, "obsidian", segs=8, rings=4)
        # Sculpted shin greave ridge
        add_lamellar_plate(
            sh_b, (side * 4.4, 9.8, -1.2), 2.3, 5.2, 0.72, 0.35,
            (-32, -side * 18, 0), "obsidian", rows=4, cols=4, keel=0.40,
        )
        # Sharp backward-pointing hock/dewclaw spur!
        sh_b.feather((side * 4.2, 5.2, 1.4), (side * 4.4, 7.2, 3.6), (0, 0.3, 0.5), 0.78, 0.28, "obsidian", segs=3)

        # Foot (hock -> muscular metatarsus -> grounded 3-clawed obsidian talon foot planted at y=0!)
        ft = gm.bone(f"foot_{sfx}", (side * 4.2, 4.8, 1.4), parent=f"shin_{sfx}")
        ft.spline_tube(
            [(side * 4.2, 4.9, 1.4), (side * 4.2, 2.5, 0.35), (side * 4.2, 0.85, -0.75)],
            [0.98, 0.86, 1.12], 8, "obsidian", samples=2,
        )
        ft.add_rounded_cap((side * 4.2, 0.85, -0.75), 1.18, 0.78, 1.25, "obsidian_dark", segs=8, rings=4)
        # 3 articulated splayed forward obsidian talons planted solidly on ground plane
        talon_specs = [
            (-1.35, -3.65, 0.66),
            ( 0.00, -4.35, 0.76),
            ( 1.35, -3.65, 0.66),
        ]
        for dx, dz, tw in talon_specs:
            ft.spline_tube(
                [
                    (side * 4.2 + dx * 0.22, 0.95, -0.65),
                    (side * 4.2 + dx * 0.72, 0.52, dz * 0.62),
                    (side * 4.2 + dx, 0.08, dz),
                ],
                [tw * 0.82, tw * 0.58, 0.10], 5, "obsidian", samples=2,
            )
        # Rear heel talon planted on ground
        ft.spline_tube(
            [(side * 4.2, 0.95, 0.2), (side * 4.2, 0.45, 1.4), (side * 4.2, 0.08, 2.35)],
            [0.58, 0.40, 0.10], 5, "obsidian", samples=1,
        )

    # -----------------------------------------------------------------------
    # 4 FRAYED, JAGGED TATTERED SHADOW-CLOAK RIBBONS (split cleanly to showcase dorsal spine!)
    # -----------------------------------------------------------------------
    ribbon_specs = [
        # (name, pivot, root, tip, mid_bow, hw, seed)
        ("tendril_0", (-3.8, 27.4, 2.2), (-3.8, 27.6, 2.2), (-8.4, 8.2, 7.2), (-2.2, -1.8, 2.8), 2.15, 1),
        ("tendril_1", (-2.2, 27.4, 2.6), (-2.2, 27.6, 2.6), (-4.2, 5.2, 6.2), (-1.4, -2.2, 2.4), 2.05, 2),
        ("tendril_2", ( 2.2, 27.4, 2.6), ( 2.2, 27.6, 2.6), ( 4.2, 5.2, 6.2), ( 1.4, -2.2, 2.4), 2.05, 3),
        ("tendril_3", ( 3.8, 27.4, 2.2), ( 3.8, 27.6, 2.2), ( 8.4, 8.2, 7.2), ( 2.2, -1.8, 2.8), 2.15, 4),
    ]
    for name, piv, root, tip, bow, hw, seed in ribbon_specs:
        td = gm.bone(name, piv, parent="collar")
        add_tattered_cloak_ribbon(td, root, tip, bow, hw, "cloak", rows=9, cols=4, seed=seed, thick=0.22)

    gm.save(ASSETS_V4 / "geo/entity/umbral_stalker.geo.json")
    if geo_only:
        return
    at.save(ASSETS / "textures/entity/umbral_stalker.png", ASSETS / "textures/entity/umbral_stalker_glowmask.png")

    # -----------------------------------------------------------------------
    # UMBRAL STALKER ANIMATIONS: idle, walk, slash, blink_strike
    # -----------------------------------------------------------------------
    stalker_anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.4,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, 0, 0], "1.2": [0, -0.5, 0], "2.4": [0, 0, 0]}},
                    "spine": {"rotation": {"0.0": [6, 0, 0], "1.2": [10, 0, 0], "2.4": [6, 0, 0]}},
                    "chest": {"rotation": {"0.0": [4, 0, 0], "1.2": [8, 0, 0], "2.4": [4, 0, 0]}},
                    "head": {"rotation": {"0.0": [-6, 0, 0], "1.2": [-10, 4, 0], "2.4": [-6, 0, 0]}},
                    "jaw_mask": {"rotation": {"0.0": [0, 0, 0], "1.2": [6, 0, 0], "2.4": [0, 0, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [4, 0, 6], "1.2": [10, 0, 10], "2.4": [4, 0, 6]}},
                    "upper_arm_r": {"rotation": {"0.0": [4, 0, -6], "1.2": [10, 0, -10], "2.4": [4, 0, -6]}},
                    "blade_arm_l": {"rotation": {"0.0": [-10, 0, -4], "1.2": [-16, 4, -6], "2.4": [-10, 0, -4]}},
                    "blade_arm_r": {"rotation": {"0.0": [-10, 0, 4], "1.2": [-16, -4, 6], "2.4": [-10, 0, 4]}},
                    "tendril_0": {"rotation": {"0.0": [4, 0, -4], "1.2": [16, 0, -10], "2.4": [4, 0, -4]}},
                    "tendril_1": {"rotation": {"0.0": [8, 0, -2], "1.2": [2, 0, 2], "2.4": [8, 0, -2]}},
                    "tendril_2": {"rotation": {"0.0": [2, 0, 2], "1.2": [14, 0, -2], "2.4": [2, 0, 2]}},
                    "tendril_3": {"rotation": {"0.0": [4, 0, 4], "1.2": [16, 0, 10], "2.4": [4, 0, 4]}},
                },
            },
            "walk": {
                "loop": True,
                "animation_length": 0.9,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, 0.4, 0], "0.225": [0, -0.6, 0], "0.45": [0, 0.4, 0], "0.675": [0, -0.6, 0], "0.9": [0, 0.4, 0]}},
                    "spine": {"rotation": {"0.0": [12, 6, 0], "0.45": [12, -6, 0], "0.9": [12, 6, 0]}},
                    "chest": {"rotation": {"0.0": [6, 8, 0], "0.45": [6, -8, 0], "0.9": [6, 8, 0]}},
                    "head": {"rotation": {"0.0": [-14, -6, 0], "0.45": [-14, 6, 0], "0.9": [-14, -6, 0]}},
                    "thigh_l": {"rotation": {"0.0": [28, 0, 0], "0.45": [-26, 0, 0], "0.9": [28, 0, 0]}},
                    "shin_l": {"rotation": {"0.0": [-14, 0, 0], "0.225": [22, 0, 0], "0.45": [12, 0, 0], "0.9": [-14, 0, 0]}},
                    "foot_l": {"rotation": {"0.0": [-10, 0, 0], "0.45": [14, 0, 0], "0.9": [-10, 0, 0]}},
                    "thigh_r": {"rotation": {"0.0": [-26, 0, 0], "0.45": [28, 0, 0], "0.9": [-26, 0, 0]}},
                    "shin_r": {"rotation": {"0.0": [12, 0, 0], "0.675": [22, 0, 0], "0.45": [-14, 0, 0], "0.9": [12, 0, 0]}},
                    "foot_r": {"rotation": {"0.0": [14, 0, 0], "0.45": [-10, 0, 0], "0.9": [14, 0, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [-22, 0, 8], "0.45": [20, 0, 8], "0.9": [-22, 0, 8]}},
                    "upper_arm_r": {"rotation": {"0.0": [20, 0, -8], "0.45": [-22, 0, -8], "0.9": [20, 0, -8]}},
                    "blade_arm_l": {"rotation": {"0.0": [-18, 0, 0], "0.45": [-6, 0, 0], "0.9": [-18, 0, 0]}},
                    "blade_arm_r": {"rotation": {"0.0": [-6, 0, 0], "0.45": [-18, 0, 0], "0.9": [-6, 0, 0]}},
                    "tendril_0": {"rotation": {"0.0": [22, 0, -8], "0.45": [30, 0, -12], "0.9": [22, 0, -8]}},
                    "tendril_1": {"rotation": {"0.0": [26, 0, -2], "0.45": [18, 0, 4], "0.9": [26, 0, -2]}},
                    "tendril_2": {"rotation": {"0.0": [18, 0, 4], "0.45": [26, 0, -2], "0.9": [18, 0, 4]}},
                    "tendril_3": {"rotation": {"0.0": [22, 0, 8], "0.45": [30, 0, 12], "0.9": [22, 0, 8]}},
                },
            },
            "slash": {
                "animation_length": 0.55,
                "bones": {
                    "spine": {"rotation": {"0.0": [8, 0, 0], "0.18": [-8, 18, 0], "0.34": [22, -22, 0], "0.55": [8, 0, 0]}},
                    "chest": {"rotation": {"0.0": [4, 0, 0], "0.18": [-10, 20, 0], "0.34": [18, -24, 0], "0.55": [4, 0, 0]}},
                    "jaw_mask": {"rotation": {"0.0": [0, 0, 0], "0.2": [18, 0, 0], "0.4": [10, 0, 0], "0.55": [0, 0, 0]}},
                    "shoulder_l": {"rotation": {"0.0": [0, 0, 0], "0.18": [-20, 14, 18], "0.34": [14, -18, -8], "0.55": [0, 0, 0]}},
                    "shoulder_r": {"rotation": {"0.0": [0, 0, 0], "0.18": [-20, -14, -18], "0.34": [14, 18, 8], "0.55": [0, 0, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [0, 0, 6], "0.18": [-98, 28, 18], "0.34": [38, -32, -10], "0.55": [0, 0, 6]}},
                    "upper_arm_r": {"rotation": {"0.0": [0, 0, -6], "0.18": [-98, -28, -18], "0.34": [38, 32, 10], "0.55": [0, 0, -6]}},
                    "blade_arm_l": {"rotation": {"0.0": [-10, 0, 0], "0.18": [-38, 16, 12], "0.34": [26, -24, -16], "0.55": [-10, 0, 0]}},
                    "blade_arm_r": {"rotation": {"0.0": [-10, 0, 0], "0.18": [-38, -16, -12], "0.34": [26, 24, 16], "0.55": [-10, 0, 0]}},
                    "tendril_0": {"rotation": {"0.0": [6, 0, -4], "0.22": [34, 0, -18], "0.55": [6, 0, -4]}},
                    "tendril_3": {"rotation": {"0.0": [6, 0, 4], "0.22": [34, 0, 18], "0.55": [6, 0, 4]}},
                },
            },
            "blink_strike": {
                "animation_length": 0.7,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, 0, 0], "0.16": [0, -2.4, 2.0], "0.36": [0, 1.2, -4.2], "0.7": [0, 0, 0]}},
                    "spine": {"rotation": {"0.0": [8, 0, 0], "0.16": [28, 0, 0], "0.36": [-12, 0, 0], "0.52": [24, 0, 0], "0.7": [8, 0, 0]}},
                    "head": {"rotation": {"0.0": [-8, 0, 0], "0.16": [-24, 0, 0], "0.36": [6, 0, 0], "0.7": [-8, 0, 0]}},
                    "jaw_mask": {"rotation": {"0.0": [0, 0, 0], "0.32": [22, 0, 0], "0.7": [0, 0, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [0, 0, 8], "0.16": [48, -22, 34], "0.36": [-118, 42, 16], "0.52": [42, -38, -14], "0.7": [0, 0, 8]}},
                    "upper_arm_r": {"rotation": {"0.0": [0, 0, -8], "0.16": [48, 22, -34], "0.36": [-118, -42, -16], "0.52": [42, 38, 14], "0.7": [0, 0, -8]}},
                    "blade_arm_l": {"rotation": {"0.0": [-10, 0, 0], "0.16": [12, 0, 22], "0.36": [-36, 20, 0], "0.52": [24, -26, -12], "0.7": [-10, 0, 0]}},
                    "blade_arm_r": {"rotation": {"0.0": [-10, 0, 0], "0.16": [12, 0, -22], "0.36": [-36, -20, 0], "0.52": [24, 26, 12], "0.7": [-10, 0, 0]}},
                    "thigh_l": {"rotation": {"0.0": [0, 0, 0], "0.16": [-32, 0, 0], "0.36": [22, 0, 0], "0.7": [0, 0, 0]}},
                    "thigh_r": {"rotation": {"0.0": [0, 0, 0], "0.16": [-32, 0, 0], "0.36": [22, 0, 0], "0.7": [0, 0, 0]}},
                    "tendril_0": {"rotation": {"0.0": [8, 0, -4], "0.36": [48, 0, -22], "0.7": [8, 0, -4]}},
                    "tendril_1": {"rotation": {"0.0": [8, 0, -2], "0.36": [44, 0, -8], "0.7": [8, 0, -2]}},
                    "tendril_2": {"rotation": {"0.0": [8, 0, 2], "0.36": [44, 0, 8], "0.7": [8, 0, 2]}},
                    "tendril_3": {"rotation": {"0.0": [8, 0, 4], "0.36": [48, 0, 22], "0.7": [8, 0, 4]}},
                },
            },
        },
    }
    write_json(ASSETS / "animations/entity/umbral_stalker.animation.json", stalker_anim)
    print(f"  anim umbral_stalker.animation.json: clips={list(stalker_anim['animations'].keys())}")


# ===========================================================================
# 2. ELEMENTAL WISP — AAA Sculpted Jewel Fairy Spirit (~5,200 tris, 11 bones, 7 biomes)
# ===========================================================================
def add_fairy_wing(
    bone: AAABoneMesh,
    side: float,
    root: Vec3,
    tip: Vec3,
    upper_ctrl: Vec3,
    lower_ctrl: Vec3,
    wing_mat: str,
    gold_mat: str,
    rows: int = 13,
    cols: int = 8,
    camber: float = 0.72,
    thick: float = 0.16,
):
    """Double-curved, scalloped fairy/moth crystal wing with sculpted antique-gold leading vein & inner ribs."""
    # Parametric wing surface: u in [0,1] from root to tip, v in [0,1] from leading edge to trailing edge
    lead_ctrl = [root, lerp_v3(root, upper_ctrl, 0.55), upper_ctrl, tip]
    trail_ctrl = [
        (root[0], root[1] - 0.85, root[2] + 0.35),
        lower_ctrl,
        lerp_v3(lower_ctrl, tip, 0.58),
        tip,
    ]
    fg, bg = [], []
    lead_pts = []
    for i in range(rows):
        u = i / (rows - 1)
        p_lead = bezier3(*lead_ctrl, u)
        p_trail_base = bezier3(*trail_ctrl, u)
        # Graceful scalloped lobes along trailing edge (3 delicate lobes)
        scallop = 1.0 + 0.10 * math.sin(u * math.pi * 3.0) * math.sin(u * math.pi)
        p_trail = lerp_v3(p_lead, p_trail_base, scallop)
        lead_pts.append(p_lead)
        fr, br = [], []
        for j in range(cols):
            v = j / (cols - 1)
            p = lerp_v3(p_lead, p_trail, v)
            # Double-curved airfoil camber bowing softly toward -Z/front and sweeping back at tips
            bow_z = -math.sin(v * math.pi) * camber * math.sin(u * math.pi)
            # Delicate vein ribbing along v
            rib_z = -0.06 * abs(math.sin(v * math.pi * 3.0)) * (1.0 - 0.5 * u)
            th = thick * (1.0 - 0.55 * u) * (0.45 + 0.55 * math.sin(v * math.pi))
            fr.append((p[0], p[1], p[2] + bow_z + rib_z - th * 0.5))
            br.append((p[0], p[1], p[2] + bow_z + rib_z + th * 0.5))
        fg.append(fr)
        bg.append(br)
    bone._add_grid(fg, wing_mat, closed_u=False, double_sided=False, out_override=(0, 0, -1))
    bone._add_grid(bg, wing_mat, closed_u=False, double_sided=False, out_override=(0, 0, 1))
    # Sculpted antique-gold leading-edge frame vein
    rads = [lerp(0.24, 0.08, i / max(1, len(lead_pts) - 1)) for i in range(len(lead_pts))]
    bone.spline_tube(lead_pts, rads, 6, gold_mat, samples=1)
    # 2 delicate branching interior gold veins curving from leading edge toward trailing lobes
    for u_start, u_end in ((0.22, 0.62), (0.48, 0.85)):
        i0 = int(u_start * (rows - 1))
        i1 = int(u_end * (rows - 1))
        im = (i0 + i1) // 2
        vpts = [fg[i0][0], lerp_v3(fg[im][2], fg[im][3], 0.5), fg[i1][cols - 2]]
        bone.spline_tube(vpts, [0.13, 0.10, 0.06], 5, gold_mat, samples=2)


def build_elemental_wisp():
    print("\n=== Building ELEMENTAL WISP (7 biome variants) ===")
    # (dk, md, core_hi, wing_dk, wing_md, wing_tip, gold_dk, gold_md, gold_hi)
    variants = {
        "fire": (
            (172, 38, 12), (252, 128, 28), (255, 224, 128),
            (142, 34, 14), (242, 118, 34), (255, 222, 132),
            (92, 54, 14), (206, 152, 54), (255, 232, 148),
        ),
        "water": (
            (14, 68, 168), (48, 168, 246), (192, 246, 255),
            (18, 76, 164), (62, 178, 244), (206, 248, 255),
            (68, 78, 96), (176, 198, 218), (242, 250, 255),
        ),
        "ice": (
            (46, 116, 192), (138, 216, 252), (232, 252, 255),
            (54, 128, 196), (152, 224, 252), (240, 254, 255),
            (76, 92, 118), (188, 212, 234), (248, 252, 255),
        ),
        "lightning": (
            (92, 26, 172), (178, 88, 252), (244, 216, 255),
            (84, 28, 156), (176, 96, 250), (246, 220, 255),
            (96, 72, 24), (222, 184, 72), (255, 242, 172),
        ),
        "earth": (
            (108, 62, 18), (204, 142, 52), (252, 218, 134),
            (96, 58, 20), (192, 136, 56), (248, 214, 136),
            (78, 50, 18), (178, 132, 62), (242, 210, 134),
        ),
        "nature": (
            (20, 102, 42), (76, 208, 98), (204, 255, 178),
            (24, 108, 48), (86, 212, 108), (214, 255, 186),
            (82, 66, 22), (186, 162, 68), (246, 232, 146),
        ),
        "wind": (
            (32, 118, 116), (118, 226, 208), (224, 255, 248),
            (38, 124, 120), (132, 232, 214), (232, 255, 250),
            (78, 88, 86), (192, 214, 204), (246, 255, 248),
        ),
    }

    geo_saved = False
    for el, (dk, md, hi, wdk, wmd, wtip, gdk, gmd, ghi) in variants.items():
        at = StudioAtlas1024()
        at.add_crystal("core", dk, md, hi, glow_amt=190)
        at.add_wing_membrane("wing", wdk, wmd, wtip, vein_col=ghi)
        add_wisp_tail_tile(at, "tail", dk, md, hi)
        at.add_gold("filigree", gdk, gmd, ghi, filigree=True, glow=0.0)
        at.add_gold("halo", gdk, gmd, ghi, filigree=True, glow=0.32)
        at.add_crystal("mote", md, hi, lerp_rgb(hi, (255, 255, 255), 0.35), glow_amt=215)

        if not geo_saved:
            gm = AAAGeoModel("geometry.elemental_wisp", 2.8, 2.8, 0.85, at)

            # ---------------------------------------------------------------
            # CORE: Crisp multi-faceted glowing teardrop gemstone (smooth/faceted contrast!)
            # ---------------------------------------------------------------
            core = gm.bone("core", (0.0, 12.0, 0.0), parent=None)
            teardrop_prof = [
                (7.6, 0.08),
                (8.6, 1.35),
                (9.8, 2.45),
                (11.1, 2.82),
                (12.6, 2.52),
                (14.0, 1.78),
                (15.2, 0.92),
                (16.2, 0.08),
            ]
            # 10-sided diamond-cut teardrop facet geometry (crisp jewel facets!)
            core.lathe(teardrop_prof, 10, "core", center=(0.0, 0.0, 0.0), sx=1.0, sz=0.86)

            # ---------------------------------------------------------------
            # CALYX: Intricate curling antique-gold filigree scrollwork calyx cup!
            # ---------------------------------------------------------------
            calyx = gm.bone("calyx", (0.0, 9.6, 0.0), parent="core")
            # Sculpted central antique-gold lotus cup & bottom finial stem
            calyx.lathe(
                [(6.5, 0.22), (7.1, 0.88), (7.8, 1.45), (8.6, 2.15), (9.4, 2.65)],
                12, "filigree", center=(0.0, 0.0, 0.0), sx=1.02, sz=0.90,
            )
            # 4 sculpted pointed golden calyx petals cradling the lower half of the gem (front, back, left, right)
            for deg in (0, 90, 180, 270):
                a = math.radians(deg)
                ca, sa = math.cos(a), math.sin(a)
                p0 = (ca * 1.15, 7.6, sa * 1.05)
                p1 = (ca * 3.10, 12.2, sa * 2.75)
                bow = (ca * 0.72, -0.35, sa * 0.65)
                calyx.feather(p0, p1, bow, 1.15, 0.26, "filigree", segs=6)
            # 6 curling 3D antique-gold filigree S-scrolls spiraling gracefully around the lower gem!
            for side in (-1.0, 1.0):
                # Front sweeping S-scrolls (matching concept sheet 1:1!)
                calyx.filigree_scroll(
                    [
                        (side * 0.65, 8.2, -2.35),
                        (side * 1.85, 9.3, -2.65),
                        (side * 2.95, 10.9, -2.05),
                        (side * 2.55, 12.1, -1.65),
                        (side * 1.85, 11.6, -2.15),
                    ],
                    0.26, "filigree", segs=8,
                )
                # Side-outer curling filigree scroll
                calyx.filigree_scroll(
                    [
                        (side * 1.65, 8.4, -0.5),
                        (side * 3.25, 9.8, -0.2),
                        (side * 3.35, 11.7, 0.4),
                        (side * 2.55, 12.4, 0.9),
                    ],
                    0.24, "filigree", segs=8,
                )
                # Back cradling filigree scroll
                calyx.filigree_scroll(
                    [
                        (side * 0.75, 8.2, 2.20),
                        (side * 2.15, 9.6, 2.40),
                        (side * 2.85, 11.3, 1.65),
                        (side * 2.15, 12.0, 1.35),
                    ],
                    0.24, "filigree", segs=8,
                )

            # ---------------------------------------------------------------
            # 4 GRACEFUL DOUBLE-CURVED VEINED FAIRY/MOTH CRYSTAL WINGS
            # ---------------------------------------------------------------
            for side, sfx in ((-1.0, "l"), (1.0, "r")):
                # Large lush sweeping upper butterfly/fairy wing curving skyward & slightly back
                w_u = gm.bone(f"wing_u{sfx}", (side * 1.9, 12.2, 0.9), parent="core")
                add_fairy_wing(
                    w_u, side,
                    root=(side * 1.9, 12.2, 0.9),
                    tip=(side * 12.8, 19.2, 4.2),
                    upper_ctrl=(side * 6.8, 18.6, 1.9),
                    lower_ctrl=(side * 8.6, 9.8, 3.2),
                    wing_mat="wing", gold_mat="filigree",
                    rows=13, cols=7, camber=0.92, thick=0.16,
                )
                # Delicate lower moth/fairy wing flaring downward-outward
                w_l = gm.bone(f"wing_l{sfx}", (side * 1.7, 10.2, 1.0), parent="core")
                add_fairy_wing(
                    w_l, side,
                    root=(side * 1.7, 10.2, 1.0),
                    tip=(side * 9.6, 5.0, 3.6),
                    upper_ctrl=(side * 6.2, 9.6, 2.2),
                    lower_ctrl=(side * 5.6, 4.4, 2.8),
                    wing_mat="wing", gold_mat="filigree",
                    rows=10, cols=6, camber=0.62, thick=0.14,
                )

            # ---------------------------------------------------------------
            # SWIRLING 3-STRAND S-CURVED ENERGY RIBBON TAIL (fluid parallel S-wave!)
            # ---------------------------------------------------------------
            tail_0 = gm.bone("tail_0", (0.0, 6.8, 0.1), parent="calyx")
            # Upper flowing energy ribbons emerging cleanly from calyx stem, curving gently left
            tail_0.spline_tube([(0.0, 7.0, 0.1), (-0.65, 5.6, 0.30), (-0.95, 4.3, 0.50)], [0.88, 0.72, 0.56], 9, "tail", samples=4)
            tail_0.spline_tube([(-0.45, 6.8, 0.0), (-1.55, 5.5, 0.45), (-2.15, 4.3, 0.75)], [0.46, 0.36, 0.24], 7, "tail", samples=4)
            tail_0.spline_tube([(0.45, 6.8, 0.0), (0.65, 5.4, 0.40), (0.15, 4.2, 0.65)], [0.48, 0.38, 0.28], 7, "tail", samples=4)

            tail_1 = gm.bone("tail_1", (-0.95, 4.3, 0.50), parent="tail_0")
            # Mid sweeping S-curve turning right + delicate wispy side curls
            tail_1.spline_tube([(-0.95, 4.4, 0.50), (0.35, 3.2, 0.72), (1.25, 2.1, 0.90)], [0.58, 0.46, 0.34], 9, "tail", samples=4)
            tail_1.spline_tube([(-2.15, 4.4, 0.75), (-1.65, 3.0, 1.05), (-0.35, 2.1, 1.25)], [0.26, 0.20, 0.10], 7, "tail", samples=4)
            tail_1.spline_tube([(0.15, 4.3, 0.65), (1.85, 3.6, 0.95), (3.10, 3.1, 1.25)], [0.28, 0.20, 0.06], 7, "tail", samples=4)

            tail_2 = gm.bone("tail_2", (1.25, 2.1, 0.90), parent="tail_1")
            # Lower whipping S-curve tail tips curving back left to fine ethereal points
            tail_2.spline_tube([(1.25, 2.2, 0.90), (0.55, 1.0, 1.10), (-0.45, 0.10, 1.25)], [0.36, 0.22, 0.05], 8, "tail", samples=4)
            tail_2.spline_tube([(0.85, 2.0, 1.15), (1.75, 1.1, 1.38), (2.25, 0.55, 1.55)], [0.18, 0.11, 0.04], 6, "tail", samples=3)

            # ---------------------------------------------------------------
            # THIN TILTED ENGRAVED GOLDEN RUNIC HALO (orbit_a)
            # ---------------------------------------------------------------
            orbit_a = gm.bone("orbit_a", (0.0, 16.0, 0.0), parent="core")
            # Sleek thin tilted beveled golden halo band floating around the crystal apex
            orbit_a.torus((0.0, 15.8, 0.0), 4.15, 0.28, 32, 8, "halo", tilt=(68, 0, -20), diamond=True)

            # ---------------------------------------------------------------
            # 3 SHARP FLOATING DIAMOND ELEMENTAL MOTES hovering directly above halo!
            # ---------------------------------------------------------------
            motes = gm.bone("motes", (0.0, 19.6, 0.0), parent="core")
            # Center tall sharp diamond mote
            motes.gem((0.0, 20.5, 0.0), 0.62, 1.35, 0.62, 6, "mote")
            # Flanking pair of sharp diamond motes
            motes.gem((-2.35, 19.3, 0.0), 0.48, 1.02, 0.48, 6, "mote", tilt=(0, 0, 10))
            motes.gem((2.35, 19.3, 0.0), 0.48, 1.02, 0.48, 6, "mote", tilt=(0, 0, -10))

            gm.save(ASSETS_V4 / "geo/entity/elemental_wisp.geo.json")
            geo_saved = True

        at.save(
            ASSETS / f"textures/entity/elemental_wisp_{el}.png",
            ASSETS / f"textures/entity/elemental_wisp_{el}_glowmask.png",
        )

    # -----------------------------------------------------------------------
    # ELEMENTAL WISP ANIMATIONS: idle, cast, nova
    # -----------------------------------------------------------------------
    wisp_anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.4,
                "bones": {
                    "core": {
                        "position": {"0.0": [0, 0, 0], "1.2": [0, 1.8, 0], "2.4": [0, 0, 0]},
                        "rotation": {"0.0": [2, 0, 0], "1.2": [-2, 0, 0], "2.4": [2, 0, 0]},
                    },
                    "wing_ul": {"rotation": {"0.0": [0, 12, 4], "0.6": [0, -24, -6], "1.2": [0, 12, 4], "1.8": [0, -24, -6], "2.4": [0, 12, 4]}},
                    "wing_ur": {"rotation": {"0.0": [0, -12, -4], "0.6": [0, 24, 6], "1.2": [0, -12, -4], "1.8": [0, 24, 6], "2.4": [0, -12, -4]}},
                    "wing_ll": {"rotation": {"0.0": [0, -16, -4], "0.6": [0, 14, 4], "1.2": [0, -16, -4], "1.8": [0, 14, 4], "2.4": [0, -16, -4]}},
                    "wing_lr": {"rotation": {"0.0": [0, 16, 4], "0.6": [0, -14, -4], "1.2": [0, 16, 4], "1.8": [0, -14, -4], "2.4": [0, 16, 4]}},
                    "tail_0": {"rotation": {"0.0": [6, 0, -6], "1.2": [14, 0, 6], "2.4": [6, 0, -6]}},
                    "tail_1": {"rotation": {"0.0": [10, 0, 8], "1.2": [-4, 0, -8], "2.4": [10, 0, 8]}},
                    "tail_2": {"rotation": {"0.0": [-6, 0, -12], "1.2": [16, 0, 12], "2.4": [-6, 0, -12]}},
                    "orbit_a": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, 360, 0]}},
                    "motes": {
                        "position": {"0.0": [0, 0, 0], "1.2": [0, 0.8, 0], "2.4": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "2.4": [0, -360, 0]},
                    },
                },
            },
            "cast": {
                "animation_length": 0.6,
                "bones": {
                    "core": {
                        "position": {"0.0": [0, 0, 0], "0.22": [0, 1.2, 1.2], "0.4": [0, 0.6, -1.8], "0.6": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "0.22": [-12, 0, 0], "0.4": [14, 0, 0], "0.6": [0, 0, 0]},
                    },
                    "wing_ul": {"rotation": {"0.0": [0, 0, 0], "0.22": [0, 34, 10], "0.4": [0, -32, -8], "0.6": [0, 0, 0]}},
                    "wing_ur": {"rotation": {"0.0": [0, 0, 0], "0.22": [0, -34, -10], "0.4": [0, 32, 8], "0.6": [0, 0, 0]}},
                    "wing_ll": {"rotation": {"0.0": [0, 0, 0], "0.22": [0, 24, 6], "0.4": [0, -24, -6], "0.6": [0, 0, 0]}},
                    "wing_lr": {"rotation": {"0.0": [0, 0, 0], "0.22": [0, -24, -6], "0.4": [0, 24, 6], "0.6": [0, 0, 0]}},
                    "orbit_a": {
                        "rotation": {"0.0": [0, 0, 0], "0.6": [0, 360, 0]},
                        "scale": {"0.0": [1, 1, 1], "0.3": [1.38, 1.38, 1.38], "0.6": [1, 1, 1]},
                    },
                    "motes": {
                        "position": {"0.0": [0, 0, 0], "0.3": [0, 1.8, -1.2], "0.6": [0, 0, 0]},
                        "scale": {"0.0": [1, 1, 1], "0.3": [1.45, 1.45, 1.45], "0.6": [1, 1, 1]},
                    },
                    "tail_0": {"rotation": {"0.0": [0, 0, 0], "0.35": [24, 0, 0], "0.6": [0, 0, 0]}},
                },
            },
            "nova": {
                "animation_length": 0.9,
                "bones": {
                    "core": {
                        "position": {"0.0": [0, 0, 0], "0.3": [0, 2.8, 0], "0.52": [0, 3.4, 0], "0.9": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "0.45": [0, 180, 0], "0.9": [0, 360, 0]},
                        "scale": {"0.0": [1, 1, 1], "0.3": [0.88, 0.88, 0.88], "0.5": [1.22, 1.22, 1.22], "0.9": [1, 1, 1]},
                    },
                    "wing_ul": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, 42, 14], "0.52": [0, -44, -12], "0.9": [0, 0, 0]}},
                    "wing_ur": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, -42, -14], "0.52": [0, 44, 12], "0.9": [0, 0, 0]}},
                    "wing_ll": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, 32, 8], "0.52": [0, -34, -8], "0.9": [0, 0, 0]}},
                    "wing_lr": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, -32, -8], "0.52": [0, 34, 8], "0.9": [0, 0, 0]}},
                    "orbit_a": {
                        "rotation": {"0.0": [0, 0, 0], "0.9": [0, -720, 0]},
                        "scale": {"0.0": [1, 1, 1], "0.3": [0.75, 0.75, 0.75], "0.52": [1.65, 1.65, 1.65], "0.9": [1, 1, 1]},
                    },
                    "motes": {
                        "position": {"0.0": [0, 0, 0], "0.52": [0, 3.0, 0], "0.9": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "0.9": [0, 720, 0]},
                        "scale": {"0.0": [1, 1, 1], "0.52": [1.55, 1.55, 1.55], "0.9": [1, 1, 1]},
                    },
                    "tail_0": {"rotation": {"0.0": [0, 0, 0], "0.52": [28, 0, 14], "0.9": [0, 0, 0]}},
                    "tail_1": {"rotation": {"0.0": [0, 0, 0], "0.52": [22, 0, -16], "0.9": [0, 0, 0]}},
                },
            },
        },
    }
    write_json(ASSETS / "animations/entity/elemental_wisp.animation.json", wisp_anim)
    print(f"  anim elemental_wisp.animation.json: clips={list(wisp_anim['animations'].keys())}")


if __name__ == "__main__":
    geo_only = "--geo-only" in sys.argv
    build_umbral_stalker(geo_only=geo_only)
    if not geo_only:
        build_elemental_wisp()
    print("\nDONE: build_stalker_and_wisp.py")
