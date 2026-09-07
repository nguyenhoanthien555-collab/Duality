# Task List: Mob Skill Lockout, Alignment Model, Death Protection, Alignment UI

Plan: [`tasks/plan.md`](plan.md). Branch: `checkpoint/elemental-monster-phase`.
**No product code may be written until this list is approved.**

Commands used throughout:
- Build: `./gradlew build`
- Full suite: `./gradlew test`
- Focused: `./gradlew test --tests "com.ember.duality.alignment.*"`

---

## Phase 1 — Independent hardening

## Task 1: Hostile mob elemental skill lockout

**Description:** Close the single door that lets hostile mobs cast player-style Elemental Skills, at the
predicate that *reads* the persisted spellcaster flag rather than at the spawn site that grants it, so
mobs already saved in existing worlds stop casting immediately. Remove the now-dead per-tick cast attempt
so the guard is not tripped three times a second per elite mob.

**Acceptance criteria:**
- [ ] `ElementSkillUser.isMonsterSkillUser(...)` returns `false` for every input, including an EPIC or
      LEGENDARY mob whose capability flag is set and with `enable_elemental_monsters` true.
- [ ] `ElementSkillUser.isSkillUser(...)` is unchanged: a `Player` still passes, so **players keep every
      elemental skill**.
- [ ] The per-tick `ElementalMonsterSpellcaster.tryCast(mob)` call in `ElementalMonsterEvents.onLivingTick`
      (currently lines 182-185) is removed; the surrounding element tick, `ElementSyncManager.markMonsterDirty`
      and cooldown logic are untouched.
- [ ] `hasSpellcastingRarity`, `SPELLCASTING_TIERS`, `ElementalMonsterCapability.TAG_SPELLCASTER` and its
      NBT round-trip are all left intact — no save is invalidated.
- [ ] `CastRejection` keeps exactly 10 constants.
- [ ] Non-hostile entities, `EnderDragon` and `WitherBoss` remain excluded by `isEligible` as before;
      element assignment, auras, distance scaling and `MobRarityLoot` are untouched.

**Verification:**
- [ ] New `MonsterSkillLockoutTest` passes: predicate false for flagged/EPIC/LEGENDARY mobs; `validate`
      returns `NO_SPELLCASTING_PERMISSION`; `CastRejection.values().length == 10`.
- [ ] `./gradlew test` fully green — expected, since grep confirms **no** existing test references either
      predicate.
- [ ] Re-run the two greps this task rests on: `isMonsterSkillUser` has exactly 2 references, `tryCast`
      exactly 1 caller. If either count differs, stop and re-audit.
- [ ] `./gradlew build` succeeds.
- [ ] In game: spawn an EPIC elemental mob; it melees, still applies its elemental affliction on hit, still
      shows its elite indicator, and never casts. `[ElementSkillGuard]` does not appear in the log over
      several minutes with elites nearby.

**Dependencies:** None.

**Files likely touched:**
- `src/main/java/com/ember/duality/element/skill/ElementSkillUser.java`
- `src/main/java/com/ember/duality/element/monster/ElementalMonsterEvents.java`
- `src/test/java/com/ember/duality/element/monster/MonsterSkillLockoutTest.java` (new)

**Estimated scope:** Small (3 files).

---

## Task 2: Relics and Artifacts survive death, stay removable

**Description:** Override `ICurio.getDropRule` on the two classes every Relic and Artifact is registered
through so those items are kept on death regardless of the `keepInventory` gamerule, and deliberately do
**not** override `canUnequip`, so manual removal stays a normal inventory action. This is the whole change:
no `PlayerDropsEvent`, no `LivingDropsEvent` filtering, no keepInventory manipulation, no config edit.

**Acceptance criteria:**
- [ ] `ArtifactItem.getDropRule(...)` returns `DropRule.ALWAYS_KEEP`, covering all **37** `ArtifactItem::new`
      registrations in `ModItems`.
- [ ] `RelicItem.getDropRule(...)` returns `DropRule.ALWAYS_KEEP`, covering all **23** `RelicItem::new`
      registrations.
- [ ] Neither class declares `canUnequip`. This is the requirement the brief calls out explicitly; the
      `TheCallOfGodItem` precedent is followed only half way, on purpose.
- [ ] Return value does not depend on `DamageSource`, `lootingLevel` or `recentlyHit`, so command deaths,
      void, lava, dimension deaths and PvP all behave identically.
- [ ] `curios-server.toml` is not modified; `keepCurios = "DEFAULT"` stays as it is.
- [ ] No other curio type changes: element charms, books, necklaces, rings and generic charms still drop.

