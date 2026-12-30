#!/usr/bin/env python3
"""AAA 32x32 HD Animated Pixel-Art Generator for Duality v3.0.0:
  - 8 New Pipeline Items (32x32, 4-8f, interpolate: true)
  - 13 Early Artifact/Relic Sprites Upgraded to Smooth 6-8f (32x32, interpolate: true)

Renders a zoomed 4x contact sheet on #161820 background in tools/scratch/v3_items_relics_sheet.png
showing both Frame 0 and Mid-Frame for visual inspection.
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Callable, List, Tuple

import numpy as np
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[2]
ITEM_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "item"
SCRATCH_DIR = REPO / "tools" / "scratch"

RGB = Tuple[int, int, int]
RGBA = Tuple[int, int, int, int]

# =============================================================================
# Pixel-Art Primitives & Shading Engine (Crisp 32x32, Hue-Tinted Outlines)
# =============================================================================

def hx(s: str) -> RGB:
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))


def lerp_rgb(c0: RGB, c1: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (
        int(round(c0[0] + (c1[0] - c0[0]) * t)),
        int(round(c0[1] + (c1[1] - c0[1]) * t)),
        int(round(c0[2] + (c1[2] - c0[2]) * t)),
    )


def ramp_sample(ramp: List[RGB], t: float) -> RGB:
    """Sample a multi-stop curated color ramp with crisp pixel-art quantization."""
    t = max(0.0, min(1.0, t))
    if len(ramp) == 1:
        return ramp[0]
    pos = t * (len(ramp) - 1)
    i = min(len(ramp) - 2, int(math.floor(pos)))
    f = pos - i
    return lerp_rgb(ramp[i], ramp[i + 1], f)


# Curated Duality AAA Material Ramps (dark -> shadow -> mid -> light -> specular)
RAMP_OBSIDIAN = [hx("#0a0812"), hx("#181326"), hx("#2b2342"), hx("#453a66"), hx("#6d5f94"), hx("#a498c7")]
RAMP_SCULK = [hx("#04121a"), hx("#092634"), hx("#0f4758"), hx("#197885"), hx("#2eb8bd"), hx("#7ff5eb"), hx("#d6fff9")]
RAMP_GOLD = [hx("#3d2207"), hx("#78480d"), hx("#b87a14"), hx("#e8b024"), hx("#ffd954"), hx("#fff4b0")]
RAMP_VIOLET = [hx("#160826"), hx("#36125c"), hx("#6424a8"), hx("#9945e0"), hx("#ca7dff"), hx("#f0ccff")]
RAMP_CRIMSON = [hx("#24050c"), hx("#5c0f1e"), hx("#a31b30"), hx("#e03546"), hx("#ff7568"), hx("#ffd4bf")]
RAMP_FIRE = [hx("#3b0c06"), hx("#852009"), hx("#cc470e"), hx("#f58216"), hx("#ffc738"), hx("#fff6bd")]
RAMP_IVORY = [hx("#4c4a59"), hx("#7c7a8c"), hx("#b0afc2"), hx("#dbd9e6"), hx("#f4f2fa"), hx("#ffffff")]
RAMP_BONE = [hx("#1c2430"), hx("#344354"), hx("#597082"), hx("#8da5b5"), hx("#c4d8e0"), hx("#ebf7fa")]
RAMP_AZURE = [hx("#091936"), hx("#14396e"), hx("#2468b3"), hx("#45a5eb"), hx("#8ee0ff"), hx("#e3faff")]
RAMP_ENDER = [hx("#1c072b"), hx("#46126b"), hx("#7d24b8"), hx("#b649f0"), hx("#e08cff"), hx("#fae0ff")]


class Canvas32:
    """Crisp 32x32 RGBA pixel-art canvas with blending, additive glow, and contour helpers."""

    def __init__(self) -> None:
        self.buf = np.zeros((32, 32, 4), dtype=np.uint8)

    def set(self, x: int, y: int, rgb: RGB, a: int = 255) -> None:
        if 0 <= x < 32 and 0 <= y < 32 and a > 0:
            if a >= 255 or self.buf[y, x, 3] == 0:
                self.buf[y, x] = (rgb[0], rgb[1], rgb[2], a)
            else:
                sa = a / 255.0
                da = self.buf[y, x, 3] / 255.0
                oa = sa + da * (1.0 - sa)
                if oa > 1e-6:
                    for c in range(3):
                        v = (rgb[c] * sa + self.buf[y, x, c] * da * (1.0 - sa)) / oa
                        self.buf[y, x, c] = int(round(max(0.0, min(255.0, v))))
                    self.buf[y, x, 3] = int(round(min(255.0, oa * 255.0)))

    def add_glow(self, x: int, y: int, rgb: RGB, strength: float) -> None:
        """Additive highlight on existing opaque pixels, or soft tinted aura on empty pixels."""
        if not (0 <= x < 32 and 0 <= y < 32) or strength <= 0.01:
            return
        if self.buf[y, x, 3] > 0:
            for c in range(3):
                v = self.buf[y, x, c] + rgb[c] * strength
                self.buf[y, x, c] = int(round(max(0.0, min(255.0, v))))
        else:
            a = int(round(max(0.0, min(255.0, strength * 220.0))))
            if a >= 24:
                self.buf[y, x] = (rgb[0], rgb[1], rgb[2], a)

    def add_halo_ring(self, cx: float, cy: float, r: float, thickness: float, rgb: RGB, strength: float = 0.55) -> None:
        for y in range(32):
            for x in range(32):
                d = abs(math.hypot(x + 0.5 - cx, y + 0.5 - cy) - r)
                if d < thickness:
                    w = (1.0 - d / thickness) ** 1.4
                    self.add_glow(x, y, rgb, strength * w)

    def fill_sdf(
        self,
        sdf: Callable[[float, float], float],
        shader: Callable[[float, float, float], RGB | None],
    ) -> None:
        """Fill pixels where sdf(x+0.5, y+0.5) <= 0 using a directional/material shader."""
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                d = sdf(px, py)
                if d <= 0.0:
                    col = shader(px, py, d)
                    if col is not None:
                        self.set(x, y, col, 255)

    def fill_polygon(
        self,
        pts: List[Tuple[float, float]],
        shader: Callable[[float, float], RGB | None],
    ) -> None:
        """Rasterize a crisp 2D polygon with per-pixel shader."""
        n = len(pts)
        for y in range(32):
            py = y + 0.5
            for x in range(32):
                px = x + 0.5
                inside = False
                j = n - 1
                for i in range(n):
                    xi, yi = pts[i]
                    xj, yj = pts[j]
                    if ((yi > py) != (yj > py)) and (px < (xj - xi) * (py - yi) / (yj - yi + 1e-9) + xi):
                        inside = not inside
                    j = i
                if inside:
                    col = shader(px, py)
                    if col is not None:
                        self.set(x, y, col, 255)

    def draw_line(self, x0: float, y0: float, x1: float, y1: float, rgb: RGB, width: float = 0.85, glow: bool = False) -> None:
        dx, dy = x1 - x0, y1 - y0
        l2 = dx * dx + dy * dy + 1e-9
        for y in range(32):
            py = y + 0.5
            for x in range(32):
                px = x + 0.5
                t = max(0.0, min(1.0, ((px - x0) * dx + (py - y0) * dy) / l2))
                d = math.hypot(px - (x0 + t * dx), py - (y0 + t * dy))
                if d <= width:
                    if glow:
                        self.add_glow(x, y, rgb, (1.0 - d / max(width, 1e-5)) * 0.9)
                    else:
                        self.set(x, y, rgb, 255)

    def outline(self, color: RGB, alpha_thresh: int = 160, corners: bool = False) -> None:
        """Add crisp 1px dark hue-tinted outer pixel-art contour around opaque pixels."""
        solid = self.buf[:, :, 3] >= alpha_thresh
        out = self.buf.copy()
        nbrs = [(-1, 0), (1, 0), (0, -1), (0, 1)]
        if corners:
            nbrs += [(-1, -1), (1, -1), (-1, 1), (1, 1)]
        for y in range(32):
            for x in range(32):
                if solid[y, x]:
                    continue
                for dx, dy in nbrs:
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 32 and 0 <= ny < 32 and solid[ny, nx]:
                        out[y, x] = (color[0], color[1], color[2], 255)
                        break
        self.buf = out

    def sparkle(self, cx: int, cy: int, rgb: RGB, radius: int = 2, intensity: float = 1.0) -> None:
        if intensity <= 0.12:
            return
        self.add_glow(cx, cy, (255, 255, 255), intensity)
        for d in range(1, radius + 1):
            w = intensity * (1.0 - d / (radius + 1.0)) * 0.85
            for dx, dy in ((d, 0), (-d, 0), (0, d), (0, -d)):
                self.add_glow(cx + dx, cy + dy, rgb, w)

    def finalize(self) -> np.ndarray:
        out = self.buf.copy()
        zero = out[:, :, 3] == 0
        out[zero, :3] = 0
        return out


def shade_sphere(px: float, py: float, cx: float, cy: float, r: float) -> float:
    """Compute top-left directional lambertian + rim lighting scalar [0..1] on a sphere."""
    nx = (px - cx) / max(r, 1e-5)
    ny = (py - cy) / max(r, 1e-5)
    nz2 = max(0.0, 1.0 - nx * nx - ny * ny)
    nz = math.sqrt(nz2)
    # Key light from top-left-front
    diff = max(0.0, -0.55 * nx - 0.65 * ny + 0.52 * nz)
    spec = max(0.0, -0.45 * nx - 0.55 * ny + 0.70 * nz) ** 6
    rim = (1.0 - nz) ** 2.5 * 0.22
    return max(0.0, min(1.0, 0.14 + 0.72 * diff + 0.35 * spec + rim))


def write_strip(name: str, frames: List[np.ndarray], frametime: int = 4, interpolate: bool = True) -> None:
    strip = np.vstack(frames)
    im = Image.fromarray(strip, mode="RGBA")
    png_path = ITEM_DIR / f"{name}.png"
    mcmeta_path = ITEM_DIR / f"{name}.png.mcmeta"
    im.save(png_path, optimize=True)
    meta = {
        "animation": {
            "frametime": frametime,
            "interpolate": interpolate,
            "frames": list(range(len(frames))),
        }
    }
    mcmeta_path.write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")


# =============================================================================
# PART 1 — 8 NEW PIPELINE ITEMS (32x32, 4-8f, interpolate: true)
# =============================================================================

def gen_sovereign_echo_heart() -> Tuple[List[np.ndarray], int]:
    """8f: Glowing sculk-void dragon heart with cyan-teal neural veins and golden-violet eclipse core pulse."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        beat = max(0.0, math.sin(phase)) ** 2
        cv = Canvas32()

        # Sculpted anatomical-crystalline dragon heart SDF (two upper lobes + tapered lower apex + aortic crown)
        def heart_sdf(x: float, y: float) -> float:
            # Normalize around center (16, 16.5)
            nx = (x - 16.0) / 9.2
            ny = (16.5 - y) / 9.2
            # Heart curve with faceted crystalline lobes
            ax = abs(nx)
            v = (ax * ax + (ny - 0.35 * math.sqrt(ax + 0.04)) ** 2) - (0.94 + 0.04 * beat)
            return v * 8.0

        # Upper sovereign horn/artery vessels
        for sx in (-1, 1):
            pts = [
                (16.0 + sx * 2.2, 8.5),
                (16.0 + sx * 5.2, 3.8),
                (16.0 + sx * 7.4, 5.2),
                (16.0 + sx * 4.8, 10.5),
            ]
            cv.fill_polygon(pts, lambda px, py, s=sx: ramp_sample(RAMP_OBSIDIAN, 0.25 + 0.55 * (1.0 - (py - 3.5) / 8.0) + (0.15 if s < 0 else -0.05)))

        # Central obsidian-sculk heart body
        def heart_shader(px: float, py: float, d: float) -> RGB:
            lit = shade_sphere(px, py, 16.0, 16.0, 10.5)
            # Crystalline facet lines
            facet = 0.08 * math.sin((px - 16.0) * 0.75) * math.cos((py - 16.0) * 0.65)
            edge_tint = max(0.0, min(1.0, (d + 2.6) / 2.6))
            base = ramp_sample(RAMP_OBSIDIAN, lit * 0.78 + facet)
            sculk_rim = ramp_sample(RAMP_SCULK, 0.25 + 0.55 * lit + 0.15 * pulse)
            return lerp_rgb(base, sculk_rim, 0.32 + 0.40 * edge_tint)

        cv.fill_sdf(heart_sdf, heart_shader)

        # Cyan-teal bioluminescent neural veins branching across chambers
        vein_col = ramp_sample(RAMP_SCULK, 0.65 + 0.35 * pulse)
        vein_bright = ramp_sample(RAMP_SCULK, 0.88 + 0.12 * beat)
        veins = [
            ((16.0, 15.5), (10.5, 11.5)), ((10.5, 11.5), (8.2, 13.5)),
            ((16.0, 15.5), (21.5, 11.5)), ((21.5, 11.5), (23.8, 13.8)),
            ((16.0, 17.0), (11.2, 20.8)), ((16.0, 17.0), (20.8, 20.8)),
            ((16.0, 18.0), (16.0, 25.5)),
            ((16.0, 12.5), (12.8, 6.2)), ((16.0, 12.5), (19.2, 6.2)),
        ]
        for (x0, y0), (x1, y1) in veins:
            cv.draw_line(x0, y0, x1, y1, vein_col, width=0.72)
        for (x0, y0), (x1, y1) in veins[:4]:
            mx, my = (x0 + x1) * 0.5, (y0 + y1) * 0.5
            cv.set(int(mx), int(my), vein_bright)

        # Golden-violet Eclipse Core in center of the heart
        r_core = 3.4 + 0.55 * beat
        for y in range(10, 23):
            for x in range(10, 23):
                dist = math.hypot(x + 0.5 - 16.0, y + 0.5 - 16.0)
                if dist <= r_core:
                    t = 1.0 - dist / r_core
                    if dist < 1.55:
                        # Dark eclipse pupil with golden corona rim
                        c = lerp_rgb(hx("#1a082b"), hx("#6c2bd9"), t * 0.6)
                    elif dist < 2.45:
                        c = ramp_sample(RAMP_GOLD, 0.55 + 0.45 * pulse)
                    else:
                        c = ramp_sample(RAMP_VIOLET, 0.45 + 0.45 * pulse)
                    cv.set(x, y, c)
                elif dist <= r_core + 2.2:
                    w = (1.0 - (dist - r_core) / 2.2) ** 1.6
                    cv.add_glow(x, y, hx("#ffd24d") if beat > 0.35 else hx("#9e52ff"), w * (0.45 + 0.45 * beat))

        # Subtle sonic ripple ring & outline
        cv.outline(hx("#07050f"))
        if beat > 0.15:
            cv.add_halo_ring(16.0, 16.0, 10.5 + 2.4 * beat, 1.3, hx("#36e8dc"), 0.38 * (1.0 - 0.5 * beat))
        # Orbiting tiny sculk-gold mote
        ang = phase
        mx = int(round(16.0 + 12.2 * math.cos(ang)))
        my = int(round(15.5 + 11.0 * math.sin(ang)))
        cv.sparkle(mx, my, hx("#6ff7eb"), radius=1, intensity=0.65)
        frames.append(cv.finalize())
    return frames, 3


