# Progression, Alignment UX, Weapon Forge & Living Codex — Consolidation Audit

Phase A of the consolidation brief. Every finding below was traced in source; the
implementation phases that follow act on it. Real numbers only.

## 1. Alignment UI (§1-2 of the brief)

**Finding: the display is not stale, duplicated or legacy — but it does render a pseudo-stat.**

- `AlignmentInventoryOverlay` (client/gui) reads `AlignmentManager.getStance(uuid)` and
  `AlignmentManager.get(uuid)` — the same client-mirrored state the tooltips and the
  equip gate use, synced by `SyncAlignmentPacket`. No fabrication, no second stance
  source, no duplicate row.
- The reported "Stance: Dark / Light inert / …" line is `gui.duality.alignment.inert`
  ("inert"), drawn by `row()` under the bar of any pole suppressed under the current
  stance (`Affinity.isSuppressedBy`). The dimming (grey colour) is by design and stays;
  the extra **"inert" label row** is a pseudo-stat presenting suppression as a stat the
  player could act on, and is what the brief bans.
- Root cause of the *reported* symptom: under a DARK stance the Light row renders its
  name, total, bar, and then a second caption line reading "inert" — a fifth line that
  reads like a ledger value. Fix: remove the label and the taller-row arithmetic;
  keep the grey treatment. The suppression fact remains communicated where it is
  actionable — per-item, in `ModTooltips` ("incompatible with your stance").
- **No toggle exists.** No CLIENT-type config is registered anywhere; `DualityConfig`
  is COMMON-type with static builder sections (balance/corruption/loot/rarity/renderer).
  The `renderer` section already holds display-only tunables (toast durations, particle
  toggles), so the inventory-overlay toggle goes there as
  `alignment_overlay_enabled` (default true — preserves current display), consumed
  client-side. Disabled = stop rendering only; no gameplay change.

## 2. Weapon Forge / Ascension (§3-8)

**Finding: the reusable framework and the progression path already exist — the brief's
"no meaningful way to progress" is stale. What is missing is communication and Codex
integration, not mechanics.**

- `LegendaryStage` is the reusable contract: stack NBT `DualityStage` (1-3) +
  `DualityBranch` (holy/unholy), absent tag = Stage 1 (save-compatible), `upgrade()`
  preserves durability/enchantments/name.
- `LegendaryUpgradeRecipe` (CustomRecipe, `duality:legendary_upgrade`, registered in
  `ModRecipeSerializers`) is the one bench for both weapons: 5 rungs
  (Eclipse 2× Stage-2 branch forks + Stage 3, Aethernox Stage 2 + Stage 3), exact-match
  cost in both directions, returns the player's own weapon.
- **Material obtainability — every rung's cost is reachable (traced):**
  - divine_core: craftable (sacred_alloy + blessed_essence + artifact_core; artifact_core
    itself craftable from light/dark pieces + radiant_crystal + greater_essence; light/dark
    pieces drop from 4 loot modifiers each; sacred_alloy/blessed_essence/radiant_crystal in
    MobRarityLoot RARE/EPIC pools).
  - corrupted_core: craftable (lunar_dust + corrupted_essence + artifact_core).
  - celestial_ingot: EPIC rarity-loot pool + repeat-boss reward (2/kill) + elite kill roll.
  - dragon_soul: Ender Dragon drop (BossManager). withered_heart: Wither drop.
  - void_shard, abyssal_forge_core, prismatic_gem: EPIC rarity-loot pool; prismatic_gem
    also craftable (diamond + artifact_core), also elite reward roll.
  - greater_essence: craftable (light_piece + dark_piece). aetheric_weave,
    chrono_fragment: RARE rarity-loot pool.
- **Stage design already satisfies "not damage inflation":** Stage 2 = branch mechanics
  (mark bias + blast-heal / life-drain; bow: charge-time and brand-target changes),
  Stage 3 = signature behaviour (Eclipse Absolute equilibrium burst 1.75×, 30→20s
  cooldown, 300→600-tick marks; bow: second discharge, equilibrium field). The bow does
  carry a linear `STAGE_DAMAGE_STEP` (+0.6/stage) — small and constant, not a multiplier;
  acceptable, but the Eclipse audit (§8, "too weak") is handled in Phase F against the
  weapon-balance benchmark suite, not by inflating stage multipliers.
