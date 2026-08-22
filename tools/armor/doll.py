"""An accurate paper doll: the armour layers composited at the inflations the game uses.

``preview.py``'s original doll pasted every face at one pixel per model unit, which
makes the two armour shells land co-planar with the skin.  That is exactly where the
worst class of armour bug hides, because the shells are *not* co-planar:

    layer 2 (inner model, leggings)   CubeDeformation(0.5)      -> +0.5
    layer 1 (outer model)             CubeDeformation(1.0)      -> +1.0
    layer 1 `hat` part                1.0 + .extend(0.5)        -> +1.5
    either model's legs               deformation.extend(-0.1)  -> +0.9 outer, +0.4 inner

The legs are the odd ones out because ``HumanoidArmorModel.createBodyLayer`` replaces
them with a slightly slimmer box, which is what keeps a boot (outer, +0.9) from
z-fighting the legging (inner, +0.4) it is worn over.

So a filled ``hat`` face on layer 1 is not a snug helmet: it is an 11x11x11 shell
around an 8x8x8 skull, standing a unit and a half proud of the head on every side.
Rendering it co-planar hides that; rendering it at the real inflation makes it
obvious at a glance.

Everything here is measured in model units and rasterised at ``SS`` sub-pixels per
unit.  ``SS`` is 10 rather than something tidier because that is the smallest value
that puts all five inflations on a whole sub-pixel, and a doll whose shells are
rounded to the nearest pixel is a doll that cannot be trusted about overhang.
"""

from PIL import Image

SS = 10  # sub-pixels per model unit; 10 is the smallest that makes every
         # inflation the game uses -- 0.4, 0.5, 0.9, 1.0, 1.5 -- a whole sub-pixel

# --- the vanilla 64x32 net, as (x, y, w, h) per face -------------------------
HEAD = dict(top=(8, 0, 8, 8), bottom=(16, 0, 8, 8), right=(0, 8, 8, 8),
            front=(8, 8, 8, 8), left=(16, 8, 8, 8), back=(24, 8, 8, 8))
HAT = {k: (x + 32, y, w, h) for k, (x, y, w, h) in HEAD.items()}
BODY = dict(top=(20, 16, 8, 4), bottom=(28, 16, 8, 4), right=(16, 20, 4, 12),
            front=(20, 20, 8, 12), left=(28, 20, 4, 12), back=(32, 20, 8, 12))
ARM = dict(top=(44, 16, 4, 4), bottom=(48, 16, 4, 4), right=(40, 20, 4, 12),
           front=(44, 20, 4, 12), left=(48, 20, 4, 12), back=(52, 20, 4, 12))
LEG = dict(top=(4, 16, 4, 4), bottom=(8, 16, 4, 4), right=(0, 20, 4, 12),
           front=(4, 20, 4, 12), left=(8, 20, 4, 12), back=(12, 20, 4, 12))

# --- the humanoid, in model units, front view, figure top-left at (0, 0) -----
# x runs 0..16 across the figure, y runs 0..32 down it.  These are the *bare*
# boxes; a layer inflates them outwards by its own deformation.
BOXES = {
    "head":      (4.0, 0.0, 8.0, 8.0),
    "body":      (4.0, 8.0, 8.0, 12.0),
    "right_arm": (0.0, 8.0, 4.0, 12.0),
    "left_arm":  (12.0, 8.0, 4.0, 12.0),
    "right_leg": (4.0, 20.0, 4.0, 12.0),
    "left_leg":  (8.0, 20.0, 4.0, 12.0),
}
MARGIN = 3.0          # room for the widest shell (the hat, at +1.5)
CANVAS = (16.0 + 2 * MARGIN, 32.0 + 2 * MARGIN)

# Verified against LayerDefinitions and HumanoidArmorModel in 1.20.1.
INNER, OUTER, HAT_EXTEND = 0.5, 1.0, 1.5
LEG_INNER, LEG_OUTER = 0.4, 0.9

SKIN = (224, 178, 140, 255)
SKIN_SHADE = (186, 140, 106, 255)


def _px(units):
    v = units * SS
    assert abs(v - round(v)) < 1e-6, "%r is not a whole sub-pixel at SS=%d" % (units, SS)
    return int(round(v))


def _crop(sheet, box):
    x, y, w, h = box
    return sheet.crop((x, y, x + w, y + h))


def _blit(canvas, sheet, face_box, unit_box, inflate, mirror=False):
    """Paste one face, scaled to the box that face's part occupies once inflated."""
    x, y, w, h = unit_box
    face = _crop(sheet, face_box)
    if mirror:
        face = face.transpose(Image.FLIP_LEFT_RIGHT)
    tw, th = _px(w + 2 * inflate), _px(h + 2 * inflate)
    if tw <= 0 or th <= 0:
        return
    face = face.resize((tw, th), Image.NEAREST)
    canvas.alpha_composite(face, (_px(x + MARGIN - inflate), _px(y + MARGIN - inflate)))


