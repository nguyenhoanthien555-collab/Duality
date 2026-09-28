# Secret Saber — Runtime Validation Report

**Date:** 2026-09-15 (evening session, 23:01–23:41 local)
**Test type:** Live Minecraft MCP smoke test — dev client driven through background MCP tools only. This is runtime validation, not another implementation pass.
**Scope guard:** Minecraft only. The owner's PUBG session was never touched — no focus stealing (window restore used `SW_SHOWNOACTIVATE`, never `AppActivate`), no input injection outside the Minecraft window, no process or system changes.
**Statuses:** PASS / FAIL / UNVERIFIED / BLOCKED. UNVERIFIED is never converted to PASS.

---

## 1. Runtime environment

| Item | Value |
|---|---|
| OS | Windows 11 (10.0.26200) |
| Game | Minecraft Forge 1.20.1-47.4.22, dev client |
| Launch | `./gradlew runClient --offline -Dnet.minecraftforge.gradle.check.certs=false -I <refmap-init.gradle>` (Curios mixin requires remapped SRG refmap) |
| Libraries in play | GeckoLib 4.8.4, Curios |
| Client process | PID 19944, window 870×519, background/occluded-capable |
| Control channel | MCP Minecraft Tester: `mc_find_window`, `mc_screenshot` (GPU/DWM capture, works occluded), `mc_send_command` (background chat), `mc_send_key`, `mc_mouse_click`, `mc_read_logs` |
| Test world | "New World" — creative mode, daylight (world creation completed by the owner mid-test; the MCP-driven blind click-through had left the window minimized, and MCP cannot see iconic windows) |
| Ground truth for chat/command results | `run/logs/latest.log` via `mc_read_logs` — never pixel-reading the chat (see §16, process finding) |

## 2. Launch result — PASS (after one P1 fix)

- **First launch: CRASH at resource load (P1).** `ReportedException: Rendering overlay` ← `GeckoLibException: duality:geo/entity/secret_saber.geo.json: Error loading model file` ← `JsonSyntaxException: Expected parent to be a string, was null` (`Bone` deserializer, `Bone.java:33`). Cause: the ROOT bone carried an explicit `"parent": null` member. Crash report: `run/crash-reports/crash-2026-09-15_23.01.59-client.txt`. Fix applied (§17), client relaunched.
- **Second launch: clean and fully usable.** 23:07:15 resources loaded, 23:08:30 title screen interactive, 23:11:25 start region (11.9 s chunk gen), 23:11:38 `Dev joined the game`. Usability was proven through MCP itself: screenshots, key presses, mouse clicks, chat commands, and log reads all functioned throughout the session — success was not claimed merely because the process launched.
- One mid-session wrinkle: after blind world-creation clicks the window ended up minimized (invisible to `mc_find_window`); it was restored **without activation** via `ShowWindowAsync(hwnd, SW_SHOWNOACTIVATE)`. The owner finished creating the world manually.

## 3. Green saber acquisition — PASS

`/give @p duality:secret_saber` at 23:13:22 — log-confirmed `Gave 1 [Secret Saber] to Dev`, item in hotbar slot 1, renders in first person. Least invasive legitimate method; no source changes for acquisition.

## 4. First-person idle (green) — PASS (pre-rework state)

Dark hilt held in hand with a long **GREEN** blade extending up, white-hot core, natural one-handed pose, blade on the correct end and orientation — not backwards, not offset, no clipping into the player. Evidence: `mc_screen_1789488832.png` (23:13:52).
*Note: the idle pose is a torch-like hold and the blade is always visible. Post-test, the owner ordered an art-direction rework (vanilla-sword hold; blade only during slashes) — see §20.*

## 5. Horizontal slash — PASS

Mid-swing capture shows the blade committed into a distinct horizontal pose (swept left) with the green ribbon filling the horizontal plane. Blade stays attached to the hilt; the ribbon follows the blade's plane. Evidence: `mc_screen_1789488894.png` (23:14:54).

