"""The vanilla 64x32 humanoid net, expressed as faces rather than as regions.

Every test in ArmorSilhouetteTest measures *regions* -- head, hat, body, arms,
legs -- because that is what the game samples per slot.  Art, though, is not
authored per region; a region is a box unwrapped into a cross and only its six
faces are surfaces anybody can draw on.  So this module owns the mapping from
face to rectangle, and the art files are written one face at a time.

Anything outside these rectangles is never sampled by the player model, so the
builder leaves it transparent and never offers a way to paint it.
"""

SHEET_W, SHEET_H = 64, 32

# box -> face -> (x, y, w, h) in the 64x32 sheet.
FACES = {
    "head": {
        "top":    (8, 0, 8, 8),
        "bottom": (16, 0, 8, 8),
        "right":  (0, 8, 8, 8),
        "front":  (8, 8, 8, 8),
        "left":   (16, 8, 8, 8),
        "back":   (24, 8, 8, 8),
    },
    "hat": {
        "top":    (40, 0, 8, 8),
        "bottom": (48, 0, 8, 8),
        "right":  (32, 8, 8, 8),
        "front":  (40, 8, 8, 8),
        "left":   (48, 8, 8, 8),
        "back":   (56, 8, 8, 8),
    },
    "body": {
        "top":    (20, 16, 8, 4),
        "bottom": (28, 16, 8, 4),
        "right":  (16, 20, 4, 12),
        "front":  (20, 20, 8, 12),
        "left":   (28, 20, 4, 12),
        "back":   (32, 20, 8, 12),
    },
    "arms": {
        "top":    (44, 16, 4, 4),
        "bottom": (48, 16, 4, 4),
        "right":  (40, 20, 4, 12),
        "front":  (44, 20, 4, 12),
        "left":   (48, 20, 4, 12),
        "back":   (52, 20, 4, 12),
    },
    "legs": {
        "top":    (4, 16, 4, 4),
        "bottom": (8, 16, 4, 4),
        "right":  (0, 20, 4, 12),
        "front":  (4, 20, 4, 12),
        "left":   (8, 20, 4, 12),
        "back":   (12, 20, 4, 12),
    },
}

FACE_ORDER = ("top", "bottom", "right", "front", "left", "back")

# The regions the Java tests measure, so the report can speak their language.
REGIONS = {
    "head":  (0, 0, 32, 16),
    "hat":   (32, 0, 32, 16),
    "legs":  (0, 16, 16, 16),
    "body":  (16, 16, 24, 16),
    "arms":  (40, 16, 16, 16),
    "spare": (56, 16, 8, 16),
}

# Which boxes each layer is allowed to carry.  Layer 2 is the inner model, which
# draws the body and both legs and nothing else, so paint anywhere else on it is
# invisible and the builder refuses it.
LAYER_BOXES = {1: ("head", "hat", "body", "arms", "legs"), 2: ("body", "legs")}


def region_net(region):
    """The sub-rectangles of a region the model actually samples."""
    if region == "spare":
        return []
    return list(FACES[region].values())


def net_pixels(region):
    return sum(w * h for _, _, w, h in region_net(region))
