# PHASE 2.8 — Primordial Trident Presentation & Tooltip UX

**Scope:** Presentation only. Give the ONE trident platform a tooltip that reads as nine distinct
Primordial Tridents — a named, accent-tinted identity for each of the nine Aspects — while telling the
truth about what each one can actually *do*. Identity is shown for all nine; a gameplay claim is shown
only where the gameplay is implemented. No gameplay was added, changed, or balanced.

**Standing constraints honored:** Forge 1.20.1 / Java only; minimal changes; no invented classes. The
tooltip is truthful (spec §16–18): **Water is not finalized** and its lines describe only what its
behaviour already applies; the eight unimplemented Aspects get name, tagline, identity, locked lore, and
an honest dev-state line, and **do not pretend their gameplay exists.** Registered IDs were not renamed
(the item IDs stay `<element>_trident`); only display strings changed. **Phase 2.65 head-only
deployment is LOCKED and untouched** — the tooltip's resource-status line merely *reads* the existing
`Deployed` flag. Only Primordial Trident files were touched; **Warden Dragon and its assets were not
opened.** **No Git commit, push, reset, or clean performed.**

**Verification method:** **Automated, headless — comprehensive and green.** `./gradlew compileJava`
(clean) and the full `./gradlew test` (**1461 tests, 0 failures, 0 errors**) both pass, including the new
`TridentPresentationTest` (**14 tests**). The language file is validated directly with Gson (every key a
tooltip could render resolves and is non-blank, for every Aspect in both deploy states) and the tooltip's
gating logic is pinned against the source `PrimordialTridentItem` compiles from — the item throws `Not
bootstrapped` in a plain unit test, the same seam every trident suite hits. **Live in-client verification
was not performed this pass** — a manual checklist is in §19 rather than faked. The headless limits are
stated honestly in §16 and §19.

---

## 1. Objective

Before this phase the eight non-Water Aspects still carried placeholder display names and no tooltip
beyond whatever they inherited, so a `fire_trident` and a `water_trident` were indistinguishable in the
UI beyond an icon. Phase 2.8 gives every Aspect a designed name, an element tagline, a truthful body, and
lore — a complete identity for the finished-looking eight, without ever claiming a mechanic they do not
have. The tooltip is the contract between what the player reads and what the build does; this phase makes
that contract honest.

---

## 2. Design Philosophy — truthfulness first

The organizing rule (spec §17–18) is that **identity is free but gameplay claims are earned.** Anything
that is purely about *what the weapon is* — its name, its element, its lore-of-being-legendary, its real
runtime state — is shown for all nine. Anything that asserts *what the weapon does* — a passive — is
shown only for the Aspect whose behaviour actually implements it (today, only Water). The eight others say,
plainly, that they are not awake yet. No tooltip line can ever describe a mechanic the build lacks.

---

## 3. The Tooltip Beat Structure

`appendHoverText` emits a fixed order; vanilla renders the accent-tinted NAME above it from `getName`:

| # | Beat | Source key | Shown for | Style |
|---|---|---|---|---|
| — | NAME | (via `getName`) | all nine | accent-tinted |
| 1 | Tagline (platform + element) | `<base>.tagline` | all nine | dark-aqua italic |
| 2 | PASSIVE | `<base>.passive` | implemented only | aqua |
| 3 | ACTIVE | `primordial_trident.active` | all nine | blue |
| 4 | RESOURCE-STATUS | `primordial_trident.status.{ready,deployed}` | all nine | gray / gold |
| 5 | DEV-STATE | `primordial_trident.unattuned` | unimplemented only | dark-gray italic |
| 6 | LORE | `<base>.lore` or `primordial_trident.lore.locked` | per-aspect / shared | dark-gray italic |

The identity beats (1, 3, 4) are ungated; the gameplay/dev beats (2, 5, 6) branch on `aspect.implemented()`.

---

## 4. NAME — the accent-tinted identity

`getName(ItemStack)` renders the item's own translation key tinted with
`TextColor.fromRgb(this.aspect.accentColor())` — the **same** accent colour the VFX core mote uses (Phase
2.7). One canonical colour per Aspect, in the name and the particles alike. This is why the tooltip body
never repeats the name: vanilla already draws it, coloured, at the top.

---

## 5. Tagline — platform + element (ungated)

The first body line is `"Primordial Trident · <Element> Aspect"`, e.g. `"Primordial Trident · Fire
Aspect"`. It reuses the element name from `element.duality.<path>`, so the tagline and the element
registry can never drift. It is emitted **before** the `implemented()` gate, so all nine Aspects declare
"I am a Primordial Trident of element X" regardless of whether their gameplay is finished — the identity
that is always true.

