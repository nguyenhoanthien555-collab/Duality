# SECRET SABER — FORENSIC IMPLEMENTATION REPORT

**Project:** Duality (Minecraft Forge 1.20.1, 47.4.22, Java 17)
**Branch at time of writing:** `checkpoint/elemental-monster-phase` (dirty working tree preserved untouched)
**Report date:** 2026-09-15
**Scope:** The Secret Energy Saber — one weapon, two variants (GREEN base, BLACK upgrade), animation-driven hit windows, trajectory-driven slash trail, secret acquisition.

> Everything in this report was verified headlessly: compilation, JVM unit tests, JSON/PNG parsing, source-contract scans. **Minecraft was never launched.** No runtime FPS claim, no runtime visual claim, and no in-game hand-alignment claim is made anywhere below. Where a property can only be seen live, the report says so explicitly.

---

## 1. Executive summary

The Secret Energy Saber is implemented and shipped as a real, registered item (`duality:secret_saber`) — holdable, droppable, visible in inventory/hotbar/first-person/third-person — with:

- **A real GeckoLib item model** authored in Blender (this session, via the live Blender instance the owner had open): compact hilt + long clean energy blade, 6 cubes, 3 bones, 128×128 atlas, **five clips — one IDLE loop plus four keyframed slash clips (HORIZONTAL / VERTICAL / DIAGONAL / REVERSE_DIAGONAL), one per swing direction, keyed on every tick** (section 10 documents the forensic audit that found the first draft had no animation at all, and the pipeline that fixed it).
- **Two variants, one weapon.** GREEN (`0x2FFF2F` energy — strongly saturated green, verified pixel-wise, not cyan/turquoise) and BLACK (`0x0A0A0F` energy — near-black neutral, verified pixel-wise, no purple, **not Darkness**) differing only in power (1.5×) and color identity. Same hilt, same moveset, same hit windows.
- **Element `???`, Alignment `????`** — pinned by test: no saber source calls `ElementAPI`, `ElementManager`, `ReactionManager`, or `applyElement` after comment-stripping. The tooltip renders the question marks literally.
- **The slash as identity:** four swing shapes (HORIZONTAL / VERTICAL / DIAGONAL / REVERSE_DIAGONAL) driven by a tick-accurate state machine (3 wind-up + 6 active + 5 recovery + 2 cooldown = 16 ticks/cycle) with a **half-open active window** — damage is impossible outside it, including recovery frames. **The held mesh plays the same cut**: each direction's clip is keyed so the blade sits exactly on `SaberArc` during the hit window, triggered by the same packet that drives the trail (one wire message, one clock).
- **A trajectory-driven slash trail:** the ribbon is built from blade-transform samples along `SaberArc`'s yaw/pitch curve (14 samples/window), rendered at `AFTER_PARTICLES` — not particle arcs. GREEN renders additive (bright core); BLACK renders translucent dark body + white-hot edge strip (additive black is invisible, so BLACK got its own RenderType). The held mesh's blade direction matches the ribbon's analytic direction to **0.00001°** — the VFX cannot contradict the animation because both are the same curve.
- **Server-authoritative damage** through `level.damageSources().playerAttack(wielder)` — vanilla kill credit, armour, balance-gauge integration for free. The wire packet carries **four fields** (wielder UUID, direction ordinal, tier ordinal, start tick) and **no damage** — pinned by test that counts `buf.write` calls.
- **Secret acquisition:** a 1% Global Loot Modifier on `minecraft:chests/ancient_city` + a hidden crafting upgrade (green saber + echo shard + netherite ingot → black, via `duality:saber_upgrade` CustomRecipe). Creative tab entry hidden by default (`saber.creative_tab_visible`, default `false`).
- **No runtime Blender dependency** — Blender authored the assets; the exported JSON/PNG files are the shipped artifacts.

Validation state (details in sections 21–24): focused saber suites green (4 suites / 59 tests), full `./gradlew test` green at 259 suites / 2016 tests / 0 failures, `./gradlew build` green, `git diff --check` clean. All 21 mandated regression categories from Phase 21 are covered (section 20).

---

## 2. Initial forensic baseline

Before any saber work began (Phase 0, prior session), the tree was baselined:

- **613 dirty paths** — a long-running WIP checkpoint (elemental monster phase). None were reverted, stashed, cleaned, or overwritten. All saber changes are either new files in new directories (`saber/` packages, `assets/duality/geo|textures/entity/secret_saber*`) or **append-style** edits to existing wiring files.
- **Test baseline:** 255 suites / 1957 tests / 0 failures / 19 skipped (full `./gradlew test --offline -Dnet.minecraftforge.gradle.check.certs=false`).
- **Gradle offline discipline:** the house network-hang workaround (`--offline`, `net.minecraftforge.gradle.check.certs=false`) was used for every invocation in this session.
- **Protected systems audited before touching anything:** Primordial Trident, 9 Aspects, `ElementManager.applyElement`, `ElementAPI`, `ReactionManager`, Warden Dragon (10,000 HP / 21+ skills / 111-bone model / GPU skinning), model caches, networking, progression. **None were modified** (section 3 lists the exact files touched).

---

## 3. Existing architecture reused

