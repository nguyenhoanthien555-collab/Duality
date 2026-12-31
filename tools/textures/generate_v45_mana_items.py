"""Generates 9 crisp 32x32 HD pixel-art icons for v4.5.0 mana/regen/anti-interrupt artifacts & relics
plus a zoomed contact sheet for visual linework & contrast audit."""
from pathlib import Path
from PIL import Image, ImageDraw

OUT_DIR = Path(r"E:\project\Duality\forge-1.20.1-47.4.22-mdk\src\main\resources\assets\duality\textures\item")
SHEET = Path(r"C:\Users\Hoan Thien\.gemini\antigravity-cli\brain\71d8aeb9-ad5c-4c75-b880-8ef4465b1632\screenshots\v45_mana_items_sheet.png")
OUT_DIR.mkdir(parents=True, exist_ok=True)


def new_img():
    return Image.new("RGBA", (32, 32), (0, 0, 0, 0))


def px(d, x, y, col):
    if 0 <= x < 32 and 0 <= y < 32:
        d.point((x, y), fill=col)


def outline(img, col=(20, 14, 28, 255)):
    src = img.load()
    res = img.copy()
    dst = res.load()
    for y in range(32):
        for x in range(32):
            if src[x, y][3] == 0:
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 32 and 0 <= ny < 32 and src[nx, ny][3] > 200:
                        dst[x, y] = col
                        break
    return res


def draw_flask(body_cols, rim_col, liquid_cols, glow_col):
    img = new_img()
    d = ImageDraw.Draw(img)
    # Neck & rim
    d.rectangle([13, 5, 18, 10], fill=body_cols[1])
    d.rectangle([11, 4, 20, 5], fill=rim_col)
    d.rectangle([14, 6, 17, 10], fill=body_cols[0])
    # Bulb
    d.ellipse([7, 11, 24, 27], fill=body_cols[1])
    d.ellipse([9, 13, 22, 25], fill=body_cols[0])
    # Liquid fill
    d.pieslice([9, 13, 22, 25], start=10, end=170, fill=liquid_cols[0])
    d.chord([9, 13, 22, 25], start=0, end=180, fill=liquid_cols[1])
    d.rectangle([10, 19, 21, 21], fill=liquid_cols[2])
    # Specular highlight
    d.line([11, 14, 11, 17], fill=(255, 255, 255, 220))
    px(d, 12, 13, (255, 255, 255, 240))
    # Tiny floating ether spark
    px(d, 16, 15, glow_col)
    px(d, 15, 16, glow_col)
    px(d, 17, 16, glow_col)
    return outline(img)


def draw_astrolabe():
    img = new_img()
    d = ImageDraw.Draw(img)
    # Outer crescent ring
    d.arc([5, 5, 26, 26], start=35, end=315, fill=(244, 203, 115, 255), width=3)
    d.arc([7, 7, 24, 24], start=45, end=305, fill=(255, 242, 186, 255), width=1)
    # Inner armillary arc
    d.ellipse([10, 10, 21, 21], outline=(206, 154, 58, 255), width=2)
    # Sun gem core
    d.polygon([(16, 11), (20, 16), (16, 21), (12, 16)], fill=(120, 232, 255, 255))
    d.polygon([(16, 13), (18, 16), (16, 19), (14, 16)], fill=(255, 255, 245, 255))
    # Top pointer finial
    d.polygon([(16, 3), (18, 7), (14, 7)], fill=(255, 228, 142, 255))
    return outline(img)


def draw_phylactery():
    img = new_img()
    d = ImageDraw.Draw(img)
    # Iron chain loop
    d.arc([12, 3, 19, 10], start=180, end=360, fill=(132, 128, 148, 255), width=2)
    # Hexagonal dark reliquary cage
    pts = [(16, 8), (24, 13), (24, 22), (16, 28), (8, 22), (8, 13)]
    d.polygon(pts, fill=(44, 34, 62, 255))
    d.polygon([(16, 10), (22, 14), (22, 21), (16, 25), (10, 21), (10, 14)], fill=(28, 18, 44, 255))
    # Glowing void core
    d.ellipse([12, 14, 20, 22], fill=(168, 86, 255, 255))
    d.ellipse([14, 16, 18, 20], fill=(238, 208, 255, 255))
    # Silver cross bars
    d.line([16, 9, 16, 26], fill=(154, 148, 172, 255), width=1)
    d.line([9, 18, 23, 18], fill=(154, 148, 172, 255), width=1)
    return outline(img)


