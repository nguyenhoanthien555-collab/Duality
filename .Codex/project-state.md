# Project State — Duality Mod (1.20.1-47.4.22)

**Last Updated:** 2026-12-29 22:33 +07:00
**Branch:** `master` (overhaul commit pending push)
**Build:** `build/libs/duality-1.1.0.jar` (fresh, reobfuscated)
**Tests:** JUnit `260 suites / 1,990 tests / 0 failures / 0 errors / 19 skipped`; GameTest `29/29 passed`.

## Active Systems
- **Warden Depths:** Fixed shared-corner shard lookups, mob-discard softlock recovery, 7 geometry bugs (`TOWER`, `WARDEN_COMPLEX`, `EAST_WING`, `CATHEDRAL`, `FINAL_BOSS_CHAMBER` stair, `FORGE`, `CAVERN`), player-placed block protection, continental biome tag + spine overburden sampling, persisted boss UUID dedup, distinct vault loot table, Chronicle discovery, coded-geometry VFX (`WardenDepthsVfxPacket` / `WardenDepthsVfxRenderer`), 4 custom `.ogg` SFX.
- **Warden Dragon:** Fixed 2× gravity traversal, chiral L/R mirror (+ rollback 180° & VFX), `7.5×7.5` hitbox/standoff/`mouthOrigin`/`yBodyRot`/dive sync, `FOLLOW_RANGE=110` + `mustSee=false`, DoT stagger guard, armor/mitigation/roar armor, Sonic Roar occlusion, full NBT persistence, upright death, separated from `MobRarityEvents`, Boss/Codex JSONs, GLSL rigid-bone fast path, VAO unbind, fast mesh reload (`<0.4s`), dead POCs removed, `WdRenderTypes.WD_GLOW` (`SRC_ALPHA, ONE`) coded-geometry VFX, 11 custom `.ogg` SFX.
- **Zero Sabers (Z / ZX):** Sculpted `poly_mesh` curved diamond blade (`duality_saber`, 1,214 tris, zero water-pipe shape, zero slash animations, no `getOrAssignId`), 256×256 dual-layer plasma textures (0 green pixels on ZX), true additive aura (`SaberRenderTypes`, 0 `Sampler2` warnings), centered `-45°` `gui`/`fixed` & grounded `ground` transforms, real stats (Z `9.0`/`2.4`/`15% Bypass`, ZX `13.0`/`2.6`/`15% Bypass + 20% Crit`), `saberEnabled()` loot & recipe gating, camera-offset on-hit energy-cut VFX (`SaberHitVfxPacket` / `SaberHitVfxRenderer`), 6 custom `.ogg` SFX.
- **HUD:** `BalanceGaugeHudOverlay` dynamically shifts below active boss bars (`activeBossBars * 19` px).
- **Audio:** 21 bespoke mono 44.1 kHz Vorbis `.ogg` SFX generated via `tools/audio/generate_overhaul_sfx.py`.
