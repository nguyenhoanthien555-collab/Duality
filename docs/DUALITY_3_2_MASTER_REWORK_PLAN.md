# Duality v3.2.0 — Master Rework & Fix Plan

**Created:** 2026-12-30 22:22 +07:00
**Target Version:** `3.2.0` (`mod_version=3.2.0`)
**Branch:** `master` → `origin/feat/saber-elements-overhaul`

## Overview & Approved Decisions
1. **Version bump:** `3.2.0` (existing worlds load-safe; all item IDs preserved).
2. **Trident low loot drop rate:** `0.012` (`1.2%` per themed structure chest).
3. **Bloodfire Reaver RMB HP cost:** `10%` non-lethal current HP, immediately refunded via `20%` Bloodrend Cleave lifesteal on hit.
4. **Verification policy:** Strictly zero OS focus stealing (no `runClientSolo`, no Win32 input scripts). Verified via full JUnit suite + headless Python PIL contact sheets & 3D wireframe orientation checks inspected via `read_file`.

---

## Track 1 — Eclipse Blade Sword Qi: Pure Single-Slash Cleanup
- Remove `emitClientGroundDust` (`ParticleTypes.SMOKE`), `emitFlightWakeParticles` (flame/sweep/spark wake), and ground-flame trench loop in `EclipseSwordQiEntity.java`. Keep only crisp wall-cleave sparks on solid block pierce.
- Remove overlapping `KIND_COMBO_ARC` and `KIND_PARRY_CLASH` broadcasts in `EclipseBladeItem.releaseUsing()`, leaving strictly **1 razor-sharp crescent Sword-Qi blade** (+ Stage III T3 `Song Ảnh` echo) with layered SFX.

## Track 2 — The Call of God (Light State): 3-Stack Under-Foot Smite Burst Fix
- **Root causes:** `target.level().addParticle(...)` on `ServerLevel` is a no-op (never sent to clients), and `target.hurt(magic(), dmg)` inside `LivingHurtEvent` gets swallowed by melee i-frames.
- **Fix (`DualityCapability.java`):** Add `ThreadLocal<Boolean> IN_RELIC_BURST` re-entrancy guard; deliver Smite (`4.0f` / `10.0f` vs Undead) & Unholy Corruption AoE (`6.0f`) via `DualityDamageTypes.through` + `indirectMagic(null, player)`; replace all `addParticle` calls with `serverLevel.sendParticles(...)`; render a crisp golden 14-point ring directly **under the mob's feet** (`target.getY() + 0.12`) on 3-stack Smite + subtle 1/2-dot progress pulses on hits 1 & 2.

## Track 3 — Stormchain: RMB Fix & Forked 3D Lightning VFX Overhaul
- **Fix (`StormchainItem.java`):** RMB usable at **any charge** (`Tempest Lash`: `10.0` dmg, `3` targets, `10b` aim reach, `+25` charge, `60t` CD). At `100/100` Overload, automatically upgrades into `Overloaded Tempest Tether` (`16.0` dmg, `6` targets, `12b` reach, `8.0b` jump, `LIGHTNING` T2 + `Slowness II`, `70t` CD; never burns Overload on empty whiff). Switch all filters to `EclipseBladeItem.isDetonatableTarget`. Route passive `discharge()` arcs through `KIND_STORMCHAIN_TETHER`.
- **VFX (`FactionWeaponVfxRenderer.java`):** 10-segment animated flickering plasma main bolt (`#2EE8FF` outer + `#F2FDFF` core), 2–3 forked side branches, and electric impact ring + micro-sparks.

## Track 4 — Voidforged Aegis: Pure-Shield Rework, Real 3D Block/Parry Animations & Forgiving Perfect Parry
- Convert `VoidforgedAegisItem` from `SwordItem` to **`ShieldItem`** (`2400` durability, fire-resistant, repaired w/ `abyssal_ingot` or `netherite_ingot`).
- **Zero `ATTACK_DAMAGE`!** Grants `+4.0 Armor`, `+3.0 Armor Toughness`, `+0.15 Knockback Resistance` in **mainhand OR offhand** (shared deterministic UUIDs so dual-wielding never stacks twice). `canPerformAction` restricted to `ToolActions.DEFAULT_SHIELD_ACTIONS`.
- New **`VoidforgedAegisGeoRenderer`** with smooth 1P & 3P raised guard pose when `isUsingItem()` + 3 real GeckoLib animations in `voidforged_aegis.animation.json` (`idle`, `block`, `parry_pulse`).
- **Forgiving Aegis Perfect Parry (`PerfectParryHandler` + `VoidforgedAegisEvents`):** `+8t` bonus window (`19t` total → `14t / 0.70s` blockable after vanilla 5t raise), `24t` parry CD. Reflects `35%` blocked damage (`6–24` void magic), `Slowness IV + Weakness II` (`50t`), `+4.0` Absorption (cap `12.0`), resonant gong SFX, and `KIND_AEGIS_SLAM` shockwave ring.
- **Shift+RMB (`Void Bastion Pulse`, either hand):** `5.5b` gravity dome hitting `isDetonatableTarget`, `6.0 + 3.5 × stacks` void magic, `4–14` Absorption + `+1.0 HP/stack`.

