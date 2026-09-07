# Implementation Plan: Mob Skill Lockout, Alignment Model, Death Protection, Alignment UI

**Status:** AUDIT COMPLETE — awaiting approval. No product code has been modified.
**Branch:** `checkpoint/elemental-monster-phase`
**Scope:** Forge 1.20.1-47.4.22, Java only, existing architecture. No Fabric, no Mixins, no new Forge subsystems.

---

## Overview

Four requested changes, one of which is large. The audit found that three of the four are small,
targeted edits to code that already exists, and the fourth — alignment — is not one bug but **three
interacting defects** in a system whose two halves were built to different specifications.

The headline finding: the alignment engine already contains the right idea. It keeps two separate
notions — a **score** ladder (progression: "have you walked far enough down this path to earn this
item") and a **dominance** stance (identity: "which side are you on right now"). Both are sound. What
is broken is that Balanced equipment leaks into *both* score ladders at once, that the equip gate and
the activation rule ask the same question two different ways, and that Balanced items are switched
**off** in precisely the mixed builds the design says they exist to enable. Fixing those three things
produces the model the user asked for without a redesign.

The other three changes are one-line-to-one-file each:

| # | Ask | Finding | Change size |
|---|---|---|---|
| 1 | Hostile mobs must not cast Elemental Skills | Exactly one live code path; one predicate is the whole door | 1 method + 1 dead call |
| 2/3 | Alignment is confusing; needs a clear model | Three defects, all in `alignment/`; no saved data to migrate | 5 files |
| 4 | Relics/Artifacts must survive death, stay removable | No player drop handling exists at all; Curios default drops them | 2 files, 1 method each |
| 5 | Alignment bar under the inventory | Client already has every number; no screen hook exists anywhere | 1 new file |

---

## Architecture Decisions

**AD1 — Enforce the mob skill ban at the read predicate, not the grant site.**
`ElementalMonsterCapability` **persists** the spellcaster flag to NBT
(`TAG_SPELLCASTER = "duality:monster_spellcaster"`, `ElementalMonsterCapability.java:52,272,289`).
Every elite mob already saved in an existing world carries `spellcaster = true`. Refusing to *grant*
the flag at spawn would therefore leave existing worlds casting until every such mob dies. Flipping
the predicate that *reads* it stops all casting immediately, in old and new worlds alike.

**AD2 — Keep `Dominance` at three values; add a four-valued stance beside it.**
`AlignmentManager.Dominance` is on the wire (`SyncAlignmentPacket`) and read by five subsystems, but
only one exhaustive `switch` exists over it (`DualityStateResolver.java:70`). A new
`AlignmentStance` with a fourth `CONTESTED` state carries the new rule, and `Dominance` is derived
from it — so the packet, the bow, the armour, the element matchup calculator and the debug command
all keep compiling and keep their current meaning.

**AD3 — Normalise weights at tally time, not in content files.**
Sixty authored `alignmentWeight(...)` literals in `ArtifactEffectRegistry` stay exactly as written.
One new method on `AlignmentWeight` decides which single ledger a weight feeds, and `tally()` reads
it. Zero content edits, zero risk of a transcription error across 60 items.

**AD4 — `getDropRule` only. Never `canUnequip`.**
`DropRule` is consulted by Curios' death handler alone; `canUnequip` is consulted by the slot UI.
`TheCallOfGodItem` overrides both, which is why it cannot be taken off. Relics and Artifacts get the
first and not the second.

**AD5 — The alignment bar is a screen overlay, not a menu.**
The mod has no `AbstractContainerMenu` and no `MenuType`. Adding one to draw a read-only bar would be
the "unnecessary abstraction" the brief forbids. A `ScreenEvent.Render.Post` subscriber filtered to
`InventoryScreen` draws in the margin below the vanilla panel.

---

# A. Current-State Forensics

## A1 — Hostile mob elemental skills

**One live path. Traced end to end:**

```
ElementalMonsterEvents.onLivingTick  (LivingEvent.LivingTickEvent, FORGE bus)
  └─ line 172  if (!(entity instanceof Mob mob)) return;
  └─ line 173  if (!isEnabled()) return;                    // enable_elemental_monsters
  └─ line 176  cap = ElementalMonsterApi.get(mob); if (cap == null || !cap.hasElement()) return;
  └─ line 182  if (interval > 0 && mob.tickCount % interval == 0
                   && ElementalMonsterApi.isSpellcaster(mob))
  └─ line 184      ElementalMonsterSpellcaster.tryCast(mob);        ← the only caller
                     ├─ validate(...)  9 checks, ElementalMonsterSpellcaster.java:74-120
                     │    check #3  if (!ElementSkillUser.isMonsterSkillUser(caster))
                     │                  return CastRejection.NO_SPELLCASTING_PERMISSION;
                     ├─ resolveSpell(elementId) → ModItems.getBasicCharmSkill(elementId)
                     │      ← mobs cast the *player* Basic Charm skill, not a mob-specific one
                     ├─ mob.lookAt(target)
                     ├─ ElementSkillContext.of(mob, null)
                     ├─ ElementSkillExecutor.executeSkill(...)      ElementSkillExecutor.java:43-50
                     │    if (!ElementSkillUser.isSkillUser(caster)
                     │        && !ElementSkillUser.isMonsterSkillUser(caster)) { blocked }
                     └─ applyMonsterCooldown(...)
```

**Who is eligible.** `ElementalMonsterEvents.isEligible` is hostile-only: `entity instanceof Enemy`,
minus `EnderDragon` and `WitherBoss`. So the answer to "which hostile mob classes can cast" is *every*
`Enemy` implementor in the game — zombies, skeletons, creepers, spiders, piglin brutes, modded
hostiles — not a Duality-specific list. There is no per-class allowlist to edit.

**Who is granted the flag.** `onMobFinalizeSpawn` (`MobSpawnEvent.FinalizeSpawn`, priority `LOWEST`)
sets `boolean spellcaster = ElementalMonsterApi.hasSpellcastingRarity(mob)`.
`ElementalMonsterApi.SPELLCASTING_TIERS = Set.of(ThreatTier.EPIC, ThreatTier.LEGENDARY)` — GODLIKE is
deliberately excluded. `isSpellcaster(entity)` = the persisted capability flag **and**
`hasSpellcastingRarity(entity)`.

**The flag is persisted.** `ElementalMonsterCapability implements INBTSerializable<CompoundTag>`;
`serializeNBT` writes `TAG_SPELLCASTER`, `deserializeNBT` reads it. (Note the file lives at
`element/ElementalMonsterCapability.java`, *not* under `element/monster/`.)

**The second AI path is already closed.** `element/ai/skill/ElementAiSkillCaster.java` opens with
`if (!ElementSkillUser.isSkillUser(mob)) return;` — `isSkillUser` is `entity instanceof Player`, so
that path has never cast for a mob. It needs no change.

**The predicate itself** (`element/skill/ElementSkillUser.java`):

```java
public static boolean isSkillUser(LivingEntity entity)        { return entity instanceof Player; }
public static boolean isMonsterSkillUser(LivingEntity entity) {
    return !(entity instanceof Player)
        && ElementConfig.enableElementalMonsters.get()
        && ElementalMonsterApi.isSpellcaster(entity);
}
```

`isMonsterSkillUser` is referenced in exactly two places: `ElementSkillExecutor:47` and
`ElementalMonsterSpellcaster` check #3. Nothing else in `src/main` and — confirmed by grep across all
148 test files — **nothing in `src/test`** references either predicate.

## A2 — How alignment is stored and calculated

**Storage.** Not a single enum. Not persisted. Four static `ConcurrentHashMap`s in
`AlignmentManager`, keyed by player UUID:

| Map | Holds |
|---|---|
| `alignments` | `PlayerAlignmentData` — lightScore, darkScore, balanceScore, effectiveDiff, lightItems, darkItems, balanceItems, currentPath |
| `dominanceCache` | `Dominance` — LIGHT / DARK / BALANCED |
| `activeCache` | the subset of worn ids whose effects currently apply |
| `lastCombatTick` | last tick the player hurt or was hurt (`COMBAT_TIMEOUT_TICKS = 100`) |

So there are **three independent integer scores plus three independent item counts plus one derived
stance** — seven live numbers, not one value. `PlayerAlignmentData.setScores(l, d, b, effDiff)` also
recomputes `currentPath = AlignmentType.fromScores(l, d)`.

**Every field is recomputed from scratch on each poll.** `CuriosPoller` (`POLL_INTERVAL = 40` ticks):

```java
public static void refresh(ServerPlayer player) {
    Set<ResourceLocation> equipped = scanAll(player);
    feed("alignment",  () -> AlignmentManager.onCuriosPoll(player, equipped));
    Set<ResourceLocation> active = AlignmentManager.activeEquipment(player.getUUID(), equipped);
    feed("equipment",  () -> EquipmentEffectEngine.onEquipmentPoll(player, active));
    feed("resonance",  () -> ResonanceManager.onCuriosPoll(player, active));
}
```

`scanAll` returns a `Set`, so two copies of the same artifact collapse to one contribution.

**The two-pass poll** (`AlignmentManager.onCuriosPoll`):

1. `provisional = dominanceFrom(equipped)` — count everything worn.
2. `active = suppress(equipped, provisional)` — drop what that stance suppresses.
3. `counted = tally(active)`; `dom = dominanceOf(counted)`; cache both.
4. `effDiff = max(0, |light − dark| − balance)`.
5. `data.setScores(...)`; post `AlignmentChanged` **only** `if (inCombat && path changed)`.
6. `ModNetwork.syncAlignment(player, data, dom)`.

**Where the per-item numbers come from.** `weightOf(id)` → `EquipmentProfileLookup.find(id)`
(`ArtifactRegistry` then `RelicRegistry`) → `profile.alignmentWeight()`. Unmanaged ids yield
`AlignmentWeight.NONE` and contribute nothing. There is no hardcoded id→score table any more.

**`tally`** sums all three components of every weight and buckets each item by
`weight.countsToward(bucket)`, which delegates to `AlignmentWeight.affinity()`:

```java
public Affinity affinity() {
    if (balance >= light && balance >= dark && balance > 0) return Affinity.BALANCED;
    if (light > dark) return Affinity.LIGHT;
    if (dark > light) return Affinity.DARK;
    return Affinity.NEUTRAL;
}
```

**`dominanceOf`** — item counts only; scores play no part:

```java
if (lightItems == 0 && darkItems == 0)                          return BALANCED;
if (lightItems > darkItems && (lightItems - balanceItems) > 0)   return LIGHT;
if (darkItems > lightItems && (darkItems - balanceItems) > 0)     return DARK;
return BALANCED;
```

**Two different rules exist for two different questions** (`Affinity.java`), and the divergence is
deliberate in the source but is the seed of the confusion:

```java
public boolean isBlockedBy(Dominance d) {          // equip time
    return (this == DARK && d == LIGHT) || (this == LIGHT && d == DARK);
}                                                   // → never blocks under BALANCED; never blocks BALANCED

public boolean isSuppressedBy(Dominance d) {       // every poll
    return switch (this) {
        case LIGHT    -> d == DARK;
        case DARK     -> d == LIGHT;
        case BALANCED -> d != BALANCED;             // ← Balanced goes inert the moment you pick a side
        case NEUTRAL  -> false;
    };
}
```

## A3 — How "8 Dark Alignment" is evaluated, and the Curios equip path

**The one authoritative gate** is `AlignmentManager.validateEquipment(pid, profile)`. It answers two
questions in sequence, and only the second one involves a number:

```java
Affinity affinity = profile.affinity();
if (affinity == Affinity.NEUTRAL) return null;                   // unrestricted

Dominance dom = getDominance(pid);
if (affinity.isBlockedBy(dom)) { ...thematic rejection... }       // (1) STANCE test

int requiredScore = switch (profile.rarity()) {                   // (2) SCORE test
    case COMMON, UNCOMMON -> 0;
    case RARE -> 8; case EPIC -> 16; case LEGENDARY -> 24; case MYTHIC -> 32;
};
if (requiredScore > 0) {
    if (affinity == LIGHT  && data.getLightScore() < requiredScore) return "Requires at least ...";
    if (affinity == DARK   && data.getDarkScore()  < requiredScore) return "Requires at least ...";
    if (affinity == BALANCED
        && data.getEffectiveDiff() > 15
        && data.getBalanceScore() < (requiredScore / 2))           return "Requires balanced ...";
}
return null;
```

So **"8 Dark Alignment" means `PlayerAlignmentData.darkScore >= 8`, where `darkScore` is the sum of
the `dark` component of the `AlignmentWeight` of every currently *active* worn item.** It is an
absolute threshold on an absolute accumulator — not relative, not a difference, not a ratio.

Answering the audit question directly, the gate is a **combination**: a *dominance* test (relative,
qualitative) followed by an *absolute score threshold* keyed off rarity. The Balanced branch is a
third shape again — conditional, and it uses `effectiveDiff` (relative) *and* `balanceScore`
(absolute) *and* halves the requirement.

**Three call sites feed that one gate:**

1. `ArtifactItem.canEquip(SlotContext, ItemStack)` — Curios' own pre-equip hook.
2. `RelicItem.canEquip(...)` — byte-identical body.
3. `AlignmentValidator.onCurioChange(CurioChangeEvent)` — fires *after* the change; on rejection it
   only calls `notifyIncompatible` (a red action-bar message plus `SOUL_ESCAPE` and
   `ELDER_GUARDIAN_CURSE`) and then `refreshImmediate`. It deliberately does not touch the stack.

Both `canEquip` bodies are:

```java
if (slotContext.entity() instanceof ServerPlayer sp) {
    var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
    if (key != null) {
        EquipmentProfile profile = EquipmentProfileLookup.find(key);
        if (profile != null && !AlignmentManager.isEquippable(sp.getUUID(), profile)) return false;
    }
}
return true;
```

Note `instanceof ServerPlayer`: on the client the check passes unconditionally, and armour is not
gated at all (`DualityArmorItem` says so in a comment — "Armour is always equippable").

**A second, parallel, unreachable requirement system used to exist.**
`AlignmentRequirement` (requiredPath / minimumScore / maximumDifference, factories `light` / `dark` /
`balanced`) and the 13-entry static `requirements` map in `AlignmentValidator` were only reachable
through `AlignmentValidator.check(itemId, data)` — which nothing called. Its javadoc stated the
opposite policy to the live one: *"BALANCED players can equip anything — they walk both paths."*
**Deleted** (OQ3, resolved): the class is gone and `AlignmentValidator` no longer carries the map.
The runtime `AlignmentManager` gate is the single source of truth.

**`AlignmentType.fromScores` ignores balance entirely:**

```java
int diff = Math.abs(light - dark);
if (diff <= 15) return BALANCED;
return light > dark ? LIGHT : DARK;
```

So `currentPath` (used by the `AlignmentChanged` event and shown in tooltips) and `Dominance` (used by
the gate) are computed by two unrelated formulas from two unrelated inputs, and can disagree.

## A4 — Death and drop behaviour

**There is no player drop handling in this mod at all.** Verified by exhaustive grep:

- No `PlayerDropsEvent` subscriber anywhere.
- No player-side `LivingDropsEvent` subscriber. The one `LivingDropsEvent` handler, `MobRarityLoot`,
  adds bonus loot to *mob* deaths and returns early for players.
- No `keepInventory` logic, no `PlayerEvent.Clone` inventory-copying code.
- `getDropRule` and `ICurio.DropRule` appear in **exactly one file**: `TheCallOfGodItem`.

```java
// TheCallOfGodItem — the only precedent, and only half of it is wanted here
@Override public boolean canUnequip(SlotContext slotContext, ItemStack stack) { return false; }
@Override public DropRule getDropRule(SlotContext ctx, DamageSource src, int looting,
                                      boolean recentlyHit, ItemStack stack) {
    return DropRule.ALWAYS_KEEP;
}
```

**So the current behaviour is Curios' default.** `run/*/serverconfig/curios-server.toml` contains:

```toml
#DEFAULT - Curios items follow the keepInventory gamerule
keepCurios = "DEFAULT"
```

With `keepInventory` off (the default), **every Relic and every Artifact drops on death today.** The
items land on the ground with the rest of the player's inventory and are subject to the usual 5-minute
despawn and lava/void loss.

**Blast radius is exactly two classes.** `ModItems` registers **37** items via `ArtifactItem::new` and
**23** via `RelicItem::new` — every artifact and relic in the mod, including the starter ladder,
`equinox_crown`, `titan_core`, `phantom_mirror`, `lightning_orb`, `frost_crystal`, `soul_gem`,
`holy_crest`, `dark_amulet`, `twin_coin`, `equinox_compass`, `concord_seal`, `relic_of_harmony`,
`relic_of_void`, `colossus`. Nothing else needs touching.

**`getDropRule` and `canUnequip` are consulted by different Curios code.** `DropRule` is read only by
Curios' death handler when deciding what to spill; `canUnequip` is read by the slot UI on every
extraction attempt. Overriding the first has no effect on manual removal — which is precisely the
distinction the brief demands.

**Curios slots in play** (`CuriosSetup`, via `InterModComms` `SlotTypeMessage.REGISTER_TYPE`):
`duality_artifact` (size 3), `duality_relic` (5), `duality_book` (3), `duality_necklace` (4),
`duality_ring` (4), `duality_charm` (3), `duality_element_charm` (2). Slot membership is data-driven
through the seven tag files under `src/main/resources/data/curios/tags/items/`.

## A5 — The inventory UI surface

**The client already has every number.** `SyncAlignmentPacket` carries playerId, lightScore, darkScore,
balanceScore, effectiveDiff, lightItems, darkItems, balanceItems, `Dominance` **and** `AlignmentType`.
`ClientPacketHandler.handleSyncAlignment` writes them into the same static `AlignmentManager` maps the
server uses, so client code reads alignment through the identical API. **No new packet is required.**

**But there is no screen hook of any kind.** Confirmed absent from the whole mod: `MenuType`,
`AbstractContainerMenu`, `MenuScreens`, `ScreenEvent`, `InventoryScreen`, `AbstractContainerScreen`.
The only `extends Screen` is `client/gui/CodexScreen`. All **14** existing overlays use
`RenderGuiOverlayEvent`, which does not fire while a container screen is open —
`BalanceGaugeHudOverlay` makes that explicit:

```java
if (mc.player == null || mc.options.hideGui || mc.screen != null) return;
```

**The drawing idiom to copy** (`BalanceGaugeHudOverlay`): `RenderSystem.enableBlend()`,
`defaultBlendFunc()`, `disableDepthTest()` → `g.fill(x0, y0, x1, y1, (alpha << 24) | 0x00RRGGBB)` and
`g.drawString(mc.font, text, x, y, colour, false)` → `enableDepthTest()`, `disableBlend()`. Existing
constants: `BAR_WIDTH = 120`, `BAR_HEIGHT = 5`, `LERP_SPEED_IDLE = 0.12f`,
`LERP_SPEED_COMBAT = 0.35f`, `FADE_SPEED = 0.06f`, `IDLE_ALPHA = 0.35f`.

**The existing "explain the rule" surface** is `client/tooltip/ModTooltips.appendAlignmentAdvice`,
which already renders `── Your Alignment ──`, `Dominance: <name>`, `Eff. Diff: <n>`, then either
`✗ <rejection reason>` or `✓ Can equip`, plus the localised
`tooltip.duality.alignment.incompatible` line when the item is suppressed. The new bar should reuse
this vocabulary rather than invent a second one.

**Design Bible constraints** (`docs/DesignBible/13_UI_UX.md`): Gold = Light/Holy, Purple = Dark/Unholy,
White/Gold = Balance; readable in under 0.5 s; nothing snaps, everything interpolates; **"Colour is
never the sole information channel"** and **"Critical information must never be conveyed through
colour alone"** — so every segment carries a text label and a number.

---

# B. Root Causes

## B1 — Hostile mobs cast because one predicate returns true

`ElementSkillExecutor:47` guards with a **disjunction**:

```java
if (!ElementSkillUser.isSkillUser(caster) && !ElementSkillUser.isMonsterSkillUser(caster)) { ...deny... }
```

`isMonsterSkillUser` is the entire door. It is the same predicate `ElementalMonsterSpellcaster.validate`
uses as its check #3, and the same condition `ElementalMonsterEvents:182` uses to decide whether to
attempt a cast at all. There is no third route, and there is no per-mob-class logic to unpick.

Secondary cost, not a correctness bug: `ElementalMonsterEvents:182-185` runs a cast attempt every
`spell_cast_interval_ticks` (default 20) for every elite mob with an element. Once the predicate is
false, those become three wasted `validate` calls per second per elite mob.

## B2 — Root cause of the reported alignment behaviour: three defects

### Defect (a) — `AlignmentWeight.balanced()` credits both poles at once

```java
/** @param side pull contributed to Light and to Dark alike */
public static AlignmentWeight balanced(int side, int balance) {
    return new AlignmentWeight(side, side, balance);   // ← lightScore AND darkScore both rise
}
```

Every Balanced item therefore pays into the Light ladder *and* the Dark ladder simultaneously. The
same happens for the hand-written asymmetric literals: `warrior_oath` is `of(4, 0, 8)` and
`void_crystal` is `of(0, 6, 6)` — both derive `Affinity.BALANCED` from `affinity()` (balance is the
largest component) yet still deposit into a pole's ladder.

### Defect (b) — the score gate never checks which side you are on

`validateEquipment` asks `data.getDarkScore() >= 8` and nothing else. The only stance test is
`affinity.isBlockedBy(dom)`, and:

```java
return (this == DARK && d == LIGHT) || (this == LIGHT && d == DARK);
```

Under `Dominance.BALANCED` this is `false` for every affinity. A Balanced player is blocked from
nothing; the sole remaining hurdle is a number that defect (a) has already inflated.

### Defect (c) — the intended mixed build is currently impossible

`Affinity.BALANCED.isSuppressedBy(d)` is `d != BALANCED`, so the moment a player commits to Light or
Dark, **every Balanced item they wear goes fully inert** — dropped from `activeCache`, so no
attributes, no triggers, no resonance, no score contribution. "BALANCED + DARK", the exact build the
brief says Balanced items exist to enable, is switched off by the engine. This is an independent root
cause, not a matter of taste: even after fixing (a) and (b), the requested build would still not work.

## B3 — The worked example, from real authored content

The user's scenario, using actual registry entries and actual code.

**Step 1 — equip two Balanced EPIC artifacts.** `duality_codex` and `eclipse_fragment`, both
`alignmentWeight(AlignmentWeight.balanced(4, 8))` in `ArtifactEffectRegistry`.

`AlignmentWeight.balanced(4, 8)` → `new AlignmentWeight(4, 4, 8)`.

`tally({duality_codex, eclipse_fragment})`:

| | light | dark | balance |
|---|---|---|---|
| duality_codex | 4 | 4 | 8 |
| eclipse_fragment | 4 | 4 | 8 |
| **sum** | **8** | **8** | **16** |

Both items' `affinity()` returns `BALANCED` (balance 8 ≥ light 4, ≥ dark 4, > 0), so
`lightItems = 0`, `darkItems = 0`, `balanceItems = 2`.

`dominanceOf`: `lightItems == 0 && darkItems == 0` → **`Dominance.BALANCED`**.
`effDiff = max(0, |8 − 8| − 16) = 0`.

**Step 2 — attempt the Dark item.** `shadow_fragment`, RARE, declared `darkness`,
`alignmentWeight(AlignmentWeight.dark(8))`. Into `validateEquipment`:

- `affinity == DARK`, not NEUTRAL → continue.
- `DARK.isBlockedBy(BALANCED)` → **false**. No stance rejection.
- `requiredScore` for RARE → **8**.
- `data.getDarkScore()` → **8**. `8 < 8` is false → **no score rejection**.
- returns `null` → `isEquippable` true → `canEquip` true → **the item goes on.**

**Without the two Balanced artifacts**, `darkScore = 0`, so the same attempt returns
`"Requires at least 8 Dark Alignment (Rare)."` — which is exactly the behaviour the user expected and
exactly what `AlignmentGatingAndSyncTest.testSelfBootstrappingPrevention` pins.

**Two Balanced artifacts are a free pass to any RARE Dark item — and, symmetrically, to any RARE Light
item, since `lightScore` is also 8.**

**Step 3 — the escalation.** Three MYTHIC/EPIC Balanced pieces: `equinox_crown` `balanced(6, 12)`,
`dragon_essence` `balanced(6, 12)`, `origin_fragment` `balanced(6, 12)`.

light = 18, dark = 18, balance = 36, `balanceItems = 3` → dominance still **BALANCED**, `effDiff = 0`.

`darkScore = 18 ≥ 16` unlocks **every EPIC Dark item** (`warden_heart`, `void_heart`, `abyssal_crown`,
`dark_amulet`) and `lightScore = 18 ≥ 16` unlocks **every EPIC Light item** at the same moment. A
fourth such piece reaches 24 on both ledgers, which is LEGENDARY. With 3 artifact + 5 relic + 3 book +
4 necklace + 4 ring + 3 charm slots this is trivial to assemble.

**This is the three-way LIGHT + DARK + BALANCE build the brief forbids, and it is currently the
strongest thing a player can do.** It also violates `ENGINEERING_PRINCIPLES.md` §3 (Build Diversity —
"prevent dominant strategies") and §2 (Progression Integrity — "never allow unintended bypasses of
tier requirements").

## B4 — Intentional design, or bug? Both, in different places

The authored comments in `ArtifactEffectRegistry` settle it. On the starter ladder (lines ~366-378):

> *"Nine items, three to a side, at COMMON / UNCOMMON / RARE. They exist because the alignment ladder
> had no bottom rung… The weights are what open it: 3 on a side's Common plus 5 on its Uncommon is
> exactly the 8 its Rare asks for, so the two starters earn the third rather than anything being
> granted for free."*

And on the Balance line (lines ~456-460):

> *"The weights still climb 3 → 5 → 8 so the line reads as a ladder like the other two."*

**Verdict: the score ladder is deliberate and should be kept. The cross-payment is a bug.** The Balance
line was authored as its own third ladder (3 → 5 → 8 via `balanced(1,3)`, `balanced(2,5)`,
`balanced(3,8)` on `twin_coin` / `equinox_compass` / `concord_seal`); `balanced()` silently makes that
line pay into the other two ladders as well. Defect (c) is a separate design error — a rule written for
"purity" semantics inside a system whose content was authored for "stabiliser" semantics.

## B5 — Root cause for death drops and for the missing UI

**Death:** nothing is wrong with the code; the behaviour is simply unimplemented. `ArtifactItem` and
`RelicItem` do not override `getDropRule`, so Curios falls through to `DropRule.DEFAULT`, and
`keepCurios = "DEFAULT"` defers to a `keepInventory` gamerule that is off.

**UI:** nothing is wrong either; the hook does not exist. Every overlay in the mod is bound to
`RenderGuiOverlayEvent`, which is suppressed while a container screen is open, so no existing overlay
*could* appear under the inventory.

---

# C. Proposed Alignment Model

## C0 — The model in full

Three independent ledgers, one exclusive stance derived from the two poles, and Balance as a
stabiliser that is never a pole and never suppressed.

```
LEDGERS      L = Light commitment      D = Dark commitment      B = Balance commitment
             Integers ≥ 0. Each worn item pays into exactly ONE ledger, chosen by its own affinity.
             L = Σ light-weight of active Light items
             D = Σ dark-weight  of active Dark items
             B = Σ balance-weight of active Balanced items
             NEUTRAL items pay into nothing.

STANCE       L >  D            → LIGHT
             D >  L            → DARK
             L == D == 0       → BALANCE
             L == D >  0       → CONTESTED       (unreachable through normal play; see C2-Q9)

ACTIVITY     a LIGHT    item is active  iff stance ∈ { LIGHT, BALANCE }
             a DARK     item is active  iff stance ∈ { DARK,  BALANCE }
             a BALANCED item is ALWAYS active          ← the change that enables mixed builds
             a NEUTRAL  item is ALWAYS active
             under CONTESTED both poles are inert; Balanced and Neutral stay active

EQUIP GATE   permitted iff  (the item would be ACTIVE in the resulting stance)
                       AND  (its own ledger ≥ required(rarity))

REQUIRED     COMMON 0   UNCOMMON 0   RARE 8   EPIC 16   LEGENDARY 24   MYTHIC 32
             Balanced items read the B ledger with the same numbers as the poles.

DISPLAY      strain = max(0, |L − D| − B)      // existing effectiveDiff formula, unchanged
```

Everything is non-negative integer arithmetic over the worn set. No randomness, no history, no
hysteresis, no persisted state.

## C1 — What changes versus today

| | Today | Proposed |
|---|---|---|
| A Balanced item's contribution | `light += side; dark += side; balance += b` | `balance += b` only |
| Balanced item under LIGHT/DARK stance | **inert** | **active** |
| Dark item under BALANCE stance | equippable if `darkScore ≥ req` | equippable if `D ≥ req` (and D can only come from Dark items) |
| Balanced item's own gate | `effDiff > 15 && balanceScore < req/2` | `B ≥ req`, same ladder as the poles |
| `L == D > 0` | reads as BALANCED | reads as CONTESTED, both poles inert |
| Rarity ladder 8/16/24/32 | unchanged | unchanged |
| Item ever moved, dropped or ejected | never | never |

## C2 — The twelve questions, answered

**Q1. What does each alignment value represent?**
A ledger is *committed investment in one path*, measured in the same units the content is already
authored in. `L = 8` means "you are wearing Light equipment whose combined Light weight is 8". It is a
progression currency, not a mood. `B` is the same for the Balance path: investment in stability.
`strain` is the only derived display figure: how lopsided you are after Balance has absorbed what it
can.

**Q2. How do equipment pieces modify alignment?**
Additively, into exactly one ledger, chosen by the item's own affinity, and only while the item is
active. Nothing decays; nothing is remembered after the item comes off. Removing an item subtracts
exactly what it added.

**Q3. How are requirements evaluated?**
Two tests, in this order. **Compatibility:** would the item be active under the stance the loadout
produces? If not, it is refused with a thematic reason. **Investment:** is the item's own ledger at or
above the rarity requirement? If not, it is refused with the exact number needed. Both tests are pure
functions of the worn set.

**Q4. What does "8 Dark Alignment" mathematically mean?**
`D ≥ 8`, where `D` is the sum of the dark weights of the active Dark items worn. Under the new model
`D` can *only* be raised by Dark items — so "8 Dark Alignment" now literally means "you are already
wearing 8 points of Dark equipment", which is what the phrase implies and what the starter ladder
(`ashen_cinder` 3 + `grave_token` 5 = 8) was authored to teach.

**Q5. How does Balanced equipment affect the calculation?**
It raises `B` and nothing else. It never raises `L` or `D`, so it can never unlock a pole item. It
lowers `strain`, unlocks higher-rarity Balanced items, and — because Balanced items are no longer
suppressed — it keeps working while the player is committed to a pole. That is its whole job: it makes
a one-pole build *stable* rather than making a two-pole build *possible*.

**Q6. How does the system prevent all three from being simultaneously viable?**
Structurally, by construction: **stance is a single value.** A Light item needs stance ∈ {LIGHT,
BALANCE}; a Dark item needs stance ∈ {DARK, BALANCE}. The only stance satisfying both is BALANCE,
which by definition requires `L == D == 0` — i.e. no pole items worn at all. Therefore the instant a
player holds any Light and any Dark investment, one of the two poles is inert. There is no threshold
to tune and no way to buy past it; the impossibility is a property of the arithmetic.

**Q7. How should mixed builds work?**
`BALANCED + LIGHT` and `BALANCED + DARK` work fully: stance follows the single pole, pole items are
active, Balanced items are active. Both ledgers climb independently, so a player can pursue the RARE →
EPIC → LEGENDARY ladder on their pole and on Balance at the same time. `LIGHT + DARK` is the one
combination that does not work, and it fails loudly at equip time rather than silently at runtime.

**Q8. What happens when a player crosses a threshold?**
Ledgers only change when equipment changes, and every equipment change already drives
`CuriosPoller.refresh` immediately via `AlignmentValidator.onCurioChange` → `refreshImmediate`. So a
crossing is instantaneous and always the direct consequence of a deliberate player action. Crossing
upward newly permits higher-rarity items in that path. Crossing a stance boundary (e.g. removing your
last Dark item so `D` falls to 0) re-evaluates activity for everything worn on the next poll — which,
because equip changes refresh immediately, is the same tick.

**Q9. What happens if equipment changes make the player invalid?**
"Invalid" is not a reachable state: activity is recomputed from the worn set, so every worn set has a
well-defined answer. The one degenerate case is the exact tie `L == D > 0`, which normal play cannot
reach (the equip gate refuses the item that would create it) but `/give`, creative mode, `/duality`
debug commands and pre-upgrade saves can. That case resolves to **CONTESTED**: both poles inert,
Balanced and Neutral items still working, and a clear HUD readout saying why. It is a safety net, not
a gameplay state — and it is self-healing: removing either pole item restores a normal stance.

**Q10. Should already-equipped items stay equipped, or become temporarily invalid?**
**Stay equipped, become temporarily inactive.** This is already the system's behaviour and it must be
preserved verbatim. The item keeps its slot; it contributes no attributes, no triggers, no resonance
and no ledger points; it resumes on its own the moment the stance is compatible again. Four existing
tests pin this and none of them may be weakened:
`nothingEjectsDropsOrMovesAnEquippedItem`, `noAlignmentCodeWritesToACuriosSlot`,
`deactivationIsImmediateNotPolled`, `suppressionOnlyEverRemoves`.

**Q11. Can the player remove the offending item normally?**
Yes, always. No alignment code path writes to a Curios slot, and none may be added — the source-grep
test `noAlignmentCodeWritesToACuriosSlot` enforces that mechanically over `AlignmentManager`,
`AlignmentValidator` and `CuriosPoller`. Separately, §4's death protection uses `getDropRule` only and
deliberately does **not** override `canUnequip`, so removal stays a normal inventory action.

**Q12. Is there a clean mathematical model?**
Yes: three non-negative integer sums plus a total order on the pair `(L, D)`. `stance = sgn(L − D)`
mapped onto {DARK, BALANCE/CONTESTED, LIGHT}, with the zero case split by whether both are zero. It is
deterministic, order-independent (a `Set` of ids in, no dependence on equip order), reaches a fixed
point in one pass, and is fully testable headless — which is how the existing
`activationReachesAFixedPointInOnePass` test over 216 loadouts already works.

## C3 — Two invariants the model must hold, and why one pass is still enough

**Invariant 1 — one rule, asked once.** Today the equip gate (`Affinity.isBlockedBy`) and the runtime
activity rule (`Affinity.isSuppressedBy`) are different predicates that disagree about Balanced items.
Under the new model the equip gate becomes *literally* "would this item be active", so there is one
rule with one answer, and the tooltip, the rejection message and the runtime behaviour can no longer
diverge. This is the single largest contributor to "the alignment system is confusing", and collapsing
the two rules costs nothing.

**Invariant 2 — resolving activity is idempotent, and it does not move the stance.** The existing
`activationReachesAFixedPointInOnePass` test asserts both halves over 216 loadouts. Case analysis:

| Worn-set stance | Suppression removes | Ledgers after | Stance of the active set | `Dominance` before → after |
|---|---|---|---|---|
| LIGHT (L > D) | Dark items | D → 0, L unchanged (> 0) | LIGHT | LIGHT → LIGHT |
| DARK (D > L) | Light items | L → 0, D unchanged (> 0) | DARK | DARK → DARK |
| BALANCE (L = D = 0) | nothing | unchanged | BALANCE | BALANCED → BALANCED |
| CONTESTED (L = D > 0) | **both** poles | L → 0, D → 0 | BALANCE | BALANCED → BALANCED |

A Light item always has `light ≥ 1` (its affinity is only LIGHT when `light > dark`), so `L = 0` is
equivalent to "no active Light items" and the table is exhaustive. Applying suppression twice is a
no-op in every row, and — because **`CONTESTED` maps to `Dominance.BALANCED`** — the `Dominance`-level
equality the existing test asserts survives the CONTESTED row as well. That test therefore **passes
unchanged**, which is a useful independent check on the design.

The consequence for the implementation: the four-valued **stance must be cached from the worn set**,
not recomputed from the active set, because the active set of a CONTESTED loadout reads as BALANCE.
Activity decisions read the *stance*; everything legacy reads the derived *Dominance*.

## C4 — Worked examples

All figures below use real registry entries and the real rarity ladder (RARE 8, EPIC 16, LEGENDARY 24,
MYTHIC 32).

### Example 1 — Balanced build + Dark item

| Step | Action | L | D | B | Stance | Result |
|---|---|---|---|---|---|---|
| 1 | equip `duality_codex` EPIC `balanced(4,8)` | 0 | 0 | 8 | BALANCE | permitted (B 0 ≥ 0 at first rung? see note) |
| 2 | equip `eclipse_fragment` EPIC `balanced(4,8)` | 0 | 0 | 16 | BALANCE | permitted |
| 3 | try `shadow_fragment` RARE `dark(8)` | — | — | — | BALANCE | **REFUSED** — "Requires at least 8 Dark Alignment (Rare)." |
| 4 | equip `ashen_cinder` COMMON `dark(3)` | 0 | 3 | 16 | **DARK** | permitted (COMMON requires 0) |
| 5 | — Balanced items stay **active** under DARK | | | | | *(today they would go inert)* |
| 6 | equip `grave_token` UNCOMMON `dark(5)` | 0 | 8 | 16 | DARK | permitted (UNCOMMON requires 0) |
| 7 | retry `shadow_fragment` RARE `dark(8)` | 0 | 16 | 16 | DARK | **PERMITTED** — D 8 ≥ 8 at the moment of the check |

Final state: five items, all five active, stance DARK, `strain = max(0, |0 − 16| − 16) = 0` — the
Balance investment exactly absorbs the Dark commitment. This is the `BALANCED + DARK` build the brief
asks for, and today it is impossible in two separate ways: step 3 wrongly succeeds, and step 5 wrongly
kills the Balanced half.

*(Note on step 1: EPIC Balanced items require B ≥ 16 under the consistent reading, so the real opening
move is the authored starter line `twin_coin` COMMON `balanced(1,3)` → `equinox_compass` UNCOMMON
`balanced(2,5)` → B = 8 → `concord_seal` RARE `balanced(3,8)` → B = 16 → EPIC Balanced. See Open
Question 2 — this is a deliberate design decision, not a forced consequence of the model.)*

### Example 2 — Balanced build + Light item

The exact mirror, and it must be, since nothing in the model distinguishes the poles:
`twin_coin` + `equinox_compass` + `concord_seal` → B = 16; then `dawn_ember` COMMON `light(3)` →
stance **LIGHT**, then `pilgrims_charm` UNCOMMON `light(5)` → L = 8, then `reliquary_candle` RARE
`light(8)` → L = 16. Six items, all active, stance LIGHT, strain 0. Any EPIC Light item is now
available (L 16 ≥ 16) and so is any EPIC Balanced item (B 16 ≥ 16).

### Example 3 — Light + Dark conflict

Starting from Example 2 (L = 16, D = 0, B = 16, stance LIGHT):

- try `shadow_fragment` RARE `dark(8)` → a Dark item is not active under stance LIGHT →
  **REFUSED**, "Your soul rejects the darkness."
- try `ashen_cinder` COMMON `dark(3)`, requirement 0 → **still REFUSED**, same reason. The
  compatibility test, not the number, is doing the work.

Today's behaviour is the same here (`DARK.isBlockedBy(LIGHT)` is already true), so this case is a
no-regression case. What changes is that under the old model a large *inflated* `darkScore` could never
help either — but under the old model a Balanced-stance player could bypass the whole thing, which is
Example 1 step 3.

### Example 4 — Attempted three-way Light + Dark + Balance

Normal play cannot reach it: from any stance, one of the two poles is inert, and the gate refuses
inert items at every rarity including COMMON. So the only route is `/give` plus creative mode.

Force `shadow_fragment` `dark(8)` and `void_heart` `dark(8)` onto the Example 2 loadout:

```
worn ledgers   L = 16 (dawn_ember 3 + pilgrims_charm 5 + reliquary_candle 8)
               D = 16 (shadow_fragment 8 + void_heart 8)
               B = 16
stance         L == D > 0  →  CONTESTED
activity       all 3 Light items inert, both Dark items inert, all 3 Balanced items active
active ledgers L = 0, D = 0, B = 16      →  Dominance.BALANCED on the wire
```

Five dead items out of eight. Push D to 17 by adding one more `ashen_cinder`-class piece and the tie
breaks: stance becomes DARK, the Light items go inert instead, and the build collapses into
`BALANCED + DARK`. **There is no loadout in which a Light item, a Dark item and a Balanced item are
all simultaneously active** — that is the theorem, and it is testable exhaustively (see F).

The three-way is therefore not just forbidden but strictly dominated: it is always worse than either
two-way build, so there is no incentive to chase it with commands.

### Example 5 — Removing a Balanced item changes eligibility

Take Example 1's final state: `duality_codex` + `eclipse_fragment` + three Dark items;
L = 0, D = 16, B = 16, stance DARK, strain 0.

Remove `eclipse_fragment` (`balanced(4,8)`):

| | Before | After |
|---|---|---|
| B | 16 | **8** |
| strain `max(0, \|L−D\| − B)` | 0 | **8** |
| Another EPIC Balanced item (needs 16) | permitted | **refused** |
| Another RARE Balanced item (needs 8) | permitted | permitted |
| The equipped `duality_codex` | active | **still equipped, still active** — requirements are checked at equip time only (Q10) |
| `shadow_fragment` / Dark eligibility | D = 16 | **D = 16, unchanged** |
| Stance | DARK | **DARK, unchanged** |

Two things to read off this. First, a Balanced removal has a real, visible, *local* cost: the Balance
ladder drops a rung and strain rises by exactly the weight removed. Second — and this is the property
that makes the model explainable — **removing Balanced gear can never change what pole items you may
wear, and can never flip your stance.** Under the current implementation it could do both, because
`balanced()` pays into `light` and `dark`: removing `eclipse_fragment` today would drop `darkScore`
from 16 to 12, silently invalidating any EPIC Dark item the player had unlocked with it.

## C5 — Implementation shape (deliberately minimal, zero content edits)

**1. One new method on `AlignmentWeight` — the whole of defect (a):**

```java
/** The weight this item actually contributes: one ledger only, chosen by its own affinity. */
@Nonnull
public AlignmentWeight ledger() {
    return switch (affinity()) {
        case LIGHT    -> light(light);
        case DARK     -> dark(dark);
        case BALANCED -> of(0, 0, balance);
        case NEUTRAL  -> NONE;
    };
}
```

`balanced(4,8)` → `of(0,0,8)`. `of(4,0,8)` (`warrior_oath`) → `of(0,0,8)`. `of(0,6,6)`
(`void_crystal`) → `of(0,0,6)`. `light(8)` and `dark(12)` are already single-ledger and pass through
unchanged. **All sixty authored `alignmentWeight(...)` literals and `balanced()`'s signature stay
exactly as written**, so `ArtifactEffectRegistry`, the relic registrations and the existing test
fixtures all keep compiling.

**2. `AlignmentManager.tally` reads `ledger()`** instead of the raw components — a three-line change
inside the existing loop. The bucketing by `countsToward` already keys off `affinity()`, so item counts
are untouched.

**3. One new file, `alignment/AlignmentStance.java`:**

```java
public enum AlignmentStance {
    LIGHT, DARK, BALANCE, CONTESTED;

    public static AlignmentStance of(int light, int dark) {
        if (light > dark) return LIGHT;
        if (dark > light) return DARK;
        return light == 0 ? BALANCE : CONTESTED;
    }

    /** The three-valued view every existing consumer and the sync packet already speak. */
    public AlignmentManager.Dominance toDominance() {
        return switch (this) {
            case LIGHT -> AlignmentManager.Dominance.LIGHT;
            case DARK  -> AlignmentManager.Dominance.DARK;
            case BALANCE, CONTESTED -> AlignmentManager.Dominance.BALANCED;
        };
    }
}
```

**4. `Affinity` gains the stance-aware activity rule** and keeps `isSuppressedBy(Dominance)` as a
thin delegate so `ModTooltips` and the existing tests keep their call shape:

```java
public boolean isActiveUnder(AlignmentStance stance) {
    return switch (this) {
        case LIGHT -> stance == AlignmentStance.LIGHT || stance == AlignmentStance.BALANCE;
        case DARK  -> stance == AlignmentStance.DARK  || stance == AlignmentStance.BALANCE;
        case BALANCED, NEUTRAL -> true;
    };
}
```

`isBlockedBy` becomes `!isActiveUnder(stance)` — Invariant 1, one rule.

**5. `AlignmentManager` changes:** add a `stanceCache` alongside `dominanceCache`; compute the stance
from the **worn-set** ledgers; pass the stance (not the Dominance) to `suppress`; derive and cache
`Dominance` via `toDominance()`; keep the recount for the ledger scores so inert items still contribute
nothing. `validateEquipment`'s Balanced branch becomes `data.getBalanceScore() < requiredScore`,
matching the two poles.

**6. `PlayerAlignmentData.setScores` derives `currentPath` from the stance** rather than from
`AlignmentType.fromScores(l, d)`'s `diff <= 15` rule, so the path shown to the player and the stance
that governs the gate can no longer disagree.

**7. `SyncAlignmentPacket` gains one stance byte** so the client can render CONTESTED. Everything else
on the wire is already there.

---

# D. File / Class Impact Map

## D1 — Files to modify

| File | Member | Why |
|---|---|---|
| `element/skill/ElementSkillUser.java` | `isMonsterSkillUser` | **§1.** The single authoritative door. Return `false` unconditionally; keep the method so `ElementSkillExecutor:47` and `ElementalMonsterSpellcaster` check #3 both close at once, in old saves as well as new. |
| `element/monster/ElementalMonsterEvents.java` | `onLivingTick` lines 182-185 | **§1.** Remove the now-dead per-tick `tryCast` call (3 wasted validations/sec per elite mob). Leave `isEligible`, `onMobFinalizeSpawn` and the element/aura logic untouched. |
| `alignment/AlignmentWeight.java` | new `ledger()` | **§2a.** Confines each item's contribution to one ledger. No existing member changes. |
| `alignment/AlignmentManager.java` | `tally`, `onCuriosPoll`, `suppress`, `dominanceOf`, `validateEquipment`, new `stanceCache` + `getStance(pid)` + `setClientStance` | **§2/§3.** The engine. Stance from the worn set, ledgers from the active set, one gate rule, Balanced items no longer suppressed. |
| `alignment/Affinity.java` | new `isActiveUnder(AlignmentStance)`; `isBlockedBy`/`isSuppressedBy` delegate to it | **§2b/§2c.** Collapses the two divergent rules into one (Invariant 1). |
| `alignment/PlayerAlignmentData.java` | `setScores` (+ stance field/accessor) | **§3.** `currentPath` derived from stance so the readout matches the gate. |
| `network/SyncAlignmentPacket.java` | encode/decode/ctor + getter | **§5.** One stance byte so the client can show CONTESTED. |
| `client/ClientPacketHandler.java` | `handleSyncAlignment` | **§5.** Mirror the stance into `AlignmentManager.setClientStance`. |
| `client/tooltip/ModTooltips.java` | `appendAlignmentAdvice` | **§3/§5.** Show the stance and the per-ledger shortfall ("Dark 3 / 8") instead of only `Eff. Diff`. Must keep the `isSuppressedBy(dom)` call shape or update `theWarningTextIsLocalised`. |
| `item/ArtifactItem.java` | new `getDropRule` → `ALWAYS_KEEP` | **§4.** Covers all 37 `ArtifactItem::new` registrations. **Do not add `canUnequip`.** |
| `item/RelicItem.java` | new `getDropRule` → `ALWAYS_KEEP` | **§4.** Covers all 23 `RelicItem::new` registrations. **Do not add `canUnequip`.** |
| `src/main/resources/assets/duality/lang/en_us.json` | new keys | **§3/§5.** Stance names, ledger labels, the CONTESTED explanation, the new rejection strings. |

## D2 — Files to add

| File | Purpose |
|---|---|
| `alignment/AlignmentStance.java` | The four-valued stance plus `of(light, dark)` and `toDominance()`. One file, ~30 lines (AD2). |
| `client/gui/AlignmentInventoryOverlay.java` | **§5.** `@Mod.EventBusSubscriber(modid, value = Dist.CLIENT)` on the FORGE bus, `ScreenEvent.Render.Post`, filtered to `InventoryScreen`. Reads `AlignmentManager` + `PlayerAlignmentData` (already client-side), positions from `getGuiLeft()/getGuiTop()/getXSize()/getYSize()`, draws with the `BalanceGaugeHudOverlay` idiom (AD5). |
| `src/test/java/com/ember/duality/element/monster/MonsterSkillLockoutTest.java` | **§1.** Pins that `isMonsterSkillUser` is false for every input and that `NO_SPELLCASTING_PERMISSION` is the rejection. |
| `src/test/java/com/ember/duality/alignment/AlignmentLedgerTest.java` | **§2/§3.** The ledger arithmetic, the stance table, the rarity ladder per path, and the five worked examples as executable cases. |
| `src/test/java/com/ember/duality/alignment/ThreeWayExclusionTest.java` | **§3.** The exhaustive theorem: no loadout activates a Light, a Dark and a Balanced item at once. |
| `src/test/java/com/ember/duality/item/CurioDeathRetentionTest.java` | **§4.** Source/behaviour test: both classes return `ALWAYS_KEEP` and neither overrides `canUnequip`. |

## D3 — Files that must **NOT** be modified

| File / area | Reason |
|---|---|
| `artifact/effect/ArtifactEffectRegistry.java` and every relic profile | AD3. Sixty authored weight literals stay as written; `ledger()` normalises at tally time. Editing them is 60 chances to fat-finger a number, and the authored 3 → 5 → 8 ladders are already correct. |
| `element/ElementalMonsterCapability.java` | The persisted `TAG_SPELLCASTER` field must keep round-tripping so existing saves load cleanly; AD1 makes the flag inert rather than absent. |
| `element/monster/ElementalMonsterApi.java` — `hasSpellcastingRarity`, `SPELLCASTING_TIERS` | `ElementalMonsterRarityGateTest` asserts the tier predicate directly. Leave it intact and passing. |
| `element/skill/ElementSkillExecutor.java` | Its guard already denies anything that fails both predicates. Changing it would duplicate the rule in two places. |
| `element/ai/skill/ElementAiSkillCaster.java` | Already closed by `isSkillUser`. |
| `element/monster/ElementalMonsterSpellcaster.java` | Check #3 already routes to `NO_SPELLCASTING_PERMISSION`. `MonsterCooldownScalingTest` asserts `CastRejection.values().length == 10`; do not add or remove a constant. |
| `item/TheCallOfGodItem.java` | Its `canUnequip` → `false` is the half of the precedent that must **not** be generalised (AD4). |
| `curios/CuriosSetup.java`, `data/curios/tags/items/*` | Slot registration and membership are unrelated to drop rules and to alignment. |
| `armor/DualityArmorItem.java` | Armour is explicitly never alignment-gated; leave it that way. |
| `alignment/DualityStateResolver.java` | The mod's only exhaustive `switch (dominance)`. AD2 keeps `Dominance` at three values precisely so this file needs no edit. |
| `element/ElementMatchupCalculator.java`, `item/AethernoxBowItem.java`, `command/DebugCommands.java` | If-chains and plain reads over `Dominance`; unaffected by a derived four-valued stance. |
| `CuriosPoller.java` | `deactivationIsImmediateNotPolled` greps its exact call shape. The two-pass contract stays; only `AlignmentManager`'s internals change. |
| All 14 `RenderGuiOverlayEvent` overlays, incl. `BalanceGaugeHudOverlay` | §5 adds a new screen-scoped subscriber; it must not alter the HUD overlays or their `mc.screen != null` bail-out. |
| ~~`alignment/AlignmentRequirement.java`, `AlignmentValidator.requirements`~~ | Dead parallel system, since deleted (OQ3 resolved). Listed here to record that it was deliberately removed rather than left dormant. |

## D4 — Files to read but expected unchanged

`alignment/AlignmentAudit.java` (natural home for a startup audit of the new ledger invariant — see
Task 5), `alignment/AlignmentEvents.java`, `alignment/AlignmentType.java` (only reached through
`setScores`), `equipment/EquipmentProfile.java`, `equipment/EquipmentProfileLookup.java`,
`equipment/EquipmentRarity.java`, `capability/DualityCapability.java` (reads `getItemCounts`, calls
`refreshImmediate`; no alignment persistence).

---

# E. State / Data Flow

## E1 — Equipment → alignment → validation → equip decision → UI

```
[ SERVER ]

  player equips / unequips a curio
        │
        ├─ Curios calls ArtifactItem.canEquip / RelicItem.canEquip   (pre-equip veto)
        │     └─ EquipmentProfileLookup.find(itemKey)
        │           └─ AlignmentManager.isEquippable(uuid, profile)
        │                 └─ validateEquipment(uuid, profile)
        │                       ├─ (1) affinity.isActiveUnder( getStance(uuid) )   ← compatibility
        │                       └─ (2) ledger(affinity) >= required(rarity)        ← investment
        │
        └─ CurioChangeEvent → AlignmentValidator.onCurioChange
              ├─ on rejection: notifyIncompatible(...)   message + 2 sounds, stack untouched
              └─ AlignmentManager.refreshImmediate(player)
                    └─ CuriosPoller.refresh(player)          ← also runs every 40 ticks
                          │
                          ├─ equipped = scanAll(player)                    (a Set of ids)
                          │
                          ├─ feed("alignment") → AlignmentManager.onCuriosPoll(player, equipped)
                          │     ├─ wornLedgers = tally(equipped)           via AlignmentWeight.ledger()
                          │     ├─ stance      = AlignmentStance.of(worn.light, worn.dark)
                          │     ├─ stanceCache.put(uuid, stance)
                          │     ├─ active      = suppress(equipped, stance)
                          │     ├─ activeCache.put(uuid, active)
                          │     ├─ counted     = tally(active)
                          │     ├─ dominanceCache.put(uuid, stance.toDominance())
                          │     ├─ strain      = max(0, |L − D| − B)
                          │     ├─ data.setItemCounts(...) ; data.setScores(L, D, B, strain)
                          │     ├─ if (inCombat && path changed) post AlignmentEvents.AlignmentChanged
                          │     └─ ModNetwork.syncAlignment(player, data, dominance, stance)
                          │
                          ├─ active = AlignmentManager.activeEquipment(uuid, equipped)   (fails open)
                          ├─ feed("equipment")  → EquipmentEffectEngine.onEquipmentPoll(player, active)
                          └─ feed("resonance")  → ResonanceManager.onCuriosPoll(player, active)

[ NETWORK ]  SyncAlignmentPacket  →  PacketDistributor.PLAYER
             { playerId, L, D, B, strain, lightItems, darkItems, balanceItems,
               Dominance, AlignmentType, AlignmentStance ← new }

[ CLIENT ]

  ClientPacketHandler.handleSyncAlignment
        ├─ PlayerAlignmentData.setScores / setItemCounts     (same static maps as the server)
        ├─ AlignmentManager.setClientDominance(...)
        └─ AlignmentManager.setClientStance(...)             ← new
              │
              ├─ ScreenEvent.Render.Post + InventoryScreen → AlignmentInventoryOverlay   (§5, new)
              ├─ ItemTooltipEvent → ModTooltips.appendAlignmentAdvice                    (existing)
              └─ RenderGuiOverlayEvent.Post → BalanceGaugeHudOverlay etc.                (unchanged)
```

**Read the flow for the reported bug:** the only edited node is `tally`'s use of `ledger()` plus the
stance node replacing the Dominance node. Every arrow, every event, every consumer and the poll cadence
are as they are today.

**Refresh triggers** (all already wired, none added): the 40-tick poll; `CurioChangeEvent`;
`PlayerLoggedInEvent`; `PlayerRespawnEvent`; `PlayerChangedDimensionEvent`; plus `DualityCapability`'s
two `refreshImmediate` calls. `PlayerLoggedOutEvent` clears all four caches.

## E2 — Player death → drop processing → Curios → respawn → items still equipped

```
player dies (any DamageSource: mob, fall, /kill, void, dimension hazard)
        │
        ├─ LivingDeathEvent
        │     └─ AlignmentManager.onPlayerKill  (killer's combat timer only; no drop logic)
        │
        ├─ vanilla Inventory.dropAll()  →  main / armour / offhand contents drop
        │        ← UNCHANGED. Normal inventory behaviour is untouched by this plan.
        │
        └─ Curios death handler  (server-side, inside the Curios mod)
              ├─ keepCurios = "DEFAULT"  → consults the keepInventory gamerule
              └─ per stack: ICurio.getDropRule(slotContext, source, looting, recentlyHit, stack)
                    ├─ ArtifactItem  → ALWAYS_KEEP   ← NEW; overrides the gamerule for these items
                    ├─ RelicItem     → ALWAYS_KEEP   ← NEW
                    ├─ TheCallOfGodItem → ALWAYS_KEEP  (unchanged)
                    └─ everything else → DEFAULT      (unchanged: element charms, books, rings, …)
        │
        ├─ PlayerEvent.Clone (respawn)  → Curios copies retained slot contents to the new player
        │
        └─ PlayerEvent.PlayerRespawnEvent
              └─ AlignmentManager.onPlayerRespawn → refreshImmediate → CuriosPoller.refresh
                    └─ ledgers, stance, active set and the client packet are all rebuilt from the
                       retained items, so the UI is correct on the first frame after respawn
```

**Why this is the smallest safe change.** `DropRule` is consulted *only* by Curios' death handler.
`canUnequip` is consulted *only* by the slot UI on extraction. Overriding the first and not the second
gives exactly "survives death, still removable by hand" (AD4). No `PlayerDropsEvent` subscriber, no
`LivingDropsEvent` filtering, no keepInventory manipulation, no NBT flags, and no interaction with the
existing `MobRarityLoot` mob-loot handler.

**Edge cases, all covered by the same mechanism** because `getDropRule` is per-stack and
source-agnostic: `/kill`, void death, lava, dimension transit death, PvP (`recentlyHit` and
`lootingLevel` are ignored by an `ALWAYS_KEEP` return), death with a full inventory, and death in
hardcore. Multiplayer is unaffected: the decision is made server-side inside Curios, per player, with
no shared state — and `keepCurios` remains a server config the operator can still see and reason about.

**One behaviour explicitly *not* changed:** with `keepInventory` **on**, Curios already keeps
everything, so this override is a no-op there. With `keepInventory` **off**, only Relics and Artifacts
are rescued; the rest of the player's curios and their whole inventory still drop.

---

# F. Testing Strategy

Runner: JUnit Jupiter 5.10.2, already configured (`build.gradle:142`, `useJUnitPlatform()` at 205-207).
Command: `./gradlew test`. 148 test files exist today. Everything below is headless — the alignment
engine is pure static arithmetic over a `Set<ResourceLocation>`, and the existing
`AlignmentActivationTest` already registers synthetic profiles through
`ArtifactRegistry.clear()` / `ArtifactProfile.builder()`, which is the fixture pattern to reuse.

## F1 — Existing tests: exact impact

Assessed line by line rather than assumed. **Four assertions across two files change; everything else
must stay green untouched.**

| Test | Verdict |
|---|---|
| `AlignmentActivationTest.compatibleItemIsActive` | passes unchanged |
| `…opposingSidesAreSuppressed` | passes unchanged (pole-vs-pole is unaffected) |
| `…neutralAndUnmanagedItemsAreNeverSuppressed` | passes unchanged |
| `…activationReachesAFixedPointInOnePass` (216 loadouts) | **passes unchanged** — see the C3 table; CONTESTED → `Dominance.BALANCED` preserves the asserted equality |
| `…suppressionOnlyEverRemoves` | passes unchanged |
| `…suppressionDoesNotChangeWhatCanBeEquipped` | assertions all pass; its comment ("a separate and wider rule") becomes stale and should be rewritten to say the two rules have merged |
| `…nothingEjectsDropsOrMovesAnEquippedItem` | passes unchanged — **must never be weakened** |
| `…noAlignmentCodeWritesToACuriosSlot` | passes unchanged — **must never be weakened** |
| `…deactivationIsImmediateNotPolled` | passes unchanged, provided `CuriosPoller`'s call shape is untouched |
| `…theWarningTextIsLocalised` | greps `ModTooltips` for the literal `isSuppressedBy(dom)`; keep that call shape or update this test in the same commit |
| `…incompatibleItemHasZeroGameplayEffect` | **FAILS by design.** Asserts a Balanced item goes inert under LIGHT — defect (c). Rewrite to assert it stays active, and move the "zero gameplay effect" property onto a genuinely inert item (a Dark item under LIGHT). |
| `…balancedItemIsSuppressedOffBalanceInBothDirections` | **FAILS by design.** Replace with `balancedItemStaysActiveUnderEitherPole`. |
| `…switchingBackRestoresTheEffect` | **FAILS by design** (same premise). Rewrite around a pole item, where restore-on-unequip is still the real behaviour. |
| `…suppressedItemsContributeNothingToTheScores` | second assertion **FAILS by design**; keep the property, express it with a Dark item under LIGHT. |
| `…tooltipWarnsExactlyWhenSuppressed` | **2 of 12 assertions flip**: `BALANCED.isSuppressedBy(LIGHT)` and `…(DARK)` become `false`. The other ten are unchanged. |
| `AlignmentGatingAndSyncTest.testRarityThresholdLadder` | expected to pass unchanged (it drives a single pole's score up the 0/8/16/24 ladder); verify how it injects state |
| `…testDominanceRejection` | passes unchanged — a RARE Dark item under LIGHT dominance is still rejected with "soul rejects the darkness" |
| `…testSelfBootstrappingPrevention` | passes unchanged — and becomes *more* true: with `ledger()` there is no way to bootstrap a pole from Balanced gear |
| `…testSyncAlignmentPacketCodec` | **needs the new stance field** added to the round-trip: 2 mechanical lines |
| `ElementalMonsterRarityGateTest` | passes unchanged — `hasSpellcastingRarity` is deliberately left intact |
| `MonsterCooldownScalingTest` | passes unchanged — asserts `CastRejection.values().length == 10`; no enum constant is added or removed |
| `ElementalMonsterSpellMatchTest` | passes unchanged — `matchesElement` is untouched |
| everything referencing `isSkillUser` / `isMonsterSkillUser` | **none exists** (grep-confirmed across all 148 files), so §1 breaks nothing |

## F2 — Alignment: new tests

**Ledger arithmetic** (`AlignmentLedgerTest`)
- `ledger()` for each factory: `light(8)` → (8,0,0); `dark(12)` → (0,12,0); `balanced(4,8)` → (0,0,8);
  `of(4,0,8)` → (0,0,8); `of(0,6,6)` → (0,0,6); `NONE` → NONE.
- Balanced items never move L or D: for every Balanced profile in the real registry, `tally({item})`
  yields `light == 0 && dark == 0`.
- Additivity and order-independence: `tally({a,b}) == tally({b,a})`, and equals the component sums.
- Duplicate collapse: a `Set` containing the same id twice contributes once (already guaranteed by
  `scanAll`, worth pinning).

**Stance table** — one assertion per row of the C0 table, plus the boundaries: `(1,0)` → LIGHT,
`(0,1)` → DARK, `(0,0)` → BALANCE, `(1,1)` → CONTESTED, `(8,8)` → CONTESTED,
`(9,8)` → LIGHT. Plus `toDominance()` for all four.

**Pure builds** — pure Light, pure Dark, pure Balance: correct stance, correct single non-zero ledger,
every worn item active, `strain` correct.

**Mixed builds** — `BALANCE + DARK` and `BALANCE + LIGHT`: stance follows the pole; **the Balanced
items are active**; B is non-zero and L-or-D is non-zero; strain falls as B rises.

**Light + Dark** — the second pole is refused at equip time at COMMON, RARE and EPIC alike, with the
thematic message; if forced into the worn set, exactly one pole is inert.

**Three-way exclusion** (`ThreeWayExclusionTest`) — the theorem, exhaustively: build every loadout of
up to four items drawn from {L-item, L-item2, D-item, D-item2, B-item, B-item2, neutral, unmanaged} and
assert that `resolveActive` never contains an active Light item **and** an active Dark item **and** an
active Balanced item simultaneously. This is the machine-checkable form of requirement §3.

**Threshold boundaries** — for each of LIGHT / DARK / BALANCE and each rarity rung, assert refusal at
`required − 1` and permission at exactly `required`: 7/8 for RARE, 15/16 for EPIC, 23/24 for LEGENDARY,
31/32 for MYTHIC. Plus COMMON and UNCOMMON permitted at 0.

**The authored ladders climb** — with real registry ids, not synthetic ones:
`ashen_cinder`(3) + `grave_token`(5) → D = 8 → `gravewake_censer` RARE permitted;
`dawn_ember`(3) + `pilgrims_charm`(5) → L = 8 → `reliquary_candle` RARE permitted;
`twin_coin`(3) + `equinox_compass`(5) → B = 8 → `concord_seal` RARE permitted. These three assertions
turn the authored design-intent comments into tests.

**The five worked examples from §C4**, each as one test walking the same steps and asserting the same
table, including *Example 1 step 3 must be REFUSED* — the regression test for the reported bug.

**Add/remove equipment** — removing an item subtracts exactly its ledger; removing a Balanced item
never changes stance and never changes pole eligibility (Example 5); an item that goes inert loses its
score contribution but stays in the worn set (`suppressionOnlyEverRemoves` generalised).

**Server-side / multiplayer** — two UUIDs in the static maps do not interfere: interleave polls for two
synthetic players with opposite builds and assert each reads its own stance, ledgers and active set;
`onPlayerLoggedOut` clears all four caches for one UUID and leaves the other intact. Assert
`activeEquipment(unknownUuid, fallback)` still fails **open** (returns the fallback), because a player
whose first poll has not run must not lose every effect.

## F3 — Mob skills

- `isMonsterSkillUser` returns `false` for a mob with the spellcaster flag set, for an EPIC mob, for a
  LEGENDARY mob, and with `enable_elemental_monsters` both on and off (null-guarded config read).
- `isSkillUser` still returns `true` for a `Player` — **players are unaffected**.
- `ElementalMonsterSpellcaster.validate` returns `CastRejection.NO_SPELLCASTING_PERMISSION` for a
  flagged mob, and `CastRejection.values().length` is still 10.
- `hasSpellcastingRarity(ThreatTier)` keeps its current answers (EPIC/LEGENDARY true; COMMON, UNCOMMON,
  RARE, GODLIKE false) — the tier predicate survives so the capability keeps round-tripping.
- Non-hostile and non-mob entities are unaffected: `isEligible` still excludes non-`Enemy` entities,
  `EnderDragon` and `WitherBoss`, and nothing about element assignment, auras, distance scaling or
  `MobRarity` loot changes.
- Manual/in-game check: spawn an EPIC elemental mob, confirm it still melees, still applies its
  elemental affliction on hit, still shows its elite indicator — and never casts. Confirm the
  `[ElementSkillGuard]` WARN line does **not** spam the log (this is why the dead `tryCast` call is
  removed rather than left to fail validation three times a second).

## F4 — Death

- `ArtifactItem.getDropRule(...)` and `RelicItem.getDropRule(...)` return `DropRule.ALWAYS_KEEP` for a
  representative stack, for every `DamageSource` shape reachable in a unit test, and independently of
  `lootingLevel` / `recentlyHit`.
- Neither class overrides `canUnequip` — assert via reflection (`getDeclaredMethod` throws
  `NoSuchMethodException`) so the guarantee cannot be silently lost, mirroring the source-grep style
  already used by `noAlignmentCodeWritesToACuriosSlot`.
- `TheCallOfGodItem` still overrides both — the precedent is unchanged.
- In-game, `keepInventory` **off**: die by mob, by `/kill`, by void, by lava, and in another dimension →
  Relics and Artifacts are still in their Curios slots after respawn; the rest of the inventory dropped
  normally; element charms and other curios dropped normally.
- In-game: after respawn, open the Curios UI and remove a Relic by hand — it must come out normally.
- In-game, `keepInventory` **on**: no change in behaviour (the override is a no-op).
- Dedicated server: same checks, plus confirm the retained items are present after a
  disconnect/reconnect cycle following the respawn.

## F5 — UI

- Values match the server: after a poll, the numbers drawn equal `PlayerAlignmentData`'s fields.
- Updates on equipment change: equip and unequip a Relic with the inventory **open** — the bar changes
  within one tick (`CurioChangeEvent` → `refreshImmediate` → packet), not after 40 ticks.
- Updates after death/respawn: the bar is correct on the first frame the inventory is opened after
  respawn (guaranteed by the `PlayerRespawnEvent` → `refreshImmediate` path in E2).
- Client/server sync: with two players on a dedicated server, each sees only their own figures
  (`SyncAlignmentPacket` is `PacketDistributor.PLAYER`).
- Renders correctly at GUI scale 1, 2, 3, 4 and Auto; with the recipe book open and closed (the panel
  shifts `leftPos`, which `getGuiLeft()` accounts for); and in the creative inventory (which is a
  different screen class — the filter is `instanceof InventoryScreen`, so the bar is absent there;
  decide and document rather than leave it accidental).
- Does not intercept clicks, does not shift any vanilla slot, and does not draw over the hotbar or the
  crosshair (`13_UI_UX.md` non-negotiable).
- Accessibility: every segment carries a text label and a number, so the readout survives with colour
  removed (`13_UI_UX.md`: "Critical information must never be conveyed through colour alone").
- CONTESTED renders a distinct, explanatory line rather than silently looking like BALANCE.

---

## F6 — §5 Alignment bar: concrete design proposal

Width matches the vanilla panel (176 px) and the block sits in the margin below it. Three ledger rows,
because the model has three ledgers — the bar *is* the model, which is what makes it self-explaining.

```
        ┌──────────────────────────────────────────────┐
        │            vanilla inventory panel           │   getGuiLeft(), getGuiTop()
        │                   176 × 166                  │
        └──────────────────────────────────────────────┘
          DARK                              strain 0        ← stance, left; strain, right
          Light    ▏░░░░'░░░░'░░░░'░░░░       —  inert      ← dimmed: not active under DARK
          Dark     ▏████████'████████'░░░░   16   EPIC      ← purple; filled to 16 of 32
          Balance  ▏████████'████████'░░░░   16   EPIC      ← white/gold
                     ↑        ↑        ↑
                     8       16       24                    ← rung ticks: RARE / EPIC / LEGENDARY
```

- **Every bar is scaled to 32 (MYTHIC)** so the three rows are directly comparable and the rung ticks
  land in the same place on each — the player learns one ruler, not three.
- **Rung ticks at 8 / 16 / 24** are drawn as 1 px separators, so "am I past EPIC on this path" is a
  glance, not arithmetic. The rung label on the right (`RARE` / `EPIC` / …) names the highest rung
  currently cleared.
- **The inert pole is dimmed and labelled `inert`**, not hidden. Hiding it is what makes the current
  system feel arbitrary; showing it dead next to the reason is the entire answer to "why can't I equip
  this Light item?".
- **Colours per `13_UI_UX.md`:** Gold = Light, Purple = Dark, White/Gold = Balance. Every row also
  carries its name, its number and its rung in text, so nothing depends on colour alone.
- **`strain`** is `max(0, |L − D| − B)`, labelled in words, so "how is this Balanced Artifact affecting
  me?" has a number that visibly falls when Balance rises.
- **CONTESTED** replaces the stance word with `CONTESTED` and dims **both** pole rows, with a one-line
  explanation from `en_us.json` rather than leaving the player to guess.
- Interpolate the fill widths (`LERP_SPEED_IDLE = 0.12f`, as `BalanceGaugeHudOverlay` does) so nothing
  snaps — `13_UI_UX.md`: "nothing snaps, everything interpolates".
- Total height ≈ 4 rows × 9 px ≈ 36 px. If `guiTop + ySize + 36` exceeds the window height at a large
  GUI scale, flip the block **above** the panel rather than clipping it; if there is no room either way,
  draw nothing rather than overlap the panel.

The five questions the brief lists, answered from this one block: *"How much Dark alignment do I
currently have?"* → the Dark row's number. *"Why can I equip this Dark item?"* → the Dark fill is past
the rung tick the item needs. *"Why can't I equip this Light item?"* → the Light row says `inert`, and
the stance word says why. *"What is my current balance?"* → the Balance row plus `strain`. *"How is this
Balanced Artifact affecting me?"* → it is the Balance row's fill, and the `strain` figure it is holding
down.

---

# G. Migration / Compatibility

## G1 — There is no alignment data to migrate

Verified, and it is the single most load-bearing fact in this section: **alignment is never persisted.**

- `PlayerAlignmentData` lives only in `AlignmentManager`'s static `ConcurrentHashMap`s.
- `onPlayerLoggedOut` removes the player's entry from all four maps.
- `onCuriosPoll` recomputes every field from the worn set on every poll.
- `capability/DualityCapability.java` — the mod's persisted player capability — contains exactly three
  alignment references: one `AlignmentManager.getItemCounts(...)` read and two `refreshImmediate(player)`
  calls. It **writes no alignment field to NBT**.
- There is no `alignment` key in any `serializeNBT` in the mod.

So on the first poll after login under the new build, every player's ledgers, stance and active set are
recomputed from the same authored weights they already have equipped. **No data migration, no version
field, no upgrade path, no save-format change.**

## G2 — Existing equipped items may become retroactively "unearned"

This is the one real compatibility consequence, and it is a *gameplay* one, not a data one. A player who
today wears two Balanced EPICs and a RARE Dark artifact obtained through the bug will, after the change,
have `D = 8` from the Dark artifact alone — which happens to still satisfy RARE. But a player who
unlocked an **EPIC** Dark item off inflated Balanced score will find `D` well short of 16.

**Requirements are checked at equip time only** (Q10), so nothing is confiscated, nothing is ejected and
nothing drops. The item stays in its slot and stays active as long as its *stance* is compatible. It
simply cannot be re-equipped after being taken off until the ledger is earned. That is the gentlest
possible landing and it needs no code: it is what the existing architecture already does.

Worth deciding explicitly (Open Question 4): whether to say so in the changelog, since a player who
unequips such an item and cannot put it back will otherwise read it as a bug.

## G3 — Existing worlds keep casting mobs unless the read predicate is the gate

Already covered by AD1 and repeated here because it is a compatibility fact: `TAG_SPELLCASTER` is
persisted, so every EPIC/LEGENDARY elemental mob in an existing save has `spellcaster = true` on disk.
Flipping `isMonsterSkillUser` makes the flag inert on load; the NBT still round-trips, so no save is
invalidated and no capability read fails. Reverting the change would restore the old behaviour exactly —
the flag is not destroyed.

## G4 — Items already on the ground / already lost

`getDropRule` is evaluated at death time, so it has no retroactive effect. Relics and Artifacts lost to
deaths before the update stay lost; there is no recovery mechanism and this plan does not add one.

## G5 — Network and config compatibility

- `SyncAlignmentPacket` gains one byte. Client and server must be the same mod version, which is already
  true for a `SimpleChannel` with a protocol version — no cross-version handshake to worry about.
- `Dominance` keeps its three constants and its ordinals, so nothing else on the wire moves (AD2).
- `curios-server.toml` is **not** modified. `keepCurios = "DEFAULT"` stays as it is; the per-item
  `DropRule` overrides it for exactly the two item classes. An operator who deliberately set
  `keepCurios = "OFF"` to force drops will find Relics and Artifacts still kept — worth one line in the
  changelog, and it is the behaviour the brief asked for.
- No `ElementConfig` key is added, removed or renamed, so existing `duality-common.toml` files load
  unchanged. `enable_elemental_monsters` keeps its current meaning for element assignment, auras and
  distance scaling; it just no longer has a casting behaviour to gate.

---

# H. Implementation Order

## H1 — Dependency graph

```
   Task 1  mob skill lockout ──────────────┐   (independent of everything)
   Task 2  death retention ────────────────┤
                                           │
   Task 3  AlignmentWeight.ledger()        │   ← fixes defect (a); the reported bug closes here
        │                                  │
        └── Task 4  AlignmentStance +       │   ← fixes defects (b) and (c); mixed builds work here
            one-rule gate                  │
                 │                          │
                 ├── Task 5  Balanced ladder + path/stance coherence
                 ├── Task 6  exclusion theorem + startup audit
                 └── Task 7  stance on the wire
                          ├── Task 8  tooltip
                          └── Task 9  inventory bar
```

**Safe to run in parallel:** Tasks 1, 2 and 3 touch disjoint files. Tasks 8 and 9 both depend only on
Task 7 and touch disjoint files.
**Must be sequential:** 3 → 4 → {5, 6, 7}; 7 → {8, 9}.

## H2 — Why this order

**Tasks 1 and 2 first** because they are the two changes with no dependency on the alignment work, the
smallest diffs in the plan, and the highest confidence: neither breaks a single existing test. Shipping
them first means the balance complaint and the item-loss complaint are both fixed before the larger
change starts, and if the alignment work is paused for review, those two are already banked.

**Task 3 before Task 4** because Task 3 alone fixes the user's reported bug (Balanced gear can no longer
buy a Dark item) and leaves the system in a coherent, playable state: pure builds all work, and Balanced
items behave exactly as they do today. Task 4 then flips Balanced items from inert to active under a
pole, which is the *behavioural* change players will notice. Separating them means the diff that changes
gameplay and the diff that fixes the exploit can be reviewed, tested and if necessary reverted
independently.

**Task 6 after 5** rather than with 4, so the exclusion theorem is asserted against the finished rule set
rather than a half-migrated one. It is the test that proves requirement §3, so it should be the last word
on the engine.

**Task 7 before 8 and 9** because both surfaces read the stance, and there is no point drawing a
CONTESTED row the packet cannot deliver.

**Task 9 last** because it is the only task whose acceptance criteria need a running client, and because
its design (F6) is the part most likely to change after the model is seen working.

## H3 — Task index

Full task cards — description, acceptance criteria, verification, dependencies, files, scope — are in
`tasks/todo.md`. Ordered index:

### Phase 1 — Independent hardening
- [x] **Task 1** — Hostile mob elemental skill lockout — done; `MonsterSkillLockoutTest` (11 tests) pins
      the predicate, the two consult sites, the dead per-tick driver and the untouched spawn grant
- [x] **Task 2** — Relics and Artifacts survive death, stay removable — done;
      `CurioDeathRetentionTest` (9 tests) pins ALWAYS_KEEP, the absent `canUnequip`, and the
      unchanged equip gate
- [x] **Checkpoint 1** — both fixes verified; full suite green

### Phase 2 — Alignment engine
- [x] **Task 3** — Single-ledger weights (`AlignmentWeight.ledger()`)
- [x] **Task 4** — `AlignmentStance`, one-rule gate, Balanced items stay active
- [x] **Task 5** — Balanced rarity ladder + path/stance coherence
- [x] **Task 6** — Three-way exclusion theorem + startup ledger audit — `ThreeWayExclusionTest`
      (11 tests) replays the two rules over all 64 loadout compositions and matches the engine
- [x] **Checkpoint 2** — the five §C4 examples reproduce exactly; full suite green

### Phase 3 — Sync and explanation
- [x] **Task 7** — Stance on the wire — `AlignmentSyncLifecycleTest` (12 tests) proves the client
      recovers all four stances from the ledger totals alone across a 9×9 grid
- [x] **Task 8** — Tooltip states the ledger, the shortfall and the stance —
      `EquipRejectionFeedbackTest` (20 tests)
- [x] **Checkpoint 3** — a player can read the reason for every accept and refusal from the tooltip alone

### Phase 4 — UI
- [x] **Task 9** — Alignment bar below the inventory — `AlignmentInventoryOverlayTest` (176 lines)
- [x] **Checkpoint 4 / Complete** — all five brief questions answerable at a glance

### Phase 5 — Loot, spawn rate and the acquisition economy (items 5-8 of the rework brief)
- [x] **Task 10** — Call of God defect pair: `CallOfGodSavedData.save()` now writes the field rather
      than an unconditional `true`, and the relic is granted and marked in the same branch so the
      one-per-world rule holds within the session, not only across restarts. The one-per-world gate
      itself is authored design and is kept.
- [x] **Task 11** — Warden Depths spawn rate reduced: `DUNGEON_SPACING` 80 → 128,
      `DUNGEON_SEPARATION` 30 → 48 (one dungeon per 16,384 chunks — a 2.56× reduction, ~24 per
      10,000×10,000 explored area instead of ~61). The structure set's 8/7 is the shard grid and is
      untouched; `WardenDepthsShardingTest` still pins it.
- [x] **Task 12** — Light/Dark Piece secondary route: both pieces added to the first (always-rolled)
      pool of the warden_depths common (w8), deep (w6) and rare (w6, 1-2 count) tables; measured
      ~5.75 of each polarity per full dungeon clear, so an armour set (16) is ~2.8 clears instead of
      ~18 ancient cities of vanilla-chest rolls. The vanilla rates are unchanged. Both piece items
      now stack to 16 — they are bulk crafting currency, and `stacksTo(1)` was pure inventory friction.
- [x] **Task 13** — `WardenDepthsLootEconomyTest` (11 tests): pins the 128/48 grid, the
      structure-set-is-not-the-rarity-leaver separation, the piece route's presence/level/contribution,
      the untouched vanilla rates, the boss chest's identity, and the two Call-of-God fixes.

---

# I. Risk Register

| # | Risk | Impact | Likelihood | Prevention |
|---|---|---|---|---|
| R1 | Existing elemental mobs become trivially easy; the elite tier loses its identity | Med | High | Casting is only one of an elite's traits — health/damage/armour distance scaling, the elemental affliction on hit, auras and `MobRarityLoot` all remain. Verify in game (F3) that an EPIC mob still feels like an elite. If it does not, the follow-up is to strengthen the *non-skill* traits, not to reopen casting. |
| R2 | `[ElementSkillGuard]` WARN spam after the lockout | Low | High **if only** the predicate is flipped | Task 1 removes the dead `tryCast` call in the same commit. Verify the log is clean over several minutes with elites nearby. |
| R3 | Some other caller grants mob casting that the audit missed | High | Low | Grep-verified: `isMonsterSkillUser` has exactly two references and `tryCast` exactly one caller. Task 1's acceptance criteria re-run those greps as a check, not as an assumption. |
| R4 | `getDropRule` → `ALWAYS_KEEP` accidentally blocks manual removal | High | Low | AD4: `canUnequip` is deliberately not overridden, and Task 2's test asserts by reflection that it is absent. Plus an explicit in-game removal check. |
| R5 | Relics surviving death removes the death penalty and trivialises progression | Med | Med | This is the brief's explicit requirement, so it is accepted rather than mitigated — but flag it: the rest of the inventory, all other curios and all XP still drop. Worth revisiting the *other* penalties if death starts to feel weightless. |
| R6 | An operator relying on `keepCurios = "OFF"` finds Relics kept anyway | Low | Low | Per-item `DropRule` outranks the config by design. Documented in G5 and in the changelog. |
| R7 | Changing `tally()` silently alters some other consumer of the scores | High | Med | `getLightScore`/`getDarkScore`/`getBalanceScore`/`getEffectiveDiff` consumers must be enumerated **before** Task 3 lands (its first acceptance criterion). Known: `validateEquipment`, `ModTooltips`, `SyncAlignmentPacket`, `DebugCommands`. `getItemCounts` — which feeds corruption cleansing, ally healing and Sacred Ground scaling — is **not** affected: item counts key off `affinity()`, which `ledger()` does not change. |
| R8 | Balanced items becoming active under a pole makes `BALANCE + pole` the new dominant build | Med | Med | It is meant to be *viable*, not *best*. Before Task 4 lands, list what the Balanced artifacts actually grant via `EquipmentEffectEngine`; if the union of a full Balanced set plus a full pole set is stronger than two full pole sets, the numbers need tuning — a content decision, tracked separately. `ENGINEERING_PRINCIPLES.md` §3. |
| R9 | `currentPath` deriving from stance changes `AlignmentChanged` firing behaviour | Med | Med | Task 5 must enumerate `AlignmentEvents.AlignmentChanged` subscribers first and assert the event still only fires in combat on a genuine change. If a subscriber depends on the old `diff <= 15` semantics, keep `AlignmentType.fromScores` as-is and add the stance as a separate field instead. |
| R10 | `CONTESTED` leaks into normal play through a path the audit missed | Med | Low | It requires `L == D > 0`, which the equip gate refuses to create. Task 6's exhaustive sweep asserts no reachable loadout produces it from legal equips; the CONTESTED handling stays as a visible, self-healing safety net for `/give`, creative and pre-update saves. |
| R11 | The four rewritten `AlignmentActivationTest` assertions are rewritten to match the new code rather than to state the intent | High | Med | Rewrite them from §C4's worked examples — which were derived before any code changed — not from observed output. Each rewritten test keeps its original comment explaining *why* the behaviour is what it is. |
| R12 | Requiring `B ≥ required` for Balanced items contradicts the authored intent at `ArtifactEffectRegistry:456-460` | Med | High | Open Question 2. Do not decide it silently; the fallback (keep the lenient branch) is one `if` and changes nothing else in the model. |
| R13 | A player is stranded: their build is inert and they cannot tell why | High | Low | Tasks 8 and 9 exist for this. The item never moves and can always be removed (Q10, Q11), so the state is always recoverable by hand. |
| R14 | `ScreenEvent.Render.Post` draws outside the window at large GUI scales | Low | Med | F6's clamp-then-flip-then-omit rule; F5 checks scales 1-4 and Auto, with and without the recipe book. |
| R15 | The bar reads client-cached data that is stale right after login | Low | Med | `PlayerLoggedInEvent` → `refreshImmediate` already fires before the player can open a screen. `activeEquipment` fails **open** so a missing poll never blanks the player's effects; the bar must render "—" rather than "0" when no packet has arrived. |
| R16 | The inventory bar becomes clutter and violates "the best UI is the one the player does not notice" | Low | Med | It is scoped to `InventoryScreen` only — never on the HUD, never during combat, never over the crosshair. |
| R17 | The dead `AlignmentRequirement` / `requirements` map is mistaken for live rules during review or a later change | Med | Med | Resolved: deleted (OQ3). The runtime `AlignmentManager` gate is the one source of truth; no second requirement system exists anywhere in the codebase. |
| R18 | Scope creep: the alignment work pulls in resonance, the balance gauge or armour | High | Med | D3 is the contract. Armour is explicitly never gated; `DualityStateResolver` needs no edit because `Dominance` keeps three values (AD2); `CuriosPoller`'s call shape is pinned by an existing test. |

---

## Open Questions

**OQ1 — Keep `CONTESTED`, or collapse the tie into BALANCE?**
Recommended: keep it. It is one enum constant and ~6 lines, it makes `L == D > 0` explainable instead of
silently mislabelled, and it is the only way to keep the three-way build both blocked *and* legible when
commands or creative mode force it. The alternative — tie reads BALANCE — would make both poles active
in a tie, which directly violates requirement §3, so the only real alternative is "tie suppresses both
poles but is still *called* BALANCE", which is strictly less honest for the same code.

**OQ2 — Should Balanced items climb their own rarity ladder (`B ≥ required`), or keep today's lenient
branch?** Recommended: the ladder, for consistency and because the authored Balance line already climbs
3 → 5 → 8. But `ArtifactEffectRegistry:456-460` explicitly documents the leniency as deliberate ("This
line needs no 3-plus-5 arithmetic… a player who has not committed hard to one side can reach Concord Seal
directly"). This is a design call for the owner, not an implementation detail. Fallback is one `if`.

**OQ3 — Delete the dead `AlignmentRequirement` system?** It and the 13-entry `requirements` map in
`AlignmentValidator` are unreachable and document a contradictory policy. Recommended: delete, in its own
commit, after Phase 2 — not folded into any task above.

**OQ4 — Changelog wording for G2.** A player who unequips an item they unlocked through the old inflated
scores may not be able to re-equip it. Nothing is lost or moved, but it will read as a bug unless it is
stated. Needs one line of player-facing copy.

**OQ5 — Should the bar appear in the creative inventory?** `CreativeModeInventoryScreen` is a different
class, so `instanceof InventoryScreen` excludes it by default. Recommended: leave it excluded and say so,
rather than have the omission be accidental.

---

**Plan complete and implemented.** Phases 1-5 are done. Full suite, real counts:
`./gradlew test --rerun-tasks` → **163 suites / 1244 tests / 0 failed / 0 errors / 19 skipped.**

---

# J. Phase 6 — Item tiers, family identity and the build-space audit (items 10-17 of the rework brief)

## J1 — Items 10-11: the Legendary/Mythic tier rework

The audit found the Legendary relic roster already compliant with the "SIGNATURE MECHANIC, not EPIC +
MORE DAMAGE" rule — every LEGENDARY relic carries a non-ElementDamage mechanic, and every signature is
gated (condition, cooldown, state or performed trigger). Two MYTHIC relics were genuine tier defects,
and both were reworked through the existing effect infrastructure, no new engine classes:

| Relic | Was (defect) | Now (signature) |
|---|---|---|
| `origin_fragment` | BonusDamage 10.0 magic vs targets under 30% HP, 60t cooldown — the EPIC `abyssal_crown` mechanic at a bigger number | **Judgement**: a KILL on a target under 30% health marks `origin_judgement` for 100 ticks; while that state is active, all element damage is amplified 15%. A kill someone else softened pays nothing. |
| `relic_of_void` | BonusDamage 8.0 magic + Darkness effect, both gated on the *wearer* being under 50% HP — a gated damage pile | **Risk conversion**: below half health, 3.0 of the damage taken returns as healing (HealWearer, 40t cooldown). The Darkness-on-attack line is unchanged; the damage bonus is replaced by sustain, so the relic pays the wearer for not retreating. |

Godslayer's Pride's trophy arithmetic was extracted to a Minecraft-free `GodslayerRules` class
(same pattern as `LegendaryRules`/`SoulreaperRules`) so tier contracts can assert it headlessly;
`GodslayersPrideItem`'s public constants and methods now delegate to it. Values are unchanged:
2.5%/trophy, 15-trophy cap (+37.5%), +6.0 per-hit ceiling, stage thresholds {0,3,7,11,15}.

**Verification:** `LegendaryMythicTierContractTest` (6 tests) — signature present, signature gated,
MYTHIC build-defining (state or resource conversion, never a damage multiplier; `colossus` pinned as
the no-damage-line counter-example), three distinct MYTHIC weapon mechanics via `GodslayerRules`,
no overload (effect count ≤ max(2, EPIC max)), no curses on top-tier relics. Guide pages
(`relics.json`) updated to describe both reworks in player language.

## J2 — Items 12-15: family identity, held as contracts

Census findings, pinned by `EquipmentFamilyIdentityTest` (6 tests):

- **Item 12 (Relic vs Artifact):** the families are disjoint along three axes — no item is in both
  Curios tag rosters (37 artifacts / 24 relic tags, `the_call_of_god` the documented standalone);
  no artifact carries a *positive* element-typed damage percentage (the relic price anchor);
  no relic carries a curse (the artifact pricing mechanism, 8 artifacts have one). No architecture
  change was needed — the split is structural.
- **Item 13 (equipment synergy):** verified by the existing resonance suites — 5 sets, per-set
  attribute-modifier UUID isolation, ADDITION-vs-MULTIPLY_BASE correctness, bonus strings in step
  with `ResonanceBonuses`. Items are not forced into dependencies.
- **Item 14 (alignment × equipment):** every philosophy has a real roster on both sides (≥3 per
  Affinity per family — actual counts: artifacts 9 light / 12 dark / 15 balanced; relics 4/7/12).
- **Item 15 (element × alignment):** every one of the 9 elements carries an ALIGNMENT property and
  both poles are populated (5 light / 3 dark / 1 neutral); the Element Charm carries no equip gate
  while ArtifactItem/RelicItem consult `AlignmentManager.isEquippable` — ELEMENT = how you fight,
  ALIGNMENT = build philosophy, kept separate mechanically.

Items 16 (build diversity) and 17 (boss/endgame) were verified by inspection as already satisfied:
`ThreeWayExclusionTest` pins the five valid build shapes; the boss framework is untouched, which is
the correct outcome per "do not redesign unrelated bosses". No new work was required.

## J3 — Item 18: artifact evolution — deferred, with reason

**Deferred.** The brief allowed this only "if the architecture naturally supports it" and directed
an explicit deferral otherwise. The architecture does not naturally support it, on three counts:

1. **Evolution needs a state carrier the profile layer does not have.** Profiles are declarative
   and stateless; per-player acquisition state lives either in the Curios stack's NBT or in a
   player capability. The engine dispatches on `EquipmentEffect` lists bound at registration —
   there is no per-stack effect mutation path, and adding one is exactly the "new architecture"
   the brief forbade inventing for an optional item.
2. **The tier ladder already supplies the progression evolution was meant to provide.**
   COMMON→MYTHIC across both families, the authored 3→5→8 starter ladders, and the acquisition
   routes (starter ladder → crafting → Warden Depths → boss chests) give the player the
   "same slot, better item" journey. Evolution would duplicate that, not extend it.
3. **Two MYTHIC reworks just landed** (Judgement, risk conversion). Adding an evolution layer
   now would couple every future profile edit to a migration question ("what does this evolve
   into?") before the reworked tiers have even been played.

The cheapest future door, recorded so the deferral is reversible: `MarkStateEffectType` +
`EffectStateStore` already provide per-player named state with durations; an evolution trigger
would be a KILL/XP-gated state plus a craft recipe consuming the base item. That is a content
decision for a future sprint, not an architecture gap.

---

**Phase 6 complete.** Full suite after all changes:
`./gradlew test --rerun-tasks` → **166 suites / 1259 tests / 0 failed / 0 errors / 19 skipped.**

Open Questions resolved:

- **OQ1 — resolved: keep CONTESTED.** Implemented as recommended. It never travels the wire (the
  three-valued `Dominance` cannot carry it); the client reconstructs it from the ledger totals via
  `AlignmentStance.of(light, dark)` in `ClientPacketHandler.handleSyncAlignment`, which
  `AlignmentSyncLifecycleTest` proves across a 9×9 grid.
- **OQ2 — resolved: the ladder.** `requiredScore` reads the item's own ledger, Balance included
  (COMMON/UNCOMMON 0, RARE 8, EPIC 16, LEGENDARY 24, MYTHIC 32).
- **OQ3 — resolved: delete.** `AlignmentRequirement.java` is deleted; all references removed from
  code, tests and docs. One source of truth remains: the runtime `AlignmentManager` gate.
- **OQ4 — changelog wording** is folded into the final report (§ "implementation notes" for
  G2-affected players).
- **OQ5 — resolved: excluded, and documented as deliberate.** `instanceof InventoryScreen` excludes
  the creative inventory; noted in the overlay's test.

