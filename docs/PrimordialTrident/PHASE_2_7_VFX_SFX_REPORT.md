# PHASE 2.7 — Primordial Trident Universal VFX + SFX

**Scope:** Presentation only. Give the ONE trident platform a shared visual/audio *language* whose only
per-Aspect variable is **character** — one tinted core mote in the Aspect's own accent colour plus one
element-signature vanilla particle — across the weapon's whole state machine (DORMANT, COMMAND, DETACH,
ACTIVE/flight, IMPACT, RETURNING, REASSEMBLING). Nine identities, one platform. No gameplay was added,
changed, or balanced.

**Standing constraints honored:** Forge 1.20.1 / Java only; no Mixins, PlayerAnimator, reflection, or
Fabric; no Forge/GeckoLib version change; no new particle or audio framework; no second weapon
framework. **Phase 2.65 head-only deployment is LOCKED and untouched** — the player still holds
SHAFT+POMMEL, the `TridentStrikeEntity` is still HEAD-ONLY, the item still stays in hand via the
existing `Deployed`/`StrikeId` tether (no `removeItem`, no give-back, no duplicate stack). No Water
gameplay was redesigned; Soaked was not finalized; no DoT / lightning gameplay / new reactions were
added. **No `LightningBolt` entity, ever.** No dynamic lights, no particle spam, no world scans, no
unbounded chains, no persistent storm. Only Primordial Trident files were touched; **Warden Dragon and
its assets were not opened.** **No Git commit, push, reset, or clean performed.**

**Verification method:** **Automated, headless — comprehensive and green.** `./gradlew compileJava`
(clean) and the full `./gradlew test` (**1461 tests, 0 failures, 0 errors**) both pass, including the
new `TridentVfxProfileTest` (**12 tests**) and every pre-existing trident/sound suite. The VFX
vocabulary class is bootstrap-free by construction, so its data and performance budget are exercised for
real headless; the state→emission wiring and the "no LightningBolt / no client double-emission" contract
are pinned against the source the item and entity compile from (those classes throw `Not bootstrapped`
in a plain unit test, the same wall every trident suite hits). **Live in-client verification was not
performed this pass** — it requires an interactive GPU client and the out-of-repo refmap init; a manual
checklist is provided in §19 rather than faked. The headless limits are stated honestly in §16 and §19.

---

## 1. Objective

Turn a single weapon into nine that *read* as nine, using presentation alone. Before this phase the
trident's only feedback was one vanilla `END_ROD` idle mote on the flying head and a `SPLASH` on hit —
identical for every Aspect, and silent about which element the weapon was. Phase 2.7 gives each Aspect a
distinct colour and particle signature across every beat of its lifecycle, and gives the platform a small
roster of composed sounds, without adding a single line of gameplay.

---

## 2. Design Philosophy — "one language, nine accents"

The Aspect's *character* is exactly two things and no more:

1. **Colour** — a tinted core mote (`DustParticleOptions`) drawn straight from `TridentAspect.accentColor()`,
   the same 0xRRGGBB the tooltip name and the Water texture already use. One canonical trident colour.
2. **Element signature** — one vanilla particle per element (`Signature`), resolved lazily at emit time.

Everything else — the counts, the cadence, the state machine, the geometry, the sounds' mechanical
layers — is **shared**. This is configuration, not a class hierarchy: nine rows in one table. There is
no per-Aspect class, no abstraction layer, and nothing to subclass when Fire lands in a later phase.

---

## 3. VFX Transport Decision

All emissions go through **`ServerLevel.sendParticles(...)`**, chosen over the mod's `VFXAPI`/`VFXManager`
for three reasons: (a) it auto-replicates to every tracking client, so it is multiplayer-safe and needs
no new packet; (b) it is server-authoritative, matching the trident's existing pattern (`hurtEnemy`
already emits `SPLASH` this way and works in-game); (c) `VFXManager` dispatches over the Forge event bus,
which is integrated-server-only and would not reach a dedicated server's clients. There is **no client
`addParticle`** anywhere in the trident VFX path, so an emission can never be doubled.

---

## 4. The Shared VFX Vocabulary — `TridentAspectVfx`

New file: `src/main/java/com/ember/duality/trident/TridentAspectVfx.java`. A `final` class with a private
constructor — a pure vocabulary, holds no state. It exposes:

- `enum Signature { WATER … WIND }` with a `particle()` resolver.
- `hasProfile(String path)`, `signatureFor(TridentAspect)` (null-safe, defaults to `WATER`).
- `rgb(int accent)` → normalized `float[3]` (pure maths).
- Six bounded emit methods, one per beat: `emitDormant`, `emitCommand`, `emitDetach`, `emitTrail(…,
  boolean returning)`, `emitImpact`, `emitReassemble`.
- Named `int` budget constants (§10) so the test can pin them.

**Bootstrap-free by construction:** the per-Aspect table maps a `String` path to a `Signature` enum, and
the enum resolves to a concrete `ParticleTypes` value *only inside* the emit methods (which run in-world).
No static `ParticleTypes` field exists, so the table and its colour maths load headless for the unit tests.

---

## 5. The Colour Seam

`coreDust(aspect)` builds a `DustParticleOptions` from `rgb(aspect.accentColor())` (1.20.1 takes a
`org.joml.Vector3f` + a float scale). This is the single seam where an Aspect becomes a colour, reused by
every beat, so the whole weapon reads as **one object in one colour** — never a full-weapon neon glow.
The metal stays metal: glow originates only from the core mote, the short-lived element signature, and
the bounded bursts.

| Aspect | accentColor | Aspect | accentColor |
|---|---|---|---|
| Tideborn (Water) | `0x3FD8FF` | Verdant (Nature) | `0x5ACB54` |
| Emberheart (Fire) | `0xFF6A2A` | Dawnpiercer (Light) | `0xFFF2B0` |
| Worldshard (Earth) | `0xA0784A` | Voidreaver (Darkness) | `0x6A4A9C` |
| Stormcall (Lightning) | `0xF3E14A` | Skydancer (Wind) | `0xB8E8E0` |
| Frostveil (Ice) | `0xA8E6FF` | | |

---

## 6. Element Signatures — the nine

Each element's signature is one vanilla particle, deliberately resolved only at emit time:

| Element | Signature particle | Element | Signature particle |
|---|---|---|---|
| Water | `SPLASH` | Nature | `HAPPY_VILLAGER` |
| Fire | `FLAME` | Light | `END_ROD` |
| Earth | `POOF` | Darkness | `PORTAL` |
| Lightning | `ELECTRIC_SPARK` | Wind | `CLOUD` |
| Ice | `SNOWFLAKE` | | |

The nine are distinct (proven by test), so no two elements share a character.

---

## 7. State → Emission Map

The emissions are wired to the **existing** Phase 2.65 state machine — no new states were invented:

| State / event | Beat | Emission | Where wired |
|---|---|---|---|
| Held, idle | DORMANT | `emitDormant` — 1 core mote, throttled 1/60t | `PrimordialTridentItem.inventoryTick` |
| Charging | COMMAND | `emitCommand` — 1 core mote every 2t | `PrimordialTridentItem.onUseTick` |
| First flight tick | DETACH | `emitDetach` — bounded burst, core + signature | `TridentStrikeEntity.tick` (tick==1) |
| FLYING | ACTIVE trail | `emitTrail(returning=false)` — core + signature | `TridentStrikeEntity.tick` (every 2t) |
| RETURNING | ACTIVE trail | `emitTrail(returning=true)` — core only (calmer) | `TridentStrikeEntity.tick` (every 2t) |
| onHit | IMPACT | `emitImpact` — bounded, element-flavoured burst | `TridentStrikeEntity.onHitEntity` |
| Arrival | REASSEMBLE | `emitReassemble` — converging core flourish | `TridentStrikeEntity.arrive` |

