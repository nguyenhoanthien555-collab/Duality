# PHASE 2.6 — Primordial Trident First-Person Holding / Transform / Pose Refinement

**Scope:** Presentation-only. This phase corrects the *first-person held pose* of the Primordial
Trident. No geometry, no rig, no animation clips, no gameplay, no architecture were changed. The
only files modified are the nine aspect item-model JSONs (`assets/duality/models/item/*_trident.json`),
and within them only the two `display.firstperson_*` entries.

**Standing constraints honored:** Forge 1.20.1 / Java only; no PlayerAnimator, no Mixins, no
reflection, no Fabric, no version changes, no LightningBolt; item architecture untouched; base
Blender assets (`primordial_trident_base.blend`, `primordial_trident_animation.blend`) untouched;
no Warden Dragon or unrelated rendering touched; **no Git commit or push performed.**

**Verification method:** Real running dev client (Forge 1.20.1, 854×480), Tideborn (Water) Trident
equipped, hot-reloaded via F3+T between iterations (`edit → gradlew processResources → F3+T`).
Every value below was judged from a screenshot, not from the numbers. **The screenshot was the
final authority.** At least three visual iterations were performed (see §5–6).

---

## 1. Root Cause

The bad first-person pose (Phase 2.5's `run/screenshots/2026-09-09_15.15.45.png`) came from two
values in the `firstperson_righthand` display transform:

- **`rotation: [0, 20, 45]` — the 45° Z-roll.** The trident mesh is ~28 model-units tall (head at
  the top, pommel at the bottom, ~1.75 blocks). Rolling a tall vertical object 45° around Z swings
  the shaft into a **corner-to-corner diagonal bar** that spans most of the frame. This is the
  "shaft extremely dominant / weapon looks bent / giant diagonal" complaint, and the head was
  dragged up toward the crosshair.
- **`scale: [0.55, 0.55, 0.55]` — too large.** At 0.55 the ~1.75-block mesh occupied well over 40%
  of the frame, pushing the head toward/off the top edge and making the composition hyper-sensitive
  to small camera moves ("screenshot B" instability).

Together they produced a weapon that read as *"a giant 3D model stuck to the camera,"* not *"I am
holding a long primordial trident."*

There was **no second contributing transform.** The bad pose lived entirely in the display block
(see §2).

---

## 2. Existing First-Person Pipeline — the single source of truth

The complete held-item first-person path was audited. There is exactly **one** place that frames
the held weapon:

| Layer | File | Contribution to the held first-person pose |
|---|---|---|
| Item BEWLR | `PrimordialTridentItem.initializeClient` | Registers a plain `GeoItemRenderer<>(new PrimordialTridentItemModel())`. **Adds no transform** — it renders the GeckoLib mesh; it does not translate/rotate/scale per perspective. |
| Held animation | `PrimordialTridentItem` (`ANIM_IDLE = begin().thenLoop("IDLE")`) | The held item plays **only IDLE**. No in-hand COMMAND/DETACH/pose animation. |
| Geo model | `PrimordialTridentItemModel` (`DefaultedEntityGeoModel`) | Points at the shared geo + `IDLE` alt animations. **No transform logic.** |
| Item model JSON | `assets/duality/models/item/<aspect>_trident.json` → `parent: builtin/entity` + `display` block | **THE source of truth.** `builtin/entity` honors the `display` block per `ItemDisplayContext`; `ItemRenderer` applies `display.firstperson_righthand/lefthand` *before* the BEWLR draws. |
| Entity renderer (NOT the held item) | `TridentStrikeRenderer.applyRotations` → `poseStack.mulPose(Axis.ZP.rotationDegrees(pitch))` | Flight-pitch of the **thrown projectile** only. Never runs for the held item. |

**Conclusion:** the held first-person pose is governed *solely* by `display.firstperson_*` in the
item JSON. No transforms are stacked. The fix is localized there, and editing only the display
block preserves the asset-integrity guardrails (`parent == builtin/entity`, no `textures` key).

---

## 3. Old Values (defect)

```json
"firstperson_righthand": { "rotation": [0, 20, 45],  "translation": [1, 0, 0],  "scale": [0.55, 0.55, 0.55] },
"firstperson_lefthand":  { "rotation": [0, -20, -45], "translation": [-1, 0, 0], "scale": [0.55, 0.55, 0.55] },
```
Defect evidence: `run/screenshots/2026-09-09_15.15.45.png`.

*(Third-person, GUI, ground, fixed, and head display contexts were already acceptable and were
left unchanged.)*

## 4. New Values (locked)

```json
"firstperson_righthand": { "rotation": [8, 10, 34],  "translation": [1, 1, -2],  "scale": [0.45, 0.45, 0.45] },
"firstperson_lefthand":  { "rotation": [8, -10, -34], "translation": [-1, 1, -2], "scale": [0.45, 0.45, 0.45] },
```
Applied identically to all nine aspect models (water, fire, earth, ice, lightning, light, nature,
darkness, wind). Left-hand is the mirror (Y and Z negated, X kept).

---

## 5. Why Each Value

- **`rotation.z = 34` (was 45)** — the controlled diagonal. `0` would stand the trident vertical
  like a staff; `45` rolled it corner-to-corner (the defect). `34` sits deliberately between: a
  leaning polearm — calm and heavy, but not a static pole and not a dominant bar.
- **`rotation.x = 8` (was 0)** — a slight forward pitch tips the head up and a touch into the
  scene, so the three prongs present *toward* the viewer (readable fan) instead of edge-on, and the
  head becomes the focal point without being driven off the top edge.
- **`rotation.y = 10` (was 20)** — modest yaw seats the head in the right-third and angles the
  prong fan toward the camera. The old `20` over-yawed, which (with the 45° roll) made the head
  read as detached/floating from the shaft.
- **`translation = [1, 1, -2]`** — `x=1` nudges the grip toward the hand at lower-right; `y=1`
  lifts the weapon so the head clears into the upper-right third with headroom above the prongs;
  `z=-2` pushes it forward (away from the near clip plane) so it reads as held *ahead of* the hand
  rather than clipping the camera.
- **`scale = 0.45` (was 0.55)** — the single biggest lever for "stops dominating." Drops frame
  coverage from >40% to ~28–30% (inside the 20–35% target) and keeps the whole head framed with
  margin. Smaller (0.42, tried in iterations) read slightly under-massed for a "heavy/powerful"
  weapon; 0.45 balances presence against restraint.

### Iteration log (screenshot was the authority)

| Iter | rotation | translation | scale | Screenshot | Verdict |
|---|---|---|---|---|---|
| 0 (defect) | `[0,20,45]` | `[1,0,0]` | 0.55 | `2026-09-09_15.15.45.png` | Corner-to-corner shaft bar, head at crosshair, dominates frame. **Fail.** |
| 1 | `[10,15,30]` | `[3,2,-3]` | 0.42 | `2026-09-09_19.34.40.png` | Big improvement; head readable upper-right, crosshair clear — but leaned near-vertical and head hugged the top-right corner. |
| 2 | `[5,10,35]` | `[1,-1,-2]` | 0.42 | `2026-09-09_19.38.22.png` | Clean controlled diagonal, shaft clearly subordinate, generous headroom — head sat a touch central and slightly under-massed. |
| **3 (locked)** | **`[8,10,34]`** | **`[1,1,-2]`** | **0.45** | `2026-09-09_19.40.19.png`, `2026-09-09_20.16.37.png` | Head in upper-right third (prongs + core + coupling all readable), shaft a subordinate controlled diagonal to the hand, ~28–30% coverage, crosshair clear, calm/heavy/ceremonial. **Pass — locked.** |

---

## 6. First-Person Screenshots (resting pose)

- `run/screenshots/2026-09-09_19.40.19.png` — locked pose, overcast. Head upper-right; three prongs,
  cyan core, and black coupling all distinct; shaft a clean diagonal down to the hand at lower-right;
  crosshair clear.
- `run/screenshots/2026-09-09_20.16.37.png` — locked pose, clear weather ("hero" frame). Same
  composition; confirms readability against a bright/varied background.
- `run/screenshots/2026-09-09_20.12.36.png` — locked pose in rain. Pose and head remain fully
  readable under adverse visibility.

Pass conditions met: head visible (prongs readable, core visible, coupling visible); shaft visible
but subordinate; enters from lower-right; ~20–35% coverage; controlled diagonal (between vertical
and full corner-diagonal); crosshair clear; head not at an extreme edge; does not run full-screen
or touch multiple edges; reads as *held*, not stuck to the camera, and not as a sword.

## 7. Camera-Variation Screenshots (stability)

The held item is anchored to the hand-relative first-person transform, so it holds its composition
regardless of where the camera points — directly resolving the "screenshot B" instability:

- **Look up (dark weapon vs. bright sky):** `run/screenshots/2026-09-09_19.43.21.png` — prongs
  crisp and separated, core/coupling clear, composition unchanged.
- **Look down (vs. ground/water):** `run/screenshots/2026-09-09_19.51.27.png` — head fully framed,
  no terrain clipping, structure unchanged.
- **Level / clear:** `run/screenshots/2026-09-09_20.16.37.png`.

The pose no longer "changes wildly with small camera moves" — it is stable across the full pitch
range.

## 8. Command Transition (sanity check — honest finding)

**There is no in-hand first-person COMMAND pose in the current architecture, by design.** The held
item's animation controller plays **only `IDLE`** (`PrimordialTridentItem`). `COMMAND` exists as a
clip in `primordial_trident.animation.json`, but in the shipped code it is **not wired to any
trigger** — `TridentStrikeEntity` triggers `DETACH`, `IMPACT`, `RETURN`, `REASSEMBLE` and the
`SPIN` loop, and never `COMMAND`. It is a latent clip on the thrown-entity rig.

Therefore "COMMAND transitions naturally from rest" cannot be shown as a held first-person
sequence, because the rest pose (IDLE) never hands off to a COMMAND pose in first person. Wiring one
would be gameplay/animation-controller work, which the Phase 2.6 stop-condition and standing
constraints forbid. Documented here honestly rather than fabricated.

## 9. Detach Transition (sanity check — honest finding)

`DETACH` is a **thrown-projectile** animation, not a held pose. Per `TridentStrikeEntity.tick()`
(the `!level().isClientSide && this.tickCount == 1 → triggerAnim("main", TRIGGER_DETACH)` block),
it fires on the projectile's first tick — i.e., after the trident has already left the hand and
become a `TridentStrikeEntity`. The in-game tooltip confirms the model: *"Charge and hurl the
trident; it strikes as its own body and always returns to your hand."*

Live capture notes: the entity registers and spawns cleanly (`/summon duality:trident_strike` →
"Summoned new Primordial Trident", `run/screenshots/2026-09-09_20.15.26.png`). A bare, owner-less
summoned projectile does not persist in a static frame — consistent with the code: with no owner it
drops-and-discards, and the normal DETACH path requires a real *charged use* from the wielder.
Driving that charged throw needs a genuine right-mouse hold; synthetic right-click injected while
the cursor is grabbed did not register as item-use in this automation harness (GUI left-clicks,
which run with the cursor ungrabbed, worked fine). This is an automation-input limitation, **not** a
weapon defect. The held first-person deliverable is unaffected — it is the IDLE pose framed by the
display block, which is fully verified above.

## 10. Third-Person Verification

Third-person contexts were **not changed** (only `firstperson_*` was edited); the existing
`thirdperson_*` values (`rotation [0,0,0]`, `translation [0,4,-1]`, `scale 0.72`) were re-confirmed:

- Back: `run/screenshots/2026-09-09_19.55.16.png` — trident held upright at the player's right
  side, readable, no clipping.
- Front: `run/screenshots/2026-09-09_19.55.59.png` — head-up, readable, no clipping.

First-person was improved without sacrificing third-person.

## 11. GUI / Inventory Verification

The `gui` display context was **not changed**, so the inventory icon is identical to Phase 2.5 — a
front-facing, readable vertical three-prong silhouette:

- Search results (all nine tridents as vertical three-prong icons):
  `run/screenshots/2026-09-09_20.09.05.png`.
- Tideborn Trident hover (icon + correct cyan-tinted name + Water-Aspect tooltip):
  `run/screenshots/2026-09-09_20.10.35.png`.

## 12. Cross-Aspect Propagation & Remaining Limitations

**Propagation:** the locked values were applied to all nine aspect models and verified two ways —
(a) `grep` confirms identical `firstperson_righthand/lefthand` lines across all nine JSONs; (b)
in-client spot-check of a non-Water aspect, `run/screenshots/2026-09-09_20.20.43.png` (Fire), shows
the identical pose with the Fire texture/ember core. `./gradlew test --tests "*Trident*"` →
**BUILD SUCCESSFUL** (asset-integrity guardrails intact: `builtin/entity`, no `textures` key,
display block permitted).

**Remaining limitations (honest):**
1. **No in-hand COMMAND/DETACH first-person poses exist** (see §8–9). They are entity-side; the
   held item is IDLE-only. Adding first-person deploy/throw poses is deliberately out of scope
   (gameplay/architecture).
2. **The player arm is not rendered** with the trident (standard for a `builtin/entity` BEWLR item).
   The "hand holds the shaft" read is achieved by seating the grip at the lower-right where the hand
   is; there is no separate arm model in this render path, and adding one would be an architecture
   change.
3. **View-bob while walking** is vanilla's uniform first-person bob applied on top of the pose; it
   was not separately tuned (nothing to tune — it is a global effect, and the static/pitch stability
   in §7 covers the composition concern).
4. All values were tuned on Water at 854×480 and are aspect-independent (shared display block);
   other resolutions scale the same transform uniformly.

**Stop condition observed:** first-person presentation is polished and locked. Phase 3 (Water
gameplay) was **not** started. No commit/push performed.
