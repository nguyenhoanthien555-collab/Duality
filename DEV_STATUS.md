# Duality Mod — Development Status
## Last Updated: 2026-12-31 16:33 +07:00

---

## DUALITY v4.7.0 — CELESTIAL CATHEDRAL GRAND OVERHAUL, POST-BOSS EQUINOX VAULT & SOLARIEL HEAL REWORK (2026-12-31 16:33 +07:00)

- [x] **Solariel Healing Ascent & Pylon Rebalance (`DawnSeraphEntity`, `SolarPylonEntity`):**
  - Strictly capped at **`MAX_PYLON_WAVES = 3`** per fight (Phase 2: `2` pylons, Phase 3: `3` pylons, `<18% HP`: `2` pylons; persisted via `PylonWavesUsed` NBT).
  - Solariel **ascends `+4.5` blocks** (`healFloatTicks = 80`) to hover gracefully beneath the skylight oculus while channeling healing waves.
  - Tuned `SolarPylonEntity`: `MAX_HEALTH 40 → 28`, auto-expire `900t → 480t` (`24s`), heal **`0.75 HP/s`/pylon** (cap `2.25/s`, drops to `0.5/s` after `20s`), removed double `DAMAGE_RESISTANCE`, poise restore `3.5 → 1.2/s`/pylon.