def gen_sovereign_scale() -> Tuple[List[np.ndarray], int]:
    """6f: Layered crystalline obsidian-sculk dragon scale with sweeping teal bioluminescent sheen."""
    frames = []
    for f in range(6):
        t_anim = f / 6.0
        sweep_pos = -6.0 + t_anim * 44.0
        pulse = 0.5 + 0.5 * math.sin(2.0 * math.pi * t_anim)
        cv = Canvas32()

        # Layered armor-plate scale silhouette (broad scalloped top, beveled hexagonal facets, pointed armored tip)
        outer_poly = [
            (16.0, 3.0), (23.5, 6.2), (26.5, 13.5), (24.0, 22.0),
            (16.0, 28.8), (8.0, 22.0), (5.5, 13.5), (8.5, 6.2),
        ]

        def scale_shader(px: float, py: float) -> RGB:
            dx = (px - 16.0) / 11.0
            dy = (py - 15.5) / 13.0
            # Central ridge + stepped overlapping scale tiers
            ridge = max(0.0, 1.0 - abs(dx) * 1.45)
            tier = ((py - 3.0) % 5.8) / 5.8
            bevel = 0.25 if px < 16.0 else -0.10
            lit = 0.30 + 0.38 * ridge + 0.22 * (1.0 - tier) + bevel - 0.14 * dy
            col = ramp_sample(RAMP_OBSIDIAN, lit)
            # Sculk crystalline ridges along the scale edges and chevron tiers
            chevron = abs((py - 6.0) - abs(px - 16.0) * 0.72)
            on_vein = (chevron % 5.5) < 1.15 or abs(px - 16.0) < 1.1
            if on_vein:
                sc = ramp_sample(RAMP_SCULK, 0.42 + 0.36 * ridge + 0.18 * pulse)
                col = lerp_rgb(col, sc, 0.68)
            # Traveling diagonal bioluminescent sheen
            diag = (px * 0.85 + py * 0.65) - sweep_pos
            if abs(diag) < 3.4:
                sh = (1.0 - abs(diag) / 3.4) ** 1.6
                col = lerp_rgb(col, hx("#9efcf5"), sh * 0.72)
            return col

        cv.fill_polygon(outer_poly, scale_shader)

        # Gold-obsidian dorsal spine studs along top crest
        for sx, sy in [(16, 6), (12, 8), (20, 8), (16, 13), (16, 20)]:
            cv.set(sx, sy, ramp_sample(RAMP_SCULK, 0.78 + 0.2 * pulse))
            cv.set(sx - 1, sy, ramp_sample(RAMP_OBSIDIAN, 0.7))

        # Crisp specular rim on upper-left facet
        cv.draw_line(8.5, 6.8, 15.5, 3.8, hx("#7cf5eb"), width=0.65)
        cv.draw_line(6.4, 13.5, 8.5, 7.0, hx("#36a6ad"), width=0.65)
        cv.outline(hx("#060710"))
        # Glint sparkle riding down the spine
        sp_y = int(round(6 + ((t_anim * 20) % 20)))
        cv.sparkle(16, sp_y, hx("#8ffcf2"), radius=1, intensity=0.6 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_sovereign_resonance_relic() -> Tuple[List[np.ndarray], int]:
    """8f: Ornate circular Mythic sculk-eclipse medallion with rotating sonic rings."""
    frames = []
    for f in range(8):
        ang0 = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang0)
        cv = Canvas32()

        # Outer ornate gold-and-obsidian circular medallion ring
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                dx, dy = px - 16.0, py - 16.0
                r = math.hypot(dx, dy)
                th = math.atan2(dy, dx)
                # 8-point crown bezel scallops
                bezel_r = 12.2 + 1.05 * math.cos(th * 8.0)
                if r <= bezel_r:
                    lit = shade_sphere(px, py, 16.0, 16.0, 13.5)
                    if r >= 9.6:
                        # Sculpted golden-obsidian filigree bezel
                        band = math.sin(th * 8.0)
                        if band > 0.15:
                            col = ramp_sample(RAMP_GOLD, 0.28 + 0.65 * lit)
                        else:
                            col = ramp_sample(RAMP_OBSIDIAN, 0.35 + 0.55 * lit)
                        cv.set(x, y, col)
                    elif r >= 6.4:
                        # Dark sculk resonance chamber with rotating sonic rune arc
                        rot_th = (th - ang0) % (2.0 * math.pi)
                        arc = math.sin(rot_th * 4.0)
                        base = ramp_sample(RAMP_OBSIDIAN, 0.22 + 0.35 * lit)
                        if abs(r - 8.0) < 0.95 and arc > 0.1:
                            col = ramp_sample(RAMP_SCULK, 0.62 + 0.35 * arc)
                        else:
                            col = lerp_rgb(base, ramp_sample(RAMP_SCULK, 0.35), 0.35)
                        cv.set(x, y, col)
                    else:
                        # Central Solar-Lunar Eclipse Gem (obsidian disc + blazing gold-violet corona)
                        if r < 3.4:
                            # Dark crescent eclipse center
                            off = math.hypot(dx - 0.8, dy + 0.6)
                            if off < 2.6:
                                cv.set(x, y, ramp_sample(RAMP_OBSIDIAN, 0.15 + 0.25 * (r / 3.4)))
                            else:
                                cv.set(x, y, ramp_sample(RAMP_GOLD, 0.65 + 0.35 * pulse))
                        else:
                            c = lerp_rgb(
                                ramp_sample(RAMP_GOLD, 0.55 + 0.4 * pulse),
                                ramp_sample(RAMP_VIOLET, 0.65 + 0.3 * pulse),
                                0.5 + 0.5 * math.sin(th * 2.0 + ang0),
                            )
                            cv.set(x, y, c)

        # 4 cardinal filigree jewel studs
        for k in range(4):
            a = k * math.pi * 0.5
            jx = int(round(16.0 + 11.4 * math.cos(a)))
            jy = int(round(16.0 + 11.4 * math.sin(a)))
            cv.set(jx, jy, ramp_sample(RAMP_SCULK, 0.82 + 0.18 * pulse))

        cv.outline(hx("#08060f"))
        # Rotating sonic twin-motes
        for k in range(2):
            a = ang0 + k * math.pi
            sx = int(round(16.0 + 8.0 * math.cos(a)))
            sy = int(round(16.0 + 8.0 * math.sin(a)))
            cv.sparkle(sx, sy, hx("#6bf7ec"), radius=1, intensity=0.8)
        frames.append(cv.finalize())
    return frames, 3


