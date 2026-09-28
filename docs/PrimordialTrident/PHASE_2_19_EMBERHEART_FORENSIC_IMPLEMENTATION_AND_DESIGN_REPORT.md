# Phase 2.19 — Emberheart Forensic Implementation and Design Report

## 1. Executive Summary

[V] Executable source defines Fire as a 100-tick, intensity-scaled, `REFRESH` affliction whose canonical behavior ignites on initial application and deals periodic `inFire` damage. [D] Emberheart therefore implements one restrained passive, **Kindled Wrath**: each validated melee or outbound projectile hit submits exactly one attributed Fire application at intensity 1 for 100 ticks. [V] It reuses `ElementAPI`, `ElementManager`, `FireBehavior`, and `ReactionManager`; it creates no parallel Fire, reaction, timer, stack, damage, or ignition system.

[T] The full deterministic suite passed: 202 suites, 1,483 tests, 0 failures, 0 errors, 19 skipped. [U] Minecraft runtime verification was explicitly waived and not run. Final verdict: **PASS**.

## 2. Scope

[D] In scope: executable Fire semantics and reaction audit; one minimal Emberheart passive; the smallest proven behavior-interface adaptation; truthful Fire tooltip/lore; focused deterministic tests; this report.

[V] Out of scope and untouched by this phase: Tideborn behavior; Water mechanics; shared item/projectile lifecycle; return/catch logic; networking; models; geometry; animations; renderer; transforms; Warden Dragon/Depths; armor; Codex; relics/artifacts; Blender; Three.js; image generation; Minecraft and GameTest launches.

## 3. Git Safety

[V] The repository began and remains on `checkpoint/elemental-monster-phase`, ahead of its remote, with extensive unrelated tracked and untracked work. The trident source/test trees are themselves untracked from Git's perspective; localization was already dirty. Baseline hashes were therefore recorded for locked files instead of pretending a normal diff could isolate them.

[V] No reset, clean, checkout, restore, stash, commit, or push was used. Existing unrelated changes were not repaired, staged, deleted, or rewritten.

## 4. Previous Ground Truth

[V] Phase 2.17 established Tideborn/Water as the completed reference behavior. [V] Phase 2.18 separated the shared Primordial Trident platform from Aspect behavior and recommended freezing Emberheart's concrete minimum before extending the seam. [D] Phase 2.19 follows that recommendation: Fire is the second real requirement, and only its demonstrated need justifies a narrow adaptation.

## 5. Fire Semantics Audit

### Fire semantics map

| Mechanic | Source | Trigger | Target | Duration | Damage/effect | Authority | Tests |
|---|---|---|---|---|---|---|---|
| Fire identity | `ElementIds.FIRE`, `ElementRegistry` | Registry bootstrap | Element definition | Default 100 ticks | Color `0xFFFF4500`; priority 10; offensive + elemental tags; dark alignment | Registry-owned | [T] registry and Element suites |
| Fire application | `ElementAPI.apply` → `ElementManager.applyElement` | A resolvable request | Living, alive, server-side entity | Requested positive duration; otherwise default 100 | Validates registry, capacity, priority, two-aura rule, cancellable pre-event, mutation, sync, and events | [V] server-only manager gate | [T] API/manager suites; Emberheart source contract |
| Fire stacking | `ElementRegistry`, `ElementManager` | Reapplication while Fire exists | Existing Fire affliction | Refreshes to the requested/default window | `REFRESH`; requested intensity can escalate but stack count does not grow | Server `ElementManager` | [T] intensity/stacking suites |
| Initial ignition | `FireBehavior.onApplied` | New Fire application or replacement | Afflicted living entity | At intensity 1, five seconds; minimum one second | `setSecondsOnFire`; intensity-scaled from 5 seconds | Server-only behavior guard | [T] environmental/status and intensity source contracts |
| Periodic burn | `FireBehavior.onTick` | Positive tick counter divisible by configured interval | Living, alive Fire target | While affliction remains | Default 1.5 `inFire` damage every 20 ticks, intensity-scaled | Server-only behavior guard | [T] environmental/status and intensity source contracts |
| Refresh behavior | `ElementManager` | Fire reapplied | Existing Fire target | Refreshes to 100 ticks for Emberheart | Publishes `ElementRefreshed`; does **not** call `FireBehavior.onApplied` in the `REFRESH` arm, so it does not directly restart ignition | Server manager | [T] stacking and Emberheart constant tests |
| Resistance/immunity | `ResistanceManager`, `ReactionRules`, cancellable `ElementApplying` seam | Damage/reaction/application listeners | Afflicted or reacting target | Per profile/state | Fire periodic damage uses vanilla `inFire`; reaction direct/splash damage is resistance-scaled, and reaction component immunity blocks reaction eligibility. The core manager itself delegates application vetoes to `ElementApplying` subscribers. | Server event pipeline | [T] resistance/reaction suites |
| Fire VFX | `TridentAspectVfx` | Shared melee/projectile hit routing | Impact location | Bounded burst | Fire signature resolves to `ParticleTypes.FLAME` | Server sends particles | [T] `TridentVfxProfileTest` |
| Fire SFX | Shared trident lifecycle | Charge/throw/impact/return | Player/world | Event-scoped | Existing shared trident sounds; no Fire-only sound asset | Existing server/shared lifecycle | [T] existing trident sound/lifecycle tests |

