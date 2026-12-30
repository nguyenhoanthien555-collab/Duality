# Project State — Duality Mod (1.20.1-47.4.22)

**Last Updated:** 2026-12-30 13:23 +07:00
**Version:** **`2.0.0`** (`mod_version=2.0.0`, network protocol **`17`** / `28` packets)
**Branch:** `master` (safely pushed to `origin/feat/saber-elements-overhaul`; `origin/master` `33a910c` untouched)
**Build:** `build/libs/duality-2.0.0.jar` (**16.50 MiB**, reobfuscated 2026-12-30)
**Tests:** JUnit `265 suites / 2,021 tests / 0 failures / 0 errors / 19 skipped`; GameTest `29/29 passed`; Live `v24`/`v25` **PASS** (`0` NPE/packet errors).

## Active Systems
- **Eclipse Blade (v2.0.2):** Dual-tone Dark+Light+Balance 3D `poly_mesh` (2,122 tris, 1P `±72°`, 3P `±90°`), all-mob stacks & direct detonation (friendly splash protected), 7-layer Celestial Eclipse Burst VFX (`SOLAR`/`LUNAR`/`ABSOLUTE`), crisp hit/5-stack feedback, buffed Burst (`20`/`45`/`50.4`/`56.25`/`50` Eq).
- **Aethernox Bow (v2.0.2):** Untouched appearance & balance constants; AAA `AethernoxVfxPacket`/`Renderer` (10 coded-geometry cues), 20Hz comet arrow trails, escalating draw/mark audio, fixed Eternal Echo release audio, `EXECUTION_ARM`/`DETONATE`, `EQUILIBRIUM_COLLAPSE`, and 5-block `FIELD_PULSE` domain ring.
- **Zero Sabers (Z / ZX):** 1P/3P fixed, distinct pure-physical passives (**Z** `2/500 = 0.004F`, **ZX** `1/500 = 0.002F`).
- **HD `32×32` Pixel-Art & `128×64` Armor:** `241/241` item PNGs at `32×32` (9 redesigned diagonal elemental tridents, 46 charms, 10 sigils, 9 rituals, 44 armor icons, 50 relics/cores), `92/92` worn armor sheets at `128×64`.
- **Warden Depths, Warden Dragon, Elements (9), Reactions (36), Hazards (6):** Overhauled, raised `BloomCore`/`SporeBattery` orbits, `WardenDepthsAtmosphereHandler` sculk fog, `DualityCurioOrbitRenderer`, `78/78` bespoke `.ogg` (incl. 10 relic voice chimes, `0` placeholders).
- **Economy & Loot:** `164` recipes (5 softlock fixes), `41` GLMs (hard-locked Z/ZX `0.004`/`0.002`), `5` disjoint loot tables, configurable `loot.loot_rate_multiplier` (`0.1..5.0`).
- **HUD, Codex & Hygiene:** Pill `BalanceGauge` + **Solar/Lunar Eclipse dial**, `CodexScreen` v2.0 (Gothic/Celestial frame + 3D Boss/Weapon previews), `0` `ResistanceLoadReport` warnings, `0` `IntegrationValidator` warnings, `0/68` `AlignmentAudit` drifts, `0` `README.txt` errors, `0` `world.event_storm` warnings, fixed `ArmPose.create` modpack crash (`f01ef7e`).