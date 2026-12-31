"""Generates supersampled, anti-aliased VFX textures for Equinox Staff-Scythe v4.5.0:
1. assets/duality/textures/vfx/xianxia_sword.png   (128x512 RGBA, blade tip UP at v=0)
2. assets/duality/textures/vfx/crescent_wave.png   (512x128 RGBA, tapered moon-crescent slash ribbon)
3. assets/duality/textures/vfx/beam_spiral.png     (128x512 RGBA, layered spirit laser with helical rune bands)
Each comes with .png.mcmeta {"texture": {"blur": true, "clamp": true}} to eliminate pixel stair-stepping.
"""
import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path(r"E:\project\Duality\forge-1.20.1-47.4.22-mdk\src\main\resources\assets\duality\textures\vfx")
OUT.mkdir(parents=True, exist_ok=True)


def save_vfx(img: Image.Image, name: str, clamp: bool = True):
    p = OUT / f"{name}.png"
    img.save(p)
    (OUT / f"{name}.png.mcmeta").write_text(
        '{\n  "texture": {\n    "blur": true,\n    "clamp": ' + ("true" if clamp else "false") + "\n  }\n}\n",
        encoding="utf-8",
    )
    print(f"SAVED {p} size={img.size}")


def build_xianxia_sword():
    # Render at 2x (256x1024) then downsample with LANCZOS for silky-smooth razor edges
    W, H = 256, 1024
    cx = W // 2
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dg = ImageDraw.Draw(glow)
    db = ImageDraw.Draw(base)

    # Outer luminous aura behind blade
    aura_pts = [
        (cx, 18), (cx + 38, 180), (cx + 46, 700), (cx + 76, 738),
        (cx + 22, 760), (cx + 20, 910), (cx, 1004),
        (cx - 20, 910), (cx - 22, 760), (cx - 76, 738),
        (cx - 46, 700), (cx - 38, 180),
    ]
    dg.polygon(aura_pts, fill=(255, 255, 255, 130))
    glow = glow.filter(ImageFilter.GaussianBlur(radius=18))

    # Sleek double-edged spirit sword blade (tip at y=28 -> fuller -> base at y=720)
    blade_outer = [
        (cx, 28), (cx + 12, 110), (cx + 26, 290), (cx + 29, 710),
        (cx - 29, 710), (cx - 26, 290), (cx - 12, 110),
    ]
    db.polygon(blade_outer, fill=(215, 224, 240, 235))

    # Beveled inner facet
    blade_mid = [
        (cx, 44), (cx + 8, 125), (cx + 16, 300), (cx + 18, 702),
        (cx - 18, 702), (cx - 16, 300), (cx - 8, 125),
    ]
    db.polygon(blade_mid, fill=(242, 248, 255, 250))

    # Razor-bright spirit spine fuller
    blade_core = [
        (cx, 56), (cx + 5, 220), (cx + 6, 690), (cx - 6, 690), (cx - 5, 220),
    ]
    db.polygon(blade_core, fill=(255, 255, 255, 255))

    # Ornate crescent Xianxia crossguard
    guard_pts = [
        (cx - 84, 728), (cx - 54, 706), (cx - 26, 712), (cx, 692),
        (cx + 26, 712), (cx + 54, 706), (cx + 84, 728),
        (cx + 60, 744), (cx + 24, 738), (cx, 756), (cx - 24, 738), (cx - 60, 744),
    ]
    db.polygon(guard_pts, fill=(245, 236, 214, 255))
    db.ellipse([cx - 16, 708, cx + 16, 740], fill=(255, 255, 255, 255))

    # Slender wrapped hilt
    db.rectangle([cx - 11, 748, cx + 11, 892], fill=(208, 200, 218, 245))
    for y in range(764, 886, 22):
        db.line([cx - 11, y, cx + 11, y + 10], fill=(255, 255, 255, 210), width=4)

    # Diamond pommel + spirit tassel flare
    db.polygon([(cx, 888), (cx + 22, 912), (cx, 938), (cx - 22, 912)], fill=(255, 252, 240, 255))
    db.polygon([(cx - 8, 936), (cx + 8, 936), (cx, 1002)], fill=(255, 255, 255, 190))

    # Crisp edge glint highlights
    db.line([cx, 28, cx + 29, 710], fill=(255, 255, 255, 255), width=3)
    db.line([cx, 28, cx - 29, 710], fill=(255, 255, 255, 255), width=3)

    out = Image.alpha_composite(glow, base).resize((128, 512), Image.LANCZOS)
    save_vfx(out, "xianxia_sword", clamp=True)


def build_crescent_wave():
    # Horizontal ribbon (u = arc position 0..1, v = inner 0 -> razor outer edge 1)
    W, H = 512, 128
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    for x in range(W):
        u = x / (W - 1)
        # Graceful taper at both tips (bell-curved crescent thickness)
        env = math.sin(u * math.pi) ** 0.82
        for y in range(H):
            v = y / (H - 1)  # 0 = inner trailing edge, 1 = outer cutting edge
            # Shift bright cutting edge cleanly toward v ~ 0.84
            dist = 1.0 - v
            if env < 0.01:
                continue
            body = math.exp(-((dist - 0.24 * env) / max(0.08, 0.34 * env)) ** 2)
            razor = math.exp(-((dist - 0.10) / 0.065) ** 2) * env
            wisps = 0.78 + 0.22 * math.sin(u * 26.0 + v * 9.0)
            a = min(1.0, (body * 0.68 * wisps + razor * 0.92) * env)
            lum = min(255, int(195 + 60 * razor))
            px[x, y] = (lum, lum, 255, int(a * 255))
    img = img.filter(ImageFilter.GaussianBlur(radius=0.8))
    save_vfx(img, "crescent_wave", clamp=True)


def build_beam_spiral():
    # Vertical beam texture (v scrolls along beam, u = cross-section 0..1)
    W, H = 128, 512
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    for y in range(H):
        v = y / H
        for x in range(W):
            u = (x / (W - 1)) * 2.0 - 1.0  # -1..+1
            d = abs(u)
            core = math.exp(-(d / 0.18) ** 2)
            halo = math.exp(-(d / 0.56) ** 2) * 0.62
            # Twin helical spirit energy ribbons wrapping the beam
            s1 = math.exp(-((u - 0.55 * math.sin(v * math.tau * 3.0)) / 0.13) ** 2) * 0.58
            s2 = math.exp(-((u + 0.55 * math.sin(v * math.tau * 3.0)) / 0.13) ** 2) * 0.58
            a = min(1.0, core + halo + s1 + s2)
            c = min(255, int(200 + 55 * core))
            px[x, y] = (c, c, 255, int(a * 255))
    save_vfx(img, "beam_spiral", clamp=False)


build_xianxia_sword()
build_crescent_wave()
build_beam_spiral()