## 6. Vertical slash — PASS (rising — observed, not changed)

Mid-swing capture shows an upward-committed blade with the ribbon rising along the vertical plane. **Observed behavior: the shipped VERTICAL is a rising cut.** This matches the SaberArc math and the animation, and contradicts the SaberArc docstring (which describes a downward cleave) — the docstring is the outlier. Per mandate, SaberArc was not touched; the divergence is documented (§16, P3-1). Evidence: `mc_screen_1789488921.png` (23:15:21).

## 7. Diagonal slash — PASS

Mid-swing capture shows an up-left diagonal blade pose with the ribbon sweeping the matching diagonal plane. No teleporting between poses; trajectory continuous. Evidence: `mc_screen_1789488944.png` (23:15:44).

## 8. Reverse diagonal slash — PASS

Mid-swing capture shows the mirrored (down-left) trajectory with correct hand orientation and the ribbon in the mirrored plane. The four directions produce four visually distinct, committed poses — chain order matches `nextDirection()` (HORIZONTAL → VERTICAL → DIAGONAL → REVERSE_DIAGONAL, cycling). Evidence: `mc_screen_1789488967.png` (23:16:07).

## 9. Animation quality (as a moveset) — PASS, with honestly-labeled limits

Judged only against Duality's design goals (fast energy-saber combat, directional movement, readable contact, clean silhouette, iconic blade, animation-driven slash):

- **Verified:** four distinct committed mid-cut poses (one per direction); the blade leads and the ribbon trails in the same plane — the "blade trajectory drives the trail" contract holds visually; in third person the whole body participates in the cut (§13), so the saber is performing the attack, not merely carrying an effect; each click produces exactly one swing.
- **Not verified (UNVERIFIED, not converted):** frame-precise anticipation/follow-through timing. Screenshot cadence (~1 frame per swing) cannot resolve a 16-tick animation's windup/active/recovery boundaries. The committed poses imply the phases exist (a windup pose and a follow-through pose are both observable across the chain), but their exact tick timing was not measured at runtime.
- **Design caveats:** one-shot trigger (one click = one swing; no hold-to-combo), and the torch-hold idle (owner rework ordered).

## 10. Hit window — PASS

- **Damage occurs:** yes — both measurement swings dropped the isolated target's health (§11).
- **Not continuous / once per swing:** one click produced exactly one bonus application (delta = 1× the bonus, never a multiple) — the per-swing `HIT_SETS` guard is confirmed at runtime, not just in code.
- **Within the active window:** the measurement target (HITME2, 3.5 m) sat behind a closer click-eating target (CLICKER, 2.5 m, same line of sight), so the vanilla click's damage landed on CLICKER; HITME2's health delta was *pure* saber bonus — and the bonus is dealt only by the `onServerTick` sweep, which is guarded to the active window (ticks 3–8 of 16). Runtime + code together pin the damage inside the active window.
- **Cooldown prevents repeats:** the 16-tick cadence law (`now < current.nextSwingAllowedAt() → return`) is code-verified; runtime corroboration is one-swing-per-click with no double-application. A direct "two clicks inside 16 ticks" test was not deliverable — MCP tool latency (~2 s) exceeds the 0.8 s window — so the cooldown mechanism is labeled code-verified rather than runtime-timed.
- **Strike/damage synchronized:** the health drop was observable in the log within seconds of each click+swing; no delayed or pre-swing damage.

## 11. Damage — PASS (log-verified, mathematically exact)

Test rig: CLICKER (zombie, NoAI, Invulnerable, 200 max HP, 2.5 m — eats the click) + HITME2 (zombie, NoAI, fire-resistant, 200 max HP, 3.5 m — beyond the click raycast, inside the 4.0 sweep reach). Baseline set via `/attribute ... base set 200` + `/data merge {Health:200f}` and confirmed in the log.

