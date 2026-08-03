# Duality — Game Design Bible
## 16 — Playtest Guidelines

**Status:** Approved
**Dependencies:** All previous documents (00–15)
**Purpose:** Define the testing philosophy for Duality — what to test, how to test it, and what success looks like.
**Last Updated:** 2026-07-31

---

## 1. Testing Philosophy

Testing Duality is not about finding bugs. It is about verifying that the **experience** defined in 00_GAME_VISION.md is being delivered. Every test asks: *"Does this feel like Duality?"*

---

## 2. Test Categories

### Combat Testing
- Does the Balance Gauge respond immediately to every action?
- Is Perfect Balance rewarding to maintain?
- Does Overload feel dangerous but recoverable?
- Is Equinox Slash satisfying to release?
- Does state switching feel fluid?

### Boss Testing
- Can the player recognize the boss's Threat Tier before engaging?
- Are all attacks telegraphed with sufficient warning?
- Does the boss adapt noticeably to the player's patterns?
- Is victory satisfying? Is failure instructive?

### Balance Testing
- Does the gauge drift feel natural?
- Are Perfect Balance buffs noticeable but not overwhelming?
- Does the 8-second Break requirement feel achievable with practice?
- Is Overload entered only through the player's choices?

### UI Testing
- Is the Balance Gauge readable at a glance during combat?
- Does the HUD fade appropriately when not needed?
- Are Relic dialogue messages visible without being intrusive?

### Accessibility
- Can a colorblind player distinguish Light from Dark on the gauge?
- Are there audio cues for all critical state changes?
- Is screen shake optional?

### Performance
- Does the mod maintain stable FPS with multiple players?
- Are particle effects limited to reasonable counts?
- Does network sync avoid spamming?

---

## 3. The New Player Test

Give the mod to someone who has never seen it. Do not explain anything. Observe:

- Do they figure out state switching within 5 minutes?
- Do they notice the Balance Gauge within 10 minutes?
- Do they understand that the Relic speaks?
- Do they achieve Perfect Balance without being told how?
- Do they express curiosity about the Relic?

If the answer to any of these is no, the onboarding has failed.

---

## 4. The Mastery Test

Give the mod to someone who has played for 20+ hours. Observe:

- Can they maintain Perfect Balance without looking at the gauge?
- Do they trigger Balance Breaks consistently?
- Has their Affinity reached at least 50%?
- Do they have a relationship with the Relic — do they react when it speaks?
- Can they articulate what Balance means in Duality?

---

## 5. Regression Testing

When adding new content, verify:
- Existing bosses are still defeatable.
- The Balance Gauge has not changed behavior unintentionally.
- Relic dialogue still triggers on all appropriate events.
- Existing voice packs still function.
- Config values are still respected.

---

## 6. Acceptance Criteria

A build is ready for release when:
- [ ] All new-player test criteria pass.
- [ ] No crash-on-start bugs exist.
- [ ] All config values function correctly.
- [ ] Multiplayer sync works without desync.
- [ ] The Relic's dialogue triggers correctly on all required events.
- [ ] The Balance Gauge is visible, responsive, and readable.
- [ ] Equinox Slash can be triggered and performs correctly.

---

*Testing verifies that the game works. Playtesting verifies that the game matters. Do both.*
