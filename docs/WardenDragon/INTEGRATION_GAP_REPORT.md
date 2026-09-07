# Warden Dragon → Minecraft Integration Gap Report

Phase 1 deliverable. **Audit only — no production code and no `.blend` file was modified to produce this.**

- Duality repo: `E:\project\Duality\forge-1.20.1-47.4.22-mdk`
- Blender source: `C:\Users\Hoan Thien\WardenDragon`
- Date: 2026-09-05

---

## 0. Method and evidence

Every number below was read out of a file, not recalled.

**Duality side** — read directly: `gradle.properties`, `build.gradle`, `META-INF/mods.toml`,
`registry/ModEntities.java`, `boss/*` (11 files), `combat/CombatState.java`, `vfx/VFXProfile.java`,
`vfx/VFXAPI.java`, `client/ModClientEvents.java`, `element/ai/behavior/IBossAiHook.java`,
`data/duality/content/bosses/warden.json`, `data/duality/content/vfx/warden.json`,
`AGENTS.md`, `DO_NOT_BREAK.md`, `DEV_STATUS.md`. Absences were established by repo-wide grep,
not by assumption.

**Blender side** — a new read-only script `WardenDragon/blender/wd_mc_audit.py` produced
`WardenDragon/blender/wd_mc_audit.json` (84,049 bytes). It follows the project's standing
locked-file rule: it verifies the recorded fingerprint of
`warden_dragon_phaseE4_animation_polish.blend`
(`41c4a596a46835f03a2698036e434846cdce3a16cdb201e0b814c1abfd2ec497`, 40,192,979 bytes), copies it
to a scratch path, opens the **copy**, deletes the scratch in a `finally`, and re-hashes the
original. Post-run recheck: `40192979 bytes 41c4a596… OK`. No save operator is called anywhere in
that script.

**GeckoLib side** — claims about GeckoLib behaviour are taken from the `1.20.1` branch of
`bernie-g/geckolib` source, not from the wiki or from memory. Files consulted:
`loading/json/raw/Bone.java`, `loading/object/BakedModelFactory.java`,
`cache/object/GeoBone.java`, `loading/json/typeadapter/BakedAnimationsAdapter.java`,
`loading/json/typeadapter/KeyFramesAdapter.java`, `core/animation/Animation.java`,
`model/DefaultedGeoModel.java`, `loading/json/FormatVersion.java`.

---

## 1. Repository audit — the 14 questions

