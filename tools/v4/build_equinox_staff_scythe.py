#!/usr/bin/env python3
"""AAA Sculpt & 1024x1024 Material Builder for Equinox Staff-Scythe (`duality_v4`).

Matches `concept_01_equinox_scythe` 1:1:
  - Staff form: fluted obsidian-and-gold polearm shaft, diamond spear-butt pommel,
    crimson cross-stitched leather grip, twin multi-feathered golden angel wings,
    28-segment engraved sunburst outer ring with 4 cardinal diamond spear-spikes &
    4 diagonal sun-rays, and blazing multi-faceted golden sun crystal with crossing
    gold atom/gimbal orbits.
  - Scythe form: notched golden crescent-ring jaw cradling a dark abyssal eclipsed orb,
    upright golden crown spire, fierce curved silver-obsidian rear counter-beak blade (-X),
    and huge 38px sweeping ~108 deg concave Reaper War-Scythe blade (+X curving down)
    with dark obsidian-violet fuller, hairline gold bevel, gleaming razor silver-violet
    cutting edge, and 3D openwork golden filigree S-scrolls & lunar crescent along the
    outer dorsal spine.

Outputs:
  - src/main/resources/assets/duality_v4/geo/item/equinox_staff_scythe.geo.json
  - src/main/resources/assets/duality/textures/entity/equinox_staff_scythe.png
  - src/main/resources/assets/duality/textures/entity/equinox_staff_scythe_glowmask.png
  - src/main/resources/assets/duality/animations/item/equinox_staff_scythe.animation.json
"""
from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import List, Tuple

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aaa_mesh_lib import (  # noqa: E402
    AAAGeoModel,
    AAABoneMesh,
    ASSETS,
    ASSETS_V4,
    StudioAtlas1024,
    Vec3,
    bezier3,
    lerp,
    lerp_v3,
    rot_xyz,
    v_add,
    v_norm,
    v_scale,
    v_sub,
    write_json,
)


def build_atlas() -> StudioAtlas1024:
    atlas = StudioAtlas1024()
    atlas.add_gold(
        "gold_filigree",
        dk=(86, 52, 12),
        md=(218, 168, 54),
        hi=(255, 242, 174),
        filigree=True,
        glow=0.0,
    )
    atlas.add_gold(
        "gold_polished",
        dk=(102, 64, 16),
        md=(232, 184, 68),
        hi=(255, 248, 198),
        filigree=False,
        glow=0.16,
    )
    atlas.add_metal(
        "obsidian_shaft",
        dk=(14, 13, 20),
        md=(38, 36, 50),
        hi=(96, 90, 114),
        trim_hairline=(224, 178, 66),
        scratched=True,
    )
    atlas.add_leather_stitched(
        "leather_grip",
        dk=(56, 14, 22),
        md=(128, 28, 38),
        hi=(178, 58, 60),
        stitch=(238, 192, 82),
    )
    atlas.add_crystal(
        "solar_crystal",
        dk=(218, 138, 24),
        md=(255, 214, 84),
        core=(255, 252, 224),
        glow_amt=245,
    )
    atlas.add_eclipse_orb("eclipse_orb")
    atlas.add_metal(
        "scythe_steel",
        dk=(20, 18, 34),
        md=(70, 62, 102),
        hi=(232, 222, 255),
        glow_edge=(216, 188, 255),
        fuller=True,
        trim_hairline=(236, 192, 82),
        scratched=True,
    )
    atlas.add_metal(
        "beak_steel",
        dk=(22, 20, 34),
        md=(86, 82, 116),
        hi=(224, 222, 248),
        glow_edge=(198, 176, 255),
        fuller=True,
        trim_hairline=(226, 184, 74),
        scratched=True,
    )
    atlas.add_feather(
        "feather_gold",
        base=(118, 74, 18),
        mid=(228, 178, 64),
        tip=(255, 244, 180),
        glow_tip=(255, 228, 136),
    )
    atlas.add_metal(
        "filigree_web",
        dk=(12, 10, 20),
        md=(28, 24, 44),
        hi=(62, 52, 86),
        scratched=False,
    )
    return atlas


