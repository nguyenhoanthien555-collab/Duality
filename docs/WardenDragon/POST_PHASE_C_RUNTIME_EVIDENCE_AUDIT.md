# Warden Dragon — Post-Phase-C Runtime Evidence Audit

Date: 2026-09-12
Branch: `checkpoint/elemental-monster-phase`
HEAD at audit start: `dad33afeb5bc18ed7f8995cfdb0426a8ecd79fcb`
Scope: independent verification of the Phase C exact-vertex deduplication (259,086 → 172,019 vertices) against the current code, plus a revalidation of the GPU-skinning feasibility gate against the actual Forge 1.20.1 / 47.4.22 render stack. Static analysis, tests, and build only — Minecraft was not launched by this audit. Live verification is performed manually by the developer using the diagnostic contract in Section 5.

---

## 1. Executive Summary

Phase C's exact-vertex deduplication is **statically correct and fully accounted for**. Every count claim in the Phase C report was reproduced independently by a bit-level recomputation from the raw mesh JSON (`build/audit_reconcile.py`, run and then deleted during this audit): 172,019 unique vertices, 87,067 removed (33.61%), 551,394 influences (−38.36%), 125,436 triangles unchanged, 0 degenerate triangles after remap, 0 cross-object duplicates, 19,750 mirror-flagged triangles preserved, packed payload 17,998,074 → 12,118,654 bytes (−32.67%). All 14 dedup-contract claims verify against the current source.

The GPU feasibility gate was **revalidated with one material correction** to the Phase C narrative: Forge 47.4.22 `RenderType.create` has no static name registry (verified by bytecode disassembly), and this renderer's inline `endBatch` per batch makes per-entity uniform state mechanically available. The corrected picture makes a skinning-only GPU offload *less* blocked than Phase C stated — but the net win is genuinely uncertain because it trades amortized CPU skinning for permanent per-chain emission growth. The Gate-B conclusion (feasible, controlled renderer extension, do not implement now) still holds, on corrected grounds.

Live runtime evidence exists only informally (developer screenshot, 2026-09-12: very low FPS with the dragon present, consistent with the static prediction that emission/upload — not skinning — dominates). No quantified `WD_G1_PERF_WINDOW` artifact exists in the repository.

**Verdict: B** — Phase C is statically sound; the GPU phase requires quantified live runtime evidence (Section 5 contract) before planning proceeds to implementation. Nothing further should be changed before that measurement.

---

## 2. Repository State

| Item | Value |
|---|---|
| HEAD | `dad33afeb5bc18ed7f8995cfdb0426a8ecd79fcb` |
| Branch | `checkpoint/elemental-monster-phase` |
| Dirty entries | 1 deleted, 47 modified, 287 untracked — all pre-existing, all preserved untouched |
| Resets/checkouts/cleans/stashes performed by this audit | None |

Key forensic finding: the **entire G1 weighted-mesh subsystem is untracked** (`??` in git status — created in earlier phases, never committed), including all Phase C changes:

- `src/main/java/com/ember/duality/wardendragon/client/mesh/` (parser, data, emitter, renderer, recorder, reload listener, diagnostics — all `??`)
- `src/test/java/com/ember/duality/wardendragon/client/mesh/` (`??`)
- `src/test/java/com/ember/duality/wardendragon/WardenDragonG1ManifestTest.java` (`??`)
- `docs/WardenDragon/phase_g1_conversion_manifest.json` (`??`)

Verification that Phase C touched nothing tracked: the tracked-modified (`M`) files under `wardendragon/` (`WardenDragonAttack.java`, `WardenDragonAttackGoal.java`, `WardenDragonCombat.java`, `WardenDragonEntity.java`, `WardenDragonHitVolume.java`, `WardenDragonImpact.java`, `WardenDragonModel.java`, `WardenDragonRenderer.java`) belong to the pre-existing dirty set from earlier sprints; every Phase C edit lives inside the untracked mesh package, the untracked tests, and the untracked manifest. No unrelated dirty work was modified, "fixed", staged, or reverted.

---

## 3. Dedup Contract Verification (14 claims)

