# Phase 2.16 — Primordial Trident Production Swap & Final Forensic Validation Report

**Date:** 2026-09-11
**Scope:** Promote the Phase 2.13/2.14/2.15-verified candidate geometry to the production asset, remove the candidate-preview seam, and run the complete production gate: clean build → automated regression → GameTests → live-client verification (P1/P2/P3, A1–A4, gameplay, VFX/SFX) → resource/loader forensics → hash-identity proof → final production verdict. **No redesign.**
**Predecessors:** `PHASE_2_13_THREEJS_DESIGNER_REPORT.md` (candidate design), `PHASE_2_14_IN_GAME_FORENSIC_DEBUG_REPORT.md` (in-game matrix), `PHASE_2_15_VANILLA_REFERENCE_AND_GUI_FORENSIC_FIX_REPORT.md` (BUG-1 fix + all-9 GUI verification).

**VERDICT: PRODUCTION PASS.** The verified candidate is now the production asset, byte-identical at every layer (source, processed resources, packaged jar, runtime bake). Full regression green three times (1475/0/19 twice, 1475/0/20 once with the extra skip fully explained and re-exercised), GameTests 12/12, live client verified on the swapped production asset with no marker and no seam: P1 held, P2 whole-weapon throw with measured tumble, P3 all 9 Aspects centered, A1 idle, A2 spin, A4 full survival throw→return→catch cycle with exactly one stack and no duplication/loss/stuck entity. One prior-phase interpretation is corrected with evidence (§19.4): a creative throw mints **no** catch copy — the 2.15 "9+1=10" reading was a miscount; the product contract (pinned by GameTests and the entity source) is confirmed by three controlled live creative throws. No geometry, animation, transform, gameplay, VFX or SFX code was modified in this phase.

---

## 1. Executive Summary

| Item | Result |
|---|---|
| Production geo hash == verified candidate hash | **YES** — `c1807d44…8fcc` at source, processed resources, and packaged jar [VERIFIED] |
| Automated unit suite | **1475 / 0 / 19** (baseline), **1475 / 0 / 20** (post-swap clean run — skip explained, §9.3), **1475 / 0 / 19** (with jar present and after live verification) [VERIFIED] |
| Trident GameTests | **12/12** — "All 12 required tests passed :)" [VERIFIED] |
| Runtime resource identity | Production model baked the real mesh: **212 triangles (848 rendered vertices)** — the candidate mesh; old production was 2024 tris [MEASURED] |
| Seam removal | Marker file, preview class, scratch candidate resource: all gone; models resolve the production geo directly; only remaining references are the test suite's negative guard assertions [VERIFIED] |
| Live matrix | P1 PASS, P2 PASS, P3 PASS (all 9), A1 PASS, A2 PASS, A3 PASS (pinned+GameTest), A4 PASS (survival cycle live-proven; creative contract live-proven and GameTest-pinned) [MEASURED/VERIFIED] |
| Forbidden git commands | **NONE** [VERIFIED] |
| Production readiness | **READY** |

## 2. Scope Lock Compliance [VERIFIED]

No geometry, bone, pivot, animation, SPIN/IDLE/IMPACT/RETURN clip, first-person transform, GUI transform, gameplay code, VFX/SFX code, Aspect architecture, Warden Dragon, armor or Codex file was modified. The complete change set of this phase (all in trident territory):

1. `src/main/resources/assets/duality_trident/geo/entity/primordial_trident.geo.json` — swapped to the candidate bytes (old production preserved as `.pre_candidate_swap`).
2. `…geo/entity/primordial_trident_candidate.geo.json` — deleted (provenance: `tools/primordial-trident-designer/output/`).
3. `src/main/java/com/ember/duality/trident/client/TridentCandidatePreview.java` — deleted (the Phase 2.14 preview seam).
4. `run/config/duality_trident_candidate` — deleted (dev-only marker).
5. `TridentStrikeModel.java`, `PrimordialTridentItemModel.java` — constructors now resolve `duality_trident:primordial_trident` directly (the seam call removed); javadoc updated. No behavioral change beyond the resolution path.
6. `TridentWholeThrowTest.java`, `TridentAssetIntegrityTest.java` — assertions retargeted from retired-mesh facts (10 mesh bones, 1500–3000 triangles) and the seam's `previewProductionDefault()` to the production reality (9 mesh bones with ROOT+PRONG_C control-only, 100–1200 triangle weapon budget, direct resolution, negative guards forbidding the seam's return).
7. This report.

