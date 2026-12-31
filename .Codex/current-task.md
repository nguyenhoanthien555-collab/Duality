# Current Task

**Status:** COMPLETE (2026-12-31 11:24 +07:00)
**Task:** Completed **Duality v4.2.0 / v4.3.0 — 3× Model FPS Optimization, Daytime Hostile AI, Readable ARPG VFX & Quiet Celestial SFX**: packed 1 `GeoCube` per bone + selective glow skip, cut all 7 `duality_v4` `poly_mesh` models `121,772 → 41,634` tris (`0` issues), added 6 supersampled `seraph_*.png` VFX textures w/ `blur:true` `.mcmeta`, rewrote `DawnSeraphVfxRenderer` & `V4MobVfxRenderer` with batched `POSITION_TEX_COLOR` + `0%→100%` progress-filling telegraphs, fixed daytime pacifism & sharpened AI/cadence across all 4 mobs + Dawn Seraph, and remastered 10 quiet velvety celestial/mob SFX (`RMS -19.18..-20.39 dBFS`, `pk -10.75..-15.69 dBFS`, `<180 Hz 0.10%–1.53%`, `vol 0.65–0.90`).
**Build:** `build/libs/duality-4.0.0.jar` (`26,011,821` bytes, `2026-12-31 11:18:40`)
**Tests:** JUnit **`283` suites / `2,080` tests (`2,061` passed, `19` skipped, `0` failures, `0` errors)**. Live `runClientSolo` (`1920×1009`) **PASS** (`v44_01..11.png`: optimized silhouettes incl. Staff-Scythe 1P/3P, daytime non-provoked aggro, `blur:true` Sky Mandala + Zenith Lance Rain + Cross-Lance, **FPS `51 → 108–114`**, **`20.000 TPS` / `2.959 ms` Overworld / `3.129 ms` overall**, `0` mod errors).
**Reminder / Optional Follow-Ups:**
- Flip CurseForge web dashboard `Environment` from `Client` to `Both` when uploading `duality-4.0.0.jar`.
- Optional polish: smooth the tiny lathe-collar shading notch on the top vertical spike of `equinox_staff_scythe` (`v44_09`/`v44_10`).
- Blender Phase 0B decimation (~30k tris) for Warden Dragon if ever desired.