def add_diamond_spike(
    bone: AAABoneMesh,
    base: Vec3,
    tip: Vec3,
    half_w: float,
    half_t: float,
    mat: str,
    waist_t: float = 0.22,
    waist_scale: float = 1.18,
):
    """Sculpted 4-faceted diamond spear-spike with crisp bevelled ridge."""
    axis = v_sub(tip, base)
    ln = math.sqrt(axis[0] ** 2 + axis[1] ** 2 + axis[2] ** 2)
    if ln < 1e-4:
        return
    ax = v_norm(axis)
    up_hint = (0.0, 0.0, 1.0)
    if abs(ax[2]) > 0.9:
        up_hint = (1.0, 0.0, 0.0)
    side = v_norm((ax[1] * up_hint[2] - ax[2] * up_hint[1],
                   ax[2] * up_hint[0] - ax[0] * up_hint[2],
                   ax[0] * up_hint[1] - ax[1] * up_hint[0]))
    depth = v_norm((ax[1] * side[2] - ax[2] * side[1],
                    ax[2] * side[0] - ax[0] * side[2],
                    ax[0] * side[1] - ax[1] * side[0]))

    stations = [
        (0.0, half_w * 0.62, half_t * 0.72),
        (waist_t, half_w * waist_scale, half_t * 1.05),
        (0.55, half_w * 0.56, half_t * 0.64),
        (0.84, half_w * 0.20, half_t * 0.26),
        (1.0, 0.04, 0.04),
    ]
    rings = []
    for t, w, th in stations:
        c = lerp_v3(base, tip, t)
        rings.append([
            v_add(c, v_scale(side, w)),
            v_add(c, v_scale(depth, th)),
            v_add(c, v_scale(side, -w)),
            v_add(c, v_scale(depth, -th)),
        ])
    bone._add_grid(rings, mat, cap_start=True, cap_end=True)


def build_root_shaft(bone: AAABoneMesh):
    """Slender fluted 16-segment obsidian-black & burnished-gold polearm shaft (-20..+26)."""
    # 1. Bottom diamond spear-butt pommel (-20.4 .. -13.6)
    pommel_core = [
        (-20.4, 0.04),
        (-18.6, 0.88),
        (-16.2, 1.48),
        (-14.6, 0.92),
        (-13.8, 0.68),
    ]
    bone.lathe(pommel_core, 4, "obsidian_shaft", sx=1.12, sz=0.72)

    # Raised burnished-gold diamond edge ribs framing the spear-butt pommel
    for side_x in (-1.0, 1.0):
        pts = [
            (0.0, -20.5, 0.0),
            (side_x * 0.92, -18.5, 0.0),
            (side_x * 1.56, -16.2, 0.0),
            (side_x * 0.82, -14.2, 0.0),
        ]
        bone.spline_tube(pts, [0.10, 0.22, 0.26, 0.20], 6, "gold_polished", samples=3)
    for side_z in (-1.0, 1.0):
        pts = [
            (0.0, -20.3, 0.0),
            (0.0, -16.2, side_z * 1.08),
            (0.0, -14.0, side_z * 0.62),
        ]
        bone.spline_tube(pts, [0.09, 0.20, 0.18], 6, "gold_polished", samples=3)

    # Pommel stepped gold collar (-14.1 .. -12.4)
    bone.lathe(
        [
            (-14.1, 0.82),
            (-13.7, 1.24),
            (-13.3, 0.96),
            (-12.9, 1.12),
            (-12.4, 0.72),
        ],
        16,
        "gold_filigree",
    )

    # 2. Lower fluted obsidian shaft (-12.5 .. -5.0)
    bone.lathe(
        [
            (-12.5, 0.68),
            (-10.5, 0.60),
            (-8.5, 0.58),
            (-6.5, 0.62),
            (-5.0, 0.68),
        ],
        16,
        "obsidian_shaft",
        pleat_amp=0.075,
        pleat_freq=8,
    )
    # 4 vertical burnished-gold inlay flutes along lower shaft
    for k in range(4):
        a = k * math.pi * 0.5
        ca, sa = math.cos(a), math.sin(a)
        bone.spline_tube(
            [(ca * 0.66, -12.3, sa * 0.66), (ca * 0.60, -8.8, sa * 0.60), (ca * 0.66, -5.2, sa * 0.66)],
            [0.14, 0.10, 0.14],
            6,
            "gold_polished",
            samples=3,
        )

    # Lower grip guard collar (-5.3 .. -4.2)
    bone.lathe(
        [
            (-5.3, 0.74),
            (-5.0, 1.16),
            (-4.7, 0.92),
            (-4.4, 1.18),
            (-4.2, 0.80),
        ],
        16,
        "gold_filigree",
    )

    # 3. Crimson cross-stitched leather grip (-4.3 .. +8.7)
    bone.lathe(
        [
            (-4.3, 0.74),
            (-1.0, 0.78),
            (2.2, 0.80),
            (5.5, 0.78),
            (8.7, 0.75),
        ],
        16,
        "leather_grip",
    )
    # Subtle raised golden cross-wrap accent bands at grip thirds
    for gy in (-1.2, 2.2, 5.6):
        bone.torus((0.0, gy, 0.0), 0.80, 0.09, 16, 6, "gold_polished", tilt=(90, 0, 0))

    # Upper grip guard collar (+8.6 .. +9.7)
    bone.lathe(
        [
            (8.6, 0.80),
            (8.9, 1.22),
            (9.2, 0.96),
            (9.5, 1.24),
            (9.7, 0.76),
        ],
        16,
        "gold_filigree",
    )

    # 4. Upper fluted obsidian shaft (+9.6 .. +19.8)
    bone.lathe(
        [
            (9.6, 0.72),
            (12.2, 0.64),
            (15.0, 0.64),
            (17.6, 0.70),
            (19.8, 0.86),
        ],
        16,
        "obsidian_shaft",
        pleat_amp=0.075,
        pleat_freq=8,
    )
    for k in range(4):
        a = k * math.pi * 0.5
        ca, sa = math.cos(a), math.sin(a)
        bone.spline_tube(
            [(ca * 0.72, 9.8, sa * 0.72), (ca * 0.66, 14.8, sa * 0.66), (ca * 0.84, 19.6, sa * 0.84)],
            [0.14, 0.10, 0.15],
            6,
            "gold_polished",
            samples=3,
        )

    # 5. Sculpted upper collar socket & gothic neck (+19.5 .. +26.2)
    bone.lathe(
        [
            (19.5, 0.86),
            (19.9, 1.38),
            (20.4, 1.04),
            (20.8, 1.26),
            (21.2, 0.96),
        ],
        16,
        "gold_filigree",
    )
    # Flared dark obsidian neck housing
    bone.lathe(
        [
            (21.0, 0.96),
            (22.6, 0.88),
            (24.0, 1.18),
            (25.0, 1.56),
        ],
        16,
        "obsidian_shaft",
        sx=1.08,
        sz=0.92,
    )
    # Front & back golden starburst emblem on the neck (matches concept_01)
    for fz in (-1.0, 1.0):
        bone.starburst_relief((0.0, 22.8, fz * 0.95), 0.36, 1.10, 8, 0.24, "gold_polished", face_dir=fz)
    # Crowned upper socket collar (+24.6 .. +26.4)
    bone.lathe(
        [
            (24.6, 1.48),
            (25.1, 1.98),
            (25.6, 1.62),
            (26.1, 1.84),
            (26.5, 1.20),
        ],
        16,
        "gold_filigree",
        sx=1.12,
        sz=0.96,
    )


