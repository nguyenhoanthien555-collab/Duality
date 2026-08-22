"""Reads the .art files: authored structure, one face at a time.

    @ gilded l1 head.front
    ..####..
    .#....#.
    ...

    @ gilded l1 head.left = mirror head.right
    @ gilded icon helmet
    ... sixteen rows of sixteen ...

A face that is never declared is transparent, which is why the files are only as
long as the armour actually is.  ``= mirror <box>.<face>`` flips a declared face
horizontally, because a helmet's two cheeks are the same piece of steel seen from
opposite sides and authoring both by hand invites them to drift apart.
"""

import io
import os

from net import FACES


class ArtError(Exception):
    pass


def parse(paths):
    """-> {(tier, layer): {(box, face): rows}}, {(tier, 'icon'): {piece: rows}}"""
    blocks = {}
    order = []
    for path in paths:
        current = None
        with io.open(path, encoding="utf-8") as handle:
            for number, raw in enumerate(handle, 1):
                line = raw.rstrip("\n").rstrip("\r")
                if not line.strip() or line.lstrip().startswith("#!"):
                    continue
                if line.startswith("@"):
                    current = _header(line, path, number, blocks, order)
                    continue
                if current is None:
                    raise ArtError("%s:%d: art before any @ header" % (path, number))
                if current[0] == "copy":
                    raise ArtError("%s:%d: rows follow a mirror directive" % (path, number))
                current[1].append(line.split("//")[0].strip())
    _resolve(blocks, order)
    return blocks


def _header(line, path, number, blocks, order):
    body = line[1:].strip()
    copy = None
    if "=" in body:
        body, directive = (part.strip() for part in body.split("=", 1))
        words = directive.split()
        if len(words) != 2 or words[0] != "mirror":
            raise ArtError("%s:%d: only '= mirror <box>.<face>' is understood, got %r"
                           % (path, number, directive))
        copy = words[1]
    words = body.split()
    if len(words) != 3:
        raise ArtError("%s:%d: header wants '<tier> <layer> <face>', got %r"
                       % (path, number, body))
    tier, layer, face = words
    if layer not in ("l1", "l2", "icon"):
        raise ArtError("%s:%d: layer must be l1, l2 or icon, got %r" % (path, number, layer))
    key = (tier, layer)
    slot = blocks.setdefault(key, {})
    if face in slot:
        raise ArtError("%s:%d: %s %s %s declared twice" % (path, number, tier, layer, face))
    if copy is None:
        slot[face] = []
        order.append((key, face, None, "%s:%d" % (path, number)))
        return ("rows", slot[face])
    slot[face] = None
    order.append((key, face, copy, "%s:%d" % (path, number)))
    return ("copy", None)


def _resolve(blocks, order):
    for key, face, copy, where in order:
        if copy is None:
            continue
        source = blocks[key].get(copy)
        if not source:
            raise ArtError("%s: %s %s mirrors %s, which is not declared above it"
                           % (where, key[0], key[1], copy))
        blocks[key][face] = [row[::-1] for row in source]


def check_shapes(blocks):
    """Every declared face must be exactly the rectangle the net gives it."""
    problems = []
    for (tier, layer), faces in sorted(blocks.items()):
        for name, rows in sorted(faces.items()):
            if layer == "icon":
                want_w, want_h = 16, 16
            else:
                box, _, face = name.partition(".")
                if box not in FACES or face not in FACES[box]:
                    problems.append("%s %s: %r is not a face of the net" % (tier, layer, name))
                    continue
                _, _, want_w, want_h = FACES[box][face]
            if len(rows) != want_h:
                problems.append("%s %s %s: %d rows, wants %d"
                                % (tier, layer, name, len(rows), want_h))
            for index, row in enumerate(rows):
                if len(row) != want_w:
                    problems.append("%s %s %s row %d: %d columns, wants %d"
                                    % (tier, layer, name, index, len(row), want_w))
    return problems


def art_files(directory):
    return [os.path.join(directory, name)
            for name in sorted(os.listdir(directory)) if name.endswith(".art")]
