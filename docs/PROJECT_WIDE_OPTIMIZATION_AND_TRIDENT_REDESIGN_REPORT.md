# Duality — Project-Wide Forensic Optimization + Primordial Trident Visual Redesign

**Master Engineering Mission Report**
Date: 2026-09-12 · Branch: `checkpoint/elemental-monster-phase` · Forge 1.20.1 (47.4.22) · Java 17 · GeckoLib 4.8.4 (pinned)

---

## 1. Executive Summary

Two tracks delivered under the mission brief's absolute rules (no resets/checkouts/discards of unrelated work; protected systems untouched: Warden Dragon, ElementAPI/ElementManager/ReactionManager core, combat, progression/codex/relics, worldgen; no mixins, no reflection, no Minecraft launch, no fabricated runtime claims).

**Track A (forensic performance audit):** Project-wide sweep of entity ticking, AI, rendering, networking, NBT, caches, logging, and per-tick allocations. Findings classified P0–P4. **Two fixes implemented** (45 unguarded diagnostic logs at INFO/WARN downgraded to DEBUG; one per-tick-per-entity redundant ArrayList copy eliminated). Everything else either verified clean, or classified P3/P4 and documented as deferred with evidence (changing them would alter gameplay or visuals, which the brief forbids without live tuning).

**Track B (Primordial Trident visual redesign):** The redesign ships a **true nine-silhouette family** — one shared weapon skeleton (same 11-bone rig, same animation set, same atlas) with nine distinct head/prong motif pairs, plus the fix of a **discovered rendering defect** that made the central blade and all three tips render as black atlas void on every Aspect. Delivered as: 10 production geo files (neutral master + 9 Aspects), per-Aspect geo resolution in both model classes, the designer tool extended with the motif system, and four new/updated static test contracts holding the family together.

**Verification:** designer suite 32/32 · trident suites 155/155 · full `./gradlew test` green · `./gradlew build` green · `git diff --check` clean.

**Final verdict: A−** (see §19).

---

## 2. Scope & Methodology

- **Audit method:** direct source sweeps (Grep/Read) across all subsystem packages — no subagent delegation was possible (all Explore launches failed with a 403 model-access error; all work performed inline). Findings classified by the brief's P0–P4 scale; only P0–P2 with strong evidence were eligible for implementation.
- **Cost accounting:** per finding — frequency (per tick / per cast / per hit / per entity / per frame), unit cost (allocation size, log-line length), and the multiplying context (entity counts, projectile counts).
- **Track B method:** the existing pipeline was mapped end-to-end first (designer tool → exporter → geo JSON → TridentGeoModelFactory/TridentMeshQuads → the two GeoModels → renderer → texture family generator), every test contract read in full before any edit, and the production mesh's actual texel sampling verified pixel-by-pixel against the shipped atlas. No Minecraft launch was performed; all verification is static (the project's established headless seam).

---

## 3. Audit Coverage Map

| Area | Files examined | Hot paths traced |
|---|---|---|
| Element ticking | ElementTickHandler, ElementStorage, ElementBehaviorRegistry | per-afflicted-entity per-tick |
| Element sync | ElementSyncManager | interval + max-per-sync bounded — clean |
| Reactions | ReactionManager, ReactionStateManager, executors, BloomCore | per-reaction; lifecycle cleanup on death/leave verified |
| Skills | PlayerSkillController, DamageEffect, ApplyElementEffect, SpawnProjectileEffect, SkillFieldManager | per-cast/per-hit |
| Projectiles | ProjectileCollisionHandler, ProjectileMovementController | per-tick homing (deferred, §8) |
| Rendering | TrailRenderer, ReactionTextRenderer, SFXChannel/AreaRenderer | per-frame (deferred/trivial) |
| Profiling | ElementProfiler | zero-alloc disabled path — clean |
| Boss/Elite | WardenDragon* (protected — inspected only, not modified) | GPU skinning kill-switch intact |
| Logging | 13 files carrying `[DUALITY-ELEMENT-TRACE]` | 45 sites at INFO/WARN |

---

