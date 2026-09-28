# PHASE 2.13 — Three.js Primordial Trident Designer — Report

Date: 2026-09-11
Branch: `checkpoint/elemental-monster-phase` (no commits made; safety rules honored)
Tool location: `tools/primordial-trident-designer/`
Status: **COMPLETE — designer, procedural generator, GeckoLib exporter, validation and 31 tests all green; first candidate model exported; production asset untouched.**

---

## 1. Current model audit [VERIFIED]

Audited `src/main/resources/assets/duality_trident/geo/entity/primordial_trident.geo.json` (read-only):

- 11 bones, 1189 vertices, 2024 triangles, texture 512×512.
- Geometry rides **`poly_mesh` only** — no `cubes` anywhere (the custom factory for namespace `duality_trident` throws on cubes).
- No rest `rotation` on any bone (factory throws on those too).
- Positions are Bedrock 16ths, emitted in **model space** (world-emitted, not bone-local).
- `poly_mesh` arrays are **flat** (`positions`/`normals`/`uvs` as number arrays; Gson `getAsDouble` per element — nested arrays throw), `polys` = one entry per triangle of `[posIdx, normIdx, uvIdx]`, `normalized_uvs: false`, UVs in texels.
- Silhouette measurements: shaft Y 0.88–18.32 (X ±1.06); core Y 19.79–22.29 (X ±1.36); head blade X ±1.86; prong arms X 0.66–3.09, Y 19.7–24.1; tips reach X ±3.59, crown top Y 28.8; total X spread ±3.59.

The "thrown trident reads as a long staff" problem is a silhouette/proportions problem: the production prong spread (±3.59 including tips) is modest relative to the ~29-unit shaft, and the prong tips barely clear the head cluster.

## 2. Current bone hierarchy [VERIFIED]

```
ROOT ─┬─ SHAFT ─── POMMEL
      └─ CORE ─┬─ HEAD
               ├─ PRONG_L ── PRONG_L_TIP
               ├─ PRONG_C ── PRONG_C_TIP
               └─ PRONG_R ── PRONG_R_TIP
```

Pivots (production): ROOT [0,9.6,0], SHAFT [0,18.08,0], POMMEL [0,0.832,0], CORE [0,21.04,0], HEAD [0,19.6,0], PRONG_L/R [∓0.928,19.808,0], PRONG_L/R_TIP [∓2.58,23.62,0], PRONG_C [0,22.66,0], PRONG_C_TIP [0,26.04,0].

All 11 animation clips in `primordial_trident.animation.json` animate all 11 bones by name. Active triggers in code: DETACH/IMPACT/RETURN + SPIN loop; REASSEMBLE/COMMAND/ATTACK_* are present but unused in code [VERIFIED from registry/render-path reads].

**Bone names, parents, and pivot semantics are preserved exactly by the designer.**

## 3. Current GeckoLib format [VERIFIED]

GeckoLib 4.8.4, Bedrock 1.12.0 geo format. The production model is loaded through a **custom recursion** (`TridentGeoModelFactory`, registered via `BakedModelFactory.getForNamespace("duality_trident")`) which:

- converts each `poly_mesh` triangle into degenerate GeoCubes (`TridentMeshQuads.toDegenerateCubes`) — this is why triangles, not quads, are the atomic unit;
- applies the loader X mirror: `internal = (-x/16, y/16, z/16)`, and pivot conversion `updatePivot(-x, y, z)`.

**Empirical winding contract, measured from the production asset itself** (this is the key format fact of the phase): simulating the loader's X mirror over the production `polys`, the emitted triangle order agrees with the stored normals 1401/2024 (the 623 disagreements are smooth/shared normals; production does not use one-normal-per-tri everywhere), while in raw file space the order disagrees 2017/2024. I.e. **the file stores winding and normals in internal (post-mirror) orientation.**

## 4. Designer architecture [VERIFIED]

```
tools/primordial-trident-designer/
  package.json / tsconfig.json / vite.config.ts (port 5183) / index.html
  src/config/TridentDesignConfig.ts   — ONE source of truth (params + defaults + UI spec)
  src/model/DesignModel.ts            — neutral representation (not Three.js, not GeckoLib)
  src/model/TridentGenerator.ts       — procedural geometry + derived bone pivots
  src/model/Validation.ts             — 3-level validation (config/model/geo.json)
  src/export/GeckoLibExporter.ts      — DesignModel -> Bedrock 1.12.0 poly_mesh geo.json
  src/aspects/AspectPreviews.ts       — neutral + 9 aspect material previews
  src/presets/Presets.ts              — starter presets, merge/duplicate, localStorage
  src/viewport/DesignViews.ts         — HELD / THROWN / INVENTORY camera presets
  src/viewport/SceneContent.ts        — Three.js scene build (1 mesh per bone)
  src/main.ts                         — DesignerApp (UI wiring, regeneration loop)
  tests/designer.spec.ts              — 31 vitest tests
  output/                             — golden + candidate exports (never production)
```