def _bare(canvas):
    for name, (x, y, w, h) in BOXES.items():
        px, py = _px(x + MARGIN), _px(y + MARGIN)
        pw, ph = _px(w), _px(h)
        canvas.paste(SKIN, (px, py, px + pw, py + ph))
        canvas.paste(SKIN_SHADE, (px, py + ph - SS, px + pw, py + ph))


def front_back(l1, l2, face="front", slots=("head", "chest", "legs", "feet")):
    """A front or back elevation.  ``slots`` picks which armour pieces to wear."""
    canvas = Image.new("RGBA", (_px(CANVAS[0]), _px(CANVAS[1])), (0, 0, 0, 0))
    _bare(canvas)
    mir = face in ("front", "back")

    # Draw order follows the game: inner model first, then the outer over it.
    if "legs" in slots:
        _blit(canvas, l2, BODY[face], BOXES["body"], INNER)
        _blit(canvas, l2, LEG[face], BOXES["right_leg"], LEG_INNER)
        _blit(canvas, l2, LEG[face], BOXES["left_leg"], LEG_INNER, mirror=mir)
    if "feet" in slots:
        _blit(canvas, l1, LEG[face], BOXES["right_leg"], LEG_OUTER)
        _blit(canvas, l1, LEG[face], BOXES["left_leg"], LEG_OUTER, mirror=mir)
    if "chest" in slots:
        _blit(canvas, l1, BODY[face], BOXES["body"], OUTER)
        _blit(canvas, l1, ARM[face], BOXES["right_arm"], OUTER)
        _blit(canvas, l1, ARM[face], BOXES["left_arm"], OUTER, mirror=mir)
    if "head" in slots:
        _blit(canvas, l1, HEAD[face], BOXES["head"], OUTER)
        # The one that actually catches the bug: a unit and a half proud.
        _blit(canvas, l1, HAT[face], BOXES["head"], HAT_EXTEND)
    return canvas


def profile(l1, l2, which="right", slots=("head", "chest", "legs", "feet")):
    """A side elevation, so pauldron, fauld and greave depth read as depth."""
    depth = {"head": (4.0, 0.0, 8.0, 8.0), "body": (6.0, 8.0, 4.0, 12.0),
             "arm": (5.5, 8.0, 4.0, 12.0), "leg": (6.0, 20.0, 4.0, 12.0)}
    canvas = Image.new("RGBA", (_px(CANVAS[0]), _px(CANVAS[1])), (0, 0, 0, 0))
    for key in ("head", "body", "leg"):
        x, y, w, h = depth[key]
        px, py, pw, ph = _px(x + MARGIN), _px(y + MARGIN), _px(w), _px(h)
        canvas.paste(SKIN, (px, py, px + pw, py + ph))
        canvas.paste(SKIN_SHADE, (px, py + ph - SS, px + pw, py + ph))
    if "legs" in slots:
        _blit(canvas, l2, BODY[which], depth["body"], INNER)
        _blit(canvas, l2, LEG[which], depth["leg"], LEG_INNER)
    if "feet" in slots:
        _blit(canvas, l1, LEG[which], depth["leg"], LEG_OUTER)
    if "chest" in slots:
        _blit(canvas, l1, BODY[which], depth["body"], OUTER)
        _blit(canvas, l1, ARM[which], depth["arm"], OUTER)
    if "head" in slots:
        _blit(canvas, l1, HEAD[which], depth["head"], OUTER)
        _blit(canvas, l1, HAT[which], depth["head"], HAT_EXTEND)
    return canvas


def crown(l1, l2, slots=("head", "chest", "legs", "feet")):
    """The view down onto the shoulders and helm top, where a crest either reads or does not."""
    canvas = Image.new("RGBA", (_px(CANVAS[0]), _px(CANVAS[1])), (0, 0, 0, 0))
    body = (4.0, 12.0, 8.0, 4.0)
    px, py, pw, ph = _px(body[0] + MARGIN), _px(body[1] + MARGIN), _px(body[2]), _px(body[3])
    canvas.paste(SKIN, (px, py, px + pw, py + ph))
    if "chest" in slots:
        _blit(canvas, l1, BODY["top"], body, OUTER)
        _blit(canvas, l1, ARM["top"], (1.0, 12.0, 4.0, 4.0), OUTER)
        _blit(canvas, l1, ARM["top"], (11.0, 12.0, 4.0, 4.0), OUTER, mirror=True)
    if "head" in slots:
        _blit(canvas, l1, HEAD["top"], (4.0, 2.0, 8.0, 8.0), OUTER)
        _blit(canvas, l1, HAT["top"], (4.0, 2.0, 8.0, 8.0), HAT_EXTEND)
    return canvas