| # | Question | Answer |
|---|---|---|
| 1 | MC / Forge version | Minecraft **1.20.1**, Forge **47.4.22**, Java **17**, mappings `official` 1.20.1. `mod_id=duality`, group `com.ember.duality`, version `1.1.0`. |
| 2 | GeckoLib version + pattern | **Not present.** Absent from `build.gradle` and `mods.toml`; no jar cached. No GeckoLib class, import, or resource anywhere in `src/`. Obtainable: `software.bernie.geckolib:geckolib-forge-1.20.1:4.8.4` from the Cloudsmith maven (HTTP 200 verified). There is therefore **no existing integration pattern to follow** — the Warden Dragon would be the mod's first GeckoLib consumer. |
| 3 | Entity architecture | `registry/ModEntities.java`, `DeferredRegister<EntityType<?>>` on `ForgeRegistries.ENTITY_TYPES`. Exactly **two** types registered: `skill_projectile` and `bloom_core`, both `MobCategory.MISC`, both ≤0.5 blocks. |
| 4 | Boss / entity base classes | **There is no boss entity base class, and no custom `LivingEntity`/`Mob` subclass in the mod at all.** The Boss Framework is an *observation overlay* on **vanilla** entities: `WardenBossHandler`, `DragonBossHandler`, `WitherBossHandler` bridge vanilla Warden / Ender Dragon / Wither into `BossManager` via `EntityJoinLevelEvent` + `LivingHurtEvent`. `WardenBossHandler`'s own javadoc: *"Does NOT modify the Warden's AI… Does NOT subclass the Warden."* |
| 5 | Animation controllers | **None.** No animation system of any kind exists in the mod. |
| 6 | Attribute registration | **No `EntityAttributeCreationEvent` handler exists.** Every `Attributes.*` use in the codebase is a *player* `AttributeModifier` (`armor/DualityArmorEvents`, `balance/BalanceManager`, `capability/DualityCapability`). Registering mob attributes is new work, but it is the stock Forge pattern. |
| 7 | AI / goal architecture | **No vanilla AI is used anywhere** — zero `extends Goal`, zero `goalSelector`/`targetSelector`. AI is an *advisory* decision layer: `element/ai/`, `combat/CombatManager`, with hooks `IBossAiHook`, `IEliteAiHook`, `ICompanionAiHook`. `IBossAiHook` is only `overrideBossDecision(Mob, LivingEntity, ElementDecision)` + `onBossPhaseChange(Mob, int)`. |
| 8 | Damage / hitbox conventions | Server-authoritative, `LivingHurtEvent`-driven (`DO_NOT_BREAK.md`: server authoritative; client rendering strictly isolated behind `@OnlyIn(Dist.CLIENT)`/`DistExecutor`). No custom hitbox or multipart-collider system exists. |
| 9 | Boss bar | **MISSING.** `ServerBossEvent` appears nowhere in the codebase. `boss/BossEvents.java` is the mod's *own* Forge event bus type (`BossSpawned`, `BossStateChanged`, `BossEncounterStarted`, `BossEnraged`, `BossDefeated`, `BossDespawned`) — a lifecycle signal, not a bar. |
| 10 | VFX triggering architecture | `vfx/VFXAPI` → `vfx/VFXProfile`, a **preset-hint config object**: `particlePreset` / `screenPreset` / `cameraPreset` / `lightPreset` / `shaderPreset` strings that client renderers under `client/vfx/` interpret. Its own javadoc: *"It does NOT contain rendering code."* Contexts are player-centric. **There is no mesh-VFX path.** |
| 11 | Resource / asset conventions | `assets/duality/…` and `data/duality/…`; `src/generated/resources` is added as a main resources srcDir. Renderers register in `client/ModClientEvents.onRegisterRenderers(EntityRenderersEvent.RegisterRenderers)` via `event.registerEntityRenderer(...)`. |
| 12 | Data / registry conventions | `DeferredRegister` only — `DO_NOT_BREAK.md`: *"Never instantiate items, blocks, or entities outside `DeferredRegister`."* Content is data-driven: `data/duality/content/<type>/<id>.json` → `ContentLoader` (the only class that parses this JSON) → framework registries; `ContentReloadListener` handles datapack reload. `ContentLoader.java:125` calls `BossRegistry.register(b.build())`. |
| 13 | Test infrastructure | JUnit 5 (`org.junit.jupiter:junit-jupiter:5.10.2`, `testImplementation`). Measured pre-change baseline: **152 suites / 1,113 tests / 0 failures / 0 errors / 19 skipped**, `./gradlew compileJava compileTestJava test --offline` → **EXIT=0**. Forge GameTest run configs **do** exist in `build.gradle` (`forge.enabledGameTestNamespaces`, a `gameTestServer` config), but no gametest is currently registered. |
| 14 | Existing framework to extend? | **Yes, partially — and it must be used rather than duplicated.** `BossProfile`'s javadoc states the intended extension mechanism: *"Future bosses are added by registering a BossProfile. No framework code changes. No manager modifications. Pure data."* So boss lifecycle, phases, threat tier, music/dialogue/loot refs, and the event bus are all reusable as data. **What the framework does not provide is an entity, a renderer, or an animation layer** — those three are genuinely new and have no existing counterpart to extend. |

### Two facts that constrain the design

- **No Mixins.** No `*.mixins.json`, no mixin Gradle plugin, no `@Mixin` class. The brief's
  "no Mixins unless the project already requires them" therefore resolves to: **add none.**
- **`duality:warden` is already taken** by the vanilla-Warden `BossProfile`. The new boss needs a
  distinct id — this report assumes **`duality:warden_dragon`**.

---

## 2. Layer chain classification

