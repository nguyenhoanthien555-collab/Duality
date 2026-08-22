"""Third pass on eclipse: the limbs get rays, not rings.

A corona ring works on the breast, which is eight pixels wide and can hold an
annulus.  On an arm or a greave -- four pixels wide -- a ring is its top row and
its bottom row and nothing else, so at magnification it reads as two horizontal
bars.  That is the banding failure again, arrived at from the other direction.

The motif already owns the fix: rays.  Each limb gets a bright accent column with
a void channel beside it, running the length of the plate and broken only where a
boss interrupts it.  A ray is vertical, so it cannot read as a band however small
the face gets; the corona ray runs down the cuisse and the gold ray down the
greave, which keeps the two halves of the leg harness distinct as well.

Every edit is again a painted-for-painted swap, so coverage, alpha and the ladder
windows are untouched.
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import artpatch

PATH = os.path.join("tools", "armor", "art", "99_eclipse.art")

# Ray columns alternate side between the front and the side faces, so the mirrored
# left arm is not the front arm repeated.
ROWS = [
    ("eclipse l1 arms.front", {2: "#*~#", 3: "#*~#", 4: "#*~#",
                               6: "#*~#", 7: "#*~#", 8: "#*~#"}),
    ("eclipse l1 arms.right", {2: "#~*#", 3: "#~*#", 4: "#~*#",
                               6: "#~*#", 7: "#~*#", 8: "#~*#"}),
    ("eclipse l1 arms.back", {2: "#%~#", 3: "#%~#", 4: "#%~#",
                              6: "#%~#", 7: "#%~#", 8: "#%~#"}),

    ("eclipse l1 legs.front", {6: "#*~#", 7: "#*~#", 8: "#*~#"}),
    ("eclipse l1 legs.right", {6: "#~*#", 7: "#~*#", 8: "#~*#"}),
    ("eclipse l1 legs.back", {6: "#%~#", 7: "#%~#", 8: "#%~#"}),

    # Corona ray down the cuisse, gold ray down the greave.
    ("eclipse l2 legs.front", {1: "#*~#", 2: "#*~#", 3: "#*~#",
                               7: "#%~#", 8: "#%~#", 9: "#%~#"}),
    ("eclipse l2 legs.right", {1: "#~*#", 2: "#~*#", 3: "#~*#",
                               7: "#~%#", 8: "#~%#", 9: "#~%#"}),
    ("eclipse l2 legs.back", {1: "#%~#", 2: "#%~#", 3: "#%~#",
                              7: "#%~#", 8: "#%~#", 9: "#%~#"}),
]


def main():
    text = artpatch.load(PATH)
    for block, edits in ROWS:
        for index, value in sorted(edits.items()):
            got = artpatch.rows(text, block)
            if len(got[index]) != len(value):
                raise SystemExit("%s row %d: %r is %d wide, block is %d"
                                 % (block, index, value, len(value), len(got[index])))
            if [c != "." for c in got[index]] != [c != "." for c in value]:
                raise SystemExit("%s row %d: alpha would change, %r -> %r"
                                 % (block, index, got[index], value))
            text = artpatch.set_row(text, block, index, value)
    artpatch.save(PATH, text)
    print("patched %s" % PATH)


if __name__ == "__main__":
    main()
