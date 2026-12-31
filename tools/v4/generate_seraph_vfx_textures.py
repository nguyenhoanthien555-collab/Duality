#!/usr/bin/env python3
"""Generate 6 high-resolution supersampled (2x -> Lanczos) AAA angelic VFX textures
for Dawn Seraph (Solariel) — inspired by Elden Ring (Miquella), FFXIV (Innocence),
and ULTRAKILL (Gabriel).

Outputs RGBA PNGs to:
  src/main/resources/assets/duality/textures/vfx/
    - seraph_mandala.png    (512x512)
    - seraph_halo_seal.png  (512x512)
    - seraph_beam.png       (256x512, V-seamless)
    - seraph_slash.png      (512x256)
    - seraph_feather.png    (256x256)
    - seraph_starflare.png  (256x256)

Also renders a dark-background contact sheet for visual self-audit.
All textures store pure white/ivory luminance with crisp anti-aliased alpha so
vertex colors tint cleanly into champagne gold, pale sky-cyan, or sapphire ink.
"""
from __future__ import annotations

import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
OUT_DIR = ROOT / "src" / "main" / "resources" / "assets" / "duality" / "textures" / "vfx"
SHEET_PATH = Path(r"C:\Users\Hoan Thien\.gemini\antigravity-cli\brain\71d8aeb9-ad5c-4c75-b880-8ef4465b1632\scratch\seraph_vfx_tex_sheet.png")


def _aa_canvas(size_w: int, size_h: int) -> tuple[Image.Image, ImageDraw.ImageDraw, int, int]:
    sw, sh = size_w * 2, size_h * 2
    img = Image.new("L", (sw, sh), 0)
    return img, ImageDraw.Draw(img), sw, sh


def _finalize_rgba(lum_2x: Image.Image, target_w: int, target_h: int,
                   bloom_radius: float = 4.0, bloom_strength: float = 0.42,
                   tint: tuple[float, float, float] = (1.0, 1.0, 1.0)) -> Image.Image:
    base = lum_2x.resize((target_w, target_h), Image.Resampling.LANCZOS)
    arr = np.asarray(base, dtype=np.float32) / 255.0
    if bloom_radius > 0.0 and bloom_strength > 0.0:
        bl = np.asarray(base.filter(ImageFilter.GaussianBlur(bloom_radius)), dtype=np.float32) / 255.0
        bl2 = np.asarray(base.filter(ImageFilter.GaussianBlur(bloom_radius * 2.4)), dtype=np.float32) / 255.0
        alpha = np.clip(arr + bl * bloom_strength + bl2 * (bloom_strength * 0.42), 0.0, 1.0)
        # RGB stays razor-bright near lines, gently softer in outer halo
        rgb_lum = np.clip(0.82 + 0.18 * arr + 0.12 * bl, 0.0, 1.0)
    else:
        alpha = arr
        rgb_lum = np.clip(0.88 + 0.12 * arr, 0.0, 1.0)

    rgba = np.zeros((target_h, target_w, 4), dtype=np.uint8)
    rgba[..., 0] = np.clip(rgb_lum * tint[0] * 255.0, 0, 255).astype(np.uint8)
    rgba[..., 1] = np.clip(rgb_lum * tint[1] * 255.0, 0, 255).astype(np.uint8)
    rgba[..., 2] = np.clip(rgb_lum * tint[2] * 255.0, 0, 255).astype(np.uint8)
    rgba[..., 3] = np.clip(alpha * 255.0, 0, 255).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def _circle(draw: ImageDraw.ImageDraw, cx: float, cy: float, r: float, width: int, fill: int = 255):
    draw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=fill, width=max(1, int(width)))


def _diamond(draw: ImageDraw.ImageDraw, cx: float, cy: float, rx: float, ry: float,
             angle: float, fill: int = 255, outline: int = 0, width: int = 0):
    ca, sa = math.cos(angle), math.sin(angle)
    pts = [
        (cx + ca * ry, cy + sa * ry),
        (cx - sa * rx, cy + ca * rx),
        (cx - ca * ry, cy - sa * ry),
        (cx + sa * rx, cy - ca * rx),
    ]
    if fill > 0:
        draw.polygon(pts, fill=fill)
    if outline > 0 and width > 0:
        draw.line(pts + [pts[0]], fill=outline, width=max(1, int(width)))


