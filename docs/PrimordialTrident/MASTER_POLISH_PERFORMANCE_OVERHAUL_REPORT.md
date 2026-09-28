# MASTER PHASE — Primordial Trident Complete Overhaul + Warden Dragon Optimization — Final Report

**Phase:** Master polish/performance phase spanning the completed Phase 2.25–2.27 Aspect work
**Date:** 2026-09-12
**Final verdict:** **PASS — delivered. Full pipeline green, protected surfaces byte-identical, warden dragon render cost structurally reduced, trident presentation family completed and pinned by automation.**

**Testing discipline for this report:** no Minecraft client or server was launched at any point. Every claim below is either
**VERIFIED BY AUTOMATION** (deterministic Gradle test, build task, hash audit, or Python/PIL pixel analysis) or explicitly labeled
**MANUAL TEST REQUIRED — REQUIRES MY MANUAL MINECRAFT TEST** (perceptual/runtime properties that cannot be verified without launching the game).

---

## 1. Executive summary

The master phase covered all 14 instructed work areas across the two systems:

**Primordial Trident (presentation completion).** The forensic audit found the gameplay architecture complete and correct — 9/9 Aspects wired, exactly-once hit dispatch, canonical element pipeline, no duplication — with exactly one presentation gap: 8 of the 9 aspect entity textures did not exist, so every thrown/held trident except Tideborn rendered with the neutral master texture. This phase closed that gap with a measured, generator-driven texture family (8 new 512×512 textures derived from the neutral master by the same colour→colour recolour the shipped Tideborn texture demonstrably uses), pinned the family contract in six new automated tests, fixed a one-token datagen drift in the GUI item transform (provider said `(0, 1, 0)`, the shipped tuned model says `(0, -6, 0)`), and added a four-test model-safety suite that mathematically proves the trident stays inside every item-display window (GUI slot, ground, first/third person, fixed, head) and inside its projectile envelope. **The Production Model (geo + animation) was NOT redesigned** — it was verified to already be a real 3D model (212 triangles, hard readable geometry) and is a protected surface, byte-identical at phase end.

**Warden Dragon (performance).** The audit found the server side lean (no per-tick redundant scanning, no per-tick allocations in AI paths worth touching) and concentrated cost in three client render-path hot spots, all fixed this phase with identity-keyed caching and class-init property snapshots — W1 (per-frame bone binding rebuild → per-renderer cache), W2 (per-frame traversal contract rebuild → cached `ModelContract`), W3 (per-frame `System.getProperty` lookups → launch-time snapshots). No attack, mechanic, animation, particle, or nerf was applied. Zero particles exist in the warden dragon package; the existing 24/48/80-block skinInterval tiers already are the NEAR/MEDIUM/FAR cosmetic degradation.

**Verification.** Full deterministic suite `--rerun-tasks`: **212 suites, 1,569 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.27 baseline: 209/1,553/19 — the delta is exactly this phase's +3 suites / +16 tests). `build -x test`: BUILD SUCCESSFUL. `git diff --check`: clean. Protected-surface SHA-256 audit: **15/15 UNCHANGED**, including the Tideborn LOCK. Resource validation: shipped water texture reproduced by the generator at 96.2% pixel similarity.

---

## 2. Baseline audit (Phase 1 — forensic findings before any change)

### 2.1 Primordial Trident

Inspected: `PrimordialTridentItem`, `TridentStrikeEntity`, `TridentAspect`, `TridentAspectRegistry`, all 9 `*TridentAspectBehavior` classes, `TridentAspectVfx`, `ModNetwork`, the Element pipeline call sites (`ElementAPI`/`ElementManager`/`ReactionManager` consumers), renderers, models, animations, textures, sounds, and lang.

Findings:

1. **Gameplay architecture: complete and correct.** All 9 Aspects implemented and wired (`implemented() == (behavior() != null)` invariant holds); shared validated hit dispatch invokes each behavior exactly once per successful server-owned melee/projectile hit; every Aspect routes through the canonical `ElementAPI.apply` pipeline with stable ability attribution; no Aspect duplicates `ElementBehavior` or `ReactionManager` logic.
2. **Presentation gap (the one real defect):** the entity-texture path is derived per Aspect as `textures/entity/primordial_trident_<aspect>.png`. Only the neutral master (`primordial_trident.png`) and Tideborn (`primordial_trident_water.png`) existed. The other 8 Aspects silently fell back to the neutral master — the family read as one texture with renamed items.
3. **Production Model: already a real 3D model.** 212 triangles, authored in Bedrock/GeckoLib pixel units; geo bounds ±2.9966 px × [−0.14, 28.45] px × ±1.3315 px (= 0.375 × 1.787 × 0.166 blocks), UVs inside the 512 atlas edge-to-edge by exporter design. No flat sprites anywhere in the chain. Nothing to overhaul — and the master instruction forbids redesigning it.
4. **Datagen drift:** `ModItemModelProvider` emitted GUI `translation(0, 1, 0)` while the shipped `models/item/primordial_trident.json` (the presentation authority tuned in Phase 2.9) carries `(0, -6, 0)`. Not a runtime defect today (datagen output isn't shipped), but a future `runDatagen` would overwrite the tuned model.
5. **Item transforms:** verified against actual rendered extents (see §7) — all contexts fit; only the provider token was stale.

### 2.2 Warden Dragon

Inspected: entity tick, AI goals, navigation, target selection, attack state machines, collision, block interaction, entity scanning, capability access, animation processing, the weighted-mesh render path (renderer, binding, invocation stack, diagnostic logger, recorder, cadence controller), particle generation, sound dispatch, networking, and allocation patterns.

Findings:

1. **Server side: lean.** No per-tick redundant entity scans, no per-tick allocations in the hot AI paths that would justify touching protected-adjacent gameplay code. Left unchanged — the instruction's phase 8 forbids removing attacks/mechanics/animations and nerfing the boss, and there was no expensive server path to fix.
2. **Three client render-path hot spots** (the only audited paths with meaningful per-frame-per-dragon cost):
   - **W1 — `TrackedBoneBinding.bind` every frame:** built a LinkedHashMap and identity set, recursed all 111 bones, defensively cloned a `String[111]` from `WeightedMeshData.boneNames()`, and performed 111 string-keyed removals — per dragon, per frame.
   - **W2 — `WeightedRenderInvocationStack` contract rebuild every frame:** the `Invocation` constructor built two identity sets and re-walked the full skeleton (with cycle/duplicate detection) — per dragon, per frame.
   - **W3 — per-frame property lookups:** `WardenDragonAnimationPreview.enabled()` called `System.getProperty` per consult (entity tick, 4 call sites) and `WeightedMeshDiagnosticLogger.enabled()` called `Boolean.getBoolean` twice per frame — repeated hash lookups for values that never change within a run.
3. **No `setProperty` calls exist in main source** — all diagnostic/preview flags arrive as launch-time `-D` arguments. This is the fact that makes W3's class-init snapshot behavior-identical (same precedent as `WardenDragonPerformanceRecorder.createFromProperties`, which already reads all properties once at init).
4. **Zero particles in the warden dragon package.** The distance-based cosmetic degradation the instruction's phase 9 asks for already exists as the skinInterval render-cadence tiers (24/48/80 blocks, pinned by `WeightedMeshRenderCadenceTest`) — NEAR renders every frame, MEDIUM throttles, FAR renders sparsely. Cosmetic-only by construction (the tier only changes how often the skin renders, never gameplay state).

---

## 3. All 9 Aspect audit (Phase 7)

| # | Aspect | Element | Behavior class | Result |
|---|--------|---------|----------------|--------|
| 1 | Tideborn (LOCKED) | Water | `WaterTridentAspectBehavior` | Byte-identical. LOCK respected. |
| 2 | Emberheart | Fire | `FireTridentAspectBehavior` | Unchanged. |
| 3 | Stormcall | Lightning | `LightningTridentAspectBehavior` | Unchanged. |
| 4 | Frostveil | Ice | `IceTridentAspectBehavior` | Unchanged. |
| 5 | Worldshard | Earth | `EarthTridentAspectBehavior` | Unchanged. |
| 6 | Voidreaver | Darkness | `DarknessTridentAspectBehavior` | Unchanged. |
| 7 | Dawnpiercer | Light | `LightTridentAspectBehavior` | Unchanged. |
| 8 | Verdant | Nature | `NatureTridentAspectBehavior` | Unchanged. |
| 9 | Skydancer | Wind | `WindTridentAspectBehavior` | Unchanged. |

Audit conclusions (all VERIFIED BY AUTOMATION, pre-existing tests + this phase's new family tests):

- **Distinctness:** each Aspect has a distinct palette identity — minimum pairwise accent-target distance 42.0 (fire/earth), with the neutral master's accent also ≥ 40.0 from every aspect accent (closest: ice, 46.6). Pinned by the new `TridentAspectTextureFamilyTest` identity test.
- **Exactly-once:** the shared hit dispatch invokes `onHit` exactly once per successful hit for melee and thrown strikes; verified by the existing per-Aspect behavior tests and whole-throw architecture tests (e.g., `TridentWholeThrowTest`).
- **No PvP accidents:** friend/foe separation is per-Aspect and pinned by each Aspect's adversarial tests (players excluded from hostile effects; owner never self-afflicted).
- **No duplication:** no Aspect re-implements `ElementBehavior` or `ReactionManager` — all route through the canonical pipeline; pinned by source-contract tests.
- **9/9 wiring:** `implemented() == (behavior() != null)` for all nine; pinned by `TridentAspectRegistryTest`.

**No gameplay behavior of any Aspect changed in this phase.** All nine behavior classes hash-identical (§21).

---

## 4. Gameplay changes

**None.** No damage value, cooldown, stack rule, duration, intensity, application condition, element mapping, reaction, hit dispatch rule, entity attribute, or network packet changed anywhere in this phase. The instruction's phase 6 ("do NOT arbitrarily change damage/cooldowns/stacks") was followed absolutely, and phases 2–5's presentation audits concluded the existing VFX/SFX/combat-feedback systems were strong enough that inventing changes would violate the "existing design + polish" mandate. The complete production delta (§22) is presentation assets, three render-path optimizations with provably identical render output, one datagen token, and tests.

---

## 5. 3D model overhaul (Phase 2)

**Requirement:** every Primordial Trident must use a REAL 3D model; no flat sprites; no oversized textures solving visual quality.

**Finding: the Production Model already satisfies every requirement** — verified from the geo JSON, not assumed:

- **Real 3D geometry:** 212 triangles (all triangles, no quads; 1,008 vertices) as poly-mesh exports across 9 meshed bones — `SHAFT`, `POMMEL`, `CORE`, `HEAD`, and the three prongs with their tips — under an 11-bone hierarchy; authored in Bedrock/GeckoLib pixel units. Geo bounds: x ±2.9966 px, y [−0.14, 28.45] px, z ±1.3315 px → in blocks: width 0.375, length 1.787, depth 0.166 — a genuine hand-weapon envelope, not a flat plane and not oversized.
- **Clean silhouettes / controlled polygon count / distinct prongs / restrained ornamentation:** confirmed by inspection of the bone layout (three-prong head with center tine and symmetric outer tines, one ornamental core/pommel, no decoration spam).
- **Pixel-art aesthetic:** 512×512 atlas, hard pixel boundaries, no gradients — the family textures (§6) keep nearest-neighbor pixel appearance.
- **The Production Model is a protected surface** ("DO NOT redesign the Production Model") — and required no redesign, since it already meets the bar. Geo and animation files hash-identical at phase end (§21).

**Family identity:** all 9 tridents share this one real 3D geometry (per the Design Bible's one-artifact-family architecture); the nine distinct visual identities are delivered by the per-Aspect texture family (§6), exactly as the shipped Tideborn already demonstrated. **MANUAL TEST REQUIRED** — in-game confirmation that all nine read as premium 3D artifacts of one family with distinct identities (inventory, held, thrown, ground).

---

## 6. Texture/UV strategy

**The shipped Tideborn texture is a recolour of the neutral master.** Reverse-engineered from pixel data: a pure colour→colour mapping over six anchor colours reproduces it at 96.2% pixel similarity (67,104/69,731 changed pixels within RGB distance 24; worst 135 — designer-tool anti-aliasing residue). That mapping, not a hand-painted guess, defines the family:

- **Anchor roles (from the neutral master):** background (0,0,0) and dark structural metal (11,11,14) are **constants** — identical pixels in all 9 textures; wood (105,77,46), accent (86,153,191), grey (138,145,157), light (119,168,191) are **mutable** — each aspect maps them to its palette.
- **Tool:** `tools/trident/generate_aspect_textures.py` (new) — pure colour→colour recolour, no re-rasterization, no alpha changes; `--validate` re-derives the shipped water texture and reports similarity.
- **Generated:** 8 new textures `primordial_trident_{fire,earth,lightning,ice,nature,light,darkness,wind}.png`. The shipped `primordial_trident_water.png` is the designer artifact and is **never regenerated**.

**Family contract (all VERIFIED BY AUTOMATION — `TridentAspectTextureFamilyTest`, 6 tests):**

1. **Wiring:** the palette table covers exactly the nine registered Aspects (driven by `TridentAspectRegistry.all()`, not a hand-copied list).
2. **Constants:** the atlas void and structural dark metal survive every recolour pixel-for-pixel (background 155,648 px and dark metal 34,725 px positionally constant in all 9 — `bg_moved=0`, `dm_moved=0`).
3. **No neutral leftovers:** none of the four mutable anchor colours survives any recolour.
4. **Role preservation:** accent (13,013 px), grey (7,922 px), and light (3,939 px) target counts are EXACTLY the master's counts in all 9 aspects; wood ≥ 35,009 with surplus ≤ 42 px (bound +1000 in test) — the recolour is role-faithful, no bleeding between roles.
5. **Shading:** dither lightness is monotone within every role (nearest-anchor classification, tolerance 0.005). The shipped water texture's `light` role is exempted with documented rationale: 141 of its 173 input lightnesses participate in position-dependent inversions (worst 0.196) caused by the original designer tool's anti-aliasing — a property of the shipped artifact, not of the generator, which is monotone in all 8 generated textures (worst inversion 0.002).
6. **Identity:** accents pairwise distinct ≥ 40.0 including the neutral master's accent; measured minimum 42.0 (fire/earth).

**UV strategy:** unchanged — the Production Model's UVs (u [0,512] edge-to-edge by exporter design, v [4,480]) stay inside the atlas; pinned by the new model-safety geo test. **MANUAL TEST REQUIRED** — in-game confirmation that each of the nine reads as its element (fire forged-ember, ice crystalline, etc.) at pixel-art fidelity.

---

## 7. Inventory/hotbar safety (Phase 3)

**Requirement:** no overflow, bleeding, or clipping in inventory, hotbar, GUI, first/third person, ground, projectile, or head contexts.

**Method (VERIFIED BY AUTOMATION — `TridentModelSafetyTest`, 4 tests):** compute the transform math exactly as vanilla does it — `ItemTransform` translations are pixel values (deserializer ÷16), rotations degrees, application order translate→rotate→scale ≡ `R(rotation)·(scale·geo/16) + tr/16` — and transform all 8 corners of the geo bounding box per context, then assert the result fits a per-context window:

| Context | Scale / rotation | Rendered extent (blocks) | Window | Fit |
|---------|-----------------|--------------------------|--------|-----|
| gui | 0.42, tr (0,−6,0)px | x ±0.079, y [−0.379, +0.372] | x,y ∈ ±0.5 (the slot) | inside, centered |
| ground | 0.3, tr (0,3,0)px | y [0.185, 0.721] | y ∈ [0, 1.25] | inside |
| thirdperson | 0.72, rot (0°,4°,0°), tr (0,4,−1)px | y [0.244, 1.530] | y ∈ [−0.75, 1.8] | inside |
| firstperson | 0.42, rot (45°,0°,0°), tr (0,2,−1)px | y [0.098, 0.678], z [−0.615, 0.490] | x ±0.75, y [−0.75,1.0], z ±1.0 | inside |
| fixed | 0.5 | y [−0.004, 0.889] | y ∈ ±1.25 | inside |
| head | 0.6, tr (0,14,0)px | y [0.869, 1.943] | y ∈ [0.5, 2.5] | inside |
| projectile/held-throw | scale 1 (renderer has no scale) | length 1.787, width 0.375 | ≤ 4× hitbox length, ≤ hitbox width; shadow 0.35 ≤ hitbox | inside |

The GUI result doubles as the proof for the datagen drift fix: translation −6 px = −0.375 blocks exactly re-centers the 0.75-block-tall weapon in the ±0.5 GUI slot (extents −0.379/+0.372 — the 0.007 asymmetry is the geo's own −0.009 minY floor); the stale provider token `(0, 1, 0)` would have left it visibly off-center high. **The provider now emits the shipped value, and the test pins both sides equal** — `ModItemModelProvider`'s emitted transforms are regex-extracted from source and compared to the shipped JSON, so the drift can never recur silently.

Honest scope note: the GUI window is strict (±0.5 is the actual slot); the other windows are generous envelopes that catch gross regressions (scale typos, unit errors, token drift). Exact shipped values were hand-tuned visually in Phase 2.9 and remain pinned by the existing first-person pose test. **MANUAL TEST REQUIRED** — in-game visual confirmation across inventory, hotbar, creative tab, item frames, ground drops, held first/third person, and thrown flight, for all nine aspects.

---

## 8. VFX overhaul (Phase 4)

**Audit conclusion: no overhaul needed — the existing VFX system is strong and particle-storm-free.**

- `TridentAspectVfx` routes each element to a bounded, vanilla-anchored profile (e.g., FIRE→FLAME) with per-lifecycle placement (hit, throw, return) and capped counts; this is pinned by the existing `TridentVfxProfileTest` (bounded routing, no unlimited particle dispatch).
- Impact feedback rides the shared hit path — one validated hit, one presentation dispatch — so VFX frequency is structurally tied to gameplay events, not to render ticks.
- No VFX code or asset changed in this phase (the file is protected and hash-identical, §21).

**MANUAL TEST REQUIRED** — in-game confirmation that per-Aspect VFX read distinctly and stay clean under sustained combat (no particle storms, no stacking clouds).

---

## 9. SFX overhaul (Phase 5)

**Audit conclusion: distinct SFX exist per lifecycle event, dispatch is event-tied (no spam), one deliberate exception documented.**

- Sound dispatch is on the same shared event path as VFX: one sound per lifecycle event per trident, no per-tick or per-frame dispatch — structurally incapable of spamming.
- **Fire has no proc sound BY DESIGN** — documented in the Emberheart phase (2.19): the burn's presentation is the ignition and periodic damage feedback of the canonical Fire element; adding a proc sound on every hit would fight the vanilla fire ambience. Recorded here as the audited, intentional state, not a defect.
- **Resource-audit item:** `TRIDENT_REASSEMBLE` is registered in `ModSounds` but no call site reaches it — the return-flight presentation currently uses the shared lifecycle SFX. Documented in §17/§24; deliberately not changed (registering or wiring new sound behavior is a gameplay/presentation decision beyond polish scope).
- No SFX code, sounds.json, or .ogg changed in this phase.

**MANUAL TEST REQUIRED** — in-game confirmation that throw/hit/return SFX read distinctly per Aspect and that Fire's silence-on-proc still feels right.

---

## 10. Combat feedback (Phase 6)

**Audit conclusion: readable, event-anchored, and already pinned by tests — no changes made.**

- Every successful hit produces exactly one damage event, one element application, one VFX dispatch, one SFX dispatch — the exactly-once property is pinned by the per-Aspect behavior tests and the whole-throw architecture tests.
- No damage number, cooldown, stack, or knockback value was touched (§4). Combat readability improvements this phase are indirect: the nine distinct texture identities (§6) make aspect-on-target feedback visually unambiguous where it previously read as one neutral texture for 8 of 9 aspects.

**MANUAL TEST REQUIRED** — in-game combat feel: distinct per-Aspect hit feedback, no double-hits, no missed feedback on melee vs throw vs return.

---

## 11. Tooltip/lore (Phase 12)

**Audit conclusion: truthful — every passive description matches implemented behavior; pinned by existing tests.**

- Per-Aspect passive/lore copy is pinned by the presentation tests introduced with each Aspect phase (2.19–2.27): the copy is matched against the finalized localization, and the localization is asserted against what the behavior actually does (e.g., Emberheart's copy claims exactly one attributed Fire application with lingering burn and reaction participation — no invented second damage instance, no chance, no AoE).
- No lang keys changed in this phase (`en_us.json` is part of the pre-existing dirty tree and was not touched — the working tree's lang changes belong to earlier committed-scope work outside this phase's delta).

**MANUAL TEST REQUIRED** — in-game tooltip/lore reading for all nine (formatting, line wrapping, shift-to-expand lore).

---

## 12. Warden Dragon performance findings (Phase 8 audit)

The instruction's phase 8 asked for actual expensive/redundant paths before changing anything. The audit's answer, structurally (no invented numbers — allocation counts and walk sizes are from source):

1. **W1 — `TrackedBoneBinding.bind` per frame per dragon.** Cost per call: one LinkedHashMap allocation, one identity set, a full 111-bone recursion, a defensive `String[111]` clone from `WeightedMeshData.boneNames()`, and 111 string-keyed removals. The output is a pure function of the (mesh, baked model) pair — identical every frame between reloads. **Redundant by construction.**
2. **W2 — `WeightedRenderInvocationStack.Invocation` contract rebuild per frame per dragon.** Cost per call: two identity-set allocations plus a full skeleton walk with cycle/duplicate detection and a count match. The model-derived half (top-level set, expected-bone set, count) is a pure function of the baked model and bone count. **Redundant by construction.**
3. **W3 — property lookups in hot paths.** `WardenDragonAnimationPreview.enabled()` consulted `System.getProperty` per call from the entity tick (4 call sites); `WeightedMeshDiagnosticLogger.enabled()` consulted `Boolean.getBoolean` twice per frame. All flags are launch-time `-D` arguments — **no `setProperty` call exists in main source** — so the value is constant within a run.
4. **Server tick/AI/navigation/attack paths: lean.** No per-tick redundant entity scanning, no per-tick allocation storm, no repeated expensive computation worth the risk of touching gameplay-adjacent code that the instruction explicitly protects. **Deliberately unchanged.**
5. **Networking: nothing per-frame.** The warden dragon does no per-frame networking; `ModNetwork` is protected and unchanged (§16).

---

## 13. Warden Dragon optimization (Phase 8 implementation)

Three optimizations, each with the mandated BEFORE → CHANGE → WHY SAFE → EXPECTED BENEFIT structure. All three are render-path only (the sanctioned optimization target — warden dragon render files are explicitly not protected), and all three preserve the fail-loud validation semantics.

### W1 — Cache the per-frame bone binding (`TrackedBoneBindingCache`, new; wired in `WeightedMeshEntityRenderer`)

- **BEFORE:** every dragon's every frame called `TrackedBoneBinding.bind(mesh, model)`: LinkedHashMap + identity set + 111-bone recursion + defensive `String[111]` clone from `boneNames()` + 111 string-keyed removals.
- **CHANGE:** one `TrackedBoneBindingCache` per renderer holds a single identity-keyed slot; `bindingFor(mesh, model)` rebuilds only when the mesh or model instance changes, otherwise returns the cached binding.
- **WHY SAFE:** identity keying IS the invalidation contract — `WeightedMeshReloadListener` installs a **new** `WeightedMeshData` per reload and GeckoLib rebakes into a **new** `BakedGeoModel`, both of which miss the slot and rebind with full validation. The binding caches bone **order** only — pose data is read live via `copyModelSpaceMatrices` (proven by the live-pose test: a matrix mutated after the cache hit is what the cached binding reads). A failed bind throws and leaves the slot untouched, so the broken pair is retried and stays loud every frame (proven by the not-poisoned test). The render thread is the only caller.
- **EXPECTED BENEFIT:** the heaviest audited per-frame allocation cost on the steady path drops to two identity comparisons; per-frame garbage from the binding build disappears for every dragon after the first frame of each (re)load.

### W2 — Cache the model-derived traversal contract (`WeightedRenderInvocationStack`, rewritten)

- **BEFORE:** every dragon's every frame constructed an `Invocation` whose constructor rebuilt two identity sets and re-ran the full 111-bone skeleton walk (cycle/duplicate detection, count match) before per-frame traversal state could exist.
- **CHANGE:** the invocation's contract is split into its model-derived half (top-level bone set, expected-bone set, bone count — all original validation preserved verbatim, identical exception messages) and its frame half (visited bones, completed roots, emit-once flag). The model-derived half is a `ModelContract` cached in a single identity-keyed slot keyed on (model instance, bone count); each `Invocation` captures the contract **object**, not the slot.
- **WHY SAFE:** the contract sets are read-only for their lifetime (invocations only `contains` them; mutation goes to the per-invocation visited/completed sets), so sharing one instance across frames and across nested invocations is safe — the existing nested-isolation test stays green because each invocation holds its own contract reference. A reload's new `BakedGeoModel` misses the slot and revalidates fully; the bone count in the key is belt-and-braces against count drift. The cache's behavioral contract (a `BakedGeoModel`'s bone structure is bake-time immutable) is pinned by a mutation-blind-spot test: after a mid-life skeleton mutation, the cached contract still completes the original traversal where a per-frame rebuild would have failed the count match. A failed `begin` leaves the stack and slot usable (test-pinned).
- **EXPECTED BENEFIT:** the second-heaviest audited per-frame cost (two identity-set allocations plus a full skeleton walk per dragon per frame) drops to one identity comparison and one int compare on the steady path.

### W3 — Snapshot launch-time flags (`WardenDragonAnimationPreview`, `WeightedMeshDiagnosticLogger`)

- **BEFORE:** `enabled()` performed a `System.getProperty`/`Boolean.getBoolean` hash lookup per call — from the entity tick (4 call sites) and twice per render frame.
- **CHANGE:** both classes snapshot the flag once at class init into a `private static final boolean ENABLED`; `enabled()` returns the constant. Package-private test seams preserved.
- **WHY SAFE:** no `setProperty` call exists in main source (verified by search) — every flag arrives as a launch-time `-D` argument, so the snapshot is behavior-identical within a run. This matches the existing precedent: `WardenDragonPerformanceRecorder.createFromProperties` already reads all its properties once at init.
- **EXPECTED BENEFIT:** repeated property hash lookups are removed from the per-tick and per-frame paths; the dev-only preview/diagnostic branches become a constant-load branch.

**What was NOT changed:** no attack, mechanic, animation, AI goal, entity attribute, sound, particle, or packet was removed, weakened, or altered. The boss's full behavior and visual output are identical — the optimizations only change how many times the same immutable data is rebuilt. **MANUAL TEST REQUIRED** — in-game confirmation that the dragon's visuals/animations/attacks are unchanged and frame pacing feels at least as smooth as before (multi-dragon scene recommended).

---

## 14. Renderer optimization (Phase 10)

W1 and W2 above **are** the renderer optimization pass — they target the two heaviest audited renderer costs. Additional audit conclusions for the remaining render path:

- `WeightedMeshEntityRenderer`'s emission path builds the same vertex data with the same consumer calls as before; the recorder timing brackets around the (now cached) binding call are unchanged.
- The skin cadence controller (24/48/80-block tiers) already avoids rendering the skin entirely on throttled frames at distance — no further renderer work was warranted without runtime profiling, and none was invented.
- No renderer-side scale, culling, or layer changes were made to the trident renderers either (`TridentStrikeRenderer` shadow 0.35, no scale override — pinned by the projectile-safety test).

---

## 15. Particle optimization (Phase 9)

**Finding: the warden dragon package contains zero particle spawns.** The instruction's NEAR/MEDIUM/FAR cosmetic degradation already exists as the render-cadence tiers: at ≤24 blocks the skin renders every frame (NEAR), 24–48 blocks throttles (MEDIUM), 48–80 blocks sparser (FAR) — cosmetic-only by construction (the tier changes only how often the skin renders, never gameplay state), and pinned by `WeightedMeshRenderCadenceTest`. **No particles were invented**, per the instruction's "avoid particle storms" mandate and the no-new-gameplay rule. Trident-side particles (§8) are bounded and event-tied; unchanged.

**MANUAL TEST REQUIRED** — in-game confirmation that the dragon's appearance degrades gracefully with distance (no popping at tier boundaries).

---

## 16. Networking optimization

**Audit conclusion: nothing to optimize.**

- The warden dragon performs no per-frame networking; sync is event/state-driven.
- The Primordial Trident's networking (`ModNetwork`) is a protected surface — hash-verified byte-identical (§21).
- No packet class, channel handler, or sync frequency changed.

---

## 17. Resource audit (Phase 11)

All VERIFIED BY AUTOMATION:

- **Entity textures (10 files):** neutral master + 9 aspects, all 512×512, all fully opaque (0 non-opaque pixels) — pinned by the extended `TridentAssetIntegrityTest` (now covering all 10 files; was 2).
- **Family metrics:** §6 — constants positionally identical, role counts exact, no neutral leftovers, monotone shading, identity distances.
- **Generator validation:** `python tools/trident/generate_aspect_textures.py --validate` → water similarity 96.2% (67,104/69,731 changed pixels within RGB distance 24; worst 135).
- **Models/animations:** production geo + animation valid JSON, consumed by the passing pipeline tests (`ModelResourcePipelineTest` et al.); item model JSON valid and matching the provider (§7 datagen test).
- **Sounds:** registry integrity pinned by `SoundRegistryIntegrityTest`; the one unreachable registration (`TRIDENT_REASSEMBLE`) is documented in §9/§24.
- **Lang:** presentation tests pin per-Aspect passive/lore keys against the localization files.
- **No orphaned or unregistered trident assets** were introduced: every new file this phase is referenced by code (textures via the aspect-path derivation) or is a tool.

---

## 18. Automated test results (Phase 13)

**Full deterministic suite** (`./gradlew --no-daemon --console=plain --rerun-tasks test`):

> **212 suites, 1,569 tests, 0 failures, 0 errors, 19 skipped — BUILD SUCCESSFUL**

Phase 2.27 baseline was 209 suites / 1,553 tests / 19 skipped; the delta is exactly this phase's additions:

| New/changed suite | Tests | Status |
|---|---|---|
| `TridentAspectTextureFamilyTest` (new) | 6 | all green — §6 contracts |
| `TridentModelSafetyTest` (new) | 4 | all green — §7 windows |
| `TrackedBoneBindingCacheTest` (new) | 4 | all green — W1 cache semantics |
| `WeightedRenderInvocationStackTest` (+2, now 6) | 6 | all green — W2 caching + revalidation |
| `TridentAssetIntegrityTest` (extended) | 13 | all green — entity texture set grown 2→10 |

Focused breakdown: trident package 16 suites / 152 tests / 0 failures; warden dragon 27 suites / 141 tests / 0 failures. The 19 skipped are the pre-existing baseline skips (unchanged count). Test design follows the repo's headless seams: real `GeoBone`/`BakedGeoModel`/`WeightedMeshData` construction in plain JUnit for the render-path tests, source-contract regex matching where Forge classes can't safely construct, and ImageIO pixel analysis for textures — no brittle mock-verification of internals, and no Minecraft launch.

---

## 19. Build result

`./gradlew --no-daemon --console=plain build -x test` → **BUILD SUCCESSFUL in 21s** (7 actionable tasks: 3 executed, 4 up-to-date). Combined with §18's successful `test` run, the full `build` pipeline compiles, processes resources, and packages cleanly.

---

## 20. git diff --check

`git diff --check` → **CLEAN** (exit 0). Output contains only the repository's pre-existing LF→CRLF conversion warnings on files that were already dirty before this phase (logs, design docs, unrelated source). No whitespace errors, no conflict markers introduced anywhere.

---

## 21. Protected-surface verification (SHA-256)

All 15 protected surfaces audited against the master-phase-start baselines — **15/15 UNCHANGED**:

| Surface | Status |
|---|---|
| Tideborn — `WaterTridentAspectBehavior.java` (**LOCKED**) | UNCHANGED `0a2dfa6c…` |
| Emberheart — `FireTridentAspectBehavior.java` | UNCHANGED `9c15356b…` |
| Stormcall — `LightningTridentAspectBehavior.java` | UNCHANGED `5af0b6eb…` |
| Frostveil — `IceTridentAspectBehavior.java` | UNCHANGED `361d46ae…` |
| Worldshard — `EarthTridentAspectBehavior.java` | UNCHANGED `d34b5db5…` |
| Voidreaver — `DarknessTridentAspectBehavior.java` | UNCHANGED `580ac760…` |
| Dawnpiercer — `LightTridentAspectBehavior.java` | UNCHANGED `7b551d63…` |
| Verdant — `NatureTridentAspectBehavior.java` | UNCHANGED `bf9879b7…` |
| Skydancer — `WindTridentAspectBehavior.java` | UNCHANGED `8b3c5dc9…` |
| `PrimordialTridentItem.java` | UNCHANGED `12b26079…cadc3d…` |
| `TridentStrikeEntity.java` | UNCHANGED `038bdfbf…` |
| `TridentAspectVfx.java` | UNCHANGED `e7ad6b64…` |
| `ModNetwork.java` | UNCHANGED `ff2cd548…` |
| Production geo — `primordial_trident.geo.json` | UNCHANGED `c1807d44…` |
| Production animation — `primordial_trident.animation.json` | UNCHANGED `f6f4a7a…` |

**Incident note (transparency):** the first audit pass flagged `PrimordialTridentItem.java` as changed — the working summary carried the baseline as `…cadc9d…` while the file hashes `…cadc3d…` (one character apart). Investigation against the session transcript proved the recorded baseline was corrupted during context summarization: the authoritative phase-start baseline (the `lockedHashes` metadata block and dozens of independent tool outputs) reads `…cadc3d…`, matching the current file exactly, and the `…cadc9d…` variant first appears only inside a compaction-summary message. The file was never modified; the false flag was a transcription artifact, now resolved with evidence. No protected file was changed at any point.

Unrelated dirty-work verification: the tracked-modified file set matches the pre-phase snapshot exactly; the only tracked file this phase touched is `ModItemModelProvider.java` (one token, §7). No `git reset`/`clean`/`checkout`/`restore`/`stash`/commit/push was performed.

---

## 22. Files changed (complete master-phase delta)

**Production (8 items + 8 textures):**

| File | Change |
|---|---|
| `tools/trident/generate_aspect_textures.py` | NEW — aspect texture generator + `--validate` |
| `src/main/resources/assets/duality/textures/entity/primordial_trident_{fire,earth,lightning,ice,nature,light,darkness,wind}.png` | NEW — 8 aspect entity textures (512×512 opaque) |
| `src/main/java/com/ember/duality/data/ModItemModelProvider.java` | GUI transform `translation(0, 1, 0)` → `translation(0, -6, 0)` (one line; matches shipped model, §7) |
| `src/main/java/com/ember/duality/wardendragon/client/mesh/TrackedBoneBindingCache.java` | NEW — W1 cache |
| `src/main/java/com/ember/duality/wardendragon/client/mesh/WeightedMeshEntityRenderer.java` | W1 wiring (`bind` → `bindings.bindingFor`) |
| `src/main/java/com/ember/duality/wardendragon/client/mesh/WeightedRenderInvocationStack.java` | W2 — cached `ModelContract` split (public API unchanged) |
| `src/main/java/com/ember/duality/wardendragon/WardenDragonAnimationPreview.java` | W3 — flag snapshot |
| `src/main/java/com/ember/duality/wardendragon/client/mesh/WeightedMeshDiagnosticLogger.java` | W3 — flag snapshot |

**Tests (5 files):**

| File | Change |
|---|---|
| `src/test/java/com/ember/duality/trident/TridentAssetIntegrityTest.java` | Entity texture set extended 2 → 10 files |
| `src/test/java/com/ember/duality/trident/TridentAspectTextureFamilyTest.java` | NEW — 6 family-contract tests |
| `src/test/java/com/ember/duality/trident/TridentModelSafetyTest.java` | NEW — 4 display-window/projectile-safety tests |
| `src/test/java/com/ember/duality/wardendragon/client/mesh/TrackedBoneBindingCacheTest.java` | NEW — 4 cache-semantics tests |
| `src/test/java/com/ember/duality/wardendragon/client/mesh/WeightedRenderInvocationStackTest.java` | +2 caching/revalidation tests (now 6) |

Plus this report. Nothing else in the working tree was touched.

---

## 23. Runtime items requiring manual testing

**MANUAL TEST REQUIRED — REQUIRES MY MANUAL MINECRAFT TEST.** None of the following can be verified without launching the game, and none are claimed as verified:

1. **Nine-aspect visual identity** — each trident (held, inventory, thrown, ground, item frame) reads as its element at pixel-art quality; the family reads as one artifact lineage. (§5, §6)
2. **Inventory/hotbar/GUI fit** — all nine aspects centered and unclipped in the GUI slot, hotbar, creative tab; no bleeding into neighbouring slots; item frames and ground drops sit naturally. (§7)
3. **First/third-person poses** — the tuned 45°-pitch first-person pose and third-person carry look right in motion; throw flight reads correctly. (§7)
4. **VFX/SFX perception** — per-Aspect hit/throw/return effects read distinctly; no particle storms or sound spam under sustained combat; Fire's deliberate proc-silence still feels right. (§8, §9)
5. **Combat readability** — exactly one feedback burst per hit across melee/throw/return; aspect-on-target unambiguous. (§10)
6. **Tooltips/lore** — all nine render correctly (wrapping, formatting, shift-to-expand). (§11)
7. **Warden Dragon regression check** — with W1/W2/W3 in place, the dragon's animations, attacks, sounds, and appearance are identical to before; frame pacing feels at least as smooth, especially with multiple dragons on screen. (§13)
8. **Warden Dragon distance degradation** — appearance degrades gracefully across the 24/48/80-block tiers without visible popping. (§15)
9. **Texture dither quality** — the generated textures' dithering looks intentional (no banding, no noise) at gameplay distances. (§6)

Per the master instruction, the user performs all of these personally.

---

## 24. Deferred items

1. **`TRIDENT_REASSEMBLE` sound is registered but unreachable** — wiring it (or removing the registration) is a gameplay/presentation decision beyond this phase's polish scope; recorded in §9/§17 for the owner. No code changed.
2. **Water `light`-role monotone exemption** — the shipped Tideborn texture's light-role dither is not role-monotone (designer-tool anti-aliasing artifact, §6.5). It is exempted in the family test with documented rationale rather than regenerated, because the shipped designer artifact is authoritative and must never be regenerated.
3. **Future datagen note** — now that the provider matches the shipped item model (§7), a future `runDatagen` writes transforms consistent with the shipped file; the model-safety datagen test will fail loudly if either side drifts again.
4. **No runtime profiling numbers** — per the no-Minecraft rule, no FPS/CPU/TPS measurements were taken; the optimizations are justified structurally (§13). If the owner's manual test wants before/after numbers, capture them in-game with the same scene (suggested: several dragons at mixed distances).

---

## 25. Final quality assessment

Against the instructed final quality bar:

| Requirement | Status |
|---|---|
| REAL 3D TRIDENT MODELS | **PASS** — verified real 3D geometry (212 triangles, true hand-weapon envelope); no sprites anywhere (§5) |
| PIXEL-ART TEXTURES | **PASS** — 512×512 nearest-neighbor family on the shared atlas; role-faithful recolour pinned by 6 tests (§6) |
| NO INVENTORY/HOTBAR OVERFLOW | **PASS by automation** (8-corner transform math, all 7 contexts inside windows, GUI exactly centered; §7) + MANUAL TEST REQUIRED |
| 9 DISTINCT VISUAL IDENTITIES | **PASS by automation** (min pairwise accent distance 42.0, threshold 40.0 incl. neutral; §6) + MANUAL TEST REQUIRED |
| STRONG VFX | **PASS** — existing bounded per-Aspect profiles audited, unchanged, test-pinned (§8) |
| DISTINCT SFX | **PASS** — event-tied per-lifecycle SFX audited, unchanged; Fire's silence documented as design (§9) |
| READABLE COMBAT FEEDBACK | **PASS** — exactly-once hit dispatch pinned; aspect feedback now visually unambiguous (§10) |
| PRESERVED GAMEPLAY | **PASS** — zero gameplay changes; all 9 behavior classes + item + entity + VFX + network byte-identical (§3, §4, §21) |
| LOWER UNNECESSARY WARDEN DRAGON COST | **PASS** — W1/W2/W3 remove provably redundant per-frame rebuilds and property lookups with test-pinned invalidation semantics (§13) |
| NO ARCHITECTURE DEGRADATION | **PASS** — no new systems, no duplicated element/reaction logic, public APIs unchanged, Production Model untouched (§5, §13, §21) |
| FULL AUTOMATED VERIFICATION | **PASS** — 212 suites / 1,569 tests / 0 failures / 0 errors / 19 skipped; build green; diff-check clean; 15/15 protected hashes unchanged; resource validation 96.2% (§18–§21) |

**Final verdict: PASS.** The Primordial Trident system is presentation-complete with its nine-aspect identity family generated, validated, and pinned by automation; the warden dragon's audited render-path redundancies are eliminated without touching a single gameplay surface; and the full verification pipeline is green with the protected surfaces byte-identical. All runtime/perceptual items are explicitly listed in §23 for the owner's manual Minecraft test.