| Swing | Before | After | Delta | Raw bonus | Code constant |
|---|---|---|---|---|---|
| GREEN | 200.000f | 192.128f | 7.872 | **8.0** | `SaberRules.BONUS_DAMAGE = 8.0f` ✓ |
| BLACK | 192.128f | 180.320f | 11.808 | **12.0** | 8.0 × 1.5 (BLACK multiplier) ✓ |

The 0.984 factor is exactly the zombie's 2-armor floor: `CombatRules` clamps effective armor to `armor × 0.2 = 0.4` when `damage/2 > armor`, giving 1.6% reduction — `8.0 × 0.984 = 7.872` and `12.0 × 0.984 = 11.808`, to the third decimal. Both tiers are exact against the code constants.

**Measurement integrity note (first attempt INVALID, discarded, redone):** the first attempt reported "192.0f"/"180.0f" from reading chat pixels — the log later showed the actual responses were "6.0f" and "No entity was found". Underlying setup errors: 1.20.1 silently ignores `attributes:[...]` in `/summon` NBT (target had 20 HP, not 200), and the NoAI zombie burned to death in daylight before measurement. The redo used `/attribute ... base set 200`, `/data merge {Health:200f}`, and fire resistance; every number above was read from `latest.log`, not from screenshots.

## 12. Black saber — PASS

Acquired legitimately: `/give @p duality:secret_saber{"duality:saber_tier":"black"}` (log-confirmed 23:20:15). Idle: **black** blade, same hilt, same hold, same silhouette. Slash: dark translucent ribbon with a white edge strip — same choreography, same four-direction chain. No purple Darkness tint, no elemental VFX: it reads as the same weapon at higher power, which §11 confirms mechanically (exactly 1.5×). Evidence: `mc_screen_1789489239.png` (idle, 23:20:39), `mc_screen_1789489255.png` (slash, 23:20:55).

## 13. Third person — PASS

F5: saber visibly attached in the right hand, blade up at idle; a mid-cut capture shows the full-body swing with the blade extended inside the ribbon plane — attachment, orientation, and animation all hold in third person. Evidence: `mc_screen_1789489291.png` (23:21:31), `mc_screen_1789489312.png` (23:21:52).

## 14. Performance sanity — PASS

Only catastrophic behavior was in scope; none was found:

- `run/logs/latest.log`: **335 lines total** for ~30 minutes of play — no spam of any kind.
- **1** resource load (initial boot); no repeated reloads.
- **0** saber-related log entries beyond the two `/give` confirmations — no trail/particle spam, no renderer errors.
- No `hs_err_pid*.log`; no crash of any kind after the P1 fix (the only crash report from this session is the pre-fix first boot).
- Ribbons expire: consecutive mid-swing captures each show a single fresh ribbon, never accumulation.
- Pre-existing benign items (not saber, not new): one `Invalid path in pack: duality:sounds/relic/README.txt` pack warning; offline-dev Realms/auth errors; one `Unable to play unknown soundEvent: duality:world.event_storm` at world entry (world-event content gap, documented separately).

## 15. Screenshots / evidence

