"""Row-level surgery on .art files, for the silhouette differentiation pass.

Every tier authored its interior detail correctly and its outline as a solid
rectangle, so the tiers collide on alpha even where their construction differs.
These helpers edit one row of one block, leaving the rest of the file byte-identical.
"""

import io
import re


def load(path):
    return io.open(path, encoding="utf-8").read()


def save(path, text):
    io.open(path, "w", encoding="utf-8", newline="\n").write(text)


def _span(text, header):
    m = re.search(r"^@ %s[ \t]*$" % re.escape(header), text, re.M)
    if not m:
        raise KeyError("no such block: " + header)
    start = m.end() + 1
    end = text.find("\n@", start)
    return start, (len(text) if end < 0 else end)


def rows(text, header):
    start, end = _span(text, header)
    return [r for r in text[start:end].rstrip("\n").split("\n") if r.strip()]


def set_rows(text, header, values):
    start, end = _span(text, header)
    return text[:start] + "\n".join(values) + "\n\n" + text[end:].lstrip("\n")


def set_row(text, header, index, value):
    got = rows(text, header)
    if not 0 <= index < len(got):
        raise IndexError("%s has %d rows" % (header, len(got)))
    got[index] = value
    return set_rows(text, header, got)


def notch(text, header, index, side):
    """Turn an interior lap row into a stepped outline by cutting one edge column."""
    row = rows(text, header)[index]
    if side == "left":
        row = "." + row[1:]
    elif side == "right":
        row = row[:-1] + "."
    else:
        raise ValueError(side)
    return set_row(text, header, index, row)
