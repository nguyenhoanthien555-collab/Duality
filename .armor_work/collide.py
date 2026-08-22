"""Print the actual .art rows for every face inside a colliding region, side by side."""
import sys, os
sys.path.insert(0, os.path.join("tools", "armor"))
import artparse

REGION_FACES = {
    "l1 arms":  ("l1", ["arms.top", "arms.bottom", "arms.front", "arms.right", "arms.left", "arms.back"]),
    "l1 legs":  ("l1", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
    "l2 body":  ("l2", ["body.top", "body.bottom", "body.front", "body.right", "body.left", "body.back"]),
    "l2 legs":  ("l2", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
}

blocks = artparse.parse(artparse.art_files(os.path.join("tools", "armor", "art")))
region = sys.argv[1] + " " + sys.argv[2]
tiers = sys.argv[3].split(",")
layer, faces = REGION_FACES[region]

for face in faces:
    got = [(t, blocks.get((t, layer), {}).get(face)) for t in tiers]
    if not any(r for _, r in got):
        continue
    print("=== %s" % face)
    width = max((len(r[0]) for _, r in got if r), default=4)
    print("   " + "  ".join(t[:width].ljust(width) for t, _ in got))
    height = max((len(r) for _, r in got if r), default=0)
    for i in range(height):
        cells = []
        for _, rows in got:
            cells.append((rows[i] if rows and i < len(rows) else "-" * width).ljust(width))
        same = len(set(c.replace(".", " ").strip() and "".join("#" if ch != "." else "." for ch in c) for c in cells)) == 1
        print("%2d %s   %s" % (i, "  ".join(cells), "" if same else "<< differs"))
    print()
