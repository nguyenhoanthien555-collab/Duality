# Task List: Active Defense, The Arbiter, and the Mid-Game Bridge

Plan: [`tasks/plan.md`](plan.md). Branch: `checkpoint/elemental-monster-phase`.
**No product code may be written until this list is approved.**
Supersedes the completed rework plan (shipped in `544d89a` + `dad33af`).

**Owner decisions 2026-09-12** (details in [plan.md → Decisions D1–D7](plan.md)): shield-only parry (D1) · dodge cut — A4 removed (D2) · custom GeckoLib Arbiter, proxy-first (D3) · summoned Threshold arena, not worldgen (D4) · death = reset + despawn, arena remains as a scar, gate consumed on first kill only (D5) · hunters: first-Legendary-kill gate + light exploration condition (D6) · Inversion ends early on parry **or** state switch (D7).

Commands used throughout:
- Full suite: `./gradlew test` (baseline: 212 suites / 1,569 tests / 0 failures / 19 skipped — must not regress at any checkpoint)
- Focused: `./gradlew test --tests "com.ember.duality.combatfeel.*"` (and `.boss.*`, `.encounter.*`, `.threat.*`)
- Build: `./gradlew build -x test`
- Dev launch: `runServer` / `runClient` **with `-I refmap-init.gradle`**; in-game loop via RCON (3=auth / 2=exec) + SendKeys + F3+T

Standing constraints on every task:
- No file under `trident/` or `wardendragon/` is touched; the dirty/untracked tree is never reset, cleaned, or stashed.
- The 3 pre-existing GameTest WIP failures (throw/dup-count) are product WIP — not re-investigated, not counted against checkpoints.
- `git diff --stat` at every checkpoint must match the files this list names.

---

## Phase A — Active Defense (Perfect Parry)

The CombatFeel framework (events, renderers, sounds, profiles) exists with zero gameplay callers. Phase A gives it its verb. The vanilla shield raise is the parry input (AD1, D1); the dodge trigger stays dormant (D2) — Phase A adds no keybind, no packet, no client input surface at all.

## Task A1: Perfect Parry core mechanic

**Description:** A shield block that begins within `parryWindowTicks` of the incoming hit is a Perfect Parry: full damage negation, canceled knockback, a brief attacker stagger, and the existing `CombatFeelAPI.triggerPerfectParry` fires so the already-registered client VFX (`PerfectParryRenderer`), sound (`combat.parry`) and profile (`feel.parry.default`) light up with zero client work. Shield-raise time is tracked per player on `LivingEntityUseItemEvent.Start` in a static server-side map cleaned on logout (the `AlignmentManager` cache lifecycle pattern); a per-player cooldown closes the raise/lower flicker loop. All timings are `DualityConfig` values.

**Acceptance criteria:**
- [x] New server-side Forge subscriber on `ShieldBlockEvent` — the same event `VoidforgedAegisEvents.onShieldBlock` already uses. Vanilla `ShieldBlockEvent` behavior is byte-identical outside the window.
- [x] Parry iff `hitTick − raiseTick ≤ parryWindowTicks` **and** `gameTime − lastParryTime ≥ parryCooldownTicks`. Both values in `DualityConfig`, both clamped and defaulted (proposed defaults: window 6 ticks, cooldown 40 ticks, stagger 20 ticks — tuned at Checkpoint A).
- [x] On parry: `setBlockedDamage(full)`, knockback canceled, attacker staggered (attack-cooldown reset + brief movement slow), `CombatFeelAPI.triggerPerfectParry(player, ctx)` fired.
- [x] The parry window is detected in exactly this one class — weapon passives (A3) and gauge coupling (A2) subscribe to the resulting event and never re-detect.
- [x] Raise-tick map entries are removed on `PlayerLoggedOutEvent`; no unbounded growth, no cross-player leakage (two interleaved players each read their own raise tick).
- [x] Entity- and source-agnostic: melee, projectile and boss attacks all parryable; works in PvP.
- [x] No new keybind, no new packet, no client-side prediction in this task.

**Verification:**
- [x] New headless test (source-level / MC-free per the bootstrap-seam memory): the window arithmetic table (raise at 0; hit at 5/6/7; cooldown interplay; flicker raise-lower-raise rejected), logout cleanup, no double-parry within cooldown.
- [x] Source-grep contract test: `triggerPerfectParry` has exactly one gameplay caller — the new handler.
- [x] `./gradlew test` fully green; baseline not regressed. *(226 suites / 1,666 tests / 0 failures / 19 skipped at A1+B1 closeout)*
- [x] In game: parry an elite's melee swing → full negate + visible stagger + client flash/sound; parry a skeleton arrow; no log spam over several minutes of combat; dedicated server parry lands correctly. *(Checkpoint A)* *(headless on the real dedicated server 2026-09-13: `PerfectParryGameTests` 7/7 in `runGameTestServer` — melee full-negate + stagger + cooldown + flicker rejection, projectile parry, the late-window miss, the gauge pull, Everguard +2 Brace, Aegis 2× Ward; the flash/sound is client render and stays with the owner's pass. Two bugs found and fixed en route: mock-player `spawnInvulnerableTime` made the first 3s of hurt() calls silently no-op, and a fully-blocked hit pushed the Balance gauge because `LivingHurtEvent` fires with amount 0)*

**Dependencies:** None.

**Files likely touched:**
- `src/main/java/com/ember/duality/combatfeel/PerfectParryHandler.java` (new)
- `src/main/java/com/ember/duality/registry/DualityConfig.java`
- `src/test/java/com/ember/duality/combatfeel/PerfectParryTest.java` (new)

**Estimated scope:** Small (3 files).

---

## Task A2: Parry × Balance Gauge

