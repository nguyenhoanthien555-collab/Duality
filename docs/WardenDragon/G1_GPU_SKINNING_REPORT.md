# G1 GPU Skinning Report

**Date:** 2026-09-12
**Branch:** `checkpoint/elemental-monster-phase`
**Mission:** "vẫn còn lag lắm, tối ưu hết mức có thể đi, khi nhìn vào gần như là không thay đổi fps, đừng chuyển nó lại thành dạng block" — maximum optimization; the block rollback is forbidden.

## 1. Why GPU skinning, after Phase C dedup still lagged

The Phase C audit (`POST_PHASE_C_RUNTIME_EVIDENCE_AUDIT.md`, verdict B) left the
per-frame pipeline at, per rendered dragon, at close range:

| Cost | Per frame | Where |
|---|---|---|
| CPU skinning | 14.89M `Math.fma` (551,394 influences × 27) | `CpuLinearBlendSkinner` |
| Emission | 376,308 full `NEW_ENTITY` chains (~4.4M `putFloat`-class writes) | `WeightedMeshEmitter` |
| Upload + draw | ~13.5 MB vertex data per dragon per frame | `endBatch` → `BufferUploader` |

The user's live evidence — FPS barely changes when looking at the dragon —
confirmed that at close range (skin interval 1) emission + upload dominate, not
skinning. All three costs share one root: the vertex data is rebuilt and
re-sent every frame because skinning happens on the CPU.

GPU skinning removes all three at once:

| | CPU path (per frame) | GPU path (per frame) |
|---|---|---|
| Skinning | 14.89M fma + normal matrix muls | 111 matrix muls (`current × inverseBind`) |
| Emission | 376,308 chains | 0 (static VBO, built once per mesh generation) |
| Upload | ~13.5 MB | ~7.1 KB (111 × mat4 uniforms) |
| Draws | 8 batches | 1 draw call |
| VRAM | — | ~23 MB static VBO (376,308 × 64 B), shared by every dragon |

## 2. Architecture

New files (all in `com.ember.duality.wardendragon.client.mesh`):

- **`GpuSkinningFormat`** — custom `VertexFormat`, 64-byte stride:
  `Position` F×3 (bind pose), `UV0` F×2 (`(u, 1-v)` like the CPU emitter),
  `Normal` B×3 (same byte quantization), `Padding` B×1 (vanilla `NEW_ENTITY`'s
  own alignment pad so every float attribute stays 4-byte aligned),
  `SkinBonesLo/Hi` UB×4 GENERIC (raw bone ids 0..110), `SkinWeightsLo/Hi`
  F×4 GENERIC (exact weights, zero-padded past the influence count). No color
  element — the tint travels as `ColorModulator`, so hurt flashes never rebuild
  the buffer. `buildChains` writes one chain per triangle corner in the mesh's
  index order through the public `BufferBuilder` protocol.
- **`GpuSkinningShader`** — lazy `ShaderInstance` for `g1_skinning` plus the
  four per-frame uniform handles. Two load-bearing details:
  - The shader **name must not be namespaced**: `ShaderInstance` builds plain
    `"shaders/core/" + name + ".json"` paths; a colon would put `/` in the
    namespace and throw (`ResourceLocation` validation).
  - `ModNamespaceResources` wraps the client resource manager and retries every
    minecraft-namespace miss against `duality_warden_dragon`, so the shader
    assets live in the mod's own tree while vanilla's `light.glsl`/`fog.glsl`
    includes still resolve from minecraft.
- **`GpuSkinningPipeline`** — singleton owning one static `VertexBuffer`
  (`Usage.STATIC`, rebuilt when mesh generation or vertex count changes) and
  the failure latch. Per frame: prepare skin matrices, set uniforms, draw
  through `G1_ENTITY_SOLID_TRIANGLES`'s composite state
  (`setupRenderState`/`clearRenderState` public on `RenderStateShard`), shader
  color composed with the live `RenderSystem` color and restored after
  (`getShaderColor()` returns the live array — snapshotted first).
- **Shader assets** `assets/duality_warden_dragon/shaders/core/g1_skinning.{json,vsh,fsh}`:
  the vsh performs the same 8-influence LBS the CPU skinner runs — positions
  blend raw skin matrices, normals blend each influence's
  `transpose(inverse(mat3(skin)))` and normalize once after the weighted sum —
  then replicates vanilla `rendertype_entity_solid` vsh math with the pose as
  `ModelViewMat`. The fsh is vanilla's entity-solid fsh verbatim.

Modified:

- **`CpuLinearBlendSkinner`** — new package-private `prepareSkinMatrices(mesh,
  current, destination, scratch)`: `current × inverseBind` per bone into a flat
  column-major float[1776], with the identical validation `prepareBone` applies
  (finite, affine, non-singular checks).
- **`WeightedMeshEntityRenderer.emitWeightedMesh`** — GPU branch before the CPU
  path. Gated on: not a diagnostic capture frame (captures keep the CPU path —
  the frame analyzer runs on skinned data), immediate `BufferSource`, pipeline
  enabled. On any pipeline failure or null return the existing CPU path runs
  unchanged. `state.matrixCopyNs/skinningNs/emissionNs` transfer from the
  `GpuFrame`, so the performance recorder keeps its honest record (counts are
  mesh-derived and unchanged).

## 3. Equivalence argument (why it looks the same)

Every value the entity-solid shader consumes, GPU vs CPU path:

- **Position**: CPU bakes `pose × Σ w·(skin·p)` into the vertex; GPU passes
  `pose` as `ModelViewMat` and computes `ModelViewMat × Σ w·(uSkin[b]·p)` —
  same operands, same order.
