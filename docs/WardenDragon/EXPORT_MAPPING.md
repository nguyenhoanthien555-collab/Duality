# Warden Dragon → GeckoLib Export & Asset Mapping

Phase 2 deliverable. Companion to `INTEGRATION_GAP_REPORT.md`.

Every GeckoLib claim here is taken from the `1.20.1` branch of `bernie-g/geckolib` source, and every
Blender number from a read-only audit of the locked E4 file
(`41c4a596…c497`, 40,192,979 B), verified before and after each read. Two audit scripts produced the
data: `WardenDragon/blender/wd_mc_audit.py` → `wd_mc_audit.json` (actions, bones, meshes,
materials, markers) and `WardenDragon/blender/wd_mc_root.py` → `wd_mc_root.json` (root motion,
channel vocabulary, constraints, rotation modes).

---

## 1. The one constraint that shapes everything

GeckoLib 4.x renders **axis-aligned cubes only**. `loading/json/raw/Bone.java` deserialises
`poly_mesh`, but `cache/object/GeoBone.java` holds only `List<GeoCube> cubes` and
`loading/object/BakedModelFactory.java:146` iterates only `bone.cubes()` — so `poly_mesh` is parsed
and then discarded. The 116,118-triangle sculpt has no representation in this pipeline.

**Consequence for this document:** the *model* is not exportable and is therefore not given an
export recipe below — it must be re-authored as a cube model. The *skeleton* and the *43 animations*
**are** exportable, because GeckoLib animations reference **bone names only** and never touch
geometry. That decoupling is what makes an incremental path possible, and it is why the sections
below are ordered animation-first.

---

## 2. Minimum required exports

| # | Deliverable | Path | Source | Status |
|---|---|---|---|---|
| E1 | `warden_dragon.animation.json` | `assets/duality/animations/entity/warden_dragon.animation.json` | E4 fcurves, scripted | **Exportable now** |
| E2 | Marker timing table (Java) | `src/main/java/com/ember/duality/wardendragon/WardenDragonTimings.java` | The 156 E4 pose markers | **Exportable now** |
| E3 | Bone hierarchy manifest | `wd_mc_root.json` → `bone_order` / `hierarchy` | E4 armature | **Already produced** |
| E4 | `warden_dragon.geo.json` | `assets/duality/geo/entity/warden_dragon.geo.json` | **Hand-authored cube model** | **Not exportable** — see §1 |
| E5 | `warden_dragon.png` | `assets/duality/textures/entity/warden_dragon.png` | **Hand-authored** | **Not exportable** — 0/76 UV maps, 0/10 image materials |

Paths are not chosen freely — they are what `DefaultedEntityGeoModel` computes.
`DefaultedGeoModel.buildFormatted{Model,Texture,Animation}Path` produce
`<ns>:geo/entity/<sub>.geo.json`, `<ns>:textures/entity/<sub>.png`, and
`<ns>:animations/entity/<sub>.animation.json`, with `subtype()` fixed to `"entity"`. Using
`DefaultedEntityGeoModel` means zero path boilerplate; the cost is accepting these locations.

Accepted geo `format_version` values, from `loading/json/FormatVersion.java`: `1.12.0`, `1.14.0`,
`1.21.0`, `1.21.2`, `1.21.20`. **Use `1.12.0`** — it is the Bedrock revision Blockbench writes for
entity models and the one with the least ambiguity in cube/UV handling.

---

## 3. What the E4 rig actually contains (and why the exporter can be simple)

Four measurements collapse most of the expected export difficulty:

| Measurement | Value | Why it matters |
|---|---|---|
| Rig object transform | `loc [0,0,0] rot [0,0,0] scale [1,1,1]` | No hidden multiplier on any exported bone length or translation. |
| `rotation_mode` census | **`XYZ` on all 111 bones** | No quaternions anywhere. Euler XYZ degrees convert directly to Bedrock's Euler channel — no quat→Euler decomposition, and no conversion-introduced gimbal ambiguity. |
| Bone constraints | **0 of 111 bones carry any constraint** | No IK, no copy-rotation. The fcurves are the *complete* description of the pose. An fcurve-reading exporter is provably sufficient; sampling the evaluated depsgraph is unnecessary. |
| `ROOT` keyed channels | **none, in all 43 actions** | **There is no root motion.** Every clip is authored in place. Minecraft's own entity movement will not be double-applied, and no channel needs stripping. |

Keyed channel vocabulary across all 43 actions: `location`, `rotation_euler`, `scale` — a one-to-one
match with GeckoLib's three per-bone channels (`position`, `rotation`, `scale`).

**Bone coverage:** 96 of 111 bones are keyed by at least one action (57–92 per action). The 15
never-keyed bones are `ROOT` plus 14 secondary deform bones — `DEF_Arm2_L/R`, `DEF_Fore2_L/R`,
`DEF_Horn1/2/3_L/R`, `DEF_Shank2_L/R`, `DEF_Thigh2_L/R`. They have **no keys and no constraints**, so
they are genuinely static and follow their parents. They must still exist in the `.geo.json`
hierarchy (they carry geometry), but they need no animation channels.

### Bone naming requirement

GeckoLib matches animation channels to bones by **exact string name**
(`BakedAnimationsAdapter.bakeBoneAnimations` uses the JSON key as the bone name; lookup is a plain
map get). Therefore:

- **Keep the 111 Blender bone names verbatim** in `warden_dragon.geo.json`. Any rename breaks every
  animation channel silently — the animation loads, the bone simply never moves.
- The authoritative list is `wd_mc_root.json` → `bone_order` (declaration order) and `hierarchy`
  (`[name, parent]` pairs). `ROOT` is the single root; 109 of 111 are deform bones.
- One optional addition: `DefaultedEntityGeoModel` will auto-apply head pitch/yaw if given a head
  bone name. If automatic head-tracking is wanted, pass the dragon's existing head bone name to the
  constructor rather than renaming it to `head`.

