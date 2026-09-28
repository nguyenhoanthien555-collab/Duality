# Warden Dragon — Real Model Preservation: Forensic Audit

**Status:** FORENSIC DISCOVERY ONLY. No code, pipeline, or Blender change was made while producing this document.
**Date:** 2026-09-07
**Scope:** Why the shipped dragon model is a cube approximation instead of the production sculpt, what every viable path to the real mesh looks like, and which one to take.
**Compatibility frame:** Forge 1.20.1-47.4.22, Java 17, GeckoLib 4.8.4 (pinned), no Fabric, no Mixins unless absolutely unavoidable, existing Duality architecture intact.

---

## 1. Executive summary

**CURRENT SYSTEM: WORKS RUNTIME BUT FAILS VISUAL FIDELITY.**

The Warden Dragon loads, animates through all 43 clips, fights, and is regression-tested (173 suites / 1,310 tests green). But the thing the player sees is not the production model. It is a **procedurally generated voxel approximation** — 4,998 axis-aligned boxes on a 1.0 m grid — produced by the export pipeline because the runtime format (Bedrock `.geo.json` as consumed by GeckoLib 4.8.4) only renders **cubes**. Every feature that makes the sculpt the sculpt — 76 poly meshes, 116,118 triangles, curved horns, segmented tail, layered armor relief, Sculk growth, crystalline growth — is destroyed at one specific, nameable stage of the export script (`wd_mc_geo.py`), not by Minecraft, not by GeckoLib's renderer, and not by the entity code.

The decisive forensic findings:

1. **The geometry loss is in the exporter, not the engine.** `wd_mc_geo.py` voxelizes the sculpt (`VOXEL = 1.0` m) and merges occupied voxels into boxes. The production meshes never leave the building. Minecraft's renderer and GeckoLib's renderer can both draw arbitrary triangle soup; the current pipeline simply never gives them any.
2. **`poly_mesh` — the Bedrock format's native arbitrary-mesh field — is parsed but never rendered by every framework we can use.** Verified by decompiling GeckoLib 4.8.4 (the pinned jar): the raw `Bone` record carries `polyMesh`, but no baker or renderer class references it. Verified on GeckoLib's current `main` branch (package renamed `com.geckolib`): `GeometryPolyMesh.java` is documented *"This information isn't used by GeckoLib natively."* Verified on AzureLib (the actively maintained fork, MIT, last pushed 2026-09-02): same three parse-side files, zero bake/render consumers. **There is no off-the-shelf poly-mesh rendering on Forge 1.20.1 in any Bedrock-format framework.**
3. **GeckoLib 4.8.4 is nonetheless fully extensible without mixins.** `BakedModelFactory` is a public, namespaced registry (`FACTORIES` map, `register(namespace, factory)`); a mod can register a custom factory for its own namespace (`duality`) and take over model construction. `GeoCube` is a record of `GeoQuad[]` — arbitrary quads with arbitrary positions and UVs — and `GeoRenderer.renderCube` applies **no size-based scaling** and never culls by face direction, so a quad soup expressed as degenerate "cubes" renders through the completely stock path.
4. **The CPU-cost objection to real meshes is smaller than it looks, because the cube model is already expensive.** The current 4,998 cubes emit ~29,988 quads ≈ **~120k vertices per frame** through GeckoLib's per-frame CPU path, and that runs fine. A decimated real mesh at ~30k triangles (~60k verts/frame) is *cheaper than what ships today*; the full 116k-tri mesh (~232k verts/frame) is ~2× the current cost.
5. **One unavoidable Blender-side task exists in every real-mesh option: UV authoring.** The production file has **zero UV maps on all 76 meshes** (measured, `wd_mc_audit.json`). No textured rendering path can work without UVs. This is a scripted, non-destructive preparation pass (smart-project unwrap + atlas packing on the scratch copy — the same never-save workflow the pipeline already uses), **not** re-authoring.
6. **The 43 exported animation clips and the whole runtime stack survive every recommended option unchanged.** The clips drive bone names; bone names don't change when the mesh fidelity changes.

**Recommendation (preview — full analysis in §12–§13):** Option **I — GeckoLib-for-the-rig + custom-renderer-for-the-mesh** (GREEN), with Option **C — custom `BakedModelFactory` baking `poly_mesh` into the stock render path** (GREEN) as the first implementation step, and Option **D — per-vertex CPU skinning** as a quality upgrade on the same data. All three share one export format and one loader; they are layers of the same architecture, not competitors.

---

## 2. Current pipeline trace — source meshes to output cubes, with evidence

The complete chain, file by file. Nothing in this section is inferred; every number was measured this session from the locked E4 file and the generated assets.

### 2.1 Source (authoritative production asset)

`C:\Users\Hoan Thien\WardenDragon\warden_dragon_phaseE4_animation_polish.blend` — locked, SHA-256 `41c4a596…ec497`, 40,192,979 bytes. Measured via the audit pass (`wd_mc_audit.json`):