def make_mandala() -> Image.Image:
    """512x512 cathedral sacred astrolabe magic circle."""
    img, d, w, h = _aa_canvas(512, 512)
    cx, cy = w * 0.5, h * 0.5
    R = w * 0.44

    # Outer double razor astrolabe borders
    _circle(d, cx, cy, R, 7, 255)
    _circle(d, cx, cy, R * 0.968, 3, 215)
    _circle(d, cx, cy, R * 0.892, 4, 240)
    _circle(d, cx, cy, R * 0.865, 2, 180)
    _circle(d, cx, cy, R * 0.640, 5, 245)
    _circle(d, cx, cy, R * 0.610, 2, 175)
    _circle(d, cx, cy, R * 0.340, 4, 235)
    _circle(d, cx, cy, R * 0.160, 3, 220)

    # 72 fine astrolabe degree ticks (every 5 deg, longer every 15 deg, ornate every 45 deg)
    for i in range(72):
        ang = i * (2.0 * math.pi / 72.0)
        ca, sa = math.cos(ang), math.sin(ang)
        if i % 9 == 0:
            r0, r1, lw, lv = R * 0.868, R * 1.000, 5, 255
        elif i % 3 == 0:
            r0, r1, lw, lv = R * 0.895, R * 0.966, 3, 220
        else:
            r0, r1, lw, lv = R * 0.916, R * 0.958, 2, 155
        d.line((cx + ca * r0, cy + sa * r0, cx + ca * r1, cy + sa * r1), fill=lv, width=lw)

    # 8-pointed interlocking cathedral squares (octagram)
    for offset in (0.0, math.pi / 4.0):
        pts = [
            (cx + math.cos(offset + k * math.pi * 0.5) * R * 0.865,
             cy + math.sin(offset + k * math.pi * 0.5) * R * 0.865)
            for k in range(4)
        ]
        d.line(pts + [pts[0]], fill=240, width=4)
        pts_in = [
            (cx + math.cos(offset + k * math.pi * 0.5) * R * 0.640,
             cy + math.sin(offset + k * math.pi * 0.5) * R * 0.640)
            for k in range(4)
        ]
        d.line(pts_in + [pts_in[0]], fill=200, width=3)

    # Delicate Gothic pointed trefoil arcs between outer & mid rings
    for i in range(8):
        ang = i * (math.pi / 4.0)
        acx = cx + math.cos(ang) * R * 0.54
        acy = cy + math.sin(ang) * R * 0.54
        _circle(d, acx, acy, R * 0.145, 3, 185)
        # Fine outer gothic diamond star-node at each cardinal/ordinal ray
        nx = cx + math.cos(ang) * R * 0.93
        ny = cy + math.sin(ang) * R * 0.93
        _diamond(d, nx, ny, R * 0.022, R * 0.068, ang, fill=255)
        # Delicate elongated spike inside the circle
        tx0, ty0 = cx + math.cos(ang) * R * 0.16, cy + math.sin(ang) * R * 0.16
        tx1, ty1 = cx + math.cos(ang) * R * 0.865, cy + math.sin(ang) * R * 0.865
        d.line((tx0, ty0, tx1, ty1), fill=150, width=2)
        # Small sacred pearl at R*0.64
        px = cx + math.cos(ang) * R * 0.640
        py = cy + math.sin(ang) * R * 0.640
        _circle(d, px, py, R * 0.024, 3, 255)
        _diamond(d, px, py, R * 0.015, R * 0.036, ang + math.pi * 0.5, fill=230)

    # Subtle 16-ray fine starburst between R*0.16 and R*0.34
    for i in range(16):
        ang = i * (2.0 * math.pi / 16.0) + math.pi / 16.0
        r_len = R * (0.44 if i % 2 == 0 else 0.31)
        d.line((cx + math.cos(ang) * R * 0.16, cy + math.sin(ang) * R * 0.16,
                cx + math.cos(ang) * r_len, cy + math.sin(ang) * r_len), fill=165, width=2)

    # Tiny sacred crescent/chevron filigree around mid ring (16 nodes)
    for i in range(16):
        ang = i * (2.0 * math.pi / 16.0) + math.pi / 16.0
        mx = cx + math.cos(ang) * R * 0.755
        my = cy + math.sin(ang) * R * 0.755
        _diamond(d, mx, my, R * 0.012, R * 0.042, ang, fill=195)

    # Soft inner star core
    for k in range(4):
        ang = k * (math.pi / 4.0)
        _diamond(d, cx, cy, R * 0.016, R * (0.19 if k % 2 == 0 else 0.12), ang, fill=245)

    return _finalize_rgba(img, 512, 512, bloom_radius=3.5, bloom_strength=0.40)