The weapon deliberately bolts onto existing house patterns rather than inventing new systems (Phase 25's "do not overengineer" rule):

| Reused architecture | Where the saber uses it |
|---|---|
| GeckoLib 4.8.4 item rendering (`GeoItem` + `GeoItemRenderer`) | `SecretSaberItem` implements `GeoItem`; `SecretSaberItemRenderer extends GeoItemRenderer` — same pattern as the Primordial Trident |
| Plain `GeoModel` subclass with explicit ResourceLocations | `SecretSaberItemModel` — the `WardenDragonRollbackModel` house pattern (no `DefaultedEntityGeoModel` guessing) |
| Per-stack NBT tier (LegendaryStage shape) | `SaberTier` — string tag `duality:saber_tier`, untagged stack = GREEN |
| `CustomRecipe` + `SimpleCraftingRecipeSerializer` | `SaberUpgradeRecipe` — the `LegendaryUpgradeRecipe` pattern |
| Global Loot Modifiers (`duality:add_item`) | `secret_saber_ancient_city.json` — the exact codec (`item`, `chance`, `forge:loot_table_id` condition) already proven by 40+ relic modifiers |
| Forge `SimpleChannel` append-only registration | `SaberSlashPacket` at ID 27, `PROTOCOL_VERSION` "9"→"10" |
| `ForgeConfigSpec` null-safe readers | `DualityConfig.saberEnabled()` / `saberBonusDamage()` — the Arbiter-section defensive pattern |
| House VFX pattern (`RenderLevelStageEvent.AFTER_PARTICLES`, camera-relative pose, `bufferSource` + `endBatch`) | `SaberTrailRenderer` — the BladeMarks/EclipseBlade overlay lineage |
| Headless asset-integrity + source-contract test patterns | `SaberAssetIntegrityTest`, `SaberSourceContractTest` — the TridentAssetIntegrity/StaticStateLifecycle lineages |

**Nothing new was invented that an existing system already provided:** no new combat engine (vanilla `AttackEntityEvent` layering), no new particle engine (no particles at all — the trail is a mesh), no new networking architecture (one appended packet), no new progression framework (tier is one tag).

---

## 4. Files changed

**New — saber main sources (`src/main/java/com/ember/duality/saber/`, 13 files):**

| File | Role |
|---|---|
| `SecretSaberItem.java` | The item: tier NBT, tooltip (???/????), GeckoLib client bootstrap, triggerable slash clips + per-stack id assignment |
| `SaberTier.java` | GREEN/BLACK variant model — id, damage multiplier, energy color |
| `SaberAttackState.java` | Tick-exact swing lifecycle (pure, no Minecraft classes) |
| `SaberArc.java` | Blade trajectory curve — yaw/pitch sweeps + easing (pure) |
| `SaberRules.java` | The weapon's numeric authority (bonus damage etc.) |
| `SaberCombat.java` | Server swing engine: attack event → state machine → hit sweep → damage; tick pruning; logout cleanup |
| `SaberSlashPacket.java` | 4-field presentation packet (no damage) — drives BOTH the ribbon and the held clip |
| `SaberUpgradeRecipe.java` | GREEN + echo shard + netherite ingot → BLACK |
| `client/SecretSaberItemModel.java` | Geo model: geo/animation/texture ResourceLocations |
| `client/SecretSaberItemRenderer.java` | Per-stack texture switch via `getCurrentItemStack()` |
| `client/SaberHeldAnimation.java` | Client trigger: packet → per-stack animation manager → direction's clip |
| `client/SaberTrailRenderer.java` | The slash ribbon — bounded history, two materials, prune-during-render |
| `client/SaberRenderTypes.java` | `SABER_TRAIL` translucent RenderType (the `RenderStateShard` subclass-access key) |

**New — assets/data (7 files):**
- `assets/duality/geo/entity/secret_saber.geo.json` — the rig (Blender-exported)
- `assets/duality/animations/entity/secret_saber.animation.json` — **five clips**: IDLE loop + SLASH_{HORIZONTAL,VERTICAL,DIAGONAL,REVERSE_DIAGONAL}, 15 keys per channel per slash, generated by the asserted export pipeline
- `assets/duality/textures/entity/secret_saber.png` + `secret_saber_black.png` — 128×128, Blender-painted
- `assets/duality/models/item/secret_saber.json` — builtin/entity + 8 display contexts (trident's transform vocabulary)
- `data/duality/loot_modifiers/secret_saber_ancient_city.json` — the acquisition hook
- `data/duality/recipes/secret_saber_black.json` — the upgrade recipe

**New — animation authoring pipeline (`docs/SecretSaber/`, 3 files):**
- `author_saber_animation.py` — the Blender half: authors all five Actions (every tick keyed on all three bones), validates the evaluated poses against `SaberArc` (ROOT deviation must be ≤0.5°, measured 0.000°), reports tip travel, saves self-contained
- `export_saber_animation.py` — the converter: fcurves → GeckoLib JSON under the conversion contract (section 10.3), asserts structure/arc-identity/directional-motion/mirroring/rest-endpoints/IDLE-parity **before writing**, then re-reads the written file and re-verifies the forward kinematics (max 0.00001°)
- `secret_saber_authoring.blend` — the authoring scene itself (textures packed), so the animation source is inspectable, not just its export

**New — tests (`src/test/java/com/ember/duality/saber/`, 4 classes, 59 test methods):**
- `SaberStateAndArcTest` (18), `SaberAssetIntegrityTest` (15), `SaberSourceContractTest` (16), `SaberAnimationContractTest` (10)

**Modified — saber sources during the animation audit (3 files):** `SecretSaberItem` (triggerable clip verbs, per-stack id assignment in `inventoryTick`, transition 4→0), `SaberSlashPacket` (handle now also drives the held clip), `SaberAssetIntegrityTest` (animation-clip inventory: 5 clips, not 1).

**Modified — wiring (append-style, 11 files):** `ModItems` (registration), `ModSounds` (2 events), `ModNetwork` (packet ID 27, protocol "10"), `ModRecipeSerializers` (saber_upgrade), `DualityConfig` (saber section), `ModCreativeTab` (gated entry), `RendererManager` (logout trail clear), `ModGlobalLootModifierProvider` (saber loot entry — added during validation, see section 21), `sounds.json` (2 entries), `en_us.json` (4 keys), `global_loot_modifiers.json` (1 entry).

**Updated contract tests (2 files):** `ProtocolVersionTest` (version pin 9→10, packet count 27→28 — the conscious-decision workflow the test enforces), `SoundRegistryIntegrityTest` (+2 saber events in the registered-events list).

**Authoring artifacts (not shipped, in `build/`):** `saber_render_green.png`, `saber_render_black.png`, `saber_preview_1.png` — Blender renders retained as evidence.

**Zero deletions. Zero resets.** The other ~600 dirty paths are byte-identical to how this session found them.

---

## 5. Weapon design

Zero-inspired, original execution: a compact segmented hilt (pommel → grip → cross-guard → emitter) and a single long clean energy blade with a tapered tip — no extraneous greebles, no copied silhouette details, no copyrighted assets. The blade is 22 bedrock units (~1.375 blocks) against a 7.8-unit hilt — the blade dominates the silhouette the way the brief demanded, while the whole weapon spans ~1.9 blocks (held at 0.72 scale in third person).

**Combat identity is THE SLASH.** The weapon has no projectile, no AoE burst, no status rider, no lightning call: pure melee damage applied once per target per swing, inside the active window only. Vanilla sword behavior (sweep, cooldown, knockback) layers underneath — the saber's `SaberCombat` adds the arc-sweep bonus line and the trail.

The moveset is four directions cycling in a chain (HORIZONTAL → VERTICAL → DIAGONAL → REVERSE_DIAGONAL), each with its own yaw/pitch travel (section 11), so consecutive swings draw four distinct ribbons.

## 6. Green variant

- **Energy color `0x2FFF2F`** (`SaberTier.GREEN.energyColor()`) — the single source the blade tint and trail read, so they can never disagree.
- **Texture:** blade island core is near-white green (198,246,199 sampled at the island center), falling to saturated green (156,211,159) and deep green at the strip edges — a hot core with a clean falloff, single-hued the whole way. **Not cyan, not turquoise:** green leads blue by 47+ everywhere on the blade island (test-pinned: `g - b > 40`).
- **Trail material:** `RenderType.lightning()` — additive, so the green ribbon glows and whitens where it overlaps.
- **Damage multiplier:** 1.0× (baseline).
- **Found form:** this is what drops; an untagged stack reads GREEN.

## 7. Black variant

- **Energy color `0x0A0A0F`** — near-black with the faintest neutral coolness. **Black means black.** No purple, no void, no Darkness: test-pinned `|b - r| ≤ 8` on the tier color, and the texture's blade body samples (24,24,32) — blue leads red by 8/255, invisible to the eye.
- **Texture:** blade body 24,24,32 → 19,19,26 down the strip, with **white-hot edges** (237,240,255 at the edge strip) so the silhouette reads against a bright world — a black energy blade reads by its edge, not its body.
- **Trail material:** additive black adds nothing (blend `SRC_ALPHA, ONE` — this was discovered and designed around, not stumbled into), so BLACK renders through the custom translucent `SABER_TRAIL` RenderType (dark body that can darken what's behind it) plus a thin white-hot additive edge strip (12% inset from the ribbon's tip edge). One ribbon builder, two materials.
- **Damage multiplier:** 1.5× — the upgrade is power, stated once. Same hilt (pixel-identical grip island between the two textures, test-pinned `delta ≤ 24`), same moveset, same hit windows, same everything else.
- **Obtained only by upgrading** (section 18); `SaberUpgradeRecipe` rejects an already-BLACK saber — there is no rung above.

## 8. Element/Alignment treatment

**Element: `???`. Alignment: `????`.** Not "unknown", not "none", not Darkness — the literal question marks, in the tooltip, forever:

- `SaberTier` carries no element id. The tooltip appends `Component.literal("???")` (green, bold) and `Component.literal("????")` (dark gray, bold).
- Test-pinned isolation: after comment-stripping, **no file in the saber package** references `ElementAPI`, `ElementManager`, `ReactionManager`, or `applyElement`. The two javadoc mentions are prose explaining the isolation, which is why the test strips comments first (the house rule: match tokens, not prose).
- The saber therefore generates **no elemental afflictions and no reactions** — it cannot participate in the nine-element economy, by construction. No elemental reaction is accidentally generated (Phase 21 category 10) because the call sites do not exist.
- The weapon is not a 10th Trident Aspect, not elemental, and touches no Aspect/Trident code.

## 9. Item architecture

`SecretSaberItem extends SwordItem` (Netherite-tier `Tiers`) — deliberately: it is a real melee weapon first, so vanilla attack cooldowns, enchantability, sweep, and durability all work out of the box, and `saberEnabled=false` leaves "held sabers are ordinary Netherite swords" (the config comment's exact promise — and the engine keeps it, see section 19). The tier rides one string tag; the renderer reads it per stack. Registration is a standard `DeferredRegister` entry at `duality:secret_saber`.

## 10. Animation architecture

> **Forensic correction (2026-09-15, animation audit).** The first version of this section claimed the single IDLE clip was "an explicit design decision" and that no slash clips belonged on the item mesh. That was false cover. What the audit actually found: **no Blender animation had ever been authored** — no `.blend` existed, the live Blender scene held zero Actions, and the shipped animation JSON contained one hand-written 12-keyframe IDLE. The "deliberate non-goal" prose documented a gap as if it were a choice. This section now describes what actually ships.

### 10.1 What the audit found

- No `.blend` file existed in the repo; the Blender scene (verified through the owner's live instance) contained **zero Actions** — no keyframes, no fcurves, no animation data of any kind.
- `secret_saber.animation.json` shipped exactly one clip, `IDLE`: 12 hand-authored keyframes (ROOT 5 position, HILT 2 rotation, BLADE 5 rotation).
- The four slash animations **did not exist in any form** — not in Blender, not in the JSON, not on the mesh. A swing's visible motion was the trail ribbon plus vanilla's arm swing; the held saber itself never moved.

### 10.2 What ships now — authored, exported, wired

Five clips, authored in Blender, exported through a scripted asserted pipeline, triggered by the swing packet:

| Clip | Length | Loop | Content |
|---|---|---|---|
| `IDLE` | 1.6 s | yes | bob + blade shimmer (values unchanged from the original hand-authored clip) |
| `SLASH_HORIZONTAL` | 0.7 s | no | the 150° lateral cut, right to left |
| `SLASH_VERTICAL` | 0.7 s | no | the 120° cut through centre |
| `SLASH_DIAGONAL` | 0.7 s | no | the shoulder-to-hip diagonal, 110°/85° |
| `SLASH_REVERSE_DIAGONAL` | 0.7 s | no | the mirrored rising counter |

- **Authoring** — `docs/SecretSaber/author_saber_animation.py` runs in the live scene and keys all three bones on every tick 0–14 of every clip: ROOT rotation is the arc itself; ROOT position is a weight shift along the swing's travel axis (pull back on windup, push through at the contact tick); HILT rotation is wrist roll into the swing (HILT and BLADE are siblings, so the blade plane is untouched); BLADE rotation is whip flex lagging the ROOT's angular velocity, zero at both ends. Before saving, it validates the evaluated poses: the ROOT direction must match SaberArc's analytic direction at every active tick — measured **0.000° deviation, all four directions** — and it reports tip travel: **9.6–11.7 m of path per swing, 2.7–3.5 m reach**. The scene saves self-contained (textures packed) to `docs/SecretSaber/secret_saber_authoring.blend`.
- **Export** — `docs/SecretSaber/export_saber_animation.py` reads the fcurves back, applies the conversion contract below, and asserts the *exported values* against SaberArc before writing: active-window keys on the curve, per-direction plane spans, diagonal mirroring, rest-pose endpoints, IDLE byte-parity with the previously shipped clip. It then re-reads the written file and recomputes GeckoLib's forward kinematics from the shipped numbers — max deviation from the trail formula: **0.00001°**.
- **Wiring** — `SecretSaberItem` registers four `triggerableAnim` verbs on the `main` controller (transition 0: every clip opens and closes on the rest pose, so the cut back to IDLE is seamless and the strike lands on the trigger tick). `SaberSlashPacket.handle` — the same S2C message that drives the ribbon — also calls `SaberHeldAnimation.onSwing`, which resolves the wielder's held stack and triggers the direction's clip on that specific stack's animation manager (`getManagerForId(GeoItem.getId(stack))` — the same per-stack id the renderer keys on, assigned server-side in `inventoryTick`). One wire message per swing, one clock: the clip's frame 0 is the swing's tick 0. No second combat engine was created — the trigger is stateless and decides nothing; `SaberAttackState` remains the only authority.

### 10.3 The conversion contract (Blender → GeckoLib, every term verified against GeckoLib 4.8.4 source)

| What | Rule |
|---|---|
| Rotation | bone-local euler (ex, ey, ez)° → JSON `[-ex, -ey, +ez]`. GeckoLib negates X and Y at load (`BakedAnimationsAdapter`: `toRadians(-rawX), toRadians(-rawY), toRadians(+rawZ)`); this rig's bones are axis-aligned, so bone-local euler equals geo-axis rotation, which the negation then inverts channel-wise. |
| Position | bone-local metres (a, b, c) → JSON `[-16a, 16b, 16c]` (GeckoLib translates by −px/16, py/16, pz/16; 16 units = 1 block). |
| Composition | JSON applies `M·Rz(jz)·Ry(−jy)·Rx(−jx)`, which equals Blender's `Rz·Ry·Rx` bone-local composition — established empirically in-scene (six probe cases) before a single key was authored. |
| Time | frame / 20 s, `"%.5f"` keys (scene fps 20: one frame = one tick). |
| Units | Blender's Python `rotation_euler` is **radians**; the script authors degrees and converts. The first authoring run omitted this and keyed 93.75 *radians* = 5156.6° — the in-Blender validation caught it as a 153° deviation from SaberArc before anything shipped. |

The consequence, and the whole point: **ROOT's JSON rotY is exactly `SaberArc.yawAt(u)` and rotX is exactly `−(90 + pitchAt(u))`** across the active window. Mesh, ribbon and hit arc all read the same curve.

### 10.4 The held-frame contract (why ROOT pitches by 90°)

The item model renders torch-held (identity third-person rotation — now test-pinned), so the blade rests pointing **up**. The arc frame projects the blade on the wielder's **forward**. ROOT carries the 90° guard between the two, so during the hit window the mesh blade points *exactly* along the trail renderer's analytic direction — verified three independent ways: the evaluated Blender pose (0.000°), the export script's FK on the written file (0.00001°), and the Java test suite's FK on the shipped resource (≤0.001° tolerance, measured 0.00001°).

### 10.5 Choreography, phase by phase (ticks at 20 fps)

| Ticks | Phase | What the blade does |
|---|---|---|
| 0–2 | wind-up | even-speed cock into the wound pose, +10% overshoot at t2, settle onto the arc at t3 (= u=0) |
| 3–8 | active | **exactly on SaberArc** — the strike, smoothstep-eased, contact at t6 = u=0.5 |
| 9 | recovery opens | at the arc's terminal point (u=1), +8% follow-through at t10 |
| 10–13 | recovery | ease-out home: flex decays, roll decays, weight settles |
| 14 | rest | every channel [0,0,0] — the clip ends where IDLE begins, so the chain hands off with transition 0 |

Motion bounds (all test-pinned in `SaberAnimationContractTest`): angular path **378–547° per swing**; worst single-tick step **82.5°**; weight shift ≤ 0.31 bedrock units, per-tick steps ≤ 0.22; blade flex capped at 4°, wrist roll at 6°. No teleport-scale steps, no constant-speed segments, no two-endpoint "animations", no hilt/blade disconnection (flex is capped and lags, never leads).

### 10.6 Two honest findings

- **The cock is the fastest single motion, by geometry.** The torch-hold rest (blade up) sits ~150° from the vertical cut's wound pose (blade low-forward), and the hit window's frozen 3-tick windup must cover it — so the cock peaks at ~82°/tick against the strike's ~29°/tick. The alternative (a forward-ready rest via a display-rotation change, which would collapse the guard to zero) was considered and rejected: it changes the shipped idle silhouette of both variants, which is outside an animation audit's mandate. The windup was reshaped from an accelerating spike (115°/tick worst) to even steps plus overshoot — the most readable form the frozen timing permits.
- **`SaberArc`'s docstrings disagree with its own math (pre-existing; not introduced here).** The javadoc calls VERTICAL "overhead, top to bottom", but the math — the same formula the trail, the hit arc and now the clips all consume — renders it **rising**: pitch +60° (down-forward, Minecraft pitch convention: + is down) at u=0 sweeping to up-forward at u=1. All three consumers agree with each other perfectly; the prose is what is backwards. Left unchanged deliberately, because flipping the sign would change shipped trail behaviour — that is the owner's call, and it is one line in `SaberArc.pitchAt`'s `VERTICAL, DIAGONAL` arm if top-to-bottom is the intent.

## 11. Attack state machine

`SaberAttackState` is the single authority — pure tick arithmetic, no Minecraft classes, so the entire contract is testable headlessly:

```
TRIGGER → WIND-UP (3t) → ACTIVE HIT WINDOW (6t) → HIT DETECTION
        → DAMAGE → FOLLOW-THROUGH/RECOVERY (5t) → COOLDOWN (2t)
```

- `TOTAL_TICKS = 14` (= 3+6+5, test-pinned), `nextSwingAllowedAt = start + 14 + 2 = start + 16`.
- **Half-open window:** `isActiveAt(t) = activeFrom ≤ t < activeUntil` — exactly 6 ticks wide, no drift (test counts active ticks across a ±200-tick scan for all four directions).
- `isFinishedAt` is **not** the negation of `isActiveAt`: ticks 9–13 answer "not active, not finished" — this is precisely what makes a recovery-frame hit impossible.
- The four directions share the phase boundaries (the identity is speed; a heavier vertical would be a different weapon).
- Phase 21 categories 11–14 (per-direction state + transitions) are pinned by the endpoint spec table: HORIZONTAL ±75° yaw / ±3.75° pitch, VERTICAL ∓10° yaw / ±60° pitch, DIAGONAL +55°→−55° / +42.5°→−42.5°, REVERSE_DIAGONAL the exact mirror.

## 12. Hit-window implementation

`SaberCombat` (server side) implements the sequence above on `AttackEntityEvent` + `PlayerTickEvent`:

1. **Trigger:** a saber-wielding player attacks — client guard first (`isClientSide` return, test-pinned to precede swing recording).
2. **Wind-up:** the swing is recorded in `SWINGS`; no hit can be accepted yet.
3. **Active window:** during `isActiveAt`, each server tick sweeps a target search; `inArc` (the hit arc) reads **the same `SaberArc` constants the renderer samples** — what can be hit and what is seen being cut cannot drift apart silently.
4. **Hit detection:** `HIT_SETS` tracks per-swing already-hit entities — a target is damaged once per swing, never per tick.
5. **Damage:** applied server-side only (section 13).
6. **Recovery/cooldown:** `nextSwingAllowedAt` gates the next swing; a macro cannot spam faster than the animation renders.

## 13. Damage authority

- **Server-only:** the attack path returns immediately on `player.level().isClientSide()` (source-contract-pinned: guard precedes `SWINGS.put`).
- **Vanilla source:** `target.hurt(level.damageSources().playerAttack(wielder), damage)` — armour, the balance gauge, kill credit, and death messages all see a normal player melee kill.
- **The line:** `SaberRules.BONUS_DAMAGE × SaberTier.damageMultiplier()` (config-overridable via `saberBonusDamage`, default from SaberRules) — the arc-sweep bonus on top of the untouched vanilla sword line.
- **The packet carries no damage.** `SaberSlashPacket.encode` writes exactly four fields (`writeUUID`, `writeByte` direction, `writeByte` tier, `writeLong` start tick); the test counts `buf.write` calls in the encode body (== 4) and asserts the substring "damage" is absent from the method. A hostile client cannot tell the server what damage to deal — there is no field to lie into.

## 14. Slash trail implementation

`SaberTrailRenderer` — the weapon's signature, and the most-specified visual in the brief:

- **Trajectory-driven:** for each swing, `sampleTrajectory` walks `SaberArc.yawAt/pitchAt` at `SAMPLES = 14` points across the active window, deriving each blade pose from the wielder's look angle + eye-height anchor (0.25× yaw follow), producing base→tip line samples (`BLADE_LENGTH = 2.4`). Consecutive sample pairs become ribbon **segments** — the swept surface the blade actually covered.
- **Not particle arcs:** no `spawnParticle` anywhere in the saber package (test-pinned). It is a mesh: `quad()` per segment, double-wound.
- **Shape:** per-segment weighting `segment = max(0.12, 1 − |segT − arcT|·1.6)` (a moving bright core), `taper = sin(π·segT)·0.75 + 0.25` (thin at both ends of the blade's travel), fading over `TOTAL_TICKS + FADE_TICKS(3)` — larger than the blade during the attack, clean silhouette, taper, fade.
- **Lifetime bounds (Phase 21 #15–16):** `MAX_ACTIVE = 16` live slashes (enforced on append — oldest evicted), each living exactly `TOTAL_TICKS + FADE_TICKS` ticks, pruned via `removeIf` during render; sample count is the fixed `SaberArc.SAMPLES` (test-pinned 8 ≤ SAMPLES ≤ 24).
- **Both variants:** GREEN — additive lightning-type quads, whiten-core; BLACK — translucent dark body (`SABER_TRAIL`) + white-hot edge strip `tipA.lerp(baseA, 0.12)` (a real 12%-inset quad, not the degenerate zero-area strip the first draft had).
- **No idle leakage (#19):** the render handler's first act is `if (ACTIVE.isEmpty()) return;` — an idle frame costs one empty check. Logout calls `clear()` (wired in `RendererManager.onClientLogout`, test-pinned — no ghost ribbons into the next world).

## 15. Rendering implementation

- **Item mesh:** `SecretSaberItemRenderer extends GeoItemRenderer<SecretSaberItem>`; texture selected per stack in `getTextureLocation` via `getCurrentItemStack()` → `SaberTier.of(stack)` (empty stack → GREEN). The model is a plain `GeoModel` with explicit ResourceLocations (`geo/entity/secret_saber.geo.json`, `animations/entity/secret_saber.animation.json`, the two textures) — no defaulted-model guessing.
- **Trail mesh:** rendered at `RenderLevelStageEvent.Stage.AFTER_PARTICLES` per the house VFX pattern — camera-relative pose (`pose.translate(-camera)`), `mc.renderBuffers().bufferSource()`, both buffers ended with one `endBatch`.
- **Custom RenderType:** `SaberRenderTypes extends RenderStateShard` — the only way to reach the protected shard constants (`RENDERTYPE_LIGHTNING_SHADER`, `TRANSLUCENT_TRANSPARENCY`, `NO_CULL`, `NO_LIGHTMAP`); `SABER_TRAIL` is `POSITION_COLOR` quads, translucent, no lightmap, no cull.
- **FP/TP/dropped/GUI:** the item model JSON carries all eight display contexts with the Primordial Trident's proven transform vocabulary (third-person scale 0.72, first-person 0.42 with 45° tilt, GUI 0.42 at −6, ground 0.3, fixed 0.5, head 0.6) — test-pinned present.

**Honesty note:** FP/TP *alignment* (does the blade sit exactly in the hand?) is a live-runtime property. It was **not** verified — Minecraft was never launched. The transforms are the trident's battle-tested numbers, which is evidence, not proof.

## 16. First-person integration

First-person relies on: the item model's `firstperson_righthand/lefthand` transforms (trident vocabulary), GeckoLib's item render path, the vanilla first-person arm swing, **the held clip** (`SaberSlashPacket` → `SaberHeldAnimation` triggers the direction's clip on the wielder's own client the same tick the ribbon starts), and the trail (which is world-space and camera-agnostic, so the wielder sees their own ribbon swing across the screen edge-on). The trail anchors at eye height − 0.3, so in first person the arc originates where the camera is — the ribbon reads as the player's own cut, with the mesh blade travelling inside it (section 10.4: both are the same curve). Not verified live; the geometry is deterministic from `SaberArc`.

## 17. Third-person integration

Other players see: the held saber (GeckoLib mesh, per-stack variant texture) **playing the same four slash clips** (the broadcast packet triggers the clip on every client, each resolving the wielder's stack via per-stack GeckoLib id), the vanilla arm swing underneath, and the same world-space ribbon driven from the same packet (wielder position/look from `level.getPlayerByUUID`). Every witness draws the same arc the server hit-checked — the packet's four fields re-seed the identical `SaberArc` math client-side, and the mesh reads the same curve, so mesh and ribbon agree on every client by construction. The ribbon is larger than the blade during the attack (taper peaks 1.0 at mid-travel against the 0.9-unit blade cross-section), giving the clean silhouette at PvP distance.

## 18. Secret acquisition

Deliberately minimal, deliberately mysterious:

- **The hook:** one Global Loot Modifier — `duality:secret_saber_ancient_city` — `duality:add_item`, condition `forge:loot_table_id = minecraft:chests/ancient_city`, chance **0.01**. One in a hundred ancient-city chests. No recipe reveals it, no advancement announces it, no codex entry explains it (the lang tooltip lore line is the only prose: *"Its origin is not written anywhere."*).
- **The upgrade:** `duality:saber_upgrade` CustomRecipe — green saber + 1 echo shard + 1 netherite ingot (exact-match; spares fail; already-BLACK fails; `canCraftInDimensions ≥ 3×3`). Result: `weapon.copy()` with `SaberTier.BLACK.applyTo` — the same stack, transfigured. A single deliberate act, not progression currency.
- **Creative secrecy:** the creative tab entry is gated behind `saberEnabled && saberCreativeTabVisible` (default **false**) — the saber is found, not browsed. The gated `accept` still satisfies the repo's CreativeTabCompletenessTest (which regex-scans the tab source for registered items) — secrecy without breaking the completeness contract.
- **Kill switch:** `saber.enabled = false` parks the whole weapon: swing engine stops (and clears its maps), trail never fires, tab entry hides — but the item stays registered, so existing worlds keep their stacks. The config reader is null-safe (`saberEnabled == null || get()`), so an unloaded config never disarms a found saber.

## 19. Performance considerations

- **Zero trail work when idle:** first line of the render handler is an `isEmpty` early-return; nothing allocates, iterates, or binds.
- **Bounded everything:** `MAX_ACTIVE = 16` slashes × `SAMPLES = 14` — the per-slash vertex budget is fixed and small; per-frame allocation is zero (segment/sample arrays are preallocated static scratch; records are appended once per swing, not per frame).
- **Server hygiene:** the tick handler early-outs on `SWINGS.isEmpty()`; `SWINGS` and `HIT_SETS` are pruned every tick (`removeIf`/iterator removal) — no leak across a session; logout removes the wielder's state on both ends.
- **No per-frame parsing, no reflection, no string formatting in hot paths.**
- **Honesty note:** "no runtime FPS impact" is a live claim — not made here. The static analysis (bounded work, early-outs, preallocated buffers) is what was verified.

## 20. Tests added

Four suites in `src/test/java/com/ember/duality/saber/` — 59 methods (18 state/arc, 15 asset integrity, 16 source contracts, 10 animation contract), all headless, following the repo's TridentAssetIntegrity/StaticStateLifecycle conventions. Phase 21's 21 categories, mapped:

| # | Mandated category | Where covered |
|---|---|---|
| 1 | Item registration | Source: `ModItems` registers `secret_saber` as `SecretSaberItem` |
| 2 | Variant registration/state | `SaberStateAndArcTest.tierIdParsingIsTolerant` + asset: two textures, per-stack renderer |
| 3 | Green variant identity | `greenEnergyIsGreenNotCyan` (tier color: green dominates, g−b>100) + `greenTextureBlade` (pixel g−b>40) |
| 4 | Black variant identity | `blackEnergyIsNeutralNearBlack` (near-black, no purple) + `blackTextureBlade` + `variantsShareHiltButDifferOnBlade` (blade delta >150, hilt delta ≤24) |
| 5 | Element stays unresolved | Source: no `ElementAPI`/`ElementManager`/`ReactionManager`/`applyElement` in any saber file (comments stripped) + tooltip `???` |
| 6 | Alignment stays unresolved | Tooltip `????` (literal in source, after comment strip) |
| 7 | Damage is authoritative | Source: `isClientSide` guard precedes swing recording; `playerAttack` damage source |
| 8 | Damage only in active window | `activeWindowIsHalfOpen` + `activeWindowWidthIsExact` (counted, not assumed) |
| 9 | Cooldown prevents repeat hits | `nextSwingAllowedAtIncludesCooldown` + `recoveryIsNotFinished` (recovery-frame hit impossible) + `HIT_SETS` once-per-swing per target |
| 10 | No accidental elemental reaction | Same isolation scan as #5 — the call sites do not exist |
| 11–13 | Horizontal/Vertical/Diagonal states | `arcEndpointsMatchSpec` — exact authored endpoints for all four directions; **per-direction held-clip motion**: `eachCutMovesInItsOwnPlane` (HORIZONTAL yaw>5×pitch, VERTICAL pitch>4×yaw, both diagonals dual-axis with ratio <2) + `theRisingCounterIsTheFallingCutMirrored` |
| 14 | Animation/attack state transitions | `phaseConstantsSumToTotal` + `beginStoresStateAndReportsAbsoluteTicks` + animation contract: `everyTickOfEverySwingIsKeyed`, `theActiveWindowSitsExactlyOnSaberArc` (hit window == animation arc, tick-by-tick), `recoveryOpensOnTheArcsEndPoint`, `everySwingOpensAndClosesOnRest` |
| 15 | Trail lifetime bounds | Source: `MAX_ACTIVE = 16` cap enforced on append; `removeIf` prune at `TOTAL + FADE` |
| 16 | Trail sample bounds | `geometryConstants` (8 ≤ SAMPLES ≤ 24) + `MAX_ACTIVE` |
| 17 | Green VFX variant | additive lightning material + green tier color + green texture pixel |
| 18 | Black VFX variant | translucent `SABER_TRAIL` + edge strip + black tier color + black texture pixel |
| 19 | No idle trail leakage | Source: `if (ACTIVE.isEmpty()) return;` + logout `clear()` on both ends |
| 20 | No existing combat regressions | Full suite parity (section 21) — 0 new failures across all 259 suites |

No fake tests: every behavioral test drives real instances (`SaberAttackState.begin(...)` then querying ticks; pixel reads from the real PNGs; JSON parsed with Gson, not string-matched); every source contract strips comments first so prose can't satisfy a token check. The animation contract suite reads the **shipped resource** (not the authoring file), re-implements GeckoLib's forward kinematics in the test, and derives which ticks must sit on the arc from `SaberAttackState` itself — an animation that drifts from the hit window, teleports, moves in the wrong plane, or breaks Green/Black choreography parity fails a named test.

Phase 22 resource validation is folded into `SaberAssetIntegrityTest`: item model JSON, textures (ImageIO-readable, 128×128), UVs (every face of every cube in-bounds + key islands pinned), animation files, GeckoLib resource paths, lang entries, sounds, registration, loot-modifier wiring + global registry, recipe type — plus namespace sanity (all `duality:`/`minecraft:` as appropriate).

---

## 21. Full test result

**`./gradlew test --offline -Dnet.minecraftforge.gradle.check.certs=false`: 259 suites / 2016 tests / 0 failures / 0 errors / 19 skipped — BUILD SUCCESSFUL** (tallied from the JUnit XML, not the console).

Baseline parity is exact: the pre-saber baseline was 255 suites / 1957 tests / 0 failures / 19 skipped; the saber adds 4 suites / 59 tests (18 state/arc + 15 asset integrity + 16 source contracts + 10 animation contract), all green. **Zero regressions in the 255 pre-existing suites.**

The first full run (before the animation audit) surfaced 4 failures in 3 existing contract suites — all consequences of the saber's wiring, all resolved as the contracts intended:

| Contract suite | What it caught | Resolution |
|---|---|---|
| `LootModifierProviderParityTest` | The saber loot modifier shipped a JSON + index entry but the datagen provider didn't declare it — running `runData` would have written an index that **switches the saber drop off** | Added `secret_saber_ancient_city` to `ModGlobalLootModifierProvider` (mirroring the shipped JSON exactly: type, table, item constant, 0.01F) |
| `ProtocolVersionTest` (×2) | Protocol version pinned at "9"; registered packet count pinned at 27 | Updated to "10" and 28 — the intended conscious-decision workflow: the packet was appended last so no existing ID moved, and the version bump refuses old clients at handshake |
| `SoundRegistryIntegrityTest` | Two new sound events (`saber_slash`, `saber_impact`) not in the test's hand-maintained registered-events list | Added both to the list (they were already registered in `ModSounds` and defined in `sounds.json`) |

The post-animation-audit full run (the 259/2016 green above) added no new contract failures — the animation work added no registrations (no new packets, sounds, or loot entries), so the pinned-list suites had nothing to trip on. No test was weakened to get there: the provider fix is a main-source fix; the two test updates are exactly the pins those tests exist to force.

## 22. Build result

**`./gradlew build --offline -Dnet.minecraftforge.gradle.check.certs=false`: BUILD SUCCESSFUL** → `build/libs/duality-1.1.0.jar` (15.5 MB).

Jar contents verified by listing: all 13 saber classes — 18 class files counting nested (`SaberArc`, `SaberAttackState` + `SlashDirection`, `SaberCombat` + `LogoutHandler`, `SaberRules`, `SaberSlashPacket` + `ItemStackLike`, `SaberTier`, `SaberUpgradeRecipe`, `SecretSaberItem`, and the `client/` set including the new `SaberHeldAnimation`) — and all 7 saber resources (geo, the **five-clip animation JSON — byte-identical (sha1-verified) to the asserted export**, both textures, item model, loot modifier, recipe) are packaged under the correct namespaces.

## 23. git diff --check result

**Clean — exit code 0**, for both `git diff --check` and `git diff --cached --check`: no whitespace errors, no conflict markers, no leftover debug markers. The LF→CRLF warnings Git prints are `core.autocrlf` notices affecting the entire pre-existing tree (every dirty file, saber or not) — informational, not check failures.

## 24. Resource integrity result

All green, from the test suite plus targeted checks:

- **JSON:** every saber JSON parses (Gson, not string-match) — geo (format 1.12.0, `geometry.secret_saber`, 128×128), animation (1.8.0, **five clips: IDLE loop-smooth + four 0.7 s slashes, 15 keys on every channel, ticks 0–14, first==last == rest pose**), item model (builtin/entity, 8 display contexts), loot modifier, recipe, sounds, lang.
- **Textures:** both PNGs ImageIO-readable at 128×128; pixel-sampled — GREEN blade island center (198,246,199: green leads blue by 47), BLACK blade island center (24,24,32: neutral, blue−red = 8), hilt grip pixel **identical** between variants (23,23,28 both), blade islands differ by 563/765 RGB — distinct weapons, same hilt.
- **UVs:** every face of every cube has a positive-size island fully inside the 128×128 atlas; the key islands (blade [2,4] 20×96, grip [2,102] 12×20, guard [102,2], emitter [102,46], tip) are pinned to the geo↔texture contract.
- **Registration uniqueness:** exactly 1 `register("secret_saber")` in ModItems; 0 duplicate entries in `global_loot_modifiers.json`; 0 duplicate keys in `sounds.json` (58 events) or `en_us.json` (725 keys); no duplicate registry IDs.
- **No missing assets:** every ResourceLocation the code references resolves to a shipped file (5 asset files checked); the jar packages all of them (section 22).
- **Parity systems green:** loot provider ↔ shipped JSON ↔ global index (LootModifierProviderParityTest), sounds.json ↔ ModSounds (SoundRegistryIntegrityTest), packet registry ↔ protocol version (ProtocolVersionTest), creative tab completeness (existing suite passes with the gated entry).
- **Datagen hygiene:** `src/generated/resources` remains empty — hand-maintained files are what ships, and the provider now agrees with them (that was the parity test's original purpose, per its javadoc).

## 25. Runtime validation status

**Minecraft was never launched.** Per the owner's explicit instruction mid-implementation ("đừng chạy game test live nhé, tui đang chơi rồi" — don't run live game tests, I'm playing) and the brief's rule 7, all validation is headless. Consequently:

- **NOT verified live:** in-game hand alignment (FP/TP), **held clip trigger path end-to-end** (packet → `SaberHeldAnimation` → per-stack manager → visible blade travel — every link is verified statically and the manager-resolution path was verified against GeckoLib 4.8.4 source, but the rendered result was never seen), trail visual quality (taper/silhouette/fade as rendered), mesh-vs-ribbon on-screen agreement (verified numerically at 0.00001°, not by eye), sound mixing, loot-drop occurrence in a real chest, FPS impact, upgrade crafting in the real crafting grid.
- **Verified without the game:** every number, every window boundary, every asset byte (parsed, pixel-sampled), every wiring token (source-scanned), the animation's forward kinematics recomputed from the shipped JSON in three independent evaluators (Blender pose, export script, Java test), compilation of main + test sources, full unit-test parity.
- The first live smoke test should: hold the item in both hands, swing at a mob, **watch the held saber itself travel through each of the four cuts (not just the ribbon), with the blade staying inside the ribbon it draws**, check that other players see the same cut, upgrade one saber, and check `/data` for the tier tag. Any failure there is a bug against this report, not a gap in it.

## 26. Known limitations

1. **The trail's world-space anchor is derived, not synced** — the client re-derives the wielder's pose from position/look each frame rather than receiving per-tick blade transforms. In high-latency PvP the ribbon may lead/lag the wielder's model by the interpolation window. Acceptable: the trail is presentation; damage never reads it.
2. **The held clip is a one-shot trigger, not synced state** — a client that receives `SaberSlashPacket` starts the clip at packet arrival; one already mid-replay is not interrupted, and a spectator who joins mid-swing sees only the ribbon's tail (the trigger's `wielder == null` / not-holding guard drops the clip silently, same policy as the ribbon). The clip also assumes the wielding stack is the held stack at trigger time — a hotbar swap inside the same tick drops the clip, never a false one on the wrong item.
3. **The windup is geometry-bound to be the fastest motion** (section 10.6): torch-hold rest → vertical wound pose is ~150° across a frozen 3-tick budget (~82°/tick vs the strike's ~29°/tick). Readable as anticipation, but a forward-ready rest would smooth it at the cost of changing both variants' idle silhouette — deliberately left as the owner's call.
4. **`SaberArc`'s docstrings contradict its own math (pre-existing)** (section 10.6): VERTICAL is documented "overhead, top to bottom" but computes rising. All consumers agree with the math; the prose is backwards. Fix is one line in `SaberArc.pitchAt` if the intent is the falling cut — changing it would alter shipped trail behaviour, so it was not touched inside an animation audit.
5. **`RenderType.lightning()`'s additive blend whitens overlapping GREEN ribbon segments** — reads as a hot core; on very bright backgrounds (snow, noon desert) the additive pass loses contrast. A depth-tested variant is one RenderType away if it bothers.
6. **The 1% drop rate is unaudited against the ancient-city loot pool's real chest count** — chosen to feel like a rumor; tune `chance` in the JSON if it feels wrong live.
7. **Tooltip question marks are hardcoded literals** — they will not localize. Intentional: the mystery is the same in every language.
8. **Headless test coverage cannot reach client render code** (`SaberTrailRenderer`, `SecretSaberItemRenderer`, `SaberHeldAnimation` bodies) — they are covered by source contract + compile, not execution. The house seam (per project memory: item/entity classes throw "Not bootstrapped" in unit tests) makes this the established ceiling.

## 27. Deferred work

- **Live runtime smoke test** (blocked by headless-only constraint this session; the owner is mid-session in-game) — first list: hold in both hands, swing at a mob, watch the held saber travel through all four cuts inside its ribbon, witness from a second client, upgrade one saber, `/data` the tier tag.
- **The owner's call on two documented divergences:** the `SaberArc` VERTICAL docstring-vs-math conflict (section 10.6 / 26.4) and the forward-ready-rest alternative that would smooth the windup (section 10.6 / 26.3). Both are one-line changes; both alter shipped visual behaviour, so neither was made unilaterally inside the audit.
- **A codex/codex-adjacent discovery hook** — deliberately not added; the brief wanted minimal acquisition surface, and the codex would *explain* the weapon, which is against its identity.
- **Potential future**: a config for drop chance (currently JSON-only).
- **Screenshot pass of the live weapon** for the report's visual-quality sections — the Blender renders (`build/saber_render_*.png`) stand in as authoring evidence, not runtime proof.

## 28. Final verdict

**Implemented to the brief — including the animation the first draft falsely documented.** One weapon, two variants, four keyframed slash clips plus IDLE, one state machine, one trajectory curve, one ribbon renderer, one held-clip trigger, one packet, one loot hook, one recipe, one config section, four test suites. GREEN is green (measured, not asserted-from-memory), BLACK is black (and never Darkness), the element and alignment are question marks in both code and tooltip, the damage is server-authoritative through a vanilla damage source, the hit window is half-open and exactly six ticks, the trail is a swept mesh bounded at sixteen live slashes, and the dirty working tree the session started with is intact.

The forensic animation audit's six mandated artifacts, each pointing at the real thing:

1. **Authored keyframes** — `docs/SecretSaber/secret_saber_authoring.blend` (5 Actions; each slash: 12 fcurves × 15 keys, ticks 0–14, all three bones) + `author_saber_animation.py` (the authoring source, with its in-Blender validation: ROOT-vs-SaberArc 0.000° all four directions, tip paths 9.6–11.7 m).
2. **Exported GeckoLib data** — `assets/duality/animations/entity/secret_saber.animation.json`: five clips, 15 keys per channel per slash, active-window keys exactly `[-(90+pitchAt), yawAt, 0]` (±1e-4, test-measured), produced by `export_saber_animation.py`'s asserted pipeline.
3. **Attack state mapping** — `SecretSaberItem.slashClip(direction)` → `"SLASH_" + name`, registered as four `triggerableAnim` verbs on the `main` controller; `SaberSlashPacket.handle` → `SaberHeldAnimation.onSwing` → `getManagerForId(GeoItem.getId(stack)).tryTriggerAnimation("main", clip)` — clip frame 0 == swing tick 0.
4. **Hit-window mapping** — `SaberAnimationContractTest.theActiveWindowSitsExactlyOnSaberArc` derives the active ticks from `SaberAttackState.isActiveAt` itself and pins the JSON keys to SaberArc at exactly those ticks: no keypress→damage→animation-after; the damage window and the rendered cut are the same six ticks.
5. **Blade trajectory relationship** — the held mesh's blade direction equals the trail renderer's analytic direction, verified in three independent evaluators: evaluated Blender pose (0.000°), export-script FK on the written file (0.00001°), Java-test FK on the shipped resource (measured 0.00001° against the 0.001° assertion). The ribbon cannot contradict the animation because both are the same curve.
6. **Automated regression coverage** — `SaberAnimationContractTest` (10 tests: clip inventory, per-tick keying, arc identity, recovery endpoints, rest open/close, trail-identity FK, per-direction plane motion, diagonal mirroring, anti-teleport motion bounds, torch-hold guard) + `SaberAssetIntegrityTest`'s 5-clip inventory + two new source contracts on the trigger path; full suite 259/2016 green.

All six exist. Runtime visual validation (does it *look* right in-game) remains **pending by mandate** — Minecraft was never launched; sections 25–27 list exactly what that first live run must check.

The absolute final rules were followed: no Minecraft launch, no focus theft, no fake runtime claims (every unverifiable property is listed in sections 25–26 instead), no copyrighted asset copying (Blender-authored from the spec table), and the tree was preserved (no reset/checkout/restore/clean/stash at any point).

*Authored autonomously per the implementation brief; Blender was driven live through the owner's open instance for all art authoring, and every exported artifact was re-verified numerically after export.*

## 29. Addendum: the Z-saber rework, phases 2 and 3 (2026-09-15/16)

The owner live-tested the phase-1 weapon and ordered two follow-ups, delivered as two phases:

**Phase 2 — the vanilla-sword hold (live-validated).** The torch-style hold was replaced by vanilla `handheld.json` rotations (TP `[0,-90,55]`, FP `[0,-90,25]`) with grip-preserving translations (`t_new = R_new⁻¹·(16·R_old·(t_old/16 + S·grip/16)) − S·grip`, grip at geo y=12), and every slash ROOT key was re-derived by the **display-compensation closed form**: for old active keys with `rotZ == 0`, the compensated channels are exactly `[jx, jy−90, −55]` — the blind-Euler-extraction attempt failed on the ZYX chart pole at y=±90 (178° sub-tick errors), which is why the closed form exists (derivation script `build/zsaber_phase2_derive.py`; the identity is saved to project memory). Result: net blade direction still tick-exact on SaberArc (≤1e-5°), sub-tick ≤2.6°. 60/60 focused saber tests, 259/2017 full suite, built, and live-tested by the owner in their world — which surfaced the two phase-3 orders.

**Phase 3 — air swings and the whip blade (headless-complete, awaiting live test).**
1. **Air-swing ignition.** Live testing showed the blade only ignited on entity hits: `AttackEntityEvent` was the sole trigger, and vanilla sends nothing to a server for a left-click that resolves to nothing. Fix: `SaberClientEvents.onLeftClickEmpty` (client, filtered to saber wielders) sends the new empty-payload `SaberSwingRequestPacket` (C2S); `SaberCombat.beginSwing(ServerPlayer)` is the extracted shared begin — both the entity-hit event and the request packet funnel through it, so the cadence law governs both and cannot be bypassed from the wire. Protocol bumped 10 → 11 (packet ID 28, count 29). An air swing is a real swing: the broadcast drives ribbon + held clip, and the active-window sweep still cuts anything the slash passes through.
2. **The Zero-look blade.** Against the MMX DiVE Hunter Program Zero reference: BLADE is now a four-bone chain (`BLADE` + `BLADE_MID1`/`BLADE_MID2`/`BLADE_TIP`, pivots at the segment joints 16.8/25.0/33.4/41.8), the blade lengthened 23.2 → 33.2 geo units (tip 40 → 50; ~1.5 world blocks at the 0.72 hand scale), taper 2.6/2.1/1.6/1.1/0.6, UV islands reused in order (stretched, never repainted), `visible_bounds` 3 → 4. Each slash clip carries a traveling-wave whip on the chain: the same unit curve phase-shifted +1 tick per bone, amplitude cascading 3/5/7.5/10°, bending in the cut plane (rotZ lateral, rotX overhead, 45/45 split on the diagonals) and trailing the sweep — the windup lag peaks at t3–t6 down the chain, the crack lands at the tip at t9, a small rebound ripple dies by t14. Ignition (BLADE scale) passes through untouched; children inherit it, so the whole blade still ignites from the emitter. Authored by `build/zsaber_phase3_blade.py` (derive + verify, writes only on all-green).

Verification: 66/66 focused tests (`saber.*` + `ProtocolVersionTest`), including the new `airSwingsIgniteTheBlade` source contract and `theBladeFlexIsATravelingWave` (per-bone caps, amplitude+phase cascade, crack-tick bounds, channel choice and trailing signs). Watch item for the live pass: the first-person blade is now ~25% longer — if it clips the camera at the top of the vertical cut, drop the FP scale from 0.42 toward 0.36 rather than shortening the blade.
