"""Renders the review sheet the armour is actually judged on.

    python tools/armor/review.py                       # everything, shipped textures
    python tools/armor/review.py --only eclipse        # one tier
    python tools/armor/review.py --root build/visual-preview/assets/duality/textures/models/armor

For every tier it lays out, left to right:

    front | back | profile | helm alone | helm profile | cuirass alone | legs alone | boots alone | crown

The isolated columns matter because a player rarely wears a matched set from the
first piece: a helmet has to read as a helmet on a bare body, and a cuirass has to
read as a cuirass over bare legs.  A design that only works as a complete set is a
design that is broken for most of the time anybody is looking at it.
"""

import os
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import doll

LADDER = ["gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
          "celestial", "equilibrium", "unholy",
          "heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse"]
ANIMATED = {"celestial", "equilibrium", "unholy", "heavy_celestial",
            "heavy_equilibrium", "heavy_unholy", "eclipse"}

DEFAULT_ROOT = os.path.join("src", "main", "resources", "assets", "duality",
                            "textures", "models", "armor")

COLUMNS = [
    ("front", "front_back", "front", ("head", "chest", "legs", "feet")),
    ("back", "front_back", "back", ("head", "chest", "legs", "feet")),
    ("side", "profile", "right", ("head", "chest", "legs", "feet")),
    ("helm", "front_back", "front", ("head",)),
    ("helm side", "profile", "right", ("head",)),
    ("cuirass", "front_back", "front", ("chest",)),
    ("leggings", "front_back", "front", ("legs",)),
    ("boots", "front_back", "front", ("feet",)),
    ("crown", "crown", None, ("head", "chest")),
]


def sheet(root, tier, layer, frame=0):
    name = ("%s_layer_%d_%d.png" % (tier, layer, frame) if tier in ANIMATED
            else "%s_layer_%d.png" % (tier, layer))
    return os.path.join(root, name)


def present(root, tier):
    return all(os.path.isfile(sheet(root, tier, n)) for n in (1, 2))


def checker(w, h, s=8):
    img = Image.new("RGBA", (w, h), (46, 46, 52, 255))
    for y in range(0, h, s):
        for x in range(0, w, s):
            if ((x // s) + (y // s)) % 2 == 0:
                img.paste((62, 62, 70, 255), (x, y, min(x + s, w), min(y + s, h)))
    return img


def render(root, tiers, out, scale=1, frame=0):
    cells = []
    for tier in tiers:
        l1 = Image.open(sheet(root, tier, 1, frame)).convert("RGBA")
        l2 = Image.open(sheet(root, tier, 2, frame)).convert("RGBA")
        views = []
        for _, kind, face, slots in COLUMNS:
            fn = getattr(doll, kind)
            img = fn(l1, l2, slots=slots) if face is None else fn(l1, l2, face, slots=slots)
            views.append(img.resize((img.width * scale, img.height * scale), Image.NEAREST))
        cells.append((tier, views))

    vw, vh = cells[0][1][0].size
    gap, head, lane = 6, 16, 90
    width = lane + len(COLUMNS) * (vw + gap) + gap
    height = head + len(cells) * (vh + gap) + gap
    img = checker(width, height)
    draw = ImageDraw.Draw(img)
    for index, (name, _, _, _) in enumerate(COLUMNS):
        draw.text((lane + index * (vw + gap) + 2, 4), name, fill=(255, 255, 255, 255))
    for row, (tier, views) in enumerate(cells):
        y = head + row * (vh + gap)
        draw.text((4, y + vh // 2 - 4), tier, fill=(255, 240, 200, 255))
        for index, view in enumerate(views):
            img.alpha_composite(view, (lane + index * (vw + gap), y))
    img.save(out)
    print("wrote %s %s" % (out, img.size))
    return out


def main(argv):
    root = DEFAULT_ROOT
    if "--root" in argv:
        root = argv[argv.index("--root") + 1]
    only = None
    if "--only" in argv:
        only = set(argv[argv.index("--only") + 1].split(","))
    out = os.path.join("build", "visual-preview", "review")
    if "--out" in argv:
        out = argv[argv.index("--out") + 1]
    os.makedirs(out, exist_ok=True)
    frame = int(argv[argv.index("--frame") + 1]) if "--frame" in argv else 0
    tiers = [t for t in LADDER if (only is None or t in only) and present(root, t)]
    if not tiers:
        sys.exit("no armour sheets found under " + root)
    # Paged, because eleven tiers by nine views in one image is a picture nobody
    # can actually look at.
    per = int(argv[argv.index("--per") + 1]) if "--per" in argv else 4
    pages = [tiers[i:i + per] for i in range(0, len(tiers), per)] or [tiers]
    for index, page in enumerate(pages, 1):
        name = ("review_%s.png" % "_".join(page) if len(pages) == 1
                else "review_page%d.png" % index)
        render(root, page, os.path.join(out, name), frame=frame)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
