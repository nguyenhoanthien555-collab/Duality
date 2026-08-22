"""Per-tier material palettes for the Duality armour ladder.

A palette is a map from *role* to RGB.  Roles are the vocabulary the material
shader emits -- a forged plate resolves to six of them (outline, deep, shadow,
mid, light, highlight), a trim band to three, a strap to one, and each accent
ramp to three.  Nothing in the art files names a colour; the art names
*structure*, and the structure is shaded through here.

Static tiers collapse the accent ramps away and resolve to nine distinct
colours, which is the plate-armour budget.  The seven Duality tiers keep both
ramps and resolve to sixteen.
"""

# Ordered so a reader sees the ramp.
PLATE = ("K", "D", "S", "M", "L", "H")
TRIM = ("t", "T", "W")
STRAP = ("u",)
LIGHT = ("a", "A", "G")
DARK = ("b", "B", "N")

ROLES = PLATE + TRIM + STRAP + LIGHT + DARK


def _static(k, d, s, m, l, h, t, tt, u):
    """Nine colours: the trim highlight folds into the trim midtone, and both
    accent ramps fold into the plate, because a conventional forge has no glow."""
    return {
        "K": k, "D": d, "S": s, "M": m, "L": l, "H": h,
        "t": t, "T": tt, "W": tt,
        "u": u,
        "a": s, "A": m, "G": l,
        "b": s, "B": m, "N": l,
    }


def _duality(k, d, s, m, l, h, t, tt, w, u, a, aa, g, b, bb, n):
    return {
        "K": k, "D": d, "S": s, "M": m, "L": l, "H": h,
        "t": t, "T": tt, "W": w,
        "u": u,
        "a": a, "A": aa, "G": g,
        "b": b, "B": bb, "N": n,
    }


PALETTES = {
    # --- conventional plate: nine colours, no glow -------------------------
    # Gilded: gold plate over dark bronze, with a neutral pewter trim.  The trim
    # is deliberately hue-free: any cool tint reads as plastic beside warm gold
    # at eight pixels across, while flat grey reads as an iron fitting.
    "gilded": _static(
        0x150E07, 0x3A2410, 0x6D4818, 0xA4711F, 0xD2A03C, 0xF6D885,
        0x1F2024, 0x6E7176, 0x2A1B0D),
    # Reinforced Iron: cold rolled steel, tanned leather strapping.
    "reinforced_iron": _static(
        0x0D0F12, 0x232830, 0x3E454E, 0x5F6771, 0x878F99, 0xB9C1CB,
        0x2A1C11, 0x5C3F26, 0x8A5F38),
    # Reinforced Diamond: blue steel with crystal set into the plate.
    "reinforced_diamond": _static(
        0x0A1418, 0x1D3238, 0x315055, 0x4D7076, 0x77A0A4, 0xA8D4D6,
        0x1A3F52, 0x3EA9C0, 0x152A38),
    # Reinforced Netherite: near-black forged mass, ember-scorched trim.
    "reinforced_netherite": _static(
        0x0A0708, 0x1B1518, 0x2B2327, 0x3D3338, 0x574A50, 0x7B6B73,
        0x2E1A12, 0x6B3A1E, 0x7E6449),

    # --- the three Duality states: sixteen colours -------------------------
    # Celestial: pale blued silver, gold trim, cold blue halo and warm corona.
    "celestial": _duality(
        0x141726, 0x2A3350, 0x435073, 0x66759B, 0x97A5C6, 0xD6E0F2,
        0x6B5320, 0xB08A35, 0xF0D68A, 0x3B2F4A,
        0x2F6FA8, 0x66B6E6, 0xDFF4FF,
        0x8A6F2A, 0xE0C463, 0xFFF6D0),
    # Equilibrium: neutral graphite and bone brass, one ramp per side.
    "equilibrium": _duality(
        0x111114, 0x25262B, 0x3B3D45, 0x585B66, 0x83879A, 0xC2C6D6,
        0x4A4438, 0x8D8467, 0xE3DCC0, 0x2F2B26,
        0x3F4F8C, 0x7F95D8, 0xE6ECFF,
        0x4A2F66, 0x8A5FB0, 0xE0C8F5),
    # Unholy: blackened iron, crimson enamel, violet rot.
    "unholy": _duality(
        0x0B0709, 0x1C1418, 0x2D2027, 0x3F2D36, 0x5B4250, 0x836372,
        0x3D1420, 0x7A2436, 0xC0455A, 0x241118,
        0x5A1030, 0xA5183F, 0xF2547A,
        0x2C1050, 0x5C2596, 0xA762E0),

    # --- Heavy variants: same family, heavier metal, richer trim -----------
    "heavy_celestial": _duality(
        0x0F1220, 0x232B44, 0x394665, 0x5C6A90, 0x8E9CBE, 0xCFDAEF,
        0x7A5C1E, 0xC79A30, 0xFFE79A, 0x342A42,
        0x2A5F96, 0x5AA8DC, 0xD6F0FF,
        0x9A7A24, 0xEFD45C, 0xFFFBE0),
    "heavy_equilibrium": _duality(
        0x0C0C0F, 0x1F2026, 0x34363F, 0x4F525D, 0x7B7F92, 0xB8BCCC,
        0x453F33, 0x857C60, 0xDCD5B8, 0x2A2622,
        0x36457F, 0x738AD0, 0xDDE5FF,
        0x42295C, 0x7F57A6, 0xD8BFEE),
    "heavy_unholy": _duality(
        0x080508, 0x180F14, 0x281A21, 0x392530, 0x543849, 0x7A5468,
        0x4A1526, 0x8C2740, 0xD04D64, 0x1E0D14,
        0x6A0D34, 0xBA1546, 0xFF5F84,
        0x33125C, 0x6A2AA8, 0xB46EF0),

    # --- Eclipse: void-violet plate, white corona light, gold ring --------
    "eclipse": _duality(
        0x07050E, 0x150F24, 0x241A3C, 0x372957, 0x54407E, 0x7D64AD,
        0x6E4F16, 0xBF8F2C, 0xFFE08A, 0x1A1230,
        0x2F5A9C, 0x74A8E8, 0xF2FBFF,
        0xA8741E, 0xF5C451, 0xFFF8E2),
}

