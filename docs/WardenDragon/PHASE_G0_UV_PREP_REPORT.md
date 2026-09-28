# Warden Dragon — Phase G0 UV Preparation Report

**Phase:** PRE-CONVERSION UV / TEXTURE PREP ONLY
**Date:** 2026-09-07
**Authoritative production asset:** `C:\Users\Hoan Thien\WardenDragon\warden_dragon_phaseE4_animation_polish.blend`
**Scratch asset:** `C:\Users\Hoan Thien\WardenDragon\warden_dragon_phaseG0_uvprep.blend`

## 1. Executive Summary
Phase G0 resolved the sole readiness blocker identified by `FULL_CONVERSION_READINESS_AUDIT.md`: all 76 mesh objects now have usable `UVAtlas` data in the scratch asset. The 53 `WD_*` production-render meshes use a deterministic 2048² atlas plan; the 21 hidden `SRC_*` sculpt/reference meshes and two `REF_*` scale helpers have deterministic private UVs but remain excluded from the production atlas. Geometry, topology, transforms, material assignments, modifiers, vertex groups, weights, the 111-bone rig, all 43 actions, markers, keys, and NLA structure match the immutable E4 source under deterministic digests. The seven-mesh seam-aware conversion and live stock-GeckoLib render regressions passed. No full conversion or final Minecraft asset was created.

## 2. Source Integrity
The immutable production E4 was hashed before opening the scratch and again after all work. Both fingerprints are 40,192,979 bytes and SHA-256 `41c4a596a46835f03a2698036e434846cdce3a16cdb201e0b814c1abfd2ec497`. The final independent rehash on 2026-09-07 produced the same result: **production unchanged**.

## 3. Scratch Asset
The versioned scratch is `C:\Users\Hoan Thien\WardenDragon\warden_dragon_phaseG0_uvprep.blend`, created from E4 and saved only after UV operations. Final size: 42,206,019 bytes. Final SHA-256: `857a05a083bbde03f4bae749ec401608cc4af5b30016707a353e0219c20f5c8a`. Blender: 5.2.1 LTS (`9e2066aef7ef`, 2026-08-25 build). No prior phase file was overwritten.

## 4. 76-Mesh UV Census
The pre-state census contains 76 mesh objects, 60,228 vertices, 64,172 polygons, and 116,118 fan triangles. It records object/mesh name, material, vertex/polygon/triangle counts, dimensions, UV state, mirror state, and hide-render state for every row. The result was exactly **76/76 with zero UV layers**. Classification: 53 production-render `WD_*`, 21 hidden `SRC_*`, and two `REF_*` helpers. The full 76-row census is embedded in `phase_g0_uvprep.json` under `uv_census.before.rows`; the independently captured source rows remain in `wd_g0_step1.json` (SHA-256 `da923930d09baa28721c3d337e15254929dad90fb83561a344e671d60515021e`). Post-state coverage is **76/76**. The 23 helper/reference objects satisfy the literal all-mesh UV gate without contaminating the nine-family production atlas.

## 5. UV Strategy
The unwrap was deterministic and class-aware: SMART for body shells, organic sheets, and general armor; SPHERE for primary/secondary horns, spikes, and crystals; CYLINDER for cuffs, claw sheaths, and tail parts. No modifier was applied and no geometry was destructively changed. UVs were normalized by measured surface area, repaired for collapsed/sub-texel islands, then deterministically packed. Helpers use face-local deterministic grid cells chosen from the best projection axis; projected degeneracy falls back to a regular polygon.

## 6. UV Quality Results
Production result: 53/53 in atlas, 3,711 islands, zero conservative bounding-box overlaps, zero zero-area islands, zero degenerate bounds, and 702 collapsed/sub-texel islands repaired. Summed UV polygon area is 0.149909877093; summed island bounding area is 0.215692; weighted polygon/bbox utilization is 69.5018%, and mean per-mesh utilization is 74.1670%. The measured density-ratio range is `2.00e-08`–`8.626e-05`; the broad extremes are tiny repaired debris/sliver islands, chiefly on `WD_Sculk_Skull`, not missing or overlapping UVs.

There are 124 islands over 8:1 across 22 meshes. They are positive-area, in-atlas, non-overlapping topology-shaped strips (tail rings/scutes/plates, spikes, sheaths, core ribs/roots, and organic slivers), so they are accepted rather than silently discarded:

| Mesh | Count | Maximum aspect |
|---|---:|---:|
| WD_ArmorG_Collar | 3 | 19.962 |
| WD_ArmorG_HornCuff_L | 1 | 12.547 |
| WD_ArmorS_Gular | 3 | 15.611 |
| WD_ArmorS_Lamellae_L | 3 | 12.581 |
| WD_ArmorS_Pectoral_L / WD_ArmorS_Sternum | 2 | 9.941 / 8.446 |
| WD_ArmorS_TailPlate / WD_ArmorS_TailRing | 30 | 45.457 / 34.440 |
| WD_ArmorS_TailScute_L | 6 | 68.396 |
| WD_BackSpikes / WD_Body | 4 | 8.170 / 15.685 |
| WD_Claws_Sheath_F_L / WD_Claws_Sheath_R_L | 4 | 12.501 / 12.501 |
| WD_CoreCage / WD_CoreRoot | 14 | 13.645 / 28.397 |
| WD_Sculk_Back / WD_Sculk_Chest | 14 | 14.945 / 11.889 |
| WD_Sculk_Hip / WD_Sculk_Neck / WD_Sculk_Skull | 15 | 20.699 / 8.229 / 12.469 |
| WD_Sculk_Tail / WD_TailSpikes | 25 | 79.500 / 12.451 |

## 7. Atlas Packing Plan
Recommendation: **2048×2048**, with a four-pixel margin and two-pixel minimum island-side target. The final pack scale is approximately 0.38742 and effective post-pack density approximately 15.268 texels/m². Every one of the 53 production rows—including material family, island count, UV bounding region, atlas coordinates, estimated area share, and density—is in `phase_g0_uvprep.json.atlas.plan`.

A constraint-preserving dry run proves 1024² infeasible: retaining a two-pixel minimum requires 2× uniform scale, yielding 0.862764 raw scaled bounding area before margins; the conservative shelf pack fails after 105/3,711 islands. At 2048², scale 1× packs 3,711/3,711 and is feasible. The actual deterministic atlas envelope is approximately 88.50% (`maxU 0.99994 × maxV 0.88504`); the separate dry-run shelf estimate is 0.934178 (93.4178%). They differ because the latter conservatively repacks only island bounds with its own shelf order and must not be presented as actual UV polygon utilization.

## 8. Material Preservation
Production families remain distinct: Stone, Sculk, Gold, Crystal, Horn, Spike, Claw, Body, and Core (`WD_M_*`). `WD_M_Reference` remains helper/reference-only on `REF_HeightGauge` and `REF_Player_1m8`; it is not a production-atlas member. No material slot was collapsed or reassigned.

## 9. Geometry Integrity
Production-to-scratch deterministic digests match for geometry/topology, weights, transforms, and materials/modifiers. Counts remain 76 meshes, 60,228 vertices, 64,172 polygons, and 116,118 fan triangles. Dimensions, object transforms, vertex-group names, bone weights, and mirror modifiers are unchanged. Changed digests: none.

## 10. Rig Integrity
The 111-bone hierarchy is unchanged. Parent relationships, head/tail positions, deform flags, and complete local matrices match digest `23fb720a2c533dd74f5f5b0fcd44d76753fbc07c71d2d2b0aaef8ce95636fcfd`. Vertex-group and weight digest: `29a10fc6c3565c70ec35b21fdd9bf1e73ee6d62f7c104c1556e89e24549f2b5c`.

## 11. Animation Integrity
All 43 actions remain: eight E1 and 35 E2. Deterministic comparison covers action/frame range, cyclic state, all 5,199 F-curves, all 389,138 keyframes, interpolation and handles, and all 156 pose markers. Action digest: `fe3a658d6345b5c38420e6fff684344669ef19296645fb51eb45d36f076b3248`. NLA remains 43 tracks/43 strips with digest `012560fda7b1f8f4c255e66a48fcd6875a175bef247ca27af028ecd0914a1c4c`. No curves were added or removed.

## 12. 7-Mesh Conversion Regression
Subset: `WD_Sculk_Skull`, `WD_HornPrimary_L`, `WD_ArmorG_HornCuff_L`, `WD_ArmorG_Collar`, `WD_ArmorS_TailScute_L`, `WD_Crystal_Tail`, and `WD_Jaw`. Export deduplicated by `(vertexIndex,u,v)`, preserving seams, smooth normals, dominant-bone assignments, material identity, and mirrored winding/bones. Results: 5,329 source vertices; 1,103 triangles, 4,586 quads, 17 n-gons; zero dropped triangles; 12,834 converted fan triangles; 9,528 seam-split UV/vertex pairs; 51,336 rendered vertices; 23 mesh-carrying bones; six material families. Live log: `[RealMeshMultiPOC] baked 12834 real-mesh quads (51336 rendered vertices) across 23 bones incl. 1695 mirror-bone quads, through the stock render path`.