def build_staff_wings(bone: AAABoneMesh):
    """Twin multi-feathered sculpted golden angel wings curving outward under the solar head."""
    # Central golden clasp uniting both wings at the collar
    bone.lathe(
        [(25.6, 1.25), (26.3, 1.72), (27.1, 1.35), (27.7, 0.85)],
        14,
        "gold_polished",
        sx=1.15,
        sz=0.92,
    )
    bone.gem((0.0, 26.4, -1.25), 0.55, 0.82, 0.42, 8, "solar_crystal")
    bone.gem((0.0, 26.4, 1.25), 0.55, 0.82, 0.42, 8, "solar_crystal")

    for side in (-1.0, 1.0):
        # Sculpted golden wing-shoulder scroll arch
        bone.filigree_scroll(
            [
                (side * 1.1, 25.4, 0.0),
                (side * 3.0, 26.4, 0.0),
                (side * 4.8, 28.0, 0.0),
                (side * 6.0, 29.8, 0.0),
            ],
            0.34,
            "gold_polished",
            segs=8,
        )
        # Tier 1: 6 primary sweeping sculpted angel feathers fanning outward & upward
        primary_specs = [
            # (root_x, root_y, tip_x, tip_y, bow_x, bow_y, width, thick, z_off)
            (1.6, 26.2, 7.6, 33.4, 2.0, -0.6, 0.96, 0.28, 0.05),
            (1.9, 25.9, 8.8, 31.6, 1.9, -0.7, 0.94, 0.27, -0.04),
            (2.0, 25.5, 9.2, 29.4, 1.7, -0.8, 0.88, 0.25, 0.06),
            (1.9, 25.1, 8.4, 27.2, 1.4, -0.7, 0.80, 0.24, -0.05),
            (1.7, 24.7, 7.1, 25.2, 1.1, -0.6, 0.72, 0.22, 0.04),
            (1.4, 24.3, 5.4, 23.6, 0.8, -0.5, 0.62, 0.20, -0.03),
        ]
        for rx, ry, tx, ty, bx, by, w, th, zo in primary_specs:
            bone.feather(
                (side * rx, ry, zo),
                (side * tx, ty, zo * 0.5),
                (side * bx, by, zo * 1.4),
                w,
                th,
                "feather_gold",
                segs=8,
            )
        # Tier 2: 4 overlapping inner covert feathers (front & back depth relief)
        covert_specs = [
            (1.5, 25.8, 5.6, 30.2, 1.2, -0.4, 0.74, 0.20),
            (1.7, 25.4, 6.2, 28.4, 1.1, -0.5, 0.70, 0.19),
            (1.6, 25.0, 5.8, 26.6, 1.0, -0.5, 0.64, 0.18),
            (1.4, 24.6, 4.7, 24.9, 0.8, -0.4, 0.56, 0.16),
        ]
        for fz in (-0.42, 0.42):
            for rx, ry, tx, ty, bx, by, w, th in covert_specs:
                bone.feather(
                    (side * rx, ry, fz),
                    (side * tx, ty, fz * 0.75),
                    (side * bx, by, fz * 0.5),
                    w,
                    th,
                    "gold_polished",
                    segs=6,
                )