- **Real gaps:** (a) nothing in-game tells the player what the next rung costs — the
  recipe is discoverable only by guessing a crafting grid; (b) no Codex WEAPONS section
  records the weapons or their forge stages; (c) tooltip already shows
  "Forge Stage %s/%s — %s", which is honest *because* the path exists.

## 3. Living Codex (§13-15)

**Finding: two parallel codex state systems exist — the level-scoped one drives the UI,
the player-scoped one is the API surface. The Mastery system must not add a third.**

- `CodexRegistry` — definitions (12 categories, `ensureDefaults()` auto-registers all
  artifact/relic profiles + bosses/locations/bestiary/chronicle).
- **Level-scoped:** `CodexMemoryData` (per-ServerLevel, saved with world), written by
  `LivingWorldGameplayHandler` (kill counts → `getStateFromKills`, structure discovery,
  item pickup) and synced to clients via `S2CSyncWorldMemoryPacket.ClientMemoryCache` —
  **this is what CodexScreen actually renders.**
- **Player-scoped:** `CodexManager`/`CodexAPI` (per-player NBT on persistent data,
  no-downgrade, fires `CodexEvents`), called only by `BossManager` (nearby players on
  boss kill) and `WorldEventManager`. Its auto-unlock event hooks are debug stubs.
  The screen never reads it.
- Consequence: a player's codex UI state is world-scoped, not player-scoped, and the
  CodexAPI events (the integration surface the brief wants Mastery to use) fire only
  from two places. Decision for Phases H-K: Mastery is **player-scoped, server-
  authoritative, persisted in player persistent NBT following the exact CodexManager
  pattern**, and its UI surfaces in the Codex screen via the existing sync packet — no
  third state store.
- `CodexCategory` has 12 defined categories; the screen shows 6 tabs. WEAPONS and
  MASTERY become new categories + tabs (2 new, tab count 6→8 fits the existing
  tab-width arithmetic at the 420-wide default).
- Notification infra is ready and throttled: `ModNetwork.sendNotification` →
  `S2CDiscoveryNotificationPacket` → `DiscoveryNotificationOverlay` (queue cap 2,
  800 ms server-side rate limit in `LivingWorldGameplayHandler.sendRateLimitedNotification`).

## 4. FTP Quest migration (§24)

**Finding: FTP Quest does not exist in this repository.** No source, no resource, no
dependency (`mods.toml` deps: forge/minecraft/curios/geckolib/patchouli). There is no
migration surface; the native Mastery system is the entire replacement. Nothing is
deleted — no parallel player-facing progression system remains after Mastery ships,
which is the §24 end-state ("one clear player-facing progression system": Codex +
Mastery, opened with K).

## 5. Equipment census (§9-12) — real counts

From `ArtifactEffectRegistry` (36 artifacts + 23 relic profiles; soul_gem verified
`AlignmentWeight.NONE`, deliberate):

| Tier | Artifacts L/D/B | Relics L/D/B |
|---|---|---|
| COMMON | 1/1/1 | 0/0/0 |
| UNCOMMON | 1/1/2 | 0/0/0 |
| RARE | 5/6/7 | 0/0/0 |
| EPIC | 2/4/5 | 1/3/7 |
| LEGENDARY | 0/0/0 | 3/3/1 |
| MYTHIC | 0/0/0 | 0/1/4 |

**Gap: relics begin at EPIC.** A new relic-slot player has nothing below the EPIC
band — the slot family has no ladder, and the RARE alignment gate (8 in a ledger) is
reachable only through artifacts. Phase G: COMMON relics 1/1/1 + UNCOMMON relics 1/1/1
(six items, two parity batches), plus one UNCOMMON light artifact and one UNCOMMON dark
artifact to straighten the artifact UNCOMMON line to 2/2/2. No LEGENDARY/MYTHIC filler.
New-item checklist (from the starter-artifact precedent): ModItems registration,
profile in ArtifactEffectRegistry, lang entries, item model JSON, crafting recipe,
Curios tag (duality_relic/duality_artifact), creative tab, CodexRegistry auto-pickup
(already automatic via registry loop).

## 6. Keybinds (§25)

`ModKeybinds`: OPEN_CODEX = K (opens CodexScreen), V = weapon state switch, R =
Equinox Slash; E is vanilla inventory, untouched by this mod. No conflicts. Preserved
by not touching `KeybindHandler`.