## 4. Findings Register (P0–P4)

| # | Finding | Class | Evidence | Action |
|---|---|---|---|---|
| A-1 | 45 `[DUALITY-ELEMENT-TRACE]` diagnostic logs at INFO/WARN in 13 element-system files | **P1** | emitted per cast / per hit / per reaction / per tick in hot paths; corroborated by `docs/OVERNIGHT_FORENSIC_AUDIT_REPORT.md` item #5 ("should be DEBUG in a shipping build"); no test or doc consumes the level | **Fixed** (§5) |
| A-2 | Double defensive copy of the affliction list per afflicted entity per tick in ElementTickHandler | **P2** | `storage.getAllAfflictions()` already returns a fresh `ArrayList` snapshot; the handler wrapped it in a second `new ArrayList<>(...)` | **Fixed** (§6) |
| A-3 | ProjectileMovementController homing rescan: 16-block AABB `getEntitiesOfClass` + `stream().findFirst()` **every tick per homing projectile** | **P3** | real cost, but changing targeting cadence alters gameplay | Deferred (§8) |
| A-4 | TrailRenderer per-frame particle emission scales with framerate | **P3** | changing it changes visuals | Deferred (§8) |
| A-5 | SFXChannel / AreaRenderer tick-time ArrayList allocations | **P4** | trivial counts, short-lived | Deferred (§8) |
| A-6 | ElementProfiler disabled path, ElementSyncManager batching, ReactionStateManager lifecycle, CuriosPoller gating, BloomCore particle gating, Warden mesh parsing (load-time) | — | verified clean | No action |

No P0 findings.

---

## 5. Implemented Fix 1 — Diagnostic Log Downgrade (A-1, P1)

- **Before:** 45 sites `LOGGER.info("[DUALITY-ELEMENT-TRACE] …")` / `.warn(...)` across: PlayerSkillController (11), ReactionStateManager (11), DamageEffect (7), ApplyElementEffect (5), SkillFieldManager (2), ProjectileCollisionHandler (2), SpawnProjectileEffect, WindResistanceManager, BloomReaction, BloomCore, ReactionManager, ClientElementNetworkHandler, ReactionTextRenderer (1 each).
- **Frequency:** per cast / per hit / per reaction / per projectile collision / per tick — e.g. PlayerSkillController's sites fire for every skill activation of every player; ReactionStateManager's fire per reaction application per entity.
- **Cost model:** each site is a formatted string allocation + I/O-appending call on the hot path. With N afflicted entities and R reactions/tick, the per-tick cost is O(N + R) log lines whose content is development diagnostics, not player-facing state.
- **After:** all 45 sites at `LOGGER.debug(...)`. Verified: `0` info/warn and `45` debug `[DUALITY-ELEMENT-TRACE]` sites remain. **Delta:** zero diagnostic output in production (SLF4J default INFO), identical output under a debug log config.
- **Files:** the 13 files above, `.info(`→`.debug(` / `.warn(`→`.debug(` at the trace-prefixed sites only; no other lines touched.

---

## 6. Implemented Fix 2 — Per-Tick Snapshot Deduplication (A-2, P2)

- **Before:** `ElementTickHandler.tickEntity` ran `new ArrayList<>(storage.getAllAfflictions())` — but `getAllAfflictions()` itself already builds and returns a fresh `ArrayList` snapshot.
- **Frequency:** once per afflicted entity per server tick.
- **Cost model:** one redundant `ArrayList` copy (header + backing array + N references) per afflicted entity per tick — pure garbage pressure on the entity-tick path, the hottest path the element system owns.
- **After:** the handler iterates `storage.getAllAfflictions()` directly. To make that type-sound, `ElementStorage.getAllAfflictions()`'s declared return type was widened from `Collection<ElementAffliction>` to `List<ElementAffliction>` — it always returned a fresh `ArrayList`, every existing `Collection` caller remains source-compatible, and the javadoc now states the snapshot contract explicitly. **Delta:** one fewer list copy per afflicted entity per tick, zero behavior change (iteration order and contents identical).
- **Note for the record:** the first attempt assigned the `Collection` return directly and failed compilation — the honest sequence (revert → widen return type → reassign) is what shipped. The comment above the line documents why the single snapshot suffices.

