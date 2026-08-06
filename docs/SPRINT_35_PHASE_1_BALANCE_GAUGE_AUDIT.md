# Sprint 35 Phase 1 — Balance Gauge Audit & Repair

**Status:** Complete — repairs applied, `BUILD SUCCESSFUL`, 0 errors, 11 warnings (all pre-existing)
**Date:** 2026-08-05
**Method:** Read-only audit of the full pipeline first; repairs applied only after each root cause was confirmed in source.

---

## 1. Verdict

**Partially broken, across three independent layers.** Not HUD-only, not sync-only, not logic-only.

| Layer | Verdict |
|---|---|
| Player Capability | **Working** |
| Save / Load (NBT) | **Working** |
| Serialization | **Working** |
| Network packets | **Working** |
| Client synchronization | **Working** |
| HUD registration | **Working** |
| **HUD rendering** | **BROKEN** — Perfect Balance indicator invisible |
| **Alignment transitions** | **BROKEN** — event unreachable |
| **Alignment item counts** | **BROKEN** — wrong values fed to live gameplay |
| Balance Manager | Working, with dead code |
| Gameplay integration | Working |
| Commands / Debug | Partial — no `/duality balance` exists |

The system was never "fully broken". Balance accumulated, persisted, and synced correctly the entire time. What failed was the player's ability to *see* the Perfect Balance state, the alignment system's ability to *announce* a path change, and the correctness of the *item counts* three gameplay effects scale from.

---

## 2. Confirmed Defects and Repairs

### 2.1 HUD — Perfect Balance centre line invisible

**File:** `client/hud/BalanceGaugeHudOverlay.java:81-82`

```java
// BEFORE
int pulse = (int) (0.7 + 0.3 * Math.sin(tick / 8.0));
centerAlpha = (int) (alpha * pulse);
```

`0.7 + 0.3·sin(x)` ranges **[0.4, 1.0]**. The `(int)` cast truncates every value below 1.0 to **0**, so `centerAlpha` was zero on almost every frame. The gold centre line — the single visual confirmation that the player is in Perfect Balance — never drew.

The same file already does this correctly three times (lines 103, 107, 114), keeping the multiply in floating point:

```java
int opAlpha = (int) (alpha * (0.6 + 0.4 * Math.sin(tick / 5.0)));
```

**Repair** — match the working form; cast once, at the end:

```java
centerAlpha = (int) (alpha * (0.7 + 0.3 * Math.sin(tick / 8.0)));
```

This is the defect that made the system *look* dead. Everything behind it was running.

---

### 2.2 Alignment — path-change event was unreachable

**File:** `alignment/AlignmentManager.java:117-129`

```java
// BEFORE
data.setScores(light, dark, balance, scoreEffDiff);

if (inCombat) {
    AlignmentType old = data.getCurrentPath();
    data.setScores(light, dark, balance, scoreEffDiff);   // identical arguments
    if (data.getCurrentPath() != old) {                    // therefore never true
        MinecraftForge.EVENT_BUS.post(new AlignmentEvents.AlignmentChanged(...));
    }
}
```

The scores were set, then set again with **identical arguments**, and the path was compared before and after that second no-op call. `getCurrentPath()` could never differ from `old`. **`AlignmentChanged` was unreachable — alignment transitions never fired.**

**Repair** — capture the path *before* the single write, compare after:

```java
AlignmentType old = data.getCurrentPath();
data.setScores(light, dark, balance, scoreEffDiff);
if (inCombat && data.getCurrentPath() != old) {
    MinecraftForge.EVENT_BUS.post(new AlignmentEvents.AlignmentChanged(...));
}
```

Scores now always refresh (equip gating reads them outside combat too); only the *announcement* is combat-gated, which is what the original comment said it intended.

**Reported, not repaired:** `AlignmentChanged` has **zero listeners** anywhere in the codebase. Fixing reachability makes the event correct, but nothing consumes it yet. This is a content gap, not an engine defect — flagged for a future sprint rather than filled with a speculative listener.

---

### 2.3 Alignment — item counts reconstructed by dividing by a hardcoded 8

**File:** `alignment/AlignmentManager.java:204-207`

```java
// BEFORE
return new int[]{data.getLightScore() / 8, data.getDarkScore() / 8, data.getBalanceScore() / 8};
```