**Verification:**
- [ ] New `CurioDeathRetentionTest` passes: both `getDropRule` returns are `ALWAYS_KEEP`; both classes fail
      `getDeclaredMethod("canUnequip", ...)` with `NoSuchMethodException`; `TheCallOfGodItem` still declares
      both.
- [ ] `./gradlew test` fully green; `./gradlew build` succeeds.
- [ ] In game with `keepInventory` **off**: die by mob, by `/kill`, by void, by lava, and once in the Nether.
      After each respawn the Relics and Artifacts are still in their Curios slots, and the rest of the
      inventory dropped normally.
- [ ] In game: after a respawn, open the Curios UI and take a Relic out by hand — it comes out normally.
- [ ] In game with `keepInventory` **on**: no behaviour change.
- [ ] Dedicated server: repeat one death case, then disconnect and reconnect — the retained items are still
      equipped.

**Dependencies:** None. Can run in parallel with Tasks 1 and 3.

**Files likely touched:**
- `src/main/java/com/ember/duality/item/ArtifactItem.java`
- `src/main/java/com/ember/duality/item/RelicItem.java`
- `src/test/java/com/ember/duality/item/CurioDeathRetentionTest.java` (new)

**Estimated scope:** Small (3 files).

---

## Checkpoint 1: Independent hardening

- [ ] `./gradlew test` fully green — no existing test modified in Phase 1.
- [ ] `./gradlew build` clean.
- [ ] In game: elites no longer cast; Relics and Artifacts survive death and can still be removed by hand.
- [ ] `git diff --stat` touches only the six files listed in Tasks 1 and 2. **No file under `alignment/` has
      been modified.**
- [ ] Review with the owner before starting Phase 2 — Phase 2 changes gameplay, Phase 1 does not.

---

## Phase 2 — Alignment engine

## Task 3: Single-ledger weights — close the reported exploit

**Description:** Add `AlignmentWeight.ledger()`, which confines an item's contribution to the one ledger its
own affinity names, and read it in `AlignmentManager.tally()`. This is root-cause defect (a): today
`balanced(side, balance)` returns `(side, side, balance)`, so every Balanced item pays into the Light *and*
Dark ladders and two Balanced EPICs hand a Balance-stance player 8 Dark score for free. After this task the
reported bug is closed and Balanced items still behave exactly as they do today in every other respect.
**No content file is edited** — all sixty authored weight literals stay as written (AD3).

**Acceptance criteria:**
- [ ] `ledger()` maps: `light(8)` → (8,0,0); `dark(12)` → (0,12,0); `balanced(4,8)` → (0,0,8);
      `of(4,0,8)` (`warrior_oath`) → (0,0,8); `of(0,6,6)` (`void_crystal`) → (0,0,6); `NONE` → `NONE`.
- [ ] `tally()` sums `ledger()` components; the item-count bucketing via `countsToward`/`affinity()` is
      unchanged, so `getItemCounts` — which feeds corruption cleansing, ally healing and Sacred Ground
      scaling — returns exactly what it does today.
- [ ] `AlignmentWeight.balanced(int, int)` keeps its signature and its callers.
- [ ] `ArtifactEffectRegistry` and every relic profile are untouched.
- [ ] The §C4 Example 1 step 3 case now **refuses**: two Balanced EPICs, then a RARE Dark item →
      "Requires at least 8 Dark Alignment (Rare)."

**Verification:**
- [ ] **First, before editing:** enumerate every consumer of `getLightScore` / `getDarkScore` /
      `getBalanceScore` / `getEffectiveDiff` and record them in the commit message (R7). Known:
      `validateEquipment`, `ModTooltips`, `SyncAlignmentPacket`, `DebugCommands`.
- [ ] New `AlignmentLedgerTest` passes: the `ledger()` table above; every Balanced profile in the real
      registry yields `light == 0 && dark == 0` from `tally`; additivity and order-independence; duplicate
      ids collapse.
- [ ] `AlignmentGatingAndSyncTest.testSelfBootstrappingPrevention` and `testRarityThresholdLadder` still pass.
- [ ] `./gradlew test` green; `./gradlew build` clean.

**Dependencies:** None (parallel-safe with Tasks 1 and 2).

**Files likely touched:**
- `src/main/java/com/ember/duality/alignment/AlignmentWeight.java`
- `src/main/java/com/ember/duality/alignment/AlignmentManager.java` (`tally` only)
- `src/test/java/com/ember/duality/alignment/AlignmentLedgerTest.java` (new)

