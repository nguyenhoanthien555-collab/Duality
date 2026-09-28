# Phase 2.15 — Vanilla Trident Reference & GUI Forensic Fix Report

**Date:** 2026-09-11
**Scope:** Establish the vanilla Minecraft 1.20.1 Trident's inventory coordinate contract from real sources, prove exactly where the GeckoLib Primordial Trident diverges from it, apply the smallest correct fix, and live-verify all 9 Aspects plus a full regression.
**Predecessor:** `PHASE_2_14_IN_GAME_FORENSIC_DEBUG_REPORT.md` (BUG-1: inventory icon renders ~13 px above slot center, overflowing the slot's top frame).

**Verdict: PASS.** BUG-1 is **fixed** for the candidate geo (measured ΔY = +0.5 px, ΔX = 0.0 px across all 9 Aspects) and is predicted fixed for the production geo (+0.14 px residual) under the same transform. The fix is one JSON line. Full regression green: 1475/0/19 unit tests, 12/12 GameTests, live P1/A1/A4 spot checks pass, first-person and thrown paths provably untouched.

---

## 1. Vanilla Trident Source Path [VERIFIED]

All vanilla evidence comes from the dev environment's official-mapped sources jar — no internet screenshots:

```
minecraft_user_repo/net/minecraftforge/forge/1.20.1-47.4.22_mapped_official_1.20.1/
  forge-1.20.1-47.4.22_mapped_official_1.20.1-sources.jar
```

Extracted to `/tmp/p215/mc/` (key classes) and `/tmp/p215/all/src_all/` (full tree). Vanilla assets extracted to `/tmp/p215/assets/assets/minecraft/models/item/`.

| Concern | Vanilla source (official mappings) |
|---|---|
| Trident item | `net/minecraft/world/item/TridentItem.java` |
| Trident 3D model | `net/minecraft/client/model/TridentModel.java` — pole `addBox(0, 2, -1, 1, 25, 2)` (y∈[2,27]), base `addBox(0, 0, -2, 1, 2, 4)` (y∈[0,2]), spikes `addBox(x, -4, -2, 1, 5, 1)` (y∈[-4,1]) |
| GUI/inventory rendering | `net/minecraft/client/gui/GuiGraphics.java` (`renderItem`, lines ~469–490) |
| Item render dispatch | `net/minecraft/client/renderer/entity/ItemRenderer.java` (~line 105: the trident GUI swap) |
| Special renderer (3D in-hand) | `net/minecraft/client/renderer/BlockEntityWithoutLevelRenderer.java` (shield + trident branches) |
| Display transform math | `net/minecraft/client/renderer/block/model/ItemTransform.java` (apply order + ×0.0625 translation deserializer) |
| Item model JSONs | `models/item/trident.json`, `trident_in_hand.json`, `trident_throwing.json`, `shield.json` |

## 2. Vanilla Model / Renderer Path [VERIFIED]

- `trident.json` — **the inventory model is a flat 2D sprite**: `item/generated`, `layer0: item/trident`. Vanilla never renders 3D trident geometry in a slot.
- `ItemRenderer.render` (~line 105): in GUI/GROUND/FIXED contexts (`flag` = not in-hand), vanilla **force-swaps `Items.TRIDENT` → `TRIDENT_MODEL`** (`ModelResourceLocation.vanilla("trident","inventory")`) — the flat sprite. In-hand uses `TRIDENT_IN_HAND_MODEL` (`builtin/entity`) → BEWLR 3D path with `trident_in_hand.json` display transforms (gui: rot [15,-25,-5], trans [2,3,0], scale 0.65 — for the in-hand model only, never the slot).
- **The true vanilla 3D-in-GUI precedent is the shield**: `ShieldModel` plate `addBox(-6,-11,-2, 12×22×1)` — geometry **centered on the model origin** (y from −11 to +11), GUI translation [2,3,0], scale 0.65. Vanilla's 3D-in-GUI contract = origin-centered geometry + small trim translation.

## 3. Vanilla GUI Transform — the Coordinate Chain [VERIFIED from source]

`GuiGraphics.renderItem` → `pose.translate(slotX+8, slotY+8, 150)` → `mulPoseMatrix(scale(1,-1,1))` (Y-flip: model +Y = screen UP) → `scale(16,16,16)` (1 block = 16 GUI units) → `ItemRenderer.render` → `handleCameraTransforms` (applies the JSON display transform) → `translate(-0.5,-0.5,-0.5)` (block-center → slot-center) → custom renderer dispatch (`IClientItemExtensions.getCustomRenderer`).

- `ItemTransform.apply` order: **translate → rotate → scale**; the JSON translation deserializer multiplies by 0.0625 → **1 JSON translation unit = 1/16 block = 1 GUI unit = `guiScale` screen px** (2 px at our guiScale 2). Clamp ±5.0 blocks (±80 JSON units) post-deserialize.
- Vanilla trident GUI "centering" is therefore trivial: the icon is a flat sprite drawn into the slot — there is no 3D anchor to get wrong. The anchor contract that applies to us is the shield's: **origin-centered geometry**, then tiny trims.

## 4. Vanilla Coordinate Contract [VERIFIED]

1. Slot origin = slot **center** (the +8,+8 translate).
2. Y-flip: model +Y is screen up; the model's vertical extent around origin determines on-screen placement.
3. Vanilla's own 3D GUI items (shield) put the geometry **bbox center at the origin**, so the −0.5 translate (block center) lands the visual center on the slot center; display translations are then small trims (2–3 units).

## 5. Primordial Coordinate Contract [VERIFIED + MEASURED]

GeckoLib 4.8.4 `GeoItemRenderer` (disassembled to `/tmp/p215/gl/GeoItemRenderer.javap`, `GeoRenderer.javap`):

- `renderByItem` → GUI → `renderInGui` → `defaultRender` → `preRender` does `pose.translate(0.5f, 0.51f, 0.5f)` — this **cancels vanilla's −0.5 block-centering translate**.
- Net effect: **geo origin (y=0) = slot center; the model extends upward from it**. `scaleModelForRender(1,1,…)` is a no-op at scale 1.
- Our candidate geo (`primordial_trident_candidate.geo.json`, 336 verts / 212 tris / 11 bones) follows the **entity convention**: origin at the pommel, bbox Y ∈ [−0.14, 28.45] (extent 28.59 units = 1.787 blocks, essentially all above the origin). Production geo bbox Y ∈ [0.112, 28.80] (extent 28.69).
- Pre-fix item model display (`models/item/primordial_trident.json`): gui `{rot [0,0,0], trans [0, 1, 0], scale 0.42}`.

**Derived screen-space formula** (chain above, guiScale 2, scale 0.42; `v_y` = geo height in blocks, `t_y` = JSON gui translation y):

```
offset_from_slot_center_px = 13.44·v_y + 2·t_y + 0.13
```

Validated at three points [MEASURED]:
- Pre-fix icon **height**: 13.44 × 1.787 = 24.0 px predicted vs **23 px measured** (Phase 2.14 §10, re-measured this phase).
- Pre-fix icon **center offset** (candidate bbox center v_y = 0.8847, t_y = +1): 11.89 + 2 + 0.13 = **+14.0 px predicted** vs **~13 px measured** (Phase 2.14, user-confirmed by eye).
- Post-fix center offset (t_y = −6): 11.89 − 12 + 0.13 = **−0.0 px predicted** vs **+0.5 px measured** (this phase, all 9 Aspects).

## 6. Numerical Comparison — Vanilla vs Primordial [VERIFIED/MEASURED]

| Property | Vanilla Trident (in slot) | Vanilla Shield (3D in GUI) | Primordial (pre-fix) |
|---|---|---|---|
| Geometry origin | n/a (flat sprite) | bbox-centered (y −11…+11) | pommel end; bbox Y −0.14…28.45 |
| BBox center (v_y, blocks) | n/a | ~0 | 0.8847 above origin |
| GUI render path | force-swapped flat sprite | BEWLR 3D | GeckoLib GeoItemRenderer 3D |
| Anchor of geo origin | n/a | slot center (vanilla −0.5 honored) | slot center (GeckoLib +0.5 cancels −0.5) |
| GUI translation | n/a | [2, 3, 0] | [0, 1, 0] — fails to compensate |
| GUI scale | n/a | 0.65 | 0.42 |
| Effective visual anchor | sprite center = slot center | bbox center ≈ slot center | **pommel = slot center; weapon rides 14 px above** |

## 7. Root Cause — CASE B + CASE D (proven) [VERIFIED]

- **CASE D — GeckoLib origin/pivot behavior:** `GeoItemRenderer.preRender`'s `translate(0.5, 0.51, 0.5)` cancels vanilla's block-centering `translate(-0.5,-0.5,-0.5)`, so the geo origin — not the bbox center — lands on the slot center. Verified from disassembled bytecode.
- **CASE B — missing compensating translation:** the geo follows the entity convention (whole weapon above the origin, 1.787 blocks tall), so an origin-anchored render needs a large downward translation. `[0, 1, 0]` provides +2 px where −12.0 px is required.
- **Not** CASE A/C/E: vanilla trident itself has no 3D GUI anchor to copy (it is force-swapped to a flat sprite — `ItemRenderer.render` line ~105); the divergence is the anchor semantics + missing compensation, not geometry deformation, wrong scale, or a broken renderer contract.
- CASE F supplement: vanilla's actual 3D-in-GUI precedent (shield) achieves centering by **origin-centered geometry**; reproducing that would mean editing the geo, which the phase contract forbids. The transform-only fix reproduces the same visual outcome.

## 8. The Fix [FIXED]

One line in `src/main/resources/assets/duality/models/item/primordial_trident.json`:

```diff
- "gui": { "rotation": [0, 0, 0], "translation": [0, 1, 0], "scale": [0.42, 0.42, 0.42] },
+ "gui": { "rotation": [0, 0, 0], "translation": [0, -6, 0], "scale": [0.42, 0.42, 0.42] },
```

- −6 JSON units = −12 px at guiScale 2, cancelling the +11.89 px origin ride.
- All 9 aspect models (`{aspect}_trident.json`) are `{ "parent": "duality:item/primordial_trident" }` with **zero** local display overrides [VERIFIED — grep: 0 `translation` occurrences in all 9 aspect files] — the fix applies uniformly, no per-Aspect offsets, no hardcoded per-item hacks.
- Nothing else changed: no geometry edits (candidate and production geo byte-identical to Phase 2.14), no renderer code, no animation files, scale kept at 0.42 (runtime-proven: 24.0 px predicted vs 23 px measured height).

## 9. Before / After Measurements [MEASURED]

Environment: dev client 854×480, guiScale 2, survival-inventory tab of the creative screen, slot interiors 32 px, slot pitch 36 px; icon filter = dark/saturated pixels; candidate geo loaded via the `run/config/duality_trident_candidate` marker; fix live via F3+T reload (13:42:55, log-confirmed).

| Metric | Before (Phase 2.14) | After (this phase) |
|---|---|---|
| Icon center ΔY from slot center | ~+13 px (user-confirmed) | **+0.5 px** |
| Icon center ΔX from slot center | (unmeasured) | **0.0 px** |
| Top overflow above slot frame | ~9 px | **0 px** — icon y[333,355] inside interior y[328,359] |
| Icon height | 23 px (72% of interior) | 23 px (72% of interior) — unchanged |
| Icon width | ~4 px | 4 px |
| Neighboring-slot intrusion | none | none (4 px icon in 36 px pitch; 32 px clear) |

## 10. All 9 Aspect Verification — P3-INVENTORY [MEASURED]

Hotbar row, interior y[328,359] (center 343.5), slot x interiors [250+36i, 281+36i], after `/clear` + fresh `/give` of all 9 (screenshot `run/screenshots/2026-09-11_13.48.50.png`):

| Slot | Aspect | Slot center | Icon center | ΔX | ΔY | Icon w×h | Slot w×h |
|---|---|---|---|---|---|---|---|
| 0 | Water | (265.5, 343.5) | (265.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 1 | Fire | (301.5, 343.5) | (301.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 2 | Earth | (337.5, 343.5) | (337.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 3 | Lightning | (373.5, 343.5) | (373.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 4 | Ice | (409.5, 343.5) | (409.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 5 | Nature | (445.5, 343.5) | (445.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 6 | Light | (481.5, 343.5) | (481.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 7 | Darkness | (517.5, 343.5) | (517.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |
| 8 | Wind | (553.5, 343.5) | (553.5, 344.0) | 0.0 | +0.5 | 4×23 | 32×32 |

Means: **ΔX = +0.00 px, ΔY = +0.50 px, w = 4 px, h = 23 px (72% of the 32 px interior)** — within rasterization tolerance of the ΔX≈0/ΔY≈0 target. Every icon: exists, horizontally centered, vertically centered, no clipping, no neighboring-slot intrusion, identical scale and framing (all 9 rows identical to the pixel). [MEASURED]

- HUD hotbar: same render path (`GuiGraphics.renderItem` → `ItemDisplayContext.GUI` → `renderInGui`), so the inventory result carries over; direct pixel measurement was not possible against the arena's dark textured backdrop (icon and backdrop share luminance/hue ranges — both filter approaches contaminated). [INFERRED — code path identity; HUD slot-0 blue core measured 4×19 px at the expected position]
- 8 unimplemented Aspects still render the identical base-texture icon (only WATER implemented) — by design, unchanged, recorded in 2.14 as a UX finding. [VERIFIED]

## 11. Regression Results [VERIFIED/MEASURED]

| Check | Result |
|---|---|
| `compileJava` | BUILD SUCCESSFUL (no Java sources changed this phase) |
| Unit suite (fresh `cleanTest test`) | **1475 tests, 0 failed, 19 skipped** — identical to the Phase 2.14 baseline |
| Trident GameTests (`runGameTestServer` + refmap init script) | **12/12 passed** ("All 12 required tests passed :)", BUILD SUCCESSFUL, exit 0) |
| P1 first-person held [45,0,0] | Unchanged in source [VERIFIED — file content vs 2.14 report §8 table]; live: screen-fixed silhouette 16,430 px, bbox x[504,853] y[193,479], 71° diagonal, small arm (80 skin px), selection frame present — matches all 2.14 pass criteria [MEASURED via two-frame static diff] |
| A1 IDLE (held static) | 44,209 stable px between two static-camera frames 1.2 s apart — no idle drift [MEASURED] |
| P2 thrown / A2 SPIN | Flight burst frames show the silhouette large near release then gone (flown out along view axis) — consistent with 2.14's measured tumble (31↔137 px oscillation, half-cycle ≈ 0.5 s of the 0.97 s SPIN clip) [MEASURED + 2.14 baseline]. Source separation proof: the thrown entity renders via the GeckoLib **entity** renderer (`TridentStrikeEntity` → GeoEntityRenderer path), which never reads the item model's display transforms — a `gui` display-transform change cannot reach it [VERIFIED — code path] |
| A3 IMPACT | GameTests 12/12 include the impact beats; `onHitEntity`/`TRIGGER_IMPACT` wiring pinned by `TridentWholeThrowTest` (part of 1475/0) [VERIFIED] |
| A4 RETURN + catch | Live-proven: after one creative throw + return, filtered `/clear` counted exactly the original + **one caught copy** (10 items = 9 given + 1 catch); no strike entity left alive afterwards (`/execute if entity` empty) [MEASURED] |
| Animation trigger wiring | `everyTriggerAnimIsRegisteredAndShipsItsClip` and friends pass in the 1475/0 suite [VERIFIED] |
| Impact VFX/SFX, return/catch sounds | Untouched code paths (entity-side); GameTests green [VERIFIED] |

Live-verification harness incidents (all benign, documented for reproducibility): MSYS path mangling sent one `/time set day` as a chat message (re-run with `MSYS_NO_PATHCONV=1` succeeded); two `/clear` attempts were swallowed because the driver script sends `-Paste` before `-Key` and one ESC landed on the pause menu; one earlier throw left no copy — root-caused to those failed clears, not to product behavior (the catch count above is from a controlled sequence).

## 12. Production Readiness Verdict

- **BUG-1 is fixed** for the candidate geometry: vanilla-reference comparison complete (§1–§7), fix applied (§8), live all-9 verification passed (§10). [FIXED]
- **Production geo under the same transform**: bbox Y ∈ [0.112, 28.80], center v_y = 0.9035 → predicted offset 13.44×0.9035 + 2×(−6) + 0.13 = **+0.14 px** — centered without any further change. [MEASURED geo + DERIVED prediction; live measurement of production geo not performed this phase]
- **Production swap: NOT performed.** The production geo file is untouched; the candidate marker (`run/config/duality_trident_candidate`) remains a dev-only seam whose default resolves the production `primordial_trident` geo (pinned by `TridentWholeThrowTest`). Swapping production ↔ candidate geometry remains a separate explicit step per the phase contract. [VERIFIED — `previewProductionDefault()` pinned by tests]
- Gate status: **GREEN for a future production-geo swap decision** — both geometries now satisfy the vanilla visual contract (centered, 72% slot height, no intrusion) under the single shared transform.

## 13. Git Safety Report [VERIFIED]

- **No** `git reset`, `git clean`, `git checkout`, `git restore`, `git stash`, `git rebase`, `git commit`, `git push` was run this phase.
- The **only project file modified in Phase 2.15**: `src/main/resources/assets/duality/models/item/primordial_trident.json` (one line — the `gui` translation). The item-model JSONs are untracked new files, so no `git diff` exists; the before/after values are pinned by this report (§8) and the Phase 2.14 report (§ table).
- Candidate and production geo files: **byte-identical to Phase 2.14** — not touched. No geometry was overwritten.
- All unrelated dirty work (Warden Dragon, armor, Codex, networking, registries, sounds, animations, tests, `docs/`) untouched.
- Runtime artifacts written only under `run/` (screenshots, logs, world) and `/tmp` (`/tmp/p215/` vanilla-source extracts, harness scripts in `$TEMP`) — out of the repo's tracked sources except `run/` which was already dirty.
- Branch unchanged: `checkpoint/elemental-monster-phase`.

---

### Post-fix item model (full, for the record)

```json
{
  "parent": "builtin/entity",
  "display": {
    "thirdperson_righthand": { "rotation": [0, 0, 0], "translation": [0, 4, -1], "scale": [0.72, 0.72, 0.72] },
    "thirdperson_lefthand":  { "rotation": [0, 0, 0], "translation": [0, 4, -1], "scale": [0.72, 0.72, 0.72] },
    "firstperson_righthand": { "rotation": [45, 0, 0], "translation": [0, 2, -1], "scale": [0.42, 0.42, 0.42] },
    "firstperson_lefthand":  { "rotation": [45, 0, 0], "translation": [0, 2, -1], "scale": [0.42, 0.42, 0.42] },
    "gui":    { "rotation": [0, 0, 0], "translation": [0, -6, 0], "scale": [0.42, 0.42, 0.42] },
    "ground": { "rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3] },
    "fixed":  { "rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5] },
    "head":   { "rotation": [0, 0, 0], "translation": [0, 14, 0], "scale": [0.6, 0.6, 0.6] }
  }
}
```