The neutral `DesignModel` is the architectural hinge: the Three.js viewport and the GeckoLib exporter are both *views* over it, so neither dependency leaks into the other. Regeneration flow: config → `generateTrident` → validate all three levels → rebuild scene; camera/material/debug toggles never regenerate geometry.

TypeScript strict mode (`noUncheckedIndexedAccess`); `npx tsc --noEmit` is clean.

## 5. Procedural geometry architecture [VERIFIED]

All geometry is hand-authored low-poly built from a small `MeshBuilder` (vertex/tri/quadIdx/quad):

- **SHAFT**: tapered octagonal prism (side count configurable), top cap, raised ornament band near the grip.
- **POMMEL**: low-poly sphere (4 rings × 10 sectors).
- **CORE**: faceted octagonal block with top cap (reads between the prong roots).
- **HEAD**: rhombus cross-section blade (wide X, thin Z) in three rings + apex pyramid + rear fin sweep.
- **PRONG_L/R**: three tapered box segments rotated outward by `prongSplay` about the root, via `prongTransform` (prong-local coords → model space).
- **PRONG_*_TIP**: 4-sided spike pyramids; PRONG_C_TIP is the RETURN/REASSEMBLE anchor.

Positions are emitted in **model space** exactly like the locked Phase 1 mesh — the format contract both the exporter and the mod's `TridentMeshQuads` rely on. The generator is fully deterministic (no randomness; verified by test).

## 6. Parameter system [VERIFIED]

`TridentDesignConfig` is the single source of truth: 20 parameters across 6 groups (shaft 4, pommel 1, core 2, head 4, prongs 7, ornament 2). The UI panel is *generated* from the `PARAMETERS` table; validation bounds come from the same table; presets serialize the config object. No dimension exists anywhere else.

**Defaults are measured from the production model** (documented inline against the audit table), so preset "A — Reference" reproduces reference proportions: shaftLength 17.4 (prod 17.44), shaftRadius 1.05 (prod 1.06), pommelRadius 1.4, coreSize 1.25 (prod 1.25), coreWidth 1.36 (prod 1.36), headLength 9.0, headWidth 1.86 (prod 1.86), prongSpread 1.85, prongSplay 16°, tipLength 3.0.

## 7. Aspect preview system [VERIFIED]

`NEUTRAL_PREVIEW` + 9 aspect previews with accent colors copied exactly from `TridentAspectRegistry` (water 0x3FD8FF, fire 0xFF6A2A, earth 0xA0784A, lightning 0xF3E14A, ice 0xA8E6FF, nature 0x5ACB54, light 0xFFF2B0, darkness 0x6A4A9C, wind 0xB8E8E0) plus per-aspect emissive strengths. **Viewport materials only** — no gameplay, texture, or registry code touched. Test asserts the exact color values.

## 8. Bone system [VERIFIED]

The generator emits exactly the 11 production bones with exact names and parents (ROOT and PRONG_C are control bones with no geometry, matching production semantics where the center spike geometry lives on HEAD/PRONG_C_TIP). Pivots are *derived from config* so they track the shape as parameters move, and the derivation rules reproduce the audited production anchors:

| Bone | Production pivot | Default-config pivot |
|---|---|---|
| ROOT | [0, 9.60, 0] | [0, 9.61, 0] |
| SHAFT | [0, 18.08, 0] | [0, 18.02, 0] |
| POMMEL | [0, 0.83, 0] | [0, 0.84, 0] |
| CORE | [0, 21.04, 0] | [0, 20.05, 0] |
| HEAD | [0, 19.60, 0] | [0, 19.42, 0] |
| PRONG_L/R | [∓0.93, 19.81, 0] | [∓0.93, 19.67, 0] |
| PRONG_L/R_TIP | [∓2.58, 23.62, 0] | [∓2.17, 23.51, 0] |
| PRONG_C | [0, 22.66, 0] | [0, 21.30, 0] |
| PRONG_C_TIP | [0, 26.04, 0] | [0, 24.90, 0] |

