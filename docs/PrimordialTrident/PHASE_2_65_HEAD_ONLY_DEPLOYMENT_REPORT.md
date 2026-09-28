# PHASE 2.65 — Primordial Trident Head-Only Deployment Fix

**Scope:** Correctness + architecture. When the wielder commanded a strike, the **entire trident
body** flew at the target. This phase makes only the weapon's **detachable head** (HUB + CENTRAL
CORE + the three PRONGS and their head-local geometry) fly; the **SHAFT + POMMEL + player-side
coupling** stay in the hand as the held weapon. The separation is real — the flying entity actually
renders the head subset and the held item actually renders the shaft subset — not faked with
transparency or zero-scale.

**Standing constraints honored:** Forge 1.20.1 / Java only; no Mixins, no PlayerAnimator, no
reflection, no Fabric, no Forge/GeckoLib version change, no rendering-architecture rewrite, no second
weapon framework. The existing "one item class, one strike entity, GeckoLib body" architecture is
preserved and extended, not replaced. Read-before-modify throughout; no invented classes; minimal
changes. **Phase 2.6 first-person transforms untouched.** Damage numbers, Soaked/Water mechanics,
cooldown design, and target selection untouched. **No new VFX** (Phase 2.7 owns that). Only
Primordial Trident files were touched; no Warden Dragon or unrelated work altered. **No Git commit
or push performed. No Blender source files touched.**

**Verification method:** **Code-only, by explicit instruction** — no dev client, no realtime run,
no Blender/Blender MCP, no screenshots, no visual verification. Correctness is established by
`./gradlew compileJava` (clean) and `./gradlew test --tests "*Trident*"` (**41 tests, 0 failures**),
whose suite proves the architecture structurally (the two geos are a duplication-free partition of
the locked rig) and by source-contract (the defect code paths are gone and the head-only paths are
present). The runtime-behavioral limits of headless testing are stated honestly in §11 and §15.

---

## 1. Root Cause

Two independent defects, one visual and one gameplay, each of which alone would break the intended
"only the head flies" behavior:

- **The flying entity rendered the WHOLE weapon.** `TridentStrikeModel` pointed at the full baked
  geo `primordial_trident` (all 11 bones: ROOT + SHAFT + POMMEL + CORE + HEAD + 3 prongs + 3 tips).
  The strike entity *is* the projectile, so the projectile's model was the entire trident — shaft,
  pommel and head together travelled to the target. Nothing in the entity was "the head"; it was
  "the trident, thrown."
- **The shaft LEFT THE HAND.** `PrimordialTridentItem.releaseUsing` called
  `player.getInventory().removeItem(stack)` (vanilla trident behavior) and set the spawned entity's
  `pickup = CREATIVE_ONLY`. So on release the held stack was destroyed and the only representation of
  the weapon in the world was the flying entity. There was no shaft to stay behind because the item
  had been removed from the hand entirely.

Together: the item vanished from the hand and the full-weapon mesh flew away. That is exactly the
reported bug — "the ENTIRE TRIDENT BODY travels toward the target."

---

## 2. Existing Deployment Architecture (before this phase)

The Primordial Trident is one item class behind nine registrations, thrown by a vanilla
charge-and-release:

- **`PrimordialTridentItem extends TridentItem implements GeoItem`** — held weapon; GeckoLib item
  renderer loops the `IDLE` clip on the full mesh. `releaseUsing` was vanilla's: on a valid charge it
  removed the stack from the inventory and spawned the strike entity (`pickup = CREATIVE_ONLY`).
- **`TridentStrikeEntity extends ThrownTrident implements GeoEntity`** — the projectile; vanilla
  flight/hit/loyalty-return physics plus a GeckoLib body and the Aspect on-hit effects. It carried a
  `tridentStack` copy and, on return, gave a trident back to the player (`getInventory().add` /
  `spawnAtLocation`, with an instabuild branch) — the standard vanilla "loyal trident comes back to
  your inventory" model.
- **`TridentStrikeModel extends DefaultedEntityGeoModel`** — the entity's model; pointed at the full
  `primordial_trident` geo, shared animations `duality:primordial_trident`.