All verified against the current source of `WeightedMeshParser.java`, `WeightedMeshData.java`, and the mesh JSON, without trusting comments or the Phase C report's own prose.

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | Raw arrays fully validated **before** dedup | PASS | `parse()` runs `validateComponentDigest` on the raw JSON arrays; `assemble()` validates spans, provenance, object ranges, counts, and the rest contract, all before `deduplicate(...)` is invoked; the `WeightedMeshData` constructor re-validates the compact arrays afterwards. |
| 2 | Bit-exact identity (`Float.floatToIntBits`, ±0.0 distinguishable) | PASS | `VertexKey` stores `floatToIntBits` of all 8 shape floats plus `(boneIndex, floatToIntBits(weight))` per influence; ±0.0 and −0.0 have different int bits, so they never merge. |
| 3 | Full participation: position, normal, UV, complete influence run | PASS | Key fields = px,py,pz,nx,ny,nz,u,v (8 floats) + every `(bone, weight-bits)` pair of the vertex's influence span. |
| 4 | First occurrence is canonical | PASS | `firstOccurrence` HashMap; first-seen key claims slot `unique`, later duplicates map to it. |
| 5 | Triangle indices remapped only — count and order unchanged | PASS | Indices rewritten through `canonicalOf`; triangle count 125,436 and per-triangle (v0,v1,v2) order preserved (independently recomputed: 0 degenerate after remap). |
| 6 | Triangle count unchanged | PASS | 125,436 raw = 125,436 runtime (recomputed; test-pinned at `WardenDragonG1ManifestTest` and `WeightedMeshParserTest`). |
| 7 | Object ranges valid after dedup | PASS | `objectRanges(...)` rebuilds vertex ranges from `objectVertexStarts/Counts` (contiguous 0→172,019, verified by recomputation and by `objectRangesStayContiguousAndCoverTheDeduplicatedMesh`). |
| 8 | Cross-object dedup rejected | PASS | Parser throws `"vertex N of 'X' duplicates a vertex of another exported object"`; recomputation confirms 0 cross-object duplicates exist in the bundled mesh (87,067 all within-object). |
| 9 | Compact arrays pass `WeightedMeshData` validation | PASS | Constructor clones and fully validates (unit normals 1e-4, UV ∈ [0,1], non-singular inverse binds, non-degenerate triangles, 1–8 influences, no repeated bone per vertex, positive weights summing to 1 within 1e-6); full-suite parse tests pass. |
| 10 | No weight or bone-index alteration | PASS | Influence runs are copied verbatim from the canonical first occurrence (bit-identical by construction of the key). |
| 11 | No winding alteration | PASS | Remap is a pure function applied to each index slot; slot order untouched. |
| 12 | No animation alteration | PASS | Skeleton/inverse binds are outside the dedup path; 111 bones, 43 clips untouched (manifest-pinned). |
| 13 | Digests still validate the **original raw** arrays | PASS | Digest validation runs in `parse()` on the raw JSON arrays before `assemble()`; dedup happens later, on already-validated data. |
| 14 | W1/W2/W3, triangle-mode RenderType, batch limits, gameplay preserved | PASS | `emitBoundedBatches` unchanged (16,383-triangle cap → 8 batches); RenderType, SkinCache distance intervals, combat/AI untouched by Phase C (all Phase C edits are parse-path + contracts + recorder constants). |

---

## 4. Independent Count Reconciliation

Method: a standalone bit-level recomputation (`build/audit_reconcile.py` — written for this audit, executed, then deleted) that re-derives the dedup from `warden_dragon.weighted_mesh.json` with **no shared code** with the Java parser. Every number reproduces exactly:

| Metric | File (raw) | Runtime (deduped) | Phase C claim | Recomputed | Match |
|---|---|---|---|---|---|
| Packed vertices | 259,086 | 172,019 | 172,019 | 172,019 | ✓ |
| Duplicates removed | — | 87,067 (33.6054%) | 87,067 | 87,067 | ✓ |
| Influences | 894,520 | 551,394 (−38.3587%) | 551,394 | 551,394 | ✓ |
| Triangles | 125,436 | 125,436 | 125,436 | 125,436 | ✓ |
| Degenerate after remap | — | 0 | 0 | 0 | ✓ |
| Within-object / cross-object dups | — | 87,067 / 0 | 87,067 / 0 | 87,067 / 0 | ✓ |
| Mirror-flagged triangles | 19,750 | 19,750 | 19,750 | 19,750 | ✓ |
| Object canonical ranges | — | contiguous 0→172,019 | contiguous | contiguous (chain verified) | ✓ |
| Packed payload (bytes) | 17,998,074 | 12,118,654 (−32.6669%) | 12,118,654 | 12,118,654 | ✓ |