The old single `END_ROD` idle mote and the raw `SPLASH`-on-hit were replaced by this per-Aspect vocabulary.
The melee `hurtEnemy` `SPLASH` burst was left as-is (Water melee feedback, out of this phase's scope).

---

## 8. Independent Head Rotation (HARD REQUIREMENT)

Satisfied by the Phase 2.65 architecture with **no rig or animation change** in this phase. The head is a
separate entity (`TridentStrikeEntity`) that plays the looping `SPIN` clip while it flies; the shaft the
wielder still holds loops `IDLE` independently in the item renderer. The head therefore rotates on its own
axis, fully decoupled from the held shaft — not faked by rotating the whole item. Phase 2.7 only attaches
VFX/SFX to those already-independent motions.

---

## 9. No LightningBolt — Stormcall's spectacle

Stormcall (Lightning) is `ParticleTypes.ELECTRIC_SPARK` — a particle, not an entity. `TridentAspectVfx`
references no entity type at all, and `TridentStrikeEntity` deliberately omits vanilla `ThrownTrident`'s
Channeling block (which summons a real `LightningBolt` under a thunderstorm). Both files name
"LightningBolt" *in prose only*, to document why one is never spawned; the test guards the two tokens that
would actually summon one (`new LightningBolt`, `LIGHTNING_BOLT`), never the word. No fire-setting,
block-breaking, or villager-converting bolt can ever be produced by any Aspect.

---

## 10. Performance Budget & Enforcement

Every emission is bounded and every cadence throttled, with named constants the test pins:

| Constant | Value | Meaning |
|---|---|---|
| `DORMANT_PARTICLES` / `DORMANT_INTERVAL_TICKS` | 1 / 60 | ≤1 idle mote per 60 ticks (spec idle ceiling) |
| `COMMAND_PARTICLES` / `COMMAND_INTERVAL_TICKS` | 1 / 2 | 1 charge mote every 2 ticks |
| `TRAIL_PARTICLES` / `TRAIL_INTERVAL_TICKS` | 2 / 2 | ≤2 trail particles every 2 ticks |
| `DETACH_PARTICLES` / `IMPACT_PARTICLES` / `REASSEMBLE_PARTICLES` | 6 / 6 / 6 | bounded one-shot bursts |

No uncontrolled loops, no infinite lifetimes, no global scans, no dynamic lighting, no persistent storm.
`performanceBudgetsAreBounded` asserts each ceiling and that no count is non-positive.

---

## 11. SFX Architecture — no second framework

Sounds reuse the mod's existing `DeferredRegister<SoundEvent>` in `ModSounds` and the layered-vanilla
convention: **no `.ogg` ships**; each event is composed of layered `minecraft:` events in `sounds.json`
(`"type":"event"`), so it either resolves against the vanilla registry or fails loudly — never resolves to
a missing file. This is the exact pattern the mod's other events use; no audio framework was built.

---

## 12. The Two New Sound Events + 4-place sync

Adding a sound is a 4-place sync, done for both new events:

1. `ModSounds` — `TRIDENT_COMMAND`, `TRIDENT_ATTACK` registered via `register(name)`.
2. `SoundRegistryIntegrityTest.REGISTERED_EVENTS` — both added (the test fails on any drift).
3. `sounds.json` — layered definitions + `subtitle` keys.
4. `en_us.json` — subtitle strings.

`TRIDENT_COMMAND` = `block.conduit.activate` (v0.35 p1.35) + `block.beacon.activate` (v0.25 p1.7) — a
resonant wake. `TRIDENT_ATTACK` = `item.trident.throw` (v0.9 p1.05) + `item.trident.riptide_3` (v0.35
p1.1) — a strike-command launch.

---

## 13. Per-Event Sound Character

The full trident roster and where it fires:

| Event | Character | Fired at |
|---|---|---|
| `trident_command` | resonant wake (conduit+beacon) | charge crosses throw threshold (`onUseTick`) |
| `trident_attack` | strike-command launch (throw+riptide) | release (`releaseUsing`), layered under detach |
| `trident_detach` | mechanical prong-snap | release (`releaseUsing`) |
| `trident_impact` | resonant hit | `onHitEntity` |
| `trident_return` | homing recall | `beginReturn` |
| `trident_reassemble` | re-seat flourish | `arrive` |

Ancient / resonant / mechanical layering throughout — not a generic magic-wand chime. The launch swaps the
raw vanilla `SoundEvents.TRIDENT_THROW` for the composed `TRIDENT_ATTACK`, layered with `TRIDENT_DETACH`.

---

## 14. Networking / Server-Authority

Gameplay stays server-authoritative; presentation rides the existing replication. VFX uses
`sendParticles` (server → tracking clients), so no new packet was added and no per-tick server→client
custom packet was introduced. Sounds use `Level.playSound(null, …)`, which replicates by vanilla. The
`STATE`/`ASPECT_ID` synched-data the head already carries drives the client's SPIN loop; Phase 2.7 added
no synched fields.

---

## 15. Wiring Points (exact)

- `PrimordialTridentItem.onUseTick(...)` — **new override.** COMMAND mote + wake sound during charge,
  gated `!isDeployed(stack)` and server-side only.
- `PrimordialTridentItem.inventoryTick(...)` — DORMANT mote for the held, selected, non-deployed stack,
  inserted *before* the stranded-flag self-heal early-return (which was retargeted from
  `isClientSide || !isDeployed` to `isClientSide`, preserving the self-heal).
- `PrimordialTridentItem.releaseUsing(...)` — launch sound swapped to `TRIDENT_ATTACK` (+ `TRIDENT_DETACH`).
- `TridentStrikeEntity.tick()` — DETACH burst on tick 1; ACTIVE trail every 2t (FLYING/RETURNING).
- `TridentStrikeEntity.onHitEntity(...)` — IMPACT burst (replaced the raw `SPLASH`).
- `TridentStrikeEntity.arrive()` — REASSEMBLE flourish before the reassemble sound.

---

## 16. Tests — `TridentVfxProfileTest` (12)

Data & budget (loaded for real, headless): every Aspect resolves to a non-null signature; the nine are
distinct; null/unknown Aspect degrades to Water; `rgb` decodes and round-trips every accent; every budget
is bounded and positive. Contract (source-pinned): Lightning is `ELECTRIC_SPARK` and no source summons a
bolt; the strike drives detach/trail/impact/reassemble; the item drives dormant/command via `onUseTick`,
gated off while deployed; emissions are server-side `sendParticles` with no client `addParticle`; the
command/attack sounds are the named `ModSounds` events; and the Phase 2.65 head-only contract is
unregressed (still `markDeployed(stack, strike.getUUID())`, still no `spawnAtLocation`/`getInventory().add`).

The `addParticle` and `LightningBolt` guards match the **call form** (`addParticle(`, `new LightningBolt`,
`LIGHTNING_BOLT`), not the bare word, because both appear in explanatory javadoc — a precision fix caught
during the test run.

---

## 17. Test Results

```
./gradlew compileJava           → BUILD SUCCESSFUL (clean; only pre-existing deprecation warnings)
./gradlew test (full suite)     → BUILD SUCCESSFUL — 1461 tests, 0 failures, 0 errors, 19 skipped
  TridentVfxProfileTest         → 12 tests, 0 failures
  (all pre-existing trident + sound suites)  → pass, unregressed
```

---

## 18. Files Changed / Added / Intentionally Untouched

**Added:** `trident/TridentAspectVfx.java`; `test/.../trident/TridentVfxProfileTest.java`.
**Changed (main):** `trident/TridentStrikeEntity.java` (5 emit wirings; the old single `END_ROD` idle
mote replaced by the per-Aspect trail); `trident/PrimordialTridentItem.java` (`onUseTick` added,
`inventoryTick` dormant, launch sound swap); `registry/ModSounds.java` (2 events: `TRIDENT_COMMAND`,
`TRIDENT_ATTACK`); `assets/duality/sounds.json` (the two new events' layered definitions + subtitles);
`assets/duality/lang/en_us.json` (subtitles for the two new events, `trident_command` / `trident_attack`).
**Changed (test):** `SoundRegistryIntegrityTest.java` (6 trident events in `REGISTERED_EVENTS`).
**Intentionally untouched:** the locked rig, geos, and animation set; the Phase 2.65 deployment logic;
`hurtEnemy` melee `SPLASH`; all Water gameplay numbers; **Warden Dragon and every unrelated system.**

---

## 19. Verification Method, Known Limitations & Manual Live-Verification Checklist

**Method:** automated + source-contract, as §17. **Not performed:** live in-client run (interactive GPU
client + out-of-repo refmap init required; not driven in this pass to avoid overspending — no runtime
evidence is claimed). **Headless limits:** unit tests prove the vocabulary's data, the budget, and the
wiring's presence/shape, but cannot prove that particles *appear at the right world position* or that the
layered sounds *sound* right — those are inherently visual/audible.

**Manual checklist (for a dev client, per the project's RCON/SendKeys loop):**
1. Hold a trident and charge — expect a resonant wake sound as the charge crosses the throw point and a
   faint tinted mote gathering at the hand (COMMAND).
2. Idle with the trident held — expect a single tinted mote roughly once per 3 seconds (DORMANT).
3. Throw — expect the launch composite (ATTACK+detach) and a coloured burst as the head leaves (DETACH),
   then a coloured trail in flight (ACTIVE).
4. Hit a mob — expect the element-flavoured impact burst and hit sound (IMPACT).
5. Let it return — expect the calmer core-only trail (RETURNING) and the converging flourish + reassemble
   sound at the hand (REASSEMBLE).
6. Repeat with a second Aspect item (e.g. `fire_trident`) — expect a *different colour and particle*,
   identical mechanics and sounds' mechanical layers.
7. Confirm no `LightningBolt` ever appears for `lightning_trident`, even in a thunderstorm.
