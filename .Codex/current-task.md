# Current Task

**Status:** COMPLETE (2026-12-30 09:53 +07:00)
**Task:** Duality v2.0.1 polish & crash-fix pass — fix `EclipseBladeItemRenderer` & `EclipseBladeItem` no-relic `LazyOptional.map()` NPEs, add crisp Eclipse Blade on-hit/5-stack mark particles & chimes, restore dual-tone 3D Eclipse Blade art (1P `±72°`), minimalize `[G]`/`[H]` badges & `BalanceGauge`, fix `SporeBattery`/`BloomCore` double-height orbit bug, full live verification (`v22`/`v23`) with persistent 9-element showcase mobs left alive in `New World`.
**Build:** `build/libs/duality-2.0.0.jar` (`16.48 MiB`, 2026-12-30 09:45:04 +07:00)
**Tests:** JUnit `264 suites / 2,018 tests / 0 failures / 0 errors / 19 skipped`; Live `v22`/`v23` **PASS** (`0` NPE / `ServerboundInteractPacket` errors).
**Remaining Optional Follow-Ups:**
- Gate `EclipseBladeItem.hurtEnemy` on `WeaponTargeting.isHostile` so village `IronGolem`/villagers don't accumulate un-detonatable `READY` marks.
- Blender Phase 0B decimation (~30k tris) for Warden Dragon when Blender is installed.
- Optional remap of `duality:world.event_echo` in `echo_storm.json` / `skeletal_siege.json`.