[V] The `maxStacks(5)` registry field does not imply stacking: executable `StackingBehavior.REFRESH` leaves stack count unchanged. [D] Emberheart therefore has no Heat/Scorch ladder and no custom cap/reset state.

## 6. Fire Reaction Audit

[V] `ReactionManager` listens to both `ElementApplied` and `ElementRefreshed`, compares the incoming Fire snapshot with existing auras, prevents same-element and re-entrant processing, enforces cooldown and `ReactionRules`, posts a cancellable pre-event, invokes the registered executor, applies effects, consumes elements, sends the reaction packet, marks state dirty, notifies the chain engine, and starts cooldown. [D] Emberheart must only submit Fire once; calling reaction code itself would double-own and potentially duplicate this pipeline.

| Pair → reaction | Priority / cooldown | Consumption | Exact executor behavior |
|---|---:|---|---|
| Fire + Water → Steam | 180 / 25 ticks | Fire + Water | Configured/default 2.5 direct magic reaction damage, 0.4 knockback, metadata |
| Ice + Fire → Melt | 170 / 60 ticks | Ice + Fire | 6.0 direct magic reaction damage, metadata |
| Fire + Wind → Firestorm | 130 / 40 ticks | Keep Fire; consume Wind | Configured/default 3.0 direct damage + configured/default 0.5 knockback; resets Fire to 100 ticks; applies 40% Fire-resistance reduction for 200 ticks; splashes up to three nearest hostile targets in radius 4 with 1.5 base Fire-scaled/falloff damage and attempts Fire 1/100 on reached targets |
| Earth + Fire → Magma | 160 / 45 ticks | Earth + Fire | 4.0 direct magic reaction damage, metadata |
| Nature + Fire → Burning | 140 / 40 ticks | Keep Nature; consume Fire | Configured/default 2.5 direct damage; starts a Nature-fuelled 100-tick state dealing 1.5 magic damage every 20 ticks; state ends if Nature disappears, target dies/leaves, or duration expires |
| Light + Fire → Purify | 165 / 30 ticks | Light + Fire | 3.5 direct magic reaction damage, metadata; despite stale class prose, executable code performs no separate cleanse |
| Lightning + Fire → Overcharge | 185 / 40 ticks | Lightning + Fire | 4.5 direct damage + 0.5 knockback; radius-4 discharge to up to three nearest hostile targets for 2.0 base Lightning-scaled/falloff damage and 0.4 knockback |

[V] Every Fire reaction JSON permits reverse application order. [V] Direct reaction effects flow through `ReactionEffectExecutor`; splash effects use the victim's resistance/immunity profile, nearest-first cap, radial falloff, and vanilla invulnerability frames. [T] `AllReactionsMatrixTest` and the wider reaction suites passed.

[V] Two documentation mismatches were found but not modified because reactions are locked for this phase: `MagmaReaction` prose says 7.0 while code deals 4.0; `PurifyReaction` prose says 6.0 and cleanse while code deals 3.5 with no cleanse. Executable source is authoritative.

## 7. Emberheart Design Goal

[D] Emberheart is aggressive and escalating through repeated pressure, but controlled and readable: normal trident hits create or refresh canonical Fire and open existing reaction opportunities. It does not replace trident combat with explosions, ambient AoE, permanent control, terrain fire, or a separate ability kit.

## 8. Passive Design

- **Name:** [D] Kindled Wrath.
- **Trigger:** [V] one successful shared melee strike or successful outbound projectile damage event.
- **State:** [V] canonical Fire only; no Emberheart-specific persistent data.
- **Target:** [V] the already validated living target.
- **Effect:** [V] one `ElementApplication.fromAbility` passed to `ElementAPI.apply`.
- **Duration/intensity:** [V] 100 ticks, intensity 1, attributed to `duality:primordial_trident_fire`.
- **Stacking/cap:** [V] Fire uses `REFRESH`; no custom stacks. Registry max intensity remains 10, but this passive requests 1.
- **Reset/expiry:** [V] canonical Element lifecycle, consumption, cancellation, displacement, and expiry rules.
- **Edge cases:** [V] failed projectile damage, client-side melee, non-player attacker, dead target, return collision, rejected application, or cancelled pre-event produces no Emberheart-owned fallback.
- **Authority:** [V] shared server gates plus server-only `ElementManager`.
- **VFX/SFX:** [V] existing Fire signature and shared trident sound vocabulary only.
- **Tooltip:** [V] claims deterministic Fire application, lingering burn, and possible elemental reactions only.