**Estimated scope:** Small (3 files).

---

## Task 4: `AlignmentStance`, one-rule gate, Balanced items stay active

**Description:** The behavioural core. Add a four-valued `AlignmentStance` (LIGHT / DARK / BALANCE /
CONTESTED) derived from the two pole ledgers of the **worn** set, make activity a function of the stance,
stop suppressing Balanced items entirely, and collapse the equip gate and the runtime activity rule into a
single predicate. This fixes defect (b) — the gate never checked which side you were on — and defect (c) —
Balanced items went inert under a pole, which made the brief's `BALANCED + DARK` build impossible.
`Dominance` keeps its three constants and is derived via `toDominance()`, so no downstream consumer changes
(AD2).

**Acceptance criteria:**
- [ ] `AlignmentStance.of(light, dark)`: `L > D` → LIGHT; `D > L` → DARK; `L == D == 0` → BALANCE;
      `L == D > 0` → CONTESTED. `toDominance()` maps LIGHT/DARK straight through and **both** BALANCE and
      CONTESTED → `Dominance.BALANCED`.
- [ ] The stance is computed from the **worn-set** ledgers and cached; the ledger scores are still computed
      from the **active** set, so an inert item contributes nothing (§C3).
- [ ] `Affinity.isActiveUnder(stance)`: LIGHT active under {LIGHT, BALANCE}; DARK active under {DARK, BALANCE};
      BALANCED and NEUTRAL **always** active; under CONTESTED both poles inert.
- [ ] `isBlockedBy` is `!isActiveUnder(...)` — one rule, asked once (Invariant 1). `isSuppressedBy(Dominance)`
      is retained as a delegate so `ModTooltips` and the existing tests keep their call shape.
- [ ] `suppress(...)` takes the stance, not the `Dominance` — otherwise CONTESTED collapses to BALANCED and
      both poles would wrongly go active.
- [ ] `Dominance` still has exactly three constants in the same order; `DualityStateResolver`,
      `ElementMatchupCalculator`, `AethernoxBowItem` and `DebugCommands` are **not** edited.
- [ ] An equipped item is never moved, dropped, ejected or cleared from its slot, and no alignment code writes
      to a Curios handler.

**Verification:**
- [ ] `AlignmentActivationTest.activationReachesAFixedPointInOnePass` (216 loadouts) passes **unchanged** —
      the C3 table predicts this; if it fails, the stance is being recomputed from the active set.
- [ ] `suppressionOnlyEverRemoves`, `nothingEjectsDropsOrMovesAnEquippedItem`,
      `noAlignmentCodeWritesToACuriosSlot`, `deactivationIsImmediateNotPolled`, `compatibleItemIsActive`,
      `opposingSidesAreSuppressed`, `neutralAndUnmanagedItemsAreNeverSuppressed`,
      `suppressionDoesNotChangeWhatCanBeEquipped` all pass unchanged.
- [ ] Exactly these are updated, each rewritten from §C4 and not from observed output (R11):
      `incompatibleItemHasZeroGameplayEffect`, `balancedItemIsSuppressedOffBalanceInBothDirections`,
      `switchingBackRestoresTheEffect`, `suppressedItemsContributeNothingToTheScores`, and **2 of 12**
      assertions in `tooltipWarnsExactlyWhenSuppressed`. Each keeps a comment saying why the behaviour is
      what it is.
- [ ] `AlignmentLedgerTest` gains: the stance table with boundaries (1,0)/(0,1)/(0,0)/(1,1)/(8,8)/(9,8);
      pure Light, pure Dark, pure Balance; `BALANCE + DARK` and `BALANCE + LIGHT` with the Balanced items
      **active**; `LIGHT + DARK` refused at COMMON, RARE and EPIC with the thematic message; two interleaved
      UUIDs not interfering; `activeEquipment(unknownUuid, fallback)` still failing **open**.
- [ ] `./gradlew test` green; `./gradlew build` clean.
- [ ] In game: build `BALANCE + DARK` per §C4 Example 1 and confirm the Balanced artifacts' attributes and
      triggers are live while the stance is DARK.

**Dependencies:** Task 3.

**Files likely touched:**
- `src/main/java/com/ember/duality/alignment/AlignmentStance.java` (new)
- `src/main/java/com/ember/duality/alignment/Affinity.java`
- `src/main/java/com/ember/duality/alignment/AlignmentManager.java`
- `src/test/java/com/ember/duality/alignment/AlignmentActivationTest.java`
- `src/test/java/com/ember/duality/alignment/AlignmentLedgerTest.java`

**Estimated scope:** Medium (5 files).

