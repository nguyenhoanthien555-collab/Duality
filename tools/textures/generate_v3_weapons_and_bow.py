#!/usr/bin/env python3
"""AAA 32x32 HD Animated Weapon & Aethernox Bow Stage 2/3 Pixel-Art Generator for Duality v3.0.0:
  - 7 Redesigned 8-Frame 32x256 Faction Weapon Sprites (interpolate: true):
      stormchain, stormchain_overload, astral_fang, leviathan_fang,
      umbral_edge, soulreaper, abyssal_cleaver, everguard
  - 5 Refreshed 8-Frame 32x256 Inventory Icons matching the 4 new 3D Weapons:
      godslayers_pride, voidforged_aegis, thunderheart, thunderheart_armed, bloodfire_reaver
  - 8 Aethernox Bow Stage 2 (Resonant) & Stage 3 (Eternal) 4-Frame 32x128 Sprites (interpolate: true):
      aethernox_bow_resonant (+ _pulling_0/1/2), aethernox_bow_eternal (+ _pulling_0/1/2)

Renders zoomed 4x contact sheets in tools/scratch/ for mandatory visual inspection.
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path
from typing import Callable, List, Tuple

import numpy as np
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "tools" / "textures"))
from generate_v3_items_and_relics import (
    Canvas32,
    ITEM_DIR,
    RAMP_AZURE,
    RAMP_BONE,
    RAMP_CRIMSON,
    RAMP_ENDER,
    RAMP_FIRE,
    RAMP_GOLD,
    RAMP_IVORY,
    RAMP_OBSIDIAN,
    RAMP_SCULK,
    RAMP_VIOLET,
    RGB,
    SCRATCH_DIR,
    hx,
    lerp_rgb,
    ramp_sample,
    shade_sphere,
    write_strip,
)

# Extra curated weapon material ramps
RAMP_STEEL = [hx("#161c26"), hx("#2d394a"), hx("#52647a"), hx("#859cb3"), hx("#bfd3e3"), hx("#edf7ff")]
RAMP_BRONZE = [hx("#29170b"), hx("#543118"), hx("#875229"), hx("#ba7d43"), hx("#e3ad6b"), hx("#ffdfa8")]
RAMP_LEATHER = [hx("#1c100a"), hx("#382014"), hx("#5c3621"), hx("#805034")]
RAMP_JADE = [hx("#08241d"), hx("#114a3b"), hx("#1d7d62"), hx("#34b88d"), hx("#76e8bd"), hx("#d4fff0")]
RAMP_ELECTRIC = [hx("#0a2747"), hx("#135899"), hx("#2199e6"), hx("#54d4ff"), hx("#b8f3ff"), hx("#ffffff")]
RAMP_ABYSSAL_STEEL = [hx("#0c0814"), hx("#1c142b"), hx("#34264d"), hx("#544075"), hx("#7c63a3"), hx("#b69ee0")]


def blade_coords(px: float, py: float, x0: float, y0: float, x1: float, y1: float) -> Tuple[float, float]:
    """Project (px, py) onto weapon axis from hilt (x0,y0) to tip (x1,y1).
    Returns (u in [0..1] along length, v signed perpendicular distance in pixels).
    """
    dx, dy = x1 - x0, y1 - y0
    L = math.hypot(dx, dy) + 1e-9
    ux, uy = dx / L, dy / L
    # Perpendicular pointing toward upper-left cutting edge
    nx, ny = -uy, ux
    rx, ry = px - x0, py - y0
    u = (rx * ux + ry * uy) / L
    v = rx * nx + ry * ny
    return u, v


def draw_pommel_grip(
    cv: Canvas32,
    pommel: Tuple[float, float],
    guard: Tuple[float, float],
    grip_ramp: List[RGB],
    metal_ramp: List[RGB],
    grip_r: float = 1.15,
    pommel_r: float = 1.95,
) -> None:
    """Draw a sculpted diagonal weapon grip with leather wrapping & beveled pommel."""
    x0, y0 = pommel
    x1, y1 = guard
    dx, dy = x1 - x0, y1 - y0
    L = math.hypot(dx, dy) + 1e-9
    for y in range(32):
        for x in range(32):
            u, v = blade_coords(x + 0.5, y + 0.5, x0, y0, x1, y1)
            if 0.0 <= u <= 1.0 and abs(v) <= grip_r:
                wrap = 0.22 * math.sin(u * L * 2.1)
                side = 0.20 if v > 0 else -0.15
                cv.set(x, y, ramp_sample(grip_ramp, 0.45 + wrap + side))
            dp = math.hypot(x + 0.5 - x0, y + 0.5 - y0)
            if dp <= pommel_r:
                lit = shade_sphere(x + 0.5, y + 0.5, x0, y0, pommel_r + 0.5)
                cv.set(x, y, ramp_sample(metal_ramp, 0.30 + 0.68 * lit))


# =============================================================================
# 7 REDESIGNED 8-FRAME 32x256 FACTION WEAPONS
# =============================================================================

def gen_stormchain(overload: bool = False) -> List[np.ndarray]:
    """8f: Chain-whip lightning blade — forged bronze-iron hilt, interlocking steel-gold chain links
    forming a serrated whip-blade with crackling cyan-electric core (and wild arcs when overloaded!)."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.2, 27.8), (10.2, 21.8), RAMP_LEATHER, RAMP_GOLD if overload else RAMP_BRONZE, grip_r=1.15, pommel_r=1.9)

        # Storm-conductor crossguard with twin swept prongs
        guard_pts = [(7.5, 19.0), (11.0, 20.5), (13.0, 24.5), (11.2, 25.4), (9.5, 22.0), (6.6, 20.8)]
        cv.fill_polygon(guard_pts, lambda px, py: ramp_sample(RAMP_GOLD if overload else RAMP_BRONZE, 0.40 + 0.52 * (1.0 - py / 30.0)))

        # Glowing storm energy spine running through the chain blade
        spine_col = ramp_sample(RAMP_ELECTRIC, 0.78 + 0.22 * pulse if overload else 0.55 + 0.35 * pulse)
        cv.draw_line(10.5, 21.5, 26.8, 5.2, spine_col, width=1.15 if overload else 0.90)

        # 5 distinct interlocking forged chain-blade segments rising diagonally to a lightning spear-tip!
        for k in range(5):
            t0 = k / 5.0
            cx = 12.2 + t0 * 13.0
            cy = 19.8 - t0 * 13.0
            # Alternate link width/angle so chain links read unmistakably!
            rx = 2.75 if k % 2 == 0 else 2.25
            ry = 1.65 if k % 2 == 0 else 2.05
            link_ramp = RAMP_GOLD if (overload or k % 2 == 0) else RAMP_STEEL
            for y in range(32):
                for x in range(32):
                    dx, dy = (x + 0.5) - cx, (y + 0.5) - cy
                    # Rotate -45 deg into link frame
                    lu = (dx - dy) * 0.7071
                    lv = (dx + dy) * 0.7071
                    d_out = math.hypot(lu / rx, lv / ry)
                    d_in = math.hypot(lu / (rx * 0.48), lv / (ry * 0.48))
                    if d_out <= 1.0 and d_in >= 0.95:
                        lit = 0.55 - 0.35 * (lv / ry) + 0.22 * (lu / rx)
                        col = ramp_sample(link_ramp, lit)
                        if overload and (k + f) % 2 == 0:
                            col = lerp_rgb(col, hx("#8ceeff"), 0.35)
                        cv.set(x, y, col)
                    elif d_in < 0.95:
                        # Bright electric storm core inside each chain link
                        c = ramp_sample(RAMP_ELECTRIC, 0.72 + 0.28 * math.sin(phase + k * 1.1))
                        cv.set(x, y, c)

        # Razor jagged spear-tip conductor head at top-right
        tip = [(24.5, 5.0), (29.2, 2.8), (27.0, 7.5), (24.2, 7.8)]
        cv.fill_polygon(tip, lambda px, py: ramp_sample(RAMP_ELECTRIC if overload else RAMP_GOLD, 0.60 + 0.40 * (1.0 - (py - 2.0) / 7.0)))

        # Crisp crackling lightning bolts along blade (subtle on base, blazing on overload!)
        arc_count = 3 if overload else 1
        for a in range(arc_count):
            t_start = ((f / 8.0) + a * 0.33) % 0.78
            ax0, ay0 = 11.5 + t_start * 15.0, 20.5 - t_start * 15.0
            jitter = 2.6 if overload else 1.7
            side = 1 if (f + a) % 2 == 0 else -1
            ax1 = ax0 + 2.4 + side * jitter * 0.7
            ay1 = ay0 - 2.4 + side * jitter * 0.7
            ax2 = ax0 + 4.8
            ay2 = ay0 - 4.8
            col = hx("#ffffff") if overload else hx("#7ce8ff")
            cv.draw_line(ax0, ay0, ax1, ay1, col, width=0.68, glow=True)
            cv.draw_line(ax1, ay1, ax2, ay2, hx("#4fd8ff") if overload else hx("#43b8f5"), width=0.68, glow=True)

        cv.outline(hx("#0b1224"))
        if overload:
            # Extra radiant cyan-gold sparks jumping off overloaded chain!
            cv.sparkle(27, 4, hx("#7df0ff"), radius=2, intensity=0.85 + 0.15 * pulse)
            sx = int(round(14 + ((f * 3.5) % 12)))
            sy = int(round(18 - ((f * 3.5) % 12)))
            cv.sparkle(sx + 3, sy - 1, hx("#ffe866"), radius=1, intensity=0.9)
            cv.sparkle(sx - 2, sy + 3, hx("#7df0ff"), radius=1, intensity=0.85)
        else:
            cv.sparkle(27, 4, hx("#8eeeff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_astral_fang() -> List[np.ndarray]:
    """8f: Sleek starlight rapier/fang with crescent basket-guard and traveling constellation glint."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        glint_u = (f / 8.0)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.2, 27.8), (10.0, 22.0), RAMP_AZURE, RAMP_GOLD, grip_r=1.0, pommel_r=1.7)

        # Swept celestial crescent rapier guard
        for y in range(15, 28):
            for x in range(5, 17):
                d = math.hypot(x + 0.5 - 10.6, y + 0.5 - 21.4)
                u, v = blade_coords(x + 0.5, y + 0.5, 4.2, 27.8, 28.5, 3.5)
                if 2.2 <= d <= 4.1 and u >= 0.16 and u <= 0.33:
                    col = ramp_sample(RAMP_GOLD, 0.45 + 0.48 * (1.0 - (y - 15) / 13.0))
                    cv.set(x, y, col)
        # Starlight gem at guard center
        cv.set(10, 21, hx("#a8f2ff"))
        cv.set(11, 21, hx("#ffffff"))

        # Needle-sleek tapering starlight rapier blade
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.5, 21.5, 28.8, 3.2)
                if 0.0 <= u <= 1.0:
                    half_w = 2.15 * (1.0 - 0.82 * (u ** 1.2))
                    if abs(v) <= half_w:
                        # Sharp central fuller ridge: bright ivory-silver upper bevel, sapphire-gold lower bevel
                        if abs(v) < 0.45:
                            col = lerp_rgb(ramp_sample(RAMP_AZURE, 0.72 + 0.25 * pulse), hx("#ffffff"), 0.5)
                        elif v > 0:
                            col = ramp_sample(RAMP_IVORY, 0.68 + 0.30 * (1.0 - u * 0.35))
                        else:
                            col = lerp_rgb(ramp_sample(RAMP_GOLD, 0.52 + 0.35 * (1.0 - u * 0.4)), ramp_sample(RAMP_IVORY, 0.65), 0.35)
                        # Traveling constellation glint wave
                        if abs(u - glint_u) < 0.14:
                            w = 1.0 - abs(u - glint_u) / 0.14
                            col = lerp_rgb(col, (255, 255, 255), w * 0.85)
                        cv.set(x, y, col)

        cv.outline(hx("#13182e"))
        # Constellation twin sparkles gliding along the rapier
        gx = int(round(11.0 + glint_u * 17.5))
        gy = int(round(21.0 - glint_u * 17.5))
        cv.sparkle(gx, gy, hx("#fff5b8"), radius=2, intensity=0.9)
        cv.sparkle(27, 4, hx("#a3efff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_leviathan_fang() -> List[np.ndarray]:
    """8f: Curved abyssal-azure sea dragon sabre with glowing dorsal fin spine."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.2, 27.8), (10.2, 21.8), RAMP_SCULK, RAMP_GOLD, grip_r=1.1, pommel_r=1.85)

        # Sea-serpent coral-gold wave crossguard
        guard = [(6.5, 19.2), (10.5, 20.0), (14.2, 24.5), (12.0, 26.2), (9.4, 22.4), (5.8, 21.4)]
        cv.fill_polygon(guard, lambda px, py: ramp_sample(RAMP_GOLD, 0.38 + 0.55 * (1.0 - (py - 18.0) / 10.0)))

        # Curved sea-dragon sabre blade (arcs gracefully upward-left, razor cutting belly, serrated glowing fin back)
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.4, 21.6, 28.5, 3.8)
                if 0.0 <= u <= 1.0:
                    # Graceful sabre curve offset
                    curve_v = 2.4 * math.sin(u * math.pi)
                    dv = v - curve_v
                    # Cutting edge (+dv) smooth curved ivory-aqua; dorsal spine (-dv) has 4 sea-dragon fin serrations!
                    serrate = 1.45 * max(0.0, math.sin(u * 4.0 * math.pi)) * (1.0 - 0.5 * u)
                    w_top = 2.55 * (1.0 - 0.68 * (u ** 1.4))
                    w_bot = 1.55 * (1.0 - 0.55 * u) + serrate
                    if -w_bot <= dv <= w_top:
                        if dv > w_top * 0.45:
                            # Razor-bright pearlescent cutting edge
                            col = ramp_sample(RAMP_IVORY, 0.72 + 0.28 * (1.0 - u * 0.3))
                        elif dv < -w_bot + 1.15:
                            # Glowing bioluminescent dorsal fin spine!
                            wave = 0.5 + 0.5 * math.sin(u * 8.0 - phase)
                            col = ramp_sample(RAMP_SCULK, 0.58 + 0.40 * wave)
                        else:
                            # Deep abyssal-azure dragon scale steel
                            col = ramp_sample(RAMP_AZURE, 0.28 + 0.52 * (0.5 + dv / (w_top + w_bot + 1e-5)))
                        cv.set(x, y, col)

        cv.outline(hx("#061626"))
        # Bioluminescent wave gleam gliding along the fin spine
        wu = (f / 8.0)
        wx = int(round(11.5 + wu * 15.5 + 1.5))
        wy = int(round(20.5 - wu * 15.5 + 1.5))
        cv.sparkle(wx, wy, hx("#78fcf0"), radius=1, intensity=0.85)
        cv.sparkle(27, 4, hx("#b8f5ff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_umbral_edge() -> List[np.ndarray]:
    """8f: Razor-sharp dark assassin dagger/shortsword trailing violet shadow wisps."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.5, 27.5), (10.5, 21.5), RAMP_OBSIDIAN, RAMP_VIOLET, grip_r=1.1, pommel_r=1.7)

        # Swept twin-fang obsidian-violet assassin guard
        guard = [(6.8, 17.8), (11.2, 20.5), (14.4, 24.8), (12.2, 25.2), (10.0, 22.2), (7.0, 20.5)]
        cv.fill_polygon(guard, lambda px, py: ramp_sample(RAMP_OBSIDIAN, 0.35 + 0.45 * (1.0 - py / 30.0)))
        cv.set(10, 21, ramp_sample(RAMP_VIOLET, 0.78 + 0.22 * pulse))

        # Wicked asymmetric obsidian-steel assassin blade with glowing violet edge & cutout blood-groove
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.6, 21.4, 27.8, 4.2)
                if 0.0 <= u <= 1.0:
                    w_top = 2.6 * (1.0 - 0.85 * (u ** 1.35))
                    w_bot = 1.65 * (1.0 - 0.75 * (u ** 1.2))
                    # Assassin notch near ricasso
                    if 0.14 <= u <= 0.26 and v < -0.5:
                        continue
                    if -w_bot <= v <= w_top:
                        if v > w_top - 0.95:
                            # Luminous amethyst-violet razor edge
                            sh = 0.5 + 0.5 * math.sin(u * 6.0 - phase)
                            col = ramp_sample(RAMP_VIOLET, 0.65 + 0.35 * sh)
                        elif abs(v) < 0.55 and 0.12 <= u <= 0.72:
                            # Deep fuller channel
                            col = ramp_sample(RAMP_OBSIDIAN, 0.12)
                        else:
                            col = ramp_sample(RAMP_ABYSSAL_STEEL, 0.28 + 0.48 * (0.5 + v / 4.5))
                        cv.set(x, y, col)

        cv.outline(hx("#090412"))

        # Trailing dark-violet shadow wisps drifting off the blade
        for k in range(3):
            tu = ((f / 8.0) + k * 0.33) % 1.0
            wx = 12.0 + tu * 14.5 + 2.8 + 1.2 * math.sin(phase + k * 2.0)
            wy = 20.0 - tu * 14.5 + 2.6 + 1.0 * math.cos(phase + k * 2.0)
            cv.add_glow(int(round(wx)), int(round(wy)), hx("#b85cff"), 0.78 * (1.0 - 0.45 * tu))
            cv.add_glow(int(round(wx + 1)), int(round(wy + 1)), hx("#6e1fb8"), 0.55)
        cv.sparkle(26, 5, hx("#e3a6ff"), radius=1, intensity=0.6 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_soulreaper() -> List[np.ndarray]:
    """8f: Unmistakable crescent death-scythe silhouette with glowing soul-violet cutting edge!"""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        # Long diagonal dark-iron scythe polearm shaft from bottom-left (4,28) to collar (22,10)
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 4.0, 28.0, 22.8, 9.2)
                if 0.0 <= u <= 1.0 and abs(v) <= 1.15:
                    lit = 0.48 + 0.28 * (v / 1.15)
                    col = ramp_sample(RAMP_OBSIDIAN, lit)
                    if 0.12 <= u <= 0.18 or 0.82 <= u <= 0.90:
                        col = ramp_sample(RAMP_GOLD, 0.45 + 0.35 * (v / 1.15))
                    cv.set(x, y, col)

        # Ornate gold-obsidian scythe collar & glowing soul-lantern jewel at (22.5, 9.5)
        for y in range(5, 15):
            for x in range(18, 28):
                d = math.hypot(x + 0.5 - 22.2, y + 0.5 - 9.8)
                if d <= 3.1:
                    if d < 1.65:
                        cv.set(x, y, ramp_sample(RAMP_VIOLET, 0.72 + 0.28 * pulse))
                    else:
                        cv.set(x, y, ramp_sample(RAMP_GOLD, 0.38 + 0.55 * shade_sphere(x + 0.5, y + 0.5, 22.2, 9.8, 3.3)))

        # Huge sweeping crescent REAPER BLADE arcing from (23, 8) across top-left to sharp downward hook at (5, 13)!
        # Outer arc center around (13.5, 16.5), radius ~12.8; inner cutting edge radius ~8.6 -> unmistakable crescent!
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                # Outer spine circle centered at (14.2, 16.2), R_out = 12.6
                d_out = math.hypot(px - 14.2, py - 16.2)
                # Inner cutting hollow circle centered at (13.2, 18.6), R_in = 9.4
                d_in = math.hypot(px - 13.2, py - 18.6)
                th = math.atan2(py - 16.2, px - 14.2)  # angles in top/left quadrant: -2.95 to -0.35
                if d_out <= 12.4 and d_in >= 8.8 and -2.92 <= th <= -0.30:
                    # Distance from inner cutting edge
                    edge_dist = d_in - 8.8
                    if edge_dist <= 1.35:
                        # Blazing luminous soul-violet cutting edge!
                        wave = 0.5 + 0.5 * math.sin(th * 4.0 + phase)
                        col = ramp_sample(RAMP_VIOLET, 0.68 + 0.32 * wave)
                        if edge_dist <= 0.65:
                            col = lerp_rgb(col, hx("#fae0ff"), 0.55)
                    elif d_out >= 11.1:
                        # Dark iron reinforced dorsal spine
                        col = ramp_sample(RAMP_OBSIDIAN, 0.55 + 0.25 * (1.0 - py / 20.0))
                    else:
                        col = ramp_sample(RAMP_ABYSSAL_STEEL, 0.32 + 0.44 * (1.0 - edge_dist / 4.5))
                    cv.set(x, y, col)

        # Bottom spike finial on shaft
        cv.fill_polygon([(3.2, 28.8), (5.8, 27.6), (4.4, 26.2)], lambda px, py: ramp_sample(RAMP_STEEL, 0.6))
        cv.outline(hx("#0b0414"))
        # Soul spark gliding along crescent edge
        sa = -0.55 - (f / 8.0) * 2.15
        sx = int(round(13.2 + 9.4 * math.cos(sa)))
        sy = int(round(18.6 + 9.4 * math.sin(sa)))
        cv.sparkle(sx, sy, hx("#e29eff"), radius=2, intensity=0.85)
        cv.sparkle(22, 10, hx("#d685ff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_abyssal_cleaver() -> List[np.ndarray]:
    """8f: Massive jagged void-fissured cleaver with pulsing molten violet cracks."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.0, 28.0), (11.2, 20.8), RAMP_LEATHER, RAMP_OBSIDIAN, grip_r=1.3, pommel_r=2.1)

        # Heavy brutal notched obsidian cleaver slab (wide broad rectangular/tapered axe-greatsword head!)
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.8, 21.2, 27.5, 4.5)
                if 0.0 <= u <= 1.0:
                    # Massive asymmetrical cleaver profile: thick straight spine (v < 0), wide brutal edge (v > 0)
                    w_top = 4.6 + 1.8 * (u ** 0.7) if u < 0.86 else 6.4 * (1.0 - (u - 0.86) / 0.14)
                    w_bot = 2.1 + 0.6 * u if u < 0.90 else 2.7 * (1.0 - (u - 0.90) / 0.10)
                    # Battle-worn jagged serration notches along top cutting edge
                    if (0.30 <= u <= 0.37 or 0.62 <= u <= 0.68) and v > w_top - 1.55:
                        continue
                    # Heavy spine cutout near base
                    if 0.05 <= u <= 0.16 and v < -1.1:
                        continue
                    if -w_bot <= v <= w_top:
                        # Molten violet-magenta magma fissures running through the dark cleaver slab
                        fissure1 = abs(v - (1.2 + 1.4 * math.sin(u * 9.0)))
                        fissure2 = abs(v - (-0.4 + 1.0 * math.cos(u * 13.0)))
                        if (fissure1 < 0.55 and 0.15 <= u <= 0.85) or (fissure2 < 0.45 and 0.25 <= u <= 0.78):
                            glow_v = 0.68 + 0.32 * math.sin(phase + u * 6.0)
                            col = lerp_rgb(ramp_sample(RAMP_VIOLET, glow_v), hx("#ff78d4"), 0.38)
                        elif v > w_top - 1.25:
                            # Brutal honed obsidian-amethyst cutting bevel
                            col = ramp_sample(RAMP_ABYSSAL_STEEL, 0.72 + 0.22 * (1.0 - u * 0.2))
                        elif v < -w_bot + 1.1:
                            col = ramp_sample(RAMP_OBSIDIAN, 0.20)
                        else:
                            grain = 0.07 * math.sin(x * 1.4 + y * 1.1)
                            col = ramp_sample(RAMP_OBSIDIAN, 0.32 + 0.35 * ((v + w_bot) / (w_top + w_bot + 1e-5)) + grain)
                        cv.set(x, y, col)

        # Heavy forged iron cross-collar
        cv.draw_line(8.2, 18.0, 14.0, 23.8, ramp_sample(RAMP_STEEL, 0.55), width=1.15)
        cv.outline(hx("#08030f"))
        # Pulsing molten crack ember sparkle
        cu = 0.25 + 0.55 * ((f / 8.0) % 1.0)
        sx = int(round(10.8 + cu * 16.7 - 1.2))
        sy = int(round(21.2 - cu * 16.7 - 1.2))
        cv.sparkle(sx, sy, hx("#e580ff"), radius=1, intensity=0.65 + 0.3 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_everguard() -> List[np.ndarray]:
    """8f: Noble jade-and-gold guardian blade with small buckler crossguard."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        glint_u = f / 8.0
        cv = Canvas32()

        draw_pommel_grip(cv, (4.2, 27.8), (10.2, 21.8), RAMP_JADE, RAMP_GOLD, grip_r=1.15, pommel_r=1.9)

        # Broad noble steel-and-jade guardian sword blade
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 11.2, 20.8, 28.5, 3.5)
                if 0.0 <= u <= 1.0:
                    half_w = 2.95 * (1.0 - 0.15 * u) if u < 0.80 else 2.50 * (1.0 - (u - 0.80) / 0.20)
                    if abs(v) <= half_w:
                        if abs(v) < 0.72 and u < 0.76:
                            # Glowing jade-gold guardian fuller inlay
                            col = ramp_sample(RAMP_JADE, 0.58 + 0.38 * (0.5 + 0.5 * math.sin(u * 6.0 - phase)))
                        elif v > 0:
                            col = ramp_sample(RAMP_STEEL, 0.65 + 0.30 * (1.0 - u * 0.25))
                        else:
                            col = ramp_sample(RAMP_STEEL, 0.38 + 0.28 * (1.0 - abs(v) / 3.2))
                        if abs(u - glint_u) < 0.14:
                            col = lerp_rgb(col, hx("#e8fff5"), (1.0 - abs(u - glint_u) / 0.14) * 0.75)
                        cv.set(x, y, col)

        # Signature small winged golden BUCKLER crossguard with luminous emerald-jade shield gem!
        buckler = [(6.5, 17.2), (11.5, 17.5), (14.8, 20.8), (14.5, 25.5), (11.0, 24.5), (7.5, 21.0)]
        cv.fill_polygon(buckler, lambda px, py: ramp_sample(RAMP_GOLD, 0.38 + 0.56 * shade_sphere(px, py, 10.8, 21.2, 4.5)))
        # Emerald-jade buckler crest gem
        for y in range(19, 24):
            for x in range(9, 14):
                if math.hypot(x + 0.5 - 11.0, y + 0.5 - 21.0) <= 1.85:
                    cv.set(x, y, ramp_sample(RAMP_JADE, 0.68 + 0.32 * pulse))

        cv.outline(hx("#081c16"))
        cv.sparkle(11, 21, hx("#8cf7cf"), radius=1, intensity=0.65 + 0.35 * pulse)
        gx = int(round(12.0 + glint_u * 15.5))
        gy = int(round(20.0 - glint_u * 15.5))
        cv.sparkle(gx, gy, hx("#fff5ba"), radius=1, intensity=0.75)
        frames.append(cv.finalize())
    return frames


# =============================================================================
# 5 REFRESHED 8-FRAME 32x256 INVENTORY ICONS FOR THE 4 NEW 3D WEAPONS
# =============================================================================

def gen_godslayers_pride_icon() -> List[np.ndarray]:
    """8f: Monumental crimson-gold deicide greatsword with floating shattered crown halo."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (3.8, 28.2), (10.2, 21.8), RAMP_CRIMSON, RAMP_GOLD, grip_r=1.2, pommel_r=2.0)

        # Monumental winged golden-crimson deicide crossguard
        guard = [(5.2, 16.5), (10.2, 19.4), (12.8, 22.0), (15.5, 26.8), (12.6, 26.2), (9.8, 22.4), (6.0, 19.6)]
        cv.fill_polygon(guard, lambda px, py: ramp_sample(RAMP_GOLD, 0.38 + 0.58 * (1.0 - (py - 15.0) / 13.0)))

        # Broad regal deicide greatsword blade (crimson obsidian core + radiant gold beveled edges)
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.6, 21.4, 29.0, 3.0)
                if 0.0 <= u <= 1.0:
                    half_w = 3.25 * (1.0 - 0.16 * u) if u < 0.78 else 2.75 * (1.0 - (u - 0.78) / 0.22)
                    if abs(v) <= half_w:
                        if abs(v) < 0.95 and u < 0.80:
                            sh = 0.5 + 0.5 * math.sin(u * 7.0 - phase)
                            col = ramp_sample(RAMP_CRIMSON, 0.55 + 0.42 * sh)
                        elif abs(v) > half_w - 0.95:
                            col = ramp_sample(RAMP_GOLD, 0.65 + 0.32 * (1.0 if v > 0 else 0.45))
                        else:
                            col = ramp_sample(RAMP_OBSIDIAN, 0.26 + 0.35 * (0.5 + v / 6.0))
                        cv.set(x, y, col)

        # Floating shattered golden crown halo arcs hovering around the upper guard!
        for sx in (-1, 1):
            a_off = 0.35 * math.sin(phase)
            hx0 = 13.5 + sx * 4.2
            hy0 = 18.5 + sx * 4.2
            cv.draw_line(hx0 - 1.5, hy0 - 1.5 + a_off, hx0 + 1.5, hy0 + 1.5 + a_off, ramp_sample(RAMP_GOLD, 0.78 + 0.2 * pulse), width=0.8)

        cv.set(10, 21, hx("#ff6666"))
        cv.outline(hx("#1c070a"))
        cv.sparkle(11, 21, hx("#ff9978"), radius=1, intensity=0.75 + 0.25 * pulse)
        cv.sparkle(27, 4, hx("#fff09e"), radius=2, intensity=0.7 + 0.3 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_voidforged_aegis_icon() -> List[np.ndarray]:
    """8f: Sculpted obsidian-violet hexagonal kite shield-blade hybrid with glowing central void gem."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        # Heroic hexagonal kite shield-blade silhouette (pointed armored chin blade + beveled shoulders)
        shield = [
            (16.0, 3.0), (25.2, 6.8), (26.5, 16.5), (21.5, 24.5),
            (16.0, 29.2), (10.5, 24.5), (5.5, 16.5), (6.8, 6.8),
        ]
        def sh_shade(px: float, py: float) -> RGB:
            lit = shade_sphere(px, py, 16.0, 14.5, 12.5)
            # Outer beveled rim
            d_center = math.hypot((px - 16.0) / 10.2, (py - 15.5) / 12.8)
            if d_center > 0.78:
                return ramp_sample(RAMP_ABYSSAL_STEEL, 0.45 + 0.48 * lit)
            # Split ridge down center
            ridge = 0.14 if px < 16.0 else -0.10
            return ramp_sample(RAMP_OBSIDIAN, 0.24 + 0.48 * lit + ridge)
        cv.fill_polygon(shield, sh_shade)

        # Glowing violet void energy bevels radiating from center gem to corners
        vcol = ramp_sample(RAMP_VIOLET, 0.62 + 0.35 * pulse)
        for tx, ty in [(16.0, 5.2), (24.0, 8.2), (8.0, 8.2), (16.0, 26.8), (23.8, 17.0), (8.2, 17.0)]:
            cv.draw_line(16.0, 15.2, tx, ty, vcol, width=0.68)

        # Sculpted faceted central Void Gem
        gem = [(16.0, 10.5), (20.2, 15.2), (16.0, 20.0), (11.8, 15.2)]
        cv.fill_polygon(gem, lambda px, py: lerp_rgb(
            ramp_sample(RAMP_VIOLET, 0.58 + 0.40 * pulse),
            hx("#ffffff"),
            max(0.0, 1.0 - math.hypot(px - 16.0, py - 15.2) / 4.2) * (0.65 + 0.35 * pulse),
        ))

        cv.outline(hx("#090414"))
        cv.sparkle(16, 15, hx("#df9eff"), radius=2, intensity=0.65 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


def gen_thunderheart_icon(armed: bool = False) -> List[np.ndarray]:
    """8f: Heavy storm-forged greatsword with twin conducting prongs framing a levitating lightning core."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (3.8, 28.2), (9.8, 22.2), RAMP_AZURE, RAMP_GOLD, grip_r=1.25, pommel_r=2.0)

        # Heavy storm-forged bronze-gold crossguard
        guard = [(5.5, 17.8), (10.5, 20.2), (14.4, 26.2), (12.2, 26.8), (9.5, 22.8), (5.0, 20.2)]
        cv.fill_polygon(guard, lambda px, py: ramp_sample(RAMP_GOLD, 0.40 + 0.52 * (1.0 - (py - 16.0) / 12.0)))

        # Twin heavy parallel conducting greatsword prongs with a glowing levitating Lightning Core gap between them!
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.4, 21.6, 29.0, 3.0)
                if 0.0 <= u <= 1.0:
                    outer_w = 3.55 * (1.0 - 0.14 * u) if u < 0.78 else 3.05 * (1.0 - (u - 0.78) / 0.22)
                    # Open central lightning channel between twin prongs (u in 0.14..0.74, |v| < 1.35)
                    in_gap = (0.12 <= u <= 0.74) and (abs(v) < 1.38)
                    if abs(v) <= outer_w and not in_gap:
                        if abs(v) > outer_w - 0.95:
                            col = ramp_sample(RAMP_GOLD if armed else RAMP_STEEL, 0.62 + 0.35 * (1.0 if v > 0 else 0.5))
                        else:
                            col = ramp_sample(RAMP_AZURE if armed else RAMP_STEEL, 0.38 + 0.45 * (0.5 + v / 7.0))
                        cv.set(x, y, col)
                    elif in_gap:
                        # Levitating Lightning Core at u=0.42 + crackling plasma channel!
                        d_core = math.hypot((u - 0.42) * 18.0, v)
                        if d_core <= (2.1 if armed else 1.55):
                            col = lerp_rgb(ramp_sample(RAMP_ELECTRIC, 0.75 + 0.25 * pulse), (255, 255, 255), max(0.0, 1.0 - d_core / 2.0))
                            cv.set(x, y, col)
                        elif armed or abs(v - 0.6 * math.sin(u * 18.0 - phase)) < 0.55:
                            cv.set(x, y, ramp_sample(RAMP_ELECTRIC, 0.72 + 0.28 * pulse))

        cv.outline(hx("#0a1224"))
        # Levitating core glow & armed sparks
        cv.sparkle(18, 14, hx("#94f2ff") if armed else hx("#68d4ff"), radius=2 if armed else 1, intensity=0.95 if armed else 0.7)
        if armed:
            cv.sparkle(27, 4, hx("#fff28c"), radius=2, intensity=0.85)
            cv.sparkle(13, 19, hx("#85eeff"), radius=1, intensity=0.8)
        frames.append(cv.finalize())
    return frames


def gen_bloodfire_reaver_icon() -> List[np.ndarray]:
    """8f: Curved jagged crimson-flame warblade with glowing ember vents along the spine."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        draw_pommel_grip(cv, (4.0, 28.0), (10.2, 21.8), RAMP_CRIMSON, RAMP_OBSIDIAN, grip_r=1.2, pommel_r=1.9)

        # Jagged obsidian-crimson flame guard
        guard = [(6.0, 18.2), (10.8, 20.5), (14.6, 25.0), (12.0, 25.8), (9.6, 22.4), (5.8, 20.6)]
        cv.fill_polygon(guard, lambda px, py: ramp_sample(RAMP_CRIMSON, 0.28 + 0.52 * (1.0 - (py - 17.0) / 10.0)))

        # Curved jagged crimson-obsidian warblade with blazing molten flame-tooth spine vents
        for y in range(32):
            for x in range(32):
                u, v = blade_coords(x + 0.5, y + 0.5, 10.4, 21.6, 28.6, 3.4)
                if 0.0 <= u <= 1.0:
                    curve_v = 1.9 * math.sin(u * math.pi)
                    dv = v - curve_v
                    # Jagged flame-vent teeth along upper spine (+dv), sweeping crimson razor belly (-dv)
                    teeth = 1.65 * max(0.0, math.sin(u * 5.0 * math.pi)) * (1.0 - 0.35 * u)
                    w_top = 1.85 * (1.0 - 0.55 * u) + teeth
                    w_bot = 2.55 * (1.0 - 0.62 * (u ** 1.3))
                    if -w_bot <= dv <= w_top:
                        if dv > w_top - 1.25:
                            # Blazing molten orange-gold ember vents along spine!
                            fl = 0.5 + 0.5 * math.sin(u * 9.0 - phase)
                            col = ramp_sample(RAMP_FIRE, 0.58 + 0.42 * fl)
                        elif dv < -w_bot + 1.05:
                            # Heated crimson-ruby cutting edge
                            col = ramp_sample(RAMP_CRIMSON, 0.65 + 0.32 * pulse)
                        else:
                            col = ramp_sample(RAMP_OBSIDIAN, 0.20 + 0.35 * (1.0 - abs(dv) / 3.5))
                        cv.set(x, y, col)

        cv.outline(hx("#1a0406"))
        # Rising ember spark off the jagged flame spine
        eu = ((f / 8.0) * 0.75 + 0.15) % 0.85
        ex = int(round(10.5 + eu * 16.5 - 2.2))
        ey = int(round(20.5 - eu * 16.5 - 2.2))
        cv.sparkle(ex, ey, hx("#ffb338"), radius=1, intensity=0.85)
        cv.sparkle(27, 4, hx("#ff7847"), radius=1, intensity=0.6 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames


# =============================================================================
# AETHERNOX BOW STAGE 2 (RESONANT) & STAGE 3 (ETERNAL) — 4-FRAME 32x128
# Preserves exact Stage 1 recurve bow geometry & STRING_X = 20 invariant!
# =============================================================================

def build_aethernox_stage(stage: str) -> List[Tuple[str, List[np.ndarray]]]:
    """Build rest + pulling_0/1/2 (4f 32x128 each) for 'resonant' (Stage 2) or 'eternal' (Stage 3).
    Samples the exact Stage 1 aethernox_bow*.png masks so the iconic bow silhouette and STRING_X=20
    pull geometry are preserved 100% faithfully while adding distinct stage visual upgrades!
    """
    is_eternal = (stage == "eternal")
    suffixes = ["", "_pulling_0", "_pulling_1", "_pulling_2"]
    # Load base Stage 1 rest mask (left of x=20 is the bow structure!)
    base_rest = np.array(Image.open(ITEM_DIR / "aethernox_bow.png").convert("RGBA"))[:32, :32]
    results: List[Tuple[str, List[np.ndarray]]] = []

    for pull_idx, suf in enumerate(suffixes):
        src_pull = np.array(Image.open(ITEM_DIR / f"aethernox_bow{suf}.png").convert("RGBA"))[:32, :32]
        frames: List[np.ndarray] = []

        for f in range(4):
            phase = 2.0 * math.pi * f / 4.0
            pulse = 0.5 + 0.5 * math.sin(phase)
            cv = Canvas32()

            # 1) BOW STRUCTURE (x < 20): Identical across rest + pulling_0/1/2 within this stage!
            #    Recolor & enrich every limb pixel from base_rest with stage palette + glowing runes + finials
            for y in range(32):
                for x in range(20):
                    if base_rest[y, x, 3] == 0:
                        continue
                    dist_grip = abs(y - 15.5)
                    if 13 <= y <= 18 and 7 <= x <= 11:
                        # Central grip core gem & ornate mount
                        if 15 <= y <= 16 and x == 9:
                            col = hx("#fff4b8") if is_eternal else hx("#c7fcff")
                        elif 14 <= y <= 17 and 8 <= x <= 10:
                            if is_eternal:
                                col = lerp_rgb(ramp_sample(RAMP_GOLD, 0.7 + 0.3 * pulse), ramp_sample(RAMP_VIOLET, 0.72), 0.38 if y > 15 else 0.12)
                            else:
                                col = ramp_sample(RAMP_ELECTRIC, 0.65 + 0.35 * pulse)
                        else:
                            col = ramp_sample(RAMP_GOLD, 0.62) if is_eternal else ramp_sample(RAMP_AZURE, 0.45)
                    elif y <= 5 or y >= 26:
                        # Ornate recurve horn tips / finials
                        col = ramp_sample(RAMP_GOLD, 0.68 + 0.30 * pulse) if is_eternal else ramp_sample(RAMP_GOLD, 0.58 + 0.25 * pulse)
                    else:
                        # Recurve limbs:
                        # Stage 2 Resonant: Deep cobalt-obsidian limbs with azure-gold inlaid constellation runes
                        # Stage 3 Eternal:  Solar-gold & void-violet twin-toned eclipse limbs!
                        is_rune = ((y + f) % 4 == 0)
                        if is_eternal:
                            if y < 15:
                                # Upper Solar-Gold Eclipse limb
                                col = ramp_sample(RAMP_GOLD, 0.55 + 0.38 * (1.0 - dist_grip / 13.0))
                                if is_rune:
                                    col = hx("#fff7cc")
                            else:
                                # Lower Void-Violet Eclipse limb
                                col = ramp_sample(RAMP_VIOLET, 0.48 + 0.42 * (1.0 - dist_grip / 13.0))
                                if is_rune:
                                    col = hx("#f2c7ff")
                        else:
                            col = ramp_sample(RAMP_AZURE, 0.26 + 0.46 * (1.0 - dist_grip / 13.0))
                            if is_rune:
                                col = ramp_sample(RAMP_GOLD, 0.78 + 0.2 * pulse) if x % 2 == 0 else hx("#7ef0ff")
                    cv.set(x, y, col)

            # Add subtle stage-exclusive filigree accents on the limbs (strictly x < 19 so STRING_X=20 stays clean!)
            if is_eternal:
                # Eternal Eclipse mini-crown filigree barbs at upper & lower limb bends + grip wings
                for fy in (7, 24):
                    cv.set(7, fy, ramp_sample(RAMP_GOLD if fy < 16 else RAMP_VIOLET, 0.82))
                cv.set(7, 15, ramp_sample(RAMP_GOLD, 0.85))
                cv.set(7, 16, ramp_sample(RAMP_VIOLET, 0.85))
                cv.set(11, 14, ramp_sample(RAMP_GOLD, 0.72))
                cv.set(11, 17, ramp_sample(RAMP_VIOLET, 0.72))
                # Upper & lower nock crown finials (still x <= 19)
                cv.set(17, 3, ramp_sample(RAMP_GOLD, 0.85))
                cv.set(17, 28, ramp_sample(RAMP_VIOLET, 0.85))
            else:
                # Resonant azure-gold crest accents along outer recurve bends
                cv.set(6, 13, ramp_sample(RAMP_GOLD, 0.72))
                cv.set(6, 18, ramp_sample(RAMP_GOLD, 0.72))
                cv.set(7, 15, hx("#7ceeff"))
                cv.set(7, 16, hx("#7ceeff"))

            # 2) BOWSTRING & DRAWN ENERGY ARROW (x >= 20): Follows exact pull silhouette of src_pull!
            for y in range(32):
                for x in range(20, 32):
                    if src_pull[y, x, 3] == 0:
                        continue
                    # Distance from center arrow nock/flare
                    if pull_idx == 0:
                        # Rest string at x=20: luminous energy string!
                        sh = 0.5 + 0.5 * math.sin(y * 0.45 - phase)
                        if is_eternal:
                            col = lerp_rgb(hx("#ffd954"), hx("#d685ff"), 0.5 + 0.5 * math.sin(y * 0.3 + phase))
                        else:
                            col = lerp_rgb(hx("#5ce6ff"), hx("#ffe478"), 0.35 * sh)
                        cv.set(x, y, col)
                    else:
                        # Pulled string + energy arrow + full-draw flare!
                        if 12 <= y <= 19 and x >= 22:
                            # Glowing energy nock / radiant flare on pulling_1 & pulling_2
                            center_x = {1: 23.0, 2: 26.0, 3: 27.2}[pull_idx]
                            d = math.hypot(x + 0.5 - center_x, y + 0.5 - 15.5)
                            if d < 1.8:
                                col = (255, 255, 255)
                            elif d < 3.2:
                                col = hx("#ffea80") if is_eternal else hx("#8af5ff")
                            else:
                                col = hx("#c975ff") if is_eternal else hx("#3bb8ff")
                            cv.set(x, y, col)
                        else:
                            # Stretched luminous bowstring
                            if is_eternal:
                                col = hx("#ffe270") if y < 16 else hx("#d68aff")
                            else:
                                col = hx("#6eeeff") if (y + f) % 3 != 0 else hx("#ffe885")
                            cv.set(x, y, col)

            # Drawn radiant energy arrow shaft pointing INTO the bow (from pulled nock back to x=20,
            # preserving the strict left-of-STRING_X=20 structural invariance!)
            if pull_idx >= 1:
                nock_x = {1: 23, 2: 26, 3: 27}[pull_idx]
                shaft_col = hx("#fff4b0") if is_eternal else hx("#aef7ff")
                for ax in range(20, nock_x):
                    cv.set(ax, 15, shaft_col)
                    if pull_idx >= 2:
                        cv.set(ax, 16, hx("#d68aff") if is_eternal else hx("#45c8ff"))

            # Full-draw radiant eclipse/starlight flare centered on the pulled nock!
            if pull_idx == 3:
                if is_eternal:
                    cv.sparkle(27, 15, hx("#ffe875"), radius=3, intensity=0.95)
                    cv.sparkle(27, 16, hx("#cf78ff"), radius=2, intensity=0.85)
                    for a_k in range(4):
                        aa = phase + a_k * math.pi * 0.5
                        rx = int(round(27 + 3.4 * math.cos(aa)))
                        ry = int(round(15.5 + 3.4 * math.sin(aa)))
                        if 21 <= rx <= 30:
                            cv.add_glow(rx, ry, hx("#ffd859") if a_k % 2 == 0 else hx("#d480ff"), 0.8)
                else:
                    cv.sparkle(27, 15, hx("#7df0ff"), radius=3, intensity=0.92)
                    cv.sparkle(27, 16, hx("#ffe880"), radius=2, intensity=0.78)

            frames.append(cv.finalize())

        out_name = f"aethernox_bow_{stage}{suf}"
        results.append((out_name, frames))
    return results


# =============================================================================
# Registry, Runner & Contact Sheets
# =============================================================================

WEAPONS = [
    ("stormchain", lambda: gen_stormchain(overload=False), 3),
    ("stormchain_overload", lambda: gen_stormchain(overload=True), 2),
    ("astral_fang", gen_astral_fang, 3),
    ("leviathan_fang", gen_leviathan_fang, 3),
    ("umbral_edge", gen_umbral_edge, 3),
    ("soulreaper", gen_soulreaper, 3),
    ("abyssal_cleaver", gen_abyssal_cleaver, 3),
    ("everguard", gen_everguard, 3),
    ("godslayers_pride", gen_godslayers_pride_icon, 3),
    ("voidforged_aegis", gen_voidforged_aegis_icon, 3),
    ("thunderheart", lambda: gen_thunderheart_icon(armed=False), 3),
    ("thunderheart_armed", lambda: gen_thunderheart_icon(armed=True), 2),
    ("bloodfire_reaver", gen_bloodfire_reaver_icon, 3),
]


def render_weapon_sheet(entries: List[Tuple[str, List[np.ndarray]]], title: str, out_path: Path, cols: int = 4) -> None:
    rows = math.ceil(len(entries) / cols)
    cell_w, cell_h = 300, 174
    sheet = Image.new("RGB", (cols * cell_w + 16, rows * cell_h + 44), (22, 24, 32))
    dr = ImageDraw.Draw(sheet)
    dr.text((16, 12), title, fill=(235, 240, 250))

    for idx, (name, frames) in enumerate(entries):
        r, c = divmod(idx, cols)
        x0 = 16 + c * cell_w
        y0 = 40 + r * cell_h
        dr.rounded_rectangle([x0, y0, x0 + cell_w - 14, y0 + cell_h - 10], radius=6, fill=(28, 31, 42), outline=(56, 64, 86))
        f0 = Image.fromarray(frames[0], mode="RGBA").resize((128, 128), Image.NEAREST)
        fm = Image.fromarray(frames[len(frames) // 2], mode="RGBA").resize((128, 128), Image.NEAREST)
        sheet.paste(f0, (x0 + 10, y0 + 8), f0)
        sheet.paste(fm, (x0 + 148, y0 + 8), fm)
        dr.text((x0 + 10, y0 + 142), f"{name} ({len(frames)}f)", fill=(224, 232, 246))

    out_path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out_path)
    print(f"Contact sheet saved: {out_path} ({sheet.width}x{sheet.height})")


def main() -> None:
    ITEM_DIR.mkdir(parents=True, exist_ok=True)
    weapon_entries: List[Tuple[str, List[np.ndarray]]] = []
    for name, fn, ft in WEAPONS:
        frames = fn()
        write_strip(name, frames, frametime=ft, interpolate=True)
        weapon_entries.append((name, frames))
        print(f"  wrote {name}.png (32x{32*len(frames)}, {len(frames)}f, ft={ft}, interpolate=true)")

    render_weapon_sheet(
        weapon_entries,
        "DUALITY v3.0.0 — 13 FACTION WEAPON SPRITES (4x NEAREST | F0 vs MID)",
        SCRATCH_DIR / "v3_weapons_sheet.png",
        cols=4,
    )

    bow_entries: List[Tuple[str, List[np.ndarray]]] = []
    # Also include Stage 1 base for side-by-side comparison on the sheet (read-only!)
    for suf in ["", "_pulling_0", "_pulling_1", "_pulling_2"]:
        im = np.array(Image.open(ITEM_DIR / f"aethernox_bow{suf}.png").convert("RGBA"))
        f_list = [im[i * 32:(i + 1) * 32] for i in range(im.shape[0] // 32)]
        bow_entries.append((f"S1: aethernox_bow{suf}", f_list))

    for stage in ("resonant", "eternal"):
        stage_items = build_aethernox_stage(stage)
        for name, frames in stage_items:
            write_strip(name, frames, frametime=3, interpolate=True)
            bow_entries.append((name, frames))
            print(f"  wrote {name}.png (32x{32*len(frames)}, {len(frames)}f, ft=3, interpolate=true)")

    render_weapon_sheet(
        bow_entries,
        "DUALITY v3.0.0 — AETHERNOX BOW 3-STAGE PROGRESSION (S1 Base / S2 Resonant / S3 Eternal)",
        SCRATCH_DIR / "v3_aethernox_bow_sheet.png",
        cols=4,
    )


if __name__ == "__main__":
    main()
