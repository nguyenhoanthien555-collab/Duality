"""Per-tier material palettes for the Duality armour ladder.

Strict 4-Layer Visual Hierarchy (zero color soup, 100% cohesive progression):

Layer 1 — Mortal Forged Metals (pure metal + restrained complementary trim/strap, NO neon):
  1. Gilded               : Pure 24K Royal Gold + warm champagne-ivory filigree + mahogany leather
  2. Reinforced Iron      : Crisp Brushed Knight Steel + bright silver bevel + charcoal studded leather
  3. Reinforced Diamond   : Faceted Glacier-Aqua Diamond + icy frost-white edge + deep slate-teal leather
  4. Reinforced Netherite : Volcanic Obsidian-Charcoal + brushed antique gold inlay (authentic Netherite+Gold)

Layer 2 — Aligned Duality Plate (strictly 2 harmonious faction colors + 1 refined energy shimmer):
  5. Celestial            : Pure Angelic Alabaster White-Silver + Solar Gold trim + Sunbeam Gold shimmer (ZERO cyan/mud)
  6. Equilibrium          : Honed Platinum-Silver plate + Champagne trim + clean Solar Gold / Royal Amethyst dual accents
  7. Unholy               : Sleek Blackened Obsidian-Iron + Blood-Crimson trim + Ruby/Garnet ember shimmer (ZERO hot pink)

Layer 3 — Heavy Fortress Plate (exact same faction language as Layer 2 — visibly heavier, deeper, monumental):
  8. Heavy Celestial      : Cathedral Pearl-Platinum + Sovereign Burnished Gold + Incandescent Sun-Gold shimmer
  9. Heavy Equilibrium    : Dark Titanium Gunmetal + Sovereign Champagne-Gold + Deep Solar Gold / Deep Amethyst accents
 10. Heavy Unholy         : Deep Abyssal Obsidian-Slate + Forged Blood-Ruby + Molten Crimson / Dark Garnet shimmer

Layer 4 — Apex Endgame:
 11. Eclipse              : Pitch Cosmic Midnight-Indigo Obsidian + Blazing Solar-Eclipse Gold Corona + Astral Starlight
"""

PLATE = ("K", "D", "S", "M", "L", "H")
TRIM = ("t", "T", "W")
STRAP = ("u",)
LIGHT = ("a", "A", "G")
DARK = ("b", "B", "N")

ROLES = PLATE + TRIM + STRAP + LIGHT + DARK