def make_halo_seal() -> Image.Image:
    """512x512 crisp summoning ring for light spears & orbital pillars."""
    img, d, w, h = _aa_canvas(512, 512)
    cx, cy = w * 0.5, h * 0.5
    R = w * 0.39

    # Crisp double outer halo ring
    _circle(d, cx, cy, R, 8, 255)
    _circle(d, cx, cy, R * 0.91, 3, 210)
    _circle(d, cx, cy, R * 0.72, 3, 190)

    # 4 elongated cardinal diamond spikes piercing past the ring
    for i in range(4):
        ang = i * (math.pi * 0.5)
        sx = cx + math.cos(ang) * R * 0.96
        sy = cy + math.sin(ang) * R * 0.96
        _diamond(d, sx, sy, R * 0.032, R * 0.22, ang, fill=255)
        # Inner hairline needle pointing toward center
        d.line((cx + math.cos(ang) * R * 0.25, cy + math.sin(ang) * R * 0.25,
                cx + math.cos(ang) * R * 0.90, cy + math.sin(ang) * R * 0.90), fill=220, width=3)

    # 4 diagonal compass points
    for i in range(4):
        ang = i * (math.pi * 0.5) + math.pi * 0.25
        sx = cx + math.cos(ang) * R * 0.88
        sy = cy + math.sin(ang) * R * 0.88
        _diamond(d, sx, sy, R * 0.018, R * 0.11, ang, fill=220)

    # 24 delicate compass ticks
    for i in range(24):
        ang = i * (2.0 * math.pi / 24.0)
        d.line((cx + math.cos(ang) * R * 0.915, cy + math.sin(ang) * R * 0.915,
                cx + math.cos(ang) * R * 0.985, cy + math.sin(ang) * R * 0.985), fill=190, width=2)

    # Fine inscribed square
    pts = [
        (cx + math.cos(math.pi * 0.25 + k * math.pi * 0.5) * R * 0.72,
         cy + math.sin(math.pi * 0.25 + k * math.pi * 0.5) * R * 0.72)
        for k in range(4)
    ]
    d.line(pts + [pts[0]], fill=205, width=3)

    return _finalize_rgba(img, 512, 512, bloom_radius=4.0, bloom_strength=0.45)