## Track 5 — Everguard: Complete Parry Removal & *Oathbound Vanguard Blade* Rework
- Remove `EverguardEvents.onPerfectParry`, `CombatFeelEvents` import, and `PARRY_STACKS` tooltip references completely.
- **New Stats:** `9.0 AD / 1.75 ATK SPD`.
- **Steadfast Resolve (`0..6`, `10s`, `200t` combat window):** `+1` stack on melee hit (`12t` gain CD) OR taking damage. Grants `+8% Armor / Toughness / KB Res` (max `+48%`) AND **`+6% melee damage` per stack** (max `+36%`).
- **RMB (`Sovereign Banner Cleave`, `110t` CD, `6.5b` radius):** Hits all `isDetonatableTarget` for `10.0 + 2.5 × stacks` split damage + knockback + `Slowness II` (`50t`) + `Weakness I` (`60t`); grants wielder & allies `4 + 1.5 × stacks` Absorption (cap `13.0`) + `Regeneration I` (`80t`) + `Resistance I` (`60t`). Upgraded golden-jade vanguard slash + sanctuary banner VFX.

## Track 6 — Bloodfire Reaver: 3D Orientation Fix & Damaging RMB (*Bloodrend Cleave*)
- Rotate Y by `180°` in `models/item/bloodfire_reaver.json` (`thirdperson_righthand: [0, -90, 14]`, `firstperson_righthand: [0, -108, 14]`, mirrored lefthand) so the `-X` curved blade points forward (`-Z`). Verified with headless 3D wireframe projection.
- **RMB (`Bloodrend Cleave + Crimson Overdrive`, `120t` CD):** `10%` non-lethal HP cost → `6.5b`, `140°` forward cleave hitting all `isDetonatableTarget` for `12.0 + 2.0 × Seething + 2.5 × Phantom` split damage + `FIRE` T2 (`100t`) + instant `20%` cleave lifesteal (cap `8.0 HP`) + schedules automatic `3t` Phantom Strike on closest struck enemy + activates `80t` Crimson Overdrive (`2.2 atk/s`, `15%` lifesteal). Upgraded twin crimson arc + scarlet ember vortex VFX.

## Track 7 — All 9 Primordial Tridents (+ Awakened Tier 2) Complete Redesign
- **Art:** 10 redesigned `512×512` 3D entity textures + 9 redesigned `32×192` animated 6-frame item icons (`.mcmeta`), audited via dark/light contact sheet.
- **Animations & Renderer:** New `PrimordialTridentItemRenderer` with 1P charge pull-back + live `COMMAND` prong-flaring animation while holding RMB; refined `IDLE`, `DETACH`, `IMPACT`, `RETURN`.
- **Wielder Passives (held) + Upgraded On-Hit/Thrown Signatures (Base → Awakened)** for all 9 aspects (Water, Fire, Earth, Lightning, Ice, Nature, Light, Darkness, Wind), all AoE procs using `EclipseBladeItem.isDetonatableTarget`.
- **Recipes & Low-Rate Loot:** 9 refreshed elemental-themed crafting recipes (keeping all 9 Awakened `duality:legendary_forge` JEI recipes) + 9 Global Loot Modifiers at `0.012` (`1.2%`) across matching vanilla structure chests.
- **VFX & SFX:** 9 bespoke 3D elemental impact silhouettes in `TridentImpactVfxRenderer` (+ Awakened golden halo) + upgraded mono 44.1 kHz `.ogg` Trident SFX & 3 elemental impact timbre layers.

## Track 8 — All 9 Sigils & 9 Rituals Complete Redesign
- **Mechanics (18 skill JSONs):** Fast tactical Sigils (`10–14t` cast, `36–72t` CD) with unique utility/CC/damage identities; grand Ritual Domains (`38–52t` cast, `240–320t` CD, `6–8s` fields) including ally-healing Verdant Ritual and Darkness/Wither-purging Solar Ritual.
- **VFX (`SigilRitualVfxRenderer`):** Bespoke 3D coded-geometry visuals for all 9 Sigil releases and all 9 Ritual sanctuary domains (hooked into `ClientElementNetworkHandler`, `SRC_ALPHA, ONE` + `DARK_CORE`, zero protocol breakage) + enhanced `SpellCircleRenderer` / `BuiltInSpellCircles`.
- **SFX:** Custom mono 44.1 kHz `.ogg` Sigil/Ritual SFX chords registered in `ModSounds`, `sounds.json`, and `SpellAudioLibrary`.
- **Textures:** 18 redesigned `32×192` animated 6-frame icons (sleek carved elemental crest Sigils & grand multi-ringed astrolabe Rituals), audited via dark/light contact sheet.