def build_solar_orb_inner(bone: AAABoneMesh):
    """Radiant multi-faceted golden sun crystal + inner beveled ring + crossing atom/gimbal orbits."""
    cy = 34.5
    # Radiant multi-faceted sun crystal core (clean glowing golden polyhedral gem)
    bone.gem((0.0, cy, 0.0), 2.35, 2.55, 2.35, 8, "solar_crystal")
    bone.gem((0.0, cy, 0.0), 2.10, 2.10, 2.10, 8, "solar_crystal", tilt=(35, 22.5, 35))

    # Inner beveled golden ring framing the sun crystal
    bone.torus((0.0, cy, 0.0), 3.35, 0.26, 24, 8, "gold_polished", diamond=True)

    # Crossing gold atom / gimbal orbital rings (matching concept_01 left!)
    bone.torus((0.0, cy, 0.0), 4.45, 0.24, 28, 8, "gold_polished", tilt=(32, 26, 38), diamond=True)
    bone.torus((0.0, cy, 0.0), 4.45, 0.24, 28, 8, "gold_polished", tilt=(-32, -26, -38), diamond=True)
    # Subtle inner diagonal halo ring for 3D richness
    bone.torus((0.0, cy, 0.0), 3.95, 0.16, 24, 6, "gold_polished", tilt=(58, -18, 12))


def build_solar_orb_outer(bone: AAABoneMesh):
    """Engraved 28-segment sunburst outer ring + 4 cardinal diamond spear-spikes + 4 diagonal rays."""
    cy = 34.5
    # Main engraved 28-segment beveled golden outer sunburst ring
    bone.torus((0.0, cy, 0.0), 6.15, 0.72, 28, 10, "gold_filigree", diamond=True)
    # Recessed inner & outer stepped rim moldings for AAA metallic highlight crispness
    bone.torus((0.0, cy, 0.0), 5.38, 0.30, 28, 8, "gold_polished", diamond=True)
    bone.torus((0.0, cy, 0.0), 6.82, 0.22, 28, 6, "gold_polished")

    # 8 ornamental golden compass bosses seated around the ring
    for k in range(8):
        a = k * math.pi * 0.25
        bx = math.cos(a) * 6.15
        by = cy + math.sin(a) * 6.15
        for fz in (-0.65, 0.65):
            bone.gem((bx, by, fz), 0.42, 0.42, 0.26, 6, "gold_polished")

    # 4 dramatic cardinal diamond spear-spikes (long top, sleek left/right, sculpted bottom)
    # Top cardinal spear-spike (+Y) — tall and majestic!
    add_diamond_spike(bone, (0.0, cy + 5.8, 0.0), (0.0, cy + 16.2, 0.0), 1.38, 0.72, "gold_polished", waist_t=0.20)
    add_diamond_spike(bone, (0.0, cy + 6.4, 0.0), (0.0, cy + 13.8, 0.0), 0.72, 0.88, "obsidian_shaft", waist_t=0.22)

    # Left (-X) & Right (+X) sleek cardinal diamond spear-spikes
    for sx in (-1.0, 1.0):
        add_diamond_spike(bone, (sx * 5.8, cy, 0.0), (sx * 14.0, cy, 0.0), 1.12, 0.64, "gold_polished", waist_t=0.20)
        add_diamond_spike(bone, (sx * 6.3, cy, 0.0), (sx * 11.8, cy, 0.0), 0.56, 0.76, "obsidian_shaft", waist_t=0.22)

    # Bottom (-Y) sculpted connecting spire into the staff collar
    add_diamond_spike(bone, (0.0, cy - 5.7, 0.0), (0.0, cy - 9.2, 0.0), 1.05, 0.62, "gold_polished", waist_t=0.26)

    # 4 smaller needle-sharp diagonal gold sun-rays (45, 135, 225, 315 deg)
    for deg in (45.0, 135.0, 225.0, 315.0):
        rad = math.radians(deg)
        ca, sa = math.cos(rad), math.sin(rad)
        p0 = (ca * 6.1, cy + sa * 6.1, 0.0)
        p1 = (ca * 11.4, cy + sa * 11.4, 0.0)
        add_diamond_spike(bone, p0, p1, 0.62, 0.36, "gold_polished", waist_t=0.18)


