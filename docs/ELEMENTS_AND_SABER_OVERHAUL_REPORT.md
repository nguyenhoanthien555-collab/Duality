# Elements, Reactions & Zero Sabers Overhaul Report

**Completed:** 2026-12-30 00:05 +07:00  
**Repository:** `E:/project/Duality/forge-1.20.1-47.4.22-mdk`  
**Local Branch:** `master` (base commit `0cba721`; pushed safely to `origin/feat/saber-elements-overhaul` without force-pushing diverged `origin/master` `33a910c`)  
**Artifact:** `build/libs/duality-1.1.0.jar` (**15.50 MiB**, built `2026-12-29 23:59:58`)

---

## 1. Completed Scope

### A. Zero Sabers — Orientation Fix, Distinct Passives & Ultra-Rare Drop Rates
- **Orientation Fix (1P & 3P):** Fixed backwards sword rotations across `secret_saber.json` (`firstperson_righthand: [0, 90, -12]`, `firstperson_lefthand: [0, -90, 12]`, `thirdperson_righthand: [0, 90, -14]`, `thirdperson_lefthand: [0, -90, 14]`). Cutting edge and long front tsuba wing now face forward (`z < 0`). `animations: {}` preserved (zero sword-mesh slash clips).
- **Distinct Non-Elemental Pure-Physical Passives (capped below Eclipse Blade Stage III `24.84 DPS`):**
  - **Z Saber (`GREEN`, `RARE`):** `8.5` dmg / `2.1` spd (`17.85` raw) + `15%` armor bypass. *Emerald Cadence* (3 charged hits captured via `AttackEntityEvent` -> Plasma Cleave up to 3 targets, `+3.5F`, `25%` bypass, `SABER_CLEAVE_Z`) + *Phase Step* (Speed I 2s on kill). Sustained ST: **`20.30 DPS <= 24.84`**.
  - **ZX Saber (`BLACK`, `EPIC`):** `10.0` dmg / `2.2` spd (`22.00` raw) + `15%` armor bypass + `1.20F` crit multiplier. *Void Severance* (Severed marks `+6%`, max 3/120t; crit at 3 triggers Zero-Point Rupture `min(16.0, 5.0 + maxHp*0.035)`, `30%` bypass, breaks shield, 120t CD, `SABER_RUPTURE_ZX`) + *Counter Edge* (shield block/melee hit -> 24t guaranteed crit, 100t CD). Sustained ST: **`24.47 DPS <= 24.84`**.
- **Ancient City Chest Drop Rates:** Z Saber **`2/500` (`0.004F`)** (`secret_saber_ancient_city.json`), ZX Saber **`1/500` (`0.002F`, `"saber_tier": "black"`)** (`zx_saber_ancient_city.json`). Indexed in `global_loot_modifiers.json` and `ModGlobalLootModifierProvider` (41/41 parity).
- **VFX & SFX:** `SaberHitVfxPacket` (fxType `0=HIT`, `1=CLEAVE_Z`, `2=RUPTURE_ZX`), `SaberHitVfxRenderer` (`SRC_ALPHA, ONE` + dark core, `MAX_ACTIVE=24`), `saber_cleave_z.ogg`, `saber_rupture_zx.ogg`.

### B. Core Elements (9 Elements) — Audit Fixes & Gameplay Upgrades
- Fixed Two-Aura Reset ordering (`ElementApplying` cancel + `hasImmunity` check before reset), `DistExecutor` guards on all 6 S2C packets, separated `ResistanceManager.calculateMultiplier` vs `calculateReactionMultiplier`, `isClientSide()` + `ServerStoppedEvent` cleanup across singletons, live `PROFILES` preservation on `reload()`, `PlayerEvent.Clone` inverted fix + death NBT clear + Milk `MobEffectEvent.Remove` sync, `ElementTickHandler` dirty-spam fix, `ElementSyncManager` entity lookup via `ElementStorageManager.getEntity(uuid)`, complete `ResistanceProfile` NBT serialization, `ClientElementCache` resistance shadow fix & non-lossy `AfflictionSnapshot`, shared `ElementDamageHelper`, idempotent `MonsterDistanceScaling` (with Warden/Dragon/BossAPI exclusion), and `ElementMatchupCalculator` alignment/asymmetry fixes (`WATER -> {FIRE, LIGHTNING, ICE}`).
- Upgraded all 9 element behaviors (`FIRE`/`ICE`/`DARKNESS` -> `STACK` max 5; `EARTH`/`LIGHT` -> `INTENSIFY`; others `REFRESH`), `lightningTickInterval=20`, added `ElementStatusCombatHandler`, ally/hostile splits on `Earth`/`Wind`, villager/pet protection on `Nature`, and `Water` swim speed.
- Bumped `ModNetwork.PROTOCOL_VERSION` `"14"` -> `"15"`, removed dead `SyncElementPacket`, `DeltaElementPacket`, `BatchDeltaElementPacket` (`26` packets).

### C. Elemental Reactions (36), Hazards (6) & Chain Engine
- Fixed dropped `author` in `ReactionSplash.knockbackRadially`, inverted `StormCell.zap()` knockback sign, `isClientSide()` + `ServerStoppedEvent` cleanup, `indirectMagic` attacker attribution + `dotMultiplier` + immunity checks (`BlightState`, `ReactionEffectExecutor.DIRECT_DAMAGE`), `ChainReactionManager` UUID/`ResourceKey<Level>` storage + client packet emission, and expanded `BuiltInChainRegistrar` from 1 -> **9 curated cascades**.
- Upgraded `PurifyReaction` (lazy `cleansePriority()`), `ShatterReaction`, `MagnetizeReaction`, `CollapseReaction`, `MeltReaction`, and added `1024.0` distance checks inside hazard witness loops.

