# Duality Mod v2.0.0 — Visual, 3D Eclipse Blade & Economy Overhaul Report

**Completed:** 2026-12-30 01:16 +07:00  
**Repository:** `E:/project/Duality/forge-1.20.1-47.4.22-mdk` (`master` → `origin/feat/saber-elements-overhaul`)  
**Artifact:** `build/libs/duality-2.0.0.jar` (**16.46 MiB**, built `2026-12-30 01:10:47`, `mod_version=2.0.0`)  
**Network Protocol:** `16` (`27` packets; strict equality handshake)

---

## 1. Summary of Completed Work (Phases 1–7)

### A. Eclipse Blade 3D `poly_mesh`, Visual Evolution & Major Burst Buff
- **3D Solar-Lunar Greatsword (`assets/duality_eclipse/`):** **2,122 tris** across 4 static bones (`HILT`, `BLADE_CORE`, `BLADE_AURA`, `CROWN_RING`, `animations: {}`, 0 cubes, 0 `Sampler2` warnings). Dynamic 1P/3P morphing via `DualityCapability.getActiveState()` (**Solar** gold sun-wing / **Lunar** obsidian-violet crescent / **Balanced** dual-tone eclipsed steel) and Forge Stage I → II → III crown evolution.
- **12× `256×256` RGBA textures** generated deterministically via `tools/eclipse/generate_eclipse_assets.py` (previews in `tools/eclipse/preview/`).
- **Orientation:** Cutting edge & sun-wing quillon face forward (`z < 0`, matching Zero Sabers' `+90°` RH / `-90°` LH fix); centered `-45°` `gui`/`fixed` framing.
- **Eclipse Burst Damage Buff (5 Marks Consumed, `indirectMagic` armor bypass, `invulnerableTime = 0` fix, `8→10` block range, `50%→60%` splash, radial knockback + `12t` micro-stagger):**
  - Mixed (4/1): `12.0` → **`20.0` / `22.4` / `25.0`** (Stage I / II / III)
  - Equilibrium Collapse (3/2, Stage III only): `21.0` → **`50.0`** (`5.0`-block blast)
  - Total Eclipse Full Align (5/0, 0/5): `24.0` → **`45.0` / `50.4` / `56.25`** (Stage I / II / III; sustained Stage I **`32.4 DPS`**, 4–5 detonations on 200 HP Ender Dragon)
- **World-Space Burst VFX:** Added `EclipseBurstVfxPacket` (protocol 16, index 26) & `EclipseBurstVfxRenderer` (`SRC_ALPHA, ONE` + `REACTION_DARK_CORE`, `11–14t`, `MAX_ACTIVE=16`, `clear()` wired in `RendererManager`).

### B. HD `32×32` Pixel-Art Item & `128×64` Worn Armor Overhaul
- Deterministic pipeline `tools/textures/upgrade_all_hd_textures.py` (edge-aware EPX/Scale2x, corner rounding, hue-tinted 1px contours, top-left specular bevels, zero white halos):
  - **`241 / 241`** item PNGs at **`32×32`** (`169` upgraded from `16×16` + `72` audited/polished; `aethernox_bow*.png` preserved pixel-locked for exact bow-draw consistency).
  - **`9` Elemental Tridents (`*_trident`)** redesigned as mirror-symmetric diagonal HD metallic spears matching `primordial_trident` aspects.
  - **`92 / 92`** worn armor sheets (11 sets) upgraded from `64×32` → **`128×64`** with UV-panel-isolated EPX and binary alpha.
  - Contact sheets audited on dark (`#1a1b26`) & light (`#d8dce8`) backgrounds.

### C. Bugfixes, Tech-Debt, HUD, Atmosphere, 3D Curios & Relic Voices
- **Modpack Crash Fix (committed earlier as `f01ef7e`):** Removed lazy `HumanoidModel.ArmPose.create("DUALITY_SPELL_CAST")` from `SpellCastAnimationController` (fixes `ArrayIndexOutOfBoundsException: 14` in `CuriosScreenV2` under Cisco's RPG / large modpacks); restores pose in `RenderPlayerEvent.Post`.
- **Log & Tech-Debt Cleanup:** Remapped `duality:world.event_storm` (`blood_moon.json`, `DefaultProfiles.java`) to `minecraft:ambient.crimson_forest.mood`; ordered `ResistanceReloadListener` at `EventPriority.LOW` (**`ResistanceLoadReport: Warnings: 3 → 0`**); primitive loops in `CombatMemory.java`; deleted `assets/duality/sounds/relic/README.txt` (`0` `Invalid path` errors); moved `ContentValidatorTest.java` to `src/test/java`; kept `warden_dragon.geo.json` (7 active rollback refs); replaced 7 deprecated `ResourceLocation` calls.
- **10 Bespoke Relic Voice Chimes:** Generated `assets/duality/sounds/relic/voice_*.ogg` (`vorbis/1/44100`, 0 clips) via `--relic-voices` → **`78 / 78` custom `.ogg`**, **`VOICE_PLACEHOLDERS` emptied (`0` unshipped placeholders!)**.
- **HUD AAA Overhaul:** `BalanceGaugeHudOverlay` (dark pill backdrop, gradient fill, dynamic border tint, shadowed labels, `activeBossBars` offset preserved) + `DualityHudOverlay` (smooth **Solar/Lunar Eclipse dial** replacing the flat yellow grid).
- **Hazard Orbit Fix:** Raised `BloomCore` (`+0.92`) & `SporeBattery` (`+0.95`) orbiting heights above mob chests.
- **New Client Atmosphere & Visuals:** `DualityCurioOrbitRenderer` (subtle relic halo + `[G]`/`[H]` crystal sigils orbiting behind player, zero `ArmPose.create`) + `WardenDepthsAtmosphereHandler` (gentle slate-teal fog tint + drifting sculk spores, linked from `WardenDepthsVfxRenderer`).

### D. Economy, Recipes (164), Loot (41 GLMs + 5 Tables) & Config
- **Recipes (`159 → 164`):** Fixed `elemental_core`, `relic_of_sol`, `relic_of_luna`, `relic_of_flames`; added 5 softlock-eliminating crafting routes (`titanium_plate`, `celestial_ingot`, `sacred_alloy`, `radiant_crystal`, `void_shard`).
- **GLMs (`41`, 100% parity) & Loot Tables (`5`):** Rebalanced 23 GLMs (reduced duplicate `the_call_of_god` dungeon rate, raised rare sigils `0.002→0.006`, raised `warden_heart`/`darkness_core`), trimmed junk from `warden_depths/{common,deep,rare,boss}` & `entities/warden_dragon` (strictly disjoint: 20 ∩ 13 = ∅).
- **Hard Locks Verified:** Z Saber **`0.004` (`2/500`)**, ZX Saber **`0.002` (`1/500`, `"saber_tier": "black"`)**.
- **Configurable `loot.loot_rate_multiplier`** (`0.1..5.0`, default `1.0`) in `DualityConfig` + `AddItemModifier` preserving exact `2:1` Z:ZX ratio.
- **10,000-Chest Monte Carlo** verified via `EconomyAndLootBalanceTest` (7/7 PASS).

### E. Codex UI v2.0, Version Bump & Patchouli Guide v2.0
- Bumped `mod_version=2.0.0` in `gradle.properties` (`mods.toml` interpolated cleanly).
- Upgraded `CodexScreen.java` (Gothic/Celestial double-bevel frame, gold/cyan accents, active-tab glow, `"Search codex..."` box, safe rotating 3D `BOSSES` entity preview + `WEAPONS` item preview with `g.flush()` & neutral Z fix verified live for both Eclipse Blade & Aethernox Bow).
- Polished `CodexDiscoveryRenderer.java` toast frame.
- Updated 9 Patchouli guide JSONs for v2.0.0 (including exact new Eclipse Burst numbers `20` / `45` / `50.4` / `56.25` / `50` Equilibrium and live keybind macros).

---

## 2. Verification Evidence

- **JUnit Full Suite (final):** **`264 suites / 2,018 tests / 0 failures / 0 errors / 19 skipped`** (`BUILD SUCCESSFUL in 1m 5s`).
- **Jar Verification (`build/libs/duality-2.0.0.jar`, 16.46 MiB):** `OGG=78`, `ECLIPSE_ASSETS=24`, `RECIPES=164`, `GLM=41`, `README=0`.
- **Forge GameTest Server (fresh world):** **`All 29 required tests passed :)`**; `ResistanceLoadReport: 5 / Warnings: 0 / Errors: 0`; `ReactionLoadReport: 36 / Skipped 0 / Duplicates 0 / Errors: 0`; `IntegrationValidator: all 14 profiles validated cleanly`; `Alignment audit: 68 items, no affinity/weight drift`; `ContentReloadListener: loaded 35 entries, 0 errors`.
- **Live Client Visual Verification (`v20_*`, `v21_*`):**
  - `0` `README.txt` errors, `0` `world.event_storm` warnings, `0` `ResistanceLoadReport` warnings, `0` `GL_INVALID`, `0` `duality_eclipse`/`duality_saber` `Sampler2` warnings, `0` `ArmPose` crash.
  - Caught & fixed blank `WEAPONS` preview box (`CodexScreen.java` `g.flush()` + neutral Z `10.0f` + `renderFakeItem`) — verified live in `v21_codex_weapon_eclipse.png` & `v21_codex_weapon_bow.png`.
  - Verified live: `v20_eclipse_1p_bal.png`, `v20_eclipse_1p_solar.png`, `v20_eclipse_1p_abs.png`, `v20_eclipse_3p_curios.png`, `v20_eclipse_burst.png` (5 marks + `READY`), `v20_bloom_orbit.png`, `v20_spore_orbit.png`, `v20_inventory_hd_icons.png`, `v20_codex_bosses_3d.png` (3D rotating Wither!), `v21_codex_weapon_eclipse.png` (3D Eclipse Blade!), `v21_codex_weapon_bow.png`.
  - Archived in `C:/Users/Hoan Thien/.gemini/antigravity-cli/brain/71d8aeb9-ad5c-4c75-b880-8ef4465b1632/screenshots/`.
