# PHASE 2.5 — PRIMORDIAL TRIDENT FULL ART-DIRECTION REBUILD
## Visual Rebuild Report

**Subsystem:** Artifact/Relic → Primordial Trident (nine Aspects, one item class)
**Branch:** `checkpoint/elemental-monster-phase`
**Path (approach):** In-engine rebuild — no Blender re-export
**Stop gate:** "Stop only when the actual Minecraft screenshot looks right." — **reached.**
**Git:** No commit, no push (per standing constraint). Base `.blend` files untouched.

---

### 1. Executive Summary

The shipped Primordial Trident read in-game as *"a very long thin stick with a tiny detached
head."* This was a **visual/art-direction failure**, not a gameplay bug, and it was caused by three
independent problems stacking: (a) the GeckoLib item render had **no display framing**, so the tall
mesh towered off-screen and its head left the viewport in first person; (b) the mesh's **shaft was
far too thin** relative to its length and to the head/core; and (c) the texture's **primary metal
was warm brown**, so even correctly framed it read as a wooden pole with a blue stripe.

All three were fixed in-engine — an animation-safe mesh reshape, a per-perspective `display` block
on all nine Aspect item models, and a luminance-driven texture re-direction — then the item name and
tooltip were rebuilt into a legendary hierarchy and the hero Aspect renamed **"Tideborn Trident."**
Every change was verified against the real, running dev client with screenshots. Both hard gates
(**first-person** and **tooltip**) pass. Combat VFX is deliberately deferred to Phase 3 (it is
triggered by Water gameplay, which the stop condition forbids entering) with a concrete handoff.

---

### 2. The Complaint (Preserved Intent)

The weapon had to read, eye-first, as **THREE-PRONG HEAD → CENTRAL CORE → COUPLING → SHAFT →
POMMEL**, with the head/core/prongs visually substantial and the shaft never dominating. It had to
remain a **long-shafted weapon** (not a short wand), sit at a natural angle in first person (not a
vertical pole), and never let the head disappear off-screen. Material language: **ancient dark metal
(primary), aged bronze/gold (accent only), primordial core (focal), energy channels (accent)** —
explicitly *not* "brown stick + blue line." Water Aspect = **primordial water** (cyan core, liquid
energy), not "a blue texture."

---

### 3. Root-Cause Diagnosis

Three failures were separated and confirmed empirically before any edit:

| # | Failure | Symptom in-game | Mechanism |
|---|---------|-----------------|-----------|
| A | **No framing** | Head off the top of the screen; item looked "detached" | `GeoItemRenderer` places the model at origin ≈ (0.5, 0.51, 0.5) with no per-perspective transform; the mesh is 28 model-units tall and renders at `/16` scale → **1.75 blocks tall**, so it towers past the viewport. |
| B | **Proportion** | "Long thin stick" | Shaft cross-section (W/D ≈ 1.06) against a 28-unit length gave a **~16.5:1** slenderness ratio; core and prong depth were comparably thin, so nothing counterweighted the shaft. |
| C | **Material** | "Brown stick + blue line" | The texture's **primary** metal ramp was warm bronze/brown; the dark-metal reading the brief demanded did not exist in the art. |

The mesh-scale fact (B/A) was pinned by the existing `TridentMeshQuadsTest`, which proves positions
convert as `internal = (-x/16, y/16, z/16)`.

---

### 4. Approach Decision — In-Engine Rebuild (No Blender)

The user selected the in-engine path: reshape the shipped `poly_mesh` geometry directly, fix display
transforms, re-direct the Water texture, and rebuild name/tooltip/icon — verifying each gate in the
real client. This avoids reopening the Phase 1/2 Blender sources (which are **forbidden to modify**),
keeps the animation rig intact, and stays inside the "minimal changes / maintain architecture" rule.

---

### 5. Asset Inventory & Editing Constraints

- **Geometry:** `assets/duality_trident/geo/entity/primordial_trident.geo.json` — a real exported
  `poly_mesh` (flat position/normal/uv arrays, triangle `polys`, bone-local indices), **2024
  triangles**, **512×512** texture space, **11 bones**, no rest rotations (rig carries name/parent/
  pivot only). Backed up before edit to a temp copy and a local `*.pre_reshape`.
- **Item models:** nine `assets/duality/models/item/<aspect>_trident.json`, all `builtin/entity`.
- **Texture:** `assets/duality/textures/entity/primordial_trident_water.png` (512²). Backed up.
- **Never touched:** `primordial_trident_base.blend`, `primordial_trident_animation.blend`.