---

## Task 5: Balanced rarity ladder + path/stance coherence

**Description:** Two small consistency fixes that finish the model. First, gate Balanced items on
`B ≥ required(rarity)` like the two poles, replacing today's conditional
`effectiveDiff > 15 && balanceScore < required / 2` branch — the authored Balance line already climbs
3 → 5 → 8, so this makes it a real ladder with no content edits. Second, derive `currentPath` from the stance
instead of `AlignmentType.fromScores`' `diff <= 15` rule, so the path the player is shown can no longer
disagree with the stance that governs the gate.

**Blocked on OQ2 and R12:** the authored comment at `ArtifactEffectRegistry:456-460` documents the current
leniency as deliberate. Confirm the design call with the owner before implementing the first half. The
fallback (keep the lenient branch) is one `if` and changes nothing else.

**Acceptance criteria:**
- [ ] A Balanced item is permitted iff `data.getBalanceScore() >= required(rarity)`, with the same
      0/0/8/16/24/32 ladder as the poles, and a rejection message naming the number needed.
- [ ] The authored Balance ladder bootstraps without help: `twin_coin` (COMMON, req 0) → `equinox_compass`
      (UNCOMMON, req 0) → B = 8 → `concord_seal` (RARE) permitted.
- [ ] `currentPath` is derived from the stance. `AlignmentType` keeps its three constants.
- [ ] `AlignmentEvents.AlignmentChanged` still fires only in combat and only on a genuine change.
- [ ] New and changed player-facing strings live in `en_us.json`, not in Java literals.

**Verification:**
- [ ] **First, before editing:** enumerate every `AlignmentEvents.AlignmentChanged` subscriber (R9). If any
      depends on the old `diff <= 15` semantics, keep `fromScores` as-is and carry the stance as a separate
      field instead.
- [ ] `AlignmentLedgerTest` gains: threshold boundaries per path — refused at `required − 1` and permitted at
      exactly `required`, for 7/8, 15/16, 23/24, 31/32, plus COMMON and UNCOMMON at 0 — and the three authored
      ladders climbing with real registry ids (`ashen_cinder`+`grave_token`→`gravewake_censer`;
      `dawn_ember`+`pilgrims_charm`→`reliquary_candle`; `twin_coin`+`equinox_compass`→`concord_seal`).
- [ ] The five §C4 worked examples each pass as an executable test, including Example 5's table.
- [ ] `AlignmentGatingAndSyncTest.testDominanceRejection` and `testSelfBootstrappingPrevention` still pass.
- [ ] `./gradlew test` green; `./gradlew build` clean.

**Dependencies:** Task 4. Owner decision on OQ2.

**Files likely touched:**
- `src/main/java/com/ember/duality/alignment/AlignmentManager.java` (`validateEquipment`)
- `src/main/java/com/ember/duality/alignment/PlayerAlignmentData.java`
- `src/main/resources/assets/duality/lang/en_us.json`
- `src/test/java/com/ember/duality/alignment/AlignmentLedgerTest.java`

**Estimated scope:** Small (4 files).

---

## Task 6: Three-way exclusion theorem + startup ledger audit

**Description:** Turn requirement §3 into a machine-checked theorem, and extend the existing startup audit so
a future content edit that reintroduces a cross-paying weight is reported at load rather than discovered as a
balance bug. `AlignmentAudit` already exists for exactly this shape of check and already logs at WARN without
throwing.

**Acceptance criteria:**
- [ ] `ThreeWayExclusionTest` builds every loadout of up to four items drawn from {Light, Light2, Dark, Dark2,
      Balanced, Balanced2, neutral, unmanaged} and asserts that `resolveActive` never simultaneously contains
      an active Light item, an active Dark item and an active Balanced item.
- [ ] The same sweep asserts no loadout reachable through legal equips produces CONTESTED (R10); CONTESTED
      remains handled as a visible, self-healing safety net for `/give`, creative and pre-update saves.
- [ ] `AlignmentAudit` reports any registered profile whose raw weight differs from its `ledger()` — i.e. any
      weight that would pay into a ledger its affinity does not name. Report, never throw, matching the
      existing `Drift`/`runAndLog` style.
- [ ] The audit's existing declared-token-versus-derived-affinity drift report still works.

**Verification:**
- [ ] `./gradlew test --tests "com.ember.duality.alignment.*"` green.
- [ ] The audit's WARN output is inspected once against the real registry, and every entry it lists is a known
      case (`balanced(...)` items, `warrior_oath`, `void_crystal`) — no surprises.
- [ ] `./gradlew build` clean.