---

## 6. PASSIVE — gated to what is real

The passive line sits inside `if (this.aspect.implemented())`. Only Water is implemented, so only Water
prints a passive:

> Drowning Tide — every strike drenches the foe with Soaked. Stacks slow them, drown them from within, and
> can wash the weapon from their grip.

No other Aspect prints a passive line at all — silence, not a fabricated promise.

---

## 7. ACTIVE — the shared platform mechanic

The active line is `primordial_trident.active`, shared by all nine because the charge-throw-return is the
*platform's* mechanic (Phase 2.65), not any single element's:

> Charge and hurl the trident; it strikes as its own body and always returns to your hand.

This is truthful for every Aspect: the throw/return works today regardless of element attunement.

---

## 8. RESOURCE-STATUS — the one genuine runtime state

The weapon's only real, changing resource is whether its head is currently deployed. The status line reads
the live `isDeployed(stack)` flag and prints one of two directional strings:

- ready (gray): `"Head seated · ready to strike."`
- deployed (gold): `"Head loosed · returning to your hand."`

This is truthful for all nine because deployment is the platform's mechanic. It is the honest answer to
spec §16's "RESOURCE-STATUS" beat — the trident has no mana/charge bar to invent, so the tooltip reports
the state it genuinely has rather than fabricating a resource.

---

## 9. DEV-STATE — the honest unfinished line

For unimplemented Aspects only (`if (!this.aspect.implemented())`), a dark-gray italic line prints:

> This aspect has not yet awakened.

This makes a locked Aspect's state *explicit*, so an Aspect with no passive is never mistaken for a
finished weapon that merely happens to have none. It is the visible counterpart to the passive's silence.

---

## 10. LORE — per-aspect where earned, shared where locked

The final beat is lore. An implemented Aspect prints its own authored line; an unimplemented one prints the
shared locked line, so no eight duplicate placeholder lore blocks were authored:

- Water: `"Before the first shore had a name, the deep already knew yours."`
- Locked (the other eight): `"Its aspect still sleeps — a legendary shape waiting for a tide that has not
  yet turned."`

The locked line itself is truthful — it says the aspect *sleeps*, i.e. is unfinished, dressed as lore.

---

## 11. The Nine Identities

| Aspect id | Display name | Tagline |
|---|---|---|
| `water_trident` | Tideborn Trident | Primordial Trident · Water Aspect |
| `fire_trident` | Emberheart Trident | Primordial Trident · Fire Aspect |
| `earth_trident` | Worldshard Trident | Primordial Trident · Earth Aspect |
| `lightning_trident` | Stormcall Trident | Primordial Trident · Lightning Aspect |
| `ice_trident` | Frostveil Trident | Primordial Trident · Ice Aspect |
| `nature_trident` | Verdant Trident | Primordial Trident · Nature Aspect |
| `light_trident` | Dawnpiercer Trident | Primordial Trident · Light Aspect |
| `darkness_trident` | Voidreaver Trident | Primordial Trident · Darkness Aspect |
| `wind_trident` | Skydancer Trident | Primordial Trident · Wind Aspect |

Nine distinct names, nine distinct taglines (both pinned by test), all ending "Trident" so each reads as
the one platform. The registered IDs were **not** renamed — only the display strings.

---

## 12. Water Truthfulness (§17)

Water gameplay was **not** finalized this phase and Soaked was **not** redesigned. Water's tooltip
describes only the behaviour its `onHit` already applies — the Soaked stack mechanic — named "Drowning
Tide". The test `waterPassiveIsTruthful` pins that the passive string contains "Soaked", so the copy can
never drift away from the mechanic it is describing. Nothing in the tooltip claims a Water reaction, DoT
tuning, or lightning interaction that the build does not have.

---

## 13. Unimplemented-Aspect Honesty (§18)

The eight non-Water Aspects get the full *identity* set — name, tagline, locked lore, dev-state line — and
**nothing** that asserts gameplay: no passive key exists for them, and they route to the shared locked
lore rather than authoring their own. `onlyImplementedAspectsAdvertiseAPassive` enforces both halves: an
implemented Aspect *must* have a `.passive` and a `.lore`; an unimplemented one must have *neither*. This
is the machine-checked form of "do not pretend their gameplay is implemented."

---

## 14. Lang Keys — added / changed / preserved