| Measurement | Value |
|---|---|
| Meshes | 76 (54 armature-skinned, 40 carry MIRROR modifiers) |
| Triangles / vertices | **116,118 / 60,228** |
| UV maps | **0 (zero, on every mesh)** |
| Shape keys | 0 |
| Rig | `WD_Rig`, **111 bones**, no constraints, XYZ rotation modes |
| Collections | B2_Sculk 16 meshes / 60,298 tris · B2_Armor 20 / 31,184 · A_Blockout 17 / 14,204 · B1_Source 21 / 10,320 · Reference 2 / 112 |
| Materials (by tri count) | WD_M_Sculk 57,674 · WD_M_Stone 26,350 · WD_M_Body 7,776 · WD_M_Gold 5,064 · WD_M_Spike 3,172 · WD_M_Claw 2,416 · WD_M_Crystal 1,532 · WD_M_Horn 1,482 · WD_M_Core 220 · WD_M_Reference 112 |

### 2.2 Transformation code (where the real mesh dies)

`C:\Users\Hoan Thien\WardenDragon\blender\wd_mc_geo.py`, executed headless against a scratch copy (hash-checked, deleted in `finally`, never saved — the locked file is untouched):

1. **`collect_vertices()` (lines 125–166).** Every skinned vertex is read from mesh space (rig at rest ⇒ mesh space = bind pose). Each vertex is assigned to its **single strongest-weight deform bone**; vertices whose best weight is `< 0.25` (`MIN_WEIGHT`, line 135) are **dropped entirely** — 1,187 of 58,675 skinned vertices are silently discarded here. Result: 57,488 vertices labeled with exactly one bone each. *Smooth skinning is already gone at this step — a vertex shared 50/50 between two tail bones becomes a rigid child of one of them.*
2. **`voxelize()` (lines 169–180), grid `VOXEL = 1.0` (line 81).** Per bone, each vertex is snapped to the floor of a **1.0 m cell** and the cell is marked occupied. This is the primary fidelity loss: one vertex anywhere in a cubic meter turns the whole meter into geometry, and everything smaller than a meter — horn curvature, claw taper, armor relief, every bevel — cannot exist. *(A finer 0.25 m grid was measured and rejected: 29,777 boxes over `DEF_*` volumes alone — see §K in the option matrix.)*
3. **`merge_boxes()` (lines 183–224).** Greedy maximal-box merge: seeds the smallest unclaimed cell, grows +x, then +y, then +z as long as the grown rectangle stays fully occupied. Output is the minimum-ish set of **axis-aligned boxes** — the only shape the runtime format renders. Curved, angled, or organic surfaces become staircases of boxes.
4. **Per-bone prune (lines 298–303), cap `MAX_BOXES_PER_BONE = 400` (line 89).** `DEF_Spine_05` (625 boxes) is **deleted outright**, leaving a gap neighbors partially fill — volume loss on top of fidelity loss.
5. **Symmetric fill (lines 322–347).** The E4 skinning is left-sided only, so 11 `_R` bones receive geometry by mirroring their `_L` twin's boxes in x (pivot verified, not negated — the bug fixed earlier this session).
6. **Emission.** Boxes become Bedrock cubes (origin/size in 16ths, Y-up axis map) with **box UVs** computed by a texture-space cursor allocator (`wd_mc_assemble.py`), and `wd_mc_tex.py` paints each cube's cross with a **procedural palette** keyed by body region. The 10 production materials and their colors never reach the texture — the PNG is generated flat color + noise, not baked from Blender.

### 2.3 Output (what Minecraft receives)

`src/main/resources/assets/duality/geo/entity/warden_dragon.geo.json` (1,182,745 bytes): 111 bones, **4,998 cubes over 100 bones**; `.animation.json` (31.3 MB, 43 clips — the full production action set, unharmed); `.png` (1024×1024, procedural). Runtime: `WardenDragonModel` (GeckoLib `DefaultedEntityGeoModel`), `WardenDragonRenderer` (`GeoEntityRenderer`), `WardenDragonEntity` (state machine, marker keyframes with client audio cues). **All of this works** — which is exactly why the failure was hard to see: the chain is green end to end, and the fidelity loss happened before the chain began.

---

## 3. The exact geometry-loss point

There is not one loss point but one **root cause** and four **loss stages**:

**Root cause:** GeckoLib 4.8.4 (and every Bedrock-format framework available on 1.20.1 — see §4) renders **`Cube` records only**. Bedrock geometry's arbitrary-mesh field `poly_mesh` is *parsed* by GeckoLib's raw `Bone` record but *never consumed by the baker or renderer* — decompiled-jar evidence: the only cache/bake/render-side class in the entire jar that mentions `polyMesh` is none; it exists solely in `loading.json.raw.Bone` / `PolyMesh` / `JsonUtil`. The current main branch of GeckoLib states this in source: *"This information isn't used by GeckoLib natively."* Given a cube-only renderer, the exporter had no choice but to approximate.

**Loss stages, in order (all in `wd_mc_geo.py`):**