---

### 6. Mesh Reshape — Animation-Safe Method

Each bone's geometry was scaled **about its own pivot**, and pivots were left in place, so animation
rotations (which rotate about pivots) stay rigid-correct:

```
p' = C + S · (p − C)          # C = bone pivot, S = per-axis scale
n' = normalize(n / S)         # component-wise inverse of a diagonal scale
```

Prong **tips** are child bones of the prongs; to keep tip + prong one rigid unit, each tip's
geometry was scaled about the **parent** pivot with the **parent** scale, and the tip's own pivot was
moved the same way: `piv' = C_parent + S_parent · (piv − C_parent)`. Because the asset test pins the
*presence* of a 3-component pivot but not its *values*, moving tip pivots is test-safe.

---

### 7. Per-Bone Scale Factors Applied

| Bone | Scale (X, Y, Z) | Intent |
|------|-----------------|--------|
| SHAFT | (2.00, 1.00, 2.00) | Thicken cross-section, keep length |
| POMMEL | (2.00, 1.50, 2.00) | Give the butt real mass |
| CORE | (2.40, 2.20, 2.40) | Make the primordial core the focal volume |
| HEAD (hub) | (1.85, 1.15, 1.85) | Substantial coupling/hub |
| PRONG_C + tip | (1.80, 1.15, 1.80) | Broaden centre prong |
| PRONG_L + tip | (1.20, 1.10, 2.40) | Broaden side blades in depth |
| PRONG_R + tip | (1.20, 1.10, 2.40) | Broaden side blades in depth |

Applied about each bone's own pivot (tips about their parent prong's pivot, with the tip pivot moved
to match).

---

### 8. Bone Pivot Reference

| Bone | Pivot (X, Y, Z) |
|------|-----------------|
| ROOT | (0, 9.6, 0) |
| SHAFT | (0, 18.08, 0) |
| POMMEL | (0, 0.832, 0) |
| CORE | (0, 21.04, 0) |
| HEAD | (0, 19.6, 0) |
| PRONG_L | (−0.928, 19.808, 0) |
| PRONG_C | (0, 22.656, 0) |
| PRONG_R | (0.928, 19.808, 0) |

(Tip pivots were translated by the reshape and are intentionally not pinned.)

---

### 9. Resulting Proportion Change (Before → After)

| Metric | Before | After |
|--------|--------|-------|
| Shaft W/D | ~1.06 | **2.125** |
| Shaft slenderness | ~16.5 : 1 | **~8.2 : 1** |
| Core volume | 1.14³ | **2.73 × 2.50 × 2.73** |
| Head hub W × D | 2.01 × 1.61 | **3.72 × 2.98** |
| Prong depth | 0.62 | **1.48** |
| Pommel W × D | 1.57 × 1.46 | **3.13 × 2.92** |
| Whole-model depth | 1.82 | **3.50** |
| Triangle count | 2024 | **2024 (unchanged)** |

The eye now travels head → core → coupling → shaft → pommel; the shaft no longer dominates.

---

### 10. Display Transforms — the First-Person Framing Fix

The item models parent to `builtin/entity` (like the vanilla trident), which **honours a `display`
block**. First person is the hard gate, so it is tuned to seat the weapon at a natural angle with the
head fully on-screen:

```json
"firstperson_righthand": { "rotation": [0, 20, 45], "translation": [1, 0, 0], "scale": [0.55, 0.55, 0.55] },
"firstperson_lefthand":  { "rotation": [0, -20, -45], "translation": [-1, 0, 0], "scale": [0.55, 0.55, 0.55] }
```

The 45° roll drops the grip toward the lower-right and lifts the head into frame; 0.55 scale keeps
the 1.75-block mesh inside the viewport.

---

### 11. Display Transforms — Full Block

```json
"thirdperson_righthand": { "rotation": [0, 0, 0], "translation": [0, 4, -1], "scale": [0.72, 0.72, 0.72] },
"thirdperson_lefthand":  { "rotation": [0, 0, 0], "translation": [0, 4, -1], "scale": [0.72, 0.72, 0.72] },
"gui":    { "rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6] },
"ground": { "rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3] },
"fixed":  { "rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5] },
"head":   { "rotation": [0, 0, 0], "translation": [0, 14, 0], "scale": [0.6, 0.6, 0.6] }
```

GUI uses a front view so the three prongs spread horizontally over a vertical shaft — a readable
trident silhouette within the constraint below.

