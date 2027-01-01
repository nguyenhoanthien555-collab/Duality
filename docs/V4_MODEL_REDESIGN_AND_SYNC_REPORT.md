# Duality v4.1+ Model Redesign, Emissive Glow Fix & Attack-Sync Report

**Completed:** 2027-01-02 00:39 +07:00  
**Scope:** Elemental Wisp (all 7 biome variants), Umbral Stalker, Solar Sentinel, Astral Acolyte, Dawn Seraph (Solariel), Solar Pylon, and Warden Dragon (`g1_skinning` weighted mesh + textures + shader).  
**Excluded (Untouched):** The Arbiter and all vanilla Minecraft mobs/bosses.  
**Backup Baseline Preserved:** `E:\project\Duality\Duality-before-20270101-231314.zip` (`3,277` entries, `25,876,675` bytes, untouched).

---

## 1. Current State & Summary of Improvements

All 7 in-scope entity families have passed full automated contract verification, full repository `gradlew test build --offline`, and real 10-scene in-game Minecraft Forge client visual + FPS verification (`DualityQA2319`, `qa_v4`).

### A. Root-Cause Emissive Cutout Fix (`V4SelectiveGlowLayer` & Glowmask Hygiene)
- **Root Cause Identified:** GeckoLib 4's `AutoGlowingTexture` (`GeoGlowingTextureMeta.fromExistingImage`) flags every pixel with non-zero 32-bit RGBA — including `alpha == 0` pixels carrying non-zero RGB — and calls `baseImage.setPixelRGBA(x, y, 0)` on the base texture, punching permanent transparent holes into Dawn Seraph's golden-tipped outer feathers (`102,656` dirty pixels), Umbral Stalker's void-scythe blades (`51,456` dirty pixels), and all 7 Elemental Wisps' wings (`33,134` dirty pixels each), as well as creating transparent holes whenever glow passes are distance-culled.
- **Fix Applied:**
  - Updated `V4SelectiveGlowLayer.java` to override `getRenderType` with `RenderType.entityTranslucentEmissive(toGlowmaskLocation(baseTex), false)` and skip missing glowmasks cleanly without invoking `AutoGlowingTexture` or mutating base textures.
  - Zeroed RGB on all `alpha == 0` pixels across all 12 in-scope `*_glowmask.png` textures.
  - Added regression guard `V4SelectiveGlowLayerTest.java` enforcing clean RGBA and non-destructive emissive rendering across all 12 in-scope entity glowmasks.

### B. V4 Sculpted Geometry & Silhouette Polish (`tools/v4/` + `assets/duality_v4/geo/entity/`)
- **Lifted Low-Poly Caps (`tools/v4/aaa_mesh_lib.py`):** Increased curved lathe/cloth/spline/torus/feather smoothness, added `add_rounded_cap(...)` for seamless organic joints, and corrected `_add_grid` radial outward normals per ring. Added `--geo-only` to v4 builders so synced `.animation.json` files are never overwritten.
- **7 Distinct Elemental Wisp Biome Geometries (`tools/v4/build_wisp_variants.py`):**
  - Shared 11-bone rig (`rig=EXACT`, `<= 1,200` tris per variant, `0` duplicate/degenerate tris, `0` out-of-bounds UVs):
  - `elemental_wisp` (fire, `1,104` tris), `elemental_wisp_water` (`920`), `elemental_wisp_ice` (`828`), `elemental_wisp_lightning` (`1,104`), `elemental_wisp_earth` (`1,096`), `elemental_wisp_nature` (`1,032`), `elemental_wisp_wind` (`1,104`).
- **Umbral Stalker (`umbral_stalker.geo.json`, 23 bones, `6,780` tris, `rig=EXACT`):** Muscular digitigrade thighs/shins/ankles with smooth rounded hip/knee/hock/shoulder/elbow caps, grounded 3-claw talons, broad crescent void-scythe blades angled to read from both front and side slashes, forward-seated glowing violet eyes.
- **Solar Sentinel (`solar_sentinel.geo.json`, 24 bones, `9,704` tris, `rig=EXACT`):** Rounded articulated elbows and gauntlets replacing faceted octahedra, curved kite greatshield seated flush onto the left forearm, fluted lance and cathedral pauldrons trimmed for crowd performance.
- **Astral Acolyte (`astral_acolyte.geo.json`, 15 bones, `5,720` tris, `rig=EXACT`):** Tailored midnight-indigo ceremonial shoulder mantle with curved gold filigree and astrolabe brooch (replacing flat front wedge), tapered bell sleeves, smooth hands, pleated ivory bell-robe, starry hood, and armillary halo.
- **Dawn Seraph / Solariel (`dawn_seraph.geo.json`, 32 bones, `15,356` tris, `rig=EXACT`):** 6 lush, wide, layered golden-ivory feathered wings, rounded shoulder caps and palms, clean double-sided elimination on layered drapes.
- **Solar Pylon (`solar_pylon.geo.json`, 9 bones, `3,104` tris, `rig=EXACT`):** Smooth lotus petals and circular armillary gimbal rings.
- **Smooth Shading (`SculptedNormals.java` + `V4FastCubeRenderer.java`):** Crease-aware per-vertex smooth normal baking across all 6 v4 entity families with unit tests (`SculptedNormalsTest.java`).