LADDER = [
    "gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
    "celestial", "equilibrium", "unholy",
    "heavy_celestial", "heavy_equilibrium", "heavy_unholy",
    "eclipse",
]

ANIMATED = {
    "celestial", "equilibrium", "unholy",
    "heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse",
}

FRAME_COUNT = 6

# Animation is a role rotation inside the two accent ramps, never a new colour:
# the alpha mask cannot move and the frame-zero palette has to stay exactly the
# palette declared above, so the only thing a frame may do is send an accent
# role to a different rung of its own ramp.  Frame zero is the identity, which
# is what guarantees every declared colour is present in the sheet the palette
# test reads.
_LIGHT_CYCLE = [
    {"a": "a", "A": "A", "G": "G"},   # rest
    {"a": "A", "A": "A", "G": "G"},   # kindling
    {"a": "A", "A": "G", "G": "G"},   # bright
    {"a": "A", "A": "G", "G": "G"},   # bright, held
    {"a": "a", "A": "A", "G": "A"},   # falling
    {"a": "a", "A": "a", "G": "A"},   # ebb
]

def light_map(frame):
    return _LIGHT_CYCLE[frame % FRAME_COUNT]


def dark_map(frame):
    """The dark ramp, three frames out of phase with the light one, so on
    Equilibrium and Eclipse the two sides of the set breathe against each other
    rather than together."""
    shifted = _LIGHT_CYCLE[(frame + 3) % FRAME_COUNT]
    return {"b": {"a": "b", "A": "B", "G": "N"}[shifted["a"]],
            "B": {"a": "b", "A": "B", "G": "N"}[shifted["A"]],
            "N": {"a": "b", "A": "B", "G": "N"}[shifted["G"]]}


def frame_roles(frame):
    """Role -> role for one animation frame."""
    mapping = {r: r for r in ROLES}
    mapping.update(light_map(frame))
    mapping.update(dark_map(frame))
    return mapping