---

## 4. Time, unit, and rotation conversion

### Time — verified from the parser

Blender scene is **30 fps**; Minecraft runs at 20 tps; the GeckoLib animation JSON is expressed in
**seconds**.

- `BakedAnimationsAdapter.bakeAnimation` reads `animation_length` and multiplies by `20d` → ticks.
- Keyframe timestamps are the **JSON object keys**, in seconds; `buildKeyframeStack` converts each
  inter-key delta with `timeDelta * 20` → ticks.
- `KeyFramesAdapter` does the same `* 20d` for `sound_effects`, `particle_effects`, and `timeline`.

So for a 1-based Blender frame `f`:

```
seconds = (f - 1) / 30
ticks   = (f - 1) * 2 / 3
```

Supply `animation_length` explicitly — if it is absent the parser falls back to
`calculateAnimationLength`, which returns `Double.MAX_VALUE` when an animation has no bone channels.

**Ticks are frequently non-integral.** `IMPACT@26` on `WD_CLAW_R` is 16.667 ticks. Minecraft can only
act on whole ticks, so the Java timing table must round, and it must round **consistently** — round
each marker to the nearest tick and keep the fractional value alongside it for reference, so that a
later re-derivation cannot silently pick a different rounding and shift a hitbox window.

### Units

1 Blender unit = 1 m; Bedrock geometry is authored at 1 unit = 1/16 block. Bone `position` and
`scale` channels are consumed **raw** by GeckoLib (`buildKeyframeStack` is called with
`isForRotation = false`, so no unit conversion and no negation is applied). Any exported `position`
value must therefore already be in model units:

```
model_units = metres * 16 * MODEL_SCALE
```

where `MODEL_SCALE` is the deliberate in-game downscale chosen for the creature (§6). Because there
is no root motion, `position` channels only ever express local secondary motion, so this factor
affects amplitude but can never desynchronise the dragon from its own entity position.

### Rotation — the sign convention is not intuitive

`BakedAnimationsAdapter.buildKeyframeStack` applies, for rotation channels only:

```java
xValue = Math.toRadians(-rawXValue.get());
yValue = Math.toRadians(-rawYValue.get());
zValue = Math.toRadians( rawZValue.get());
```

So values in the JSON are **degrees**, and **X and Y are negated on load while Z is not**. An
exporter that emits "the Blender Euler in degrees" will produce a dragon that is mirrored on two
axes.

Two of the three pieces are verified from source and one must be pinned empirically:

- **Verified:** the unit is degrees; the negation pattern is `(-X, -Y, +Z)`; only constant (numeric)
  values are converted — a Molang *string* keyframe bypasses `toRadians` entirely. Emit numeric
  literals, never Molang strings, for baked animation.
- **Must be confirmed on the first export:** the basis change from Blender bone-local (Z-up,
  right-handed) to Bedrock bone-local (Y-up). Derive the per-bone rotation *relative to its rest
  pose* — `rest.inverted() @ pose` — decompose to Euler XYZ, then apply the axis permutation and the
  GeckoLib sign convention above. Do not treat the permutation as settled until one action has been
  exported and a single known bone compared against Blender. Getting it wrong is cheap to detect
  (the whole creature is visibly mirrored or rolled) and cheap to fix (three sign/order constants),
  but it cannot be established by reading the parser alone.

### Interpolation

Default easing is `EasingType.LINEAR`. Per-keyframe overrides use `easing` plus optional
`easingArgs`; Bedrock's `lerp_mode` is also accepted and translated. Bedrock `pre`/`post` split
keyframes are supported, with `pre` placed at `t - 0.001` — useful for authoring a hard pose snap,
which is the correct tool for the cyclic-seam and impact-hold cases already present in the E4
animations. `CATMULLROM` is available if a smoother arc is wanted; unless a specific clip needs it,
**export LINEAR at the authored key times** and let the existing E4 curve density carry the timing.

---

## 5. Markers → GeckoLib events

The E4 marker vocabulary is used **unchanged**: `TELEGRAPH`, `CHARGE`, `IMPACT`,
`SECONDARY_IMPACT`, `RECOVERY`, `END`. They live in `action.pose_markers`; 156 markers across 33 of
the 43 actions.

GeckoLib exposes exactly three event channels, all parsed by `KeyFramesAdapter` and all keyed by a
seconds timestamp:

| JSON key | Shape | Becomes |
|---|---|---|
| `timeline` | `{"<sec>": "INSTRUCTION"}` or `{"<sec>": ["A","B"]}` | `CustomInstructionKeyframeData(tick, instructions)` |
| `particle_effects` | `{"<sec>": {"effect": …, "locator": …, "pre_effect_script": …}}` | `ParticleKeyframeData(tick, effect, locator, script)` |
| `sound_effects` | `{"<sec>": {"effect": …}}` | `SoundKeyframeData(tick, effect)` |

**Mapping decision: each pose marker becomes one `timeline` entry carrying its own name verbatim.**

```json
"WD_CLAW_L": {
  "animation_length": 2.8,
  "loop": false,
  "timeline": {
    "0.2":     "TELEGRAPH",
    "0.83333": "CHARGE",
    "1.4":     "IMPACT",
    "1.9":     "RECOVERY",
    "2.8":     "END"
  },
  "bones": { … }
}
```

No two markers within an action share a frame, so no timestamp key ever collides. A JSON string
primitive is preferred over an array: `buildCustomFrameData` stringifies an array through
`ObjectArrayList.toString()`, which would yield `[TELEGRAPH]` rather than `TELEGRAPH`.

### Where the timing is allowed to be authoritative — and where it must not be

This is the part that decides whether the integration is real or faked.

GeckoLib keyframe events fire during **animation processing on the client**, inside the renderer.
`DO_NOT_BREAK.md` requires server authority and strict client isolation. So:

- **Damage, hitbox windows, state transitions, cooldowns → server side**, driven by the compiled
  Java timing table (deliverable E2), counted in ticks from the tick the animation was started.
