# PHASE 2.11 — Primordial Trident Forensic Audit & Repair

| | |
|---|---|
| **Project** | Duality |
| **Stack** | Minecraft Forge 1.20.1, Java 17, GeckoLib 4.8.4 |
| **Branch** | `checkpoint/elemental-monster-phase` |
| **HEAD** | `dad33afeb5bc18ed7f8995cfdb0426a8ecd79fcb` |
| **Date** | 2026-09-10 |
| **Verification levels used** | SOURCE VERIFIED / TEST VERIFIED / (no live client run this pass — see §25) |

---

## 1. Mission

Perform a full forensic audit of the Primordial Trident implementation, treat previous
phase reports as evidence (not truth), verify every claim against current source,
identify every logical inconsistency / stale path / broken visual path / duplicated
responsibility / dead system / regression risk, then fix only what is provably broken.

Phase 2.11 is an audit/repair phase only. **No Water redesign. No new Aspect gameplay.**

---

## 2. Repository baseline (git snapshot at audit time)

### 2.1 Pre-existing dirty work (preserved untouched)

The working tree contained substantial unrelated Warden Dragon / armor / codex / worldgen
work before this audit. Per the Git-safety mandate: **no `reset`, `clean`, `checkout` of
unrelated files, `restore`, `commit`, or `push` was performed.** All of the following
remain exactly as found:

- `src/main/java/com/ember/duality/wardendragon/**` — Warden Dragon entity, model, renderer, g1 preview
- `src/main/java/com/ember/duality/armor/DualityArmorTier.java`
- `src/main/java/com/ember/duality/client/{ClientBootstrap,ModClientEvents,CodexScreen}.java`
- `src/main/java/com/ember/duality/codex/CodexWeaknessResolver.java`
- `src/main/java/com/ember/duality/data/ModItemModelProvider.java`
- `src/main/java/com/ember/duality/network/ModNetwork.java`
- `src/main/java/com/ember/duality/registry/{ModCreativeTab,ModEntities,ModEntityAttributes,ModItems,ModSounds}.java`
- `src/main/resources/assets/duality/animations/entity/warden_dragon.animation.json` (+2.39M lines)
- `src/main/resources/META-INF/mods.toml`, `build.gradle`, `sounds.json`, `en_us.json`
- `logs/**` (compressed debug logs)
- `docs/WardenDragon/**`, `src/test/java/com/ember/duality/wardendragon/**`, armor / codex / protocol tests

### 2.2 Files touched by this phase (the complete list)

**Product (main):**

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/TridentStrikeEntity.java` | Registered the three one-shot triggerable animations (F1) |
| `src/main/java/com/ember/duality/trident/PrimordialTridentItem.java` | Replaced hardcoded melee `SPLASH` with the Aspect's own signature particle (F2); removed the now-unused `ParticleTypes` import |

**Test:**

| File | Change |
|---|---|
| `src/test/java/com/ember/duality/trident/TridentWholeThrowTest.java` | New test `everyTriggerAnimIsRegisteredAndShipsItsClip` (F3) |

**Docs:** this report.

**Intentionally untouched (trident files that were already correct or intentionally
retained):** client models/renderer/factory, `TridentAspectVfx`, Water behavior,
registry, animation set, item model JSONs, sounds.json, lang, textures, geos.

---

## 3. Current architecture (verified against source)

One platform, nine identities, no empty promises. Phase 2.9/2.10 architecture is intact:

| Layer | File | Role |
|---|---|---|
| Item | `trident/PrimordialTridentItem.java` | ONE `TridentItem` subclass, nine registrations, `getAspect()` per stack; vanilla melee + charge/release throw; GeckoLib item render (IDLE loop) |
| Aspect data | `trident/TridentAspectRegistry.java` | Nine `TridentAspect` records; Water `implemented=true`, eight `false` |
| Aspect behaviour | `trident/TridentAspectBehavior.java` + `WaterTridentAspectBehavior.java` | Per-Aspect gameplay seam; Water the only implementation |
| Event bus | `trident/PrimordialTridentEvents.java` | One `LivingTickEvent` soak sweep, once per second per target |
| Projectile | `trident/TridentStrikeEntity.java` | `ThrownTrident` subclass = the whole thrown weapon; server-authoritative two-state flight |
| VFX | `trident/TridentAspectVfx.java` | Bounded server-side `sendParticles` vocabulary; nine signatures |
| Geo | `assets/duality_trident/geo/entity/primordial_trident.geo.json` | Locked 11-bone Phase 1 mesh, 2024 triangles, 512×512 |
| Mesh factory | `trident/client/TridentGeoModelFactory.java` + `TridentMeshQuads.java` | Custom `BakedModelFactory` for the `duality_trident` namespace; fail-loud poly_mesh → degenerate-quad bake |
| Held model | `trident/client/PrimordialTridentItemModel.java` | Entity-side geo + alt animations, per-Aspect texture |
| Strike model | `trident/client/TridentStrikeModel.java` | Same geo/animations; `turnsHead=false` |
| Strike renderer | `trident/client/TridentStrikeRenderer.java` | Per-Aspect texture, flight pitch, shadow 0.35 |
| Item model JSON | `assets/duality/models/item/primordial_trident.json` (+ 9 children) | `builtin/entity` + `display` block — the only source of held/GUI transform truth |
| Animation set | `assets/duality/animations/entity/primordial_trident.animation.json` | 11 clips: IDLE, COMMAND, DETACH, SPIN, ATTACK_PIERCE/SLASH/DIVE/MULTI, IMPACT, RETURN, REASSEMBLE |
| Sounds | `sounds.json` + `ModSounds` | Six `TRIDENT_*` events, layered vanilla events |
| Lang | `assets/duality/lang/en_us.json` | Nine names/taglines, Water passive + lore, active/unattuned/shared locked lines, six subtitles |

### 3.1 What each of the nine Aspects actually does today

| Aspect | implemented | Behaviour | Gameplay |
|---|---|---|---|
| WATER | true | `WaterTridentAspectBehavior` | Soaked stack, Wet II, slow/attack-speed control, drowning DoT at 3+, disarm at 5+, water arc |
| FIRE … WIND (8) | false | `null` | Honest "not yet attuned": vanilla melee + charge-throw-return only, one `unattuned` tooltip line, no fake effects |
---

## 4. End-to-end throw flow (traced from source)

```
Player right-click (hold)      Player.startUsingItem → use() [vanilla TridentItem]
   │                              └─ onUseTick: TRIDENT_COMMAND sound (first hold tick)
   │                                 TRIDENT_COMMAND / emitCommand VFX (first hold tick)
   ▼