def _static(k, d, s, m, l, h, t, tt, u):
    """Nine colours: trim highlight folds into trim midtone; accents fold into plate."""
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
    # --- Layer 1: Mortal Forged Plate (9 distinct colors each) ---
    # 1. Gilded: luminous 24K solid gold plate + warm champagne filigree + dark mahogany leather.
    "gilded": _static(
        0x2E1C06, 0x633E0E, 0xA66E17, 0xDB9E26, 0xF5CB4C, 0xFFF3AD,
        0x8C6B2E, 0xF5E8C4, 0x4A2612),
    # 2. Reinforced Iron: crisp brushed knight steel + bright silver-steel trim + charcoal leather.
    "reinforced_iron": _static(
        0x141920, 0x2D3642, 0x4D5A6B, 0x778699, 0xABB8C7, 0xE2EAF2,
        0x3B4654, 0xC8D4E3, 0x29262B),
    # 3. Reinforced Diamond: faceted glacier-cyan diamond + pale ice-white crystal bevel + deep teal leather.
    "reinforced_diamond": _static(
        0x071C24, 0x104152, 0x1C748C, 0x32AFC4, 0x6EE0EB, 0xCCFCFF,
        0x25687A, 0xA6F7FF, 0x132B38),
    # 4. Reinforced Netherite: volcanic basalt-obsidian charcoal + brushed antique gold inlay.
    "reinforced_netherite": _static(
        0x0C0A0F, 0x1E1A22, 0x332D38, 0x4D4554, 0x6D6375, 0x998EA3,
        0x6B4C16, 0xD4A238, 0x261E24),

    # --- Layer 2: Aligned Duality Sets (16 distinct harmonious colors each) ---
    # 5. Celestial: pure angelic ivory-silver marble + radiant solar gold trim + sunbeam gold-white glow (ZERO cyan/brown).
    "celestial": _duality(
        0x384352, 0x67778A, 0x95A4B5, 0xC4D0DC, 0xE4ECF2, 0xFFFFFF,
        0x996B14, 0xE3B130, 0xFFF0A6, 0x5C4D3C,
        0xC7911C, 0xFAD04B, 0xFFFCE0,
        0xA6894A, 0xDFC47B, 0xFFF7D4),
    # 6. Equilibrium: honed platinum-silver steel + champagne trim + crisp Solar Gold (*) vs Royal Amethyst (%).
    "equilibrium": _duality(
        0x1A1E26, 0x343B4A, 0x555E70, 0x7E899E, 0xB2BCCF, 0xE6ECF5,
        0x6E6044, 0xC2AE7E, 0xF5E9C6, 0x2A2833,
        0xA67817, 0xF0C042, 0xFFF4B8,
        0x482685, 0x8D5AE6, 0xDFC7FF),
    # 7. Unholy: sleek blackened obsidian-iron + forged blood-crimson trim + glowing ruby/garnet embers (ZERO pink/pastel).
    "unholy": _duality(
        0x09080D, 0x181521, 0x292436, 0x3E374F, 0x5B5270, 0x827799,
        0x5C0D1D, 0xB81D3A, 0xF24461, 0x241319,
        0x8C1128, 0xE02447, 0xFF8599,
        0x470918, 0x871530, 0xCC3B58),

    # --- Layer 3: Heavy Fortress Variants (exact same faction DNA as Layer 2 — deeper, heavier, grander) ---
    # 8. Heavy Celestial: cathedral pearl-platinum + thick sovereign burnished gold + blazing solar core.
    "heavy_celestial": _duality(
        0x2D3745, 0x566678, 0x8393A6, 0xB5C2D1, 0xDCE4ED, 0xF7FAFC,
        0xA67010, 0xF0BA2E, 0xFFF4B5, 0x4D3F30,
        0xD49815, 0xFFD952, 0xFFFFE6,
        0x8F7238, 0xCFAF63, 0xFAECB8),
    # 9. Heavy Equilibrium: dark titanium gunmetal + sovereign champagne-gold + deep Solar Gold (*) & Void Amethyst (%).
    "heavy_equilibrium": _duality(
        0x11141C, 0x252B38, 0x3E4659, 0x5E6880, 0x8994AD, 0xC4CDE0,
        0x756134, 0xCCA958, 0xFAEBB8, 0x211F29,
        0xB07D12, 0xF5C640, 0xFFF5C2,
        0x3C1C75, 0x7D47DB, 0xD6BAFF),
    # 10. Heavy Unholy: Warden-forged abyssal obsidian-slate + thick blood-ruby ridges + molten crimson core.
    "heavy_unholy": _duality(
        0x07060A, 0x13111A, 0x211E2B, 0x332E40, 0x4B445C, 0x6D6482,
        0x660B1E, 0xC41B3B, 0xFF4D6B, 0x1E0E14,
        0x9E122B, 0xF0294E, 0xFF94A6,
        0x4F0819, 0x941634, 0xD93F5E),

    # --- Layer 4: Eclipse Apex (Pitch Starlight Obsidian-Black + Refined White-Gold Solar Corona) ---
    # 11. Eclipse: sleek dark metallic obsidian-black sovereign plate + crisp white-gold eclipse corona
    #     (zero loud purple/yellow bars — pure dark majesty with blazing lunar-eclipse gold rim).
    "eclipse": _duality(
        0x050508, 0x0F1017, 0x1B1D29, 0x2B2E40, 0x454A63, 0x737A99,
        0x6B582E, 0xC9A858, 0xFFF3C4, 0x151621,
        0xC7982A, 0xFFE07A, 0xFFFFF0,
        0x17142B, 0x2E2854, 0x6257A3),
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
    shifted = _LIGHT_CYCLE[(frame + 3) % FRAME_COUNT]
    return {"b": {"a": "b", "A": "B", "G": "N"}[shifted["a"]],
            "B": {"a": "b", "A": "B", "G": "N"}[shifted["A"]],
            "N": {"a": "b", "A": "B", "G": "N"}[shifted["G"]]}


def frame_roles(frame):
    mapping = {r: r for r in ROLES}
    mapping.update(light_map(frame))
    mapping.update(dark_map(frame))
    return mapping
