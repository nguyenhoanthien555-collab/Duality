"""Generate all seven high-craft sculpted organic silhouettes on the shared 11-bone Elemental Wisp rig.

Preserves exact 11-bone rig, pivots, 1024x1024 atlas slots, zero cubes, zero rest rotations,
and <= 4,500 tris/variant with genuinely organic double-curved wings, filigree calyxes,
flowing 3-strand ribbon tails, and sleek tilted runic halos (zero blocky primitives).
"""
from __future__ import annotations

import math
from typing import Sequence, Tuple

from aaa_mesh_lib import (
    ASSETS_V4,
    AAAGeoModel,
    AAABoneMesh,
    StudioAtlas1024,
    Vec3,
    bezier3,
    lerp,
    lerp_v3,
    rot_xyz,
)

TAU = math.tau


def add_curved_wing_sheet(
    bone: AAABoneMesh,
    root: Vec3,
    tip: Vec3,
    upper_ctrl: Vec3,
    lower_ctrl: Vec3,
    wing_mat: str,
    vein_mat: str,
    rows: int = 11,
    cols: int = 6,
    camber: float = 0.85,
    thick: float = 0.16,
    scallops: float = 3.0,
    scallop_amp: float = 0.10,
    add_inner_veins: bool = True,
):
    """Double-curved, organically sculpted wing membrane with leading-edge filigree vein."""
    lead_ctrl = (root, lerp_v3(root, upper_ctrl, 0.55), upper_ctrl, tip)
    trail_ctrl = (
        (root[0], root[1] - 0.82, root[2] + 0.34),
        lower_ctrl,
        lerp_v3(lower_ctrl, tip, 0.58),
        tip,
    )
    fg, bg = [], []
    lead_pts = []
    for i in range(rows):
        u = i / (rows - 1)
        p_lead = bezier3(*lead_ctrl, u)
        p_trail_base = bezier3(*trail_ctrl, u)
        scallop = 1.0 + scallop_amp * math.sin(u * math.pi * scallops) * math.sin(u * math.pi)
        p_trail = lerp_v3(p_lead, p_trail_base, scallop)
        lead_pts.append(p_lead)
        fr, br = [], []
        for j in range(cols):
            v = j / (cols - 1)
            p = lerp_v3(p_lead, p_trail, v)
            bow_z = -math.sin(v * math.pi) * camber * math.sin(u * math.pi)
            rib_z = -0.055 * abs(math.sin(v * math.pi * 3.0)) * (1.0 - 0.45 * u)
            th = thick * (1.0 - 0.50 * u) * (0.45 + 0.55 * math.sin(v * math.pi))
            fr.append((p[0], p[1], p[2] + bow_z + rib_z - th * 0.5))
            br.append((p[0], p[1], p[2] + bow_z + rib_z + th * 0.5))
        fg.append(fr)
        bg.append(br)
    bone._add_grid(fg, wing_mat, closed_u=False, double_sided=False, out_override=(0, 0, -1))
    bone._add_grid(bg, wing_mat, closed_u=False, double_sided=False, out_override=(0, 0, 1))
    rads = [lerp(0.24, 0.08, i / max(1, len(lead_pts) - 1)) for i in range(len(lead_pts))]
    bone.spline_tube(lead_pts, rads, 5, vein_mat, samples=1)
    if add_inner_veins:
        for u0, u1 in ((0.24, 0.62), (0.50, 0.86)):
            i0 = int(u0 * (rows - 1))
            i1 = int(u1 * (rows - 1))
            im = (i0 + i1) // 2
            vpts = [fg[i0][0], lerp_v3(fg[im][2], fg[im][min(3, cols - 1)], 0.5), fg[i1][cols - 2]]
            bone.spline_tube(vpts, [0.12, 0.09, 0.05], 4, vein_mat, samples=2)


def add_sculpted_plume(
    bone: AAABoneMesh,
    root: Vec3,
    tip: Vec3,
    bow: Vec3,
    width: float,
    thick: float,
    mat: str,
    vein_mat: str | None = None,
    segs: int = 5,
):
    """Smooth curved feathered/flame/energy plume with optional slender gold spine."""
    bone.feather(root, tip, bow, width, thick, mat, segs=segs)
    if vein_mat is not None:
        mid = lerp_v3(root, tip, 0.45)
        ctrl = (root, (mid[0] + bow[0] * 0.6, mid[1] + bow[1] * 0.6, mid[2] + bow[2] * 0.6 - thick * 0.35), lerp_v3(root, tip, 0.82))
        bone.spline_tube(list(ctrl), [0.14, 0.10, 0.04], 4, vein_mat, samples=2)