| # | Stage | What is lost | Magnitude |
|---|---|---|---|
| L1 | `collect_vertices` max-weight assignment | Smooth skinning; 1,187 verts dropped (`MIN_WEIGHT 0.25`) | Small visual, large structural |
| L2 | `voxelize` at `VOXEL = 1.0` m | **All sub-meter geometry: curvature, taper, relief, silhouette** | Primary visual loss |
| L3 | `merge_boxes` greedy axis-aligned merge | Any non-axis-aligned surface; the result can only ever be a staircase | Compounds L2 |
| L4 | `MAX_BOXES_PER_BONE` prune + procedural texture | `DEF_Spine_05` volume; all 10 production materials and their look | Gap + total material loss |

**What is NOT the cause:** the Minecraft entity renderer (it draws whatever quads it is handed — §5); the entity/renderer/model Java classes (they forward geometry verbatim); the animation file (bone-driven, mesh-agnostic); the texture size or atlas math (those were correctness bugs, now fixed, not fidelity limits).

---

## 4. GeckoLib capability analysis (pinned 4.8.4, decompiled)

All statements verified against the deobfuscated pinned jar.

**What GeckoLib 4.8.4 does natively:**
- Parses Bedrock 1.12.0 geometry: `Bone` records with cubes, pivots, rotations, parents — **and** `polyMesh` (`PolyMesh` record: `normalizedUVs, normals, polysUnion, positions, uvs`; `PolysUnion.Type` = `QUAD | TRI`; standard Bedrock JSON keys `positions/normals/uvs/polys/normalized_uvs`). Parsing is complete and correct. Consumption is nil.
- Bakes cubes into `GeoCube(quads: GeoQuad[], pivot, rotation, size, inflate, mirror)`; `GeoQuad(GeoVertex[4], normal: Vector3f, direction: Direction)`; `GeoVertex(position: Vector3f, texU, texV)`. **These cache types are already arbitrary-geometry containers** — a `GeoCube` with 4 hand-built quads at arbitrary positions is a legal object; `size` is descriptive metadata for this path.
- `GeoRenderer.renderCube`: translateToPivotPoint → rotate → translateAway → per-quad normal transform → `createVerticesOfQuad` emission. **No operation scales or validates against `size`**, and **`direction` is never consulted at emission** (no face culling). ⇒ Arbitrary quad soup renders through the unmodified stock path when expressed as degenerate GeoCubes.
- Animation: 111 bones already proven (the current model runs them in-game). Controllers, markers (`CustomInstructionKeyframeHandler` — already used by `WardenDragonEntity` for client audio cues), and per-bone matrices are exposed: `GeoBone` provides position/rotation/scale world-space accessors.
- Renderer extension surface, all public/overridable with **no mixins**: `GeoEntityRenderer.renderRecursively`, `renderCubesOfBone`, `actuallyRender`, `preRender`, `renderFinal`; `DynamicGeoEntityRenderer` exists for per-instance effects.

**The key registry (the no-mixin door):** `BakedModelFactory` is a public interface with a static `FACTORIES` map and `DEFAULT_FACTORY`; `GeckoLibCache.getBakedModel(ResourceLocation)` resolves the factory **by the model's namespace** and calls `constructGeoModel(GeometryTree)`. A mod can call `BakedModelFactory.register("duality", factory)` during setup and **own the construction of every cached model in its own namespace** — receiving the fully parsed `GeometryTree` including the `polyMesh` data GeckoLib itself ignores. This is a supported, documented-by-structure extension point, not a hack: the default factory is just the value registered for everyone else.

**What GeckoLib 4.8.4 cannot do, ever:**
- Render `poly_mesh` natively (no consumer exists).
- Per-cube material assignment (raw `Cube` record has no texture/material field — verified: `inflate, mirror, origin, pivot, rotation, size, uv` only).
- GPU skinning (all vertex emission is CPU-side, per frame).

**Upgrading GeckoLib does not help:** current `main` (package `com.geckolib`) still marks `GeometryPolyMesh` as not used natively, and targets Minecraft versions newer than 1.20.1. The repo is pinned to 4.8.4 for 1.20.1. (See option J.)

---

## 5. Minecraft renderer capability analysis (1.20.1, Forge)

Three separate limits are constantly conflated; separated here because the fix differs for each.

**A. GeckoLib format limits (the only binding constraint today):** the `.geo.json` bake path consumes cubes only; `poly_mesh` dead-ends (§4). *This is a format/framework limit and it is the one causing the failure.*

**B. Minecraft renderer limits (real but not binding):**
- Entity rendering goes through `MultiBufferSource` + `VertexConsumer`: vertices are **emitted on the CPU every frame** (the entity is re-submitted per frame; there is no persistent entity mesh cache in the vanilla pipeline). Cost scales with emitted vertices, not with drawn pixels.
- **No GPU skinning** for entities — vanilla has no skinned-mesh entity path (armor stands etc. are all cubes); skinning, if wanted, is CPU matrix work or shader work you write yourself.
- `RenderType` supports everything the dragon's materials need: textured + translucent (`entityTranslucent`), cutout, and effectively "emissive" via fullbright lightmap manipulation (`entityCutoutNoCull` + light override, or a second fullbright pass — Duality's VFX code already contains fullbright patterns).
- Raw `VertexBuffer` (VBO) rendering — the mechanism chunks use, baked once, transformed on GPU — is available but **outside the entity batch**: using it for an entity means managing render state, glow/outlines, and fog manually. Viable for a single hero boss; awkward as a general path.
- Index format and buffer sizes at 116k tris are comfortably within `BufferBuilder` limits.
- No native glTF loader. OBJ exists **only** in the Forge block/item model system (`OBJLoader` → baked `BakedModel`s); there is no entity-skinning bridge — you would have to extract quads yourself, at which point the OBJ-ness bought nothing (option F).

