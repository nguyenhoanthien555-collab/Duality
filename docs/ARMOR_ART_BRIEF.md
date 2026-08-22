# Duality armour art brief

Everything visual about the eleven armour tiers is authored as `.art` files under
`tools/armor/art/` and compiled to PNG by `tools/armor/build.py`. Nothing else
draws armour: there is no custom renderer, no GeckoLib, no mixin. `DualityArmorItem`
swaps a *texture path* per animation frame and Forge's ordinary
`HumanoidArmorLayer` does the rest. So a visual bug in this mod is an art bug, and
this file is the spec for the art.

## 1. How to author

```
python tools/armor/build.py --only <tier>
python tools/armor/build.py --only <tier> --out .armor_work/<tier>
python tools/armor/review.py --only <tier> --root .armor_work/<tier>/models/armor --out .armor_work/<tier>
python tools/armor/build.py --art <dir> --only <tier>
```

Use `--art` while authoring in parallel: the shape check runs over every block it
can see, so a neighbour's half-written file would otherwise block your build.

The review sheet is the thing to judge by, not the flat 64x32 net. It composites at
the inflations the game actually uses (`+1.0` outer, `+0.5` inner, `+1.5` on the
`hat` part, `+0.9`/`+0.4` on legs), and it renders each piece **alone on a bare
body** as well as as a set — because a player wears a helmet before they own the
cuirass, and a helmet that only reads as a helmet inside a matched set is broken for
most of the time anyone looks at it.

## 2. The file format

```
@ <tier> <l1|l2|icon> <box>.<face>
<rows of structure characters, exactly the rectangle the net gives that face>

@ <tier> l1 head.left = mirror head.right
@ <tier> icon helmet
```

An undeclared face is transparent. Layer 1 may carry `head hat body arms legs`;
layer 2 only `body legs`.

Structure characters — you author *construction*, never colour:

| char | meaning |
|---|---|
| `.` | nothing |
| `#` | forged plate |
| `+` | raised plate: a boss, a ridge, a knuckle |
| `-` | lap line, where one plate overlaps the next |
| `_` | recess: a fuller, a flute, a slot |
| `~` | void: the dark gap between two plates |
| `o` | rivet head |
| `=` | trim band worked into the plate |
| `:` | leather strap |
| `;` | strap edge, in shadow |
| `*` | accent set in the plate, light ramp |
| `%` | accent set in the plate, dark ramp |

`shader.py` lights each character by where the *armour mass* ends: rim above, lip
below, lit on the left edge, dimmed on the right. That is the whole lighting model,
and it is why you get material for free as long as you author real edges. Icons use
explicit role letters (`K D S M L H t T W u a A G b B N`) instead, because a 16x16
item sprite is an illustration of the piece, not a face of a box.

## 3. Where the body is on each face

The commonest way to get this wrong is to paint a plate onto the wrong rows and end
up with a breastplate across someone's stomach.

**`head` (8x8, outer shell, `+1.0`)** — rows 0-1 crown, 2-3 brow and eye line, 4-5
cheek and nose, 6-7 jaw. On `head.front`, columns 3-4 are the nose centreline. On
`head.right`, columns 0-2 are the nape, 3-4 the ear, 5-7 the temple. On `head.top`,
row 0 is the nape edge and row 7 the brow edge. Author `head.right` and mirror it
into `head.left`, so both cheeks stay the same piece of steel.

**`hat` (8x8, `+1.5`)** — this is a *second* shell standing a unit and a half proud
of the skull on every side. It is not a visor. It is where a crest, comb, brim, nape
flare, ear disc or gorget ring lives, and nothing else.

> **Hard rule, machine-checked:** `hat.front` may only paint rows 0-2, and
> `hat.left`/`hat.right` only rows 0-5. Below those rows the shell hangs in front of
> the face. This is exactly the defect that made the Eclipse helmet a featureless
> slab with no face: its `hat` quadrant was 85% filled. `hat.top`, `hat.bottom` and
> `hat.back` are free, because nothing there can occlude a face.

**`body` (front/back 8x12, sides 4x12, `+1.0`)** — row 0 collar and pauldron tops,
1-2 upper breast and pectoral, 3-5 mid breast and ribs, 6 the plackart lap, 7-8
waist and belt, 9-11 fauld. On `body.front`, columns 0 and 7 are the armpit line and
3-4 the sternum; on `body.right`, column 3 is the front. `body.top` is the shoulder
deck, row 3 its front edge.