---

## 7. Clean Areas Verified (No Action)

1. **ElementProfiler** — the disabled path allocates nothing; enabled path is opt-in.
2. **ElementSyncManager** — interval-gated with a max-per-sync bound; no unbounded queues.
3. **ReactionStateManager** — reaction state cleaned up on death/leave via event handlers; no leak.
4. **CuriosPoller** — interval-gated.
5. **BloomCore** — particle emission interval-gated.
6. **Warden Dragon** (protected system) — mesh parsing is load-time; the GPU-skinning kill-switch flag is intact and untouched. No modifications were made to any Warden Dragon file.

---

## 8. Deferred Findings (Documented, Not Implemented)

| # | Why deferred |
|---|---|
| A-3 homing rescan | Caching the target or scanning every k ticks changes which entities a homing projectile tracks and when — a gameplay-visible change the brief's "no speculative optimization / preserve gameplay" rule reserves for a live-tuning pass. |
| A-4 trail emission | Framerate-decoupling changes the trail's visual density — a visual-contract change requiring the dev client. |
| A-5 trivial allocs | Below measurement noise; not worth code churn. |

---

## 9. Track B — Problem Statement

The brief demanded a family of 9 legendary weapons with a **shared silhouette plus 9 distinct identities** — explicitly not "same trident + different color". Before this mission the nine Aspects shared ONE geo (texture-only identity). During pipeline inspection a second, more serious defect was found (§10): the shipped mesh sampled unpainted atlas regions, so the central head blade, all three prong tips, and part of the core rendered as **pure black** on every Aspect.

---

## 10. Root Cause Analysis — The Atlas-Void Defect

- The master atlas `textures/entity/primordial_trident.png` is painted **only** in v 0..191 (full width) plus the u 0..128 column down to v 255 (106,496 painted texels, verified by pixel scan).
- The production geo's UVs sampled: HEAD v 330..420, outer tips v 280..300, center tip v 460..480, CORE sides u 220..300 v 190..220, and the third prong segment u 128..167 — **all outside the painted region**.
- Texel-sampling every bone's UVs against the atlas confirmed: HEAD 21/21 sampled vertices void; both outer tips 5/5 void; center tip 5/5 void; CORE 33/49 void; PRONG arms 8/24 void. Since the nine Aspect textures are pixel-for-pixel recolours of the same atlas, the defect hit **all nine Aspects** — the evidence-based root cause of the weapon reading as visually poor.
- **Fix chosen: UV remap, not repainting.** The shipped water texture is the family reference (never regenerated), and the texture-family test contracts (constant-pixel equality, exact 1:1 anchor-target counts, monotone dither ramps) are measured against the master's existing pixels — repainting the atlas would break those contracts. Instead all motif geometry samples **already-painted** rectangles:
  - HEAD blade + apex → accent strip u 384..460, v 6..56
  - HEAD rear fin → grey strip u 128..168, v 8..38
  - CORE sides + cap / center tip → accent block u 64..128, v 192..256
  - outer TIPs → light block u 0..64, v 128..192
  - PRONG arms (all motifs) → grey strip / accent block as above
- **All 10 texture files remain byte-identical.** A new regression test pins it (§16).

---

## 11. Design Language (Brief → Geometry)

Each Aspect is a **head motif + prong motif pair** over the family reference dimensions (all inside the production safety envelope: prong-fan width ≤ 0.75 blocks, weapon length 1.0–2.2 blocks, depth ≤ 0.5 blocks, 100–1200 triangles):