def add_filigree_calyx(calyx: AAABoneMesh, petal_count: int = 4, flare: float = 1.0, curl_scrolls: bool = True):
    """Ornate sculpted golden/silver calyx cup & curling filigree scrollwork cradling the spirit gem."""
    calyx.lathe(
        [(6.5, 0.22), (7.1, 0.90), (7.8, 1.50), (8.6, 2.22), (9.4, 2.72)],
        12, "filigree", center=(0.0, 0.0, 0.0), sx=1.02, sz=0.90,
    )
    for k in range(petal_count):
        a = TAU * k / petal_count
        ca, sa = math.cos(a), math.sin(a)
        p0 = (ca * 1.12, 7.6, sa * 1.02)
        p1 = (ca * (3.15 * flare), 12.1 + 0.3 * (flare - 1.0), sa * (2.80 * flare))
        bow = (ca * 0.78 * flare, -0.35, sa * 0.70 * flare)
        calyx.feather(p0, p1, bow, 1.12, 0.24, "filigree", segs=4)
    if curl_scrolls:
        for side in (-1.0, 1.0):
            calyx.filigree_scroll(
                [
                    (side * 0.65, 8.2, -2.35),
                    (side * 1.90, 9.4, -2.68),
                    (side * 2.98, 11.0, -2.02),
                    (side * 2.52, 12.2, -1.62),
                    (side * 1.85, 11.7, -2.12),
                ],
                0.24, "filigree", segs=5,
            )
            calyx.filigree_scroll(
                [
                    (side * 1.65, 8.4, -0.45),
                    (side * 3.25, 9.9, -0.15),
                    (side * 3.35, 11.8, 0.45),
                    (side * 2.55, 12.4, 0.92),
                ],
                0.22, "filigree", segs=5,
            )


def add_flowing_ribbon_tail(model: AAAGeoModel, element: str):
    """Articulated 3-bone S-curved multi-strand elemental ribbon tail."""
    tail_0 = model.bone("tail_0", (0.0, 6.8, 0.1), parent="calyx")
    tail_1 = model.bone("tail_1", (-0.95, 4.3, 0.50), parent="tail_0")
    tail_2 = model.bone("tail_2", (1.25, 2.1, 0.90), parent="tail_1")

    if element == "earth":
        # Sculpted tapering amber-obsidian crystal spire + flanking floating stone filigree ribbons
        tail_0.lathe([(4.2, 0.62), (5.5, 1.05), (6.9, 1.15)], 8, "filigree", center=(-0.35, 0.0, 0.25))
        tail_0.spline_tube([(0.0, 7.0, 0.1), (-0.55, 5.6, 0.30), (-0.95, 4.3, 0.50)], [0.85, 0.72, 0.56], 8, "tail", samples=2)
        tail_1.spline_tube([(-0.95, 4.4, 0.50), (0.25, 3.2, 0.72), (1.25, 2.1, 0.90)], [0.58, 0.44, 0.30], 8, "tail", samples=2)
        tail_1.gem((0.15, 3.2, 0.72), 0.72, 1.25, 0.72, 6, "mote")
        tail_2.spline_tube([(1.25, 2.2, 0.90), (0.55, 1.0, 1.10), (-0.15, 0.05, 1.25)], [0.34, 0.20, 0.04], 6, "tail", samples=2)
        return

    w_scale = 1.15 if element in ("water", "wind") else 1.0
    tail_0.spline_tube([(0.0, 7.0, 0.1), (-0.65, 5.6, 0.30), (-0.95, 4.3, 0.50)], [0.88 * w_scale, 0.72 * w_scale, 0.56 * w_scale], 8, "tail", samples=2)
    tail_0.spline_tube([(-0.45, 6.8, 0.0), (-1.55, 5.5, 0.45), (-2.15, 4.3, 0.75)], [0.44, 0.34, 0.22], 6, "tail", samples=2)
    tail_0.spline_tube([(0.45, 6.8, 0.0), (0.65, 5.4, 0.40), (0.15, 4.2, 0.65)], [0.46, 0.36, 0.26], 6, "tail", samples=2)

    tail_1.spline_tube([(-0.95, 4.4, 0.50), (0.35, 3.2, 0.72), (1.25, 2.1, 0.90)], [0.58 * w_scale, 0.46 * w_scale, 0.34 * w_scale], 8, "tail", samples=2)
    tail_1.spline_tube([(-2.15, 4.4, 0.75), (-1.65, 3.0, 1.05), (-0.35, 2.1, 1.25)], [0.24, 0.18, 0.09], 6, "tail", samples=2)
    tail_1.spline_tube([(0.15, 4.3, 0.65), (1.85, 3.6, 0.95), (3.10, 3.1, 1.25)], [0.26, 0.18, 0.06], 6, "tail", samples=2)

    tail_2.spline_tube([(1.25, 2.2, 0.90), (0.55, 1.0, 1.10), (-0.45, 0.10, 1.25)], [0.36 * w_scale, 0.22 * w_scale, 0.05], 8, "tail", samples=2)
    tail_2.spline_tube([(0.85, 2.0, 1.15), (1.75, 1.1, 1.38), (2.25, 0.55, 1.55)], [0.18, 0.11, 0.04], 6, "tail", samples=2)