Cross-checks against repository contracts: `WardenDragonG1ManifestTest` pins `"vertices": 259086` (file-level raw) **and** `"unique_vertices": 172019` with `snapshot.mesh().vertexCount() == 172_019` and manifest `packed_payload_bytes == packedPayloadBytes()`; `WeightedMeshParserTest` full-stage branch pins 172,019 / 376,308 / 12,118,654; the recorder drift check rejects any sample deviating from 172,019 / 125,436 / 376,308 / 8. Static accounting is verified correct.

---

## 5. Runtime Diagnostic Contract (what live verification must show)

No Minecraft launch was performed by this audit. The developer's manual live verification should use this contract.

**Launch flags:** `-Dduality.wardenDragon.performance=true -Dduality.wardenDragon.performanceExpectedEntities=1` (or `4` for a multi-dragon run). The recorder is incompatible with `-Dduality.wardenDragon.g1Diagnostics` and with animation preview; both must be off.

**Expected signature (all deduped values):**

1. Reload log, once per resource load / F3+T:
   `Loaded Warden Dragon G1 full mesh generation N: 172019 vertices, 125436 triangles, 111 bones`
2. After the 10 s warmup, three 30 s windows, one log line each:
   `WD_G1_PERF_WINDOW mode=weighted window=k/3 ... generation=N ... packedPayloadBytes=12118654 ... vertices=172019 triangles=125436 submissions=376308 batches=8 ... valid=true reasons={}`
   (a window is valid only if all four counts match, a single generation, and a single payload byte size is observed throughout)

**Semantics of the sample fields:** one `Sample` per entity per rendered frame, taken inside `actuallyRender` (non-reRender, `requireFullMesh`): binding/matrixCopy/skinning/emission/total are per-entity-per-frame nanosecond spans; `calls` counts renders per entity; `frame` quantiles come from consecutive frame durations recorded inside measurement windows.

**Where the counts are emitted:** from the deduplicated runtime mesh (`mesh.vertexCount()`, `mesh.indexCount()/3`, `indexCount()`, batch ceiling of `MAX_BATCH_TRIANGLES=16383`). Submissions are chain counts (3 per triangle) — **not** affected by dedup, by design.

**Can 259,086 appear legitimately at runtime?** No. There is no numeric literal 259,086 anywhere in production sources (only a comma-form comment in the recorder explaining the raw→dedup relationship). The SkinCache invalidates on generation change *or* vertexCount change, and every reload re-parses the same bundled JSON, which deterministically yields 172,019. The raw count is reachable only as the manifest's `"vertices"` contract and in tests/docs that intentionally reference the file-level raw form.

**Stale-cache risk:** SkinCache keys on (generation, vertexCount). A hypothetical future mesh edit that changed mesh *content* while keeping both the generation protocol and an identical vertex count would not invalidate — theoretical only, since generation increments on every reload and content changes ship with changed counts. No action required.

**Reload requirement:** F3+T (or any resource reload) increments the generation; a valid window must show one consistent `generation=N` matching the last reload log line. Measure only after that line appears.

**No instrumentation changes were made by this audit** — no correctness bug was found in the diagnostic path.

---

## 6. Visual-Parity Risk Audit

| Risk | Analysis | Verdict |
|---|---|---|
| UV / normal / color loss | Key includes all 8 shape floats (pos+normal+UV) bit-exact; color/overlay/light are per-triangle-per-frame inputs, not per-vertex state — identical vertices produce identical outputs. | No risk |
| Bone-index / weight loss | Influence runs are part of the identity key and copied verbatim from the canonical vertex. | No risk |
| Object / material boundaries | Dedup is within-object only; cross-object duplicates are rejected at parse. Object ranges remain a contiguous partition covering exactly 172,019 vertices and 125,436 triangles (test-pinned). | No risk |
| Mirrored / generated geometry collapse | The 19,750 generated-mirror triangles reference distinct geometry (different bit patterns — opposite winding/normals/UVs), so they cannot collapse; recomputation confirms all 19,750 survive with 0 degenerate triangles after remap. | No risk |
| Winding | Index remap preserves slot order per triangle. | No risk |
| Index validity | Every remapped index < 172,019; enforced by `WeightedMeshData` validation and verified by recomputation. | No risk |
| Animation / SkinCache compatibility | Skinning consumes the same per-vertex influence data; SkinCache keys (generation, vertexCount) remain valid; 111 bones / 43 clips untouched. | No risk |

The only theoretical divergence would be two vertices bit-identical in shape and influence that were *intended* to render differently — impossible in this pipeline, because every per-vertex render input is part of the key and every other input is per-triangle or per-frame. No visual-parity action items.

---

## 7. Performance Boundary (static accounting; NO FPS claims)

