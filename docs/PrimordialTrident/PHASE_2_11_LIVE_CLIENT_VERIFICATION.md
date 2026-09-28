# PHASE 2.11 — PRIMORDIAL TRIDENT LIVE CLIENT VERIFICATION

| | |
|---|---|
| **Project** | Duality |
| **Branch** | `checkpoint/elemental-monster-phase` |
| **Scope** | LIVE CLIENT VERIFICATION ONLY — no code changes, no redesign |
| **Date** | 2026-09-10 (evening session) |
| **Final verdict** | **BLOCKED — CLIENT COULD NOT BE RUN** |
| **Verification status** | NO visual PASS or FAIL claimed. Everything visual is UNVERIFIED because the client (and dedicated server) fail to launch in this environment. |

---

## 1. Environment

| Item | Detail |
|---|---|
| OS | Windows (win32), interactive session |
| JDK | 17.0.20 (Eclipse Adoptium) |
| Forge | 1.20.1-47.4.22 MDK (dev launcher, `mapped_official_1.20.1`) |
| GeckoLib | 4.8.4 |
| Curios | default `5.4.7+1.20.1`; build supports `-PdualityCuriosDiagnosticVersion=5.4.2+1.20.1` |
| `run/` | 3 test worlds ("New World", "New World (1)", "New World (2)"), smoke-test `server.properties` (level `depths_final`, RCON :25585, port 25565, creative), ~200 historical screenshots |
| Observation tooling | Windows.Media.Ocr (text-level OCR of F2 screenshots) — pipeline validated ("HELLO 12345" recognized). Model has no image-vision, so all pixel-level judgments are impossible for this session. |

**Honesty constraint:** the model running this audit cannot view PNG pixels. Visual claims
(straightness, silhouette, animation readability, particle restraint) are definitionally
**not observable** here. The mission rule "do not claim PASS for anything you could not
actually observe" is respected strictly: nothing is marked PASS.

---

## 2. Exact test procedure (what was attempted)

1. `git status` baseline captured — no trident/working-tree changes made this phase.
2. **Launch client #1** — `gradlew runClient` (default curios 5.4.7), detached with full log.
3. **Launch client #2** — `gradlew runClient -PdualityCuriosDiagnosticVersion=5.4.2+1.20.1` (sanctioned build override, no file edits).
4. **Launch server** — `gradlew runServer` (dedicated, default curios) to isolate client-vs-server scope.
5. **Launch client #3** — `gradlew --stop` then `runClient --no-daemon` (fresh daemon) to rule out daemon-state poisoning.
6. Each run monitored via logs (`client_run*.log`, `server_run.log`, `run/logs/latest.log`).
7. Intended in-game procedure (BLOCKED before reaching it): load world → give each Aspect → screenshot/OCR held pose → charge/throw (DETACH) → entity impact (IMPACT) → return (RETURN) → 9-slot inventory → repeated-use spam check → subtitle readback for SFX.

---

## 3. Result of every launch attempt

| # | Command | Curios | Result (live-observed) |
|---|---|---|---|
| 1 | `gradlew runClient` | 5.4.7 | **CRASH at bootstrap** — `Mixin apply failed curios.mixins.json:AccessorEntity → net.minecraft.world.entity.Entity: InvalidAccessorException: No candidates were found matching f_19803_:Z ... getFirstTick()Z` — `runClient FAILED`, 22s |
---

## 4–13. Per-check results (all UNVERIFIED, with reasons)

| # | Check | Status | Why |
|---|---|---|---|
| 1 | HELD FIRST-PERSON (straight / 45° / no lean / both hands / no stacking) | **UNVERIFIED** | Client never reached title screen; pixel observation also impossible for this model. Phase 2.11 source audit (§7) proved no transform stacking — source-verified, not live-verified. |
| 2 | THROW / PROJECTILE (whole weapon / three-prong silhouette / X-tumble / prongs separated / pivots) | **UNVERIFIED** | Never reached in-game. SPIN X-axis 0→360 tumble is animation-JSON-verified (source) only. |
| 3 | ONE-SHOT ANIMATIONS (DETACH / IMPACT / RETURN visibly play) | **UNVERIFIED** | The F1 fix (triggerableAnim registration) compiles and its regression test passes; **visual playback unobserved**. The single most important open item of this phase. |
| 4 | INVENTORY / GUI (9 Aspects fit, identical framing, no intrusion, ~70–80% height) | **UNVERIFIED** | GUI 0.42 + 9 identical children is resource-verified; live slot fit unobserved. |
| 5 | VFX per Aspect (visible / restrained / no spam / no blindness / no dynamic-light / no LightningBolt) | **UNVERIFIED** | Emission budgets are test-pinned (≤6 per burst); in-world read unobserved. |
| 6 | IMPACT entity-vs-block (sharper entity, aspect-matched VFX/SFX) | **UNVERIFIED** | Wiring source-verified (TRIDENT_IMPACT entity-only); ears/eyes unobserved. |
| 7 | SOUND (charge / throw / entity impact / block impact / identity) | **UNVERIFIED** | Events resolve via sounds.json; audibility and mix unobserved (no audio observation channel). |
| 8 | WATER passive/tooltip (functions, tooltip truthful) | **UNVERIFIED** | Server-side behavior GameTest-proven; in-world soak/slow/disarm unobserved. |
| 9 | MULTI-ASPECT SANITY (shared architecture across 9) | **UNVERIFIED** | Cannot exercise in-game. |
| 10 | PERFORMANCE / SPAM SAFETY (repeated use, entity accumulation, TPS) | **UNVERIFIED** | Cannot exercise in-game. |