**C. Current implementation limits (ours, and fully under our control):**
- `WardenDragonModel` uses `DefaultedEntityGeoModel` → stock factory → cubes only. A custom model/factory/renderer removes this limit without touching the entity or animations (§4 registry).
- The exporter stops at voxels (§3). It already reads every skinned vertex and every bone — extending it to emit real per-bone mesh data is additive, not a rewrite.
- The texture generator paints procedurally from a palette; real materials require baked textures, which require UVs (§1 finding 5).

**Conclusion of §4–§5:** the *engine* can display the real model today. The blockers are (1) GeckoLib's dead `poly_mesh` path — bypassable via its own factory registry — and (2) the exporter, which needs a mesh-emitting mode, and (3) UVs, which need a one-time scripted prep pass. Nothing requires touching the entity, combat, or animation code.

---

## 6. Real-mesh options (A–K)

Ground rules: "exportable" (the data can leave Blender in this form) is **not** "renderable" (the chain SOURCE → CONVERSION → LOADING → RENDERING → BONE-TRANSFORM → MATERIAL → ANIMATION is intact end to end). Each option below is assessed on the full chain. Every option assumes the same one-time UV prep (§8).

**A — Native custom Minecraft renderer (no GeckoLib at all).**
Write a vanilla-style `EntityRenderer` + custom mesh format, load meshes, transform per bone, play animations with a hand-rolled animation player. *Chain:* all links become custom code. Throws away GeckoLib's animation system — the 43 clips would need a new player that re-implements Bedrock animation semantics (markers included). **RED** — discards the single largest working asset (the animation stack) for zero fidelity gain over option I.

**B — Custom GeckoLib `GeoModel`/renderer serving custom geometry.**
Subclass the model/renderer and override `renderCubesOfBone`/`actuallyRender` to emit custom quads per bone. Technically the extension surface of option I; as a standalone option it means hand-feeding quads without a `BakedModelFactory`, i.e. loading mesh data ourselves anyway. Feasible, but strictly more plumbing than C or I for the same result. **YELLOW.**

**C — Custom `BakedModelFactory` for the `duality` namespace; bake `poly_mesh` into degenerate `GeoCubes`.**
The exporter emits real Bedrock `poly_mesh` per bone (the format field GeckoLib already parses); our registered factory receives the `GeometryTree`, converts each bone's poly mesh into `GeoQuad[]`-carrying GeoCubes, and the **completely stock renderer** draws them (proven renderable: §4 — no size scaling, no direction culling). Animations, markers, bone hierarchy all stock. Per-frame CPU emission of the real mesh. This is the smallest-code real-mesh path that changes no rendering behavior at all. **GREEN.**

**D — Per-vertex CPU skinning against GeckoLib bone matrices.**
The renderer reads per-vertex weights (≤4 influences, exported from Blender) and applies the animated `GeoBone` matrices per vertex per frame before emission. True production skinning — joint creases, smooth tail deformation, no rigid-assignment artifacts. Highest per-frame CPU (a matrix blend per vertex), but shares C's loader/export format; it is an upgrade layer, not a separate architecture. **GREEN** (as a later layer on I/C).

**E — Custom vertex buffer / RenderType with baked per-bone meshes.**
Bake each bone's mesh once into a cached vertex buffer; per frame, render each buffer under its bone's pose (either via `VertexConsumer` re-emission from a cached array — cheap memcpy-ish — or via raw `VertexBuffer` with GPU-side pose, escaping per-vertex CPU work entirely at the cost of leaving the entity batch: manual glow/fog/state). Best performance ceiling; most renderer code. **GREEN** as the performance hardening layer of I.

**F — OBJ via Forge `OBJLoader`.**
Export OBJ from Blender; load through Forge's model system. *Chain:* LOADING exists (for block/item models), but there is **no per-bone split and no skinning** — OBJ is a single static mesh; making it per-bone means splitting it ourselves, at which point the OBJ format contributed nothing that a purpose-built export (C/I) doesn't do better. OBJ also cannot carry the rig or the clips. **RED** (as the primary path; fine as a *source* format for tooling if ever convenient).