Release (right-click up)       Player.releaseUsing → PrimordialTridentItem.releaseUsing
   │                              └─ charge ≥ THROW_THRESHOLD_TIME: spawn TridentStrikeEntity
   │                                 at (x, eyeY-0.1, z), owner = player, pickup =
   │                                 ALLOWED (survival) / CREATIVE_ONLY (instabuild)
   │                              └─ survival: inventory.removeItem(stack) — the whole
   │                                 weapon left the hand, exactly as vanilla
   │                              └─ playSound TRIDENT_ATTACK at the entity
   ▼
Flight (server tick)           TridentStrikeEntity.tick
   │                              └─ tick==1: triggerAnim DETACH ▸ clip, emitDetach burst
   │                              └─ every TRAIL_INTERVAL_TICKS: emitTrail (forward/return)
   │                              └─ super.tick() = vanilla ThrownTrident physics
   │  entity hit                 └─ onHitEntity: vanilla damage + enchant bonus
   │                                + Aspect.onHit (Water: Wet II + Soaked stack)
   │                                + emitImpact + emitFleshImpactAccent
   │                                + playSound TRIDENT_HIT + TRIDENT_IMPACT
   │                                + triggerAnim IMPACT ▸ clip
   │  block hit / grounded       └─ inGroundTime > GROUNDED_RETURN_DELAY_TICKS
   │                                → flightOver = true
   ▼
Return decision (server)       flightOver && ownerCanReceiveReturn → beginReturn()
   │                              └─ setState(RETURNING), triggerAnim RETURN ▸ clip,
   │                                 playSound TRIDENT_RETURN
   │                              └─ loyalty-III homing shape: rise, damp, accelerate
   ▼
Catch (vanilla)                ThrownTrident.tryPickup via playerTouch
   │                              └─ survival: inventory stack returns (exactly ONE copy)
   │                              ├─ creative: CREATIVE_ONLY → nothing added (kept copy)
   ▼
Owner gone / dead / spectating endStrike(): pickup==ALLOWED → spawnAtLocation(getPickupItem)
                                  → discard(). Creative: drops nothing, just vanishes.