def draw_chalice(cup_col, rim_col, liquid_col, gem_col, accent_col):
    img = new_img()
    d = ImageDraw.Draw(img)
    # Cup rim & bowl
    d.polygon([(7, 7), (24, 7), (21, 16), (10, 16)], fill=cup_col)
    d.rectangle([6, 6, 25, 8], fill=rim_col)
    d.rectangle([8, 9, 23, 11], fill=liquid_col)
    # Stem & base
    d.rectangle([14, 16, 17, 23], fill=cup_col)
    d.rectangle([12, 19, 19, 20], fill=rim_col)
    d.polygon([(10, 27), (21, 27), (18, 23), (13, 23)], fill=cup_col)
    d.rectangle([9, 26, 22, 27], fill=rim_col)
    # Center emblem gem
    d.polygon([(16, 10), (19, 13), (16, 16), (13, 13)], fill=gem_col)
    px(d, 16, 12, (255, 255, 255, 255))
    # Winged / spiked side filigree
    d.polygon([(6, 8), (3, 5), (7, 12)], fill=accent_col)
    d.polygon([(25, 8), (28, 5), (24, 12)], fill=accent_col)
    return outline(img)


def draw_medallion():
    img = new_img()
    d = ImageDraw.Draw(img)
    d.ellipse([6, 6, 25, 25], fill=(166, 126, 74, 255))
    d.ellipse([9, 9, 22, 22], fill=(78, 58, 38, 255))
    d.ellipse([11, 11, 20, 20], fill=(224, 186, 118, 255))
    # Shield crest inside
    d.polygon([(16, 11), (20, 14), (19, 20), (16, 22), (13, 20), (12, 14)], fill=(120, 224, 255, 255))
    d.line([16, 12, 16, 21], fill=(255, 255, 245, 255))
    d.rectangle([14, 3, 17, 6], fill=(214, 176, 104, 255))
    return outline(img)


def draw_signet():
    img = new_img()
    d = ImageDraw.Draw(img)
    # Ring band
    d.ellipse([8, 12, 23, 27], outline=(244, 198, 92, 255), width=4)
    d.ellipse([10, 14, 21, 25], outline=(255, 242, 184, 255), width=1)
    # Crown sunburst bezel
    d.polygon([(16, 3), (22, 10), (16, 16), (10, 10)], fill=(255, 226, 120, 255))
    d.polygon([(16, 6), (19, 10), (16, 13), (13, 10)], fill=(142, 242, 255, 255))
    px(d, 16, 9, (255, 255, 255, 255))
    return outline(img)


def draw_idol():
    img = new_img()
    d = ImageDraw.Draw(img)
    # Sundered dark obsidian totem
    d.polygon([(10, 6), (21, 5), (24, 16), (20, 27), (11, 27), (8, 15)], fill=(38, 30, 56, 255))
    d.polygon([(12, 8), (19, 8), (21, 16), (18, 25), (13, 25), (10, 15)], fill=(22, 16, 36, 255))
    # Glowing cyan-violet Warden fissure
    d.line([16, 7, 14, 14, 18, 18, 15, 25], fill=(168, 96, 255, 255), width=2)
    d.line([16, 7, 14, 14, 18, 18, 15, 25], fill=(116, 238, 255, 255), width=1)
    # Twin horn tips
    d.polygon([(9, 8), (6, 3), (12, 6)], fill=(112, 76, 168, 255))
    d.polygon([(22, 7), (26, 3), (19, 6)], fill=(112, 76, 168, 255))
    return outline(img)


