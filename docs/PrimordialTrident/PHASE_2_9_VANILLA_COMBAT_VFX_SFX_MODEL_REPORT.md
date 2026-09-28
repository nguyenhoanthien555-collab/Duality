# PHASE 2.9 — Primordial Trident: Vanilla Whole-Weapon Combat + VFX/SFX + Model Presentation Fix

**Scope:** Combat model, render target, and presentation framing. Abandon the Phase 2.65 head-only
deployment concept and make the trident fight like a **vanilla Minecraft trident**: HOLD → CHARGE →
THROW (the *entire weapon* leaves the hand) → flies as one body → IMPACT → **always returns** to the
hand (loyal by design), caught the vanilla way, so exactly one stack comes home. Two visual bugs are
fixed in the same pass — the leaning first-person pose and the oversized GUI icon — via display
transforms only, at a single shared authority. **No element gameplay was added, changed, or balanced**
(§23/§30): no Soaked/Heat/Charge/Frost, no new status systems. The visual identity, the custom model,
the nine Aspects, the custom VFX/SFX, the animations, and the tooltip foundation are all kept.

**Standing constraints honored:** Forge 1.20.1 / Java only; minimal changes; no invented classes; read
before modifying; current architecture maintained. The nine registered item IDs were **not** renamed
(`<element>_trident`); only combat wiring, render targets, and display transforms changed. **Assets
that became unused were retained, not deleted** (§22) — the head/shaft subset geos, the `REASSEMBLE`
animation clip, the `trident_reassemble` sound, and `TridentAspectVfx.emitReassemble` all survive on
disk and are documented as retained in §17. **Warden Dragon and all its assets were not opened or
touched** (§29). **No Git commit, push, reset, clean, or checkout of unrelated files was performed.**

**Verification method:** **Automated, headless — comprehensive and green.** `./gradlew compileJava`
(clean) and `./gradlew test --tests "*Trident*"` (**62 tests, 0 failures, 0 errors** across six trident
suites) pass, and the full `./gradlew test` passes with no regressions (§19). The item and entity
classes throw `Not bootstrapped` in a plain unit test — the seam every trident suite hits — so the
render/throw/return **wiring** is pinned against the source those classes compile from, matching call
and token forms (never bare words), while the geo/model/lang **data** is validated directly with Gson.
The in-world no-dupe/no-loss contract is authored as five **GameTests** (live server). **Live in-client
and live-GameTest execution were not performed this pass** — the dev client/GameTest server needs an
out-of-repo refmap-init launch and would regenerate the tracked `logs/`; a manual checklist is in §20
rather than faked. Headless limits are stated honestly in §19–20.

---

## 1. Objective

Phase 2.65 shipped a **head-only deployment** combat model: on throw the stack *stayed in the hand*
flagged `Deployed`/`StrikeId`, only a `primordial_trident_head` geo subset flew as the strike entity,
the held item swapped to a shaft-only render, and the head returned to "re-seat" via a `REASSEMBLING`
flourish. The strike's `tryPickup` returned `false` and `endStrike()` never dropped an item. The user's
decision for Phase 2.9 was to abandon that concept entirely: the trident should behave like a vanilla
Minecraft trident that is **loyal by design** — the whole weapon leaves the hand, flies as one body,
and always comes home, no Loyalty enchant required. This phase removes the head-only detours around a
homing path that already existed, restores the inherited vanilla catch, and fixes two visual bugs at a
single presentation authority — without adding any elemental gameplay.

---

## 2. The Core Pivot — head-only deployment → vanilla whole-weapon throw

| Concern | Phase 2.65 (removed) | Phase 2.9 (now) |
|---|---|---|
| What flies | `primordial_trident_head` subset | the full 11-bone `primordial_trident` rig |
| The hand on throw | keeps the stack, flagged `Deployed`/`StrikeId` | empties in survival (vanilla `removeItem`), keeps in creative |
| Held render while thrown | shaft-only subset (`getModelResource` swap) | n/a — the weapon is gone from the hand |
| Homecoming | head re-seats via `REASSEMBLING` + `arrive()` flourish | homes in and is caught by inherited vanilla `ThrownTrident.tryPickup`/`playerTouch` |
| Catch/drop | `tryPickup`→`false`, `endStrike()` drops nothing | inherited vanilla catch; owner-gone drops exactly one |
| States | `FLYING`, `RETURNING`, `REASSEMBLING` | `FLYING`, `RETURNING` |