### D. Fast, Non-Blinding VFX, Projectiles, Spell Circles & Audio (68 `.ogg`)
- Replaced blinding `ONE, ONE` blending with `SRC_ALPHA, ONE` + `NO_CULL` + `REACTION_DARK_CORE` in both `ReactionRenderTypes` and `SpellCircleRenderTypes`.
- Enriched `ReactionShapes`, `ReactionVfxCatalog` (snappy `8t = 0.40s` instant flashes, `11t = 0.55s` Eclipse, `MAX_ACTIVE=64`, 14 distinct silhouettes), all 6 hazard renderers (verified crisp daylight silhouettes), 3D `ElementAuraRenderer` (chest/shoulder bands, zero blinding puff spam), 14 3D `ProjectileRenderer` bodies + `ProjectileTrailRenderer` ribbons, `SpellVFXEngine`, `SpellCastAnimationController`, and `SpellAudioLibrary`.
- Generated **47 new mono 44.1 kHz Ogg Vorbis (`-q:a 6`) SFX** via `tools/audio/generate_overhaul_sfx.py` alongside 21 intact legacy `.ogg` files = **68 total `.ogg`** (0 clipped samples; replaced vanilla `slime.squish` reaction/hazard pools in `sounds.json`). Updated 18 Sigil/Ritual JSON `sound_id`s.

### E. Progression, HUD, Resonance, Mastery, Codex, Weapons, Audits & Patchouli
- Replaced dead Vision/Ultimate sync in `S2CPlayerSkillStatePacket` with live `[G]`/`[H]` `SlotSync` + channel progress + 27 static fallback summaries; enlarged `[G]`/`[H]` HUD badges (`22×22`, zero overlap).
- Fixed `ResonanceManager` respawn re-apply + persistence + `spellPowerBonus` wiring + 3 dynamic pair resonances.
- Fixed `MasteryTracker` (`ItemCraftedEvent`, `BESTIARY` filter, `world_historian`) and expanded `MasteryCatalog` 9 -> **11** (*Reaction Alchemist*, *Focus Artificer*).
- Added `CodexCategory.REACTIONS` (all 36 reactions, auto-unlock on `ReactionTriggeredEvent` with toast, 9th tab in `CodexScreen`; clipped footers & Bestiary line lengths verified live).
- Fixed `ThunderheartItem` (`LIGHT` -> `LIGHTNING`) and tooltip `en_us.json`; wired procs on `StormchainItem`, `UmbralEdgeItem`, `LeviathanFangItem`.
- Eliminated all **`17 -> 0` `IntegrationValidator` warnings** and all **`9/68 -> 0/68` `AlignmentAudit` drifts**.
- Updated Patchouli docs (`element_charms.json`, `elemental_reactions.json`, `resonance_sets.json`, plus new `zero_sabers.json`, `sigils_and_rituals.json`).

---

## 2. Verification Evidence

- **JUnit Full Suite (final, after Round-3 Codex footer fix):** **261 suites / 2,004 tests / 0 failures / 0 errors / 19 skipped** (`BUILD SUCCESSFUL in 1m 5s`).
- **Jar Verification (`build/libs/duality-1.1.0.jar`, 15.50 MiB):** `68/68` `.ogg`, `36/36` reaction JSONs, `15` `duality_saber` assets, `42` `loot_modifiers`, `0` dead leftovers (`SyncElementPacket`/`DeltaElementPacket`/`BatchDeltaElementPacket`/`duality_poc`/`glowmask`/`dragonfacing`).
- **Forge GameTest Server (`runGameTestServer`, identical server code):** **All 29 required tests passed**; `IntegrationValidator: all 14 profiles validated cleanly`; `Alignment audit: 68 items, no affinity/weight drift`; `ContentReloadListener: loaded 35 entries, 0 errors`; `ReactionLoadReport: 36/0/0/0`; `ResistanceLoadReport: 5/0/0/0`.
- **Live Client Visual Verification (`v3_*` -> `v4_*` -> `v5_*` -> `v6_*`):**
  - **0** `GL_INVALID`, **0** `duality_saber` `Sampler2` warnings, **0** missing custom `.ogg` warnings, **0** `IntegrationValidator` / `AlignmentAudit` / `ContentReloadListener` errors.
  - Round-1 defects caught & fixed: `[G]`/`[H]` 18×18 text overlap -> `22×22` clean (`v5_hud_cast_g.png`, `v5_hud_cast_h.png`); daylight aura/hazard/Eclipse contrast bumps (`v5_auras_row1.png`, `v5_auras_row2.png`, `v5_rx_eclipse.png`, `v5_rx_eclipse_late.png`, `v6_hz_magma.png`, `v6_hz_frost_spore.png`, `v6_hz_vapor_cloud.png`); `CodexScreen` Bestiary line (`v5_codex_bestiary.png`) & `REACTIONS` footer (`v6_codex_reactions.png`).
  - Screenshots archived in `C:/Users/Hoan Thien/.gemini/antigravity-cli/brain/71d8aeb9-ad5c-4c75-b880-8ef4465b1632/screenshots/`.
