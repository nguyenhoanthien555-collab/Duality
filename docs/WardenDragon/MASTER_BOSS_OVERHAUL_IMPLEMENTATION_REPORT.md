# MASTER BOSS PHASE — WARDEN DRAGON: TRUE BOSS / COMPLETE COMBAT OVERHAUL
## Implementation Report

**Verdict: PASS** (automated verification; runtime feel explicitly UNVERIFIED — see §26)

---

## 1. Baseline Architecture (What Existed, What Was Kept)

The audit found a deliberately layered system from Phases 4–6 of the Warden Dragon track. Every layer
was kept; none was rewritten that did not need to be.

| Layer | Class | Verdict |
|---|---|---|
| Server animation/commitment clock | `WardenDragonCombat` | **UNCHANGED — zero diff.** `beginAttack` refuses loops/unknown/committed/cooling clips; `beginPhaseTransition` ignores commitment and fires once per level; releases at `elapsed >= clip.lengthTicks()` because the two markerless one-shots have no END marker; `elapsed()` returns the tick the next `tick()` will process. |
| Generated timing table | `WardenDragonTimings` | **UNCHANGED — zero diff.** 43 clips, 8 loops, marker ticks generated from the animation JSON. |
| State axis | `WardenDragonState` | **UNCHANGED — zero diff.** IDLE/MOVING/ATTACKING/HIT/RECOVERY/PHASE_TRANSITION/DEAD with the verified transition table. |
| Marker enum | `WardenDragonMarker` | **UNCHANGED — zero diff.** |
| Geometry | `WardenDragonHitVolume` | **EXTENDED.** Existing 5-arg `covers` / 3-arg `gatheringBox` delegate to new scaled forms (reach multiplier + inner-hole radius) used by expanding-ring second markers. No existing signature changed. |
| Damage | `WardenDragonImpact` | **REWRITTEN** (extended around the preserved `victims` seam): scaled/annulus volumes, sustained pulses, PULL/LAUNCH/SNARE effects, shared anchored-origin resolution. The 8-arg `victims` overload remains so the existing test seam is intact. |
| Attack table | `WardenDragonAttack` | **REWRITTEN**: 4 attacks → 21, with the new `Kit` record carrying each skill's boss identity (phase, sustain, follow-up, capture, anchor, selection reach, ring scale, effects, dash). `select(...)` and `maxHorizontalReach(...)` removed — replaced by the stateful brain. |
| Entity | `WardenDragonEntity` | **REWRITTEN**: 4-phase ladder, brain wiring, impact anchor, dash window, sustained dispatch, follow-up consumption, presentation wiring, vent vulnerability, death sound. All pinned contract tokens preserved (§20). |
| Goal | `WardenDragonAttackGoal` | **REWRITTEN**: brain-driven selection, gated bounded crowd query, anchor capture, per-phase approach speed. Still one vanilla `Goal` with MOVE+LOOK. |
| NEW | `WardenDragonBossPhase` | The four-phase enum: sync ids, transition clips, bar colours, cadence relief, approach speed. |
| NEW | `WardenDragonBrain` | The per-dragon decision controller (rotation, chains, crowd, rear, cadence). |
| NEW | `WardenDragonPresentation` | Bounded, event-driven server VFX + the two broadcast sounds. |

Untouched in this pass: `WardenDragonCombat`, `WardenDragonTimings`, `WardenDragonState`,
`WardenDragonMarker`, the entire `wardendragon/client` package (W1/W2/W3 render optimizations,
model, renderer, mesh pipeline, g1, poc, poc2), `WardenDragonAnimationPreview`,
`WardenDragonDevelopmentCommands`, every trident system, every registry, every asset.

---

## 2. Boss State Machine

Two machines, deliberately separate, exactly as the brief requires:

1. **The animation/commitment machine** (`WardenDragonCombat`, unchanged): server-authoritative,
   deterministic, one clip at a time, marker-driven, refuses every begin it should refuse
   (cooling / committed / dead / loops / unknown). Transitions happen **exactly once per phase**:
   `beginPhaseTransition` is refused while another transition runs, and each phase rung writes the
   phase id *inside* the successful begin, so the threshold check can never re-fire for the same rung.
   A hit that skips rungs lands on the highest threshold it satisfies (ladder checked
   FINAL → ENRAGED → HEAVY); skipped transitions simply never play.

2. **The encounter-phase axis** (`BOSS_PHASE` synched int → `WardenDragonBossPhase`): four levels,
   persisted (`TAG_BOSS_PHASE`), clamped on read (`PHASE_BASE..PHASE_FINAL`), restored with its bar
   colour on load. The phase gates the kit (`minPhase`), relieves the cadence, and quickens approach —
   it never touches HP or damage numbers.

Death is terminal in both: `combat.die()` moves the machine to DEAD, nothing may begin, the armed
follow-up is cleared, the anchor dropped, and `tick()`'s dispatch requires `isAttacking()` — there is
**no post-death attack path anywhere** (§12, §20).

---

## 3. Phase Design

| Phase | Sync id | Threshold | Transition clip | Bar colour | Cadence relief | Approach |
|---|---|---|---|---|---|---|
| AWAKENED (Phase I) | 0 | spawn | — | PURPLE | 0 | 1.00× |
| WRATH (Phase II) | 1 | ≤ 66% HP | WD_TERRITORIAL_ROAR (88t) | PINK | 4t | 1.05× |
| WARDEN'S FURY (Phase III) | 2 | ≤ 33% HP | WD_PRIMORDIAL_ROAR (112t) | RED | 8t | 1.10× |
| ENRAGED (Final) | 3 | ≤ 15% HP | WD_CORE_VENT (124t) | WHITE | 12t | 1.15× |

- **Per-phase kit**: Phase I teaches the base language (9 skills, all melee + one beam). Wrath adds
  escalation (crowd answer, breath stream, gap-closers). Warden's Fury adds arena control (anchored
  zones, rings, the grab, the defensive vent). The final phase adds exactly one thing: the ultimate.
- **Per-phase cadence**: relief shortens only the *idle between different attacks* — never the
  per-clip cooldowns (machine-owned, never shortened), and never below the 6-tick decision floor.
- **No number inflation anywhere**: 500 HP, 30 attack damage, 1.0 knockback resistance — unchanged
  from baseline. Escalation is skill availability, cadence and approach speed, not stats.

---

## 4. Combat Controller (The Brain)

`WardenDragonBrain` — one instance per dragon, owned by the entity (survives retargeting/goal
restarts), holding exactly three fields: `lastUsed`, `nextDecisionAge`, `pendingFollowUpClip`.

**Decision order** (all pure functions of the situation the goal hands it; no randomness, no scoring):

1. **Armed follow-up?** → no decision (a dive in flight is not a moment to change its mind).
2. **Chain** — only while the cadence is still counting, and only if the partner is off cooldown, in
   selection range, and phase-legal. A chain is a rhythm inside the cadence, not a right that
   outlives it.