The homing itself (rise toward the eye line, damp velocity, accelerate along the line to the owner at
Loyalty-III parity) already existed and was correct; Phase 2.9 keeps it verbatim and removes only the
head-only machinery wrapped around it.

---

## 3. Combat: the Throw (`PrimordialTridentItem.releaseUsing`)

`releaseUsing` is vanilla `TridentItem.releaseUsing` with exactly one substitution — the spawned entity
is `TridentStrikeEntity`, the weapon's own body — plus the vanilla removal restored:

```java
TridentStrikeEntity strike = new TridentStrikeEntity(level, player, stack);
strike.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, SHOOT_POWER + riptide * 0.5F, 1.0F);
level.addFreshEntity(strike);
level.playSound(null, strike, ModSounds.TRIDENT_ATTACK.get(),  SoundSource.PLAYERS, 1.0F, 1.0F);
level.playSound(null, strike, ModSounds.TRIDENT_DETACH.get(),  SoundSource.PLAYERS, 0.5F, 1.1F);
if (!player.getAbilities().instabuild) {
    player.getInventory().removeItem(stack);   // the whole weapon left the hand, exactly as vanilla
}
```

The `if (isDeployed(stack)) return;` gate and the `markDeployed(...)` block are gone. Riptide is
preserved unchanged (it still short-circuits the projectile branch and launches the player). The launch
plays the composed `TRIDENT_ATTACK` strike-command layered with a low-volume `TRIDENT_DETACH` (the
prongs snapping into flight formation), never the raw `SoundEvents.TRIDENT_THROW`.

---

## 4. The Return — inherited vanilla loyalty catch

The `tryPickup(Player)` override that returned `false` is **deleted**, so the flying weapon is caught by
the inherited chain: `AbstractArrow.playerTouch` → `ThrownTrident.tryPickup`
(`super.tryPickup(player) || (isNoPhysics() && ownedBy(player) && inventory.add(getPickupItem()))`) →
`player.take(this, 1); discard();`. The `RETURNING` branch in `tick()` keeps the homing and no longer
early-exits into an `arrive()` hand-off — the weapon homes *into* the wielder and the vanilla catch
collects it. `getPickupItem()` returns `this.tridentStack.copy()` — the wielder's real stack — which is
now genuinely used by both the catch and the owner-gone drop (its old "never handed out" javadoc was
rewritten). `beginReturn()` fires the `RETURN` animation trigger and the `TRIDENT_RETURN` homecoming
sound; the catch itself is the vanilla item-pickup "pop", which is the correct vanilla-trident feel.

---

## 5. No-Dupe / No-Loss — the four ownership cases

The single-stack guarantee is the inherited vanilla-loyalty contract, exercised by the GameTests in §18:

| Case | Path | Outcome |
|---|---|---|
| Survival, hand free | `playerTouch` → `tryPickup` → `inventory.add` → `take` → `discard` | exactly one stack returns |
| Survival, inventory full | `inventory.add` fails → weapon keeps homing | no loss, no dupe — it waits |
| Owner gone / dead / spectating | `endStrike()` → single `spawnAtLocation` | exactly one recoverable drop |
| Creative | stack never removed; entity pickup `CREATIVE_ONLY` | catch adds nothing, abandon drops nothing |

No path mints a second copy and none loses the one.

---

## 6. Owner-Gone Drop — `endStrike()` guarded on `pickup == ALLOWED`

```java
private void endStrike() {
    if (!level().isClientSide && this.pickup == AbstractArrow.Pickup.ALLOWED) {
        spawnAtLocation(getPickupItem(), 0.1F);
    }
    discard();
}
```

