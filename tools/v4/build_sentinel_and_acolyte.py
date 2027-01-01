#!/usr/bin/env python3
"""AAA Sculptor for Solar Sentinel & Astral Acolyte (Duality v4.1.0 `duality_v4`).

Generates:
  - src/main/resources/assets/duality_v4/geo/entity/solar_sentinel.geo.json (~12k-15k tris, 24 bones)
  - src/main/resources/assets/duality/textures/entity/solar_sentinel.png & _glowmask.png (1024x1024)
  - src/main/resources/assets/duality/animations/entity/solar_sentinel.animation.json
  - src/main/resources/assets/duality_v4/geo/entity/astral_acolyte.geo.json (~11k-13.5k tris, 15 bones)
  - src/main/resources/assets/duality/textures/entity/astral_acolyte.png & _glowmask.png (1024x1024)
  - src/main/resources/assets/duality/animations/entity/astral_acolyte.animation.json

Strict GeckoLib 4 / V4PolyMeshGeoModelFactory contracts:
  - Zero Bedrock cubes, zero non-zero bone rest rotations
  - -Z = FRONT, +Z = BACK, +Y = UP
  - Left limbs at -X, Right limbs at +X
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aaa_mesh_lib import (
    ASSETS,
    ASSETS_V4,
    AAAGeoModel,
    StudioAtlas1024,
    lerp,
    rot_xyz,
    write_json,
)


# ===========================================================================
# 1. SOLAR SENTINEL — Winged Cathedral Templar Knight
#    24 bones | ~12,000-15,000 tris | 1024x1024 painterly atlas
# ===========================================================================
def build_solar_sentinel(geo_only: bool = False):
    at = StudioAtlas1024()
    at.add_marble("marble", (132, 126, 118), (224, 216, 204), (250, 246, 238), (150, 130, 102), gold_trim=False)
    at.add_marble("marble_trim", (136, 130, 122), (228, 220, 208), (252, 248, 240), (154, 134, 104), gold_trim=True)
    at.add_gold("gold", (84, 54, 14), (208, 160, 56), (252, 234, 154), filigree=True)
    at.add_gold("gold_bright", (118, 78, 20), (234, 188, 76), (255, 246, 186), filigree=False)
    at.add_fabric("crimson_cape", (56, 10, 14), (128, 22, 28), (178, 44, 46), trim=(226, 180, 74), edge_trim=False)
    at.add_fabric("crimson_tabard", (52, 10, 14), (132, 24, 30), (184, 46, 48),
                  trim=(234, 188, 78), edge_trim=True, embroidery=(238, 198, 92))
    at.add_feather("plume_red", (58, 10, 14), (144, 24, 28), (196, 48, 44))
    at.add_metal("chainmail", (24, 24, 30), (62, 64, 72), (108, 112, 122), scratched=True)
    at.add_leather_stitched("leather", (42, 18, 14), (92, 42, 28), (134, 68, 44), stitch=(228, 182, 74))
    at.add_metal("lance_metal", (94, 76, 42), (198, 174, 116), (252, 244, 206),
                 fuller=True, trim_hairline=(236, 194, 86), scratched=True)
    at.add_metal("visor_dark", (8, 6, 10), (20, 16, 22), (38, 32, 38), scratched=False)
    at.add_glow_slit("visor_glow", (255, 208, 92))
    at.add_metal("shield_back", (58, 42, 18), (124, 94, 44), (178, 142, 74), scratched=True)

    gm = AAAGeoModel("geometry.solar_sentinel", 3.6, 4.4, 1.4, at)

    # --- PELVIS (root) ---
    pelvis = gm.bone("pelvis", (0.0, 18.0, 0.0))
    # Armored fauld waist-skirts (3 overlapping sculpted lames flaring over hips)
    pelvis.lathe(
        [(15.6, 5.4), (16.6, 5.1), (17.5, 4.85), (18.5, 4.6), (19.6, 4.45)],
        18, "marble_trim", sz=0.74, keel_z=0.55
    )
    # 3 distinct stepped gold fauld trim hoops
    for fy, fr in ((19.3, 4.58), (17.8, 4.92), (16.2, 5.35)):
        pelvis.torus((0.0, fy, 0.0), fr, 0.30, 12, 3, "gold", tilt=(90, 0, 0))
    # Armored groin/codpiece plate & chainmail under-skirt
    pelvis.lathe([(13.8, 4.5), (15.5, 4.8), (16.6, 4.6)], 8, "chainmail", sz=0.70)
    # Twin leather belt straps with gold buckles on hips (for tassets)
    for side in (-1.0, 1.0):
        for sx_off in (2.3, 4.1):
            pelvis.spline_tube(
                [(side * sx_off, 19.6, -3.2), (side * sx_off * 1.04, 17.6, -3.55), (side * sx_off * 1.06, 15.8, -3.7)],
                [0.34, 0.36, 0.32], 4, "leather", samples=1
            )
            pelvis.gem((side * sx_off * 1.02, 18.0, -3.65), 0.42, 0.45, 0.25, 4, "gold_bright")
        # Multi-lame overlapping hip tassets protecting outer thighs
        for lame_i, (ly, lw, larch, lz_off) in enumerate((
            (16.6, 2.55, 1.15, -0.5),
            (14.6, 2.65, 1.25, -0.35),
            (12.6, 2.45, 1.15, -0.2),
        )):
            # Curved outer-thigh tasset plate
            t_pts = []
            for k in range(4):
                ang = math.radians(-55 + k * 36.6)
                tx = side * (4.1 + math.cos(ang) * 1.85 + lame_i * 0.14)
                tz = lz_off + math.sin(ang) * 3.1
                t_pts.append((tx, ly, tz))
            pelvis.spline_tube(t_pts, [0.46, 0.58, 0.58, 0.46], 4, "marble_trim", samples=1)
            # Gold lower rim along each tasset lame
            t_rim = [(p[0] + side * 0.12, p[1] - 0.52, p[2] - 0.08) for p in t_pts]
            pelvis.spline_tube(t_rim, [0.22] * len(t_rim), 4, "gold", samples=1)

    # --- TABARD_F (square-cut gold-embroidered crimson front tabard) ---
    tabard_f = gm.bone("tabard_f", (0.0, 18.4, -3.6), parent="pelvis")
    tabard_f.cloth_drape(
        [
            ((0.0, 18.4, -3.65), 2.35, 0.42),
            ((0.0, 15.6, -3.88), 2.48, 0.46),
            ((0.0, 12.6, -4.05), 2.55, 0.48),
            ((0.0, 9.6, -4.16), 2.58, 0.46),
            ((0.0, 6.8, -4.22), 2.56, 0.42),
            ((0.0, 5.2, -4.24), 2.20, 0.35),
        ],
        "crimson_tabard", cols=11, pleats=4, pleat_depth=0.26, thick=0.28, face_dir=-1.0
    )
    # Sculpted gold V-border piping along tabard bottom & sides
    tabard_f.spline_tube(
        [(-2.35, 18.2, -3.72), (-2.55, 12.5, -4.12), (-2.54, 6.8, -4.28),
         (0.0, 4.9, -4.42),
         (2.54, 6.8, -4.28), (2.55, 12.5, -4.12), (2.35, 18.2, -3.72)],
        [0.20, 0.22, 0.24, 0.28, 0.24, 0.22, 0.20], 6, "gold", samples=3
    )

    # --- TORSO (waisted midriff transition) ---
    torso = gm.bone("torso", (0.0, 19.2, 0.0), parent="pelvis")
    torso.lathe(
        [(18.6, 4.4), (20.2, 4.55), (22.0, 4.95), (23.8, 5.45)],
        18, "marble", sz=0.72, keel_z=0.75
    )
    # Sculpted V-shaped gold waist-girdle molding
    torso.spline_tube(
        [(-4.6, 20.6, 1.2), (-4.4, 20.1, -1.8), (-2.4, 19.4, -3.5), (0.0, 18.6, -4.2),
         (2.4, 19.4, -3.5), (4.4, 20.1, -1.8), (4.6, 20.6, 1.2)],
        [0.34, 0.38, 0.42, 0.48, 0.42, 0.38, 0.34], 8, "gold", samples=3
    )

    # --- CHEST (broad V-keel alabaster-gold cuirass + 16-rayed Sunburst relief) ---
    chest = gm.bone("chest", (0.0, 23.5, 0.0), parent="torso")
    chest.lathe(
        [
            (22.6, 5.15),
            (24.8, 5.95),
            (27.2, 6.75),
            (29.4, 7.15),
            (31.0, 6.45),
            (32.1, 4.65),
        ],
        22, "marble_trim", sz=0.74, keel_z=1.35
    )
    # Sculpted central vertical gold breastplate keel ridge
    chest.spline_tube(
        [(0.0, 19.2, -4.15), (0.0, 23.5, -5.25), (0.0, 27.6, -5.95), (0.0, 31.4, -4.35)],
        [0.24, 0.32, 0.36, 0.28], 6, "gold", samples=3
    )
    # Ornate V-shaped golden pectoral trim ribs curving from waist to shoulders
    for side in (-1.0, 1.0):
        chest.filigree_scroll(
            [
                (side * 1.4, 20.4, -3.95),
                (side * 3.6, 23.6, -4.65),
                (side * 5.6, 27.2, -4.40),
                (side * 6.4, 30.6, -2.20),
                (side * 5.4, 31.4, 1.80),
            ],
            0.34, "gold", segs=6
        )
        # Backplate shoulder blade gold ridge
        chest.filigree_scroll(
            [
                (side * 1.6, 21.6, 3.65),
                (side * 4.2, 26.0, 4.45),
                (side * 5.6, 30.4, 3.25),
            ],
            0.30, "gold", segs=6
        )
    # Raised gorget gold collar arch
    chest.torus((0.0, 31.6, 0.0), 4.45, 0.56, 14, 3, "gold", tilt=(90, 0, 0))
    # 3D RAISED 16-RAYED GOLDEN SUNBURST CHEST EMBLEM
    chest.starburst_relief((0.0, 26.6, -5.85), 1.65, 4.45, 12, 0.72, "gold_bright", face_dir=-1.0, tilt=(-10, 0, 0))
    # Secondary inner sculpted gold sun-ring boss
    chest.torus((0.0, 26.6, -6.05), 1.55, 0.26, 12, 3, "gold", tilt=(-10, 0, 0))

    # --- CAPE_0 & CAPE_1 (full cascading pleated crimson royal rear cape — continuous!) ---
    cape_0 = gm.bone("cape_0", (0.0, 31.0, 3.4), parent="chest")
    # Draped shoulder cowl swag across upper back
    cape_0.spline_tube(
        [(-6.4, 30.8, 1.4), (-3.8, 29.8, 4.2), (0.0, 29.2, 4.9), (3.8, 29.8, 4.2), (6.4, 30.8, 1.4)],
        [0.62, 0.78, 0.85, 0.78, 0.62], 8, "crimson_cape", samples=3
    )
    # Upper cape cloth_drape from shoulders (y=31.0) down to waist/hip seam (y=17.0)
    cape_0.cloth_drape(
        [
            ((0.0, 31.0, 3.4), 5.6, 1.05),
            ((0.0, 28.2, 4.2), 6.2, 1.15),
            ((0.0, 24.6, 4.7), 6.8, 1.20),
            ((0.0, 20.8, 5.1), 7.4, 1.22),
            ((0.0, 17.0, 5.4), 8.0, 1.25),
        ],
        "crimson_cape", cols=13, pleats=6, pleat_depth=0.52, thick=0.28, face_dir=1.0
    )
    cape_1 = gm.bone("cape_1", (0.0, 17.0, 5.4), parent="cape_0")
    # Lower cape cloth_drape seamlessly continuing from y=17.0 down to ankle hem y=3.2
    cape_1.cloth_drape(
        [
            ((0.0, 17.0, 5.4), 8.0, 1.25),
            ((0.0, 13.4, 5.7), 8.6, 1.28),
            ((0.0, 9.8, 6.0), 9.2, 1.30),
            ((0.0, 6.4, 6.3), 9.8, 1.32),
            ((0.0, 3.2, 6.5), 10.2, 1.30),
        ],
        "crimson_cape", cols=13, pleats=6, pleat_depth=0.62, thick=0.26, face_dir=1.0
    )

    # --- NECK ---
    neck = gm.bone("neck", (0.0, 32.0, 0.0), parent="chest")
    neck.lathe([(31.4, 2.75), (32.8, 2.55), (34.2, 2.65)], 14, "chainmail", sz=0.95)
    neck.torus((0.0, 32.4, 0.0), 2.95, 0.34, 16, 6, "gold", tilt=(90, 0, 0))

    # --- HEAD (Pointed fluted Gothic barbute helmet + crisp recessed dark T-visor) ---
    head = gm.bone("head", (0.0, 34.0, 0.0), parent="neck")
    # Main domed barbute cranium & pointed crown in veined marble
    head.lathe(
        [
            (33.4, 2.85),
            (35.0, 3.45),
            (37.2, 3.75),
            (39.2, 3.40),
            (40.8, 2.25),
            (41.9, 0.85),
            (42.4, 0.18),
        ],
        18, "marble_trim", sz=1.16, keel_z=0.55
    )
    # Crisp dark recessed T-visor faceplate seated proudly inside the cheekplate opening
    # Horizontal eye-slit dark recess
    head.spline_tube(
        [(-2.35, 36.85, -3.55), (-1.15, 36.78, -4.18), (0.0, 36.72, -4.38),
         (1.15, 36.78, -4.18), (2.35, 36.85, -3.55)],
        [0.34, 0.44, 0.46, 0.44, 0.34], 6, "visor_dark", samples=2
    )
    # Vertical nasal-slit dark recess
    head.spline_tube(
        [(0.0, 36.78, -4.38), (0.0, 35.35, -4.25), (0.0, 33.75, -3.92)],
        [0.44, 0.38, 0.32], 6, "visor_dark", samples=2
    )
    # Faint warm-gold glowing inner eye-slit line tucked inside the dark T-visor
    head.spline_tube(
        [(-1.65, 36.82, -3.92), (-0.75, 36.76, -4.36), (0.0, 36.72, -4.48),
         (0.75, 36.76, -4.36), (1.65, 36.82, -3.92)],
        [0.10, 0.14, 0.12, 0.14, 0.10], 5, "visor_glow", samples=2
    )
    # Sculpted marble-and-gold cheekplates framing the T-visor cleanly
    for side in (-1.0, 1.0):
        head.spline_tube(
            [
                (side * 0.48, 33.8, -4.18),
                (side * 0.56, 36.32, -4.46),
                (side * 2.38, 36.45, -3.82),
                (side * 3.30, 35.4, -2.20),
                (side * 2.88, 33.6, -2.15),
                (side * 0.65, 33.55, -3.90),
            ],
            [0.24, 0.28, 0.28, 0.30, 0.26, 0.22], 5, "gold", samples=2
        )
    # Sharp central helmet crest keel & gold brow diadem arch
    head.spline_tube(
        [(0.0, 37.1, -4.52), (0.0, 39.2, -4.15), (0.0, 41.4, -2.2), (0.0, 42.5, 0.0), (0.0, 40.8, 3.2), (0.0, 35.4, 4.15)],
        [0.28, 0.36, 0.42, 0.46, 0.38, 0.26], 6, "gold_bright", samples=2
    )
    # Brow V-ridge gold molding above eyes
    head.spline_tube(
        [(-3.45, 37.3, -1.6), (-2.1, 37.4, -3.85), (0.0, 37.05, -4.56), (2.1, 37.4, -3.85), (3.45, 37.3, -1.6)],
        [0.26, 0.32, 0.36, 0.32, 0.26], 6, "gold_bright", samples=2
    )
    # Lower helmet neck-rim gold border
    head.torus((0.0, 33.6, 0.1), 3.05, 0.28, 16, 6, "gold", tilt=(90, 0, 0))

    # --- PLUME_BASE & PLUME_TIP (tall cascading multi-strand crimson horsehair crest plume) ---
    plume_base = gm.bone("plume_base", (0.0, 42.2, 0.2), parent="head")
    # Ornate golden plume holder crest socket on crown
    plume_base.lathe([(41.8, 0.85), (42.8, 1.15), (43.8, 0.72)], 10, "gold_bright", center=(0.0, 0.0, 0.2), sz=1.45)
    # Upper arching multi-strand crimson horsehair locks (9 lush strands arching up & back)
    upper_strands = [
        (0.0, 43.2, 0.2, 0.0, 48.2, 1.4, 0.0, 44.6, 4.8, 1.35, 0.65),
        (-0.8, 43.1, 0.2, -1.3, 47.6, 1.6, -1.1, 44.2, 4.8, 1.10, 0.52),
        (0.8, 43.1, 0.2, 1.3, 47.6, 1.6, 1.1, 44.2, 4.8, 1.10, 0.52),
        (-1.4, 42.9, 0.4, -2.0, 46.8, 2.0, -1.8, 43.5, 5.0, 0.92, 0.44),
        (1.4, 42.9, 0.4, 2.0, 46.8, 2.0, 1.8, 43.5, 5.0, 0.92, 0.44),
        (-0.4, 43.4, -0.1, -0.6, 48.9, 0.8, -0.5, 45.2, 4.5, 1.05, 0.48),
        (0.4, 43.4, -0.1, 0.6, 48.9, 0.8, 0.5, 45.2, 4.5, 1.05, 0.48),
        (-1.0, 42.8, 0.6, -1.6, 45.8, 2.6, -1.5, 42.6, 5.2, 0.85, 0.42),
        (1.0, 42.8, 0.6, 1.6, 45.8, 2.6, 1.5, 42.6, 5.2, 0.85, 0.42),
    ]
    for x0, y0, z0, xm, ym, zm, x1, y1, z1, w, th in upper_strands:
        plume_base.feather((x0, y0, z0), (x1, y1, z1), (xm - (x0 + x1) * 0.5, ym - (y0 + y1) * 0.5, zm - (z0 + z1) * 0.5),
                           w, th, "plume_red", segs=6)

    plume_tip = gm.bone("plume_tip", (0.0, 44.2, 4.8), parent="plume_base")
    # Cascading lower horsehair strands sweeping down behind helmet & upper back
    lower_strands = [
        (0.0, 44.8, 4.6, 0.0, 39.2, 6.4, 0.0, 31.8, 5.6, 1.40, 0.52),
        (-1.0, 44.2, 4.7, -1.6, 38.8, 6.2, -1.2, 32.4, 5.5, 1.15, 0.46),
        (1.0, 44.2, 4.7, 1.6, 38.8, 6.2, 1.2, 32.4, 5.5, 1.15, 0.46),
        (-1.8, 43.4, 4.9, -2.2, 38.4, 6.0, -2.0, 33.6, 5.2, 0.92, 0.40),
        (1.8, 43.4, 4.9, 2.2, 38.4, 6.0, 2.0, 33.6, 5.2, 0.92, 0.40),
        (-0.5, 44.6, 4.9, -0.8, 39.8, 7.0, -0.4, 33.2, 6.4, 1.05, 0.42),
        (0.5, 44.6, 4.9, 0.8, 39.8, 7.0, 0.4, 33.2, 6.4, 1.05, 0.42),
    ]
    for x0, y0, z0, xm, ym, zm, x1, y1, z1, w, th in lower_strands:
        plume_tip.feather((x0, y0, z0), (x1, y1, z1), (xm - (x0 + x1) * 0.5, ym - (y0 + y1) * 0.5, zm - (z0 + z1) * 0.5),
                          w, th, "plume_red", segs=6)

    # --- SHOULDERS, ARMS, SHIELD, LANCE ---
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        sh = gm.bone(f"shoulder_{sfx}", (side * 7.2, 30.8, 0.0), parent="chest")
        # Layered scalloped winged cathedral pauldron (main dome + 2 overlapping lames)
        sh.lathe(
            [(-1.2, 2.2), (0.0, 3.25), (1.4, 3.45), (2.6, 2.45), (3.3, 0.95)],
            16, "marble_trim", center=(side * 7.6, 29.8, 0.0), sx=1.18, sz=1.08, tilt=(0, 0, side * -26)
        )
        # Raised Gothic wing-flange shoulder-guard crest (haute-piece) rising near neck
        sh.feather(
            (side * 5.8, 31.6, 0.0), (side * 7.8, 34.6, 0.4), (side * -0.4, 1.2, 0.0),
            1.85, 0.48, "gold_bright", segs=5
        )
        # Outer scalloped lower pauldron lames (2 curved overlapping marble plates with gold trim)
        for li, (ly, lr) in enumerate(((28.6, 3.15), (27.1, 2.90))):
            sh.torus((side * (8.2 + li * 0.3), ly, 0.0), lr, 0.52, 12, 3, "marble_trim", tilt=(86, 0, side * -18))
            sh.torus((side * (8.3 + li * 0.3), ly - 0.42, 0.0), lr * 1.02, 0.20, 12, 3, "gold", tilt=(86, 0, side * -18))
        # Raised gold filigree rib along pauldron arch
        sh.filigree_scroll(
            [(side * 5.6, 31.8, -1.8), (side * 8.0, 32.0, 0.0), (side * 10.6, 29.2, 0.0), (side * 9.8, 27.0, 1.6)],
            0.30, "gold_bright", segs=4
        )

        # Upper arm: dark chainmail joint + sculpted marble rerebrace + winged elbow-cop (couter)
        ua = gm.bone(f"upper_arm_{sfx}", (side * 8.2, 29.0, 0.0), parent=f"shoulder_{sfx}")
        ua.add_rounded_cap((side * 8.0, 29.2, 0.0), 2.05, 2.10, 1.95, "chainmail", segs=8, rings=4)
        ua.spline_tube(
            [(side * 8.2, 29.2, 0.0), (side * 8.9, 26.2, -0.2), (side * 9.4, 23.0, -0.4)],
            [1.85, 1.72, 1.60], 8, "chainmail", samples=2
        )
        # Fluted marble rerebrace cuff
        ua.lathe(
            [(-2.0, 1.85), (0.0, 2.02), (1.8, 1.92)],
            10, "marble_trim", center=(side * 8.9, 26.2, -0.2), tilt=(0, 0, side * -12)
        )
        ua.torus((side * 9.1, 24.5, -0.3), 1.92, 0.22, 10, 3, "gold", tilt=(90, 0, side * -12))
        # Sculpted rounded elbow-cop (couter) bridging upper arm & forearm seamlessly + gold wing-fan
        ua.add_rounded_cap((side * 9.5, 22.8, -0.1), 1.78, 1.88, 1.78, "marble_trim", segs=8, rings=4)
        ua.feather((side * 9.6, 22.8, 0.4), (side * 11.4, 23.2, 1.6), (side * 0.4, 0.2, 0.3), 1.15, 0.35, "gold", segs=3)

        # Forearm: sculpted fluted vambrace + gold wrist cuff + rounded articulated gauntlet
        fa = gm.bone(f"forearm_{sfx}", (side * 9.4, 22.8, -0.4), parent=f"upper_arm_{sfx}")
        fa.spline_tube(
            [(side * 9.4, 22.8, -0.4), (side * 10.1, 20.4, -1.4), (side * 10.5, 18.4, -2.5)],
            [1.68, 1.50, 1.32], 8, "marble_trim", samples=2
        )
        fa.torus((side * 10.2, 19.8, -1.7), 1.50, 0.22, 10, 3, "gold", tilt=(72, 0, side * -14))
        # Articulated armored gauntlet (smooth sculpted knuckle-dome + wrist guard + curled armored fingers)
        fa.add_rounded_cap((side * 10.6, 17.8, -2.7), 1.24, 1.34, 1.18, "gold", segs=8, rings=4)
        for fi, fy in enumerate((-0.45, -0.15, 0.15, 0.45)):
            fa.spline_tube(
                [(side * 10.6, 17.6 + fy, -3.2), (side * 10.2, 17.2 + fy, -3.9), (side * 9.7, 17.5 + fy, -3.5)],
                [0.24, 0.22, 0.18], 4, "marble", samples=1
            )

    # --- SHIELD (Gothic Kite Greatshield seated flush onto Left Forearm) ---
    shield = gm.bone("shield", (-11.6, 18.8, -2.8), parent="forearm_l")
    s_piv = (-11.8, 19.1, -3.2)
    s_rot_y = -34.0  # turns -Z face toward (-X, -Z)
    rows, cols = 7, 6
    w_sh, h_sh, curve_z, thick_sh = 11.4, 23.2, 2.55, 0.95
    fg, bg = [], []
    for r in range(rows):
        vf = r / (rows - 1)
        y = s_piv[1] - h_sh * 0.56 + vf * h_sh
        # Classic Gothic kite shield silhouette: crisp point at bottom, swelling shoulders, arched crown
        if vf < 0.72:
            wf = (vf / 0.72) ** 0.70
        else:
            wf = 1.0 - 0.14 * ((vf - 0.72) / 0.28) ** 1.8
        hw = max(0.22, w_sh * 0.5 * wf)
        fr, br = [], []
        for c in range(cols):
            uf = c / (cols - 1)
            sn = uf * 2.0 - 1.0
            lx = s_piv[0] + sn * hw
            arch = (1.0 - abs(sn) ** 1.65) * curve_z
            crown = 2.0 * (1.0 - abs(sn) ** 1.2) * (max(0.0, vf - 0.76) / 0.24)
            zf = s_piv[2] - arch
            pf = rot_xyz((lx, y + crown, zf), 0.0, s_rot_y, 0.0, s_piv)
            pb = rot_xyz((lx, y + crown, zf + thick_sh), 0.0, s_rot_y, 0.0, s_piv)
            fr.append(pf)
            br.append(pb)
        fg.append(fr)
        bg.append(br)
    shield._add_grid(fg, "marble", closed_u=False, double_sided=False)
    shield._add_grid(bg, "shield_back", closed_u=False, double_sided=False)
    # Heavy engraved golden perimeter rim tube
    rim_pts = (
        fg[0][::-1]
        + [fg[r][0] for r in range(1, rows)]
        + fg[-1][1:]
        + [fg[r][-1] for r in range(rows - 2, -1, -1)]
    )
    shield.spline_tube(rim_pts + [rim_pts[0]], [0.62] * (len(rim_pts) + 1), 5, "gold", samples=1, cap_start=False, cap_end=False)
    # Inner golden filigree border frame inset slightly
    inner_rim = [
        (lerp(p[0], s_piv[0], 0.14), lerp(p[1], s_piv[1] + 1.0, 0.11), lerp(p[2], s_piv[2], 0.14))
        for p in rim_pts[::2]
    ]
    shield.spline_tube(inner_rim + [inner_rim[0]], [0.22] * (len(inner_rim) + 1), 4, "gold_bright", samples=1, cap_start=False, cap_end=False)
    # Raised 12-rayed golden Sunburst boss centered on outer convex shield face!
    sb_center = rot_xyz((s_piv[0], s_piv[1] + 1.6, s_piv[2] - curve_z - 0.55), 0.0, s_rot_y, 0.0, s_piv)
    shield.starburst_relief(sb_center, 1.85, 5.4, 12, 0.92, "gold_bright", face_dir=-1.0, tilt=(0.0, s_rot_y, 0.0))
    shield.torus(sb_center, 1.75, 0.28, 12, 3, "gold", tilt=(0.0, s_rot_y, 0.0))
    # Rear shield grip bar & leather arm strap
    g0 = rot_xyz((s_piv[0] - 1.4, s_piv[1] - 0.6, s_piv[2] + thick_sh + 0.5), 0.0, s_rot_y, 0.0, s_piv)
    g1 = rot_xyz((s_piv[0] + 1.4, s_piv[1] - 0.6, s_piv[2] + thick_sh + 0.5), 0.0, s_rot_y, 0.0, s_piv)
    shield.spline_tube([g0, g1], [0.35, 0.35], 5, "leather", samples=1)

    # --- LANCE (Tall fluted Sun-Lance with double-cone golden vamplate guard & pommel spike) ---
    lance = gm.bone("lance", (10.6, 17.8, -2.8), parent="forearm_r")
    lx, lz = 10.6, -2.8
    # Crimson leather-wrapped grip right inside right gauntlet (y=15.4 to y=20.0)
    lance.lathe([(15.4, 0.58), (17.8, 0.66), (20.0, 0.60)], 8, "leather", center=(lx, 0.0, lz))
    # Upper flared golden vamplate guard cone (y=20.0 to y=25.6)
    lance.lathe(
        [(19.8, 0.72), (20.3, 2.55), (20.9, 2.35), (22.2, 1.68), (24.0, 1.28), (25.6, 1.05)],
        10, "gold", center=(lx, 0.0, lz), pleat_amp=0.06, pleat_freq=8
    )
    lance.torus((lx, 20.35, lz), 2.50, 0.28, 12, 3, "gold_bright", tilt=(90, 0, 0))
    # Lower symmetrical flared counter-guard cone (y=15.4 down to y=11.0)
    lance.lathe(
        [(11.0, 0.85), (12.8, 1.25), (14.4, 1.95), (15.1, 2.30), (15.6, 0.72)],
        10, "gold", center=(lx, 0.0, lz), pleat_amp=0.06, pleat_freq=8
    )
    lance.torus((lx, 15.05, lz), 2.25, 0.25, 12, 3, "gold_bright", tilt=(90, 0, 0))
    # Tall fluted needle-point upper lance blade (y=25.4 up to y=48.8!)
    lance.lathe(
        [
            (25.2, 1.12),
            (28.5, 0.98),
            (33.0, 0.80),
            (38.0, 0.60),
            (43.0, 0.36),
            (46.8, 0.16),
            (48.8, 0.04),
        ],
        8, "lance_metal", center=(lx, 0.0, lz), pleat_amp=0.14, pleat_freq=6
    )
    # 4 raised golden fuller-ribs climbing the lower third of the lance blade
    for k in range(4):
        a = k * math.pi * 0.5
        lance.spline_tube(
            [
                (lx + math.cos(a) * 1.12, 24.8, lz + math.sin(a) * 1.12),
                (lx + math.cos(a) * 0.96, 29.0, lz + math.sin(a) * 0.96),
                (lx + math.cos(a) * 0.76, 33.8, lz + math.sin(a) * 0.76),
            ],
            [0.20, 0.15, 0.08], 4, "gold_bright", samples=1
        )
    # Lower fluted counter-shaft & gleaming golden pommel spike (y=11.2 down to y=1.0)
    lance.lathe(
        [(3.2, 0.52), (6.5, 0.68), (9.5, 0.84), (11.2, 0.92)],
        8, "lance_metal", center=(lx, 0.0, lz), pleat_amp=0.10, pleat_freq=6
    )
    lance.lathe([(0.8, 0.05), (2.2, 0.45), (3.1, 0.76), (3.6, 0.55)], 8, "gold_bright", center=(lx, 0.0, lz))

    # --- LEGS: THIGH, SHIN, FOOT ---
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        th = gm.bone(f"thigh_{sfx}", (side * 3.4, 17.5, 0.0), parent="pelvis")
        # Seamless chainmail hip-ball & knee-ball sockets so deep marching strides never show gaps!
        th.add_rounded_cap((side * 3.4, 17.4, 0.0), 2.55, 2.65, 2.45, "chainmail", segs=8, rings=4)
        th.spline_tube(
            [(side * 3.4, 17.2, 0.0), (side * 3.6, 13.8, -0.1), (side * 3.7, 10.4, 0.0)],
            [2.45, 2.15, 1.88], 8, "chainmail", samples=1
        )
        th.add_rounded_cap((side * 3.7, 10.2, 0.1), 1.92, 1.95, 1.95, "chainmail", segs=8, rings=4)
        # Sculpted marble cuisse armor plate wrapping thigh
        th.lathe(
            [(10.8, 2.10), (12.8, 2.35), (15.0, 2.55), (16.6, 2.48)],
            10, "marble_trim", center=(side * 3.6, 0.0, -0.15), sz=1.02, keel_z=0.35
        )
        # Sculpted pointed winged knee-cop (poleyn)
        th.lathe(
            [(8.8, 0.55), (9.8, 1.65), (10.7, 1.88), (11.6, 1.35), (12.2, 0.45)],
            8, "marble_trim", center=(side * 3.7, 0.0, -1.35), sx=1.12, sz=0.95, keel_z=0.55
        )
        th.torus((side * 3.7, 10.4, -1.55), 1.62, 0.22, 10, 3, "gold", tilt=(18, 0, 0))
        # Side knee-wing guard
        th.feather(
            (side * 4.8, 10.5, -0.8), (side * 6.4, 11.2, 0.6), (side * 0.4, 0.3, 0.2),
            1.10, 0.34, "gold", segs=3
        )

        # Shin: tapered fluted alabaster-gold greave + ankle chainmail socket
        shn = gm.bone(f"shin_{sfx}", (side * 3.7, 10.2, 0.1), parent=f"thigh_{sfx}")
        shn.add_rounded_cap((side * 3.7, 2.3, 0.2), 1.65, 1.65, 1.68, "chainmail", segs=8, rings=4)
        shn.lathe(
            [
                (2.2, 1.62),
                (4.4, 1.75),
                (6.8, 2.02),
                (8.8, 2.18),
                (10.0, 1.98),
            ],
            10, "marble_trim", center=(side * 3.7, 0.0, 0.1), sz=1.08, keel_z=0.55
        )
        # Front vertical gold shin ridge & chevron trim bands
        shn.spline_tube(
            [(side * 3.7, 9.6, -2.05), (side * 3.7, 6.2, -2.35), (side * 3.7, 2.6, -1.85)],
            [0.24, 0.28, 0.22], 4, "gold_bright", samples=1
        )
        for gy, gr in ((8.9, 2.15), (3.1, 1.68)):
            shn.torus((side * 3.7, gy, 0.05), gr, 0.24, 10, 3, "gold", tilt=(90, 0, 0))

        # Foot: pointed articulated armored sabaton
        ft = gm.bone(f"foot_{sfx}", (side * 3.7, 2.2, 0.2), parent=f"shin_{sfx}")
        # Heel & ankle cup
        ft.lathe([(0.1, 1.75), (1.2, 1.85), (2.3, 1.65)], 14, "marble_trim", center=(side * 3.7, 0.0, 0.3), sz=1.25)
        # Pointed forward armored sabaton toe (extending toward -Z!)
        ft.spline_tube(
            [
                (side * 3.7, 1.65, 0.2),
                (side * 3.7, 1.35, -1.6),
                (side * 3.7, 0.92, -3.5),
                (side * 3.7, 0.45, -5.0),
            ],
            [1.62, 1.48, 1.05, 0.28], 12, "marble_trim", samples=3, sx=1.05, sz=0.72
        )
        # Overlapping gold sabaton lame straps across instep
        for lz_s, ly_s, lw_s in ((-1.1, 1.65, 1.55), (-2.3, 1.35, 1.32), (-3.4, 1.02, 0.98)):
            ft.spline_tube(
                [(side * 3.7 - lw_s, 0.25, lz_s), (side * 3.7, ly_s + 0.32, lz_s - 0.15), (side * 3.7 + lw_s, 0.25, lz_s)],
                [0.20, 0.24, 0.20], 6, "gold", samples=2
            )

    gm.save(ASSETS_V4 / "geo/entity/solar_sentinel.geo.json")
    if geo_only:
        return
    at.save(ASSETS / "textures/entity/solar_sentinel.png", ASSETS / "textures/entity/solar_sentinel_glowmask.png")

    # Animations: idle, guard, sweep, charge, bash
    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 2.8,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, 0, 0], "1.4": [0, 0.55, 0], "2.8": [0, 0, 0]}},
                    "chest": {"rotation": {"0.0": [0, 0, 0], "1.4": [2.2, 0, 0], "2.8": [0, 0, 0]}},
                    "head": {"rotation": {"0.0": [0, 0, 0], "1.4": [-1.8, 3.0, 0], "2.8": [0, 0, 0]}},
                    "plume_base": {"rotation": {"0.0": [0, 0, 0], "1.4": [4.5, 0, 2.0], "2.8": [0, 0, 0]}},
                    "plume_tip": {"rotation": {"0.0": [2.0, 0, 0], "1.4": [8.5, 0, -3.5], "2.8": [2.0, 0, 0]}},
                    "cape_0": {"rotation": {"0.0": [2.0, 0, 0], "1.4": [5.5, 0, 0], "2.8": [2.0, 0, 0]}},
                    "cape_1": {"rotation": {"0.0": [3.0, 0, 0], "1.4": [8.0, 0, 0], "2.8": [3.0, 0, 0]}},
                    "tabard_f": {"rotation": {"0.0": [-1.5, 0, 0], "1.4": [2.0, 0, 0], "2.8": [-1.5, 0, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [0, 0, 0], "1.4": [-2.5, 0, -1.5], "2.8": [0, 0, 0]}},
                    "upper_arm_r": {"rotation": {"0.0": [0, 0, 0], "1.4": [-2.0, 0, 1.5], "2.8": [0, 0, 0]}},
                },
            },
            "guard": {
                "loop": True,
                "animation_length": 2.0,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, -1.2, 0], "1.0": [0, -0.8, 0], "2.0": [0, -1.2, 0]}},
                    "torso": {"rotation": {"0.0": [6, -18, 0], "2.0": [6, -18, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [-38, 32, -12], "2.0": [-38, 32, -12]}},
                    "forearm_l": {"rotation": {"0.0": [-22, 24, 0], "2.0": [-22, 24, 0]}},
                    "shield": {"rotation": {"0.0": [0, 28, 0], "2.0": [0, 28, 0]}},
                    "upper_arm_r": {"rotation": {"0.0": [-28, -14, 10], "2.0": [-28, -14, 10]}},
                    "lance": {"rotation": {"0.0": [-52, 0, 0], "2.0": [-52, 0, 0]}},
                    "thigh_l": {"rotation": {"0.0": [-14, 0, 0], "2.0": [-14, 0, 0]}},
                    "shin_l": {"rotation": {"0.0": [18, 0, 0], "2.0": [18, 0, 0]}},
                    "thigh_r": {"rotation": {"0.0": [12, 0, 0], "2.0": [12, 0, 0]}},
                    "cape_0": {"rotation": {"0.0": [10, 0, 0], "1.0": [14, 0, 0], "2.0": [10, 0, 0]}},
                },
            },
            "sweep": {
                "animation_length": 0.72,
                "bones": {
                    "torso": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.22": [4, 28, 0],
                            "0.46": [8, -42, 0],
                            "0.72": [0, 0, 0],
                        }
                    },
                    "upper_arm_r": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.22": [-72, -38, 18],
                            "0.46": [-28, 56, -12],
                            "0.72": [0, 0, 0],
                        }
                    },
                    "forearm_r": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.22": [-24, 0, 0],
                            "0.46": [-12, 22, 0],
                            "0.72": [0, 0, 0],
                        }
                    },
                    "lance": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.22": [-65, 0, 0],
                            "0.46": [-85, 0, 0],
                            "0.72": [0, 0, 0],
                        }
                    },
                    "cape_0": {
                        "rotation": {"0.0": [2, 0, 0], "0.35": [18, -12, 0], "0.72": [2, 0, 0]}
                    },
                },
            },
            "charge": {
                "loop": True,
                "animation_length": 0.8,
                "bones": {
                    "pelvis": {"position": {"0.0": [0, -1.6, 0], "0.4": [0, -0.4, 0], "0.8": [0, -1.6, 0]}},
                    "torso": {"rotation": {"0.0": [18, -14, 0], "0.8": [18, -14, 0]}},
                    "upper_arm_l": {"rotation": {"0.0": [-42, 34, -8], "0.8": [-42, 34, -8]}},
                    "shield": {"rotation": {"0.0": [0, 32, 0], "0.8": [0, 32, 0]}},
                    "upper_arm_r": {"rotation": {"0.0": [-18, -6, 8], "0.8": [-18, -6, 8]}},
                    "forearm_r": {"rotation": {"0.0": [-22, 0, 0], "0.8": [-22, 0, 0]}},
                    "lance": {"rotation": {"0.0": [-78, 0, 0], "0.8": [-78, 0, 0]}},
                    "thigh_l": {"rotation": {"0.0": [-32, 0, 0], "0.4": [28, 0, 0], "0.8": [-32, 0, 0]}},
                    "shin_l": {"rotation": {"0.0": [28, 0, 0], "0.4": [8, 0, 0], "0.8": [28, 0, 0]}},
                    "thigh_r": {"rotation": {"0.0": [28, 0, 0], "0.4": [-32, 0, 0], "0.8": [28, 0, 0]}},
                    "shin_r": {"rotation": {"0.0": [8, 0, 0], "0.4": [28, 0, 0], "0.8": [8, 0, 0]}},
                    "cape_0": {"rotation": {"0.0": [32, 0, 0], "0.4": [38, 0, 0], "0.8": [32, 0, 0]}},
                    "cape_1": {"rotation": {"0.0": [22, 0, 0], "0.4": [30, 0, 0], "0.8": [22, 0, 0]}},
                    "plume_base": {"rotation": {"0.0": [18, 0, 0], "0.4": [24, 0, 0], "0.8": [18, 0, 0]}},
                },
            },
            "bash": {
                "animation_length": 0.65,
                "bones": {
                    "torso": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.18": [-6, -26, 0],
                            "0.36": [14, 24, 0],
                            "0.65": [0, 0, 0],
                        }
                    },
                    "upper_arm_l": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.18": [-22, -16, -18],
                            "0.36": [-62, 42, -10],
                            "0.65": [0, 0, 0],
                        }
                    },
                    "forearm_l": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.18": [-14, 12, 0],
                            "0.36": [-24, 28, 0],
                            "0.65": [0, 0, 0],
                        }
                    },
                    "shield": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.36": [0, 36, 0],
                            "0.65": [0, 0, 0],
                        }
                    },
                    "cape_0": {
                        "rotation": {"0.0": [2, 0, 0], "0.36": [20, 10, 0], "0.65": [2, 0, 0]}
                    },
                },
            },
        },
    }
    write_json(ASSETS / "animations/entity/solar_sentinel.animation.json", anim)


# ===========================================================================
# 2. ASTRAL ACOLYTE — Floating Celestial Seer, Starry Cloak, Astrolabe Scepter
#    15 bones | ~11,000-13,500 tris | 1024x1024 painterly atlas
# ===========================================================================
def build_astral_acolyte(geo_only: bool = False):
    at = StudioAtlas1024()
    at.add_fabric("cloak_stars", (14, 16, 44), (34, 38, 88), (64, 68, 136),
                  trim=(228, 184, 76), stars=True, edge_trim=False)
    at.add_fabric("hood_indigo", (16, 18, 48), (40, 44, 98), (74, 78, 148),
                  trim=(232, 188, 78), edge_trim=True)
    at.add_fabric("stole_indigo", (14, 16, 44), (36, 40, 94), (68, 74, 142),
                  trim=(236, 192, 82), stars=True, edge_trim=True, embroidery=(238, 198, 92))
    at.add_fabric("robe_ivory", (148, 138, 124), (224, 214, 196), (248, 242, 228),
                  trim=(228, 182, 72))
    at.add_fabric("panel_ivory", (152, 142, 126), (228, 218, 200), (250, 244, 232),
                  trim=(234, 188, 78), edge_trim=True, embroidery=(234, 188, 76))
    at.add_gold("gold", (90, 58, 16), (216, 168, 60), (255, 240, 166), filigree=True)
    at.add_gold("gold_bright", (118, 82, 24), (238, 194, 82), (255, 246, 188), filigree=False)
    at.add_metal("shadow_void", (4, 4, 8), (8, 8, 14), (14, 14, 22), scratched=False)
    at.add_crystal("star_crystal", (54, 124, 224), (144, 214, 255), (242, 252, 255), glow_amt=230)
    at.add_glow_slit("eye_glow", (168, 238, 255))
    at.add_marble("skin_ivory", (146, 114, 96), (206, 174, 150), (236, 210, 188), (186, 150, 128))

    gm = AAAGeoModel("geometry.astral_acolyte", 3.4, 4.0, 1.3, at)

    # --- ROOT ---
    root = gm.bone("root", (0.0, 14.0, 0.0))

    # --- ROBE_LOWER (Deeply pleated flared ivory-and-gold bell-robe + front panel + twin indigo stoles) ---
    robe_lower = gm.bone("robe_lower", (0.0, 17.0, 0.0), parent="root")
    robe_lower.lathe(
        [
            (3.0, 7.5),
            (5.4, 7.1),
            (8.2, 6.3),
            (11.4, 5.4),
            (14.5, 4.6),
            (17.4, 4.1),
        ],
        24, "robe_ivory", sz=0.92, pleat_amp=0.075, pleat_freq=14
    )
    # Sculpted thick golden bottom bell-robe hem molding
    robe_lower.torus((0.0, 3.1, 0.0), 7.45, 0.52, 16, 3, "gold", tilt=(90, 0, 0))
    robe_lower.torus((0.0, 4.0, 0.0), 7.35, 0.22, 14, 3, "gold_bright", tilt=(90, 0, 0))

    # Central gold-star embroidered ivory front panel (pointed diamond hem!)
    robe_lower.cloth_drape(
        [
            ((0.0, 17.2, -3.75), 1.95, 0.45),
            ((0.0, 14.2, -4.45), 2.15, 0.50),
            ((0.0, 11.2, -5.25), 2.35, 0.55),
            ((0.0, 8.2, -6.05), 2.45, 0.58),
            ((0.0, 5.8, -6.65), 1.85, 0.48),
            ((0.0, 4.0, -7.05), 0.35, 0.25),
        ],
        "panel_ivory", cols=9, pleats=2, pleat_depth=0.14, thick=0.26, face_dir=-1.0
    )
    # Gold piping border & 8-rayed starburst medallion near panel hem
    robe_lower.spline_tube(
        [(-1.95, 17.0, -3.82), (-2.38, 11.0, -5.32), (-2.42, 7.6, -6.25),
         (0.0, 3.9, -7.28),
         (2.42, 7.6, -6.25), (2.38, 11.0, -5.32), (1.95, 17.0, -3.82)],
        [0.18, 0.20, 0.22, 0.26, 0.22, 0.20, 0.18], 6, "gold_bright", samples=3
    )
    robe_lower.starburst_relief((0.0, 6.4, -6.92), 0.55, 1.45, 8, 0.28, "gold_bright", face_dir=-1.0, tilt=(-16, 0, 0))

    # Twin flowing midnight-indigo gold-trimmed stoles flanking the front panel!
    for side in (-1.0, 1.0):
        robe_lower.cloth_drape(
            [
                ((side * 2.35, 17.4, -3.35), 1.05, 0.32),
                ((side * 2.85, 14.2, -4.00), 1.18, 0.36),
                ((side * 3.35, 10.8, -4.72), 1.28, 0.40),
                ((side * 3.75, 7.6, -5.38), 1.15, 0.38),
                ((side * 3.95, 5.4, -5.85), 0.32, 0.22),
            ],
            "stole_indigo", cols=7, pleats=2, pleat_depth=0.14, thick=0.24, face_dir=-1.0
        )
        # Gold edge piping & lower star emblem on each stole
        robe_lower.spline_tube(
            [(side * 1.45, 17.2, -3.62), (side * 2.30, 11.0, -4.92), (side * 3.95, 5.3, -6.02),
             (side * 4.82, 7.8, -5.22), (side * 3.32, 17.2, -3.12)],
            [0.16, 0.18, 0.22, 0.18, 0.16], 6, "gold", samples=2
        )
        robe_lower.gem((side * 3.65, 8.2, -5.68), 0.45, 0.65, 0.22, 6, "gold_bright")

    # --- TORSO (ornate golden waist girdle + ivory bodice) ---
    torso = gm.bone("torso", (0.0, 17.2, 0.0), parent="root")
    torso.lathe([(16.8, 4.12), (18.8, 4.25), (20.8, 4.65), (22.4, 5.05)], 18, "robe_ivory", sz=0.84)
    # Ornate sculpted golden waist girdle with pointed V-clasp
    torso.lathe([(17.0, 4.35), (18.2, 4.55), (19.4, 4.42)], 18, "gold", sz=0.86)
    torso.spline_tube(
        [(-4.35, 18.8, 0.4), (-3.8, 18.5, -2.2), (-2.0, 17.8, -3.6), (0.0, 16.6, -4.15),
         (2.0, 17.8, -3.6), (3.8, 18.5, -2.2), (4.35, 18.8, 0.4)],
        [0.32, 0.36, 0.42, 0.48, 0.42, 0.36, 0.32], 8, "gold_bright", samples=3
    )
    # Upper twin midnight-indigo stole bands rising from girdle to shoulder mantle
    for side in (-1.0, 1.0):
        torso.cloth_drape(
            [
                ((side * 2.45, 22.8, -3.35), 0.95, 0.28),
                ((side * 2.38, 20.2, -3.45), 0.98, 0.30),
                ((side * 2.32, 17.6, -3.40), 1.02, 0.30),
            ],
            "stole_indigo", cols=7, pleats=1, pleat_depth=0.10, thick=0.22, face_dir=-1.0
        )

    # --- CHEST (Tailored royal indigo ceremonial shoulder mantle with delicate sculpted gold filigree trim) ---
    chest = gm.bone("chest", (0.0, 21.8, 0.0), parent="torso")
    chest.lathe([(21.8, 4.95), (24.0, 5.45), (25.8, 4.85), (26.8, 3.35)], 14, "robe_ivory", sz=0.82)
    # Tailored midnight-indigo shoulder capelet draping naturally over shoulders & upper chest
    chest.lathe(
        [(20.8, 6.9), (22.4, 6.6), (24.2, 5.8), (25.6, 4.6), (26.6, 3.5)],
        14, "hood_indigo", sz=0.78, pleat_amp=0.04, pleat_freq=10
    )
    # Sculpted curved golden collar ring & V-piping hugging the indigo mantle cleanly (no stiff flat wedge!)
    chest.torus((0.0, 25.8, -0.1), 4.15, 0.34, 20, 6, "gold_bright", tilt=(86, 0, 0))
    for side in (-1.0, 1.0):
        chest.filigree_scroll(
            [
                (0.0, 21.0, -4.35),
                (side * 2.2, 22.8, -4.30),
                (side * 4.6, 24.4, -3.15),
                (side * 6.5, 25.1, -0.30),
                (side * 4.7, 24.3, 3.05),
                (0.0, 21.4, 4.15),
            ],
            0.30, "gold_bright", segs=6
        )
        chest.filigree_scroll(
            [(side * 2.4, 25.6, -2.1), (side * 4.4, 25.4, -1.2), (side * 6.1, 24.9, -0.1), (side * 4.5, 25.0, 1.4)],
            0.22, "gold", segs=6
        )
    # Refined central golden astrolabe brooch clasp on chest
    chest.starburst_relief((0.0, 23.4, -4.55), 0.72, 1.85, 8, 0.38, "gold_bright", face_dir=-1.0)
    chest.gem((0.0, 23.4, -4.78), 0.50, 0.75, 0.36, 6, "star_crystal")

    # --- CLOAK_0 & CLOAK_1 (Sweeping starry midnight-indigo constellation back cloak) ---
    cloak_0 = gm.bone("cloak_0", (0.0, 25.0, 3.2), parent="chest")
    cloak_0.cloth_drape(
        [
            ((0.0, 25.0, 3.2), 6.8, 1.25),
            ((0.0, 21.8, 3.9), 8.2, 1.45),
            ((0.0, 18.2, 4.5), 9.6, 1.65),
            ((0.0, 14.5, 5.0), 10.8, 1.80),
        ],
        "cloak_stars", cols=15, pleats=6, pleat_depth=0.52, thick=0.26, face_dir=1.0
    )
    cloak_1 = gm.bone("cloak_1", (0.0, 14.5, 5.0), parent="cloak_0")
    cloak_1.cloth_drape(
        [
            ((0.0, 14.5, 5.0), 10.8, 1.80),
            ((0.0, 10.8, 5.5), 12.0, 1.92),
            ((0.0, 7.2, 5.9), 13.0, 1.98),
            ((0.0, 4.4, 6.2), 13.6, 1.95),
        ],
        "cloak_stars", cols=15, pleats=6, pleat_depth=0.62, thick=0.24, face_dir=1.0
    )
    # Ornate gold outer cloak edge & lower hem piping framing the constellation cloak cleanly
    cloak_1.spline_tube(
        [
            (-6.8, 25.0, 3.2), (-10.8, 14.5, 5.0), (-13.6, 4.5, 6.2),
            (-9.2, 5.0, 7.6), (-4.5, 4.5, 8.2),
            (0.0, 4.3, 8.4),
            (4.5, 4.5, 8.2), (9.2, 5.0, 7.6),
            (13.6, 4.5, 6.2), (10.8, 14.5, 5.0), (6.8, 25.0, 3.2),
        ],
        [0.20, 0.22, 0.26, 0.26, 0.26, 0.28, 0.26, 0.26, 0.26, 0.22, 0.20], 6, "gold", samples=2
    )

    # --- NECK ---
    neck = gm.bone("neck", (0.0, 26.6, 0.0), parent="chest")
    neck.lathe([(25.8, 2.75), (27.2, 2.45), (28.4, 2.35)], 14, "shadow_void", sz=0.95)
    neck.torus((0.0, 26.5, 0.0), 3.25, 0.36, 18, 6, "gold_bright", tilt=(90, 0, 0))

    # --- HEAD (Deep pointed midnight-indigo hood, recessed pure-black shadow face, glowing cyan eyes, lunar brow filigree) ---
    head = gm.bone("head", (0.0, 28.0, 0.0), parent="neck")
    # Deep recessed pure-black shadow face cavity sphere/oval
    head.lathe(
        [(26.8, 1.85), (28.2, 2.55), (29.8, 2.75), (31.4, 2.40), (32.4, 1.35)],
        16, "shadow_void", center=(0.0, 0.0, -0.35), sz=1.08
    )
    # Sculpted deep pointed midnight-indigo hood cowl wrapping back, sides, and pointed gothic peak over brow
    hood_rings = []
    # Build open-front gothic cowl hood from front-brim (i=0) sweeping back to crown (i=7)
    hood_stations = [
        (0.0, -3.15, 29.8, 3.65, 3.85),   # front brim opening
        (0.0, -2.25, 30.0, 4.15, 4.25),   # brow swell
        (0.0, -0.60, 30.2, 4.35, 4.35),   # mid crown
        (0.0,  1.20, 30.1, 4.15, 4.05),   # rear crown
        (0.0,  2.75, 29.8, 3.55, 3.40),   # back taper
        (0.0,  3.85, 29.4, 2.55, 2.35),   # rear gather
        (0.0,  4.45, 29.0, 1.15, 1.05),   # back close
    ]
    n_arc = 13
    for idx, (cx, cz, cy, rx, ry) in enumerate(hood_stations):
        ring = []
        peak_boost = 1.45 if idx <= 2 else (1.10 if idx == 3 else 0.55)
        for j in range(n_arc):
            # Angle from bottom-left (-115 deg) over top (+90 deg) to bottom-right (-65 deg -> 295 deg)
            # Parameterize u in [-1, 1], theta from -2.15 rad to +2.15 rad around +Y (top = 0)
            u = (j / (n_arc - 1)) * 2.0 - 1.0
            ang = u * 2.18  # 0 is straight up (+Y)
            px = cx + math.sin(ang) * rx
            # Pointed Gothic arch at top (cos(ang) sharpened)
            py = cy + math.cos(ang) * ry + peak_boost * (max(0.0, math.cos(ang)) ** 3.0)
            pz = cz - 0.55 * (max(0.0, math.cos(ang)) ** 2.0) if idx == 0 else cz
            ring.append((px, py, pz))
        hood_rings.append(ring)
    head._add_grid(hood_rings, "hood_indigo", closed_u=False, double_sided=True)
    # Cap rear of hood cleanly
    head.gem((0.0, 29.3, 4.15), 2.1, 2.2, 1.35, 8, "hood_indigo")

    # Heavy engraved golden border trim framing the Gothic pointed hood brim!
    brim_pts = hood_rings[0]
    head.spline_tube(brim_pts, [0.34] * len(brim_pts), 5, "gold_bright", samples=1)
    # Inner subtle gold filigree trim line slightly inset
    inner_brim = [(p[0] * 0.90, p[1] - 0.18, p[2] + 0.18) for p in brim_pts[1:-1]]
    head.spline_tube(inner_brim, [0.16] * len(inner_brim), 4, "gold", samples=1)
    # Lower hood cowl draping into collar
    head.torus((0.0, 27.0, 0.2), 3.35, 0.72, 12, 3, "hood_indigo", tilt=(90, 0, 0))

    # Glowing twin starlight-cyan almond eyes set cleanly inside the shadow cavity
    for side in (-1.0, 1.0):
        head.gem((side * 1.12, 29.75, -3.18), 0.52, 0.24, 0.26, 8, "eye_glow", tilt=(0, 0, side * 12))

    # Delicate GOLDEN LUNAR-CRESCENT BROW FILIGREE ORNAMENT on forehead!
    crescent_pts = [
        (-1.15, 31.35, -3.25),
        (-0.72, 30.82, -3.42),
        (0.0,   30.65, -3.48),
        (0.72,  30.82, -3.42),
        (1.15,  31.35, -3.25),
    ]
    head.spline_tube(crescent_pts, [0.10, 0.16, 0.20, 0.16, 0.10], 6, "gold_bright", samples=3)
    head.gem((0.0, 31.42, -3.38), 0.26, 0.34, 0.18, 6, "gold_bright")
    # Delicate brow vertical filigree drops
    head.spline_tube([(0.0, 32.35, -3.22), (0.0, 31.65, -3.36)], [0.12, 0.10], 5, "gold_bright", samples=2)

    # --- HOOD_TIP (Gracefully curving pointed hood tail sweeping back) ---
    hood_tip = gm.bone("hood_tip", (0.0, 32.2, 2.8), parent="head")
    hood_tip.spline_tube(
        [
            (0.0, 32.6, 2.0),
            (0.0, 32.8, 4.4),
            (0.0, 31.6, 6.4),
            (0.0, 29.6, 7.6),
            (0.0, 28.0, 8.0),
        ],
        [1.95, 1.48, 0.96, 0.48, 0.14], 12, "hood_indigo", samples=3
    )

    # --- SLEEVES & HANDS ---
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        sl = gm.bone(f"sleeve_{sfx}", (side * 5.8, 24.2, -0.2), parent="chest")
        # Gracefully tapered draped ivory bell-sleeve
        hand_y = 17.6 if side < 0 else 18.8
        hand_z = -1.6 if side < 0 else -2.4
        hand_x = side * (8.6 if side < 0 else 8.8)
        sl.spline_tube(
            [
                (side * 5.2, 24.3, -0.2),
                (side * 6.7, 21.6, -0.8),
                (side * 7.9, 19.3, -1.5),
                (hand_x, hand_y + 0.4, hand_z),
            ],
            [1.82, 2.22, 2.52, 2.28], 10, "robe_ivory", samples=3, sx=1.0, sz=1.14
        )
        # Hanging bell-drape lower sleeve lip
        sl.feather(
            (side * 7.6, 19.8, -0.8), (side * 8.4, 14.0, -0.4), (side * 0.5, -1.0, 0.7),
            2.10, 0.48, "robe_ivory", segs=4
        )
        # Embroidered golden sleeve cuff band wrapped naturally along sleeve opening
        sl.spline_tube(
            [
                (hand_x - side * 1.05, hand_y + 1.45, hand_z + 0.50),
                (hand_x - side * 0.42, hand_y + 0.85, hand_z + 0.22),
                (hand_x + side * 0.10, hand_y + 0.35, hand_z - 0.05),
            ],
            [2.48, 2.38, 2.30], 10, "gold", samples=2, sx=1.0, sz=1.14, cap_start=False, cap_end=False
        )

        # Sculpted smooth ivory hand
        hd = gm.bone(f"hand_{sfx}", (hand_x, hand_y, hand_z), parent=f"sleeve_{sfx}")
        hd.add_rounded_cap((hand_x + side * 0.6, hand_y - 0.5, hand_z - 0.4), 0.90, 1.08, 0.62, "skin_ivory",
                           segs=8, rings=4, tilt=(18, side * -12, side * -22))
        # 4 graceful fingers + thumb
        for fi, foff in enumerate((-0.42, -0.14, 0.14, 0.42)):
            if side < 0:
                # Left hand open in mystical blessing gesture
                hd.spline_tube(
                    [
                        (hand_x + side * 0.8, hand_y - 1.1, hand_z - 0.4 + foff),
                        (hand_x + side * 1.15, hand_y - 2.0, hand_z - 0.6 + foff * 1.2),
                        (hand_x + side * 1.35, hand_y - 2.75, hand_z - 0.5 + foff * 1.3),
                    ],
                    [0.20, 0.16, 0.11], 4, "skin_ivory", samples=1
                )
            else:
                # Right hand curled around the scepter shaft
                hd.spline_tube(
                    [
                        (hand_x + side * 0.7, hand_y - 0.5 + foff * 0.9, hand_z - 0.3),
                        (hand_x + side * 1.25, hand_y - 0.5 + foff * 0.9, hand_z - 0.7),
                        (hand_x + side * 0.95, hand_y - 0.5 + foff * 0.9, hand_z - 1.0),
                    ],
                    [0.21, 0.17, 0.13], 4, "skin_ivory", samples=1
                )

    # --- STAFF (Slender golden Starlight Astrolabe Scepter in Right Hand) ---
    staff = gm.bone("staff", (9.8, 18.4, -2.8), parent="hand_r")
    sx, sz = 9.8, -2.8
    # Slender tapered golden staff shaft (y=5.4 to y=26.6)
    staff.lathe(
        [(5.4, 0.38), (11.0, 0.46), (18.4, 0.52), (24.0, 0.48), (26.6, 0.62)],
        8, "gold", center=(sx, 0.0, sz)
    )
    # Bottom pointed golden finial cap
    staff.lathe([(3.6, 0.06), (4.8, 0.52), (5.6, 0.68), (6.4, 0.46)], 8, "gold_bright", center=(sx, 0.0, sz))
    # Sculpted ornate astrolabe neck collar below head (y=25.5 to y=28.0)
    staff.lathe(
        [(25.4, 0.52), (26.3, 1.15), (27.1, 0.68), (27.9, 1.32), (28.5, 0.55)],
        8, "gold_bright", center=(sx, 0.0, sz)
    )
    # Astrolabe center at (sx, 32.0, sz)
    ac = (sx, 32.0, sz)
    # Open crescent-scroll outer golden cradle ring
    cradle_pts = []
    for k in range(13):
        # Arc from -140 deg to +115 deg leaving an artistic open crescent gap
        ang = math.radians(-140 + k * (255.0 / 12.0))
        cradle_pts.append((ac[0] + math.cos(ang) * 3.55, ac[1] + math.sin(ang) * 3.55, ac[2]))
    staff.spline_tube(cradle_pts, [0.34] * len(cradle_pts), 5, "gold_bright", samples=1)
    # 2 tilted intersecting thin brass armillary rings cradling the star crystal
    staff.torus(ac, 3.15, 0.20, 14, 3, "gold", tilt=(32, 24, -18))
    staff.torus(ac, 2.75, 0.18, 14, 3, "gold_bright", tilt=(-44, 52, 22))
    # Small golden orbital star-nodes along outer cradle
    for ang_deg in (-90, 0, 90, 180):
        a = math.radians(ang_deg)
        staff.gem((ac[0] + math.cos(a) * 3.85, ac[1] + math.sin(a) * 3.85, ac[2]), 0.34, 0.34, 0.34, 4, "gold_bright")
    # Glowing faceted multi-pointed blue-white STAR CRYSTAL floating in center!
    staff.gem(ac, 1.25, 2.45, 1.25, 6, "star_crystal")
    staff.gem(ac, 2.35, 1.15, 1.15, 6, "star_crystal")
    staff.gem(ac, 1.15, 1.15, 2.20, 6, "star_crystal")
    # Diagonal secondary crystal spikes for true 8-pointed star silhouette
    staff.gem(ac, 1.85, 0.72, 0.72, 4, "star_crystal", tilt=(0, 0, 45))
    staff.gem(ac, 1.85, 0.72, 0.72, 4, "star_crystal", tilt=(0, 0, -45))
    # Floating diamond crystal finial tip hovering above the crescent cradle!
    staff.gem((ac[0], ac[1] + 5.25, ac[2]), 0.72, 1.48, 0.72, 4, "star_crystal")

    # --- PRAYER_RING (Floating engraved golden celestial armillary halo + 7 cyan diamond star-gems) ---
    pr = gm.bone("prayer_ring", (0.0, 30.2, 4.2), parent="chest")
    hc = (0.0, 30.2, 4.2)
    # Outer & inner concentric sculpted golden halo rings
    pr.torus(hc, 9.9, 0.40, 18, 3, "gold_bright", tilt=(6, 0, 0))
    pr.torus(hc, 8.5, 0.26, 16, 3, "gold", tilt=(6, 0, 0))
    # Delicate filigree wave lattice weaving between outer and inner halo rings
    lattice_pts = []
    n_lat = 28
    for i in range(n_lat + 1):
        a = 2.0 * math.pi * i / n_lat
        r_wave = 9.2 + 0.56 * math.sin(14.0 * a)
        pt = rot_xyz((hc[0] + math.cos(a) * r_wave, hc[1] + math.sin(a) * r_wave, hc[2]), 6, 0, 0, hc)
        lattice_pts.append(pt)
    pr.spline_tube(lattice_pts, [0.14] * len(lattice_pts), 4, "gold", samples=1, cap_start=False, cap_end=False)

    # 7 glowing cyan diamond star-gems in pointed golden bezels radiating around the halo!
    gem_angles = [90, 54, 18, -18, 126, 162, 198]
    for deg in gem_angles:
        a = math.radians(deg)
        ca, sa = math.cos(a), math.sin(a)
        g_pos = rot_xyz((hc[0] + ca * 9.9, hc[1] + sa * 9.9, hc[2]), 6, 0, 0, hc)
        pr.gem(g_pos, 1.00, 1.88, 0.46, 4, "gold_bright", tilt=(6, 0, deg - 90))
        g_front = rot_xyz((hc[0] + ca * 9.9, hc[1] + sa * 9.9, hc[2] - 0.16), 6, 0, 0, hc)
        pr.gem(g_front, 0.68, 1.42, 0.50, 4, "star_crystal", tilt=(6, 0, deg - 90))
        p_in = rot_xyz((hc[0] + ca * 10.6, hc[1] + sa * 10.6, hc[2]), 6, 0, 0, hc)
        p_out = rot_xyz((hc[0] + ca * 12.6, hc[1] + sa * 12.6, hc[2]), 6, 0, 0, hc)
        pr.feather(p_in, p_out, (0.0, 0.0, 0.0), 0.50, 0.22, "gold_bright", segs=2)

    gm.save(ASSETS_V4 / "geo/entity/astral_acolyte.geo.json")
    if geo_only:
        return
    at.save(ASSETS / "textures/entity/astral_acolyte.png", ASSETS / "textures/entity/astral_acolyte_glowmask.png")

    # Animations: idle, chant, starfall
    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 3.2,
                "bones": {
                    "root": {"position": {"0.0": [0, 0, 0], "1.6": [0, 2.4, 0], "3.2": [0, 0, 0]}},
                    "robe_lower": {"rotation": {"0.0": [0, 0, 0], "1.6": [3.5, 0, 0], "3.2": [0, 0, 0]}},
                    "cloak_0": {"rotation": {"0.0": [4.0, 0, 0], "1.6": [9.5, 0, 0], "3.2": [4.0, 0, 0]}},
                    "cloak_1": {"rotation": {"0.0": [5.0, 0, 0], "1.6": [12.0, 0, 0], "3.2": [5.0, 0, 0]}},
                    "head": {"rotation": {"0.0": [0, 0, 0], "1.6": [-2.5, 4.0, 0], "3.2": [0, 0, 0]}},
                    "hood_tip": {"rotation": {"0.0": [0, 0, 0], "1.6": [5.0, 0, 3.0], "3.2": [0, 0, 0]}},
                    "sleeve_l": {"rotation": {"0.0": [0, 0, 0], "1.6": [-4.0, 0, -5.0], "3.2": [0, 0, 0]}},
                    "sleeve_r": {"rotation": {"0.0": [0, 0, 0], "1.6": [-3.0, 0, 4.0], "3.2": [0, 0, 0]}},
                    "staff": {"position": {"0.0": [0, 0, 0], "1.6": [0, 0.8, 0], "3.2": [0, 0, 0]}},
                    "prayer_ring": {"rotation": {"0.0": [0, 0, 0], "3.2": [0, 0, 360]}},
                },
            },
            "chant": {
                "loop": True,
                "animation_length": 1.6,
                "bones": {
                    "root": {"position": {"0.0": [0, 2.2, 0], "0.8": [0, 4.8, 0], "1.6": [0, 2.2, 0]}},
                    "chest": {"rotation": {"0.0": [-4, 0, 0], "0.8": [-8, 0, 0], "1.6": [-4, 0, 0]}},
                    "head": {"rotation": {"0.0": [-8, 0, 0], "0.8": [-14, 0, 0], "1.6": [-8, 0, 0]}},
                    "sleeve_l": {"rotation": {"0.0": [-32, 0, -24], "0.8": [-48, 0, -34], "1.6": [-32, 0, -24]}},
                    "sleeve_r": {"rotation": {"0.0": [-26, 0, 18], "0.8": [-42, 0, 24], "1.6": [-26, 0, 18]}},
                    "staff": {"position": {"0.0": [0, 1.0, 0], "0.8": [0, 3.8, 0], "1.6": [0, 1.0, 0]}},
                    "cloak_0": {"rotation": {"0.0": [12, 0, 0], "0.8": [20, 0, 0], "1.6": [12, 0, 0]}},
                    "cloak_1": {"rotation": {"0.0": [14, 0, 0], "0.8": [24, 0, 0], "1.6": [14, 0, 0]}},
                    "prayer_ring": {"rotation": {"0.0": [0, 0, 0], "1.6": [0, 0, 720]}},
                },
            },
            "starfall": {
                "animation_length": 1.25,
                "bones": {
                    "root": {
                        "position": {
                            "0.0": [0, 0, 0],
                            "0.35": [0, 6.2, 0],
                            "0.75": [0, 4.5, 0],
                            "1.25": [0, 0, 0],
                        }
                    },
                    "chest": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.35": [-14, 0, 0],
                            "0.65": [12, 0, 0],
                            "1.25": [0, 0, 0],
                        }
                    },
                    "sleeve_l": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.35": [-82, 0, -45],
                            "0.65": [-36, 0, -18],
                            "1.25": [0, 0, 0],
                        }
                    },
                    "sleeve_r": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.35": [-88, 0, 32],
                            "0.65": [-24, 0, 12],
                            "1.25": [0, 0, 0],
                        }
                    },
                    "staff": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.35": [-18, 0, 0],
                            "0.65": [28, 0, 0],
                            "1.25": [0, 0, 0],
                        }
                    },
                    "prayer_ring": {
                        "rotation": {"0.0": [0, 0, 0], "0.65": [16, 0, 540], "1.25": [0, 0, 720]}
                    },
                    "cloak_0": {
                        "rotation": {"0.0": [4, 0, 0], "0.35": [28, 0, 0], "0.65": [18, 0, 0], "1.25": [4, 0, 0]}
                    },
                    "cloak_1": {
                        "rotation": {"0.0": [5, 0, 0], "0.35": [34, 0, 0], "0.65": [22, 0, 0], "1.25": [5, 0, 0]}
                    },
                },
            },
        },
    }
    write_json(ASSETS / "animations/entity/astral_acolyte.animation.json", anim)


if __name__ == "__main__":
    geo_only = "--geo-only" in sys.argv
    print("Building Solar Sentinel & Astral Acolyte AAA models (duality_v4)...")
    build_solar_sentinel(geo_only=geo_only)
    build_astral_acolyte(geo_only=geo_only)
    print("Done.")
