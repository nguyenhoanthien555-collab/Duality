import os, sys
sys.path.insert(0, os.path.join("tools", "armor"))
import artparse, shader, net, palettes
blocks = artparse.parse(artparse.art_files(".armor_work/heavy_equilibrium/art"))
seen = {}
for (tier, layer), faces in sorted(blocks.items()):
    if layer == "icon":
        continue
    for name, rows in sorted(faces.items()):
        for y, row in enumerate(shader.shade(rows)):
            for x, r in enumerate(row):
                if r != ".":
                    seen.setdefault(r, []).append("%s %s r%dc%d" % (layer, name, y, x))
print("present:", "".join(sorted(seen, key=palettes.ROLES.index)))
print("missing:", [r for r in palettes.ROLES if r not in seen])
for r in palettes.ROLES:
    print("  %s %4d  %s" % (r, len(seen.get(r, [])), seen.get(r, ["--"])[0]))