**Dependencies:** Task 5.

**Files likely touched:**
- `src/main/java/com/ember/duality/alignment/AlignmentAudit.java`
- `src/test/java/com/ember/duality/alignment/ThreeWayExclusionTest.java` (new)

**Estimated scope:** Small (2 files).

---

## Checkpoint 2: Alignment engine

- [ ] All five §C4 worked examples reproduce exactly, in tests and once by hand in game.
- [ ] The reported bug is closed: two Balanced EPICs no longer unlock a RARE Dark item.
- [ ] `BALANCE + DARK` and `BALANCE + LIGHT` both work with every item active.
- [ ] The three-way build is unreachable through legal equips, and merely inert when forced.
- [ ] The four "never move the item" tests are still green and have not been weakened.
- [ ] `./gradlew test` fully green; `./gradlew build` clean.
- [ ] `git diff --stat` shows no file under `artifact/`, `armor/`, `resonance/` or `equipment/` modified.
- [ ] Review with the owner before Phase 3.

---

## Phase 3 — Sync and explanation

## Task 7: Stance on the wire

**Description:** Carry the four-valued stance to the client so both surfaces can distinguish BALANCE from
CONTESTED. Everything else the UI needs — all three ledgers, `strain`, all three item counts, `Dominance`,
`AlignmentType` — is already on `SyncAlignmentPacket`, so this is one byte and one mirror call.

**Acceptance criteria:**
- [ ] `SyncAlignmentPacket` encodes and decodes the stance; `Dominance` keeps its position and ordinals.
- [ ] `ClientPacketHandler.handleSyncAlignment` mirrors it via a new `AlignmentManager.setClientStance`, next
      to the existing `setClientDominance`, into the same static maps the server uses.
- [ ] `AlignmentManager.getStance(pid)` defaults to `BALANCE` for an unknown player, matching
      `getDominance`'s fail-safe default.
- [ ] The packet is still `PacketDistributor.PLAYER`, so no player receives another's figures.

**Verification:**
- [ ] `AlignmentGatingAndSyncTest.testSyncAlignmentPacketCodec` extended with the new field and passing —
      the only mechanical test edit in this phase.
- [ ] `./gradlew test` green; `./gradlew build` clean.
- [ ] Dedicated server with two players on opposing builds: each client's `AlignmentManager` reads its own
      stance and ledgers.

**Dependencies:** Task 4.

**Files likely touched:**
- `src/main/java/com/ember/duality/network/SyncAlignmentPacket.java`
- `src/main/java/com/ember/duality/client/ClientPacketHandler.java`
- `src/main/java/com/ember/duality/alignment/AlignmentManager.java` (client-side setter/getter)
- `src/test/java/com/ember/duality/AlignmentGatingAndSyncTest.java`

**Estimated scope:** Small (4 files).

---

## Task 8: Tooltip states the ledger, the shortfall and the stance

**Description:** `appendAlignmentAdvice` already renders `── Your Alignment ──`, `Dominance:`, `Eff. Diff:`
and a ✓/✗ line. Extend it to name the stance and, on refusal, the specific ledger and shortfall — "Dark 3 / 8"
rather than a bare sentence — so the reason for every accept and refusal is legible from the item itself.
This is the cheapest possible fix for "the alignment system is confusing" and it lands before the UI work.

**Acceptance criteria:**
- [ ] The stance is shown by name, including CONTESTED with its explanation.
- [ ] On refusal the tooltip names which of the two tests failed — compatibility (inert under this stance) or
      investment (ledger below the rung) — and for the latter shows `current / required`.
- [ ] The colour vocabulary matches `13_UI_UX.md`: Gold = Light, Purple = Dark, White/Gold = Balance, and every
      line carries text so nothing depends on colour alone.
- [ ] All strings are `en_us.json` keys, in the existing `tooltip.duality.alignment.*` namespace.
- [ ] The existing `tooltip.duality.alignment.incompatible` line still renders on the same condition.

**Verification:**
- [ ] `AlignmentActivationTest.theWarningTextIsLocalised` passes — keep the `isSuppressedBy(dom)` call shape,
      or update that test in this same commit.
- [ ] `./gradlew test` green; `./gradlew build` clean.
- [ ] In game, hover each of: a wearable pole item; an inert pole item; a Balanced item below its rung; a
      Balanced item above its rung; a NEUTRAL item (no alignment block at all). Each tooltip states the reason
      in one line without arithmetic.

**Dependencies:** Task 7.

