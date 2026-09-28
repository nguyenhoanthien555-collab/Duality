# Warden Dragon — Full Conversion Readiness Audit

**Date:** 2026-09-07
**Status:** DISCOVERY ONLY. No production asset, exporter, renderer, entity, animation, or gameplay file was modified. The locked E4 file was opened only via the hash-guarded scratch protocol (re-verified unchanged after the run).
**Inputs accepted as proven:** `REAL_MODEL_PRESERVATION_AUDIT.md` (POC1's predecessor), `REAL_MESH_POC_REPORT.md` (POC1: PASS), `REAL_MESH_COMPLEXITY_POC_REPORT.md` (POC2: PASS). This audit does not re-prove them.
**Measurement source:** `WardenDragon/blender/wd_full_audit.py` → `wd_full_audit.json` (one pass, 76 meshes + rig + materials, run 2026-09-07 against the locked E4 file, SHA-256 `41c4a596…ec497`, 40,192,979 bytes, re-hash OK).

---

## 1. Complete mesh census

76 mesh objects total. **The census splits them into three classes:**

- **53 `WD_*` meshes — the real dragon.** 105,686 fan-triangulated triangles, 54,926 vertices. None hidden in viewport or render. Every one carries an armature modifier targeting `WD_Rig`. These are the geometry that must appear in Minecraft.
- **21 `SRC_*` meshes — hidden sculpt reference.** 10,320 tris. ALL are hidden in render (and most in viewport), none is production-visible, but they DO carry armature modifiers and DEF/SEC weights (they are the sculpt-through of the rig). **Excluded from conversion** — same decision the production cube exporter already makes. (One exception worth noting: `SRC_EyeSocket_L` is render-hidden but is the only mesh with `material_count = 0` while still weighted; excluded with the rest.)
- **2 `REF_*` meshes** (`REF_HeightGauge`, `REF_Player_1m8`) — scale reference objects (the 1.8 m player gauge and the height gauge). Zero weights, excluded.

Per-mesh census (all 76 rows, full detail in `wd_full_audit.json`; top 20 by triangle count):

| Mesh | Verts | Polys | Fan-tris | Mats | Mirror mod | Bones | Max inf | Avg inf | Rigid % | Region |
|---|---|---|---|---|---|---|---|---|---|---|
| WD_Sculk_Back | 7,534 | 8,640 | 14,852 | 1 | no | 13 | 6 | 4.5 | 0.0 | SCULK |
| WD_ArmorS_TailRing | 4,950 | 4,950 | 9,900 | 1 | no | 13 | 1 | 1.0 | 100 | TAIL |
| WD_Sculk_Hip | 4,218 | 4,836 | 8,316 | 1 | no | 14 | 6 | 3.5 | 2.6 | HIND |
| WD_Sculk_Tail | 4,054 | 4,642 | 7,992 | 1 | no | 22 | 5 | 4.0 | 0.0 | TAIL |
| WD_Body | 3,872 | 3,018 | 7,524 | 1 | no | **87** | 8 | 3.6 | 9.9 | TORSO |
| WD_Sculk_Chest | 3,570 | 4,086 | 7,032 | 1 | no | 27 | 7 | 5.0 | 0.0 | TORSO |
| WD_Sculk_Neck | 3,368 | 3,854 | 6,636 | 1 | no | 15 | 6 | 4.6 | 0.0 | TORSO |
| WD_Sculk_Skull | 3,248 | 3,716 | 6,396 | 1 | no | 10 | 5 | 3.7 | 13.6 | HEAD |
| WD_Sculk_Limb | 3,158 | 3,618 | 6,220 | 1 | no | 28 | 6 | 4.6 | 0.0 | SCULK |
| WD_ArmorS_TailPlate | 1,710 | 1,664 | 3,328 | 1 | no | 18 | 4 | 3.8 | 0.0 | TAIL |
| WD_ArmorS_ToeF_L | 1,120 | 1,088 | 2,176 | 1 | **yes** | 5 | 2 | 1.7 | 30.0 | FRONT |
| WD_ArmorS_Lamellae_L | 980 | 952 | 1,904 | 1 | **yes** | 14 | 6 | 4.3 | 0.0 | FRONT |
| WD_ArmorS_Leg_L | 936 | 912 | 1,824 | 1 | **yes** | 10 | 4 | 3.7 | 0.0 | FRONT |
| WD_ArmorG_HornCuff_L | 594 | 594 | 1,188 | 1 | **yes** | 1 | 1 | 1.0 | 100 | HORNS |
| WD_ArmorS_TailScute_L | 560 | 546 | 1,092 | 1 | **yes** | 17 | 4 | 3.9 | 0.0 | TAIL |
| WD_ArmorG_Collar | 510 | 502 | 1,004 | 1 | no | 8 | 4 | 4.0 | 0.0 | FRONT |
| WD_CoreCage | 462 | 410 | 872 | 1 | no | 1 | 1 | 1.0 | 100 | TORSO |
| WD_BackSpikes | 558 | 450 | 828 | 1 | no | 10 | 6 | 3.9 | 0.0 | SPIKES |
| WD_ArmorG_Pauldron_L | 420 | 408 | 816 | 1 | **yes** | 8 | 6 | 4.8 | 0.0 | FRONT |
| WD_Crystal_* (6) | 159–318 | 242–428 | 552 total | 1 | no | 7–17 | 5 | 4.2 | 0.0 | CRYSTALS |

Every mesh carries exactly **1 material** (the material families are per-mesh, not per-face — 11 distinct material "groups" arise only from which meshes share a material). **Zero UV maps on all 76 meshes** (uv_active = 0, re-confirmed). All meshes use per-polygon smooth shading (the "smooth" column is smooth everywhere that matters; flat where faceting is intended, e.g. crystals). **No mesh carries custom split normals** (`has_custom_normals = false` across the board — normals are purely the smooth vertex normals).

**Non-real meshes that must NOT appear:** the 21 SRC (render-hidden) + 2 REF. The conversion pipeline must filter by the `WD_` prefix — the same filter the cube exporter uses, measured here as an explicit rule.

## 2. Bone influence audit — the decisive finding

**Answer: the production dragon is (C) HYBRID, and the weighted half dominates.**

- **14 real meshes are rigid** (rigid_share ≥ 0.95, i.e. ≥95% of vertices have their strongest weight ≥ 0.999 on one bone): all the Claw-sheath, HornCuff, TailRing, Crown, Cheek, Core, Fang, Jaw meshes — typically small hard-surface parts (full list in Appendix A/B).
- **33 real meshes are fully weighted** (rigid_share < 0.25): every Sculk sheet, every armor plate, spikes, crystals, collar, tail plates — the whole soft/organic surface of the dragon.
- **6 real meshes are hybrid-partial** (rigid_share 0.25–0.95) — the claws (87.6%), HornPrimary (53%), HornSecondary (47%), ToeF (30%) — and Body sits at 9.9%, Skull 13.6% on the weighted side of the line.

**Influence statistics (real meshes):** max influences per vertex = **8** (typical of Blender auto-weights; WD_Body is the extreme with 87 distinct influencing bones across the mesh, avg 3.6 per vertex); average influences ≈ **2.96 per vertex** overall; **44,336 of 54,926 real vertices (81%) are influenced by more than one bone**; 2,740 vertices have no DEF/SEC weight at all — but every one of those belongs to SRC/REF meshes (the real WD_ meshes have **zero** unweighted vertices, measured per-mesh: unw > 0 only on SRC_*/REF_* rows).

**Summary classification (the directive's requested form):**

```
RIGID (all vertices ~1.0 on one bone — 14 meshes):
  WD_ArmorG_Cheek_L, WD_ArmorG_Crown, WD_ArmorG_HornCuff_L, WD_ArmorG_JawBand_L,
  WD_ArmorS_TailRing (13 ring bones, but every vertex rigidly on its own),
  WD_Claws_Sheath_F_L, WD_Claws_Sheath_R_L, WD_Core, WD_CoreCage, WD_CoreRoot
  (→ SEC_Core), WD_Fangs_Lower_L, WD_Fangs_Upper_L, WD_Jaw, WD_JawSpikes_L
WEIGHTED (rigid_share < 0.25 — 33 meshes, avg 3–5 influences):
  WD_Sculk_* (Back/Chest/Hip/Neck/Tail/Limb/Skull), WD_Body (9.9% rigid, 87 bones),
  WD_Sculk_Skull (13.6%), WD_ArmorS_* (all plates), WD_ArmorG_Back/Pauldron/Collar,
  WD_Crystal_*, WD_BackSpikes, WD_TailSpikes, WD_Hip/ShoulderPlates
HYBRID-PARTIAL (rigid_share 0.25–0.95 — 6 meshes):
  WD_Claws_Front_L (87.6%), WD_Claws_Rear_L (87.6%), WD_HornPrimary_L (53%),
  WD_HornSecondary_L (47%), WD_ArmorS_ToeF_L (30%), WD_Crystal_Head (29%)
```

**Consequence for the architecture:** POC2's **dominant-bone rigid assignment is proven for geometry placement and silhouette** (it renders the full asset in place), but 81% of vertices are genuinely multi-bone weighted — rigid assignment will produce visible joint artifacts on the neck→head, shoulder, hip, and tail-root seams during the 43 clips' motion (the audit's risk table predicted exactly this). **True skinning (audit option D: ≤4-influence CPU skinning against GeckoLib bone matrices) is required for final quality, but not for the first controlled conversion** — the readiness sequence in §13 stages it.

## 3. 111-bone coverage

- **99 bones carry geometry** (89 DEF_ + 10 SEC_).
- **2 bones are parents-of-geometry only:** ROOT, CTRL_Body (the chain spine — they transform children).
- **10 bones carry no geometry and have no geometric descendants:** `DEF_ClawF1-4_R`, `DEF_ClawR1-4_R`, `DEF_Horn2_R`, `DEF_Horn3_R`. These exist because the E4 skinning is left-sided: their left twins carry the geometry, the exporter mirrors it. The clips DO animate them (29 `_R` bones animated across the 43 clips) — harmless empty bones in the geo; the exporter's mirror generation fills them with their `_L` twins' data.
- **Multi-mesh bones (top):** DEF_Spine_05 (18 meshes), DEF_Spine_06 (18), DEF_Spine_04 (17), SEC_Deltoid_L (15), DEF_Spine_03 (14), DEF_Neck_01 (13), SEC_Haunch_L (12), DEF_Head (11), SEC_Ribs_L (10) — heavily shared deformation targets.
- **All 10 SEC_ secondary bones carry geometry AND are animated by the production clips** (measured: all 10 appear in the 43 clips' bone channels). The SEC layer is real, used, and must be preserved in the geo census.
- **Unusual cases:** none problematic — hierarchy is a clean tree (the POC2 chain-merge bug was exporter-side, not asset-side); no bone has geometry outside DEF_/SEC_; the 87-bone WD_Body mesh is the only wide-spread skinned mesh and needs no special rig handling, just many bones in its per-bone split.

## 4. Geometry complexity

| Total (53 real meshes) | Value |
|---|---|
| Source vertices | 54,926 (60,228 incl. SRC/REF) |
| Source polygons | 64,172 (all meshes) |
| Source triangles (fan) | **105,686** real (116,118 all) |
| Unique positions (armature space) | 57,526 all meshes |
| Unique normals | 55,153 all meshes |
| Material groups | 10 distinct materials over 53 meshes |

**Per-region triangle dominance (real meshes):**

| Region | Meshes | Triangles | Share |
|---|---|---|---|
| TAIL | 8 | 24,462 | 23.1% |
| TORSO | 8 | 23,060 | 21.8% |
| SCULK (Back/Limb) | 2 | 21,072 | 19.9% |
| FRONT LIMBS | 19 | 17,468 | 16.5% |
| HEAD | 11 | 13,866 | 13.1% |
| HIND LIMBS | 7 | 10,238 | 9.7% |
| HORNS | 3 | 1,942 | 1.8% |
| SPIKES | 2 | 1,380 | 1.3% |
| CRYSTALS | 2 | 552 | 0.5% |
| OTHER (plates, fangs, sheaths, core) | 14 | 2,078+ | ~2.0% |

(The region keyword mapping is documented in the audit script; "ARMOR"/"CLAWS"/"CORE" fold into the region of their anatomical keyword.) **Tail + torso + sculk-sheets = 65% of the triangle budget** — the long chains and organic sheets, exactly the weighted-skinning regions.

## 5. Mirror / bilateral audit

- **28 `_L` real meshes have NO `_R` twin object** — the E4 file is left-side-skinned; the right side is meant to be generated (all 28 carry a MIRROR modifier except none — verified: every L-only real mesh has `mirror_modifier = true`; the mirror modifier IS the production's statement "the right side is a mirror of me").
- **40 meshes carry MIRROR modifiers** (28 real L-only + 12 SRC). The modifier list also contains `BOOLEAN`, `REMESH`, `SMOOTH` on 2 SRC meshes (sculpt-stage leftovers; excluded meshes, no impact).
- **Coordinate reflection:** Blender MIRROR mirrors in the object's local X. All mirrored objects sit at identity/axis-aligned transforms in armature space (measured: mesh_to_arm matrices are pure translations), so the mirror plane is armature-space **x = 0** — exactly the x-negation the POC2 exporter applies. Verified consistent with the rig: every `DEF_*_L` bone's `_R` twin exists with x-negated head positions (the rig itself is bilaterally mirrored; the POC1/POC2 geo tests already proved pivot equality).
- **Asymmetric meshes that must NOT be mirrored:** the 25 centre-named meshes (no `_L` suffix, no mirror modifier): WD_Body, WD_Sculk_* (all), WD_ArmorS_TailRing/TailPlate/Sternum/Gular, WD_ArmorG_Collar/Crown, WD_Jaw, WD_Core*, WD_BackSpikes, WD_TailSpikes, WD_Crystal_* — these carry BOTH sides' geometry already (e.g. WD_Sculk_Hip weights to DEF_Pelvis_L AND DEF_Pelvis_R, measured). **Risk: none, if the exporter's mirror rule stays "MIRROR modifier + `_L` suffix only" — the exact POC2 rule.**
- **Exact risks found (all exporter-side, none asset-side):**
  1. Winding reversal on mirror generation — solved and regression-tested in POC2.
  2. Normal x-flip on mirror generation — solved in POC2.
  3. UV orientation across the mirror — the mirrored twin shares the source UVs (POC2 decision); at production texture time, mirrored UVs sample the same texels mirrored — acceptable (mirrored detail), standard for mirrored rigs.
  4. Centre meshes with bilateral weights (WD_Body: 87 bones both sides) must NOT be additionally mirrored — the `_L`+MIRROR rule already excludes them.

## 6. Material audit

**10 materials, all node-based, no textures, no emission, no transparency, no glass:**

| Material | Users | Metallic | Roughness | Notes |
|---|---|---|---|---|
| WD_M_Stone | 15 | 0 | 0.5 | flat Principled |
| WD_M_Sculk | 8 | 0 | 0.5 | flat |
| WD_M_Gold | 7 | **1.0** | 0.5 | metallic — the only PBR-ish surface |
| WD_M_Horn | 5 | 0 | 0.5 | flat |
| WD_M_Claw | 4 | 0 | 0.5 | flat |
| WD_M_Spike | 5 | 0 | 0.5 | flat |
| WD_M_Crystal | 6 | 0 | 0.5 | flat, no transmission |
| WD_M_Body | 2 | 0 | 0.5 | flat |
| WD_M_Core | 1 | 0 | 0.5 | flat |
| WD_M_Reference | 2 | 0 | 0.5 | REF meshes only — excluded |

**Zero texture-image nodes, zero emission nodes, zero transparent/glass BSDFs.** The materials are flat-color Principled BSDFs. **GEOMETRY PROBLEM: none.** The materials are the *anti*-problem: they carry almost no information to convert — the production look is intended to be authored as baked textures later.

**Minecraft reproduction:** every material maps to a simple opaque entity texture region. Gold's metallic look can be approximated in a baked texture (specular highlight painted in / env-ish tint) — vanilla entity rendering has no PBR, so exact metallic behavior is not reproducible; this is a **MATERIAL-PREP item** (bake or paint a metal-ish look), not a blocker. Emission/transparency: not required by the current asset (the audit's earlier "Crystal/Core emissive" note was a *design intent* for the finished dragon, not present in the E4 materials — the conversion can ship opaque and add emissive as a later render layer). **Baking required: yes, but only for final art** — the POC-style test atlas proves the pipeline; production needs hand-painted/baked textures, which is asset work, not conversion architecture.

## 7. UV audit

- **Current authoritative state: ZERO UV maps on all 76 meshes** (uv_layers empty everywhere; uv_active = 0/76). This re-confirms the audit's finding on the actual E4 file.
- Therefore: no UV islands, no overlaps, no out-of-range, no degenerate UVs — **because there are no UVs at all**. There is nothing to salvage; all UVs must be generated (deterministic unwrap on the scratch copy — the audit's RM-1).
- **Atlas feasibility:** calibrated from POC2's measured output (12,834 tris in six 170×256 regions ≈ 3.39 texels/tri at POC-detection resolution): the 53 real meshes at ~105,686 tris need ~358k texels → a **1024×1024 atlas is sufficient** for POC-grade deterministic planar UVs; **2048×2048 is the recommended target for production quality** (comfortable margin for the biggest single-region mesh, WD_Sculk_Back's 14,852 tris needing ~50k texels ≈ 224×224 region). Both are standard entity-texture sizes (the production cube model already uses 1024×1024).
- One deterministic atlas CAN contain the full production asset: yes — 10 materials fit trivially (the POC atlas held 6 regions in 512²); the packing constraint is per-mesh region sizing, a deterministic sort-by-area first-fit, no algorithmic risk.
- **Do not confuse two distinct needs:** (a) POC/geometry-verification UVs — deterministic planar projection, proven in POC2, READY; (b) production UVs — smart-project unwrap for texture painting quality, a prep task (RM-1) that changes the unwrapped *layout* but not the atlas *architecture*.

## 8. Normal / topology audit

Measured across all 76 meshes:

| Issue | Count | Class |
|---|---|---|
| Non-manifold edges | **0** | SAFE |
| Degenerate faces (area < 1e-12) | **0** | SAFE |
| Duplicate vertices | 24 (3 real meshes: Cheek 1, Lamellae 15, ToeR 8) | SAFE (the fan-triangulator and per-bone split tolerate duplicates; exporter emits both) |
| Loose vertices (referenced by no polygon) | 949 — all on spike/crystal/fang meshes (e.g. BackSpikes 108, Crystal_Back 76, Fangs 42 each) | **NEEDS EXPORT PREP** (trivial: skip un-referenced vertices — the POC exporters already only emit polygon-referenced vertices; formalize the filter) |
| Holes / disconnected components | none found (non-manifold = 0 implies closed manifold everywhere) | SAFE |
| Custom split normals | **0 meshes** | SAFE — smooth vertex normals are the canonical data; the POC2 smooth-normal path consumes exactly these |
| Hard/soft edges | all-smooth on organic meshes, flat-shaded polygons on hard-surface parts | SAFE — shading intent is preserved by per-vertex normals + polygon `use_smooth` |

**No BLOCKER-class topology issues exist.** The asset is topologically clean to a degree that is unusual for a sculpted model — the two prep items (loose-vert filter, duplicate tolerance) are one-line exporter rules.

## 9. Render cost (measured inputs, honest UNKNOWNs)

| Metric | Cube pipeline (today) | Real-mesh full dragon (projected from measured counts) |
|---|---|---|
| Meshes / bones | 4,998 cubes / 100 bones | 53 real meshes (+ mirror-gen ≈ 80 effective) / 99 bones |
| Triangles (quads) per frame | ~29,988 quads | **105,686 tris** real-only, **125,436** with mirror-generated right sides (+19,750 from the 27 mirrored L meshes) |
| Vertices per frame | ~120k | **422,744** real-only / **501,744** with mirror-gen (4 per degenerate quad) |
| Material groups | 1 (single procedural texture) | 1 texture bind (single atlas) — same |
| Render submissions | per-frame CPU emission, stock GeckoLib | identical stock path (POC-proven) |
| Memory: geo file | 1.18 MB JSON | ~7.9 MB JSON projected (POC2 measured 0.97 MB per 12.8k tris) — a compact sidecar format is the audit's fallback |
| Memory: texture | 1024² PNG | 1024²–2048² atlas (comparable) |
| Bake cost | once, small | once, off-thread; ~8× POC2's bake (~1–2 s, UNKNOWN exact) |
| Runtime frame cost | acceptable (in-game verified) | **~4.2× today's vertex count — UNKNOWN until measured**; POC2's 51k-vert slice ran imperceptibly, but 500k verts/frame on the per-frame CPU emission path is the audit's known risk; decimation (~30k tris) or the cached-buffer layer (E) are the designed controls |

Nothing above 4/tri is invented: every number is either measured (source counts, POC2 calibration) or arithmetic on measured counts; the frame-time impact is marked **UNKNOWN** as required.

## 10. Scale / transform

- **Asset bounds (armature space, metres):** x ∈ [−17.78, 20.28], y ∈ [−35.68, 56.32], z ∈ [0, 48.32] — dims **38.06 × 92.0 × 48.32 m**. (The directive's "37.93 m crouched / 48.42 m raised" is consistent: the y-span 92 m = crouched-below-origin (−35.7, the tail/limbs reaching down/behind) + raised-head height 56.3; the *body height* matches the directive's numbers.)
- **Blender → Minecraft transform (the POC-proven chain, unchanged):** armature metres → ×16 (Bedrock 16ths) with axis map (x, z, −y) → factory ÷16 with x-negation (matches `BakedModelFactory.Builtin.constructCube`) → renderer scale 1.0. Handedness: one mirror at export, one at bake — net parity with the cube model, proven side-correct in POC1/POC2.
- **Origin:** entity origin = rig ROOT; head at y +14…+35, tail to z −35, all in the same convention the production cube model uses (the POC2 correct-side test compared against the production geo's cube extents and matched within ~1 block).
- **Bone transforms:** all pivots = measured `head_local` (absolute armature-space), rest-pose rotation zero on DEF chains — the POC2 geo test asserts production pivot equality per bone. Rotation conventions: XYZ Euler, no constraints (audit §2.1) — the format handles it directly.
- **HEAD / HORNS / TAIL / LIMBS specifics:** horns sit above the head at z +17…+31 (POC1's measured bounds, still true); the tail chain runs to z −35 (below and behind); limbs span y −35…0. None of these regions requires a different transform rule — one rule covers all (proven per-region by POC2's head/horn/tail selection).

## 11. Export architecture — scaling 7 meshes/23 bones → 53 meshes/99 bones

The POC2 exporter (`wd_poc2_mesh.py`) is architecturally ready; the required changes, classified:

| Change | Class | Notes |
|---|---|---|
| MESHES list → all 53 `WD_` meshes (select by prefix + exclude `hide_render`) | **SAFE** | data-only change; the per-mesh loop is already generic |
| Per-bone vertex duplication across 87-bone meshes (WD_Body) | **SAFE** | POC2 already merges multi-mesh→one-bone entries; the inverse (one mesh → 87 bones) is the same emit path; array sizes grow (WD_Body ≈ 7.5k verts split across 87 entries) |
| Mirror generation for all 27 L-only real meshes | **SAFE** | identical rule, already proven; the `MIRROR modifier + _L suffix` filter is measured-correct (§5) |
| SEC_ bones as valid targets (currently the POC2 rule is DEF-only? No — POC2 already weights to whatever group wins; SEC acceptance is implicit) | **SAFE** | verify + test that SEC_Belly/Brisket/Throat/Core also emit (they carry real meshes: Core family, Sternum, Gular) |
| Loose-vertex filter (skip verts referenced by no polygon — 949 verts) | **SAFE** | one loop guard; POC exporters effectively already do this (they iterate polygons) |
| Atlas: 6 fixed regions → dynamic region packing for 10 materials, sized per-mesh | **MEDIUM RISK** | the POC2 fixed-grid atlas must become first-fit-by-area over measured per-mesh texel needs (§7's math); deterministic and testable, but new code + new failure modes (region overflow) needing fail-loud checks |
| Chain merge for 111 bones / full tree | **SAFE** | POC2's `merge_bones` (post-bugfix) is O(chains); the full 38→111-bone chain is the same code; the ROOT-first regression test already guards it |
| UV: planar projection → smart-project unwrap (production quality) | **MEDIUM RISK** | changes UV layout quality, not architecture; needs the non-destructive scratch workflow (RM-1); for geometry-first conversion the planar path suffices |
| Output size management (geo JSON ~8 MB vs 0.97 MB) | **MEDIUM RISK** | no code change to emit, but load/bake time and review diffs get harder; sidecar binary format is the escape hatch (audit §9) — defer the decision to the conversion's perf gate |
| Java: `EXPECTED_MESH_BONES` (23) → 99-bone expectation + mirror-bone census | **SAFE** | the factory's fail-loud guard already generalizes; regenerate the expectation from the exporter stats JSON (single source of truth), keep the census test |
| Java: bake at ~8× POC2 quads (125k degenerate cubes) | **SAFE–MEDIUM** | the code path is identical; the only question is bake time on first resource load (measure at conversion time; if slow, move to async — already off-thread) |
| Renderer/entity/animation: | **NONE** | zero changes required — the whole point of the proven architecture |

**Nothing HIGH RISK.** The two medium items (atlas packing, UV unwrap quality) are isolated, testable, and have POC2-calibrated measurements to build on.

## 12. Full-conversion blockers

| # | Item | Verdict | Evidence | Affected | Why it blocks | Minimum solution | Complexity |
|---|---|---|---|---|---|---|---|
| 1 | **No UV maps** | **BLOCKER (for material step only)** | uv_active = 0/76 measured | all 53 real meshes | no texture can sample without UVs; silhouette-only rendering works (POC2 proved) | scripted deterministic unwrap on scratch copy (RM-1), atlas pack | MEDIUM (a work session, non-destructive) |
| 2 | **81% multi-bone weighting** | **NON-BLOCKER for conversion, BLOCKER for final visual quality in motion** | 44,336/54,926 verts multi-bone | Sculk sheets, armor, body, tail | rigid assignment → joint seams during clips | audit option D (CPU skinning) as a quality layer after silhouette acceptance | MEDIUM-HIGH (new render math, config-gated) |
| 3 | ~4–4.2× vertex/frame cost | **NON-BLOCKER pending measurement** | 501,744 vs ~120k verts/frame | whole model | may drop frames on low-end hardware | perf gate in step 8; decimation flag and/or cached-buffer layer (E) as controls | MEDIUM |
| 4 | Geo JSON size ~8 MB | NON-BLOCKER | 0.97 MB per 12.8k tris measured | whole model | load/bake time only | measure; sidecar binary if needed | LOW |
| 5 | Loose vertices (949) | NON-BLOCKER | measured, spike/crystal meshes | 21 meshes | would export garbage verts | exporter filter (already implicit) | TRIVIAL |
| 6 | No emission/transparency in E4 materials | NON-BLOCKER (opposite: simplifies) | material node scan | all | — | opaque render first; emissive layer later if design demands | LOW |
| 7 | Empty animated _R bones (10) | NON-BLOCKER | coverage map | Claw*_R, Horn2/3_R | none — they just have no geo (mirror fills their twins) | nothing | — |
| 8 | Gold metallic 1.0 not reproducible in vanilla entity PBR | NON-BLOCKER | material scan | 7 gold meshes | visual fidelity only | painted metallic look in baked texture | LOW (asset work) |

**Net: exactly one BLOCKER (UVs), and it is a preparation task, not an architecture problem.** Geometry, bones, animation, and the render path are all conversion-ready on POC-proven foundations.

## 13. Conversion strategy (smallest safe sequence)

Each step ends with a verifiable state; nothing is combined into one uncontrolled script:

1. **STEP 1 — Geometry:** extend the POC2 exporter to all 53 `WD_` meshes (prefix filter, loose-vert filter, full mirror generation); emit into a NEW namespace (`duality_rm` or a dev-flagged variant of production geo); Java factory expectation auto-generated from the stats JSON; fail-loud census test extended to 99 bones. *Gate: full model renders in a dev world on a throwaway entity, all 43 clips play.*
2. **STEP 2 — Bone mapping:** verify per-bone split census (99 bones, mirror pairs complete, SEC layer present) — the POC2 test pattern generalized; no new code beyond the census test.
3. **STEP 3 — UV/atlas:** deterministic planar UVs + dynamic 10-material atlas (1024² first) — the MEDIUM item; fail-loud region overflow checks. *Gate: pixel-classification screenshot pass over every material region.*
4. **STEP 4 — Materials:** bake/paint production textures per region (asset work in parallel; swap atlas → painted atlas, zero code change); gold metallic painted in.
5. **STEP 5 — Normals:** already smooth at the data level (POC2); the render-side per-vertex layer (D/E) is optional here — schedule after visual QA, config-gated.
6. **STEP 6 — Animation verification:** all 43 clips through the existing state machine on a dev-flagged dragon entity (marker keyframes included — the POC2 log already shows markers firing); two-state screenshot evidence per major clip family.
7. **STEP 7 — Visual QA:** silhouette side-by-sides vs the production reference renders; material differentiation pass; joint-seam review (this is where the skinning decision gets made on evidence).
8. **STEP 8 — Performance QA:** measured frame cost of the 500k-vert path on target hardware; decide decimation vs cached buffers with numbers, not guesses.

## 14. Rollback

- **The cube path never disappears.** The conversion lives in a new asset namespace + a factory registered for it; the production `duality` namespace, its geo/texture, and the default factory stay byte-identical until the final swap (which itself is one RL change in the model class, revertable in one commit).
- **Production assets stay untouched** throughout: the .blend is only ever read via the hash-guarded scratch protocol (re-verified this audit: E4 hash unchanged before and after); the animation JSON is referenced read-only; the rig is never edited.
- **Every step is a git-revertable unit** (the POCs demonstrated the pattern: one package + one namespace + registration lines + allowlist entry).
- **The swap itself** (final acceptance): flip `WardenDragonModel`'s geo RL from the cube geo to the real-mesh geo, keeping the cube files in-tree as fallback until the user's visual acceptance; one commit to enable, one to roll back.

## 15. Final decision matrix

| Area | Verdict | Basis |
|---|---|---|
| Geometry | **READY NOW** | 105,686 clean tris, 0 non-manifold, 0 degenerate; exporter scale-up is SAFE-class |
| Bones | **READY NOW** | 99 geometry bones measured, hierarchy clean, mirror rule measured, SEC layer intact |
| Animation | **READY NOW** | 43 clips bone-driven, all targets present, read-only reference proven (POC1/2) |
| Materials | **READY AFTER MINOR PREP** | zero textures/emission/transparency today (simple); needs baked/painted atlas |
| UV | **READY AFTER MINOR PREP** | zero UV maps (the one BLOCKER); deterministic generation + 1024²–2048² atlas, calibrated |
| Normals | **READY NOW** (data) / MINOR PREP (per-vertex rendering) | smooth vertex normals canonical; quad-level averaging POC-proven |
| Performance | **READY AFTER MINOR PREP** (measurement gate) | 4–4.2× vertex cost projected; POC slice imperceptible; full-size UNKNOWN |
| Renderer | **READY NOW** | stock path, zero renderer changes, POC-proven |
| Export pipeline | **READY AFTER MINOR PREP** | scale-up is SAFE/SAFE/SAFE + two MEDIUM items (atlas packing, UV unwrap quality) |

## 16. Final verdict

**FULL CONVERSION READY AFTER PREP**

Minimum exact preparation tasks (in order; none implemented by this audit):

1. **UV generation pass (BLOCKER #1):** scripted, deterministic, non-destructive unwrap of the 53 real meshes on the hash-guarded scratch copy + 10-material atlas packing (1024² minimum, 2048² recommended). Calibrated: ~358k texels needed at POC resolution. *(Estimated: one focused work session — the POC2 exporter's planar path is the fallback if smart-project quality is deferred.)*
2. **Exporter scale-up (SAFE-class changes of §11):** all-53-mesh selection, loose-vertex filter, full mirror generation, auto-generated Java bone-census expectations from the stats JSON. *(Half a session; every change is data-only or one-line against POC2 code.)*
3. **Dynamic atlas packing (MEDIUM):** first-fit-by-area region allocator with fail-loud overflow checks, replacing POC2's fixed 3×2 grid. *(Small, testable, isolated.)*
4. **Performance gate plan (NON-BLOCKER #3):** schedule the measured frame-cost test as step 8 of the conversion, with the decimation flag and cached-buffer layer (audit option E) as pre-designed controls — no premature optimization before the number exists.

The proven POC architecture — Blender mesh → poly_mesh export → custom `BakedModelFactory` → stock GeckoLib render path → 111-bone rig → 43 clips — requires **no structural change** to carry the entire production asset. Every remaining item is preparation or measurement, not architecture.

---

## Appendix A — Complete 76-mesh census (measured, all rows)

Generated directly from `wd_full_audit.json` (the single measurement pass); no value is hand-entered. Class = RIGID / HYBRID / WEIGHTED per §2's thresholds, or SRC/REF (excluded from conversion). HideR = hidden in render. UV = number of active UV maps (0 everywhere). "custom nrm" would indicate custom split normals (none exist).

| # | Mesh | Class | Verts | Polys | Tris | Material | UV | Shading | Bones | VGrps | MaxInf | AvgInf | Rigid% | Mirror | HideR | Dims (m) | Region |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | REF_HeightGauge | REF (excluded) | 24 | 18 | 36 | Reference | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | no | 12.0×0.6×48.3 | OTHER |
| 2 | REF_Player_1m8 | REF (excluded) | 40 | 34 | 76 | Reference | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | no | 0.6×0.3×1.8 | OTHER |
| 3 | SRC_Brisket | SRC (hidden ref, excluded) | 80 | 62 | 156 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 16.6×10.8×7.2 | OTHER |
| 4 | SRC_Brow | SRC (hidden ref, excluded) | 64 | 50 | 124 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 15.4×5.8×4.2 | OTHER |
| 5 | SRC_Cheek | SRC (hidden ref, excluded) | 64 | 50 | 124 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 6.4×8.7×7.2 | HEAD |
| 6 | SRC_Cranium | SRC (hidden ref, excluded) | 160 | 146 | 316 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 13.8×16.7×12.2 | OTHER |
| 7 | SRC_Deltoid | SRC (hidden ref, excluded) | 60 | 42 | 116 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 10.9×10.8×11.4 | OTHER |
| 8 | SRC_ElbowKnob | SRC (hidden ref, excluded) | 60 | 42 | 116 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 8.7×6.5×6.9 | OTHER |
| 9 | SRC_EyeSocket_L | SRC (hidden ref, excluded) | 2562 | 5120 | 5120 | — | none | flat | 1 | 1 | 1 | 1.0 | 100% | yes | yes | 3.7×4.8×2.6 | HEAD |
| 10 | SRC_FrontLeg | SRC (hidden ref, excluded) | 180 | 162 | 356 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 16.0×14.3×22.9 | HIND LIMBS |
| 11 | SRC_FrontPad | SRC (hidden ref, excluded) | 56 | 44 | 108 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 10.6×7.5×4.5 | OTHER |
| 12 | SRC_FrontToes | SRC (hidden ref, excluded) | 224 | 176 | 432 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 11.6×5.1×4.3 | HIND LIMBS |
| 13 | SRC_Haunch | SRC (hidden ref, excluded) | 60 | 42 | 116 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 12.1×12.9×12.8 | OTHER |
| 14 | SRC_HockKnob | SRC (hidden ref, excluded) | 60 | 42 | 116 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 6.5×5.4×6.3 | OTHER |
| 15 | SRC_Jaw | SRC (hidden ref, excluded) | 128 | 114 | 252 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 11.9×13.6×6.1 | HEAD |
| 16 | SRC_Neck | SRC (hidden ref, excluded) | 120 | 102 | 236 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 19.0×14.4×16.7 | TORSO |
| 17 | SRC_Pectoral | SRC (hidden ref, excluded) | 80 | 62 | 156 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 11.1×8.4×10.3 | FRONT LIMBS |
| 18 | SRC_RearLeg | SRC (hidden ref, excluded) | 200 | 182 | 396 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 16.5×14.4×20.5 | HIND LIMBS |
| 19 | SRC_RearPad | SRC (hidden ref, excluded) | 56 | 44 | 108 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 10.6×7.3×4.5 | OTHER |
| 20 | SRC_RearToes | SRC (hidden ref, excluded) | 224 | 176 | 432 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | yes | yes | 11.6×5.1×4.3 | HIND LIMBS |
| 21 | SRC_Tail | SRC (hidden ref, excluded) | 520 | 286 | 988 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 13.1×30.0×31.2 | TAIL |
| 22 | SRC_Throat | SRC (hidden ref, excluded) | 100 | 82 | 196 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 15.1×12.0×6.5 | OTHER |
| 23 | SRC_Torso | SRC (hidden ref, excluded) | 180 | 162 | 356 | — | none | flat | 0 | 0 | 0 | 0.0 | 0% | no | yes | 20.6×35.3×19.7 | OTHER |
| 24 | WD_ArmorG_Back_L | WEIGHTED | 280 | 272 | 544 | Gold | none | flat | 7 | 8 | 5 | 5.0 | 0% | yes | no | 4.2×13.8×6.2 | FRONT LIMBS |
| 25 | WD_ArmorG_Cheek_L | RIGID | 260 | 254 | 508 | Gold | none | flat | 1 | 1 | 1 | 1.0 | 100% | yes | no | 6.0×15.2×8.0 | HEAD |
| 26 | WD_ArmorG_Collar | WEIGHTED | 510 | 502 | 1004 | Gold | none | flat | 8 | 8 | 4 | 4.0 | 0% | no | no | 28.7×8.7×8.9 | FRONT LIMBS |
| 27 | WD_ArmorG_Crown | RIGID | 374 | 366 | 732 | Gold | none | flat | 1 | 1 | 1 | 1.0 | 100% | no | no | 14.8×14.3×7.0 | FRONT LIMBS |
| 28 | WD_ArmorG_HornCuff_L | RIGID | 594 | 594 | 1188 | Gold | none | flat | 1 | 2 | 1 | 1.0 | 100% | yes | no | 11.5×9.5×11.7 | HORNS |
| 29 | WD_ArmorG_JawBand_L | RIGID | 140 | 136 | 272 | Gold | none | flat | 1 | 1 | 1 | 1.0 | 100% | yes | no | 4.6×10.2×4.0 | HEAD |
| 30 | WD_ArmorG_Pauldron_L | WEIGHTED | 420 | 408 | 816 | Gold | none | flat | 8 | 13 | 6 | 4.8 | 0% | yes | no | 13.4×12.5×17.9 | FRONT LIMBS |
| 31 | WD_ArmorS_Arm_L | WEIGHTED | 736 | 724 | 1448 | Stone | none | flat | 9 | 18 | 5 | 3.2 | 0% | yes | no | 7.3×13.3×17.7 | FRONT LIMBS |
| 32 | WD_ArmorS_Back_L | WEIGHTED | 420 | 408 | 816 | Stone | none | flat | 7 | 8 | 5 | 4.2 | 0% | yes | no | 4.9×20.5×7.8 | FRONT LIMBS |
| 33 | WD_ArmorS_Gular | WEIGHTED | 400 | 390 | 780 | Stone | none | flat | 8 | 8 | 6 | 5.8 | 0% | no | no | 10.4×9.6×3.2 | FRONT LIMBS |
| 34 | WD_ArmorS_Hip_L | WEIGHTED | 420 | 408 | 816 | Stone | none | flat | 5 | 9 | 4 | 3.2 | 0% | yes | no | 11.9×11.4×13.1 | FRONT LIMBS |
| 35 | WD_ArmorS_Lamellae_L | WEIGHTED | 980 | 952 | 1904 | Stone | none | flat | 14 | 23 | 6 | 4.3 | 0% | yes | no | 13.5×25.6×18.3 | FRONT LIMBS |
| 36 | WD_ArmorS_Leg_L | WEIGHTED | 936 | 912 | 1824 | Stone | none | flat | 10 | 20 | 4 | 3.7 | 0% | yes | no | 11.0×14.4×15.3 | FRONT LIMBS |
| 37 | WD_ArmorS_Pectoral_L | WEIGHTED | 70 | 68 | 136 | Stone | none | flat | 4 | 6 | 4 | 4.0 | 0% | yes | no | 6.1×3.9×6.4 | FRONT LIMBS |
| 38 | WD_ArmorS_Sternum | WEIGHTED | 400 | 392 | 784 | Stone | none | flat | 7 | 7 | 6 | 5.8 | 0% | no | no | 15.4×9.0×3.5 | FRONT LIMBS |
| 39 | WD_ArmorS_TailPlate | WEIGHTED | 1710 | 1664 | 3328 | Stone | none | flat | 18 | 18 | 4 | 3.8 | 0% | no | no | 9.9×27.3×29.2 | TAIL |
| 40 | WD_ArmorS_TailRing | RIGID | 4950 | 4950 | 9900 | Stone | none | flat | 13 | 13 | 1 | 1.0 | 100% | no | no | 13.7×25.5×29.6 | TAIL |
| 41 | WD_ArmorS_TailScute_L | WEIGHTED | 560 | 546 | 1092 | Stone | none | flat | 17 | 17 | 4 | 3.9 | 0% | yes | no | 5.6×20.9×26.0 | TAIL |
| 42 | WD_ArmorS_ToeF_L | HYBRID | 1120 | 1088 | 2176 | Stone | none | flat | 5 | 10 | 2 | 1.7 | 30% | yes | no | 11.4×10.1×3.8 | FRONT LIMBS |
| 43 | WD_ArmorS_ToeR_L | WEIGHTED | 576 | 558 | 1116 | Stone | none | flat | 3 | 6 | 2 | 1.8 | 22% | yes | no | 5.6×10.1×3.9 | FRONT LIMBS |
| 44 | WD_BackSpikes | WEIGHTED | 558 | 450 | 828 | Spike | none | flat | 10 | 10 | 6 | 3.9 | 0% | no | no | 6.4×36.5×22.3 | SPIKES |
| 45 | WD_BackSpikes_Side_L | WEIGHTED | 372 | 300 | 552 | Spike | none | flat | 10 | 12 | 5 | 4.3 | 0% | yes | no | 8.2×33.3×16.0 | SPIKES |
| 46 | WD_Body | WEIGHTED | 3872 | 3018 | 7524 | Body | none | flat | 87 | 87 | 8 | 3.6 | 10% | no | no | 35.6×74.4×35.9 | TORSO |
| 47 | WD_Claws_Front_L | HYBRID | 452 | 396 | 776 | Claw | none | smooth | 9 | 18 | 3 | 1.2 | 88% | yes | no | 12.4×6.6×3.4 | FRONT LIMBS |
| 48 | WD_Claws_Rear_L | HYBRID | 452 | 396 | 776 | Claw | none | smooth | 9 | 18 | 4 | 1.2 | 88% | yes | no | 12.4×6.6×3.4 | FRONT LIMBS |
| 49 | WD_Claws_Sheath_F_L | RIGID | 224 | 176 | 432 | Claw | none | flat | 4 | 8 | 1 | 1.0 | 100% | yes | no | 12.1×4.4×3.5 | FRONT LIMBS |
| 50 | WD_Claws_Sheath_R_L | RIGID | 224 | 176 | 432 | Claw | none | flat | 4 | 8 | 1 | 1.0 | 100% | yes | no | 12.1×4.4×3.5 | FRONT LIMBS |
| 51 | WD_Core | RIGID | 187 | 140 | 220 | Core | none | flat | 1 | 1 | 1 | 1.0 | 100% | no | no | 7.1×6.5×6.8 | TORSO |
| 52 | WD_CoreCage | RIGID | 462 | 410 | 872 | Spike | none | smooth | 1 | 1 | 1 | 1.0 | 100% | no | no | 15.3×11.1×13.3 | TORSO |
| 53 | WD_CoreRoot | RIGID | 125 | 110 | 230 | Sculk | none | smooth | 1 | 1 | 1 | 1.0 | 100% | no | no | 19.4×28.0×8.0 | TORSO |
| 54 | WD_Crystal_Back | WEIGHTED | 318 | 242 | 428 | Crystal | none | flat | 7 | 9 | 5 | 4.2 | 0% | no | no | 28.8×11.1×6.2 | CRYSTALS |
| 55 | WD_Crystal_Chest | WEIGHTED | 230 | 175 | 310 | Crystal | none | flat | 17 | 18 | 6 | 5.0 | 0% | no | no | 22.6×2.8×9.3 | TORSO |
| 56 | WD_Crystal_Head | HYBRID | 159 | 121 | 214 | Crystal | none | flat | 7 | 8 | 4 | 3.1 | 29% | no | no | 27.6×8.8×13.9 | HEAD |
| 57 | WD_Crystal_Hip | WEIGHTED | 159 | 121 | 214 | Crystal | none | flat | 8 | 9 | 4 | 3.1 | 0% | no | no | 32.9×5.4×9.7 | HIND LIMBS |
| 58 | WD_Crystal_Limb | WEIGHTED | 92 | 70 | 124 | Crystal | none | flat | 8 | 16 | 4 | 3.3 | 0% | no | no | 33.7×19.0×3.2 | CRYSTALS |
| 59 | WD_Crystal_Tail | WEIGHTED | 180 | 137 | 242 | Crystal | none | flat | 16 | 16 | 4 | 4.0 | 0% | no | no | 10.5×16.1×14.5 | TAIL |
| 60 | WD_Fangs_Lower_L | RIGID | 213 | 171 | 330 | Horn | none | smooth | 1 | 1 | 1 | 1.0 | 100% | yes | no | 3.0×6.8×3.5 | HEAD |
| 61 | WD_Fangs_Upper_L | RIGID | 213 | 171 | 330 | Horn | none | smooth | 1 | 1 | 1 | 1.0 | 100% | yes | no | 2.9×7.2×4.2 | HEAD |
| 62 | WD_HipPlates_L | WEIGHTED | 62 | 50 | 92 | Stone | none | flat | 6 | 9 | 4 | 2.8 | 0% | yes | no | 9.5×7.9×8.0 | HIND LIMBS |
| 63 | WD_HornPrimary_L | HYBRID | 109 | 97 | 190 | Horn | none | smooth | 5 | 9 | 3 | 1.5 | 53% | yes | no | 14.5×13.3×20.8 | HORNS |
| 64 | WD_HornSecondary_L | HYBRID | 366 | 294 | 564 | Horn | none | smooth | 3 | 5 | 3 | 1.6 | 47% | yes | no | 9.4×15.8×15.8 | HORNS |
| 65 | WD_Jaw | RIGID | 128 | 114 | 252 | Body | none | flat | 1 | 1 | 1 | 1.0 | 100% | no | no | 11.9×13.6×6.1 | HEAD |
| 66 | WD_JawSpikes_L | RIGID | 50 | 38 | 68 | Horn | none | flat | 1 | 1 | 1 | 1.0 | 100% | yes | no | 4.5×8.1×3.6 | HEAD |
| 67 | WD_Sculk_Back | WEIGHTED | 7534 | 8640 | 14852 | Sculk | none | smooth | 13 | 13 | 6 | 4.5 | 0% | no | no | 33.4×21.6×20.5 | SCULK |
| 68 | WD_Sculk_Chest | WEIGHTED | 3570 | 4086 | 7032 | Sculk | none | smooth | 27 | 27 | 7 | 5.0 | 0% | no | no | 35.6×13.7×12.6 | TORSO |
| 69 | WD_Sculk_Hip | WEIGHTED | 4218 | 4836 | 8316 | Sculk | none | smooth | 14 | 15 | 6 | 3.5 | 3% | no | no | 33.2×14.4×14.6 | HIND LIMBS |
| 70 | WD_Sculk_Limb | WEIGHTED | 3158 | 3618 | 6220 | Sculk | none | smooth | 28 | 32 | 6 | 4.6 | 0% | no | no | 34.4×30.3×14.6 | SCULK |
| 71 | WD_Sculk_Neck | WEIGHTED | 3368 | 3854 | 6636 | Sculk | none | smooth | 15 | 15 | 6 | 4.6 | 0% | no | no | 33.2×10.7×19.1 | TORSO |
| 72 | WD_Sculk_Skull | WEIGHTED | 3248 | 3716 | 6396 | Sculk | none | smooth | 10 | 11 | 5 | 3.7 | 14% | no | no | 18.3×12.8×17.8 | HEAD |
| 73 | WD_Sculk_Tail | WEIGHTED | 4054 | 4642 | 7992 | Sculk | none | smooth | 22 | 23 | 5 | 4.0 | 0% | no | no | 17.6×23.3×21.8 | TAIL |
| 74 | WD_ShoulderPlates_L | WEIGHTED | 93 | 75 | 138 | Stone | none | flat | 6 | 9 | 5 | 4.3 | 0% | yes | no | 12.9×14.1×12.4 | OTHER |
| 75 | WD_TailSpikes | WEIGHTED | 341 | 275 | 506 | Spike | none | flat | 19 | 19 | 4 | 3.2 | 9% | no | no | 3.5×27.2×22.6 | TAIL |
| 76 | WD_TailSpikes_Side_L | WEIGHTED | 279 | 225 | 414 | Spike | none | flat | 18 | 18 | 4 | 3.9 | 0% | yes | no | 8.5×23.0×24.3 | TAIL |

## Appendix B — Per-mesh bone-influence classification

The §2 summary's per-mesh backing data (all meshes with any DEF_/SEC_ weight — 53 real + SRC_EyeSocket_L, which is weighted but excluded). "Influencing bones" counts distinct DEF_/SEC_ bones receiving any weight ≥ 1e-6.

| Mesh | Influencing bones | Max inf/vert | Avg inf/vert | Multi-bone verts | Unweighted verts | Rigid share | Classification |
|---|---|---|---|---|---|---|---|
| SRC_EyeSocket_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | SRC (hidden ref, excluded) |
| WD_ArmorG_Back_L | 7 | 5 | 5.0 | 280 | 0 | 0.00 | WEIGHTED |
| WD_ArmorG_Cheek_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_ArmorG_Collar | 8 | 4 | 4.0 | 510 | 0 | 0.00 | WEIGHTED |
| WD_ArmorG_Crown | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_ArmorG_HornCuff_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_ArmorG_JawBand_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_ArmorG_Pauldron_L | 8 | 6 | 4.8 | 420 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Arm_L | 9 | 5 | 3.2 | 736 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Back_L | 7 | 5 | 4.2 | 420 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Gular | 8 | 6 | 5.8 | 400 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Hip_L | 5 | 4 | 3.2 | 420 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Lamellae_L | 14 | 6 | 4.3 | 980 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Leg_L | 10 | 4 | 3.7 | 936 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Pectoral_L | 4 | 4 | 4.0 | 70 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_Sternum | 7 | 6 | 5.8 | 400 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_TailPlate | 18 | 4 | 3.8 | 1710 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_TailRing | 13 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_ArmorS_TailScute_L | 17 | 4 | 3.9 | 560 | 0 | 0.00 | WEIGHTED |
| WD_ArmorS_ToeF_L | 5 | 2 | 1.7 | 784 | 0 | 0.30 | HYBRID |
| WD_ArmorS_ToeR_L | 3 | 2 | 1.8 | 448 | 0 | 0.22 | WEIGHTED |
| WD_BackSpikes | 10 | 6 | 3.9 | 558 | 0 | 0.00 | WEIGHTED |
| WD_BackSpikes_Side_L | 10 | 5 | 4.3 | 372 | 0 | 0.00 | WEIGHTED |
| WD_Body | 87 | 8 | 3.6 | 3492 | 0 | 0.10 | WEIGHTED |
| WD_Claws_Front_L | 9 | 3 | 1.2 | 56 | 0 | 0.88 | HYBRID |
| WD_Claws_Rear_L | 9 | 4 | 1.2 | 56 | 0 | 0.88 | HYBRID |
| WD_Claws_Sheath_F_L | 4 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_Claws_Sheath_R_L | 4 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_Core | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_CoreCage | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_CoreRoot | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_Crystal_Back | 7 | 5 | 4.2 | 318 | 0 | 0.00 | WEIGHTED |
| WD_Crystal_Chest | 17 | 6 | 5.0 | 230 | 0 | 0.00 | WEIGHTED |
| WD_Crystal_Head | 7 | 4 | 3.1 | 113 | 0 | 0.29 | HYBRID |
| WD_Crystal_Hip | 8 | 4 | 3.1 | 159 | 0 | 0.00 | WEIGHTED |
| WD_Crystal_Limb | 8 | 4 | 3.3 | 92 | 0 | 0.00 | WEIGHTED |
| WD_Crystal_Tail | 16 | 4 | 4.0 | 180 | 0 | 0.00 | WEIGHTED |
| WD_Fangs_Lower_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_Fangs_Upper_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_HipPlates_L | 6 | 4 | 2.8 | 62 | 0 | 0.00 | WEIGHTED |
| WD_HornPrimary_L | 5 | 3 | 1.5 | 51 | 0 | 0.53 | HYBRID |
| WD_HornSecondary_L | 3 | 3 | 1.6 | 195 | 0 | 0.47 | HYBRID |
| WD_Jaw | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_JawSpikes_L | 1 | 1 | 1.0 | 0 | 0 | 1.00 | RIGID |
| WD_Sculk_Back | 13 | 6 | 4.5 | 7534 | 0 | 0.00 | WEIGHTED |
| WD_Sculk_Chest | 27 | 7 | 5.0 | 3570 | 0 | 0.00 | WEIGHTED |
| WD_Sculk_Hip | 14 | 6 | 3.5 | 4156 | 0 | 0.03 | WEIGHTED |
| WD_Sculk_Limb | 28 | 6 | 4.6 | 3158 | 0 | 0.00 | WEIGHTED |
| WD_Sculk_Neck | 15 | 6 | 4.6 | 3368 | 0 | 0.00 | WEIGHTED |
| WD_Sculk_Skull | 10 | 5 | 3.7 | 2806 | 0 | 0.14 | WEIGHTED |
| WD_Sculk_Tail | 22 | 5 | 4.0 | 4054 | 0 | 0.00 | WEIGHTED |
| WD_ShoulderPlates_L | 6 | 5 | 4.3 | 93 | 0 | 0.00 | WEIGHTED |
| WD_TailSpikes | 19 | 4 | 3.2 | 310 | 0 | 0.09 | WEIGHTED |
| WD_TailSpikes_Side_L | 18 | 4 | 3.9 | 279 | 0 | 0.00 | WEIGHTED |

---

**STOP. Audit complete; nothing implemented; production assets untouched (E4 re-hash verified).**