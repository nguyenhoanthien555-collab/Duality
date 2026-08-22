"""Builds the Duality armour art and checks it against the shipped contract.

Usage:
    python tools/armor/build.py            # report only, writes nothing
    python tools/armor/build.py --write    # write into src/main/resources
    python tools/armor/build.py --preview  # write into build/visual-preview

The checks here are a port of ArmorSilhouetteTest, ItemIconIdentityTest and the
armour half of ItemTextureIntegrityTest, so that a bad number is found in a
second rather than in a Gradle run. They are a mirror, never a substitute: the
Java tests remain the contract and are what has to go green.
"""

import hashlib
import io
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from PIL import Image

import artparse
import net
import palettes
import shader

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
ART_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "art")
PRODUCTION = os.path.join(ROOT, "src", "main", "resources", "assets", "duality", "textures")
PREVIEW = os.path.join(ROOT, "build", "visual-preview", "assets", "duality", "textures")

PIECES = ("helmet", "chestplate", "leggings", "boots")

# --- the budgets, lifted verbatim from ArmorSilhouetteTest -------------------
HEAD_FLOOR, HEAD_GROWTH_MIN = 130, 180
HEAD_CAP_GILDED, HEAD_CAP_CONVENTIONAL = 200, 320
HEAD_CAP_ALIGNED, HEAD_CAP_HEAVY = 352, 384
HAT_MIN, HAT_MAX, HAT_LIGHT_MAX = 60, 330, 230
BODY_MIN, BODY_MAX = 300, 352
ARMS_MIN, ARMS_MAX = 180, 224
BOOTS_MIN, BOOTS_MAX = 80, 140
BOOT_CUFF_TOP_ROW = 25
L2_BODY_MIN, L2_BODY_MAX = 120, 256
L2_LEGS_MIN, L2_LEGS_MAX = 170, 224
STATIC_PALETTE = (6, 10)
ANIMATED_PALETTE = (14, 20)
HEAVY = {"heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse"}
ALIGNED = {"celestial", "equilibrium", "unholy"}

# --- the ladder, made local --------------------------------------------------
# The shipped contract asks two things of the ladder as a whole: the skull and the
# outer shell may never shrink as the tiers rise, and the skull must gain at least
# HEAD_GROWTH_MIN px from end to end. Both are global, which makes them useless to
# anyone authoring one tier: you cannot tell whether your helmet is legal without
# every other helmet in front of you.
#
# So each tier gets a disjoint, ascending window instead. Land inside your own
# window and monotonicity holds by construction, whoever authors the tier next to
# you and in whatever order. The windows sit strictly inside the caps above, and
# the widest gap end to end (head 372-160) clears HEAD_GROWTH_MIN with room spare.
#
# The shell windows are the fix for the endgame: the contract permits a hat up to
# HAT_MAX, and the old art spent it, which is how Eclipse ended up a featureless
# slab standing a unit and a half off the skull on every side. Capping the top of
# the ladder near 224 forces the shell to be *structure* -- comb, nape, brow,
# cheek -- rather than a box.
WINDOWS = {
    #                     head        hat
    "gilded":            (138, 160,  62,  72),
    "reinforced_iron":   (172, 192,  76,  86),
    "reinforced_diamond":(204, 224,  90, 100),
    "reinforced_netherite":(236, 256, 104, 114),
    "celestial":         (264, 284, 118, 128),
    "equilibrium":       (292, 310, 132, 142),
    "unholy":            (318, 334, 146, 156),
    "heavy_celestial":   (340, 350, 160, 172),
    "heavy_equilibrium": (352, 360, 176, 188),
    "heavy_unholy":      (362, 370, 192, 204),
    "eclipse":           (372, 382, 208, 224),
}

# Where the outer shell may put paint at all. The hat part is inflated
# CubeDeformation(1.0).extend(0.5), so every pixel on it stands 1.5 units proud of
# the skull -- a filled hat.front is not a visor, it is a plate hanging in front of
# the face. Rows 0-2 of the front read as a brim above the brow; rows 0-5 of the
# sides read as brim and cheek; the back and the two caps are free, because nothing
# there can occlude a face.
SHELL_ROWS = {"front": 3, "right": 6, "left": 6}

# --- ItemIconIdentityTest ----------------------------------------------------
ICON_ON_BODY, BODY_IN_ICON, SHARED_MIN = 0.70, 0.45, 5
ICON_COVERAGE = (60, 210)
TOP_HEAVY = {"helmet", "chestplate"}
PAIRED = {"leggings", "boots"}
PAIR_BAND_TOP = 11

