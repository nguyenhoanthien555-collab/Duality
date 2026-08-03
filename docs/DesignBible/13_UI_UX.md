# Duality — Game Design Bible
## 13 — UI/UX

**Status:** Approved
**Dependencies:** 00_GAME_VISION.md, 02_BALANCE_GAUGE.md, 03_RELIC_PERSONALITY.md, 04_THREAT_FRAMEWORK.md
**Purpose:** Define the user experience philosophy — HUD design, readability, accessibility, and the visual language of information.
**Last Updated:** 2026-07-31

---

## 1. UX Philosophy

The best UI is the one the player does not notice. Information should be available at a glance, never demanding conscious attention. The HUD is a supplement to gameplay feedback — sound, particles, and Relic dialogue are the primary communication channels.

---

## 2. HUD Elements

| Element | Position | Visibility |
|---|---|---|
| Balance Gauge | Top-center, 120×5px bar | Visible when Relic equipped. Fades when irrelevant. |
| State Icon | Top-right corner, 24×24 | Always visible when Relic equipped. |
| Corruption % | Below state icon | Always visible when Relic equipped. |
| Smite Dots | Below corruption | Holy state only. |
| Eclipse Blade Marks | Bottom-right | Only when holding blade and looking at marked target. |
| Relic Dialogue | Action bar (center-bottom) | Brief display on dialogue trigger. Fades after 4 seconds. |
| Boss Health Bar | Top of screen | Legendary+ encounters only. |
| Threat Indicator | Screen edges (vignette) | Gradual appearance near high-Threat entities. |

---

## 3. Design Principles

- **At a glance.** Every HUD element must be readable in under 0.5 seconds.
- **No clutter.** Elements appear only when relevant. The default state is minimal.
- **Smooth animation.** Nothing snaps. Everything interpolates.
- **Consistent visual language.** Gold = Light/Holy. Purple = Dark/Unholy. White/Gold = Balance.
- **Accessibility.** Color is never the sole information channel. Shape, position, and animation provide redundancy.

---

## 4. Accessibility

- All critical information has at least two communication channels (visual + audio).
- Colorblind-friendly: Light and Dark bar sides are labeled with text.
- Subtitles available for all Relic dialogue and boss voice lines.
- Screen shake has an intensity slider or disable option.

---

## 5. Non-Negotiable Rules

1. The Balance Gauge must always be visible during combat.
2. No HUD element may obscure the crosshair during combat.
3. All text must be readable against any background.
4. Critical information must never be conveyed through color alone.
5. The HUD must never feel cluttered — elements appear only when relevant.

---

*Good UI is like a good butler: present when needed, invisible when not.*