**Renamed display names (8):** `fire/earth/lightning/ice/nature/light/darkness/wind _trident` from their
placeholders to the designed identities in §11 (Water's "Tideborn Trident" was already correct).
**Added taglines (9):** `<element>_trident.tagline` for all nine.
**Added shared status keys (2):** `primordial_trident.status.ready`, `primordial_trident.status.deployed`.
**Preserved untouched:** `water_trident.passive` (Soaked), `water_trident.lore`,
`primordial_trident.active`, `primordial_trident.lore.locked`, `primordial_trident.unattuned`, and the
`element.duality.*` names the taglines read from.

---

## 15. Reachability Guarantee — no raw keys

The failure mode a tooltip most fears is rendering a raw `item.duality.foo` string because a key is
missing. `everyRenderedKeyResolves` simulates the exact key selection `appendHoverText` performs — for
every Aspect, in both deploy states, gated on implementation exactly as the source gates it — and asserts
each selected key exists and is non-blank. The pre-existing `AuthoredDescriptionReachabilityTest` regex
(`…\.(desc|lore|origin)$`) does not match the new `.tagline` / `.status.*` keys, and the shared
`.lore.locked` (double-dotted) is not treated as an authored-description orphan, so the new keys neither
trip nor evade that guard.

---

## 16. Tests — `TridentPresentationTest` (14)

Identity: every Aspect has a distinct non-placeholder name; the nine names are exactly the designed
roster (`displayNamesAreTheDesignedIdentities` pins the map); every Aspect has a tagline that starts
"Primordial Trident" and names its element; the nine taglines are distinct; every registry `displayKey`
resolves. Truthfulness: only implemented Aspects have a passive *and* own lore, the rest have neither;
Water's passive names Soaked; the shared platform keys all exist. Reachability: every rendered key
resolves for every Aspect in both states. Wiring (source-pinned): the tagline is emitted before the
`implemented()` gate (identity for all nine); the passive sits inside `implemented()` and the dev-state
inside `!implemented()`; the status line reads `isDeployed(stack)` with both cases wired; the name is
tinted via `TextColor.fromRgb(accentColor())`; and the two status strings differ, with "deployed"
conveying return.

---

## 17. Test Results

```
./gradlew compileJava           → BUILD SUCCESSFUL (clean; only pre-existing deprecation warnings)
./gradlew test (full suite)     → BUILD SUCCESSFUL — 1461 tests, 0 failures, 0 errors, 19 skipped
  TridentPresentationTest       → 14 tests, 0 failures
  TridentVfxProfileTest         → 12 tests, 0 failures (Phase 2.7)
  (all pre-existing trident + lang + reachability suites)  → pass, unregressed
```

---

## 18. Files Changed / Intentionally Untouched

**Changed (main):** `trident/PrimordialTridentItem.java` (`appendHoverText` rewritten to the §3 beat
structure; `getName` already tinted); `assets/duality/lang/en_us.json` (8 display renames + 9 taglines + 2
status keys).
**Added (test):** `test/.../trident/TridentPresentationTest.java`.
**Intentionally untouched:** all registered item IDs (`<element>_trident`); Water gameplay and the Soaked
mechanic; the Phase 2.65 deployment logic the status line reads; the Phase 2.7 VFX/SFX; **Warden Dragon
and every unrelated system.**

---

## 19. Verification Method, Known Limitations & Manual Live-Verification Checklist

**Method:** automated + source-contract, as §17. **Not performed:** live in-client run (interactive GPU
client + out-of-repo refmap init required; not driven in this pass to avoid overspending — no runtime
evidence is claimed). **Headless limits:** the tests prove every key resolves, the gating logic is
correct, and the copy is truthful, but cannot prove the tooltip *lays out legibly* on screen or that the
accent tint is *readable* against the tooltip background — those are inherently visual.

**Manual checklist (for a dev client):**
1. Hover `water_trident` — expect the accent-blue name "Tideborn Trident", the tagline, the Drowning Tide
   passive, the shared active, a gray "Head seated" status, and Water's lore. **No** "not yet awakened".
2. Hover `fire_trident` (or any of the other seven) — expect the accent-tinted designed name, its element
   tagline, the shared active, the status line, the dark-gray "This aspect has not yet awakened.", and the
   shared locked lore. **No** passive line.
3. Throw a `water_trident` and hover the shaft still in hand while the head is out — expect the status line
   to read gold "Head loosed · returning to your hand." Confirm it flips back to "Head seated" after the
   head returns.
4. Confirm no tooltip line ever renders a raw `item.duality.…` translation key for any Aspect.
5. Confirm each Aspect's name colour matches its Phase 2.7 particle colour (one canonical accent).