**`arms` (4x12, `+1.0`)** — row 0 pauldron crown, 1-2 pauldron, 3-4 rerebrace, 5
couter (the elbow — a boss belongs here), 6-8 vambrace, 9-10 gauntlet cuff, 11 the
hand edge. Keep row 11 narrow and `arms.bottom` mostly open so a hand reads as a
hand rather than a stump.

**`legs` on layer 1 is the BOOT, not the leg.** Rows 0-4 of every side face must be
empty and `legs.top` must be empty — the contract enforces it, because a boot that
paints the thigh buries the leggings underneath it. Row 5 is the boot cuff, 6-8 the
ankle, 9-11 the foot. `legs.bottom` is the sole and is free.

**`legs` on layer 2 is the leg harness.** Rows 0-2 cuisse, 3-4 lower cuisse lames,
5-6 poleyn (put the knee boss here), 7-10 greave, 11 ankle.

**`body` on layer 2 is the belt and fauld assembly.** Rows 0-3 sit under the cuirass
and should stay empty or nearly so; 4-5 plackart, 6-7 belt, 8-11 fauld. Do not hang
thin suspender straps up the chest here: worn without a cuirass they read as two
sticks floating on bare skin.

## 4. Coverage: your rung of the ladder

The shipped contract requires the skull and the shell never to shrink as tiers rise,
and the skull to gain at least 180px end to end. Those are global constraints, so
`build.py` turns them into a disjoint per-tier window (`WINDOWS`). Land inside your
own window and the ladder is correct by construction, whoever authors the tier next
to you.

| tier | `head` of 384 | `hat` of 384 |
|---|---|---|
| gilded | 138-160 | 62-72 |
| reinforced_iron | 172-192 | 76-86 |
| reinforced_diamond | 204-224 | 90-100 |
| reinforced_netherite | 236-256 | 104-114 |
| celestial | 264-284 | 118-128 |
| equilibrium | 292-310 | 132-142 |
| unholy | 318-334 | 146-156 |
| heavy_celestial | 340-350 | 160-172 |
| heavy_equilibrium | 352-360 | 176-188 |
| heavy_unholy | 362-370 | 192-204 |
| eclipse | 372-382 | 208-224 |

Read the head column as a story about how enclosed the helmet is: gilded is an open
circlet at 37%, the conventional tiers are open-faced and then half-visored, the
aligned three close up, and the Heavy four and Eclipse are sealed helms. At the top
of the ladder the sight slit is **painted** (`~`, a void) rather than left
transparent — a great helm is closed, and that is the point.

The remaining budgets are flat; every tier must land in them, and they are tight
enough that a torso comes out nearly fully plated:

| region | window | of |
|---|---|---|
| layer 1 `body` | 300-352 | 352 |
| layer 1 `arms` | 180-224 | 224 |
| layer 1 `legs` (boot) | 80-128 | 128 legal |
| layer 2 `body` | 120-256 | 352 |
| layer 2 `legs` | 170-224 | 224 |

## 5. Palette

A static tier must resolve to 6-10 distinct colours, an animated one to 14-20.
`palettes.py` folds both accent ramps into the plate for the four conventional
tiers, so `*` and `%` are free there — use them for structure and they cost nothing.

The seven animated tiers must reach at least 14 of their 16 colours, which means
almost every role has to appear somewhere across layer 1 and layer 2. The reliable
recipe:

- one `~` or `;` anywhere gives `K`
- `#` with a top edge, a bottom edge, a left edge, a right edge and an interior gives `H D L S M`
- a `=` trim run at least 3 rows tall gives `W T t`
- one `:` gives `u`
- a `*` block at least 3 rows tall with plate to its left and right gives `G A a`
- the same in `%` gives `N B b`

If `build.py` reports `pal 13`, you are missing one of those six.

## 6. Icons

Four 16x16 icons per tier, drawn in explicit role letters. Animated tiers get the
same art repeated into a six-frame strip automatically; you author one frame.

- coverage 60-210 px
- `helmet` and `chestplate` must be top-heavy: at least as much paint above row 8 as below
- `leggings` and `boots` must show **two legs** — some row in 11-15 needs two separate runs of paint
- every icon in the mod must be a unique picture, and the four in a tier must differ from each other
- **an icon may only use role letters that appear in its own worn regions**, and must
  share at least 5 colours with them, at least 70% of the icon's own palette and at
  least 45% of the worn palette. `helmet` is measured against layer 1 `head`+`hat`,
  `chestplate` against layer 1 `body`+`arms`, `leggings` against layer 2
  `body`+`legs`, `boots` against layer 1 `legs`. If your worn art never emits `K`,
  you cannot outline the icon in `K`.

