# Phase 2.14 — Primordial Trident Full In-Game Forensic Debug Report

Phase: **2.14** — Full In-Game Forensic Debug
Date: 2026-09-11
Branch: `checkpoint/elemental-monster-phase`
Candidate under test: `primordial_trident_candidate.geo.json` (Phase 2.13 output), loaded through a removable dev-only marker — the production asset was never touched.

Claim labels used throughout: **[VERIFIED]** (directly observed/verified this phase), **[FIXED]** (defect found and repaired this phase), **[MEASURED]** (numeric measurement from runtime data), **[INFERRED]** (reasoned from evidence, not directly observed), **[UNKNOWN]** (not resolved this phase).

---

## 1. Executive Summary

The Phase 2.13 candidate trident geo (336 verts, 212 tris, 11-bone rig) was loaded into the real Minecraft + Forge 1.20.1 + GeckoLib 4.8.4 runtime through a removable dev-only marker seam and put through the full P1/P2/P3 + A1–A4 matrix.

**What passed.** The candidate loads, textures, renders, animates and flies. First-person held (P1, both hands), first-person thrown (P2 — the high-priority X-axis end-over-end tumble is real and measured, the three prongs read separated, no "long staff" bug), A1 IDLE (user-confirmed breathing), A2 SPIN, A3 IMPACT (Phase 2.11 triggerableAnim fix proven in game), A4 RETURN (full homecoming + vanilla catch, proven both in-game and by an instrumented GameTest trace). The GameTest suite was repaired from 3/12 failing to **12/12 passing** — every failure was a harness defect, not a product defect; the trace explicitly vindicated the lifecycle code. Unit suite: **1475 tests, 0 failed, 19 skipped**.

**What did not pass.** P3 inventory/HUD icon placement has a real, measured, user-confirmed defect: the trident's GUI icon renders ~13px **above** the slot's vertical center, overflowing the slot's top frame edge by ~9px, in both the inventory GUI and the HUD hotbar. Scale itself is correct (0.42 verified by geometry math; icon height 23px = 72% of the 32px slot interior, inside the 70–80% target). Evidence points at the GUI display-transform/render layer, **not** the candidate geometry — the candidate geo was never modified, per the phase contract.

**Verdict: PARTIAL PASS.** Everything except the P3 icon vertical-offset defect works; that defect is a transform-layer bug to fix in a follow-up, and the production swap is blocked on it.

---

## 2. Baseline

- Unit tests at phase start: **1475 tests, 0 failed, 19 skipped** — `BUILD SUCCESSFUL` (gradle `test`). [VERIFIED]
- Mid-phase, after the seam assertions were added to `TridentWholeThrowTest` but before the two client models were wired through the seam, tests (1) and (2) failed as expected (the seam pattern was not yet in the models) — driving the wiring fix, after which the suite returned to **1475 / 0 / 19**. [VERIFIED — /tmp/p214_test.log shows the 2-failure intermediate, /tmp/p214_test2.log + build/test-results show 0 failures final]
- `runGameTestServer` baseline: **3 required tests failed** (`releasethrowstheweaponanditcomeshome`, `creativethrowkeepsthestackanddropsnothing`, `ownergonemidflightdropsexactlyone`), with `drowningpressurestartsatthreestacks` flaky across runs (3 or 4 failures depending on run). [VERIFIED — /tmp/gametest2.log, /tmp/gametest3.log, and prior history]
- These 3 failures match the known pre-existing WIP failures recorded for this branch — Phase 2.14 took them as its GameTest audit scope (§18). [VERIFIED]
- Compile: clean (only pre-existing deprecation notes in unrelated `SkillProjectile.java`). [VERIFIED]

---

## 3. Current Candidate Asset

- File: `src/main/resources/assets/duality_trident/geo/entity/primordial_trident_candidate.geo.json` (Phase 2.13 output; mtime 2026-09-11 10:34, unmodified since). [VERIFIED]
- Geometry: **336 vertices, 212 triangles**, full 11-bone rig (ROOT, SHAFT, POMMEL, CORE, HEAD, PRONG_L/C/R, PRONG_L/C/R_TIP), Bedrock 1.12.0 geo with `poly_mesh`. [VERIFIED]
- Bounding box: min **[-2.997, -0.14, -1.331]**, extent **[5.99, 28.59, 2.66]** units. [MEASURED]
- Production geo for comparison: 1189 verts, min [-3.59, 0.112, -1.717], extent [7.18, 28.69, 3.50] — nearly the same height (28.69 vs 28.59 units), relevant to §20/§21. [MEASURED]