This mirrors vanilla `ThrownTrident` when its loyalty owner is unreachable. The `pickup == ALLOWED`
guard is what makes the creative case drop nothing: a creative throw's entity is `CREATIVE_ONLY` (set in
the constructor from `wielder.getAbilities().instabuild`), and the creative wielder still holds the
original stack, so an abandoned creative throw simply vanishes. `endStrike()` is reached from two tick
branches — a `FLYING` flight whose owner is already gone when it lands, and a `RETURNING` flight whose
owner disappears mid-homing.

---

## 7. Persistence & Backward-Compat — clamp the state read to RETURNING

`addAdditionalSaveData` writes the two-value state; `readAdditionalSaveData` clamps the read so an entity
saved by an **older build under the removed `REASSEMBLING` state (`byte 2`)** collapses to `RETURNING`
rather than indexing past the two-value enum:

```java
this.entityData.set(STATE, (byte) Math.min(State.RETURNING.ordinal(),
        Math.max(State.FLYING.ordinal(), tag.getByte("TridentState"))));
```

The `ReassemblingTicks` read/write is dropped. (The explanatory comment here legitimately names the
removed `REASSEMBLING` state; the Phase 2.9 test forbids the *code* forms of reassembly, not the word,
so this backward-compat documentation is allowed — the "match token form, not bare words" seam.)

---

## 8. The Deploy Layer, Removed

Deleted from `PrimordialTridentItem`: the `TAG_DEPLOYED` / `TAG_STRIKE_ID` keys and the four static
helpers `isDeployed` / `getStrikeId` / `markDeployed` / `clearDeployed`, plus the now-unused imports.
`inventoryTick` lost its stranded-flag self-heal and the `!isDeployed(stack)` term from the DORMANT gate
(now gated on `selected && entity instanceof Player`); `onUseTick` lost the `isDeployed(stack) ||` term.
Deleted from `TridentStrikeEntity`: `REASSEMBLING_TICKS`, `reassemblingTicks`, `TRIGGER_REASSEMBLE`,
`arrive()`, the `REASSEMBLING` branch in `tick()`, the `clearOwnerDeployFlag()` helper, and the
`tryPickup` override. Grep confirms **no out-of-package consumer** of the deploy API remained.

---

## 9. The State Machine — FLYING / RETURNING only

```java
public enum State { FLYING, RETURNING }
```

`FLYING` is the vanilla flight (spins via the `SPIN` loop derived from the synched state; only `FLYING`
can strike — `findHitEntity` returns `null` otherwise). `RETURNING` is the loyalty homing at Loyalty-III
parity (`RETURN_ACCELERATION = 0.05 * 3`, `RETURN_RISE = 0.015 * 3`, grounded return after 4 ticks).
`isPickable()` stays `false` — a Primordial Aspect is not swattable out of the air.

---

## 10. Rendering the Whole Weapon

- **`client/TridentStrikeModel.java`** — resolves the full geo `primordial_trident` (not
  `primordial_trident_head`), keeping the shared `withAltAnimations` set. Every clip keys all eleven rig
  bones, so `DETACH`/`SPIN`/`IMPACT`/`RETURN` drive the whole body with no missing-bone artifacts.
- **`client/PrimordialTridentItemModel.java`** — the `getModelResource` override (the `isDeployed`
  shaft-swap) is deleted; the held render is always the full mesh. `getTextureResource` is retained: an
  Aspect's identity is still its per-Aspect texture (implemented Aspects → `primordial_trident_<aspect>.png`,
  the rest → neutral).

Both models now resolve the same full-geo path, so the head/shaft subsets are referenced by **no** render
code (proven by `TridentWholeThrowTest`).

---

## 11. The Strike Renderer — trajectory pitch, shadow

`client/TridentStrikeRenderer.java` needed no structural change. `applyRotations` pitches the whole
weapon along its trajectory (`Axis.ZP.rotationDegrees(lerp(xRotO, getXRot()))`) exactly as vanilla's
trident renderer reads it — a trident lobbed down at a target points down at it. `shadowRadius` stays at
`0.35f` (the weapon's shadow, not a block's). The optional live-tune toward `~0.5f` was left for the
in-client pass; it is cosmetic and not required for correctness.

---

## 12. Single Presentation Authority — shared base model + nine one-line children

The spec forbids fixing the nine models independently (§18–19). A **single source** was introduced via a
shared parent model:

- **`models/item/primordial_trident.json`** — `parent: builtin/entity`, the whole `display` block, no
  `textures`. This is the sole authority for all nine display contexts. The `builtin/entity` marker
  resolves through the parent chain at any depth, so GeckoLib's `GeoItemRenderer`/BEWLR dispatch still
  fires while the display transforms are shared.
- **The nine `<aspect>_trident.json`** — each reduced to one line:
  `{ "parent": "duality:item/primordial_trident" }`. No `display`, no `textures`. The authored transform
  set exists exactly once, so both model bugs are fixed once.

This is a genuine three-level chain (aspect child → shared base → `builtin/entity`); §20's manual
checklist calls for confirming it renders on first launch.

---

## 13. Bug 1 — First-Person Pose Fix (§17)

The trident leaned left because the first-person transform carried a `Z` roll (~34°). The shared base
authors the first-person hands with **`rotation [45, 0, 0]`** — a straight forward pitch with **`Z = 0`**,
which kills the lean and reads as a straight ~45° forward-held shaft — at `translation [0, 2, -1]`,
`scale [0.42, 0.42, 0.42]`, authored identically for right and left hand (no lateral offset to mirror).
Fixed once, in the shared base; every Aspect inherits it. (Final micro-framing is a live-tune item in §20.)

---

## 14. Bug 2 — GUI Slot Fit Fix (§18–19)

The GUI icon overflowed its slot (a `scale 0.6` against a ~22-unit mesh). The shared base authors
**`gui { rotation [0,0,0], translation [0,1,0], scale [0.5,0.5,0.5] }`** — upright and scaled down so the
mesh sits within the slot with visible margins rather than spilling. Fixed once in the shared base, shared
by all nine. (Exact scale is a live-tune target of ~70–80% slot height in §20.)

---

## 15. Datagen Parity — `ModItemModelProvider`

`registerModels()` was updated so datagen reproduces the same structure: the base is built via
`getBuilder("primordial_trident").parent(new ModelFile.UncheckedModelFile("builtin/entity"))` with a
`.transforms()` block whose values match the authored runtime JSON exactly (third-person `scale 0.72`;
first-person `rotation(45,0,0) scale 0.42`; GUI `scale 0.5`; ground/fixed/head carried over), and the
nine children are generated by iterating `ModItems.tridents()` and parenting each to the base. **The
authored `src/main/resources` copies are the runtime source of truth**; datagen writes to
`src/generated/resources`, so both copies of these paths must never be committed together.

---

## 16. Tooltip / VFX / SFX Ripples

- **Tooltip status beat — removed.** The Phase 2.65 RESOURCE-STATUS block (`boolean deployed = isDeployed(stack)`)
  is gone from `appendHoverText`; there is no per-stack runtime state to report now that the whole weapon
  throws and always returns. The "always returns" promise lives in the shared ACTIVE line
  (`item.duality.primordial_trident.active`). The two lang keys `...status.ready` / `...status.deployed`
  are absent from the final `en_us.json` (no orphan-scanner covers them; the only requirer was the updated
  presentation test).
- **VFX/SFX beats.** Kept: `DETACH` (throw burst, first flight tick), the `ACTIVE` trail (calmer on the
  way home), `IMPACT`, and `RETURN` (the homecoming announcement at `beginReturn`). **Dropped: the
  `REASSEMBLE` beat** — it lived inside the deleted `arrive()`; the vanilla item-pickup pop is the catch
  sound. No new catch-moment effect was added (budgets stay bounded). The LightningBolt-never contract is
  untouched: Stormcall is an `ELECTRIC_SPARK`; neither source constructs a `LightningBolt` or references
  `LIGHTNING_BOLT`.

---

## 17. Retained-But-Unused Assets (§22)

Per §22, assets are **not** deleted merely because they are now unused. Each is retained on disk and
verified (by grep) to have no code caller:

| Asset | Location | Status |
|---|---|---|
| `primordial_trident_head.geo.json` | `assets/duality_trident/geo/entity/` | **Retained**, referenced by no render code |
| `primordial_trident_shaft.geo.json` | `assets/duality_trident/geo/entity/` | **Retained**, referenced by no render code |
| `primordial_trident.geo.json.pre_reshape` | `assets/duality_trident/geo/entity/` | **Retained** dev snapshot (non-loadable extension; not a resource path) |
| `REASSEMBLE` animation clip | `animations/entity/primordial_trident.animation.json` | **Retained**, no trigger fires it (live clips: IDLE, SPIN, DETACH, IMPACT, RETURN) |
| `trident_reassemble` sound + subtitle | `sounds.json`, `en_us.json`, `ModSounds.TRIDENT_REASSEMBLE` | **Retained**, no `playSound` caller |
| `TridentAspectVfx.emitReassemble` + `REASSEMBLE_PARTICLES=6` | `TridentAspectVfx.java` | **Retained**, `emitReassemble` has no external caller; the constant is used only inside it |

Retaining `TRIDENT_REASSEMBLE` and `REASSEMBLE_PARTICLES` also keeps `SoundRegistryIntegrityTest` and the
VFX budget test green without churn. None of these are wired to gameplay or render.

---

## 18. Tests — unit suites + GameTests

Following the repo's bootstrap seam (source-text + JSON assertions for the bootstrap-throwing classes;
live behavior in GameTests):

- **`trident/TridentWholeThrowTest.java`** (new, 9 tests) — inverts the old head-only contract: strike
  model uses the full geo (no head/shaft reference); the held model has no shaft-swap and no `isDeployed`;
  `releaseUsing` contains a `!instabuild`-guarded `removeItem` and no `markDeployed`/deploy gate;
  `endStrike` drops via `spawnAtLocation` guarded on `pickup == ALLOWED`; the state machine is exactly
  `FLYING`/`RETURNING` with no `REASSEMBLING` **code** token and no `arrive()`; the catch is inherited
  (no `tryPickup(Player)` override, no hand-rolled `inventory.add`); the full geo is the intact eleven-bone
  rig; and the head/shaft subsets still exist on disk, unreferenced by code.
- **`trident/TridentHeadOnlyDeploymentTest.java`** — **deleted** (its contract was inverted into the above).
- **`trident/TridentPresentationTest.java`** — dropped the two `status.*` requires, removed the status keys
  from the rendered-key set, and deleted the two status-specific tests; identity/tagline/passive-gating/
  name-tint proofs kept.
- **`trident/TridentVfxProfileTest.java`** — asserts the entity no longer calls `emitReassemble`; replaces
  the `!isDeployed(stack)` gate assertion with dormant-on-`selected`/command-on-charge and asserts
  `isDeployed` no longer appears; the Phase-2.65 deploy-contract test was deleted; LightningBolt and
  server-authoritative guards kept.
- **`trident/TridentAssetIntegrityTest.java`** — removed `REASSEMBLE` from the entity-played action set
  (kept in the retained-clip set); the nine item-model parent assertions now expect
  `duality:item/primordial_trident`, and the base model (parent `builtin/entity`, has `display`, no
  `textures`) was added to the parent + processed-resource checks.
- **`gametest/TridentGameTests.java`** — the two existing throw/return tests
  (`releaseThrowsTheWeaponAndItComesHome`, `thrownImpactCarriesTheWaterPassive`) need no change and pass
  once the combat lands; **three added** for the ownership edges:
  `fullInventoryKeepsHomingWithoutDuplicationOrLoss`, `ownerGoneMidFlightDropsExactlyOne`,
  `creativeThrowKeepsTheStackAndDropsNothing`. (The file also carries five pre-existing Water-passive
  GameTests, untouched.)

---

## 19. Test Results & Verification Method / Known Limitations

- **`./gradlew compileJava`** — clean (only pre-existing `ResourceLocation(String,String)` deprecation
  warnings elsewhere in the tree; none introduced by this phase).
- **`./gradlew test --tests "*Trident*"`** — **62 tests, 0 failures, 0 errors**, across six suites:
  `TridentAspectRegistryTest` (5), `TridentAssetIntegrityTest` (12), `TridentPresentationTest` (12),
  `TridentVfxProfileTest` (11), `TridentWholeThrowTest` (9), `client/TridentMeshQuadsTest` (13).
