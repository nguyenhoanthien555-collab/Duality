# Phase 5 — First Combat Slice

## Scope

Phase 5 turns the authored Warden Dragon animation timing into server-authoritative combat. It wires
four attacks, marker-driven damage, hit reactions, and a complete death presentation without adding a
second timing source. Boss progression, boss UI, encounter rewards, and VFX remain separate concerns.

## State ownership

Three state axes coexist and have different owners:

1. The boss-framework state describes the broader encounter lifecycle.
2. `WardenDragonCombat` owns the active clip, commitment, cooldowns, and marker clock.
3. `WardenDragonState` describes the dragon's local locomotion or busy state: idle, moving, attacking,
   hit, recovery, phase transition, or dead.

`WardenDragonCombat` is the authority for animation commitment. Locomotion is cosmetic and derived on
the client, while one-shot clips are triggered by the server only after the combat machine accepts the
transition.

## Timing contract

`WardenDragonTimings` is generated from the Blender action table and must not be edited by hand. Every
attack reads its clip length and markers from that table. Cooldowns are expressed as an idle gap after
the generated clip length, avoiding a copied duration that could drift from the asset.

The server advances `WardenDragonCombat` once per tick. `WardenDragonEntity.tick()` records which clip
and state owned the tick, advances the machine, and dispatches only the markers returned by that call.
Damage therefore occurs only on authored `IMPACT` or `SECONDARY_IMPACT` ticks.

## Wired attacks

| Attack | Clip | Shape | Reach at 6-block width | Damage path |
|---|---|---|---:|---|
| Bite | `WD_BITE` | Forward cone | 4.5 | Vanilla melee |
| Left claw | `WD_CLAW_L` | Left-biased half-plane | 5.5 | Vanilla melee |
| Ground pound | `WD_GROUND_POUND` | Radial ground volume | 7.0 | Vanilla melee |
| Sonic roar | `WD_SONIC_ROAR` | Narrow forward beam | 15.0 | Vanilla sonic boom |

Selection is deterministic: it starts after the last attack in declaration order, wraps once, and
chooses the first candidate that is both in range and off cooldown. This avoids immediate repetition
without introducing random scoring before the encounter framework has an encounter identity.

## Damage and eligibility

`WardenDragonImpact` broad-phases candidates with an `AABB`, then checks the authored hit volume. It
excludes the dragon, dead or spectator targets, allies, null candidates, and repeated object identities.
Distinct entities that compare equal remain distinct victims.

Melee uses `doHurtTarget`, preserving the dragon's attack attributes and vanilla shield, enchantment,
knockback, and kill-credit behavior. Sonic damage uses the vanilla sonic-boom damage source and push
constants. A secondary impact temporarily clears the victim's invulnerability window, deals the hit,
and restores the saved value so the authored second shockwave is not discarded by vanilla's hurt gate.

## Hit and death paths

A landed hit may start `WD_HIT_LIGHT` only when the combat machine is interruptible. Once the stagger is
committed it cannot restart every tick. Stagger clips may contain an `IMPACT` marker visually, but they
cannot damage nearby entities because they are not mapped to a `WardenDragonAttack` and the state is not
attacking.

Death is terminal in `WardenDragonCombat`. The server triggers `WD_HIT_HEAVY` as the current authored
death substitute and holds its last frame. `WardenDragonEntity.tickDeath()` retains the entity for the
generated 32-tick clip length before broadcasting the vanilla death event and removing it, rather than
cutting the animation off at vanilla's 20-tick mob lifetime.

## Verification

- `WardenDragonAttackTest` pins deterministic selection, range, cooldown gating, clip lookup, and timing.
- `WardenDragonImpactTest` pins geometry filtering, eligibility, self-exclusion, identity deduplication,
  marker guards, and secondary-impact invulnerability restoration.
- `WardenDragonCombatTest` drives every one-shot clip and all state transitions tick by tick.
- `WardenDragonDeathTimingTest` pins removal to the generated heavy-hit duration.
- `WardenDragonTimingsTest` keeps the generated Java table synchronized with GeckoLib animation data.

Live animation readability and combat tuning remain client acceptance checks; the authoritative timing
and state contracts are covered headlessly.