| Stage | Metric | Before | After | Change | Runtime-measurable? | Confidence |
|---|---|---|---|---|---|---|
| A. Skinning arithmetic (CPU LBS) | fma per full-body skin pass (27/influence) | 24,152,040 | 14,887,638 | −38.36% | Yes — recorder `skinning` (amortized 1-in-N by SkinCache distance interval) | High (recomputed) |
| B. Bone prep | 111 mat4 pose copies + bindings per frame | unchanged | unchanged | 0% | Yes — `binding` + `matrixCopy` | High |
| C. Emission (chain writes) | vertex chains per entity per frame | 376,308 | 376,308 | 0% | Yes — `emission` (count-pinned) | High |
| D. Buffer submission | inline `endBatch` calls per entity per frame | 8 | 8 | 0% | Yes — implied by batches=8 | High |
| E. Vertex upload | bytes per entity per frame (376,308 × 36 B) | ≈13.55 MB | ≈13.55 MB | 0% | No direct counter; `total` includes it | High |
| F. GeckoLib pose | 111-bone pose per frame | unchanged | unchanged | 0% | No (outside recorder) | High |
| G. Render traversal | entity/batch traversal | unchanged | unchanged | 0% | No | High |

The developer's live screenshot (very low FPS with the dragon present) is consistent with this boundary: dedup removed a third of the skinning arithmetic, but emission (376,308 chains) and upload (~13.5 MB) per entity per frame are untouched and remain the dominant per-frame costs. This is a static prediction, not a measured FPS claim; the recorder exists precisely to quantify the split.

---

## 8. GPU Feasibility Revalidation (against current code — with corrections to the Phase C narrative)

Re-verified directly against Forge 47.4.22 bytecode/sources (decompiled jars + `javap` disassembly), not against the Phase C report.

**Corrected fact 1 — no RenderType name registry in 1.20.1.** The Phase C Gate-B narrative claimed per-entity RenderTypes collide with a static name registry in `RenderType.create`. Disassembly of the Forge-patched `RenderType.create(String, VertexFormat, Mode, int, boolean, boolean, CompositeState)` shows the entire body is `new CompositeRenderType(...); areturn` — **no registry, no duplicate-name guard**. (Such a registry exists in 1.21.2+, not here.) Any number of per-entity/per-mode RenderType instances is legal in 1.20.1.

**Corrected fact 2 — inline endBatch gives per-entity uniform isolation.** `MultiBufferSource.BufferSource.endBatch(RenderType)` (decompiled: `m_109912_`) calls `RenderType.end(builder, sorting)` → `BufferUploader.drawWithShader` — a **synchronous draw**. `WeightedMeshEntityRenderer.emitBoundedBatches` calls `bufferSource.endBatch(renderType)` inline per batch inside each entity's own `actuallyRender`. Therefore a bone-matrix uniform written to the RenderType's shader before each `endBatch` is consumed by exactly that entity's draw — the "one uniform state for all entities merged into a shared deferred draw" blocking mechanism, as Phase C described it, does not apply to this code path.

**Re-confirmed enablers (still true in current code):**
- `RegisterShadersEvent` (mod bus) exposes `registerShader(ShaderInstance, Consumer<ShaderInstance>)` — custom shader registration is a supported extension point.
- `ShaderInstance` binds vertex attributes by *name* from the `VertexFormat` map via `glBindAttribLocation`; a custom format with extra attributes is supported.
- `Uniform` supports `matrix4x4` with count 1776 → a single `GL20.glUniformMatrix4fv` uploads 111 bone mat4s; `set(float[])` is public; `apply()` uploads on draw.
- Forge-patched `VertexFormatElement.Usage.GENERIC` + public `VertexFormatElement` constructor allow custom attribute elements (index must be 0 for non-UV usages).
- `ShaderInstance.setSampler` is public — texture transport through a custom shader is available.

**Remaining real complexity (unchanged from Phase C, now the *only* blockers):**
1. Custom shader must replicate `rendertype_entity_solid` lighting (`minecraft_mix_light` with skinned normals) and fog to be visually equivalent.
2. Emission must additionally write bone indices + weights per chain (~+16 bytes/chain, growing the ~13.55 MB upload by ~6 MB/frame at 8-influence padding; 79.7% of deduped vertices need ≤4).
3. Normal strategy: `mat3[111]` alongside `mat4[111]` would exceed the 512-vec4 GL 3.2 uniform floor — normals must be transformed by the full mat4 in-shader (divide by w).
4. Variable 1–8 influence counts require fixed padding or stream splitting.
5. Uniform buffer churn: 111 mat4s (~7 KB) per entity per frame through `Uniform.set`/`apply`.