**Files likely touched:**
- `src/main/java/com/ember/duality/client/tooltip/ModTooltips.java`
- `src/main/resources/assets/duality/lang/en_us.json`

**Estimated scope:** Small (2 files).

---

## Checkpoint 3: Sync and explanation

- [ ] A player can read the reason for every accept and every refusal from the tooltip alone, with no
      external documentation and no mental arithmetic.
- [ ] `./gradlew test` fully green; `./gradlew build` clean.
- [ ] Two-player dedicated-server check passes.

---

## Phase 4 — UI

## Task 9: Alignment bar below the inventory

**Description:** One new client-only `ScreenEvent.Render.Post` subscriber, filtered to `InventoryScreen`, that
draws the three-ledger block designed in §F6 in the margin below the vanilla panel. A screen overlay, not a
menu: the mod has no `AbstractContainerMenu` or `MenuType`, and adding one to draw a read-only bar would be the
unnecessary abstraction the brief forbids (AD5). All 14 existing overlays use `RenderGuiOverlayEvent`, which
does not fire while a container screen is open — hence a new subscriber rather than an extension of one.

**Acceptance criteria:**
- [ ] `@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)` on the FORGE bus;
      `ScreenEvent.Render.Post`; returns immediately unless `event.getScreen() instanceof InventoryScreen`.
- [ ] Reads only client-mirrored state (`AlignmentManager.getStance`, `PlayerAlignmentData`); **no new packet**.
- [ ] Three ledger rows — Light, Dark, Balance — each with a bar scaled to 32, rung ticks at 8/16/24, the
      current value, and the highest rung cleared; plus a stance line and a `strain` figure.
- [ ] The inert pole is dimmed and labelled `inert` rather than hidden. CONTESTED dims both poles and shows its
      explanation line.
- [ ] Positioned from `getGuiLeft()` / `getGuiTop()` / `getXSize()` / `getYSize()`, so it follows the panel when
      the recipe book shifts it.
- [ ] Clamp, then flip above the panel, then draw nothing — never clip and never overlap the panel.
- [ ] Fill widths interpolate (`LERP_SPEED_IDLE = 0.12f`); nothing snaps.
- [ ] Renders in the `BalanceGaugeHudOverlay` idiom: `RenderSystem.enableBlend()` / `defaultBlendFunc()` /
      `disableDepthTest()` → `GuiGraphics.fill` + `drawString` → `enableDepthTest()` / `disableBlend()`.
- [ ] Draws nothing on the HUD, never during combat, never over the hotbar or crosshair. Intercepts no clicks
      and shifts no vanilla slot.
- [ ] Renders "—" rather than "0" when no packet has arrived yet (R15).
- [ ] Excluded from the creative inventory by the `instanceof InventoryScreen` filter — documented, not
      accidental (OQ5).
- [ ] All labels come from `en_us.json`.

**Verification:**
- [ ] `./gradlew build` clean. (This task is client-render code; its acceptance is in-game, not unit-tested.)
- [ ] `./gradlew test` still green — no server-side file is touched.
- [ ] In game: values match `/duality`'s alignment readout for the same loadout.
- [ ] Equip and unequip a Relic **with the inventory open** — the bar changes within a tick, not after 40.
- [ ] Die and respawn, then open the inventory — correct on the first frame.
- [ ] GUI scale 1, 2, 3, 4 and Auto; recipe book open and closed; window resized small.
- [ ] Two players on a dedicated server each see only their own figures.
- [ ] Answer all five brief questions from the block alone: how much Dark do I have; why can I equip this Dark
      item; why can't I equip this Light item; what is my balance; how is this Balanced Artifact affecting me.
- [ ] Screenshot with colour removed (greyscale) is still fully readable (`13_UI_UX.md`).

**Dependencies:** Task 7.

**Files likely touched:**
- `src/main/java/com/ember/duality/client/gui/AlignmentInventoryOverlay.java` (new)
- `src/main/resources/assets/duality/lang/en_us.json`

**Estimated scope:** Small (2 files).

---

## Checkpoint 4 / Complete

- [ ] Every acceptance criterion in Tasks 1-9 met.
- [ ] `./gradlew test` fully green; `./gradlew build` clean.
- [ ] The five §C4 worked examples verified in game, not only in tests.
- [ ] Hostile mobs never cast; players cast normally; elites still feel like elites.
- [ ] Relics and Artifacts survive every death case and can still be removed by hand.
- [ ] All five brief questions answerable at a glance from the inventory screen.
- [ ] Nothing in `D3 — Files that must NOT be modified` was modified.
- [x] OQ1-OQ5 resolved and recorded in `tasks/plan.md`; the dead `AlignmentRequirement` system is
      deleted (OQ3) — the runtime `AlignmentManager` gate is the single source of truth.