- [x] **Grand *Celestial Cathedral* Interior Overhaul (`CelestialCathedralInterior`, `CelestialSpireLayout`, `CelestialSpirePiece`):**
  - **South Terrace:** guardian plinths, lore lectern, baptismal basin, starter supply chest (`common`).
  - **Twin Bell Towers:** navigable spiral staircases from ground floor up to the Belfry (`2` secret `rare` exploration caches, astronomer's lectern & reliquary shelf).
  - **Nave of Radiance:** 4 rows of warm dark-oak pews w/ crimson runners, tall `END_ROD` candelabras, 4 arched side chapels (`2` room-clear-gated `common` chests).
  - **Astral Cloister Crossing:** circular glowing mirror reflection pool, suspended golden-sky Armillary Sphere, 4 corner reliquary display pillars.
  - **West Wing (*Sanctuary Library*):** 2-story bookshelves, wooden mezzanine balcony, complete **Lv.30 Enchanting Table** (`2` room-clear-gated `rare` chests).
  - **East Wing (*Hanging Sky Garden*):** celestial fountain pool, cherry & flowering azalea trees, mossy floral terrace (`2` room-clear-gated `rare` chests; **no** Equinox Forge here!).
  - **Choir of Dawn:** twin 14-block **Grand Golden Pipe Organs**, tiered choir stalls w/ music lecterns (`2` room-clear-gated `rare` chests).
  - **Grand Sanctuary Arena:** keeps central `r = 22` combat floor 100% open; adds circular **upper Triforium Gallery**, `12` wall sconces, crimson velvet drapes & twin angel wing statues behind Throne Dais.
  - **Hidden *Apse Reliquary Vault* (`z = -100..-87`):** sealed behind Solariel's throne by golden glass until her **first defeat** (`unlockApseVault` + `/summon` fallback via `knownCenters`) → unseals doorway, reveals the **`Equinox Forge`**, and spawns **`1 CHEST_BOSS` + `2 CHEST_RARE`**!
- [x] **High-Tier Enchanted Books:** Added `enchant_with_levels` (25–30 / 30, `treasure: true`) books into `celestial_spire/rare.json` and `boss.json`.
- [x] **Build, Tests & Live Verification (`cat_v2_01..07.png` at `1920×1009`):**
  - `gradle.bat jar test --no-daemon`: **`BUILD SUCCESSFUL`**, **`284` suites / `2,085` tests (`2,066` pass, `19` skip, `0` fail, `0` err)**; `duality-4.0.0.jar` = **`26,037,149` bytes**.
  - Live `runClientSolo`: **`85 FPS`** in Nave, stunning visuals across all 7 rooms, **`✦ Nave of Radiance cleared — Gate I unsealed!`**, **`✦ The Apse Reliquary Vault unseals — the Equinox Forge awaits!`** + **`3/3 Test passed`** (`equinox_forge`, `chest`, `air`), `0` mod warnings/errors. `warden_dragon.animation.json` and `global_loot_modifiers.json` untouched.

---

## DUALITY v4.6.3 — FULL PERFORMANCE AUDIT & HOT-PATH OPTIMIZATION (2026-12-31 16:14 +07:00)

- [x] **1-`GeoCube`-Per-Bone Packing for Sabers & Tridents:** `SaberMeshQuads` & `TridentMeshQuads` now pack all bone triangles into **1 `GeoCube`** (`GeoQuad[] quads`) instead of 1 `GeoCube` per triangle (cutting thousands of `PoseStack.push/pop` calls per frame for Z Saber, ZX Saber, and all 9 Primordial Tridents); updated `SaberGeoModelFactory.countCubes()` & `TridentGeoModelFactory.countCubes()` to sum `cube.quads().length`, and updated `TridentMeshQuadsTest`.
- [x] **Zero-Allocation Fast Triangle Rendering Everywhere:** Wired `V4FastCubeRenderer.renderCube(...)` into `SecretSaberItemRenderer` (+ zero-alloc `emitBoneRaw` reusing degenerate `v3 == v0`), `PrimordialTridentItemRenderer`, and `EquinoxForgeBlockEntityRenderer`.
- [x] **O(1) Idle Skip on `ElementAuraRenderer`:** Added `ClientElementCache.hasAnyAfflictions()` early-return so `ElementAuraRenderer.onRenderLevelStage` stops scanning `mc.level.entitiesForRendering()` every frame when no entity has active elemental afflictions.
- [x] **Zero Per-Frame List Churn & Batched `CopyOnWriteArrayList` Removal:** Replaced per-frame `new ArrayList<>()` scratch allocations in `DawnSeraphVfxRenderer`, `StaffScytheVfxRenderer`, and `V4MobVfxRenderer` with reusable static scratch lists; fixed `V4MobVfxRenderer` calling `ACTIVE.remove(fx)` inside the loop (now batched into a single `ACTIVE.removeAll(EXPIRED_SCRATCH)`).
- [x] **Build & Targeted Tests:** `duality-4.0.0.jar` rebuilt cleanly; **`450/450`** targeted tests pass (`*Saber*`, `*Trident*`, `*EclipseBlade*`, `*V4*`, `*Element*`, `19` skipped, `0` fail, `0` err) after updating `TridentMeshQuadsTest`.

---

## DUALITY v4.6.2 — WARDEN DRAGON LOOT, DYNAMIC MANA DRAIN, ROOM-CLEAR CHESTS, PYLON CIRCLE CLAMP, DUNGEON CHEST BUFF & ECLIPSE BLADE FPS (2026-12-31 16:04 +07:00)

- [x] **Trimmed Warden Dragon Drops (`loot_tables/entities/warden_dragon.json`):** Consolidated 14 independent pools down to 5 clean pools (`sovereign_echo_heart ×1`, `sovereign_scale ×2–3`, choose 1 `abyssal_forge_core` or `abyssal_ingot`, 1 bonus material `45%`, and at most 1 rare relic/artifact jackpot `35%`).
- [x] **Dynamic Max-Mana Channel Drain (`EquinoxStaffScytheMechanics` & `EquinoxStaffScytheItem`):** `computeChargeDrainPerTick(maxMana) = max(2.5, maxMana * 0.0125)` (`100 mana` → `50/s`, `775 mana` → `194/s`, always ~`4.0s` full dump).
- [x] **Room-Clear Gated Reward Chests (`CelestialSpirePiece`, `CelestialSpireBossController`, `DawnSeraphBossHandler`):** Removed all 4 pre-placed chests; `CHEST_COMMON` spawns after clearing Nave, 2 `CHEST_RARE` spawn after clearing Cloister+Transepts, and `CHEST_BOSS` spawns on the Throne Dais upon first Solariel defeat (chime + `END_ROD` sparks).
- [x] **Circular Solar Pylon Clamp (`DawnSeraphEntity.spawnSolarPylons`):** Fixed square-box diagonal overshoot (`35.3b > 28b`) by clamping both anchor and pylon positions radially within `SANCTUM_RADIUS - 5.5` (`22.5b`), with fallback lookup of `CelestialSpireData.knownCenters` for `/summon` inside a Cathedral.
- [x] **Endgame Dungeon Chest Rebalance:** Upgraded `celestial_spire/{common,rare,boss}.json` (guaranteed `equinox_heart`, `celestial_ingot ×3–5`, `netherite_ingot`/`enchanted_golden_apple`/`divine_core`, high-tier Relics/Artifacts/Templates) and replaced filler iron/lapis/gold in `warden_depths/{common,deep}.json` with diamonds, echo shards, and netherite scrap.
- [x] **Combat FPS Overhaul:** Packed `EclipseBladeMeshQuads` into 1 `GeoCube` per bone (eliminating thousands of `PoseStack` push/pops per frame), wired `V4FastCubeRenderer` + zero-alloc `emitBoneRaw` (reusing degenerate `v3 == v0`) in `EclipseBladeItemRenderer`, and capped `StaffScytheVfxRenderer` `MAX_ACTIVE 256→128` / `CULL_DIST 72→60b`.
- [x] **Note:** Per user request, skipped re-running JUnit test suite after this final pass; packaged via `gradle.bat jar --no-daemon`.

---

## DUALITY v4.6.1 — CRITIC PLAYTHROUGH FIXES, CATHEDRAL GATE DISCOVERY & GLOWING/V4 FPS OVERHAUL (2026-12-31 15:52 +07:00)

- [x] **HUD & Boss Bar Clarity:** `ElementSkillHudOverlay` shifts mana bar above Netherite armor icons (`screenHeight - 70` when armored); `BossBarRenderer` suppresses `duality:ender_dragon` for a single clean vanilla End boss bar.
- [x] **Celestial Cathedral Gate, Transept & Carpet Fixes:** Aligned `openGate` with `buildSealedGate` (Gate I/II `(4, 8)`, Gate III `(5, 9)`), widened Cloister checks to `TRANSEPT_HALF_W = 36`, placed `GLOWSTONE` under `GLASS_GOLD` carpets, and added `CelestialSpireData.knownCenters` + `tryDiscoverPlacedCathedral` fallback so `/place structure` Cathedrals auto-open Gates I/II/III and spawn Solariel cleanly.
- [x] **3-Boss & Weapon Rebalance:** `DawnSeraphEntity` `MAX_HEALTH 360 → 960`, 2s `phaseGateTicks` (`0.15F` DR), once-per-spawn `[BOSS ENCOUNTER]`; `WardenDragon` `SONIC_DAMAGE 13→8`, `SONIC_SECONDARY 5→3.5`, `ELEMENTAL_BREATH 4→2.5`, `WORLD_BREAK` sonic `12→6`, `DAMAGE_TAKEN_MULTIPLIER = WardenDragonPoise.DEFAULT_DAMAGE_MULTIPLIER = 0.30F`; monotonic `effectiveMana` soft-cap above `250` on Staff/Scythe; grounded `plantSword()` (spark over End void).
- [x] **`GLOWING` Lag Bomb & Sculpted v4 Model FPS Overhaul:** `LightBehavior` omits `MobEffects.GLOWING`; `EquinoxStaffScytheItem` removes beam `GLOWING`; all 7 sculpted entities override `isCurrentlyGlowing() { return false; }` (keeps `WardenDragon` on `GpuSkinningPipeline`, preventing `OutlineBufferSource` CPU fallback of 172,019 verts); `EquinoxStaffScytheRenderer` upgraded to widened `V4SelectiveGlowLayer<T extends GeoAnimatable>`; added zero-alloc `V4FastCubeRenderer` across all 6 v4 entity renderers + Staff-Scythe; mob glow cull `28→20b`, boss/pylon `36→28b`.
- [x] **Clean Logs:** `CurseEffectParser` recognizes `"attack damage"` and `"movement speed"` clauses silently (already enforced by `AttributeEffectType.ID`).
- [x] **Build, Tests & Live Verification (`v47_*`, `v47b_*`, `v48_*`):** `284` suites / `2,085` tests (`2,066` pass, `19` skip, `0` fail, `0` err), `duality-4.0.0.jar` = `26,021,394` bytes. Gate I opened from pure `/place structure` (`v48_01_gate1_opened.png`, `3/3 Test passed`), **`62 FPS / 2 ms / 000 MB/s`** across all 7 v4 models + Staff-Scythe + `421` glowing targets (`v48_02`), **`164 FPS / 2 ms / GPU 49%`** on Warden Dragon **with `GLOWING` applied** (`v48_03`), `0` mod warnings/errors.

---

## DUALITY v4.5.0 / v4.6.0 — SKILL WHEEL, FREE-EQUIP ALIGNMENT, 3D LIGHT-STREAK VFX, CINEMATIC SFX & CRUCIFORM GOTHIC CELESTIAL CATHEDRAL (2026-12-31 14:21 +07:00)

- [x] **100% Pure English UI & Whisper-Quiet Minimalist HUD:** Translated all player-facing strings in `EquinoxStaffScytheItem`, Patchouli Guide Book (`version: 6`), and items to pure English (`0` Vietnamese chars in JSON resources). Redesigned `WeaponSkillHudOverlay` into a quiet faded skill name tag (zero `[R]`/`[V]` labels, zero opaque box clutter), thinned `ElementSkillHudOverlay` mana bar to `3px` with readout neatly beside the bar (`baseX + BAR_WIDTH + 5`), removed duplicate single-slot `Slot:` line in `EquipmentTooltip`, and silenced repetitive actionbar spam in `EquinoxStaffScytheItem`.
- [x] **Free-Equip Alignment Policy (`AlignmentManager.java`):** Removed hard score-shortfall equip locks and stance suppression (`checkEquip()` returns `null`, `onCuriosPoll` keeps all worn items active) so players can immediately equip and use any looted Artifact/Relic without crafting filler lower-tier gear, while Alignment stance tracking & Resonance synergy remain active.
- [x] **Depth-Tested 3D Light-Streak VFX Overhaul (Zero Flat Glowing Slabs, Zero Cloud/Wall Bleed):**
  - Added `DualityVfxRenderTypes` (`DARK_STREAK`, `SOLID_STREAK`, `ADD_STREAK`, `LEQUAL_DEPTH_TEST`, `NO_TEXTURE`, `POSITION_COLOR`, running at `RenderLevelStageEvent.Stage.AFTER_ENTITIES` before clouds & water).
  - Rewrote `StaffScytheVfxRenderer` & `DawnSeraphVfxRenderer` into pure sculpted 3D light-streaks: 4-bevel diamond spirit swords with dark-obsidian spines, tapered razor crescent slashes (`(1-u²)^1.65`), true 3D corkscrew helical solar laser beam + compact forward iris ring, airy wireframe Heaven's Gate (zero cloud clipping), dual counter-rotating tilted Aegis of Blades rings. Switched `V4MobVfxRenderer` to `AFTER_ENTITIES` + explicit `enableDepthTest()` / `GL_LEQUAL`.
- [x] **15 Redesigned Cinematic Combat SFX (`tools/audio/generate_seraph_angelic_sfx.py`):** Replaced weak music-box plucks (`-23 dBFS`) with layered sword-draw rings, scythe air-rips, solar laser harmonics, archangel brass/choir swells, and shattering crystal bursts. Acoustic audit **`15/15 PASS`** (RMS **`-16.74` to `-14.12 dBFS`**, Peak **`-4.53` to `-2.91 dBFS`**, zero clipping).
- [x] **Monumental Flying Cruciform Gothic *Celestial Cathedral* (`CelestialSpireLayout` & `CelestialSpirePiece`):** Rebuilt using `WardenDepthsPiece` techniques (pure coordinate-deterministic placement, zero chunk-seeded RNG): sculpted floating quartz-calcite-gold sky island (`BASE_ISLAND_Y=152`), Grand South Terrace, Twin `44`-block Gothic Bell Towers w/ hanging bells & cross finials, `11`-block Rose Window, vaulted High Nave w/ fluted arcades, inverted-stair arch haunches, flying buttresses, pitched quartz-stair roofs & chandeliers, West/East Transepts (`±36`), `56`-block Crossing Lantern Spire, Choir Pylon shrines, and **`56`-block Circular Amphitheater Boss Sanctuary** (`SANCTUM_HALF_W=28`) w/ inlaid golden astrolabe floor, `12` piers, open sky-oculus ribbed dome, raised Throne Dais, `3×3 GOLD_BLOCK` Rematch Beacon Altar, and `15`-block Apse Rose Window. Full unbreakable protection (`CelestialCathedralProtection`) & chamber progression (`CelestialSpireBossController`).
- [x] **Dawn Seraph Non-Player Combat Fix (`DawnSeraphEntity.java`):** Replaced all hardcoded `Player.class` damage/knockback loops across all 7 boss skills + `pushBackPlayers` + `applyMarkedDamage` with `isValidCombatTarget(LivingEntity)` (fixes Iron Golem / summon / mob solo fights dealing 0 dmg while excluding friendly-fire on Pylons & Cathedral guards).
- [x] **Mob & Boss FPS Optimization (`V4SelectiveGlowLayer` + `tools/v4/decimate_v4_models.py`):**
  - Added per-quad glowmask caching & distance culling (`28b` mobs, `36b` boss/pylon) cutting glow passes by `64%–99.5%`.
  - Soft silhouette-preserving per-bone decimation preserving delicate wings/cloaks/halos (`dawn_seraph 10,258→6,198t`, `solar_sentinel 7,900→3,896t`, `umbral_stalker 7,886→3,900t`, `astral_acolyte 4,120→2,596t`, `elemental_wisp 2,224→948t`, `solar_pylon 3,316→999t`).
- [x] **New v4.5.0 Content:** Keybinds (`R` Wheel, `V` Skill), Base Mana `100`, 9 animated `32×128` Mana/Regen/Anti-Interrupt Artifacts & Relics (incl. `covenant_of_two_skies` Mythic), Equinox Staff-Scythe rework (`Myriad Swords`, `Sword Tempest`, `Spellblade Arts`, `Aegis of Blades`, `Eclipse Ward`, `Soul Recall`), Equinox Forge v4.4.0 (`16` recipes), HTML simulator (`docs/van_kiem_quy_tong_simulator.html`).
- [x] **Live Visual Verification (`v46_01b..09.png` at `1920×1009`):** Verified crisp 3D light-streaks, zero cloud bleed, clean minimal HUD, single `Slot: Artifact` tooltip, monumental Gothic Cathedral exterior/Nave/56b circular Boss Arena, Solariel vs Iron Golem firing straight on target, uncapped **`64 fps` / `20.000 TPS`** (`Integrated server @ 2 ms`) looking straight at all 4 mobs + `Equinox Forge` (`GPU: 77%`, `0` mod/texture/recipe errors).

---

## DUALITY v4.2.0 / v4.3.0 — 3× MODEL FPS OPTIMIZATION, DAYTIME HOSTILE AI, READABLE ARPG VFX & QUIET CELESTIAL SFX (2026-12-31 11:24 +07:00)

- [x] **CPU/FPS Overhaul (3× Lighter Geometry + 1-`GeoCube`-Per-Bone + Selective Glow):**
  - `V4MeshQuads.java`: Packed all triangles of each bone into **1 `GeoCube`** (`GeoQuad[] quads`) instead of 1 `GeoCube` per triangle (`33,186 → 32` `PoseStack.push/pop` calls/frame on `dawn_seraph`); updated `V4PolyMeshGeoModelFactory.countCubes()` to sum `cube.quads().length`.
  - `DawnSeraphRenderer.java` & `SolarPylonRenderer.java`: Selective glow skip (`inGlowPass` skips 13 opaque/base bones on `dawn_seraph` and `petal_0..3`/`cap_top` on `solar_pylon`).
  - `tools/v4/aaa_mesh_lib.py` & `tools/v4/build_dawn_seraph_and_pylon.py`: Removed redundant `double_sided=True` on already double-shelled `cloth_drape` & `kite_shield`; applied silhouette-preserving LOD tessellation caps; rebuilt all 7 `duality_v4` `poly_mesh` models from **`121,772` → `41,634` total tris (3× lighter, `0` issues)**:
    - `dawn_seraph`: `33,186 → 10,258` tris (`32` bones)
    - `solar_sentinel`: `24,294 → 7,900` tris (`24` bones)
    - `umbral_stalker`: `15,654 → 7,886` tris (`23` bones)
    - `equinox_staff_scythe`: `21,854 → 5,930` tris (`6` bones)
    - `astral_acolyte`: `15,456 → 4,120` tris (`15` bones)
    - `solar_pylon`: `5,648 → 3,316` tris (`9` bones)
    - `elemental_wisp`: `5,680 → 2,224` tris (`11` bones, `7` biome atlases)
- [x] **6 Supersampled Angelic VFX Textures (`blur:true` `.mcmeta`) & Readable ARPG Telegraphs:**
  - `tools/v4/generate_seraph_vfx_textures.py` generated `assets/duality/textures/vfx/seraph_{mandala,halo_seal,beam,slash,feather,starflare}.png` + `.png.mcmeta` (`"blur": true, "clamp": true`) eliminating `GL_NEAREST` pixel stair-stepping.
  - `DawnSeraphVfxRenderer.java`: Batched `POSITION_TEX_COLOR` passes across all 6 textures + dark-ink contrast backing + `64` tumbling feathers pool + `0%→100%` expanding fill telegraphs (`KIND_ZENITH_RAIN`, `KIND_CROSS_LANCE`, `KIND_DAWN_JUDGMENT`, `KIND_SWEEP`) + bolder 3D diamond `KIND_HALO_BARRAGE` spears.
  - `V4MobVfxRenderer.java`: Replaced untextured `POSITION_COLOR` quads with batched `POSITION_TEX_COLOR` passes reusing the 5 core `seraph_*.png` textures + obsidian-ink backing + `0%→100%` progress-filling telegraphs (Wisp Nova, Sentinel Joust Lane, Acolyte Starfall), `CopyOnWriteArrayList`, `MAX_ACTIVE=48`, `64b` cull, `try/finally` GL/buffer guards.
- [x] **Unconditional Daytime+Nighttime Hostile Aggro, Smart AI & Snappy Cadence:**
  - `ElementalWispEntity`: Fixed daytime pacifism bug (`mustSee=false` + `getNearestPlayer(20.0)` fallback), orbit/kite hovering (`2.1b` above target, `5.5..11.5b`), snappy `castCooldown=12→30..42t` (`6t` telegraph) & `novaCooldown=24→65..80t` (`10t` telegraph).
  - `UmbralStalkerEntity`: `mustSee=false`, `FOLLOW_RANGE=28`, `SPEED=0.36`, `MeleeAttackGoal(1.28, true)`, `blinkCooldown=18→60..76t`, `rendCooldown=26→54..68t` (`8t` telegraph).
  - `SolarSentinelEntity`: `mustSee=false`, `FOLLOW_RANGE=26`, `SPEED=0.30`, `MeleeAttackGoal(1.15, true)`, `joustCooldown=20→68..84t` (`12t` telegraph), `bashCooldown=16→52..66t` (`7t` telegraph).
  - `AstralAcolyteEntity`: `mustSee=false`, `FOLLOW_RANGE=28`, kite/orbit spacing (`7.5..15.5b`), `castCooldown=16→44..56t`, chant shortened `40→22t` (ally ward at `10t`, locks `anchorX/Y/Z` at `22t`), `STARFALL_TELEGRAPH_TICKS=16`.
  - `DawnSeraphEntity`: Telegraphed `sweepTelegraph=8t`, staggered 5-spear `barrageTelegraph=24t`, 3-lance cascading `Zenith Lance Rain`, hover commitment during telegraphs, snappy `attackCooldown` (`20t` initial, P1 `28..36t`, P2 `24..30t`, P3 `20..26t`, Judgment `56t`), all `playSound` volumes lowered to `0.65F–0.90F`.
- [x] **Quiet, Velvet-Pure Celestial & Mob SFX (`tools/audio/generate_seraph_angelic_sfx.py` + `sounds.json`):**
  - Remastered **10** mono `44.1 kHz` Ogg Vorbis cues (`40 ms` pre-delay damped reverb `LPF 4.2 kHz`, `-3.8 dB @ 3.6 kHz` de-harsh EQ, `LPF 8.2 kHz`, minimal air noise `0.10`; `sounds.json` `vol=0.75–0.85`). Measured via `ffmpeg` decode: RMS **`-19.18` to `-20.39 dBFS`**, Peak **`-10.75` to `-15.69 dBFS`**, `<180 Hz` = **`0.10%–1.53%`**, power-weighted centroid **`710–1,870 Hz`** (zero clipping, zero harshness, zero muddy bass).
- [x] **Build, Tests & Live Verification (`v44_01..11.png` at `1920×1009`):**
  - `gradle.bat jar test --no-daemon`: **`BUILD SUCCESSFUL in 54s`**, **`283` suites / `2,080` tests (`2,061` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-4.0.0.jar` (**`26,011,821` bytes**, `2026-12-31 11:18:40`).
  - Live `runClientSolo` confirmed all 7 optimized `[DualityV4] baked sculpted poly_mesh:` counts (`2224`, `4120`, `3316`, `7886`, `10258`, `5930`, `7900`), **`0` mod/texture/recipe/runtime errors**, daytime non-provoked aggro across all 4 mobs (`v44_03`, `v44_03b`), **FPS jumped `51 → 108–114 FPS`** (`109 fps` idle boss `GPU: 24%`, `108–109 fps` heavy Phase 2/3 mandala+rain+feathers `GPU: 49%–82%`, `110–114 fps` Staff-Scythe `GPU: 21%–34%`), **`20.000 TPS` (`2.959 ms` Overworld / `3.129 ms` overall)**. `warden_dragon.animation.json` and `global_loot_modifiers.json` confirmed untouched.
  - Known minor cosmetic notes: tiny lathe-collar shading notch on top vertical spike of `equinox_staff_scythe` (`v44_09`/`v44_10`, non-blocking); `v44_02` background gray slab verified via crop to be a pre-existing stone-bricks platform left in the `"New World"` test save, not a mesh defect.

---

## DUALITY v4.1.0 — AAA CONCEPT-FAITHFUL HIGH-POLY MODELS, ARTICULATED RIGS & BOSS/MOB SKILL OVERHAUL (2026-12-31 10:50 +07:00)

- [x] **All 7 Concept-Faithful Sculpted `duality_v4` `poly_mesh` Models + `1024×1024` Painterly Atlases & Glowmasks (`121,772` Total Triangles):**
  - Built shared studio generator `tools/v4/aaa_mesh_lib.py` (`StudioAtlas1024` 4×4 `256×256` tiles, `AAABoneMesh`, `AAAGeoModel`, `lathe`, `cloth_drape`, `spline_tube`, `torus`, `gem`, `airfoil_blade`, `feather`, `wing_blade`, `starburst_relief`, `filigree_scroll`, `kite_shield`) and 4 per-model builders matching all 7 user-approved 2D concept arts 1:1 (`cubes=0`, `rest_rot=0`, `bad_idx=0`, `uv_oob=0`, `0` missing animated bones):
  - `dawn_seraph` (`33,186` tris / `32` bones / `6` clips: `idle`, `sweep`, `thrust`, `judgment`, `stagger`, `pillar_cast`, `glow_px=5.5%`).
  - `solar_sentinel` (`24,294` tris / `24` bones / `5` clips: `idle`, `guard`, `sweep`, `charge`, `bash`, `glow_px=6.2%`).
  - `equinox_staff_scythe` (`21,854` tris / `6` bones / `5` clips: `idle_staff`, `idle_scythe`, `transform_to_scythe`, `transform_to_staff`, `cast_pulse`, `glow_px=9.2%`, calibrated `equinox_staff_scythe.json` display poses).
  - `umbral_stalker` (`15,654` tris / `23` bones / `4` clips: `idle`, `walk`, `slash`, `blink_strike`, `glow_px=10.0%`).
  - `astral_acolyte` (`15,456` tris / `15` bones / `3` clips: `idle`, `chant`, `starfall`, `glow_px=8.9%`).
  - `elemental_wisp` (`5,680` tris / `11` bones / `3` clips: `idle`, `cast`, `nova`, 7 biome `1024×1024` atlases, `glow_px=14.0%`).
  - `solar_pylon` (`5,648` tris / `9` bones / `1` clip: `idle`, `glow_px=2.9%`).
- [x] **Bespoke Boss, Mob & Weapon Skill/VFX Overhaul (`PROTOCOL_VERSION="21"`, `36` Packets):**
  - `DawnSeraphEntity`: 3 phases / 7 skills (*Solaris Sweep*, *Gilded Lance Thrust*, *Halo Barrage*, *Zenith Lance Rain*, *Sanctuary Pillar Ring*, *Twin Cross-Lance*, *Dawn Judgment*), `pillar_cast` trigger, `cancelAllTelegraphs()` on shatter/phase transition.
  - `SolarPylonEntity`: staggered 18t `KIND_PYLON_BEAM` tether + death shatter burst.
  - `DawnSeraphVfxRenderer`: 12 `SolarielVfxPacket` kinds (`KIND_CROSS_LANCE=8`, `KIND_PILLAR_RING=9`, `KIND_AEGIS_DOME=10`, `KIND_SKY_MANDALA=11`), two-pass dark-core + additive, `MAX_ACTIVE=36`, `96b` cull.
  - 4 Mob Bespoke Skills & `V4MobVfxPacket` (`12` kinds) + `V4MobVfxRenderer` (`CopyOnWriteArrayList`, `MAX_ACTIVE=48`, `64b` cull): `ElementalWisp` (*Resonance Orb Volley* + *Harmonic Nova*, 7 biome ARGB tints), `UmbralStalker` (*Shadowstep Blink-Ambush* + *Twin Mantis X-Slash* + *Abyssal Rend Wave*), `SolarSentinel` (*Aegis Bulwark Counter* + *Radiant Joust Charge* + *Sunburst Shield Bash*), `AstralAcolyte` (*Chant Sigil & Astral Ward Tether* + *Constellation Starfall*).
  - `EquinoxStaffScytheItem`: 2.4b `KIND_ECLIPSE_REAP` crescent cleave on Scythe LMB + layered dark-core/additive `StaffScytheVfxRenderer`.
- [x] **Independent `Gemini Helium (Medium)` Audit (`PASS WITH FIXES`, `0 CRITICAL`, `0 HIGH`):**
  - Filtered `isSpectator() || isCreative()` before knockback/debuffs in `DawnSeraphEntity.pushBackPlayers`, `ElementalWispEntity.detonateHarmonicNova`, and `SolarSentinelEntity` (joust + bash).
  - Added zero-vector fallback in `DawnSeraphEntity.startSolarisSweep`.
  - Wrapped per-effect `pose.pushPose()` / `buf.begin()` / `tess.end()` / `pose.popPose()` in `try/finally` (checking `buf.building()`) across `DawnSeraphVfxRenderer`, `V4MobVfxRenderer`, and `StaffScytheVfxRenderer`.
  - Added `CULL_DIST_SQ=64^2`, negative-age prune, and Awakened additive alpha cap (`0.92F → 0.80F`) in `StaffScytheVfxRenderer`.
  - Confirmed `warden_dragon.animation.json` and `global_loot_modifiers.json` untouched; `ModNetwork` packet IDs strictly appended.
- [x] **Build, Tests & Live 360° / Combat VFX Verification:**
  - `gradle.bat jar test --no-daemon`: **`BUILD SUCCESSFUL`**, **`283` suites / `2,080` tests (`2,061` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-4.0.0.jar` (**`27,411,289` bytes**).
  - Live `runClientSolo` (`v42_live_01..11.png` at `1920×1009`): all 7 `[DualityV4] baked sculpted poly_mesh:` lines verified (`5680`, `15456`, `5648`, `15654`, `33186`, `21854`, `24294`), `0` errors in `ContentReloadListener`/`ReactionLoadReport`/`ResistanceLoadReport`, `0` `ERROR`/`FATAL`/`Exception`/`Missing texture`/`Unable to load`, live `Dawn Judgment` + `Sky Mandala` + `Halo Barrage` captured at **`20.000 TPS` (`3.254 ms` overall)**. Verified `astral_acolyte` bbox `X=[-13.9,14.0] Y=[2.2,42.7] Z=[-8.0,8.7]` (zero stray vertices).

---

## DUALITY v4.0.1 — AAA SCULPTED `poly_mesh` REWORK OF ALL 8 v4.0.0 MODELS (2026-12-31 10:01 +07:00)

- [x] **Dedicated `duality_v4` Sculpted `poly_mesh` Pipeline:** Added `V4MeshQuads.java` & `V4PolyMeshGeoModelFactory.java` (registered in `ModClientEvents`), enforcing strict sculpted `poly_mesh` geometry (zero Bedrock cubes, zero bone rest rotations, X-mirror outward winding) and deleted all 7 old cube `.geo.json` files from `assets/duality/geo/`.
- [x] **All 7 Sculpted GeckoLib 4 `poly_mesh` Rigs + `512×512` Painterly Atlases (`tools/v4/generate_v4_models_and_textures.py`):**
  - `dawn_seraph` (**`5,460` tris**, `glow_px=6.3%`): 6 lush overlapping curved golden-ivory feathered wings, 3 smooth 24-segment beveled golden armillary halos, sunburst diadem helm, pleated crimson-white floating vestments, Solaris Greatspear + Astrolabe Buckler.
  - `solar_pylon` (**`976` tris**, `glow_px=2.2%`): split hexagonal alabaster obelisk + double-ended octagonal sun crystal + dual golden gyroscopes.
  - `elemental_wisp` (**`940` tris**, `glow_px=3.0%`, 7 biome atlases): faceted teardrop crystal heart, bold filigree ribs, 4 sculpted crystal moth wings, tilted halo w/ floating motes.
  - `umbral_stalker` (**`1,050` tris**, `glow_px=4.4%`): hunched ribbed violet-obsidian assassin, twin curved horns, glowing eyes/heart, tattered cloak tendrils, curved diamond-beveled Void Mantis scythe-blades.
  - `solar_sentinel` (**`1,352` tris**, `glow_px=4.4%`): winged cathedral templar knight, plumed Gothic barbute, arched convex kite greatshield, fluted sun-lance w/ properly seated vamplate guard.
  - `astral_acolyte` (**`1,724` tris**, `glow_px=3.8%`): flared pleated ivory bell-robe, starry-indigo cloak & front stole, golden waist sash & arched mantle, glowing twin star-gem eyes, astrolabe scepter & halo.
  - `equinox_staff_scythe` (**`1,438` tris**, `glow_px=2.8%`): fluted octagonal polearm, twin-wing guard, dual intersecting astrolabe sun-orb, **1 continuous 14-station Bezier crescent scythe blade** w/ gold dorsal spine (zero detached segments!).
- [x] **Sculpted `Equinox Forge` Altar + Rotating Celestial Rings:** Upgraded `models/block/equinox_forge.json` + painterly `64×64` textures (stepped plinth, recessed glowing core, corner buttresses, inlaid Solar-Lunar compass plate, 4 angled gilded cradle prongs) + dual counter-rotating Solar gold & tilted Lunar violet astrolabe halo rings in `EquinoxForgeBlockEntityRenderer.java`.
- [x] **Contract Test, Build & Live 360° Verification (`v41_01..08`):** Added `V4PolyMeshContractTest.java`, updated `ModelResourcePipelineTest.java` (`duality_v4` allowlist), upgraded headless software renderer `tools/v4/render_v4_3d_audit.py` (`v41_models_polymesh_audit.png`). `gradle.bat jar test --no-daemon` → **`283` suites / `2,080` tests (`2,061` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-4.0.0.jar` (**`21,503,711` bytes**). Live `runClientSolo` (`1920×1009`) confirmed all 7 `[DualityV4] baked sculpted poly_mesh` lines, solid 360° Front & Back silhouettes (`v41_01..08`), **`20.000 TPS` (`3.005 ms` Overworld / `3.191 ms` overall)**, **`0` `ERROR`/`FATAL`/`Exception`/`Missing texture`**.

---

## DUALITY v4.0.0 — DAWN & EQUINOX EXPANSION (2026-12-31 03:13 +07:00)

See `docs/DUALITY_4_0_EXPANSION_PLAN.md` for full architecture and balance specification.
- [x] **Pillar 1 — Celestial Spire & Dawn Seraph (Solariel, The Gilded Arbiter):** Added Overworld sky dungeon `duality:celestial_spire` (`Y=166..208`, open central ascent shafts, south bridge sky-pad, dual non-colliding updrafts, real `3×3 GOLD_BLOCK` pyramid beacon rematch altar), `DawnSeraphEntity` (6-wing GeckoLib 3D boss, persisted `StaggerTicks`/`PylonCooldown`/`SanctumKey`, telegraphed `Halo Barrage`/`Zenith Lance Rain`/`Dawn Judgment`, Aegis shatter cancel), `SolarPylonEntity`, `DawnSeraphBossHandler` (per-player first-kill advancement rewards, Peaceful/discard recovery), `SolarielVfxPacket`, `Equinox Compass` Shift+RMB Spire locator, `equinox_heart`, `solariel_feather`, `gilded_armillary_core`, `arbiter_halo_relic`, `dawn_seraph_trophy`, and 3 advancements (`enter_celestial_spire`, `slay_spire_sentinel`, `slay_dawn_seraph`).
- [x] **Pillar 2 — 3D Equinox Forge Pedestal:** Added `ModBlocks.EQUINOX_FORGE`, `ModBlockEntities`, `EquinoxForgeBlock`/`BlockEntity`/`Recipe` (`duality:equinox_forge` JEI-visible, `3.5s` ritual, re-checks recipe at `70t`, `imbueEnabled` guard, rejects already-awakened inputs & clears `Damage`), `EquinoxForgeVfxPacket`, and floating 3D showcase BER (`EquinoxForgeBlockEntityRenderer`).
- [x] **Pillar 3 — Universal Elemental Imbuing:** Added `9` temporary Oils (pinned to Basic Charms in recipes), `9` permanent Runestones, `Purifying Whetstone`, `ElementalImbueHelper`/`Events`/`TooltipEvents` (read-only `peek()` tooltip, `loadedFromDisk()` + `duality_imbue_checked`, `ThrownTrident` support via `addAdditionalSaveData("Trident")`, `DamageTypes.PLAYER_ATTACK` melee gate, pruned `ICD_MAP`, `imbueEnabled` toggle).
- [x] **Pillar 4 — 4 Custom 3D GeckoLib Mobs (No Blender):** Procedural GeckoLib 4 models, animations, shaded atlases, and `<1%` glowmasks for `ElementalWisp` (7 biome variants), `UmbralStalker`, `SolarSentinel` (arrow reflection shield), and `AstralAcolyte`, plus `MobSpawnPlacements`, 3 Forge `biome_modifier` JSONs, and `MobRarityEvents` caps (`Wisp <= EPIC`, others `<= LEGENDARY`, bosses excluded).
- [x] **Pillar 5 — Transforming Equinox Staff-Scythe:** Added `EquinoxStaffScytheItem`/`Math`/`StaffScytheVfxPacket`/GeoModel/Renderer + hooks in `PlayerSkillController` & `ElementSkillCastManager` (Solar Staff mana discount + `0.85F` cast speed + `Astral Bolt` raycast; Lunar Scythe XZ-flattened cleave + mana siphon + boss-immune-pull `Eclipse Reap` w/ separate `PD_REAP_READY` CD; *Equinox Flow* Harmonic Surge cleared only on `result.success()` for `_sigil`/`_ritual`).
- [x] **Assets, Audio, Docs & Network:** Protocol **`20`** (`35` packets); `tools/v4/generate_v4_models_and_textures.py` (7 articulated GeckoLib 4 models, `equinox_forge` block model, 24 animated `32×192` sprites); `tools/audio/generate_v4_sfx.py` (`18` mono `44.1 kHz` Ogg Vorbis SFX, `0.74` peak cap); `en_us.json` (`1,031` keys); Patchouli `v4.0.0` (`version: 4`, 2 new entries); `CodexScreen` `v4.0` + 5 Bestiary/`equinox_staff_scythe` entries; updated contract tests.
- [x] **Independent Audit & Live Verification (`v40_live_*`):** Fixed all CRITICAL/HIGH and major MEDIUM/LOW findings from read-only audit (`b1a66569`). First live `runClientSolo` pass caught oversized 1P/3P `equinox_staff_scythe` transforms and a detached `lunar_glow` blade segment under GeckoLib's rotation sign; fixed via nested child bones (`scythe_blade -> scythe_mid -> scythe_tip`) and tuned `equinox_staff_scythe.json` display transforms (`1P scale 0.40`, `3P scale 0.58`, `GUI 0.42`). Rebuilt, re-verified live (`v40_live_08..12`: crisp 1P Staff, seamless 1P/3P Scythe, `Equinox Forge`, all 4 mobs, `Solariel` + 2 `Solar Pylons`, `/locate structure duality:celestial_spire` `[-640, ~, -672]` in `10 ms`, `Eclipse the Dawn` challenge, **`20.000 TPS` / `2.882 ms` Overworld**, **`0` `ERROR`/`FATAL`/`Exception`/`Missing texture`/`RecipeManager` errors**).
- [x] **Verified Build, JAR & JUnit:** `gradle.bat jar test --no-daemon` **`BUILD SUCCESSFUL in 48s`**, **`282` suites / `2,079` tests (`2,060` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-4.0.0.jar` (**`20,736,826` bytes**, `duality.png: True`, `0` `.pre_*`, `0` `gametest/`, `22` `weapon_attributes`, `51` `loot_modifiers`, `18` `v4/*.ogg`).

---

## DUALITY v3.3.0 — BRUTAL AUDIT OVERHAUL & UNIVERSAL REGIONAL CHEST LOOT (2026-12-31 02:24 +07:00)

- [x] **Distribution, Logo & Config Hygiene:** Added `src/main/resources/duality.png` (`256×256` solar-lunar emblem), updated `mods.toml` (`displayURL`, `issueTrackerURL`, `geckolib [4.4,5)`, removed dead `playeranimator`), bumped `mod_version=3.3.0`, added `jar` excludes (`**/*.pre_*`, `primordial_trident_{head,shaft}.geo.json`, `com/ember/duality/gametest/**`), wired `DualityConfig.cameraShakeStrength` in `RitualCameraShake`, and hardened `DynamicLightRenderer` (`ConcurrentHashMap` + `WeakReference`).
- [x] **Onboarding, HUD, Codex, Tooltips & Advancements:** Fallback chat hint when Patchouli is absent; `hideGui` + layout declutter across `DiscoveryNotificationOverlay`, `DualityHudOverlay`, `EclipseBladeHudOverlay`, `AlignmentInventoryOverlay` (recipe book guard), `BossBarRenderer`, `ToastRenderer`, and `ElementSkillHudOverlay` (mana bar at `sh-58` w/ numeric readout, center cast bar, live keybind labels); Codex kill thresholds `1/2/5/10`, `×` close button, right-panel scroll, `v3.3`; 48-char wrapped Trident tooltips; updated `root`, `first_artifact` (+50 XP), and `equinox_slash` (+150 XP) advancements.
- [x] **Magic, Mana, Reactions & Audio:** Fixed Masterwork trap curve (`mana 1.00–1.32`, `power 1.00–1.80`, `4` Greater Essences across all 9 recipes); raised mana pool to `220.0` (`9.0/s` regen) and synced all 27 `FALLBACK_SUMMARIES`; Ritual interrupt switched to post-armor `LivingDamageEvent` (`85%` mana refund, subtle slowdown); fixed `SkillFieldManager` final pulse + `BOUNDARY_POINTS=18`; enabled `VFX_DARK` `sortOnUpload=true`; raised `MagmaPuddle`/`FrostSpore`/`VaporCloud` `VISUAL_RADIUS_SCALE` (`1.0f`), `BloomCore` (`5.0f`), and reaction bonus caps (`Melt 36`, `Steam 24`, `Eclipse 32`); added pitch randomization, `28b` reaction-text cull, and `ClipContext.Fluid.SOURCE_ONLY`.
- [x] **Weapons, Sabers, Tridents, Bosses & World:** Hardened `Everguard`, `AbyssalCleaver`, `BloodfireReaver`, `AstralFang`, `Stormchain`, `UmbralEdge`, `Soulreaper`, `Thunderheart`, `GodslayersPride`, `VoidforgedAegis` (multiplayer-safe 3P check), `AethernoxBow`, `PrimordialTrident` (void return, owner-attributed Water DoT), `SecretSaber`/`SaberCombatEvents`/`SaberUpgradeRecipe` (JEI-visible), `MobRarityEvents` (excludes `cataclysm:*`), `WardenDragon` phase pushback & cobble occlusion fixes; added craftable `the_call_of_god.json`, `WardenDepthsLocatorEvents` (Equinox Compass + rematch altar), `DualityArmorTier` `-0.14` heavy penalty, cleaner `MobRarityLoot` & `warden_depths/common.json`, fixed 3 elite `sounds.json` refs, added **21** Better Combat `weapon_attributes/*.json`, synced Patchouli `v3.3.0` (10 entries + `book.json`).
- [x] **Universal Regional Chest Loot & Gentle Bumps (51 GLMs):** Added `AddRegionalChestLootModifier` (`duality:add_regional_chest_loot`, `chance: 0.22`) covering **all** `chests/*` container tables (vanilla, Duality, modded; strictly excludes `blocks/chest`, boss-exclusives, `SECRET_SABER`, `THE_CALL_OF_GOD`, `ECLIPSE_FRAGMENT`, `RELIC_OF_*`, and `COLOSSUS`) classified into 5 tiers (`EARLY_LIGHT`, `EARLY_SHADOW`, `EARLY_GENERAL`, `MID_HAZARD`, `END_DEEP`). Gently bumped 23 dedicated material/artifact/relic chest GLMs (`1:1` parity in `ModGlobalLootModifierProvider` & `global_loot_modifiers.json`; all hard locks preserved).
- [x] **Verified Build, JAR & JUnit (No Live Game Run per User Request):** `gradle.bat jar test --no-daemon` **`BUILD SUCCESSFUL`**, **`278` suites / `2,069` tests (`2,050` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-3.3.0.jar` (**`20,202,891` bytes**, `3,244` entries, `duality.png: True`, `0` `.pre_*`, `0` `gametest/`, `21` `weapon_attributes`, `51` `loot_modifiers`).

---

## DUALITY v3.2.0 — 9 UNIQUE RITUAL VFX MONUMENTS & APOCALYPTIC SFX MASTERING (2026-12-31 00:31 +07:00)

- [x] **9 Zero-Shared-Template Ritual Monuments (`SigilRitualVfxRenderer.java`):** Full ground-up rewrite replacing the shared vertical-tube/flat-ring template with 9 completely distinct 3D silhouettes (plus 9 distinct Sigil glyphs), dark-to-bright 2-pass rendering (`Types extends RenderType` with `VFX_DARK` + `VFX_ADD` `blendFuncSeparate`, `1_048_576` buffer, `MAX_ACTIVE = 16`, `CopyOnWriteArrayList`, `LoggingOut`/`Clone` cleanup):
  - `fire`: Megumin Crimson Explosion (3 tilted sky runes, inverted hourglass volcanic stem, layered crimson/amber/gold fireballs, dark soot mushroom cap clusters, Mach ground shockwaves, 18 ballistic ember streaks).
  - `water`: Abyssal Maelstrom (wide sunken whirlpool eye, 6 spiraling wave arms, 4 crashing outer tsunami wall arcs).
  - `earth`: Tectonic Rupture (12 jagged magma-lit ground fissures + 8 outward-tilted basalt-gold monolith spires).
  - `lightning`: Heavenly Rail-Tempest (dark overhead storm anvil clouds at `y+21.5`, 1 titanic branching mega-bolt w/ sub-branches, 5 staggered satellite strikes, ground arc web).
  - `ice`: Glacier Cathedral (6 curving gothic diamond-prism arches converging at `y+15.5`, etched 6-point snowflake mandala, rotating mid-air hexagonal crystal ring).
  - `nature`: World-Tree Awakening (5 gnarled outward-arching emerald root tendrils cradling a 2-tier blooming 16-petal jade-gold lotus canopy).
  - `light`: Judgment of Dawn (3 orthogonal rotating golden armillary gimbal rings, 6 wide feathered seraphim light-wings fanning `14b`, razor-thin dawn lance).
  - `darkness`: Event Horizon Eclipse (obsidian black-hole sphere at `y+4.8`, tilted `28°` relativistic Keplerian accretion disc, perpendicular gravitational lensing halo, 8 inward-ripping void tendrils).
  - `wind`: Sky-Splitter Cyclone (swaying tilted S-curve tornado funnel of 6 continuous spiraling wind-shear ribbons + 14 orbiting horizontal razor wind-blades).
- [x] **Apocalyptic Ritual SFX & Mastering (`generate_ritual_aaa_sfx.py`, `sounds.json`, `SpellAudioLibrary.java`):** Rebuilt all 11 Ritual `.ogg` cues (`4.2–5.0s` cataclysms, pre-detonation vacuum inhale + dread silence gap on `fire`/`darkness`, `24–46 Hz` seismic sub-drops, layered distortion, multi-tap `canyon_reverb`). Adjusted WAV peak cap from `0.94` to `0.78` to eliminate Vorbis overshoot — all 11 decoded `.ogg` peaks sit at **`-0.35` to `-1.96 dBFS`** (RMS **`-7.07` to `-10.30 dBFS`**, zero clipping). Upgraded `sounds.json` Ritual entries to `volume: 2.0–2.4` / `attenuation_distance: 64` (`1.35`/`40` incantation, `1.4`/`32` backlash) and boosted `SpellAudioLibrary` Ritual cues while staying within `SpellAudioCue.MAX_VOLUME = 0.85f`.
- [x] **Build & JUnit Verification (No Live Game Run per User Request):** Fixed protected `RenderStateShard` access by wrapping `VFX_ADD`/`VFX_DARK` inside nested `Types extends RenderType`. `gradle.bat jar test --no-daemon`: **`BUILD SUCCESSFUL in 2m 16s`**, **`277` suites / `2,066` tests (`2,047` passed, `19` skipped, `0` failures, `0` errors)**, `build/libs/duality-3.2.0.jar` (**`20,319,549` bytes**, `2026-12-31 00:30:06 +07:00`). Live in-game screenshot verification deferred per user request ("tạm thời không cần run game, code xong là ok").

---

## DUALITY v3.2.0 — FACTION WEAPONS, TRIDENTS, SIGILS/RITUALS REWORK & LIGHT SMITE / SWORD QI FIX (2026-12-30 22:48 +07:00)

See `docs/DUALITY_3_2_MASTER_REWORK_PLAN.md` for full audit and design specification.
- [x] **Track 1 — Eclipse Blade Sword Qi Pure Single-Slash:** Removed ground smoke/dust, wake particles, and extra `KIND_COMBO_ARC` / `KIND_PARRY_CLASH` broadcasts from `EclipseSwordQiEntity` & `EclipseBladeItem`; kept the clean single crescent (+ Stage III T3 `Song Ảnh` echo & wall-cleave sparks).
- [x] **Track 2 — The Call of God (Light 3-Stack Under-Foot Smite & Unholy Corruption Fix):** Added `IN_RELIC_BURST` `ThreadLocal` (`try/finally remove()`), `EventPriority.LOWEST` + `!event.isCanceled()`, replaced server no-op `addParticle` with `sLevel.sendParticles`, wrapped Smite (`4f`/`10f` undead) & Corruption (`6f`) in `DualityDamageTypes.through(..., indirectMagic(null, player), dmg)`, added golden 14-point `END_ROD` + `FIREWORK` + `INSTANT_EFFECT` ring directly under mob's feet (`y + 0.12`) + 1/2-dot pips; filtered Corruption AoE with `WeaponTargeting.isHostile(player, e)`.
- [x] **Track 3 — Stormchain RMB Fix & Forked 3D Lightning VFX:** RMB usable at any charge (`Tempest Lash`: `10` dmg / `3` targets / `10b` / `+25` charge / `60t` CD; `25t` whiff CD), upgrades to `Overloaded Tempest Tether` at `100/100` (`16` dmg / `6` targets / `12b` / `8b` jump / `LIGHTNING` T2 + Slowness II); upgraded `FactionWeaponVfxRenderer` forked bolts, Bloodfire twin crimson arcs, and Everguard golden-jade banner arc.
- [x] **Track 4 — Voidforged Aegis Pure-Shield Rework & Forgiving Parry:** Added `VoidforgedAegisGeoRenderer` (smooth 1P/3P guard raise pose), converted `SwordItem` → `ShieldItem` (`2400` dura, zero `ATTACK_DAMAGE`), used `DataTickets` (no client `Minecraft` import), tracked Slam CD via `WeaponStacks` (`duality_aegis_slam_cd`, never locks right-click blocking), widened parry window (`+8t` → `19t`, `24t` CD), single non-stacking `reconcileShieldAttributes` (`+4.0` Armor, `+3.0` Toughness, `+0.15` KB Res, safe across `F` hand-swap & dual-wield), `35%` (`6–24`) reflect + `Slowness IV/Weakness II` + `+4.0` Absorption + gong SFX + `KIND_AEGIS_SLAM`.
- [x] **Track 5 — Everguard Zero-Parry Rework:** Removed `onPerfectParry` & `CombatFeelEvents`; tuned `9.0 AD / 1.75 SPD`, `+6%/stack` melee bonus, `Sovereign Banner Cleave` RMB.
- [x] **Track 6 — Bloodfire Reaver Orientation Flip & Damaging RMB:** Flipped `bloodfire_reaver.json` Y `180°` (`[0, -90, 14]` 3P / `[0, -108, 14]` 1P, mirrored lefthand); RMB costs `10%` non-lethal HP → `6.5b` / `140°` Bloodrend Cleave + `20%` lifesteal (cap `8` HP) + `Phantom Strike` + `80t` Overdrive.
- [x] **Track 7 — All 9 Primordial Tridents (+ Awakened Tier 2) Redesign:** Generated 10 opaque `512×512` entity atlases (refined hammered steel bevels) + 9 animated `32×192` 6-frame icons & `.mcmeta` via `tools/textures/redesign_tridents.py`; polished `IDLE`/`COMMAND`/`DETACH`/`IMPACT`/`RETURN` animations via `tools/trident/polish_trident_animations.py`; added `PrimordialTridentItemRenderer`, Awakened-aware `onHit(owner, target, awakened)`, held wielder passives for all 9 aspects, Survival thrown-trident synergy via `TridentStrikeEntity`, live Water soak check via `WeaponStacks.owners`, bespoke `TridentImpactVfxRenderer` (9 3D silhouettes + dark-core pass + Awakened golden crown + `clear()` on dimension change), 3 new impact SFX (`trident_impact_{kinetic,arcana,abyssal}`), 9 refreshed crafting recipes, and 9 `0.012` (`1.2%`) chest loot GLMs (`50` total in `global_loot_modifiers.json` & `ModGlobalLootModifierProvider` 1:1 parity).
- [x] **Track 8 — All 9 Sigils & 9 Rituals Redesign:** Added `SigilRitualVfxRenderer` (3D additive + dark-core spectacle hooked in `ClientElementNetworkHandler` & `RendererManager`), ally-only `verdant_ritual` heal/regen & `solar_ritual` purge in `SkillFieldManager`, 18 animated `32×192` 6-frame icons & `.mcmeta` via `tools/textures/redesign_sigils_rituals.py`, upgraded `sigil_chime.ogg` & `ritual_undertone.ogg` via `tools/audio/generate_trident_sigil_ritual_sfx.py`, rewrote & Pareto-verified all 18 skill JSONs, updated `en_us.json` (removed 5 stranded keys, restored `everguard.tooltip.brace.header` placeholders).
- [x] **Targeting Safety, Neon Audit & Verification:** Protected `AbstractVillager`, tamed `TamableAnimal`, and tamed `AbstractHorse` in `EclipseBladeItem.isDetonatableTarget` while keeping `IronGolem` hittable. Independent `Gemini Neon (Medium)` audit found **7 real bugs** (1 Critical, 2 High, 2 Medium, 2 Low) — **7/7 fixed**. Headless visual audits (`v35_bloodfire_aegis_3d_check.png`, `v35_tridents_contact_sheet.png`, `v35_sigils_rituals_contact_sheet.png`, zero OS focus stolen) **PASS**. `gradle.bat jar test --no-daemon`: **`2,064` tests (`2,045` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-3.2.0.jar` (**`19,013,015` bytes**).

- [x] **Boot-Crash Hotfix (2026-12-30 22:58 +07:00):** Removed invalid `.stacksTo(1)` after `.durability(2400)` in `VoidforgedAegisItem` (which threw `RuntimeException: Unable to have damage AND stack.` during `RegisterEvent`), added regression test `aegisPropertiesDoNotChainStacksToAfterDurability`, rebuilt **`duality-3.2.0.jar` (`19,012,998` bytes)**, **`2,065` tests (`2,046` passed, `19` skipped, `0` failures, `0` errors)**, and verified clean live `runClientSolo` boot (with `-I refmap-init.gradle`, `Sound engine started`, all atlases & Warden Dragon mesh loaded, `FPS=60`, `0` mod errors).
- [x] **Post-v3.2.0 Upgrade Pack (2026-12-30 23:25 +07:00):**
  - **True 3D Primordial Trident Redesign (All 10 Models):** Generated 10 sculpted GeckoLib `poly_mesh` geos (`456–588` tris, 7 non-overlapping `512×512` UV islands, outward normals) via `tools/trident/redesign_trident_models.py`; generated 10 smooth opaque `512×512` material atlases + 10 matching RGBA emissive glowmaps + 9 animated `32×192` icons via `tools/textures/redesign_tridents.py`; fixed `PRONG_L`/`PRONG_R` flare sign inversion & tip-joint locks in `tools/trident/polish_trident_animations.py`; added `TridentClientAnimBridge`, `TridentRenderTypes` (additive bone-tree glow, zero `Sampler2`/vertex mismatch), updated `PrimordialTridentItem`/`Renderer`/`TridentStrikeRenderer` + diagonal `gui` pose (`[-45°]`). Headless 3D audit (`v36_tridents_3d_all9.png`, `v36_tridents_anim_check.png`, zero OS focus stolen) **PASS**.
  - **Voidforged Aegis 1P/3P Blocking Pose Fix:** Added dedicated-server-safe `AegisClientAnimBridge` (`ThreadLocal<Boolean>`), updated `VoidforgedAegisItem` (`block` clip transition `3→2`), and fixed `VoidforgedAegisGeoRenderer` center-pivoted `T(+0.5)*T(t*b)*slerp(Q,b)*T(-0.5)` blends for `1P_RH/LH` & `3P_RH/LH` relative to pinned `voidforged_aegis.json` (kept JSON untouched for `LegendaryWeaponModelTest`).
  - **3-Archetype Spell Chain, Rebalance & AAA Ritual Rework:** Added 9 explicit JEI recipes (`masterwork_<el>_charm.json`: `superior → masterwork → sigil → ritual` chain validated across all 27 recipes); rebalanced `ElementCharmTier` (`BASIC`–`MASTERWORK`) & all 27 skill JSONs (fast mana-hungry Charms, AoE/debuff-heavy Sigils w/ `abyssal_sigil` `APPLY_ELEMENT` `280t`, all-in `136–158` mana / `66–84t` cast / `31–44s` CD Rituals; `0/72` Pareto dominance); added Ritual interrupt backlash (`50%` mana refund, non-lethal recoil `<= 2.0F`, `4.5b` non-griefing magic shockwave via `DualityDamageTypes.through` + `WeaponTargeting.isHostile` guard); added `RitualCameraShake` (gentle, separate from disabled `CameraImpulseRenderer`), reworked `SigilRitualVfxRenderer` (sky channeling arrays + 9 bespoke cataclysms incl. Megumin-style Fire sky pillar), synthesized 11 mono `44.1 kHz` Ogg Vorbis SFX via `tools/audio/generate_ritual_aaa_sfx.py` (`ModSounds` + `sounds.json` + `SoundRegistryIntegrityTest` + `SpellAudioLibrary`), and prefixed all 9 Ritual tooltips with `§6Ritual.` in `en_us.json`.
  - **Verified Build & JUnit:** `gradle.bat jar test --no-daemon` **`BUILD SUCCESSFUL in 49s`**, **`277` suites / `2,066` tests (`2,047` passed, `19` skipped, `0` failures, `0` errors)**, `build/libs/duality-3.2.0.jar` (**`20,316,573` bytes**, `2026-12-30 23:25:04`).
- [x] **Live Playtest, Animation/VFX Audit & Tick-Crash Hardening (2026-12-31 00:15 +07:00):**
  - **4 Parallel Audits + Live Desktop Playtest:** Audited all Primordial Tridents, 3D Weapons/Aegis, Spells/Rituals/Ticks/Leaks, and Entity/Boss animations; live-played `New World` (`v37_*`, `v38_*`, `v39_*`).
  - **Live Crash Caught & Fixed (`ConcurrentModificationException`):** Casting `Infernal Ritual` on 6 Husks hit `EnemyReactionRenderer.onClientTick` (`HashMap` mutated from Integrated Server thread during Render thread tick). Converted `EnemyReactionRenderer`, `CombatFeelRenderer`, `WeaponTrailRenderer`, `VFXRenderer`, `AuraRenderer`, `TrailRenderer` to `ConcurrentHashMap` (removing shared `EXPIRED_BUFFER` races), and `ReactionVfxCatalog` / `WardenDepthsVfxRenderer` to `CopyOnWriteArrayList`.
  - **Trident Flight, 1P Charge & Non-Blinding VFX:** Fixed `TridentStrikeRenderer.applyRotations` (`YP(yaw) * XP(90 - pitch)`, exact `dot = +1.000` tip-forward flight & return); tightened all 10 `primordial_trident*_glow.png` (`49% → ~9.5%` coverage, `CULL`, alpha `0.20–0.38`); pulled 1P pose/charge outward & lower (`primordial_trident.json`, `ModItemModelProvider`, `PrimordialTridentItemRenderer` per-hand timestamps); moved `emitDormant`/`emitCommand` off crosshair + shrunk dust (`1.0F → 0.45F`); deduplicated `TridentImpactVfxPacket` & `triggerMoltenImpale` on Fire thrown hits; scaled down `TridentImpactVfxRenderer` ~40%; fixed `DETACH`/`IMPACT`/`COMMAND` snaps in `primordial_trident.animation.json`.
  - **Voidforged Aegis & 3D Left-Hand Fixes:** Solved exact full-arm-chain `Q_3P_LH = yxzQuat(-35.26F, -30.00F, -35.26F)` (front face matches `3P RH` in `v39_01_aegis_3p_lh_front_fixed.png`) & `Q_1P_LH = yxzQuat(-6F, 16F, 10F)`, split per-context timestamps, shrank 1P idle scale (`0.48 → 0.34`). Verified `ItemTransform.apply(true)` bytecode: fixed `eclipse_blade` & `secret_saber` `translation.x`, kept blade `rotY/rotZ` pre-negated, separated `mirrored()` vs `mirroredShield()` in `LegendaryWeaponModelTest`. Centered `EclipseBladeItemRenderer` charge pivot; single-quad + `2.0b` near-plane fade-in on `EclipseSwordQiRenderer`.
  - **Ritual Dome, Tick-Spam, Memory Leaks & Log Cleanliness:** Replaced Fire Ritual floating sphere with grounded `emitHemisphereDome` + `blendFuncSeparate` + `CULL` + `1_048_576` buffer (`MAX_ACTIVE=16`); added `ServerStoppedEvent`/`LevelEvent.Unload` cleanup in `SkillFieldManager` & `LivingDeathEvent`/`EntityLeaveLevelEvent`/`ServerStoppedEvent` in `ElementSkillCastManager`; cut `MobRarityRenderer` (`~38 → ~3 pkts/s` w/ `hasNearbyAlivePlayer(32)`), `ThunderheartEvents` (`78 → 5`), `AethernoxBowItem` (removed `128³` world scan + `CopyOnWriteArrayList` remove-in-loop), `EclipseBladeEvents` (`4 Hz` CD sync), `ChainReactionManager` (`maxActivations` inside loop + `512` cap), `ElementStorageManager`, `RendererManager` (`ClientPlayerNetworkEvent.Clone`, stopped wiping `SoundCache` every `200t`), and suppressed unknown `duality:music.boss` warning in `SoundRenderer`.
  - **Verified Build, JUnit & 25-Mob Live Stress Test:** `gradle.bat jar test --no-daemon` **`BUILD SUCCESSFUL in 48s`**, **`277` suites / `2,066` tests (`2,047` passed, `19` skipped, `0` failures, `0` errors)**, `build/libs/duality-3.2.0.jar` (**`20,083,447` bytes**, `2026-12-31 00:09:52`). Live `v39_*` stress test (25 Husks + overlapping `Abyssal Ritual` + `Frost Sigil` + Tridents + Sword Qi): **`20.000 TPS` / `3.316 ms` Overworld (`3.741 ms` overall)**, **`0` `ERROR`/`FATAL`/`Exception`/`ConcurrentModificationException`/`music.boss`/`Can't keep up`** in `run-client/logs/latest.log`.

---

## DUALITY v3.1.0 — RAZOR CRESCENT-MOON SWORD QI, JEI-VISIBLE FORGE & WARDEN DRAGON PREDATOR AI (2026-12-30 21:42 +07:00)

See `docs/DUALITY_3_1_ECLIPSE_SWORD_QI_AND_WARDEN_DRAGON_AI_PLAN.md` for full design specification.
- [x] **Eclipse Blade — 2-Button Sword Qi (`EclipseSwordQiEntity` + `EclipseSwordQiRenderer`):** Removed Parry, Riposte, `Shift+RMB` dash, Harmony, Perfect Timing, and AOE burst. Kept LMB 4-hit combo (`+20/+24/+26/+30 Qi` = `+1 Stack` per cycle) + Hold RMB hybrid charge (self-charges directly from `0 → 1 → 2 → 3` stacks at `12t/stack`, or `6t/stack` for stacks built via LMB). Releasing spends only the released tier's stacks with scaled cooldown (`1.0s/2.5s/6.0s`, Stage III `0.8s/2.0s/5.0s`).
- [x] **3-Tier Razor Crescent-Moon Traveling Slashes (Upgraded):**
  - Hitboxes & buffed damage: Tier 1 (`16b`, `3.3w×0.9h`, `1.50 b/t`, `1.65× AD`, stops on blocks, fades `100%→45%`), Tier 2 (`24b`, `5.3w×1.3h`, `1.65 b/t`, `3.10× AD`, stops on blocks, fades `100%→55%`, cleaves Sonic Roar), Tier 3 (`40b`, `8.8w×1.9h`, `1.85 b/t`, `5.80× AD` — Stage III `81.2` base + `28.4` `Song Ảnh` echo, **pierces solid blocks** w/ wall-cleave sparks & ground scorch, **zero falloff**, bisects Sonic Roar).
  - Sculpted razor katana crescent (`emitRazorCrescent`, 32 segments, 4-bevel diamond cross-section, sharp `(1 - u²)^1.75` horn taper, slim spine `bladeHeight 0.09/0.16/0.26`, ink-black inner core on T2/T3, thin white-hot cutting edge, fine horn speed streaks, diagonal roll `-10° / +14° / -18°`, Stage III `Song Ảnh` `+18°` X-cleave, crisp muzzle cleave arc `1.15/1.65/2.35` & T3 flash `1.35`, layered SFX incl. `WD_HEAVY_SLAM`, tight razor-plane wake particles).
- [x] **Restrained Charge Feel & Compact Tooltip:** Tilted 1P horizontal draw stance (`-28° Z`), simple ground charge ring (zero camera occlusion), minimalist 3-pip Kiếm Ý HUD + thin charge/cooldown bar, and compact tooltip showing **current Forge Stage only** (fits cleanly at `854×480`, zero recipe clutter).
- [x] **JEI-Visible Legendary Forge (`LegendaryForgeRecipe`):** Replaced hidden `duality:legendary_upgrade` (`CustomRecipe`) with `duality:legendary_forge` (`isSpecial() == false`) + **17 explicit JSON recipes** (6 Eclipse Blade, 2 Aethernox Bow, 9 Awakened Tridents). Preserves enchantments/custom name/damage/repair cost; staged variants exposed in `ModCreativeTab` (`Loaded 72 advancements`).
- [x] **Warden Dragon Predator AI & Balanced Buff:** Removed old standoff/orbit ring (which stalled at `8.35b` outside `BITE`/`CLAW` reach). Switched to direct pursuit + lead intercept + Single Yaw Authority + anti-stuck/anti-pillar-cheese. Strict 3-mode `WardenDragonBrain` (locks ranged skills in melee & pursuit; unlocks ranged punishers only when fleeing/elevated/stuck/`>16b`). Buffed: `0.24F` eHP (~4,266), Shatter `0.62F`, `Armor 14 / Toughness 10`, `36 AD`, `13 Sonic`, `MOVEMENT_SPEED 0.35`, `approachSpeed 1.08→1.32`, `cadenceRelief 2→14`, `BITE 2.2 / CLAW 3.4 / STONE_GRAB 3.6`, `DASH 18.0/1.05`.
- [x] **Neon Audit + Build + Verification:** `Gemini Neon (Medium)` found 8 real bugs — all 8 fixed + regression tests added; also fixed `EclipseSwordQiEntity.sweepHitEntities` to use `EclipseBladeItem.isDetonatableTarget(owner, e)` instead of `WeaponTargeting.isHostile` so Sword Qi slices every non-allied living mob (including Iron Golems, Snow Golems, neutral/friendly mobs, and bosses). **`2,067` JUnit tests (`2,048` passed, `19` skipped, `0` failures, `0` errors)**; `build/libs/duality-3.1.0.jar` (**`17,839,763` bytes / `17.01 MiB`**); headless parametric silhouette preview (`v34_crescent_profile_check.png`, zero OS focus stolen) confirmed razor crescent-moon blade taper and `-18°/+18°` X-cleave. Prior live `v32_*`/`v33_*` **PASS** (`0` `ERROR`/`Exception`/`NullPointerException`/recipe errors, `Loaded 72 advancements`).

---

## DUALITY v3.0.0 — FULL MASTER REWORK (2026-12-30 20:18 +07:00)

See `docs/DUALITY_3_0_MASTER_REWORK_PLAN.md` for full audit and design specification.
- [x] **Pillar 1 — Eclipse Blade (*Nhật Nguyệt Kiếm Pháp* + Anti-Warden Dragon):** Stage I/II Solar/II Lunar/III Absolute stats & relic-free passives, 4-hit combo, `Hóa Kình` deflect (`0` CD reset, `×1.8` riposte), 3-tier `Vận Công` + Perfect Timing (`26..31t`), `Shift+RMB Thân Pháp` + `Hòa Khí`, Stage III `Song Ảnh` & `Nhật Thực Hộ Mệnh`, `0.3s` sheathe pop → 7-layer burst, Sonic Bisect / `sonicPoise` break (`WD_HIT_STAGGER` + `0.65F` shell), 3-pip Kiếm Ý HUD, re-entrancy guard (`IN_MARTIAL_SKILL` + `PLAYER_ATTACK`).
- [x] **Pillar 2 — Warden Dragon Boss Framework & Rewards:** Registered in `ThreatRegistry` (`GODLIKE`), `WardenDragonBossHandler`, 3 Advancements (`54` total), `2,500` XP, exclusive drops (`sovereign_echo_heart`, `sovereign_scale`, `sovereign_resonance_relic`, `warden_dragon_trophy`), single native boss bar (`BossBarRenderer` duplicate suppressed).
- [x] **Pillar 3 — Mob Rarity Spawn Rebalance:** `78.0 / 15.0 / 5.2 / 1.55 / 0.23 / 0.02%`, `<500` block safe zone (`0` Godlike), distance/dimension/depth/event scaling, `SPAWNER` cap `RARE`, `EVENT` cap `LEGENDARY` (`0` Godlike), boss-exclusive drop exclusion.
- [x] **Pillar 4 — 8 New Items, 5 Revived Dead Items & Complete Recipe Overhaul:** Added `sovereign_echo_heart`, `sovereign_scale`, `sovereign_resonance_relic`, `warden_dragon_trophy`, `abyssal_ingot`, `astral_prism`, `eclipse_whetstone`, `duality_catalyst`; revived `dawnblade_sigil`, `dusk_fletching`, `arbiters_fragment`, `transcendent_essence`, `memory_of_the_first`; 9 `#duality:charms/<element>` tags; Awakened Tridents & Stage II swap in `LegendaryUpgradeRecipe`; `134/134` shaped recipes valid (`heavy_unholy_boots` fixed, all 12 Layer 1 base armor pieces preserved).
- [x] **Pillar 5 — Elemental Reactions (36) & Hazards (6):** Fixed all 10 bugs + rebalanced to 6 Obvious Opposites (`Melt 2.0×`, `Steam 1.65×`, `Eclipse 1.85×`, `Shatter +4.5`, `Overcharge 3.5+1.25`, `Collapse 4.0`), 6 short DoT/Hazards, 24 nerfed debuff/control/support reactions.
- [x] **Pillar 6 — 11 Faction Weapons, 9 Awakened Tridents, 3-Stage Aethernox Bow & Secret Sabers:** 4 new 3D GeckoLib `GeoItem`s (`godslayers_pride`, `voidforged_aegis`, `thunderheart`, `bloodfire_reaver`) w/ heroic 1P framing & proper left-hand mirroring, 11 active skills + `FactionWeaponVfxPacket`, 9 Tridents `DualityDamageTypes.through` + Awakened Tier 2 + Fire/Light/Wind upgrades + `TridentImpactVfxPacket`, Aethernox per-owner multiplayer marks + `duality:stage`, Secret Saber hostile filter + persistent stacks + Shift+RMB flourishes.
- [x] **Pillar 7 — 39 Artifacts, 30 Relics & 12 Resonance Sets:** Fixed conditional attribute leak, `origin_fragment`, `MobEffectApplyType` `showIcon=true`, lifesteal CDs, `EquipmentEventBridge` self-damage & magic double-dip guards, 10 reworked items, 12 static Resonance Sets, `EffectFeedback`, Curios multi-slot tags/tooltips, 13 interpolated sprites, 21 new `.ogg` SFX (`129/129` `sounds.json`), `en_us.json` (`927` keys), Patchouli `v3.0.0`.
- [x] **Neon Audit + Build + Live Verification:** `Gemini Neon (High)` audited all 7 pillars (all 6 findings fixed + regression tests added); **`2,053/2,053` JUnit passed (`0` failures, `0` errors, `19` skipped)**; `build/libs/duality-3.0.0.jar` (**`17,819,597` bytes**); live `v30_*`/`v31_*` screenshots **PASS** (`0` `ERROR`/`NullPointerException`/`StackOverflowError` in `latest.log`).

---

## DUALITY v2.0.2 — ECLIPSE ALL-MOB STACKS, 7-LAYER BURST & AAA AETHERNOX BOW VFX/SFX (2026-12-30 13:23 +07:00)

- [x] **Eclipse Blade Works on Every Living Mob:** Replaced `WeaponTargeting.isHostile` primary-target gating with `isDetonatableTarget` in `hurtEnemy`, `interactLivingEntity`, `selectAimedHostile`, and primary `triggerEclipse` so stacks & detonation work on every non-player, non-armor-stand, non-allied mob (including `IronGolem`, `SnowGolem`, neutral mobs, villagers, and bosses), while secondary splash AoE stays protected by `WeaponTargeting.isHostile`.
- [x] **7-Layer Celestial Eclipse Burst (`EclipseBurstVfxRenderer`):** Feathered midnight-indigo totality disc + penumbra + dark void cleave, diamond-ring corona + prominence petals + Baily's Beads star flashes, 3-tier sweeping twin crescent blade-cleaves, counter-rotating 3D astrolabe orbital rings, grounded double shockwave sigil w/ 8 compass ticks, zenith/nadir lances, and swirling star shards (`SOLAR` / `LUNAR` / `ABSOLUTE` verified live!).
- [x] **AAA Aethernox Bow Mechanics, VFX & SFX (ZERO appearance/model/balance changes):**
  - Added `AethernoxVfxPacket` (protocol `17`, `28` packets), `AethernoxRenderTypes` (`SRC_ALPHA, ONE`, `NO_LIGHTMAP`, `NO_CULL`), and `AethernoxVfxRenderer` (`MAX_ACTIVE = 32`, `clear()` in `RendererManager`).
  - Lightweight 20Hz live-arrow comet trails (`TRACKED_ARROWS`, cleared on `ServerStoppedEvent`), mid-draw 50% tension chime, 100% `DRAW_READY` astral halo, compact bowstring `RELEASE_BURST` mandala (no crosshair obstruction!), escalating mark-stack audio + 3/3 lock-in chime, `LANCE_IMPACT` heavenly pillar + `LANCE_CHAIN` 3D beams, `EXECUTION_ARM` 40t countdown ring w/ heartbeat ticks + `EXECUTION_DETONATE` singularity implosion, `EQUILIBRIUM_COLLAPSE` astrolabe + `EQUILIBRIUM_SEED`, `FIELD_PULSE` 5-block celestial domain ring, and restored missing Eternal Echo release audio.
- [x] **Verified Live (`v24`/`v25`):** JUnit **`265/2,021/0/0/19`**, `build/libs/duality-2.0.0.jar` (**16.50 MiB**), **0** `NullPointerException` / `ServerboundInteractPacket` errors in live client log; live screenshots verified for `IronGolem` & `Husk` `SOLAR`/`LUNAR`/`ABSOLUTE` 7-layer bursts and Aethernox `RELEASE_BURST` + `LANCE_IMPACT` + `LANCE_CHAIN` + `FIELD_PULSE`.

---

## DUALITY v2.0.1 POLISH — ECLIPSE BLADE NPE FIX, DUAL-TONE ART, MINIMALIST HUD & HAZARD HEIGHT FIX (2026-12-30 09:53 +07:00)

- [x] **No-Relic NPE Crash Fixes:** Replaced Forge `LazyOptional.map()` nullable returns with `.orElse(null)` + null check in `EclipseBladeItemRenderer.java:185` (user crash report `09:26:23`) and `EclipseBladeItem.java:631` (`rollHolyMark`, which previously threw `NullPointerException` on every melee hit without `The Call of God`, preventing marks, particles, and Burst!).
- [x] **Eclipse Blade On-Hit & 5-Stack Feedback:** Upgraded `applyMarkParticle` (4 crisp Holy/Unholy particles + quiet chime) and `onMaxStacksReached` (6-point lock-in halo + resonate chime) without altering combat math.
- [x] **Dual-Tone 3D Eclipse Blade Restored:** Regenerated `assets/duality_eclipse/**` & `duality/models/item/eclipse_blade.json` modeled directly after original `eclipse_blade.png` (obsidian-violet Dark edge, silver/gold Light edge, diamond rune-spine, obsidian moon disc inside sun-ring, gold sun-wing left, violet crescent right; 1P `Ry=±72°`, 3P `±90°`).
- [x] **Minimalist HUD:** Shrunk `[G]`/`[H]` badges (`22→16px`, hotbar row `screenHeight - 19`, alpha `0.44f`) and simplified `BalanceGaugeHudOverlay` (`86×3` thin bar, removed bulky pill frame, compact `D`/`L` markers).
- [x] **Hazard Height Fix:** Fixed double-offset height in `SporeBatteryRenderer` (`0.95→0.14`), `SporeBattery` particles (`0.95→0.14`), and `BloomCoreRenderer` (`0.92→0.12`) so cores orbit visibly beside mob chests.
- [x] **Verified Live (`v22`/`v23`):** JUnit **`264/2,018/0/0/19`**, `build/libs/duality-2.0.0.jar` (**16.48 MiB**), **0** `NullPointerException` / `ServerboundInteractPacket` errors in live client log; live screenshots verified for no-relic marks (`☀/☾` + `READY`), real 3D Eclipse Burst (no-relic & Stage III Absolute), all 9 persistent element auras, and fixed `SporeBattery`/`BloomCore`/`Eclipse` reactions.
- **Note:** `WeaponTargeting.isHostile` intentionally excludes `IronGolem`/`SnowGolem` from detonation (while `hurtEnemy` still displays marks on them — minor follow-up candidate if desired).

---

## DUALITY v2.0.0 — 3D ECLIPSE BLADE, HD 32×32 PIXEL-ART & ECONOMY OVERHAUL (2026-12-30)

See `docs/VISUAL_AND_ECONOMY_2_0_REPORT.md` for full details, tables, and screenshot links.
- [x] **Eclipse Blade 3D & Burst Buff:** 2,122-tri solar-lunar `poly_mesh` (Solar/Lunar/Balanced + Stage I–III crown, `animations: {}`), Burst buffed (`20` base, `45`/`50.4`/`56.25` Full Align, `50` Equilibrium Collapse, `32.4 DPS` Stage I), `EclipseBurstVfxPacket`/`Renderer` (protocol `16`).
- [x] **HD `32×32` Pixel-Art & `128×64` Armor:** `241/241` item PNGs at `32×32` (`9` redesigned diagonal tridents), `92/92` worn armor sheets at `128×64`, audited dark/light contact sheets.
- [x] **Bugfixes, HUD, Atmosphere, 3D Curios & Audio (`78` `.ogg`):** Fixed `ArmPose.create` modpack crash (`f01ef7e`), `world.event_storm`, `ResistanceLoadReport` (`0` warnings), `README.txt` deleted, `ContentValidatorTest` relocated, pill `BalanceGauge` + **Solar/Lunar Eclipse dial**, raised `BloomCore`/`SporeBattery` orbits, `DualityCurioOrbitRenderer`, `WardenDepthsAtmosphereHandler`, 10 relic voice chimes (`0` unshipped placeholders).
- [x] **Economy & Loot:** `164` recipes (5 softlock fixes), `41` GLMs (hard locks Z `0.004`, ZX `0.002`), `5` disjoint loot tables, `loot.loot_rate_multiplier` config, 10,000-chest Monte Carlo test.
- [x] **Codex UI v2.0 & Patchouli:** Gothic/Celestial frame, safe 3D Boss/Weapon previews (verified live!), `mod_version=2.0.0`, Patchouli v2.0 updated.
- [x] **Verified:** JUnit **`264/2,018/0/0/19`**; `build/libs/duality-2.0.0.jar` (**16.46 MiB**); GameTest **`29/29`**; Live `v20_*`/`v21_*` **PASS**.

---

## ELEMENTS, REACTIONS & ZERO SABERS OVERHAUL (2026-12-30)

See `docs/ELEMENTS_AND_SABER_OVERHAUL_REPORT.md` for full details, test totals, and screenshot links.
- [x] **Zero Sabers (Z / ZX):** Fixed 1P/3P orientation (`+90°` RH / `-90°` LH), kept `animations: {}`, added distinct non-elemental passives (Z: `8.5/2.1`, *Emerald Cadence* + *Phase Step*, `20.30 DPS`, `2/500 = 0.004F`; ZX: `10.0/2.2`, *Void Severance* + *Counter Edge*, `24.47 DPS <= 24.84`, `1/500 = 0.002F`), `SaberHitVfxPacket` fxTypes `0/1/2`.
- [x] **Core Elements (9), Reactions (36), Hazards (6) & Chain Engine:** Fixed all audited bugs (Two-Aura ordering, `ResistanceManager` split, attacker attribution + `dotMultiplier`, `ChainReactionManager` leaks + 9 chains, `MonsterDistanceScaling`, `ElementMatchupCalculator`, `ElementStatusCombatHandler`, protocol `15` / `26` packets, deleted 3 dead delta packets).
- [x] **Non-Blinding VFX & Bespoke Audio (68 `.ogg`):** `SRC_ALPHA, ONE` + `REACTION_DARK_CORE` across reactions/spell circles, snappy `8t` instant / `11t` Eclipse VFX, crisp daylight hazards/auras, 47 new mono 44.1 kHz `.ogg` SFX.
- [x] **HUD, Resonance, Mastery, Codex, Audits & Docs:** Live `[G]`/`[H]` `22×22` badges, 3 pair resonances, 11 Mastery entries, `CodexCategory.REACTIONS` (36 reactions, auto-unlock toast), `IntegrationValidator` **0** warnings, `AlignmentAudit` **0/68** drifts, Patchouli guide updated.
- [x] **Verified:** JUnit **261/2,004/0/0/19**; `build/libs/duality-1.1.0.jar` (**15.50 MiB**); GameTest **29/29**; Live visual re-verify (`v3`–`v6`) **PASS** (`0` GL/Sampler2/custom-sound errors).

---

## WARDEN DEPTHS, WARDEN DRAGON & ZERO SABERS OVERHAUL (2026-12-29)

See `docs/OVERHAUL_COMPLETION_REPORT.md` for full details, test totals, and screenshot links.
- [x] **Warden Depths:** Fixed shared-corner shard lookups, mob-discard softlocks, 7 geometry bugs (`TOWER`, `WARDEN_COMPLEX`, `EAST_WING`, `CATHEDRAL`, `FINAL_BOSS_CHAMBER` stair, `FORGE`, `CAVERN`), player-placed block protection, continental biome tag + spine height sampling, boss UUID dedup, distinct vault loot, coded-geometry VFX (`WardenDepthsVfxPacket`/`Renderer`) + 4 custom `.ogg` SFX.
- [x] **Warden Dragon:** Fixed 2× gravity traversal, chiral L/R mirror (+ rollback 180°/VFX), `7.5×7.5` hitbox/standoff/`mouthOrigin`/`yBodyRot`/dive sync, `FOLLOW_RANGE=110`, DoT stagger guard, armor/roar mitigation, Sonic Roar occlusion, full NBT persistence, upright death, separated from `MobRarityEvents`, Boss/Codex JSONs, GLSL rigid-bone fast path, VAO unbind, fast mesh reload (`<0.4s`), dead POCs removed, `WdRenderTypes.WD_GLOW` (`SRC_ALPHA, ONE`) VFX + 11 custom `.ogg` SFX.
- [x] **Zero Sabers (Z / ZX):** Sculpted `poly_mesh` curved diamond katana (`duality_saber`, 1,214 tris, zero water-pipe shape, zero slash animations, no `getOrAssignId`), 256×256 dual-layer plasma textures (0 green on ZX), true additive aura (`SaberRenderTypes`, 0 `Sampler2` warnings), centered `-45°` `gui`/`fixed` & grounded `ground` transforms, real stats (Z `9.0`/`2.4`/`15% Bypass`, ZX `13.0`/`2.6`/`15% Bypass + 20% Crit`), `saberEnabled()` gating, camera-offset hit VFX + 6 custom `.ogg` SFX.
- [x] **HUD & Tests:** `BalanceGaugeHudOverlay` shifts below boss bars; JUnit **260/1,990/0/19**; GameTest **29/29**; Round-2 live Minecraft visual re-verify **PASS** (`119 fps`, `11 ms`).

---

## PROGRESSION, ALIGNMENT UX, WEAPON FORGE & LIVING CODEX CONSOLIDATION (2026-09-07)

See `docs/PROGRESSION_FORGE_CODEX_AUDIT.md` for the full audit and phase outcome.
Highlights:

- [x] Alignment UI: "inert" pseudo-stat caption removed (dimming kept);
      `alignment_overlay_enabled` config gates rendering only
- [x] Weapon Forge: `nextRungs`/`ForgeTooltip` surface the rung costs on both
      legendaries from the bench's own step table
- [x] Codex WEAPONS category + entries for both legendaries (pickup-chronicled)
- [x] Six low-tier relics (COMMON/UNCOMMON, 1/1/1 per side) + two UNCOMMON
      artifacts closing the 2/2/2 parity row
- [x] Mastery system: `com.ember.duality.mastery` — curated catalog (8),
      player-scoped server-authoritative manager (CodexManager pattern),
      event-driven tracker (no tick handlers), Codex MASTERY tab, rewards are
      title/lore/discovery only
- [x] FTP Quest: does not exist in the repo — nothing to migrate (documented)

---

## COMPLETED SYSTEMS

### 1. Core Relic System
- [x] The Call of God (Curios relic, permanent equip, persists through death)
- [x] Holy/Unholy state switching (TAB hold 1s)
- [x] State-dependent passives:
  - Holy: Divine Smite (3-hit burst), Sacred Ground (stand-still heal zone), Divine Presence (regen aura)
  - Unholy: Corrupted Power (scaling dmg), Shadow Veil (speed boost), Corruption Mark (3-stack AoE), Soul Eater (kill heal + buffs)

### 2. Soul Corruption (0-100)
- [x] Builds in Unholy, decays in Holy
- [x] Damage per corruption point
- [x] Reduced healing at high corruption
- [x] HUD: corruption % display

### 3. Eclipse Blade
- [x] Mark system (Holy ☀ / Unholy ☾, up to 5 per target, biased by state)
- [x] Eclipse Burst (right-click detonate, full alignment = 2x damage)
- [x] Passives: Corrupted Edge, Soul Harvest, Eclipse Presence
- [x] HUD: mark symbols + READY indicator

### 4. Mob Rarity System
- [x] 6 tiers: Common → Godlike (with configurable weights)
- [x] Stat multipliers (HP, DMG, Speed, Scale, KB Resist)
- [x] Visual particles per tier (6 levels)
- [x] Global notifications for Legendary/Godlike spawns
- [x] Persistent NBT (never re-rolls)

### 5. Balance Gauge (-100 to +100)
- [x] State-dependent drift (Holy → Light, Unholy → Dark)
- [x] Drift disabled in Perfect Balance zone (-10 to +10)
- [x] Perfect Balance buffs: +10% speed, +10% atk speed, +5% dmg
- [x] Overload at ±90: ±25% dmg scaling, speed penalty
- [x] Balance Break: 8s perfect balance in combat → 3s break window
- [x] Equinox Slash (R key): massive AoE, consumes gauge, 45s cooldown
- [x] Custom HUD: top-center bar (120x5px), smooth animation, glow/pulse/break effects

### 6. Relic Personality System
- [x] ~200 dialogue lines across 33 triggers
- [x] Event-driven detection (death, kill, boss, explore, affinity, etc.)
- [x] Action bar delivery with particles
- [x] Per-category cooldowns (combat 75s, exploration 150s, boss 100s, etc.)
- [x] Priority system (CRITICAL > HIGH > MEDIUM > LOW) with interruption
- [x] Voice queue (max 5 pending)
- [x] Voice framework: VoiceRegistry, VoiceManager, VoiceProfile, VoicePriority, VoiceCategory
- [x] Memory tracking: death count, boss kills, total kills, perfect/break counts
- [x] Affinity calculation + milestones (25%, 50%, 75%, 100%)
- [x] Guide book entry: "The Relic's Voice" + "The Voice Framework"

### 7. Core Element Framework & Content Matrix (Sprints 1.1 – 2.18)
- [x] Element Storage & Capability System (server-authoritative, NBT persistent)
- [x] 9 Built-in Elements (`fire`, `water`, `lightning`, `ice`, `earth`, `wind`, `nature`, `light`, `darkness`)
- [x] Element Behavior & Tick Engine (affliction decay, refresh/stack/intensify behaviors)
- [x] Resistance Pipeline (flat reduction, percentage multipliers, entity immunities)
- [x] Reaction Engine & Executors (14 reactions: Steam, Melt, Frozen, Electro, Burning, Collapse, Firestorm, Magnetize, Bloom, Magma, Shatter, Purify, Abyssal Decay, Overcharge)
- [x] Chain Reaction Engine (cycle protection, max depth, activation caps, tick delays)
- [x] Universal Projectile Framework (`SkillProjectile`, homing, piercing, ricochet, parabolic movement)
- [x] Skill AI Brain & Evaluator (10 mob profiles: Zombie, Skeleton, Warden, Wither, Ender Dragon, etc.)
- [x] 24 Data-Driven Elemental Skills & JSON definitions across all 9 elements
- [x] Network Synchronization (`ModNetwork` SimpleChannel, 15+ packets)
- [x] Client Debug Overlay (`F3` element diagnostic panel)
- [x] Verified build (`gradlew build` passes 100% with zero errors)

### 8. Items & Crafting
- [x] 6 items: The Call of God, Eclipse Blade, Eclipse Smithing Template, Light Piece, Dark Piece, Greater Essence
- [x] Creative tab with all items
- [x] 3 recipes: Greater Essence (shapeless), Eclipse Blade (smithing), Duality Guide (auto-given)
- [x] 14 loot modifiers (all chest types, both pieces everywhere)

### 9. Guide Book (Patchouli)
- [x] Auto-given on first world join
- [x] 5 categories: Getting Started, Mechanics, Items, Rarity, Voice Framework
- [x] 14 entries covering all mechanics

---

## NEW ELEMENT DESIGN DIRECTION (Element Charm Model)

### Key Philosophical Shift
Duality is **not** a simple Light vs Dark morality system. 
> *"Power does not define morality. The player's choices define how the power is used."*
Alignment represents the origin and nature of energy, not good or evil.

### Element Alignment Categorization
- **Light Alignment:** Water, Earth, Nature, Lightning (natural, ambient, life-giving energy)
- **Dark Alignment:** Fire, Ice, Darkness (volatile, entropic, primordial forces)
- **Neutral Alignment:** Wind (swirl catalyst, crowd control, damage amplifier)

### Element Acquisition Model
- **Normal Elements (Water, Earth, Nature, Lightning, Fire, Ice, Wind):** Found in dungeon loot, exploration, structure chests, and loot tables.
- **Light & Darkness:** Rare, **boss-exclusive** elements dropped solely by major bosses (Cataclysm, Blue Skies, The Arbiter).

### Replacement of Vision Skill System with Element Charms
- The multi-skill "Vision" container model is replaced by physical, collectible **Element Charms (`ElementCharmItem`)**.
- Skills are encapsulated into individual Charm items (e.g. `Fire Charm` -> Fireball; `Infernal Fire Charm` -> Infernal Fireball).
- Players equip exactly **TWO** active Charms mapped to keybinds **`G`** (Slot 1) and **`H`** (Slot 2).
- Tactical combat depth comes from choosing complementary element pairs and triggering reactions, rather than cycling through bloated skill bars.

### Wind Element Anemo Mechanics
- Wind acts as a **Neutral Swirl Catalyst**.
- Pulls enemies together into a vortex.
- Spreads pre-existing elemental afflictions to surrounding targets.
- Increases non-neutral elemental damage taken by affected targets.

---

## REVISED ROADMAP & UPCOMING SPRINTS

### **Sprint 3.0 — Element Charm Item System** (HIGH PRIORITY)
- [ ] Implement `ElementCharmItem` base class and item registry.
- [ ] Create Player Charm Capability storage for 2 active slots (`G` and `H` keybinds).
- [ ] Bind `G` and `H` keybind handlers to trigger active Charm skill execution.
- [ ] Create Charm tooltip renderer displaying element type, alignment, cooldown, and damage.

### **Sprint 3.1 — Element Charm Loot Generation & Progression** (HIGH PRIORITY)
- [ ] Create Global Loot Modifiers for dungeon structure chests (Ancient City, Bastion, Fortress, Mineshaft, End City).
- [ ] Implement boss drop tables for rare Light & Darkness Charms.
- [ ] Establish Charm rarity tiers (Common, Uncommon, Rare, Epic, Boss-Exclusive).

### **Sprint 3.2 — Wind Gameplay Mechanics & Reaction Balancing** (HIGH PRIORITY)
- [ ] Implement Wind Anemo swirl mechanics (AOE pull vortex, affliction spreading).
- [ ] Fine-tune damage formulas, status durations, and cooldown balance across all 14 reactions.

### **Sprint 3.3 — Legendary Charms & Visual Polish** (MEDIUM PRIORITY)
- [ ] Create Legendary Boss-variant Charms with unique secondary passives.
- [ ] Add element-specific third-person and first-person casting animations.
- [ ] Enhance 3D world-space VFX and particle trails for Charm abilities.

---

## KNOWN ISSUES & TECHNICAL DEBT

1. **Voice System Audio Files:** Real `.ogg` files needed in `assets/duality/sounds/relic/` (vanilla fallback sounds currently play).
2. **CombatMemory Stream Allocations:** Refactor `damageDealtHistory.stream()` in `CombatMemory.java` to primitive loops for hot-path micro-allocation cleanup.
3. **Test Class Location:** Relocate `ContentValidatorTest.java` from `src/main/java` to `src/test/java`.
