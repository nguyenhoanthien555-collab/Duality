# Current Task

**Status:** COMPLETE (2027-01-02 00:39 +07:00)
**Task:** Completed **Duality v4.1+ Model Redesign, Emissive Glow Fix & Attack-Sync Audit** (`docs/V4_MODEL_REDESIGN_AND_SYNC_REPORT.md`):
- Rebuilt and sculpted all 12 in-scope `duality_v4` `.geo.json` models (`7` distinct Elemental Wisp biome variants `<= 1,104` tris each, Umbral Stalker `6,780t`, Solar Sentinel `9,704t`, Astral Acolyte `5,720t`, Dawn Seraph `15,356t`, Solar Pylon `3,104t` — `rig=EXACT`, `0` dup/degen/uv_oob) with crease-aware `SculptedNormals`.
- Fixed the root-cause GeckoLib `AutoGlowingTexture` alpha-punching bug in `V4SelectiveGlowLayer` (switched to non-destructive `RenderType.entityTranslucentEmissive`) and cleaned RGBA across all 12 in-scope `*_glowmask.png` files (`V4SelectiveGlowLayerTest` added).
- Refined Warden Dragon topology-preserving mesh (`39,960` verts / `40,583` tris / `111` bones / exact mirror symmetry / synced `phase_g1_conversion_manifest.json`), cave-readable `2048×2048` atlas & glow, and `GpuSkinningPipeline` resource-reload shader refresh.
- Audited/hardened attack-animation synchronization across all in-scope mobs & bosses, lifted Solariel's Dawn Judgment & Phase Push VFX above her halo for face/chest readability, and added `SculptedNormalsTest`, `SolarielVfxPacketTest`, `V4SelectiveGlowLayerTest`.
**Live Verification:** Isolated QA client (`DualityQA2319`, `qa_v4`, `qa_scene0..9.png`) **PASS** — `0` mod errors, `g1_skinning` verified in daylight/cave/distant/hurt-flash (`1.70–3.90 ms` p50), 20 mixed custom mobs **`17.60 ms` p50 / `23.94 ms` p95** (down from `27.40/32.20 ms`), Solariel + 4 pylons + live VFX **`5.23 ms` p50**, all 7 Wisps **`3.20 ms` p50**, zero cutout/floating artifacts.
**Tests:** **`311` suites / `2,232` tests (`2,213` pass, `19` skip, `0` fail, `0` err)**; `duality-4.1.0.jar` = **`25,948,355` bytes** (`BUILD SUCCESSFUL in 49s`).
**Backup Baseline:** `E:\project\Duality\Duality-before-20270101-231314.zip` (`3,277` entries) verified intact.