def build_scythe_collar(bone: AAABoneMesh):
    """Notched golden crescent-ring jaw cradling dark abyssal eclipsed orb + crown spire + rear beak (-X)."""
    cy = 32.5
    # 1. Dark abyssal eclipsed orb cradled inside the jaw (planar-UV 3D sphere for perfect centered eclipse corona!)
    orb_r, orb_z = 2.98, 2.10
    rings_u, segs_u = 6, 20
    for fz in (-1.0, 1.0):
        # Concentric spherical dome rings with exact radial planar UVs
        dome_rings = []
        dome_uvs = []
        for ri in range(1, rings_u + 1):
            frac = ri / rings_u
            rr = orb_r * math.sin(frac * math.pi * 0.5)
            zz = fz * orb_z * math.cos(frac * math.pi * 0.5)
            ring_p = []
            ring_uv = []
            for si in range(segs_u):
                ang = 2.0 * math.pi * si / segs_u
                px = math.cos(ang) * rr
                py = cy + math.sin(ang) * rr
                ring_p.append((px, py, zz))
                ring_uv.append((0.5 + 0.46 * (px / orb_r), 0.5 + 0.46 * ((py - cy) / orb_r)))
            dome_rings.append(ring_p)
            dome_uvs.append(ring_uv)
        apex = (0.0, cy, fz * orb_z)
        apex_uv = (0.5, 0.5)
        for si in range(segs_u):
            sn = (si + 1) % segs_u
            bone.add_tri(apex, dome_rings[0][si], dome_rings[0][sn], "eclipse_orb",
                         apex_uv, dome_uvs[0][si], dome_uvs[0][sn], (0.0, 0.0, fz))
        for ri in range(rings_u - 1):
            for si in range(segs_u):
                sn = (si + 1) % segs_u
                bone.add_quad(
                    dome_rings[ri][si], dome_rings[ri + 1][si], dome_rings[ri + 1][sn], dome_rings[ri][sn],
                    "eclipse_orb",
                    dome_uvs[ri][si], dome_uvs[ri + 1][si], dome_uvs[ri + 1][sn], dome_uvs[ri][sn],
                    (0.0, 0.0, fz),
                )
    # Thin radiant violet-gold inner eclipse corona bezel
    bone.torus((0.0, cy, 0.0), 3.25, 0.26, 24, 8, "gold_polished", diamond=True)

    # 2. Notched golden crescent-ring jaw
    bone.torus((0.0, cy, 0.0), 4.65, 0.76, 28, 10, "gold_filigree", diamond=True)
    bone.torus((0.0, cy, 0.0), 3.92, 0.32, 28, 8, "gold_polished")
    bone.torus((0.0, cy, 0.0), 5.32, 0.26, 28, 6, "gold_polished")

    # Gothic jaw collar neck bridging down to the root shaft socket (y = 26.0 .. 28.4)
    bone.lathe(
        [
            (25.8, 1.38),
            (26.6, 1.74),
            (27.5, 1.98),
            (28.3, 1.62),
        ],
        16,
        "gold_filigree",
        sx=1.22,
        sz=0.92,
    )
    # Lower-right gothic jaw fang bracket gripping under the main scythe blade root
    bone.filigree_scroll(
        [
            (0.8, 27.6, 0.0),
            (3.2, 28.4, 0.0),
            (4.8, 29.8, 0.0),
            (5.8, 31.2, 0.0),
        ],
        0.52,
        "gold_polished",
        segs=8,
    )
    # Upper-right jaw clamp gripping the dorsal crest of the scythe blade
    bone.filigree_scroll(
        [
            (1.2, 37.2, 0.0),
            (3.8, 37.8, 0.0),
            (6.4, 38.4, 0.0),
        ],
        0.56,
        "gold_polished",
        segs=8,
    )

    # 3. Sharp upright golden crown spire above the jaw (y = 36.8 .. 44.2)
    add_diamond_spike(bone, (0.0, cy + 4.4, 0.0), (0.0, cy + 12.0, 0.0), 1.24, 0.66, "gold_polished", waist_t=0.22)
    add_diamond_spike(bone, (0.0, cy + 5.0, 0.0), (0.0, cy + 9.8, 0.0), 0.62, 0.78, "obsidian_shaft", waist_t=0.22)

    # Two sleek left-diagonal accent spikes on the jaw ring (135 & 225 deg)
    for deg in (135.0, 225.0):
        rad = math.radians(deg)
        ca, sa = math.cos(rad), math.sin(rad)
        add_diamond_spike(
            bone,
            (ca * 4.5, cy + sa * 4.5, 0.0),
            (ca * 8.6, cy + sa * 8.6, 0.0),
            0.58,
            0.34,
            "gold_polished",
            waist_t=0.20,
        )

    # 4. Fierce curved silver-obsidian rear counter-beak blade pointing opposite main blade (-X)
    # Cubic Bezier curving left (-X) and gracefully hooking slightly downward to a sharp beak point
    b0 = (-4.2, cy + 0.6, 0.0)
    b1 = (-7.8, cy + 1.4, 0.0)
    b2 = (-11.8, cy + 0.2, 0.0)
    b3 = (-15.2, cy - 2.2, 0.0)
    beak_stations = []
    segs = 12
    for i in range(segs + 1):
        t = i / segs
        p = bezier3(b0, b1, b2, b3, t)
        hw = max(0.08, 1.95 * ((1.0 - t) ** 0.78) * (0.85 + 0.30 * math.sin(t * math.pi)))
        ht = max(0.04, 0.48 * (1.0 - t * 0.88))
        # Going -X: cross((0,0,1), (-1,0,0)) = (0,-1,0) -> +w_dir is DOWN (concave inner edge!)
        beak_stations.append((p, hw, ht, (0.0, 0.0, 1.0)))
    bone.airfoil_blade(beak_stations, "beak_steel", spine_thick=0.95)

    # Golden dorsal collar spine accent along the rear counter-beak
    beak_spine = [
        (-4.0, cy + 2.3, 0.0),
        (-7.4, cy + 2.6, 0.0),
        (-10.8, cy + 1.2, 0.0),
        (-13.6, cy - 0.8, 0.0),
    ]
    bone.spline_tube(beak_spine, [0.42, 0.34, 0.22, 0.10], 8, "gold_polished", samples=3)


