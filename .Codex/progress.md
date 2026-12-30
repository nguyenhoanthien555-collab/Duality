# Progress Log

## 2026-12-30 13:23 +07:00 — v2.0.2 Eclipse All-Mob Stacks, 7-Layer Burst & AAA Aethernox Bow VFX/SFX Complete
- **Eclipse Blade:** Enabled stacks & direct detonation on every non-player, non-armor-stand, non-allied mob via `isDetonatableTarget` (splash AoE still guarded by `WeaponTargeting.isHostile`). Upgraded `EclipseBurstVfxRenderer` to 7-layer Celestial Eclipse Burst (feathered penumbra core, prominence flares, Baily's Beads, twin 3-tier crescents, 3D astrolabe rings, double ground sigil, zenith/nadir lances, star shards).
- **Aethernox Bow (zero model/texture/balance changes):** Added `AethernoxVfxPacket` (protocol `17`, `28` packets), `AethernoxRenderTypes`, `AethernoxVfxRenderer` (10 coded-geometry cues, `clear()` in `RendererManager`), `TRACKED_ARROWS` 20Hz comet trails, draw tension cues, escalating mark audio, fixed missing Eternal Echo release audio, `EXECUTION_ARM`/`DETONATE` replacing `GENERIC_EXPLODE`, `EQUILIBRIUM_COLLAPSE`, and `FIELD_PULSE` 5-block domain ring. Added `AethernoxVfxContractTest`.
- **Refinement caught in live `v24`:** Shrunk & moved `RELEASE_BURST` muzzle mandala (`1.55m` forward, `-0.22m` down, bypassed `camOffset`) so it cleanly frames the crosshair without obstructing aim.
- **Verification:** JUnit **`265/2,021/0/0/19`**, `build/libs/duality-2.0.0.jar` (**16.50 MiB**). Live `v24`/`v25` verified **0** `NullPointerException`/`ServerboundInteractPacket` errors across `IronGolem` & `Husk` `SOLAR`/`LUNAR`/`ABSOLUTE` bursts and Aethernox `HOLY` Lance + Chain Beams + Field Ring (9 persistent element mobs left alive in `New World`).

## 2026-12-30 09:53 +07:00 — v2.0.1 Polish, Eclipse Blade NPE Fixes & Live VFX Verification Complete
- **Crash fixes:** Replaced nullable Forge `LazyOptional.map()` with `.orElse(null)` + null check in `EclipseBladeItemRenderer.java:185` (user crash `09:26:23`) and `EclipseBladeItem.java:631` (`rollHolyMark`, root cause of "Eclipse Blade doesn't work or show hit effects" without relic). Verified no other nullable `LazyOptional.map()` exists across `src/main/java`.
- **Eclipse Blade polish:** Restored original dual-tone Dark+Light+Balance DNA on 3D `poly_mesh` textures (1P `Ry=±72°`, 3P `±90°`), updated `EclipseBladeAssetsAndStateTest`, upgraded `applyMarkParticle` (4 particles + quiet chime) and `onMaxStacksReached` (6-point lock-in halo + resonate chime).
- **HUD minimalism:** Shrunk `[G]`/`[H]` badges (`16px`, hotbar row, alpha `0.44f`) and simplified `BalanceGaugeHudOverlay` (`86×3` sleek bar, no bulky pill frame).
- **Hazard height fix:** Fixed double-offset height bug in `SporeBatteryRenderer` (`0.95→0.14`), `SporeBattery` particles (`0.95→0.14`), and `BloomCoreRenderer` (`0.92→0.12`).
- **Verification:** JUnit **`264/2,018/0/0/19`**, `build/libs/duality-2.0.0.jar` (**16.48 MiB**). Live client `v22`/`v23` verified **0** `NullPointerException` / `ServerboundInteractPacket` errors, crisp `☀/☾` + `READY` marks, real 3D Eclipse Burst (no-relic & Stage III Absolute), all 9 persistent element auras (left alive in `New World` at `120.5, 160, 117.5`), and readable `SporeBattery` / `BloomCore` / `Eclipse` reaction VFX.

## 2026-12-30 01:16 +07:00 — Duality v2.0.0 Visual, 3D Eclipse Blade & Economy Overhaul Complete
- Executed 5 parallel engineering tracks (`A`: Eclipse Blade 3D + Burst buff, `B`: Bugfixes/HUD/Atmosphere/3D Curios, `C`: HD `32×32` pixel-art & `128×64` worn armor, `D`: 164 recipes + 41 GLMs + 5 loot tables + `lootRateMultiplier` + Monte Carlo, `E`: `mod_version=2.0.0`, `CodexScreen` v2.0 + 3D previews, Patchouli v2.0).
- Coordinator integration: `ModNetwork` protocol `16` / `27` packets (`EclipseBurstVfxPacket`), `RendererManager.clear()` hooks, `WardenDepthsAtmosphereHandler.notifyDepthsCue`, 10 bespoke relic voice `.ogg` chimes (`78/78` total, `0` unshipped placeholders), updated `eclipse_blade.json` & cross-weapon/HD test contracts.
- Verification: JUnit **`264/2,018/0/0/19`**, `duality-2.0.0.jar` (**16.46 MiB**), GameTest **`29/29 passed`** (`ResistanceLoadReport: 0 warnings`, `IntegrationValidator: 0 warnings`, `AlignmentAudit: 0/68 drifts`), live visual verification `v20_*`/`v21_*` (fixed Codex `WEAPONS` preview box flush/Z bug — verified live for Eclipse Blade & Aethernox Bow).
- Also captured earlier `ArmPose.create` modpack crash fix (`f01ef7e`) and 2 unstaged Saber files (`secret_saber.json`, `global_loot_modifiers.json`).
- Wrote `docs/VISUAL_AND_ECONOMY_2_0_REPORT.md` and updated `.Codex/*` + `DEV_STATUS.md`.

## 2026-12-30 00:05 +07:00 — Elements, Reactions & Zero Sabers Overhaul Complete
- Executed 6 parallel engineering tracks + shared coordinator integration (`ModSounds`, `sounds.json`, `en_us.json`, `ModNetwork` protocol `15` / `26` packets, deleted 3 dead delta packets, 18 Sigil/Ritual `sound_id`s).
- **Audio:** Generated 47 new mono 44.1 kHz Ogg Vorbis SFX via `tools/audio/generate_overhaul_sfx.py` (`68/68` total `.ogg`, 0 clipping).
- **Zero Sabers:** Fixed 1P/3P orientation (`+90°` RH / `-90°` LH), kept `animations: {}`, added distinct non-elemental passives (Z `20.30 DPS`, `0.004F`; ZX `24.47 DPS <= 24.84`, `0.002F`), `SaberHitVfxPacket` fxTypes `0/1/2`.
- **Elements / Reactions / Hazards / VFX / HUD / Codex / Audits:** Fixed all audited bugs, fast non-blinding `SRC_ALPHA, ONE` + `REACTION_DARK_CORE` VFX (`8t` instant / `11t` Eclipse), 9 chains, live `[G]`/`[H]` `22×22` badges, 3 pair resonances, 11 Mastery entries, `CodexCategory.REACTIONS`, `IntegrationValidator` 0 warnings, `AlignmentAudit` 0/68 drifts, Patchouli updates.
- **Verification:** JUnit **261/2,004/0/0/19**; `duality-1.1.0.jar` (**15.50 MiB**, `68` `.ogg`, `36` reaction JSONs, `0` dead leftovers); GameTest **29/29 passed**; 3 rounds of live client screenshot verification (`v3`–`v6`, fixed `[G]`/`[H]` badge overlap, daylight contrast, and `CodexScreen` Bestiary/`REACTIONS` clipping).
- Wrote `docs/ELEMENTS_AND_SABER_OVERHAUL_REPORT.md` and updated `.Codex/*` + `DEV_STATUS.md`.

## 2026-12-29 22:33 +07:00 — Warden Depths, Warden Dragon & Zero Sabers Overhaul Complete
- Executed Wave 1 `/swarm` (`depths-eng`, `dragon-eng`, `saber-eng`, `audio-eng`) with strict disjoint ownership.
- Completed coordinator integration across registries, networking (protocol `14`, 29 packets), sounds (21 custom `.ogg`), lang keys, Patchouli entries, `MobRarityEvents`, `LivingWorldGameplayHandler`, `AddItemModifier`, `DebugCommands` cleanup, `RendererManager`, POC removal, and contract tests.
- Fixed 16 pre-existing Windows CRLF-vs-LF test readers + 4 minor test contract updates → **260 suites / 1,990 tests / 0 failures / 0 errors / 19 skipped**.
- Built `build/libs/duality-1.1.0.jar` (`15.02 MiB`), verified all 21 `.ogg` + 8 `duality_saber` files + 0 POC leftovers.
- Ran `runGameTestServer` with Curios refmap remapping → **29/29 required GameTests passed**; content loader `35 entries, 0 errors`.
- Ran Wave 2 independent `/swarm` (`qa-verifier` + `visual-verifier`). Caught 3 live defects (`ReactionRenderTypes.REACTION_GLOW` `ONE, ONE` blowing out dragon VFX, `SaberHitVfxRenderer` torso occlusion, `BalanceGaugeHudOverlay` boss-bar overlap).
- Fixed all 3 (`WdRenderTypes.WD_GLOW` `SRC_ALPHA, ONE` + dome apex fade, `offsetTowardCamera` slash ribbons, dynamic `activeBossBars` offset), rebuilt (`260/1990/0`), and passed Round-2 live screenshot verification (`119 fps`, `11 ms`, `0` GL errors, `PASS`).
- Wrote `docs/OVERHAUL_COMPLETION_REPORT.md` and updated `DEV_STATUS.md` + `docs/PROJECT_STATUS_HANDOFF.md`.
