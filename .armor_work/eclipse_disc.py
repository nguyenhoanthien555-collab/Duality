"""Second pass on eclipse: dark disc, bright corona, and no banded limbs.

The palette declares this tier as void-violet plate with a *white corona light*
and a *gold ring* -- so both accent ramps here are bright.  The first draft used
`%` for the disc and `*` for the ring around it, which set two bright materials
against each other: the breast read as one pale block rather than a ring, and the
limbs, which alternated `*` and `%` rows all the way down, came out as cream
horizontal banding -- the exact failure the brief forbids.

So the disc becomes `~`, the void.  A dark disc inside a bright corona is what an
eclipse looks like, and it costs nothing in coverage because `~` is painted: every
edit below swaps one painted character for another, so the alpha masks, the region
budgets and the ladder windows are all untouched by this pass.  Only colour moves.

On each limb the stack of accent rows collapses to one void-centred ring at one
joint, with the plate between rings given a ray channel (`_`) instead of blank
steel, so there is a single accent event per limb rather than a set of stripes.

The chestplate and boots icons carried the same inversion and are corrected the
same way.
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import artpatch

PATH = os.path.join("tools", "armor", "art", "99_eclipse.art")

ROWS = [
    # The eclipse itself: white corona annulus, void disc, gold rays out of it.
    # `%` keeps its three roles from rows 0, 9 and 11, which are the rays.
    ("eclipse l1 body.front", {2: "#*~~~~*#", 3: "#*~~~~*#", 4: "#*~~~~*#"}),
    ("eclipse l1 body.right", {2: "#*~#", 3: "#*~#", 4: "#*~#"}),
    ("eclipse l1 body.back", {2: "#*~==~*#", 3: "#*~==~*#", 4: "#*~==~*#"}),

    # One corona ring at the pauldron; below it the rerebrace and vambrace carry a
    # ray channel that widens as it runs away from the ring.
    ("eclipse l1 arms.front", {3: "#~~#", 6: "#_##", 7: "#__#", 8: "#__#"}),
    ("eclipse l1 arms.right", {3: "#~~#", 6: "##_#", 7: "#__#", 8: "#__#"}),
    ("eclipse l1 arms.back", {3: "#~~#", 6: "#_##", 7: "#__#", 8: "#__#"}),

    # One ring at the ankle: corona on the outside of the boot, gold at the back.
    ("eclipse l1 legs.front", {7: "#~~#"}),
    ("eclipse l1 legs.right", {7: "#~~#", 8: "#**#"}),

    # Two rings on the leg harness -- corona at the cuisse, gold at the greave --
    # each void-centred, with the poleyn boss left plain between them.
    ("eclipse l2 legs.front", {2: "#~~#", 7: "#%%#", 8: "#~~#", 9: "#%%#"}),
    ("eclipse l2 legs.right", {2: "#~~#", 7: "#%%#", 8: "#~~#", 9: "#%%#"}),
    ("eclipse l2 legs.back", {2: "#~~#", 8: "#~~#"}),

    # The belt echoes the breast: gold band over a corona ring with a void centre.
    ("eclipse l2 body.front", {5: ".#*~~*#."}),
]

# Icons: same inversion, same fix.  `~` is the only source of K in the worn art,
# so a void disc in the icon is a colour the worn regions genuinely emit.
ICONS = {
    # Corona annulus around a void disc, gold rays above it and running down onto
    # the plackart.
    "eclipse icon chestplate": {
        3: ".KLMMLNNNNLMMLK.",
        5: ".KLMMLGKKGLMMLK.",
        6: ".KLMMLGKKGLMMLK.",
        8: "..KMMLBBBBLMMK..",
    },
    # The ankle ring, drawn with `A` -- layer 1 legs never puts a `*` on a rim or a
    # left edge, so it emits A but not G, and an icon may only use what it emits.
    "eclipse icon boots": {
        7: ".KLAALK..KLAALK.",
        8: ".KLKKLK..KLKKLK.",
        9: ".KLAALK..KLAALK.",
    },
}


def main():
    text = artpatch.load(PATH)
    for block, edits in ROWS + sorted(ICONS.items()):
        for index, value in sorted(edits.items()):
            got = artpatch.rows(text, block)
            if len(got[index]) != len(value):
                raise SystemExit("%s row %d: %r is %d wide, block is %d"
                                 % (block, index, value, len(value), len(got[index])))
            # This pass must never move a pixel -- only recolour one.
            before = [c != "." for c in got[index]]
            after = [c != "." for c in value]
            if before != after:
                raise SystemExit("%s row %d: alpha would change, %r -> %r"
                                 % (block, index, got[index], value))
            text = artpatch.set_row(text, block, index, value)
    artpatch.save(PATH, text)
    print("patched %s" % PATH)


if __name__ == "__main__":
    main()