3. **Cadence gate** — nothing until the last attack's clip + relieved gap are paid. This is what
   makes the RECOVERY state a real punish window instead of dead time.
4. **Crowd answer** — from WRATH on, ≥ 2 eligible targets in the melee band → PUNISHMENT_SWEEP.
   One player is never wing-slammed for company they do not have.
5. **Rear answer** — target behind the dragon → tail/hind-claw pool, walking from one past the last
   rear answer used.
6. **Rotation** — every usable attack in declaration order from one past the last used; a full cycle
   reaches every selectable attack exactly once (proven by test — no starvation, no camping).
7. **Fallback** — the last attack again, only if still usable; preferable to standing still, but the
   exception, not the rule.

**No expensive per-tick AI**: the goal's one entity query (§18) runs only on ticks
`mayDecideOrChain` permits — cadence-elapsed or chain-possible.

---

## 5. Skill List (21 Skills, Escalation Order = Declaration Order = Rotation Order)

| # | Skill | Phase | Clip (length) | Kind |
|---|---|---|---|---|
| 1 | BITE | I | WD_BITE (48) | frontal melee cone |
| 2 | CLAW_L | I | WD_CLAW_L (56) | left forelimb half-plane; chains→CLAW_R |
| 3 | CLAW_R | I | WD_CLAW_L's mirror (56) | right forelimb; chains→BITE |
| 4 | HIND_CLAW_L | I | WD_HIND_CLAW_L (44) | rear-left cone; chains→HIND_CLAW_R |
| 5 | HIND_CLAW_R | I | mirror (44) | rear-right cone |
| 6 | TAIL_SWEEP_L | I | WD_TAIL_SWEEP_L (72) | rear-left half-plane, twin impact; chains→TAIL_SWEEP_R |
| 7 | TAIL_SWEEP_R | I | mirror (72) | rear-right, twin impact |
| 8 | GROUND_POUND | I | WD_GROUND_POUND (80) | radial slam, twin impact |
| 9 | SONIC_ROAR | I | WD_SONIC_ROAR (96) | vanilla-warden sonic beam, twin impact |
| 10 | PUNISHMENT_SWEEP | II | WD_PUNISHMENT_SWEEP (92) | radial wing slam, the crowd answer, twin LAUNCH |
| 11 | ELEMENTAL_BREATH | II | WD_ELEMENTAL_BREATH (104) | sustained lane stream (6 pulses) |
| 12 | DASH | II | WD_CHARGE_START_COMBAT (40) | committed gap-closer at 0.8 b/t |
| 13 | DIVE_RISE | II | WD_CHARGE_START (30, markerless) | wind-up half; captures, arms impact |
| 14 | DIVE_IMPACT | II | WD_CHARGE_IMPACT (52) | committed second half, dash 1.3 b/t, twin LAUNCH |
| 15 | SCULK_BURST | III | WD_SCULK_BURST (68) | radial melee pressure |
| 16 | ELEMENTAL_POUND | III | WD_ELEMENTAL_POUND (92) | expanding-ring slam (×1.5) |
| 17 | SCULK_TENDRIL_CAST | III | WD_SCULK_TENDRIL_CAST (64) | anchored snare zone at captured position |
| 18 | CRYSTAL_ERUPTION | III | WD_CRYSTAL_ERUPTION (76) | anchored zone + expanding ring (×1.4) |
| 19 | STONE_GRAB | III | WD_STONE_GRAB (100) | PULL then LAUNCH, twin impact |
| 20 | CORE_VENT | III | WD_CORE_VENT (124) | defensive aura (4 pulses) + self-vulnerability |
| 21 | WORLD_BREAK | Final | WD_WORLD_BREAK (152) | the one signature ultimate |

---

## 6. Skill Mechanics (Per-Skill: TRIGGER → TELEGRAPH → EXECUTION → EFFECT → RECOVERY → COOLDOWN → COUNTERPLAY → PERFORMANCE SAFETY)

All ticks are the authored marker ticks from the generated table. "T" = telegraph marker,
"C" = charge, "I" = impact, "II" = secondary impact, "R" = recovery. Reach is horizontal volume
reach at bbWidth 6.

### PHASE I — AWAKENED

**1. BITE** — WD_BITE 48t: T4 I25 R33.
- TRIGGER: rotation, melee range (selects ≤ 4.5).
- TELEGRAPH: T4 — SCULK_CHARGE_POP lane fan + client charge cue; aim locks at the impact approach.
- EXECUTION: I25 — melee (`doHurtTarget`, the 30-damage attribute) in a 120° cone, 4.5 reach, low band (height 0.30, ±2.5).
- EFFECT: damage + vanilla melee knockback only.
- RECOVERY: R33 → end 48; machine RECOVERY state = the punish window.
- COOLDOWN: clip 48 + 1 + gap 18 = 67t before re-select.
- COUNTERPLAY: sidestep the cone during the telegraph; the cone is centred low, so jumping over it does not work but walking out does.
- PERFORMANCE: one bounded gather at I only.

**2/3. CLAW_L / CLAW_R** — 56t each: T4/T5 I28/I30 R38/R40.
- TRIGGER: rotation; CLAW_L also chains from nothing special — it *opens* the authored claw course; CLAW_R chains from CLAW_L inside the cadence.
- TELEGRAPH: T4/T5 lane fan biased to the swinging side (axis ±45°, 180° half-plane).
- EXECUTION: I28/I30 — melee, 5.5 reach, taller band (0.35, ±3.0).
- EFFECT: damage + knockback.
- RECOVERY: R38/R40 → 56.
- COOLDOWN: 56+1+18 = 75t each.
- COUNTERPLAY: the half-plane is turned an eighth-turn from the body — the safe side is the opposite flank; the chain (claw→claw→bite) is readable as one course.
- PERFORMANCE: one gather per impact; the chain adds no queries.

**4/5. HIND_CLAW_L / HIND_CLAW_R** — 44t each: T5/T6 I24/I25 R31/R32.
- TRIGGER: rear-arc priority when the target flanks, or rotation.
- TELEGRAPH: T5/T6 fan along the ±150° rear axis.
- EXECUTION: I24/I25 — melee, 5.5 reach, 120° rear cone (0.30, ±2.5).
- EFFECT: damage + knockback. HIND_CLAW_L chains into HIND_CLAW_R inside the cadence.
- RECOVERY: R31/R32 → 44.
- COOLDOWN: 44+1+30 = 75t.
- COUNTERPLAY: the rear answers prove the dragon's behind is not free — but each covers only 120° of the rear, so crossing behind (left rear → right rear) between swings beats the course.
- PERFORMANCE: vector-math rear detection in the goal (no query); one gather per impact.