```

### 4.1 Data-flow summary

| Channel | What flows |
|---|---|
| Synched entity data | `STATE` byte (FLYING/RETURNING), `ASPECT_ID` string |
| GeckoLib network | `EntityAnimTriggerPacket` for DETACH/IMPACT/RETURN (server → tracking clients) |
| Server particles | `ServerLevel.sendParticles` — replicates to trackers automatically, never doubled |
| Sound | `level.playSound` / `playLocal` server-side |
| Persistence NBT | `DualityTrident` (stack), `FlightOver` (bool), `TridentState` (byte), `Aspect` (string) |
---

## 5. Vanilla comparison

| Concern | Primordial behaviour | Params | Vanilla parity |
|---|---|---|---|
| `use()` / `onUseTick` | inherited, + charge sound/VFX | — | ✔ |
| `releaseUsing` | copied with ONE substitution (entity class) | charge ≥ `THROW_THRESHOLD_TIME` | ✔ |
| `getUseDuration()` | **inherited** (`TridentItem`, 20 ticks) | — | ✔ |
| `getUseAnimation()` | **inherited** (`UseAnim.SPEAR`) | — | ✔ |
| Projectile creation | `TridentStrikeEntity` replaces `ThrownTrident` | same spawn pos/velocity | ✔ |
| Pickup | entity is `ALLOWED`/`CREATIVE_ONLY`, `tryPickup` vanilla | exact | ✔ |
| Loyalty | homing shape = vanilla Loyalty III (`0.05*3` accel, `0.015*3` rise) | exact | ✔ |
| Durability | `durability(512)`, vanilla `hurtAndBreak` path | — | ✔ |
| Enchantments | compatibility inherited; Channeling deliberately disabled (no LightningBolt) | documented | ✔ (intentional) |
| Entity hit | vanilla `onHitEntity` minus Channeling, + Aspect/VFX/SFX | — | ✔ (intentional) |
| Block hit | vanilla (uses `item.trident.hit_ground`), no custom VFX | — | ✔ |
| Return | `RETURNING` state + vanilla catch | 4-tick grounded delay | ✔ |
| Owner handling | `ownerCanReceiveReturn`, `endStrike` drop-one | — | ✔ (see §18) |
| Dimension / chunk | nothing custom to override — vanilla lifecycle | — | ✔ |
| Despawn/lifetime | vanilla (`ThrownTrident` base fields, entity caps) | — | ✔ |

**Differences from vanilla, all intentional and each documented in code:**
1. Channeling is absent from `onHitEntity` — a Primordial proc is particles/damage, never a real bolt.
2. `isPickable() == false` — you cannot swat the weapon out of the air.
3. `findHitEntity` returns null unless `State.FLYING` — a returning weapon cannot hit again (anti-double-hit guard; documented in code Javadoc).
4. Loyal "always returns" — when the owner is gone the weapon drops exactly one recoverable item.

---

## 6. Old autonomous-head audit

Searched the full tree for: `Deployed`, `StrikeId`, `beginStrike`, `beginReturn`,
`endStrike`, `REASSEMBLE`, `DETACH`, `command`, `autonomous`, `target selection`.

| Symbol | Verdict |
|---|---|
| `Deployed` | **Dead** — zero source references outside historical docs and the Phase 2.9 test that pins its removal (`assertFalse(src.contains("isDeployed"))`) |
| `StrikeId` | **Dead** — zero references |
| `TridentStrikeEntity` | **Still required** — it is now the whole thrown weapon (Phase 2.9+), not a head entity |
| `TridentStrikeRenderer` | **Still required** — renders the thrown whole weapon |
| `beginStrike()` | **Dead** — the throw is vanilla `releaseUsing` + entity constructor |
| `beginReturn()` | **Still required** — private method, the RETURNING transition (`TridentStrikeEntity:219`) |
| `endStrike()` | **Still required** — owner-gone drop-one, retained by name |
| `REASSEMBLING` (state) | **Removed** — save-load clamps any stale byte to RETURNING (`TridentStrikeEntity:373`) |
| `REASSEMBLE` (clip / sound / VFX) | **Retained but dead** — documented *intentional* retention (§26) |
| `DETACH` (clip / sound / VFX) | **Alive** — the launch beat, now actually wired (F1) |
| `COMMAND` (clip) | **Dead but retained** — used only as a sound/VFX name; clip is a latent asset |
| `ATTACK_*` clips | **Dead but retained** — Phase 2.9 dropped the melee-clip playback; assets kept by retention policy |

**Conclusion:** the abandoned head-only system left **no executable gameplay path**. The
retained names are assets or legacy state migrations, not live mechanics.
---

## 7. First-person audit

**Answer to the brief's question — what actually controls the held pose:** the item model
JSON `display` block and nothing else. Verified chain:

- `assets/duality/models/item/primordial_trident.json` → `parent: builtin/entity` with
  `firstperson_righthand/lefthand = rotation [45,0,0], translation [0,2,-1], scale 0.42`.
- `builtin/entity` honors the `display` block per `ItemDisplayContext`; `ItemRenderer`
  applies it **before** the BEWLR draws.
- The BEWLR (`GeoItemRenderer<PrimordialTridentItemModel>`) **adds no transform**.
- `PrimordialTridentItemModel` **has no transform logic**.
- The held animation is **only IDLE** (ROOT yaw wobble ±2°, no pitch/rotation).
- `TridentStrikeRenderer.applyRotations` (the flight pitch) never runs for the held item.

**No transform stacking exists.** The current `[45,0,0]` first-person pose is correct —
shaft straight, ~45° forward, Z rotation 0 (no sideways lean). **LOCKED, no change.**

---

## 8. Projectile audit (the "staff-like" historical bug)

**Historical fix verified present and correct in current source:**

- SPIN clip, ROOT rotation channel is **X-axis** 0→360° across the clip
  (`primordial_trident.animation.json`: rotation values `[x,0,0]`; Y and Z are zero throughout).
- The old Y-axis roll (which spun the prongs edge-on and read as a thin staff) is gone.

**Orientation pipeline for the thrown weapon (no stacking):**
1. Entity yaw — GeckoLib default entity yaw.
2. `TridentStrikeRenderer.applyRotations` — `mulPose(Axis.ZP.rotationDegrees(pitch))`, pitch
   lerped from `xRotO → xRot` (vanilla trident recipe).
3. `TridentStrikeModel` — `turnsHead=false`; the body controller never fights the flight facing.
4. SPIN animation — X tumble on ROOT.

**Mesh geometry was NOT modified.** The audit found no evidence that geometry is the root
cause; transform, orientation, animation axis, model origin, renderer transform and
animation state are all consistent.

---

## 9. Inventory / GUI presentation

Current shipped source (`primordial_trident.json` display block):

| Context | rotation | translation | scale |
|---|---|---|---|
| gui | `[0,0,0]` | `[0,1,0]` | **0.42** ✔ (historical 0.42 retained) |
| firstperson_* | `[45,0,0]` | `[0,2,-1]` | 0.42 |
| thirdperson_* | `[0,0,0]` | `[0,4,-1]` | 0.72 |
| ground / fixed / head | — | — | 0.3 / 0.5 / 0.6 |

- All nine `<aspect>_trident.json` are one-line `parent` children of the shared base → **identical framing by construction**.
- Scale 0.42 in a 64px slot ≈ 27px tall — comfortably inside the slot with margin, no
  neighbouring-slot intrusion, 9-up inventory row consistent for all Aspects.
- **Live 9-slot screenshot check deferred** (headless environment; see §25) — same framing
  for all nine is provable from the resource tree (one shared base + uniform children).
---

## 10. Model architecture

The nine-Aspect architecture still satisfies the "ONE platform" contract:

- One item class, nine registrations (`ModItems.registerTrident`, Aspect → `<aspect>_trident`)
- One strike entity class, one model, one renderer, one mesh, one animation set
- Per-Aspect variance: registry entry (id/colour/texture), texture file, lang key, and (for
  Water) one behaviour object
- No Aspect-specific item/model/renderer classes exist

---

## 11. Aspect audit (nine)

| Aspect | item id | accent | implemented | behaviour | passive tooltip |
|---|---|---|---|---|---|
| WATER | `duality:water_trident` | `3FD8FF` | **true** | `WaterTridentAspectBehavior` | `water_trident.passive` (Drowning Tide) |
| FIRE | `duality:fire_trident` | `FF6A2A` | false | `null` | none (honest `unattuned`) |
| EARTH | `duality:earth_trident` | `A0784A` | false | `null` | none |
| LIGHTNING | `duality:lightning_trident` | `F3E14A` | false | `null` | none |
| ICE | `duality:ice_trident` | `A8E6FF` | false | `null` | none |
| NATURE | `duality:nature_trident` | `5ACB54` | false | `null` | none |
| LIGHT | `duality:light_trident` | `FFF2B0` | false | `null` | none |
| DARKNESS | `duality:darkness_trident` | `6A4A9C` | false | `null` | none |
| WIND | `duality:wind_trident` | `B8E8E0` | false | `null` | none |

All nine: name, tagline, model parent, texture, VFX signature, SFX (shared voice), item id —
verified present. Eight degrade honestly: no fake gameplay, no passive claims, one
`unattuned` info line, shared locked lore line.

---

## 12. Water current-state audit (no redesign)

What Water **actually does today** (all SOURCE VERIFIED):

| Concern | Actual |
|---|---|
| Trigger | Any validated hit — melee (`hurtEnemy`) or thrown impact (`onHitEntity`) — by a `ServerPlayer` owning a water trident |
| State | `duality_water_soaked` counters on WeaponStacks, per target, per wielder UUID; cap 10; window 200 ticks |
| Stack | 1..10, additive per hit (cap proven by GameTest), window refreshes on hit |
| Effect (element) | `ElementAPI` applies Wet II via the standard pipeline (WaterBehavior marks `duality:wet`, clears fire) |
| Effect (control) | −4% move speed / −2% attack speed **per stack**, transient, stable UUIDs, removed first sweep that reads zero |
| Effect (DoT) | 3+ stacks: `1.0 × (1 + stacks/10)` magic damage/second (drowning pressure) |
| Effect (disarm) | 5+ stacks: 5%/sec mainhand drop — players via `player.drop` (creative/spectator/invulnerable skipped), mobs via ItemEntity; exactly one copy, slot emptied in the same expression |
| Cooldown / arc | 15% per hit, 60-tick per-target cooldown → 4.0 magic damage + `ELECTRIC_SPARK` burst |
| VFX | `emitImpact`/`emitFleshImpactAccent` on entity hits; trail; detach; all server particles |
| SFX | `TRIDENT_ATTACK` throw, `TRIDENT_IMPACT` flesh layer, `TRIDENT_RETURN` return, `TRIDENT_HIT` (vanilla) |
| Tooltip | `water_trident.passive` describes Soaked/slow/drown/disarm; `active` line covers charge-throw-return; lore per-Aspect |
| Player feedback | Subtitle lines, particles, sounds, debuffs — all present and wired |

**Contradictions found:** none fatal. One observation (not a bug): the passive's *window*
(10s at full stacks) is not surfaced numerically in the tooltip; the drowning/slippery
thresholds (3 / 5) are described qualitatively ("Stacks slow them, drown them from within,
and can wash the weapon from their grip") rather than numerically. That is a clarity
decision for the Water redesign phase — **not in scope here** and deliberately unchanged.

**Dead wiring found:** none. Every Water code path in this phase's audit was reachable from
a validated hit or the soak sweep.
---

## 13. VFX audit

Audited: `TridentAspectVfx`, the item melee accent, the strike entity's emissions,
`WeaponTrailRenderer`/`ParticleRenderer`/`SpellVFXEngine` (checked for trident usage —
the trident uses none of them), packets and client handlers.

**Emission map (all server-side `sendParticles`, single emission):**

| Beat | Method | Budget | Where |
|---|---|---|---|
| Held idle | `emitDormant` | 1 core mote, throttled | item tick, selected stack, `Player` |
| Charge | `emitCommand` | bounded core mote | item `onUseTick` |
| Launch | `emitDetach` | `DETACH_PARTICLES/2` core + `/2` signature | entity first server tick |
| Flight | `emitTrail` | 1+1 per interval | entity tick every `TRAIL_INTERVAL_TICKS` |
| Entity impact | `emitImpact` | `IMPACT_PARTICLES` total, bounded | `onHitEntity` |
| Entity flesh accent | `emitFleshImpactAccent` | `IMPACT_FLESH_ACCENT_PARTICLES`; CRIT | `onHitEntity` only |
| Melee accent (F2) | signature particle, 4 | bounded | `hurtEnemy`, now per-Aspect |

**Findings:**
- **No duplicate emission.** No `addParticle` anywhere in the trident classes (tests pin it);
  all emission is `ServerLevel.sendParticles`, which replicates to trackers — never doubled.
- **No per-tick spam.** Trail is interval-gated; bursts are one-shot.
- **All loops bounded.** Named constants; tests assert `DETACH ≤ 6`, `IMPACT ≤ 6`,
  `IMPACT_FLESH ≤ 4` (dual 6-budget).
- **No dead-state VFX.** No emission for REASSEMBLE (method retained but uncalled — §6/§26).
- **No sight-blocking.** Single-mote core, small bursts, no persistent full-weapon glow.
- **No global searches**, no world scans — all positions are local.

**F2 was the one defect found in this area:** the melee accent hardcoded `SPLASH` for every
Aspect (a Water identity leak into the shared path). Fixed (see §22).

---

## 14. SFX audit

Audited: `sounds.json` (six `trident_*` definitions), `ModSounds`, `en_us.json`
subtitles, and every `playSound`/`playLocal`/`playSound` call site.

| Event | Composition (all vanilla event layers) | Played at |
|---|---|---|
| `trident_command` | `block.conduit.activate` .35/1.35 + `block.beacon.activate` .25/1.7 | charge start |
| `trident_attack` | `item.trident.throw` .9/1.05 + `item.trident.riptide_3` .35/1.1 | release (at the entity) |
| `trident_detach` | `item.trident.throw` .75/1.15 + `block.chain.break` .4/1.1 + `item.trident.riptide_1` .3/.85 | (registered; clip launch beat is animation-side; not resounded — no double sound with `trident_attack`) |
| `trident_impact` | `entity.player.attack.crit` 1.0/1.15 + `.sweep` .6/1.2 + `.strong` .5/.95 | entity hit — the crisp flesh layer |
| `trident_return` | `item.trident.return` .8/1.15 + `item.trident.riptide_2` .3/1.35 | return start |
| `trident_reassemble` | `item.trident.thunder` .2/1.9 + `block.beacon.deactivate` .35/1.6 + `item.trident.hit_ground` .25/1.8 | **unused** (retained, §6/§26) |

**Findings:**
- No duplicate registrations; `SoundRegistryIntegrityTest` pins all six.
- No missing resources — every layer is a vanilla event already used elsewhere in the mod
  (the integrity suite validates resolvability).
- **Entity hit vs block hit are distinct:** entity = vanilla `TRIDENT_HIT` + composed
  `TRIDENT_IMPACT` (sharp crit transient stack, near-full volume); block = vanilla
  `item.trident.hit_ground` only (dull, no custom layer). Verified wired to that split.
- No looping leaks (all one-shot plays, no `LoopSound`).
- `trident_detach` is registered but the launch does **not** double-play it with
  `trident_attack` — the attack sound carries the launch beat; the detach event stays as a
  retained palette entry (no wall of overlapping trident noises).

---

## 15. Impact audit

Verified the Phase 2.10 impact path is wired **only** to entity hits and is single-path:

- `onHitEntity` (entity hits only) → `TRIDENT_HIT` (vanilla) + `TRIDENT_IMPACT`
  (crisp composed layer) + `emitImpact` + `emitFleshImpactAccent` + `triggerAnim IMPACT`.
- Block hits take the inherited vanilla path (`item.trident.hit_ground`, no custom VFX,
  no custom sound layer) — **no contamination**.
- No duplicate impact sound. No duplicate VFX. No client-side `addParticle`. One
  intentional presentation path per hit type.
- `findHitEntity` returns null while RETURNING — a return-flight cannot re-trigger impact.

---

## 16. Animation audit

Shipped clips (`primordial_trident.animation.json`, format 1.8.0, all 11 bones keyed in
every clip, lengths verified against locked frame counts by `TridentAssetIntegrityTest`):

| Clip | loop | length | Status |
|---|---|---|---|
| IDLE | yes | 1.9667s | Held weapon only; wired (`PrimordialTridentItem`) |
| COMMAND | no | 14f | Latent asset (sound/VFX beat only); retained |
| DETACH | no | 12f | **Alive (F1 fix)** — launch one-shot, now registered+triggered |
| SPIN | yes | 0.9667s | Thrown flight loop; X-axis tumble (see §8) |
| ATTACK_PIERCE / SLASH / DIVE / MULTI | no | 22/20/25/24f | Retained; no longer played (Phase 2.9) |
| IMPACT | no | 6f | **Alive (F1 fix)** — entity-hit one-shot |
| RETURN | no | 18f | **Alive (F1 fix)** — return one-shot |
| REASSEMBLE | no | 14f | Retained; intentionally unwired (§6/§26) |

**F1 was the animation area's real defect:** DETACH/IMPACT/RETURN were *triggered* by the
flight state machine but never *registered* as triggerable on the GeckoLib 4.8 controller
— `tryTriggerAnimation` silently returns false for unregistered names, so the three one-shot
clips never played. Fixed and pinned by a new regression test (F3).
---

## 17. Network audit

Trident networking consists of exactly two mechanisms, both server-authoritative:

1. **GeckoLib `EntityAnimTriggerPacket`** — the DETACH/IMPACT/RETURN animation triggers,
   sent server-side via `triggerAnim` → `PacketDistributor.TRACKING_ENTITY_AND_SELF`.
2. **Synched entity data** — `STATE` byte and `ASPECT_ID` string, written only on
   transitions (server), replicated automatically by vanilla.

No custom trident packets exist in `ModNetwork`'s protocol (its comment documents the
removed strike-gesture packet). **The vanilla-style throw needs no other network**:
`releaseUsing` is a server call, the projectile is a server entity, pickup is vanilla
`playerTouch`, particles are `sendParticles` replication. Gameplay is server-authoritative;
the client only renders synched state and plays server-triggered one-shots. **No stale
entity-ID packets were found** (the GeckoLib trigger packets ride the entity's own ID and
are fire-and-forget; a pre-spawn `triggerAnim` was deliberately avoided — the launch beat
fires on tick 1, after tracking starts, see `TridentStrikeEntity:195-199`).

---

## 18. NBT audit

The full table of Primordial Trident NBT:

| KEY | WRITER | READER | PURPOSE | STILL REQUIRED? |
|---|---|---|---|---|
| `DualityTrident` (compound) | `addAdditionalSaveData` | `readAdditionalSaveData` | The stack copy (enchant bonus + Aspect) surviving save/load | **Yes** |
| `FlightOver` (bool) | same | same | Return trigger across reloads | **Yes** |
| `TridentState` (byte) | same | same (clamped) | FLYING/RETURNING across reloads | **Yes** |
| `Aspect` (string) | same | same (via synched data) | Aspect identity across reloads | **Yes** |
| `Deployed` / `StrikeId` (historical) | — | — | Old head-only tether | **Removed** — zero references, no writer/reader exists |

Item-stack NBT is empty by design — **which Aspect a stack is, is which item it is**
(`getAspect()`), so no stack NBT can go stale. No permanent-lock path exists: `STATE` is
clamped, `FlightOver` is read every tick, and no flag can trap the entity in a non-returning
state.
---

## 19. Duplication / lifecycle audit

Explicit reasoning over every scenario in the brief:

| Scenario | Result |
|---|---|
| Throw (survival) | Stack removed from inventory at release; the thrown entity carries it; return adds exactly one back (`tryPickup`) — GameTest-proven |
| Throw (creative) | `removeItem` skipped, entity `CREATIVE_ONLY`; nothing is added on catch; no duplicate |
| Cancel (release < threshold) | `return` before spawn; stack stays in hand |
| Owner death / gone / spectating | `endStrike()`: drop ONE item (guarded on `pickup == ALLOWED`), discard |
| Dimension change | Owner's `isAlive()` + `ownerCanReceiveReturn` guard; if unreachable → `endStrike()` drop-one. No cross-dimension teleport path that could duplicate |
| Disconnect | Same as owner gone (ServerPlayer removed → owner not receiveable) → drop-one |
| Chunk unload | Entity is a vanilla projectile; chunk unload may despawn it server-side by normal entity rules — the stack left the inventory legitimately and no copy existed anywhere else |
| Projectile despawn | Vanilla lifecycle; same non-duplication guarantee |
| Replace stack while airborne | The entity carries its own `tridentStack` copy — replacing the inventory slot cannot create a second copy |
| Throw while another exists | No gate needed: each throw removes its own stack; two entities carry two distinct stacks |
| Double damage | Return flight suppresses hits (`findHitEntity` null unless FLYING); entity hit sets `flightOver=true` |

**Verdict:** no duplication path, no lost item, no phantom projectile, no permanent NBT
lock. The GameTests (`TridentGameTests`) pin the lifecycle with real entities.

---

## 20. Performance audit

| Check | Result |
|---|---|
| Per-tick world scans | None — all positions local |
| Global entity searches | None in trident code |
| Particle emission | All bounded; trail interval-gated; no uncapped loops |
| Packet spam | 3 one-shot trigger packets per entity lifetime; no per-tick packets |
| Model rebuilds | One `TridentGeoModelFactory` bake per geo load (cached by GeckoLib) |
| Allocations per tick | Negligible (interval-gated emissions) |
| Client/server duplicate work | Server owns all emission/state; client only animates/renderer |
| The soak sweep | One `LivingTickEvent` subscriber gated `tickCount % 20 == 7`, gated again on `contains(soakKey)` before the pruning read — one scheduled tick per affected target |

The weapon is cheap enough for repeated use; nothing scales with world or player count.

---

## 21. Test-quality audit

Audited every trident test suite for false confidence.

| Suite | Tests | What it actually proves | Gap found |
|---|---|---|---|
| `TridentAspectRegistryTest` | 5 | Registry order, id resolution, Water-only-implemented, constants — **real behavioral** | none |
| `TridentAssetIntegrityTest` | 13 | Geo rig, geo format, partition namespaces, all 11 clips present, loop flags, channel shapes, texture presence | **`PLAYED_BY_ENTITY` only proved clips ship — not that the entity wires them** → F3 |
| `TridentVfxProfileTest` | 11 | Signature table + distinctness, budgets ≤ 6, pure colour math, single-emission (`sendParticles` only), command/attack SFX wiring | none for its surface; the animation-registration seam was uncovered → F3 |
| `TridentPresentationTest` | 12 | **Direct Gson over the lang file** — every key a tooltip could render resolves and is non-blank for every Aspect; tooltip structure pinned | none |
| `TridentWholeThrowTest` | 10 (was 9, +1 by F3) | Source-level wiring (throw entity, endStrike drop-one regex, no REASSEMBLING residue, full eleven-bone geo, retained subsets unreferenced) | now also covers triggerable registration |
| `TridentMeshQuadsTest` | 13 | Real poly_mesh data through `toDegenerateCubes` — genuinely behavioral, pumps real geometry | none |
| `TridentGameTests` (main) | — | Water soak ladder, control modifiers, disarm, arc gate, throw lifecycle against real entities on a live server | none |

**False-confidence class found:** the asset suites verified *resource* existence and
*source-string* wiring but not the *cross-file contract* that GeckoLib 4 enforces
(trigger registration). F3 adds exactly that cross-file check and is the safety net that
catches F1 if it ever regresses.
---

## 22. Finding matrix

| # | Finding | Evidence | Severity | Root cause | Fix |
|---|---|---|---|---|---|
| F1 | **DETACH / IMPACT / RETURN one-shot clips never played** | `TridentStrikeEntity` called `triggerAnim("main", TRIGGER_*)` but `registerControllers` registered **no** `triggerableAnim`; GeckoLib 4.8.4 `AnimationController.tryTriggerAnimation` (sources line 374+) returns `false` for unregistered names with no log. Reference convention: `WardenDragonEntity:240-250` registers every trigger. | **P1** (major gameplay/presentation bug — launch/impact/return beats invisible) | Phase 2.9 migration dropped the triggerable registrations | Register the three one-shot `RawAnimation`s (`thenPlay("DETACH"/"IMPACT"/"RETURN")`) via `.triggerableAnim(verb, anim)` on the `main` controller (`TridentStrikeEntity:329-334`) |
| F2 | **Melee identity burst hardcoded `SPLASH` for all nine Aspects** | `PrimordialTridentItem.hurtEnemy` sent `ParticleTypes.SPLASH` unconditionally — Water's identity leaked into the shared melee path | **P2** (visible presentation — wrong element character on 8/9 Aspects' melee) | Water reference implementation leaked into the shared code path | Replace with `TridentAspectVfx.signatureFor(this.aspect).particle()` — same 4-particle budget, Water reads unchanged (its signature *is* splash), each other Aspect now accents in its own element (`PrimordialTridentItem:197-202`) |
| F3 | **False-confidence test gap** — exactly how F1 slipped through | `TridentAssetIntegrityTest.PLAYED_BY_ENTITY` asserted clips merely *exist*, never that the entity *registers* them | **P3** (test quality) | Source-string existence ≠ behavioral wiring | New test `TridentWholeThrowTest.everyTriggerAnimIsRegisteredAndShipsItsClip`: asserts `triggerableAnim(TRIGGER_X, ANIM_X)`, the `RawAnimation.thenPlay("CLIP")` binding, and that the clip ships |
| V1 | SPIN X-axis tumble (staff-bug fix) | SPIN ROOT rotation X 0→360, Y/Z constant 0 | verified | historical fix present | **LOCK — no change** |
| V2 | First-person `[45,0,0]`, no stacking | display block single source; BEWLR adds no transform | verified | correct | **LOCK — no change** |
| V3 | GUI scale 0.42 | shared base + 9 uniform children | verified | correct | **LOCK — no change** |
| V4 | Lightning safety | no `LightningBolt` anywhere; Channeling absent; Lightning = `ELECTRIC_SPARK` | verified | correct | none |
| V5 | Old-system NBT (`Deployed`/`StrikeId`) fully removed | zero source references | verified | removed | none |
| V6 | Duplication/exploit paths | vanilla remove/give-back, `CREATIVE_ONLY`, `endStrike` drop-one, GameTests | verified | correct | none |
| V7 | Entity/block impact distinction | `TRIDENT_IMPACT` entity-only; block = vanilla dull | verified | correct | none |

**Severity scale used:** P0 correctness/exploit/destructive; P1 major gameplay/architecture;
P2 visible presentation; P3 cleanup/maintainability.

---

## 23. Fixes

### Fix F1 — `TridentStrikeEntity` triggerable registration (P1)

```java
private static final RawAnimation ANIM_DETACH = RawAnimation.begin().thenPlay("DETACH");
private static final RawAnimation ANIM_IMPACT = RawAnimation.begin().thenPlay("IMPACT");
private static final RawAnimation ANIM_RETURN = RawAnimation.begin().thenPlay("RETURN");
...
controllers.add(new AnimationController<>(this, "main", 4, this::animationState)
        .triggerableAnim(TRIGGER_DETACH, ANIM_DETACH)
        .triggerableAnim(TRIGGER_IMPACT, ANIM_IMPACT)
        .triggerableAnim(TRIGGER_RETURN, ANIM_RETURN));