Two live frames visually confirm the head/neck assembly, tail scutes, tail crystal, bilateral output, smooth real geometry, bone motion, and stock GeckoLib rendering. Screenshot A SHA-256: `d125d2f3d1c7343bb13f25cdb056e2303660ff4e216e977c09115f2755aec20b`; B: `4a39a3a60664dfd02a339693739a59ffee1d405d1a5d7f6de7ac2fb45340c240`. Full-frame hue counts are recorded only as supplemental evidence because sky/clouds contaminate Stone/Body classification. The runtime bake line and visual inspection are authoritative.

## 13. Performance Preview
Representative subset: 12,834 exported fan triangles, 9,528 seam-split vertices, 51,336 rendered vertices, 23 mesh-carrying bones, and a 1,144,755-byte real-UV preview geo. Frame time: **UNKNOWN**. CPU time: **UNKNOWN**. Render time: **UNKNOWN**. Memory: **UNKNOWN**. No values were inferred and no optimization was performed. Compared with the earlier real-mesh POC, triangle/rendered-vertex totals are unchanged; seam-correct UVs increase exporter vertices from the restored 6,889 pre-seam baseline to 9,528. The current cube model is not numerically comparable because no equivalent runtime capture was available.

## 14. Remaining Risks
**MEDIUM:** full 53-mesh performance remains unmeasured because full conversion was prohibited; measure only in the conversion phase. **LOW:** 124 narrow topology-shaped islands and tiny repaired Sculk debris may need artist review during final texture painting, but none fail usability tests. **LOW:** screenshot color classification has environmental false positives. There is no unresolved HIGH-risk G0 issue.

## 15. Full Conversion Readiness Gate
| Gate | Result |
|---|---|
| 76/76 usable UVs; deterministic atlas | PASS |
| No unacceptable UV-quality failures | PASS |
| Material identities preserved; helpers excluded | PASS |
| Geometry, transforms, groups, weights, mirrors unchanged | PASS |
| 111-bone rig unchanged | PASS |
| 43 actions, markers, keys, and NLA unchanged | PASS |
| Seven-mesh real-UV conversion and live render | PASS |
| Immutable production hash unchanged | PASS |
| No unresolved HIGH-risk issue | PASS |

## 16. Rollback Procedure
Delete or archive only `warden_dragon_phaseG0_uvprep.blend` and regenerate it by copying the immutable E4 file, verifying the source hash, then rerunning the deterministic G0 scripts. Never save over E4. The repository reports and external evidence are non-runtime artifacts; removing them does not mutate production or game assets.

## 17. SHA256 Evidence
Production before/final: `41c4a596a46835f03a2698036e434846cdce3a16cdb201e0b814c1abfd2ec497`; scratch final: `857a05a083bbde03f4bae749ec401608cc4af5b30016707a353e0219c20f5c8a`. Machine evidence: step 1 `da923930d09baa28721c3d337e15254929dad90fb83561a344e671d60515021e`; step 2c `787595c752a127ebc5e5ade7f0364bb0f099953fafcd04966385bcf82785b8ba`; step 3c `82667bfd5e3144010d59cc484b276189bf628566da3deac1ecc77838a1358fd7`; step 4 `b0018030ccf3d864429e124cc5b7cc7a52d9e109ce5a422efde4f22f899dd157`; step 5 `d44e173540f7fde5f9d74e7b77c475b78a5b3734353f80bfc06a49099e098510`; step 6 `e3ff5462f611b01f42f59853a470c6aea1b239d21b1c3d82e0040ab96eba884f`. The restored pre-G0 resource baseline is 968,497-byte geo SHA-256 `a9957b29e9ae18dfa3ff144a7fe84d0ed9d4c2526f63f604c5270d0a3b4b9740` and 6,734-byte texture SHA-256 `272fc9a426c40823b99f3a146e466a10f2c192c2c855da337fdf532e1cf23a2f`. Targeted `RealMeshMultiPocTest` completed with `BUILD SUCCESSFUL in 23s`; the live dev-client run completed successfully with the required refmap remapping.

READY_FOR_FULL_CONVERSION