## 7. Git / workspace state (§40)

Branch `checkpoint/elemental-monster-phase`, HEAD `544d89a`. Working tree is clean
except `logs/` (untracked/modified run logs — excluded from all diffs; `logs/` handling
matches the previous brief's convention of never staging them). No unrelated user work
at risk.

## Phase plan derived from the audit

- **C** — remove the inert pseudo-stat label from `AlignmentInventoryOverlay`
  (keep dimming, fix row-height arithmetic); add `alignment_overlay_enabled`
  (renderer section, default true) and gate rendering on it.
- **D** — forge requirements surfaced in-game: tooltip lines naming each next-rung
  cost on the two legendary weapons, driven from `LegendaryUpgradeRecipe`'s own step
  table (single source of truth — no hardcoded duplicate).
- **E/F** — Codex WEAPONS section + weapon entries with stage-aware progression;
  Eclipse balance pass against the weapon benchmark suite (numbers only from tests).
- **G** — six low-tier relics (2 parity batches) + two UNCOMMON artifacts (1/1).
- **H-K** — MASTERY category + player-scoped, server-authoritative Mastery manager
  (CodexManager pattern), event-driven unlocks, throttled toasts, titles/lore rewards,
  Codex screen tab; FTP migration note (nothing to migrate).
- **L-M** — tests for every contract above; full `./gradlew test --rerun-tasks`;
  docs; final report with real counts.

## Phase outcome — what shipped

### C — Alignment UI
Removed the "inert" caption row (a pseudo-stat under suppressed poles); kept
`isSuppressedBy(stance)` dimming. Added `alignment_overlay_enabled` (renderer
section, default true, null-safe) — gates rendering only; the ledgers, stance and
equip gate remain server-authoritative. 13 tests in
`AlignmentInventoryOverlayTest`.

### D — Forge disclosure
`LegendaryUpgradeRecipe.nextRungs` is the public rung surface reading the same
`steps()` table the bench matches against — one source of truth. `ForgeTooltip`
renders the next rung's stage/branch and cost on both weapons (5 lang keys, no
hardcoded strings). 5 tests in `ForgeStepDisclosureTest`.

### E/F — Codex WEAPONS + balance
`CodexCategory.WEAPONS` + both legendaries registered; pickup handlers complete
the entries (already wired). Eclipse balance verified by
`EclipseBladeDamageBenchmarkTest` (10/10): 9.0 per hit, 16.2 melee DPS, 1.27×
netherite — no change warranted.

### G — Low-tier relics + artifact parity
Six relics, three to a side at COMMON/UNCOMMON — kindled_wick / morning_censer
(Light), umbra_mote / dirge_bell (Dark), level_stone / wayfarers_knot (Balance) —
following the starter-artifact discipline: COMMONs are one small damage line
(0.03), UNCOMMONs add exactly one name-answering gated mechanic (0.06 + mechanic),
all strictly under the EPIC tier's 0.10-0.12. Two UNCOMMON artifacts
(sunbead_rosary Light / sextons_file Dark) close the artifact UNCOMMON row at
2/2/2 (counted by alignment weight, which is what builds score). 8 tests in
`LowTierRelicLadderTest`; census now COMMON 1/1/1 artifacts + 1/1/1 relics,
UNCOMMON 2/2/2 artifacts + 1/1/1 relics.

### H-K — Mastery
`com.ember.duality.mastery` package: `MasteryCatalog` (8 curated entries, three
lines — weapon masters, scholars, pole commitments), `MasteryManager`
(player-scoped server-authoritative state in `DualityMastery` NBT; the CodexManager
lifecycle verbatim: logout save, login load, clone copy, server-stop clear; one
idempotent `earn` transition that fires `MasteryEvents.Earned`, unlocks the entry's
Codex discoveries and sends one throttled toast), `MasteryTracker` (evaluation on
ItemPickup and LivingDeath only — no tick handler; weapon stage read through
`LegendaryStage.of`, alignment through the authoritative
`AlignmentManager.get`). Rewards are title + lore + Codex discovery, never power.
Codex screen gained the MASTERY tab (8 categories) with a challenge-card renderer
(requirement/reward, no stat rows). FTP migration: nothing to migrate — the
audit's §4 finding stands. 8 tests in `MasterySystemTest`.

### L-M — Verification
Full `./gradlew test --rerun-tasks` with real counts in the final report.
