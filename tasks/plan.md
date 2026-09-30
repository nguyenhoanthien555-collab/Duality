# Implementation Plan: Active Defense, The Arbiter, and the Mid-Game Bridge

**Status:** PLAN — awaiting final approval. Owner decisions D1–D7 folded in (2026-09-12). No product code has been modified.
**Branch:** `checkpoint/elemental-monster-phase`
**Scope:** Forge 1.20.1-47.4.22, Java only, existing architecture. No new frameworks, no Mixins, no files under `trident/` or `wardendragon/`.
**Supersedes:** the previous plan in this file (mob skill lockout / alignment model / death protection / alignment UI / loot economy / tier contracts — all six phases complete, shipped in commits `544d89a` + `dad33af`, 166 suites / 1259 tests green at the time; current baseline is 212 suites / 1,569 tests / 0 failures / 19 skipped).

---

## Overview

The strategic question this plan answers: *what features, systems, combat mechanics, or weapons should Duality add next?*

The answer, grounded in the 2026-09-12 handoff, the Design Bible's own audit (`ACTION_ITEMS.md`), and a code audit of every relevant package:

**Duality does not need new systems. It needs mechanics and content that use the systems it already has.**

Three findings drive everything below:

1. **The mod has an active-defense framework with zero gameplay.** `CombatFeelAPI.triggerPerfectParry` (`combatfeel/CombatFeelAPI.java:123`) and its dodge twin (`:113`) have full client support — events, renderers (`client/combatfeel/PerfectParryRenderer.java`), sounds (`client/DefaultProfiles.java:169` `combat.parry`) and profiles (`:313` `feel.parry.default`) — and **no gameplay caller anywhere**. The mod consequently violates its own Bible: §12.1 *"Every boss attack should be dodgeable, blockable, or otherwise counterable through skill"* and non-negotiable rule #4. There is no counterplay verb.

2. **The designed climax boss is unbuilt and blocked by one document contradiction.** `BossProfile`'s own javadoc cites `09_THE_ARBITER.md §11` — *"Future bosses are added by registering a BossProfile. No framework code changes."* `LootTier.TRANSCENDENT(5)` already exists and already says *"The Arbiter drops TRANSCENDENT-tier."* The only blocker is the P0 audit item — the six-vs-seven Threat Tier contradiction — and `04_THREAT_FRAMEWORK.md` itself prescribes the resolution: a formal revision extending the hierarchy.

3. **The player journey has a designed beginning and end and an empty middle.** The audit's P1: hours 15–25 (first Legendary kill → Arbiter readiness) have no authored content. The encounter framework types encounters by `ResourceLocation` (data, not a closed enum) and the voice framework already reserves a priority slot for affinity milestones — the bridge needs content, not framework.

The plan is three phases in strict dependency order:

| Phase | What | Why this order |
|---|---|---|
| **A — Active Defense** | Perfect Parry: wire the CombatFeel framework into real gameplay; Balance weapon line gains its missing active identity | The Arbiter's fairness contract ("every attack counterable") needs the counterplay verb to exist first |
| **B — The Arbiter** | Resolve the Transcendent tier; build the designed endgame boss on the existing framework | The destination the whole mod builds toward (doc 09: *"It is not an optional superboss. It is the destination."*) |
| **C — Mid-Game Bridge** | Hidden encounters (named hunters) + Relic memory revelations (+ stretch structure) | Fills the hours 15–25 gap; independent of A and B |

### What this plan deliberately does NOT build

This is a contract, not a suggestion list — each exclusion has a recorded reason:

| Excluded | Reason |
|---|---|
| **New weapons of existing archetypes** (more swords/bows) | The roster is 11 alignment swords + Aethernox Bow + 9 tridents, and the tier rework just consolidated it. A new sword is a stronger-spelling of an existing one — "different, not stronger" (`14_FUTURE_RELICS.md`). The weapon-shaped gap is *active defense*, which is Phase A, not a new item. |
| **A second Relic** (Arbiter's Will / Voidheart) | Gated on voice assets (P0 audit item: zero exist) and data-driven dialogue (P1). The Chaos Engine / Verdant Seed gauge concepts are flagged by the audit as Balance-philosophy violations. The Arbiter fight itself is the natural narrative door; revisit after Phase B. |
| **New systems** (multiplayer architecture, content pipeline) | Real audit gaps, but production-readiness work, not gameplay. Separate sprint. |
| **Warden Dragon FPS rescue, trident visual confirmation, element P3 deferrals** | Standing open work in `tasks/warden-dragon-todo.md` and handoff §6 — continues on its own track. This plan does not touch those packages. |

---

## Architecture Decisions

**AD1 — Parry hangs off `ShieldBlockEvent`, not a new input.**
`VoidforgedAegisEvents.onShieldBlock` (`item/VoidforgedAegisEvents.java:87`) already proves the hook: the vanilla shield-raise is the verb, the event is the trigger. No new keybind, no client prediction, no new packet for A1–A3. A parry is a *timed* block — the skill is *when* you raise, not *what* you press.

**AD2 — Shield-raise time is tracked per player in a static server-side map, cleaned on logout.**
`LivingEntityUseItemEvent.Start` records the raise tick per UUID; `PlayerLoggedOutEvent` removes it — the exact lifecycle pattern `AlignmentManager`'s four caches already follow. Parry window = `hitTick − raiseTick ≤ parryWindowTicks`. A per-player parry cooldown (config) closes the shield-flicker cheese loop; no cooldown means raise/lower spam is a free parry every hit, which is button mashing (rule #2).

**AD3 — The CombatFeel API is called verbatim; client work is free.**
`CombatFeelAPI.triggerPerfectParry(player, ctx)` already exists, and `PerfectParryRenderer`, the `combat.parry` sound and the `feel.parry.default` profile are already registered. The task is a server-side caller, not a client feature. One authority: the window is detected in exactly one class; weapon passives and gauge coupling subscribe to the resulting event, never re-detect the window.

**AD4 — `ThreatTier.TRANSCENDENT` is added without a `MobRarity`.**
`ThreatTier` currently maps every tier to a `MobRarity` (spawn data). Transcendent is not a spawn tier — it is reserved for exactly one summoned entity. `MobRarity` stays spawn-only; `ThreatTier` gains a constructor overload (or null-safe accessor) with no rarity mapping. The six existing values, their names and their ordinals are untouched — and whether `ThreatTier` is serialized by ordinal anywhere is audited **before** B1 lands, not after.

**AD5 — The Arbiter is a registered `BossProfile` + handler, per the framework's own contract.**
No boss-framework edits. `ArbiterBossHandler` joins `WardenBossHandler` / `WitherBossHandler` / `DragonBossHandler`. The spawn route is decided (D3/D4): the player *manifests* the fight — a summoned Threshold arena materializes around the manifest point, one-per-world via the `CallOfGodSavedData` gate precedent, never a natural spawn. The Arbiter itself is a custom GeckoLib entity (warden-dragon precedent); B2 lands with a proxy first so fight logic is testable before the art exists.

**AD6 — Fight numbers live in a Minecraft-free `ArbiterRules` class.**
The `LegendaryRules` / `GodslayerRules` / `SoulreaperRules` pattern: constants + arithmetic extracted so tier contracts and fairness rules (telegraph windows, inversion duration, drift multiplier, state-matching multipliers, annihilation reachability) are assertable headlessly. Same for parry: `ParryRules` if the arithmetic earns extraction.

**AD7 — Phase A lands before Phase B, and the inversion is cancellable by parry or state switch.**
The Arbiter's core attack-design rule (every attack counterable) is only honest if the verbs exist. `Balance Inversion` — the audit-flagged agency risk — gets the full counterplay spec: telegraph (distinct sound + gauge indicator), capped duration (config), and *a perfect parry **or a state switch** ends it early* (D7 — both exits: the parry is the skill answer, the state switch is the knowledge answer). Phase A's mechanic becomes the climax's answer. That is the dependency edge made mechanical.

**AD8 — Hidden encounters and memory beats are content registrations, not framework changes.**
`EncounterContext.getEncounterType()` returns a `ResourceLocation` — encounter types are data. The hunters register as encounters + elite profiles + codex entries through existing managers. Memory beats ride the voice framework's existing affinity-milestone priority slot (`relic/voice/VoicePriority.java`). New trigger enum values are avoided unless enumeration proves otherwise (C2's first acceptance criterion).