def gen_warden_dragon_trophy() -> Tuple[List[np.ndarray], int]:
    """6f: Sculpted horned crystalline Warden Dragon skull crest with soft cyan eye glow."""
    frames = []
    for f in range(6):
        pulse = 0.5 + 0.5 * math.sin(2.0 * math.pi * f / 6.0)
        cv = Canvas32()

        # Gold-trimmed obsidian crest backing shield (subtle behind skull)
        crest_pts = [(16.0, 29.0), (24.5, 22.5), (25.5, 11.5), (16.0, 7.5), (6.5, 11.5), (7.5, 22.5)]
        cv.fill_polygon(crest_pts, lambda px, py: ramp_sample(RAMP_OBSIDIAN, 0.25 + 0.35 * (1.0 - py / 30.0)))
        # Gold crest border accents
        for i in range(len(crest_pts)):
            x0, y0 = crest_pts[i]
            x1, y1 = crest_pts[(i + 1) % len(crest_pts)]
            cv.draw_line(x0, y0, x1, y1, ramp_sample(RAMP_GOLD, 0.55 if y0 < 18 else 0.38), width=0.68)

        # Sweeping sculpted Warden Dragon horns (left & right)
        for sx in (-1, 1):
            horn = [
                (16.0 + sx * 4.5, 11.5),
                (16.0 + sx * 8.5, 6.2),
                (16.0 + sx * 12.2, 3.4),
                (16.0 + sx * 11.5, 7.5),
                (16.0 + sx * 9.0, 11.5),
                (16.0 + sx * 6.5, 14.5),
            ]
            cv.fill_polygon(horn, lambda px, py, s=sx: lerp_rgb(
                ramp_sample(RAMP_SCULK, 0.35 + 0.55 * (1.0 - (py - 3.0) / 12.0)),
                ramp_sample(RAMP_BONE, 0.55),
                0.35 if s < 0 else 0.22,
            ))
            # Lower sculk ear-tendril fins
            fin = [
                (16.0 + sx * 6.5, 14.5),
                (16.0 + sx * 12.0, 13.8),
                (16.0 + sx * 10.2, 17.5),
                (16.0 + sx * 6.0, 17.5),
            ]
            cv.fill_polygon(fin, lambda px, py: ramp_sample(RAMP_SCULK, 0.45 + 0.35 * pulse))

        # Sculpted Crystalline Dragon Skull (cranium + brow ridge + nasal bridge + fanged snout)
        skull = [
            (16.0, 8.2), (21.5, 11.2), (22.5, 16.2), (20.2, 21.8),
            (18.5, 25.5), (16.0, 26.8), (13.5, 25.5), (11.8, 21.8),
            (9.5, 16.2), (10.5, 11.2),
        ]
        def skull_shader(px: float, py: float) -> RGB:
            lit = shade_sphere(px, py, 16.0, 16.0, 9.0)
            ridge = max(0.0, 1.0 - abs(px - 16.0) / 6.0)
            # Crystalline sculk-bone sheen
            col = ramp_sample(RAMP_BONE, 0.28 + 0.58 * lit + 0.14 * ridge)
            if abs(px - 16.0) < 1.1 and 10.0 <= py <= 22.0:
                col = lerp_rgb(col, ramp_sample(RAMP_SCULK, 0.65 + 0.25 * pulse), 0.55)
            return col
        cv.fill_polygon(skull, skull_shader)

        # Dark hollow eye sockets + soft glowing cyan-teal dragon eyes
        for sx in (-1, 1):
            ex, ey = 16.0 + sx * 3.6, 16.2
            for dy in range(-2, 3):
                for dx in range(-2, 3):
                    if abs(dx) + abs(dy) <= 2:
                        cv.set(int(ex + dx), int(ey + dy), hx("#060a14"))
            eye_col = ramp_sample(RAMP_SCULK, 0.72 + 0.28 * pulse)
            cv.set(int(ex), int(ey), eye_col)
            cv.set(int(ex + sx * 0.8), int(ey), hx("#cffffa") if pulse > 0.4 else eye_col)
            cv.add_glow(int(ex), int(ey), hx("#3ff5eb"), 0.55 + 0.4 * pulse)

        # Glowing sculk forehead crown diamond + nostrils/fang notches
        cv.set(16, 11, ramp_sample(RAMP_SCULK, 0.75 + 0.25 * pulse))
        cv.set(16, 12, ramp_sample(RAMP_GOLD, 0.7 + 0.25 * pulse))
        cv.set(14, 23, hx("#0a0c14"))
        cv.set(18, 23, hx("#0a0c14"))
        cv.set(15, 25, hx("#0a0c14"))
        cv.set(17, 25, hx("#0a0c14"))

        cv.outline(hx("#06070d"))
        cv.sparkle(16, 11, hx("#6ef5eb"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_abyssal_ingot() -> Tuple[List[np.ndarray], int]:
    """6f: Dark void-forged beveled ingot with pulsing violet-crimson veins (counterpart to celestial_ingot)."""
    frames = []
    for f in range(6):
        t_anim = f / 6.0
        pulse = 0.5 + 0.5 * math.sin(2.0 * math.pi * t_anim)
        sweep = 4.0 + t_anim * 28.0
        cv = Canvas32()

        # Classic Minecraft/Duality angled beveled ingot silhouette (richer 3D top + side + end facets)
        top_face = [(11.0, 9.0), (26.5, 9.0), (22.5, 16.5), (6.5, 16.5)]
        front_face = [(6.5, 16.5), (22.5, 16.5), (22.5, 22.8), (6.5, 22.8)]
        right_face = [(22.5, 16.5), (26.5, 9.0), (26.5, 15.8), (22.5, 22.8)]

        def top_shader(px: float, py: float) -> RGB:
            u = (px - 6.5) / 20.0
            v = (py - 9.0) / 7.5
            lit = 0.55 + 0.30 * (1.0 - v) - 0.15 * u
            col = ramp_sample(RAMP_OBSIDIAN, lit)
            # Sweeping metallic rim glint
            if abs(px - sweep) < 2.6:
                g = (1.0 - abs(px - sweep) / 2.6) ** 1.5
                col = lerp_rgb(col, hx("#d6b5ff"), g * 0.55)
            return col

        def front_shader(px: float, py: float) -> RGB:
            v = (py - 16.5) / 6.3
            return ramp_sample(RAMP_OBSIDIAN, 0.34 - 0.14 * v)

        def right_shader(px: float, py: float) -> RGB:
            return ramp_sample(RAMP_OBSIDIAN, 0.18)

        cv.fill_polygon(top_face, top_shader)
        cv.fill_polygon(front_face, front_shader)
        cv.fill_polygon(right_face, right_shader)

        # Crisp top bevel highlights
        cv.draw_line(11.0, 9.5, 26.0, 9.5, hx("#8d7ab8"), width=0.6)
        cv.draw_line(7.0, 16.5, 22.2, 16.5, hx("#a588de"), width=0.6)

        # Pulsing violet-crimson magma/void fissures across the top & front face
        vein_v = ramp_sample(RAMP_VIOLET, 0.55 + 0.42 * pulse)
        vein_c = ramp_sample(RAMP_CRIMSON, 0.55 + 0.40 * pulse)
        cv.draw_line(12.2, 11.5, 16.5, 14.5, vein_v, width=0.68)
        cv.draw_line(16.5, 14.5, 21.5, 11.8, vein_c, width=0.68)
        cv.draw_line(16.5, 14.5, 15.2, 20.8, vein_v, width=0.68)
        cv.draw_line(11.5, 18.8, 15.2, 20.8, vein_c, width=0.6)
        cv.set(16, 14, hx("#ffd6f5") if pulse > 0.55 else vein_v)

        cv.outline(hx("#090412"))
        cv.sparkle(int(11 + (f * 3) % 14), 10, hx("#d58aff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 5


def gen_astral_prism() -> Tuple[List[np.ndarray], int]:
    """6f: Faceted celestial gold-white crystal prism refracting soft light rays (counterpart to abyssal_forge_core)."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()

        # Soft refracted celestial light rays radiating behind the prism
        for k in range(6):
            ra = ang * 0.5 + k * math.pi / 3.0
            rx = 16.0 + 13.5 * math.cos(ra)
            ry = 16.0 + 13.5 * math.sin(ra)
            ray_col = hx("#fff0a6") if k % 2 == 0 else hx("#8ce8ff")
            cv.draw_line(16.0, 16.0, rx, ry, ray_col, width=0.72, glow=True)

        # Sharp angular elongated diamond crystal prism (crisp pointed top & bottom, hexagonal bevel)
        top_l = [(16.0, 2.5), (16.0, 16.0), (8.2, 16.0), (11.8, 8.0)]
        top_r = [(16.0, 2.5), (20.2, 8.0), (23.8, 16.0), (16.0, 16.0)]
        bot_l = [(8.2, 16.0), (16.0, 16.0), (16.0, 29.5), (11.8, 24.0)]
        bot_r = [(16.0, 16.0), (23.8, 16.0), (20.2, 24.0), (16.0, 29.5)]

        cv.fill_polygon(top_l, lambda px, py: ramp_sample(RAMP_IVORY, 0.72 + 0.28 * (1.0 - (py - 2.5) / 14.0)))
        cv.fill_polygon(top_r, lambda px, py: ramp_sample(RAMP_GOLD, 0.58 + 0.36 * (1.0 - (py - 2.5) / 14.0) + 0.08 * pulse))
        cv.fill_polygon(bot_l, lambda px, py: lerp_rgb(ramp_sample(RAMP_AZURE, 0.58 + 0.25 * pulse), ramp_sample(RAMP_IVORY, 0.75), 0.42))
        cv.fill_polygon(bot_r, lambda px, py: ramp_sample(RAMP_GOLD, 0.30 + 0.30 * (1.0 - (py - 16.0) / 14.0)))

        # Sharp inner floating prism core diamond
        inner = [(16.0, 8.2), (19.6, 16.0), (16.0, 23.8), (12.4, 16.0)]
        cv.fill_polygon(inner, lambda px, py: lerp_rgb(
            ramp_sample(RAMP_GOLD, 0.72 + 0.28 * pulse),
            (255, 255, 255),
            max(0.0, 1.0 - math.hypot((px - 16.0) * 1.25, py - 16.0) / 6.2) * (0.75 + 0.25 * pulse),
        ))

        # Crisp gold-white crystal ridge facets
        cv.draw_line(16.0, 3.0, 16.0, 29.0, hx("#fff7cc"), width=0.52)
        cv.draw_line(8.8, 16.0, 23.2, 16.0, hx("#ffe885"), width=0.52)

        cv.outline(hx("#261a08"))
        cv.sparkle(16, 16, hx("#fff5ba"), radius=2, intensity=0.75 + 0.25 * pulse)
        cv.sparkle(int(16 + 11.5 * math.cos(ang)), int(16 + 11.5 * math.sin(ang)), hx("#9eeeff"), radius=1, intensity=0.7)
        frames.append(cv.finalize())
    return frames, 4


def gen_eclipse_whetstone() -> Tuple[List[np.ndarray], int]:
    """4f: Dual-toned solar-gold & obsidian whetstone with shimmering eclipse rune."""
    frames = []
    for f in range(4):
        t_anim = f / 4.0
        pulse = 0.5 + 0.5 * math.sin(2.0 * math.pi * t_anim)
        cv = Canvas32()

        # Angled rectangular sharpening stone block (obsidian half + solar-gold half)
        top_poly = [(6.5, 13.5), (18.5, 5.2), (26.2, 11.5), (14.2, 20.5)]
        side_l = [(6.5, 13.5), (14.2, 20.5), (14.2, 25.8), (6.5, 18.8)]
        side_r = [(14.2, 20.5), (26.2, 11.5), (26.2, 16.8), (14.2, 25.8)]

        def top_stone(px: float, py: float) -> RGB:
            # Diagonal split between Solar Gold (upper-right) & Void Obsidian (lower-left)
            diag = (px - 16.2) * 0.72 - (py - 12.8) * 0.68
            grain = 0.06 * math.sin(px * 1.9 + py * 1.3)
            if diag >= 0.35:
                col = ramp_sample(RAMP_GOLD, 0.52 + 0.34 * (1.0 - py / 22.0) + grain)
            elif diag <= -0.35:
                col = ramp_sample(RAMP_OBSIDIAN, 0.38 + 0.38 * (1.0 - py / 22.0) + grain)
            else:
                col = ramp_sample(RAMP_GOLD, 0.85 + 0.15 * pulse)
            return col

        cv.fill_polygon(top_poly, top_stone)
        cv.fill_polygon(side_l, lambda px, py: ramp_sample(RAMP_OBSIDIAN, 0.24 + 0.10 * (1.0 - (py - 14.0) / 12.0)))
        cv.fill_polygon(side_r, lambda px, py: ramp_sample(RAMP_GOLD, 0.30 + 0.18 * (1.0 - (py - 11.0) / 15.0)))

        # Glowing Eclipse Crescent Rune etched in center of whetstone top
        for y in range(9, 18):
            for x in range(12, 22):
                d = math.hypot(x + 0.5 - 16.3, y + 0.5 - 12.8)
                if 1.7 <= d <= 3.1:
                    col = ramp_sample(RAMP_GOLD, 0.78 + 0.22 * pulse) if x >= 16 else ramp_sample(RAMP_VIOLET, 0.72 + 0.28 * pulse)
                    cv.set(x, y, col)

        cv.outline(hx("#0d0914"))
        # Traveling sharpening glint across the stone edge
        gx = int(round(9.0 + t_anim * 15.0))
        gy = int(round(14.0 - t_anim * 6.5))
        cv.sparkle(gx, gy, hx("#fff2a8"), radius=1, intensity=0.85)
        frames.append(cv.finalize())
    return frames, 5


def gen_duality_catalyst() -> Tuple[List[np.ndarray], int]:
    """8f: Rotating yin-yang / solar-lunar crystalline core framed in filigree."""
    frames = []
    for f in range(8):
        ang = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()

        # Ornate outer filigree diamond-ring frame (4 pointed gold/obsidian brackets)
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                dx, dy = px - 16.0, py - 16.0
                r = math.hypot(dx, dy)
                th = math.atan2(dy, dx)
                # Outer filigree ring with 4 cardinal spires
                spire = 1.6 * (abs(math.cos(2.0 * th)) ** 4)
                if 9.2 <= r <= 11.4 + spire:
                    lit = shade_sphere(px, py, 16.0, 16.0, 13.0)
                    is_gold = (dx - dy) >= 0
                    col = ramp_sample(RAMP_GOLD, 0.35 + 0.60 * lit) if is_gold else ramp_sample(RAMP_OBSIDIAN, 0.42 + 0.50 * lit)
                    if r > 11.2:
                        col = ramp_sample(RAMP_GOLD, 0.78) if is_gold else ramp_sample(RAMP_VIOLET, 0.78)
                    cv.set(x, y, col)
                elif r <= 7.8:
                    # Rotating Yin-Yang Solar-Lunar Crystalline Orb
                    ca, sa = math.cos(-ang), math.sin(-ang)
                    rx = dx * ca - dy * sa
                    ry = dx * sa + dy * ca
                    lit = shade_sphere(px, py, 16.0, 16.0, 8.2)
                    # Standard yin-yang partition in rotated coordinates
                    d_top = math.hypot(rx, ry + 3.9)
                    d_bot = math.hypot(rx, ry - 3.9)
                    if d_top < 1.55:
                        is_solar = False
                    elif d_bot < 1.55:
                        is_solar = True
                    elif d_top < 3.9:
                        is_solar = True
                    elif d_bot < 3.9:
                        is_solar = False
                    else:
                        is_solar = rx >= 0.0
                    if is_solar:
                        col = lerp_rgb(ramp_sample(RAMP_GOLD, 0.45 + 0.55 * lit), hx("#ffffff"), 0.22 * lit)
                    else:
                        col = lerp_rgb(ramp_sample(RAMP_OBSIDIAN, 0.22 + 0.50 * lit), ramp_sample(RAMP_VIOLET, 0.62 + 0.30 * lit), 0.55)
                    cv.set(x, y, col)

        cv.outline(hx("#090612"))
        # Twin orbiting sparks (solar gold + lunar violet)
        s1x, s1y = int(round(16 + 10.5 * math.cos(ang))), int(round(16 + 10.5 * math.sin(ang)))
        s2x, s2y = int(round(16 - 10.5 * math.cos(ang))), int(round(16 - 10.5 * math.sin(ang)))
        cv.sparkle(s1x, s1y, hx("#ffe878"), radius=1, intensity=0.85)
        cv.sparkle(s2x, s2y, hx("#c97aff"), radius=1, intensity=0.85)
        frames.append(cv.finalize())
    return frames, 3


# =============================================================================
# PART 2 — 13 EARLY ARTIFACT / RELIC SPRITES UPGRADED TO SMOOTH 6-8f
# (Preserving each item's iconic silhouette & palette, elevated to true 32x32 HD)
# =============================================================================

def gen_shadow_fragment() -> Tuple[List[np.ndarray], int]:
    """6f: Jagged obsidian-violet shadow crystal shard with drifting dark wisps."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Multi-faceted shadow shard polygon
        shard = [(17.5, 4.0), (24.5, 11.2), (22.8, 21.5), (14.5, 27.5), (8.2, 20.8), (7.5, 11.8), (12.8, 6.8)]
        def sh(px: float, py: float) -> RGB:
            lit = shade_sphere(px, py, 15.5, 15.5, 11.5)
            facet = 0.16 if (px - 16.0) * 0.6 + (py - 15.0) * 0.4 < 0 else -0.08
            swirl = 0.15 * math.sin(px * 0.55 - py * 0.45 + ang)
            return ramp_sample(RAMP_VIOLET, 0.22 + 0.52 * lit + facet + swirl)
        cv.fill_polygon(shard, sh)
        # Bright violet fracture core
        cv.draw_line(17.0, 7.0, 14.5, 16.5, ramp_sample(RAMP_VIOLET, 0.85 + 0.15 * pulse), width=0.8)
        cv.draw_line(14.5, 16.5, 19.8, 19.5, ramp_sample(RAMP_VIOLET, 0.75 + 0.2 * pulse), width=0.7)
        cv.draw_line(14.5, 16.5, 11.5, 22.0, ramp_sample(RAMP_VIOLET, 0.68), width=0.65)
        cv.outline(hx("#0b0417"))
        # Floating shadow motes
        for k in range(3):
            a = ang + k * 2.1
            mx = int(round(16 + 11.8 * math.cos(a)))
            my = int(round(15.5 + 10.5 * math.sin(a) - 1.2 * math.sin(ang + k)))
            cv.set(mx, my, ramp_sample(RAMP_VIOLET, 0.72), 220)
        frames.append(cv.finalize())
    return frames, 4


def gen_holy_emblem() -> Tuple[List[np.ndarray], int]:
    """6f: Winged golden sunburst crest emblem with radiant pearl-white core gem."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Winged golden crest
        for sx in (-1, 1):
            wing = [
                (16.0 + sx * 3.0, 11.5), (16.0 + sx * 12.2, 11.0),
                (16.0 + sx * 10.8, 16.2), (16.0 + sx * 12.0, 18.8),
                (16.0 + sx * 8.5, 22.5), (16.0 + sx * 3.0, 21.0),
            ]
            cv.fill_polygon(wing, lambda px, py, s=sx: ramp_sample(RAMP_GOLD, 0.42 + 0.48 * (1.0 - (py - 10.0) / 14.0) + (0.08 if s < 0 else -0.05)))
        # Upper sun crown
        crown = [(16.0, 5.2), (20.8, 10.8), (19.5, 24.0), (16.0, 26.2), (12.5, 24.0), (11.2, 10.8)]
        cv.fill_polygon(crown, lambda px, py: ramp_sample(RAMP_GOLD, 0.48 + 0.45 * shade_sphere(px, py, 16.0, 15.5, 9.5)))
        # Radiant ivory-white central sunburst diamond
        gem = [(16.0, 10.8), (20.2, 15.8), (16.0, 21.0), (11.8, 15.8)]
        cv.fill_polygon(gem, lambda px, py: lerp_rgb(ramp_sample(RAMP_IVORY, 0.78 + 0.22 * pulse), hx("#fff4b8"), 0.35))
        cv.outline(hx("#291704"))
        cv.sparkle(16, 16, hx("#fff7cc"), radius=2, intensity=0.55 + 0.4 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_warden_heart() -> Tuple[List[np.ndarray], int]:
    """8f: Deep-sculk pulsing heart with glowing cyan-teal crystalline chambers."""
    frames = []
    for f in range(8):
        phase = 2.0 * math.pi * f / 8.0
        beat = max(0.0, math.sin(phase)) ** 2
        pulse = 0.5 + 0.5 * math.sin(phase)
        cv = Canvas32()

        def h_sdf(x: float, y: float) -> float:
            nx = (x - 16.0) / 9.8
            ny = (15.5 - y) / 9.8
            ax = abs(nx)
            return ((ax * ax + (ny - 0.42 * math.sqrt(ax + 0.02)) ** 2) - (0.94 + 0.05 * beat)) * 8.0

        def sh(px: float, py: float, d: float) -> RGB:
            lit = shade_sphere(px, py, 16.0, 14.8, 10.5)
            core = max(0.0, 1.0 - math.hypot((px - 16.0) * 1.15, py - 16.2) / 5.4)
            base = ramp_sample(RAMP_SCULK, 0.14 + 0.46 * lit)
            glow = ramp_sample(RAMP_SCULK, 0.72 + 0.28 * beat)
            return lerp_rgb(base, glow, core * (0.72 + 0.28 * beat))

        cv.fill_sdf(h_sdf, sh)
        # Luminous vertical central aorta vein & bright inner heart diamond
        vcol = ramp_sample(RAMP_SCULK, 0.76 + 0.24 * pulse)
        cv.draw_line(16.0, 10.5, 16.0, 23.5, vcol, width=0.8)
        cv.draw_line(11.5, 12.2, 16.0, 15.8, ramp_sample(RAMP_SCULK, 0.62 + 0.25 * pulse), width=0.65)
        cv.draw_line(20.5, 12.2, 16.0, 15.8, ramp_sample(RAMP_SCULK, 0.56 + 0.25 * pulse), width=0.65)
        # Soft deep sculk shading on lower outer curves
        cv.draw_line(10.0, 18.0, 15.0, 24.5, hx("#06202e"), width=0.6)
        cv.draw_line(22.0, 18.0, 17.0, 24.5, hx("#06202e"), width=0.6)
        cv.outline(hx("#030e14"))
        cv.sparkle(16, 16, hx("#9efcf5"), radius=2, intensity=0.55 + 0.45 * pulse)
        frames.append(cv.finalize())
    return frames, 3


def gen_golden_gospel() -> Tuple[List[np.ndarray], int]:
    """6f: Ornate gold-bound illuminated scripture tome with glowing cross-sigil."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Book cover (golden leather with ivory parchment pages & gilded corners)
        cover = [(7.5, 4.5), (24.5, 4.5), (24.5, 27.5), (7.5, 27.5)]
        cv.fill_polygon(cover, lambda px, py: ramp_sample(RAMP_GOLD, 0.38 + 0.46 * (1.0 - (px - 7.5) / 22.0) + 0.14 * (1.0 - (py - 4.5) / 24.0)))
        # Inner ivory illuminated panel
        panel = [(10.5, 7.5), (22.0, 7.5), (22.0, 24.5), (10.5, 24.5)]
        cv.fill_polygon(panel, lambda px, py: ramp_sample(RAMP_IVORY, 0.72 + 0.24 * (1.0 - (py - 7.5) / 18.0)))
        # Spine ribs on left
        for ry in (8, 13, 18, 23):
            cv.draw_line(7.5, ry, 10.0, ry, ramp_sample(RAMP_GOLD, 0.22), width=0.65)
        # Radiant golden cross emblem in center
        c_col = ramp_sample(RAMP_GOLD, 0.65 + 0.35 * pulse)
        cv.draw_line(16.2, 10.0, 16.2, 22.0, c_col, width=1.15)
        cv.draw_line(12.2, 14.5, 20.2, 14.5, c_col, width=1.15)
        # Corner filigree clasps
        for cx, cy in [(8, 5), (23, 5), (8, 26), (23, 26)]:
            cv.set(cx, cy, hx("#fff4b8"))
        cv.outline(hx("#2b1905"))
        cv.sparkle(16, 14, hx("#fff6bd"), radius=2, intensity=0.5 + 0.45 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_the_isolation() -> Tuple[List[np.ndarray], int]:
    """6f: Tall obsidian-violet sealed monolith/grimoire tablet with floating runic diamond."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        bob = 0.8 * math.sin(ang)
        cv = Canvas32()
        # Stepped obsidian monolith slab
        slab = [(9.0, 4.5), (23.0, 4.5), (24.0, 27.5), (8.0, 27.5)]
        cv.fill_polygon(slab, lambda px, py: ramp_sample(RAMP_OBSIDIAN, 0.24 + 0.44 * (1.0 - (px - 8.0) / 18.0) + 0.14 * (1.0 - py / 30.0)))
        # Violet recessed door/sanctum frame
        inner = [(11.5, 7.5), (20.5, 7.5), (21.0, 24.5), (11.0, 24.5)]
        cv.fill_polygon(inner, lambda px, py: ramp_sample(RAMP_VIOLET, 0.16 + 0.28 * (1.0 - abs(px - 16.0) / 6.0)))
        # Vertical amethyst border trim
        cv.draw_line(11.0, 7.5, 11.0, 24.5, ramp_sample(RAMP_VIOLET, 0.55 + 0.25 * pulse), width=0.65)
        cv.draw_line(21.0, 7.5, 21.0, 24.5, ramp_sample(RAMP_VIOLET, 0.48 + 0.25 * pulse), width=0.65)
        # Floating hovering diamond eye seal near upper-center
        cy = 12.8 + bob
        dia = [(16.0, cy - 4.0), (20.0, cy), (16.0, cy + 4.0), (12.0, cy)]
        cv.fill_polygon(dia, lambda px, py: ramp_sample(RAMP_VIOLET, 0.45 + 0.48 * shade_sphere(px, py, 16.0, cy, 4.5)))
        cv.set(16, int(round(cy)), hx("#f3d1ff"))
        # Lower rune bar
        cv.draw_line(13.5, 21.2, 18.5, 21.2, ramp_sample(RAMP_VIOLET, 0.65 + 0.3 * pulse), width=0.7)
        cv.outline(hx("#0a0314"))
        cv.sparkle(16, int(round(cy)), hx("#d485ff"), radius=1, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_duality_codex() -> Tuple[List[np.ndarray], int]:
    """8f: Half-ivory half-obsidian tome split cleanly down the spine with eclipse crescent seal."""
    frames = []
    for f in range(8):
        ang = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Left Ivory half & Right Obsidian half
        left_h = [(6.5, 4.5), (16.0, 4.5), (16.0, 27.5), (6.5, 27.5)]
        right_h = [(16.0, 4.5), (25.5, 4.5), (25.5, 27.5), (16.0, 27.5)]
        cv.fill_polygon(left_h, lambda px, py: ramp_sample(RAMP_IVORY, 0.55 + 0.42 * (1.0 - (py - 4.5) / 24.0)))
        cv.fill_polygon(right_h, lambda px, py: ramp_sample(RAMP_OBSIDIAN, 0.18 + 0.36 * (1.0 - (py - 4.5) / 24.0)))
        # Contrasting inner borders
        cv.draw_line(8.2, 6.5, 14.8, 6.5, ramp_sample(RAMP_GOLD, 0.65), width=0.6)
        cv.draw_line(8.2, 25.5, 14.8, 25.5, ramp_sample(RAMP_GOLD, 0.55), width=0.6)
        cv.draw_line(17.2, 6.5, 23.8, 6.5, ramp_sample(RAMP_VIOLET, 0.65), width=0.6)
        cv.draw_line(17.2, 25.5, 23.8, 25.5, ramp_sample(RAMP_VIOLET, 0.55), width=0.6)
        # Center spine seam
        cv.draw_line(16.0, 4.8, 16.0, 27.2, hx("#4a4060"), width=0.65)
        # Contrasting Eclipse orb across the spine (dark semicircle on ivory left, golden semicircle on dark right!)
        for y in range(10, 23):
            for x in range(10, 23):
                d = math.hypot(x + 0.5 - 16.0, y + 0.5 - 16.0)
                if d <= 4.6:
                    if x < 16:
                        cv.set(x, y, ramp_sample(RAMP_OBSIDIAN, 0.18 + 0.45 * (d / 4.6)))
                    else:
                        cv.set(x, y, ramp_sample(RAMP_GOLD, 0.62 + 0.36 * pulse))
        cv.outline(hx("#0c0a14"))
        # Alternating top/bottom spine glimmer
        sy = int(round(16.0 + 7.5 * math.sin(ang)))
        cv.sparkle(16, sy, hx("#ffe885") if math.sin(ang) < 0 else hx("#c782ff"), radius=1, intensity=0.8)
        frames.append(cv.finalize())
    return frames, 3


def gen_eclipse_fragment() -> Tuple[List[np.ndarray], int]:
    """6f: Jagged dual-tone solar-gold & midnight-slate shard with bright eclipse core fissure."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Sharp, heroic crystalline fragment silhouette (NOT a flat square!)
        poly = [(18.5, 3.8), (26.5, 10.5), (24.5, 22.8), (14.0, 28.2), (6.0, 21.5), (7.2, 10.0), (13.0, 5.8)]
        def sh(px: float, py: float) -> RGB:
            lit = shade_sphere(px, py, 16.0, 16.0, 11.5)
            # Crisp diagonal solar-gold / midnight-slate split
            split = (px - 16.0) * 0.72 + (py - 16.0) * 0.68
            if abs(split) < 1.35:
                return ramp_sample(RAMP_GOLD, 0.78 + 0.22 * pulse)
            elif split > 0:
                return ramp_sample(RAMP_GOLD, 0.38 + 0.55 * lit)
            else:
                return ramp_sample(RAMP_OBSIDIAN, 0.26 + 0.55 * lit)
        cv.fill_polygon(poly, sh)
        # Radiant eclipse core orb nestled in the fracture
        for y in range(12, 21):
            for x in range(12, 21):
                d = math.hypot(x + 0.5 - 16.0, y + 0.5 - 16.0)
                if d <= 3.1:
                    c = hx("#180d29") if d < 1.55 else lerp_rgb(hx("#ffcf40"), hx("#ffffff"), 0.45 + 0.4 * pulse)
                    cv.set(x, y, c)
        cv.outline(hx("#0b0814"))
        cv.sparkle(16, 16, hx("#ffe885"), radius=2, intensity=0.55 + 0.4 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_saint_halo() -> Tuple[List[np.ndarray], int]:
    """8f: Luminous golden crown halo ring with subtle feathered angelic rays & pearl shimmer."""
    frames = []
    for f in range(8):
        ang = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Subtle inner feathered angelic chevron glow
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                dx, dy = px - 16.0, py - 16.0
                r = math.hypot(dx, dy)
                th = math.atan2(dy, dx)
                # Crown spikes at cardinal points
                spike = 1.65 * (abs(math.cos(2.0 * th)) ** 5)
                if 7.2 <= r <= 10.8 + spike:
                    lit = shade_sphere(px, py, 16.0, 16.0, 12.0)
                    shimmer = 0.16 * math.sin(th * 3.0 - ang)
                    col = ramp_sample(RAMP_GOLD, 0.45 + 0.50 * lit + shimmer)
                    if abs(r - 8.8) < 0.85:
                        col = lerp_rgb(col, hx("#fffce0"), 0.55 + 0.3 * pulse)
                    cv.set(x, y, col)
        # Delicate lower pearl teardrop jewel
        tear = [(16.0, 18.5), (19.0, 23.0), (16.0, 26.8), (13.0, 23.0)]
        cv.fill_polygon(tear, lambda px, py: ramp_sample(RAMP_IVORY, 0.55 + 0.45 * shade_sphere(px, py, 16.0, 22.8, 3.8)))
        cv.outline(hx("#2b1904"))
        # Traveling halo starlight
        sx = int(round(16.0 + 9.0 * math.cos(ang)))
        sy = int(round(16.0 + 9.0 * math.sin(ang)))
        cv.sparkle(sx, sy, hx("#fff9cc"), radius=2, intensity=0.85)
        frames.append(cv.finalize())
    return frames, 3


def gen_darkness_core() -> Tuple[List[np.ndarray], int]:
    """8f: Swirling black-hole void core ringed by jagged amethyst-violet energy arcs."""
    frames = []
    for f in range(8):
        ang = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                dx, dy = px - 16.0, py - 16.0
                r = math.hypot(dx, dy)
                th = math.atan2(dy, dx)
                swirl_th = th + 0.35 * r - ang
                outer_r = 10.8 + 1.5 * math.sin(th * 6.0 - ang)
                if r <= outer_r:
                    if r < 4.3:
                        # Deep abyssal black-hole singularity
                        cv.set(x, y, lerp_rgb(hx("#05010a"), hx("#280a4a"), (r / 4.3) ** 2.2))
                    else:
                        arm = 0.5 + 0.5 * math.sin(swirl_th * 3.0)
                        rim = max(0.0, 1.0 - abs(r - 6.0) / 3.2)
                        col = ramp_sample(RAMP_VIOLET, 0.20 + 0.52 * arm + 0.25 * rim)
                        cv.set(x, y, col)
        cv.outline(hx("#080212"))
        # Orbiting dark-amethyst arc sparks
        for k in range(2):
            a = ang + k * math.pi
            cv.sparkle(int(round(16 + 7.5 * math.cos(a))), int(round(16 + 7.5 * math.sin(a))), hx("#d88aff"), radius=1, intensity=0.8)
        frames.append(cv.finalize())
    return frames, 3


def gen_nether_soul() -> Tuple[List[np.ndarray], int]:
    """6f: Sculpted blazing crimson-amber triple-licked soul flame rising from a charred ember brazier."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        sway = 1.2 * math.sin(ang)
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()

        # Blazing sculpted 3-tongue soul flame polygons
        outer_flame = [
            (16.0 + sway, 3.2),
            (19.5 + sway * 0.5, 9.5),
            (23.8, 8.2 + 0.8 * math.cos(ang)),
            (24.5, 16.5),
            (21.8, 22.8),
            (16.0, 24.5),
            (10.2, 22.8),
            (7.5, 16.5),
            (8.2, 9.2 - 0.8 * math.cos(ang)),
            (12.2 + sway * 0.4, 10.5),
        ]
        def flame_sh(px: float, py: float) -> RGB:
            t = max(0.0, min(1.0, (py - 3.0) / 21.0))
            core = max(0.0, 1.0 - math.hypot((px - 16.0) * 1.1, py - 17.5) / 7.5)
            col = ramp_sample(RAMP_FIRE, 0.25 + 0.55 * t + 0.35 * core)
            if core > 0.48:
                col = lerp_rgb(col, hx("#fff9c7"), (core - 0.48) * 1.7)
            return col
        cv.fill_polygon(outer_flame, flame_sh)

        # Bright inner golden-white flame core tongue
        inner_flame = [
            (16.0 + sway * 0.4, 10.5),
            (19.5, 16.5),
            (18.5, 21.8),
            (16.0, 23.0),
            (13.5, 21.8),
            (12.5, 16.5),
        ]
        cv.fill_polygon(inner_flame, lambda px, py: lerp_rgb(
            ramp_sample(RAMP_FIRE, 0.72 + 0.28 * pulse),
            hx("#fffbe0"),
            max(0.0, 1.0 - math.hypot(px - 16.0, py - 18.0) / 5.0) * 0.85,
        ))

        # Charred nether-obsidian brazier cradle clearly beneath the flame
        base = [(9.2, 22.2), (22.8, 22.2), (20.2, 27.2), (16.0, 28.8), (11.8, 27.2)]
        cv.fill_polygon(base, lambda px, py: ramp_sample(RAMP_CRIMSON, 0.16 + 0.34 * (1.0 - (py - 22.0) / 7.0)))
        cv.draw_line(11.0, 23.2, 21.0, 23.2, ramp_sample(RAMP_FIRE, 0.55 + 0.3 * pulse), width=0.6)

        cv.outline(hx("#240504"))
        # Rising embers
        ey1 = int(round(7.5 - 3.5 * ((f / 6.0) % 1.0)))
        ey2 = int(round(9.0 - 4.0 * (((f + 3) / 6.0) % 1.0)))
        cv.set(11, max(2, ey1), hx("#ffd859"))
        cv.set(22, max(2, ey2), hx("#ff9436"))
        frames.append(cv.finalize())
    return frames, 4


def gen_dragon_essence() -> Tuple[List[np.ndarray], int]:
    """6f: Faceted Ender-violet crystalline teardrop gem with radiant magenta core gleam."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()
        # Faceted crystal teardrop
        top_l = [(16.0, 4.0), (16.0, 16.0), (8.2, 13.5), (10.5, 6.8)]
        top_r = [(16.0, 4.0), (21.5, 6.8), (23.8, 13.5), (16.0, 16.0)]
        mid_l = [(8.2, 13.5), (16.0, 16.0), (16.0, 22.0), (9.5, 20.8)]
        mid_r = [(16.0, 16.0), (23.8, 13.5), (22.5, 20.8), (16.0, 22.0)]
        bot = [(9.5, 20.8), (16.0, 22.0), (22.5, 20.8), (16.0, 28.5)]

        cv.fill_polygon(top_l, lambda px, py: ramp_sample(RAMP_ENDER, 0.72 + 0.25 * (1.0 - (py - 4.0) / 12.0)))
        cv.fill_polygon(top_r, lambda px, py: ramp_sample(RAMP_ENDER, 0.55 + 0.25 * pulse))
        cv.fill_polygon(mid_l, lambda px, py: ramp_sample(RAMP_ENDER, 0.45 + 0.20 * (1.0 - (py - 13.0) / 9.0)))
        cv.fill_polygon(mid_r, lambda px, py: ramp_sample(RAMP_ENDER, 0.30 + 0.20 * pulse))
        cv.fill_polygon(bot, lambda px, py: ramp_sample(RAMP_ENDER, 0.18 + 0.22 * (1.0 - (py - 20.0) / 9.0)))

        # Bright pearl-magenta specular highlight on upper-left crown facet
        cv.draw_line(11.5, 8.2, 15.2, 5.8, hx("#fae3ff"), width=0.85)
        cv.draw_line(16.0, 5.2, 16.0, 26.5, hx("#df8cff"), width=0.55)
        cv.outline(hx("#140421"))
        cv.sparkle(13, 9, hx("#ffe3ff"), radius=2, intensity=0.6 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_duality_fragment() -> Tuple[List[np.ndarray], int]:
    """6f: Jagged twin-shard solar-gold & void-obsidian crystalline fragments orbiting a bright twin-spark."""
    frames = []
    for f in range(6):
        ang = 2.0 * math.pi * f / 6.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        drift = 0.75 * math.sin(ang)
        cv = Canvas32()

        # Upper-right jagged golden solar crystal shard
        gold_shard = [
            (17.5, 3.8 - drift * 0.6), (26.5, 8.2), (27.8, 17.2),
            (22.2, 22.0), (19.5, 16.5), (20.8, 11.2), (14.5, 8.5),
        ]
        cv.fill_polygon(gold_shard, lambda px, py: ramp_sample(RAMP_GOLD, 0.36 + 0.58 * shade_sphere(px, py, 21.0, 12.0, 10.0)))
        cv.draw_line(17.8, 4.8, 25.2, 9.0, hx("#fff5b8"), width=0.6)

        # Lower-left jagged obsidian-violet lunar crystal shard (clear fractured diagonal gap between shards!)
        void_shard = [
            (4.5, 14.5), (10.5, 10.2), (12.8, 15.8), (11.5, 20.8),
            (17.8, 23.2), (14.5, 28.2 + drift * 0.6), (6.0, 23.5),
        ]
        cv.fill_polygon(void_shard, lambda px, py: lerp_rgb(
            ramp_sample(RAMP_OBSIDIAN, 0.25 + 0.52 * shade_sphere(px, py, 10.5, 19.5, 10.0)),
            ramp_sample(RAMP_VIOLET, 0.55 + 0.35 * pulse),
            0.48,
        ))
        cv.draw_line(5.8, 15.0, 10.2, 11.5, hx("#d68fff"), width=0.6)

        # Floating brilliant diamond duality spark suspended in the fracture between the shards
        spark_dia = [(16.0, 12.2), (19.2, 16.0), (16.0, 19.8), (12.8, 16.0)]
        cv.fill_polygon(spark_dia, lambda px, py: lerp_rgb(
            ramp_sample(RAMP_GOLD, 0.75 + 0.25 * pulse) if px >= 16.0 else ramp_sample(RAMP_VIOLET, 0.75 + 0.25 * pulse),
            (255, 255, 255),
            max(0.0, 1.0 - math.hypot(px - 16.0, py - 16.0) / 3.8) * 0.85,
        ))

        cv.outline(hx("#110a17"))
        cv.sparkle(16, 16, hx("#fff4b8"), radius=2, intensity=0.65 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 4


def gen_celestial_core() -> Tuple[List[np.ndarray], int]:
    """8f: Radiant 8-pointed solar-gold star medallion with dramatic sculpted rays & blazing white heart."""
    frames = []
    for f in range(8):
        ang = 2.0 * math.pi * f / 8.0
        pulse = 0.5 + 0.5 * math.sin(ang)
        cv = Canvas32()

        # 8 crisp pointed sun-rays extending to r=13.5 (cardinal) and r=11.5 (diagonal), deep valleys at r=7.5
        for k in range(8):
            a = k * math.pi / 4.0
            tip_r = 13.6 if k % 2 == 0 else 11.2
            base_r = 7.4
            half_w = 0.23 if k % 2 == 0 else 0.20
            pts = [
                (16.0 + base_r * math.cos(a - half_w), 16.0 + base_r * math.sin(a - half_w)),
                (16.0 + tip_r * math.cos(a), 16.0 + tip_r * math.sin(a)),
                (16.0 + base_r * math.cos(a + half_w), 16.0 + base_r * math.sin(a + half_w)),
                (16.0, 16.0),
            ]
            cv.fill_polygon(pts, lambda px, py, kk=k: ramp_sample(
                RAMP_GOLD,
                0.35 + 0.58 * (1.0 - math.hypot(px - 16.0, py - 16.0) / 14.5) + (0.12 if kk in (4, 5, 6) else -0.04),
            ))

        # Sculpted golden solar ring + recessed amber halo groove + blazing ivory-white star heart
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                dx, dy = px - 16.0, py - 16.0
                r = math.hypot(dx, dy)
                th = math.atan2(dy, dx)
                if r <= 8.2:
                    lit = shade_sphere(px, py, 16.0, 16.0, 8.8)
                    if r < 4.2:
                        t = 1.0 - r / 4.2
                        cv.set(x, y, lerp_rgb(ramp_sample(RAMP_GOLD, 0.78 + 0.22 * pulse), (255, 255, 255), t * 0.9))
                    elif r < 5.6:
                        # Deep sculpted amber ring recess for strong contrast!
                        cv.set(x, y, ramp_sample(RAMP_GOLD, 0.22 + 0.25 * lit))
                    else:
                        shimmer = 0.16 * math.sin(th * 4.0 - ang)
                        cv.set(x, y, ramp_sample(RAMP_GOLD, 0.52 + 0.38 * lit + shimmer))

        cv.outline(hx("#2e1804"))
        # Rotating solar flare sparkle jumping around the 4 cardinal star points
        k = f % 4
        a = k * math.pi * 0.5
        cv.sparkle(int(round(16 + 12.6 * math.cos(a))), int(round(16 + 12.6 * math.sin(a))), hx("#fff7b8"), radius=1, intensity=0.9)
        cv.sparkle(16, 16, hx("#ffffff"), radius=2, intensity=0.55 + 0.35 * pulse)
        frames.append(cv.finalize())
    return frames, 3


# =============================================================================
# Registry & Contact Sheet Renderer
# =============================================================================

PIPELINE_ITEMS = [
    ("sovereign_echo_heart", gen_sovereign_echo_heart),
    ("sovereign_scale", gen_sovereign_scale),
    ("sovereign_resonance_relic", gen_sovereign_resonance_relic),
    ("warden_dragon_trophy", gen_warden_dragon_trophy),
    ("abyssal_ingot", gen_abyssal_ingot),
    ("astral_prism", gen_astral_prism),
    ("eclipse_whetstone", gen_eclipse_whetstone),
    ("duality_catalyst", gen_duality_catalyst),
]

UPGRADED_RELICS = [
    ("shadow_fragment", gen_shadow_fragment),
    ("holy_emblem", gen_holy_emblem),
    ("warden_heart", gen_warden_heart),
    ("golden_gospel", gen_golden_gospel),
    ("the_isolation", gen_the_isolation),
    ("duality_codex", gen_duality_codex),
    ("eclipse_fragment", gen_eclipse_fragment),
    ("saint_halo", gen_saint_halo),
    ("darkness_core", gen_darkness_core),
    ("nether_soul", gen_nether_soul),
    ("dragon_essence", gen_dragon_essence),
    ("duality_fragment", gen_duality_fragment),
    ("celestial_core", gen_celestial_core),
]


def render_contact_sheet(entries: List[Tuple[str, List[np.ndarray]]], out_path: Path) -> None:
    """Render zoomed 4x contact sheet on #161820 showing Frame 0 and Mid-Frame side-by-side."""
    cols = 4
    rows = math.ceil(len(entries) / cols)
    cell_w, cell_h = 300, 174
    sheet = Image.new("RGB", (cols * cell_w + 16, rows * cell_h + 44), (22, 24, 32))
    dr = ImageDraw.Draw(sheet)
    dr.text((16, 12), f"DUALITY v3.0.0 — 8 NEW ITEMS + 13 UPGRADED RELICS (4x NEAREST | F0 vs MID)", fill=(235, 240, 250))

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
    generated: List[Tuple[str, List[np.ndarray]]] = []
    for name, fn in PIPELINE_ITEMS + UPGRADED_RELICS:
        frames, frametime = fn()
        write_strip(name, frames, frametime=frametime, interpolate=True)
        generated.append((name, frames))
        print(f"  wrote {name}.png (32x{32*len(frames)}, {len(frames)}f, ft={frametime}, interpolate=true)")
    render_contact_sheet(generated, SCRATCH_DIR / "v3_items_relics_sheet.png")


if __name__ == "__main__":
    main()