def build(element: str):
    atlas = StudioAtlas1024()
    for i, tile in enumerate(("core", "wing", "tail", "filigree", "halo", "mote")):
        x, y = (i % 4) * 256, (i // 4) * 256
        atlas.slots[tile] = (x + 8, y + 8, x + 248, y + 248)

    model = AAAGeoModel("geometry.elemental_wisp_" + element, 2.8, 2.8, 0.85, atlas)
    core = model.bone("core", (0.0, 12.0, 0.0))
    calyx = model.bone("calyx", (0.0, 9.6, 0.0), parent="core")

    # ------------------------------------------------------------------
    # 1. SCULPTED SPIRIT CORE & CALYX (unique organic proportion per element)
    # ------------------------------------------------------------------
    if element == "fire":
        # Radiant rising-flame crystal teardrop + golden flame-crown crest
        core.lathe([
            (7.6, 0.10), (8.6, 1.42), (9.9, 2.55), (11.2, 2.92),
            (12.8, 2.55), (14.4, 1.72), (15.8, 0.82), (17.0, 0.08),
        ], 12, "core", sx=1.0, sz=0.88)
        for deg in (-38, 0, 38):
            r_x = math.sin(math.radians(deg)) * 1.4
            core.feather((r_x, 14.2, -0.4), (r_x * 1.7, 17.8 - abs(deg) * 0.03, 0.8),
                         (r_x * 0.35, 0.8, -0.35), 0.72, 0.22, "tail", segs=4)
        add_filigree_calyx(calyx, petal_count=4, flare=1.06, curl_scrolls=True)

    elif element == "water":
        # Smooth pearlescent hydro-drop spirit body + undulating sea-shell crest
        core.lathe([
            (7.8, 0.10), (8.8, 1.65), (10.1, 2.75), (11.4, 3.05),
            (12.8, 2.65), (14.1, 1.85), (15.2, 0.95), (16.0, 0.10),
        ], 14, "core", sx=1.06, sz=0.94)
        # Graceful sweeping sea-crest fins curling gracefully behind the spirit crown
        for side in (-1.0, 1.0):
            core.feather((side * 0.8, 14.0, -0.3), (side * 3.1, 16.4, 2.4),
                         (side * 0.65, 1.2, -0.3), 1.10, 0.20, "wing", segs=4)
        add_filigree_calyx(calyx, petal_count=5, flare=1.02, curl_scrolls=True)

    elif element == "ice":
        # Tall slender prismatic crystal-lantern core + icy crown star
        core.lathe([
            (7.4, 0.08), (8.7, 1.35), (10.2, 2.35), (11.8, 2.62),
            (13.5, 2.25), (15.1, 1.45), (16.5, 0.58), (17.5, 0.06),
        ], 10, "core", sx=0.96, sz=0.84)
        for side in (-1.0, 1.0):
            core.spline_tube([(side * 0.5, 15.2, -0.2), (side * 1.4, 17.2, 0.2), (side * 2.5, 18.4, 0.9)],
                             [0.20, 0.13, 0.04], 5, "halo", samples=2)
        add_filigree_calyx(calyx, petal_count=6, flare=0.96, curl_scrolls=True)

    elif element == "lightning":
        # Aerodynamic spindle-cut storm crystal + twin swept brow-crest arcs
        core.lathe([
            (7.4, 0.08), (8.8, 1.55), (10.4, 2.55), (12.0, 2.75),
            (13.6, 2.30), (15.0, 1.42), (16.2, 0.55), (17.2, 0.08),
        ], 10, "core", sx=1.0, sz=0.88)
        for side in (-1.0, 1.0):
            core.feather((side * 0.65, 14.4, -0.6), (side * 3.4, 17.4, 1.4),
                         (side * 0.4, 0.9, -0.5), 0.78, 0.22, "halo", segs=4)
        add_filigree_calyx(calyx, petal_count=4, flare=1.10, curl_scrolls=True)

    elif element == "earth":
        # Faceted ancient amber-quartz reliquary heart cradled in carved obsidian-gold armor lotus!
        core.lathe([
            (7.8, 0.12), (8.9, 1.75), (10.3, 2.88), (11.8, 3.12),
            (13.3, 2.72), (14.6, 1.88), (15.7, 0.92), (16.5, 0.12),
        ], 8, "core", sx=1.06, sz=0.96)
        # Sculpted golden-stone meridian bands cradling the amber heart
        core.torus((0.0, 11.8, 0.0), 3.22, 0.28, 16, 4, "filigree", tilt=(90, 0, 0))
        core.gem((0.0, 16.4, 0.0), 0.88, 1.85, 0.88, 6, "mote")
        add_filigree_calyx(calyx, petal_count=6, flare=1.14, curl_scrolls=True)

    elif element == "nature":
        # Luminous dewdrop spirit core nested in blooming cupped botanical rosette petals!
        core.lathe([
            (7.8, 0.10), (8.9, 1.55), (10.2, 2.52), (11.6, 2.72),
            (13.0, 2.38), (14.2, 1.65), (15.2, 0.82), (16.0, 0.10),
        ], 12, "core", sx=1.0, sz=0.92)
        # 6 gently cupped botanical calyx petals cradling the lower dewdrop core
        for k in range(6):
            a = TAU * k / 6.0 + 0.25
            ca, sa = math.cos(a), math.sin(a)
            calyx.feather((ca * 1.15, 8.2, sa * 1.05), (ca * 3.85, 13.4, sa * 3.45),
                          (ca * 1.15, -0.45, sa * 1.05), 1.48, 0.24, "mote", segs=4)
        add_filigree_calyx(calyx, petal_count=4, flare=0.92, curl_scrolls=True)

    else:  # wind
        # Sleek pearl-teal sylph crystal + billowing wind-scarf collar
        core.lathe([
            (7.6, 0.08), (8.8, 1.42), (10.1, 2.42), (11.5, 2.68),
            (13.0, 2.32), (14.4, 1.55), (15.6, 0.72), (16.6, 0.08),
        ], 12, "core", sx=0.98, sz=0.88)
        core.torus((0.0, 10.6, 0.0), 3.10, 0.26, 18, 4, "tail", tilt=(78, 0, 16))
        add_filigree_calyx(calyx, petal_count=4, flare=1.0, curl_scrolls=True)

    # Luminous eyes subtly set on front of core so each spirit reads alive & charming
    for side in (-1.0, 1.0):
        core.gem((side * 0.92, 12.15, -2.55), 0.34, 0.44, 0.24, 6, "mote", tilt=(0, -side * 12, 0))

    # ------------------------------------------------------------------
    # 2. DISTINCT, ICONIC, DOUBLE-CURVED SCULPTED ELEMENTAL WINGS
    # ------------------------------------------------------------------
    for side, sfx in ((-1.0, "l"), (1.0, "r")):
        w_u = model.bone(f"wing_u{sfx}", (side * 1.9, 12.2, 0.9), parent="core")
        w_l = model.bone(f"wing_l{sfx}", (side * 1.7, 10.2, 1.0), parent="core")

        if element == "fire":
            # Sweeping Phoenix Flame-Plume Wings (5 upper layered curved fire-feathers + 3 lower ember plumes)
            w_u.spline_tube([
                (side * 1.8, 12.2, 0.9), (side * 5.8, 15.8, 1.8), (side * 10.4, 18.8, 3.2), (side * 13.4, 21.2, 4.4)
            ], [0.28, 0.24, 0.16, 0.06], 5, "filigree", samples=2)
            for k in range(5):
                t = k / 4.0
                rp = (side * (2.2 + t * 5.8), 12.4 + t * 4.4, 1.0 + t * 1.4)
                tp = (side * (8.6 + t * 6.0), 14.2 + t * 8.4 - (1.0 - t) * 1.2, 2.6 + t * 2.2)
                bow = (side * 1.2, 2.2 - t * 0.4, -0.8)
                add_sculpted_plume(w_u, rp, tp, bow, 1.75 - t * 0.22, 0.28, "wing" if k % 2 == 0 else "tail", "filigree" if k in (0, 2, 4) else None, segs=4)
            for k in range(3):
                t = k / 2.0
                rp = (side * (1.8 + t * 2.6), 10.2 - t * 0.8, 1.1 + t * 0.5)
                tp = (side * (7.2 + t * 2.8), 5.6 + t * 1.6, 3.0 + t * 0.8)
                bow = (side * 0.9, -0.8, -0.5)
                add_sculpted_plume(w_l, rp, tp, bow, 1.45 - t * 0.18, 0.24, "tail" if k == 1 else "wing", None, segs=4)

        elif element == "water":
            # Flowing Betta-Fish / Undine Silk Hydro-Wings (broad sweeping scalloped curves + trailing ribbon tips)
            add_curved_wing_sheet(
                w_u,
                root=(side * 1.9, 12.0, 0.8),
                tip=(side * 14.2, 16.4, 4.6),
                upper_ctrl=(side * 7.6, 15.6, 1.4),
                lower_ctrl=(side * 8.4, 7.6, 3.6),
                wing_mat="wing", vein_mat="filigree",
                rows=10, cols=6, camber=1.15, thick=0.16, scallops=4.0, scallop_amp=0.14,
            )
            add_curved_wing_sheet(
                w_l,
                root=(side * 1.7, 10.0, 1.0),
                tip=(side * 10.8, 4.2, 4.2),
                upper_ctrl=(side * 6.8, 9.2, 2.2),
                lower_ctrl=(side * 5.2, 3.6, 3.2),
                wing_mat="tail", vein_mat="filigree",
                rows=8, cols=5, camber=0.80, thick=0.14, scallops=3.0, scallop_amp=0.14, add_inner_veins=False,
            )

        elif element == "ice":
            # Graceful Double-Curved Frost Swallowtail Moth Wings with long crystal swallowtails
            add_curved_wing_sheet(
                w_u,
                root=(side * 1.9, 12.2, 0.9),
                tip=(side * 13.0, 19.6, 4.2),
                upper_ctrl=(side * 6.8, 19.0, 1.8),
                lower_ctrl=(side * 8.8, 10.2, 3.2),
                wing_mat="wing", vein_mat="filigree",
                rows=10, cols=6, camber=0.92, thick=0.16, scallops=3.0, scallop_amp=0.12,
            )
            add_curved_wing_sheet(
                w_l,
                root=(side * 1.7, 10.2, 1.0),
                tip=(side * 10.2, 3.6, 3.8),
                upper_ctrl=(side * 6.5, 9.6, 2.1),
                lower_ctrl=(side * 5.8, 4.4, 2.9),
                wing_mat="wing", vein_mat="filigree",
                rows=8, cols=5, camber=0.65, thick=0.14, scallops=2.0, scallop_amp=0.12, add_inner_veins=False,
            )
            # Slender ice-crystal swallowtail streamer off lower wing
            w_l.feather((side * 5.4, 6.2, 2.6), (side * 8.6, 0.8, 4.6), (side * 1.2, -1.0, 0.4), 0.72, 0.16, "mote", segs=4)

        elif element == "lightning":
            # Sleek Swept-Back Thunderbird Volt Pinions (curved aerodynamic energy blades + branching gold arcs)
            w_u.spline_tube([
                (side * 1.9, 12.2, 0.9), (side * 6.2, 16.4, 1.6), (side * 11.2, 19.4, 3.0), (side * 14.4, 22.0, 4.4)
            ], [0.28, 0.24, 0.18, 0.06], 5, "halo", samples=2)
            # 4 swept falcon-bolt upper pinions
            pinion_specs = [
                ((2.4, 12.4, 1.0), (14.4, 21.8, 4.4), (0.8, 2.2, -0.6), 1.65, "wing"),
                ((3.8, 13.4, 1.2), (13.6, 17.8, 4.2), (1.2, 1.4, -0.4), 1.55, "mote"),
                ((3.2, 12.2, 1.3), (12.0, 14.0, 4.0), (1.0, 0.8, -0.3), 1.40, "wing"),
                ((2.6, 11.6, 1.4), (9.8, 10.8, 3.6), (0.8, 0.2, -0.2), 1.20, "tail"),
            ]
            for (x0, y0, z0), (x1, y1, z1), (bx, by, bz), pw, pm in pinion_specs:
                add_sculpted_plume(w_u, (side * x0, y0, z0), (side * x1, y1, z1), (side * bx, by, bz), pw, 0.26, pm, "halo", segs=4)
            # Twin swept lower lightning pinions
            add_sculpted_plume(w_l, (side * 1.8, 10.2, 1.0), (side * 10.2, 5.2, 3.8), (side * 1.2, -0.6, -0.4), 1.35, 0.24, "tail", "halo", segs=4)
            add_sculpted_plume(w_l, (side * 2.0, 9.6, 1.2), (side * 7.6, 2.8, 3.6), (side * 0.8, -0.9, -0.2), 1.05, 0.22, "wing", None, segs=4)

        elif element == "earth":
            # Ancient Runic Temple-Shard Wings (gracefully arched floating carved stone-and-gold monolithic wings!)
            # Upper primary carved arch-wing + 2 stepped floating runic crystal-stone tablets
            w_u.spline_tube([
                (side * 2.2, 12.2, 0.9), (side * 6.0, 15.6, 1.8), (side * 10.2, 17.8, 3.0), (side * 12.8, 19.6, 4.0)
            ], [0.34, 0.30, 0.22, 0.08], 6, "filigree", samples=2)
            for k, (x0, y0, z0, x1, y1, z1, w_t, mat_t) in enumerate((
                (2.6, 12.4, 1.0, 12.6, 19.2, 3.9, 2.25, "wing"),
                (3.4, 11.8, 1.2, 11.4, 14.8, 3.6, 2.05, "filigree"),
                (2.8, 11.2, 1.3, 9.4, 11.0, 3.2, 1.75, "wing"),
            )):
                add_sculpted_plume(w_u, (side * x0, y0, z0), (side * x1, y1, z1),
                                   (side * 0.9, 1.5 - k * 0.4, -0.45), w_t, 0.44, mat_t, "halo" if k == 0 else None, segs=4)
            # Glowing amber crystal inlay gems embedded along the upper wing arc
            w_u.gem((side * 5.8, 14.8, 1.4), 0.65, 1.15, 0.55, 6, "mote", tilt=(0, 0, -side * 30))
            w_u.gem((side * 9.0, 16.4, 2.3), 0.55, 0.95, 0.48, 6, "mote", tilt=(0, 0, -side * 38))
            # Lower sculpted temple-vane plates framing the calyx
            add_sculpted_plume(w_l, (side * 2.0, 10.0, 1.0), (side * 8.8, 5.2, 3.4), (side * 0.8, -0.7, -0.35), 1.85, 0.40, "wing", "filigree", segs=4)
            add_sculpted_plume(w_l, (side * 2.2, 9.2, 1.2), (side * 6.4, 3.4, 3.0), (side * 0.6, -0.8, -0.25), 1.35, 0.34, "filigree", None, segs=4)

        elif element == "nature":
            # Lush Concave Botanical Orchid / Leaf Wings with glowing golden midrib & graceful curled tips!
            add_curved_wing_sheet(
                w_u,
                root=(side * 1.9, 12.2, 0.8),
                tip=(side * 13.4, 18.0, 3.8),
                upper_ctrl=(side * 7.2, 17.8, 1.2),
                lower_ctrl=(side * 8.4, 9.4, 2.8),
                wing_mat="wing", vein_mat="halo",
                rows=10, cols=6, camber=1.18, thick=0.18, scallops=2.0, scallop_amp=0.08,
            )
            add_curved_wing_sheet(
                w_l,
                root=(side * 1.7, 10.2, 0.9),
                tip=(side * 10.0, 4.8, 3.4),
                upper_ctrl=(side * 6.4, 9.8, 1.8),
                lower_ctrl=(side * 5.6, 4.4, 2.6),
                wing_mat="wing", vein_mat="halo",
                rows=8, cols=5, camber=0.85, thick=0.16, scallops=2.0, scallop_amp=0.08, add_inner_veins=False,
            )
            # Delicate blooming pollen bud at upper wing crest
            w_u.gem((side * 5.2, 14.6, 1.1), 0.55, 0.82, 0.52, 6, "mote", tilt=(0, 0, -side * 24))

        else:  # wind
            # Long Sweeping Zephyr Falcon-Sylph Feather Wings (5 graceful upturned airy primaries + 3 lower streamers)
            w_u.spline_tube([
                (side * 1.9, 12.2, 0.9), (side * 6.4, 16.6, 1.8), (side * 11.4, 20.0, 3.4), (side * 14.8, 22.8, 5.0)
            ], [0.26, 0.22, 0.15, 0.05], 5, "filigree", samples=2)
            for k in range(5):
                t = k / 4.0
                rp = (side * (2.2 + t * 5.6), 12.6 + t * 4.2, 1.0 + t * 1.5)
                tp = (side * (9.4 + t * 5.8), 14.6 + t * 8.6 - (1.0 - t) * 1.4, 3.2 + t * 2.4)
                bow = (side * 1.4, 2.4 - t * 0.4, -0.75)
                add_sculpted_plume(w_u, rp, tp, bow, 1.55 - t * 0.18, 0.22, "wing" if k % 2 == 0 else "tail", "filigree" if k == 0 else None, segs=4)
            for k in range(3):
                t = k / 2.0
                rp = (side * (1.8 + t * 2.4), 10.2 - t * 0.7, 1.1 + t * 0.5)
                tp = (side * (8.6 + t * 3.4), 7.8 + t * 2.8, 4.2 + t * 1.2)
                bow = (side * 1.1, -0.6 + t * 0.4, -0.45)
                add_sculpted_plume(w_l, rp, tp, bow, 1.22 - t * 0.16, 0.20, "tail", None, segs=4)

    # ------------------------------------------------------------------
    # 3. FLUID 3-STRAND S-CURVE RIBBON TAIL (3 articulated bones)
    # ------------------------------------------------------------------
    add_flowing_ribbon_tail(model, element)

    # ------------------------------------------------------------------
    # 4. SLEEK TILTED ENGRAVED RUNIC HALO (orbit_a) & CRYSTAL MOTES (motes)
    # ------------------------------------------------------------------
    orbit_a = model.bone("orbit_a", (0.0, 16.0, 0.0), parent="core")
    orbit_a.torus((0.0, 15.9, 0.0), 4.15, 0.24, 18, 4, "halo", tilt=(68, 0, -18), diamond=True)
    if element in ("lightning", "wind"):
        orbit_a.torus((0.0, 15.9, 0.0), 3.35, 0.15, 16, 4, "mote", tilt=(62, 0, 22), diamond=True)

    motes = model.bone("motes", (0.0, 19.6, 0.0), parent="core")
    motes.gem((0.0, 20.5, 0.0), 0.56, 1.25, 0.56, 6, "mote")
    motes.gem((-2.35, 19.3, 0.0), 0.44, 0.96, 0.44, 6, "mote", tilt=(0, 0, 12))
    motes.gem((2.35, 19.3, 0.0), 0.44, 0.96, 0.44, 6, "mote", tilt=(0, 0, -12))

    name = "elemental_wisp" if element == "fire" else "elemental_wisp_" + element
    model.save(ASSETS_V4 / "geo/entity" / (name + ".geo.json"))


if __name__ == "__main__":
    for variant in ("fire", "water", "ice", "lightning", "earth", "nature", "wind"):
        build(variant)