| Aspect | Head motif | Prong motif | Identity cues |
|---|---|---|---|
| Tideborn (water) | spade (reference) | wave | fluid sinusoidal bow, zero at both ends |
| Emberheart (fire) | broadleaf | heavy | wide slow-taper forge blade, thick blunt arms |
| Worldshard (earth) | wedge | plate | near-constant-width blade, blunt cap, wide flat plate arms |
| Stormcall (lightning) | fork | zigzag | narrow blade split by two side barbs, sharp kinked arms |
| Frostveil (ice) | crystal | shard | hexagonal cross-section stepped facets, narrow deep arms |
| Verdant (nature) | leaf | vine | pointed-ellipse profile, gentle organic bow |
| Dawnpiercer (light) | radiant | ray | slender rhombus, twin ray fins near the tip, barbed arms |
| Voidreaver (darkness) | needle | inward | long fast-taper blade, no fin, arms hook toward the centerline |
| Skydancer (wind) | saber | sweep | asymmetric rearward sweep, parabolic flaring arms |

Numeric pushes (headWidth, splay, tipLength, …) stay inside each parameter's validated bounds; the earth config additionally widens prongSpread to 2.3 to respect the anti-fusion guard (spread > 2×prongWidth).

---

## 12. Implementation — Designer Tool (`tools/primordial-trident-designer`)