| Layer | Status | Evidence / what is missing |
|---|---|---|
| **BLENDER** | **READY** | E4 file verified at its recorded fingerprint. 43 actions, 111 bones, 76 meshes, all readable headlessly. |
| **MODEL** | **BLOCKED** | See §5 blocker B1. GeckoLib renders **cubes only**; the asset is a 116,118-triangle sculpt. Not an export-setting problem. |
| **TEXTURE** | **MISSING** | **0 of 76 meshes carry a UV layer. 0 of 10 materials reference an image texture.** The only two images in the file are Blender internals (`Render Result`, `Viewer Node`). GeckoLib requires one UV-mapped 2D `.png`. |
| **RIG / BONES** | **READY** | `WD_Rig`, **111 bones** (109 deform), single root `ROOT`, object transform `loc [0,0,0] rot [0,0,0]` **scale [1,1,1]** — so no hidden bone-length multiplier. Bone names are the only contract GeckoLib animations need, which is why this layer is usable even while MODEL is blocked. |
| **ANIMATIONS** | **READY (43 of 43), one gap** | All 43 canonical actions present, held as 43 NLA tracks; 156 pose markers across 33 actions. `cyclic_fcurves = 0` on every action, so loop-vs-one-shot must be assigned by role (see EXPORT_MAPPING.md), not read from a flag. **Gap: there is no death animation among the 43.** |
| **GECKOLIB** | **MISSING (not blocked)** | Absent from the build, but the artifact resolves and the API is understood. Adding it is a two-file config change. |
| **MINECRAFT ENTITY** | **MISSING** | No custom `Mob` exists in the mod. Needs `EntityType` + entity class + `EntityAttributeCreationEvent` + renderer, all through existing conventions. |
| **AI / COMBAT STATE** | **PARTIALLY READY** | Two state axes already exist and **neither is an animation state machine**: `BossState` (SPAWNING/IDLE/ENGAGED/TRANSITION/ENRAGED/DEFEATED/DESPAWNING) is lifecycle; `CombatState` (IDLE/OBSERVING/EVALUATING/DECIDING/EXECUTING/RECOVERING, with `canTransitionTo`) is the AI decision cycle. The brief's Phase 4 axis (IDLE/MOVING/ATTACKING/HIT/RECOVERY/PHASE_TRANSITION/DEAD) is a **third, missing** axis. No vanilla `Goal` infrastructure to inherit. |
| **DAMAGE / HITBOX** | **PARTIALLY READY** | `LivingHurtEvent` + server-authority conventions are established and reusable. Missing: any notion of a timed attack window driven by animation, and any multi-part hitbox for a creature this size. |
| **VFX** | **PARTIALLY READY — cannot be "exported"** | `VFXAPI`/`VFXProfile` dispatch works and is reusable, but it is a preset-string system with **no mesh path**. The F1/F2.1 Blender VFX are procedural mesh objects on authored fcurves; they cannot cross this boundary as assets. They must be re-created as runtime effects driven by the E4 marker timings. |
| **BOSS BAR** | **MISSING** | `ServerBossEvent` unused anywhere. |
| **PHASE SYSTEM** | **READY** | `BossProfile.PhaseData(phaseName, triggerHp, musicRef, vfxRef, combatFeelRef, attackModifier)`, `BossManager.setPhase`, `BossEvents.BossPhaseChanged`, and the `phases{}` block in the boss content JSON all exist and are exercised by the vanilla-Warden handler. |
| **GAMEPLAY** | **MISSING** | Depends on every layer above. |

---

## 3. Assets that ARE available (measured)

| Asset | Measured fact |
|---|---|
| `warden_dragon_phaseE4_animation_polish.blend` | 40,192,979 B, sha256 `41c4a596…c497`. Blender 5.2.1 LTS. Scene 30 fps, frames 1–250, METRIC ×1.0, EEVEE. 84 objects, 6 collections. |
| `WD_Rig` armature | 111 bones, 109 deform, single root `ROOT`, identity transform, scale exactly 1.0, 43 NLA tracks, no active action. |
| 43 canonical actions | Full frame ranges, fcurve and key counts, and all 156 pose markers captured in `wd_mc_audit.json`. Marker vocabulary as authored: `TELEGRAPH`, `CHARGE`, `IMPACT`, `SECONDARY_IMPACT`, `RECOVERY`, `END`. |
| Geometry (as reference, not as a shippable model) | 76 meshes, 60,228 verts, 64,172 faces, **116,118 tris**. 54/76 have vertex groups, 54/76 have an Armature modifier, 0/76 have shape keys. Unapplied modifiers present: `ARMATURE`, `BOOLEAN`, `MIRROR`, `REMESH`, `SMOOTH`. |
| Measured scale | ≈37.93 m rest height, 74.99 m length, 36.44 m width, ≈48 m raised. |
| `warden_dragon_phaseF1_vfx.blend` | 3 VFX systems: `WD_SONIC_ROAR`, `WD_GROUND_POUND`, `WD_CHARGE_IMPACT`. |
| `warden_dragon_phaseF2_1_melee_vfx.blend` | 6 melee VFX systems: `WD_CLAW_L`, `WD_CLAW_R`, `WD_TAIL_SWEEP`, `WD_BITE`, `WD_HIND_CLAW_L`, `WD_HIND_CLAW_R`. Fingerprint independently re-confirmed `ded737e9…`. |
| Duality reuse surface | `BossProfile` + `BossRegistry` + `BossManager` + `BossAPI` + `BossEvents` + `BossState` + `BossPhase`; `VFXAPI`/`VFXProfile`; `ContentLoader` JSON pipeline; `ModEntities` / `ModClientEvents` registration conventions; `warden.json` as a copyable profile schema. |

