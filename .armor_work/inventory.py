"""Reports which production armour resources the rework actually changed.

The whole armour asset set is untracked in git, so `git diff` says nothing about
92 layer sheets and 72 icons.  This diffs the pre-rework backup tarball against
what is on disk now, by content hash, and classifies every path.
"""

import hashlib
import os
import sys
import tarfile

BACKUP = os.path.join(".armor_work", "backup", "armor-art-before-rework.tgz")
ROOT = os.path.join("src", "main", "resources", "assets", "duality", "textures")
WATCH = (os.path.join(ROOT, "models", "armor"), os.path.join(ROOT, "armor"))
TIERS = ("gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
         "celestial", "equilibrium", "unholy", "heavy_celestial",
         "heavy_equilibrium", "heavy_unholy", "eclipse")
PIECES = ("helmet", "chestplate", "leggings", "boots")


def digest(data):
    return hashlib.sha256(data).hexdigest()[:12]


def icon_paths():
    out = []
    for tier in TIERS:
        for piece in PIECES:
            stem = os.path.join(ROOT, "item", "%s_%s.png" % (tier, piece))
            out.append(stem)
            out.append(stem + ".mcmeta")
    return out


def key(path):
    """Both sides are keyed relative to the textures root, as the tarball is."""
    return os.path.relpath(path, ROOT).replace("\\", "/")


def on_disk():
    now = {}
    for base in WATCH:
        for dirpath, _, names in os.walk(base):
            for name in names:
                path = os.path.join(dirpath, name)
                with open(path, "rb") as handle:
                    now[key(path)] = digest(handle.read())
    for path in icon_paths():
        if os.path.isfile(path):
            with open(path, "rb") as handle:
                now[key(path)] = digest(handle.read())
    return now


def from_backup():
    was = {}
    with tarfile.open(BACKUP) as tar:
        for member in tar.getmembers():
            if not member.isfile():
                continue
            handle = tar.extractfile(member)
            was[member.name.lstrip("./").replace("\\", "/")] = digest(handle.read())
    return was


def main():
    if not os.path.isfile(BACKUP):
        sys.exit("no backup at " + BACKUP)
    was, now = from_backup(), on_disk()
    added = sorted(set(now) - set(was))
    removed = sorted(set(was) - set(now))
    changed = sorted(p for p in set(was) & set(now) if was[p] != now[p])
    same = sorted(p for p in set(was) & set(now) if was[p] == now[p])

    for label, paths in (("CHANGED", changed), ("ADDED", added),
                         ("REMOVED", removed), ("UNCHANGED", same)):
        print("\n== %s (%d) ==" % (label, len(paths)))
        for path in paths:
            print("  " + path)
    print("\ntotal on disk: %d" % len(now))
    return 0


if __name__ == "__main__":
    sys.exit(main())
