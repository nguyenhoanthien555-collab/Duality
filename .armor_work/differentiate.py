"""Silhouette differentiation pass.

Seven regions came out of the eleven-tier build sharing an alpha mask across
tiers.  In every case the interiors were genuinely different -- splint flutes,
terraced lames, corona rings -- and the *outline* was the same solid rectangle,
which at four pixels wide is most of what the eye reads.  So this pass rewrites
outlines, not colours, and each edit carries the motif of that tier out to the
edge of the plate: a splint that separates, a lame that steps, a wing that
tapers, a fauld hem that ends in teeth, barbs, or rays.
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import artpatch

ART = os.path.join("tools", "armor", "art")
FILES = {
    "gilded": "10_gilded.art", "reinforced_iron": "20_reinforced_iron.art",
    "reinforced_diamond": "30_reinforced_diamond.art",
    "reinforced_netherite": "40_reinforced_netherite.art",
    "celestial": "50_celestial.art", "equilibrium": "60_equilibrium.art",
    "unholy": "70_unholy.art", "heavy_celestial": "80_heavy_celestial.art",
    "heavy_equilibrium": "90_heavy_equilibrium.art",
    "heavy_unholy": "95_heavy_unholy.art", "eclipse": "99_eclipse.art",
}

# (tier, block, {row index: new row}) -- rows given whole so the intent is legible.
EDITS = [
    # --- layer 1 arms: iron / netherite / celestial were one solid sleeve -----
    # reinforced_iron, "splints and straps": the vambrace splints separate at the
    # cuff instead of butting together, and the spaulder is strap-hung, so its
    # nape corner is cut away rather than sitting square on the shoulder.
    ("reinforced_iron", "reinforced_iron l1 arms.top", {0: ".##."}),
    ("reinforced_iron", "reinforced_iron l1 arms.front", {6: "#_#.", 7: "#_#.", 8: "#_#."}),
    ("reinforced_iron", "reinforced_iron l1 arms.right", {6: ".#_#", 7: ".#_#", 8: ".#_#"}),
    ("reinforced_iron", "reinforced_iron l1 arms.back", {6: ".#_#", 7: ".#_#", 8: ".#_#"}),

    # reinforced_netherite, "lames and rivets": every lap row steps, alternating
    # side to side down the arm, so the lames read as stacked plates in outline
    # and not just as painted lines.
    ("reinforced_netherite", "reinforced_netherite l1 arms.front", {2: "o--.", 4: "o--.", 7: ".--="}),
    ("reinforced_netherite", "reinforced_netherite l1 arms.right", {2: "o==.", 4: "#--.", 7: ".--o"}),
    ("reinforced_netherite", "reinforced_netherite l1 arms.back", {2: "#--.", 4: "o--.", 8: ".--#"}),

    # celestial, "radial": the winged pauldron tapers to a tip instead of being a
    # box on the shoulder -- wide at the nape root, one pixel at the point.
    ("celestial", "celestial l1 arms.top", {2: ".%%.", 3: "..#."}),
    ("celestial", "celestial l1 arms.bottom", {1: "####", 2: "####"}),

    # --- layer 1 legs (the boot) --------------------------------------------
    # reinforced_iron, hobnailed ankle boot: the ankle is pinched between a full
    # cuff and the foot, which is what makes a low boot read as a boot.
    ("reinforced_iron", "reinforced_iron l1 legs.front", {6: ".##.", 7: ".##."}),
    ("reinforced_iron", "reinforced_iron l1 legs.right", {6: ".##.", 7: ".##."}),
    ("reinforced_iron", "reinforced_iron l1 legs.back", {6: ".##.", 7: ".##."}),

    # equilibrium, "bilateral split": the split runs through the boot, so the cuff
    # exists on the light half and not the dark, and the sole is cut on the
    # diagonal the seam makes.
    ("equilibrium", "equilibrium l1 legs.front", {5: "**.."}),
    ("equilibrium", "equilibrium l1 legs.right", {5: "**.."}),
    ("equilibrium", "equilibrium l1 legs.left", {5: "..%%"}),
    ("equilibrium", "equilibrium l1 legs.back", {5: "..%%"}),
    ("equilibrium", "equilibrium l1 legs.bottom", {0: "**..", 1: ".**.", 2: ".%%.", 3: "..%%"}),

    # reinforced_netherite, "sabatons with a toe cap": the arch pinches at row 9
    # and the toe cap projects full width below it.
    ("reinforced_netherite", "reinforced_netherite l1 legs.front", {9: ".==."}),
    ("reinforced_netherite", "reinforced_netherite l1 legs.right", {9: ".==."}),
    ("reinforced_netherite", "reinforced_netherite l1 legs.back", {9: ".==."}),

    # celestial: a feather-fin cuff that flares full width, over a pointed toe.
    ("celestial", "celestial l1 legs.front", {5: "####", 11: ".##."}),
    ("celestial", "celestial l1 legs.right", {5: "####", 11: ".##."}),
    ("celestial", "celestial l1 legs.back", {5: "####", 11: ".##."}),
    ("celestial", "celestial l1 legs.bottom", {0: ".##.", 3: ".##."}),

    # heavy_equilibrium, "terraces": the boot steps outward in the outline too,
    # and the step falls on opposite columns front and side, making the chevron.
    ("heavy_equilibrium", "heavy_equilibrium l1 legs.front", {6: "###.", 8: "###."}),
    ("heavy_equilibrium", "heavy_equilibrium l1 legs.right", {6: ".###", 8: ".###"}),
    ("heavy_equilibrium", "heavy_equilibrium l1 legs.back", {6: ".###", 8: ".###"}),

    # --- layer 2 body: every tier had authored the same fauld hem -----------
    # The fauld is the widest thing at the waist and hangs below the cuirass, so
    # its hem is the most-seen edge on the whole harness.  One hem per motif.
    # reinforced_diamond: the flutes run out past the hem, which ends in teeth.
    ("reinforced_diamond", "reinforced_diamond l2 body.front", {11: "#.#..#.#"}),
    ("reinforced_diamond", "reinforced_diamond l2 body.right", {11: "#..#"}),
    ("reinforced_diamond", "reinforced_diamond l2 body.back", {11: "#.#..#.#"}),

    # equilibrium: the split hangs one half of the fauld lower than the other.
    ("equilibrium", "equilibrium l2 body.front", {10: ".*******", 11: ".***...."}),
    ("equilibrium", "equilibrium l2 body.right", {11: ".***"}),
    ("equilibrium", "equilibrium l2 body.left", {11: "%..."}),
    ("equilibrium", "equilibrium l2 body.back", {10: "%%%%%%%.", 11: "....%%%."}),

    # heavy_celestial: the vertical arm of the cross reaches down past the hem.
    ("heavy_celestial", "heavy_celestial l2 body.front", {10: "########", 11: "...==..."}),
    ("heavy_celestial", "heavy_celestial l2 body.back", {10: "########", 11: "...==..."}),

    # unholy: barbs at the flanks and either side of the centre gap.
    ("unholy", "unholy l2 body.front", {11: "#..##..#"}),
    ("unholy", "unholy l2 body.back", {11: "#..##..#"}),

    # heavy_unholy: the scale courses end in a staggered saw of barbs.
    ("heavy_unholy", "heavy_unholy l2 body.front", {10: "##%##%##", 11: ".#.#.#.#"}),
    ("heavy_unholy", "heavy_unholy l2 body.back", {10: "########", 11: "#.#.#.#."}),

    # eclipse: the rays run out of the disc and through the hem, and the endgame
    # closes the fauld all the way round -- the deepest hem on the ladder.
    ("eclipse", "eclipse l2 body.front", {10: "##%##%##", 11: "##.##.##"}),
    ("eclipse", "eclipse l2 body.right", {11: "####"}),
    ("eclipse", "eclipse l2 body.back", {10: "########", 11: "##.##.##"}),

    # --- layer 2 legs: iron and celestial were the same harness -------------
    # reinforced_iron: the greave splints separate, and it ends above the ankle so
    # the hobnailed boot below it is the thing that wraps the joint.
    ("reinforced_iron", "reinforced_iron l2 legs.front", {8: "#_#.", 9: "#_#.", 11: "...."}),
    ("reinforced_iron", "reinforced_iron l2 legs.right", {8: ".#_#", 9: ".#_#", 11: "...."}),
    ("reinforced_iron", "reinforced_iron l2 legs.back", {11: "...."}),

    # celestial: the winged poleyn stands proud, so the plate waists above and
    # below the knee instead of running straight down the leg.
    ("celestial", "celestial l2 legs.front", {4: ".##.", 7: ".##."}),
    ("celestial", "celestial l2 legs.right", {4: ".==.", 7: ".##."}),
    ("celestial", "celestial l2 legs.back", {4: ".##.", 7: ".##."}),
]

# Whole-block rewrites, for the four leggings icons that shared one outline.
ICONS = {
    # Wider belt, and lamellar greaves that flare into an ankle cuff.
    ("reinforced_diamond", "leggings"): """\