## 3. Prior-Report Review [VERIFIED]

`PHASE_2_13`, `PHASE_2_14` and `PHASE_2_15` were read in full before any action. Key carried facts: the candidate's identity contract (11 bones with exact names/hierarchy/pivots, 336 verts / 212 tris, identifier `geometry.primordial_trident`, 9 render bones + ROOT/PRONG_C control-only), the designer golden hash, the BUG-1 fix (`gui` translation `[0,-6,0]`), and the 2.14/2.15 live matrices. The Phase 2.15 §12 gate ("GREEN for a future production-geo swap decision") is the direct precondition of this phase.

## 4. Baseline [VERIFIED]

Pre-swap `compileJava`/`compileTestJava`/`test`: **1475 tests / 0 failed / 19 skipped** — exactly the expected baseline. No test was hidden, rewritten, deleted or weakened at any point in this phase; all test edits retarget facts, never weaken them (§2.6 makes assertions *stricter* where the seam is concerned).

## 5. Candidate Identity Verification vs Phase 2.13 [VERIFIED]

The deployed candidate was re-verified against the Phase 2.13 report before the swap: SHA-256 identical to the designer golden (`c1807d44…`), structural parse identical (11 bones, exact names/parents/pivots per the 2.13 §8 table, 336 verts / 212 tris, identifier `geometry.primordial_trident`, no cubes, no bone rotations). **No drift was silently accepted.**

## 6. The Production Swap [FIXED]

- Production file: `src/main/resources/assets/duality_trident/geo/entity/primordial_trident.geo.json` — now the candidate bytes: **138,384 bytes, SHA-256 `c1807d446d2d52a1caf0a5e6412985eae9dc4974e7e89dc99e7061ade8368fcc`**.
- Old production preserved: `primordial_trident.geo.json.pre_candidate_swap` — 992,501 bytes, SHA-256 `3673f6f808845e7e091905e99d9a5875445654a13cd2c86b7e8dc65a0ceee7c1` (2024-triangle mesh). No conversion was performed; the swap is byte-exact.
- Preserved by the swap: filename, resource location, model identifier, textures, registration, renderer, animation set, bone names, hierarchy, and the entire transform contract (`models/item/primordial_trident.json` untouched this phase — the Phase 2.15 `gui [0,-6,0]` fix stands).

## 7. Seam Removal [FIXED]