---

## 4. Production Asset Protection

- `primordial_trident.geo.json` (production) **was never modified this phase** — file mtime still 2026-09-09 14:36, content untouched; only read for comparison. [VERIFIED]
- The candidate is loaded exclusively through `TridentCandidatePreview.geoSubPath()`: without the marker file `run/config/duality_trident_candidate` present in the dev client's working directory, both client models resolve the production sub-path `primordial_trident`. [VERIFIED — TridentCandidatePreview.java + both models read]
- This production default is **pinned by tests**: `TridentWholeThrowTest` asserts `PRODUCTION_SUB_PATH = "primordial_trident"` and that both models route through the seam — a dev-only marker can never change what ships. [VERIFIED — tests 1 and 2, 10/10 passing]
- No production swap was performed on PASS-equivalent evidence (and the verdict is PARTIAL PASS anyway). [VERIFIED]
- Retained head/shaft subset geos remain on disk, unreferenced (per Phase 2.9 §22 retention rule). [VERIFIED]

---

## 5. Runtime Environment

- Forge **1.20.1 (47.4.22)**, Java **17.0.20** (Eclipse Adoptium), GeckoLib **4.8.4**, Gradle 8.8. [VERIFIED]
- Dev client: 854×480 window, **guiScale 2** (verified by measurement, see §10 — an early wrong assumption of guiScale 3 caused probing errors, corrected). Player "Dev". [VERIFIED]
- GameTest server: vanilla GameTestServer harness, 12 tests in one batch, arenas spaced 5–6 blocks apart. [VERIFIED]
- Host: Windows 11, MSYS/Git Bash harness driving the live client via SendKeys-style focus/keystroke/screenshot PowerShell tooling. [VERIFIED]

---

## 6. Launch Command / Refmap Hygiene

Every dev-runtime launch this phase used the required refmap init script (`-I "C:/Users/Hoan Thien/AppData/Local/Temp/refmap-init.gradle"`). Exact commands:

- Dev client (the live verification client, pid 23252, launched ~11:09):
  ```
  cd "E:/project/Duality/forge-1.20.1-47.4.22-mdk" && ./gradlew -I "C:/Users/Hoan Thien/AppData/Local/Temp/refmap-init.gradle" runClient > /tmp/p214_client.log 2>&1
  ```
- GameTest server (final two passing runs):
  ```
  ./gradlew -I "C:/Users/Hoan Thien/AppData/Local/Temp/refmap-init.gradle" runGameTestServer ... > /tmp/gametest5.log / /tmp/gametest6.log
  ```
- Unit tests: `./gradlew test` (logs `/tmp/p214_test.log`, `/tmp/p214_test2.log`).

[VERIFIED — all launch commands recovered and re-checked] No ForgeGradle or Curios "fixes" were attempted. The marker file `run/config/duality_trident_candidate` was created before the client launch so the running client loaded the **candidate** geo — verified by the runtime scale math in §10, which only closes with the candidate's 28.59-unit extent. [MEASURED]

---

## 7. Model Loading Verification

- The client booted with the marker present; both `PrimordialTridentItemModel` (held) and `TridentStrikeModel` (thrown) resolve `TridentCandidatePreview.geoSubPath()` → `primordial_trident_candidate` under namespace `duality_trident`, baked by the custom `poly_mesh` BakedModelFactory. [VERIFIED — client log clean, no model/geo errors]
- Final client-log error sweep: 11 ERROR/Exception matches, **all benign** (mixin debug output, a README.txt pack-path notice, 2 harness command typos) — **zero trident/GeckoLib/texture/model-loading errors**. [VERIFIED]
- Aspect texture resolution: only WATER is implemented (`TridentAspectRegistry`: WATER `implemented=true`, FIRE and the rest `false`); unimplemented aspects fall back to the base `primordial_trident.png` by design. [VERIFIED]

---

## 8. P1 First-Person Held — PASS