................
...KKKKKKKKKK...
..KKuuuuuuuuKK..
..KuHuuuuuuHuK..
..KMMMMMMMMMMK..
..KMSKKKKKKSMK..
..KMSK....KSMK..
..KTTK....KTTK..
..KLMK....KMLK..
..KMSK....KSMK..
..KMSK....KSMK..
..KMSK....KSMK..
.KMDDK....KDDMK.
.KKDDK....KDDKK.
..KKK......KKK..
................""",
    # The split made literal: the light leg hangs a lame lower than the dark one.
    ("equilibrium", "leggings"): """\
................
................
..KKKKKKKKKKKK..
..KuuuuuuuuuuK..
..KuHuuuuuuHuK..
..KMMMMMMMMMMK..
..KAaKTWWTKbBK..
..KAaK....KbBK..
..KAaK....KbBK..
..KTTK....KTTK..
..KAaK....KbBK..
..KAaK....KbBK..
..KAaK....KbBK..
..KAaK....KDDK..
..KDDK.....KK...
...KK...........""",
    # Clawed sabatons: the greave ends in two prongs rather than a hem.
    ("unholy", "leggings"): """\
................
................
..KKKKKKKKKKKK..
..KuuuuuuuuuuK..
..KuHuuuuuuHuK..
..KaAaMMMMaAaK..
..KaAaMMMMaAaK..
..KGMK....KMGK..
..KLMK....KMLK..
..KMSK....KSMK..
..KLLK....KLLK..
..KMSK....KSMK..
..KMSK....KSMK..
..KDDK....KDDK..
..K..K....K..K..
..K..K....K..K..""",
    # Closed and ringed: the corona band across the belt, and a sealed hem.
    ("eclipse", "leggings"): """\