**Net assessment (the key uncertainty):** GPU offload removes 14.89M fma per skin pass — amortized to ~3.72M/frame at SkinCache distance interval 4 — but permanently adds ~6 MB/frame of upload and per-chain emission work at close range. The trade is favorable only when skinning runs every frame (close range) and unfavorable as distance amortization increases. **This makes the live measurement (Section 5) a prerequisite, not a formality.**

**Gate-B conclusion: reaffirmed on corrected grounds** — GPU skinning is a feasible, controlled renderer extension (custom ShaderInstance + custom VertexFormat + per-entity uniform write before the existing inline endBatch; no persistent VBO, no MultiBufferSource bypass), but must not be implemented before live recorder evidence quantifies the skinning-vs-emission-vs-upload split.

---

## 9. Future GPU Entry Criteria (engineering decision gates — labels, not measured facts)

The GPU phase may enter planning only when live `WD_G1_PERF_WINDOW` artifacts (committed to the repository) show:

1. **Single-entity close-range baseline:** `skinning` p50 > emission p50 is *not* assumed — record the actual split for 1 dragon at interval-1 distance across a valid window.
2. **Multi-entity scaling:** 4 dragons, valid window, per-frame `total` and `frame` quantiles.
3. **Skin-pass frequency:** confirm from consecutive-frame `skinning` samples (including zeros from cache reuse) that the effective skin-passes/frame matches the distance-interval model.
4. **Render-thread headroom:** `frame` quantiles vs. total time — determine whether emission or upload dominates the render thread.
5. **Gate thresholds (engineering decisions, not measurements):** GPU phase proceeds only if measured CPU skinning share (weighted by actual pass frequency) is the dominant remaining per-frame cost AND the projected +~6 MB/frame upload increase is acceptable at the target entity count.

All five are decision gates to be evaluated against live artifacts; none is currently satisfiable from repository evidence.

---

## 10. Test / Build Verification

| Check | Result |
|---|---|
| Full test suite (`./gradlew test`) | **1,623 tests, 0 failures, 0 errors, 19 skipped** |
| `compileJava` / `./gradlew build` | **BUILD SUCCESSFUL** (exit 0) |
| `git diff --check` | **exit 0** — clean; CRLF autocrlf warnings only (pre-existing, unrelated files) |
| Minecraft launch | Not performed (per mission constraints) |
| Test alterations to pass | None |
| Production behavior changes | None |

---

## 11. Changed Files (this audit)

| File | Change |
|---|---|
| `docs/WardenDragon/POST_PHASE_C_RUNTIME_EVIDENCE_AUDIT.md` | **New** — this report (the only persistent change) |
| `build/audit_reconcile.py` | Created for the independent reconciliation (Section 4), executed, **deleted** |

Zero production-code changes. Zero test changes. No gameplay, combat, animation, bone, mesh-geometry, batching, or renderer changes. All 335 pre-existing dirty entries preserved untouched.

---

## 12. Final Verdict

**VERDICT B — Phase C is statically sound but requires live runtime evidence before the GPU phase.**

Rationale: the dedup contract verifies in full (Section 3), the static accounting reproduces exactly from independent recomputation (Section 4), the instrumentation is ready and correct (Section 5), and no visual-parity risk survives analysis (Section 6). However, no quantified live runtime artifact (`WD_G1_PERF_WINDOW`, valid window) exists in the repository; the developer's low-FPS screenshot is informal corroboration of the static boundary analysis (Section 7) but does not quantify the skinning/emission/upload split. The GPU gate (Sections 8–9) is feasible on corrected mechanisms but genuinely measurement-dependent.

**Final safety-rule check (per mission Section 12):**
1. Dedup correct? **Yes** — all 14 contract claims pass.
2. Static accounting correct? **Yes** — every number independently reproduced.
3. Instrumentation ready? **Yes** — recorder + reload log + drift checks are correct and launch-ready.
4. GPU genuinely the next ceiling? **Qualified** — only if live evidence shows skinning (weighted by pass frequency) dominates over emission/upload, which the corrected analysis (Section 8) makes uncertain.
5. Anything else obvious to change before live profiling? **No.**

**STOP. No further optimization work before the live measurement.**

**GPU-phase authorization status:** planning discussions permitted against Section 9's entry criteria; implementation blocked pending quantified live `WD_G1_PERF_WINDOW` evidence committed to the repository.