- **`TridentDesignConfig.ts`**: new `HeadMotif` (9 values) and `ProngMotif` (10 values incl. `straight`/`spade` references) union types with exported validation lists; `headMotif`/`prongMotif` config fields (defaults = the reference motifs, so `DEFAULT_CONFIG` still reproduces the family silhouette); `AspectDesign`, `NEUTRAL_DESIGN`, `ASPECT_DESIGNS` (the 9 pairs + pushes), `ALL_DESIGNS`, `configFor()`.
- **`TridentGenerator.ts`**: `buildHead` dispatches to the verbatim `spade` reference or the new generic `buildHeadStack` (ring-station loft with hex/blunt/sweep/barb/rayFins/fin profile options); `buildProng` dispatches to the verbatim `straight` reference or the new generic `buildProngSwept` (parabolic bow with phase, sharp kink, flat/depth trade, forward barb). All previously-void UVs remapped to painted rectangles (§10).
- **`Validation.ts`**: `validateConfig` now rejects unknown motif strings.
- **`scripts/export-aspects.ts`** (new): exports all 10 geos with a full per-file validation pass — config/model/geo validators clean, 11 bones / 9 meshed / ROOT+PRONG_C control, triangle budget 100–1200, envelope bounds (≤12px wide, 16–35.2px long, ≤8px deep, minY ≥ −1px), every sampled texel painted, pairwise-distinct geometry.
- Golden export file regenerated (deliberate: the neutral geo's UVs changed with the void fix).

---

## 13. Implementation — Production Assets & Java Wiring

- **10 geo files** in `assets/duality_trident/geo/entity/`: `primordial_trident.geo.json` (neutral, identifier unchanged `geometry.primordial_trident`) + `primordial_trident_{water,fire,earth,lightning,ice,nature,light,darkness,wind}.geo.json` (identifiers `geometry.primordial_trident_<aspect>`). Triangle counts 204–240; all 11 bones, same parent chain, no rest rotations — the shared animation set applies unchanged to every geo.
- **`PrimordialTridentItemModel`** and **`TridentStrikeModel`**: each gains a `getModelResource` override resolving `primordial_trident_<aspect>` for an implemented Aspect, falling back to the neutral master geo — exactly mirroring the existing `getTextureResource` seam (verified against the pinned GeckoLib 4.8.4 bytecode: `getModelResource` returns the construction-time path, so the override is the supported extension point; no reflection, no mixin). The held weapon and the thrown weapon keep the same silhouette per Aspect.
- Client/server separation preserved: both classes are client-side renderers; the entity's synched aspect id is the only input.

---

## 14. Asset Inventory (Track B Delta)

| Asset | Status |
|---|---|
| `duality_trident/geo/entity/primordial_trident.geo.json` | regenerated in place (new UVs, identifier kept) |
| `duality_trident/geo/entity/primordial_trident_<aspect>.geo.json` × 9 | **new** |
| `duality/textures/entity/primordial_trident*.png` × 10 | **unchanged, byte-identical** |
| `duality/animations/entity/primordial_trident.animation.json` | unchanged — all 10 geos key the same 11 bones |
| designer golden `output/golden.primordial_trident.geo.json` | regenerated |

Pre-existing untracked scratch files in the geo directory (`.pre_candidate_swap`, `.pre_reshape`, `_head`, `_shaft`) predate this mission and were left untouched.

---

## 15. Gameplay Contracts Preserved

- All 9 Aspects keep their gameplay behaviors (damage, effects, VFX) — zero gameplay files touched by Track B.
- The whole-weapon throw contract is intact: no deploy state, no shaft subset, no tether (the updated test still forbids all of them; §16).
- The first-person pose, GUI/ground/fixed/head display windows, and projectile visual-vs-hitbox contracts are re-validated by the unchanged `TridentModelSafetyTest` against the new neutral geo (all 10 geos' bounds were additionally held to the same envelope by the export script).
- The texture family contract (constants, palettes, monotone shading, accent distinctness) is untouched — the textures didn't change.

---

## 16. Test Contract Changes

| Test | Change |
|---|---|
| `designer.spec.ts` | parameter-coverage count now excludes the two enum fields; **new** test rejecting unknown motifs and validating all 10 designs end-to-end (32 tests, all green) |
| `TridentAssetIntegrityTest` | **new** `(geo) the nine Aspect silhouette geos ship beside the master, same rig, pairwise distinct`; **new** `(geo) every geo samples painted atlas texels, never the void` (the regression pin for §10) |
| `TridentWholeThrowTest` (2) | the Phase 2.16 blanket ban on `getModelResource` updated to the Phase 3.2 contract: the per-Aspect silhouette seam is *required* (mirroring `getTextureResource`); deploy-state keying and shaft subsets remain forbidden |

---

## 17. Verification Results

| Gate | Result |
|---|---|
| Designer vitest | **32/32 passed** |
| Designer `tsc --noEmit` | clean |
| Export script validation (10 geos × envelope/budget/painted-texel/distinctness) | all pass |
| `gradlew compileJava compileTestJava` | clean |
| Trident suites (`com.ember.duality.trident.*`) | **155/155 passed** |
| Full `gradlew test` | **BUILD SUCCESSFUL** |
| `gradlew build` | BUILD SUCCESSFUL |
| `git diff --check` | clean (pre-existing CRLF warnings only) |

**Not verified (per the brief's rules):** live in-game appearance, FPS, and animation feel — no Minecraft launch was performed. All claims above are static-asset and source-level facts.

---

## 18. Risk & Compliance Assessment

- **Protected systems:** Warden Dragon, Element core (ElementManager/ReactionManager semantics), combat, progression/codex/relics, worldgen — inspected, never modified. The ElementStorage return-type widening is a type-level clarification with zero behavioral delta, verified by the full suite.
- **Unrelated dirty work:** the branch's pre-existing modifications (Warden Dragon files, logs, docs, registries) were never staged, reverted, or overwritten; all Track A/B edits are strictly additive or in the named files.
- **No mixins, no reflection** — the per-aspect geo resolution rides GeckoLib's own public override; the factory path is untouched.
- **Rollback story:** reverting Track B = delete the 9 aspect geos + revert the 5 source files + regenerate the golden file. Track A = revert the 13 log files + 2 element files.

---

## 19. Final Verdict

# **A−**

**Why not lower:** every implemented change is evidence-backed, minimally scoped, and held by both new and pre-existing test contracts; the full suite and build are green; the discovered atlas-void defect was root-caused at the pixel level and fixed without touching a single shipped texture byte; the nine silhouettes are pairwise-distinct, on-rig, in-envelope, and budget-compliant by construction.

**Why not a clean A:** live-runtime confirmation (in-game silhouette readability, animation feel on the new motifs, FPS delta of the log downgrades) was explicitly out of scope per the brief's no-launch rule — those claims await a dev-client pass. The deferred P3 findings (homing rescan cadence, trail emission) also remain open by design.

**Recommended next step:** one dev-client smoke pass (RCON + F3+T loop already established for this project) to visually confirm the nine silhouettes and the blade/tip colors, then close Track B fully.
