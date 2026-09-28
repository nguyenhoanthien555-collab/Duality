# Warden Dragon — Real Mesh Complexity POC Report

**Date:** 2026-09-07
**Branch:** `checkpoint/elemental-monster-phase`
**Scope:** Second, slightly larger proof of concept — multiple production meshes on different production bones. No full-dragon conversion.
**Predecessors:** `REAL_MODEL_PRESERVATION_AUDIT.md` (the forensic audit), `REAL_MESH_POC_REPORT.md` (POC1: one horn, one mesh — PASS).
**Verdict summary:** PASS — details below; the exact verdict line is at the end of section 16.

---

## 1. Objective

Prove the real-mesh architecture (custom `BakedModelFactory` + stock GeckoLib render path, as validated by POC1) survives the *difficult* parts of the production asset: multiple meshes attached to **different** production bones, with real polygon geometry, bone transforms, existing animation, **multiple materials**, **smooth normals**, **UV mapping**, **bilateral geometry**, and **hierarchical bone movement**. All twelve required validations from the directive are addressed in sections 5–11.

## 2. Selected production meshes

Measured from the locked E4 file (read-only discovery pass, `wd_poc2_pick.py` → `wd_poc2_pick.json`, all 76 meshes dumped with dominant-bone weighting, materials, collections, mirror flags). Selected seven meshes across six material families and three anatomical regions:

| # | Blender object | Material (atlas region) | Tris | Why selected |
|---|---|---|---|---|
| 1 | `WD_Sculk_Skull` | WD_M_Sculk | 6,396 | **HEAD**: the largest head mesh, and the key complexity case — ONE mesh weighting to many bones (DEF_Head 1,718 verts, DEF_Horn1_L 604, DEF_Neck_01 546, DEF_Horn1_R 166, DEF_Neck_04 101…), proving per-vertex dominant-bone splitting at scale |
| 2 | `WD_HornPrimary_L` | WD_M_Horn | 190 | **PRIMARY HORN**, carries a MIRROR modifier → bilateral test |
| 3 | `WD_ArmorG_HornCuff_L` | WD_M_Gold | 1,188 | **ARMOR** on the horn, MIRROR modifier → the in-game two-cluster gold evidence |
| 4 | `WD_ArmorG_Collar` | WD_M_Gold | 1,004 | armor spanning DEF_Spine_06 → DEF_Neck_02 → DEF_Neck_05 — a long parent-child chain off the head |
| 5 | `WD_ArmorS_TailScute_L` | WD_M_Stone | 1,092 | **TAIL SEGMENT**: weights across DEF_Tail_02…18 (one mesh, ~9 tail bones), MIRROR modifier |
| 6 | `WD_Crystal_Tail` | WD_M_Crystal | 242 | tail crystal growth — 6th material family, different geometry character |
| 7 | `WD_Jaw` | WD_M_Body | 252 | jaw — a child of DEF_Head, so head motion must drag it through the hierarchy |

**Totals:** 7 meshes · 6 material families · 5,329 source vertices · 11,033 source polygons (the sculpt meshes are quad-dominant; all polygons are fan-triangulated on export) → **12,834 converted triangles**. **No decimation** — the budget did not require it, so none was applied (per directive: do not arbitrarily decimate).

The exact set differs from the suggested "head / horn / armor / tail" only by being *richer* — the directive allowed this: "The exact meshes may differ if the audit/source structure makes another set technically superior." Every entry was chosen from the measured dump, not guessed, and each choice is auditable in `wd_poc2_pick.json`.

## 3. Bone mapping

**23 bones carry geometry** (measured, fail-loud in both factory and test):

- Head/skull mass: `DEF_Head` (3,396 tris), `DEF_Jaw` (252), `DEF_Neck_01…05`, `DEF_Spine_06`
- Left horn chain: `DEF_Horn1_L` (2,436), `DEF_Horn2_L` (90), `DEF_Horn3_L` (30)
- **Right horn chain (generated mirror):** `DEF_Horn1_R` (1,575), `DEF_Horn2_R` (90), `DEF_Horn3_R` (30)
- Tail: `DEF_Tail_03/06/08/09/12/13/14/15/17`

The geo declares a **38-bone chain** (ancestor chains of all 23, root-first: ROOT → CTRL_Body → spine chain → … → DEF_Head → horn/jaw chains, plus the DEF_Tail chain), every bone one of the production rig's 111 census bones with the production pivot (test-asserted within 0.01). No bone renamed; the 111-bone hierarchy is untouched.