def build_scythe_blade(bone: AAABoneMesh):
    """HUGE 38px sweeping ~108 deg concave Reaper War-Scythe blade (+X curving downward)
    with dark obsidian-violet fuller, hairline gold bevel, gleaming razor silver-violet
    concave cutting edge, and 3D openwork golden filigree S-scrolls along the dorsal spine."""
    # Spine-to-tip centerline of the razor blade (sweeping right +X and curving ~108 deg downward!)
    p0 = (4.2, 33.4, 0.0)
    p1 = (16.5, 38.0, 0.0)
    p2 = (30.2, 32.8, 0.0)
    p3 = (38.8, 14.0, 0.0)

    n_st = 28
    blade_stations = []
    outer_crest_pts: List[Vec3] = []
    inner_rail_pts: List[Vec3] = []
    channel_mid_pts: List[Vec3] = []

    for i in range(n_st + 1):
        t = i / n_st
        c = bezier3(p0, p1, p2, p3, t)
        # Estimate tangent for computing outward dorsal normal
        dt = 0.01
        c_prev = bezier3(p0, p1, p2, p3, max(0.0, t - dt))
        c_next = bezier3(p0, p1, p2, p3, min(1.0, t + dt))
        tan = v_norm(v_sub(c_next, c_prev))
        # Going +X then -Y: cross((0,0,1), tan) points UP/OUTWARD (dorsal spine)
        dorsal = v_norm((-tan[1], tan[0], 0.0))

        # Sleek sweeping half-width profile: bold heel -> broad lethal belly -> needle fang tip
        if t < 0.12:
            hw = lerp(2.85, 3.65, t / 0.12)
        else:
            u = (t - 0.12) / 0.88
            hw = max(0.07, 3.65 * ((1.0 - u) ** 0.72) * (1.0 - 0.12 * math.sin(u * math.pi)))
        ht = max(0.03, 0.56 * ((1.0 - t) ** 0.68))

        # up_hint=(0,0,-1) => +w_dir points INWARD/DOWNWARD (concave razor cutting edge = u 0.98 glow!)
        blade_stations.append((c, hw, ht, (0.0, 0.0, -1.0)))

        # Dorsal filigree gallery rails sit just outside the blade's dorsal edge
        gallery_h = max(0.08, 2.95 * ((1.0 - t) ** 0.82) * (0.82 + 0.28 * math.sin(t * math.pi)))
        inner_r = v_add(c, v_scale(dorsal, hw * 0.78))
        outer_r = v_add(c, v_scale(dorsal, hw * 0.78 + gallery_h))
        mid_r = lerp_v3(inner_r, outer_r, 0.50)
        inner_rail_pts.append(inner_r)
        outer_crest_pts.append(outer_r)
        channel_mid_pts.append(mid_r)

    # 1. Main sweeping concave Reaper Blade (dark obsidian-violet fuller + gold bevel + luminous silver-violet edge)
    bone.airfoil_blade(blade_stations, "scythe_steel", spine_thick=1.05)

    # 2. Recessed dark obsidian backing web inside the dorsal filigree gallery (t = 0.02 .. 0.88)
    web_stations = []
    for i in range(0, n_st - 1):
        t = i / n_st
        mid = channel_mid_pts[i]
        span = math.sqrt(sum((outer_crest_pts[i][k] - inner_rail_pts[i][k]) ** 2 for k in range(3))) * 0.46
        th = max(0.04, 0.24 * (1.0 - t * 0.75))
        web_stations.append((mid, max(0.06, span), th, (0.0, 0.0, -1.0)))
    bone.airfoil_blade(web_stations, "filigree_web", spine_thick=0.85)

    # 3. Bold sculpted golden outer dorsal crest rail (with dramatic swept-back crown spur at heel!)
    spur_tip = (2.8, 40.2, 0.0)
    crest_ctrl = [spur_tip] + [outer_crest_pts[i] for i in range(0, n_st + 1, 2)]
    crest_rads = [0.16] + [max(0.11, 0.60 * ((1.0 - i / n_st) ** 0.65)) for i in range(0, n_st + 1, 2)]
    bone.spline_tube(crest_ctrl, crest_rads, 8, "gold_polished", samples=2)

    # 4. Sleek golden inner framing rail separating the filigree gallery from the luminous steel blade
    inner_ctrl = [inner_rail_pts[i] for i in range(0, n_st + 1, 2)]
    inner_rads = [max(0.08, 0.36 * ((1.0 - i / n_st) ** 0.65)) for i in range(0, n_st + 1, 2)]
    bone.spline_tube(inner_ctrl, inner_rads, 8, "gold_filigree", samples=2)

    # 5. Openwork 3D Golden Lunar Crescent Emblem nestled near the blade heel (matches concept_01 right!)
    cres_idx = 4  # t ~ 0.14
    cres_c = channel_mid_pts[cres_idx]
    for fz in (-0.30, 0.30):
        cres_pts = []
        for k in range(10):
            a = math.radians(60.0 + k * (240.0 / 9.0))
            cres_pts.append((cres_c[0] + math.cos(a) * 1.55, cres_c[1] + math.sin(a) * 1.55, fz))
        bone.filigree_scroll(cres_pts, 0.30, "gold_polished", segs=6)

    # 6. 3D Openwork Golden Filigree S-Scrolls curving along the outer dorsal spine (both faces!)
    scroll_bands = [
        (6, 12, 0.26),
        (12, 18, 0.23),
        (18, 23, 0.18),
    ]
    for i0, i1, rad in scroll_bands:
        for fz in (-0.26, 0.26):
            s_pts: List[Vec3] = []
            steps = i1 - i0
            for k in range(steps + 1):
                idx = i0 + k
                frac = k / max(1, steps)
                # S-wave weaving cleanly between inner rail and outer crest rail
                wave = 0.5 + 0.36 * math.sin(frac * math.pi * 2.0)
                pt = lerp_v3(inner_rail_pts[idx], outer_crest_pts[idx], wave)
                s_pts.append((pt[0], pt[1], fz))
            bone.filigree_scroll(s_pts, rad, "gold_polished", segs=6)

            # Counter-curling secondary vine tendril for rich baroque filigree silhouette
            c_pts: List[Vec3] = []
            for k in range(steps + 1):
                idx = i0 + k
                frac = k / max(1, steps)
                wave = 0.5 - 0.34 * math.sin(frac * math.pi * 2.0)
                pt = lerp_v3(inner_rail_pts[idx], outer_crest_pts[idx], wave)
                c_pts.append((pt[0], pt[1], fz * 0.85))
            bone.filigree_scroll(c_pts, rad * 0.78, "gold_filigree", segs=6)