- **Particles, screen effects, camera shake, sound → client side**, driven by the `timeline` /
  `particle_effects` / `sound_effects` keyframes, dispatched through the existing `VFXAPI`.

Both sides read the **same 156 markers** from the same audit JSON, generated by the same script.
That is what prevents drift: the server's `IMPACT` tick and the client's `IMPACT` keyframe are two
renderings of one number, not two independently maintained numbers. Nothing is played "at an
arbitrary time", and no VFX timing is hand-tuned.

A marker whose only consumer is the server (for example `RECOVERY`, which gates interruptibility)
still gets emitted into `timeline`. It costs nothing and keeps the exported file a faithful,
inspectable copy of the authored timing.

---

## 6. Scale, origin, and root

| Question | Measured / decided |
|---|---|
| Blender scale | 1 BU = 1 m, `unit_scale 1.0`, METRIC. |
| Measured creature size | ≈**37.93 m** rest height, **74.99 m** length, **36.44 m** width, ≈48 m raised. |
| At Bedrock 1:1 | 37.93 m × 16 = **606.9 model units** tall. |
| Origin | Rig object sits at world origin with identity rotation and **scale exactly 1.0**; `ROOT` is the single root bone. Nothing needs re-origining. |
| Root motion | **None.** `ROOT` is unkeyed in all 43 actions, so Minecraft owns all translation. |
| Root bone name | `ROOT` — keep it; it becomes the top bone of the `.geo.json`. |

**Open decision (not a blocker, but must be recorded before the model is authored):** the vanilla
Ender Dragon is ~8 blocks; a 1:1 Warden Dragon is ~38 blocks tall and ~75 blocks long. A hitbox that
large has real consequences for pathfinding, chunk tracking range, and collision resolution, and
`EntityDimensions` is a single box — it cannot describe a 75-block-long serpentine body. Two
independent numbers are needed:

1. **`MODEL_SCALE`** — the visual downscale baked into the `.geo.json` cube coordinates.
2. **`EntityDimensions`** — the collision/targeting box, which should approximate the *torso*, not
   the full silhouette, with reach handled by attack-specific volume checks rather than by inflating
   the entity box.

Because there is no root motion and no non-identity rig scale, changing `MODEL_SCALE` later only
rescales cube coordinates and `position` channel amplitudes. It cannot invalidate the marker timings
or the rotation channels. **Nothing in deliverables E1–E3 is blocked by this decision.**

---

## 7. Naming and loop policy

### Animation names: keep the canonical Blender names

GeckoLib animation names are arbitrary JSON object keys — `BakedAnimationsAdapter.deserialize`
iterates the top-level object and `BakedAnimations.getAnimation(name)` is a plain map lookup. There
is **no technical requirement** for the Bedrock/Blockbench `animation.<entity>.<name>` convention.

Per the brief's instruction not to rename canonical actions without a concrete technical reason:
**the GeckoLib animation name is the exact Blender action name** — `WD_CLAW_L`, `WD_SONIC_ROAR`, and
so on. This removes an entire class of mapping bug and keeps `wd_mc_audit.json` directly greppable
against the shipped resource.

One known workflow caveat, recorded rather than acted on: if a modeller later opens
`warden_dragon.animation.json` in Blockbench, Blockbench may rewrite keys into its own
`animation.warden_dragon.*` form. The generated file, not the Blockbench round-trip, is the source
of truth; regenerate from the script rather than hand-editing.

### Loop vs one-shot

`cyclic_fcurves = 0` on **all 43 actions** — cyclic-ness in Blender lives on each fcurve as a
`CYCLES` modifier, and none carry one. So looping cannot be read off the asset and must be assigned
by role. The split is clean and unambiguous, because the 10 marker-less actions are exactly the
locomotion/stance set:

- **8 loop** — the cycling locomotion and stance holds: `WD_IDLE`, `WD_COMBAT_IDLE`,
  `WD_ENRAGED_READY`, `WD_WALK`, `WD_HEAVY_WALK`, `WD_RUN`, `WD_TURN_LEFT`, `WD_TURN_RIGHT`.
- **2 one-shot, marker-less** — the locomotion transitions: `WD_CHARGE_START`, `WD_STOP_FROM_RUN`.
- **33 one-shot, marker-bearing** — every attack, hit reaction, recovery, and roar.

`loop` accepts `true`/`"loop"`, `false`/`"play_once"`, and `"hold_on_last_frame"`
(`Animation.LoopType`). Absent means `PLAY_ONCE`. `"hold_on_last_frame"` sets the controller to
`PAUSED` and is the correct value for a death animation — which is the one thing this asset set does
not have (§10).

---

## 8. The canonical 43 — full mapping table

`Len` is `(f1 − 1) / 30` seconds and becomes `animation_length` verbatim. Markers are abbreviated
`T`=TELEGRAPH, `C`=CHARGE, `I`=IMPACT, `S`=SECONDARY_IMPACT, `R`=RECOVERY, `E`=END, each followed by
its **Blender frame**. Triggers marked *deferred* are intentionally unimplemented in the first slice
(strict rule 5: not all 43 at once); the column records the intended trigger so the table stays the
single design record.