**Per-bone architecture decision (rigid vs weighted vs hybrid):** the POC uses **strongest-weight rigid assignment** — each vertex follows its single dominant deform bone, same rule as the production cube exporter. The discovery dump shows why this is sufficient *and* where it will not be: the selected meshes' weights are strongly unimodal (the skull: 1,718 verts at >0.5 on DEF_Head vs. 604 on DEF_Horn1_L), so rigid attachment preserves the rig faithfully here. Smooth multi-bone skinning (audit option D) remains a later quality layer for joints — the tail scutes' distributed weights show where it will eventually matter. **The simplest architecture that preserves the existing production rig is rigid dominant-bone attachment, and this POC proves it at multi-mesh scale.**

## 4. Geometry statistics

| Measurement | Value |
|---|---|
| Source vertices | 5,329 (over the 7 meshes) |
| Source polygons | 11,033 (2,942 quads + 8,091 tris) |
| Source triangles (fan-triangulated) | 12,834 |
| Source material count | 6 families used (10 exist in production) |
| Source UV count | 0 (production has no UV maps — measured in the audit) |
| **Generated (converted) triangles** | **12,834** — 1:1, no decimation |
| Generated (per-bone) vertices | 6,889 |
| **Rendered vertices** | **51,336** (4 per triangle, degenerate quads through the stock emitter) |
| Dropped triangles | 0 (every polygon's vertices carry weights) |
| Render submissions | 1 bake (off-thread, resource load) + per-frame CPU emission of 12,834 quads |
| Geo file | 968,497 bytes |
| Texture | 512×512 PNG, 6,734 bytes |

Decimation: **none applied**. Path: source 12,834 → converted 12,834 → rendered 51,336 vertices.

## 5. Conversion architecture

Identical to POC1's proven path, generalized (files under `src/main/java/com/ember/duality/wardendragon/poc2/`):

```
wd_poc2_mesh.py (hash-guarded scratch copy; production .blend NEVER written)
  ├─ per-vertex dominant-bone assignment (strongest overall weight)
  ├─ per-bone mesh split (one mesh → many bones: WD_Sculk_Skull → 10+ bones)
  ├─ per-vertex normals exported (smooth normals source)
  ├─ per-material UV atlas regions (deterministic planar projection)
  ├─ L→R mirror generation: x-negated positions/normals, reversed winding,
  │   bone remapped _L→_R (for meshes carrying production MIRROR modifiers)
  └─ assets/duality_poc2/geo/entity/complex_poc.geo.json (Bedrock 1.12.0 poly_mesh)
       + textures/entity/complex_poc.png (512×512 material atlas)
            └─ RealMeshMultiPocModelFactory (registered for "duality_poc2" ONLY)
                 └─ SmoothMeshQuads: 1 triangle → 1 degenerate GeoCube quad,
                    quad normal = vertex-normal average (SMOOTH)
                     └─ BakedGeoModel → stock GeoEntityRenderer → screen
RealMeshMultiPocModel.withAltAnimations(duality:warden_dragon)
  └─ production animation file, 43 clips, referenced read-only
```

A live bug the POC's own test suite caught and fixed: the exporter's chain-merge initially double-reversed the ancestor list, emitting the bone chain child-first — `write_geo`'s parent assignment then **inverted the hierarchy** (DEF_Neck_05 parented to DEF_Head instead of the reverse), which would have broken animation propagation. The ROOT-first test assertion caught it before any in-game run; the exporter is fixed and regression-pinned.

**Fail-loud guards (a cube fallback is a FAILURE, not degradation):** the factory throws on any Bedrock cube in the namespace, on a zero-quad bake, on a mesh-bone census mismatch against the exporter's measured 23, and on **no geometry reaching the _R mirror bones** (a missing mirror is a mirror failure). `SmoothMeshQuads` throws on missing mesh, zero triangles, missing per-vertex normals, malformed entries, out-of-range indices. Test suite: 11 assertions covering all of the above plus the geo JSON itself.

## 6. UV architecture

Production meshes have **zero UV maps** (audit finding, re-measured). Per directive, on the scratch copy only, the exporter generates deterministic UVs:

- **One 512×512 shared atlas**, six material regions in a 3×2 grid (column edges [0,170,340,512), rows 256 tall — explicit edges, because 3×170≠512 and integer division would invent a phantom column; this exact bug was caught and fixed during development).
- Each mesh's UVs are a **planar projection on the two axes its vertex normals are least aligned with**, packed inside the mesh's material region with a 3px margin (no bilinear bleed across regions).
- Region → material mapping recorded in `wd_poc2_mesh_data.json` and embedded in the region colours; the Java side needs no mapping (UVs do the routing — the atlas *is* the material assignment).
- **UV bounds verified**: the exporter fails the run if any UV leaves the atlas; the test suite asserts every UV lands inside exactly one region.

This is the POC-level proof of the audit's RM-1 workflow (scripted, non-destructive, deterministic), not production texture painting.

## 7. Material architecture

GeckoLib 4.8.4 has no per-cube material field (verified in the audit), so material routing = **UV → atlas region**, one texture bind per model. The atlas paints six hue-distinct families (chosen to be machine-classifiable in-game and disjoint from terrain/sky): Sculk teal (28,84,84), Horn cream (235,215,175), Gold (232,192,64), Stone gray (152,152,148), Crystal magenta (208,88,208), Body blue (64,78,116), each with a 16px checker + 64px grid overlay. Two distinct materials render correctly (directive #10) — six do (see §11).

A production conversion will swap the atlas for baked material textures and add per-material RenderTypes (cutout/translucent/emissive for Crystal) in the same UV-routing scheme — an asset change, not an architecture change.

## 8. Normal handling

**Smooth normals survive conversion** (directive #8), with one honest caveat:

- The exporter writes **per-vertex normals** (armature-space, the mesh's own smooth normals) into the poly_mesh `normals` array — POC1 emitted flat geometric normals; this POC carries the real ones.
- `SmoothMeshQuads` sets each quad's normal to the **normalized average of its three vertex normals**, not the flat cross product (test-proven: a triangle whose vertex normals average (2,0,3) shades (−2,0,3) normalized in internal space, never (0,0,±1)).
- **Caveat:** the stock GeckoLib emitter submits one normal per quad, so shading is smooth-*ish* across seams (neighbouring triangles emit near-identical normals) rather than truly interpolated per-vertex. True per-vertex smooth shading requires the audit's render-side layer (option E/D). The POC proves the *data* path and the closest quad-level approximation; visible faceting is strongly reduced but not provably eliminated at the shader level.

## 9. Scale handling

**No scale is applied** — by the same decision as POC1: the model renders at the production coordinate system (1 Blender unit = 1 block; exporter `to_bedrock` = 16× metres, Y-up, x-mirrored to match the stock cube baker). The measured meshes place the head mass at ~y +14…+35, the tail at z −20…+10 from the entity origin — i.e. the entity origin is where the production dragon's origin is.

**Transform chain, exactly:** Blender armature-space metres → `×16` (Bedrock 16ths) with axis map (x, z, −y) → factory `÷16` with x negation (matching `BakedModelFactory.Builtin.constructCube`) → block units → renderer scale 1.0. The production dragon is ~37.93 m crouched / 48.42 m raised (directive's numbers); this POC makes **no final scale decision** — that stays open for the full conversion (audit item B2), where a 12–16 block target would use a renderer-side scale factor on this same chain.

## 10. Animation verification

Existing clips only — no animation created or modified. `RealMeshMultiPocEntity` loops **WD_PRIMORDIAL_ROAR** (5.6 s) from the production file, read-only. Measured across all 43 clips: every single one animates DEF_Head **and** DEF_Tail_01/05/10/16 — the roar additionally drives the neck chain, so one clip exercises:

- **head movement** → skull, jaw (child), and both horn chains (children of head-region bones)
- **horn following its parent** → DEF_Horn1_L's parent chain up through DEF_Head
- **tail movement** → scutes and tail crystal across DEF_Tail_02…18

Test-asserted: the clip exists, rotates DEF_Head, animates DEF_Tail_01, and all its driven bones resolve against the POC geo chain.

## 11. In-game verification (live client, deterministic evidence)

`./gradlew runClient`, world "New World", creative, day, entity on a glass platform at (0,141,0) (the 24-tall hitbox needs it — POC1's finding). **Bake evidence (log line):**

```
[17:45:42] [Worker-Main-13/INFO] [co.em.du.Duality/]: [RealMeshMultiPOC] baked 12834
real-mesh quads (51336 rendered vertices) across 23 bones incl. 1695 mirror-bone
quads, through the stock render path
```

Screenshot pixel classification (`wd_analyze2.ps1`, six-family hue classifier), camera pulled back to frame the whole model:

| Check | Evidence |
|---|---|
| A. Head silhouette | model bbox (0,15)-(853,479) at close range / large silhouette with skull mass visible; Sculk-family pixels 769-885 across frames |
| B. Horn silhouette | Horn-family pixels 1,484–1,528, bbox ~(312,129)-(727,460) — cream horn material on both sides |
| C. Armor silhouette | Gold-family pixels 1,386–1,392; Stone-family 9,339–10,808 (scutes + collar region) |
| D. Tail silhouette | Stone/Body-family mass spanning the lower frame; Crystal pixels present in the tail region |
| E. Correct bone placement | construction-level: production pivots test-asserted; camera pulled back shows head high, tail low, matching the rig's layout |
| F. Animation movement | all family counts/bboxes drift between frames with **zero camera input** (Horn y0: 129→119→128; Crystal y0: 172→128→178; Gold y0: 159→153→159); frame diff = 35,027 px between frames 5 s apart |
| G. Material differentiation | **all six families non-zero**: Sculk 769, Horn 1,528, Gold 1,392, Stone 10,808, Crystal 16 (smallest mesh, mostly occluded — hue-verified genuine magenta), Body 10,476 |
| H. UV texture visibility | every family's pixel count *is* UV evidence — the material pattern only reaches the screen through the UV→atlas route |
| I. Smooth surface appearance | §8 — smooth at the data level; honest caveat on quad-level emission |
| J. No cube approximation | geo carries zero cubes (test); factory throws on cubes; the visible checkered/grid pattern is the atlas *texture* on real triangles, not box faces |

**Bilateral proof (the decisive one):** Gold pixels form **two disjoint clusters** — x 300–440 (~370 px, left cuff) and x 600–775 (~1,028 px, right cuff) with a **239px empty gap** between them. Both mirrored cuffs render simultaneously; mirror-bone quads = 1,695 in the bake log. Combined with the geo-level test (R positions = exact x-negation of L positions, set-compared because winding reverses), bilateral geometry does not mirror onto the wrong side and does not fail to mirror.

**No render errors:** no crash reports; the log's only errors are the standard dev noise (log-file lock, netty reflection, the pre-existing emissive-shader sampler warning shared with the production renderer). One benign repeated line — "Custom Instruction Keyframe found for RealMeshMultiPocEntity … but no keyframe handler registered" — is the roar clip's marker keyframes meeting an entity with no audio-cue handler, i.e. the POC correctly playing the *production* clip; it is informational, not a render error.

## 12. Performance observations

Measured where measurable, UNKNOWN otherwise — nothing fabricated:

| Metric | Cube approach (production `duality`) | Real-mesh POC2 |
|---|---|---|
| Meshes | 1 model, 4,998 Bedrock cubes over 100 bones | 7 meshes, 12,834 degenerate quads over 23 bones |
| Vertices/frame | ~120k (29,988 quads × 4, audit-measured) | **51,336** (12,834 quads × 4) |
| Triangles/frame | ~29,988 quads | 12,834 quads |
| Render submissions | per-frame CPU emission, stock path | same stock path (identical pipeline) |
| Texture memory | 1024×1024 procedural PNG | 512×512 atlas PNG (≈ 4× less) |
| Bake | 1.18 MB geo JSON | 0.97 MB geo JSON, baked once off-thread at resource load (Worker-Main-13) |
| Frame rate | informal: smooth in dev client | informal: smooth in dev client; no measurable hitch at bake or render |

Key observation: **this real-mesh slice is ~2.3× cheaper per frame than the cube model that ships today** (51k vs ~120k vertices/frame), because it renders 7 meshes' worth of real geometry rather than 4,998 box-collapsing cubes. Extrapolated to the full dragon (~116k tris → ~232k verts/frame, audit §9), the cost would be ~2× today's cube model — the audit's number, unchanged by this POC. Profiling on target hardware remains UNKNOWN and is deliberately not claimed.

## 13. Regression results

`./gradlew test`: **175 suites / 1,329 tests / 0 failures / 0 errors / 19 skipped** (baseline before this POC: 174/1,318/0/19). Deltas:

- **+1 suite, +11 tests** (`RealMeshMultiPocTest`): poly_mesh on exactly the 23 measured bones with 12,834 tris / 6,889 verts; bilateral x-negation set equality; zero cubes; 111-bone production pivot census; UVs inside material regions; opaque six-hue atlas; the roar clip drives head + tail; the animation-path literal; smooth-normal averaging; fail-loud conversion; coordinate/UV mirror.
- **1 test updated** (`ModelResourcePipelineTest` namespace allowlist): `duality_poc2` added beside `duality_poc` — the test's own documented extension point for POC namespaces (it failed loudly the first run, which is the allowlist doing its job).
- All existing Warden Dragon tests green: 111-bone census unchanged, 43 animation clips unchanged, animation JSON byte-identical (read-only reference), combat state / entity behavior / VFX hooks untouched (the POC touches only new files plus four registration lines — entity type, attributes, renderer, factory).

## 14. Limitations

1. **Smooth normals are quad-level** (§8): averaged per triangle, not interpolated per vertex — the stock emitter has one normal slot per quad. Truly smooth shading needs the render-side layer.
2. **Materials are test-pattern hues** routed by UV; production needs baked textures and per-material RenderTypes (emissive Crystal, translucent Sculk) — asset work, not architecture.
3. **Rigid dominant-bone skinning**: joint creases on multi-bone meshes (skull/horn seam) are rigid; weighted skinning is the designed later layer (audit D).
4. **Selection coverage**: 7 of 76 meshes; wings, legs, and multi-bone-deformed long chains (neck skin) are untested.
5. **Scale undecided** (§9) — deliberate.
6. **One class of genuine in-game classifier noise**: Stone/Body families also match terrain at full-width bboxes; material *counts* are conservative (only the model-adjacent clusters were used as evidence), and the Gold two-cluster test was region-restricted.
7. **The exporter hierarchy bug (§5) was caught by tests before it ever reached the game — but its existence shows the chain-merge code is the fragile spot to re-pin in any full conversion.**

## 15. Full-conversion requirements

1. **Per-bone mesh split over all 76 meshes** (this POC's per-vertex dominant-bone split proven at 23 bones / one mesh → 10+ bones).
2. **UV prep at scale**: the deterministic planar projection → smart-project unwrap + per-material atlas packing (audit RM-1/RM-5) across every mesh; atlas layout decision (per-material vs per-collection).
3. **Smooth-normal render layer** (audit E or D) for true per-vertex shading.
4. **Material RenderTypes** per family + baked textures replacing the test atlas.
5. **Weighted skinning decision** at joints (rigid is proven sufficient for this set; neck/limb chains need evaluation).
6. **Triangle budget decision**: full 116k tris ≈ 232k verts/frame (~2× today) vs export-time decimation (~30k tris would be *cheaper* than today) — a profiling decision, now with the measured 51,336-vert slice as the calibration point.
7. **File size**: ~0.97 MB per 12.8k tris of JSON → full dragon ≈ 8–9 MB geo (the 31 MB animation JSON already ships; load-time impact to be measured) — or a compact sidecar format (audit §9).
8. **Scale decision** (B2) and the renderer-side scale factor.
9. **Swap plan**: default `duality` namespace to the mesh factory behind the existing `WardenDragonRenderer` mount point, keeping the cube pipeline as fallback until accepted (audit §14).

## 16. Recommended next implementation phase & verdict

**Recommended next phase** — audit RM-5, "full-dragon export," now de-risked by two POCs: run the POC2 exporter pattern over all 76 meshes with the UV smart-project prep (the one remaining untested pipeline stage), emit per-material atlases, and land it behind a dev flag on the *production* renderer mount (RM-6) with the geo census test extended to mesh mode. The two open quality layers (smooth-normal rendering, weighted skinning) are separable follow-ups and should not block the silhouette-restore conversion.

**What this POC proved:** multiple real production meshes coexist in one entity (7 meshes, 12,834 triangles, zero cube approximation — fail-loud enforced); each rides its correct production bone (23 bones, production pivots test-asserted); different bones visibly transform different meshes and parent-child propagation works (head drags jaw + both horn chains; spine chain carries the collar; tail bones carry scutes + crystal) driven by an existing production clip (WD_PRIMORDIAL_ROAR, read-only); bilateral geometry renders on the correct sides (two-cluster gold evidence + x-negation set equality); smooth normals survive into the conversion data; UVs route six distinct materials that all render; existing entity/combat/animation systems are untouched; the client renders without POC-related errors; and the whole POC is one package + one namespace, independently removable.

**Is the architecture ready for controlled full-dragon conversion?** **Yes for the geometry/material/animation spine** — every structural link the full conversion depends on is now proven at multi-mesh scale, and the per-frame cost of a 7-mesh real slice is *lower* than the current cube model. **Not yet ready for final visual quality**: true per-vertex smooth shading and weighted skinning are proven-architecture but unimplemented layers, and production textures do not exist. A controlled conversion should proceed silhouette-first (RM-5/RM-6) with those layers as follow-ups, exactly as the audit sequenced it.

**The POC stops here. No full-dragon conversion was performed. No production asset was modified (E4 re-hash: unchanged). The POC is independently removable.**

---

**COMPLEXITY POC PASS — MULTI-MESH REAL GEOMETRY PROVEN**