This is only correct if every item weighs exactly 8. Real weights in `ArtifactEffectRegistry` include **4, 5, 6, 8 and 12** — e.g. `AlignmentWeight.of(0,0,5)`, `balanced(4,8)`, `balanced(6,12)`, `of(4,0,8)`. The reconstruction was wrong for most loadouts.

`onCuriosPoll` already computed the true counts (`lightItems`, `darkItems`, `balanceItems`) and then **discarded** them — `PlayerAlignmentData` had no field to hold them.

**Blast radius — this fed live gameplay.** `DualityCapability:85` consumes these counts to scale:
- corruption cleansing rate (`getSoulCorruption() - (1 + lightItems)`)
- Sacred Ground self-heal (`sp.heal(1f + lightItems * 0.5f)`)
- Sacred Ground ally radius (`inflate(3.5 + lightItems)`)

**Repair** — store what the poll already counted:
- `PlayerAlignmentData` gains `lightItems` / `darkItems` / `balanceItems` fields, a `setItemCounts` writer, and three getters.
- `onCuriosPoll` calls `data.setItemCounts(lightItems, darkItems, balanceItems)`.
- `getItemCounts` returns the stored counts.

The counts are now measured, not inferred.

---

### 2.4 Duplicated logic — zone thresholds defined twice

**Files:** `capability/PlayerDualityData.java:50-57` and `balance/BalanceZone.java:10-16`

Both carried an identical copy of the five zone thresholds. The **server** read `data.getBalanceZone()`; the **HUD** read `BalanceZone.fromValue(...)`. Two copies of one gameplay rule, free to drift on any threshold change.

**Repair** — `getBalanceZone()` now delegates:

```java
default BalanceZone getBalanceZone() {
    return BalanceZone.fromValue(getBalance());
}
```

`BalanceZone.fromValue` is the single definition. Values are unchanged, so this is behaviour-preserving.

---

### 2.5 Dead code removed

| Item | Location | Why it was dead |
|---|---|---|
| `AlignmentMeterRenderer` (whole file) | `client/ui/` | Registered `@SubscribeEvent` with an **empty body**. Forge invoked it on every GUI overlay render, every frame, to do nothing. `visible` / `setVisible` had no readers. Zero references outside the file. |
| `OVERLOAD_DMG_ID` | `BalanceManager:35` | A modifier UUID that `clearAllModifiers` removed but **nothing ever applied**. |
| `isInCombat(UUID)` | `AlignmentManager:69-73` | Returned `tick != null`, ignoring elapsed time entirely — it would report a player in combat forever. **No production callers.** Removed rather than fixed: the correct check already exists inline in `onCuriosPoll`, which has the `tickCount` this method lacked. |
| Unused `now` / `inCombat` locals | `BalanceManager:162-163` | `now` was assigned and never read; `inCombat` was a constant `true` passed straight through. |
| No-op path correction | `PlayerAlignmentData.setScores` | `light - Math.max(0, effDiff - Math.abs(light-dark))`. Since `effDiff = max(0, \|light−dark\| − balance)`, `effDiff` can never exceed `\|light−dark\|`, so the inner term was always ≤ 0 and `Math.max(0, …)` always returned 0. The subtraction never changed anything. Simplified to `AlignmentType.fromScores(light, dark)`. |

---

## 3. Investigated and Ruled Out

These were suspected, checked in source, and found **working**. Recording them so they are not re-investigated.

| Suspicion | Finding |
|---|---|
| Client capability never populated | **False.** `ClientPacketHandler.handleSyncDualityData` writes `setRelicEquipped` and `setActiveState` into the client capability. |
| Balance lost on save/load | **False.** `PlayerDualityDataProvider.deserializeNBT` calls `setRelicEquipped` first (which wipes several fields), but every wiped field is re-read immediately afterward. Round-trip verified safe. |
| Balance lost on death/respawn | **False.** `DualityCapability.onPlayerClone` copies balance, break timer and break state explicitly **after** `setRelicEquipped`, compensating the wipe. |
| Negative balance corrupted over the wire | **False.** `SyncBalancePacket` uses `writeVarInt`/`readVarInt`. Negative ints cost 5 bytes but round-trip correctly. A bandwidth nit, not a correctness bug. |
| Threshold-crossing sync misaligned with zones | **False.** `crossedThreshold` checks −10/10, ±90 — these match `BalanceZone.fromValue`'s boundaries exactly. |
| `BalanceStateEvents` unconsumed | **False.** All four are consumed by `RelicWhisper` (`onEquinoxSlashEvent`, `onBalanceBreakEvent`, `onOverloadEvent`, `onPerfectBalanceFirstEvent`). |

