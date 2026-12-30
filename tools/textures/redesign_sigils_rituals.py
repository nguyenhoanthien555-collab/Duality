#!/usr/bin/env python3
"""Redesign all 9 Sigil and 9 Ritual animated 32x192 (6-frame) icons.

Sigils  -> sleek carved elemental crest badges (diamond/octagonal bevelled tablet + glowing rune core).
Rituals -> grand multi-ringed astrolabe seals (concentric gilded/elemental rings + star geometry + orbiting nodes).

Does NOT touch dawnblade_sigil.png.
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Dict, Tuple

from PIL import Image, ImageDraw, ImageFilter

REPO = Path(__file__).resolve().parents[2]
ITEM_TEX_DIR = REPO / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "item"

# (item_slug, primary_rgb, bright_rgb, core_rgb, dark_rgb, star_points, skip)
SPECS: Dict[str, Tuple[Tuple[int, int, int], Tuple[int, int, int], Tuple[int, int, int], Tuple[int, int, int], int, int]] = {
    "infernal": ((214, 62, 20), (255, 166, 52), (255, 244, 186), (52, 16, 12), 7, 3),
    "tidal":    ((24, 118, 224), (104, 214, 255), (232, 252, 255), (14, 34, 68), 6, 2),
    "verdant":  ((44, 168, 72), (148, 236, 108), (240, 255, 212), (20, 48, 24), 5, 2),
    "storm":    ((214, 184, 32), (255, 242, 124), (255, 255, 242), (32, 30, 48), 5, 2),
    "frost":    ((78, 184, 236), (192, 240, 255), (255, 255, 255), (24, 42, 72), 6, 2),
    "seismic":  ((154, 104, 52), (222, 174, 106), (255, 236, 192), (48, 32, 20), 4, 1),
    "tempest":  ((74, 198, 186), (182, 248, 240), (255, 255, 255), (26, 54, 56), 3, 1),
    "solar":    ((224, 182, 48), (255, 236, 134), (255, 255, 246), (76, 58, 24), 8, 3),
    "abyssal":  ((118, 46, 204), (194, 122, 255), (244, 218, 255), (26, 12, 42), 9, 4),
}


def mix(c1, c2, t: float, alpha: int = 255):
    t = max(0.0, min(1.0, t))
    return (
        int(c1[0] + (c2[0] - c1[0]) * t),
        int(c1[1] + (c2[1] - c1[1]) * t),
        int(c1[2] + (c2[2] - c1[2]) * t),
        alpha,
    )


def draw_sigil_frame(slug: str, frame: int, n_frames: int = 6) -> Image.Image:
    prim, bright, core, dark, pts, skip = SPECS[slug]
    S = 128
    cx, cy = S / 2.0, S / 2.0
    ph = (frame / n_frames) * math.tau
    pulse = 0.5 + 0.5 * math.sin(ph)

    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    # Soft elemental glow backdrop
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gr = 38 + 6 * pulse
    gd.ellipse((cx - gr, cy - gr, cx + gr, cy + gr), fill=(*bright, int(68 + 42 * pulse)))
    img = Image.alpha_composite(img, glow.filter(ImageFilter.GaussianBlur(10)))
    d = ImageDraw.Draw(img)

    # Ornate chamfered octagonal crest tablet
    def octagon(rad, rot=math.pi / 8.0):
        return [(cx + math.cos(rot + i * math.tau / 8) * rad, cy + math.sin(rot + i * math.tau / 8) * rad) for i in range(8)]

    outer = octagon(49)
    mid = octagon(42)
    inner = octagon(34)
    d.polygon(outer, fill=mix(dark, prim, 0.30), outline=(*dark, 255))
    d.line(outer + [outer[0]], fill=(*dark, 255), width=4)
    d.polygon(mid, fill=mix(dark, prim, 0.65), outline=mix(bright, core, 0.35))
    d.line(mid + [mid[0]], fill=mix(prim, bright, 0.8), width=3)
    d.polygon(inner, fill=(*dark, 240))

    # Top-left metallic highlight edge
    for i in (4, 5, 6):
        d.line([outer[i], outer[(i + 1) % 8]], fill=mix(bright, core, 0.45), width=3)

    # Inscribed elemental star glyph
    r_star = 24 + 1.5 * pulse
    rot = -math.pi / 2.0 + math.sin(ph) * 0.08
    if pts >= 5:
        for i in range(pts):
            a0 = rot + (i / pts) * math.tau
            a1 = rot + (((i + skip) % pts) / pts) * math.tau
            d.line([(cx + math.cos(a0) * r_star, cy + math.sin(a0) * r_star),
                    (cx + math.cos(a1) * r_star, cy + math.sin(a1) * r_star)],
                   fill=mix(bright, core, 0.4 + 0.4 * pulse), width=4)
    else:
        poly = [(cx + math.cos(rot + i * math.tau / max(3, pts * 2)) * (r_star if i % 2 == 0 else r_star * 0.52),
                 cy + math.sin(rot + i * math.tau / max(3, pts * 2)) * (r_star if i % 2 == 0 else r_star * 0.52))
                for i in range(max(6, pts * 2))]
        d.polygon(poly, outline=mix(bright, core, 0.55), width=4)

    # Corner studs on crest
    for i in range(4):
        a = math.pi / 4.0 + i * math.pi / 2.0
        sx, sy = cx + math.cos(a) * 44, cy + math.sin(a) * 44
        d.ellipse((sx - 3.5, sy - 3.5, sx + 3.5, sy + 3.5), fill=mix(bright, core, 0.5 + 0.4 * pulse))

    # Central glowing rune gem
    rc = 9.5 + 1.8 * pulse
    d.polygon([(cx, cy - rc), (cx + rc, cy), (cx, cy + rc), (cx - rc, cy)],
              fill=mix(prim, bright, 0.65), outline=(*core, 255))
    d.ellipse((cx - 4.2, cy - 4.2, cx + 4.2, cy + 4.2), fill=(*core, 255))

    return img.resize((32, 32), Image.LANCZOS)


def draw_ritual_frame(slug: str, frame: int, n_frames: int = 6) -> Image.Image:
    prim, bright, core, dark, pts, skip = SPECS[slug]
    S = 128
    cx, cy = S / 2.0, S / 2.0
    ph = (frame / n_frames) * math.tau
    pulse = 0.5 + 0.5 * math.sin(ph)

    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    # Rich radiant astrolabe aura
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((10, 10, 118, 118), fill=(*prim, int(72 + 34 * pulse)))
    gd.ellipse((24, 24, 104, 104), fill=(*bright, int(80 + 48 * pulse)))
    img = Image.alpha_composite(img, glow.filter(ImageFilter.GaussianBlur(9)))
    d = ImageDraw.Draw(img)

    # Outer gilded astrolabe ring + 12 engraved tick marks
    d.ellipse((8, 8, 120, 120), outline=(*dark, 255), width=8)
    d.ellipse((10, 10, 118, 118), outline=mix(prim, bright, 0.72), width=5)
    d.ellipse((18, 18, 110, 110), outline=mix(bright, core, 0.38), width=3)

    for i in range(12):
        a = ph * 0.25 + (i / 12.0) * math.tau
        r0 = 46 if i % 3 == 0 else 49
        r1 = 56
        d.line([(cx + math.cos(a) * r0, cy + math.sin(a) * r0),
                (cx + math.cos(a) * r1, cy + math.sin(a) * r1)],
               fill=mix(bright, core, 0.65 if i % 3 == 0 else 0.3), width=3 if i % 3 == 0 else 2)

    # Dark inner sanctum backing for ultra crisp geometric contrast
    d.ellipse((23, 23, 105, 105), fill=(*dark, 235), outline=mix(prim, bright, 0.5), width=2)

    # Counter-rotating inner orbital ring
    d.ellipse((29, 29, 99, 99), outline=mix(bright, core, 0.45), width=3)

    # Grand interlocking elemental star polygon
    r_star = 34
    rot1 = ph * 0.5 - math.pi / 2.0
    rot2 = -ph * 0.5 + math.pi / max(3, pts) - math.pi / 2.0
    n_p = max(5, pts)
    sk = max(2, min(n_p - 2, skip))
    for i in range(n_p):
        a0 = rot1 + (i / n_p) * math.tau
        a1 = rot1 + (((i + sk) % n_p) / n_p) * math.tau
        d.line([(cx + math.cos(a0) * r_star, cy + math.sin(a0) * r_star),
                (cx + math.cos(a1) * r_star, cy + math.sin(a1) * r_star)],
               fill=mix(prim, bright, 0.85), width=4)
    # Secondary counter-ring diamond/hex filigree
    poly2 = [(cx + math.cos(rot2 + (i / 6.0) * math.tau) * 24,
              cy + math.sin(rot2 + (i / 6.0) * math.tau) * 24) for i in range(6)]
    d.polygon(poly2, outline=mix(bright, core, 0.6 + 0.3 * pulse), width=3)

    # 4 orbiting luminous sanctuary nodes on outer ring
    for i in range(4):
        a = ph + i * math.pi / 2.0
        nx, ny = cx + math.cos(a) * 52, cy + math.sin(a) * 52
        d.ellipse((nx - 5, ny - 5, nx + 5, ny + 5), fill=mix(bright, core, 0.65), outline=(*dark, 255))
        d.ellipse((nx - 2.5, ny - 2.5, nx + 2.5, ny + 2.5), fill=(*core, 255))

    # Radiant solar/ritual nexus core
    rc = 11.5 + 2.2 * pulse
    d.ellipse((cx - rc, cy - rc, cx + rc, cy + rc), fill=mix(prim, bright, 0.75), outline=(*core, 255), width=2)
    d.ellipse((cx - 6, cy - 6, cx + 6, cy + 6), fill=(*core, 255))

    return img.resize((32, 32), Image.LANCZOS)


def main() -> None:
    for slug in SPECS:
        for kind, fn, frametime in (("sigil", draw_sigil_frame, 4), ("ritual", draw_ritual_frame, 3)):
            strip = Image.new("RGBA", (32, 32 * 6), (0, 0, 0, 0))
            for f in range(6):
                strip.paste(fn(slug, f, 6), (0, f * 32))
            out = ITEM_TEX_DIR / f"{slug}_{kind}.png"
            strip.save(out, optimize=True)
            mcmeta = ITEM_TEX_DIR / f"{slug}_{kind}.png.mcmeta"
            mcmeta.write_text(json.dumps({
                "animation": {
                    "frametime": frametime,
                    "interpolate": True,
                    "frames": [0, 1, 2, 3, 4, 5],
                }
            }, indent=2) + "\n", encoding="utf-8")
            print(f"wrote animated {kind}: {out.name} ({strip.size})")


if __name__ == "__main__":
    main()