| Blender Action | GeckoLib animation | Loop | Len (s) | Markers (frame) | Combat event(s) | Minecraft trigger |
|---|---|---|---|---|---|---|
| `WD_IDLE` | `WD_IDLE` | loop | 5.000 | – | none | **Slice 1.** Default controller state when `MOVING`/`ATTACKING` are inactive. |
| `WD_COMBAT_IDLE` | `WD_COMBAT_IDLE` | loop | 5.000 | – | none | Deferred. `BossState.ENGAGED` and no target in reach. |
| `WD_ENRAGED_READY` | `WD_ENRAGED_READY` | loop | 4.000 | – | none | Deferred. `BossState.ENRAGED` idle stance. |
| `WD_WALK` | `WD_WALK` | loop | 3.200 | – | none | **Slice 2.** Horizontal speed above a walk threshold. |
| `WD_HEAVY_WALK` | `WD_HEAVY_WALK` | loop | 4.400 | – | none | Deferred. Walk while in a heavy/armoured phase. |
| `WD_RUN` | `WD_RUN` | loop | 1.600 | – | none | Deferred. Speed above a run threshold. |
| `WD_TURN_LEFT` | `WD_TURN_LEFT` | loop | 6.400 | – | none | Deferred. Yaw delta beyond a turn threshold, left. |
| `WD_TURN_RIGHT` | `WD_TURN_RIGHT` | loop | 6.400 | – | none | Deferred. Yaw delta beyond a turn threshold, right. |
| `WD_CHARGE_START` | `WD_CHARGE_START` | one-shot | 1.500 | – | none | Deferred. Entering a charge/run from a standstill. |
| `WD_STOP_FROM_RUN` | `WD_STOP_FROM_RUN` | one-shot | 1.500 | – | none | Deferred. Decelerating out of `WD_RUN`. |
| `WD_COMBAT_READY` | `WD_COMBAT_READY` | one-shot | 1.800 | R34 E55 | recovery gate | Deferred. IDLE → ENGAGED stance entry. |
| `WD_CLAW_L` | `WD_CLAW_L` | one-shot | 2.800 | T7 C26 I43 R58 E85 | telegraph, charge, **damage @I**, recovery | **Slice 3.** Melee attack selection, target within claw reach. |
| `WD_CLAW_R` | `WD_CLAW_R` | one-shot | 2.800 | T9 C28 I46 R61 E85 | telegraph, charge, **damage @I**, recovery | Deferred. Mirror of `WD_CLAW_L`. |
| `WD_HIND_CLAW_L` | `WD_HIND_CLAW_L` | one-shot | 2.200 | T8 C23 I37 R47 E67 | telegraph, charge, **damage @I**, recovery | Deferred. Rear-arc melee. |
| `WD_HIND_CLAW_R` | `WD_HIND_CLAW_R` | one-shot | 2.200 | T8 C25 I38 R49 E67 | telegraph, charge, **damage @I**, recovery | Deferred. Rear-arc melee. |
| `WD_BITE` | `WD_BITE` | one-shot | 2.400 | T7 C23 I38 R51 E73 | telegraph, charge, **damage @I**, recovery | **Slice 4.** Melee selection, target in front arc and close. |
| `WD_TAIL_SWEEP_L` | `WD_TAIL_SWEEP_L` | one-shot | 3.600 | T7 C31 I62 S66 R77 E109 | telegraph, **damage @I and @S** | Deferred. Multiple targets in rear/side arc. |
| `WD_TAIL_SWEEP_R` | `WD_TAIL_SWEEP_R` | one-shot | 3.600 | T9 C33 I65 S68 R79 E109 | telegraph, **damage @I and @S** | Deferred. Mirror. |
| `WD_GROUND_POUND` | `WD_GROUND_POUND` | one-shot | 4.000 | T9 C42 I67 S78 R90 E121 | telegraph, **AoE @I**, **shockwave @S** | **Slice 5.** Area attack selection, ≥1 target in radius. |
| `WD_ELEMENTAL_POUND` | `WD_ELEMENTAL_POUND` | one-shot | 4.600 | T9 C51 I78 S92 R106 E139 | telegraph, **AoE @I**, **elemental @S** | Deferred. Elemental phase variant of the pound. |
| `WD_SONIC_ROAR` | `WD_SONIC_ROAR` | one-shot | 4.800 | T11 C41 I64 S85 R110 E145 | telegraph, **ranged cone @I**, **@S** | **Slice 6.** Ranged attack selection, target beyond melee. |
| `WD_TERRITORIAL_ROAR` | `WD_TERRITORIAL_ROAR` | one-shot | 4.400 | T12 C35 I54 R99 E133 | telegraph, **effect @I** | Deferred. Encounter start / aggro announce. |
| `WD_PRIMORDIAL_ROAR` | `WD_PRIMORDIAL_ROAR` | one-shot | 5.600 | T11 C45 I72 S95 R132 E169 | telegraph, **effect @I and @S** | Deferred. Phase transition set piece. |
| `WD_ELEMENTAL_BREATH` | `WD_ELEMENTAL_BREATH` | one-shot | 5.200 | T10 C42 I67 R123 E157 | telegraph, **sustained @I→R** | Deferred. Ranged elemental attack. |
| `WD_CHARGE_START_COMBAT` | `WD_CHARGE_START_COMBAT` | one-shot | 2.000 | T6 C24 I37 R50 E61 | telegraph, **damage @I** | Deferred. Charge attack wind-up. |
| `WD_CHARGE_IMPACT` | `WD_CHARGE_IMPACT` | one-shot | 2.600 | C9 I21 S31 R45 E79 | **damage @I**, **@S** | Deferred. Charge collision resolution. |
| `WD_PRIMORDIAL_CHARGE_START` | `WD_PRIMORDIAL_CHARGE_START` | one-shot | 2.200 | T6 C23 I38 R54 E67 | telegraph, **damage @I** | Deferred. Late-phase charge wind-up. |
| `WD_PRIMORDIAL_CHARGE_END` | `WD_PRIMORDIAL_CHARGE_END` | one-shot | 3.000 | C8 I23 S33 R50 E91 | **damage @I**, **@S** | Deferred. Late-phase charge resolution. |
| `WD_PUNISHMENT_SWEEP` | `WD_PUNISHMENT_SWEEP` | one-shot | 4.600 | T9 C45 I83 S87 R103 E139 | telegraph, **damage @I**, **@S** | Deferred. Punish window after a player whiff. |
| `WD_STONE_GRAB` | `WD_STONE_GRAB` | one-shot | 5.000 | T13 C46 I70 S94 R118 E151 | telegraph, **grab @I**, **throw @S** | Deferred. Environment-interaction attack. |
| `WD_CRYSTAL_ERUPTION` | `WD_CRYSTAL_ERUPTION` | one-shot | 3.800 | T11 C42 I63 S74 R85 E115 | telegraph, **spawn @I**, **@S** | Deferred. Arena hazard attack. |
| `WD_SCULK_BURST` | `WD_SCULK_BURST` | one-shot | 3.400 | T9 C36 I54 R72 E103 | telegraph, **AoE @I** | Deferred. Sculk-themed area attack. |
| `WD_SCULK_TENDRIL_CAST` | `WD_SCULK_TENDRIL_CAST` | one-shot | 3.200 | T11 C37 I55 R72 E97 | telegraph, **ranged @I** | Deferred. Sculk-themed ranged attack. |
| `WD_CORE_VENT` | `WD_CORE_VENT` | one-shot | 6.200 | T12 C42 I64 R135 E187 | telegraph, **sustained @I→R** | Deferred. Vulnerability window / phase mechanic. |
| `WD_WORLD_BREAK` | `WD_WORLD_BREAK` | one-shot | 7.600 | T17 C92 I133 S151 R179 E229 | telegraph, **ultimate @I**, **@S** | Deferred. Final-phase ultimate. Longest clip. |
| `WD_HIT_LIGHT` | `WD_HIT_LIGHT` | one-shot | 0.800 | I5 R13 E25 | **hit reaction @I** | **Slice 7.** `LivingHurtEvent` below a light-damage threshold. |
| `WD_HIT_BODY` | `WD_HIT_BODY` | one-shot | 1.200 | I6 R18 E37 | **hit reaction @I** | Deferred. Body-region hit. |
| `WD_HIT_HEAD` | `WD_HIT_HEAD` | one-shot | 1.000 | I6 R15 E31 | **hit reaction @I** | Deferred. Head-region hit. |
| `WD_HIT_HEAVY` | `WD_HIT_HEAVY` | one-shot | 1.600 | I8 R23 E49 | **hit reaction @I** | Deferred. Above a heavy-damage threshold. |
| `WD_HIT_STAGGER` | `WD_HIT_STAGGER` | one-shot | 2.400 | I10 S25 R43 E73 | **stagger @I**, **@S** | Deferred. Poise break / interrupt. |
| `WD_ATTACK_RECOVER` | `WD_ATTACK_RECOVER` | one-shot | 1.600 | R15 E49 | recovery gate | Deferred. Post-attack settle when not chaining. |
| `WD_HEAVY_RECOVER` | `WD_HEAVY_RECOVER` | one-shot | 2.600 | R28 E79 | recovery gate | Deferred. Settle after a heavy attack. |
| `WD_KNOCKBACK_RECOVER` | `WD_KNOCKBACK_RECOVER` | one-shot | 3.200 | I11 S30 R51 E97 | **@I**, **@S**, recovery gate | Deferred. Recovery after displacement. |