## 4. Assets that are NOT available

These do not exist. Nothing below should be treated as present, and none of it was invented for
this report.

1. **No Minecraft-renderable model.** No `.geo.json`, and nothing that can be mechanically
   converted into one (see B1).
2. **No UV maps.** 0 of 76 meshes.
3. **No texture.** 0 of 10 materials reference an image; no `.png` entity texture exists anywhere.
4. **No exports of any kind.** A sweep of `C:\Users\Hoan Thien\WardenDragon` found no `.gltf`,
   `.glb`, `.fbx`, `.obj`, `.dae`, no `*geo.json`, and no `*.animation.json`.
5. **No death animation.** The 43 actions contain hit reactions (`WD_HIT_LIGHT`, `WD_HIT_BODY`,
   `WD_HIT_HEAD`, `WD_HIT_HEAVY`, `WD_HIT_STAGGER`) and recoveries, but nothing terminal.
   Both Phase 3 and Phase 5 of the brief require a DEATH state.
6. **No GeckoLib dependency** in the build or in `mods.toml`.
7. **No sound assets** for the dragon, so `sound_effects` keyframes have nothing to point at yet.
8. **No boss bar, no arena/leash logic, no boss state persistence** (see B3).
9. **No Minecraft runtime verification capability established yet.** GameTest run configs exist but
   no gametest is registered, and a client-side render check has not been attempted.

---

## 5. Blockers, ranked

### B1 — GeckoLib cannot render the Warden Dragon mesh. *(hard blocker, model layer)*

This is the single finding that reshapes the plan, and it is **not** an export-configuration
problem, so the brief's "prefer adapting code/config/export" escape hatch does not apply.

Verified from GeckoLib 1.20.1 source:

- `loading/json/raw/Bone.java` *does* deserialize `poly_mesh` into a `PolyMesh` record, and
  `texture_meshes` into `TextureMesh[]`. So a mesh-bearing geometry file will parse without error.
- `cache/object/GeoBone.java` holds **only** `List<GeoCube> cubes` — there is no polymesh or
  triangle-mesh field. The whole baked chain is `BakedGeoModel → GeoBone → GeoCube → GeoQuad →
  GeoVertex`.
- `loading/object/BakedModelFactory.java:146-147` iterates **only** `bone.cubes()`.

**Therefore `poly_mesh` is parsed and then silently discarded. GeckoLib 4.x renders axis-aligned
cubes only.** A 116,118-triangle organic sculpt has no representation in this pipeline — decimation
does not help, because the problem is topology type, not triangle count.

*Consequence:* a cube-based Bedrock model must be authored for the dragon. That is a **modelling**
task, not an export task, and it is the largest single piece of remaining work. It does **not**
require reopening or editing the locked `.blend` — the sculpt serves as visual reference and as the
source of bone pivots.

*Why this does not block the animation work:* GeckoLib animations bind to **bone names only**. The
`.animation.json` format never references geometry. So the 111-bone skeleton and all 43 actions can
be exported and will correctly drive any cube model whose bones carry the same names. **Animation
export is decoupled from model export**, which is what makes an incremental path possible at all.

### B2 — Entity size. *(design decision, not yet a blocker)*

At measured scale the creature is ~37.9 blocks tall and ~75 blocks long; the vanilla Ender Dragon
is ~8 blocks. A 38-block-tall `EntityDimensions` is legal but has real consequences for pathing,
chunk tracking range, and collision. A deliberate in-game scale must be chosen and recorded.
Because 1 Bedrock model unit = 1/16 block, 37.93 m maps to 606.9 model units at 1:1.

### B3 — Boss progression state is not durable. *(confirmed, exactly the issue the brief flags)*

Localized precisely:

- `BossManager.java:48` — `static final Map<UUID, ActiveBoss> active = new ConcurrentHashMap<>()`.
  **In-memory only.** No `SavedData`, no NBT anywhere in `boss/`. Server restart loses all boss
  state.
- `BossManager.java:232-242` — `onEntityLeaveLevel(EntityLeaveLevelEvent)`: a live, non-terminal
  boss that leaves the level is **removed from `active`** via `despawn(id, "entity_left_level")`.
  Chunk unload or a dimension change therefore discards phase, participants, and encounter binding.