---

### 12. Per-Aspect Model Propagation

The mesh, rig and framing are identical across Aspects (only texture and name/tint differ per
Aspect, handled elsewhere), so the full `display` block was propagated to **all nine** models —
`water, fire, earth, lightning, ice, nature, light, darkness, wind` — leaving them byte-identical
(verified by matching MD5). No Aspect can now render with default (broken) framing.

---

### 13. Water Texture Re-Direction

`primordial_trident_water.png` was remapped luminance-first so all sculpted panel/ridge detail
survives:

- **Primary** metal ramp: warm bronze/brown → **cool dark gunmetal** (shadow `#181B22`, steel
  `#343A46`).
- **Bronze** kept only at the very top of the luminance range → **accent, not body**.
- **Cyan/blue energy** islands preserved and gently boosted → primordial-water channels.
- Alpha and near-black void untouched.

This directly kills the "brown stick" reading: dark metal is now the material the eye lands on, cyan
is the energy, bronze is a rare highlight.

---

### 14. Item Name & Tooltip Rework

`PrimordialTridentItem` gained a `getName` override (name tinted with the Aspect's accent colour —
Water = `0x3FD8FF`) and a rebuilt `appendHoverText`. The old design duplicated the item name as a
plain "aspect" line; that duplicate is gone. The new hierarchy, per Aspect state:

- **Implemented (Water):** NAME → *tagline* → blank → **passive** → **active** → blank → *lore*.
- **Unimplemented (8):** NAME → **active** → *"not yet awakened"* → blank → *locked lore*.

Colours: tagline `DARK_AQUA` italic, passive `AQUA`, active `BLUE`, lore/locked `DARK_GRAY` italic.
The charge-throw-return **active** reads on every Aspect because it is the item's own mechanic.

---

### 15. Language Keys

`en_us.json`: `item.duality.water_trident` renamed **"Primordial Trident (Water)" → "Tideborn
Trident."** Added: `water_trident.tagline`, `water_trident.passive`, `water_trident.lore`,
`primordial_trident.active`, `primordial_trident.lore.locked`. The other eight Aspect names are
unchanged (minimal change — only the hero Aspect was renamed). JSON validated by parse.

---

### 16. Truthfulness of the Passive Line

The passive text was written against the real `WaterTridentAspectBehavior`, not invented:

> *"Drowning Tide — every strike drenches the foe with Soaked. Stacks slow them, drown them from
> within, and can wash the weapon from their grip."*

This maps to the actual mechanic: each hit applies Wet + a stacking **Soaked** effect; stacks slow
movement and attack speed, deal drowning magic damage at 3+, and can slip the weapon from the main
hand at 5+. Nothing in the tooltip overstates the implementation.

---

### 17. Test-Safety Analysis

All pinned invariants were preserved, so the trident test suite stays green:

- `TridentAssetIntegrityTest`: **11 bones**, exact parent chain, **no rest rotations**, pivots
  present (values not pinned), texture **512²**, `poly_mesh` flat arrays + valid index ranges,
  triangle count in **[1500, 3000]** (= 2024), **9** item icons 16×16, models `builtin/entity` with
  **no `textures` key** — a `display` block is allowed and was added.
- `TridentAspectRegistryTest`: `displayKey` **string** still equals `"item.duality." + path +
  "_trident"` (the record field was untouched; only the lang *value* changed), and
  `WATER.accentColor() == 0x3FD8FF`.

---

### 18. Build & Compile Verification

`./gradlew compileJava test --tests "*Trident*"` → **BUILD SUCCESSFUL**. Only a pre-existing,
unrelated deprecation warning (`ResourceLocation(String,String)` in `ModItems`) appeared. The trident
tests passed and `processResources` synced every changed asset into `build/resources/main`.

---

### 19. Live-Verification Methodology

- The dev client crashes on boot from a Curios mixin (`InvalidAccessorException: f_19803_` — the
  SRG refmap is not remapped onto the official-named runtime). Fixed **out-of-repo** by launching
  `./gradlew runClient -I <temp>/refmap-init.gradle`, which sets `mixin.env.remapRefMap=true` and
  points `refMapRemappingFile` at `build/createSrgToMcp/output.srg`. (Workaround stays out of the
  repo by project rule.)