AREAS = {
    "helmet": ((1, "head"), (1, "hat")),
    "chestplate": ((1, "body"), (1, "arms")),
    "leggings": ((2, "body"), (2, "legs")),
    "boots": ((1, "legs"),),
}


def icon_frame(frame):
    return (0, frame * 16, 16, 16)


# ---------------------------------------------------------------- assembly ---
def role_sheet(faces, layer):
    """Shade every declared face and lay it into a 64x32 grid of roles."""
    grid = [["." for _ in range(net.SHEET_W)] for _ in range(net.SHEET_H)]
    problems = []
    for name, rows in sorted(faces.items()):
        box, _, face = name.partition(".")
        if box not in net.LAYER_BOXES[layer]:
            problems.append("layer %d may not carry %s (the model never draws it)" % (layer, box))
            continue
        ox, oy, _, _ = net.FACES[box][face]
        for y, row in enumerate(shader.shade(rows)):
            for x, role in enumerate(row):
                if role != ".":
                    grid[oy + y][ox + x] = role
    return grid, problems


def render(grid, tier, frame):
    """Roles -> an RGBA image, through the tier palette and the frame rotation."""
    colours = palettes.PALETTES[tier]
    rotate = palettes.frame_roles(frame)
    height, width = len(grid), len(grid[0])
    image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    pixels = image.load()
    for y in range(height):
        for x in range(width):
            role = grid[y][x]
            if role == ".":
                continue
            rgb = colours[rotate[role]]
            pixels[x, y] = ((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255)
    return image


def stack(frames):
    """Six 16x16 icon frames into the 16x96 strip the item renderer wants."""
    strip = Image.new("RGBA", (16, 16 * len(frames)), (0, 0, 0, 0))
    for index, frame in enumerate(frames):
        strip.paste(frame, (0, index * 16))
    return strip


# ------------------------------------------------------------ measurement ---
def opaque(image, x, y):
    return image.getpixel((x, y))[3] > 0


def count(image, rect):
    x0, y0, w, h = rect
    return sum(1 for y in range(y0, y0 + h) for x in range(x0, x0 + w) if opaque(image, x, y))


def count_in_net(image, region):
    return sum(count(image, rect) for rect in net.region_net(region))


def count_outside_net(image, region):
    return count(image, net.REGIONS[region]) - count_in_net(image, region)


def mask(image, rect):
    x0, y0, w, h = rect
    return "".join("#" if opaque(image, x, y) else "."
                   for y in range(y0, y0 + h) for x in range(x0, x0 + w))


def palette_of(image, rect):
    x0, y0, w, h = rect
    seen = set()
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            r, g, b, a = image.getpixel((x, y))
            if a > 0:
                seen.add((r << 16) | (g << 8) | b)
    return seen


def whole(image):
    return (0, 0, image.width, image.height)


# ------------------------------------------------------------------ build ---
def build(only=None, art_dir=None):
    """Assemble every tier, or just the ones named, so a tier can be tuned alone.

    ``art_dir`` exists so one tier can be authored against a directory holding only
    its own file: the shape check runs over every block it can see, so a neighbour
    half-written would otherwise block the build of a tier that is finished.
    """
    ladder = [t for t in palettes.LADDER if only is None or t in only]
    blocks = artparse.parse(artparse.art_files(art_dir or ART_DIR))
    problems = artparse.check_shapes(blocks)
    for (tier, layer), faces in sorted(blocks.items()):
        for name, rows in sorted(faces.items()):
            problems += shader.validate_chars(rows, "%s %s %s" % (tier, layer, name))
    if problems:
        return None, problems

    worn, icons = {}, {}
    for tier in ladder:
        animated = tier in palettes.ANIMATED
        frames = palettes.FRAME_COUNT if animated else 1
        for layer in (1, 2):
            faces = blocks.get((tier, "l%d" % layer))
            if not faces:
                problems.append("%s has no layer %d art" % (tier, layer))
                continue
            grid, issues = role_sheet(faces, layer)
            problems += ["%s layer %d: %s" % (tier, layer, i) for i in issues]
            for frame in range(frames):
                worn[(tier, layer, frame)] = render(grid, tier, frame)
        pieces = blocks.get((tier, "icon"), {})
        for piece in PIECES:
            if piece not in pieces:
                problems.append("%s has no %s icon art" % (tier, piece))
                continue
            grid = [list(row) for row in shader.shade(pieces[piece])]
            icons[(tier, piece)] = stack([render(grid, tier, f) for f in range(frames)])
        for name in pieces:
            if name not in PIECES:
                problems.append("%s declares an icon for %r, which is not a slot" % (tier, name))
    return (worn, icons, ladder), problems


# --------------------------------------------------------------- checking ---
def check(worn, icons, ladder):
    bad = []
    heads, hats, shown = [], [], []
    region_masks, icon_masks = {}, {}

    for tier in ladder:
        animated = tier in palettes.ANIMATED
        frames = palettes.FRAME_COUNT if animated else 1
        one = worn[(tier, 1, 0)]
        two = worn[(tier, 2, 0)]

        # 1. no paint where the model never samples, on every layer and frame
        for layer in (1, 2):
            for frame in range(frames):
                sheet = worn[(tier, layer, frame)]
                if sheet.size != (64, 32):
                    bad.append("%s layer %d frame %d is %dx%d, must be 64x32"
                               % (tier, layer, frame, sheet.width, sheet.height))
                for region in net.REGIONS:
                    stray = count_outside_net(sheet, region)
                    if stray:
                        bad.append("%s layer %d frame %d %s: %d px the model never samples"
                                   % (tier, layer, frame, region, stray))
        # 6. the inner model stays empty where it is never drawn
        for frame in range(frames):
            for region in ("head", "hat", "arms", "spare"):
                got = count(worn[(tier, 2, frame)], net.REGIONS[region])
                if got:
                    bad.append("%s layer 2 frame %d %s: %d px, must be empty"
                               % (tier, frame, region, got))

        # 2. every tier has its own silhouette
        for region in ("head", "hat", "body", "arms", "legs"):
            region_masks.setdefault("layer 1 " + region, {}).setdefault(
                mask(one, net.REGIONS[region]), []).append(tier)
        for region in ("body", "legs"):
            region_masks.setdefault("layer 2 " + region, {}).setdefault(
                mask(two, net.REGIONS[region]), []).append(tier)

        # 3. the helmet grows along the ladder
        head, hat = count_in_net(one, "head"), count_in_net(one, "hat")
        heads.append(head)
        hats.append(hat)
        shown.append("%s %d/%d" % (tier, head, hat))
        cap = (HEAD_CAP_GILDED if tier == "gilded"
               else HEAD_CAP_HEAVY if tier in HEAVY
               else HEAD_CAP_ALIGNED if tier in ALIGNED
               else HEAD_CAP_CONVENTIONAL)
        if head < HEAD_FLOOR or head > cap:
            bad.append("%s skull coverage %d px, wanted %d-%d" % (tier, head, HEAD_FLOOR, cap))
        if hat < HAT_MIN:
            bad.append("%s projects no helmet silhouette: %d px, needs %d" % (tier, hat, HAT_MIN))
        elif hat > HAT_MAX:
            bad.append("%s outer shell is a box: %d px, capped %d" % (tier, hat, HAT_MAX))
        elif tier not in HEAVY and hat > HAT_LIGHT_MAX:
            bad.append("%s outer shell too bulky for a non-Heavy tier: %d px, capped %d"
                       % (tier, hat, HAT_LIGHT_MAX))

        # 3b. and stays inside its own rung of the ladder
        window = WINDOWS.get(tier)
        if window:
            hl, hh, tl, th = window
            if not hl <= head <= hh:
                bad.append("%s skull %d px is off its rung of the ladder, wanted %d-%d"
                           % (tier, head, hl, hh))
            if not tl <= hat <= th:
                bad.append("%s shell %d px is off its rung of the ladder, wanted %d-%d"
                           % (tier, hat, tl, th))

        # 3c. the outer shell never hangs in front of the face
        for face, limit in sorted(SHELL_ROWS.items()):
            ox, oy, fw, fh = net.FACES["hat"][face]
            low = [(x, y) for y in range(limit, fh) for x in range(fw)
                   if opaque(one, ox + x, oy + y)]
            if low:
                bad.append("%s shell paints hat.%s below row %d, where it would hang "
                           "in front of the face: %s"
                           % (tier, face, limit - 1,
                              " ".join("r%dc%d" % (y, x) for x, y in low[:10])))

        # 4. torso and sleeves
        for region, low, high in (("body", BODY_MIN, BODY_MAX), ("arms", ARMS_MIN, ARMS_MAX)):
            got = count_in_net(one, region)
            if got < low or got > high:
                bad.append("%s layer 1 %s %d px, wanted %d-%d" % (tier, region, got, low, high))

        # 5. boots stay on the ankle and sole
        boots = count(one, net.REGIONS["legs"])
        if boots < BOOTS_MIN or boots > BOOTS_MAX:
            bad.append("%s boot coverage %d px, wanted %d-%d" % (tier, boots, BOOTS_MIN, BOOTS_MAX))
        spill = [(x, y) for y in range(16, 32) for x in range(16)
                 if opaque(one, x, y) and not boot_territory(x, y)]
        if spill:
            bad.append("%s boots paint outside the cuff and sole: %s"
                       % (tier, " ".join("(%d,%d)" % p for p in spill[:12])))

        # 7. leggings are a belt and greaves
        for region, low, high in (("body", L2_BODY_MIN, L2_BODY_MAX),
                                  ("legs", L2_LEGS_MIN, L2_LEGS_MAX)):
            got = count_in_net(two, region)
            if got < low or got > high:
                bad.append("%s layer 2 %s %d px, wanted %d-%d" % (tier, region, got, low, high))

        # 8. palettes match the design language
        colours = palette_of(one, whole(one)) | palette_of(two, whole(two))
        low, high = ANIMATED_PALETTE if animated else STATIC_PALETTE
        if not low <= len(colours) <= high:
            bad.append("%s palette %d colours, wanted %d-%d" % (tier, len(colours), low, high))

        # 9. animation is a shimmer, so every frame shares one silhouette
        for layer in (1, 2):
            names = tuple(net.REGIONS) if layer == 1 else ("body", "legs")
            for region in names:
                first = mask(worn[(tier, layer, 0)], net.REGIONS[region])
                for frame in range(1, frames):
                    if mask(worn[(tier, layer, frame)], net.REGIONS[region]) != first:
                        bad.append("%s layer %d %s frame %d changes shape"
                                   % (tier, layer, region, frame))

        # --- icons -----------------------------------------------------------
        by_mask = {}
        for piece in PIECES:
            icon = icons[(tier, piece)]
            if icon.size != (16, 16 * frames):
                bad.append("%s %s icon is %dx%d, wanted 16x%d"
                           % (tier, piece, icon.width, icon.height, 16 * frames))
            shape = mask(icon, icon_frame(0))
            by_mask.setdefault(shape, []).append(piece)
            icon_masks.setdefault(piece, {}).setdefault(shape, []).append(tier)

            body = set()
            for layer, region in AREAS[piece]:
                body |= palette_of(worn[(tier, layer, 0)], net.REGIONS[region])
            ink = palette_of(icon, icon_frame(0))
            common = ink & body
            where = "%s %s" % (tier, piece)
            if len(common) < SHARED_MIN:
                bad.append("%s icon shares %d colours with the body, needs %d"
                           % (where, len(common), SHARED_MIN))
            else:
                if len(common) / len(ink) < ICON_ON_BODY:
                    bad.append("%s icon uses colours the armour does not: %d of %d icon colours"
                               % (where, len(common), len(ink)))
                if len(common) / len(body) < BODY_IN_ICON:
                    bad.append("%s icon is missing the armour colours: %d of %d worn colours"
                               % (where, len(common), len(body)))

            covered = count(icon, icon_frame(0))
            if not ICON_COVERAGE[0] <= covered <= ICON_COVERAGE[1]:
                bad.append("%s icon coverage %d px, wanted %d-%d"
                           % (where, covered, ICON_COVERAGE[0], ICON_COVERAGE[1]))
            if piece in TOP_HEAVY:
                top = count(icon, (0, 0, 16, 8))
                bottom = count(icon, (0, 8, 16, 8))
                if top < bottom:
                    bad.append("%s icon is bottom-heavy: %d above the middle, %d below"
                               % (where, top, bottom))
            if piece in PAIRED and not has_gap(icon):
                bad.append("%s icon shows one leg where it should show two" % where)
            for frame in range(1, frames):
                if mask(icon, icon_frame(frame)) != shape:
                    bad.append("%s icon frame %d changes shape" % (where, frame))
        for shape, pieces in by_mask.items():
            if len(pieces) > 1:
                bad.append("%s pieces share one silhouette: %s" % (tier, " = ".join(pieces)))

    for region, masks in sorted(region_masks.items()):
        for shape, tiers in masks.items():
            if len(tiers) > 1:
                bad.append("%s is the same shape on %s" % (region, ", ".join(tiers)))
    for piece, masks in sorted(icon_masks.items()):
        for shape, tiers in masks.items():
            if len(tiers) > 1:
                bad.append("%s icon is the same shape on %s" % (piece, ", ".join(tiers)))

    digests = {}
    for (tier, piece), icon in icons.items():
        raw = bytearray()
        for y in range(16):
            for x in range(16):
                r, g, b, a = icon.getpixel((x, y))
                raw += bytes((r, g, b, a) if a else (0, 0, 0, 0))
        digests.setdefault(hashlib.sha256(bytes(raw)).hexdigest(), []).append(
            "%s_%s" % (tier, piece))
    for _, names in digests.items():
        if len(names) > 1:
            bad.append("item sprites are byte-identical: %s" % ", ".join(names))

    for index in range(1, len(heads)):
        if heads[index] < heads[index - 1]:
            bad.append("the helmet shrinks as the ladder rises: %s" % " ".join(shown))
            break
    for index in range(1, len(hats)):
        if hats[index] < hats[index - 1]:
            bad.append("the crest shrinks as the ladder rises: %s" % " ".join(shown))
            break
    if len(heads) == len(palettes.LADDER) and heads[-1] - heads[0] < HEAD_GROWTH_MIN:
        bad.append("the helmet grows only %d px along the ladder, needs %d: %s"
                   % (heads[-1] - heads[0], HEAD_GROWTH_MIN, " ".join(shown)))
    return bad


def boot_territory(x, y):
    return (8 <= x <= 11 and 16 <= y <= 19) or y >= BOOT_CUFF_TOP_ROW


def has_gap(icon):
    for y in range(PAIR_BAND_TOP, 16):
        runs, inside = 0, False
        for x in range(16):
            painted = opaque(icon, x, y)
            if painted and not inside:
                runs += 1
            inside = painted
        if runs >= 2:
            return True
    return False


# ----------------------------------------------------------------- report ---
def report(worn, icons, ladder):
    rows = []
    for tier in ladder:
        one, two = worn[(tier, 1, 0)], worn[(tier, 2, 0)]
        colours = palette_of(one, whole(one)) | palette_of(two, whole(two))
        rows.append("%-21s head %3d hat %3d body %3d arms %3d boot %3d | "
                    "l2body %3d l2legs %3d | pal %2d | %s"
                    % (tier, count_in_net(one, "head"), count_in_net(one, "hat"),
                       count_in_net(one, "body"), count_in_net(one, "arms"),
                       count(one, net.REGIONS["legs"]),
                       count_in_net(two, "body"), count_in_net(two, "legs"),
                       len(colours),
                       " ".join("%s%d" % (p[0], count(icons[(tier, p)], icon_frame(0)))
                                for p in PIECES)))
    return "\n".join(rows)


def write(worn, icons, base):
    layers = os.path.join(base, "models", "armor")
    items = os.path.join(base, "item")
    for directory in (layers, items):
        if not os.path.isdir(directory):
            os.makedirs(directory)
    written = []
    for (tier, layer, frame), image in sorted(worn.items()):
        animated = tier in palettes.ANIMATED
        name = ("%s_layer_%d_%d.png" % (tier, layer, frame) if animated
                else "%s_layer_%d.png" % (tier, layer))
        image.save(os.path.join(layers, name))
        written.append(name)
    for (tier, piece), image in sorted(icons.items()):
        name = "%s_%s.png" % (tier, piece)
        image.save(os.path.join(items, name))
        written.append(name)
        meta = os.path.join(items, name + ".mcmeta")
        if tier in palettes.ANIMATED:
            with io.open(meta, "w", encoding="utf-8", newline="\n") as handle:
                json.dump({"animation": {"frametime": 4, "interpolate": True}},
                          handle, indent=2)
                handle.write("\n")
        elif os.path.isfile(meta):
            os.remove(meta)
    return written


def main(argv):
    only = None
    if "--only" in argv:
        only = set(argv[argv.index("--only") + 1].split(","))
    art = ART_DIR
    if "--art" in argv:
        art = os.path.join(ROOT, argv[argv.index("--art") + 1])
    built, problems = build(only, art)
    if problems:
        print("ART PROBLEMS (%d)" % len(problems))
        for problem in problems[:80]:
            print("  " + problem)
        return 1
    worn, icons, ladder = built
    print(report(worn, icons, ladder))
    bad = check(worn, icons, ladder)
    print()
    if bad:
        print("CONTRACT VIOLATIONS (%d)" % len(bad))
        for problem in bad[:80]:
            print("  " + problem)
    else:
        print("contract: all checks pass (%d worn sheets, %d icons)" % (len(worn), len(icons)))
    if "--out" in argv:
        base = os.path.join(ROOT, argv[argv.index("--out") + 1])
        names = write(worn, icons, base)
        print("wrote %d files into %s" % (len(names), base))
        return 1 if bad else 0
    if only is not None:
        return 1 if bad else 0
    if "--write" in argv and not bad:
        names = write(worn, icons, PRODUCTION)
        print("wrote %d files into src/main/resources" % len(names))
    elif "--preview" in argv:
        names = write(worn, icons, PREVIEW)
        print("wrote %d files into build/visual-preview" % len(names))
    elif "--write" in argv:
        print("refusing to write while the contract is violated")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
