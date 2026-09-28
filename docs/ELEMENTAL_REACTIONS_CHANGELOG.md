# Elemental Reactions Engagement — Changelog

**Scope:** all 13 tasks of [`tasks/elemental-reactions-plan.md`](../tasks/elemental-reactions-plan.md)
—the 36-reaction matrix, six bloom-style damage entities, the VFX/SFX passes, the trident vision
diet, and the two owner rules from the Phase 1 smoke (author-safety, fire ↔ vanilla-fire sync).
Per-task detail (design decisions, gotchas, deviations) lives in the Landed notes of
[`tasks/elemental-reactions-todo.md`](../tasks/elemental-reactions-todo.md); the matrix itself is
the contract in Design Bible 17 §6.
**Dates:** 2026-09-12 → 2026-09-13 · **Branch:** `checkpoint/elemental-monster-phase`
**Status:** all thirteen tasks headless-green; in-world verification is the owner's open pass
(listed in `PROJECT_STATUS_HANDOFF.md` §6).

---

## Test-count progression

| Point | Suites / tests | Fail / skip |
|---|---|---|
| Engagement baseline (Warden Dragon pass) | 237 / 1,818 | 0 / 19 |
| Matrix + entities + author exclusion (Tasks 1–7, 12) | 242 / 1,869 | 0 / 19 |
| Coded-geometry VFX pass (Task 8) | 247 / 1,919 | 0 / 19 |
| SFX families (Task 9) | 248 / 1,924 | 0 / 19 |
| Trident vision diet (Task 10) | 248 / 1,925 | 0 / 19 |
| Fire ↔ vanilla sync + rebalance (Task 13) | **249 / 1,930** | **0 / 19** |

The 19 skips are the pre-existing GameTest WIP (throw/dup-count) — product WIP, unchanged by this
engagement. All counts python-read from `build/test-results/test/` XML.

---

## The matrix (Tasks 1–5)

Every pairing of the nine elements now reads as a designed reaction — **36 in total**, up from the
nine the Bible originally promised. Six new gale reactions complete the Wind row (Squall, Rime
Gale, Sandstorm, Radiant Gale, Umbral Maw, Pollen Burst — the wind row I), and the
darkness/earth/ice/nature quartets complete the control pairs (Collapse, Ashen Blight, Hoarfrost
Curse, Abyssal Decay, Mudslide, Overgrowth, Superconductor, Frost Spore, Prism, Galvanic Growth).
Each is one JSON definition (`data/duality/duality/reactions/`) + one executor class + one
`BuiltInReactionRegistrar` entry — verified three-way for all 36 by the doc-table generator script.
Design Bible 17 §6 is rewritten as the 36-row contract, with the doctrine revision (AD5: the
complete matrix *is* the high-impact version) recorded in place, dated.

## The six hazard entities (Tasks 3, 6, 7)

The bloom-style damage entities — server-authoritative, spawn-at-contact, radius-telegraphed:

| Entity | Reaction | Verb |
|---|---|---|
| **Bloom Core** | Water + Nature | stationary core, primes then bursts |
| **Storm Cell** | Lightning + Wind | roams, discharges on nearby foes |
| **Magma Puddle** | Earth + Fire | ground pool, seethes underfoot |
| **Vapor Cloud** | Fire + Water | ~4 s scald cloud |
| **Frost Spore** | Ice + Nature | creeping ice-flower zone, chills and slows |
| **Spore Battery** | Lightning + Nature | zaps the area on a cadence |

## The VFX pass — coded geometry, not particles (Task 8)

**The pivot (owner directive):** the owner's client runs `particles:2` (Minimal), and vanilla's
`LevelRenderer#addParticleInternal` drops every non-forced particle at that setting — a particle
catalog would have been functionally invisible while damage still landed. The pass was rebuilt as
additive geometry through `RenderType.lightning()` (`ReactionShapes` + `ReactionVfxCatalog`): an
ease-out shockwave ring + whitened core billboard over 16 ticks, in three motions (BURST, CONVERGE
for gravity/void, RISING for growth), one shared per-reaction colour map read by the geometry, the
hazard renderers and the floating title alike. No options-screen setting can switch it off. The six
hazard renderers draw coded visuals telegraphing their own damage constants, so visual radius and
damage radius cannot drift. Zero new particle types, zero new assets (AD6 intact); the few
particle accents that remain are all force-spawned. Screen-flash was deliberately deferred.

## The SFX pass (Task 9)

36 reactions → **9 layered sound families** keyed to the reaction's *verb element* (the element
whose character the reaction expresses — steam is Fire's story, superconductor is Lightning's,
eclipse is the signature's own), each a `sounds.json` event stacking 2–3 vanilla cues
(`minecraft:` event references, never file paths), plus **6 distinct hazard burst cues** and 15
subtitle keys. The 36-arm inline switch in `ClientElementCache` became a lazy nested
`ReactionFamilyMap` lookup — lazy because a static `ModSounds` reference fires the
DeferredRegister class-init chain and headless suites die on "Not bootstrapped" (found the hard
way, fixed same change).

## Owner rules from the Phase 1 smoke

- **Author-safety (Task 12):** a diffusion reaction never hits the player who caused it — swirl,
  splash, touch, radial knockback and the hazard entities' area pulses all exclude the reaction's
  *author* (and the author's allies), and entities store the author at spawn for their lifetime.
- **Fire ↔ vanilla-fire sync (Task 13):** while a target carries vanilla fire ticks (lava,
  set-fire, the element's own opening ignite) the fire element deals **no** damage — the vanilla
  burn *is* the fire damage — while the affliction still displays, still feeds reactions, still
  thaws the Hoarfrost Curse (both streams carry `IS_FIRE`). The rebalance that came with it: the
  opening ignite dropped from 5 s × intensity to **2 s flat**, so the element's own afterglow
  window exists at every charm rung (~6.5 total at Basic, in line with Lightning's ~6.0, instead of
  the old ~12.5 double-dipped total).

## Trident vision diet (Task 10)

The owner's aim was fogged by the trident's own trail. Trail 2 motes / 2 ticks → **1 mote / 3
ticks** (~66% density cut), detach/impact/reassemble bursts 6 → 4, flesh accent 4 → 2, and five
per-Aspect proc bursts cut to the ≤6 impact cap (Ice's shatter shipped 16). Dormant (1/60 t) and
command (1/2 t) untouched. All pinned by tightened budget tests + a new source-parse cap test.

## Artifacts

- **Production jar:** `build/libs/duality-1.1.0.jar`, built 2026-09-13 18:52
  (`./gradlew build -x test --offline -Dnet.minecraftforge.gradle.check.certs=false`).
- **Docs:** Design Bible 17 §6 (36-row matrix + doctrine revision), §7 (swirl as shipped), §8
  status note; `PROJECT_STATUS_HANDOFF.md` §1/§6/baseline refreshed.
- **Owner's open passes** (in-world, this engagement's only unchecked items): reaction visuals at
  any particle setting (magma = fire+earth, bloom = water+nature, storm cell = lightning+wind),
  sound families + subtitles, trident aim readability, fire-element single-stream damage in lava,
  and spread reactions never touching the author.