def build_animations() -> dict:
    """All 5 exact animation clips for Equinox Staff-Scythe."""
    hidden = [0.001, 0.001, 0.001]
    shown = [1.0, 1.0, 1.0]
    return {
        "format_version": "1.8.0",
        "animations": {
            "idle_staff": {
                "loop": True,
                "animation_length": 3.2,
                "bones": {
                    "staff_wings": {
                        "scale": {
                            "0.0": [1.0, 1.0, 1.0],
                            "1.6": [1.03, 1.02, 1.0],
                            "3.2": [1.0, 1.0, 1.0],
                        }
                    },
                    "solar_orb_inner": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "1.6": [180, 180, 0],
                            "3.2": [360, 360, 0],
                        },
                        "scale": shown,
                    },
                    "solar_orb_outer": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "0.8": [0, 0, 3.5],
                            "1.6": [0, 0, 0],
                            "2.4": [0, 0, -3.5],
                            "3.2": [0, 0, 0],
                        },
                        "scale": shown,
                    },
                    "scythe_collar": {"scale": hidden},
                    "scythe_blade": {"scale": hidden},
                },
            },
            "idle_scythe": {
                "loop": True,
                "animation_length": 2.8,
                "bones": {
                    "staff_wings": {"scale": hidden},
                    "solar_orb_inner": {"scale": hidden},
                    "solar_orb_outer": {"scale": hidden},
                    "scythe_collar": {
                        "scale": {
                            "0.0": [1.0, 1.0, 1.0],
                            "1.4": [1.02, 1.02, 1.02],
                            "2.8": [1.0, 1.0, 1.0],
                        }
                    },
                    "scythe_blade": {
                        "rotation": {
                            "0.0": [0, 0, 0],
                            "1.4": [0, 0, -1.4],
                            "2.8": [0, 0, 0],
                        },
                        "scale": shown,
                    },
                },
            },
            "transform_to_scythe": {
                "animation_length": 0.45,
                "bones": {
                    "staff_wings": {
                        "rotation": {"0.0": [0, 0, 0], "0.22": [0, 45, 0]},
                        "scale": {"0.0": shown, "0.22": hidden, "0.45": hidden},
                    },
                    "solar_orb_outer": {
                        "rotation": {"0.0": [0, 0, 0], "0.24": [0, 180, 90]},
                        "scale": {"0.0": shown, "0.24": hidden, "0.45": hidden},
                    },
                    "solar_orb_inner": {
                        "rotation": {"0.0": [0, 0, 0], "0.22": [0, -270, 0]},
                        "scale": {"0.0": shown, "0.22": hidden, "0.45": hidden},
                    },
                    "scythe_collar": {
                        "rotation": {"0.0": [0, -140, 0], "0.15": [0, -110, 0], "0.45": [0, 0, 0]},
                        "scale": {
                            "0.0": hidden,
                            "0.14": hidden,
                            "0.36": [1.06, 1.06, 1.06],
                            "0.45": shown,
                        },
                    },
                    "scythe_blade": {
                        "rotation": {
                            "0.0": [0, 0, 74],
                            "0.16": [0, 0, 74],
                            "0.38": [0, 0, -4.5],
                            "0.45": [0, 0, 0],
                        },
                        "scale": {
                            "0.0": hidden,
                            "0.16": hidden,
                            "0.38": [1.04, 1.04, 1.04],
                            "0.45": shown,
                        },
                    },
                },
            },
            "transform_to_staff": {
                "animation_length": 0.45,
                "bones": {
                    "scythe_blade": {
                        "rotation": {"0.0": [0, 0, 0], "0.22": [0, 0, 76]},
                        "scale": {"0.0": shown, "0.22": hidden, "0.45": hidden},
                    },
                    "scythe_collar": {
                        "rotation": {"0.0": [0, 0, 0], "0.24": [0, 140, 0]},
                        "scale": {"0.0": shown, "0.24": hidden, "0.45": hidden},
                    },
                    "staff_wings": {
                        "rotation": {"0.0": [0, -45, 0], "0.16": [0, -35, 0], "0.45": [0, 0, 0]},
                        "scale": {
                            "0.0": hidden,
                            "0.16": hidden,
                            "0.36": [1.08, 1.08, 1.08],
                            "0.45": shown,
                        },
                    },
                    "solar_orb_outer": {
                        "rotation": {"0.0": [0, 180, -70], "0.14": [0, 150, -55], "0.45": [0, 0, 0]},
                        "scale": {
                            "0.0": hidden,
                            "0.14": hidden,
                            "0.35": [1.08, 1.08, 1.08],
                            "0.45": shown,
                        },
                    },
                    "solar_orb_inner": {
                        "rotation": {"0.0": [0, -240, 0], "0.14": [0, -200, 0], "0.45": [0, 0, 0]},
                        "scale": {
                            "0.0": hidden,
                            "0.14": hidden,
                            "0.34": [1.16, 1.16, 1.16],
                            "0.45": shown,
                        },
                    },
                },
            },
            "cast_pulse": {
                "animation_length": 0.35,
                "bones": {
                    "solar_orb_inner": {
                        "rotation": {"0.0": [0, 0, 0], "0.35": [0, 180, 0]},
                        "scale": {
                            "0.0": [1.0, 1.0, 1.0],
                            "0.14": [1.36, 1.36, 1.36],
                            "0.35": [1.0, 1.0, 1.0],
                        },
                    },
                    "solar_orb_outer": {
                        "scale": {
                            "0.0": [1.0, 1.0, 1.0],
                            "0.16": [1.12, 1.12, 1.12],
                            "0.35": [1.0, 1.0, 1.0],
                        }
                    },
                    "staff_wings": {
                        "scale": {
                            "0.0": [1.0, 1.0, 1.0],
                            "0.16": [1.08, 1.06, 1.0],
                            "0.35": [1.0, 1.0, 1.0],
                        }
                    },
                },
            },
        },
    }


