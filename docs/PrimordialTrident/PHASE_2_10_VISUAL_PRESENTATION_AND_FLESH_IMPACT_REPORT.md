# PHASE 2.10 — Primordial Trident: Three-Context Presentation Fix + Crisp Flesh Impact

**Scope:** Presentation and impact feel only. Three independent presentation contexts — HELD
first-person, THROWN projectile, and INVENTORY/GUI — are each corrected at their own authority, and the
entity-hit ("pierces flesh") impact is made crisp and visceral in both sound and particle. **Combat is
unchanged** (vanilla whole-weapon throw → flight → impact → loyal return, established in Phase 2.9): no
autonomous head, no auto-targeting, no reassembly gameplay. **No element gameplay was added, changed, or
balanced.** **No mesh/geometry was edited** — the one candidate geometry change (Task 2.3) stays gated
behind Checkpoint 2 and was neither needed by the audit nor authorized.

**Standing constraints honored:** Forge 1.20.1 / Java only; minimal changes; no invented classes; read
before modifying; current architecture maintained. The nine registered item IDs were not renamed, and
the single-presentation-authority architecture (one shared base model; nine one-line children; one
projectile renderer; one shared animation set) was preserved — every fix lands at exactly one authority,
never nine. **Warden Dragon and all its assets were not opened or touched.** **No Git commit, push,
reset, clean, or checkout of unrelated files was performed.**