All parents match production exactly. Because names/hierarchy/pivot semantics are preserved, the existing 11-clip animation set applies without modification [VERIFIED structurally; in-game animation feel is [INFERRED] — pivots differ by ≤1.4 on the CORE/PRONG_C cluster, within the crown cluster, which moves as a unit in most clips].

## 9. Exporter architecture [VERIFIED]

`exportGeckoLib(model, identifier)` → `{ geo, stats }`. Per bone: name, parent (omitted for root), pivot verbatim, and `poly_mesh` when the bone carries geometry. `partToPolyMesh`:

- **positions**: model-space, **X negated once** (lands in the same authored space as the Phase 1 Blender export; the loader negates X again, so the double mirror cancels). `-0` normalized to `0` so JSON round-trips stay stable.
- **normals**: one per triangle (flat shading contract), the designer outward normal verbatim.
- **polys**: triangles of `[posIdx, normIdx, uvIdx]`, order `(a, b, c)` verbatim — the double mirror means designer CCW-outward winding survives unchanged.
- **uvs**: texel coordinates verbatim, `normalized_uvs: false`.

Crucially, this matches the convention *measured from the production asset* (§3): our exported file, run through the identical loader simulation, agrees with its stored normals **212/212 triangles** — a stronger result than production's own 1401/2024 (ours is flat one-normal-per-tri, production has smoothed normals).

No `cubes`, no rest `rotation`, ever — the two things the production factory throws on.

## 10. Export format [VERIFIED]

```json
{
  "format_version": "1.12.0",
  "minecraft:geometry": [{
    "description": {
      "identifier": "geometry.primordial_trident",
      "texture_width": 512, "texture_height": 512,
      "visible_bounds_width": 4, "visible_bounds_height": 4,
      "visible_bounds_offset": [0, 1.5, 0]
    },
    "bones": [ { "name", "parent", "pivot", "poly_mesh": {
      "normalized_uvs": false, "positions": [...], "normals": [...], "uvs": [...],
      "polys": [[[p,n,uv],[p,n,uv],[p,n,uv]], ...] } } ]
  }]
}
```

Exports are downloaded by the browser button to `output/` (the golden/candidate files were also written headlessly for tests). **The production asset is never written by any code path.**

## 11. Generated model statistics [VERIFIED]

| | Production | Candidate (default config) |
|---|---|---|
| Bones | 11 | 11 |
| Bones with mesh | 9 | 9 |
| Vertices | 1189 | 336 |
| Triangles | 2024 | 212 |
| X spread | ±3.59 | ±3.00 |
| Y span | 0.11–28.80 | −0.14–28.45 |
| Z depth | ±1.78 | ±1.33 |

212 triangles is ~10% of the production mesh — a Minecraft weapon budget with room to spare (test enforces < 1200). The silhouette test enforces: outer tips extend beyond the head silhouette (fin included), crown stays within ±4.5 (guards transform bugs — this assertion caught a real one during development), and the crown occupies the top of the model.

## 12. Validation results [VERIFIED]

Three validation levels, all wired into the live UI state badge and the export blocker:

1. `validateConfig` — parameter bounds, zero-length components, prong-fusion (outer prongs would intersect the center), tip-vs-prong width sanity.
2. `validateModel` — exact bone set, exact parent map, cycle detection, single root, index ranges, UV count parity, degenerate triangles.
3. `validateGeoJson` — format_version, texture size, absence of `cubes`/`rotation`, pivot shape, poly_mesh flatness, index bounds, UV texel bounds (≤512), required bones.

Default config and all three starter presets pass all three levels with zero problems. The on-disk candidate file also passes `validateGeoJson` with `[]`.

## 13. Test results [VERIFIED]

- `npx tsc --noEmit`: **clean** (strict mode, `noUncheckedIndexedAccess`).
- `npx vitest run`: **31/31 passed** across 6 suites — config validation (6), procedural generation (7, incl. determinism, triangle budget, silhouette incl. spread bounds), bone hierarchy (2), exporter (8, incl. flat arrays, one-normal-per-tri, the loader-mirror winding simulation, finite positions), golden export (1: structural + full deep-equal against `output/golden.primordial_trident.geo.json`), aspect previews (3), presets (3).
- Dev server smoke check: `vite` on port 5183 serves the app; `/src/main.ts` transforms (200), optimized three.js dep serves (200). Server stopped after the check.
- Java side untouched — no Gradle test run needed for this phase (no production file changed; verified by git status against the session baseline).