**Nothing is marked PASS. Nothing is marked FAIL.**

---

## FAIL findings (environment-level, reported — not fixed)

> Mission stop-condition: "If a real P0/P1 bug is discovered, stop and report before making a broad change."

**BLOCKER (P0 for live verification):** dev client AND dedicated server cannot launch.
Root cause: `InvalidAccessorException — No candidates were found matching f_19803_:Z in
net/minecraft/world/entity/Entity` for `curios.mixins.json:AccessorEntity → getFirstTick()`.
Reproduction: any `gradlew runClient`/`runServer`. Suspected trigger: `:downloadMcpConfig`
re-ran today (mapping pipeline change broke the lazy-mixin remap of the SRG-named accessor
against the official-mapped runtime class). **No speculative fix applied** — repairing the
FG mapping pipeline is broad toolchain surgery on a dirty working tree and is out of scope
for "live verify only."

**Additional finding (reported — not a current-code bug):**
`run/crash-reports/crash-2026-09-10_09.42.19-server.txt` — a server crashed **today 09:42**
with `NoSuchFieldError: REASSEMBLING` at `TridentStrikeEntity.tick:180`, entity
`duality:trident_strike`. The stack shows the entity class from a **stale build artifact**
(`~[%23196!`): a server was launched with old compiled classes that still referenced the
removed `State.REASSEMBLING`. Current source has two states only (FLYING, RETURNING) and
legacy save-bytes are clamped (Phase 2.11 verified). **Launch-hygiene issue: never start a
server/client with stale `build/classes`.** No current-code path produces this error.

---

## Screenshots / evidence

- Historical screenshots (09-07 → 09-10) predate the F1/F2 fixes and cannot be current-build
  visual evidence; this model also cannot view them. Not cited as PASS evidence.
- New screenshots: **none** — the client never rendered a frame.
- Evidence = launch logs only: `client_run.log`, `client_run_542.log`, `server_run.log`,
  `client_run_3.log` (identical FATAL line in all four), plus
  `run/crash-reports/crash-2026-09-10_09.42.19-server.txt` (stale-build crash).

---

## 15. Final verdict

| Category | Decision |
|---|---|
| LIVE VERIFIED PASS | NO |
| LIVE VERIFIED PASS WITH NON-BLOCKING ISSUES | NO |
| BLOCKED — REQUIRES FIX | YES (environmental fix, see FAIL findings) |
| **UNVERIFIED — CLIENT COULD NOT BE RUN** | **THE VERDICT** |

The client genuinely cannot be run in the current environment, so every gameplay/presentation check
is **UNVERIFIED**. The required fix is **environmental** (ForgeGradle mapping/mixin pipeline →
curios `AccessorEntity` remap), **not** a trident code fix — the Phase 2.11 repair (F1 triggerable
registration, F2 per-Aspect melee particle, F3 regression test) remains compile- and JUnit-verified
but **not** live-verified.

**Recommended next steps (do not execute without an operator):**
1. Repair the dev launcher mixin pipeline: confirm whether `:downloadMcpConfig`/mapping artifacts
   changed today; if it persists, refresh only the FG mapping artifacts (after stashing state) or use
   the IDE run config the 15:17 session used.
2. Once the server boots, re-run `gradlew runGameTestServer` (Trident GameTests).
3. Perform the §2 checklist with a human at the keyboard (this model cannot judge pixels or audio
   regardless of tooling).
4. Do NOT launch servers or clients with stale `build/classes` (see the 09:42 crash).
| 2 | `gradlew runClient -PdualityCuriosDiagnosticVersion=5.4.2+1.20.1` | 5.4.2 (verified loaded in log) | **CRASH identical** — same accessor, same stage, before any mod code — `runClient FAILED`, 46s |
| 3 | `gradlew runServer` | 5.4.7 | **CRASH identical** (server-side bootstrap) — `runServer FAILED`, 38s |
| 4 | `gradlew runClient --stop` then `--no-daemon` | 5.4.7 | **CRASH identical** even with a fresh daemon; degraded double-appender jar path `…recomp.jar#190#197` visible — `runClient FAILED`, 31s |

**Where the failure sits:** `net.minecraftforge.registries.GameData.init → BuiltInRegistries.<clinit> → Bootstrap.bootStrap` — the registry/data-fixer stage that runs **before any Duality class is constructed**. The trident code built this phase was **not reached** by any run.

**Why this is an environment defect, not a trident defect:**
- The same dev launcher ran a client successfully **today at 15:17** (`2026-09-10-2.log.gz`: "Sound engine started", then "Dev joined the game") and a server at 16:11–16:33.
- The Forge recomp jar in the FG cache is unchanged since **2026-08-04**; but `:downloadMcpConfig` **executed** (not cached) during these launches — the mapping pipeline re-ran today and is the strongest suspect for the broken SRG→official mixin remap (CuRIOS `@Accessor("f_19803_")` finds no `Entity.firstTick` candidate).
- Reproducible across client/server, both curios versions, fresh daemon, with an identical byte-level error.