43 rows. Names are unchanged from the E4 asset in every row.

### Table verification

The table above was regenerated from `wd_mc_audit.json` rather than transcribed, and three
properties of the whole 43-action set were checked programmatically:

- **Every `animation_length` is a whole number of ticks.** For all 43 actions `(f1 − 1)` is divisible
  by 3, so `animation_length × 20` — the figure GeckoLib actually uses — is exact, and the `END`
  marker's tick always equals it. No clip ends on a fractional tick.
- **`cyclic_fcurves = 0` on all 43.** Confirms looping must be assigned by role (§7), not read.
- **`f0 = 1.0` on all 43.** Every clip starts at frame 1, so `seconds = (f − 1) / 30` needs no
  per-action offset.

---

## 9. Marker → tick table for the Phase 5 slice

Two clocks are in play and they disagree: markers are placed on Blender's 30 fps timeline, and the
server ticks at 20 Hz. `ticks = (f − 1) × 2/3` is therefore usually fractional, and the client and
server must not round it differently or damage will land on a different tick than the visible impact.

**Rounding policy: `Math.round` (half-up), applied exactly once, in the generator.** The client never
rounds at all — it consumes the unrounded seconds value from the JSON keyframe key. The server
consumes only the pre-rounded integer baked into `WardenDragonTimings`. Two properties were checked
across all 43 actions, not just the slice:

- **No two markers in any action round to the same tick.** The smallest gap between adjacent markers
  anywhere in the set is 0.1 s (3 frames = 2 ticks), comfortably above the 0.5-tick collision risk.
- **Rounding never reorders markers.** Order is preserved in all 43.

Both matter because a collision would silently merge `IMPACT` and `SECONDARY_IMPACT` into one damage
tick, and a reorder would let `RECOVERY` fire before `IMPACT`.