- [ ] Changelog written, including G2 (items unlocked under the old inflated scores) and G5 (`keepCurios` is
      now overridden for these two item classes).
- [ ] Ready for review.

---


---

## Phase 5 — Loot, spawn rate and the acquisition economy

Follows items 5-8 of the continuation brief: full loot trace with measured effective probabilities,
the "RARE + EXCITING, not PRACTICALLY UNOBTAINABLE" balance philosophy, Warden Depths loot identity,
and the spawn-rate reduction with its loot interaction recalculated. All rates below are measured
from the shipped files and a 2000-seed layout sweep of the real planner — not estimated.

## Task 10: Call of God — fix the two real defects, keep the authored rule

**Done.** The one-per-world gate is authored design (stated in both the provider javadoc and the
guide entry), so it stays. What was fixed:

- [x] `CallOfGodSavedData.save()` wrote `tag.putBoolean("generated", true)` unconditionally, so any
      save of a not-yet-marked instance locked the relic out of the world on disk. Now writes the field.
- [x] The grant and the mark are now in the same branch: `markGenerated()` then
      `generatedLoot.add(...)` inside the `serverLevel != null` block, with the non-relic path adding
      directly. Previously a null-level path could grant without marking.

**Verification:** `WardenDepthsLootEconomyTest` (3 of its 11 tests pin exactly this pair).

## Task 11: Warden Depths spawn rate — the placement system understood, then changed

**Done.** The audit established that the structure set's `spacing: 8 / separation: 7` is the **shard
grid** — a technical necessity forced by vanilla's hard-coded `REFERENCE_RADIUS = 8`, pinned by
`WardenDepthsShardingTest` — and that real dungeon rarity lives in `WardenDepthsSiting`'s
`DUNGEON_SPACING`/`DUNGEON_SEPARATION` (reproducing the retired vanilla placement, salt included).

- [x] `DUNGEON_SPACING` 80 → 128; `DUNGEON_SEPARATION` 30 → 48 (scaled to keep the within-cell spread
      at 50 chunks). One dungeon per 16,384 chunks — woodland-mansion frequency was 80; 128 is rarer
      than a mansion by 2.56x. ~24 dungeons per 10,000×10,000 explored area (was ~61).
- [x] Salt (1042318) unchanged, so grid geometry is preserved.
- [x] The JSON structure set is untouched — editing it would have broken sharding, not reduced
      frequency, which is precisely the trap the brief warned about.