### C. Warden Dragon Topology-Preserving Refinement, Cave Readability & Shader Reload (`tools/warden_dragon/refine_warden_dragon.py`)
- **Contract Preserved:** Exact `111` bones, `39,960` unique deduplicated vertices, `40,583` triangles, `80` objects, exact bone weights, exact 4-decimal left/right mirror symmetry (`#generated_mirror`), canonical SHA-256 component digests (`vertices`, `texture_sha256`, `geo_sha256`), and synced `docs/WardenDragon/phase_g1_conversion_manifest.json` (rollback `assets/duality/...` texture untouched).
- **Geometry & Materials:** Reflection-invariant Taubin smoothing on jagged shoulder/hip/neck/back sculk and angular armor/jaw/horns; crease-preserving smooth vertex normals across all 80 objects; repainted `2048×2048` `warden_dragon.png` & `warden_dragon_glow.png` with daylight slate/temple-gold value separation and subtle cave-readable rim sheen on horns, stone bevels, gold collar, claws, and dorsal spikes.
- **Shader Reload Fix (`GpuSkinningPipeline.java`):** Refreshes the `g1_skinning` shader program cleanly whenever `WeightedMeshReloadListener` increments `snapshot.generation()` (e.g., on `F3+T` resource reload).

### D. Attack-Animation Synchronization & Solariel VFX Readability
- **Synchronized Timelines:** Audited and verified `MobAttackTiming`, `TimedMeleeGoal`, `SolarielTiming`, `SolarielVfxPacket`, `V4MobVfxPacket`, `V4MobVfxRenderer`, `DawnSeraphEntity`, `SolarPylonEntity`, `WardenDragonEntity`, and `WardenDragonVfxRenderer` along with all 6 synced `.animation.json` clips.
- **Safety & Readability Fixes:**
  - `ElementalWispEntity`: Added null-guards on `boltTarget`/`boltDestination` and nova VFX cancellation in `die()`.
  - `DawnSeraphVfxRenderer`: Raised Dawn Judgment & Phase Push central columns above Solariel's halo (`oy + 4.6F` / `oy + 3.4F`) and widened/slimmed Aegis Dome rings so her face, crown, and chest stay unobscured during combat.
  - Added `SolarielVfxPacketTest.java` validating timing/legacy packet round-trip contracts.

---

## 2. Live In-Game Verification & Benchmarks (`DualityQA2319`, `qa_v4`)

Verified via real Forge 1.20.1 client (`.\gradlew runClient --offline -Pduality_quickPlay=QA`) with 10 scenes (`n=160` measured frames after 80 warmup frames per scene, `0` mod errors, `WD_G1_GPU_SKINNING shader 'g1_skinning' ready: 111 bones, stride 64 bytes`):

| Scene | Description | `qa_v3` p50 / p95 (ms) | `qa_v4` p50 / p95 / p99 (ms) | Visual Result |
| --- | --- | --- | --- | --- |
| 0 | Warden Dragon (daylight 3/4) | 5.67 / 14.86 | **3.90 / 10.88 / 15.10** | Smooth horns, clean basalt/gold separation, symmetric |
| 1 | Warden Dragon (dark cave `0x00100010`) | 3.00 / 8.73 | **2.69 / 8.44 / 9.95** | Horns, gold collar, claws & cyan sculk clearly readable |
| 2 | 20 mixed custom mobs (Stalker/Sentinel/Acolyte) | 27.40 / 32.20 | **17.60 / 23.94 / 25.24** | Clean silhouettes, solid scythes, -36% p50 / -26% p95 |
| 3 | Solariel + 4 Solar Pylons + live Aegis & Judgment VFX | 6.19 / 12.69 | **5.23 / 10.90 / 11.94** | 6 solid feathered wings, unobscured face/chest |
| 4 | All 7 Elemental Wisp biome variants | 3.81 / 9.29 | **3.20 / 8.47 / 9.61** | 7 distinct sculpted spirits, zero cutout holes |
| 5 | Stalker (`slash`), Sentinel (`sweep`), Acolyte (`starfall`) | 5.43 / 11.32 | **4.05 / 9.93 / 10.79** | Broad scythe slash, clean gauntlets/shield/mantle |
| 6 | Rear 3/4 turnaround (Stalker/Sentinel/Acolyte/Solariel) | 7.50 / 13.77 | **5.91 / 11.77 / 12.44** | Clean rear wings, capes, starry cloak, dorsal spine |
| 7 | Distant open-sky Warden Dragon (`z=46`) | 2.29 / 5.92 | **1.70 / 2.21 / 8.49** | Unoccluded distant silhouette, clean fog |
| 8 | Dark cave lighting check (`0x00200020`, 4 v4 heroes) | 7.21 / 13.38 | **5.99 / 11.97 / 12.07** | Solid silhouettes with crisp emissive accents |
| 9 | Warden Dragon hurt flash (`hurtTime=8`) + `roar` pose | — | **1.85 / 2.28 / 8.18** | Crisp crimson hurt overlay in `g1_skinning` shader |

---

## 3. Build & Automated Test Verification

- Command: `.\gradlew test build --offline`
- Result: **`BUILD SUCCESSFUL in 49s`**
- JUnit Summary: **`311` suites / `2,232` tests (`2,213` passed, `19` skipped, `0` failures, `0` errors)**
- Built Artifact: `build/libs/duality-4.1.0.jar` (**`25,948,355` bytes**)
- Remaining Known Limitations / Follow-ups: None within task scope.