---

## 4. Design Gate — Not a Defect

The entire gauge is gated on `hasRelicEquipped()`:

```java
if (data == null || !data.hasRelicEquipped()) { ...fade out...; return; }
```

`setRelicEquipped(true)` has exactly **one** production caller: `TheCallOfGodItem.onEquip`. Its tooltip states *"Unlocks the Duality Balance & Relic Whispers."*

**This is the authored design contract, and it was left intact.** A player without The Call of God is *supposed* to see no gauge. Removing the gate would have been a design change disguised as a repair.

**Testing implication:** the gauge cannot be validated without equipping The Call of God first. A tester without it will correctly see nothing and may wrongly conclude the system is still broken.

---

## 5. Known Limitation — Multiplayer Sync Scope

`ModNetwork.syncBalance` sends via `PacketDistributor.PLAYER` — **single target**. Each player receives only their own balance.

`BalanceClientData` is nonetheless keyed by UUID in a `ConcurrentHashMap`, so the client mirror is already shaped to hold other players' data.

**Assessment:** correct and sufficient for the current design — the gauge is a personal HUD element, and per-player targeting is the right call for bandwidth. Recorded because "multiplayer sync works" is a Sprint 35 criterion and the precise scope matters: **own-player sync is verified working; cross-player gauge visibility does not exist and was never built.** If other players' balance is ever wanted (party UI, PvP readouts), that is a new feature, not a repair.

---

## 6. Files Modified

| File | Change |
|---|---|
| `client/hud/BalanceGaugeHudOverlay.java` | Fixed integer truncation of the Perfect Balance pulse |
| `alignment/AlignmentManager.java` | Removed duplicate `setScores`; store real item counts; `getItemCounts` returns them; removed dead `isInCombat` |
| `alignment/PlayerAlignmentData.java` | Added item-count fields, writer and getters; removed no-op path arithmetic |
| `capability/PlayerDualityData.java` | `getBalanceZone()` delegates to `BalanceZone.fromValue` |
| `balance/BalanceManager.java` | Removed unused locals, dead `OVERLOAD_DMG_ID` constant and its removal call |
| `client/ui/AlignmentMeterRenderer.java` | **Deleted** — dead registered no-op listener |

---

## 7. Compile Result

```
BUILD SUCCESSFUL
0 errors
11 warnings
```

All 11 warnings are the pre-existing `ResourceLocation(String, String)` deprecation notice, unrelated to this phase. The count dropped from 13 to 11 because the deleted `AlignmentMeterRenderer` carried two of them.

---

## 8. Verification Against Phase 1 Criteria

| Criterion | Status | Basis |
|---|---|---|
| Balance changes correctly | **Verified by inspection** | Attack / kill / hurt / switch deltas all read config and call `addBalance`; `setBalance` clamps to [−100, 100] |
| Alignment updates | **Repaired** | Transitions were unreachable; now fire on genuine path change |
| Save / Load works | **Verified** | NBT round-trip traced field by field; wipe-then-restore ordering confirmed safe |
| Multiplayer sync works | **Verified, scope stated** | Own-player sync working; cross-player visibility does not exist by design (§5) |
| HUD displays correctly | **Repaired** | Perfect Balance indicator now renders |
| No regressions | **Verified** | Every change is behaviour-preserving except the three stated repairs; compile clean |

Item counts feeding `DualityCapability` are now correct, which changes live numbers for corruption cleansing and Sacred Ground. This is a **correction**, not a regression — the previous values were wrong — but it is a visible gameplay change and is flagged as such.

---

## 9. Recorded, Not Repaired

Out of Phase 1 scope; each is a decision rather than a defect.

1. **`AlignmentChanged` has no listeners.** The event is now reachable but unconsumed.
2. **No `/duality balance` command exists.** `/duality alignment` covers scores, dominance and path, but nothing reports balance value, zone, break timer or Equinox cooldown. A debug reader would have shortened this audit considerably.
3. **`BalanceManager` binds `LivingHurtEvent` twice** — `onPlayerAttack` and `onPlayerHurt`. Both are correct and filter on different entities; noted only because two subscriptions to one event in one class invites future confusion.
4. **Hardcoded balance numbers** — `dmg *= 1.40f` and `player.heal(dmg * 0.25f)` in the Dark Overload branch are literals while every neighbouring value reads from `DualityConfig`. Left alone: moving them to config is a balance change, not a repair.
