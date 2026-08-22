"""Prints the alpha silhouette of every tier, region by region, and flags collisions.

The uniqueness check in build.py says *that* two tiers share a shape; this says
*which rows*, so differentiating them is an edit and not a hunt.  It reads the .art
sources rather than the PNGs, because that is where the fix has to land.
"""

import os
import sys

sys.path.insert(0, os.path.join("tools", "armor"))

import artparse

LADDER = ["gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
          "celestial", "equilibrium", "unholy",
          "heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse"]

REGIONS = {
    "l1 head": ("l1", ["head.top", "head.bottom", "head.front", "head.right", "head.left", "head.back"]),
    "l1 hat": ("l1", ["hat.top", "hat.bottom", "hat.front", "hat.right", "hat.left", "hat.back"]),
    "l1 body": ("l1", ["body.top", "body.bottom", "body.front", "body.right", "body.left", "body.back"]),
    "l1 arms": ("l1", ["arms.top", "arms.bottom", "arms.front", "arms.right", "arms.left", "arms.back"]),
    "l1 legs": ("l1", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
    "l2 body": ("l2", ["body.top", "body.bottom", "body.front", "body.right", "body.left", "body.back"]),
    "l2 legs": ("l2", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
}


def mask(rows):
    return tuple("".join("#" if c != "." else "." for c in line) for line in rows)


def main(argv):
    art = argv[0] if argv else os.path.join("tools", "armor", "art")
    blocks = artparse.parse(artparse.art_files(art))
    tiers = [t for t in LADDER if (t, "l1") in blocks]

    for label, (layer, faces) in REGIONS.items():
        groups = {}
        for tier in tiers:
            slot = blocks.get((tier, layer), {})
            key = tuple(mask(slot[f]) if f in slot else () for f in faces)
            groups.setdefault(key, []).append(tier)
        dupes = [who for who in groups.values() if len(who) > 1]
        state = "OK" if not dupes else "COLLISION"
        print("%-9s %-10s %d distinct / %d tiers" % (label, state, len(groups), len(tiers)))
        for who in dupes:
            print("    shared by: %s" % ", ".join(who))
            # Name the faces that are identical across the whole colliding group, so
            # the differentiating edit has somewhere obvious to go.
            for face in faces:
                seen = {mask(blocks[(t, layer)][face]) for t in who
                        if face in blocks.get((t, layer), {})}
                if len(seen) == 1:
                    print("        identical face: %s" % face)

    print()
    for face in ("arms.top", "arms.front", "legs.front", "legs.bottom"):
        print("--- l1 %s ---" % face)
        for tier in tiers:
            slot = blocks.get((tier, "l1"), {})
            if face in slot:
                print("  %-20s %s" % (tier, "|".join(mask(slot[face]))))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
