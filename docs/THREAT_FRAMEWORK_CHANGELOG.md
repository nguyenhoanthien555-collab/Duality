# Threat Framework Engagement — Changelog

**Scope:** Phases A–C of [`tasks/plan.md`](../tasks/plan.md) — Active Defense (Perfect Parry), The Arbiter (B1–B4), Mid-Game Bridge (C1–C2; C3 cut at the plan's own cutline).
**Dates:** 2026-09-12 → 2026-09-13 · **Branch:** `checkpoint/elemental-monster-phase`
**Status:** all landed tasks headless-green; per-task detail (design decisions, gotchas, deviations) lives in the Landed notes of [`tasks/todo.md`](../tasks/todo.md) — this file is the at-a-glance inventory.
**In-game verification is the owner's open pass** — every card's "In game:" bullet is unchecked and listed in `PROJECT_STATUS_HANDOFF.md` §6.

---

## Test-count progression

| Point | Suites / tests | Fail / skip |
|---|---|---|
| Plan-approved baseline | 212 / 1,569 | 0 / 19 |
| A1 + B1 closeout | 226 / 1,666 | 0 / 19 |
| Checkpoint A (A2+A3 + re-pins) | 227 / 1,684 | 0 / 19 |
| B2 (profile/gate/spawn route) | 230 / 1,705 | 0 / 19 |
| B3 (attack engine) | 231 / 1,735 | 0 / 19 |
| B4 (arena/remembrance/loot) | 232 / 1,758 | 0 / 19 |
| C1 + C2 (hunters + memory) | 236 / 1,807 | 0 / 19 |
| Post-closeout bug fixes (2026-09-13) | 236 / **1,809** | 0 / 19 |
| Post-closeout second crash fix (2026-09-13) | 236 / **1,810** | 0 / 19 |
| Parry window retune from live feedback (2026-09-13) | 236 / **1,811** | 0 / 19 |
| Warden Dragon boss completion (2026-09-13) | 237 / **1,818** | 0 / 19 |

The 19 skips are the pre-existing GameTest WIP (throw/dup-count) — product WIP, unchanged by this engagement.

---

## Phase A — Active Defense: Perfect Parry

The CombatFeel framework got its verb. Shield-only (D1); dodge stays dormant (D2, A4 cut); no new keybind, packet or client input surface.

- **A1 core** — NEW `combatfeel/PerfectParryHandler.java` (the single `ShieldBlockEvent` subscriber; raise-tick tracked from `LivingEntityUseItemEvent.Start`, per-player map cleaned on logout) + NEW `combatfeel/ParryRules.java` (the Minecraft-free single authority on the window). A block landing within the window of the raise = full negate, knockback canceled, attacker staggered, `CombatFeelAPI.triggerPerfectParry` fires → the already-registered VFX/sound/profile light up with zero client work.
- **Tuning values (retuned 2026-09-13 from the first live pass; all config-driven):**

  | Key | Default | Range | Meaning |
  |---|---|---|---|
  | `parry.window_ticks` | **11** (was 6) | 1–20 | Ticks after the shield starts rising in which a block counts as a parry |
  | `parry.cooldown_ticks` | **40** | 0–400 | Anti-flicker bound — the raise/lower/raise loop is rejected |
  | `parry.stagger_ticks` | **20** | 0–100 | The parried attacker is slowed; players also lose attack charge |
  | `parry.parry_balance_pull` | **3** | 0–100 | Gauge points a parry pulls a relic wearer toward center (clamps at 0) |

  **The window retune (owner feedback, 2026-09-13):** the owner found the shipped 6-tick default "needs frame-perfect timing". Root cause: vanilla's `LivingEntity.isBlocking` gates a shield behind **5 ticks of use** before it can block anything (bytecode-proven; the handler records the raise at the use-start tick), so ticks 0–4 of the window could never produce a blocked hit — the 6-tick window held only ~100 ms of blockable parry. 11 restores ~350 ms (7 blockable ticks), the read-and-react feel the 6 was designed to be. The vanilla gate is now documented as `ParryRules.SHIELD_RAISE_DELAY_TICKS` and pinned by `PerfectParryTest.defaultWindowClearsTheShieldRaiseGate` (any future default must leave ≥5 blockable ticks).

- **A2 parry × gauge** — `BalanceManager.onPerfectParry`: the deliberate act pays a small pull toward center; the handler stamps `lastCombatTime` itself (a fully negated hit bypasses the hurt pipeline). Balance Break / Equinox / Overload untouched.
- **A3 Balance-weapon passives** — Everguard: parry grants +2 Brace stacks, decay paused for the stagger; Voidforged Aegis: 2× Void Ward on a perfect parry vs a normal block. Both subscribe to the parry event, never re-detect the window; Light/Dark weapons deliberately get nothing — Balance owns active defense.
- **Tests:** `PerfectParryTest` (23), `BalanceWeaponParryPassiveTest` (11), plus the pinning re-pins recorded at Checkpoint A.

## Phase B — The Arbiter (B1–B4)

- **B1 Threat Tier extension** — `ThreatTier.TRANSCENDENT`, the seventh tier above GODLIKE: appended last, white, **no `MobRarity` mapping** (summoned, never spawned — `MobRarity` untouched), null-safe accessors. The R4 ordinal audit: all persistence is name-based (`valueOf` in ContentLoader/CodexManager); the only ordinal path (`fromMobRarity`) indexes the six spawn tiers and is unaffected. `04_THREAT_FRAMEWORK.md` formally revised to seven tiers with all six identity requirements; `09_THE_ARBITER.md` §3.2 + `ACTION_ITEMS.md` mark the P0 contradiction resolved. `LootTier.TRANSCENDENT(5)` verified already present.
- **B2 profile + handler + spawn route** — the registration is `data/duality/content/bosses/the_arbiter.json` through the JSON content pipeline (no framework file edited); NEW `ArbiterBossHandler` / `ArbiterRules` / `ArbiterGateData` (one-per-world `SavedData`, consumed on first kill only) / `ArbiterProxyEntity` (D3 proxy-first) / `ArbiterCommands` (`/duality arbiter manifest|status`) / proxy renderer. Pipeline lane: `ContentValidator` accepts TRANSCENDENT for BOSS, `ContentLoader` parses `arenaType`/`capabilities` for all boss JSONs.
- **B3 phase mechanics** — `ArbiterRules` as design-of-record (8-attack fairness table, one counterable verb per attack); NEW `ArbiterAttackEngine` (handler/engine split); **Equinox Annihilation** (100-tick channel, safe zone = the Anchor's ring, reachability asserted from every arena ring at walk speed) and **Balance Inversion** (telegraphed, capped 200 ticks, ends early on perfect parry or state switch — AD7/D7) in phase 3 only; §7.2 state-matching damage; 1.5× arena gauge drift via the new `BalanceStateEvents.StateSwitched` event + `BalanceManager` drift hook. `arbiter` config section, 7 keys — `annihilation_channel_ticks` min **80** is mechanically above the 75-tick walk-speed floor (the fairness bar enforced by the config range itself).
- **B4 arena + remembrance + loot** — summoned Threshold arena (radius-20 disc, placement ledger, never un-places what it didn't place), phase evolution (crack → rim breaks 20→14→8 → 8-block remembrance radius), worldmemory remembrance site with the sealed Anchor as marker, §6.4 final moment staged at 30/60/120/140/160/185 ticks; **TRANSCENDENT trio** (Arbiter's Fragment / Memory of the First / Transcendent Essence — guaranteed, firstKillOnly, 1-of-1, tag `arbiter`, no currency); Codex entries (`duality:arbiter` BOSSES, `duality:relic_memory_arbiter` THE_RELIC), Mastery entry `threshold_stilled` (non-power), `ARBITER_REMEMBRANCE` voice line; the production ritual verb: hold **B** with the Relic (`ThresholdRitualPacket`, protocol 8→9, packet 27); NEW `MemoryOfTheFirstItem` (speaks five lines on use, never shrinks); four guide pages + the boss-rewards page.
- **Tests:** `TranscendentTierTest` (10), `ArbiterBossProfileTest` (5), `ArbiterGateTest` (6), `ArbiterSpawnRouteTest` (10), `ArbiterRulesTest` (37 incl. the 7 B4 tests), `ArbiterRemembranceTest` (13), `KeybindDefaultsTest` 5→6, `ProtocolVersionTest` 26→27 + version 9, `MasterySystemTest` 8→9.

## Phase C — Mid-Game Bridge

- **C1 hidden hunters** — NEW `encounter/HiddenHunterRules.java` (pure: gate/exploration/spacing/never-both/roll/ring arithmetic) + NEW `encounter/HiddenHunterTracker.java` (driver). **Lucen the Dawnblade** (Light, LEGENDARY vindicator — the duel: volley punishes fleeing, bone shield mirrors the parry rhythm) and **Vesper the Duskbow** (Dark, EPIC pillager — the skirmish: faster volley finds the stationary, plague aura poisons the camper). Ambush gated behind the player's **first Legendary kill** (new `first_legendary_kill` progression milestone) + exploration condition (night or below Y 0, config); spacing 30,000 ticks stamped at the ambush (a lost duel never chains); never both at once. Presence announce + themed actionbar; Codex DISCOVERED at manifest / MASTERED at kill; signature materials **Dawnblade Sigil** (ANCIENT) + **Dusk-Fletching** (RELIC) through the existing loot path, 6-frame animated strips. `hidden_hunters` config section, 3 keys.
- **C2 Relic memory revelations** — NEW `relic/memory/RelicMemoryRules.java` (pure thresholds/cooldown/combat/grace arithmetic) + NEW `relic/memory/RelicMemoryWhisper.java` (driver). Seven new `RELIC_MEMORY_*` voice triggers (the AD8 decision — new values genuinely required, recorded plan-level) with 17 authored lines in `DialogueDB` (the framework's line store; the render path is `Component.literal`, so `en_us.json` localization was a recorded deviation, not a silent shortcut): affinity beats at **40/60/80** — never on a milestone, the band between them — plus the world's firsts (first Nether visit by a wielder, first boss victory of each band EASY/HARD/EXTREME, the bands mirroring RelicWhisper's own hp floors). **Pending-until-quiet:** a beat is earned the moment it happens and speaks only when quiet — never mid-combat (either side of the last exchange, 100-tick window), never before the 100-tick login grace, never within the 6000-tick spacing (`relic_memory.cooldown_ticks`, 0–72000, 0 = spacing off). The mark advances only on fire (deferred ≠ lost); worldmemory events record only when spoken (unheard stays owed); a place-memory is canceled outside its dimension. All seven register in the existing affinity-milestone slot (MEDIUM / AFFINITY / warm voice) — a memory never interrupts a boss, death or first-time line. No stat, no reward — voice only.
- **C3 mid-game structure — CUT** at the plan's own pre-agreed cutline: the "only if C1/C2 land early" gate was not met, and both of the card's identity/rarity choices are owner calls reserved for review. The cut record and what a follow-up needs: `tasks/todo.md` → Task C3.
- **Tests:** `HiddenHunterRulesTest` (14), `HiddenHunterRegistrationTest` (14), `RelicMemoryRulesTest` (10), `RelicMemoryWiringTest` (11).

---

## Production bug fixed en route

**`CodexRegistry` defaults latch (found 2026-09-13, surfaced by C2's test-class reordering).** `clear()` emptied the entry map but left the one-shot `defaultsInitialized` latch set, so a cleared registry could never re-acquire its defaults in the same JVM. Not just test scaffolding: `ContentReloadListener` calls `clear()` on every `/reload` then re-registers only the content packs — every hardcoded artifact, boss, chronicle and mastery definition (including the whole MASTERY tab) silently vanished until JVM restart. Fix: `clear()` re-arms the latch and is `synchronized` on `ensureDefaults()`'s lock; every defaults pass registers if-absent, so content-pack entries survive re-initialization.

## Post-closeout audit: the owner's first production-jar test pass (2026-09-13)

The owner tested the built `duality-1.1.0.jar` in a Prism instance and hit two crashes/glitches. **Full audit verdict: neither was caused by the engagement** — both root causes sit in the owner's parallel WIP lanes that the engagement never touched, exposed by the first-ever live render of those paths (both were exactly the handoff's open "live verification" items). Both fixed and pinned in the same change:

- **Creative-tab crash on the Duality items tab** (`GeckoLibException: duality_trident:primordial_trident_water: Unable to find model` while rendering the water trident's icon). GeckoLib 4.8.4 keys its baked-model map by the **full resource path** (`geo/entity/<name>.geo.json` — verified empirically against the 1.20.1 `listResources` contract and GeckoLib's loader bytecode); the neutral trident worked because `DefaultedEntityGeoModel` builds that format, but the Phase 3.2 per-Aspect overrides in `PrimordialTridentItemModel`/`TridentStrikeModel` returned a bare `<ns>:primordial_trident_<aspect>` id — a guaranteed miss for **all nine** Aspects at the first GUI render. Fix: both overrides format through the parent's `buildFormattedModelPath`. Pinned by `TridentWholeThrowTest` (2b).
- **Summoned Warden Dragon invisible** (no crash, no error in the mod's own logs — only an `OpenGL debug: GL_INVALID_OPERATION "Array object is not active"` flood from the moment it rendered). `GpuSkinningPipeline` called `VertexBuffer.drawWithShader` bare; decompiled vanilla `_drawWithShader` never binds the VAO itself (its `shader.apply()` attribute enables and the draw run against whatever is current — the contract is `LevelRenderer.renderSky`'s `bind() → drawWithShader() → unbind()`). Every GPU draw was silently rejected; the pipeline returned success so the CPU fallback never ran. Fix: `vertexBuffer.bind()` before, `vertexBuffer.unbind()` after. Pinned by `WeightedMeshTriangleEmissionTest.gpuDrawBindsTheVertexArrayFirst`.
- **Warden Dragon hard-crash on the retest** (same night, with the draw-bind-fixed jar — the game died with NO Java crash report; the real signature is `hs_err_pid*.log` in the instance root: `EXCEPTION_ACCESS_VIOLATION` in `nvoglv64.dll` at `nglDrawElements`, called from `GpuSkinningPipeline.drawInternal`; the client log shows exactly 7 × `GL_INVALID_OPERATION "Invalid VAO/VBO/pointer usage"` during the mesh upload). The draw-side fix was correct but incomplete: **`VertexBuffer.upload` never binds the VAO either.** Bytecode-proven: `uploadVertexBuffer` binds only `GL_ARRAY_BUFFER` and then runs `format.setupBufferState()` — the 7 attribute-pointer calls (8-element custom format minus PADDING — matching the 7 GL errors) land in whatever VAO is current, which was VAO 0, so every pointer was rejected; `uploadIndexBuffer` then binds the TRIANGLES-mode sequential index buffer as `GL_ELEMENT_ARRAY_BUFFER` — VAO state — also into VAO 0. The pipeline's own VAO was left with no attributes and no element buffer, so the first `drawWithShader`'s `glDrawElements(..., indices=0L)` read its indices from client pointer 0 and segfaulted the driver. Vanilla's upload path (`BufferUploader.upload` → `bindImmediateBuffer`) always binds the VAO before uploading — that is the contract. Fix: `vertexBuffer.bind()` before `vertexBuffer.upload(...)`. Pinned by `WeightedMeshTriangleEmissionTest.uploadBindsTheVertexArrayFirst` (anchored on the construction site so the draw-path bind can't satisfy it).

## Warden Dragon boss completion (2026-09-13)

The owner's brief: make the dragon a real boss — once per Warden Depths, sized to its chamber, moving, casting, attacking, with a boss bar that says its name. Four fixes, one runtime pass, one doctrine confirmed live:

- **Visual scale** — the geo stands 37×37×77 blocks over its 4,998 cubes while the registered hitbox is 6×8; nothing had ever reconciled the two, which is the whole "doesn't fit the room" symptom. `WardenDragonEntity.RENDER_SCALE = 0.2F` now draws ~7.4 tall × ~15.4 long, and both renderers (weighted-mesh and rollback benchmark) read the same constant through `withScale(...)` — GeckoLib's `preRender → scaleModelForRender` scales the pose stack before any bone is walked, so it reaches both the CPU emitter and the GPU pipeline's pose uniform. The kit's reach numbers were calibrated against the 6×8 box and needed no retune. Pinned by `WardenDragonBossContractTest.bothRenderersDrawTheDragonAtTheScaleOfItsRegisteredHitbox`.
- **Boss-bar name** — `ServerBossEvent` is built from `getDisplayName()`, and the entity had no lang key, so the bar read the raw `entity.duality.warden_dragon`. Added to `en_us.json`. Pinned by `WardenDragonBossContractTest.theBossBarNameResolvesThroughALangKey`; runtime-confirmed via the chat selector component (same translation path) rendering "Warden Dragon".
- **Once-per-Depths spawn** — the Depths' two arenas now raise two different bosses: the cathedral keeps its Legendary Warden (`WardenDepthsDescentGateTest`'s contract untouched), and the final chamber raises the dragon (`armFinalChamberDragon`: `finalizeSpawn(TRIGGERED)`, `setPersistenceRequired`, the same `TAG_ARENA` stamp, `DRAGON_CLEARANCE = 9` headroom for its 8-tall hitbox). The dragon is deliberately pushed through none of the rarity machinery — `MobRarityApplier.apply` would overwrite health/damage/speed with a tier template; it stands outside the ladder like the Arbiter. `bossAlive` sees both stamped types, `onBossDeath` resolves any stamped `Mob`. Pinned by NEW `WardenDepthsFinalBossTest` (5 tests).
- **The "doesn't move/cast/attack" symptom** — root-caused to the colossal unscaled visual plus cramped spaces, not missing AI: the goal/brain/combat/impact machinery was complete and server-side. Confirmed live in the dev client on a flat arena: the dragon closed from 30 blocks, meleed the test player from 20 HP to death, and its sonic roar produced the kill (`Dev was obliterated by a sonically-charged shriek`); after respawn it kept hunting across the arena; `/damage 100` landed (924/1024); the boss bar rendered; zero GL errors in the whole pass. On broken terrain a 6-wide box can still starve the ground pathfinder — the 101×101 open arena the boss actually lives in has no such obstacles.
- **Doctrine confirmed live** — vanilla's `Attributes.MAX_HEALTH` is read-clamped to its 1024 ceiling, so the dragon's authored 10,000 delivers a live pool of 1024 (`/data get entity ... Health` on the summoned boss). The fraction-based phase ladder is untouched by the clamp; the prose that claimed the boss "enters the world with exactly 10,000 health" now says the truth, and `WardenDragonHostileCombatRegressionTest` pins the javadoc that says it.

## Recorded framework touches (none silent)

The plan's rule was "no framework contract silently modified." Every forced touch, with its card: `ContentValidator`/`ContentLoader` (B2, the BOSS pipeline lane), `ContentReloadListener` (+1 line, C1 — reload survival for the hunter elites; `registerAll()` split stays headless-safe), `BalanceManager` + `BalanceStateEvents` (B3, drift hook + the `StateSwitched` event), `ModNetwork`/`ModKeybinds`/`KeybindHandler` (B4, the ritual verb), `RelicWhisper` (C2, `isBoss`/`calcAffinity` private→public — one authority, no drift), `CodexRegistry` (C2, the latch fix above). Registration/content lanes touched as the plan named: `ModItems`, `ModEntities`, `ModEntityAttributes`, `ModClientEvents`, `ModSounds`, `sounds.json`, `ModCreativeTab`, `DefaultProfiles`, `BossManager`, `MasteryCatalog`, `DialogueDB`, `VoiceRegistry`, `en_us.json`, guide JSONs, item models/textures.

## Config additions (all COMMON spec; existing `duality-common.toml` files load unchanged)

`parry` (4 keys) · `arbiter` (7 keys) · `hidden_hunters` (3 keys) · `relic_memory` (1 key) — 15 new keys total, every default owned by its rules class (`ParryRules` / `ArbiterRules` / `HiddenHunterRules` / `RelicMemoryRules`), never duplicated in the config builder.