- The chunk-reload guard in `WardenBossHandler` (`if (BossManager.active.containsKey(uuid))`) cannot
  help, because the entry is already gone by then. The rejoin path re-runs the full spawn branch:
  state resets to `SPAWNING`→`IDLE`, participants and `encounterId` are lost, and `BossSpawned`
  fires a second time.

Two things that are **already safe** and should not be "fixed": duplicate death reward is guarded by
`ab.context.getState().isActive()` at `BossManager.java:192`, and terminal entries are retained 200
ticks before cleanup.

*Recommended resolution that respects strict rule 2 (do not modify unrelated systems):* a **custom**
entity can persist its own state through `addAdditionalSaveData` / `readAdditionalSaveData` and
re-register itself with `BossManager` on load. The vanilla-overlay bosses cannot do that, which is
why the framework never needed it. This fixes the audit issue for the Warden Dragon **without
touching `BossManager`.**

### B4 — Blender-authored VFX cannot be exported. *(confirmed, VFX layer)*

The 9 F1/F2.1 systems are procedural mesh objects on authored fcurves. `VFXProfile` carries preset
*strings*; `client/vfx/` renderers interpret them; there is no mesh ingestion path. So no F1/F2.1
asset can be category A ("exported asset"). They must be re-created as runtime effects — but timed
from the authoritative E4 markers, never from arbitrary tick offsets.

### B5 — No Minecraft runtime verification yet. *(process, must not be papered over)*

Anything requiring a running client or server is **NOT VERIFIED** until it is actually executed.
This report claims no runtime behaviour.

---

## 6. Reuse decision

Resolving the brief's "is there already a suitable framework to extend?":

**Reuse as-is, with no framework changes:**

- Register `duality:warden_dragon` as a **`BossProfile`** — the documented, intended extension
  point. Ship it as `data/duality/content/bosses/warden_dragon.json`, copying the schema already
  proven by `warden.json`, so `ContentLoader` picks it up with zero new parsing code.
- `BossManager` / `BossAPI` / `BossEvents` / `BossState` / `BossPhase` for lifecycle and phases.
- `VFXAPI` / `VFXProfile` for effect dispatch, plus a `vfx/warden_dragon.json` profile set.
- `ModEntities` `DeferredRegister` for the entity type; `client/ModClientEvents.onRegisterRenderers`
  for the renderer. Both are existing conventions and both satisfy `DO_NOT_BREAK.md`.

**Add, because no counterpart exists:**

- The GeckoLib dependency (`build.gradle` + `mods.toml`).
- A custom `Mob` entity + `EntityAttributeCreationEvent` handler + a GeckoLib renderer/model.
- The **third state axis** — an animation/attack state machine — kept deliberately separate from
  `BossState` and `CombatState` rather than overloading either.
- Entity-level state persistence (B3).

**Explicitly do not add:** a second boss manager, a parallel VFX system, Mixins, or any vanilla
`Goal`-based AI (the project has consciously avoided `goalSelector` everywhere).

---

## 7. Pre-change baseline (so strict rule 8 is checkable)

```
./gradlew compileJava compileTestJava test --offline   →  EXIT=0
152 suites / 1,113 tests / 0 failures / 0 errors / 19 skipped
Java 17.0.20 (Eclipse Adoptium)
```

Note: the stale `build_out.txt` in the repo shows `:compileJava FAILED` but is dated 2026-08-04 and
does not reflect current state — `build/libs/duality-1.1.0.jar` is newer than every source file, and
the fresh run above passes.

---

## 8. Recommended sequence, given B1

The brief's Phase 3 goal — "first get the creature rendering and animation pipeline working
reliably" — cannot be *completed* before a cube model exists. But it can be de-risked in an order
that produces nothing throwaway (strict rule 4):

1. **Export what is already export-ready:** the 111-bone hierarchy and the 43 actions →
   `warden_dragon.animation.json`, written by a read-only Blender script in the established
   fingerprint-guarded style. This is real, final output and it is blocked by nothing.
2. **Encode the marker timings** as a tick-accurate table in Java, generated from the same audit
   data. This is the authoritative timing spine Phases 4–6 all depend on, and it is
   asset-independent — it stays correct regardless of what the model ends up looking like.
3. **Wire GeckoLib** into `build.gradle` + `mods.toml`, and register the `BossProfile` JSON.
4. **Then** the entity + renderer, at which point a cube model is the only remaining prerequisite
   to seeing the dragon in-game.

Details of steps 1–2, including the full 43-action mapping table, are in `EXPORT_MAPPING.md`.