All captures in `E:\mcpTools\minecraft-tester\captures\`. Times from file mtimes.

| File | Time | What it shows |
|---|---|---|
| `mc_screen_1789488510.png` | 23:08:30 | Title screen — post-fix boot success, mod loaded |
| `mc_screen_1789488538.png` | 23:08:58 | World select |
| `mc_screen_1789488564.png` | 23:09:24 | Create-world screen |
| `mc_screen_1789488583.png` | 23:09:43 | Game mode = creative |
| `mc_screen_1789488790.png` | 23:13:10 | In-world, MCP control confirmed |
| `mc_screen_1789488808.png` | 23:13:28 | Green saber in hotbar / first person |
| `mc_screen_1789488832.png` | 23:13:52 | **TEST 3** — FP idle GREEN |
| `mc_screen_1789488882.png` | 23:14:42 | First test dummy summoned |
| `mc_screen_1789488894.png` | 23:14:54 | **TEST 4** — HORIZONTAL mid-swing + green ribbon |
| `mc_screen_1789488921.png` | 23:15:21 | **TEST 5** — VERTICAL mid-swing, rising ribbon |
| `mc_screen_1789488944.png` | 23:15:44 | **TEST 6** — DIAGONAL mid-swing |
| `mc_screen_1789488967.png` | 23:16:07 | **TEST 7** — REVERSE_DIAGONAL mid-swing |
| `mc_screen_1789489158.png` | 23:19:18 | Damage-test dummies (first, invalid attempt) |
| `mc_screen_1789489180.png` | 23:19:40 | First-attempt "money shot" — red flash later shown NOT to be the (dead) test target |
| `mc_screen_1789489195.png` | 23:19:55 | Chat actually read "No entity was found" — confabulation discovery |
| `mc_screen_1789489239.png` | 23:20:39 | **TEST 10 visual** — BLACK idle FP |
| `mc_screen_1789489255.png` | 23:20:55 | **TEST 10 visual** — BLACK slash, dark translucent ribbon + white edge |
| `mc_screen_1789489272.png` | 23:21:12 | Second confabulation discovery (chat "No entity was found") |
| `mc_screen_1789489291.png` | 23:21:31 | **TEST 11** — third-person idle, saber in right hand |
| `mc_screen_1789489312.png` | 23:21:52 | **TEST 11** — third-person mid-cut, blade inside ribbon plane |
| `mc_screen_1789490055.png` | 23:34:15 | Redo: green swing aftermath scene (saber held, rig ahead) |
| `redo_green_aftermath_2x.png` | 23:36:28 | 2× upscale of the above |
| `mc_screen_1789490343.png` | 23:39:03 | Final state after cleanup — client healthy at session end |
| `chatzoom_baseline.png` / `chatzoom_claimed192.png` / `chatzoom_claimed180.png` | 23:25:26 | Upscaled chat crops used to expose the first-attempt misreadings |

Log evidence: `run/logs/latest.log` (baseline 200.0f at 23:33:04, green 192.128f at 23:34:19, black 180.32f at 23:35:15, all with timestamps).

## 16. Bugs found

**P1-1 (found, fixed, regression-tested) — client cannot load with the mod.**
`secret_saber.geo.json`'s ROOT bone declared `"parent": null`. GeckoLib 4.8.4's `Bone` deserializer reads the member through `GsonHelper.getAsString(obj, "parent", null)` — the 3-arg overload returns the default only for an **absent** key and throws `JsonSyntaxException` on a **present-but-null** one. The exception escapes `GeckoLibCache.loadModels` during resource load and crashes the client in the loading overlay. 100% reproducible on every boot. Two aggravating factors make this the most instructive bug of the session:
1. **The headless suite was structurally blind to it:** plain-Gson parsing treats `"parent": null` and an absent `parent` identically, so every asset test passed while the client crashed.
2. **A test had pinned the idiom:** `SaberAssetIntegrityTest` asserted `bones.get("ROOT").get("parent").isJsonNull()` — the green suite actively enforced the exact member that kills the live client. (This is the house pattern "source-pinned contracts can pin a crashing idiom — trust the live run", now with a regression test to prevent recurrence.)

**P3-1 (documented, not fixed per mandate) — SaberArc docstring divergence.**
The docstring describes VERTICAL as a downward cleave; the math, the animation, and the live behavior all perform a **rising** cut. Runtime confirmed the rising cut (§6). SaberArc was not modified during the test per the mandate; the docstring should be corrected (or the animation intentionally re-authored as a cleave) in a polish pass.

**P4-1 (owner art-direction order, post-test) — idle presentation.**
Torch-like hold pose and always-visible blade. The owner has ordered: vanilla-sword hold pose, hilt-only at idle, energy blade appearing **only during the slash** (Z-Saber style), keeping the vertical/horizontal/diagonal combo. Rework began immediately after this report (see §20).

**Process finding (not a product bug): measurement confabulation, self-caught.**
The first damage attempt reported numbers that were misread from 870×519 chat pixels; the log disproved them. Protocol corrected mid-session: `latest.log` is the only ground truth for command output; screenshots corroborate scenes, never numbers. The redo (§11) follows that protocol.

## 17. Fixes made

Exactly two files changed (smallest justified fix for P1-1); nothing else touched. SaberArc untouched (mandate). No unrelated dirty files modified; no commit made.

1. `src/main/resources/assets/duality/geo/entity/secret_saber.geo.json` — removed the `"parent": null` member from the ROOT bone (key absent = root, matching the working `warden_dragon.geo.json` convention).
2. `src/test/java/com/ember/duality/saber/SaberAssetIntegrityTest.java` —
   - fixed the assertion that had pinned the crashing idiom (`ROOT` must **not have** the key, not be JSON-null),
   - added regression test `geoHasNoExplicitNullMembers`: no bone member anywhere in the saber geo may be an explicit JSON null, with a comment explaining the GeckoLib `GsonHelper` absent-vs-null gap that crashed the live client.

## 18. Tests after fixes

- **Focused saber suites, immediately post-fix:** 60/60 green — 10 animation contract + 16 asset integrity + 16 source contract + 18 state/arc tests.
- **Full suite, post-fix (2026-09-15 23:39–23:41):** **259 suites / 2017 tests / 0 failures / 0 errors / 19 skipped**, verified by counting the JUnit XML results directly, not the console banner. 2017 = Arc 1's 2016 + 1 (the new `geoHasNoExplicitNullMembers` regression test).
- The strongest post-fix integration test is the session itself: the live client relaunched on the fixed code at 23:07 and ran it for the entire validated session (boot, world, combat, both tiers, measurements).

## 19. Build status

- `./gradlew build --offline -Dnet.minecraftforge.gradle.check.certs=false` — **BUILD SUCCESSFUL** (23:41).
- Artifact: `build/libs/duality-1.1.0.jar` (15,463,034 bytes, 2026-09-15 23:41), sha1 `25cec2c83fd4e8df5e823b2b0e0eaf330b6ba243`.
- The fix is verified **inside the shipped jar**: the packaged `secret_saber.geo.json`'s first bone is `ROOT` with no `parent` key.
- `git diff --check` clean (exit 0). The working tree remains intentionally dirty from prior work; nothing was reset, restored, checked out, stashed, or committed.

## 20. Final verdict

**Overall: PASS.** The Secret Saber is functionally correct at runtime:

- Acquirable and renderable in both tiers, correct ends, correct orientations, no clipping (first and third person).
- A real four-direction combo (horizontal / vertical / diagonal / reverse-diagonal) with distinct committed poses, the blade leading and the ribbon following in the same plane — the animation-driven, blade-drives-trail contracts hold live, not just in tests.
- Damage is exact: 8.0 (green) / 12.0 (black, precisely 1.5×), applied once per swing per target, inside the active window, with the cadence law code-verified and corroborated at runtime.
- No performance anomalies of any kind.

The session also proved the premise of live testing: the one shipped-blocking bug (P1-1) was invisible to a 2016-test green suite — and actively protected by one of its assertions — but crashed the real client on first boot within seconds. It is now fixed, regression-guarded, built, and live-verified.

**Follow-ups, in order:**
1. **Owner-ordered art rework (IN PROGRESS, next task):** vanilla-sword hold pose; blade hidden at idle and igniting only for the slash — Z-Saber style, keeping the existing combo directions. This report documents the pre-rework validated state.
2. **P3 polish pass:** correct the SaberArc docstring (rising cut) or re-author VERTICAL as an intentional downward cleave; frame-precise anticipation/follow-through review once a frame-capture loop is available.
3. **Pre-existing, unrelated to the saber:** register or remove `duality:world.event_storm`; the `README.txt`-in-sounds pack warning.