def make_beam() -> Image.Image:
    """256x512 seamless vertical purifying light-column texture (V-tileable)."""
    W, H = 256, 512
    u = np.linspace(-1.0, 1.0, W, dtype=np.float32)[None, :]   # (1, W)
    v = np.linspace(0.0, 1.0, H, dtype=np.float32)[:, None]     # (H, 1)

    # Blinding razor-thin pure-white spine + smooth Gaussian aura (zero hard boxy edges!)
    spine = np.exp(-((u / 0.065) ** 2))
    mid = np.exp(-((u / 0.22) ** 2)) * 0.62
    aura = np.exp(-((u / 0.52) ** 2)) * 0.26

    # Seamless V-periodic woven light filaments ascending smoothly along the column
    tau = 2.0 * math.pi
    strand1 = np.exp(-(((u - 0.17 * np.sin(v * tau * 2.0)) / 0.032) ** 2)) * (0.65 + 0.35 * np.cos(v * tau * 3.0))
    strand2 = np.exp(-(((u + 0.17 * np.sin(v * tau * 2.0 + 0.9)) / 0.030) ** 2)) * (0.60 + 0.40 * np.sin(v * tau * 4.0))
    strand3 = np.exp(-(((u - 0.30 * np.sin(v * tau * 1.0 + 2.1)) / 0.024) ** 2)) * 0.55

    # Fine vertical silk striations
    silks = (0.82 + 0.18 * np.sin(u * 38.0 + 0.6 * np.sin(v * tau * 2.0)))
    shimmer = 0.88 + 0.12 * np.sin(v * tau * 5.0 + u * 8.0)

    # Smooth horizontal zero-fade at edges (prevents quad seam lines)
    edge_fade = np.clip((1.0 - np.abs(u)) / 0.28, 0.0, 1.0) ** 1.6

    alpha = (spine + mid * silks + aura + 0.45 * (strand1 + strand2) + 0.28 * strand3) * shimmer * edge_fade
    alpha = np.clip(alpha, 0.0, 1.0)

    # Center stays pure blinding white, wings take subtle warm tint via vertex color
    core_whiten = np.clip(spine * 1.15 + mid * 0.35, 0.0, 1.0)
    rgb_lum = np.clip(0.84 + 0.16 * core_whiten, 0.0, 1.0)

    rgba = np.zeros((H, W, 4), dtype=np.uint8)
    rgba[..., 0] = (rgb_lum * 255.0).astype(np.uint8)
    rgba[..., 1] = (np.clip(rgb_lum * (0.985 + 0.015 * core_whiten), 0.0, 1.0) * 255.0).astype(np.uint8)
    rgba[..., 2] = (np.clip(rgb_lum * (0.96 + 0.04 * core_whiten), 0.0, 1.0) * 255.0).astype(np.uint8)
    rgba[..., 3] = (alpha * 255.0).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def make_slash() -> Image.Image:
    """512x256 sweeping razor crescent blade arc with feathered wisps & stardust."""
    W, H = 512, 256
    u = np.linspace(0.0, 1.0, W, dtype=np.float32)[None, :]  # along arc (0..1)
    v = np.linspace(0.0, 1.0, H, dtype=np.float32)[:, None]  # across blade (0=inner trail, 1=outer razor edge)

    # Needle taper at both arc horns
    horn_env = np.maximum(0.0, np.sin(u * math.pi)) ** 1.15
    # Asymmetric razor leading edge positioned near v=0.82
    edge_v = 0.80 + 0.06 * np.maximum(0.0, np.sin(u * math.pi))
    dist_front = np.maximum(0.0, v - edge_v)
    dist_back = np.maximum(0.0, edge_v - v)

    sharp_edge = np.exp(-((dist_front / 0.055) ** 2)) * np.exp(-((dist_back / 0.040) ** 2))
    # Feathered silky back-wake ribbons
    wake_env = np.exp(-((dist_back / (0.34 * (0.35 + 0.65 * horn_env))) ** 1.35)) * (v <= edge_v)
    wisps = (
        0.55
        + 0.25 * np.sin(v * 34.0 + u * 5.0)
        + 0.20 * np.sin(v * 61.0 - u * 9.0)
    )
    wake = wake_env * np.clip(wisps, 0.2, 1.0) * 0.72

    # Fine stardust sparkles scattered strictly inside the crescent wake
    rng = np.random.default_rng(4207)
    dust = np.zeros((H, W), dtype=np.float32)
    for _ in range(110):
        px = int(rng.uniform(45, W - 45))
        py = int(rng.uniform(40, int(H * 0.84)))
        if wake_env[py, px] > 0.12:
            rad = int(rng.integers(1, 3))
            y0, y1 = max(0, py - rad), min(H, py + rad + 1)
            x0, x1 = max(0, px - rad), min(W, px + rad + 1)
            dust[y0:y1, x0:x1] = np.maximum(dust[y0:y1, x0:x1], float(rng.uniform(0.45, 0.95)))
    dust = np.asarray(
        Image.fromarray((dust * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2)),
        dtype=np.float32,
    ) / 255.0

    # Smooth top/bottom/side fade
    v_fade = np.clip(v / 0.10, 0.0, 1.0) * np.clip((1.0 - v) / 0.08, 0.0, 1.0)
    alpha = np.clip((sharp_edge * 1.15 + wake + dust * 0.85) * horn_env * v_fade, 0.0, 1.0)
    rgb_lum = np.clip(0.84 + 0.16 * sharp_edge, 0.0, 1.0)

    rgba = np.zeros((H, W, 4), dtype=np.uint8)
    rgba[..., 0] = (rgb_lum * 255.0).astype(np.uint8)
    rgba[..., 1] = (rgb_lum * 255.0).astype(np.uint8)
    rgba[..., 2] = (rgb_lum * 255.0).astype(np.uint8)
    rgba[..., 3] = (alpha * 255.0).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def make_feather() -> Image.Image:
    """256x256 silky painterly angelic feather with graceful curved vane & V-notches."""
    W, H = 256, 256
    u = np.linspace(0.0, 1.0, W, dtype=np.float32)[None, :]
    v = np.linspace(0.0, 1.0, H, dtype=np.float32)[:, None]  # 0=top tip, 1=bottom quill

    # Parameter t: 0=quill base (v=0.90), 1=feather tip (v=0.07)
    t = np.clip((0.90 - v) / 0.83, 0.0, 1.0)
    # Graceful S-curved central rachis centerline
    cx = 0.48 + 0.065 * np.sin(t * math.pi * 0.88) - 0.015 * (t ** 2)
    dx = u - cx

    # Asymmetric silky angelic vane half-widths (narrower leading edge, lush trailing edge)
    env = np.maximum(0.0, np.sin(np.clip((t - 0.06) / 0.94, 0.0, 1.0) * math.pi)) ** 0.68
    env *= (1.0 - 0.16 * (t ** 1.6))
    w_left = 0.135 * env + 1e-4
    w_right = 0.185 * env + 1e-4
    side_w = np.where(dx < 0.0, w_left, w_right)
    rel = np.abs(dx) / side_w  # 0 at rachis, 1 at outer vane edge

    # Smooth feather vane body with soft translucent outer fringe
    vane_mask = np.clip((1.0 - rel) / 0.22, 0.0, 1.0) ** 0.85
    # Only draw vane above downy base (t >= 0.11) and below tip
    vane_mask *= np.clip((t - 0.09) / 0.08, 0.0, 1.0) * np.clip((1.0 - v) / 0.06, 0.0, 1.0)
    vane_mask *= (v >= 0.06) & (v <= 0.90)

    # Diagonal silky barb striations following natural upward-sweeping feather curve
    barb_coord = (t * 42.0 - rel * 8.5)
    barbs = 0.84 + 0.16 * np.sin(barb_coord * 2.0 * math.pi)
    # Fine diagonal feather V-notches angling naturally along barb direction
    slant_t = t - rel * 0.085
    notch_keep = np.ones_like(vane_mask)
    for nt, n_depth, n_width, side_sel in (
        (0.32, 0.56, 0.018, 1.0),
        (0.54, 0.44, 0.016, 1.0),
        (0.72, 0.52, 0.015, 1.0),
        (0.45, 0.36, 0.014, -1.0),
        (0.68, 0.42, 0.014, -1.0),
    ):
        same_side = (dx * side_sel > 0.0)
        d_nt = np.abs(slant_t - nt) / n_width
        depth_mask = np.clip((rel - (1.0 - n_depth)) / 0.12, 0.0, 1.0)
        cut = np.exp(-(d_nt ** 2)) * depth_mask * same_side
        notch_keep *= (1.0 - 0.92 * cut)

    # Graceful density falloff: bright creamy ivory near spine, gossamer translucent tips
    vane_alpha = vane_mask * barbs * notch_keep * (0.48 + 0.48 * np.exp(-((rel / 0.58) ** 1.4)))

    # Slender tapered central luminous rachis + delicate lower quill shaft
    rachis_w = 0.004 + 0.011 * ((1.0 - t) ** 1.3)
    quill_mask = (v >= 0.08) & (v <= 0.95)
    rachis = np.exp(-((dx / rachis_w) ** 2)) * quill_mask.astype(np.float32)

    # Soft downy base wisps near t=0.06..0.16
    down_r = np.sqrt((dx / 0.10) ** 2 + ((t - 0.11) / 0.07) ** 2)
    downy = np.exp(-(down_r ** 2)) * (0.55 + 0.45 * np.sin(dx * 160.0)) * 0.42

    alpha = np.clip(vane_alpha + rachis * 0.98 + downy, 0.0, 1.0)
    # Subtle warm ivory luminance brightest along spine
    lum = np.clip(0.86 + 0.14 * np.clip(rachis + 0.4 * (1.0 - rel), 0.0, 1.0), 0.0, 1.0)

    rgba = np.zeros((H, W, 4), dtype=np.uint8)
    rgba[..., 0] = (lum * 255.0).astype(np.uint8)
    rgba[..., 1] = (lum * 253.0).astype(np.uint8)
    rgba[..., 2] = (lum * 244.0).astype(np.uint8)
    rgba[..., 3] = (alpha * 255.0).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def make_starflare() -> Image.Image:
    """256x256 razor anamorphic 4-point celestial diamond star glare."""
    W, H = 256, 256
    u = np.linspace(-1.0, 1.0, W, dtype=np.float32)[None, :]
    v = np.linspace(-1.0, 1.0, H, dtype=np.float32)[:, None]
    r = np.sqrt(u * u + v * v) + 1e-6

    # Soft circular celestial core
    core = np.exp(-((r / 0.11) ** 2)) + 0.45 * np.exp(-((r / 0.28) ** 2))

    # Razor-thin horizontal & vertical needle spikes
    h_spike = np.exp(-((np.abs(v) / 0.022) ** 1.4)) * np.exp(-((np.abs(u) / 0.58) ** 1.25))
    v_spike = np.exp(-((np.abs(u) / 0.022) ** 1.4)) * np.exp(-((np.abs(v) / 0.58) ** 1.25))

    # Delicate diagonal mini-spikes (45 deg)
    d1 = (u + v) * 0.7071
    d2 = (u - v) * 0.7071
    diag1 = np.exp(-((np.abs(d1) / 0.016) ** 1.4)) * np.exp(-((np.abs(d2) / 0.26) ** 1.35)) * 0.65
    diag2 = np.exp(-((np.abs(d2) / 0.016) ** 1.4)) * np.exp(-((np.abs(d1) / 0.26) ** 1.35)) * 0.65

    # Circular smooth clip so quad borders never show
    border_fade = np.clip((1.0 - r) / 0.16, 0.0, 1.0)
    alpha = np.clip((core + h_spike + v_spike + diag1 + diag2) * border_fade, 0.0, 1.0)

    rgba = np.zeros((H, W, 4), dtype=np.uint8)
    rgba[..., 0] = 255
    rgba[..., 1] = 255
    rgba[..., 2] = 255
    rgba[..., 3] = (alpha * 255.0).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def build_contact_sheet(items: list[tuple[str, Image.Image]]):
    SHEET_PATH.parent.mkdir(parents=True, exist_ok=True)
    cell_w, cell_h = 340, 360
    sheet = Image.new("RGB", (cell_w * 3, cell_h * 2), (14, 16, 28))
    draw = ImageDraw.Draw(sheet)
    for idx, (label, img) in enumerate(items):
        col = idx % 3
        row = idx // 3
        ox = col * cell_w
        oy = row * cell_h
        draw.rectangle((ox + 8, oy + 8, ox + cell_w - 8, oy + cell_h - 8), outline=(56, 62, 92), width=1)
        # Fit nicely preserving aspect
        box_w, box_h = cell_w - 32, cell_h - 56
        scale = min(box_w / img.width, box_h / img.height)
        nw, nh = max(1, int(img.width * scale)), max(1, int(img.height * scale))
        resized = img.resize((nw, nh), Image.Resampling.LANCZOS)
        # Tint preview delicately champagne gold on mandala/halo, alabaster white on rest
        px = ox + (cell_w - nw) // 2
        py = oy + 36 + (box_h - nh) // 2
        sheet.paste(resized, (px, py), resized)
        draw.text((ox + 18, oy + 14), f"{label} ({img.width}x{img.height})", fill=(235, 224, 196))
    sheet.save(SHEET_PATH)
    print(f"Saved contact sheet: {SHEET_PATH}")


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    assets = [
        ("seraph_mandala", make_mandala()),
        ("seraph_halo_seal", make_halo_seal()),
        ("seraph_beam", make_beam()),
        ("seraph_slash", make_slash()),
        ("seraph_feather", make_feather()),
        ("seraph_starflare", make_starflare()),
    ]
    for name, img in assets:
        path = OUT_DIR / f"{name}.png"
        img.save(path)
        arr = np.asarray(img)
        cov = float((arr[..., 3] > 20).mean()) * 100.0
        print(f"  wrote {path.name:22s} {img.width}x{img.height} alpha_cov={cov:.1f}%")
    build_contact_sheet(assets)


if __name__ == "__main__":
    main()