- **Right hand** [VERIFIED]: water-textured diagonal trident in the mainhand, with a small skin-toned arm — correct held pose, **no long-staff shape**, no sideways lean. The `firstperson` display transform is the historical `[45, 0, 0]` rotation, scale 0.42 (unchanged). [VERIFIED]
- **Left hand** [VERIFIED]: offhand renders the mirrored pose bottom-left vs mainhand bottom-right — identical mirrored diagonal weapon shapes, symmetric, no lean. GUI-slot icon also rendered in the offhand HUD slot. [MEASURED — screen-diff of the two hands]
- Layer classification: L2 (held-item render path) — clean.

---

## 9. P2 First-Person Thrown — PASS (high-priority check)

The historical "long staff" bug (the thrown weapon rendering as an unrotating horizontal staff) and the wrong-axis spin were the failure modes to disprove.

- **Spin axis** [MEASURED]: burst-sampled screenshots of the flying candidate show the projected rod length oscillating **31↔137 px**, max-to-max ≈ 4 frames ≈ 0.5 s — exactly the half-cycle of the 0.97 s SPIN period, i.e. the foreshortening cycle of an **X-axis end-over-end tumble**. Cross-checked by re-summoning rotated 90° (viewing along the rotation axis): the same phase sequence appears as in-plane rotation. Not a Y-axis propeller spin; not a frozen staff. [VERIFIED]
- **Prong separation** [VERIFIED]: the three prongs read separated in the flight frames — the head silhouette is a trident head, not a merged blob or a plain rod.
- The stable summon-angle observation is explained by `AbstractArrow.updateRotation` overwriting the summon yaw from the (near-zero) velocity — expected vanilla behavior, not a defect. [VERIFIED — vanilla source checked]
- Layer classification: L3/L4 (projectile render + SPIN clip) — clean.

---

## 10. P3 Inventory — PARTIAL (one real defect)

Measured on the inventory GUI (main grid row 0, GUI hotbar row) and the HUD hotbar, guiScale 2, slot interiors 32 px, slot pitch 36 px, panel slot centers x = 283+36i:

- **All 9 aspect variants render a GUI icon** — hotbar 9/9 (water slot 0 + 8 aspects), plus 8 more in main grid row 0 from the duplicate give batch. 9/9 variants confirmed present, no missing icons, no neighboring-slot intrusion. [VERIFIED — verified both by pixel analysis (dark/saturated-pixel filter, mean<100 or sat>30) and by the user's eyes]
- **Icon height 23 px = 72% of the 32 px slot interior** — inside the 70–80% spec target. [MEASURED]
- **GUI scale 0.42 verified at runtime by math**: candidate Y-extent 28.59 units × 0.42 × 2 px/unit = **24.0 px predicted vs 23 px measured** — closes within 1 px. [MEASURED]
- **DEFECT (new finding, F-class)** [MEASURED + USER-CONFIRMED]: the icon renders **~13 px above the slot's vertical center**, overflowing the slot's top frame edge by ~9 px (e.g. fire icon y[349,371] inside a slot interior y[358,389]; grid r0c0 y[233,255] inside [244,272]). Present in **both** the inventory GUI and the HUD hotbar. The user confirmed by eye: "9 icon trident có bị nhô lên khỏi mép của ô slot" — all 9 icons stick out above the slot edge.
- **UX observation** [VERIFIED + USER-NOTED]: the 8 unimplemented aspects render identical dark-brown base-texture icons (water alone is blue) — by design (only WATER implemented), but the user notes the tridents are "rất khó để phân biệt" (very hard to tell apart) in inventory/hotbar. Recorded as a UX finding, not a defect against this phase's spec.

Layer classification: L6/L7 (GUI display transform / item render) — the offset defect lives here, not in geometry (see §21).

---

## 11. A1 IDLE — PASS

- Held water trident shows the gentle "breathing" idle motion in game. [VERIFIED — USER-CONFIRMED: "có idle thở nhẹ checked"] The IDLE clip (1.97 s loop) demonstrably plays in the live client through the same held-item GeckoLib path used by the candidate geo. No frozen-pose symptom. Layer L5 — clean.

---

## 12. A2 SPIN — PASS

- The SPIN loop is the same clip measured in §9 (P2): continuous, period-consistent X-axis tumble in flight. The FLYING state derives the loop client-side from synched state (`animationState`), and the observed period matches the shipped clip's 0.97 s. [VERIFIED + MEASURED]

---

## 13. A3 IMPACT — PASS

- The Phase 2.11 triggerableAnim fix plays in game: an entity hit fires server-side `triggerAnim("main", TRIGGER_IMPACT)` with `TRIGGER_IMPACT` registered verb→clip on the controller (`.triggerableAnim(TRIGGER_IMPACT, ANIM_IMPACT)`), and the in-game impact visibly reads as the IMPACT beat plus the Aspect's impact VFX — no silent no-op. [VERIFIED — wiring read + in-game throw observation; the registration contract is what GeckoLib 4.8 needs and what Phase 2.11 repaired]
- Note: `triggerAnim(TRIGGER_IMPACT)` fires unconditionally after the hit (sound + animation outside the hurt-success gate) — intended: the beat is the physical impact, not the damage. [VERIFIED — TridentStrikeEntity.onHitEntity read]

---

## 14. A4 RETURN — PASS

- **In-game** [VERIFIED]: after a throw the trident comes home on its own (RETURNING state + TRIGGER_RETURN + TRIDENT_RETURN sound at `beginReturn()`), the whole-weapon flight ends with the vanilla catch returning exactly one stack.
- **GameTest trace** [VERIFIED — instrumented diagnostic run, instrumentation since fully removed]: strike #184 and #193 grounded → `beginReturn` → **caught by the wielder at tick 19**; #200 (full inventory) re-attempts pickup every tick without duplicating or dropping — the no-dupe/no-loss invariant held; #208 (owner removed mid-flight) `endStrike`s with a single drop; #203 hits its zombie at tick 2 and is caught. The loyalty homing is vanilla Loyalty III parity (0.95 damp, 0.05×3 accel, 0.015×3 rise, 4-tick grounded delay). [VERIFIED]
- No path mints a second copy and none loses the one: creative throws are CREATIVE_ONLY (original kept, nothing dropped); owner-gone drops exactly one ALLOWED-guarded item. [VERIFIED]

---

## 15. Transform Chain Audit

`models/item/primordial_trident.json` = `builtin/entity` (3D geo render in slots); per-aspect models are thin `{"parent": "duality:item/primordial_trident"}` wrappers. Display transforms [VERIFIED — file read]:

| Context | Rotation | Translation | Scale |
|---|---|---|---|
| firstperson | [45, 0, 0] (historical) | — | 0.42 |
| gui | [0, 0, 0] | [0, 1, 0] | 0.42 |
| thirdperson | — | — | 0.72 |
| ground | — | — | 0.3 |
| fixed | — | — | 0.5 |
| head | — | — | 0.6 |

- First-person (P1) chain: correct, both hands, no lean. [VERIFIED]
- GUI chain: scale 0.42 runtime-proven correct (§10 math), **but** the effective vertical anchor is wrong — the `[0, 1, 0]` translation cannot compensate for what looks like an origin-anchored rather than bbox-centered vertical placement (see §21). The defect is in this transform/render layer. [MEASURED + INFERRED]
- The item model resolves the geo through the same seam as the strike entity — one source of truth, no per-stack subset selection anywhere. [VERIFIED]

---

## 16. Bone/Pivot Audit

- Candidate rig = the locked eleven-bone rig: ROOT [0,9.6,0] → SHAFT [0,18.08,0] → POMMEL [0,0.832,0]; ROOT → CORE [0,21.04,0] → HEAD [0,19.6,0], PRONG_L [-0.928,19.808,0], PRONG_C [0,22.656,0], PRONG_R [0.928,19.808,0], each prong with a TIP child (PRONG_C_TIP at [0,26.04,0]). [VERIFIED — geo parsed; `TridentWholeThrowTest` (8) pins the exact eleven-bone set]
- The shared animation set keys all eleven bones, so DETACH/SPIN/IMPACT/RETURN drive the whole body — and the in-game P2/A1–A4 results (§9, §11–§14) prove the pivots behave: the tumble reads end-over-end around the head/shaft axis, the idle breathes, no bone shears or detached prongs observed. [VERIFIED]
- Candidate bbox Y spans -0.14 → 28.45 (pommel dips marginally below geo origin; production starts at 0.112). Immaterial to the defects found. [MEASURED]

---

## 17. Projectile Lifecycle Audit

`TridentStrikeEntity` (extends `ThrownTrident`) — full audit, all clean [VERIFIED — source read + GameTest trace]:

- States exactly `FLYING, RETURNING` (old REASSEMBLING clamps to RETURNING on save-load — backward-compat by design). Vanilla flight physics inherited.
- Transitions server-side only: FLYING + flightOver + owner-reachable → `beginReturn()`; owner gone/dead/spectating → `endStrike()` (one ALLOWED-guarded drop + discard).
- Hit: vanilla-parity 8.0F + enchant bonus, no Channeling block (deliberately absent — no LightningBolt ever), Aspect behavior + VFX ride the same hurt, exactly once.
- Catch: inherited vanilla `tryPickup`/`playerTouch`, `getPickupItem()` = `tridentStack.copy()` — no hand-rolled insert, no tryPickup→false.
- DETACH beat fired on first server tick (tickCount == 1) so tracking clients receive it; trail VFX bounded per Phase 2.7 budget.
- No duplication, no loss, no creative-copy mint — proven by trace (§14) and pinned by unit tests.

---

## 18. GameTest Audit — 3/12 failing → 12/12 passing [FIXED]

Baseline 3 required failures (+1 flaky). Every failure traced to **harness defects, not product defects** — the product lifecycle was explicitly vindicated by the instrumented trace (§14).

Root causes (all in `TridentGameTests.java` / its mock-player harness):

1. **Cross-arena contamination** — `inflate(32.0)` AABB searches spanned neighboring test arenas spaced only 5–6 blocks apart, so count checks saw other tests' strike entities ("got 2" at tick 0). [VERIFIED — arena-spacing measurement]
2. **`GameTestHelper.fail()` throws** — the contaminated count check aborted the test at tick 0 *before* its scheduled steps ran, the `finally` discarded the mock player at tick 0, and the tick-7 `endStrike` in `creativethrow` was pure downstream fallout of the same contamination, not a second bug. [VERIFIED — source-traced]
3. **Mock player never ticks its touch/pickup loop** — `ServerPlayer.tick()` (called by the level) does not run `Player.tick()`/`aiStep()` (which contains the `playerTouch` pickup loop); that only runs via `doTick()`, driven by the network listener, which never ticks for a mock player on an unregistered `EmbeddedChannel`. So the returning trident could never be caught by the old harness — the homecoming "failure" was unreachable-by-harness. [VERIFIED — vanilla source trace; consistent with the known EmbeddedChannel mock-player seam]
4. `drowningpressurestartsatthreestacks` flakiness traced to an arc-gate state ordering (test needed a pre-seed). [VERIFIED]

Fixes applied (six, all harness-side): owner-scoped strike searches (`getEntitiesOfClass` with owner predicate), reference-based completion checks (captured strike `isAlive()` instead of re-searching), manual `doTick()` driving for the mock player, the arc-gate pre-seed, plus the corresponding check restructuring. Diagnostic `[P214]` instrumentation added to `TridentStrikeEntity` for the trace was **fully removed** — `grep -c "P214"` = 0 in the final source. [FIXED + VERIFIED]

Final: **All 12 required tests passed**, twice (11:03 and 11:07 runs, `/tmp/gametest5.log`, `/tmp/gametest6.log`), `BUILD SUCCESSFUL`. [VERIFIED]

---

## 19. VFX/SFX Regression Check — CLEAN

- The trident VFX/SFX regression surface is covered by the unit suite, which passes 1475/0/19: `TridentVfxProfileTest` (impact particle profile, F2), `TridentWholeThrowTest` wiring test (F1/F3 — every triggerAnim verb registered verb→clip with the clip shipping), `SoundRegistryIntegrityTest` (sound registry integrity). [VERIFIED]
- In-game: detach burst, per-Aspect flight trail, impact crit spray + composed impact sound, return sound all observed during the live throws (§13, §14) — no missing, no silent no-op. [VERIFIED]
- Client-log error sweep: zero sound/texture/VFX errors (§7). [VERIFIED]

---

## 20. Bugs Found

| # | Finding | Class | Status |
|---|---|---|---|
| BUG-1 | GUI/HUD icon renders ~13px above slot center, overflowing the slot's top frame edge by ~9px — inventory GUI and HUD hotbar, all 9 aspect variants | Real product defect (transform/render layer, F7/L6-L7) | **NOT FIXED** — measured, user-confirmed, root-caused by inference (§21), fix deferred |
| BUG-2 | GameTest suite 3/12 failing (+1 flaky) | Harness defect (F9) | **FIXED** — 12/12 twice, §18 |
| UX-1 | 8 unimplemented aspects render identical base-texture GUI icons — hard to distinguish (user-noted) | By-design behavior, UX observation | Open (design decision for a future phase; the 16×16 `textures/item/*_trident.png` sprites exist but are unreferenced by model JSONs) |
| HAR-1..3 | Harness self-errors this phase: wrong guiScale assumption (3 vs 2); ASCII legend rendered thin dark icons invisible → false "items vanished" conclusion; pause menu misidentified as inventory | Harness (mine, not the game's) | Corrected mid-phase; recorded for honesty |

No defect in any check pointed at the candidate geometry: P1, P2, A1–A4 all passed against the candidate as-authored.

---

## 21. Root Causes

**BUG-1 (icon vertical offset)** — the candidate geometry is NOT implicated:

- Scale is correct (0.42 proven by the 24.0px-predicted vs 23px-measured closure), so this is not a scale problem.
- The offset (~13 px at guiScale 2 ≈ 15.5 geo units) is suspiciously close to the geo's bbox vertical center (~14.2 units from the pommel end; 14.15 × 0.42 × 2 ≈ 11.9 px, within measurement tolerance of ~13 px). [INFERRED] — consistent with the GUI render anchoring near the geo origin (pommel/ROOT end) instead of the bbox center, so a 28.6-unit-tall model rides ~half its height above the slot's anchor point.
- The production geo has nearly the same height (28.69 vs 28.59 units) and a Y range starting at 0.112 — [INFERRED] it would exhibit the same offset; the defect is plausibly pre-existing and simply never measured before this phase. Whether the production icon measurably overflows identically is [UNKNOWN] (only the candidate was loaded this session).
- The fix belongs in the `gui` display transform (translation/origin) or the item-render anchor handling — **not** in the geo. Per the phase contract the candidate geometry was not touched.

**BUG-2 (GameTests)** — see §18: three independent harness defects (cross-arena AABB contamination; fail()-throws cascade; mock player's doTick never driven), none in product code.

---

## 22. Fixes

Applied this phase (code):

1. **Candidate preview seam** (the §4 protection mechanism): new `TridentCandidatePreview` (marker-file check + `geoSubPath()`), both client models (`TridentStrikeModel`, `PrimordialTridentItemModel`) wired through it, production default `primordial_trident` pinned by updated `TridentWholeThrowTest` assertions (tests 1 and 2). [FIXED]
2. **Six GameTest harness fixes** in `TridentGameTests.java` (owner-scoped searches, reference-based checks, mock-player `doTick()` driving, arc-gate pre-seed, check restructuring). [FIXED]
3. Diagnostic `[P214]` instrumentation in `TridentStrikeEntity` — added for the lifecycle trace, then **fully removed** (0 references remain). [FIXED — net zero product change]

NOT applied (deliberately): any change to the candidate geo, the production geo, the `gui` display transform, or the item-render anchor — BUG-1's fix is a transform-layer change to be designed and verified in a follow-up phase, not a blind patch shipped at the end of a debug phase.

---

## 23. Tests

- Unit suite final: **1475 tests, 0 failed, 19 skipped** — `BUILD SUCCESSFUL in 45s` (`/tmp/p214_test2.log` + aggregated `build/test-results/test/TEST-*.xml`: 1475/0/19). [VERIFIED]
- `TridentWholeThrowTest` (the whole-throw contract suite): **10/10 passing**, including the new seam assertions. [VERIFIED]
- GameTests: **12/12 required passed**, twice consecutively after the fixes, `BUILD SUCCESSFUL` both times. [VERIFIED]
- Compile: clean. [VERIFIED]

---

## 24. Runtime Verification

Live dev client (pid 23252, launched with the refmap init script, marker present → candidate geo loaded):

| Check | Result | Evidence |
|---|---|---|
| P1 first-person held (right + left) | PASS | [VERIFIED] §8 |
| P2 first-person thrown | PASS | [MEASURED + VERIFIED] §9 |
| P3 inventory (9 variants) | PARTIAL — icons all render, scale correct; vertical offset defect | [MEASURED + USER-CONFIRMED] §10 |
| A1 IDLE | PASS | [USER-CONFIRMED] §11 |
| A2 SPIN | PASS | [MEASURED] §12 |
| A3 IMPACT | PASS | [VERIFIED] §13 |
| A4 RETURN + catch | PASS | [VERIFIED] §14 |

Test environment left clean: spawned test mobs killed, player returned to creative, no leftover GUI state; client kept running with evidence intact. Final log sweep clean of trident/GeckoLib/texture errors. [VERIFIED]

---

## 25. Remaining Unknowns

- [UNKNOWN] Whether the production geo's GUI icon overflows identically to the candidate (near-identical extents make it likely [INFERRED], but only the candidate was loaded this session — measuring production requires deleting the marker and re-verifying, deliberately not done to keep this session's evidence base coherent).
- [INFERRED → not yet code-proven] The exact anchor math of BUG-1: the bbox-center arithmetic matches the measurement, but the precise line in the GeckoLib item-render/display-transform chain that anchors at the geo origin has not been traced to source. The follow-up fix phase must prove it before patching.
- [UNKNOWN] Whether BUG-1 is fully fixable in the item model JSON's `gui` transform alone, or needs the item model's render-origin handling.
- [UNKNOWN] Final UX decision for unimplemented-aspect GUI identity (UX-1) — the unreferenced 16×16 per-aspect sprites exist as one option; that is a design decision, not this phase's scope.

None of these unknowns was collapsed into a PASS.

---

## 26. Production Swap Readiness

**NOT READY.** Blockers:

1. **BUG-1** (GUI icon vertical offset) — user-visible in the single most-looked-at UI surface (hotbar + inventory). Swapping the candidate in with this defect would ship a regression-class visual bug. The candidate *geometry* itself is not implicated, but the swap verdict is about the asset as experienced.
2. The transform-layer fix and its re-verification (P3 re-measurement, ideally with a production-geo comparison run to close the §25 unknown) must happen first.

What IS ready: the seam mechanism (swap = delete marker / change one constant), the full P/A verification harness and its measured baselines, the 12/12 GameTest suite and the 1475-test unit suite as regression gates. Everything except P3's placement is green.

---

## 27. Final Verdict

# PARTIAL PASS

The Phase 2.13 candidate survives the real runtime everywhere it was tested: it loads, holds (P1 both hands), flies with the correct X-axis end-over-end tumble and separated prongs (P2 — the high-priority check passes), idles, spins, impacts, and returns with a proven no-dupe/no-loss lifecycle (A1–A4). The GameTest failures that existed at baseline were all harness defects, now fixed to 12/12; the unit suite is 1475/0/19. The single real product defect found is the GUI/HUD icon vertical offset (BUG-1) — measured, user-confirmed, root-caused by inference to the transform/render layer, and explicitly **not** the candidate geometry's fault. P3 is therefore the one PARTIAL check, and with a user-visible defect open, the honest verdict for the phase is **PARTIAL PASS**. The production asset was never touched, and no swap was performed.

---

## Git Safety Report (final, per §30)

- No `git reset`, `git clean`, `git checkout .`, `git restore .`, `git stash`, `git rebase`, `git commit`, or `git push` was run at any point this phase. [VERIFIED]
- Production trident assets untouched: `primordial_trident.geo.json` mtime 2026-09-09 14:36 (pre-phase), content unmodified; only read. No texture, model-JSON, or animation-JSON production asset was modified. [VERIFIED]
- All pre-existing dirty work (Warden Dragon, Warden Depths, Aura, armor, Codex, worldgen, build.gradle, logs, mods.toml, etc.) preserved exactly as found — `git status --short` shows the same 230-entry dirty/untracked set as the baseline capture. [VERIFIED]
- Files created/modified **by Phase 2.14 itself**:
  - New: `src/main/java/com/ember/duality/trident/client/TridentCandidatePreview.java`
  - Modified: `src/main/java/com/ember/duality/trident/client/TridentStrikeModel.java`, `src/main/java/com/ember/duality/trident/client/PrimordialTridentItemModel.java`, `src/test/java/com/ember/duality/trident/TridentWholeThrowTest.java`, `src/main/java/com/ember/duality/gametest/TridentGameTests.java`
  - Dev-only runtime marker (untracked run/ dir, not shipped): `run/config/duality_trident_candidate`
  - This report: `docs/PrimordialTrident/PHASE_2_14_IN_GAME_FORENSIC_DEBUG_REPORT.md`
  - Note: the entire `trident/` and `gametest/` source trees and `assets/duality_trident/` were already untracked (`??`) at baseline; within them, only the files listed above changed this phase.
- The Phase 2.13 candidate geo `primordial_trident_candidate.geo.json` was not modified during 2.14 (loaded, never edited). [VERIFIED]