| Animation | Length (s / ticks) | Marker | Frame | Seconds (client) | Ticks (exact) | Tick (server) |
|---|---|---|---|---|---|---|
| `WD_IDLE` | 5.000 / 100 | – | – | – | – | – |
| `WD_WALK` | 3.200 / 64 | – | – | – | – | – |
| `WD_CLAW_L` | 2.800 / 56 | TELEGRAPH | 7 | 0.20000 | 4.000 | **4** |
| | | CHARGE | 26 | 0.83333 | 16.667 | **17** |
| | | IMPACT | 43 | 1.40000 | 28.000 | **28** |
| | | RECOVERY | 58 | 1.90000 | 38.000 | **38** |
| | | END | 85 | 2.80000 | 56.000 | **56** |
| `WD_BITE` | 2.400 / 48 | TELEGRAPH | 7 | 0.20000 | 4.000 | **4** |
| | | CHARGE | 23 | 0.73333 | 14.667 | **15** |
| | | IMPACT | 38 | 1.23333 | 24.667 | **25** |
| | | RECOVERY | 51 | 1.66667 | 33.333 | **33** |
| | | END | 73 | 2.40000 | 48.000 | **48** |
| `WD_GROUND_POUND` | 4.000 / 80 | TELEGRAPH | 9 | 0.26667 | 5.333 | **5** |
| | | CHARGE | 42 | 1.36667 | 27.333 | **27** |
| | | IMPACT | 67 | 2.20000 | 44.000 | **44** |
| | | SECONDARY_IMPACT | 78 | 2.56667 | 51.333 | **51** |
| | | RECOVERY | 90 | 2.96667 | 59.333 | **59** |
| | | END | 121 | 4.00000 | 80.000 | **80** |
| `WD_SONIC_ROAR` | 4.800 / 96 | TELEGRAPH | 11 | 0.33333 | 6.667 | **7** |
| | | CHARGE | 41 | 1.33333 | 26.667 | **27** |
| | | IMPACT | 64 | 2.10000 | 42.000 | **42** |
| | | SECONDARY_IMPACT | 85 | 2.80000 | 56.000 | **56** |
| | | RECOVERY | 110 | 3.63333 | 72.667 | **73** |
| | | END | 145 | 4.80000 | 96.000 | **96** |
| `WD_HIT_LIGHT` | 0.800 / 16 | IMPACT | 5 | 0.13333 | 2.667 | **3** |
| | | RECOVERY | 13 | 0.40000 | 8.000 | **8** |
| | | END | 25 | 0.80000 | 16.000 | **16** |
| *DEATH* | — | — | — | — | — | **no asset — see §11** |

Reading of the marker semantics, which the brief fixes as authoritative and which is **not** being
reinterpreted here: `TELEGRAPH` opens the player's read window and is where a wind-up cue belongs;
`CHARGE` is the commitment point past which the attack should no longer be cancelled by ordinary
retargeting; `IMPACT` is the one tick on which damage is applied; `SECONDARY_IMPACT` is a second
distinct damage application, not a repeat of the first; `RECOVERY` opens the punish window and is
where interruption becomes legal again; `END` releases the state machine back to `IDLE`/`MOVING`.

Seven of the eight slice entries are therefore fully specified from measured data. The eighth is not,
because the asset does not exist.

---

## 10. VFX: what the Blender systems actually are, and how each maps

### The measurement that settles the category

The F1 VFX were inspected from `blender/wd_f21_baseline.json` (captured from
`warden_dragon_phaseF1_vfx.blend`, sha256 `bee9e1f0…dc3b29`, 43,906,784 bytes). What is in there:

| | |
|---|---|
| Collections | `WD_VFX_SONIC_ROAR` (30 objects), `WD_VFX_GROUND_POUND` (60), `WD_VFX_CHARGE_IMPACT` (59) |
| Total VFX objects | 149, plus the `CTL_WD_VFX` controller empty and one ground reference |
| Geometry Nodes groups | `WD_VFX_Energy`, `WD_VFX_Solid`, `WD_Energy`, `WD_Pores`, `WD_Weather` |
| Dedicated VFX materials | 12 (`WD_VFX_M_Core`, `_Crack`, `_Debris`, `_Dust`, `_Flash`, `_Ref`, `_Residual`, `_Ring`, `_Sculk`, `_Shadow`, `_Streak`, `_Wave`) |
| Render engine | `BLENDER_EEVEE`, exposure −2.1, plus a compositor node group `WD_F1_Compositor` |

Every element of that list is a Blender-renderer construct. Animated mesh shells driven by Geometry
Nodes, EEVEE emissive shaders, and a compositing pass have **no representation whatsoever** in
Minecraft — not in GeckoLib (which renders axis-aligned cubes with one texture, §1), not in the
vanilla particle system, not in Duality's `client/vfx/` preset renderers. There is no export format
that carries them and no import path that would accept one.

**So category A — "exported asset" — is achievable for exactly zero of the nine systems.** This is a
statement about what was measured, not a preference. The F1/F2.1 files remain valuable as the
authored visual reference and as render/marketing output; they are not a shippable asset pipeline.

What *does* survive the boundary is the **timing**, and that is the part the brief insists must not be
faked. Every one of the nine systems is anchored to E4 markers that are now measured to the tick
(§8–§9), so the runtime effect fires on the authored frame even though the runtime geometry is
different.

### Classification

Each system gets a **B** trigger (the GeckoLib keyframe that fires it) plus a **C** or **D**
realisation (what actually appears). B is not an alternative to C/D — it is how C/D learn *when*.
`E` marks systems deferred out of the first slice under strict rule 5.

| # | System | Source | Anchor marker(s) | Category | Realisation |
|---|---|---|---|---|---|
| 1 | `WD_SONIC_ROAR` | F1 | `IMPACT`@42t, `SECONDARY_IMPACT`@56t | **B + C** | `particle_effects` keyframes at 2.100 s / 2.800 s driving a vanilla `SONIC_BOOM` cone from the head locator; `sound_effects` at `TELEGRAPH`. Vanilla already has the exact particle the Warden uses, so no custom renderer is needed. |
| 2 | `WD_GROUND_POUND` | F1 | `IMPACT`@44t, `SECONDARY_IMPACT`@51t | **B + C** | `particle_effects` at 2.200 s / 2.567 s → `EXPLOSION` + `BLOCK` crack particles at the paw locators, plus a `VFXAPI` screen-shake preset. Dust/debris become particle counts, not meshes. |
| 3 | `WD_CHARGE_IMPACT` | F1 | `IMPACT`@13t, `SECONDARY_IMPACT`@20t | **B + D + E** | Deferred from the slice. The authored version is a 59-object shatter with directional streaks; the runtime version needs a custom `client/vfx/` effect to read as a charge collision, so it is **D**, and **E** until the charge attack itself is implemented. |
| 4 | `WD_CLAW_L` | F2.1 | `IMPACT`@28t | **B + C** | `particle_effects` at 1.400 s → `SCULK_CHARGE`/`CRIT` trail at the front-left claw locator. In the slice. |
| 5 | `WD_CLAW_R` | F2.1 | `IMPACT`@30t | **B + C + E** | Identical to #4, mirrored locator. **E** only because `WD_CLAW_R` is outside the slice. |
| 6 | `WD_BITE` | F2.1 | `IMPACT`@25t | **B + C** | `particle_effects` at 1.233 s at the jaw locator. In the slice. |
| 7 | `WD_TAIL_SWEEP` | F2.1 | `IMPACT`@41t, `SECONDARY_IMPACT`@43t (`_L`) | **B + C + E** | One authored system covers both `WD_TAIL_SWEEP_L` and `_R`; two `particle_effects` keyframes per clip so the double hit is visually distinct. **E** — outside the slice. |
| 8 | `WD_HIND_CLAW_L` | F2.1 | `IMPACT`@24t | **B + C + E** | As #4 at the rear-left locator. **E** — outside the slice. |
| 9 | `WD_HIND_CLAW_R` | F2.1 | `IMPACT`@24.667t → 25t | **B + C + E** | As #8, mirrored. **E** — outside the slice. |

