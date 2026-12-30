# Project State — Duality Mod (1.20.1-47.4.22)

**Last Updated:** 2026-12-30 09:53 +07:00
**Version:** **`2.0.0`** (`mod_version=2.0.0`, network protocol **`16`** / `27` packets)
**Branch:** `master` (safely pushed to `origin/feat/saber-elements-overhaul`; `origin/master` `33a910c` untouched)
**Build:** `build/libs/duality-2.0.0.jar` (**16.48 MiB**, reobfuscated 2026-12-30 09:45:04 +07:00)
**Tests:** JUnit `264 suites / 2,018 tests / 0 failures / 0 errors / 19 skipped`; GameTest `29/29 passed`; Live `v22`/`v23` **PASS** (`0` NPE/packet errors).

## Active Systems
- **Eclipse Blade (v2.0.0 Flagship + v2.0.1 Polish):** Dual-tone Dark+Light+Balance 3D `poly_mesh` (2,122 tris, 1P `±72°`, 3P `±90°`, `animations: {}`), fixed no-relic NPEs in renderer & `rollHolyMark`, crisp hit/5-stack mark VFX + chimes, buffed Burst (`20` base, `45`/`50.4`/`56.25` Full Align, `50` Equilibrium Collapse, `32.4 DPS` Stage I), `EclipseBurstVfxPacket`/`Renderer`.
- **Zero Sabers (Z / ZX):** 1P/3P fixed, distinct pure-physical passives (**Z** `2/500 = 0.004F`, **ZX** `1/500 = 0.002F`).
- **HD `32×32` Pixel-Art & `128×64` Armor:** `241/241` item PNGs at `32×32` (9 redesigned diagonal elemental tridents, 46 charms, 10 sigils, 9 rituals, 44 armor icons, 50 relics/cores), `92/92` worn armor sheets at `128×64`.
- **Warden Depths, Warden Dragon, Elements (9), Reactions (36), Hazards (6):** Overhauled, raised `BloomCore`/`SporeBattery` orbits, `WardenDepthsAtmosphereHandler` sculk fog, `DualityCurioOrbitRenderer`, `78/78` bespoke `.ogg` (incl. 10 relic voice chimes, `0` placeholders).
- **Economy & Loot:** `164` recipes (5 softlock fixes), `41` GLMs (hard-locked Z/ZX `0.004`/`0.002`), `5` disjoint loot tables, configurable `loot.loot_rate_multiplier` (`0.1..5.0`).
- **HUD, Codex & Hygiene:** Pill `BalanceGauge` + **Solar/Lunar Eclipse dial**, `CodexScreen` v2.0 (Gothic/Celestial frame + 3D Boss/Weapon previews), `0` `ResistanceLoadReport` warnings, `0` `IntegrationValidator` warnings, `0/68` `AlignmentAudit` drifts, `0` `README.txt` errors, `0` `world.event_storm` warnings, fixed `ArmPose.create` modpack crash (`f01ef7e`).