## 9. Active Ability Decision

[F] No Emberheart-specific active is implemented. [V] The trident has no clean Fire-specific command/input packet path; the actual item interaction is the shared hold/charge/throw/return behavior. [D] Adding input, networking, validation, cooldown/resource state, and presentation solely for Emberheart would violate the no-speculation rule.

## 10. Aspect Architecture Compatibility

[V] The mandatory `onHit(ServerPlayer, LivingEntity)` seam already represents Emberheart's entire passive. The incompatibility was narrower: the old interface required Water-specific timed-target methods from every behavior. Fire does not own timed state and should not fabricate it.

## 11. Shared Interface Decision

[D] **CASE B — exact minimal extension.** `soakKey()` now defaults to nullable `null`; `onSoakSecond(...)` now defaults to no-op. The timed sweep reads the key once and skips null before persistent-data access. `onHit(...)` remains mandatory. [V] No generic active, block-hit, flight, return, ability, VFX, or networking hook was introduced. [V] Water retains its existing overrides unchanged.

## 12. Implementation

[V] Production changes:

1. Added `FireTridentAspectBehavior` singleton with one attributed Fire application.
2. Made the Water-specific timed-state capability optional in `TridentAspectBehavior`.
3. Added the null-key guard in `PrimordialTridentEvents`.
4. Bound Fire to its behavior in `TridentAspect`.
5. Marked Fire implemented in `TridentAspectRegistry`; seven future Aspects remain inert.
6. Added only Emberheart passive/lore localization to the pre-existing trident localization block.

[V] No direct `.hurt`, direct ignition, reaction invocation, RNG, persistent data, AoE, terrain mutation, or second item/projectile lifecycle path appears in the Fire behavior.

## 13. Server Authority

[V] Melee dispatch is gated by server side, `ServerPlayer`, target alive, and non-null behavior. [V] Projectile dispatch occurs once only inside `target.hurt(source, damage)` success and only for a `ServerPlayer` owner plus living target. [V] returning projectiles cannot acquire an entity hit because collision lookup is disabled outside `FLYING`. [V] `ElementManager.applyElement` independently rejects null/dead/client-side targets.

[T] Headless source-contract tests pin these gates and callback placement. [U] No live multiplayer packet/session was run, so runtime synchronization is not claimed from observation.

## 14. VFX

[V] Fire already resolves through `TridentAspectVfx.Signature.FIRE` to `ParticleTypes.FLAME`; shared impact routing uses bounded counts. [D] No new particle, fire cloud, screen effect, throw trail, or VFX architecture was added. [T] `TridentVfxProfileTest` passed. [U] In-game readability was not visually inspected in this phase.

## 15. SFX

[V] Melee/throw/impact/return remain on the existing shared trident sound architecture. [D] No Fire-only or placeholder sound ID was added because no missing asset was required for the passive. [U] Runtime mix and perceived loudness were not auditioned.

## 16. Tooltip

[V] Emberheart now renders: `Kindled Wrath — every successful strike applies Fire. Its lingering burn can trigger elemental reactions.` [T] The presentation test requires Fire, deterministic successful strikes, lingering burn, and elemental reactions, while rejecting Heat, Scorch, explosion, area, nearby, terrain, and chance claims. [V] The shared active line remains charge–throw–return; no deferred Fire active is advertised.

## 17. Behavioral Tests

[T] Added `FireTridentAspectBehaviorTest` (6 tests) proving singleton/hit-only shape, stable constants, one attributed canonical application, absence of parallel systems, exactly-once server-owned melee/projectile dispatch, successful-projectile-damage placement, returning collision exclusion, and null-key sweep safety.

[T] Updated `TridentAspectRegistryTest` (6 tests total) to prove exactly two implemented Aspects, identity-to-behavior truth, Fire identity/constants, seven inert future Aspects, and unchanged Water constants.

[T] Updated `TridentPresentationTest` (13 tests total) to prove Emberheart tooltip truth while preserving Tideborn assertions. [T] Existing VFX, whole-throw/no-duplication, reaction matrix, environmental/status, and intensity suites passed. `ElementIntensityScalingTest` contains 8 passing tests.

[I] Invalid-target and server-authority behavior is proven at the executable caller/manager source-contract seam rather than through instantiated Forge entities, because the repository's ordinary JUnit environment cannot safely bootstrap those item/entity classes and GameTests were forbidden.

## 18. Tideborn Regression