- [x] Loot interaction recalculated (see Task 12's numbers): per-dungeon rates are unchanged, so the
      per-dungeon → per-area acquisition rate scales exactly with the 2.56x reduction. No table was
      touched to compensate for the rarity increase — the dungeon's per-clear payout was measured as
      already generous (19 reward chests).

**Verification:** `WardenDepthsLootEconomyTest` pins the 128/48 pair, that the structure set still
spreads on the shard grid, and the salt/reach consistency; `WardenDepthsShardingTest` (11 tests) and
every other worldgen suite re-ran green.

## Task 12: Light/Dark Piece — the one PRACTICALLY UNOBTAINABLE item, given a second road

**Done.** Measured problem: 32 recipes spend Light/Dark Pieces (44 and 43 total respectively); a
single polarity armour set costs 16; the *only* sources were the four vanilla-chest rolls at
12-15%/qualifying-chest — ~107-133 qualifying chests, i.e. ~18 ancient cities, for one armour set.
No craft, no mob drop, no mod-structure source existed.

- [x] Both pieces added to the **first, always-rolled pool** of the three combat-tier Warden Depths
      tables: `common` w8/97 (~8.25%), `deep` w6/67 (~8.96%), `rare` w6/54 (~11.1%, 1-2 count).
      Measured against the 2000-seed census (5.86 COMMON / 5.59 DEEP / 7.55 RARE reward chests per
      dungeon): **~5.75 of each polarity per full clear** → an armour set is ~2.8 clears instead of
      ~18 ancient cities.
- [x] The vanilla-chest rates are **unchanged** (0.12/0.15/0.12/0.15 both polarities) — this is a
      second road, not a rebalance of the first.
- [x] Both piece items now `stacksTo(16)` — bulk crafting currency with a one-item stack limit was
      pure inventory friction. The glint and fire-resistance stay.
- [x] The boss chest is untouched: it keeps paying apex items (Warden Heart, the three EPIC artifacts,
      Void Crystal/Celestial Core/Origin Fragment) and no bulk currency — Warden Depths loot identity
      (item 7) is preserved, not diluted.
- [x] Guide updated: `crafting_materials.json` (stack size, the Depths route, the ~6-per-clear figure)
      and `structures_and_loot.json` (spawn frequency described honestly for the first time; the
      piece entries in the three tier pages).

**Verification:** `WardenDepthsLootEconomyTest` — the piece route's presence, pool level, measured
contribution bounds (4-8 per clear), the untouched vanilla rates, and the boss chest's identity.

## Checkpoint 5 — Loot & worldgen

- [x] `./gradlew test --rerun-tasks` → **163 suites / 1244 tests / 0 failed / 0 errors / 19 skipped.**
- [x] No Warden Depths table or vanilla loot modifier lost an entry; additions only, plus the two
      piece stack-limit changes.
- [x] The untracked user work (`WardenDepthsSiting.java`, `WardenDepthsPlacement.java`,
      `src/test/java/com/ember/duality/worldgen/`) was preserved and extended, not clobbered.

---

## Phase 6 — Item tiers and family identity (items 10-17 of the rework brief)

## Task 14: Legendary & Mythic tier rework (items 10-11)

**Done.**

- [x] Audit: every LEGENDARY relic already carries one gated signature mechanic; no overloading
      (effect count ≤ max(2, EPIC max)).
- [x] `origin_fragment` (MYTHIC) reworked from a gated bonus-damage pile to **Judgement** — a
      KILL on a target under 30% health marks a 5s state during which element damage +15%.
      Uses MarkStateEffectType + StateActiveCondition + ElementDamageEffectType; no new classes.
- [x] `relic_of_void` (MYTHIC) reworked from bonus damage to **risk conversion** — below half
      health, 3.0 of damage taken returns as healing (HealWearer, 40t cooldown); the Darkness
      on-attack line is unchanged.
- [x] `GodslayersPrideItem`'s trophy arithmetic extracted to Minecraft-free `GodslayerRules`
      (values unchanged: 2.5%/trophy, +37.5% cap, +6.0 per-hit ceiling, 5 stages) so tier
      contracts can assert it headlessly.
- [x] Guide pages (`relics.json`) updated to match.
- [x] **Verification:** `LegendaryMythicTierContractTest` (6 tests) — signature present, gated,
      MYTHIC build-defining, distinct weapon mechanics, no overload, no top-tier curses.

## Task 15: Family identity & synergy contracts (items 12-15)

**Done.** Census findings pinned as contracts in `EquipmentFamilyIdentityTest` (6 tests):

- [x] Item 12 — the artifact/relic Curios families are disjoint (tag rosters, effect
      vocabularies, curse exclusivity). No architecture redesign needed.
- [x] Item 13 — resonance synergy verified by existing suites (5 sets, per-set modifier
      isolation). No item forced into dependencies.
- [x] Item 14 — every alignment philosophy has ≥3 items in both families (artifacts 9/12/15,
      relics 4/7/12 light/dark/balanced).
- [x] Item 15 — every element maps to an alignment (5 light / 3 dark / 1 neutral); Element
      Charms ungated while stat families gate on `AlignmentManager.isEquippable`.
- [x] Items 16-17 — verified by inspection: `ThreeWayExclusionTest` pins the five valid build
      shapes (perfect equality not required); the boss framework is deliberately untouched.

## Checkpoint 6 — Item tiers & family identity

- [x] `./gradlew test --rerun-tasks` → **166 suites / 1259 tests / 0 failed / 0 errors / 19 skipped.**
- [x] No relic or artifact profile lost an effect; two MYTHIC reworks, one arithmetic
      extraction, guide text only otherwise.

## Task 16: Item 18 — artifact evolution

- [x] **Deferred, with reason recorded** in `tasks/plan.md` §J3: the profile layer is stateless
      (no per-stack effect mutation path), the tier ladder already supplies the progression
      evolution would duplicate, and the two fresh MYTHIC reworks need play time before an
      evolution layer couples profile edits to migration questions. The future door
      (MarkState + a consuming recipe) is recorded so the deferral is reversible.

---

## Notes on parallelisation

- **Safe together:** Tasks 1, 2, 3 (disjoint files, no shared state). Tasks 8 and 9 after Task 7.
- **Must be sequential:** 3 → 4 → 5 → 6; 4 → 7 → {8, 9}. Task 4 rewrites four assertions in
  `AlignmentActivationTest`; nothing else may edit that file concurrently.
- **Needs a decision before starting:** Task 5 is blocked on OQ2 (owner design call).