Slice-relevant: **#1, #2, #4, #6** — four systems, all category **B + C**, all anchored to markers
whose exact ticks are in §9. That is the whole Phase 6 surface for the first milestone.

### Which GeckoLib channel carries the trigger — and why it is not `particle_effects` yet

The realisation column above names `particle_effects` keyframes, because that is the channel a
finished asset should use: it carries an effect name **and a `locator`**, so the particle spawns at the
jaw or the paw rather than at the entity origin. That locator is the problem. Locators are declared in
the `.geo.json`, and the `.geo.json` does not exist (blocker **B1**, §11.1). Naming locators now would
mean inventing `locator: "wd_claw_front_l"` and hoping the hand-authored model later happens to
declare that exact string — an invented asset, which strict rule 6 forbids.

So the generated `warden_dragon.animation.json` carries **156 `timeline` custom instructions and zero
`particle_effects` or `sound_effects` entries**. `timeline` takes a bare string and no locator, which
means the file has no dependency on geometry at all: every marker fires on its authored tick against a
placeholder cube model, and the client handler resolves position from the entity plus its own offsets
in the meantime. Three consequences worth being explicit about:

- **Nothing about the timing changes when the channel changes.** `KeyFramesAdapter` multiplies the
  timestamp by 20 identically for all three channels, so moving a marker from `timeline` to
  `particle_effects` later moves *where* the effect appears, never *when*.
- **The migration is per-marker and mechanical.** Once the geo declares real locators, the generator
  emits `particle_effects` for the markers that want a locator and keeps `timeline` for the ones that
  drive screen effects and state-coupled sound. It is a change to one emit function in
  `wd_mc_export.py`, not a re-authoring.
- **The absence is asserted, not assumed.** `WardenDragonTimingsTest` fails if a `bones` block ever
  appears in the file, and counts the 156 events, so a partial hand-migration cannot land silently.

Two scoping notes. The nine system names are as given in the brief and the phase record; the F2.1
object inventory was **not** re-opened in this segment, because the classification does not depend on
it — the conclusion follows from the authoring technique, which F1 already establishes. And no new
Blender VFX are being created, per the brief.

---

## 11. What cannot be exported, and what must be hand-authored

Three items in the pipeline have **no source asset to export from**. Listing them precisely matters
more than listing them apologetically: each has a different reason, and only one of them is a genuine
schedule risk.

### 11.1 The geometry — hand-authored, blocked by topology type

Measured from E4: **76 meshes, 60,228 verts, 64,172 faces, 116,118 tris**, with modifier types
`ARMATURE`, `BOOLEAN`, `MIRROR`, `REMESH`, `SMOOTH`. GeckoLib 4.x bakes only `bone.cubes()`;
`poly_mesh` is parsed into a record and then discarded because `GeoBone` has no field to hold it
(§1). A 64k-face sculpt is not a set of axis-aligned boxes, and no amount of decimation converts one
into the other — this is a **topology-type** mismatch, not a budget overrun.

Consequence: `assets/duality/geo/entity/warden_dragon.geo.json` must be authored by hand in
Blockbench as a cube model. Requirements it must satisfy, all derived from measured data:

- **All 111 bone names verbatim**, in the hierarchy recorded in `wd_mc_root.json`. GeckoLib matches
  animation channels to bones by name; a renamed or missing bone loads without error and then simply
  never moves. The 15 never-keyed bones (14 `DEF_*` plus `ROOT`) still need to exist as bones even
  though they carry no channels, so the parent chain resolves.
- **Locator definitions** for every point a `particle_effects` keyframe references — at minimum the
  two front claws, the jaw, and the head, for slice systems #1/#2/#4/#6 in §10. Locators live in the
  geo file's per-bone `locators` block, so this is a hand-authoring requirement, not a code one.
- `format_version: "1.12.0"` (accepted per `FormatVersion.java`).

This is blocker **B1** from `INTEGRATION_GAP_REPORT.md`. It is the one item on this list that is
genuinely a substantial piece of work, and it is entirely independent of everything else in this
document.

### 11.2 The texture — no source at all

Measured from E4: **0 of 76 meshes carry a UV layer. 0 of 10 materials reference an image texture.**
The two entries in `bpy.data.images` are `Render Result` and `Viewer Node`, which are Blender's own
internal render buffers, not texture assets. The dragon's entire look is procedural EEVEE shading.

So `assets/duality/textures/entity/warden_dragon.png` is not "unexported" — there is nothing to
export. It must be painted, and it can only sensibly be painted **after** 11.1, because a Bedrock
cube model's UV layout is defined by the cube box-mapping in the geo file. Ordering is forced:
geometry first, texture second.

### 11.3 A death animation — the one gap inside the Phase 5 slice

The brief's slice lists eight items, the eighth being `DEATH`. **No death clip exists.** Searching all
43 action names for `DEATH` or `DIE` returns nothing; the closest assets are `WD_HIT_HEAVY` (1.6 s)
and `WD_HIT_STAGGER` (2.4 s), which are hit reactions that return to neutral — the opposite of what a
death needs, which is a pose that settles and holds.