**6/7. TAIL_SWEEP_L / TAIL_SWEEP_R** — 72t each: T4/T5 I41/I43 II43/45 R51/R52.
- TRIGGER: rear priority or rotation; L chains into R.
- TELEGRAPH: T4/T5 fan along the ±120° axis.
- EXECUTION: I41/I43 melee, 7.0 reach, rear half-plane; **II43/45** second instance spent through the invulnerability window (save/zero/deal/restore) so the authored double-sweep lands both.
- EFFECT: damage + knockback twice.
- RECOVERY: R51/R52 → 72.
- COOLDOWN: 72+1+30 = 103t.
- COUNTERPLAY: the twin impacts are 2 ticks apart at the same reach — leaving the half-plane during the telegraph avoids both.
- PERFORMANCE: two bounded gathers per cast (one per damage marker), nothing per tick.

**8. GROUND_POUND** — WD_GROUND_POUND 80t: T5 I44 II51 R59.
- TRIGGER: rotation, radial (no facing needed).
- TELEGRAPH: T5 — SCULK_CHARGE_POP **ring at the 7.0 reach radius** around the dragon: the warning shape is the impact shape.
- EXECUTION: I44 melee disc (0.0 height, ±2.0 — tight vertical, a shockwave misses the air); II51 second instance through the invulnerability window.
- EFFECT: damage + knockback twice.
- RECOVERY: R59 → 80.
- COOLDOWN: 80+1+18 = 99t.
- COUNTERPLAY: read the ring, leave it — or be airborne: the ±2.0 band is the honest "shockwaves don't reach up".
- PERFORMANCE: ring telegraph = 24 single-particle sends; two gathers.

**9. SONIC_ROAR** — WD_SONIC_ROAR 96t: T7 I42 II56 R73.
- TRIGGER: rotation at range (selects ≤ 15).
- TELEGRAPH: T7 lane fan along the 61° beam + charge cue.
- EXECUTION: I42 — flat 10.0 sonic damage (armour does not reduce it), 15 reach, 20 vertical, entity-centre; II56 second instance through the window.
- EFFECT: damage + vanilla-parity push (2.5 h / 0.5 v, knockback-resistance-scaled) from the volume origin.
- RECOVERY: R73 → 96.
- COOLDOWN: 96+1+40 = 137t (vanilla SonicBoom.COOLDOWN).
- COUNTERPLAY: the beam is a lane — sidestep it during the 35-tick telegraph-to-impact span; sonic damage ignores armour but not distance.
- PERFORMANCE: one SONIC_BOOM particle at the origin per impact; two gathers.

### PHASE II — WRATH

**10. PUNISHMENT_SWEEP** — WD_PUNISHMENT_SWEEP 92t: T5 C29 I55 II57 R68.
- TRIGGER: **the crowd answer** — the brain reaches for it the moment ≥ 2 eligible targets stand in the melee band (a single player never draws it).
- TELEGRAPH: T5 ring at the 8.0 radius — the whole band is told at once.
- EXECUTION: I55 melee disc (0.35, ±2.5); II57 second instance through the window.
- EFFECT: **LAUNCH on both markers** — 1.5 h / 0.6 v per hit, knockback-resistance-scaled. Displacement, not damage stacking, is the crowd answer.
- RECOVERY: R68 → 92.
- COOLDOWN: 92+1+30 = 123t.
- COUNTERPLAY: leave the ring — or accept the launch and ender-pearl/mld back; knockback resistance works because nothing here is a lock.
- PERFORMANCE: the crowd count is ONE bounded query on decision ticks; the wing slam itself is two gathers.