def draw_covenant():
    img = new_img()
    d = ImageDraw.Draw(img)
    # Dual Eclipse halo (gold left + violet right)
    d.arc([4, 4, 27, 27], start=90, end=270, fill=(248, 206, 102, 255), width=3)
    d.arc([4, 4, 27, 27], start=270, end=90, fill=(182, 108, 255, 255), width=3)
    # Yin-Yang / Eclipse orb
    d.pieslice([8, 8, 23, 23], start=90, end=270, fill=(255, 236, 164, 255))
    d.pieslice([8, 8, 23, 23], start=270, end=90, fill=(58, 30, 96, 255))
    d.ellipse([12, 12, 19, 19], fill=(122, 238, 255, 255))
    d.ellipse([14, 14, 17, 17], fill=(255, 255, 255, 255))
    return outline(img)


ITEMS = {
    "aether_vessel": draw_flask(
        ((158, 212, 232, 210), (196, 234, 246, 230)), (180, 192, 206, 255),
        ((72, 176, 224, 235), (108, 218, 246, 245), (168, 244, 255, 255)), (255, 255, 255, 255)
    ),
    "solar_astrolabe_shard": draw_astrolabe(),
    "umbral_phylactery": draw_phylactery(),
    "seraphic_choir_chalice": draw_chalice(
        (228, 180, 74, 255), (255, 232, 146, 255), (132, 234, 255, 255),
        (255, 248, 192, 255), (255, 236, 168, 255)
    ),
    "abyssal_blood_chalice": draw_chalice(
        (68, 42, 92, 255), (146, 98, 196, 255), (196, 54, 108, 255),
        (188, 92, 255, 255), (156, 72, 214, 255)
    ),
    "ironwill_medallion": draw_medallion(),
    "gilded_zenith_signet": draw_signet(),
    "wardens_sundered_idol": draw_idol(),
    "covenant_of_two_skies": draw_covenant(),
}

def animate_strip(base_img, glow_rgb, frames=4):
    """Creates a crisp 32x(32*frames) vertical shimmer animation strip with breathing highlight & glint."""
    strip = Image.new("RGBA", (32, 32 * frames), (0, 0, 0, 0))
    levels = [0.0, 0.14, 0.24, 0.12]
    spark_pos = [(14, 14), (16, 12), (18, 15), (15, 17)]
    for f in range(frames):
        fr = base_img.copy()
        pxs = fr.load()
        boost = levels[f % len(levels)]
        for y in range(32):
            for x in range(32):
                r, g, b, a = pxs[x, y]
                if a > 200 and (r + g + b) > 360:
                    nr = min(255, int(r + (glow_rgb[0] - r) * boost))
                    ng = min(255, int(g + (glow_rgb[1] - g) * boost))
                    nb = min(255, int(b + (glow_rgb[2] - b) * boost))
                    pxs[x, y] = (nr, ng, nb, a)
        sx, sy = spark_pos[f % len(spark_pos)]
        if pxs[sx, sy][3] > 200:
            pxs[sx, sy] = (255, 255, 255, 255)
        strip.alpha_composite(fr, (0, f * 32))
    return strip


GLOW_TINTS = {
    "aether_vessel": (156, 244, 255),
    "solar_astrolabe_shard": (255, 242, 168),
    "umbral_phylactery": (212, 138, 255),
    "seraphic_choir_chalice": (255, 246, 176),
    "abyssal_blood_chalice": (228, 108, 255),
    "ironwill_medallion": (172, 236, 255),
    "gilded_zenith_signet": (255, 244, 172),
    "wardens_sundered_idol": (146, 244, 255),
    "covenant_of_two_skies": (255, 242, 255),
}

sheet = Image.new("RGBA", (9 * 76 + 16, 96), (18, 20, 30, 255))
sd = ImageDraw.Draw(sheet)
for idx, (name, im) in enumerate(ITEMS.items()):
    strip = animate_strip(im, GLOW_TINTS[name], frames=4)
    strip.save(OUT_DIR / f"{name}.png")
    (OUT_DIR / f"{name}.png.mcmeta").write_text(
        '{\n  "animation": {\n    "frametime": 6,\n    "interpolate": true\n  }\n}\n',
        encoding="utf-8",
    )
    big = im.resize((64, 64), Image.NEAREST)
    x = 12 + idx * 76
    sheet.alpha_composite(big, (x, 12))
    sd.text((x, 78), name[:10], fill=(230, 224, 208, 255))
sheet.save(SHEET)
print(f"GENERATED {len(ITEMS)} animated 32x128 strips + .mcmeta -> {SHEET}")