**G — glTF/GLB with an external library.**
glTF is the best skeletal-mesh interchange format (skin joints, weights, materials). No 1.20.1 Forge loader exists; adopting one (e.g., a JVM glTF parser) means writing the whole rendering path anyway (it's a file format, not a renderer), plus a new dependency to vet for license/maintenance. **RED** for 1.20.1 — the right idea, wrong ecosystem; revisit if Duality ever moves to a modern version with a mesh-capable pipeline.

**H — Alternative model framework.**
Surveyed: **AzureLib** (GeckoLib fork, MIT, actively maintained, pushed 2026-09-02) — decompiled/searched: `poly_mesh` appears only in its raw/loading layer (`PolyMesh.java`, `Bone.java`, `JsonUtil.java`), zero bake/render consumers — **same dead end**. EntityModelFeatures / Fresh-Animations-style projects are vanilla-cube-model retextures — category error for a poly mesh. No 1.20.1 Forge framework renders arbitrary meshes. **RED.**

**I — GeckoLib-for-the-rig + custom-renderer-for-the-mesh (hybrid).**
GeckoLib keeps what it is genuinely good at — the 111-bone hierarchy, the 43 clips, the controllers, markers, the state-machine integration — and supplies **animated bone matrices**; a thin custom render layer (mounted inside `GeoEntityRenderer`'s public extension points, or beside it) draws the real per-bone meshes using those matrices. C (bake into stock path), D (skinning), and E (cached buffers) are all implementation strategies *inside* this architecture. **GREEN — recommended.**

**J — Bump/replace GeckoLib.**
Current main: still documents `poly_mesh` as unused natively; targets newer MC versions; the repo is pinned to 4.8.4 for 1.20.1. Migrating frameworks (e.g., to AzureLib) buys no mesh rendering (H) and risks the pinned, working integration. **RED.**

**K — Refine the voxel model (finer grid, no real mesh).**
Stay on the current path; drop the grid to 0.25 m. *Measured:* 29,777 boxes over `DEF_*` volumes alone (vs. 4,998 total today) — file size and bake time explode, and the result is **still a cube approximation**, still failing the acceptance criteria (silhouette, horns, armor relief). Included as the control: it is the only option that requires no new architecture, and it is exactly what the user has rejected. **RED.**

---

## 7. 111-bone compatibility, per option

The rig is 111 bones (ROOT + 110), all XYZ Euler, no constraints; 90 carry skinned geometry today (100 after mirror fill; the 21 CTRL/secondary bones are animation drivers and need no mesh).

| Option | 111 bones | Existing 43 clips | Notes |
|---|---|---|---|
| A | Rebuild | **Lost** — new player needed | Disqualifying |
| B | Yes | Yes | Stock bone walk preserved |
| C | Yes | Yes | Bone names/hierarchy unchanged in geo JSON; `poly_mesh` rides the same `Bone` records |
| D | Yes | Yes | Weights reference the same bone names |
| E | Yes | Yes | Buffers keyed by bone name |
| F | **No** — no rig in OBJ | Lost | Disqualifying |
| G | Yes (glTF joints) | Needs conversion | Format supports it; no loader |
| H | Yes (AzureLib) | Yes | But no mesh rendering — moot |
| I | Yes | Yes | GeckoLib owns the rig end to end |
| J | Yes | Yes (migration risk) | No gain (H) |
| K | Yes | Yes | Current behavior |

The clips animate **bone names**; every GREEN option keeps the geo JSON's bone list byte-identical to today's (the generated `WardenDragonGeoModelTest` bone-census assertions keep passing unchanged).

---

## 8. Material compatibility

Production material families: Body, Stone, Sculk, Gold, Spike, Claw, Crystal, Horn, Core, Reference (10 materials; tri counts in §2.1). Requirements: distinct surface looks, Crystal/Core (and possibly Sculk) emissive/glow.

- **Current system:** all 10 collapse into a procedural palette painted per cube region. Material fidelity = 0 by construction.
- **Options C/I/E/D:** the exporter controls the geo JSON and can emit a **sidecar manifest** (mesh → material → atlas region → flags) that the custom factory/renderer reads alongside the model. Per-material `RenderType` (cutout/translucent) and per-material **baked textures** become possible; emissive via a fullbright second pass per emissive material (existing Duality VFX patterns). Multi-material per bone is fine — quads carry their own UVs and can be grouped per material at bake time.
- **The prerequisite — UVs — is the one unavoidable Blender-side task.** Zero UV maps today (measured). Required work: a **scripted, non-destructive smart-project unwrap + atlas packing** run on the scratch copy inside the existing hash-guarded pipeline (never saving the production file), followed by baking or assigning material textures. This is export preparation, not re-authoring: no modeling, no rigging, no animation change. Every GREEN option needs it; no option avoids it; estimate is a work-session, not a re-sculpt.
- GeckoLib 4.8.4's per-cube material field does not exist (raw `Cube` record verified — §4), so material routing lives in our sidecar, which the custom factory/receiver owns anyway.

---

## 9. Performance analysis (qualitative)

No benchmarks were invented. All ratings are derived from measured triangle/vertex counts and the known per-frame CPU emission behavior of the entity pipeline (§5B).

Baseline fact: **the current 4,998-cube model already emits ~29,988 quads ≈ 120k vertices per frame** through GeckoLib's CPU path and runs acceptably in the live client (verified this session with the user's client open).

| Option | Per-frame CPU vertex work | Rating | Notes |
|---|---|---|---|
| C (full 116k tris) | ~232k verts (58k quads) | **MEDIUM** | ~2× the cost of what already ships |
| C/I with export-time decimation (~30k tris) | ~60k verts | **LOW** | *Cheaper than the current cube model*; visually near-identical at 12–16 block scale (decimation at export is non-destructive — a modifier on the scratch copy — but per user constraint it is **proposed, not applied**) |
| D (skinned) | verts × ≤4 matrix blends + emission | **MEDIUM-HIGH** | Quality ceiling; candidate for a config toggle |
| E (cached buffers, VertexConsumer path) | memcpy-class re-emission | **LOW-MEDIUM** | Removes per-vertex math, keeps batch integration |
| E (raw VBO path) | GPU-side | **LOW** | Best ceiling; manual render-state/glow/fog management |
| A | rebuilds everything | n/a | Disqualified on architecture, not perf |
| K (0.25 m voxels) | 29,777 boxes ⇒ ~180k quads ⇒ **720k verts/frame** | **HIGH** | The "cheap" option is the most expensive one measured |

Also measured-relevant: file sizes — the current geo JSON is 1.18 MB for 4,998 cubes; a quad-soup geo JSON at 116k tris would be large (tens of MB, JSON-verbose), which argues for a **compact binary or sidecar mesh format** in the I architecture (the custom loader can read whatever we emit; it does not have to be JSON). The 31 MB animation JSON already ships, so disk size is not a binding constraint here, but load/bake time is worth watching at full density.

---

## 10. Forge 1.20.1 compatibility

All GREEN options are pure-Java, client-side-render + asset-pipeline work inside the existing mod:
- `BakedModelFactory.register("duality", …)` — public static registry, no mixin, no reflection (§4). Registration timing: during mod construction (GeckoLib resolves factories at first model load on the client).
- `GeoEntityRenderer` overrides — public methods, standard subclassing.
- Custom `RenderType`s / render layers — standard Forge/vanilla API.
- No new dependencies required for C/I/E/D (C needs none at all; E's VBO path is vanilla `VertexBuffer`).
- Zero server-side impact; zero network changes; zero changes to registries other than none.
- License posture: GeckoLib 4.8.4 MIT (verified from the pinned jar's LICENSE); AzureLib MIT (verified) — though H/J are rejected anyway. No copyleft contamination in any recommended path.

---

## 11. Production effort per option

Effort classes: CODE (Java), ASSET (textures/manifests), BLENDER (scripted prep on scratch copies — never re-authoring), EXPORT (pipeline scripts), RUNTIME (risk to working systems), TESTING.

| Option | CODE | ASSET | BLENDER | EXPORT | RUNTIME risk | TESTING |
|---|---|---|---|---|---|---|
| C | Low-Med (factory + conversion) | UV pass + baked textures | UV unwrap script | mesh-mode emitter in `wd_mc_*` | None (additive; stock render path) | extend geo test + visual |
| I (= C + thin render layer) | Medium | same | same | same + sidecar manifest | None (entity/anim untouched) | same + perf smoke |
| D (layer on I) | Medium | same | export weights | extend emitter | None | joint-artifact review |
| E (layer on I) | Medium-High | same | same | same | Glow/fog regressions if VBO path | visual edge cases |
| A | Very High | all of it | all of it | all of it + anim player | Everything | everything |
| F | High | UVs anyway | OBJ export | per-bone splitting tool | Loses anim | everything |
| G | Very High + dependency | glTF textures | glTF export | converter | Dependency vetting | everything |
| H | Migration | — | — | — | Regression across mod | full regression |
| J | Migration | — | — | — | Regression, no gain | full regression |
| K | None | repaint | none | grid param | File size / bake time | recount |

Ordering note: C is a strict prefix of I; D and E are layers on I. The effort table is really one architecture with four milestones.

---

## 12. Decision matrix

Legend: fidelity = "is this the production mesh, not an approximation".

| Option | Real Mesh Fidelity | 111-Bone | Existing Animations | Materials | Forge 1.20.1 | GeckoLib | Difficulty | Performance | Blender Changes | Maintainability | Risk | **Verdict** |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| A native MC renderer | Full | Rebuild | **Lost** | Full | OK | Abandoned | Very High | MEDIUM | UV pass | Low | High | **RED** |
| B custom GeoModel/renderer | Full | Yes | Yes | Full | OK | Extended | Medium | MEDIUM | UV pass | Medium | Medium | **YELLOW** |
| C custom BakedModelFactory + poly_mesh | Full | Yes | Yes | Full | OK | **Registry extension** | **Low-Med** | MEDIUM (LOW if decimated) | UV pass only | **High** | **Low** | **GREEN** |
| D CPU skinning | Full + true weights | Yes | Yes | Full | OK | Extended | Medium | MEDIUM-HIGH | UV pass | High | Medium | **GREEN** (layer) |
| E cached buffers / RenderType | Full | Yes | Yes | Full | OK | Extended | Med-High | **LOW(-MED)** | UV pass | Medium | Medium (glow/fog) | **GREEN** (layer) |
| F OBJ | Full | **No** | **Lost** | Partial | Loader is block/item-shaped | Bypassed | High | MEDIUM | UV pass | Low | High | **RED** |
| G glTF/GLB | Full | Format-yes | Convert | Full (PBR-lite) | **No loader** | Bypassed | Very High | (custom) | UV+export | Low | High (dependency) | **RED** |
| H alt framework (AzureLib etc.) | None gained | Yes | Yes | — | Surveyed: no mesh rendering anywhere | Replaced | Migration | — | — | — | Regression | **RED** |
| I GeckoLib-rig + custom mesh render | Full | Yes | Yes | Full | OK | **Hybrid (intended use)** | Medium | MEDIUM→LOW | UV pass only | **High** | **Low-Med** | **GREEN — #1** |
| J bump GeckoLib | None gained | Yes | Yes | — | Pinned 4.8.4 for 1.20.1; main still lacks poly_mesh | Replaced | Migration | — | — | — | Regression | **RED** |
| K finer voxels | Still cube | Yes | Yes | Procedural | OK | Stock | **None** | **HIGH (measured)** | None | High | File/bake bloat | **RED** |

---

## 13. Ranked recommendations

**#1 BEST — Option I, implemented as C-first:** register a custom `BakedModelFactory` for the `duality` namespace (option C) so the real mesh flows through GeckoLib's **stock** render path with zero renderer code; structure the loader so the render side can later be swapped to cached buffers (E) or per-vertex skinning (D) without changing the export format. Rationale: the only option that is simultaneously full-fidelity, zero-runtime-risk (additive; nothing working is replaced), animation-preserving, no-mixin, no-new-dependency, and low-Blender-touch (UV pass only). The 43 clips, marker system, entity, state machine, and all regression tests survive untouched.

**#2 — Option C standalone (stock path, no further layers):** if the team wants the absolute minimum diff, C alone already restores the production silhouette. Deferred layers (D/E) can wait indefinitely.

**#3 FALLBACK — Option E's cached-buffer path on the I architecture:** if per-frame emission of the full-density mesh proves too costly on target hardware, move the render side to per-bone cached buffers (VertexConsumer re-emission first; raw VBO only if glow/fog edge cases are acceptable). Same assets, same loader — a renderer swap, not a redo.

**Explicitly rejected:** A, F, G (discard the animation stack or the loader doesn't exist); H, J (surveyed — no mesh rendering exists to migrate to; pure regression risk); K (fails the acceptance criteria by definition and is measurably the most expensive render path).

---

## 14. Recommended architecture

**UNCHANGED (the working investment is preserved wholesale):**
- `WardenDragonEntity` — state machine, combat, AI, phases, marker keyframe handler (incl. the client audio cues added this session)
- All 43 animation clips and `WardenDragonTimings` marker windows — byte-identical
- The 111-bone hierarchy and every bone name (geo JSON `bones` array unchanged in name/parent/pivot)
- `WardenDragonRenderer` as the `GeoEntityRenderer` mount point (its render *content* changes; its contract doesn't)
- Boss framework integration, VFX triggers, sounds, loot, dimensions, hit volumes
- The existing cube pipeline itself — kept runnable as fallback and for tests until the real-mesh path is accepted

**CHANGED (additive unless noted):**
- **Model representation:** geo JSON gains per-bone `poly_mesh` (or a compact sidecar mesh file + a geo stub; decide at POC time on file-size evidence — §9)
- **Asset loader:** a custom `BakedModelFactory` registered for the `duality` namespace converts mesh data to renderable geometry
- **Renderer:** initially none (stock path, option C); later optionally a cached-buffer render layer (E) and/or per-vertex skinning (D) inside `GeoEntityRenderer`'s public extension points
- **Export pipeline:** `wd_mc_*` scripts gain a mesh-emitting mode (vertex positions, normals, UVs, per-bone assignment, optional weights, optional export-time decimation flag) alongside the existing voxel mode; a material manifest (mesh → material → atlas → emissive flag) is emitted
- **Textures:** procedural palette PNG replaced by baked material atlases (requires the one-time UV prep, §8)
- **Tests:** `WardenDragonGeoModelTest` gains mesh-mode assertions (bone census assertions already pass unchanged)

**Not changed by any of this:** Blender production files (only ever opened via the hash-guarded scratch-copy protocol), the rig, the animations, the combat design.

---

## 15. Minimal POC plan (smallest test asset, fully reversible)

**Goal:** prove the full chain SOURCE → CONVERSION → LOADING → RENDERING → BONE-TRANSFORM → MATERIAL → ANIMATION on one small mesh before touching the dragon as a whole.

1. **Test asset:** **one horn** (a `WD_M_Horn` mesh, 1,482 tris) — or a single tail segment — exported with the new mesh mode: positions, normals, UVs, max-weight bone assignment, bound to the 1–3 bones it actually weights to. Smallest mesh with a distinctive silhouette: if it renders curved, the path works; if it renders as boxes, it doesn't.
2. **UV prep dry run:** smart-project + pack on the scratch copy for that one mesh; bake or flat-assign `WD_M_Horn`. Establishes the non-destructive UV workflow before running it across 76 meshes.
3. **Loader:** register the `duality` `BakedModelFactory`; convert the horn's mesh to degenerate GeoCubes; render on a throwaway test entity (or the existing dragon in a dev-only flag) via the **stock** renderer.
4. **Animation proof:** rotate the horn's bone with one existing clip that drives it — confirm the mesh follows the bone (BONE-TRANSFORM link).
5. **Reversibility:** everything behind a new file/class set + a dev flag; the existing cube model, texture, and tests remain the default until the POC is accepted. `git revert`-able in one commit; the production `.blend` is never written to.
6. **Acceptance criteria (the user's):** silhouette/head/horn/armor/Sculk/crystal/tail match the production reference renders; materials visually distinct (Body ≠ Stone ≠ Sculk ≠ Gold ≠ Crystal ≠ Horn ≠ Spike ≠ Claw ≠ Core); the 111-bone animations remain functional; **no cube approximation anywhere in the render path**. "It technically renders" is explicitly not success.

---

## 16. Risks

| Risk | Severity | Mitigation |
|---|---|---|
| Per-frame CPU cost at full 116k-tri density on low-end hardware | Medium | Measured ~2× current cost (§9); export-time decimation flag (non-destructive, opt-in); E's cached-buffer layer as escape hatch |
| JSON-verbose mesh data inflates load/bake time | Medium | Sidecar compact format for mesh data (loader is ours); POC measures before committing |
| UV prep pass produces bad seams/stretch on organic meshes | Medium | Smart-project on the scratch copy is repeatable and tunable; worst case is a per-collection manual pass — still not re-authoring |
| Degenerate-GeoCube path relies on `renderCube` behavior (no size scaling, no direction culling) | Low-Medium | Verified against the pinned 4.8.4 jar bytecode; pin the version (already pinned); the POC re-verifies; fallback is a custom `renderCubesOfBone` override (option B surface) |
| Rigid max-weight assignment shows joint artifacts on tail/neck | Low-Medium | Visible only in motion; D's skinning layer is the designed fix; 111 bones at this density keeps artifacts small |
| Raw-VBO variant (E) breaks glow/fog/outlines | Medium | Only take the VBO path if the VertexConsumer re-emission variant is insufficient; keep VBO behind a flag |
| Two model paths (cube fallback + real mesh) drift | Low | Both generated from the same measured rig; geo bone-census test enforces the shared contract |
| Exported mesh JSON/hand-authored edits corrupt the geo contract | Low | Extend `WardenDragonGeoModelTest` to mesh mode (bone census already enforced) |

---

## 17. What must NOT be changed

- The Blender production files: no modeling, no re-rigging, no re-animation, no saving — the locked-file hash protocol stays.
- The 111-bone hierarchy, bone names, pivots (the 43 clips and all tests depend on them).
- The 43 animation clips, their marker keyframes, and `WardenDragonTimings`.
- `WardenDragonEntity` combat behavior, AI, phases, hit volumes, VFX triggers, audio cues.
- The boss framework, alignment, progression, and every other Duality system.
- GeckoLib version pin (4.8.4), Forge 1.20.1, Java 17; no Fabric, no Mixins (none are needed — §10), no new runtime dependencies.
- The existing cube pipeline remains in place as the default until the real-mesh POC is accepted on the §15 criteria — it is the fallback, not garbage.

---

## 18. Exact next implementation phase (proposal — not started)

**Phase WD-RM ("Real Mesh"), vertical slices, each ending player-visible:**

1. **RM-1 — UV prep workflow (BLENDER/EXPORT):** scripted smart-project + atlas pack on the scratch copy for one collection (horns); baked material texture for `WD_M_Horn`. Non-destructive, hash-guarded, never saved.
2. **RM-2 — Mesh-mode exporter (EXPORT):** `wd_mc_*` gains `--mesh` emission (positions/normals/UVs/bone/weights) + material manifest; run on the horn only.
3. **RM-3 — POC loader + factory (CODE):** register `duality`'s `BakedModelFactory`; degenerate-GeoCube conversion; horn renders on a test entity via the stock renderer, animated by an existing clip. This is the §15 POC, complete.
4. **RM-4 — Acceptance review:** the user judges the horn against production reference renders (§15.6 criteria). Green-light → RM-5; anything less → return to this document's matrix with measured evidence.
5. **RM-5 — Full-dragon export (EXPORT/ASSET):** UV pass across all 76 meshes; atlas per material family; mesh-mode export of the whole model; decimation decision on measured frame cost.
6. **RM-6 — Production swap (CODE/TEST):** default the dragon to the real-mesh path behind the cleaned-up renderer; extend the geo test suite to mesh mode; full `./gradlew test` + `build` + live-client verification (F3+T loop per the established dev-client workflow).
7. **RM-7 (optional, later) — Quality/perf layers:** D (per-vertex skinning) and/or E (cached buffers) as config-gated upgrades on the same assets.

Every RM step is independently revertable; nothing touches §17.

---

*Evidence artifacts backing this audit: decompiled GeckoLib 4.8.4 jar (`/tmp/glib`, MIT), GeckoLib `main` branch source (GitHub), AzureLib repository (GitHub, MIT), `wd_mc_audit.json` production measurements, `wd_mc_geo.py` / `wd_mc_assemble.py` / `wd_mc_tex.py` pipeline sources, generated assets under `src/main/resources/assets/duality/`, and the in-game verification session of 2026-09-07.*