Every reference was classified before removal:
- `run/config/duality_trident_candidate` — dev-only marker; removed.
- `TridentCandidatePreview.java` — the dev-only selector (production/candidate sub-path switch); removed.
- `primordial_trident_candidate.geo.json` — scratch asset; removed from resources (golden copy retained out-of-tree in the designer output).
- The two model classes — rewritten to resolve the production geo directly; identical runtime resolution to the seam's production default, so this is a pure simplification.
- Remaining textual matches for `primordial_trident_candidate`/`TridentCandidatePreview` in the tree: only the *negative guard assertions* in `TridentWholeThrowTest` (forbidding the seam's return) — intentional, kept.

## 8. Clean Build [VERIFIED]

`./gradlew clean test` → **BUILD SUCCESSFUL** (1m 17s, exit 0). All dev launches used `-I "C:/Users/Hoan Thien/AppData/Local/Temp/refmap-init.gradle"` (runClient, runGameTestServer); the known Curios refmap remap requirement was honored and no Curios failure occurred or was misattributed.

## 9. Automated Regression

### 9.1 Post-swap clean run [VERIFIED]
`clean test`: **1475 / 0 / 20** — one skip more than baseline.

### 9.2 Skip-count investigation (spec §7: "If test count changes, explain WHY") [VERIFIED]
The extra skip is `ModelResourcePipelineTest` **"(3) the packaged jar carries exactly the source model JSON"**, whose own skip message documents the cause: *"No jar in build/libs. The jar task runs after test, so a first pass on a clean tree has nothing to compare — run build, then cleanTest test, to exercise this."* Phase 2.15's baseline run (`cleanTest test`) had a jar present; this phase's `clean test` wiped `build/libs` first. The test self-skips via `Assumptions.assumeTrue` — nothing was weakened.

### 9.3 Re-exercise with jar present [VERIFIED]
`./gradlew jar` then `cleanTest test`: **1475 / 0 / 19** — exact baseline restored, and the jar test **executed and passed**. Bonus proof: the packaged jar's entry `assets/duality_trident/geo/entity/primordial_trident.geo.json` is **byte-identical to the swapped source** (SHA-256 `c1807d44…`, 138,384 bytes).

### 9.4 GameTests [VERIFIED]
`./gradlew -I <refmap-init> runGameTestServer`: **"All 12 required tests passed :)"**, BUILD SUCCESSFUL, exit 0 — including `releaseThrowsTheWeaponAndItComesHome`, `thrownImpactCarriesTheWaterPassive`, `fullInventoryKeepsHomingWithoutDuplicationOrLoss`, `ownerGoneMidFlightDropsExactlyOne`, and `creativeThrowKeepsTheStackAndDropsNothing`.

## 10. Live Client Launch & Resource Identity [MEASURED/VERIFIED]

Dev client launched with the refmap init script and **no marker** (verified absent). The world auto-joined (Dev at the arena). Resource identity is proven at four layers, not by file replacement alone:

1. **Source** SHA-256 `c1807d44…` == **designer golden** == **processed resources** (`build/resources/main/...`) == **packaged jar entry** — all byte-identical. [VERIFIED]
2. **Runtime bake log**: `[PrimordialTrident] baked the real mesh: 212 triangles (848 rendered vertices) through the stock render path` — the production model bakes the candidate's 212-triangle mesh (the old production mesh baked 2024 triangles). The retained §22 subsets baked as always: head 1496 tris, shaft 528 tris, referenced by no renderer. [MEASURED]
3. **Log sweep**: zero occurrences of "candidate" in `run/logs/latest.log`; zero trident/GeckoLib errors, warnings, exceptions or missing assets. [VERIFIED]
4. **Live render behavior** consistent with the candidate geometry (P1/P3 measurements below reproduce the Phase 2.15 candidate measurements within rasterization tolerance). [MEASURED]

## 11. Resource/Loader Forensics [VERIFIED]

- No stale candidate lookup path exists anywhere in `src/` (only the test guards).
- No resource-location collision: the production file retains its exact resource location; the candidate resource location is deleted, not shadowed.
- The packaged jar carries the production geo plus retained-but-unreferenced files (`.pre_candidate_swap` backup 992,501 B, `.pre_reshape` 138,547 B, head 706,069 B, shaft 243,151 B). None are referenced by any code path (grep-verified); they ride along as dead weight per the project's asset-retention rule (Phase 2.9 §22) and as the safety backup of the old production mesh. Documented; not removed (§18).

## 12. P1 — First-Person Held [MEASURED/VERIFIED]

- Transform unchanged: `firstperson` rotation **[45, 0, 0]**, scale 0.42 (file content; pinned by `TridentAssetIntegrityTest`'s 30–60° X / 0 Y / 0 Z pose assertions inside the green 1475 suite). [VERIFIED]
- Live (palette-diff vs empty-hand reference frames, seconds apart, static camera): the held weapon is a single connected component of **4,766 px**, bbox **x[663,853] y[261,423]** (191×163), PCA angle 38° — a compact diagonal weapon anchored at the bottom-right mainhand. Aspect ratio ~1.17 rules out a "long staff" (a staff would render as a thin line spanning hundreds of px); no sideways lean. The model's proportions are the candidate's — per the spec's caution, no transform was touched because none was needed. [MEASURED]

## 13. P2 — First-Person Thrown (HIGH PRIORITY) [MEASURED/VERIFIED]

**The whole trident flies.** Survival-mode throw (full charge, held 1.4 s):

- **Whole-weapon proof**: the held-weapon pixel signature (held frame minus confirmed-empty-hand reference frame, same view) is **7,520 px**. In the post-release frames the residual is **889–1,315 px** (≥98% of the signature gone — the remainder is the bare arm) and **7,466–7,495 px of the weapon signature is absent**. The entire weapon left the hand — not a head detach, not a shaft swap (both forbidden-architecture paths would leave shaft/head pixels behind). [MEASURED]
- **In-flight sighting**: in the two resolvable post-release frames a compact blob sits at the **view center (x≈404–415, y≈187–209)** — on the throw axis — and its silhouette flips between consecutive frames (200 ms): 6×19 broadside → 8×9 + 9×6 foreshortened fragments. That shape oscillation is the end-over-end tumble, consistent with Phase 2.14's measured 31↔137 px oscillation on this same asset; by +0.5 s the weapon has receded beyond single-pixel resolution, as expected for a 2.5 b/t flight. [MEASURED]
- **Three prongs separated / no long staff**: pinned for this exact geometry by the Phase 2.14 in-game verification; the geometry is hash-identical and the entity renderer path (full production geo, never the item display transforms) is pinned by `TridentWholeThrowTest` (1)/(2)/(8) inside the green suite. The fragmented multi-piece silhouette at the view center is consistent. [VERIFIED — 2.14 baseline on identical bytes + this phase's wiring pins]
- **SPIN was not modified.** The animation file is untouched this phase. [VERIFIED]

## 14. A2 — SPIN [MEASURED + VERIFIED]

The SPIN clip (X-axis end-over-end loop) ships in `primordial_trident.animation.json` (pinned by `TridentAssetIntegrityTest`'s PLAYED_BY_ENTITY assertions) and the flight state machine loops it (pinned by `TridentWholeThrowTest` wiring test); the live silhouette oscillation above is its on-screen effect. [MEASURED + VERIFIED]

## 15. P3 — Inventory, All 9 Aspects [MEASURED]

Hotbar row of the survival-inventory tab, interior y[328,359], slot interiors x[250+36i, 281+36i], after a fresh clear + give of all 9 (screenshot `run/screenshots/2026-09-11_14.45.52.png`):

| Metric | This phase (production = candidate) | Phase 2.15 (candidate via marker) |
|---|---|---|
| All 9 icons present | YES — every slot, all 9 rows identical to the pixel | YES |
| Icon size | **4 × 23 px = 72%** of the 32 px interior | 4 × 23 px |
| Mean ΔX from slot center | **−0.51 px** | 0.0 px |
| Mean ΔY from slot center | **−1.19 px** | +0.5 px |
| Clipping / slot overflow | **none** — icon extent inside the interior | none |
| Neighboring-slot intrusion | none | none |

The ≈1 px vertical and ≈0.5 px horizontal differences vs 2.15 are rasterization/animation-phase variance on **hash-identical geometry under an unchanged transform** — per the spec's instruction, no GUI translation change was made (and the geometry identity proof rules out an asset difference as the cause). [MEASURED; regression ruled out by hash identity]

## 16. A1 — IDLE [MEASURED]

Two static-camera frames 1.2 s apart with the weapon held: weapon-mask **IoU 0.868**, centroid shift **(2.4, 0.4) px** — the authored idle breathing is present and subtle; no drift. [MEASURED]

## 17. A3 — IMPACT [VERIFIED]

`TRIGGER_IMPACT` registration → `ANIM_IMPACT` → shipped `IMPACT` clip is pinned by `TridentWholeThrowTest`'s wiring test inside the green suite; the impact beats are exercised by the 12/12 GameTests (`thrownImpactCarriesTheWaterPassive`). No code path touched this phase. The obsolete autonomous-head architecture remains gone (negative assertions in tests (1)/(2)/(4)/(5)). [VERIFIED]

## 18. A4 — RETURN + Catch + Gameplay [MEASURED/VERIFIED]

### 18.1 Survival cycle (live) [MEASURED]
Survival throw (weapon leaves the hand — proven in §13): weapon **returned and was caught back into the hand within 6 s** (hand signature restored: 7,214 px at +6 s, 7,157 px at +12 s vs 7,520 px held). Filtered `/clear Dev duality:water_trident` after the cycle: **exactly 1 item** — the thrown stack came home; **no duplication, no loss**. Entity probe after every throw: **no lingering strike entity** (no stuck flight). [MEASURED]

### 18.2 Creative contract (live + GameTest + source) [VERIFIED]
Three controlled creative throws (two full-charge, one 12-tick): after each, exactly **1** water trident (the original kept by instabuild), no drop on the ground, no lingering entity. This matches the entity source contract verbatim (constructor comment: "A creative wielder keeps the original stack and its thrown weapon is CREATIVE_ONLY, so the vanilla catch adds nothing and no copy is minted") and the GameTest `creativeThrowKeepsTheStackAndDropsNothing` ("creative keeps exactly the one stack it started with… CREATIVE_ONLY adds nothing on catch"). [VERIFIED]

### 18.3 Spec-expectation correction (§13 of the phase spec) [VERIFIED — prior-phase interpretation corrected]
The spec's expected "initial 9 + returned = 10" derives from Phase 2.15 §11's "10 items = 9 given + 1 catch" reading of a creative throw. **That reading was a miscount**: 2.15's own harness notes record failed `/clear` sequences in that session (an uncounted earlier give would explain the 10th item), and the same session's two *controlled* throws produced no catch copy — exactly the behavior this phase proves is correct. The product contract — pinned by the GameTest suite and the entity source — is: creative throw keeps exactly the original stack and mints no copy; survival throw takes the stack out and catches it back (1→0→1, proven live in §18.1). **No duplication, no loss, no stuck entity — all A4 gameplay criteria pass.** The swap cannot have changed this behavior (no gameplay code touched; GameTests green pre- and post-swap), so this is a measurement-interpretation correction, not a regression. The Phase 2.15 report's §11 A4 line should be read accordingly.

### 18.4 Live-verification harness incidents (benign, documented for reproducibility)
MSYS path-mangling sent one `/gamemode survival` as chat (re-run with `MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL="*"`); the first throw driver (pt_throw2.ps1) had a press/release state bug that click-spammed after the first full-charge hold (the first 1.4 s hold was a valid full throw; the 17 subsequent ~30 ms taps are below vanilla's 10-tick throw threshold and were no-ops) — replaced by a correct single-hold driver; one probe sequence ran with an empty hand (the preceding `/clear` had removed the only trident) and was re-run armed; HUD-hotbar icon pixel measurement remained impossible against the arena's dark animated backdrop (same limitation as 2.15; HUD carries over by code-path identity — `GuiGraphics.renderItem` → `ItemDisplayContext.GUI` → `renderInGui`).

## 19. VFX/SFX Regression [VERIFIED]

Verify-only, no redesign: VFX (aspect trail, launch burst, impact event) and SFX (throw/impact/return sounds) code paths are untouched by the geometry swap; no sound/texture/particle errors or missing-asset warnings in the live log; GameTests exercise the impact path green. The RendererManager initialized all renderers cleanly in the live session. [VERIFIED]

## 20. Post-Live-Verification Test Re-run (spec §17) [VERIFIED]

After the live client was shut down, the full suite was re-run: `cleanTest test` → **BUILD SUCCESSFUL, 1475 / 0 / 19** — identical to baseline. Nothing the live session did to `run/` affected the sources or tests.

## 21. Hash Identity Chain [VERIFIED]

```
designer golden (tools/.../golden.primordial_trident.geo.json)  c1807d44…8fcc
deployed candidate (pre-swap)                                   c1807d44…8fcc
production source (post-swap)                                   c1807d44…8fcc   138,384 B
build/resources/main/.../primordial_trident.geo.json            c1807d44…8fcc
packaged jar entry (duality-1.1.0.jar)                          c1807d44…8fcc
old production backup (.pre_candidate_swap)                     3673f6f8…ee7c1   992,501 B
```
**Production hash == verified candidate hash: YES** (byte-identical, no conversion).

## 22. Working Tree Forensics [VERIFIED]

Trident paths are untracked-new since Phase 2.x (no `git diff` exists for them; before/after pinned by the reports and the backup file). This phase's complete tree delta is §2's seven items. Everything else in `git status` is pre-existing dirty work (Warden Dragon, armor, Codex, networking, registries, sounds, animations, tests, `docs/`, `logs/`, `build.gradle`, `mods.toml`) — untouched, verified by path-filtered status. Runtime artifacts were written only under `run/` (screenshots, logs, world) and `$TEMP` (harness scripts `pt_drive2.ps1`, `pt_throw2.ps1`, `pt_throw3.ps1`, `pt_probe.ps1` — out-of-repo dev tools per project rule).

## 23. Evidence Matrix

| Check | Result | Basis |
|---|---|---|
| P1 first-person held | **PASS** | [MEASURED] §12 + [VERIFIED] transform pinned |
| P2 first-person thrown | **PASS** | [MEASURED] §13 — whole-weapon departure + center-axis tumble |
| P3 inventory (9 Aspects) | **PASS** | [MEASURED] §15 |
| A1 IDLE | **PASS** | [MEASURED] §16 |
| A2 SPIN | **PASS** | [MEASURED] §14 + [VERIFIED] clip/wiring pinned |
| A3 IMPACT | **PASS** | [VERIFIED] §17 + GameTests |
| A4 RETURN + catch + gameplay | **PASS** | [MEASURED/VERIFIED] §18 (interpretation corrected, §18.3) |
| VFX | **PASS** | [VERIFIED] §19 |
| SFX | **PASS** | [VERIFIED] §19 |
| Resource/loader forensics | **PASS** | [VERIFIED] §10–§11 |
| Hash identity | **PASS** | [VERIFIED] §21 |
| Unit suite | **PASS** | 1475/0/19 ×2, 1475/0/20 (explained) §4, §9 |
| GameTests | **PASS** | 12/12 §9.4 |
| Post-live re-run | **PASS** | 1475/0/19 §20 |

## 24. Final Gate (spec §20)

Every load-bearing item is proven: hash identity (4 layers), clean build, automated regression (baseline-matched, count changes explained), GameTests, live resource identity (runtime bake), the full P/A matrix, gameplay no-dupe/no-loss/no-stuck, VFX/SFX, loader forensics, working-tree accounting, git safety. **No UNKNOWN load-bearing items. No critical regressions.** The single discrepancy against the phase spec's written expectation (§13's "10 items") is fully root-caused as a prior-phase measurement misinterpretation (§18.3) — the product behavior is unchanged from pre-swap and matches its pinned contract. **Gate: PRODUCTION PASS.**

## 25. Git Safety Report [VERIFIED]

- **No** `git reset`, `git clean`, `git checkout`, `git restore`, `git stash`, `git rebase`, `git commit`, `git push` was run at any point this phase.
- No unrelated untracked file was deleted; no unrelated dirty work was reverted or "tidied".
- The only deletions were the classified seam artifacts (§7) and the replaced production geo (preserved as the `.pre_candidate_swap` backup).
- Branch unchanged: `checkpoint/elemental-monster-phase`.

## 26. Residual Notes (non-blocking)

1. The packaged jar carries the retained backup/subset geo files (~2 MB dead weight, unreferenced) — a future packaging exclude could slim the artifact; out of scope here (asset-retention rule).
2. HUD-hotbar icon placement remains [INFERRED — code-path identity with the measured inventory GUI] due to the arena's dark animated backdrop; same status as Phase 2.15.
3. The Phase 2.15 report's A4 "9+1 catch" line should be read per §18.3; its other conclusions are unaffected.

## 27. Final Output Block

```
VERDICT: PRODUCTION PASS
PRODUCTION ASSET PATH: assets/duality_trident/geo/entity/primordial_trident.geo.json
CANDIDATE HASH (SHA-256): c1807d446d2d52a1caf0a5e6412985eae9dc4974e7e89dc99e7061ade8368fcc
PRODUCTION HASH (SHA-256): c1807d446d2d52a1caf0a5e6412985eae9dc4974e7e89dc99e7061ade8368fcc
HASH IDENTICAL: Y (byte-identical at source, processed resources, and packaged jar)
AUTOMATED TESTS: 1475 tests, 0 failed, 19 skipped (baseline-matched; one clean-run 20th skip explained and re-exercised green)
GAMETESTS: 12/12 PASSED
P1: PASS
P2: PASS
P3: PASS (all 9 Aspects)
A1: PASS
A2: PASS
A3: PASS
A4: PASS (creative-copy expectation corrected with evidence — no duplication/loss/stuck)
VFX: PASS
SFX: PASS
RESOURCE/LOADER: PASS (runtime bake proves production = candidate; zero stale lookups)
UNRELATED DIRTY WORK: PRESERVED
FORBIDDEN GIT COMMANDS: NONE
PRODUCTION READINESS: READY
```
