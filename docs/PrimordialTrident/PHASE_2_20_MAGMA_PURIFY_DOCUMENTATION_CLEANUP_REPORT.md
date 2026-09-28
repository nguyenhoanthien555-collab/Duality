# Phase 2.20 — Magma + Purify Documentation Cleanup Report

## 1. Executive summary

**VERIFIED FROM CODE:** Magma emits 4.0 base direct reaction damage and Purify emits 3.5. Both effects travel through the shared reaction effect executor, which scales them against the reaction definition ID and applies positive damage as server-side magic damage after clearing invulnerability frames.

**DOCUMENTATION-ONLY CHANGE:** Stale executor JavaDoc was corrected. One narrow Magma row in the Element Charm design document was also corrected because it claimed an armor reduction and damage-over-time mechanic absent from executable code. No runtime statement was intentionally changed.

**NOT VERIFIED IN LIVE WORLD:** Live damage presentation, multiplayer synchronization, and combat feel were not inspected.

## 2. Scope

This phase covers only Magma and Purify prose concerning damage values, damage source/path, element consumption, effect semantics, and removed or nonexistent mechanics. Emberheart, Tideborn, the Production Model, reaction implementation, reaction definitions, tests, and unrelated dirty work are outside scope.

## 3. Magma forensic findings

**VERIFIED FROM CODE:** `MagmaReaction` emits `ReactionEffects.damage(4.0f)` plus `magma=true` metadata. Its `ReactionResult` consumes both component elements. The shipped definition is Earth + Fire, permits reverse order, and also marks primary removal; the executor's two consume flags make both elements removable regardless.

The damage effect has no explicit source element, so `ReactionEffectExecutor` uses the Magma reaction definition ID for `ReactionRules.calculateDamage`. Positive damage clears target invulnerability frames and calls `target.hurt(target.damageSources().magic(), finalDamage)` on the server. The executor contains no armor modifier, damage-over-time state, area effect, terrain effect, status effect, RNG, stack, or persistent gameplay state.

## 4. Purify forensic findings

**VERIFIED FROM CODE:** `PurifyReaction` emits `ReactionEffects.damage(3.5f)` plus `purify=true` metadata. Its `ReactionResult` consumes Light and Fire. The shipped definition permits reverse order and marks both definition components for removal.

Like Magma, its damage effect has no explicit source element, so resistance scaling uses the Purify reaction definition ID and positive damage becomes server-side magic damage after invulnerability frames are cleared. The executor performs no cleanse and emits no fire, burn, status-removal, area, persistent-state, RNG, or stack effect. Custom metadata itself has no direct server gameplay action in the shared executor.

## 5. Exact stale claims found

1. `MagmaReaction` JavaDoc claimed 7.0 direct reaction damage; executable value is 4.0.
2. `PurifyReaction` JavaDoc claimed 6.0 holy-burn damage; executable output is one 3.5 direct-damage effect.
3. `PurifyReaction` JavaDoc claimed negative Duality states are cleansed; no cleanse effect or operation exists in the executor.
4. `docs/DesignBible/17_ELEMENT_CHARM_SYSTEM.md` claimed Magma reduces armor attributes by 25% and applies molten damage over time; neither mechanic exists in the executor or its emitted effects.

The 7.0/6.0 values in `ReactionDamageBalanceTest` were not stale: they are explicitly labelled historical pre-balance values and are paired with authoritative current values 4.0/3.5. Phase 2.19's statements about the formerly stale comments are historical audit findings and remain accurate records.

## 6. Exact documentation changes made

**DOCUMENTATION-ONLY CHANGE:**

- `MagmaReaction` JavaDoc now states 4.0 base direct reaction damage, resistance-scaled magic application, both-element consumption, and absence of damage-over-time or armor effects.
- `PurifyReaction` JavaDoc now states 3.5 base direct reaction damage, resistance-scaled magic application, both-element consumption, and absence of status cleansing.
- The Magma reaction-matrix row now describes 4.0 base direct, resistance-scaled magic damage and consumption of both elements instead of nonexistent armor reduction and damage over time.

## 7. Confirmation that runtime behavior was not intentionally changed

**DOCUMENTATION-ONLY CHANGE:** No imports, declarations, constants, executable statements, JSON definitions, reaction effects, consumption flags, manager authority, test behavior, or resources were intentionally changed. The two Java edits are confined to class JavaDoc; the Markdown edit changes prose only.

## 8. Files changed

- `src/main/java/com/ember/duality/element/reaction/executor/MagmaReaction.java` — JavaDoc only.
- `src/main/java/com/ember/duality/element/reaction/executor/PurifyReaction.java` — JavaDoc only.
- `docs/DesignBible/17_ELEMENT_CHARM_SYSTEM.md` — one Magma table cell only.
- `docs/PrimordialTrident/PHASE_2_20_MAGMA_PURIFY_DOCUMENTATION_CLEANUP_REPORT.md` — this report.

## 9. Verification performed

- Focused command: `./gradlew --no-daemon --console=plain test --tests com.ember.duality.element.reaction.DualityReactionSemanticsCompleteTest --tests com.ember.duality.element.reaction.ReactionDamageBalanceTest --tests com.ember.duality.element.reaction.AllReactionsMatrixTest`.
- Full deterministic command: `./gradlew --no-daemon --console=plain --rerun-tasks test`.
- Build command: `./gradlew --no-daemon --console=plain --rerun-tasks build -x test`.
- `git diff --check`, targeted `git diff`/`--numstat`, stale-claim searches, and protected-file SHA-256 comparison.
- No Minecraft client, server, or GameTest server was launched.

## 10. Test results

- Focused: 3 suites, 33 tests, 0 failures, 0 errors, 0 skipped; build successful in 19 seconds.
- Full deterministic: 202 suites, 1,483 tests, 0 failures, 0 errors, 19 skipped; build successful in 1 minute 42 seconds.
- Build verification excluding already-run tests: successful in 44 seconds.
- Existing compiler deprecation warnings remained; no verification failure occurred.

## 11. Git diff summary

The Phase 2.20 diff contains two JavaDoc replacements, one reaction-matrix prose replacement, and this report. The tracked-file numstat is 5 insertions and 4 deletions; every changed Java line is inside class JavaDoc, and no executable statement changed. `git diff --check` reported no whitespace errors; it emitted only existing LF-to-CRLF conversion warnings.

Protected hashes matched their Phase 2.19 baselines for Emberheart behavior, Tideborn behavior, the shared item, strike entity, VFX router, network, production geometry, and production animation. The repository's extensive unrelated tracked and untracked work was preserved. No reset, checkout, clean, stash, restore, amend, history rewrite, commit, or push was used.

## 12. Final verdict

**PASS**

**VERIFIED FROM CODE:** The corrected prose now matches authoritative 4.0 Magma and 3.5 Purify behavior, their shared resistance-scaled magic-damage path, and both-element consumption. Unsupported Magma armor/damage-over-time and Purify holy-burn/cleanse claims were removed.

**DOCUMENTATION-ONLY CHANGE:** Final scoped diff inspection found no gameplay or architecture modification. All focused tests, the full deterministic suite, build verification, whitespace checks, and protected-file checks passed.

**NOT VERIFIED IN LIVE WORLD:** In-game visuals, sound mix, multiplayer observation, and combat feel remain unverified because no Minecraft runtime was launched.