- **Normal**: CPU bakes `pose.normal() × normalize(Σ w·Nᵢ)`; GPU computes
  `uPoseNormalMat × normalize(Σ w·Nᵢ)` with `uPoseNormalMat = pose.normal()`.
  Final `normal` varying is `ProjMat × viewNormal` — vanilla applies
  `ProjMat × ModelViewMat × Normal` with identity `ModelViewMat`; since the GPU
  normal already carries the pose, `ProjMat × viewNormal` is identical.
- **Color**: CPU bakes `(r,g,b,a)` into the vertex color; GPU passes
  `(r,g,b,a) × currentShaderColor` as `ColorModulator` — verified from
  bytecode that `drawWithShader` fills `ColorModulator` from
  `RenderSystem.getShaderColor()` and restores nothing it doesn't own.
- **Lightmap/overlay**: same packed values, delivered as `LightUV`/`OverlayUV`
  uniforms instead of per-vertex `UV2`/`UV1`; `texelFetch(Sampler2,
  ivec2(LightUV)/16, 0)` reproduces the CPU `UV2/16` fetch exactly.
- **Diffuse light**: `minecraft_mix_light` over the same view-space normal;
  `drawWithShader` calls `setupShaderLights` (verified from bytecode).
- **Fog**: vanilla computes `fog_distance(I, IViewRotMat × Position, shape)`
  with identity `ModelViewMat` for entity draws; the vsh states the same
  computation directly over `viewPosition` (`IViewRotMat` confirmed set by
  `drawWithShader`).
- **State**: same `RenderType` shards (atlas unblurred/unmipmapped, no
  transparency, lightmap, overlay, cull), same winding, same blend, same
  depth — `G1_ENTITY_SOLID_TRIANGLES.setupRenderState()` is the GPU path's own
  state source.

Differences, both within quantization noise: bind-pose normals are stored
byte-quantized once (CPU quantizes the skinned normal every frame); GPU normals
skip the per-frame quantization entirely (slightly more precise).

## 4. Safety

- **Kill switch**: `-Dduality.wardenDragon.g1GpuSkinning=false` restores the
  CPU path from startup (default: enabled, snapshotted at class init like the
  other G1 switches).
- **Failure latch**: any exception during shader creation, VBO build or draw
  logs `WD_G1_GPU_SKINNING disabled: ...` once and the renderer uses the CPU
  path for the rest of the session.
- **Bone-count guard**: the shader carries `uSkinMatrices[111]`; a mesh whose
  bone count differs disables the pipeline rather than corrupting memory.
- **CPU path intact**: W1/W2/W3 invocation invariants, `emitBoundedBatches`,
  diagnostic captures, the distance-based skin interval and the non-immediate
  buffer branch are all unchanged and still fully exercised (diagnostic capture
  frames, non-immediate sources, kill switch, any pipeline failure).
- **Reload**: mesh generation change rebuilds the VBO; the shader persists
  across resource reloads (it is not registered with `GameRenderer`, so vanilla
  never closes it; samplers are set per draw).

## 5. Verification

- **Full suite:** `gradlew test build` → **1,638 tests, 0 failed, 19 skipped**
  (15 new), `BUILD SUCCESSFUL`, `git diff --check` clean.
- **New tests:**
  - `GpuSkinningFormatTest` — walks the real bundled 172,019-vertex mesh
    through `BufferBuilder` headlessly: 376,308 chains, triangles mode,
    64-byte stride, and per-chain byte parity (position/UV flip/normal
    quantization/bone ids/padded weights) at the first, middle and last chain;
    synthetic-mesh padding contract.
  - `CpuLinearBlendSkinnerSkinMatrixTest` — skins the same two-bone mesh via
    the CPU skinner and via the uploaded matrices alone; positions and normals
    agree to 1e-5. Direct JOML product and validation parity.
  - `GpuSkinningShaderAssetsTest` — JSON/GLSL structural contract: every GLSL
    uniform and sampler has a JSON entry (and vice versa), attribute list
    equals the format, `uSkinMatrices` is `matrix4x4 × 1776`, the parity-
    critical shader lines exist as tokens, varyings cross the stage boundary
    symmetrically.
  - `GpuSkinningShaderResourcesTest` — namespace fallback: minecraft misses
    retry in the mod namespace, hits return directly, foreign namespaces pass
    through.
  - `WeightedMeshTriangleEmissionTest` updated: the bone-matrix copy contract
    now pins exactly two copy sites (one per-frame in the GPU branch — it skins
    every frame by design — and the original one inside the CPU skin branch).
- **Vanilla API facts used here were decompiled and verified from the mapped
  1.20.1 jar**, not assumed: `nextElement` skips `PADDING`; `endVertex`
  requires element index 0; attribute binding iterates the format's element
  names; `NEW_ENTITY` itself uses an explicit Padding element after Normal;
  `_drawWithShader` sets IViewRotMat, ColorModulator, fog and lights; the
  `ShaderInstance` ctor is deprecated-but-public (vanilla's own path).

## 6. Live verification checklist (user)

1. Launch the dev client as usual.
2. In `logs/latest.log` expect, in order:
   - `WD_G1_GPU_SKINNING shader 'g1_skinning' ready: 111 bones, stride 64 bytes`
   - `WD_G1_GPU_SKINNING built static mesh generation N: 376308 chains, 24083712 bytes in X ms`
   (first dragon render; once per resource reload)
3. Compare FPS looking straight at the dragon, close and mid range, versus the
   previous build. `WD_G1_PERF_WINDOW` (if the recorder is on) should show
   `skinningNs` collapse to the 111-matrix cost and `emissionNs` to the uniform
   upload plus one draw.
4. If anything looks wrong visually or logs `WD_G1_GPU_SKINNING disabled`,
   relaunch with `-Dduality.wardenDragon.g1GpuSkinning=false` for the exact
   previous renderer, and report the log line.