def main():
    print("Building Equinox Staff-Scythe (duality_v4 AAA sculpt)...")
    atlas = build_atlas()

    model = AAAGeoModel(
        identifier="geometry.equinox_staff_scythe",
        bounds_w=5.0,
        bounds_h=5.5,
        bounds_y=1.2,
        atlas=atlas,
    )

    root = model.bone("root", (0.0, 0.0, 0.0), parent=None)
    staff_wings = model.bone("staff_wings", (0.0, 26.0, 0.0), parent="root")
    solar_orb_inner = model.bone("solar_orb_inner", (0.0, 34.5, 0.0), parent="root")
    solar_orb_outer = model.bone("solar_orb_outer", (0.0, 34.5, 0.0), parent="root")
    scythe_collar = model.bone("scythe_collar", (0.0, 32.5, 0.0), parent="root")
    scythe_blade = model.bone("scythe_blade", (3.8, 33.6, 0.0), parent="scythe_collar")

    build_root_shaft(root)
    build_staff_wings(staff_wings)
    build_solar_orb_inner(solar_orb_inner)
    build_solar_orb_outer(solar_orb_outer)
    build_scythe_collar(scythe_collar)
    build_scythe_blade(scythe_blade)

    geo_out = ASSETS_V4 / "geo" / "item" / "equinox_staff_scythe.geo.json"
    tex_out = ASSETS / "textures" / "entity" / "equinox_staff_scythe.png"
    glow_out = ASSETS / "textures" / "entity" / "equinox_staff_scythe_glowmask.png"
    anim_out = ASSETS / "animations" / "item" / "equinox_staff_scythe.animation.json"

    model.save(geo_out)
    atlas.save(tex_out, glow_out)
    write_json(anim_out, build_animations(), compact=False)
    print(f"  anim {anim_out.name}: clips=5")


if __name__ == "__main__":
    main()