................
..KKKKKKKKKKKK..
..KuuuuuuuuuuK..
..KuHuuuuuuHuK..
..KNNNNNNNNNNK..
..KGAaTWWTaAGK..
..KMSKKKKKKSMK..
..KMSK....KSMK..
..KLMK....KMLK..
..KBBK....KBBK..
..KMSK....KSMK..
..KLMK....KMLK..
..KWWK....KWWK..
..KDSK....KSDK..
..KKKK....KKKK..
................""",
}


def main():
    texts = {}
    for tier, block, edits in EDITS:
        path = os.path.join(ART, FILES[tier])
        text = texts.get(path) or artpatch.load(path)
        for index, value in sorted(edits.items()):
            got = artpatch.rows(text, block)
            if len(got[index]) != len(value):
                raise SystemExit("%s row %d: %r is %d wide, block is %d"
                                 % (block, index, value, len(value), len(got[index])))
            text = artpatch.set_row(text, block, index, value)
        texts[path] = text
    for (tier, piece), art in ICONS.items():
        path = os.path.join(ART, FILES[tier])
        text = texts.get(path) or artpatch.load(path)
        texts[path] = artpatch.set_rows(text, "%s icon %s" % (tier, piece), art.split("\n"))
    for path, text in sorted(texts.items()):
        artpatch.save(path, text)
        print("patched %s" % path)


if __name__ == "__main__":
    main()