[V] `WaterTridentAspectBehavior.java` remained byte-for-byte identical: SHA-256 `0a2dfa6c27d7a462d640d6725857377e143fc0b085c077e0c3e716a2405ec829` before and after. [T] Water registry constants, presentation truth, VFX, whole-throw, and the full suite remain green. Tideborn is **LOCKED — UNTOUCHED**.

## 19. Edge Cases

- [V] Re-hitting Fire refreshes canonical duration and may publish a refresh reaction event; it does not add a custom Emberheart stack.
- [V] A refresh does not call `FireBehavior.onApplied`, so vanilla ignition is not directly reset by that arm; the Fire affliction and periodic damage continue under canonical lifecycle rules.
- [V] A cancelled/rejected application ends the attempt; Emberheart neither retries nor bypasses validation.
- [V] Existing third-aura reset, capacity, priority, consumption, cooldown, immunity, and reaction pre-event rules remain authoritative.
- [V] A failed projectile damage call produces no Fire callback; return travel cannot hit.
- [V] Firestorm's secondary applications use the same manager, so their validation is not bypassed.
- [V] Burning persists only while Nature remains; consuming/removing Nature stops its state.

## 20. Deferred Mechanics

[F] Emberheart-specific active input/network/cooldown/resource design. [F] Custom Heat or Scorch state, stack ladder, finisher, explosion, terrain ignition, area aura, dedicated VFX/SFX, and bespoke Fire reactions. [D] None is needed to ship the audited minimal identity, and none is presented as current behavior.

## 21. Verification

- [T] Pre-change baseline: 201 suites, 1,475 tests, 0 failures, 0 errors, 19 skipped.
- [T] Phase-focused run: 58 tests across seven suites, 0 failures/errors/skips; corrected intensity suite also passed separately.
- [T] Post-change full command: `./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL in 1m 41s**.
- [T] Post-change XML totals: **202 suites, 1,483 tests, 0 failures, 0 errors, 19 skipped**. The increase is one suite and eight tests: the six new Fire tests plus two net new assertions/tests in updated suites; skip count is unchanged.
- [V] `git diff --check` returned no whitespace errors; only existing LF→CRLF warnings on unrelated dirty tracked files.
- [V] Targeted Phase files contain no trailing whitespace.
- [V] Locked hash matches: Water behavior, item, projectile, VFX, network, production geo, and animation all match their recorded baselines.
- [U] No Minecraft client, server, or GameTest server was launched, by explicit requirement.

## 22. Findings

1. [V] Fire already had a complete canonical application, tick, reaction, resistance, and synchronization pipeline; Emberheart required only a producer, not a new system.
2. [V] Fire's `maxStacks(5)` is not gameplay stacking under `REFRESH`; a five-stage Emberheart ladder would contradict executable semantics.
3. [V] Existing reaction observation on both apply and refresh means Emberheart participates automatically, including reverse-order pairings.
4. [V] The old behavior interface encoded Water's timed state as mandatory; the second real behavior proved those methods optional.
5. [V] Reaction executor comments for Magma and Purify are stale relative to executable values/effects. [F] Correcting those comments is a separate reaction-documentation task, not an Emberheart change.

## 23. Production Impact

[V] Fire is now the second gameplay-bearing Primordial Trident Aspect. Every successful validated Emberheart entity strike requests canonical Fire 1/100 once. [V] Registry implementation count rises from one to two, so the existing tooltip gate now presents Emberheart passive/lore rather than the unattuned state. [V] The remaining seven Aspects stay registered but behavior-null and unimplemented.

[V] No model, animation, renderer, transform, projectile presentation, return/catch, item-duplication, networking, or reaction implementation changed.

## 24. Git Safety Report

- [V] Branch: `checkpoint/elemental-monster-phase`.
- [V] Known unrelated dirty tracked/untracked files remain present and were preserved.
- [V] Phase-owned code/test work is confined to the five trident Java integration files, the new Fire behavior, two Emberheart localization entries within an already dirty file, three trident test files, and this report.
- [V] Locked files matched baseline SHA-256 values: Tideborn behavior, shared item, strike entity, VFX router, network, production geometry, and production animation.
- [V] Forbidden Git commands: **NONE**.
- [V] Commit/push/publication: **NONE**.
- [V] Minecraft/GameTest launch: **NONE**.

## 25. Final Verdict

**PASS**

[T] Fire semantics and all seven Fire pairings were audited; the minimal passive is coherent and covered by focused regressions; the full deterministic suite passes; Tideborn and production presentation remain byte-identical; no critical architecture defect remains; and Git/scope constraints were preserved.

[U] Live-world ignition visuals, multiplayer synchronization in a running game, sound mix, and combat feel remain unverified because real-time Minecraft verification was explicitly waived.