## 7. What not to do

These are the failures the rework exists to correct, and each is easy to
reintroduce:

- **No full-width bands.** The same character running the whole width of a face for
  three or more consecutive rows is the "recoloured stripes" look. Break every band
  with a boss, a lap, a rivet pair or a seam.
- **No scattered rivets.** `o` always resolves to the brightest colour in the
  palette, so a lone `o` is a bright speck — that is the "random pixel noise". Rivets
  go in pairs or rows, on a plate join or around a boss.
- **No face left as a solid rectangle** of one character. If a face has no edge in
  it, the shader has nothing to light and the plate reads as flat colour.
- **No tier that is another tier's construction in a different palette.** The
  contract checks that all eleven alpha masks differ, but passing that check by
  moving four pixels misses the point: the *grammar* has to differ.

## 8. Tier identities

Each tier is a different way of building a harness, not a different colour of the
same one. Gilded is authored in `art/10_gilded.art` as the worked example.

| tier | helmet | construction motif |
|---|---|---|
| gilded | open circlet, nasal bar, laurel fin | ceremonial: ridged cuirass, pectoral bosses, studded belt, low shoes |
| reinforced_iron | open sallet, neck lame | **splints and straps**: two-piece cuirass with a hard plackart lap, splinted vambraces, hobnailed ankle boots |
| reinforced_diamond | bascinet, half visor, crystal set at the brow | **fluting**: vertical `_` flutes across breast and greaves, cabochons at pectoral and poleyn, tall lamellar greaves |
| reinforced_netherite | close sallet with a bevor | **lames and rivets**: horizontal lames each with its own rivet row and lap, scorched trim at every edge, sabatons with a toe cap |
| celestial | winged armet, halo band, feather-fin cheeks | **radial**: sunburst boss at the sternum with accent rays, winged pauldrons |
| equilibrium | twin-sight armet | **bilateral split**: light ramp on one half of every face, dark on the other, meeting on a trim seam. The one tier that must *not* mirror left from right |
| unholy | horned close helm, slit sight | **bone and barbs**: rib-cage flutes, a crimson enamel heart plate, barbed spaulders, clawed sabatons |
| heavy_celestial | sealed great helm, cruciform brow, tall comb | **cruciform and besagew**: double pauldrons with a disc, gorget ring on `hat.bottom` |
| heavy_equilibrium | sealed great helm, stepped brow | **terraces**: every lame steps outward, the split seam becomes a chevron |
| heavy_unholy | sealed helm, twin horns, jaw grille | **scales and spikes**: overlapping scales each ending in a barb |
| eclipse | sealed void helm, painted sight slit, cruciform comb, deep nape flare, gorget ring | **the eclipse**: a dark disc with a bright corona ring on the breast, dark rays outward. The endgame reads as *closed and ringed*, never as a slab |

## 9. The silhouette is part of the construction

The first pass at this rework produced three tiers that passed every numeric check and
still collided on `layer 1 arms` and `layer 2 legs`. All three had authored genuinely
different *interiors* -- splint flutes, terraced laps, laurel bosses -- on top of an
identical outline: a solid `####` column eleven rows deep with `.##.` at the hand.

An arm face is four pixels wide. At that size the outline carries as much of the
reading as the shading does, so a solid rectangle is a sleeve no matter what is drawn
inside it. Author the outline as part of the design:

- **`arms.top` is the pauldron crown seen from above.** Solid `####` is a box on the
  shoulder. Cut corners (`.##.` on the outer rows) for a rounded pauldron, or leave it
  square only if the tier is deliberately slab-sided.
- **Row 11 is the hand edge.** `....` leaves the hand bare, `.##.` is a cuff that stops
  at the wrist, `####` is a closed gauntlet. Pick the one the tier's story wants.
- **A lap that steps should step in the outline too.** If a row reads `---#`, notching
  it to `.--#` turns a lap line into a visible terrace. This is nearly free in coverage
  and it is the difference between a stepped harness and a striped one.
- **A greave can end above the ankle** (`....` at row 11 of layer 2 `legs`) or wrap it
  (`####`). A boot cuff can be absent (`....` at row 5) for a low shoe or full (`####`)
  for a war boot.

The contract requires all eleven alpha masks to differ per region, and it is checked
across tiers -- which means a per-tier `--art` build **cannot** see the violation. Do
not rely on your own build to catch it. Assume every other tier is a solid rectangle
and make yours not be one.