---

## Current-State Facts (all grep/read-verified 2026-09-12)

**Combat feel.** `CombatFeelAPI` exposes `triggerPerfectParry` (`:123`) and the dodge trigger (`:113`); `CombatFeelEvents.PerfectParryTriggered` / `PerfectDodgeTriggered` (`:79–88`) are posted events; `client/combatfeel/PerfectParryRenderer.java` renders the sequence; `client/DefaultProfiles.java` registers the sound (`:169`) and the feel profile (`:313`). **No gameplay code calls either trigger** — verified by grep across `src/main`.

**Shield precedent.** `VoidforgedAegisEvents.onShieldBlock` subscribes to `ShieldBlockEvent` and feeds Void Ward (`LegendaryRules.java:587` documents the Ward's block-fed lifecycle). `EverguardItem` is a *passive* defensive (Brace stacks on damage taken → armor/toughness/knockback-resistance). Both Balance weapons are defensive in identity and passive in mechanics — the active layer is missing.

**Boss framework.** `BossProfile` is immutable registration data (builder, phases, capabilities, dialogue set, arena type, loot table, `ThreatTier`); `BossRegistry.register(profile)`; three handlers exist (Warden/Wither/Dragon). `BossProfile`'s javadoc: *"Future bosses are added by registering a BossProfile. No framework code changes. No manager modifications. Pure data."*

**Threat tiers.** `threat/ThreatTier.java:17` — six values, `GODLIKE` last, each mapped to a `MobRarity`. `04_THREAT_FRAMEWORK.md:110` — *"exactly six Threat Tiers"* — and `:413` prescribes the extension procedure (formal revision, six identity requirements, "cannot be added simply by defining new stat multipliers"). `LootTier.TRANSCENDENT(5)` and the content-tier vocabulary (`content/ContentValidator.java:65`) already exist.

**The Arbiter design (doc 09) is complete.** Three phases (Awakening / Reckoning / Shattering), Equinox Annihilation (channelled AoE with an Anchor-marked safe zone), Balance Inversion (gauge drift reversal), 1.5× arena drift, Light/Dark attack variants countered by matching player state (§7.2), corruption pressure, the §8.2 adaptive-response table with direct Arbiter lines, the Threshold arena + Anchor, the final moment (the Arbiter speaks directly — the documented exception to Relic-as-sole-narrator), remembrance-site aftermath, TRANSCENDENT remains.

**Encounter & voice.** `EncounterManager` / `EncounterContext` / `EncounterState` exist; encounter type is a `ResourceLocation`. `VoicePriority` reserves "Exploration, discovery, affinity milestones". `CodexRegistry.ensureDefaults()` and `MasteryCatalog` are the curated-content precedents; Mastery rewards are contractually non-power.

**Balance system.** `BalanceManager` implements Perfect Balance zones, Balance Break (`triggerBalanceBreak`, `:277`), Equinox Slash (`executeEquinoxSlash`, `:221`), all config-driven (`DualityConfig.balanceBreakRequiredTicks` etc.). A gauge-coupling hook for parry is a method call, not a subsystem.

**Baselines and constraints.** Full suite: 212 suites / 1,569 tests / 0 failures / 19 skipped. GameTest server: 3 known pre-existing WIP failures — product WIP, do not re-investigate. `runServer`/`runClient` need `-I refmap-init.gradle`. The working tree is deliberately dirty with the trident/warden-dragon work — **never reset/clean/stash; treat untracked files as precious.**

---

## Dependency Graph

```
   Task A1  parry core ──────┬── Task A2  parry × gauge
                              │        │
                              │        └── Task A3  Balance weapon passives

   Task B1  Transcendent tier ──── Task B2  profile + handler + spawn
                                       │
                                       └── Task B3  phase mechanics ←── A1 (parry is a counterplay verb)
                                                │
                                                └── Task B4  arena + remembrance + loot

   Task C1  hidden hunters ──── (C3 stretch structure)
   Task C2  relic memory beats   (independent)
```

- **Parallel-safe:** A1 ∥ B1 ∥ C1 ∥ C2 (disjoint files). A2/A3 after A1.
- **Must be sequential:** B1 → B2 → B3 → B4. A1 before B3.
- **Cutlines:** dodge (A4) was cut by owner decision (D2) — parry is the single active-defense verb; C3 is stretch; B3→B4 has a natural split (fight vs. arena/rewards) if B4 sprawls.

---

## Testing Strategy

Every number and contract in this plan is assertable **headless**, reusing the mod's established patterns:

- **Minecraft-free rules classes** (`ArbiterRules`, parry arithmetic): telegraph windows, inversion duration/cap, 1.5× drift, state-matching multipliers, annihilation safe-zone reachability (walk-speed from every arena ring).
- **Source-grep contract tests** (the `noAlignmentCodeWritesToACuriosSlot` style): `triggerPerfectParry` has exactly one gameplay caller; the parry window is detected in exactly one class; no parry handler lives under `trident/` or `wardendragon/` (the dodge trigger stays dormant, D2).
- **Static-registry fixtures** (the `ArtifactRegistry.clear()` pattern): boss profile registration, phase definitions vs. doc 09 §6, encounter registrations, gating predicates.
- **SavedData round-trips**: the one-per-world Arbiter gate (CallOfGodSavedData precedent).
- **Config-bounds tests**: every new `DualityConfig` value clamped and defaulted.
- **In-game verification** at every checkpoint: RCON (type 3=auth / 2=exec) + SendKeys + F3+T, per the auto-memory notes; screenshots for parry/annihilation VFX; dedicated-server pass for networked paths.

Commands: `./gradlew test` (full), `--tests "com.ember.duality.combatfeel.*"` / `.boss.*` / `.encounter.*` (focused), `./gradlew build -x test` (jar). Baseline must not regress at any checkpoint.

---

## Migration / Compatibility

- **Parry is additive.** New handler + config. Outside the window, `ShieldBlockEvent` behavior is byte-identical; vanilla blocking without Duality shields is unaffected. Void Ward accrual on *normal* blocks is unchanged (A3 adds only on the parry event).
- **`ThreatTier` extension is additive** — six existing values untouched — *contingent on the ordinal-serialization audit in B1's first acceptance criterion.* If `ThreatTier` crosses the wire or NBT by ordinal, the value is appended (it is, by construction, last) and the audit proves it.
- **The Arbiter gate is SavedData**, one-per-world, `CallOfGodSavedData` precedent — existing worlds simply have no gate record until first manifestation.
- **No interaction with the just-landed rework**: alignment engine, loot economy, tier contracts, family identity — none are touched. `DualityConfig` gains keys only (existing `duality-common.toml` files load unchanged).
- **Docs are part of the deliverable**: B1 revises 04/09/ACTION_ITEMS; phases that land update `docs/PROJECT_STATUS_HANDOFF.md` §1/§6 per its own instruction.

---

## Risk Register

| # | Risk | Impact | Likelihood | Prevention |
|---|---|---|---|---|
| R1 | Parry window mistuned — free negate (too wide) or unusable (too tight) | High | Med | Config-driven window/cooldown/stagger; Checkpoint A mandates in-game tuning before Phase B starts. |
| R2 | Shield-flicker cheese (spam raise/lower to parry every hit) | High | High if unguarded | Per-player parry cooldown (AD2) + same-attacker stagger cap; a cheese-hunting playtest item in Checkpoint A. |
| R3 | Parry trivializes existing content (elite melee becomes free) | Med | Med | Reward is negate + *brief* stagger, no damage bonus; Checkpoint A verifies an EPIC elite still feels elite (the same bar the mob-lockout change was held to). |
| R4 | `ThreatTier` ordinal/serialization break on adding TRANSCENDENT | High | Low | B1's first acceptance criterion is the audit; appended-last construction; ThreatTier contract test pins the six existing values. |
| R5 | Arbiter scope explosion (entity + arena + AI + script in one task) | High | Med | B2–B4 staged with cutlines; handler-first; B3/B4 split is pre-agreed. Entity decided (D3): custom GeckoLib, proxy-first. |
| R6 | Balance Inversion violates rule #8 (removes agency) | High | Med | AD7's full counterplay spec: telegraph + capped duration + parry-or-state-switch-ends-it-early (D7); constants pinned headlessly in `ArbiterRules`. |
| R7 | Equinox Annihilation safe zone unreachable from some arena positions | High | Med | Reachability asserted headlessly from every ring at channel start at walk speed (B3 acceptance). |
| R8 | Hunters ambush too early or too often (jump-scare spam) | Med | Med | First-Legendary-kill progression gate + spacing cooldown + never-both (C1 acceptance). |
| R9 | Memory beats break the Law of Silence (dialogue spam) | Med | Med | Global cooldown, never-in-combat guard, priority respects existing framework; C2 line-count sanity test. |
| R10 | Plan collides with the trident/warden-dragon dirty tree | High | Low | Hard contract: no file under `trident/` or `wardendragon/`; never reset/clean/stash; each checkpoint re-checks `git diff --stat`. |
| R11 | Parry passives make the Balance weapon line dominant | Med | Med | Identity split is deliberate (Balance owns active defense) but Checkpoint A includes the dominance check against `ENGINEERING_PRINCIPLES.md` §3; numbers are content, tunable separately. |
| R12 | ~~A4's new keybind/network surface introduces desync or double-fire~~ | — | — | **Resolved 2026-09-12:** A4 cut (D2). No new keybind, packet, or client input anywhere in this plan. |

---

## Decisions (resolved 2026-09-12)

Formerly the Open Questions; every one is now closed. D1–D4 and D7 are owner decisions; D5–D6 are recommendations the owner delegated and this plan adopts (veto either before its task starts and it re-opens).

**D1 — Parry input: shield-only.** The vanilla shield raise is the parry input (AD1). No weapon-parry mode; revisiting it is a post-Checkpoint-A content decision, not part of this plan.

**D2 — No dodge.** A4 is cut. Perfect Parry is the single new active-defense verb; nothing in this plan adds a keybind or packet, and the CombatFeel dodge trigger stays dormant exactly as it is today.

**D3 — The Arbiter is a custom GeckoLib entity.** Warden-dragon art/model precedent. B2 still lands with a proxy first so the fight logic is testable before the art exists.

**D4 — The Threshold is a summoned arena, not a worldgen structure.** The player manifests the fight; the arena materializes around the manifest point, terrain-independent (End-platform-style — it never has to un-place or restore blocks). Consequences: B4 loses its worldgen/placement work, and the remembrance site becomes *the place this player won* rather than a fixed landmark — arguably a stronger memorial.

**D5 — Failure semantics (owner-delegated recommendation): reset + despawn; the arena remains as a scar.** On player death the Arbiter despawns and phases reset; the manifested arena stays in place until re-manifested (never un-place blocks — no terrain-restore risk). The gate is consumed on first kill only; remembrance only on victory. Rationale: no corpse-run pressure (the boss never camps the player's death spot), every attempt starts fresh (rule #8 — agency), and the fight stays re-attemptable without being farmable.

**D6 — Hunter triggers (owner-delegated recommendation): progression gate + light exploration condition.** First ambush only after the player's first Legendary kill, plus a soft exploration condition (surface-night or sufficient depth), both config-driven, with spacing cooldown and never-both-at-once. Rationale: the progression gate answers *when* (hour ~15+); the exploration condition answers *where it feels right* — hunters ambush you in the wild, not mid-craft.

**D7 — Balance Inversion ends early on perfect parry OR state switch.** Both exits: the parry is the skill answer, the state switch is the knowledge answer.

---

*Full task cards — acceptance criteria, verification steps, dependencies, file lists — are in [`tasks/todo.md`](todo.md).*