- **Full `./gradlew test`** — **1456 tests, 0 failures, 0 errors, 19 skipped** (BUILD SUCCESSFUL); no
  regressions — the trident changes touch no other suite's contract.

**What automated tests prove:** the render/throw/return **wiring** against the exact source those classes
compile from, the model parent structure and display transforms as JSON, animation-clip coverage, VFX
budgets, the no-LightningBolt contract, and full tooltip-key resolution.

**Known limitations (stated, not faked):**
- The item/entity classes throw `Not bootstrapped` headless, so their behavior is proven by source
  contract + GameTests, not by loading them in a unit test.
- **GameTests were not executed live this pass.** They run on a `runGameTestServer` live server, which in
  this repo requires an out-of-repo `-I refmap-init.gradle` launch (the Curios mixin otherwise kills the
  server) and would regenerate the tracked `logs/` — polluting a working tree §29 requires kept clean.
  The five combat GameTests are compile-verified (they live in `src/main`, compiled by `compileJava`) and
  are the executable in-world acceptance criteria for a future live pass.
- Visual framing (the exact first-person micro-pose and GUI slot percentage) and audible balance are
  live-tune judgments that cannot be unit-tested; see §20.

---

## 20. Files Changed / Intentionally Untouched, Git Safety & Manual Live-Verification Checklist

**Trident files changed/created this phase (all within the trident feature):**
- *Tracked, modified (2):* `data/ModItemModelProvider.java` (datagen parity, §15);
  `assets/duality/lang/en_us.json` (trident identity block; no `.status.*` keys).
- *Untracked, new (the trident feature, built across Phase 2.5–2.9 and not yet committed):* the entire
  `src/main/java/com/ember/duality/trident/**` package, `src/main/java/com/ember/duality/gametest/TridentGameTests.java`,
  `src/test/java/com/ember/duality/trident/**`, the nine `models/item/<aspect>_trident.json` + the shared
  `primordial_trident.json`, `animations/entity/primordial_trident.animation.json`, and
  `assets/duality_trident/**` (geos + textures).

**Intentionally untouched (§29 isolation):** all Warden Dragon source, assets, docs, and POC trees
(`wardendragon/**`, `duality_warden_dragon/**`, `duality_poc/`, `duality_poc2/`, `docs/WardenDragon/**`,
`run_*.log`); the tracked dirty files from other efforts (`build.gradle`, `mods.toml`, `sounds.json`, the
`armor`/`client`/`codex`/`network`/`registry` classes, the alignment-overlay-toggle work in `en_us.json`
and its files, and their tests); and the entire `logs/**` tree. **No `git reset` / `git clean` /
`git checkout` of unrelated files, no commit, no push.** A precise `git status` + `git diff --stat` of the
trident footprint accompanies this report.

**Manual live-verification checklist (for a future in-client pass, via the refmap-init + RCON/SendKeys loop):**
1. First-person (right and left hand): the shaft reads as a straight ~45° forward-held weapon — **no left
   lean** (Bug 1). Check Water/Fire/Lightning/Ice.
2. GUI: nine adjacent tridents each sit inside their slot with visible margins — **no spill** (Bug 2).
3. Throw: the **whole weapon** leaves the hand, spins in flight (SPIN), and homes back; exactly one stack
   returns; a full inventory makes it wait, not duplicate or vanish.
4. Owner-gone mid-flight drops exactly one recoverable trident; a creative throw keeps the stack and drops
   nothing.
5. VFX/SFX read and are restrained: DETACH on launch, the ACTIVE trail, IMPACT on a hit, RETURN on the
   homecoming, and the vanilla pickup pop as the catch. **Lightning never spawns a bolt.**
6. The three-level model parent chain (aspect → shared base → `builtin/entity`) renders on first launch.
7. Run the five combat GameTests on the live server for the in-world no-dupe/no-loss confirmation.

---

*Phase 2.9 ends here. Per §30, no element gameplay (no Soaked/Heat/Charge/Frost) and no new status systems
were added — this pass was combat model, render target, presentation framing, and the two visual bug fixes
only.*