Bugs the tests/verification caught and fixed during the phase (all [VERIFIED]):
- exporter originally emitted `(a,c,b)` winding + designer normals — mathematically wrong under the double mirror; fixed by measuring the production asset's actual convention (§3) and matching it.
- `prongTransform` originally treated prong-local y as model-space Y, blowing the prong tips out to ±7.11 (vs production ±3.59); caught by the production comparison, fixed, and a spread-bound test added so it cannot regress silently.
- `-0` values broke the golden deep-equal (JSON round-trip maps `-0`→`0`); exporter now normalizes.

## 14. Design decisions [VERIFIED]

1. **Neutral DesignModel** decouples viewport and exporter — neither Three.js nor GeckoLib types leak across.
2. **poly_mesh, not cubes** — consistent with the existing pipeline; the factory rejects cubes, so the exporter targets the one geometry representation the mod actually consumes. No new geometry pipeline was introduced.
3. **Double-mirror winding** — exporter negates X once (to land in Phase 1 authored space), loader negates again; winding and normals written verbatim, verified against production data rather than derived from first principles (first-principles derivation was tried and was wrong).
4. **Defaults measured from production** — iteration starts from the reference shape, not from arbitrary numbers.
5. **Pivots derived from config, anchored to production values** — animations keep their feel while parameters move.
6. **Cameras only** — HELD/THROWN/INVENTORY presets position the *designer camera*; no Minecraft display transforms are baked into exports.
7. **Aspect previews are materials in the viewport only** — visual, zero gameplay coupling.
8. **Low-poly by design** — the goal is a readable Minecraft weapon silhouette, not a WebGL showcase.

## 15. Known limitations [VERIFIED]

- **UV layout is schematic**: procedural UVs unroll onto fixed strips of the 512×512 sheet; the production texture will not map meaningfully onto the candidate without texture work. The exporter is geometry-correct; texturing is the next phase's problem.
- **No in-game render verification yet** — the winding/format contract is verified against the production asset's own data, not by loading the candidate in the dev client.
- **Pivots differ slightly from production** on the CORE/PRONG_C cluster (≤1.4 units); animation feel is inferred, not observed.
- **No animation preview** in the designer viewport (rig is static; bone markers only).
- The golden test bootstraps the golden file when missing — it guards against regressions, not against a wrong-first-write.
- `visible_bounds_*` values are fixed constants, not derived from the geometry.

## 16. Files changed [VERIFIED]

**Created** (all under `tools/primordial-trident-designer/` unless noted): `package.json`, `tsconfig.json`, `vite.config.ts`, `index.html`, `.gitignore` (node_modules/dist), `src/config/TridentDesignConfig.ts`, `src/model/DesignModel.ts`, `src/model/TridentGenerator.ts`, `src/model/Validation.ts`, `src/export/GeckoLibExporter.ts`, `src/aspects/AspectPreviews.ts`, `src/presets/Presets.ts`, `src/viewport/DesignViews.ts`, `src/viewport/SceneContent.ts`, `src/main.ts`, `tests/designer.spec.ts`, `output/golden.primordial_trident.geo.json`, `output/candidate.primordial_trident.geo.json`, plus this report.

**Modified**: none outside `tools/` and `docs/`. No Java, no resources, no build files touched.

## 17. Git safety [VERIFIED]

- No `git reset`, `clean`, `checkout`, `stash`, `commit`, `push`, or history rewrite was run.
- `git status` at phase end shows exactly the pre-existing dirty work from the session baseline (Warden Dragon, armor, Codex, worldgen, trident gameplay, GameTest WIP) plus the new untracked `tools/primordial-trident-designer/` and `docs/PrimordialTrident/` files. No tracked file was modified by this phase.

## 18. Whether production model was replaced [VERIFIED]

**NO.** `src/main/resources/assets/duality_trident/geo/entity/primordial_trident.geo.json` was read (audit) but never written. The candidate lives at `tools/primordial-trident-designer/output/candidate.primordial_trident.geo.json`. Per the brief, the production model is replaced only after the new design is validated — which requires the in-game review step below.

## 19. Next recommended step [INFERRED]

1. **In-game candidate review (the decision gate):** copy the candidate into a *scratch* resource location (not the production path), load it via the existing `duality_trident` factory in the dev client, and review HELD/THROWN/INVENTORY + DETACH/IMPACT/RETURN/SPIN animations in-game. This is the only unverified link in the chain (loader behavior is matched-by-measurement, not observed).
2. **Silhouette iteration in the designer** (presets B/C already sketch directions): push prong spread/splay and tip extension until the thrown weapon reads unmistakably as a trident — solving the "long staff" complaint via silhouette, per the brief.
3. **UV/texture phase** once the silhouette is locked: author a UV layout + texture for the candidate, then swap the production asset in a single, reviewable change.