**Verification method:** **Automated, headless — green.** `./gradlew compileJava` (clean) and the full
`./gradlew test` (**1458 tests, 0 failures, 0 errors, 19 pre-existing conditional skips** across 196
classes) pass, including every trident, sound, model-pipeline, and texture suite. Per the repo's
bootstrap seam, item/entity classes throw `Not bootstrapped` headless, so the entity-hit **wiring** is
pinned against source (call/token forms), while the model/animation/sound **data** is validated directly
with Gson. **Live in-client verification was explicitly waived by the user this pass** ("không cần phải
chạy realtime, cứ code đi" — "no need to run realtime, just code"). The visual/audible acceptance
criteria that only a running client can confirm are therefore listed in §7 as **deferred, not met** —
stated honestly, not faked.

---

## 1. Objective

Fix the reported visual/impact defects across the three presentation contexts, without touching combat:

1. **HELD (first-person):** the weapon read as leaning toward screen-left; wanted a straight shaft with a
   ~45° forward pitch (pitch only — no lateral yaw/roll), head/prongs + core visible, natural grip, one
   authoritative transform, left hand mirrored.
2. **THROWN (projectile):** read as a long thin staff; the three-prong head was not prominent at gameplay
   distance. Wanted an immediately recognizable three-prong-head + core + shaft silhouette — **without**
   scaling the whole projectile up or distorting proportions. Cause to be determined by audit first.
3. **INVENTORY/GUI:** the model overflowed its slot. Wanted ~70–80% slot height with margins on all
   sides, no cross-slot intrusion, identical framing for all nine Aspects.
4. **Impact feel:** a crisp, sharp, visceral cue when the weapon pierces flesh — distinct from a block
   hit — with a restrained, non-sight-blocking particle accent.

---

## 2. The audit — one authority per context, and the true cause of each defect

The presentation architecture (from Phase 2.9) is three genuinely independent authorities, which is what
made an isolated per-context fix possible:

| Context | Authority | File |
|---|---|---|
| HELD + GUI | `display` transforms in ONE shared base model | `assets/duality/models/item/primordial_trident.json` (+ `ModItemModelProvider` for datagen parity) |
| THROWN | the projectile renderer + the shared SPIN animation | `TridentStrikeRenderer.java`, `…/animations/entity/primordial_trident.animation.json` |

The nine `<aspect>_trident.json` are one-line children (`{ "parent": "duality:item/primordial_trident" }`),
so held/GUI transforms are authored exactly once. The projectile is one renderer for all nine Aspects.

**HELD — already correct.** The audit found `firstperson_righthand`/`_lefthand` = `rotation [45,0,0]`
(X=45 forward pitch, **Y=0, Z=0** — no lean), and `ModItemModelProvider` already matched. The screen-left
lean was a roll (Z) that a prior pass had already zeroed. Per the approved priority #2, an already-correct
transform is **confirmed → locked → documented, not rewritten**.

**THROWN — root cause identified as orientation, not scale.** Dumping the minified SPIN clip showed ROOT
rotating `[-3.0, Y, 0.0]` with **Y sweeping 0°→360°** — Y is the weapon's own long (shaft) axis, so the
weapon *drill-spun about its length*. The prong fan is planar in the model's **X–Y plane** (`PRONG_L
[0,0,-58]`, `PRONG_R [0,0,58]` splay along ±X; `PRONG_C [-12,0,0]`), so a spin about Y (an axis lying in
that plane) sweeps the fan through **edge-on twice per revolution** — the head repeatedly collapses to a
line. That is precisely the "reads as a long thin staff" report. `TridentStrikeModel` applies no scale or
rotation of its own, and `TridentStrikeRenderer` applies only GeckoLib's default yaw plus
`Axis.ZP.rotationDegrees(pitch)` — so there is **no hidden scale multiplier**, and orientation (the SPIN
axis) is the correct, minimal lever. Scaling was ruled out by both the spec and the absence of any scale
hook.

**INVENTORY — a scale that was simply too large.** `gui` scale was `0.50` against the tall ~29-unit mesh,
so the mesh filled ~90% of the slot with prongs near the top edge.

---

## 3. Fixes

### 3.1 HELD (P1) — confirm + lock, no rewrite
No transform change. Added a source-contract test pinning both hands to X∈[30,60] (a ~45° forward
pitch), **Y=0 and Z=0** (no yaw, no roll), so a future edit cannot silently reintroduce the lean. Left
hand is the mirror of a laterally-centred pose, so its transform is identical by construction.

### 3.2 THROWN (P2) — retarget the SPIN sweep from the long axis to the transverse axis
Reworked SPIN's ROOT rotation so the full-turn sweep moves from **Y (long/shaft axis)** to **X
(transverse axis)** — an end-over-end tumble instead of a drill-spin. The key property: the ±X prong
spread is **invariant under an X-axis rotation**, so the three prongs stay horizontally separated
through the entire turn, and the trident silhouette reads at every phase. The eased sweep curve (0 →
360° over 30 keyframes) was reused verbatim on the new axis; Y and Z are flat. Only ROOT's rotation
object inside SPIN changed (targeted, format-preserving edit of the minified file: 63308 → 63264 bytes);
all 11 bones remain keyed, the clip still loops (first ≡ last mod 360 on every component), and the
largest adjacent step is 17.38° — well under the 90° euler-flip guard. **The renderer was left
untouched** (it already owns an independent projectile transform), and **no scaling was applied.** Task
2.3 (a bounded mesh proportion change) remains **gated behind Checkpoint 2** — not needed by the audit
and not authorized.

### 3.3 INVENTORY (P3) — retune the GUI scale, in lockstep
`gui` scale `0.50 → 0.42` in the shared base model **and** in `ModItemModelProvider.registerModels()`
(datagen parity), leaving rotation `[0,0,0]` and translation `[0,1,0]`. No other display context key was
touched, and no stale generated copy exists under `src/generated/resources` to shadow the authored edit.
0.42 targets ~76% of slot height (≈29 × 0.42 ≈ 12.2 of 16 units), inside the requested 70–80% band.

### 3.4 IMPACT (P4) — crisp flesh sound + bounded flesh particle accent
- **Sound.** `trident_impact` was recomposed from a dull `item.trident.hit` + `block.water.ambient` mix
  into a sharp transient stack: `entity.player.attack.crit` (1.0/1.15) + `.sweep` (0.6/1.2) +
  `.strong` (0.5/0.95) — all proven-resolvable event ids already used elsewhere in the mod. It is played
  by `TridentStrikeEntity.onHitEntity` (entity hits only) at raised volume (`0.9f/1.05f`, was `0.5f`),
  layered over the retained vanilla `SoundEvents.TRIDENT_HIT` body. Block hits keep the duller inherited
  `item.trident.hit_ground` path, so **flesh ≠ block** audibly.
- **Particle.** Added `TridentAspectVfx.emitFleshImpactAccent` — a bounded burst of vanilla
  `ParticleTypes.CRIT` (`IMPACT_FLESH_ACCENT_PARTICLES = 4`), server-side (`sendParticles`), element-
  agnostic (the Aspect's colour already rides `emitImpact`), fired from `onHitEntity` only. Block hits get
  no accent. The no-`LightningBolt` and single-server-emission contracts are preserved.

---

## 4. Files changed

**Product code / assets**
- `assets/duality/models/item/primordial_trident.json` — `gui` scale `0.50 → 0.42`.
- `data/ModItemModelProvider.java` — `gui` `.scale(0.5F) → .scale(0.42F)` (lockstep with the authored JSON).
- `assets/duality/animations/entity/primordial_trident.animation.json` — SPIN ROOT rotation: sweep moved
  Y → X (targeted, format-preserving).
- `assets/duality/sounds.json` — `trident_impact` recomposed to the crisp crit/sweep/strong stack. *(P4.1)*
- `trident/TridentAspectVfx.java` — `IMPACT_FLESH_ACCENT_PARTICLES` + `emitFleshImpactAccent`. *(P4.2)*
- `trident/TridentStrikeEntity.java` — `onHitEntity` calls the flesh accent and plays the crisp layer at
  raised volume. *(P4)*

**Tests (locks)**
- `trident/TridentAssetIntegrityTest.java` — added `firstPersonPoseIsAStraightForwardPitch` (P1 lock);
  replaced `spinRootSweepsAFullTurn` with `spinRootTumblesTransverseNotAboutTheShaft` (P2 lock: sweep on
  X, flat on Y/Z, still loops).
- `SoundRegistryIntegrityTest.java` — added `tridentFleshImpactIsCrisp` (P4.1 lock).
- `trident/TridentVfxProfileTest.java` — bounded `IMPACT_FLESH_ACCENT_PARTICLES`; asserted
  `emitFleshImpactAccent` wiring (P4.2 locks).

---

## 5. What was deliberately NOT changed

- **Combat.** Vanilla whole-weapon throw / flight / impact / loyal return is untouched. No autonomous
  head, auto-targeting, command-controlled attack, or reassembly gameplay was introduced.
- **The mesh / geometry.** No `.geo.json` edit. The gated mesh option (Task 2.3) was neither needed nor
  authorized.
- **The projectile renderer.** `TridentStrikeRenderer` already owns an independent projectile transform;
  the orientation fix lives in the animation, so the renderer was left as-is.
- **Element gameplay.** None added, changed, or balanced.
- **Warden Dragon** and every unrelated dirty file — not opened, not touched.

---

## 6. Verification (performed)

- `./gradlew compileJava compileTestJava` — clean (only pre-existing deprecation warnings unrelated to
  this change).
- `./gradlew test --tests "*Trident*" --tests "*SoundRegistryIntegrity*" --tests "*ModelResourcePipeline*"
  --tests "*ItemTextureIntegrity*"` — 81 tests, 0 failures; the five P1–P4 lock tests confirmed passing by
  display name.
- `./gradlew test` (full) — **1458 tests, 0 failures, 0 errors, 19 skipped** across 196 classes. No
  regressions.

## 7. Verification (deferred — live client, waived this pass)

These require a running dev client and are **not met yet**; they are the only gap between code-complete
and shipped:

- HELD: hold Water/Fire/Lightning/Ice in right then left hand — confirm a straight, ~45°-forward shaft
  with head/core visible and no screen-left lean.
- THROWN: throw and watch the projectile at ~5–15 blocks — confirm the three-prong silhouette now reads
  through the tumble (and, if it still does not, that is the evidence gate for authorizing Task 2.3).
- INVENTORY: `/give` all nine into adjacent slots — confirm ~70–80% fit, margins, no cross-slot
  intrusion, identical framing.
- IMPACT: throw into a mob vs. a wall — confirm the flesh hit is crisp and distinct from the block hit,
  and the CRIT accent reads without a particle storm.

Launch note (from project memory): the dev client/server needs the out-of-repo refmap remap
(`-I refmap-init.gradle`) or the Curios mixin kills it.

---

## 8. Git safety

No commit, push, reset, clean, or checkout was performed. Changes are confined to the trident package,
its tests, the shared item model + datagen provider, the trident animation, `sounds.json`, and this
report. `git status` + `git diff --stat` are reported to the user alongside this document.