- **`PrimordialTridentItemModel extends DefaultedEntityGeoModel`** — the held item's model; the same
  full `primordial_trident` geo (entity-side asset paths, shared by both renderers), per-Aspect
  texture override.
- **`TridentGeoModelFactory`** (namespace `duality_trident`) — the custom `BakedModelFactory` that
  bakes the poly_mesh geos; it *rejects* any render bone that lacks a poly_mesh, carries a rest
  rotation, or has zero quads.

The rig is 11 bones in a flat array with `parent` references. `ROOT` is a meshless control bone and
the sole top-level bone. **Player side:** `SHAFT → ROOT`, `POMMEL → SHAFT`. **Head side:**
`CORE → ROOT`, `HEAD → CORE`, `PRONG_L/C/R → CORE`, `PRONG_*_TIP → PRONG_*`.

The two throw-return concepts inherited from vanilla — *the item leaves the hand* and *an item is
given back on return* — are precisely what made "only the head flies" impossible.

---

## 3. Why the Entire Weapon Was Moving

The entity's model resource **was** the full weapon geo. A GeckoLib entity renders its `GeoModel`'s
baked model at the entity's position with the entity's motion applied to the whole armature. Since
that armature was all 11 bones, the shaft and pommel bones moved with the projectile like any other
bone. There was no notion of "head subtree flies, shaft subtree stays" — there was one armature and
it was the whole weapon, attached to a moving projectile. Compounding it, the held stack was removed
on release, so there was no second render (no shaft) left in the hand to stay behind. The weapon did
not "detach"; it "was thrown, whole."

---

## 4. New Head-Only Architecture

The fix is a **tethered head**: the item never leaves the hand, and the flight is only the head.

