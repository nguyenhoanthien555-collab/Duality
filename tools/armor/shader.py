"""Turns authored structure into shaded material.

The art files describe *construction*: where a plate is, where a plate ends,
where one plate laps over the next, where a rivet sits, where a strap crosses,
where an accent is set into the metal.  They do not name colours, and
deliberately -- a harness reads as forged steel because every plate on it is lit
by the same lamp, and hand-picking shades eleven times over is how that
consistency gets lost.

The lighting model is deliberately shallow: a material has one body tone, and the
*edges of the armour mass* catch the light.  Anything cleverer (falloff down the
length of a run, horizontal gradients across a face) reads as noise at eight
pixels across, because two rules end up firing on the same pixel and the plate
dissolves into speckle.  So: body tone, rim above, shadow below, and the
authored structure carries everything else.

Vocabulary
----------
``.``  nothing
``#``  forged plate
``+``  raised plate: a boss, a ridge, a knuckle -- catches the light
``-``  lap line: where one plate overlaps the next
``_``  recess: a fuller, a slot, a flute
``~``  void: the dark gap between two plates
``o``  rivet head
``=``  trim band worked into the plate
``:``  leather strap
``;``  strap edge, in shadow
``*``  accent set in the plate, light ramp
``%``  accent set in the plate, dark ramp

Any explicit role letter (K D S M L H t T W u a A G b B N) passes through
untouched, for the handful of places where the model needs overriding by hand.
"""

from palettes import ROLES

STRUCTURE = set(".#+-_~o=:;*%")
EXPLICIT = set(ROLES)
LEGAL = STRUCTURE | EXPLICIT
SOLID = LEGAL - {"."}

# material -> (body, lit rim, shadowed lip).  A rim only applies where the
# armour mass itself ends; a trim band running across a breastplate keeps its
# body tone, because the plate does not stop there.
BODY = {
    "#": ("M", "H", "D"),
    "+": ("L", "H", "S"),
    "-": ("S", "S", "S"),
    "_": ("D", "D", "D"),
    "~": ("K", "K", "K"),
    "o": ("H", "H", "H"),
    "=": ("T", "W", "t"),
    ":": ("u", "u", "u"),
    ";": ("K", "K", "K"),
    "*": ("A", "G", "a"),
    "%": ("B", "N", "b"),
}

# Sides of the mass: left catches the lamp, right falls away.
SIDE_LIT = {"#": "L", "+": "H", "=": "W", "*": "G", "%": "N"}
SIDE_DIM = {"#": "S", "+": "M", "=": "t", "*": "a", "%": "b"}


def _filled(rows, x, y, w, h):
    if x < 0 or y < 0 or x >= w or y >= h:
        return False
    return rows[y][x] != "."


def shade(rows):
    """One face of authored structure -> the same face as roles."""
    h = len(rows)
    w = len(rows[0]) if h else 0
    return ["".join(_role(rows, x, y, w, h) for x in range(w)) for y in range(h)]


def _role(rows, x, y, w, h):
    ch = rows[y][x]
    if ch == ".":
        return "."
    if ch in EXPLICIT:
        return ch
    body, rim, lip = BODY[ch]
    if not _filled(rows, x, y - 1, w, h):
        return rim
    if not _filled(rows, x, y + 1, w, h):
        return lip
    if not _filled(rows, x - 1, y, w, h):
        return SIDE_LIT.get(ch, body)
    if not _filled(rows, x + 1, y, w, h):
        return SIDE_DIM.get(ch, body)
    return body


def validate_chars(rows, where):
    problems = []
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch not in LEGAL:
                problems.append("%s row %d col %d: %r is not a structure character"
                                % (where, y, x, ch))
    return problems
