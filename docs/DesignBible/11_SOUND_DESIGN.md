# Duality — Game Design Bible
## 11 — Sound Design

**Status:** Approved
**Dependencies:** 00_GAME_VISION.md, 01_CORE_FRAMEWORK.md, 02_BALANCE_GAUGE.md, 03_RELIC_PERSONALITY.md, 04_THREAT_FRAMEWORK.md
**Purpose:** Define the complete audio philosophy of Duality — music, ambience, combat sound, voice, dynamic mixing, and the role of silence.
**Last Updated:** 2026-07-31

---

## 1. Audio Philosophy

Sound in Duality is not decoration. It is **information.** Every sound tells the player something about the world, the encounter, their Balance state, or the Relic's emotional response. Sound teaches without words.

### Core Principles

- **Hear Balance.** The gauge is visible, but it should also be audible. Crossing center produces a chime. Entering Perfect Balance produces a harmonic tone. Overload pulses.
- **Hear Threat.** The player should sense a Legendary entity through sound before seeing it.
- **Hear the Relic.** The Relic's voice is the most important sound in the mod. Nothing competes with it.
- **Respect silence.** Not every moment needs sound. Silence makes the sounds that do occur more powerful.

---

## 2. Dynamic Mixing

### Priority Hierarchy

1. **Relic Voice** — Never ducked. Never interrupted by other sounds.
2. **Combat Critical** — Boss tells, Balance Break, Equinox Slash, player death
3. **Combat Standard** — Attack sounds, Divine Smite, Eclipse Burst, hit reactions
4. **Balance Feedback** — Center-crossing chime, Perfect Balance tone, Overload pulse
5. **Environmental** — Threat presence, weather, ambient music
6. **Ambient** — Wind, animals, footsteps, background atmosphere

### Ducking Rules

When a higher-priority sound plays, lower-priority sounds are temporarily reduced in volume. The Relic speaks — the music dips. A boss telegraphs its ultimate — ambient sounds fade. The player achieves Balance Break — everything yields.

---

## 3. Music

Music evolves with context: calm exploration → driving combat → climactic boss fight → reflective aftermath. Transitions are smooth, never abrupt. Silence between tracks is intentional — it gives the player space to hear the world and the Relic.

Each boss has a unique theme. The Arbiter's theme is the most developed — three movements across three phases, from mournful solo cello to full orchestra.

---

## 4. Voice Design

The Relic's voice is the audio centerpiece. Ancient, deep reverb, low volume, whisper-quality. Mixed at a level where the player must almost lean in to hear it. When voice acting is implemented, all 11 voice tones (first, curious, ancient, warm, dark, light, break, death, victory, overload, silence) share this acoustic signature.

The Arbiter's voice is distinct — two voices layered slightly out of sync, one resonant and Light, one deep and Dark.

---

## 5. Combat Sound

Every attack has weight. Divine Smite cracks with holy energy. Eclipse Burst roars. Equinox Slash is the loudest single sound — a layered explosion of chime, resonance, and deep bass. Hit reactions vary by Threat Tier: Common entities produce standard sounds; Godlike entities produce deeper, reverbed impacts.

---

## 6. Balance Audio

| Event | Sound |
|---|---|
| Crossing center | Soft chime — the same note, different octaves for Light→Dark vs Dark→Light |
| Entering Perfect Balance | Short harmonic chord — amethyst resonance layered with subtle choral pad |
| Leaving Perfect Balance | Subtle fade of the harmonic |
| Overload (Light) | Rhythmic pulse — high, crystalline, increasingly urgent |
| Overload (Dark) | Rhythmic pulse — low, rumbling, increasingly deep |
| Balance Break | Powerful cinematic hit — layered End Portal spawn, bell resonate, deep bass |
| Equinox Slash | Ender Dragon growl (low pitch) + bell resonate (high pitch) + trailing reverb |

---

## 7. Future Voice Packs

Voice audio is separate from dialogue logic. Voice packs replace `.ogg` files without code changes. Supported packs: Ancient (default), Masculine, Feminine, Regional language packs. Each pack provides the same 11 voice tones.

---

## 8. Non-Negotiable Rules

1. The Relic's voice must never be interrupted or ducked by any other sound.
2. Every boss attack must have an audible tell before it lands.
3. Silence must be intentionally designed — not an absence of sound, but a presence of quiet.
4. Balance state changes must produce audible feedback. The gauge is heard, not just seen.
5. Music must transition smoothly — never an abrupt cut.
6. Voice packs must require zero code changes — audio files only.

---

*Sound is the invisible teacher. The player who listens will never be surprised.*