```

Keeps the verb→clip separation (gameplay verbs `detach`/`impact`/`return` map to the
shipped clips `DETACH`/`IMPACT`/`RETURN`, matching the Warden Dragon convention). The
controller's `handleAnimationState` gives a registered one-shot priority, then SPIN
resumes after it finishes. No trigger sites changed.

### Fix F2 — per-Aspect melee accent (P2)

`PrimordialTridentItem.hurtEnemy`: `ParticleTypes.SPLASH` → `TridentAspectVfx.signatureFor(this.aspect).particle()`.
The unused `ParticleTypes` import was removed. Water's melee accent is unchanged. Budget
unchanged (4 particles).

### Fix F3 — regression test (P3)

`TridentWholeThrowTest.everyTriggerAnimIsRegisteredAndShipsItsClip` — pins the three
`triggerableAnim(TRIGGER_x, ANIM_x)`, each `ANIM_x` naming its shipped clip via
`thenPlay`, and the clip's presence in the animation file. If any registration is ever lost
again (F1), the suite fails — not *silently* in-game.
---

## 24. Verification (this phase)

- `gradlew compileJava compileTestJava` — **BUILD SUCCESSFUL** (exit 0)
- `gradlew test` — **BUILD SUCCESSFUL** in 1m02s
- **Total: 1475 tests, 0 failures, 0 errors, 19 skipped, 201 suites**
- Trident totals: `TridentMeshQuadsTest` 13, `TridentAspectRegistryTest` 5, `TridentAssetIntegrityTest` 13, `TridentPresentationTest` 12, `TridentVfxProfileTest` 11, `TridentWholeThrowTest` 10 — all **0 failures/errors**
- GameTests remain part of the standard test configuration and are unchanged by this phase's fixes.

Trident files: **SOURCE VERIFIED** (full read of every file in the dependency map).
F1/F2 changes: **TEST VERIFIED** (compile + suite). No claim of live-client verification is
made (see §25).

---

## 25. Live verification

**Not performed.** This environment provides a headless compile/test harness only; a full
client/game launch is not available for a live check. Per the mission rule **"do not fake
runtime verification"**, the live checklists (held pose, thrown silhouette, 9-slot GUI,
charge/throw/impact VFX, Water observability, audible SFX) remain **open for a manual
client pass after merge**.

What can be — and was — verified headlessly instead:

- The held pose chain (single source of truth, no stacking) — source-proven.
- The SPIN X-axis tumble — animation JSON verified numerically (X 0→360, Y=Z=0).
- The nine-slot GUI framing — nine uniform children of one shared base model.
- The sound split (entity vs block) and subtitle registrations — sounds.json + call sites.
- Water's current behaviour — trace against hit → element apply → soak sweep → tooltip.

---

## 26. Remaining risks

| Risk | Detail | Mitigation |
|---|---|---|
| Triggered-clip timing unverified visually | F1 makes the clips *play*; exact duration feel needs eyes | Manual client pass (§25 checklist) |
| `trident_detach` event stays unused by design | Registered event, not played (attack event carries the launch beat) | Documented in §14; no code change |
| Water tooltip clarity | Thresholds/window qualitative, not numeric | Deferred to the separate Water redesign phase (out of scope) |
| GameTests runtime | Live-server suites unchanged this phase; if the harness can't run them in a future environment, the lifecycle pinning needs a separate run | Standard project test gate |
| Animation JSON is one long line | Maintainability (file is a single line, ~58KB) | Pre-existing; format change deferred, low risk |

---

## 27. Retained legacy assets (intentional, per project retention policy)

| Asset | Why retained |
|---|---|
| `primordial_trident_head.geo.json` / `_shaft.geo.json` (duality_trident) | Head-only era subsets; kept on disk, **unreferenced by any code** (pinned by test) |
| `REASSEMBLE` animation clip | Phase 2.65 reassembly flourish; kept, never played |
| `trident_reassemble` sound event + subtitle | Same |
| `TridentAspectVfx.emitReassemble` | Same (method never called in flight) |
| `COMMAND` / `ATTACK_PIERCE/SLASH/DIVE/MULTI` clips | Latent assets; not played by any code path |
| 16×16 per-Aspect item icon textures | Still shipped; the mesh owns every display context, icons are legacy |
| `.pre_reshape` geo snapshot | Source-history artifact on disk |

None of the retained items can execute gameplay. Every one is either asset-only or
source-documented as dormant.

---

## 28. Files changed

**Product**
- `M src/main/java/com/ember/duality/trident/TridentStrikeEntity.java`
- `M src/main/java/com/ember/duality/trident/PrimordialTridentItem.java`

**Tests**
- `M src/test/java/com/ember/duality/trident/TridentWholeThrowTest.java`

**Docs**
- `+ docs/PrimordialTrident/PHASE_2_11_FORENSIC_AUDIT_AND_REPAIR.md` (this file)

---

## 29. Git safety

Pre-existing changes (Warden Dragon entity/model/renderer/animations, armor tier, codex,
creative tab, entities, sounds, worldgen tests, logs, mods.toml, build.gradle, en_us.json,
sounds.json) were **not reset, cleaned, checked out, restored, committed, or pushed**.
They remain exactly as found. No Warden Dragon file was opened for editing; only read-only
reference was made to `WardenDragonEntity` for the GeckoLib trigger convention.

This phase produced only the three files in §28 plus this report. No commit/push was made.

---

## 30. Final PASS/FAIL

| Gate | Result |
|---|---|
| Audit against actual source (not prior reports) | **PASS** |
| Old autonomous-head system has no executable path | **PASS** |
| P0 correctness/exploit findings | **NONE FOUND** |
| P1 findings fixed | **PASS** (F1 — triggerable registration) |
| P2 findings fixed | **PASS** (F2 — per-Aspect melee accent) |
| P3 cleanup/test-quality findings fixed | **PASS** (F3 — regression test) |
| First-person pose / GUI scale / SPIN axis | **LOCKED** (verified correct) |
| Lightning safety | **PASS** |
| Duplication/lifecycle | **PASS** |
| Compile | **PASS** (exit 0) |
| Full test suite | **PASS** (1475 tests, 0 failures, 0 errors) |
| Live/visual verification | **NOT PERFORMED — documented, not faked** |

**PHASE 2.11 RESULT: PASS** (with live-client verification explicitly deferred).