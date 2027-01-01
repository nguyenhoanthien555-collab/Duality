#!/usr/bin/env python3
"""AAA Sculptor for Dawn Seraph (Solariel) & Solar Pylon (`duality_v4`).

Generates:
  - src/main/resources/assets/duality_v4/geo/entity/dawn_seraph.geo.json
  - src/main/resources/assets/duality/textures/entity/dawn_seraph.png & _glowmask.png
  - src/main/resources/assets/duality/animations/entity/dawn_seraph.animation.json
  - src/main/resources/assets/duality_v4/geo/entity/solar_pylon.geo.json
  - src/main/resources/assets/duality/textures/entity/solar_pylon.png & _glowmask.png
  - src/main/resources/assets/duality/animations/entity/solar_pylon.animation.json

Strict GeckoLib 4 contracts:
  - ZERO Bedrock cubes, ZERO non-zero bone rest rotations.
  - -Z = FRONT, +Z = BACK, +Y = UP.
  - +X = Seraph's RIGHT (spear), -X = Seraph's LEFT (buckler) in GeckoLib mirrored X space.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import List, Sequence, Tuple

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aaa_mesh_lib import (
    ASSETS,
    ASSETS_V4,
    AAABoneMesh,
    AAAGeoModel,
    StudioAtlas1024,
    Vec3,
    bezier3,
    lerp,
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


# ---------------------------------------------------------------------------
# Custom High-Detail Sculpt Helpers
# ---------------------------------------------------------------------------
def add_sculpted_petal(
    bone: AAABoneMesh,
    angle_deg: float,
    y_bot: float = 9.8,
    y_top: float = 28.0,
    r_belly: float = 6.8,
    max_hw: float = 3.15,
    thick: float = 0.72,
    mat_body: str = "marble_veined",
    mat_gold: str = "gold_filigree",
    rows: int = 5,
    cols: int = 4,
):
    """Sculpts one S-curved concave veined-marble lotus calyx petal with raised gold spine & filigree."""
    rad = math.radians(angle_deg)
    rx_dir = (math.cos(rad), 0.0, math.sin(rad))   # outward radial
    tx_dir = (-math.sin(rad), 0.0, math.cos(rad))  # tangential width

    outer_grid: List[List[Vec3]] = []
    inner_grid: List[List[Vec3]] = []
    spine_pts: List[Vec3] = []
    scroll_l_pts: List[Vec3] = []
    scroll_r_pts: List[Vec3] = []

    for i in range(rows):
        t = i / (rows - 1)
        y = lerp(y_bot, y_top, t)
        # S-curve radial profile matching solar_pylon_turnaround:
        # pinched inward at bottom (r~2.4), swells gracefully around crystal belly (r~6.8 at t=0.45),
        # curves inward near neck (t=0.80), flares gracefully outward at slender lotus tip (t=1.0)
        belly = math.sin(t * math.pi) ** 0.72
        s_flare = 1.05 * math.sin((t - 0.52) * math.pi * 1.45) * (t ** 1.4)
        r_mid = 2.25 + (r_belly - 2.25) * belly + s_flare

        # Broad sculptural lotus blade width tapering cleanly to both tips
        w_env = (math.sin(max(0.015, min(0.985, t)) * math.pi) ** 0.62) * (1.0 - 0.14 * t)
        hw = max(0.08, max_hw * w_env)
        th = max(0.07, thick * (0.45 + 0.55 * math.sin(t * math.pi)))

        out_row: List[Vec3] = []
        in_row: List[Vec3] = []
        for j in range(cols):
            uf = j / (cols - 1)
            sn = uf * 2.0 - 1.0  # -1..+1 across width
            cup = (1.0 - sn * sn) * (0.95 * w_env)
            keel = (1.0 - abs(sn)) * (0.42 * w_env)
            r_out = r_mid + cup * 0.45 + keel + th * 0.55
            r_in = r_mid + cup * 0.45 - th * 0.45 * (1.0 - 0.45 * sn * sn)

            p_out = (
                rx_dir[0] * r_out + tx_dir[0] * (sn * hw),
                y,
                rx_dir[2] * r_out + tx_dir[2] * (sn * hw),
            )
            p_in = (
                rx_dir[0] * r_in + tx_dir[0] * (sn * hw),
                y,
                rx_dir[2] * r_in + tx_dir[2] * (sn * hw),
            )
            out_row.append(p_out)
            in_row.append(p_in)

        outer_grid.append(out_row)
        inner_grid.append(in_row)

        if 1 <= i <= rows - 2:
            c_out = out_row[cols // 2]
            spine_pts.append(v_add(c_out, v_scale(rx_dir, 0.22)))
            if 2 <= i <= rows - 3:
                ft = (i - 2) / max(1, (rows - 5))
                sn_s = 0.54 * math.sin(ft * math.pi * 0.92 + 0.15)
                r_s = r_mid + (1.0 - sn_s * sn_s) * (0.95 * w_env) * 0.45 + (1.0 - abs(sn_s)) * (0.42 * w_env) + th * 0.55 + 0.20
                pl = (rx_dir[0] * r_s + tx_dir[0] * (-sn_s * hw), y, rx_dir[2] * r_s + tx_dir[2] * (-sn_s * hw))
                pr = (rx_dir[0] * r_s + tx_dir[0] * (sn_s * hw), y, rx_dir[2] * r_s + tx_dir[2] * (sn_s * hw))
                scroll_l_pts.append(pl)
                scroll_r_pts.append(pr)

    bone._add_grid(outer_grid, mat_body, closed_u=False, double_sided=False, out_override=rx_dir)
    bone._add_grid(inner_grid, mat_body, closed_u=False, double_sided=False, out_override=v_scale(rx_dir, -1.0))

    for i in range(rows - 1):
        v0, v1 = i / (rows - 1), (i + 1) / (rows - 1)
        bone.add_quad(
            outer_grid[i][0], inner_grid[i][0], inner_grid[i + 1][0], outer_grid[i + 1][0],
            mat_gold, (0.1, v0), (0.9, v0), (0.9, v1), (0.1, v1), v_scale(tx_dir, -1.0),
        )
        bone.add_quad(
            inner_grid[i][-1], outer_grid[i][-1], outer_grid[i + 1][-1], inner_grid[i + 1][-1],
            mat_gold, (0.1, v0), (0.9, v0), (0.9, v1), (0.1, v1), tx_dir,
        )

    spine_rads = [0.22 * (0.45 + 0.55 * math.sin(k / max(1, len(spine_pts) - 1) * math.pi)) for k in range(len(spine_pts))]
    bone.spline_tube(spine_pts, spine_rads, 5, mat_gold, samples=1)
    if len(scroll_l_pts) >= 3:
        sr = [0.16 * (0.55 + 0.45 * math.sin(k / max(1, len(scroll_l_pts) - 1) * math.pi)) for k in range(len(scroll_l_pts))]
        bone.spline_tube(scroll_l_pts, sr, 4, mat_gold, samples=1)
        bone.spline_tube(scroll_r_pts, sr, 4, mat_gold, samples=1)

    clasp_pt = v_add(outer_grid[rows // 3][cols // 2], v_scale(rx_dir, 0.25))
    bone.gem(clasp_pt, 0.44, 0.98, 0.44, 6, mat_gold, tilt=(0, -angle_deg, 0))


def add_angled_drape(
    bone: AAABoneMesh,
    stations: Sequence[Tuple[Vec3, float, float]],
    angle_y_deg: float,
    mat: str,
    cols: int = 9,
    pleats: int = 5,
    pleat_depth: float = 0.36,
    thick: float = 0.22,
):
    """Cloth drape oriented at an arbitrary yaw angle around Y (for side/back split vestment panels)."""
    rad = math.radians(angle_y_deg)
    # Local +Z points along outward normal, local +X along tangent
    out_dir = (math.sin(rad), 0.0, math.cos(rad))
    tan_dir = (math.cos(rad), 0.0, -math.sin(rad))

    fg: List[List[Vec3]] = []
    bg: List[List[Vec3]] = []
    n = len(stations)
    for i, (c, hw, arch) in enumerate(stations):
        t = i / max(1, n - 1)
        fr: List[Vec3] = []
        br: List[Vec3] = []
        for j in range(cols):
            uf = j / (cols - 1)
            sn = uf * 2.0 - 1.0
            wrap = (1.0 - sn * sn) * arch
            fold = math.sin(uf * math.pi * pleats) * pleat_depth * (0.25 + 0.75 * t)
            off_n = wrap + fold
            pf = v_add(v_add(c, v_scale(tan_dir, sn * hw)), v_scale(out_dir, off_n))
            pb = v_sub(pf, v_scale(out_dir, thick))
            fr.append(pf)
            br.append(pb)
        fg.append(fr)
        bg.append(br)

    bone._add_grid(fg, mat, closed_u=False, double_sided=False, out_override=out_dir)
    bone._add_grid(bg, mat, closed_u=False, double_sided=False, out_override=v_scale(out_dir, -1.0))
    for side_col, sgn in ((0, -1.0), (cols - 1, 1.0)):
        side_out = v_scale(tan_dir, sgn)
        for i in range(n - 1):
            bone.add_quad(
                fg[i][side_col], bg[i][side_col], bg[i + 1][side_col], fg[i + 1][side_col],
                mat, (0.02, i / (n - 1)), (0.06, i / (n - 1)),
                (0.06, (i + 1) / (n - 1)), (0.02, (i + 1) / (n - 1)), side_out,
            )


def add_seraph_wing_segment(
    bone: AAABoneMesh,
    side: float,
    arch_pts: Sequence[Vec3],
    arch_radii: Sequence[float],
    n_coverts: int,
    n_secondaries: int,
    n_primaries: int,
    base_len: float,
    tip_len: float,
    drop_dir_y: float,
    sweep_z: float,
    fw: float,
    is_tip: bool = False,
):
    """Builds a plush, broad 3-row staggered feathered seraph wing segment matching concept_02."""
    # Sculpted golden leading-edge wing arch
    bone.spline_tube(arch_pts, arch_radii, 6, "gold_filigree", samples=3, cap_start=not is_tip, cap_end=is_tip)

    def sample_arch(u: float) -> Vec3:
        return bezier3(arch_pts[0], arch_pts[1], arch_pts[2], arch_pts[3], u)

    # Row 1: Sleek gilded leading-edge covert feathers hugging the golden wing arch (never burying ivory plumage!)
    for k in range(n_coverts):
        tf = (k + 0.30) / max(1, n_coverts)
        u = 0.04 + tf * 0.90
        rp = sample_arch(u)
        flen = lerp(base_len * 0.34, tip_len * 0.36, tf)
        dx_f = 0.24 + 0.32 * tf + (0.14 if is_tip else 0.0)
        dy_f = drop_dir_y * (1.02 - 0.30 * tf)
        tp = (rp[0] + side * flen * dx_f, rp[1] + flen * dy_f, rp[2] + sweep_z * 0.20 - 0.26)
        bow = (side * 0.45, 0.72, -0.30)
        bone.feather(rp, tp, bow, fw * 0.88, 0.32, "feather_gold", segs=3)

    # Row 2: Broad lush ivory-cream overlapping secondary feathers forming a full feathered curtain!
    for k in range(n_secondaries):
        tf = (k + 0.18) / max(1, n_secondaries)
        u = 0.03 + tf * 0.93
        rp = v_add(sample_arch(u), (0.0, -0.55, 0.26))
        flen = lerp(base_len * 0.96, tip_len * 1.05, tf)
        dx_f = 0.16 + 0.34 * tf + (0.18 if is_tip else 0.0)
        dy_f = drop_dir_y * (1.16 - 0.34 * tf)
        tp = (rp[0] + side * flen * dx_f, rp[1] + flen * dy_f, rp[2] + sweep_z * 0.52 + 0.14 * k)
        bow = (side * 1.05, 1.45, 0.42)
        bone.feather(rp, tp, bow, fw * 1.28, 0.36, "feather_ivory", segs=3)

    # Row 3: Long majestic sweeping ivory-to-gold primary flight feathers!
    for k in range(n_primaries):
        tf = k / max(1, n_primaries - 1) if n_primaries > 1 else 0.5
        u = 0.04 + tf * 0.95
        rp = v_add(sample_arch(u), (0.0, -0.95, 0.58))
        flen = lerp(base_len * 1.32, tip_len * 1.42, tf) * (1.0 + (0.14 * tf if is_tip else 0.0))
        dx_f = 0.18 + 0.42 * tf + (0.20 * tf if is_tip else 0.0)
        if is_tip and drop_dir_y > -0.68:
            # Upper wingtip primaries fan dramatically outward-and-skyward like an eagle/seraph!
            dy_f = lerp(-0.92, 0.38, tf ** 1.15)
        elif is_tip and drop_dir_y < -0.85:
            # Lower wingtip primaries curve gracefully inward-and-downward framing the gown!
            dy_f = lerp(-1.05, -0.65, tf)
        else:
            dy_f = drop_dir_y * (1.18 - 0.42 * tf)
        tp = (rp[0] + side * flen * dx_f, rp[1] + flen * dy_f, rp[2] + sweep_z * 0.85 + 0.18 * k)
        bow = (side * 1.35, 1.75, 0.58)
        bone.feather(rp, tp, bow, fw * (1.30 + 0.14 * tf), 0.36, "feather_tip_gold", segs=3)


# ===========================================================================
# 1. DAWN SERAPH (SOLARIEL) — 32 Bones, ~22,000-26,000 Tris
# ===========================================================================
def build_dawn_seraph(geo_only: bool = False):
    at = StudioAtlas1024()
    at.add_gold("gold_filigree", (96, 62, 16), (218, 170, 58), (255, 240, 166), filigree=True, glow=0.0)
    at.add_gold("gold_bright", (134, 92, 24), (242, 198, 84), (255, 248, 188), filigree=False, glow=0.22)
    at.add_marble("alabaster", (142, 136, 130), (234, 228, 218), (255, 252, 246), (188, 166, 124), gold_trim=False)
    at.add_marble("porcelain", (168, 162, 158), (240, 236, 230), (255, 253, 250), (206, 198, 188), gold_trim=False)
    at.add_fabric("silk_ivory", (162, 154, 144), (236, 230, 218), (255, 253, 248),
                  trim=(226, 182, 72), edge_trim=True, embroidery=(216, 172, 66))
    at.add_fabric("silk_crimson", (78, 14, 20), (154, 28, 38), (214, 62, 58),
                  trim=(238, 196, 86), edge_trim=True, embroidery=(236, 192, 82))
    at.add_feather("feather_gold", (132, 86, 22), (222, 172, 58), (255, 228, 136), glow_tip=None)
    at.add_feather("feather_ivory", (184, 176, 166), (238, 232, 220), (255, 250, 236), glow_tip=None)
    at.add_feather("feather_tip_gold", (222, 216, 206), (244, 226, 176), (244, 188, 66), glow_tip=(255, 224, 118))
    at.add_crystal("sun_gem", (204, 118, 16), (255, 196, 56), (255, 254, 224), glow_amt=235)
    at.add_metal("spear_blade", (148, 108, 34), (238, 206, 118), (255, 250, 218),
                 glow_edge=(255, 236, 146), fuller=True, trim_hairline=(255, 244, 188))
    at.add_gold("visor_gold", (118, 80, 22), (232, 186, 72), (255, 246, 182), filigree=True, glow=0.45)

    gm = AAAGeoModel("geometry.dawn_seraph", 8.0, 8.0, 2.6, at)

    # ---- 1. PELVIS (Root, y=31.0) ----
    pelvis = gm.bone("pelvis", (0.0, 31.0, 0.0))
    # Sculpted alabaster-and-gold hip girdle & V-shaped cathedral belt
    pelvis.lathe(
        [(28.2, 5.2), (30.2, 4.9), (32.2, 4.5), (33.6, 4.4)],
        16, "alabaster", sx=1.08, sz=0.72,
    )
    # Ornate V-shaped golden belt dipping down at front (-Z) & back (+Z)
    belt_pts = [
        (-5.3, 31.8, 0.0), (-3.8, 31.2, -2.8), (0.0, 29.0, -4.1),
        (3.8, 31.2, -2.8), (5.3, 31.8, 0.0), (3.8, 31.4, 2.9),
        (0.0, 29.6, 3.8), (-3.8, 31.4, 2.9), (-5.3, 31.8, 0.0),
    ]
    pelvis.spline_tube(belt_pts, [0.58, 0.66, 0.85, 0.66, 0.58, 0.66, 0.78, 0.66, 0.58], 8, "gold_filigree", samples=3, cap_start=False, cap_end=False)
    # Front central diamond belt clasp & sun stud
    pelvis.gem((0.0, 29.3, -4.3), 1.35, 2.05, 0.75, 8, "gold_bright")
    pelvis.gem((0.0, 29.3, -4.65), 0.62, 0.92, 0.45, 6, "sun_gem")
    # Sculpted side hip tassets (layered alabaster + gold trim)
    for side in (-1.0, 1.0):
        pelvis.feather(
            (side * 4.4, 31.4, -1.2), (side * 6.4, 24.5, -0.6),
            (side * 1.1, 0.2, -0.8), 2.1, 0.55, "alabaster", segs=5,
        )
        pelvis.spline_tube(
            [(side * 4.6, 31.6, -1.4), (side * 6.2, 28.0, -1.1), (side * 6.5, 24.5, -0.6)],
            [0.36, 0.34, 0.24], 6, "gold_filigree", samples=3,
        )

    # ---- 2. ROBE_FRONT (Layered split front celestial vestments + floating crimson sashes) ----
    robe_front = gm.bone("robe_front", (0.0, 30.0, -3.2), parent="pelvis")
    # Central pointed diamond-hemmed ivory alabaster front tabard (with golden border)
    robe_front.cloth_drape(
        [
            ((0.0, 29.8, -3.4), 2.6, 0.55),
            ((0.0, 24.2, -4.2), 3.3, 0.72),
            ((0.0, 17.8, -4.8), 3.1, 0.68),
            ((0.0, 11.4, -5.0), 2.2, 0.52),
            ((0.0, 6.2, -4.8), 0.55, 0.22),
        ],
        "silk_ivory", cols=9, pleats=3, pleat_depth=0.28, thick=0.28, face_dir=-1.0,
    )
    # Recessed deep crimson inner robes behind the split front panels
    robe_front.cloth_drape(
        [
            ((0.0, 29.2, -2.5), 4.2, 0.55),
            ((0.0, 21.5, -3.1), 5.6, 0.75),
            ((0.0, 13.0, -3.4), 6.2, 0.80),
            ((0.0, 4.8, -3.2), 4.4, 0.60),
            ((0.0, 2.2, -2.8), 1.4, 0.28),
        ],
        "silk_crimson", cols=11, pleats=7, pleat_depth=0.42, thick=0.26, face_dir=-1.0,
    )
    # Twin left & right parted outer ivory front-side skirt panels (creating the iconic split gown!)
    for side in (-1.0, 1.0):
        add_angled_drape(
            robe_front,
            [
                ((side * 3.2, 29.4, -2.4), 2.3, 0.45),
                ((side * 4.8, 22.0, -2.8), 3.1, 0.65),
                ((side * 6.4, 14.0, -2.8), 3.6, 0.78),
                ((side * 7.6, 6.6, -2.4), 2.8, 0.58),
                ((side * 7.2, 3.4, -2.0), 0.9, 0.24),
            ],
            angle_y_deg=180.0 - side * 34.0,
            mat="silk_ivory", cols=9, pleats=5, pleat_depth=0.36, thick=0.26,
        )
        # Flowing diagonal crimson & gold-trimmed waist sashes streaming outward!
        add_angled_drape(
            robe_front,
            [
                ((side * 3.6, 30.2, -2.6), 0.95, 0.18),
                ((side * 6.2, 23.8, -1.6), 1.15, 0.24),
                ((side * 8.6, 17.6, -0.4), 1.25, 0.26),
                ((side * 10.6, 12.2, 0.8), 0.85, 0.18),
            ],
            angle_y_deg=180.0 - side * 56.0,
            mat="silk_crimson", cols=5, pleats=2, pleat_depth=0.14, thick=0.18,
        )

    # ---- 3 & 4. ROBE_BACK_L & ROBE_BACK_R (Split pleated celestial back train + crimson lining) ----
    for side, bname in ((-1.0, "robe_back_l"), (1.0, "robe_back_r")):
        rb = gm.bone(bname, (side * 3.0, 30.0, 2.4), parent="pelvis")
        # Outer deeply pleated alabaster-ivory back skirt panel
        add_angled_drape(
            rb,
            [
                ((side * 2.4, 29.6, 2.8), 2.8, 0.55),
                ((side * 3.8, 22.0, 3.8), 4.0, 0.82),
                ((side * 5.2, 13.8, 5.0), 4.8, 0.98),
                ((side * 6.4, 6.2, 6.2), 4.2, 0.82),
                ((side * 5.8, 3.2, 6.6), 1.5, 0.34),
            ],
            angle_y_deg=side * 26.0,
            mat="silk_ivory", cols=11, pleats=6, pleat_depth=0.48, thick=0.28,
        )
        # Inner crimson embroidered back lining peeking cleanly underneath
        add_angled_drape(
            rb,
            [
                ((side * 1.4, 28.8, 1.9), 2.2, 0.42),
                ((side * 2.2, 20.6, 2.6), 3.0, 0.58),
                ((side * 3.0, 12.0, 3.4), 3.4, 0.65),
                ((side * 3.2, 4.4, 4.0), 2.4, 0.45),
                ((side * 2.4, 1.8, 4.2), 0.7, 0.18),
            ],
            angle_y_deg=side * 16.0,
            mat="silk_crimson", cols=7, pleats=4, pleat_depth=0.32, thick=0.24,
        )

    # ---- 5. SPINE (Lower/mid torso corset, y=33.0) ----
    spine = gm.bone("spine", (0.0, 33.0, 0.0), parent="pelvis")
    spine.lathe(
        [(32.2, 4.4), (34.4, 4.6), (36.8, 5.1), (39.0, 5.7)],
        16, "alabaster", sx=1.08, sz=0.68, keel_z=0.55,
    )
    # Sculpted golden rib-filigree chevrons wrapping the mid torso
    for y_rib in (33.8, 35.8, 37.8):
        r_pts = [
            (-4.6, y_rib + 0.6, 0.4), (-3.2, y_rib + 0.1, -2.6),
            (0.0, y_rib - 0.8, -3.7), (3.2, y_rib + 0.1, -2.6),
            (4.6, y_rib + 0.6, 0.4),
        ]
        spine.spline_tube(r_pts, [0.24, 0.28, 0.34, 0.28, 0.24], 6, "gold_filigree", samples=2)
    # Dorsal sculpted gold spine crest on back (+Z)
    spine.spline_tube(
        [(0.0, 31.8, 3.2), (0.0, 35.2, 3.5), (0.0, 38.8, 3.9)],
        [0.45, 0.52, 0.60], 6, "gold_filigree", samples=3,
    )

    # ---- 6. CHEST (Sculpted cuirass, 12-ray sunburst chest relief, high-collar mantle, crimson stoles) ----
    chest = gm.bone("chest", (0.0, 38.5, 0.0), parent="spine")
    # V-tapered alabaster & gilded cathedral breastplate
    chest.lathe(
        [(38.0, 5.5), (40.8, 6.7), (43.6, 7.6), (45.6, 6.4), (47.2, 3.6)],
        18, "alabaster", sx=1.06, sz=0.68, keel_z=0.85,
    )
    # Gilded pectoral trim arches
    for side in (-1.0, 1.0):
        chest.spline_tube(
            [(0.0, 38.6, -4.4), (side * 3.8, 40.4, -4.2), (side * 6.8, 43.4, -2.4), (side * 6.2, 45.8, 0.8)],
            [0.36, 0.40, 0.44, 0.38], 6, "gold_filigree", samples=3,
        )
    # **RAISED 3D 12-RAYED SUNBURST CHEST RELIEF + GLOWING HEART CRYSTAL GEM!**
    chest.starburst_relief((0.0, 41.6, -4.95), 1.55, 4.35, 12, 0.72, "gold_bright", face_dir=-1.0)
    chest.torus((0.0, 41.6, -5.25), 1.65, 0.34, 18, 6, "gold_filigree")
    chest.gem((0.0, 41.6, -5.35), 1.38, 1.55, 0.85, 10, "sun_gem")

    # Twin crimson velvet stole ribbons draping down front sides of chest
    for side in (-1.0, 1.0):
        chest.cloth_drape(
            [
                ((side * 3.4, 46.2, -3.2), 1.05, 0.25),
                ((side * 4.4, 41.8, -4.1), 1.15, 0.32),
                ((side * 4.2, 36.2, -3.8), 1.05, 0.28),
                ((side * 3.8, 31.6, -3.2), 0.90, 0.20),
            ],
            "silk_crimson", cols=5, pleats=2, pleat_depth=0.12, thick=0.22, face_dir=-1.0,
        )

    # Raised golden high-collar cathedral mantle framing the head!
    collar_outer = [
        (-5.8, 45.6, -2.4), (-6.8, 48.8, -0.4), (-6.4, 52.2, 2.4),
        (-3.6, 54.4, 4.2), (0.0, 55.2, 4.6),
        (3.6, 54.4, 4.2), (6.4, 52.2, 2.4), (6.8, 48.8, -0.4), (5.8, 45.6, -2.4),
    ]
    chest.spline_tube(collar_outer, [0.48, 0.62, 0.72, 0.80, 0.86, 0.80, 0.72, 0.62, 0.48], 8, "gold_bright", samples=3)
    # Sculpted alabaster-and-gold fan backing inside the high collar
    chest.cloth_drape(
        [
            ((0.0, 45.8, 2.8), 5.6, 1.6),
            ((0.0, 49.4, 3.6), 6.2, 2.0),
            ((0.0, 53.2, 4.2), 4.6, 1.4),
            ((0.0, 54.8, 4.4), 2.2, 0.6),
        ],
        "alabaster", cols=9, pleats=3, pleat_depth=0.16, thick=0.32, face_dir=1.0,
    )
    # Back diamond filigree mantle clasp (matching back view of concept_02!)
    chest.gem((0.0, 44.2, 4.45), 2.4, 2.9, 0.85, 8, "gold_filigree")
    chest.gem((0.0, 44.2, 4.85), 1.1, 1.4, 0.55, 6, "alabaster")
    # Upper back sculpted wing-mount scapulae
    for side in (-1.0, 1.0):
        chest.gem((side * 3.8, 42.2, 3.8), 2.2, 3.8, 1.25, 8, "alabaster")
        chest.gem((side * 3.4, 36.8, 3.8), 1.8, 3.2, 1.10, 8, "gold_filigree")

    # ---- 7. NECK (y=47.0) ----
    neck = gm.bone("neck", (0.0, 47.0, 0.0), parent="chest")
    neck.lathe([(46.4, 2.35), (47.8, 2.05), (49.4, 2.15)], 12, "porcelain", sz=0.95)
    neck.torus((0.0, 47.0, 0.0), 2.45, 0.36, 16, 6, "gold_filigree", tilt=(90, 0, 0))

    # ---- 8. HEAD (Serene porcelain face, ivory hair locks, crisp golden blindfold visor) ----
    head = gm.bone("head", (0.0, 49.0, 0.0), parent="neck")
    # Sculpted porcelain face/helm with subtle chin & jaw taper
    head.lathe(
        [
            (48.6, 1.45),  # delicate chin
            (49.8, 2.55),  # jawline
            (51.4, 3.35),  # cheekbones
            (53.2, 3.72),  # brow
            (55.2, 3.65),  # upper cranium
            (56.8, 2.65),  # crown curve
            (57.7, 1.05),  # top apex
        ],
        18, "porcelain", sx=0.96, sz=1.08, keel_z=0.32,
    )
    # Crisp golden blindfold visor band with winged celestial filigree, glowing sun-sigil & flowing cheek-framing hair!
    head.lathe(
        [(52.1, 3.70), (53.6, 3.88)],
        18, "visor_gold", sx=0.98, sz=1.10, cap_bottom=False, cap_top=False,
    )
    head.torus((0.0, 52.1, 0.0), 3.74, 0.22, 18, 4, "gold_bright", tilt=(90, 0, 0))
    head.torus((0.0, 53.6, 0.0), 3.90, 0.22, 18, 4, "gold_bright", tilt=(90, 0, 0))
    # Sculpted delicate nose bridge & cheek filigree + glowing solar sigil on visor brow
    head.spline_tube([(0.0, 52.2, -4.15), (0.0, 50.8, -4.18), (0.0, 50.1, -3.72)], [0.24, 0.28, 0.16], 6, "porcelain", samples=2)
    head.gem((0.0, 52.85, -4.25), 0.52, 0.86, 0.34, 6, "sun_gem")
    # Graceful winged golden temple filigree & cheek-framing flowing ivory hair locks!
    for side in (-1.0, 1.0):
        # Sweeping golden temple feather-wings flanking the blindfold visor
        head.feather((side * 3.2, 52.8, -2.0), (side * 6.4, 55.2, 1.6), (side * 0.6, 1.0, -0.4), 1.15, 0.24, "gold_bright", segs=4)
        head.feather((side * 3.4, 52.2, -1.6), (side * 5.6, 53.2, 1.8), (side * 0.5, 0.6, -0.3), 0.85, 0.20, "gold_filigree", segs=4)
        # Front cheek-framing flowing hair tresses draping past jaw & shoulders (visible from front & 3/4!)
        head.spline_tube(
            [
                (side * 2.8, 54.4, -2.2),
                (side * 3.5, 51.6, -2.1),
                (side * 3.4, 48.4, -1.5),
                (side * 3.1, 45.2, -1.0),
            ],
            [0.64, 0.72, 0.58, 0.18], 6, "porcelain", samples=2,
        )
        # Flowing back-side hair locks draping behind ears & nape
        for off_z, r0 in ((0.4, 0.68), (1.6, 0.78), (2.8, 0.72)):
            head.spline_tube(
                [
                    (side * 3.1, 53.6, off_z),
                    (side * 3.6, 50.8, off_z + 0.5),
                    (side * 3.2, 47.6, off_z + 0.8),
                    (side * 2.4, 45.4, off_z + 0.6),
                ],
                [r0, r0 * 0.92, r0 * 0.72, 0.22], 6, "porcelain", samples=2,
            )

    # ---- 9. CROWN (7-rayed sunburst diadem crown, y=54.5) ----
    crown = gm.bone("crown", (0.0, 54.5, 0.0), parent="head")
    # Engraved golden brow circlet
    crown.torus((0.0, 54.4, 0.0), 3.82, 0.36, 22, 6, "gold_filigree", tilt=(86, 0, 0))
    crown.gem((0.0, 54.6, -4.15), 0.72, 1.05, 0.55, 8, "sun_gem")
    # Tall 7-rayed sunburst diadem (beveled needle rays, tallest central ray!)
    ray_specs = [
        (-74, 5.4, 0.56),
        (-50, 7.2, 0.66),
        (-25, 9.0, 0.76),
        (0, 11.4, 0.92),
        (25, 9.0, 0.76),
        (50, 7.2, 0.66),
        (74, 5.4, 0.56),
    ]
    for deg, length, w_ray in ray_specs:
        ang = math.radians(deg)
        sx_d, sy_d = math.sin(ang), math.cos(ang)
        p0 = (sx_d * 3.2, 54.2 + sy_d * 1.9, -1.6 + abs(deg) * 0.025)
        p1 = (sx_d * (3.2 + length * 0.88), 54.2 + sy_d * (1.9 + length), -0.6 + abs(deg) * 0.032)
        crown.feather(p0, p1, (sx_d * 0.2, 0.35, -0.25), w_ray, 0.30, "gold_bright", segs=5)
        # Small golden jewel bead at ray base
        crown.gem(p0, 0.38, 0.38, 0.38, 6, "gold_filigree")

    # ---- 10, 11, 12. CONCENTRIC ARMILLARY HALO RINGS (ring_0, ring_1, ring_2) ----
    halo_c = (0.0, 53.2, 5.4)
    ring0 = gm.bone("ring_0", halo_c, parent="chest")
    ring0.torus(halo_c, 11.2, 0.56, 32, 8, "gold_filigree", diamond=True)
    ring0.torus(halo_c, 9.6, 0.28, 28, 6, "gold_bright")
    for k in range(8):
        a = k * math.pi / 4.0
        sp0 = (halo_c[0] + math.cos(a) * 9.6, halo_c[1] + math.sin(a) * 9.6, halo_c[2])
        sp1 = (halo_c[0] + math.cos(a) * 11.2, halo_c[1] + math.sin(a) * 11.2, halo_c[2])
        ring0.spline_tube([sp0, sp1], [0.22, 0.22], 6, "gold_bright", samples=1)

    halo_c1 = (0.0, 53.2, 6.2)
    ring1 = gm.bone("ring_1", halo_c1, parent="chest")
    ring1.torus(halo_c1, 15.2, 0.68, 36, 8, "gold_filigree", diamond=True)
    ring1.torus(halo_c1, 13.8, 0.26, 32, 6, "gold_bright")
    # Starburst cardinal sun-gems on outer halo ring (matching concept_02!)
    for k in range(4):
        a = math.pi / 2.0 + k * math.pi / 2.0
        gx = halo_c1[0] + math.cos(a) * 15.3
        gy = halo_c1[1] + math.sin(a) * 15.3
        ring1.starburst_relief((gx, gy, halo_c1[2]), 0.92, 2.55, 8, 0.52, "gold_bright", face_dir=-1.0)
        ring1.gem((gx, gy, halo_c1[2] - 0.15), 0.78, 0.78, 0.65, 8, "sun_gem")
    # Smaller inter-cardinal golden sun-beads
    for k in range(4):
        a = math.pi / 4.0 + k * math.pi / 2.0
        gx = halo_c1[0] + math.cos(a) * 15.2
        gy = halo_c1[1] + math.sin(a) * 15.2
        ring1.gem((gx, gy, halo_c1[2]), 0.72, 0.72, 0.52, 8, "gold_bright")

    halo_c2 = (0.0, 53.2, 7.2)
    ring2 = gm.bone("ring_2", halo_c2, parent="chest")
    ring2.torus(halo_c2, 18.4, 0.44, 32, 6, "gold_bright", tilt=(24, 18, 0), diamond=True)
    for k in range(6):
        a = k * math.pi / 3.0
        p = rot_xyz((halo_c2[0] + math.cos(a) * 18.4, halo_c2[1] + math.sin(a) * 18.4, halo_c2[2]), 24, 18, 0, halo_c2)
        ring2.gem(p, 0.55, 0.55, 0.55, 6, "sun_gem" if k % 2 == 0 else "gold_filigree")

    # ---- 13-24. 6 LUSH 3-ROW CURVED FEATHERED SERAPHIM WINGS (12 bones) ----
    # Tier 1: Upper pair skyrocketing +40 deg (broad plush plumage!)
    # Tier 2: Middle pair sweeping wide horizontally
    # Tier 3: Lower pair sweeping downward -40 deg framing the gown
    wing_tiers = [
        # (l_base, l_tip, r_base, r_tip, py, z0, mid_dx, mid_dy, mid_dz, tip_dx, tip_dy, tip_dz,
        #  b_len, m_len, t_len, drop_dir_y, fw)
        ("wing_l1_base", "wing_l1_tip", "wing_r1_base", "wing_r1_tip",
         44.5, 3.8, 15.0, 15.2, 2.8, 30.5, 32.5, 5.6, 12.2, 16.2, 18.2, -0.60, 3.15),
        ("wing_l2_base", "wing_l2_tip", "wing_r2_base", "wing_r2_tip",
         39.2, 4.4, 14.8, 2.0, 2.8, 29.5, -1.6, 5.4, 10.8, 14.0, 15.6, -0.76, 2.90),
        ("wing_l3_base", "wing_l3_tip", "wing_r3_base", "wing_r3_tip",
         34.4, 4.2, 12.6, -9.2, 2.6, 23.0, -23.5, 5.2, 10.0, 12.8, 14.2, -0.92, 2.70),
    ]
    for lb, lt, rb, rt, py, z0, mdx, mdy, mdz, tdx, tdy, tdz, blen, mlen, tlen, ddy, fw in wing_tiers:
        for side, bname, tname in ((-1.0, lb, lt), (1.0, rb, rt)):
            p_root = (side * 4.4, py, z0)
            p_mid = (side * (4.4 + mdx), py + mdy, z0 + mdz)
            p_tip = (side * (4.4 + tdx), py + tdy, z0 + tdz)

            wb = gm.bone(bname, p_root, parent="chest")
            arch_base = [
                p_root,
                (lerp(p_root[0], p_mid[0], 0.35), lerp(p_root[1], p_mid[1], 0.35) + 2.2, lerp(p_root[2], p_mid[2], 0.35) + 0.6),
                (lerp(p_root[0], p_mid[0], 0.72), lerp(p_root[1], p_mid[1], 0.72) + 1.8, lerp(p_root[2], p_mid[2], 0.72) + 0.9),
                p_mid,
            ]
            add_seraph_wing_segment(
                wb, side, arch_base, [0.85, 0.74, 0.58, 0.48],
                n_coverts=5, n_secondaries=6, n_primaries=6,
                base_len=blen, tip_len=mlen, drop_dir_y=ddy, sweep_z=2.2, fw=fw, is_tip=False,
            )

            wt = gm.bone(tname, p_mid, parent=bname)
            arch_tip = [
                p_mid,
                (lerp(p_mid[0], p_tip[0], 0.35), lerp(p_mid[1], p_tip[1], 0.35) + 1.6, lerp(p_mid[2], p_tip[2], 0.35) + 0.8),
                (lerp(p_mid[0], p_tip[0], 0.72), lerp(p_mid[1], p_tip[1], 0.72) + 1.0, lerp(p_mid[2], p_tip[2], 0.72) + 1.1),
                p_tip,
            ]
            add_seraph_wing_segment(
                wt, side, arch_tip, [0.48, 0.38, 0.26, 0.14],
                n_coverts=5, n_secondaries=5, n_primaries=6,
                base_len=mlen, tip_len=tlen, drop_dir_y=ddy * 0.85, sweep_z=2.6, fw=fw * 0.98, is_tip=True,
            )

    # ---- 25-28. LEFT ARM & SOLAR ASTROLABE BUCKLER (-X) ----
    shoulder_l = gm.bone("shoulder_l", (-7.2, 44.5, 0.0), parent="chest")
    shoulder_l.add_rounded_cap((-7.6, 43.6, -0.1), 2.15, 2.05, 1.95, "alabaster", segs=10, rings=5)
    # 3-tier sculpted winged cathedral pauldron
    shoulder_l.feather((-5.8, 45.2, -0.4), (-13.6, 48.2, 0.6), (-1.4, 2.6, -0.6), 3.4, 0.85, "gold_bright", segs=4)
    shoulder_l.feather((-6.4, 43.2, -0.2), (-12.4, 44.2, 0.8), (-1.0, 1.4, -0.4), 2.8, 0.72, "alabaster", segs=4)
    shoulder_l.feather((-6.8, 41.2, 0.0), (-11.2, 40.6, 0.9), (-0.7, 0.8, -0.2), 2.3, 0.62, "gold_filigree", segs=4)

    upper_arm_l = gm.bone("upper_arm_l", (-8.8, 42.5, -0.2), parent="shoulder_l")
    upper_arm_l.spline_tube([(-8.6, 42.6, -0.2), (-9.8, 39.2, -0.8), (-10.6, 36.2, -1.6)], [1.72, 1.52, 1.38], 10, "silk_crimson", samples=2)
    upper_arm_l.add_rounded_cap((-10.6, 36.2, -1.6), 1.48, 1.50, 1.48, "alabaster", segs=8, rings=4)
    upper_arm_l.torus((-10.5, 36.4, -1.5), 1.55, 0.34, 14, 4, "gold_filigree", tilt=(78, 0, -14))

    forearm_l = gm.bone("forearm_l", (-10.6, 36.2, -1.6), parent="upper_arm_l")
    forearm_l.spline_tube([(-10.6, 36.2, -1.6), (-11.4, 33.8, -3.4), (-12.0, 31.8, -5.2)], [1.42, 1.28, 1.08], 10, "alabaster", samples=3)
    forearm_l.torus((-11.8, 32.3, -4.7), 1.22, 0.28, 14, 6, "gold_bright", tilt=(56, 22, 0))
    forearm_l.add_rounded_cap((-12.1, 31.4, -5.5), 1.12, 1.10, 1.18, "alabaster", segs=10, rings=5)

    buckler = gm.bone("buckler", (-13.4, 33.2, -6.2), parent="forearm_l")
    bc = (-13.4, 33.2, -6.2)
    btilt = (12, 58, -8)
    # Outer & middle engraved concentric golden astrolabe rings
    buckler.torus(bc, 6.2, 0.58, 32, 8, "gold_filigree", tilt=btilt, diamond=True)
    buckler.torus(bc, 4.7, 0.36, 28, 6, "gold_bright", tilt=btilt)
    # Orbiting tilted inner gimbal ring
    buckler.torus(bc, 3.6, 0.30, 24, 6, "gold_bright", tilt=(46, 22, 34))
    # 4 cardinal astrolabe spokes & outer rivets
    for k in range(4):
        a = k * math.pi / 2.0
        p0 = rot_xyz((bc[0] + math.cos(a) * 1.9, bc[1] + math.sin(a) * 1.9, bc[2]), *btilt, bc)
        p1 = rot_xyz((bc[0] + math.cos(a) * 6.2, bc[1] + math.sin(a) * 6.2, bc[2]), *btilt, bc)
        buckler.spline_tube([p0, p1], [0.28, 0.24], 6, "gold_filigree", samples=2)
        p_out = rot_xyz((bc[0] + math.cos(a) * 6.6, bc[1] + math.sin(a) * 6.6, bc[2]), *btilt, bc)
        buckler.gem(p_out, 0.45, 0.45, 0.45, 6, "gold_bright")
    # Glowing central sun core orb
    buckler.gem(bc, 1.95, 1.95, 1.95, 12, "sun_gem")
    buckler.torus(bc, 2.05, 0.24, 18, 6, "gold_filigree", tilt=btilt)

    # ---- 29-32. RIGHT ARM & SOLARIS GREATSPEAR (+X) ----
    shoulder_r = gm.bone("shoulder_r", (7.2, 44.5, 0.0), parent="chest")
    shoulder_r.add_rounded_cap((7.6, 43.6, -0.1), 2.15, 2.05, 1.95, "alabaster", segs=10, rings=5)
    shoulder_r.feather((5.8, 45.2, -0.4), (13.6, 48.2, 0.6), (1.4, 2.6, -0.6), 3.4, 0.85, "gold_bright", segs=4)
    shoulder_r.feather((6.4, 43.2, -0.2), (12.4, 44.2, 0.8), (1.0, 1.4, -0.4), 2.8, 0.72, "alabaster", segs=4)
    shoulder_r.feather((6.8, 41.2, 0.0), (11.2, 40.6, 0.9), (0.7, 0.8, -0.2), 2.3, 0.62, "gold_filigree", segs=4)

    upper_arm_r = gm.bone("upper_arm_r", (8.8, 42.5, -0.2), parent="shoulder_r")
    upper_arm_r.spline_tube([(8.6, 42.6, -0.2), (9.8, 39.2, -0.8), (10.6, 36.2, -1.6)], [1.72, 1.52, 1.38], 10, "silk_crimson", samples=2)
    upper_arm_r.add_rounded_cap((10.6, 36.2, -1.6), 1.48, 1.50, 1.48, "alabaster", segs=8, rings=4)
    upper_arm_r.torus((10.5, 36.4, -1.5), 1.55, 0.34, 14, 4, "gold_filigree", tilt=(78, 0, 14))

    forearm_r = gm.bone("forearm_r", (10.6, 36.2, -1.6), parent="upper_arm_r")
    forearm_r.spline_tube([(10.6, 36.2, -1.6), (11.4, 33.8, -3.4), (12.1, 31.8, -5.2)], [1.42, 1.28, 1.08], 10, "alabaster", samples=3)
    forearm_r.torus((11.8, 32.3, -4.7), 1.22, 0.28, 14, 6, "gold_bright", tilt=(56, -22, 0))
    forearm_r.add_rounded_cap((12.2, 31.8, -5.2), 1.18, 1.18, 1.18, "alabaster", segs=10, rings=5)

    spear = gm.bone("spear", (12.2, 31.8, -5.2), parent="forearm_r")
    sx, sz = 12.2, -5.2
    # Tall fluted golden greatspear shaft
    spear.lathe(
        [(6.0, 0.44), (12.0, 0.56), (31.8, 0.64), (48.0, 0.68), (52.4, 0.88)],
        12, "gold_filigree", center=(sx, 0.0, sz), pleat_amp=0.08, pleat_freq=8,
    )
    # Grip rings & ornate pointed diamond butt-cap at bottom
    for yg in (28.5, 35.0, 48.8, 51.8):
        spear.torus((sx, yg, sz), 0.78, 0.22, 14, 6, "gold_bright", tilt=(90, 0, 0))
    spear.lathe(
        [(1.2, 0.06), (4.4, 1.15), (6.4, 0.85), (7.6, 0.52)],
        8, "gold_bright", center=(sx, 0.0, sz),
    )
    # Twin-winged golden angelic crossguard with layered wing-quillions & starburst collar gem!
    for wside in (-1.0, 1.0):
        spear.feather((sx, 51.8, sz), (sx + wside * 5.6, 55.2, sz), (wside * 1.1, 1.2, 0.0), 1.55, 0.46, "gold_bright", segs=5)
        spear.feather((sx, 50.8, sz), (sx + wside * 4.2, 52.4, sz), (wside * 0.7, 0.6, 0.0), 1.05, 0.34, "gold_filigree", segs=4)
    spear.starburst_relief((sx, 52.4, sz - 0.55), 0.75, 2.05, 8, 0.42, "gold_bright", face_dir=-1.0)
    spear.gem((sx, 52.4, sz), 1.05, 1.55, 1.05, 8, "sun_gem")
    # Tall faceted diamond-fuller radiant greatspear blade!
    spear.airfoil_blade(
        [
            ((sx, 52.4, sz), 1.15, 0.55, (0, 0, 1)),
            ((sx, 56.2, sz), 2.35, 0.72, (0, 0, 1)),
            ((sx, 61.5, sz), 1.85, 0.58, (0, 0, 1)),
            ((sx, 67.5, sz), 1.05, 0.36, (0, 0, 1)),
            ((sx, 73.2, sz), 0.08, 0.08, (0, 0, 1)),
        ],
        "spear_blade", spine_thick=1.15,
    )
    # Raised golden central fuller spine rib along blade
    spear.spline_tube([(sx, 52.6, sz), (sx, 60.5, sz), (sx, 69.5, sz)], [0.34, 0.26, 0.08], 6, "gold_bright", samples=2)

    gm.save(ASSETS_V4 / "geo/entity/dawn_seraph.geo.json")
    if geo_only:
        return
    at.save(ASSETS / "textures/entity/dawn_seraph.png", ASSETS / "textures/entity/dawn_seraph_glowmask.png")


# ===========================================================================
# 2. SOLAR PYLON — 9 Bones, ~2,000-3,500 Tris
# ===========================================================================
def build_solar_pylon(geo_only: bool = False):
    at = StudioAtlas1024()
    at.add_marble("marble_veined", (134, 128, 122), (228, 222, 210), (254, 250, 242), (176, 152, 112), gold_trim=False)
    at.add_gold("gold_filigree", (96, 62, 16), (218, 170, 56), (255, 240, 164), filigree=True, glow=0.0)
    at.add_gold("gold_bright", (136, 94, 24), (242, 198, 84), (255, 248, 188), filigree=False, glow=0.28)
    at.add_crystal("sun_crystal", (206, 122, 18), (255, 202, 64), (255, 254, 226), glow_amt=242)

    gm = AAAGeoModel("geometry.solar_pylon", 3.5, 4.5, 1.5, at)

    # ---- 1. ROOT (Lower inverted pointed anchor spire + floating gold collar) ----
    root = gm.bone("root", (0.0, 18.8, 0.0))
    # Inverted tapered octagonal veined-alabaster anchor spire
    root.lathe(
        [(0.8, 0.14), (2.2, 0.85), (6.4, 2.55), (7.6, 2.90), (8.4, 2.10)],
        8, "marble_veined",
    )
    # Sharp golden tip finial + beveled upper gold collar bezel
    root.lathe([(0.0, 0.06), (2.3, 0.96)], 8, "gold_bright")
    root.torus((0.0, 7.55, 0.0), 2.92, 0.34, 20, 6, "gold_filigree", tilt=(90, 0, 0), diamond=True)
    # 4 vertical golden corner trim ribs along the inverted spire
    for k in range(4):
        a = math.radians(k * 90.0 + 45.0)
        ca, sa = math.cos(a), math.sin(a)
        root.spline_tube(
            [(ca * 0.85, 2.1, sa * 0.85), (ca * 2.65, 6.4, sa * 2.65), (ca * 2.95, 7.6, sa * 2.95), (ca * 2.15, 8.4, sa * 2.15)],
            [0.20, 0.24, 0.26, 0.20], 6, "gold_filigree", samples=2,
        )
    # Subtle floating golden diamond collar spacer right between anchor spire and calyx!
    root.lathe([(8.95, 0.15), (9.45, 1.45), (9.95, 0.15)], 8, "gold_bright")

    # ---- 2. CORE (Central radiant multi-faceted amber-white diamond sun crystal) ----
    core = gm.bone("core", (0.0, 18.8, 0.0), parent="root")
    core.lathe(
        [
            (11.4, 0.08),
            (13.8, 1.95),
            (16.6, 3.45),
            (18.8, 3.95),
            (21.0, 3.45),
            (23.8, 1.95),
            (26.2, 0.08),
        ],
        8, "sun_crystal",
    )
    # Crisp secondary diamond-rotated facet belt for radiant multi-faceted jewel silhouette
    core.lathe(
        [(13.2, 0.10), (16.2, 2.85), (18.8, 3.65), (21.4, 2.85), (24.4, 0.10)],
        8, "sun_crystal", twist=22.5,
    )

    # ---- 3. CAP_TOP (Detached tapered octagonal veined-alabaster & gold-trimmed obelisk crown) ----
    cap_top = gm.bone("cap_top", (0.0, 32.8, 0.0), parent="root")
    # Floating golden diamond collar spacer right between calyx and crown cap
    cap_top.lathe([(27.45, 0.15), (27.95, 1.45), (28.45, 0.15)], 8, "gold_bright")
    # Tall tapered octagonal veined-alabaster obelisk finial
    cap_top.lathe(
        [(29.1, 2.05), (30.0, 2.98), (33.8, 2.15), (37.2, 1.05), (38.4, 0.14)],
        8, "marble_veined",
    )
    # Golden base bezel, top crown tip, and 4 sculpted golden vertical corner-trim ribs
    cap_top.torus((0.0, 30.0, 0.0), 3.00, 0.34, 20, 6, "gold_filigree", tilt=(90, 0, 0), diamond=True)
    cap_top.lathe([(37.0, 1.12), (38.6, 0.06)], 8, "gold_bright")
    for k in range(4):
        a = math.radians(k * 90.0 + 45.0)
        ca, sa = math.cos(a), math.sin(a)
        cap_top.spline_tube(
            [(ca * 2.10, 29.1, sa * 2.10), (ca * 3.04, 30.0, sa * 3.04), (ca * 2.22, 33.8, sa * 2.22), (ca * 1.10, 37.2, sa * 1.10)],
            [0.20, 0.26, 0.24, 0.18], 6, "gold_filigree", samples=2,
        )

    # ---- 4, 5, 6, 7. PETAL_0..3 (4 Ornate S-curved veined-marble & gold-filigree lotus calyx petals) ----
    for idx, deg in enumerate((45.0, 135.0, 225.0, 315.0)):
        pb = gm.bone(f"petal_{idx}", (0.0, 18.8, 0.0), parent="root")
        add_sculpted_petal(
            pb, angle_deg=deg, y_bot=10.2, y_top=27.6,
            r_belly=6.8, max_hw=3.15, thick=0.70,
            mat_body="marble_veined", mat_gold="gold_filigree",
            rows=8, cols=5,
        )

    # ---- 8 & 9. RING0 & RING1 (2 Intersecting equatorial-tilted engraved golden gyroscopic astrolabe rings + 4 arrow finials each) ----
    # Note: torus() lies in XY plane; tilting ~66-70 deg around X brings it into an equatorial X-cross matching solar_pylon_turnaround!
    ring_specs = [
        ("ring0", 10.6, (66.0, 0.0, 22.0)),
        ("ring1", 10.9, (66.0, 0.0, -22.0)),
    ]
    rc = (0.0, 18.8, 0.0)
    for rname, maj_r, rtilt in ring_specs:
        rb = gm.bone(rname, rc, parent="root")
        # Beveled engraved golden astrolabe ring
        rb.torus(rc, maj_r, 0.62, 28, 6, "gold_filigree", tilt=rtilt, diamond=True)
        # 4 sharp diamond arrow finials at the 4 cardinal tips!
        for k in range(4):
            a = k * math.pi / 2.0 + math.pi / 4.0
            ca, sa = math.cos(a), math.sin(a)
            p_base = rot_xyz((ca * (maj_r + 0.15), rc[1] + sa * (maj_r + 0.15), 0.0), *rtilt, rc)
            p_mid = rot_xyz((ca * (maj_r + 0.95), rc[1] + sa * (maj_r + 0.95), 0.0), *rtilt, rc)
            p_tip = rot_xyz((ca * (maj_r + 2.65), rc[1] + sa * (maj_r + 2.65), 0.0), *rtilt, rc)
            rb.feather(p_base, p_tip, (0.0, 0.0, 0.0), 1.15, 0.56, "gold_bright", segs=3)
            rb.gem(p_mid, 0.54, 0.54, 0.54, 6, "gold_filigree")

    gm.save(ASSETS_V4 / "geo/entity/solar_pylon.geo.json")
    if geo_only:
        return
    at.save(ASSETS / "textures/entity/solar_pylon.png", ASSETS / "textures/entity/solar_pylon_glowmask.png")


# ===========================================================================
# 3. ANIMATIONS — Dawn Seraph (6 clips) & Solar Pylon (idle)
# ===========================================================================
def build_animations():
    dawn_anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 4.0,
                "bones": {
                    "pelvis": {
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 4.2, 0], "4.0": [0, 0, 0]},
                    },
                    "spine": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-2.5, 0, 0], "4.0": [0, 0, 0]},
                    },
                    "chest": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-2.0, 0, 0], "4.0": [0, 0, 0]},
                    },
                    "head": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [3.5, 0, 0], "4.0": [0, 0, 0]},
                    },
                    "robe_front": {
                        "rotation": {"0.0": [2, 0, 0], "2.0": [7, 0, 0], "4.0": [2, 0, 0]},
                    },
                    "robe_back_l": {
                        "rotation": {"0.0": [-3, 0, -2], "2.0": [-9, 0, -5], "4.0": [-3, 0, -2]},
                    },
                    "robe_back_r": {
                        "rotation": {"0.0": [-3, 0, 2], "2.0": [-9, 0, 5], "4.0": [-3, 0, 2]},
                    },
                    "ring_0": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, 360]},
                    },
                    "ring_1": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, -180]},
                    },
                    "ring_2": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [360, 0, 180]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [0, 8, 0], "2.0": [-4, 22, 6], "4.0": [0, 8, 0]},
                    },
                    "wing_l1_tip": {
                        "rotation": {"0.0": [0, 4, 0], "2.2": [0, 16, 4], "4.0": [0, 4, 0]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [0, -8, 0], "2.0": [-4, -22, -6], "4.0": [0, -8, 0]},
                    },
                    "wing_r1_tip": {
                        "rotation": {"0.0": [0, -4, 0], "2.2": [0, -16, -4], "4.0": [0, -4, 0]},
                    },
                    "wing_l2_base": {
                        "rotation": {"0.0": [0, 12, 0], "2.0": [0, 26, -5], "4.0": [0, 12, 0]},
                    },
                    "wing_l2_tip": {
                        "rotation": {"0.0": [0, 6, 0], "2.3": [0, 18, -4], "4.0": [0, 6, 0]},
                    },
                    "wing_r2_base": {
                        "rotation": {"0.0": [0, -12, 0], "2.0": [0, -26, 5], "4.0": [0, -12, 0]},
                    },
                    "wing_r2_tip": {
                        "rotation": {"0.0": [0, -6, 0], "2.3": [0, -18, 4], "4.0": [0, -6, 0]},
                    },
                    "wing_l3_base": {
                        "rotation": {"0.0": [0, 14, 0], "2.0": [4, 26, -4], "4.0": [0, 14, 0]},
                    },
                    "wing_l3_tip": {
                        "rotation": {"0.0": [0, 6, 0], "2.4": [0, 16, -3], "4.0": [0, 6, 0]},
                    },
                    "wing_r3_base": {
                        "rotation": {"0.0": [0, -14, 0], "2.0": [4, -26, 4], "4.0": [0, -14, 0]},
                    },
                    "wing_r3_tip": {
                        "rotation": {"0.0": [0, -6, 0], "2.4": [0, -16, 3], "4.0": [0, -6, 0]},
                    },
                    "upper_arm_l": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-4, 0, -3], "4.0": [0, 0, 0]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-4, 0, 3], "4.0": [0, 0, 0]},
                    },
                },
            },
            "sweep": {
                "animation_length": 0.75,
                "bones": {
                    "spine": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-6, -24, 0], "0.45": [8, 32, 0], "0.75": [0, 0, 0]},
                    },
                    "chest": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-4, -18, 0], "0.45": [6, 26, 0], "0.75": [0, 0, 0]},
                    },
                    "shoulder_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-35, -30, 18], "0.45": [-25, 45, -10], "0.75": [0, 0, 0]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-55, -25, 10], "0.45": [-35, 55, -12], "0.75": [0, 0, 0]},
                    },
                    "forearm_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-25, 0, 0], "0.45": [-15, 20, 0], "0.75": [0, 0, 0]},
                    },
                    "spear": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [35, 0, -25], "0.45": [68, 0, 35], "0.75": [0, 0, 0]},
                    },
                    "upper_arm_l": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-18, 15, -12], "0.45": [12, -20, -18], "0.75": [0, 0, 0]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [0, 8, 0], "0.45": [0, 34, 10], "0.75": [0, 8, 0]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [0, -8, 0], "0.45": [0, -34, -10], "0.75": [0, -8, 0]},
                    },
                },
            },
            "thrust": {
                "animation_length": 0.65,
                "bones": {
                    "pelvis": {
                        "position": {"0.0": [0, 0, 0], "0.2": [0, 1.5, 3.0], "0.4": [0, 0, -6.5], "0.65": [0, 0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "0.2": [-10, -12, 0], "0.4": [16, 10, 0], "0.65": [0, 0, 0]},
                    },
                    "shoulder_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [22, -20, 10], "0.4": [-45, 10, 0], "0.65": [0, 0, 0]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [18, -15, 12], "0.4": [-58, 0, 0], "0.65": [0, 0, 0]},
                    },
                    "spear": {
                        "rotation": {"0.0": [0, 0, 0], "0.2": [55, 0, 0], "0.4": [86, 0, 0], "0.65": [0, 0, 0]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [0, 8, 0], "0.4": [0, 42, 0], "0.65": [0, 8, 0]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [0, -8, 0], "0.4": [0, -42, 0], "0.65": [0, -8, 0]},
                    },
                    "wing_l2_base": {
                        "rotation": {"0.0": [0, 12, 0], "0.4": [0, 46, 0], "0.65": [0, 12, 0]},
                    },
                    "wing_r2_base": {
                        "rotation": {"0.0": [0, -12, 0], "0.4": [0, -46, 0], "0.65": [0, -12, 0]},
                    },
                },
            },
            "judgment": {
                "animation_length": 1.6,
                "bones": {
                    "pelvis": {
                        "position": {"0.0": [0, 0, 0], "0.6": [0, 13.0, 0], "1.1": [0, 14.0, 0], "1.6": [0, 0, 0]},
                    },
                    "chest": {
                        "rotation": {"0.0": [0, 0, 0], "0.6": [-12, 0, 0], "1.6": [0, 0, 0]},
                    },
                    "head": {
                        "rotation": {"0.0": [0, 0, 0], "0.6": [-18, 0, 0], "1.6": [0, 0, 0]},
                    },
                    "shoulder_l": {
                        "rotation": {"0.0": [0, 0, 0], "0.5": [-50, 0, -20], "1.6": [0, 0, 0]},
                    },
                    "upper_arm_l": {
                        "rotation": {"0.0": [0, 0, 0], "0.5": [-95, 0, -22], "1.6": [0, 0, 0]},
                    },
                    "shoulder_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.5": [-50, 0, 20], "1.6": [0, 0, 0]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.5": [-95, 0, 22], "1.6": [0, 0, 0]},
                    },
                    "ring_0": {
                        "rotation": {"0.0": [0, 0, 0], "1.6": [0, 0, 720]},
                    },
                    "ring_1": {
                        "rotation": {"0.0": [0, 0, 0], "1.6": [0, 0, -540]},
                    },
                    "ring_2": {
                        "rotation": {"0.0": [0, 0, 0], "1.6": [720, 0, 360]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [0, 8, 0], "0.6": [-12, -14, 18], "1.6": [0, 8, 0]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [0, -8, 0], "0.6": [-12, 14, -18], "1.6": [0, -8, 0]},
                    },
                    "wing_l2_base": {
                        "rotation": {"0.0": [0, 12, 0], "0.6": [0, -12, 10], "1.6": [0, 12, 0]},
                    },
                    "wing_r2_base": {
                        "rotation": {"0.0": [0, -12, 0], "0.6": [0, 12, -10], "1.6": [0, -12, 0]},
                    },
                },
            },
            "stagger": {
                "loop": True,
                "animation_length": 1.2,
                "bones": {
                    "pelvis": {
                        "position": {"0.0": [0, -7.5, 0], "0.6": [0, -9.5, 0], "1.2": [0, -7.5, 0]},
                        "rotation": {"0.0": [15, 0, 0], "0.6": [19, 0, 0], "1.2": [15, 0, 0]},
                    },
                    "head": {
                        "rotation": {"0.0": [22, 0, 0], "0.6": [26, 4, 0], "1.2": [22, 0, 0]},
                    },
                    "upper_arm_l": {
                        "rotation": {"0.0": [14, 0, -10], "0.6": [18, 0, -14], "1.2": [14, 0, -10]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [18, 0, 12], "0.6": [22, 0, 16], "1.2": [18, 0, 12]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [14, 34, -18], "0.6": [18, 38, -22], "1.2": [14, 34, -18]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [14, -34, 18], "0.6": [18, -38, 22], "1.2": [14, -34, 18]},
                    },
                    "wing_l2_base": {
                        "rotation": {"0.0": [10, 36, -16], "0.6": [14, 40, -20], "1.2": [10, 36, -16]},
                    },
                    "wing_r2_base": {
                        "rotation": {"0.0": [10, -36, 16], "0.6": [14, -40, 20], "1.2": [10, -36, 16]},
                    },
                },
            },
            "pillar_cast": {
                "animation_length": 1.2,
                "bones": {
                    "pelvis": {
                        "position": {"0.0": [0, 0, 0], "0.35": [0, 6.5, 0], "0.75": [0, 2.0, 0], "1.2": [0, 0, 0]},
                    },
                    "chest": {
                        "rotation": {"0.0": [0, 0, 0], "0.35": [-10, -12, 0], "0.75": [8, 12, 0], "1.2": [0, 0, 0]},
                    },
                    "upper_arm_r": {
                        "rotation": {"0.0": [0, 0, 0], "0.35": [-115, 0, 15], "0.75": [-22, 0, 5], "1.2": [0, 0, 0]},
                    },
                    "spear": {
                        "rotation": {"0.0": [0, 0, 0], "0.35": [-20, 0, 0], "0.75": [12, 0, 0], "1.2": [0, 0, 0]},
                    },
                    "upper_arm_l": {
                        "rotation": {"0.0": [0, 0, 0], "0.35": [-68, 22, -16], "0.75": [-52, 14, -12], "1.2": [0, 0, 0]},
                    },
                    "ring_0": {
                        "rotation": {"0.0": [0, 0, 0], "1.2": [0, 0, 540]},
                    },
                    "ring_1": {
                        "rotation": {"0.0": [0, 0, 0], "1.2": [0, 0, -360]},
                    },
                    "wing_l1_base": {
                        "rotation": {"0.0": [0, 8, 0], "0.4": [-10, -6, 16], "1.2": [0, 8, 0]},
                    },
                    "wing_r1_base": {
                        "rotation": {"0.0": [0, -8, 0], "0.4": [-10, 6, -16], "1.2": [0, -8, 0]},
                    },
                },
            },
        },
    }

    pylon_anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 4.0,
                "bones": {
                    "root": {
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 2.4, 0], "4.0": [0, 0, 0]},
                    },
                    "core": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, 360, 0]},
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 1.4, 0], "4.0": [0, 0, 0]},
                    },
                    "cap_top": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, -180, 0]},
                        "position": {"0.0": [0, 0, 0], "2.0": [0, 1.8, 0], "4.0": [0, 0, 0]},
                    },
                    "petal_0": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-4.5, 0, 4.5], "4.0": [0, 0, 0]},
                    },
                    "petal_1": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [-4.5, 0, -4.5], "4.0": [0, 0, 0]},
                    },
                    "petal_2": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [4.5, 0, -4.5], "4.0": [0, 0, 0]},
                    },
                    "petal_3": {
                        "rotation": {"0.0": [0, 0, 0], "2.0": [4.5, 0, 4.5], "4.0": [0, 0, 0]},
                    },
                    "ring0": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [0, -360, 0]},
                    },
                    "ring1": {
                        "rotation": {"0.0": [0, 0, 0], "4.0": [360, 180, 0]},
                    },
                },
            },
        },
    }

    write_json(ASSETS / "animations/entity/dawn_seraph.animation.json", dawn_anim)
    write_json(ASSETS / "animations/entity/solar_pylon.animation.json", pylon_anim)
    print(f"  anim dawn_seraph: clips={list(dawn_anim['animations'].keys())}")
    print(f"  anim solar_pylon: clips={list(pylon_anim['animations'].keys())}")


def main():
    geo_only = "--geo-only" in sys.argv
    print("Building Dawn Seraph (Solariel)...")
    build_dawn_seraph(geo_only=geo_only)
    print("Building Solar Pylon...")
    build_solar_pylon(geo_only=geo_only)
    if not geo_only:
        print("Writing animations...")
        build_animations()
    print("Done.")


if __name__ == "__main__":
    main()
