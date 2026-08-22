"""Per-tier alpha signature of one region, as bare outlines, for all eleven tiers."""
import sys, os
sys.path.insert(0, os.path.join("tools", "armor"))
import artparse, palettes

REGION_FACES = {
    "l1 arms": ("l1", ["arms.top", "arms.bottom", "arms.front", "arms.right", "arms.left", "arms.back"]),
    "l1 legs": ("l1", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
    "l2 body": ("l2", ["body.top", "body.bottom", "body.front", "body.right", "body.left", "body.back"]),
    "l2 legs": ("l2", ["legs.top", "legs.bottom", "legs.front", "legs.right", "legs.left", "legs.back"]),
}
layer, faces = REGION_FACES[sys.argv[1] + " " + sys.argv[2]]
only = sys.argv[3].split(",") if len(sys.argv) > 3 else palettes.LADDER
blocks = artparse.parse(artparse.art_files(os.path.join("tools", "armor", "art")))

def outline(rows, w, h):
    out = []
    for i in range(h):
        r = rows[i] if rows and i < len(rows) else "." * w
        out.append("".join("#" if c != "." else "." for c in r))
    return out

for tier in only:
    got = blocks.get((tier, layer), {})
    cols = []
    for face in faces:
        rows = got.get(face)
        w = 4 if (".right" in face or ".left" in face or "arms" in face or "legs" in face) else 8
        if face.endswith(".top") or face.endswith(".bottom"):
            h = 4
        else:
            h = 12
        if rows:
            w, h = len(rows[0]), len(rows)
        cols.append((face.split(".")[1], outline(rows, w, h), w, h))
    hi = max(c[3] for c in cols)
    print("--- %s" % tier)
    print("   " + " ".join(n[:c[2]].ljust(c[2]) for n, _, _, _ in [(c[0], 0, 0, 0) for c in cols]))
    for i in range(hi):
        print("%2d " % i + " ".join((c[1][i] if i < len(c[1]) else " " * c[2]) for c in cols))