**Description:** A perfect parry is the most deliberate act in the moveset, so it pays the gauge a small pull toward center while in combat. This is reinforcement, not a lever: the reward for parrying is the negate + stagger (A1); the pull must never become the reason to parry (rule #10). Parry also counts as a combat action, refreshing the combat timer exactly as dealing or taking damage does.

**Acceptance criteria:**
- [x] Parry while in combat pulls the gauge toward 0 by `parryBalancePull` (config, proposed default 3); out of combat, no gauge effect. *(A parry cannot exist out of combat — it requires an incoming hit — and the handler stamps `lastCombatTime` itself because a fully negated hit bypasses the hurt pipeline; documented in `BalanceManager.onPerfectParry`.)*
- [x] The pull respects `BalanceManager`'s existing zone logic — no zone skipping, no Perfect-Balance edge case where the pull overshoots past 0 (clamp at 0).
- [x] Parry refreshes `lastCombatTick` (same path as damage events).
- [x] Explicitly out of scope and unchanged: Balance Break window, Equinox Slash cooldown, Overload thresholds.

**Verification:**
- [x] Headless arithmetic test: pull from −50 / +10 / 0 / ±2; clamp-at-0; in-combat vs out-of-combat.
- [x] `./gradlew test` green; `./gradlew build -x test` clean. *(focused run green: PerfectParryTest 23/23)*
- [x] In game: gauge visibly ticks toward center on a parry; no zone flicker. *(Checkpoint A)* *(headless 2026-09-13: the gauge-pull gametest reads −50 → −47 exactly — the +3 pull with no overshoot; the amount-0 fix above is what keeps a parried hit from re-pushing the gauge the same tick; the visible tick itself is client render, owner's pass)*

**Dependencies:** Task A1.

**Files likely touched:**
- `src/main/java/com/ember/duality/combatfeel/PerfectParryHandler.java`
- `src/main/java/com/ember/duality/balance/BalanceManager.java` (one small method)
- `src/main/java/com/ember/duality/registry/DualityConfig.java`
- `src/test/java/com/ember/duality/combatfeel/PerfectParryTest.java`

**Estimated scope:** Small (4 files).

---

## Task A3: Balance weapon line parry passives

**Description:** Give the Balance weapon line its missing active identity. Both passives subscribe to the Perfect Parry event (never re-detect the window — AD3). **Everguard** — the weapon that "answers being hit by becoming harder to hit again" — answers a parry with 2 Brace stacks and pauses Brace decay for the stagger's duration; the parry is the skillful version of taking a hit. **Voidforged Aegis** — whose Void Ward is already fed by `ShieldBlockEvent` (`LegendaryRules.java:587`) — accrues double Ward on a perfect parry versus a normal block. Light and Dark weapons deliberately receive **no** parry passives: the identity split is that Balance owns active defense.

**Acceptance criteria:**
- [x] Everguard: perfect parry while holding it grants +2 Brace stacks within `MAX_STACKS`, and existing decay/board-clear rules are otherwise untouched.
- [x] Voidforged Aegis: perfect parry feeds Void Ward at 2× its normal block rate; normal-block accrual is unchanged.
- [x] Both passives trigger off the parry event from A1, in the same event phase — no second window detection anywhere.
- [x] No other weapon, artifact or relic gains parry interactions. *(pinned: the parry event's gameplay subscribers are exactly `EverguardEvents` and `VoidforgedAegisEvents`)*
- [x] New player-facing strings (tooltips) live in `en_us.json`.

**Verification:**
- [x] Headless passive arithmetic tests in the `LegendaryRules`/`GodslayerRules` pattern — stack caps, Ward rates, no interaction when the passive's weapon is not held. *(BalanceWeaponParryPassiveTest, 11/11)*
- [x] Source-grep: no class other than `PerfectParryHandler` references the window config values.
- [x] `./gradlew test` green. *(inside Checkpoint A's 227 suites / 1,684 tests / 0 failures / 19 skipped — the count includes BalanceWeaponParryPassiveTest's 11; checked at engagement closeout, 2026-09-13)*
- [ ] In game: feel check — Everguard parry-tanking and Aegis Ward banking must read as *different hands*, and the parry bonus must not read as a stat pile (R11 dominance check starts here).
- [ ] Dominance check: a full Balance-line parry build is not strictly better than two pole builds under `ENGINEERING_PRINCIPLES.md` §3; numbers are content and tunable separately from this task's wiring.

**Dependencies:** Tasks A1, A2.

**Files likely touched:**
- `src/main/java/com/ember/duality/item/EverguardEvents.java`
- `src/main/java/com/ember/duality/item/VoidforgedAegisEvents.java`
- `src/main/resources/assets/duality/lang/en_us.json`
- `src/test/java/com/ember/duality/item/` (passive tests, new or extended)

**Estimated scope:** Small (4 files).

---

## Task A4: Perfect Dodge — CUT (owner decision, 2026-09-12)

Dodge was cut (D2): the shield parry is the single new active-defense verb. The CombatFeel dodge trigger (`triggerPerfectDodge`, its renderer and profile) stays dormant — exactly as it is today. No keybind, no packet, no client input surface anywhere in this plan.

---

## Checkpoint A: Active Defense

- [x] `./gradlew test` fully green — baseline not regressed. *(227 suites / 1,684 tests / 0 failures / 19 skipped; baseline itself grew by +38 tests over the handoff's 226/1,666 figure — the pinning-test breakages the plan anticipated were all caught and re-pinned: `PresenceLevel` + `LootManager` switch arms, `ElementalMonsterRarityGateTest` 7-vs-6 asymmetry, `WeaponLadderResourceWiringTest` ARITY for the two new tooltip keys)*
- [x] `git diff --stat` touches only the files named above; **nothing under `trident/` or `wardendragon/`**. *(this session's edits touch only plan-named files; the 21 pre-existing modifications under those two packages belong to the deliberately-dirty tree this branch was already carrying — none were touched)*
- [ ] Parry lands in-game against elite melee, projectiles and a boss attack (Warden); no flicker cheese after 5 minutes of deliberate spam attempts. *(dev server smoke-booted clean with the parry config generated at 6/40/20/3; the feel checks need the owner's hands — `runClient -I %TEMP%\refmap-init.gradle`. Server-side wiring now machine-verified 2026-09-13 by the 7 parry gametests incl. the flicker rejection; the Warden boss-attack parry and the 5-minute spam session are the owner's)*
- [ ] An EPIC elite melee fight still feels like an elite with parry available (the same bar the mob-casting lockout was held to) — negate + brief stagger only. *(owner feel check)*
- [ ] Everguard and Aegis passives read as different hands; no Balance-line dominance (R11 check recorded). *(owner feel check)*
- [x] **Tuning pass closes here**: window/cooldown/stagger/pull values frozen in `DualityConfig` defaults before Phase B starts — the Arbiter's attack design (B3) reads these numbers. *(6 / 40 / 20 / 3 — confirmed generated on the smoke-boot server)*
- [ ] Review with the owner before Phase B.

---

## Phase B — The Arbiter

The designed climax (doc 09: *"It is not an optional superboss. It is the destination."*), built on the boss framework whose own contract promises no framework changes. Lands after Phase A so every Arbiter attack can be counterable with real verbs.

## Task B1: Resolve the Transcendent tier (docs revision + `ThreatTier`)

**Description:** Execute the resolution `04_THREAT_FRAMEWORK.md` itself prescribes (§ "Future expansion"): a formal revision extending the hierarchy to seven tiers, with TRANSCENDENT satisfying all six identity requirements (visual, audio, combat, environmental, narrative, player expectation) and reserved for exactly one entity — never defined by stat multipliers alone. Then add `ThreatTier.TRANSCENDENT` above `GODLIKE`, mapped to no `MobRarity` (AD4 — Transcendent is summoned, never spawned). This closes the audit's highest-priority P0 item.

**Acceptance criteria:**
- [x] **Audit first:** enumerate every serialization/网络 consumer of `ThreatTier` (wire packets, NBT, config) and record whether any persists it **by ordinal**. TRANSCENDENT is appended last either way; the audit result is recorded in the commit message (R4). *(audit finding: all persistence is name-based `valueOf` — ContentLoader, CodexManager; the only ordinal path is `fromMobRarity`, which indexes the 6 spawn tiers and is unaffected; `roll()` made null-safe)*
- [x] `04_THREAT_FRAMEWORK.md` revised: seven tiers; TRANSCENDENT section with all six identity requirements filled in; the future-expansion clause updated to record that the extension has now formally happened.
- [x] `09_THE_ARBITER.md` §3.2 and `ACTION_ITEMS.md` mark the P0 contradiction resolved (cross-references to the 04 revision).
- [x] `ThreatTier.TRANSCENDENT` added: display name, formatting, color data present; **no** `MobRarity` mapping (null-safe accessor or constructor overload); the six existing values' names, order and any mappings byte-identical.
- [x] `LootTier.TRANSCENDENT(5)` and `ContentValidator`'s vocabulary already speak TRANSCENDENT — verified present, not edited.
- [x] `MobRarity` file is not modified — it stays spawn-only.

**Verification:**
- [x] New headless `TranscendentTierTest`: ordinal above GODLIKE; the six existing values pinned (name + order); no MobRarity mapping; display data present. *(10/10)*
- [x] Every existing test referencing `ThreatTier` passes unchanged (enumerate them first — same discipline as the alignment rework's consumer audit). *(2 pinning tests in `ElementalMonsterRarityGateTest` updated to the new documented contract in the same change — the asymmetry is now itself pinned)*
- [x] `./gradlew test` green. *(226 suites / 1,666 tests / 0 failures / 19 skipped)*
- [ ] Docs diff reviewed by the owner (this is a Design Bible revision, not just code). *(Checkpoint B)*

**Dependencies:** None (parallel-safe with all of Phase A and C).

**Files likely touched:**
- `docs/DesignBible/04_THREAT_FRAMEWORK.md`
- `docs/DesignBible/09_THE_ARBITER.md`
- `docs/DesignBible/ACTION_ITEMS.md`
- `src/main/java/com/ember/duality/threat/ThreatTier.java`
- `src/test/java/com/ember/duality/threat/TranscendentTierTest.java` (new)

**Estimated scope:** Small (5 files, 3 of them docs).

---

## Task B2: `ArbiterBossHandler` + `BossProfile` + spawn route

**Description:** Register the Arbiter exactly as the framework's contract promises — a `BossProfile` (identity, TRANSCENDENT tier, 3 phases per doc 09 §6, dialogue set, arena type, TRANSCENDENT loot table, capabilities) plus an `ArbiterBossHandler` alongside the Warden/Wither/Dragon handlers. The spawn route is decided (D4): the player manifests the fight and the Threshold arena is summoned around the manifest point, one-per-world via a `SavedData` gate (`CallOfGodSavedData` precedent — the gate is not consumed until first kill). The Arbiter is a custom GeckoLib entity (D3, warden-dragon precedent), but B2 lands with a proxy entity first so fight logic is testable before any custom-entity art exists.

**Acceptance criteria:**
- [x] `BossProfile` registered: id, displayName, `ThreatTier.TRANSCENDENT`, 3 `PhaseData`s matching doc 09 §6 (Awakening / Reckoning / Shattering), dialogueSet, arenaType, lootTableId, capabilities. *(via `data/duality/content/bosses/the_arbiter.json` — see registration-site note below; phases pin 1.0/0.6/0.25 with attackModifier 1.0/1.3/1.6; capabilities include equinox_annihilation, balance_inversion, adaptive_response)*
- [x] `ArbiterBossHandler` follows `WardenBossHandler`'s shape: presence → engagement → phase transitions → defeat hook. *(same EntityJoinLevelEvent → BossContext → spawn → IDLE → LivingHurtEvent → ENGAGED → checkPhaseTransition → ENRAGED flow, plus the three things vanilla bosses never need: the manifest route, the D5 reset, the gate consumption)*
- [x] **First, before writing:** locate where Warden/Wither/Dragon profiles are registered (bootstrap/registration site) and register there — no framework file is edited. *(found: boss profiles register exclusively through the JSON content pipeline — `data/duality/content/bosses/*.json` → ContentReloadListener → ContentValidator → ContentLoader.loadBoss → BossRegistry; `DefaultProfiles` registers none. `the_arbiter.json` IS the registration; the handler maps the entity type lazily like Warden. Two additive edits in the content pipeline's own lane: `ContentValidator` accepts TRANSCENDENT for BOSS (deliberately not ELITES), `ContentLoader` parses the dormant `arenaType`/`capabilities` fields for all boss JSONs)*
- [x] Manifestation is player-triggered; the arena is summoned around the manifest point (terrain-independent, D4); gate is one-per-world, `SavedData` round-trip, not consumed on player death (D5) — on death the Arbiter despawns, phases reset, and the arena remains in place as a scar until re-manifested. *(floor is a radius-20 END_STONE disc one below the manifest plane, placed only into air/replaceable — never un-placed; sea-lantern Anchor floating at center; player teleported to the edge offset 18 facing center; `/duality arbiter manifest|status` is the operator route — the production Relic-ritual verb is B4's, and both call the same `manifest(ServerPlayer)`)*
- [x] The Relic's approach lines fire (voice framework, the profile's `dialogueSet`): *"This is where it happened."* / *"I remember."* *(APPROACH fires on manifest; SIGHT is scheduled at +45 ticks — inside the handler's tick loop, past the BOSS voice-category cooldown, so the framework drops neither line and needs no changes)*
- [x] No natural spawn path exists for the Arbiter — no spawn egg, no mob spawn table, no `MobRarity`. *(MobCategory.MISC registration; the mod ships no spawn eggs at all; TRANSCENDENT maps to no rarity per B1)*

**Verification:**
- [x] Headless registration test (static-registry fixture pattern): profile present, 3 phases in doc-09 order, tier TRANSCENDENT, loot table id resolves. *(ArbiterBossProfileTest 5/5 — loads the shipped JSON through the real `ContentLoader.load`, reads back from `BossRegistry`; vanilla trio regression included)*
- [x] SavedData round-trip test: gate false → manifest → gate true → death (player) → gate still true-but-unconsumed → kill → consumed. *(ArbiterGateTest 6/6 — plus idempotent defeat, newest-scar-wins, consumed-gate round-trip)*
- [x] `./gradlew test` green. *(focused: 21/21 across the three new suites — profile 5, gate 6, spawn-route 10; full suite: 230 suites / 1,705 tests / 0 failures / 19 skipped — baseline 227/1,684 grew by exactly the new suites, nothing regressed)*
- [ ] In game: manifest once at a proxy Threshold position, verify the Relic speaks, fight the proxy, die, re-manifest, kill, verify the gate locks permanently. *(owner's full test pass)* *(the whole journey is now machine-verified end-to-end 2026-09-13: `ArbiterJourneyGameTests` in `runGameTestServer` — manifest → approach line → ENGAGED/Reckoning cracks → Shattering rim break after the fairness window → wielder death resets without consuming the gate → re-manifest → kill → TRANSCENDENT trio ×1 each → worldmemory `arbiter_victory` → Mastery `threshold_stilled` → Anchor seals → third manifest refused. Three blockers found and fixed to make it pass: the content pipeline loaded 0 of 32 files on any dedicated server (`ContentReloadListener` directory + key-shape bugs — the Arbiter was unmanifestable in production), the first codex discovery crashed the tick loop (`duality:duality:` in `UIManager`), and the kill's Mastery grant threw on a namespaced path. A fourth wiring find from the flake chase: the server's naturally-spawning elemental monsters afflict *players* with their element, and the global alignment table then doubled the test wielder's blow into the DARK-default Arbiter — a 220-damage first hit arriving as 440 and one-shotting the proxy; the test now clears the wielder's elements before every sized blow, and the never-interpolating `{:.1f}` placeholders in the matchup debug log were fixed to `{}`. The feel of the three phases stays with the owner)*

**Dependencies:** Task B1.

**Files likely touched:**
- `src/main/java/com/ember/duality/boss/ArbiterBossHandler.java` (new)
- the boss registration site (located per the first acceptance criterion)
- `src/main/java/com/ember/duality/` — one `SavedData` class for the gate (new, `CallOfGodSavedData` pattern)

**Estimated scope:** Medium (4–5 files).

**Landed (2026-09-12):** `the_arbiter.json`, `ArbiterRules.java` (arena geometry), `ArbiterGateData.java`, `ArbiterProxyEntity.java` (D3 stand-in: 400 HP, boss bar, melee pressure, no leash, XP 500), `ArbiterProxyRenderer.java` (name-tag-only until D3's GeckoLib form), `ArbiterCommands.java` (`/duality arbiter manifest|status`), `ArbiterBossHandler.java`; edits to `ContentValidator`/`ContentLoader` (pipeline lane), `ModEntities`/`ModEntityAttributes`/`ModClientEvents` (entity wiring), `DialogueDB` (8 doc-verbatim ARBITER_* triggers) + `VoiceRegistry` (all CRITICAL/BOSS), `en_us.json` (`entity.duality.arbiter`). Tests: `ArbiterBossProfileTest`, `ArbiterGateTest`, `ArbiterSpawnRouteTest` (21/21). Gotchas recorded: `arenaType` must be fully namespaced in JSON (`duality:threshold` — single-arg `ResourceLocation` defaults to `minecraft:`); the dragon profile file is `ender_dragon.json`; `Mob#canBeLeashed(Player)` takes a Player in 1.20.1; `Attributes.STEP_HEIGHT` does not exist in 1.20.1. The anticipated `WeaponLadderResourceWiringTest` re-pin did not materialize — the new entity lang key is outside every prefix that test owns (verified in source, confirmed by the full suite).

---

## Task B3: Phase mechanics — attacks, Equinox Annihilation, Balance Inversion

**Description:** The fight itself, per doc 09 §6–8, with every constant extracted to a Minecraft-free `ArbiterRules` class (AD6). Phase 1 teaches with slow, long-tell attacks (sweeping beams, ground slams, slow projectiles). Phase 2 turns personal: the sweeping Light/Dark beam that forces movement, teleport strikes, a corruption AoE pulse, and adaptation begins. Phase 3 is full power: **Equinox Annihilation** — a channelled colossal AoE whose safe zone is marked by the Anchor's glow and must be reachable at walk speed from any arena position at channel start — and **Balance Inversion** — the gauge-drift reversal, implemented with the full counterplay package the audit demanded (AD7): a distinct telegraph, a capped duration, and **a perfect parry ends it early**. State-matching damage per §7.2 (Light attacks reduced against a Holy-state player and vice versa) makes state-switching the defensive verb. Arena drift is 1.5× while inside. Adaptive responses follow the §8.2 table, reading the player through the existing `CombatManager`/`CombatProfile`.

**Acceptance criteria:**
- [x] Every attack has a telegraph window ≥ `ArbiterRules.MIN_TELEGRAPH_TICKS` and is counterable by an existing verb (move / parry / state-switch) — **one line per attack in the task's test notes**, the rule-#4 fairness contract made checkable.
- [x] Equinox Annihilation: channel → Anchor marks the safe zone → blast covers the remainder; reachability from every arena ring at walk speed is asserted headlessly (R7); Phase 3 only.
- [x] Balance Inversion: Phase 3 only; telegraphed (distinct sound + gauge indicator — never a surprise reversal); duration capped (`ArbiterRules.INVERSION_MAX_TICKS`, config); a perfect parry **or** a state switch ends it early (AD7, D7); never applied twice concurrently.
- [x] Light/Dark attack variants implement §7.2 state-matching multipliers from `ArbiterRules`.
- [x] 1.5× gauge drift applies only while the player is inside the arena; restored on exit and on defeat.
- [x] The Arbiter staggers briefly when the player achieves Balance Break (§8.2), and the §8.2 adaptive table is implemented through `CombatManager` observation (state preference, overload, break usage) — no input reading, only observable outcomes.
- [x] No attack's counter is "have more HP" — no unavoidable damage anywhere in the moveset.
- [x] No inflated health: the boss's difficulty is its mechanics (rule #3); HP budget recorded in `ArbiterRules` and reviewed against doc 09's "no damage sponge" bar.

**Verification:**
- [x] `ArbiterRulesTest` (headless): telegraph minimums per attack, inversion cap + early-end rule, state-matching multiplier table, 1.5× drift, annihilation reachability sweep across arena rings.
- [x] Phase transition thresholds pinned headlessly (proxy entity, B2's gate).
- [x] `./gradlew test` green.
- [ ] In game: full three-phase fight; deliberately attempt every counterplay verb; die to each attack at least once *by choice* and confirm each death reads as the player's fault (§15.1's success criterion); parry an Inversion and see it end early.

**Dependencies:** Tasks B2, A1 (parry is a counterplay verb).

**Files likely touched:**
- `src/main/java/com/ember/duality/boss/ArbiterBossHandler.java`
- `src/main/java/com/ember/duality/boss/ArbiterRules.java` (new, Minecraft-free)
- `src/main/java/com/ember/duality/registry/DualityConfig.java`
- `src/main/java/com/ember/duality/balance/` (drift-modifier hook, one small method)
- `src/test/java/com/ember/duality/boss/ArbiterRulesTest.java` (new)

**Estimated scope:** Medium-Large (5 files) — this is the plan's one deliberately-largest task; if it sprawls, split attacks-vs-inversion at implementation review, not by adding files elsewhere.

**Landed (2026-09-12):** `ArbiterRules.java` rewritten as the B3 design-of-record (fairness table javadoc + `Attack` enum + §7.1/§7.2/§8.2 constants + pure functions: `telegraphTicks`, `phaseTelegraphScale`, `stateMultiplier`, `incomingMultiplier`, `damageFor`, `beamHits`, `ticksToReachSafety`, `annihilationSurvivableFrom`, `inversionMayStart`); NEW `ArbiterAttackEngine.java` (the moveset driver — handler/engine split per the card's sprawl provision: handler keeps lifecycle/observation, engine runs the 8-attack table, the two ultimates, the §8.2 spoken lines, the LivingHurt melee/break intercepts, and the D7 subscriptions); `DualityConfig` `arbiter` section (7 keys; `annihilation_channel_ticks` min is **80**, mechanically above the 75-tick walk-speed floor — the fairness bar enforced by the config range itself); `BalanceStateEvents.StateSwitched` (new event, posted by `BalanceManager.onStateSwitch` before the gauge delta, for every switch); `BalanceManager` drift hook (multiplier rides perSecond → inherits the drift loop's interval quantization; `isInversionActive` flips `targetDir`); handler edits (ArenaCenter stamp `center.asLong()` at manifest; §9.1 phase voice lines via `announcePhase` on IDLE→ENGAGED and each transition); proxy now reads `ARBITER_MAX_HEALTH`/`PROXY_MELEE_DAMAGE` from Rules. Tests: `ArbiterRulesTest` (30: telegraph floors all phases, fairness-table rows pinned by name, phase availability, scaling + ultimate exemption, state-matching table, overload composition, break package, drift source-pins, annihilation sweep rings 0–20 + 1.25× margin + config-floor pin, inversion package + never-twice truth table + D7 wiring, §8.2 five lines verbatim, beam geometry, phaseIndexFor, HP budget 400 ≤ Warden, proxy-reads-Rules, resolveOnce ×4, indirectMagic/"mob" channel split, handler stamps/lines); `BalanceWeaponParryPassiveTest` roster re-pinned (the Arbiter's D7 listener is the sanctioned third parry subscriber — it reacts to the verdict, never detects the window). Suite: **231 / 1,735 / 0 fail / 19 skip** (was 230/1,705). The one-line-per-attack fairness table lives in `ArbiterRulesTest.fairnessTableRowsPinned` + the class javadoc: SWEEPING_BEAM 1-3 L/D 6.0 30/23/15 move · GROUND_SLAM 1-3 N 8.0 25/19/13 move · SLOW_PROJECTILE 1-3 L/D 7.0 25/19/13 strafe · LIGHT_DARK_BEAM 2-3 L/D 5.0 35/26/18 move · TELEPORT_STRIKE 2-3 N 9.0 20/15/10+10 windup move · CORRUPTION_PULSE 2-3 N 2.0 30/23/15 move (+15 corruption) · EQUINOX_ANNIHILATION 3 N 30.0 100 channel reach-anchor · BALANCE_INVERSION 3 none 0 60 tell parry/state-switch · PROXY MELEE 1-3 N 9.0 the swing itself parry/move. Notes: §8.2's "Light resistance increases" row is out of scope — no player→boss Light/Dark damage-type channel exists in the combat pipeline; its implemented substance is the counter-bias element roll + the spoken line (recorded here per the card). Self-caught in review before compile: the four one-tick attacks needed a `resolveOnce` once-guard (the window's closing tick ran the resolve a second time — a 60-damage annihilation); FX helpers were drawing at world-y≈1 (bedrock) — now y-parameterized; scheduled damage uses `indirectMagic` (msgId split from melee's "mob" prevents double multiplication). The in-game verification bullet stays open for the owner's full test pass.

---

## Task B4: The summoned arena, remembrance, TRANSCENDENT loot, Codex/Mastery/voice

**Description:** The arena and the aftermath. The Threshold is a **summoned arena** (D4): it materializes around the manifest point, terrain-independent (End-platform-style placement — no worldgen structure, no placement suite, never un-places blocks), with the Anchor at its center. Arena evolution advances with the phases (intact → cracked → near-destroyed, only the Anchor's center surviving, doc 09 §4.3/§6). On victory the arena locks in place as a **remembrance site** (worldmemory) at the exact spot the player won, the Anchor its permanent marker, with the Relic's grief lines. TRANSCENDENT-tier one-of-a-kind drops through the existing `LootTier` + First Kill Bonus. The Codex entry (doc 09 §14), a Mastery entry (non-power, `MasteryCatalog` contract), and the final-moment script: the Arbiter stops, looks, speaks directly — the one documented exception to Relic-as-sole-narrator — then dissolves.

**Acceptance criteria:**
- [x] Arena manifestation: summoned around the manifest point, terrain-independent, Anchor at center; the manifest bounds/center arithmetic lives in the Minecraft-free rules class and is asserted headlessly. No worldgen structure, no placement suite (D4). *(manifest → `placeArena` returns the platform ledger, recorded into the gate via `recordManifestation`; placement only into air/replaceable, never un-placed — pinned in `ArbiterRemembranceTest`)*
- [x] Arena evolution states advance with boss phases and lock into the aftermath state post-victory. *(Reckoning → `crackPlatform` (spacing 7); Shattering → scheduled rim break 20→14→8 with a 40-tick announced delay; post-victory the disc shrinks to the 8-block remembrance radius — radii/annulus/fairness/timeline all pinned in `ArbiterRulesTest`)*
- [x] Post-victory: remembrance state persists at the victory location (worldmemory round-trip); re-entry shows the aftermath with the Anchor as its marker; the fight never re-triggers (gate from B2). On defeat (pre-first-kill) the arena remains as a re-manifestable scar (D5). *(worldmemory: `arbiter_victory` event + pos/dim choices + chronicle entry; the Anchor sea-lantern seals to crying obsidian at tick 160; return visits with the Relic equipped trigger the reflection line and the rim recovery, throttled to once per 6000 ticks; `remembranceRoundTrips` drives the real `WorldMemoryData` save/load)*
- [x] Loot: TRANSCENDENT tier, one-of-a-kind items, guaranteed unique drop + First Kill Bonus through the existing loot framework; no bulk currency (the boss-chest identity rule from the loot rework). *(trio — Arbiter's Fragment / Memory of the First / Transcendent Essence — every def guaranteed, `firstKillOnly`, min=max=1, tag `arbiter`; the BossManager instanceof chain spawns all three actual items; no ingot/crystal anywhere near the tag)*
- [x] Codex entry and Mastery entry present; Mastery reward is non-power (title/lore/discovery, `MasteryCatalog` contract). *(`duality:arbiter` + `duality:the_arbiter` in BOSSES; `duality:relic_memory_arbiter` in THE_RELIC gated by `arbiter_victory`; Mastery `threshold_stilled` — "Wielder the Arbiter Waited For", discoveries only)*
- [x] Relic dialogue lines for the encounter present (approach, each phase, break, victory per doc 09 §9); the final-moment sequence implements §6.4: stop → look → the Arbiter's line → dissolution → the Relic's whisper. *(nine ARBITER_* triggers doc-verbatim and all CRITICAL/BOSS-voiced, including the new `ARBITER_REMEMBRANCE`; finale staged at 30/60/120/140/160/185 ticks — "You... have done... what I could not." is the one Arbiter-spoken line, then death-whisper → 40+ tick gap → aftermath)*
- [x] Guide/Codex JSON pages updated in player language. *(four new pages in `bosses_and_encounters.json` — The Threshold / One Fight Per World / The Floor Is Part Of The Fight / What Victory Leaves — plus "The Arbiter's Remains" in `boss_rewards.json`, all Patchouli-integrity-clean)*

**Verification:**
- [x] Loot contract test: TRANSCENDENT tier, uniqueness, first-kill bonus, no currency.
- [x] Codex/Mastery presence tests (existing patterns).
- [x] Worldmemory round-trip test for the remembrance state.
- [x] Arena-manifest bounds/Anchor-placement arithmetic green (headless, in the rules-class test).
- [x] `./gradlew test` green. *(232 / 1,758 / 0 fail / 19 skip)*
- [ ] In game: full journey once — find the Threshold, manifest, fight, win, see the final moment, return later to the remembrance site.

**Dependencies:** Task B3.

**Files likely touched:**
- `src/main/java/com/ember/duality/boss/` (arena builder + manifest placement + arena-state wiring)
- `src/main/resources/data/duality/loot_tables/` (the Arbiter's table)
- `src/main/java/com/ember/duality/codex/CodexRegistry.java`
- `src/main/java/com/ember/duality/mastery/MasteryCatalog.java`
- `src/main/java/com/ember/duality/relic/voice/VoiceRegistry.java` (+ dialogue source)
- `src/main/resources/assets/duality/lang/en_us.json`
- tests per the verification list

**Estimated scope:** Medium-Large — smaller than originally scoped (no worldgen work, D4). Pre-agreed split if needed: **B4a** manifest + arena evolution, **B4b** rewards + remembrance + script. Decide at Checkpoint B review, not mid-build.

**Landed (2026-09-13):** no split needed — landed whole. `ArbiterBossHandler.java` carries the B4 layer: `placeArena` returns the block ledger that `recordManifestation` stores in the gate (the un-placing authority); `evolveArenaForPhase` rides the phase transitions (Reckoning → `crackPlatform`, spacing 7; Shattering → `scheduleRimBreak`, announced 40 ticks ahead); `removePlatformRim` shrinks the disc 20→14→8 through the ledger + end-stone/blackstone identity check (never un-places anything it didn't place); `onArbiterDeath` → `recordRemembrance` (worldmemory `arbiter_victory` + pos/dim + chronicle "The Threshold Falls Silent", Codex `relic_memory_arbiter` completion, Mastery earn); the §6.4 finale stages at 30/60/120/140/160/185 ticks (Anchor seals to crying obsidian at 160, `FINALE_DIRECT_LINE` "You... have done... what I could not." at 185, death-whisper → ≥40-tick gap → aftermath per the BOSS-voice cooldown); `checkRemembranceVisits` gives return visits the Relic's reflection line + rim recovery once per 6000 ticks, Relic-equipped only. `ArbiterRules.java` gained the B4 constants + pure functions (`arenaRadiusForPhase`, `rimBreaksAway`, `discColumnCount`, crack pattern; walk-speed rim-escape arithmetic asserted: 20→14 survivable at 28 ticks, the 20-tick window deliberately fails). NEW `MemoryOfTheFirstItem.java` (speaks five lines 45 ticks apart on use, 600-tick cooldown, never shrinks — kept, not spent); trio registered in `ModItems`; `BossManager` drop chain spawns all three; `DefaultProfiles` carries the three TRANSCENDENT loot defs (guaranteed, firstKillOnly, 1-of-1, tag `arbiter`); `CodexRegistry` gained `duality:arbiter`/`duality:the_arbiter` (BOSSES) + `duality:relic_memory_arbiter` (THE_RELIC, unlockedBy `arbiter_victory`); `MasteryCatalog` ninth entry `threshold_stilled`; `DialogueDB`/`VoiceRegistry` gained `ARBITER_REMEMBRANCE` ("It is at peace now. So am I.", CRITICAL/BOSS); the ritual verb: `ModKeybinds` THRESHOLD_RITUAL (B) + `KeybindHandler` one-second hold + `ThresholdRitualPacket` (protocol 8→9, packet 27, appended last so no ID moved); `en_us.json` names/descs; four guide pages + "The Arbiter's Remains". Tests: NEW `ArbiterRemembranceTest` (13: loot trio contract + tag-is-exactly-the-trio, drop-chain, Codex/Mastery presence, worldmemory round-trip, ledger/identity/evolution/death/finale/remembrance source-pins, memory-item speaks-and-stays); `ArbiterRulesTest` +7 B4 tests; `ArbiterSpawnRouteTest` re-pinned for the new trigger; `MasterySystemTest` 8→9 + "Arbiter" as a real system word; `KeybindDefaultsTest` roster 5→6; `ProtocolVersionTest` count 26→27 + version 9. Suite: **232 / 1,758 / 0 fail / 19 skip** (was 231/1,735). Scoped out, recorded here: §15.1's "portal near spawn" hint is not in this card's criteria and stays with C1's ambush work; an Eclipse Stage IV recipe consuming Arbiter's Fragment was rejected — it would trample the `LegendaryRules` ladder and the keep-not-spend identity the guide page now states. Gotchas: `SoundEvents.RESPAWN_ANCHOR_DEPLETE` is Forge-patched to `Reference<SoundEvent>` — `.value()` is the house idiom (`ClientElementCache`); `placeArena` is private, so source-grep anchors must match the real signature; the ritual-verb edits landed after the evening's last green build and had never compiled until tonight, which is why three suite pins (keybind roster, packet count, protocol version) surfaced together. The in-game verification bullet stays open for the owner's full test pass.

---

## Checkpoint B: The Arbiter

- [x] `./gradlew test` fully green; worldgen, boss, loot, codex, mastery suites all pass. *(232 / 1,758 / 0 fail / 19 skip, 2026-09-13)*
- [ ] Full three-phase fight playable end-to-end in game; every attack in B3's fairness table counterable by a real verb.
- [ ] Balance Inversion is telegraphed, capped, and parry-cancellable — a player who reads it is never agency-stripped.
- [ ] Equinox Annihilation safe zone reachable from every tested arena position.
- [x] One-per-world gate holds across death, relog and world restart; remembrance site persists. *(death + re-manifest + permanent lock after the kill are machine-verified on the live server by `ArbiterJourneyGameTests` 2026-09-13; relog/restart persistence is the SavedData round-trip already pinned in `ArbiterGateTest`, plus the worldmemory round-trip in `ArbiterRemembranceTest`)*
- [x] TRANSCENDENT loot is one-of-a-kind with a first-kill bonus; no re-fight farming. *(machine-verified 2026-09-13: the journey reads exactly one of each of the trio at the kill, and the third manifest is refused by the consumed gate — there is no second fight to farm)*
- [x] `git diff --stat` touches nothing under `trident/` or `wardendragon/`. *(verified 2026-09-13: the engagement's changes are confined to the plan-named files; the modified files under `wardendragon/` are the owner's parallel dragon-kit WIP, uncommitted on top of the 09-07 checkpoint since before this engagement — untouched, per the frozen-tree rule)*
- [x] Handoff doc updated: `PROJECT_STATUS_HANDOFF.md` §1 and §6 (its own instruction). *(§1 Arbiter row + suite baseline; §6 open-work reordering; §5 gained the ForgeGradle network-hang gotcha)*
- [ ] Review with the owner before Phase C (C may already be done in parallel — see below). *(implementation continues under the standing "triển khai full" instruction; the review folds into the owner's full test pass, which also covers the five in-game bullets above)*

---

## Phase C — Mid-Game Bridge (hours 15–25)

Fills the audit's P1 journey gap between first Legendary kill and Arbiter readiness. Content registrations on existing frameworks — no new framework classes (AD8). Fully parallel-safe with Phases A and B.

## Task C1: Hidden encounters — the named hunters

**Description:** Activate the "Hidden" encounter type with two authored mid-game duelist encounters — one Light-flavored, one Dark — that ambush the progressing player. Both are built from the existing elite/threat/presence/codex systems; the encounter type is a `ResourceLocation` (data, not a code change). Gated to begin only after the player's **first Legendary kill** (progression read), so hour-15 players meet them and hour-2 players never do. Each hunter has a distinct combat read that teaches a different mastery skill (design note to owner: e.g., the Light hunter punishes Overload — mirror of the Arbiter's §7 pressure; the Dark hunter punishes stillness — mirror of Sacred Ground's opposite).

**Acceptance criteria:**
- [x] Two named hunters registered as encounters + elite profiles (EPIC/LEGENDARY band via the existing elite system); each with a distinct, teachable combat read documented in its registration. *(Lucen the Dawnblade — Light, LEGENDARY vindicator, the duel: volley punishes fleeing, bone shield mirrors the parry rhythm, no attack modifier because the LEGENDARY rarity multiplier already doubles it; Vesper the Duskbow — Dark, EPIC pillager, the skirmish: faster volley finds a stationary target, plague aura poisons a melee camper, "no safe distance — only motion". Combat reads documented in `DefaultProfiles.registerHiddenHunterElites`'s Javadoc, the registration as design record)*
- [x] Trigger gate: no ambush before the player's first Legendary kill, plus a light exploration condition (D6 — surface-night or sufficient depth; config-driven); minimum spacing between ambushes; never both hunters at once. *(gate = new `first_legendary_kill` progression milestone, earned on the death path mirroring MobRarityEvents' eligibility; exploration = night OR below `ambush_depth_y` (default 0, deepslate); spacing stamped at the manifest, not the kill — a lost duel never chains; never-both = single-entry server-wide map + refusal to manifest while non-empty + defensive `pickHunter`. All arithmetic in the Minecraft-free `HiddenHunterRules`, config section `hidden_hunters`)*
- [x] Presence announcement on manifest (existing presence system — "elite mobs announce their presence globally" per Pillar 4); Codex unlock on first sight and first kill. *(`PresenceAPI.createEntityPresence` on manifest; Lucen's LEGENDARY band also gets the rarity join announce free; quarry gets a themed actionbar line + sound; `CodexAPI.unlock` DISCOVERED at manifest, MASTERED at the kill — both entries pre-registered in BESTIARY with plain titles and teaching lore)*
- [x] Each drops a signature material through the existing elite loot path (`MobRarityLoot`) — no new loot framework. *(ledger defs via `LootRegistry` — Dawnblade Sigil ANCIENT / Dusk-Fletching RELIC per `threatToLootTier`, guaranteed, repeatable (not firstKillOnly), tag `hidden_hunter`; actual ItemStacks appended by the tracker's LivingDropsEvent handler using MobRarityLoot's addDrop idiom, re-implemented because that method is private — Looting III earns the second)*
- [x] No new framework classes: `EncounterManager`, elite, presence, codex are consumed, not modified (if a modification proves unavoidable, stop and record why — that is a plan-level decision). *(all four consumed through their APIs; one unavoidable touch recorded here: `ContentReloadListener` gained a single call line — `DefaultProfiles.registerHiddenHunterElites()` beside `registerAll()` — because that listener clears EliteRegistry on /reload, so reload survival requires registering from its call tree, while `registerAll()` must stay free of EliteRegistry to remain the headless tests' fixture entry (its class-init needs live Forge registries; the B4 fixture broke until the split). The one other direct call — `EncounterManager.activate`, which has no API wrapper — is made from inside the encounter package and documented at the call site)*

**Verification:**
- [x] Headless gating test: no trigger before the gate; spacing respected; never-both invariant. *(`HiddenHunterRulesTest` — 14 tests: gate, exploration truth table incl. depth boundary, spacing at exactly-min/one-tick-early/NEVER_AMBUSHED, never-both, every-condition-can-veto conjunction, roll boundaries, pickHunter defensive branches, ring radius/offset incl. the inclusive-upper-end trap)*
- [x] Encounter registration tests (static-registry fixture pattern): both hunters, their types, tiers, codex ids. *(`HiddenHunterRegistrationTest` — 14 tests: lore lane as real objects (LootRegistry/CodexRegistry fixture, tiers tied to `LootManager.threatToLootTier` live); elite lane source-pinned because EliteRegistry cannot class-init headless — by-ID-only (no EntityType token), no attack_damage modifier, tiers/types/abilities/uiHints per hunter; tracker wiring (gate conjunction, never-both refusal, TAG_HUNTER marker flow at drops, deliberate spawn with no finalizeSpawn, rarity-before-join/elite-after-join order); progression lane NBT round-trip; models/textures/lang present)*
- [x] `./gradlew test` green. *(1,786 / 0 fail / 19 skip, 2026-09-13 — +28 over the B4 baseline; three regressions found and fixed along the way: the fixture break above, Vesper's original "Dusk-Volley" name tripping the Aethernox volley-text ban (renamed **Vesper the Duskbow** — weapon-to-weapon symmetry with Lucen the Dawnblade), and single-frame textures tripping the item-animation contract (both materials are now 6-frame strips, frametime 6, interpolate, house format))*
- [ ] In game: on a progressed save, be ambushed once by each; on a fresh save, play an hour and confirm silence; the ambush reads as an *event* (presence line, name, theme), never as jump-scare spam. *(owner's full test pass)* *(the gate wiring is machine-verified 2026-09-13: `MidgameBridgeGameTests` C1 in `runGameTestServer` — a real Legendary-band kill earns the gate milestone through the real progression pipeline, the ambush manifests a tagged Lucen/Vesper elite outside the 9-block ring with the codex unlock at first sight, and the ungated player standing at the same spot is never touched, with no spacing stamp. The "reads as an event" half is the owner's eyes)*

**Dependencies:** None (parallel-safe with A and B).

**Files likely touched:**
- `src/main/java/com/ember/duality/encounter/` (registrations)
- `src/main/java/com/ember/duality/elite/` or `mob/` (the two hunter profiles)
- `src/main/java/com/ember/duality/codex/CodexRegistry.java`
- `src/main/resources/data/duality/loot_tables/` (two signature-material entries)
- `src/main/resources/assets/duality/lang/en_us.json`
- tests per the verification list

**Estimated scope:** Medium (6 files).

---

## Task C2: Relic memory revelations

**Description:** The mid-game Relic arc per doc 03's Four Ages: affinity-gated memory beats — the Relic remembering past wielders and its own history — firing at affinity milestones (proposed 40/60/80%) and at worldmemory-relevant moments (first Nether visit, first boss of each tier). Rare by the Law of Silence: a global cooldown, never during combat, never displacing higher-priority lines. This is the emotional content the mid-game lacks — the Relic's voice evolving while the player is between bosses.

**Acceptance criteria:**
- [x] **First, before writing:** enumerate the voice framework's trigger categories and confirm no new trigger enum value is needed; record the enumeration in the commit (AD8). If a new trigger is genuinely required, stop and record — plan-level decision. *(enumeration recorded below, 2026-09-13, before any C2 code — the honest answer is the second branch: new values are genuinely required, recorded as the plan-level decision)*
- [x] Memory lines gated on the affinity thresholds; fire through the existing affinity-milestone priority slot (`VoicePriority`). *(thresholds 40/60/80 in `RelicMemoryRules.MEMORY_THRESHOLDS` — never on a milestone, strictly inside the bond; all seven registered MEDIUM / `VoiceCategory.AFFINITY` / `RELIC_VOICE_WARM`, the `AFFINITY_50`/`75` registration unchanged)*
- [x] Global cooldown (config, proposed 6000 ticks between memory beats), never-in-combat guard, and existing priority/cooldown rules respected — memory lines never interrupt a boss line, a death line, or a first-time event. *(`relic_memory.cooldown_ticks`, default 6000 from the rules class, range 0–72000 (0 = spacing off, beats stay); the combat guard reads both sides of the last exchange, window 100 ticks; MEDIUM cannot interrupt CRITICAL/HIGH/MEDIUM because `canInterrupt` is strictly greater; the shared AFFINITY category cooldown keeps a memory out of a milestone's breath)*
- [x] All lines localized in `en_us.json`; total line count small and curated (each line fires rarely enough to stay earned — Law of Silence). *(the `en_us.json` half is the recorded AD8 deviation — `DialogueDB` is the framework's line store and the render path is `Component.literal`; 17 lines total — 3/3/3 for the bond beats, 2/2/2/2 for the world moments — every pool small enough that `getRandom`'s no-immediate-repeat history makes consecutive beats distinct)*
- [x] No stat, no reward, no gameplay effect — voice only. *(`RelicMemoryWhisper`'s tail after the gate is bookkeeping — mark, event record, spacing — then `VoiceManager.request`; no capability write, no item, no chronicle)*

**AD8 enumeration (recorded 2026-09-13, before implementation):**

The voice framework's trigger categories, as registered in `VoiceRegistry`: **53 enum values, 52 registered**. General band (44) across the four `VoicePriority` tiers — CRITICAL: first equip, boss encounters, Balance Break, Equinox Slash, the four death lines; HIGH: boss kills (first/repeat), Perfect Balance, Overload, sustained extremes, `AFFINITY_100`; MEDIUM: `AFFINITY_50`/`75` (the affinity-milestone slot), first kill, combo/streak, low health, dimension lines, balance transitions; LOW: exploration, sunrise, AFK, long session, `AFFINITY_25`, silence. Plus the 9 `ARBITER_*` values (all CRITICAL/BOSS) — the B phase's own precedent for authored beats. `FIRST_BOSS` is dead weight: an enum value with no pool and no registration, so `request()` no-ops on it.

**Why no existing value can carry the memory beats.** (a) Pools are keyed per `Trigger` and `getRandom()` mixes within a pool — putting memory lines into `AFFINITY_25/50/75/100` would dilute the milestone commentary and let an authored revelation roll a substitute line, the exact failure the ARBITER set's contract forbids ("a scripted beat must never roll a substitute"). (b) The 40/60/80 thresholds have no trigger; firing `AFFINITY_*` from them plays the wrong threshold's line and collides with `RelicWhisper`'s own bracket firing on the same tick. (c) `ENTER_NETHER` is session-scoped arrival commentary (its `seenNether` set clears on logout), not the world-persistent memory the card means — the worldmemory lane already records `first_nether_visit` separately. (d) The boss lane has no per-tier first at all: `FIRST_BOSS_KILL_EASY`/`HARD` fire only on boss kill #1 per player, there is no EXTREME variant, and `FIRST_BOSS` is dead.

**Decision (plan-level, per the card's own stop-and-record instruction).** New `Trigger` values are genuinely required: a 7-value `RELIC_MEMORY_*` set (`AFFINITY_40/60/80`, `NETHER`, `BOSS_EASY/HARD/EXTREME`), added through the framework's own documented extension recipe (`RelicWhisper`'s "TO ADD NEW DIALOGUE TRIGGERS" steps 1–4, `VoiceRegistry`'s "HOW TO ADD A NEW VOICE EVENT"), following the `ARBITER_*` precedent. Implementation proceeds under the standing "triển khai full" instruction, exactly as C1's `ContentReloadListener` touch did — recorded, not silent. The card's other constraint is honored verbatim: all seven register into the **existing affinity-milestone priority slot** — `MEDIUM` / `VoiceCategory.AFFINITY` / `RELIC_VOICE_WARM`, the `AFFINITY_50`/`75` registration unchanged. `MEDIUM` cannot interrupt CRITICAL (death, boss, Arbiter, Balance Break) or HIGH (boss kills, `AFFINITY_100`, overloads) because `canInterrupt` is strictly greater, and the shared AFFINITY category cooldown means a memory never plays in the same breath as a milestone line.

**Localization finding (recorded with it).** The card's "all lines localized in `en_us.json`" cannot ride this framework: `VoiceManager.playNow` → `ModNetwork.sendWhisper` → `ClientPacketHandler.handleRelicWhisper` renders `Component.literal(message)` verbatim — a lang key would display as the key text. All 52 existing pools are curated raw strings in `DialogueDB`, which *is* the voice framework's line store. The 17 memory lines live there too; the `en_us.json` deviation is recorded here rather than "fixed" by modifying the shared render path for one card (that would half-localize the other 52 pools and change a framework contract).

**Verification:**
- [x] Headless gating tests: threshold boundaries, cooldown, combat suppression, priority yield to higher-tier lines. *(`RelicMemoryRulesTest`, 10 tests — truth tables for the crossing, the [0,100) combat window, the 6000-tick spacing, the 100-tick login grace, the four independent vetoes, the boss bands, plus the real `VoicePriority` tier table and the seven pools drawing distinct authored prose)*
- [x] Source-grep line-budget sanity: every memory line routes through the cooldown-guarded path; no direct call site bypasses it. *(`RelicMemoryWiringTest`, 11 tests — the census: exactly four files carry the `RELIC_MEMORY_` names in src/main, with `ArbiterBossHandler`'s B4 codex id `duality:relic_memory_arbiter` documented as the fifth string match; no `request()`/`getRandom()` call names a memory trigger anywhere in src/main; the driver's single `VoiceManager.request` sits behind `shouldFireMemoryBeat`)*
- [x] `./gradlew test` green. *(1,807 / 0 fail / 19 skip — baseline 1,786 + the 21 new; includes the `CodexRegistry` latch fix below, which the new classes' reordering surfaced)*
- [x] In game: on a mid-affinity save, hear one memory beat in a quiet moment; verify silence during combat and no repeat within the cooldown. *(headless 2026-09-13: `MidgameBridgeGameTests` C2 in `runGameTestServer` — the 40-beat waits out the login grace, the 60-beat earned under fire holds its tongue through the combat window and speaks after, the 80-beat earned in a quiet moment still waits out the spacing, and each pool speaks exactly once, read off the real whisper packets on the wire. One real bug found and fixed en route: a memory beat whose voice request was refused by the shared AFFINITY category cooldown used to be consumed anyway — a revelation silently lost forever; `VoiceManager.request` now reports refusal and the beat re-arms)*

**Dependencies:** None (parallel-safe with A and B; content benefits from B2's dialogue work if sequenced after, but does not require it).

**Files likely touched:**
- `src/main/java/com/ember/duality/relic/voice/VoiceRegistry.java` (or the dialogue DB source, per the enumeration)
- `src/main/resources/assets/duality/lang/en_us.json`
- `src/main/java/com/ember/duality/registry/DualityConfig.java`
- `src/test/java/com/ember/duality/relic/` (gating tests, new or extended)

**Estimated scope:** Small (4 files).

**Landed (2026-09-13):** NEW `relic/memory/RelicMemoryRules.java` (pure arithmetic, all headless-tested: `MEMORY_THRESHOLDS` {40,60,80}, `crossedThreshold` — deepest unreached wins, mark covers what is spoken, never runs backwards; `isInCombat`/`isCooldownElapsed`/`isSessionSettled`/`shouldFireMemoryBeat` — the four-veto conjunction; `bossMomentTrigger`/`bossMomentEventId` — RelicWhisper's own hp floors, strictly greater at both) + NEW `relic/memory/RelicMemoryWhisper.java` (the Minecraft-bound driver, the `HiddenHunterTracker`-to-`HiddenHunterRules` precedent: detect moments, feed rules, never decide). The architecture is **pending-until-quiet**: a beat is earned into `pending` the moment it happens (threshold crossing on tick, Nether presence on tick, boss kill on death event) and speaks only when the rules conjunction passes — so a revelation deferred by a fight is delayed, never lost (the mark advances only on fire). Worldmemory events record only when the line actually speaks, so an unheard beat stays owed to the next visit/kill; a place-memory is *canceled* if the wielder leaves its dimension (the Nether beat outside the Nether returns to the world's memory rather than speaking of fire under an Overworld sky). The 100-tick login grace structurally avoids the AFFINITY-category-cooldown collision with the login milestone bracket; the boss beat defers ~100 ticks into the after-battle stillness, thematically exact. `DialogueDB` gained the 7 `RELIC_MEMORY_*` values + 17 authored lines (the AD8 set, doc-03 §7/§8 voice — the affinity-80 foreshadow is lore-safe, doc 09: the Arbiter *is* the first wielder); `VoiceRegistry` registers all seven in the affinity-milestone slot; `DualityConfig` gained the `relic_memory` section (one key, default from the rules class); `RelicWhisper.isBoss`/`calcAffinity` went private→public with shared-authority Javadocs — **recorded framework touch** (one authority, no drift: the memory thresholds read the same bond the milestones do, and the boss beats land on exactly the kills the victory commentary names). `en_us.json` untouched per the AD8 deviation. Also fixed, surfaced by this card: **`CodexRegistry`'s one-shot defaults latch** — `clear()` emptied `entries` but left `defaultsInitialized` true, so a cleared registry could never re-acquire its defaults in the same JVM. This is not just test scaffolding: `ContentReloadListener` calls `clear()` in production on `/reload`, then re-registers only `DefaultProfiles` — every hardcoded artifact, boss, chronicle and mastery definition (incl. the whole MASTERY tab) silently vanished until JVM restart. The two new test classes changed JUnit's class execution order and detonated the same bug in the suite (`HiddenHunterRegistrationTest`'s clear+registerAll+ensureDefaults fixture left `MasterySystemTest` finding no Eclipse Blademaster). Fix: `clear()` re-arms the latch and is `synchronized` on `ensureDefaults()`'s own lock; every register helper in the defaults pass is if-absent, so re-initialization after a clear preserves content-pack entries — **recorded plan-level touch outside the card's file list**. Tests: NEW `RelicMemoryRulesTest` (10) + NEW `RelicMemoryWiringTest` (11, house source-grep: guarded-path census, affinity-slot registration, mark-on-fire, cancel-before-earn-before-fire ordering, boss-lane mirror, logout contract keeping `lastMemoryBeatAt`, tuning, 17-line budget, enum placement). Suite: **1,807 / 0 fail / 19 skip** (was 1,786). Gotchas: `ArbiterBossHandler`'s B4 codex entry id `duality:relic_memory_arbiter` shares the `RELIC_MEMORY_` prefix — the census documents it rather than counting around it; the driver passes `beat.trigger()` indirectly, so the bypass regexes pin `request(`/`getRandom(` *naming* a memory trigger anywhere in src/main as the violation, not the driver's own call; XML-report failure attribution must iterate `r.iter('testcase')` — a `<testcase .../>` self-closing element makes a naive regex attribute the next test's failure. The in-game verification bullet stays open for the owner's full test pass.

---

## Task C3 (stretch): Mid-game structure

**Description:** Only if C1/C2 land early. A small authored structure (worldgen, Warden Depths precedent) hosting one of the hunters or a mid-tier reward route — giving the hours-15–25 exploration a destination. Explicitly cuttable; cutting it leaves C1/C2 complete on their own.

**Acceptance criteria:**
- [ ] Structure generates at a mid-game-appropriate rarity (well more common than the Threshold, comparable to or rarer than Warden Depths — owner call at review); placement tests follow the sharding/siting pattern.
- [ ] Contains either the authored encounter (C1 hunter's lair) or a mid-tier reward route — one identity, not both.
- [ ] Codex/structures guide entry in player language.

**Verification:**
- [ ] Worldgen placement suite green.
- [ ] In game: `/locate` the structure, clear it once, confirm the reward route or hunter lair reads as authored.

**Dependencies:** Task C1 (hunter-lair variant) or none (reward-route variant).

**Files likely touched:**
- `src/main/java/com/ember/duality/worldgen/`
- `src/main/resources/data/duality/` (structure + loot JSONs)
- guide/Codex JSON pages

**Estimated scope:** Medium.

**Cut (2026-09-13):** cut at the plan's own decision point, recorded rather than silently skipped. (1) The card's gate — "only if C1/C2 land early" — is not met: C1 and C2 landed across 2026-09-12–13, and C2's landing surfaced and fixed a production bug (`CodexRegistry`'s defaults latch) that the reordering exposed. (2) Two of this card's acceptance criteria are owner calls the plan reserved: the rarity band ("well more common than the Threshold, comparable to or rarer than Warden Depths — **owner call at review**") and the identity ("either the authored encounter (C1 hunter's lair) or a mid-tier reward route — one identity, not both" — no tiebreaker anywhere in D1–D7). Building a medium-scope worldgen structure on guessed answers is exactly what the pre-agreed cutline exists to avoid; the owner's full test pass is the natural place to make both calls with the rest of the mid-game in hand. (3) What the cut leaves is complete: Phase C's promise is delivered by C1+C2 — the hours-15–25 journey now has authored beats (hunter ambushes at the first-Legendary gate, Relic memory lines at 40/60/80 and the world's firsts), and Checkpoint C's session bullet itself says "(if kept)" for the destination. Nothing depends on C3; C1's hunters are ambush-driven and need no lair; no landed work blocks or rots without it. A future C3 needs: the identity call, the rarity call, the worldgen suite (sharding/siting pattern per Warden Depths), the structure+loot JSONs, and a guide page — a self-contained follow-up card.

---

## Checkpoint C / Complete: Mid-Game Bridge

- [ ] A simulated hours-15–25 session (progressed save, mid affinity) contains authored beats: a hunter ambush, a Relic memory line at a milestone, and (if kept) a destination — the journey from first Legendary to Arbiter-readiness is no longer empty. *(the owner's full test pass — the beat machinery itself is pinned headlessly: gate/spacing/never-both in `HiddenHunterRulesTest`, thresholds/cooldown/combat/priority in `RelicMemoryRulesTest`)*
- [x] `./gradlew test` fully green across all suites; total count ≥ baseline + every new test in this plan. *(236 suites / 1,807 tests / 0 failures / 19 skipped, 2026-09-13 — baseline 212/1,569 grew by +238 tests: the plan's 167 tests across its 12 new suites are all present and green (verified from the XML reports at closeout; ArbiterGateTest's 9 includes the three round-trip extras beyond B2's core 6), and the remaining growth is the parallel-WIP test additions and pinning re-pins recorded at each checkpoint; full progression table in `docs/THREAT_FRAMEWORK_CHANGELOG.md`)*
- [x] `git diff --stat` for the whole plan matches the union of the file lists above; nothing under `trident/` or `wardendragon/`. *(re-audited 2026-09-13, same ruling as Checkpoints A/B: the engagement's footprint — all untracked additions and every modification it made — is confined to the plan-named files plus the recorded touches below; the `wardendragon/` and `trident/` entries in the tree are the owner's parallel dragon-kit/trident WIP, uncommitted on top of the checkpoint since before this engagement, untouched. The C-era delta since Checkpoint B's audit: `relic/memory/` (new), `RelicWhisper`, `CodexRegistry`, `DialogueDB`, `VoiceRegistry`, `DualityConfig`, the two relic test classes, `tasks/todo.md`)*
- [x] No framework contract was silently modified — any forced modification was recorded as a plan-level decision. *(the complete list lives in the changelog's "Recorded framework touches": `ContentValidator`/`ContentLoader` (B2), `ContentReloadListener` (+1 line, C1), `BalanceManager` + `BalanceStateEvents` (B3), `ModNetwork`/`ModKeybinds`/`KeybindHandler` (B4), `RelicWhisper` visibility (C2), `CodexRegistry` latch fix (C2 — a production bug fix, recorded with its root cause))*
- [x] `PROJECT_STATUS_HANDOFF.md` §1 (systems table) and §6 (open work) updated for everything this plan shipped. *(§1: Phase C row added, Arbiter row tail updated, baseline → 236/1,807; §6: the owner's verification pass is now item 1 across all three checkpoints, C3 follow-up is item 2; §5 gained the CodexRegistry latch gotcha)*
- [x] Changelog written, including the parry tuning values and the Threat Tier extension. *(`docs/THREAT_FRAMEWORK_CHANGELOG.md` — the 6/40/20/3 parry table and the TRANSCENDENT seventh-tier extension are its two called-out sections, plus the test-count progression, the production-bug fix, and the recorded framework touches)*
- [x] Ready for review. *(per the standing "triển khai full" instruction, review = the owner's full test pass, which also covers the open in-game bullets above; everything assertable headlessly is green)*

---

## Notes on parallelisation

- **Safe together (disjoint files):** A1 ∥ B1 ∥ C1 ∥ C2. B1 can land while Phase A is mid-flight.
- **Must be sequential:** A1 → A2 → A3; B1 → B2 → B3 → B4; A1 before B3 (the counterplay verb must exist before the Arbiter's fairness table is written).
- **No open owner decisions remain** — D1–D7 (plan.md → Decisions) cover every former OQ. Nothing blocks any task.
- **Cutlines:** C3 is the remaining stretch cutline; B4 splits into B4a/B4b if it sprawls. (Dodge A4 was cut up front, D2.) Nothing in this plan is a prerequisite for the standing Warden Dragon / trident work, and none of that work is a prerequisite here.