This is worth stating plainly rather than papering over: seven of the eight slice animations are
fully specified from measured data (§9) and the eighth is not.

The resolution that respects "do not touch Blender unless a real integration blocker is discovered"
and "do not create placeholder systems that will obviously be thrown away": implement the **death
state** in Phase 5 with real server-side semantics — damage disabled, AI disabled, boss bar removed,
`BossState.DEFEATED`, loot and unlock exactly once — and drive it visually with
`WD_HIT_HEAVY` under `loop: "hold_on_last_frame"`. The state machine is then correct and permanent;
only the clip reference is provisional, and swapping in a real `WD_DEATH` later is a one-line change
to a constant. Authoring `WD_DEATH` in Blender is a legitimate future E-phase task, but it is not an
integration blocker and does not justify reopening a locked file now.

### 11.4 What is not on this list

For completeness, because absence of a problem is also a finding: the skeleton, the hierarchy, all 43
animations, all 156 markers, the timing, the loop policy, and the rotation/unit conventions are all
either measured or derivable, and need no hand-authoring. The rig transform is identity
(`loc [0,0,0]`, `rot [0,0,0]`, `scale [1,1,1]`), the scene is metric at unit scale 1.0, and all 43
actions sit on NLA tracks with no active action — so there is no hidden transform, no unit conversion
surprise, and no ambiguity about which action is "current".

---

## 12. Marker census, and what it implies for the state machine

The 156 markers are not uniformly distributed, and the shape of the distribution is a design
constraint the Phase 4 state machine has to accommodate rather than assume away:

| Marker | Count | Present in |
|---|---|---|
| `RECOVERY` | 33 | all 33 marker-bearing actions |
| `END` | 33 | all 33 |
| `IMPACT` | 30 | 33 − 3 |
| `CHARGE` | 24 | 33 − 9 |
| `TELEGRAPH` | 22 | 33 − 11 |
| `SECONDARY_IMPACT` | 14 | 33 − 19 |

Three consequences, each checked against the data rather than inferred:

1. **`RECOVERY` and `END` are universal.** Every marker-bearing clip has both, so the state machine
   can rely on them unconditionally: `RECOVERY` always opens the punish/interrupt window and `END`
   always releases the state. No per-action special case is needed for the two transitions that
   matter most for avoiding deadlocks.
2. **`IMPACT` is absent from exactly three clips** — `WD_COMBAT_READY`, `WD_ATTACK_RECOVER`, and
   `WD_HEAVY_RECOVER`. These are pure stance/recovery clips carrying only `RECOVERY` + `END`. A state
   machine that assumes every non-locomotion clip deals damage would fault on these, so `IMPACT` must
   be optional in the timing record, not mandatory.
3. **`CHARGE` without `TELEGRAPH` occurs in exactly two clips** — `WD_CHARGE_IMPACT` and
   `WD_PRIMORDIAL_CHARGE_END`. Both are *resolution* halves of a two-clip attack whose telegraph lives
   in the preceding start clip. So a rule like "commitment requires a prior telegraph in the same
   clip" would be wrong; commitment is per-attack, not per-clip.

None of this changes the marker semantics the brief declared authoritative. It records which markers
are safe to require and which must be nullable — the difference between a state machine that runs all
43 clips and one that deadlocks on three of them.

---

## 13. Phase 2 conclusion

### Exportable now, in this order

1. **E1 — `assets/duality/animations/entity/warden_dragon.animation.json`.** All 43 clips, names
   verbatim, `animation_length` from §8, loop flags from §7, one `timeline` entry per pose marker with
   its name verbatim, plus `particle_effects`/`sound_effects` for the four slice VFX systems in §10.
   Generated by a read-only script against the locked E4 file. Depends on nothing else.
2. **E2 — `WardenDragonTimings.java`.** The same 156 markers as compiled integer server ticks, rounded
   once by the generator (§9), with `IMPACT` and the rest nullable per §12. Generated in the same pass
   as E1 from the same source, so client and server timing cannot drift.
3. **E3 — the bone manifest.** Already produced: `wd_mc_root.json` carries the 111-name ordered list
   and the parent pairs, and is the checklist the hand-authored geo must satisfy.

### Not exportable, must be authored

4. **E4 — `warden_dragon.geo.json`.** Hand-authored cube model, 111 bones verbatim, plus locators
   (§11.1). Blocker **B1**.
5. **E5 — `warden_dragon.png`.** Painted after E4, because the UV layout comes from the cube boxes
   (§11.2).

Plus one asset gap inside the slice: **no death clip** (§11.3), resolved by implementing the death
*state* correctly now and referencing `WD_HIT_HEAVY` with `hold_on_last_frame` until a real
`WD_DEATH` exists.

### What this unlocks

E1–E3 are generated from measurements, not guesses, and they are the two-thirds of the pipeline that
does **not** depend on B1 — because GeckoLib animations bind to bone names and never reference
geometry. So the animation JSON, the tick table, and the state machine can all be built, tested, and
verified against a placeholder cube model long before the real one exists, and will bind to the real
model unchanged the moment its bone names match. That is the shortest path the constraint permits, and
it is why the recommended sequence in `INTEGRATION_GAP_REPORT.md` §8 puts animation export first.

### Locked-asset discipline

Nothing in Phase 2 modified any `.blend`. All measurements came from `wd_mc_audit.json` and
`wd_mc_root.json`, both produced by read-only scripts that verified E4's fingerprint
(`41c4a596…c497`, 40,192,979 bytes), opened only a scratch copy, deleted it in a `finally`, and
re-hashed the original afterwards — `E4 LOCKED RECHECK … OK` on every run. The F1 figures in §10 came
from `wd_f21_baseline.json`, captured the same way. No source `.blend` was reopened to write this
document, and none needs to be.