- **The rig is partitioned into two strict subset geos**, both derived mechanically from the one
  locked source by a re-runnable generator (`build/tmp/pt_geo_split.py`) that deep-copies the exact
  bone objects — pivots, poly_meshes, UVs, everything — and only (a) filters the flat `bones` array
  by name and (b) renames the geometry identifier. Nothing is authored or edited:
  - `primordial_trident_head.geo.json` — `geometry.primordial_trident_head`, **9 bones / 8 mesh**:
    `ROOT, CORE, HEAD, PRONG_L, PRONG_C, PRONG_R, PRONG_L_TIP, PRONG_C_TIP, PRONG_R_TIP`. No
    SHAFT/POMMEL. Rendered by the flying strike entity.
  - `primordial_trident_shaft.geo.json` — `geometry.primordial_trident_shaft`, **3 bones / 2 mesh**:
    `ROOT, SHAFT, POMMEL`. No head bones. Rendered in-hand while deployed.
  - `ROOT` (meshless control bone) is the **only** shared bone, so animation channels that key ROOT
    (e.g. `SPIN`'s full-turn sweep) still have their target in both subsets.
- **The item is the shaft-in-hand ↔ head-in-flight tether.** Two NBT tags on the one stack:
  `Deployed` (boolean) and `StrikeId` (the flying head's UUID). The stack **never leaves the hand**:
  on throw it is flagged deployed and tethered to the head's UUID instead of being removed. Because
  one stack exists throughout and there is never a give-back, **no return path can ever mint a second
  trident** — the whole duplication surface of the vanilla loyalty model is gone.
- **Two renders coexist every frame while deployed**: the held shaft (in the hand) and the flying
  head (at the projectile). GeckoLib caches one `BakedGeoModel` per `ResourceLocation`, so a single
  shared model with per-render bone-hiding cannot show both partitions simultaneously — hence the two
  subset files are **technically required**, and this is why a separate head asset exists (see §7).
  They remain strict subsets, not copies: head (8 mesh bones) + shaft (2 mesh bones) = **exactly the
  full rig's 10 mesh bones**, so the mesh payload is partitioned, never duplicated.

Nothing about damage, cooldown, target selection, Water/Soaked, or the Aspect systems changed. No
new VFX. The flight physics, the hit, and the loyalty homing are still the inherited vanilla trident.

---

## 5. Components Represented by the Strike Entity (what flies)

`TridentStrikeEntity` renders `primordial_trident_head` — **the detachable head only**:

- `ROOT` (shared meshless control bone — animation target, no geometry)
- `CORE` (the hub / central core the head hangs from)
- `HEAD` (central head geometry)
- `PRONG_L`, `PRONG_C`, `PRONG_R` and their tips `PRONG_*_TIP`

It **does not** contain SHAFT, POMMEL, the player-side coupling, the full weapon mesh, the player
hand/transform, or the item stack as a visual. Its `tridentStack` field is a **copy kept only for the
enchantment damage bonus and the Aspect id** (read in `onHitEntity` and to seed the synched
`ASPECT_ID`) — it is never given to a player and never dropped, because the real stack never left the
hand. State it owns (all server-decided, minimal): `STATE` (FLYING / RETURNING / REASSEMBLING),
`ASPECT_ID`, `flightOver`, `reassemblingTicks`, plus owner/target via the inherited `ThrownTrident`.

---

## 6. Components Remaining Player-Held (what stays)

While deployed the held stack renders `primordial_trident_shaft` — **the player side only**: `ROOT`,
`SHAFT`, `POMMEL`. The shaft remains in the hand, owned by the player, visible in first person
(Phase 2.6 first-person transforms unchanged), and is what a second detach is refused against until
the head returns. The item's tether state is minimal and non-duplicative: `Deployed` +
`StrikeId` on the one stack. When not deployed the held item renders the **full** `primordial_trident`
weapon exactly as before — the head-only behavior is scoped strictly to the deployed window.

---

## 7. Renderer Changes

- **`TridentStrikeModel`** — model subpath changed `primordial_trident` → `primordial_trident_head`
  (constructor `super(...)` resource). `withAltAnimations` still points at the shared
  `duality:primordial_trident` animation set (unchanged). `turnsHead = false` unchanged. The class
  now renders the head subset and can never drag the shaft, by construction.
- **`PrimordialTridentItemModel`** — added a per-frame, renderer-aware override of
  `getModelResource(PrimordialTridentItem, GeoRenderer<PrimordialTridentItem>)` — the overload
  `GeoRenderer.defaultRender` actually calls. It reads the live stack off the `GeoItemRenderer`
  (`getCurrentItemStack()`); if that stack `isDeployed`, it returns the precomputed `shaftModel`
  (`primordial_trident_shaft`), otherwise it defers to `super` (the full weapon). The per-Aspect
  `getTextureResource` override is unchanged. Selection is per-*stack* and per-*frame*, so a deployed
  and an idle trident held by different players render correctly and independently.

**Why a separate head asset is technically necessary (documented per the brief):** the head-only
strike render and the shaft-only in-hand render must both appear **on the same frame** while
deployed. GeckoLib caches exactly one `BakedGeoModel` per model `ResourceLocation`; a single shared
model toggled with bone visibility resolves to one cached armature and therefore cannot present two
different bone partitions simultaneously. Two `ResourceLocation`s → two cached baked models → the two
renders never share state and cannot cross-contaminate. The files stay strict subsets of the one
locked source (partition, not copy), so this introduces no geometry duplication.

The `duality_trident` namespace routes both new geos through the existing `TridentGeoModelFactory`
poly_mesh baker, whose invariants (every render bone has a poly_mesh, no rest rotation, non-zero
quads) both subsets satisfy — the meshless `ROOT` is a control bone, not a render bone.

---

## 8. Animation State Changes

**No animation clip was authored or edited.** Both models still bind the shared
`duality:primordial_trident` set, which keys all eleven rig bones. GeckoLib's `crashIfBoneMissing()`
is `false` by default, so when the shared set is applied to the 9-bone head subset the keyframes
targeting the absent `SHAFT`/`POMMEL` bones are silently skipped and the head's own channels
(`ROOT`, `CORE`, `HEAD`, `PRONG_*`) drive it exactly as authored. The head therefore plays
`DETACH → SPIN → IMPACT → RETURN → REASSEMBLE`, and the shaft never participates in the autonomous
translation because the shaft bones are not in the flying entity at all. The strike entity's
client controller still derives the `SPIN` loop from the synched `FLYING` state and fires the
one-shots (`DETACH`, `IMPACT`, `RETURN`, `REASSEMBLE`) from server triggers, unchanged.

---

## 9. Return Logic

Only the head returns; the shaft was never gone. The state machine in `TridentStrikeEntity.tick()`:

- **FLYING → RETURNING** once `flightOver` (an entity hit, or grounded past
  `GROUNDED_RETURN_DELAY_TICKS`) if the owner can receive it; otherwise `endStrike()` (see §10).
- **RETURNING** homes with the vanilla Loyalty-III profile (rise toward the eye line, damp velocity,
  accelerate along the line to the owner). On arrival (`distanceToSqr(owner) < 2.25`) it calls
  `arrive()`.
- **`arrive()` was rewritten**: it now *only* transitions to REASSEMBLING, sets `pickup = DISALLOWED`,
  resets `reassemblingTicks`, triggers the `REASSEMBLE` flourish and plays the sound. **All give-back
  is removed** — no `getInventory().add`, no `spawnAtLocation`, no instabuild branch. There is nothing
  to give back: the shaft is already in the hand.
- **REASSEMBLING** holds the head in formation in front of the hand for `REASSEMBLING_TICKS`, then
  `endStrike()`.
- **`endStrike()`** (new, replaces the old `dropAndDiscard()`): `clearOwnerDeployFlag()` then
  `discard()`. `clearOwnerDeployFlag()` scans the owner's inventory for the exact stack whose
  `StrikeId` equals this entity's UUID and clears its deploy flag, so the held weapon re-arms to the
  full mesh the moment the head is home. After a clean return the entity terminates, the held trident
  idles as the full weapon again, the head animation resets, and the shaft is unchanged throughout.

`tryPickup(Player)` now returns `false` unconditionally (the head is a projection of a weapon that
never left the hand; collecting it would mint a second trident), and `isPickable()` stays `false`.
`getPickupItem()` is retained (it returns `tridentStack.copy()`) solely because `AbstractArrow`'s
abstract contract requires it and `onHitEntity` reads the stack for the enchant bonus — it is never
handed to a player.

---

## 10. Edge-Case Handling

Every non-clean ending converges on one uniform, minimal self-heal rather than a special case per
path. The invariant: **a deployed stack whose head is no longer a live entity in this level re-arms
itself.**

- **Owner dies / logs out / spectates / changes dimension; head's chunk unloads; strike discarded
  without a clean return; server↔client desync.** In every case the tethered strike entity is no
  longer present-and-alive in the owner's level. `PrimordialTridentItem.inventoryTick` (server-side,
  deployed stacks only) looks the head up by `StrikeId` via `ServerLevel.getEntity(UUID)`; if it is
  absent or not alive, it calls `clearDeployed(stack)`. The shaft can never be stuck head-less.
- **Owner unreachable at the moment of transition.** `tick()` calls `endStrike()` directly at the
  FLYING→return and RETURNING/REASSEMBLING owner-gone checks; `endStrike` clears the flag if the owner
  is reachable, and `inventoryTick` is the backstop when it is not. Both are idempotent.
- **Second detach while a head is already out.** `releaseUsing` gates on `isDeployed(stack)` on
  **both** sides (the flag syncs to the client), so client and server agree the re-throw is a no-op
  until the head returns.
- **Trident breaks on the throw.** `markDeployed` is guarded by `!stack.isEmpty()`, so a stack that
  `hurtAndBreak` emptied is never flagged; the head simply flies once and vanishes with no give-back
  (see §15).
- **Target dies / becomes invalid; return begins while the target is gone.** Unchanged from the
  inherited flight — the head's `findHitEntity` only hits while FLYING, and the return is owner-homing,
  independent of the target.
- **Entity saved mid-flourish and reloaded.** `readAdditionalSaveData` clamps the restored state and
  documents that a resumed REASSEMBLING entity ends via `endStrike()` (or `inventoryTick`); no path
  mints a stack on load.

---

## 11. Tests

New suite **`TridentHeadOnlyDeploymentTest`** ("Primordial Trident head-only deployment (Phase
2.65)") — 11 tests. Following the established Duality pattern for item/entity code that **cannot be
instantiated headless** (documented in `AethernoxBowResourceWiringTest`: touching these classes
throws `ExceptionInInitializerError: Not bootstrapped`, and `Bootstrap.bootStrap()` then fails on
Forge's event bus, reachable only in a running game — forbidden this phase), the suite proves the
architecture two ways: **structural** (Gson-parsed geometry) and **source-contract**
(`Files.readAllBytes` + `contains`/regex). Mapped to the eight required proofs:

1. **Strike entity represents the detached-head state** — head geo == the HEAD subtree exactly, with
   identifier `geometry.primordial_trident_head`.
2. **Strike entity does not claim/render shaft state** — head geo contains no `SHAFT`/`POMMEL` bone.
3. **Shaft remains player-owned/held** — `PrimordialTridentItemModel` source has the renderer-aware
   `getModelResource(... GeoRenderer<PrimordialTridentItem> renderer ...)` selecting
   `primordial_trident_shaft` via `getCurrentItemStack` + `isDeployed`; and the shaft geo == the
   SHAFT subtree exactly, with no head bones.
4. **Deployment creates the correct strike representation** — item source spawns
   `new TridentStrikeEntity(level, player, stack)`, has the `if (isDeployed(stack)) { return;` gate,
   `markDeployed(stack, strike.getUUID())`, and **no** `getInventory().removeItem(stack)`.
5. **Return terminates the strike entity correctly** — entity source has `endStrike` /
   `clearOwnerDeployFlag` / `clearDeployed`, `tryPickup` regex → `return false`, and **no**
   `getInventory().add` / `spawnAtLocation` give-back.
6. **Item state returns to idle after return** — item source has `inventoryTick`, the
   `getEntity(strikeId)` lookup, and `clearDeployed(stack)` self-heal.
7. **No full-weapon render path used by `TridentStrikeEntity`** — `TridentStrikeModel` source
   regex-matches `super(... "primordial_trident_head")` and contains no `"primordial_trident_shaft"`.
8. **Existing Trident tests remain green** — full geo untouched (`geometry.primordial_trident`,
   11 bones), asserted here and by the pre-existing suites still passing.

Plus a **head-component / quality contract**: head ∪ shaft == the full rig, head ∩ shaft == `{ROOT}`
(disjoint but for the shared control bone), every kept bone's per-bone triangle count equals the
source's, and the triangle sum is preserved — proving the two files are a **duplication-free
partition** of the locked mesh (not a whole-weapon copy). Each subset is also validated for
poly_mesh well-formedness (mirroring `TridentAssetIntegrityTest`), self-contained parent chains, and
delivery into `build/resources/main`.

**Runtime honesty:** proofs 4/5/6 assert the code paths are *present and the defect lines are gone*,
not that they were *observed executing in a live client* — headless execution of these classes is
impossible here, and realtime verification is out of scope by explicit instruction. The structural
partition proof is a true executable proof; the wiring proofs are contracts on the source.

---

## 12. Test Results

`./gradlew test --tests "*Trident*"` → **BUILD SUCCESSFUL**. Per-suite, from the JUnit result XMLs:

| Suite | tests | failures | errors | skipped |
|---|---|---|---|---|
| Trident Aspect registry (`TridentAspectRegistryTest`) | 5 | 0 | 0 | 0 |
| Primordial Trident exported assets (`TridentAssetIntegrityTest`) | 12 | 0 | 0 | 0 |
| **Primordial Trident head-only deployment (`TridentHeadOnlyDeploymentTest`)** | **11** | **0** | **0** | **0** |
| Trident poly_mesh conversion (`TridentMeshQuadsTest`) | 13 | 0 | 0 | 0 |
| **TOTAL** | **41** | **0** | **0** | **0** |

`./gradlew compileJava` → **BUILD SUCCESSFUL** (only pre-existing deprecation warnings in
`Duality.java`, `SkillProjectile.java`, `ModItems.java`; no trident files). `compileTestJava`
recompiled the entire test source set with no errors, so no other test class was broken. Proof #8
(existing trident tests green) holds.

---

## 13. Files Changed

**Created (assets):**
- `src/main/resources/assets/duality_trident/geo/entity/primordial_trident_head.geo.json` — head
  subset, 9 bones / 8 mesh, 706,069 bytes.
- `src/main/resources/assets/duality_trident/geo/entity/primordial_trident_shaft.geo.json` — shaft
  subset, 3 bones / 2 mesh, 243,151 bytes.

**Created (tooling, gitignored under `build/`):**
- `build/tmp/pt_geo_split.py` — one-shot, re-runnable subset generator (deep-copies exact bones,
  filters by name, renames identifier; asserts the head∪shaft == full and head∩shaft == {ROOT}).

**Created (test):**
- `src/test/java/com/ember/duality/trident/TridentHeadOnlyDeploymentTest.java` — 11 tests (§11).

**Edited (main):**
- `src/main/java/com/ember/duality/trident/PrimordialTridentItem.java` — `Deployed`/`StrikeId` NBT
  helpers (`isDeployed`, `getStrikeId`, `markDeployed`, `clearDeployed`); `releaseUsing` reworked
  (deployed-gate; removed `getInventory().removeItem` and the `CREATIVE_ONLY` pickup; keep stack in
  hand + `markDeployed`); added `inventoryTick` self-heal.
- `src/main/java/com/ember/duality/trident/TridentStrikeEntity.java` — ownership javadoc rewrite;
  `arrive()` rewritten (give-back removed); `dropAndDiscard()` → `endStrike()` +
  `clearOwnerDeployFlag()`; `tryPickup` → `return false`; save/load comment updated. `onHitEntity`,
  flight physics, and damage untouched.
- `src/main/java/com/ember/duality/trident/client/TridentStrikeModel.java` — model subpath →
  `primordial_trident_head`; javadoc updated.
- `src/main/java/com/ember/duality/trident/client/PrimordialTridentItemModel.java` — added the
  renderer-aware `getModelResource` override + `shaftModel` field; javadoc updated.

---

## 14. Files Intentionally Untouched

- `src/main/resources/assets/duality_trident/geo/entity/primordial_trident.geo.json` — the locked
  full mesh (11 bones); the subsets are derived from it, it is the source of truth (verified
  unchanged: `geometry.primordial_trident`, 11 bones, 992,501 bytes).
- `src/main/resources/assets/duality/models/item/*_trident.json` — the nine aspect item models,
  including the **Phase 2.6-locked** `firstperson_*` display transforms.
- `TridentGeoModelFactory`, the shared `duality:primordial_trident` animation set, the trident
  renderer, `TridentAspect*` (registry/behavior), sounds, damage/cooldown/target-selection logic.
- All Blender source (`primordial_trident_base.blend`, `primordial_trident_animation.blend`).
- Everything outside the Primordial Trident: Warden Dragon and all unrelated weapons/systems.
- No VFX added (Phase 2.7). No Water gameplay added. No Git commit or push.

---

## 15. Known Limitations

- **Runtime-behavioral coverage is by structural + source contract, not a live client.** The
  headless "Not bootstrapped" wall makes in-game execution of the item/entity unreachable in tests,
  and realtime verification was excluded by instruction. Proofs 4/5/6 assert the code is wired
  correctly and the defect lines are absent; they do not observe a running strike. A future in-game
  pass (Phase 2.7+) should confirm the visual detach/return once VFX land.
- **Shared animation authored on the full rig.** The head subset plays its own channels correctly
  (shaft channels are inert), but the clips were authored against the 11-bone rig. Any fine head↔shaft
  relative-motion polish (exact head pivot/offset during flight, seat alignment on reassembly) is a
  presentation concern deferred to the animation/VFX phase, not a correctness issue — the shaft
  provably never translates because it is not in the flying entity.
- **A trident that breaks on the throw** (durability hits zero via the unchanged vanilla
  `hurtAndBreak`) is never flagged deployed, so its head flies once and vanishes with no re-seat —
  the intended "last throw of a breaking weapon," with no crash and no orphaned flag.
- **A stack dropped as a world item while its head is out** renders the shaft-only subset on the
  ground until it is picked up; `inventoryTick` only heals stacks held in an inventory. On pickup the
  next server tick finds the head absent and re-arms it to the full weapon. Cosmetic and transient.
- **Pre-existing latent vanilla interaction** in `ThrownTrident.tick()`'s Loyalty handling is
  inherited unchanged and out of scope for this phase; the head-only path does not depend on it.
