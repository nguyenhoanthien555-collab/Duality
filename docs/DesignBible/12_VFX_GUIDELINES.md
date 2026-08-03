# Duality — Game Design Bible
## 12 — VFX Guidelines

**Status:** Approved
**Dependencies:** 00_GAME_VISION.md, 02_BALANCE_GAUGE.md, 04_THREAT_FRAMEWORK.md
**Purpose:** Define the visual language of Duality — particles, screen effects, animations, and the readability principles governing all visual design.
**Last Updated:** 2026-07-31

---

## 1. Visual Philosophy

Visual effects in Duality serve three purposes: **communicate game state, reinforce identity, and create atmosphere.** Effects that do none of these should not exist.

---

## 2. The Three Visual Languages

### Holy (Light)
- **Colors:** Gold, white, warm yellow
- **Particles:** End Rod (bright dots), Instant Effect (spiral motes), Firework (burst sparks)
- **Feel:** Clean, radiant, precise. Never harsh.

### Darkness (Unholy)
- **Colors:** Purple, deep blue, black
- **Particles:** Soul Fire, Dragon Breath (lingering cloud), Smoke, Soul (drifting motes)
- **Feel:** Heavy, calm, deep. Never evil-looking.

### Balance
- **Colors:** White, silver, gold-white
- **Particles:** Both End Rod and Soul Fire, orbiting together. White Firework at center.
- **Feel:** Transcendent, unified. The meeting of opposites.

---

## 3. Threat Visuals by Tier

| Tier | Particles | Scale | Screen Effect |
|---|---|---|---|
| Common | None | ×1.0 | None |
| Uncommon | Green wisps | ×1.02 | None |
| Rare | Blue motes | ×1.05 | None |
| Epic | Purple enchant | ×1.10 | Subtle vignette at close range |
| Legendary | Golden swirls | ×1.18 | Vignette, slight screen darkening |
| Godlike | Red/black soul-fire | ×1.40 | Strong vignette, bloom at edges |

---

## 4. Screen Effects

- **Balance Break flash:** White screen-edge bloom, fades over 20 ticks.
- **Overload bloom:** Light Overload — golden bloom. Dark Overload — purple vignette.
- **Low health:** Red vignette at critical HP.
- **Godlike presence:** Screen edges darken at proximity.

---

## 5. Readability Principles

- Effects must never obscure combat tells, the Balance Gauge, or Relic dialogue.
- State changes must be visible but not distracting.
- Threat recognition must be possible through particles alone.
- Screen effects scale with proximity — stronger when closer.
- All effects respect the performance budget — particle counts are limited.

---

## 6. Non-Negotiable Rules

1. No visual effect may obscure the Balance Gauge.
2. Threat Tier must be recognizable through visual effects alone.
3. Balance Break must be unmistakable — the most visually significant effect.
4. All effects must degrade gracefully on lower-end hardware.
5. Holy and Darkness must never appear evil or holy — both are equally beautiful.

---

*Visual effects are the world's body language. They should communicate without shouting.*