- The client auto-loaded the last world; the trident was granted with `/give @s duality:water_trident`.
- Windows-automation drivers (client-relative cursor + `F2`/keypress via Win32) captured each gate.
  Note: leading-slash chat commands must be sent with `MSYS_NO_PATHCONV=1` or Git-Bash rewrites them
  into Windows paths.

---

### 20. Gate Results — First-Person (HARD GATE: PASS)

`run/screenshots/2026-09-09_15.15.45.png`. The trident reads as a legendary primordial weapon: a
**dark ancient-metal shaft** with a **cyan energy channel** descending naturally to the lower-right,
a **dark coupling/hub**, the **glowing cyan primordial core** as the clear focal point, and **three
substantial blade-prongs** fully on-screen at a natural angle. The head does not leave the viewport;
the shaft does not dominate. The prior "long thin stick, tiny detached head" reading is gone.

---

### 21. Gate Results — Tooltip (HARD GATE: PASS)

- **Water (implemented)** — `2026-09-09_15.30.08.png`: **Tideborn Trident** / *Primordial Trident ·
  Water Aspect* / **Drowning Tide…** / **Charge and hurl…** / *"Before the first shore had a name,
  the deep already knew yours."* / vanilla attributes. Correct order, correct colours, **no raw lang
  keys**.
- **Ice (unimplemented)** — `2026-09-09_15.24.56.png`: **Primordial Trident (Ice)** / **Charge and
  hurl…** / *This aspect has not yet awakened.* / *Its aspect still sleeps…* / attributes. Confirms
  the unimplemented branch degrades honestly.

---

### 22. Gate Results — Third-Person & GUI Icon

- **Third-person** — back `2026-09-09_15.31.24.png`, front `2026-09-09_15.31.53.png`: the weapon is
  held upright and correctly on the Duality-armoured player; on-screen prominence is limited by
  vanilla's third-person camera distance, not by the model. Acceptable.
- **GUI icon** — visible in the hotbar and the creative grid: a readable small trident (prongs over
  shaft). The asset tests **forbid a flat sprite** (`builtin/entity`, no `textures` key), so a 3D
  render is the mandated form; the front-view `gui` transform gives the best silhouette available
  under that rule.

---

### 23. VFX — Deferral Rationale & Phase-3 Handoff

The brief lists VFX via existing renderers, and the stop condition forbids entering Phase 3 Water
gameplay. These meet at combat VFX: trails/impacts/sparks are **triggered by throwing and hitting**,
i.e. gameplay. Implementing them means editing `TridentStrikeEntity` and the hit handlers — Phase 3
work. Therefore VFX is **deferred**, not skipped, and the current `hurtEnemy` still uses a vanilla
`SPLASH` burst (pre-existing code, intentionally left untouched under "minimal changes").

Confirmed-present hooks for Phase 3 (no new classes needed):

- `client/combatfeel/WeaponTrailRenderer` — cyan liquid trail on the thrown `TridentStrikeEntity`.
- `client/combatfeel/GroundImpactRenderer` — water ring on impact/return landing.
- `client/combatfeel/SparkRenderer` — the 15%-chance Water arc proc (in place of any vanilla spam).
- `client/vfx/SpellVFXEngine` + `vfx/VFXAPI`/`VFXManager`, driven server→client by
  `element/network/S2CSpellImpactVFXPacket` — for the Soaked/drown application.
- Design reference: `docs/DesignBible/12_VFX_GUIDELINES.md`.

---

### 24. Constraints Honored · Risks · Next Steps

**Honored:** no git commit/push; base `.blend` files untouched; Forge 1.20.1 / Java only; no mixins,
reflection, Fabric, version changes, PlayerAnimator; no `LightningBolt`; architecture maintained;
read-before-modify; no invented classes; stopped at the visual gate.

**Risks / watch-items:** (1) the GUI icon is a 3D render by test mandate — if a crisper 16×16 is ever
wanted, the test contract must change first; (2) third-person prominence is camera-bound, not
model-bound; (3) the eight unimplemented Aspects share Water's re-directed *mesh/framing* but keep
their own textures — each will want the same dark-metal re-direction when its Aspect is authored.

**Next steps (Phase 3, when authorized):** wire the four VFX hooks above into throw/impact/arc;
re-direct the remaining eight Aspect textures to the dark-metal language; then implement Water
gameplay proper. **Not started here by design.**

---

*Evidence screenshots (in `run/screenshots/`): `2026-09-09_15.15.45` (first-person),
`15.30.08` (Water tooltip), `15.24.56` (Ice tooltip), `15.31.24` / `15.31.53` (third-person).*