**11. ELEMENTAL_BREATH** — WD_ELEMENTAL_BREATH 104t: T6 C27 I44 R81.
- TRIGGER: rotation at range (selects ≤ 18, the kit's widest volume).
- TELEGRAPH: T6 fan along the 61° lane.
- EXECUTION: I44 — flat 10.0 sonic opening blast; then the **sustained window** (44, 81): a pulse every 6 ticks at positions 50/56/62/68/74/80 — six pulses of 4.0 sonic each, every victim spent through the invulnerability window so the blast's own immunity cannot eat the stream.
- EFFECT: damage only — **no lock, no slow, no tracking of the stream**: the lane is fixed at cast (entity-centre origin, dragon's facing), and walking out of the cone ends the damage.
- RECOVERY: R81 → 104.
- COOLDOWN: 104+1+80 = 185t — long, because the sustain window is most of the clip.
- COUNTERPLAY: geometric and honest — step out of the lane; the stream does not follow.
- PERFORMANCE: one gather per pulse (6/cast), bounded by the same gathering box; pulse VFX = 12 single-particle sends (PULSE_COUNT, deliberately the smallest bound because it repeats).

**12. DASH** — WD_CHARGE_START_COMBAT 40t: T3 C15 I24 R33.
- TRIGGER: rotation from range (selects ≤ 16; volume reach 10).
- TELEGRAPH: T3 lane fan; the dragon's aim locks at C15.
- EXECUTION: **constant-velocity window, not an impulse**: `setDeltaMovement(dir × 0.8)` every tick while position ∈ [15, 24) toward the position captured at cast — 9 ticks ≈ 7.2 blocks closed, then I24 melee in the 10-reach, 61° lane it committed to.
- EFFECT: damage + knockback.
- RECOVERY: R33 → 40.
- COOLDOWN: 40+1+60 = 101t.
- COUNTERPLAY: the dash homes on where you **stood** — the capture is at cast and never re-acquired, so a sidestep during the 12-tick telegraph-to-charge span makes it whiff. No infinite flight, no repeated target acquisition.
- PERFORMANCE: one `setDeltaMovement` per tick inside the window only; anchor written once per cast.

**13/14. DIVE_RISE → DIVE_IMPACT** — one skill in two clips.
- TRIGGER: rotation selects only the RISE (selects ≤ 14). The IMPACT is **never selected by anything** — it exists solely as the armed follow-up (test-proven).
- TELEGRAPH: the rise is 30 ticks of markerless wind-up — a clip that cannot hurt anybody, can only promise something is coming; the impact's own T—/C5 follows.
- EXECUTION: the entity starts WD_CHARGE_IMPACT **the same tick** the rise releases (no idle tick between the halves); the impact dashes at 1.3 b/t through [5, 13) — 8 ticks ≈ 10.4 blocks toward the captured position — then I13 melee disc (9.0 reach, 0.25, ±3.0) and **II20** through the window.
- EFFECT: LAUNCH on both impact markers.
- RECOVERY: R29 → 52.
- COOLDOWN: paid by the impact half: 52+1+90 = 143t.
- COUNTERPLAY: 30 ticks of visible rise against a captured position — the longest, most readable commitment in Phase II; move.
- PERFORMANCE: dash = one velocity set per tick inside its window; impact = two gathers.

### PHASE III — WARDEN'S FURY (arena control)

**15. SCULK_BURST** — WD_SCULK_BURST 68t: T5 C23 I35 R47.
- TRIGGER: rotation; the phase's simplest pressure skill.
- TELEGRAPH: T5 ring at 10.0.
- EXECUTION: I35 melee disc (0.0, ±2.5).
- EFFECT: damage + knockback.
- RECOVERY: R47 → 68. COOLDOWN: 68+1+50 = 119t.
- COUNTERPLAY: leave the ring; it makes standing next to the dragon expensive at the phase that demands movement.
- PERFORMANCE: one gather.

**16. ELEMENTAL_POUND** — WD_ELEMENTAL_POUND 92t: T5 C33 I51 II61 R70.
- TRIGGER: rotation.
- TELEGRAPH: T5 ring at the 8.5 first radius.
- EXECUTION: I51 melee disc; **II61 expanding ring** — reach ×1.5 = 12.75 with an **inner hole the size of the first radius**: whatever survived the first marker by standing inside it is not re-hit for standing still; the ring catches what moved into it.
- EFFECT: damage + knockback on both.
- RECOVERY: R70 → 92. COOLDOWN: 92+1+60 = 153t.
- COUNTERPLAY: the ring's geometry is published twice — first by the warning ring, then by the first impact; the safe place is outside 12.75, the punished place is the band between.
- PERFORMANCE: two gathers; the annulus is math (one comparison), not a second query shape.

**17. SCULK_TENDRIL_CAST** — WD_SCULK_TENDRIL_CAST 64t: T7 C24 I36 R47.
- TRIGGER: rotation **from real range** (selects ≤ 28 — an arena-control cast, not a melee).
- TELEGRAPH: T7 — because the volume is **anchored at the target's captured position**, the warning ring is drawn *there*: the ground the player has to leave is the ground that glows.
- EXECUTION: I36 melee disc (3.5 radius, 0.0, ±3.0) at the anchor — never at the dragon.
- EFFECT: **SNARE** — vanilla Slowness II for 60 ticks (3 s), dragon-attributed, so cleansing/immunity behave as players expect. A slow, not a lock.
- RECOVERY: R47 → 64. COOLDOWN: 64+1+90 = 155t.
- COUNTERPLAY: move during the 29-tick telegraph-to-impact span — the zone is cast where you stood; even caught, the snare is a slow and pearls/milk work.
- PERFORMANCE: anchored origin resolved once per marker; one gather.

**18. CRYSTAL_ERUPTION** — WD_CRYSTAL_ERUPTION 76t: T7 C27 I41 II49 R56.
- TRIGGER: rotation from range (selects ≤ 24).
- TELEGRAPH: T7 ring at the captured position, first radius 4.0.
- EXECUTION: I41 anchored disc; **II49 expanding ring** — ×1.4 = 5.6 outer, inner hole = 4.0.
- EFFECT: damage + knockback on both, at the anchor.
- RECOVERY: R56 → 76. COOLDOWN: 76+1+100 = 177t.
- COUNTERPLAY: the arena-control twin of the pound, cast from range to punish "distance is safety" — same published geometry, same ring-out counterplay.
- PERFORMANCE: two gathers at the anchor.

**19. STONE_GRAB** — WD_STONE_GRAB 100t: T8 C30 I46 II62 R78.
- TRIGGER: rotation (frontal cone, selects ≤ 6).
- TELEGRAPH: T8 lane fan along the 120° cone.
- EXECUTION: I46 melee cone (6.0, 0.35, ±3.0); II62 second instance through the window.
- EFFECT: **PULL on the first marker** (1.2 h / 0.3 v toward the dragon's front), **LAUNCH on the second** (1.5 h / 0.6 v away) — the grab's rhythm: dragged in, then hurled.
- RECOVERY: R78 → 100. COOLDOWN: 100+1+70 = 171t.
- COUNTERPLAY: the 16-tick gap between the markers is the breakout window — movement, ender pearls and knockback resistance all work, because nothing here is a hold; both pushes are knockback-resistance-scaled.
- PERFORMANCE: two gathers.

**20. CORE_VENT** — WD_CORE_VENT 124t: T7 C27 I42 R89. **The defensive skill.**
- TRIGGER: rotation in Warden's Fury.
- TELEGRAPH: T7 ring at the 9.0 aura radius.
- EXECUTION: I42 — flat sonic opening blast; then the sustained window (42, 89): a pulse every 10 ticks at 52/62/72/82 — four pulses of 6.0 sonic, each through the invulnerability window.
- EFFECT: the aura **denies melee** for 47 ticks — and the dragon takes **×1.25 incoming damage** in that same window (`isCoreVentWindowOpen`, applied in `hurt` before `super`). No resistance buff, no shield, no damage reduction anywhere in the kit: a denial zone with a price on both sides. **This is the decision skill**: run in and punish the vent, or respect the aura and wait.
- RECOVERY: R89 → 124. COOLDOWN: 124+1+110 = 235t.
- COUNTERPLAY: leave the ring and shoot; or accept 4 pulses of 6.0 to cash a ×1.25 window against a 500-HP target. Both are real choices.
- PERFORMANCE: four gathers per cast; the vulnerability is one float multiply in `hurt`.

### FINAL — ENRAGED

**21. WORLD_BREAK** — WD_WORLD_BREAK 152t: T11 C61 I88 II100 R119. **The one signature ultimate.**
- TRIGGER: ENRAGED only (`Kit.ultimate()`), rotation — and **rare by construction**: the 320-tick gap means 16 seconds of idle before it can come again; it is the only skill the final phase adds.
- TELEGRAPH: T11 — the longest warning in the kit, a ring at the 10-block first radius; the committed charge is 61 ticks in. A player at melee range has **4.5 seconds of warnings** to clear.
- EXECUTION: I88 melee disc (10.0, entity-centre, ±4.0 vertical); **II100 expanding ring to ×2.0 = 20 blocks** with the 10-block inner hole. The longest clip in the asset, the heaviest gap in the table, two rings.
- EFFECT: **LAUNCH on both markers** — the cataclysm throws the arena outward.
- RECOVERY: R119 → 152.
- COOLDOWN: 152+1+320 = 473t total — the rarity of a signature moment, expressed as the one number that controls it.
- COUNTERPLAY: exactly the geometry it publishes — clear 20 blocks during 4.5 seconds of telegraph, or stand inside 10 and eat the first marker but be holed out of the second; knockback resistance halves the launch.
- PERFORMANCE: two gathers; the presentation layers exactly one extra sound (the boom) over the client's generic impact cue — a signature moment is the one place the kit spends an extra sound.

---

## 7. Telegraph System

**No unavoidable attack exists in the kit.** Every damage in the fight comes from an authored marker
that was preceded by an authored telegraph marker in the same clip — the table guarantees the order
(TELEGRAPH < IMPACT in all 20 damaging clips), and the markerless dive rise is itself a 30-tick
telegraph whose only product is a promise.

The warning is drawn **in the shape the impact will land in** (`WardenDragonPresentation.telegraph`):
- Radial attack → a ring of SCULK_CHARGE_POP at the exact reach radius.
- Anchored attack → the ring at the **captured position**, raised to the zone's ground — the geometry
  to leave is the geometry that glows.
- Directional attack → a six-puff fan along the lane axis.

The impact then **repeats the same geometry** (ring / ring / burst along the axis), so the danger shape
and the warning shape are one shape: the player learns to read a ring once and has read every ring in
the fight. The warning and the damage are measured on the **same origin** (`WardenDragonImpact.volumeOrigin`
is shared), so the telegraph cannot disagree with the volume by a block.

---

## 8. Cooldown System (No Duplicate Activation, No Overlap, No Races)

Four independent guards, each owning one race:

1. **Per-clip cooldown** (machine): `beginAttack` refuses a cooling clip; the cooldown starts at cast
   and is `clip length + 1 + gap` — always longer than the clip, so it can never be swallowed.
   **Never shortened by anything**, phase relief included.
2. **Commitment** (machine): a committed clip cannot be replaced — no attack overlap is even expressible.
3. **Cross-attack cadence** (brain): `nextDecisionAge = age + clip + 1 + relieved gap`, floored at 6.
   Without it the dragon would round-robin the whole kit back-to-back and never be idle.
4. **Death and transition races**: `die()` is terminal in the machine AND clears the armed follow-up
   AND drops the anchor — a dive interrupted by its own enrage cannot fire its impact half afterwards
   (`enterBossPhase` does the same clears). A transition during a skill is refused by the machine
   unless the skill is interruptible; when it runs, the clears happen inside the successful begin.

Duplicate *impact* protection is a property of the machine (`elapsed` advances once per tick; a marker
sits on one tick → IMPACT fires once per execution), and the sustained/follow-up paths are arithmetic
on the same clock — there is no timer anywhere that could double-fire.

---

## 9. Targeting

- **Single target** (vanilla `getTarget()` via HurtBy/NearestAttackable goals) drives approach and
  the capture; the fight's damage never depends on the target — volumes gather everyone eligible
  (`isAlive`, not spectator, not allied to the dragon).
- **The anchor is written once per cast and never re-acquired** (`captureImpactAnchor` in the goal's
  begin path, only for `capturesTarget()` skills). Dash steering, anchored zones and their telegraphs
  all read the recording. This is both the performance rule (no per-tick target queries inside a
  skill) and the counterplay rule (the dodge is to move, and moving works because the attack
  committed to where you stood).
- **Selection reach vs volume reach**: an attack is only chosen where it can land, except the four
  capture skills (DASH 16, DIVE_RISE 14, TENDRIL 28, CRYSTAL 24) whose value is closing distance —
  and those select at the dash's own geometry: far enough to have somewhere to go, near enough that
  the committed window arrives.
- **No world scans**: candidates come from one bounded `getEntitiesOfClass` per damage marker,
  re-tested against the real shape by `covers` (the SkillTargetSelector corner-overreach fix).

---

## 10. Multi-Player Behavior

- The **crowd answer** is the only multi-target *decision*: ONE bounded query (`countMeleeBand`,
  box inflated 9.0 past the dragon's own box) on decision ticks only, gated by
  `mayDecideOrChain` — the eligibility test is the impact volume's own, so "counts as a crowd" and
  "counts as a victim" cannot drift apart. Threshold 2, from WRATH on: a pair is most of the pairs
  that will ever stand in the band; a solo player is never punished for company they do not have.
- Every damaging volume is inherently multi-victim (gather + filter + identity-dedup); the wing slam,
  breath and pound are the deliberate crowd-facing shapes.
- **No O(players × skills × ticks)** anywhere: the decision query runs on cadence-gated ticks; each
  damage marker gathers once; sustained pulses gather once per pulse. Per player count, cost is
  linear in victims actually inside one bounded box — never multiplied by kit size or by every tick.

---

## 11. Phase Transitions (Major Moments, Locked)

Each rung: `setHeavyStance(true)` → `beginPhaseTransition(CLIP_…)` → inside the success:
`enterBossPhase` clears the brain's follow-up + anchor, writes the synched phase id, sets the bar
colour, fires the presentation burst (24 SCULK_SOUL + EXPLOSION_EMITTER + one WARDEN_ROAR broadcast),
and pushes the trigger. The machine locks the body for the whole authored clip (88/112/124 ticks) —
no attack can begin, the goal stops navigation, and the ladder cannot re-fire the rung because the id
has already moved past its threshold. **Each transition happens exactly once per fight**, and a hit
that skips rungs resolves to the highest threshold it satisfies without playing the skipped roars.

---

## 12. Enrage (Final Phase) and Death Sequence

- The final phase at ≤ 15% HP is deliberately **short, loud and terminal**: WHITE bar, the 124-tick
  core-vent cataclysm, +12 cadence relief (floored — the rhythm never collapses to spam), 1.15×
  approach, and exactly one new skill. A boss at the end of its health is one players are trying to
  finish — not a second health bar's worth of attrition.
- **Death**: `die()` enters the terminal state, zeroes the bar, removes all players, clears the
  follow-up and anchor, fires the death presentation (SCULK_SOUL burst + EXPLOSION_EMITTER — the
  sound is vanilla's `getDeathSound()` = WARDEN_DEATH at boss volume `getSoundVolume()` = 5.0F,
  played once by vanilla's own death path), then pushes TRIGGER_DEATH. `tickDeath()` holds the corpse
  through the complete authored WD_HIT_HEAVY length (32t) and removes — pinned unchanged by
  DeathTimingTest. **No attack can fire after death**: the machine is terminal and the tick dispatch
  requires `isAttacking()`.

---

## 13. The Ultimate

Exactly **one** signature ultimate in the kit: WORLD_BREAK (§6.21). Rare (473-tick total cooldown),
the longest telegraph in the kit (11 ticks + 61-tick charge = 4.5 s of warnings at melee range),
spectacular (dual rings, 20-block cataclysm, layered boom over the generic impact cue, EXPLOSION_EMITTER),
counterable (published ring geometry, inner hole, knockback-resistance-scaled launch), and
performance-safe (two bounded gathers, bounded particle counts, one extra sound). No second ultimate
exists; nothing else in the final phase competes with it.

---

## 14. Arena Control

Warden's Fury's arena skills (TENDRIL, CRYSTAL, POUND) and the ultimate control space through
**geometry only**: zones at captured positions, expanding rings, snares and launches. There is
**no permanent terrain damage anywhere** — no block placement, breaking, fire, or world modification
of any kind; the entire kit's writes to the world are particles and sounds. The snare is a vanilla
effect (cleansable); the launches are knockback-resistance-scaled pushes; nothing roots, silences,
locks or tracks. Arena control resets when the clip ends because there is nothing to reset.

---

## 15. VFX (Bounded, Event-Driven)

`WardenDragonPresentation` — every bound a named constant: RING_POINTS 24, FAN_POINTS 6, BURST_COUNT
24, PULSE_COUNT 12 (deliberately smallest — pulses repeat), SOUND_VOLUME 5.0F.

- Rings are **one single-particle send per point, precisely placed** — a shape, not a spread blob.
- Everything fires from an event (a marker, a pulse, a transition, a death). **No tick loop, no level
  scan, no networking reference, no per-tick emitter** — pinned by `WardenDragonPresentationContractTest`.
- The client's existing marker-instruction cues (sound) are deliberately NOT duplicated; the
  presentation adds only the visual half and the two moments no marker covers.
- Particles used are vanilla and already proven in-repo: SCULK_CHARGE_POP, SCULK_SOUL, CLOUD,
  DRAGON_BREATH, POOF, SONIC_BOOM, EXPLOSION_EMITTER.

---

## 16. SFX (Hierarchy, No Duplicate Playback)

- **Client marker cues** (existing path, unchanged): WARDEN_SONIC_CHARGE on TELEGRAPH/CHARGE,
  WARDEN_ATTACK_IMPACT on IMPACT/SECONDARY — the per-marker audio layer, at 5.0 volume.
- **Server broadcasts** (new, exactly two): WARDEN_ROAR once per phase transition (0.7 pitch), and
  WARDEN_SONIC_BOOM once on the ultimate's impact (0.8 pitch) — the only place a sound is layered
  over the client cue, because a signature moment is the one place the kit spends an extra sound.
- **Vanilla-owned**: death sound via `getDeathSound()` at `getSoundVolume()` = 5.0F, played once by
  the vanilla death path.
- The presentation class contains **none** of the client's sounds and no death sound — the
  no-duplicate contract is pinned by test (`theSoundsSplitWithTheClientAndNeverRepeat`).

---

## 17. Animation

- **No animation work was needed and none was invented**: all 43 clips and the GeckoLib controller
  architecture existed. The overhaul *consumes* the existing system: one main controller, locomotion
  chosen client-side from real movement (idle/walk/heavy-walk/run/turn/enraged-ready — the existing
  eight loops), one-shots pushed server-side via `triggerAnim`.
- Attack one-shot registrations are now **generated from the kit** — one loop over
  `WardenDragonAttack.values()` with `triggerFor(attack) = attack.name().toLowerCase(Locale.ROOT)`
  — so a kit entry cannot exist unregistered (the Phase 5 four-constant hand-list is gone, and its
  removal is pinned by test). Phase transitions register their own named triggers
  (territorial_roar / primordial_roar / core_vent), plus hit and death.
- WD_CORE_VENT is deliberately both a transition clip and an attack clip with two trigger keys and
  one asset: safe because damage dispatch requires ATTACKING and a transition runs in PHASE_TRANSITION.
- Death plays WD_HIT_HEAVY held — the documented E4-asset reality (no death clip exists), unchanged.

---

## 18. Performance (and the Preserved W1/W2/W3 Optimizations)

**Server-side cost model of the fight** (per cast, not per tick):
- Decision: 1 bounded query, on cadence-gated ticks only (`mayDecideOrChain`).
- Damage: 1 bounded gather per damage marker (≤ 2/cast); sustained: 1 per pulse (≤ 6/cast).
- Dash: 1 `setDeltaMovement` per tick inside the authored window only.
- Presentation: bounded constant-particle bursts at events.
- No world scans, no per-tick loops outside `tick()`, no O(players×skills×ticks), no caching to
  invalidate, no allocations beyond one victims list per gather.

**Preserved client optimizations — BEFORE → CHANGE → WHY SAFE → EXPECTED BENEFIT:**

- **W1 TrackedBoneBindingCache** (client mesh bone-binding cache):
  BEFORE: existed, pinned by `TrackedBoneBindingCacheTest` (4 tests).
  CHANGE: **zero diff** — no client file was touched this pass.
  WHY SAFE: the boss overhaul is server-package + entity; the renderer/model read the same
  synched data as before (HEAVY_STANCE, BOSS_PHASE semantics unchanged in type and meaning).
  EXPECTED BENEFIT: unchanged from its own phase — cached bone-binding lookups per render frame;
  re-verified green in this pass's full suite.
- **W2 WeightedRenderInvocationStack / ModelContract cache + distance tiers + property snapshots**
  (weighted mesh render cadence, 1.20.1 renderer):
  BEFORE: existed, pinned by `WeightedRenderInvocationStackTest` (6), `WeightedMeshRenderCadenceTest`
  (2), and the surrounding mesh suites (54 mesh tests total, all green).
  CHANGE: **zero diff**.
  WHY SAFE: the fight adds no render work — no new renderable, no bone references, no per-frame
  client logic; new content rides existing GeckoLib triggers and vanilla particle/sound packets.
  EXPECTED BENEFIT: unchanged — contract-cached invocations and cadence-gated mesh work at distance.
- **W3 property snapshots / render cadence tiers** (same family, same evidence): **zero diff**, all
  suites green.

No performance numbers are claimed beyond structure: **no FPS/TPS/CPU measurements were taken and
none are asserted** — runtime measurement requires the live game (§26).

---

## 19. Networking

- **No new packet types.** Everything new rides existing channels: GeckoLib `triggerAnim` (one-shot
  clips), vanilla synched entity data (HEAVY_STANCE, BOSS_PHASE, DEVELOPMENT_ANIMATION_LOOP — all
  pre-existing accessors), vanilla `ServerBossEvent` (bar colour/progress/players), vanilla
  `sendParticles`/`playSound` server broadcasts.
- **Server-authoritative everything**: damage, dashes, phases, cooldowns, decisions all compute
  server-side; the client's only new behaviour is receiving particles/sounds/triggers it already
  understands. `ModNetwork` untouched.
- The presentation class holds no networking of its own (pinned by test).

---

## 20. Tests

**New suites (3) / rewritten suites (4):**

| Suite | Tests | Covers |
|---|---|---|
| `WardenDragonBossPhaseTest` (NEW) | 6 | sync-id contiguity, bySyncId clamping, transition clips exist & non-loop, escalation monotonicity, atLeast ordering, bar colours |
| `WardenDragonBrainTest` (NEW) | 10 | determinism, cadence gating, chains (fire inside cadence; blocked by cooldown/range; privilege lost at cadence end), all four authored chains + non-looping enders, crowd answer (threshold, phase gate, range, priority over rotation), rear answer (pool walk, fallback to rotation), dive-impact never selected + 21-decision rotation reaches all 20 selectable skills with no repeats, armed follow-up silencing + clearing, cadence math per phase incl. floor, phase gating + selection range |
| `WardenDragonPresentationContractTest` (NEW) | 4 | all particle bounds ≤ 32 as named constants, no tick loop / scan / networking / gameplay side effects, the sound split (exactly 2 owned sounds, none shared with the client cue path or death), marker drawing cases + shared damage origin |
| `WardenDragonAttackTest` (REWRITTEN) | 8 | 21-attack timing-table binding (DIVE_RISE the sole markerless exception), full escalation inventory + declaration order, two-clip dive contract, capture/anchor/selection-reach coherence, sustained windows (interval arithmetic inside impact→recovery), expanding rings (scale ≥ 1, hole semantics, effect/marker coherence), per-attack reach pins, vanilla/named number pins |
| `WardenDragonHitVolumeTest` (REWRITTEN) | 7 | every attack reaches a grounded player along its own arc (the historical bite bug, extended), no blind spot underneath, corner-vs-circle, **the full directional taxonomy** (radial / rear-arc / frontal miss-and-hit), mirrored claws, arc threshold angles incl. rear arcs, **the annulus** (ring has a hole, catches the rim, ends at the scaled reach) |
| `WardenDragonImpactTest` (REWRITTEN) | 6 | the preserved filter seam (shape/self/eligibility/null/duplicate-identity), identity-vs-equality dedup, radial/directed seam, **scaled second-marker victims**, marker-guard + invulnerability-restore wiring, sustained/effect seam |
| `WardenDragonBossContractTest` (REWRITTEN) | 8 | boss bar, one-shot phase ladder, **final phase** (0.15F, PHASE_FINAL, CORE_VENT clip/trigger, ladder order, vulnerability, NBT clamp + colour restore), brain/anchor/presentation wiring incl. death-sound non-duplication, trigger generation from the kit (+ removed hand-listed constants), marker-bounded sustained/dash/follow-up dispatch, goal's one gated bounded query + no timing/damage of its own, loot vocabulary |

**Untouched suites that guard this work and stayed green**: `WardenDragonCombatTest` (12 — the
machine), `WardenDragonDeathTimingTest` (1), `WardenDragonDevelopmentSafetyTest` (2 — dev-tool
firewall), `WardenDragonTimingsTest` (10 — the generated table), `WardenDragonAnimationPreviewTest`
(4), `WardenDragonDevelopmentCommandsTest` (3), `WardenDragonG1ManifestTest` (1),
`WardenDragonGeoModelTest` (9), all 15 client/mesh/poc suites (82 tests — the W1/W2/W3 surfaces).

All tests are **behaviour tests or source-contract pins on structure** (the established headless seam
for this repo, since no test can construct a `Level`); none rely on comments or formatting.

---

## 21. Build

- `./gradlew --no-daemon --console=plain compileJava` — **SUCCESS** (1 fix during the pass: the goal's
  rear-detection used `getBodyRot()`, not in this mapping set → `yBodyRot` field).
- `./gradlew --no-daemon --console=plain --rerun-tasks test` — **SUCCESS**: **215 suites,
  1,601 tests, 0 failures, 0 errors, 19 skipped** (baseline before this pass: 212 suites / 1,569
  tests / 19 skipped; the 19 skips are the pre-existing documented set — trident/gametest WIP).
- `./gradlew --no-daemon --console=plain build -x test` — **SUCCESS**.
- Warden Dragon scope: 30 suites / **173 tests / 0 failures** (server package 15 suites / 91 tests;
  client+mesh+poc 15 suites / 82 tests). Before this pass the WD scope was 27 suites / 141 tests.

---

## 22. Diff Check

`git diff --check` — **CLEAN**: no whitespace errors, no conflict markers. (Output contains only
Git's informational LF→CRLF autocrlf warnings for the working copy, which are repo-wide and
pre-existing on this branch, not errors.)

---

## 23. Protected-Surface Audit

**Surfaces this pass was forbidden to break, with their verdicts:**

| Surface | This pass | Evidence |
|---|---|---|
| Trident systems (`trident/` all) | **UNTOUCHED** | No edit targeted any trident path this session; trident dirs carry no modifications from this pass (untracked checkpoint state predating it); full trident suites (152 tests incl. 16 pre-existing skips) green in the full run. |
| W1 `TrackedBoneBindingCache` (client/mesh) | **UNTOUCHED** | Zero client diffs this pass; 4/4 tests green. |
| W2/W3 `WeightedRenderInvocationStack`, ModelContract cache, distance tiers, property snapshots, cadence | **UNTOUCHED** | Zero client diffs; 6/6 + 2/2 + full mesh family green (82 client-scope tests). |
| `WardenDragonCombat` / `WardenDragonTimings` / `WardenDragonState` / `WardenDragonMarker` | **UNTOUCHED — zero diff** | Not in the modified set; their suites (12 + 10) green unchanged. |
| `WardenDragonAnimationPreview` / `WardenDragonDevelopmentCommands` (dev firewall) | **UNTOUCHED** | `DevelopmentSafetyTest` 2/2 green: preview/commands sources still contain no `startAttack(`/`getCombat(`/`.hurt(`/`setDeltaMovement(`/`setTarget(`; entity still registers exactly one main controller with the preview loop ordering intact. |
| Client model/renderer (`WardenDragonModel`, `WardenDragonRenderer`, mesh pipeline) | **UNTOUCHED this pass** (pre-existing branch modifications preserved byte-for-byte) | Not targeted by any edit; renderer-mode + mesh suites green. |
| Pinned entity contract tokens (boss bar, phase ladder, death timing, controller) | **PRESERVED VERBATIM** | `BossContractTest` + `DeathTimingTest` assert them; all green (tokens enumerated in §20's contract suites). |
| Registries / assets / lang / sounds.json | **UNTOUCHED this pass** | No edit targeted them; full asset-integrity suites green. |

---

## 24. Exact Files Changed (This Pass)

**Production (8):**
1. `src/main/java/com/ember/duality/wardendragon/WardenDragonBossPhase.java` — **NEW** (4-phase enum)
2. `src/main/java/com/ember/duality/wardendragon/WardenDragonBrain.java` — **NEW** (decision controller)
3. `src/main/java/com/ember/duality/wardendragon/WardenDragonPresentation.java` — **NEW** (bounded event VFX/SFX)
4. `src/main/java/com/ember/duality/wardendragon/WardenDragonAttack.java` — **REWRITTEN** (4 → 21 skills, Kit record)
5. `src/main/java/com/ember/duality/wardendragon/WardenDragonHitVolume.java` — **EXTENDED** (scaled/annulus forms; old signatures delegate)
6. `src/main/java/com/ember/duality/wardendragon/WardenDragonImpact.java` — **REWRITTEN** (scaled volumes, sustained, PULL/LAUNCH/SNARE, shared anchored origin; `victims` seam preserved)
7. `src/main/java/com/ember/duality/wardendragon/WardenDragonAttackGoal.java` — **REWRITTEN** (brain-driven; gated bounded query; anchor capture)
8. `src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java` — **REWRITTEN** (integration: 4-phase ladder, brain, anchor, dash window, sustained dispatch, follow-up consumption, presentation, vent vulnerability, death sound)

**Tests (7):**
9. `WardenDragonBossPhaseTest.java` — NEW
10. `WardenDragonBrainTest.java` — NEW
11. `WardenDragonPresentationContractTest.java` — NEW
12. `WardenDragonAttackTest.java` — REWRITTEN
13. `WardenDragonHitVolumeTest.java` — REWRITTEN
14. `WardenDragonImpactTest.java` — REWRITTEN
15. `WardenDragonBossContractTest.java` — REWRITTEN

**This report (1):** `docs/WardenDragon/MASTER_BOSS_OVERHAUL_IMPLEMENTATION_REPORT.md`

Note: `git diff` against HEAD for the WD package additionally shows pre-existing modifications from
earlier uncommitted phases of this checkpoint branch (client model/renderer/mesh, animation JSON,
timings test); those predate this pass, were preserved untouched, and are not part of its changes.

---

## 25. AUTOMATED VERIFICATION (Everything Done Without Launching Minecraft)

| Check | Command | Result |
|---|---|---|
| Main compile | `compileJava` | SUCCESS |
| Focused WD suite | `test --tests com.ember.duality.wardendragon.*` (+ client/mesh/poc subpackages) | 173/173 green |
| **Full suite (rerun)** | `--rerun-tasks test` | **215 suites / 1,601 tests / 0 failures / 0 errors / 19 skipped** |
| Full build | `build -x test` | SUCCESS |
| Whitespace/conflict | `git diff --check` | CLEAN |
| Behaviour proofs | Brain/phase/volume/impact/kit/contract suites | All green (see §20) |
| Source-contract proofs | Presentation/goal/impact/contract/death/dev-safety | All green |
| Protected surfaces | Full-suite re-run of trident/client/mesh/combat/timings suites | All green |
| Pinned tokens | BossContract + DeathTiming + DevelopmentSafety | All present & green |
| Deterministic simulation | 21-decision rotation walk, cadence arithmetic, annulus geometry, chain windows | Proven in BrainTest/HitVolumeTest/AttackTest |

What automated verification **cannot** establish: whether the fight *feels* good, reads well, is
fairly balanced, performs adequately in a live world, or sounds right. **No runtime claims are made
in this report.**

---

## 26. MANUAL MINECRAFT TEST REQUIRED (The User's Own Checklist)

**No client, server, or live world was launched at any point.** The following is what only a live
test can confirm, mapped to what to look for:

1. **Summon & bar**: `/summon duality:warden_dragon` — PURPLE bar, 500 HP, name tracks custom name.
2. **Phase I language**: bites/claws/tail/hind claws/ground pound/sonic roar in rotation, readable
   telegraph rings/lane fans, visible idle between skills (the cadence), claw→claw→bite chains.
3. **Rear behaviour**: attack from behind — tail sweeps and hind claws answer before the dragon turns.
4. **66% — WRATH transition**: PINK bar, territorial roar moment (locked body, soul burst, roar),
   one time only.
5. **Crowd answer**: two players in the melee band → the wing slam launches both; solo → never.
6. **Breath**: step out of the lane mid-stream — damage stops (no tracking).
7. **Dash & dive**: sidestep during the wind-up — both whiff on the captured position; the dive's
   two halves should feel like one committed skill with no gap.
8. **33% — WARDEN'S FURY**: RED bar, primordial roar; anchored zones land where you *stood*.
9. **Expanding rings** (pound/crystal/ultimate): standing still inside the first radius must NOT be
   re-hit by the second marker; the band between radii must be.
10. **Stone grab**: pulled in, then hurled, with the 16-tick gap to break out; knockback resistance
    should visibly resist both.
11. **Core vent**: aura pushes melee out (4 pulses); **while venting, your damage numbers should be
    visibly higher (×1.25)** — the decision skill.
12. **15% — FINAL**: WHITE bar, the 124-tick core-vent cataclysm, faster cadence and approach.
13. **WORLD_BREAK**: 4.5 s of warnings, the 20-block double ring, the layered boom, the launch; then
    ~16 s before it can recur.
14. **Death**: no attacks after the killing blow; corpse holds through WD_HIT_HEAVY; the death roar
    at boss volume; bar empties and detaches.
15. **Persistence**: save/exit/reload mid-fight — phase, bar colour and heavy stance restore.
16. **Performance feel**: particle counts bounded (rings ≤ 24 points), no particle storms, no
    stutter during the ultimate — **confirm no measurable frame loss yourself; nothing was measured
    here.**

---

## 27. Deferred Items (Deliberate Non-Goals, Restated Honestly)

- **No spawn egg / natural spawn / structure spawner** — summoning remains `/summon duality:warden_dragon`
  (boss foundation decision, unchanged at this report's date).
  *Superseded 2026-09-13 (boss-completion pass): the Warden Depths' final chamber now raises the dragon
  once per dungeon via `WardenDepthsBossController.armFinalChamberDragon` — still no spawn egg and no
  natural spawn, by the same decision. See `docs/THREAT_FRAMEWORK_CHANGELOG.md`.*
- **No new audio assets** — the entire SFX hierarchy is vanilla Warden sounds (the asset pipeline
  owns original audio, not this pass).
- **No new animations** — the 43 authored clips are the complete vocabulary; nothing was authored here.
- **No terrain damage, no arena build-out** — arena control is geometry only (§14).
- **No second ultimate, no enrage timer, no soft-enrage** — the final phase's identity is scarcity of
  the one ultimate, not spam.
- **Blockers B1–B3** (render asset, entity size, persistence) — unchanged from their own phases; the
  size-sensitive calibrations remain fraction-based with the grounded-player test as the tripwire.
- **Light/heavy stagger split** — still the authored WD_HIT_LIGHT only; a threshold would be a tuning
  number with no basis yet (documented in `hurt`).

---

## 28. FINAL VERDICT

# **PASS**

All 31 phases of the master instruction implemented autonomously in one pass: forensic audit with
full architecture reuse, a deterministic server-authoritative four-phase boss state machine, a
stateful combat controller (rotation / chains / crowd / rear / cadence), a 21-skill kit each with
documented TRIGGER→TELEGRAPH→EXECUTION→EFFECT→RECOVERY→COOLDOWN→COUNTERPLAY→PERFORMANCE SAFETY, a
shape-honest telegraph system with no unavoidable attacks, a four-guard cooldown system with the
death/transition races closed, bounded multi-player behaviour, phase transitions as locked major
moments, one signature ultimate, geometry-only arena control, bounded event-driven VFX, a
no-duplicate SFX hierarchy, the preserved animation system and W1/W2/W3 client optimizations, and a
behaviour-focused test wall.

**Automated verification: 215 suites / 1,601 tests / 0 failures / 0 errors / 19 pre-existing skips;
compile, full build, and diff-check all clean; every protected surface untouched and re-verified
green.**

**Runtime feel, fairness, balance and live performance remain unverified by design — the boss awaits
its first live test in Minecraft, by the only tester who is allowed to launch it.**
